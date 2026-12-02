package realms.core.internal.storage;

import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.util.Lang;
import realms.core.internal.util.Vectors;
import com.mojang.nbt.NbtIo;
import org.joml.Vector3dc;
import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.player.gamemode.Gamemode;
import net.minecraft.core.player.inventory.menu.MenuAbstract;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.pos.TilePos;
import net.minecraft.core.world.save.PlayerIO;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static realms.core.internal.realm.RealmInstanceManager.loadRealmDimension;
import static realms.core.internal.realm.RealmRestore.loadRealms;
import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.getPersistentWorldDirectory;
import static realms.core.internal.realm.RealmRegistry.getRealmId;
import static realms.core.internal.realm.RealmRegistry.isPersistentDimension;
import static realms.core.internal.realm.RealmRegistry.isRealmDimension;
import static realms.core.internal.realm.RealmRegistry.loadedServer;
import static realms.core.internal.realm.RealmRegistry.paths;
import static realms.core.internal.realm.RealmRegistry.validateRealmId;
import static realms.core.internal.route.RealmRoutes.realmOfDimension;

public final class RealmPlayerSaves {
	private RealmPlayerSaves() {
	}

	public static Properties playerSaveIndex;

	/** Where a private save put the player when entering its realm, in the save's dimension. Applied at transfer TAIL unless the transfer names coordinates. */
	public record SavedLocation(int dimensionId, Vector3dc coordinates) {
		public Vector3dc in(int targetDimensionId) {
			if (dimensionId == targetDimensionId) {
				return coordinates;
			}
			Dimension from = Dimension.getDimensionList().get(dimensionId);
			Dimension to = Dimension.getDimensionList().get(targetDimensionId);
			if (from == null || to == null) {
				return coordinates;
			}
			float scale = Dimension.getCoordScale(from, to);
			return Vectors.checked(coordinates.x() * scale, coordinates.y(), coordinates.z() * scale);
		}
	}

	private static final ThreadLocal<SavedLocation> SAVED_LOCATION = new ThreadLocal<>();

	public static SavedLocation takeSavedLocation() {
		SavedLocation location = SAVED_LOCATION.get();
		SAVED_LOCATION.remove();
		return location;
	}

	private static boolean shouldSharePlayerSaves(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		return dimension == null || !dimension.isPersistent() || dimension.realm.sharePlayerSaves;
	}

	private static Realm sharedRealmOf(int runtimeDimensionId) {
		Realm realm = realmOfDimension(runtimeDimensionId);
		return realm != null && realm.sharePlayerSaves && isPersistentDimension(runtimeDimensionId) ? realm : null;
	}

