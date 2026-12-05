package realms.core.internal.route;

import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmDimensions;
import realms.core.internal.storage.RealmPlayerSaves.SavedLocation;
import org.joml.Vector3dc;
import net.minecraft.core.world.pos.TilePos;
import static realms.core.internal.realm.RealmRegistry.getClientDimensionId;
import static realms.core.internal.realm.RealmRegistry.isRealmDimension;
import static realms.core.internal.route.RealmRoutes.TRANSFER_BYPASS_PORTAL;
import static realms.core.internal.route.RealmRoutes.TRANSFER_COORDINATES;
import static realms.core.internal.route.RealmRoutes.TRANSFER_LANDING;
import static realms.core.internal.route.RealmRoutes.realmOfDimension;
import static realms.core.internal.route.RealmRoutes.resolveLocalDimension;
import static realms.core.internal.storage.RealmPlayerSaves.takeSavedLocation;
import realms.core.internal.util.Lang;
import net.minecraft.core.block.Blocks;
import net.minecraft.core.block.material.Material;
import net.minecraft.core.block.material.Materials;
import net.minecraft.core.item.ItemStack;
import net.minecraft.core.player.gamemode.Gamemode;
import net.minecraft.core.player.gamemode.Gamemodes;
import net.minecraft.core.player.inventory.container.ContainerInventory;
import net.minecraft.core.player.inventory.menu.MenuAbstract;
import net.minecraft.core.player.inventory.slot.Slot;
import net.minecraft.core.net.packet.Packet;
import net.minecraft.core.net.packet.PacketContainerSetContent;
import net.minecraft.core.net.packet.PacketContainerSetSlot;
import net.minecraft.core.net.packet.PacketMovePlayer;
import net.minecraft.core.world.chunk.Chunk;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.player.PlayerManager;
import net.minecraft.server.world.WorldServer;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static realms.core.internal.realm.RealmRegistry.loadedServer;

/** Holds a player in place on arrival until the destination chunks are sent, and puts them on safe ground. */
public final class PlayerLanding {
	private static final Logger LOGGER = LoggerFactory.getLogger("realmscore");

	private PlayerLanding() {
	}

	private static final int LANDING_HOLD_TICKS = 1200;
	private static final double RESTING_TOLERANCE = 0.01;
	private static final double LANDING_REPORT_RADIUS = 0.5;
	private static final Map<PlayerServer, LandingHold> LANDING_HOLDS = new WeakHashMap<>();
	// The gamemode a held player had before the hold switched them to spectator; restored on release.
	private static final Map<PlayerServer, Gamemode> HELD_GAMEMODES = new WeakHashMap<>();
	// Head armor index; its inventory-container index is MAIN_INVENTORY_SIZE + HEAD_ARMOR.
	private static final int HEAD_ARMOR = 0;
	private static final int HEAD_SLOT = ContainerInventory.MAIN_INVENTORY_SIZE + HEAD_ARMOR;
	private static final Set<PlayerServer> LOADING_PUMPKINS = Collections.newSetFromMap(new WeakHashMap<>());
	// Sent on the next tick so it follows command feedback (e.g. "Teleported yourself...") sent during the current tick.
	private static final Set<PlayerServer> PENDING_LOADING_MESSAGES = Collections.newSetFromMap(new WeakHashMap<>());
	private static final Map<PlayerServer, String> REALM_LAST_SEEN = new WeakHashMap<>();

	private record LandingHold(int dimensionId, double x, double y, double z, float yaw, float pitch, int ticks, boolean inPlace, boolean standing) {
	}

	static void snapToGround(PlayerServer player) {
		WorldServer world = loadedServer.getDimensionWorld(player.dimension);
		if (world == null) {
			return;
		}
		int x = (int) Math.floor(player.x);
		int z = (int) Math.floor(player.z);
		int feet = (int) Math.floor(player.y - player.heightOffset);
		if (feet <= 0 || feet >= world.getHeightBlocks()) {
			return;
		}
		Chunk chunk = world.getChunkFromBlockCoords(x, z);
		if (isSolidBlock(chunk, x, feet, z) || isSolidBlock(chunk, x, feet - 1, z)) {
			return;
		}
		for (int y = feet - 2; y > 0; y--) {
			if (isSolidBlock(chunk, x, y, z)) {
				player.setPos(player.x, y + 1 + player.heightOffset, player.z);
				return;
			}
		}
	}

