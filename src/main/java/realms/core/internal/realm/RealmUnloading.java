package realms.core.internal.realm;

import realms.core.internal.template.RealmTemplateManager;
import realms.core.internal.util.Lang;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.world.save.mcregion.RegionFileCache;
import net.minecraft.server.MinecraftServer;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.REALMS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.deleteRecursively;
import static realms.core.internal.realm.RealmRegistry.getRealm;
import static realms.core.internal.realm.RealmRegistry.loadedServer;
import static realms.core.internal.realm.RealmRegistry.paths;
import static realms.core.internal.storage.RealmLevelData.WORLD_LEVEL_DATA;
import static realms.core.internal.storage.RealmLevelData.WORLD_LEVEL_STORAGES;
import static realms.core.internal.realm.RealmDimensions.requireWorldType;
import static realms.core.internal.realm.RealmDimensions.unregisterDimension;
import static realms.core.internal.realm.RealmReset.HELD_REALMS;
import static realms.core.internal.realm.RealmReset.evacuatePlayers;
import static realms.core.internal.realm.RealmInstanceManager.LOGGER;
import static realms.core.internal.realm.RealmInstanceManager.requireDimension;
import static realms.core.internal.realm.RealmRestore.loadRealms;
import static realms.core.internal.realm.RealmRestore.persistDimension;

/** Unloads dimensions and realms, and discards empty ones. */
public final class RealmUnloading {
	private RealmUnloading() {
	}

	static void removeDimension(MinecraftServer server, RealmDimension realmDimension) {
		unregisterDimension(server, realmDimension.runtimeDimensionId);
		realmDimension.detachWorld();
		realmDimension.realm.removeDimension(realmDimension);
		DIMENSIONS_BY_ID.remove(realmDimension.runtimeDimensionId);
	}

	private static void deleteTemporaryDirectory(String realmId) {
		try {
			RegionFileCache.flushCache();
			deleteRecursively(paths.temporary().resolve(realmId));
		} catch (IOException exception) {
			LOGGER.warn(Lang.t("realmscore.log.temp_delete_failed", realmId), exception);
		}
	}

	static void discardRealm(MinecraftServer server, Realm realmInstance) {
		for (RealmDimension dimension : realmInstance.getDimensions()) {
			removeDimension(server, dimension);
		}
		REALMS_BY_ID.remove(realmInstance.id, realmInstance);
		WORLD_LEVEL_DATA.remove(realmInstance.id);
		WORLD_LEVEL_STORAGES.remove(realmInstance.id);
		WORLD_LEVEL_STORAGES.remove("temporary:" + realmInstance.id);
		deleteTemporaryDirectory(realmInstance.id);
		if (realmInstance.templateEdit && REALMS_BY_ID.values().stream().noneMatch(other -> other.templateEdit && realmInstance.realmTemplateId.equals(other.realmTemplateId))) {
			try {
				RealmTemplateManager.discardPendingTemplate(realmInstance.realmTemplateId);
			} catch (IOException exception) {
				LOGGER.warn(Lang.t("realmscore.log.temp_delete_failed", realmInstance.realmTemplateId), exception);
			}
		}
	}

	static void discardIfEmpty(MinecraftServer server, Realm realmInstance) {
		if (realmInstance.isPersistent() && !realmInstance.isBase() && realmInstance.getDimensions().isEmpty()) {
			discardRealm(server, realmInstance);
		}
	}

	static void unloadDimension(MinecraftServer server, Realm realmInstance, String dimensionId) {
		RealmDimension loaded = realmInstance.getDimension(dimensionId);
		if (loaded == null) {
			return;
		}
		requireNoPlayers(realmInstance, loaded);
		var world = loaded.getWorld();
		if (world != null && loaded.isPersistent()) {
			RealmTemplateManager.flushRealmChunks(world);
		}
		removeDimension(server, loaded);
	}

	private static void requireNoPlayers(Realm realmInstance, RealmDimension loaded) {
		var world = loaded.getWorld();
		if (world != null && !world.players.isEmpty()) {
			throw new IllegalStateException(Lang.t("realmscore.error.players_in_realm", realmInstance.id, loaded.id));
		}
	}

	public static String unloadLoaded(MinecraftServer server, String realmId, String dimensionId) {
		loadRealms(server);
		Realm realmInstance = getRealm(realmId);
		if (realmInstance == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_not_loaded", realmId));
		}
		if (dimensionId == null) {
			if (realmInstance.isBase()) {
				throw new IllegalArgumentException(Lang.t("realmscore.error.server_world_unload"));
			}
			List.copyOf(realmInstance.getDimensions()).forEach(loaded -> evacuatePlayers(server, realmInstance, loaded.id));
			unloadRealm(server, realmInstance);
			return Lang.t("realmscore.instance.unloaded_realm", realmId);
		}
		requireDimension(realmInstance, dimensionId);
		if (realmInstance.getDimension(dimensionId) == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.dimension_not_loaded", dimensionId, realmId));
		}
		evacuatePlayers(server, realmInstance, dimensionId);
		unloadDimension(server, realmInstance, dimensionId);
		if (!realmInstance.isBase() && realmInstance.getDimensions().isEmpty()) {
			unloadRealm(server, realmInstance);
		}
		return Lang.t("realmscore.instance.unloaded_dimension", dimensionId, realmId);
	}

	static void changeWorldType(MinecraftServer server, Realm realmInstance, String dimensionId, String worldType) throws IOException {
		requireDimension(realmInstance, dimensionId);
		requireWorldType(worldType);
		if (realmInstance.isTemplateBased(dimensionId)) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.dimension_from_template", dimensionId));
		}
		try {
			unloadDimension(server, realmInstance, dimensionId);
			realmInstance.setDimensionWorldType(dimensionId, worldType);
			realmInstance.forgetWorldspawn(dimensionId);
			if (realmInstance.isDimensionPersistent(dimensionId)) {
				Files.deleteIfExists(realmInstance.persistentDimensionDirectory(dimensionId).resolve("dimension.dat"));
			}
			persistDimension(realmInstance, dimensionId);
		} finally {
			discardIfEmpty(server, realmInstance);
		}
	}

	public static void onPlayerLeftDimension(MinecraftServer server, int runtimeDimensionId, Player leavingPlayer) {
		if (loadedServer != server) {
			return;
		}
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension != null && !HELD_REALMS.contains(dimension.realm.id)) {
			unloadIfIdle(server, dimension.realm, leavingPlayer);
		}
	}

	static void unloadIfIdle(MinecraftServer server, Realm realmInstance, Player leavingPlayer) {
		if (realmInstance.isBase() || !realmInstance.isUnloadWhenIdle() || realmInstance.hasPlayersOtherThan(leavingPlayer)) {
			return;
		}
		unloadRealm(server, realmInstance);
	}

	static void unloadRealm(MinecraftServer server, Realm realmInstance) {
		for (RealmDimension dimension : realmInstance.getDimensions()) {
			if (dimension.isPersistent() && dimension.getWorld() != null) {
				RealmTemplateManager.flushRealmChunks(dimension.getWorld());
			}
		}
		discardRealm(server, realmInstance);
		LOGGER.info(Lang.t("realmscore.log.realm_unloaded", realmInstance.id));
	}
}