	private static String dimensionIdOf(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension != null) {
			return dimension.id;
		}
		if (RealmDimension.defaultIdFor(runtimeDimensionId) != null) {
			return Integer.toString(runtimeDimensionId);
		}
		return RealmDimension.implicitIdFor(runtimeDimensionId);
	}

	public static void recordRealmCoords(PlayerServer player) {
		Realm realm = sharedRealmOf(player.dimension);
		String dimensionId = dimensionIdOf(player.dimension);
		if (realm == null || dimensionId == null || !realm.isSavePlayerCoords()) {
			return;
		}
		CompoundTag entry = loadRealmPlayerEntry(realm, player.uuid);
		entry.putString("Dimension", dimensionId);
		entry.putDouble("X", player.x);
		entry.putDouble("Y", player.y);
		entry.putDouble("Z", player.z);
		saveRealmPlayerEntry(realm, player.uuid, entry);
	}

	private static SavedLocation storedRealmLocation(Realm realm, CompoundTag entry) {
		if (!entry.containsKey("Dimension")) {
			return null;
		}
		String stored = entry.getString("Dimension");

		String dimensionId = stored.matches("\\d+") ? RealmDimension.implicitIdFor(Integer.parseInt(stored)) : stored;
		int runtimeId = dimensionId == null ? -1 : loadRealmDimension(loadedServer, realm.id, dimensionId);
		if (runtimeId < 0) {
			return null;
		}
		return new SavedLocation(runtimeId, Vectors.checked(entry.getDouble("X"), entry.getDouble("Y"), entry.getDouble("Z")));
	}

	private static Realm spawnRealmOf(int runtimeDimensionId) {
		Realm realm = sharedRealmOf(runtimeDimensionId);
		return realm != null && !realm.isBase() ? realm : null;
	}

	public static boolean recordRealmSpawnPoint(PlayerServer player, TilePos spawn) {
		Realm realm = spawnRealmOf(player.dimension);
		if (realm == null) {
			return false;
		}
		CompoundTag spawnTag = new CompoundTag();
		if (spawn != null) {
			spawnTag.putInt("X", spawn.x);
			spawnTag.putInt("Y", spawn.y);
			spawnTag.putInt("Z", spawn.z);
		}
		CompoundTag entry = loadRealmPlayerEntry(realm, player.uuid);
		entry.putCompound("Spawn", spawnTag);
		saveRealmPlayerEntry(realm, player.uuid, entry);
		return true;
	}

	public static TilePos spawnPointForDimension(PlayerServer player, int runtimeDimensionId) {
		Realm realm = spawnRealmOf(runtimeDimensionId);
		if (realm == null) {
			return player.getPlayerSpawnPoint();
		}
		return storedRealmSpawn(loadRealmPlayerEntry(realm, player.uuid));
	}

	private static TilePos storedRealmSpawn(CompoundTag entry) {
		CompoundTag spawn = entry.getCompoundOrDefault("Spawn", new CompoundTag());
		if (!spawn.containsKey("X")) {
			return null;
		}
		return new TilePos(spawn.getInteger("X"), spawn.getInteger("Y"), spawn.getInteger("Z"));
	}

	private static final String PLAYER_REALM_DATA_FILE = "player_realm_data.dat";

	private static CompoundTag loadRealmPlayerEntry(Realm realm, UUID playerId) {
		return readRealmPlayerCoords(getPlayerCoordsFile(realm)).getCompoundOrDefault(playerId.toString(), new CompoundTag());
	}

	private static void saveRealmPlayerEntry(Realm realm, UUID playerId, CompoundTag entry) {
		Path file = getPlayerCoordsFile(realm);
		CompoundTag all = readRealmPlayerCoords(file);
		all.putCompound(playerId.toString(), entry);
		Path temporary = file.resolveSibling(PLAYER_REALM_DATA_FILE + ".tmp");
		try {
			Files.createDirectories(file.getParent());
			try (var output = Files.newOutputStream(temporary)) {
				NbtIo.writeCompressed(all, output);
			}
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.player.save_coords_failed", file), exception);
		}
	}

	private static CompoundTag readRealmPlayerCoords(Path file) {
		if (!Files.isRegularFile(file)) {
			return new CompoundTag();
		}
		try (var input = Files.newInputStream(file)) {
			return NbtIo.readCompressed(input);
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.player.load_coords_failed", file), exception);
		}
	}

	private static Path getPlayerCoordsFile(Realm realm) {
		return realm.persistentDirectory().resolve(PLAYER_REALM_DATA_FILE);
	}

	public static void loadPlayerData(MinecraftServer server, PlayerIO playerIO, Player player) {
		loadRealms(server);
		String worldId = playerSaveIndex.getProperty(player.uuid.toString());
		if (worldId == null) {
			playerIO.load(player);
			return;
		}
		validateRealmId(worldId);
		Path playerFile = getRealmPlayerFile(worldId, player.uuid.toString());
		if (!Files.isRegularFile(playerFile)) {
			throw new IllegalStateException(Lang.t("realmscore.player.index_missing_file", playerFile));
		}
		try (var input = Files.newInputStream(playerFile)) {
			player.load(NbtIo.readCompressed(input));
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.player.load_failed", playerFile), exception);
		}
	}

	public static void savePlayerData(PlayerIO playerIO, Player player) {
		if (!(player instanceof PlayerServer serverPlayer) || shouldSharePlayerSaves(serverPlayer.dimension)) {
			playerIO.save(player);
			if (playerSaveIndex.remove(player.uuid.toString()) != null) {
				savePlayerSaveIndex();
			}
			return;
		}
		RealmDimension realmDimension = DIMENSIONS_BY_ID.get(serverPlayer.dimension);
		Realm realmInstance = realmDimension == null ? null : realmDimension.realm;
		if (realmInstance == null) {
			playerIO.save(player);
			return;
		}
		String playerId = player.uuid.toString();
		Path playerFile = getRealmPlayerFile(realmInstance.id, playerId);
		Path temporary = playerFile.resolveSibling(playerId + ".dat.tmp");
		CompoundTag data = new CompoundTag();
		player.saveWithoutId(data);
		data.putInt("Format", 1);
		try {
			Files.createDirectories(playerFile.getParent());
			try (var output = Files.newOutputStream(temporary)) {
				NbtIo.writeCompressed(data, output);
			}
			try {
				Files.move(temporary, playerFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (java.nio.file.AtomicMoveNotSupportedException exception) {
				Files.move(temporary, playerFile, StandardCopyOption.REPLACE_EXISTING);
			}
			playerSaveIndex.setProperty(playerId, realmInstance.id);
			savePlayerSaveIndex();
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.player.save_failed", playerFile), exception);
		}
	}

	private static void savePlayerFile(PlayerIO playerIO, Player player) {
		if (!(player instanceof PlayerServer serverPlayer)) {
			return;
		}
		RealmPlayerData data = (RealmPlayerData) serverPlayer;
		if (isPersistentDimension(serverPlayer.dimension) || !data.realmscore$hasSaveLocation()) {
			savePlayerData(playerIO, player);
			return;
		}

		int dimension = serverPlayer.dimension;
		double x = serverPlayer.x;
		double y = serverPlayer.y;
		double z = serverPlayer.z;
		serverPlayer.dimension = data.realmscore$getSaveDimensionId();
		serverPlayer.x = data.realmscore$getSaveX();
		serverPlayer.y = data.realmscore$getSaveY();
		serverPlayer.z = data.realmscore$getSaveZ();
		try {
			savePlayerData(playerIO, player);
		} finally {
			serverPlayer.dimension = dimension;
			serverPlayer.x = x;
			serverPlayer.y = y;
			serverPlayer.z = z;
		}
	}

	private static final String ENTERED_PLAYERS_FILE = "entered-players.txt";

	private static boolean hasEnteredRealm(Realm realm, PlayerServer player) {
		Path file = getEnteredPlayersFile(realm);
		if (!Files.isRegularFile(file)) {
			return false;
		}
		try {
			return Files.readAllLines(file).contains(player.uuid.toString());
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.player.read_entries_failed", file), exception);
		}
	}

	private static void recordRealmEntry(Realm realm, PlayerServer player) {
		Path file = getEnteredPlayersFile(realm);
		try {
			Files.createDirectories(file.getParent());
			Files.write(file, List.of(player.uuid.toString()), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.player.record_entry_failed", file), exception);
		}
	}

	public static void clearRealmPlayerData(Path realmDataDirectory) throws IOException {
		Files.deleteIfExists(realmDataDirectory.resolve(ENTERED_PLAYERS_FILE));
		Files.deleteIfExists(realmDataDirectory.resolve(PLAYER_REALM_DATA_FILE));
	}

	private static Path getEnteredPlayersFile(Realm realm) {
		return realm.ownDataDirectory().resolve(ENTERED_PLAYERS_FILE);
	}

	public static void beginPlayerTransfer(PlayerIO playerIO, PlayerServer player, int targetDimensionId) {
		SAVED_LOCATION.remove();
		int sourceDimensionId = player.dimension;
		if (sourceDimensionId == targetDimensionId
			|| (!isRealmDimension(sourceDimensionId) && !isRealmDimension(targetDimensionId))) {
			return;
		}

		Realm targetRealm = realmOfDimension(targetDimensionId);
		boolean firstEntry = targetRealm != null && !targetRealm.isBase()
			&& realmOfDimension(sourceDimensionId) != targetRealm
			&& !hasEnteredRealm(targetRealm, player);

		savePlayerFile(playerIO, player);

		RealmPlayerData data = (RealmPlayerData) player;
		if (isPersistentDimension(targetDimensionId)) {
			data.realmscore$clearSaveLocation();
		} else if (isPersistentDimension(sourceDimensionId)) {
			data.realmscore$setSaveLocation(sourceDimensionId, player.x, player.y, player.z, getRealmId(sourceDimensionId));
		}

		reloadPlayerSave(playerIO, player, targetDimensionId, !firstEntry);
		if (firstEntry) {
			recordRealmEntry(targetRealm, player);
		}
	}

	private static void reloadPlayerSave(PlayerIO playerIO, PlayerServer player, int targetDimensionId, boolean useSavedLocation) {
		Realm targetRealm = realmOfDimension(targetDimensionId);
		Path privateFile = null;
		if (!shouldSharePlayerSaves(targetDimensionId)) {
			privateFile = getRealmPlayerFile(targetRealm.id, player.uuid.toString());
			if (!Files.isRegularFile(privateFile)) {
				return;
			}
		}

		int dimension = player.dimension;
		boolean fromOtherRealm = targetRealm != null && realmOfDimension(dimension) != targetRealm;
		double x = player.x;
		double y = player.y;
		double z = player.z;
		float yaw = player.yRot;
		float pitch = player.xRot;
		MenuAbstract previousInventoryMenu = player.inventoryMenu;
		Gamemode previousGamemode = player.getGamemode();
		try {
			if (privateFile == null) {
				playerIO.load(player);
			} else {
				try (var input = Files.newInputStream(privateFile)) {
					player.load(NbtIo.readCompressed(input));
				} catch (IOException exception) {
					throw new IllegalStateException(Lang.t("realmscore.player.load_failed", privateFile), exception);
				}
			}
			if (fromOtherRealm && useSavedLocation) {
				if (privateFile == null) {
					CompoundTag entry = isPersistentDimension(targetDimensionId) ? loadRealmPlayerEntry(targetRealm, player.uuid) : new CompoundTag();
					SavedLocation stored = targetRealm.isSavePlayerCoords() && storedRealmSpawn(entry) != null ? storedRealmLocation(targetRealm, entry) : null;
					if (stored != null) {
						SAVED_LOCATION.set(stored);
					}
				} else if (targetRealm.isSavePlayerCoords() && realmOfDimension(player.dimension) == targetRealm) {
					SAVED_LOCATION.set(new SavedLocation(player.dimension, Vectors.checked(player.x, player.y, player.z)));
				}
			}
			if (player.getGamemode() != previousGamemode) {
				player.setGamemode(player.getGamemode());
			} else if (player.inventoryMenu != previousInventoryMenu) {
				player.inventoryMenu.addSlotListener(player);
			}
		} finally {
			player.dimension = dimension;
			player.setPos(x, y, z);
			player.yRot = yaw;
			player.xRot = pitch;
		}
	}

	private static Path getRealmPlayerFile(String realmId, String playerId) {
		validateRealmId(realmId);
		return getPersistentWorldDirectory(realmId).resolve("players").resolve(playerId + ".dat");
	}

	public static void savePlayerSaveIndex() {
		Path indexPath = paths.playerSaveIndex();
		Path temporary = indexPath.resolveSibling("player-save-index.properties.tmp");
		try {
			try (var output = Files.newOutputStream(temporary)) {
				playerSaveIndex.store(output, Lang.t("realmscore.file.player_index_comment"));
			}
			try {
				Files.move(temporary, indexPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (java.nio.file.AtomicMoveNotSupportedException exception) {
				Files.move(temporary, indexPath, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.player.save_index_failed"), exception);
		}
	}
}