	private static boolean isSolidBlock(Chunk chunk, int x, int y, int z) {
		int id = chunk.getBlockID(x & 15, y, z & 15);
		Material material = id != 0 ? Blocks.blocksList[id].getMaterial() : Materials.AIR;
		return material.blocksMotion() || material.isLiquid();
	}

	public static void centerChunkQueue(PlayerServer player) {
		PlayerManager manager = loadedServer.playerList.getPlayerManager(player.dimension);
		if (manager != null) {
			manager.onPlayerMoved(player);
		}
	}

	/** The landing hold and loading pumpkin only apply when the client's base dimension ID stays the same. */
	public static boolean sameBaseDimension(int fromDimension, int toDimension) {
		return getClientDimensionId(fromDimension) == getClientDimensionId(toDimension);
	}

	public static void holdUntilChunksSent(PlayerServer player) {
		holdUntilChunksSent(player, false);
	}

	/**
	 * Explicit coordinates are never moved to the ground. They are held only when they already rest on solid ground,
	 * because a hold on mid-air coordinates would never see the client stand and would freeze the player.
	 */
	public static void holdUntilChunksSent(PlayerServer player, boolean explicit) {
		Double restingY = restingY(player);
		if (restingY == null || (explicit && Math.abs(restingY - player.y) > RESTING_TOLERANCE)) {
			releaseHold(player);
			return;
		}

		double y = explicit ? player.y : restingY;
		player.setPos(player.x, y, player.z);
		PENDING_LOADING_MESSAGES.add(player);
		placeLoadingPumpkin(player);
		enterSpectator(player);
		LANDING_HOLDS.put(player, new LandingHold(player.dimension, player.x, y, player.z, player.yRot, player.xRot, 0, false, false));
	}

	public static void releaseHold(PlayerServer player) {
		LANDING_HOLDS.remove(player);
		restoreHead(player);
		restoreGamemode(player);
	}

	/** Spectator keeps a held player from interacting with the world. A re-hold keeps the gamemode saved by the first one. */
	private static void enterSpectator(PlayerServer player) {
		if (HELD_GAMEMODES.containsKey(player)) {
			return;
		}
		HELD_GAMEMODES.put(player, player.getGamemode());
		player.setGamemode(Gamemodes.SPECTATOR);
	}

	private static void restoreGamemode(PlayerServer player) {
		Gamemode previous = HELD_GAMEMODES.remove(player);
		if (previous != null) {
			player.setGamemode(previous);
		}
	}

	/** Shows a loading pumpkin on the client only; the server's head slot keeps the real item. */
	public static void placeLoadingPumpkin(PlayerServer player) {
		sendHeadToClient(player, loadingPumpkin());
		LOADING_PUMPKINS.add(player);
	}

	private static ItemStack loadingPumpkin() {
		ItemStack pumpkin = new ItemStack(Blocks.PUMPKIN_CARVED_IDLE);
		pumpkin.setCustomName(Lang.t("realmscore.item.loading_pumpkin") + "\n" + Lang.t("realmscore.item.loading_pumpkin.lore"));
		return pumpkin;
	}

