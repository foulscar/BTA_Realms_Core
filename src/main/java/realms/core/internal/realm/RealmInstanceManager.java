package realms.core.internal.realm;

import realms.core.internal.storage.MetadataTags;
import realms.core.internal.util.Lang;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.nbt.tags.CompoundTag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.REALMS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.REALM_ID_KEY;
import static realms.core.internal.realm.RealmRegistry.REALM_TYPE_KEY;
import static realms.core.internal.realm.RealmRegistry.SKIPPED_WORLD_DIRECTORIES;
import static realms.core.internal.realm.RealmRegistry.WORLD_METADATA_FILE;
import static realms.core.internal.realm.RealmRegistry.deleteRecursively;
import static realms.core.internal.realm.RealmRegistry.getRuntimeDimensionIdIfLoaded;
import static realms.core.internal.realm.RealmRegistry.loadedServer;
import static realms.core.internal.realm.RealmRegistry.paths;
import static realms.core.internal.realm.RealmRegistry.realmKey;
import static realms.core.internal.realm.RealmRegistry.registry;
import static realms.core.internal.realm.RealmRegistry.saveRegistry;
import static realms.core.internal.realm.RealmRegistry.validateRealmId;
import static realms.core.internal.storage.RealmPlayerSaves.playerSaveIndex;
import static realms.core.internal.storage.RealmPlayerSaves.savePlayerSaveIndex;
import static realms.core.internal.storage.MetadataTags.PERSISTENT_PREFIX;
import static realms.core.internal.storage.RealmLevelData.WORLD_LEVEL_DATA;
import static realms.core.internal.storage.RealmLevelData.WORLD_LEVEL_STORAGES;
import static realms.core.internal.realm.RealmDimensions.unregisterDimension;
import static realms.core.internal.realm.RealmCreation.createDimension;
import static realms.core.internal.realm.RealmRestore.loadPersistentRealm;
import static realms.core.internal.realm.RealmUnloading.discardIfEmpty;

public final class RealmInstanceManager {
	public static final Logger LOGGER = LoggerFactory.getLogger("realmscore");

	public static final String BASE_WORLD_NAME = "realms_PERSISTENT/DEFAULT";

	private RealmInstanceManager() {
	}

	public static Realm requirePersistentRealm(MinecraftServer server, String realmId) {
		Realm realmInstance = loadPersistentRealm(server, realmId);
		if (realmInstance == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.unknown_realm", realmId));
		}
		return realmInstance;
	}

	public static int loadRealmDimension(MinecraftServer server, String realmId, String dimensionId) {
		Realm realmInstance = loadPersistentRealm(server, realmId);
		if (realmInstance == null) {
			LOGGER.warn(Lang.t("realmscore.log.load_dimension_not_loaded", dimensionId, realmId));
			return -1;
		}
		if (realmInstance.isServerDimension(dimensionId)) {
			int serverId = realmInstance.getBaseDimensionId(dimensionId);
			if (server.getDimensionWorld(serverId) == null) {
				LOGGER.warn(Lang.t("realmscore.log.load_dimension_no_world", dimensionId, realmId, serverId));
				return -1;
			}
			return serverId;
		}
		int loadedId = getRuntimeDimensionIdIfLoaded(realmId, dimensionId);
		if (loadedId >= 0) {
			return loadedId;
		}
		try {
			int runtimeId = createDimension(server, realmInstance, dimensionId).runtimeDimensionId;
			LOGGER.info(Lang.t("realmscore.log.loaded_dimension", dimensionId, realmId));
			return runtimeId;
		} catch (IllegalArgumentException | IllegalStateException exception) {
			LOGGER.warn(Lang.t("realmscore.log.load_dimension_failed", dimensionId, realmId, exception.getMessage()));
			discardIfEmpty(server, realmInstance);
			return -1;
		} catch (IOException exception) {
			discardIfEmpty(server, realmInstance);
			throw new IllegalStateException(Lang.t("realmscore.error.unable_load_dimension", dimensionId, realmId), exception);
		}
	}

	static void ensureLoaded(MinecraftServer server) throws IOException {
		if (loadedServer == server) {
			return;
		}
		String worldName = server.argWorld;
		if (worldName == null || worldName.isBlank()) {
			throw new IllegalStateException(Lang.t("realmscore.error.world_directory_unknown"));
		}
		ensureLoaded(server, worldName);
	}

