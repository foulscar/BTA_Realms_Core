package realms.core.internal.route;

import realms.core.internal.realm.Realm;
import realms.core.internal.storage.RealmPlayerSaves.SavedLocation;
import org.joml.Vector3dc;
import net.minecraft.core.world.pos.TilePos;
import static realms.core.internal.realm.RealmRegistry.isRealmDimension;
import static realms.core.internal.route.RealmRoutes.TRANSFER_COORDINATES;
import static realms.core.internal.route.RealmRoutes.realmOfDimension;
import static realms.core.internal.route.RealmRoutes.resolveLocalDimension;
import static realms.core.internal.storage.RealmPlayerSaves.takeSavedLocation;
import realms.core.internal.util.Lang;
import net.minecraft.core.block.Blocks;
import net.minecraft.core.block.material.Material;
import net.minecraft.core.block.material.Materials;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.item.ItemStack;
import net.minecraft.core.net.packet.PacketMovePlayer;
import net.minecraft.core.world.chunk.Chunk;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.player.PlayerManager;
import net.minecraft.server.world.WorldServer;
import java.util.Map;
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
	private static final double LANDING_REPORT_RADIUS = 0.5;
	private static final Map<PlayerServer, LandingHold> LANDING_HOLDS = new WeakHashMap<>();
	private static final int HEAD_SLOT = 0;
	private static final Map<PlayerServer, HeldHead> HELD_HEADS = new WeakHashMap<>();

	private record HeldHead(ItemStack original, ItemStack pumpkin) {
	}

	private record LandingHold(int dimensionId, double x, double y, double z, float yaw, float pitch, int ticks, boolean standing) {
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

	public static void holdUntilChunksSent(PlayerServer player) {
		Double restingY = restingY(player);
		if (restingY == null) {
			releaseHold(player);
			return;
		}

		player.setPos(player.x, restingY, player.z);
		placeLoadingPumpkin(player);
		LANDING_HOLDS.put(player, new LandingHold(player.dimension, player.x, restingY, player.z, player.yRot, player.xRot, 0, false));
	}

	public static void releaseHold(PlayerServer player) {
		LANDING_HOLDS.remove(player);
		restoreHead(player);
	}

	public static void placeLoadingPumpkin(PlayerServer player) {
		restoreHead(player);
		ItemStack original = player.inventory.armorInventory[HEAD_SLOT];
		ItemStack pumpkin = new ItemStack(Blocks.PUMPKIN_CARVED_IDLE);
		pumpkin.setCustomName(Lang.t("realmscore.item.loading_pumpkin"));
		player.inventory.armorInventory[HEAD_SLOT] = pumpkin;
		HELD_HEADS.put(player, new HeldHead(original, pumpkin));
		player.inventoryMenu.broadcastChanges();
	}

	public static void carryHeldHead(PlayerServer from, PlayerServer to) {
		HeldHead held = HELD_HEADS.remove(from);
		if (held != null) {
			HELD_HEADS.put(to, held);
		}
	}

	private static void restoreHead(PlayerServer player) {
		HeldHead held = HELD_HEADS.remove(player);
		if (held != null && player.inventory.armorInventory[HEAD_SLOT] == held.pumpkin()) {
			player.inventory.armorInventory[HEAD_SLOT] = held.original();
		}
	}

	public static void saveWithOwnHead(Player player, Runnable save) {
		HeldHead held = player instanceof PlayerServer server ? HELD_HEADS.get(server) : null;
		if (held == null || player.inventory.armorInventory[HEAD_SLOT] != held.pumpkin()) {
			save.run();
			return;
		}
		player.inventory.armorInventory[HEAD_SLOT] = held.original();
		try {
			save.run();
		} finally {
			if (player.inventory.armorInventory[HEAD_SLOT] == held.original()) {
				player.inventory.armorInventory[HEAD_SLOT] = held.pumpkin();
			}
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

		boolean atHold = packet.hasPosition
			? Math.abs(packet.x - hold.x()) <= LANDING_REPORT_RADIUS
				&& Math.abs(packet.y - hold.y()) <= LANDING_REPORT_RADIUS
				&& Math.abs(packet.z - hold.z()) <= LANDING_REPORT_RADIUS
			: hold.standing();
		LANDING_HOLDS.put(player, new LandingHold(hold.dimensionId(), hold.x(), hold.y(), hold.z(), hold.yaw(), hold.pitch(), hold.ticks(), atHold && packet.onGround));
	}

	public static void tickLandingHold(PlayerServer player) {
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
		LANDING_HOLDS.put(player, new LandingHold(hold.dimensionId(), hold.x(), hold.y(), hold.z(), hold.yaw(), hold.pitch(), hold.ticks() + 1, hold.standing()));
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

	public static void applyTransferCoordinates(PlayerServer player, int sourceDimensionId, boolean generatePortal) {
		Vector3dc coordinates = TRANSFER_COORDINATES.get();
		TRANSFER_COORDINATES.remove();
		SavedLocation saved = takeSavedLocation();
		boolean explicit = coordinates != null;
		if (coordinates == null && saved != null && !generatePortal) {
			coordinates = saved.in(player.dimension);
		}
		if (coordinates != null) {
			player.teleport(coordinates.x(), coordinates.y(), coordinates.z(), player.yRot, player.xRot);
			liftOutOfBlocks(player);
			if (!explicit) {
				snapToGround(player);
			}
			centerChunkQueue(player);
			return;
		}
		if (generatePortal || sourceDimensionId == player.dimension) {
			return;
		}
		if (realmOfDimension(sourceDimensionId) == null && realmOfDimension(player.dimension) == null) {
			return;
		}
		WorldServer world = loadedServer.getDimensionWorld(player.dimension);
		TilePos spawn = world.getSpawnPoint();

		int groundY = world.findTopSolidBlock(spawn.x, spawn.z);
		player.teleport(spawn.x + 0.5, groundY + player.heightOffset, spawn.z + 0.5, player.yRot, player.xRot);
		liftOutOfBlocks(player);
		centerChunkQueue(player);
	}

	public static int spawnDimensionFor(int dimensionId) {
		Realm realm = realmOfDimension(dimensionId);
		if (realm == null || !isRealmDimension(dimensionId) || realm.id.equals(Realm.BASE_REALM_ID)) {
			return 0;
		}
		return resolveLocalDimension(realm, 0);
	}
}