	/**
	 * Replaces the head slot with the loading pumpkin in any outgoing inventory update while the player is held,
	 * so client-requested syncs never reveal the real head item.
	 */
	public static Packet maskHeadForLoading(PlayerServer player, Packet packet) {
		if (player == null || !LOADING_PUMPKINS.contains(player)) {
			return packet;
		}
		MenuAbstract menu = player.inventoryMenu;
		Slot head = menu.getSlotFor(player.inventory, HEAD_SLOT);
		if (head == null) {
			return packet;
		}
		if (packet instanceof PacketContainerSetSlot set && set.windowId == menu.containerId && set.itemSlot == head.index) {
			return new PacketContainerSetSlot(set.windowId, set.stateId, set.itemSlot, loadingPumpkin());
		}
		if (packet instanceof PacketContainerSetContent content && content.windowId == menu.containerId && head.index < content.stackList.length) {
			ItemStack[] stacks = content.stackList.clone();
			stacks[head.index] = loadingPumpkin();
			return new PacketContainerSetContent(content.windowId, content.stateId, Arrays.asList(stacks), content.carriedItem);
		}
		return packet;
	}

	public static void carryLoadingPumpkin(PlayerServer from, PlayerServer to) {
		if (LOADING_PUMPKINS.remove(from)) {
			LOADING_PUMPKINS.add(to);
		}
	}

	private static void restoreHead(PlayerServer player) {
		if (LOADING_PUMPKINS.remove(player)) {
			sendHeadToClient(player, player.inventory.armorInventory[HEAD_ARMOR]);
		}
	}

	private static void sendHeadToClient(PlayerServer player, ItemStack stack) {
		Slot slot = player.inventoryMenu.getSlotFor(player.inventory, HEAD_SLOT);
		if (slot != null) {
			player.updateInventorySlot(player.inventoryMenu, slot.index, stack);
		}
	}

	private static Double restingY(PlayerServer player) {
		WorldServer world = loadedServer.getDimensionWorld(player.dimension);
		if (world == null) {
			return null;
		}

		int feet = (int) Math.floor(player.y - player.heightOffset + 0.01);
		if (feet <= 0 || feet > world.getHeightBlocks()) {
			return null;
		}
		int x = (int) Math.floor(player.x);
		int z = (int) Math.floor(player.z);
		return isSolidGround(world.getChunkFromBlockCoords(x, z), x, feet - 1, z) ? (double) feet + player.heightOffset : null;
	}

	private static boolean isSolidGround(Chunk chunk, int x, int y, int z) {
		int id = chunk.getBlockID(x & 15, y, z & 15);
		return id != 0 && Blocks.blocksList[id].getMaterial().blocksMotion();
	}

	public static void onClientMove(PlayerServer player, PacketMovePlayer packet) {
		LandingHold hold = LANDING_HOLDS.get(player);
		if (hold == null) {
			return;
		}

		// Position packets report where the client is. Idle packets carry no position, so they keep the last reported place.
		// The client echoes each server correction back with the server's onGround (false), so echoes never clear standing.
		boolean inPlace = packet.hasPosition ? isNearHold(hold, packet.x, packet.y, packet.z) : hold.inPlace();
		boolean standing = hold.standing() || (inPlace && packet.onGround);
		LANDING_HOLDS.put(player, new LandingHold(hold.dimensionId(), hold.x(), hold.y(), hold.z(), hold.yaw(), hold.pitch(), hold.ticks(), inPlace, standing));
	}

	private static boolean isNearHold(LandingHold hold, double x, double y, double z) {
		return Math.abs(x - hold.x()) <= LANDING_REPORT_RADIUS
			&& Math.abs(y - hold.y()) <= LANDING_REPORT_RADIUS
			&& Math.abs(z - hold.z()) <= LANDING_REPORT_RADIUS;
	}

	/** Tells a player who has just entered a personal realm, anyone's, how to leave it. Covers every way of arriving. */
	private static void announcePersonalRealmEntry(PlayerServer player) {
		Realm realm = realmOfDimension(player.dimension);
		String realmId = realm == null ? "" : realm.id;
		String previous = REALM_LAST_SEEN.put(player, realmId);
		if (!realmId.equals(previous) && RealmDimensions.isPersonal(player.dimension)) {
			player.sendMessage(Lang.t("realmscore.route.personal_leave_hint"));
		}
	}