	private static String loadedRealmId(Path worldDirectory, CompoundTag metadata) {
		if (worldDirectory.equals(paths.baseWorld())) {
			return Realm.BASE_REALM_ID;
		}
		String folderName = worldDirectory.getFileName().toString();
		String id = MetadataTags.get(metadata, REALM_ID_KEY);
		boolean personal = worldDirectory.getParent().equals(paths.personal());
		String realmId = id != null ? id : folderName;
		if (personal && id == null) {
			LOGGER.warn(Lang.t("realmscore.log.ignored_no_id", worldDirectory));
			return null;
		}
		if (!personal && !realmId.equals(folderName)) {
			LOGGER.warn(Lang.t("realmscore.log.ignored_id_mismatch", worldDirectory, realmId));
			return null;
		}
		try {
			validateRealmId(realmId);
		} catch (IllegalArgumentException exception) {
			LOGGER.warn(Lang.t("realmscore.log.ignored_failed", worldDirectory, exception.getMessage()));
			return null;
		}
		return realmId;
	}

	static void ensureLoaded(MinecraftServer server, String worldName) throws IOException {
		if (loadedServer == server) {
			return;
		}
		if (worldName == null || worldName.isBlank()) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.world_name_blank"));
		}
		resetLoadedState();
		paths = RealmPaths.create(server, worldName);
		deleteRecursively(paths.temporary());
		if (Files.exists(paths.playerSaveIndex())) {
			try (var input = Files.newInputStream(paths.playerSaveIndex())) {
				playerSaveIndex.load(input);
			}
		}
		List<Path> worldDirectories = new ArrayList<>();
		for (Path root : List.of(paths.persistent(), paths.personal())) {
			try (Stream<Path> worlds = Files.list(root)) {
				worlds.filter(Files::isDirectory).filter(path -> !path.equals(paths.baseWorld())).forEach(worldDirectories::add);
			}
		}
		worldDirectories.add(paths.baseWorld());
		for (Path worldDirectory : worldDirectories) {
			CompoundTag worldMetadata = MetadataTags.read(worldDirectory.resolve(WORLD_METADATA_FILE));
			String realmId = loadedRealmId(worldDirectory, worldMetadata);
			if (realmId == null) {
				SKIPPED_WORLD_DIRECTORIES.add(worldDirectory);
				continue;
			}
			if (!Realm.BASE_REALM_ID.equals(realmId) && !hasPersistentDimension(worldMetadata)) {
				deleteTemporaryWorld(worldDirectory, realmId);
				continue;
			}
			for (String key : MetadataTags.keys(worldMetadata)) {
				if (!key.equals(REALM_ID_KEY) && !key.equals(REALM_TYPE_KEY)) {
					MetadataTags.copy(registry, realmKey(realmId, key), worldMetadata, key);
				}
			}
			MetadataTags.putIfAbsent(registry, realmKey(realmId, "origin"), RealmDimension.DEFAULT_ORIGIN);
		}

		saveRegistry();
		loadedServer = server;
		loadPersistentRealm(server, Realm.BASE_REALM_ID);
	}

	static boolean usesFreshWorld(Realm realmInstance) {
		return !realmInstance.isBase() && (realmInstance.realmTemplateId == null || realmInstance.realmTemplateId.equals("DEFAULT"));
	}

	static void requireDimension(Realm realmInstance, String dimensionId) {
		if (realmInstance.getBaseDimensionId(dimensionId) == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_no_dimension", realmInstance.id, dimensionId));
		}
		if (realmInstance.isServerDimension(dimensionId)) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.server_dimensions_not_realm"));
		}
	}

	private static boolean hasPersistentDimension(CompoundTag metadata) {
		for (String key : MetadataTags.keys(metadata)) {
			if (key.startsWith(PERSISTENT_PREFIX) && Boolean.parseBoolean(MetadataTags.get(metadata, key))) {
				return true;
			}
		}
		return false;
	}

	private static void deleteTemporaryWorld(Path worldDirectory, String realmId) {
		try {
			deleteRecursively(worldDirectory);
		} catch (IOException exception) {
			LOGGER.warn(Lang.t("realmscore.log.temp_delete_failed", realmId), exception);
			SKIPPED_WORLD_DIRECTORIES.add(worldDirectory);
			return;
		}
		if (playerSaveIndex.values().removeIf(realmId::equals)) {
			savePlayerSaveIndex();
		}
	}

	private static void resetLoadedState() {
		if (loadedServer != null) {
			for (Realm realmInstance : List.copyOf(REALMS_BY_ID.values())) {
				for (RealmDimension dimension : realmInstance.getDimensions()) {
					unregisterDimension(loadedServer, dimension.runtimeDimensionId);
				}
			}
		}
		REALMS_BY_ID.clear();
		DIMENSIONS_BY_ID.clear();
		WORLD_LEVEL_DATA.clear();
		WORLD_LEVEL_STORAGES.clear();
		SKIPPED_WORLD_DIRECTORIES.clear();
		registry = new CompoundTag();
		playerSaveIndex = new Properties();
		loadedServer = null;
	}
}