	public static void tickLandingHold(PlayerServer player) {
		if (PENDING_LOADING_MESSAGES.remove(player)) {
			player.sendMessage(Lang.t("realmscore.route.loading_dimension"));
		}
		announcePersonalRealmEntry(player);
		LandingHold hold = LANDING_HOLDS.get(player);
		if (hold == null) {
			return;
		}
		if (player.removed || player.dimension != hold.dimensionId()) {
			releaseHold(player);
			return;
		}
		if (hold.standing()) {
			releaseHold(player);
			return;
		}
		if (hold.ticks() >= LANDING_HOLD_TICKS) {
			releaseHold(player);
			LOGGER.warn(Lang.t("realmscore.log.landing_hold_released", player.username, hold.x(), hold.y(), hold.z(), LANDING_HOLD_TICKS)); 
			return;
		}
		player.absMoveTo(hold.x(), hold.y(), hold.z(), hold.yaw(), hold.pitch());
		player.xd = 0.0;
		player.yd = 0.0;
		player.zd = 0.0;
		player.fallDistance = 0.0F;
		player.playerNetServerHandler.sendPacket(new PacketMovePlayer.PosRot(hold.x(), hold.y(), hold.z(), hold.yaw(), hold.pitch(), false));
		LANDING_HOLDS.put(player, new LandingHold(hold.dimensionId(), hold.x(), hold.y(), hold.z(), hold.yaw(), hold.pitch(), hold.ticks() + 1, hold.inPlace(), hold.standing()));
	}

	static void liftOutOfBlocks(PlayerServer player) {
		WorldServer world = loadedServer.getDimensionWorld(player.dimension);
		if (world == null) {
			return;
		}
		world.getChunkProvider().prepareChunk((int) player.x >> 4, (int) player.z >> 4);
		while (player.y < world.getHeightBlocks() && !world.getCubes(player, player.bb).isEmpty()) {
			player.setPos(player.x, player.y + 1.0, player.z);
		}
	}

	/** Applies route/saved/worldspawn placement. Returns true only when explicit route coordinates were applied. */
	public static boolean applyTransferCoordinates(PlayerServer player, int sourceDimensionId, boolean generatePortal) {
		Vector3dc coordinates = TRANSFER_COORDINATES.get();
		TRANSFER_COORDINATES.remove();
		boolean landing = TRANSFER_LANDING.get();
		// connectPortal=false routes build no portal, so they use the realm's saved location before the worldspawn.
		boolean bypassPortal = Boolean.TRUE.equals(TRANSFER_BYPASS_PORTAL.get());
		TRANSFER_BYPASS_PORTAL.remove();
		SavedLocation saved = takeSavedLocation();
		boolean explicit = coordinates != null && !landing;
		if (coordinates == null && saved != null && (!generatePortal || bypassPortal)) {
			coordinates = saved.in(player.dimension);
		}
		if (coordinates != null) {
			player.teleport(coordinates.x(), coordinates.y(), coordinates.z(), player.yRot, player.xRot);
			liftOutOfBlocks(player);
			if (!explicit) {
				snapToGround(player);
			}
			centerChunkQueue(player);
			return explicit;
		}
		if ((generatePortal && !bypassPortal) || sourceDimensionId == player.dimension) {
			return false;
		}
		if (realmOfDimension(sourceDimensionId) == null && realmOfDimension(player.dimension) == null) {
			return false;
		}
		WorldServer world = loadedServer.getDimensionWorld(player.dimension);
		TilePos spawn = world.getSpawnPoint();

		int groundY = world.findTopSolidBlock(spawn.x, spawn.z);
		player.teleport(spawn.x + 0.5, groundY + player.heightOffset, spawn.z + 0.5, player.yRot, player.xRot);
		liftOutOfBlocks(player);
		centerChunkQueue(player);
		return false;
	}

	public static int spawnDimensionFor(int dimensionId) {
		Realm realm = realmOfDimension(dimensionId);
		if (realm == null || !isRealmDimension(dimensionId) || realm.id.equals(Realm.BASE_REALM_ID)) {
			return 0;
		}
		return resolveLocalDimension(realm, 0);
	}
}
