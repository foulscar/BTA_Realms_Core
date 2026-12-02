package realms.core.internal.realm;

import realms.core.internal.route.PlayerLanding;
import realms.core.internal.storage.RealmPlayerSaves;
import realms.core.internal.storage.RealmPlayerData;
import realms.core.internal.template.RealmTemplate;
import realms.core.internal.template.RealmTemplateManager;
import realms.core.internal.util.Lang;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.pos.TilePos;
import net.minecraft.core.world.save.mcregion.RegionFileCache;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.world.WorldServer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_DIRECTORY;
import static realms.core.internal.realm.RealmRegistry.REALMS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.deleteRecursively;
import static realms.core.internal.realm.RealmRegistry.getDimensionDirectory;
import static realms.core.internal.realm.RealmRegistry.paths;
import static realms.core.internal.storage.RealmLevelData.WORLD_LEVEL_DATA;
import static realms.core.internal.storage.RealmLevelData.WORLD_LEVEL_STORAGES;
import static realms.core.internal.route.RealmTransfer.sendPlayerToDimension;
import static realms.core.internal.realm.RealmInstanceManager.LOGGER;
import static realms.core.internal.realm.RealmCreation.createDimension;
import static realms.core.internal.realm.RealmUnloading.discardIfEmpty;
import static realms.core.internal.realm.RealmUnloading.discardRealm;
import static realms.core.internal.realm.RealmInstanceManager.loadRealmDimension;
import static realms.core.internal.realm.RealmRestore.persistDimension;
import static realms.core.internal.realm.RealmCreation.registerRealm;
import static realms.core.internal.realm.RealmInstanceManager.requireDimension;
import static realms.core.internal.realm.RealmInstanceManager.requireNotCopy;
import static realms.core.internal.realm.RealmInstanceManager.requirePersistentRealm;
import static realms.core.internal.realm.RealmUnloading.unloadDimension;
import static realms.core.internal.realm.RealmUnloading.unloadIfIdle;

/** Resets of realms, dimensions and templates, and the player evacuation they need. */
public final class RealmReset {
	private RealmReset() {
	}

	public static String resetDimension(MinecraftServer server, String realmId, String dimensionId) throws IOException {
		Realm realmInstance = requirePersistentRealm(server, realmId);
		try {
			if (realmInstance.isBase() && realmInstance.isServerDimension(dimensionId)) {
				return resetBaseDimension(realmInstance, dimensionId);
			}
			requireDimension(realmInstance, dimensionId);
			requireNotCopy(realmInstance, dimensionId, Lang.t("realmscore.action.reset_on_its_own"));
			boolean wasLoaded = realmInstance.getDimension(dimensionId) != null;
			List<Occupant> occupants = evacuatePlayers(server, realmInstance, dimensionId);
			unloadDimension(server, realmInstance, dimensionId);
			RegionFileCache.flushCache();
			deleteDimensionData(realmInstance, dimensionId);
			RealmPlayerSaves.clearRealmPlayerData(realmInstance.ownDataDirectory());
			String message;
			if (realmInstance.isTemplateBased(dimensionId)) {
				RealmTarget source = realmInstance.getDimensionSource(dimensionId);
				message = Lang.t("realmscore.instance.reset_dimension_source", realmId, dimensionId, source.realm(), source.dimension());
				refreshTemplateWorldspawn(realmInstance, dimensionId);
				persistDimension(realmInstance, dimensionId);
			} else {
				reseedDimension(realmInstance, dimensionId);
				persistDimension(realmInstance, dimensionId);
				message = Lang.t("realmscore.instance.reset_dimension_seed", realmId, dimensionId);
			}
			finishReset(server, realmInstance, wasLoaded ? List.of(dimensionId) : List.of(), occupants);
			return message;
		} finally {
			discardIfEmpty(server, realmInstance);
		}
	}

	public static String resetRealm(MinecraftServer server, String realmId) throws IOException {
		Realm realmInstance = requirePersistentRealm(server, realmId);
		try {
			if (realmInstance.templateEdit) {
				throw new IllegalArgumentException(Lang.t("realmscore.error.realm_template_editing", realmId));
			}
			List<String> wereLoaded = realmInstance.getDimensions().stream().map(dimension -> dimension.id).toList();
			Set<String> dimensionIds = new LinkedHashSet<>(realmInstance.getDefinedDimensions().keySet());
			dimensionIds.add(realmInstance.originDimensionId);
			dimensionIds.addAll(wereLoaded);

			dimensionIds.removeIf(realmInstance::isServerDimension);
			List<Occupant> occupants = new ArrayList<>();
			for (String dimensionId : dimensionIds) {
				occupants.addAll(evacuatePlayers(server, realmInstance, dimensionId));
			}
			for (String dimensionId : wereLoaded) {
				unloadDimension(server, realmInstance, dimensionId);
			}
			RegionFileCache.flushCache();
			for (String dimensionId : dimensionIds) {
				deleteDimensionData(realmInstance, dimensionId);
			}
			if (realmInstance.isBase()) {
				requestBaseReset(WHOLE_WORLD_RESET);
			} else {
				clearOwnData(realmInstance);
			}
			for (String dimensionId : dimensionIds) {
				refreshDimension(realmInstance, dimensionId);
			}
			if (!realmInstance.isBase()) {
				realmInstance.setSeed(ThreadLocalRandom.current().nextLong());
			}
			if (realmInstance.isPersistent()) {
				registerRealm(realmInstance);
			}
			finishReset(server, realmInstance, wereLoaded, occupants);
			return realmInstance.isBase()
				? Lang.t("realmscore.instance.reset_realm_base", realmId)
				: Lang.t("realmscore.instance.reset_realm", realmId);
		} finally {
			discardIfEmpty(server, realmInstance);
		}
	}

	private static void deleteDimensionData(Realm realm, String dimensionId) throws IOException {
		deleteRecursively(realm.persistentDimensionDirectory(dimensionId));
		deleteRecursively(realm.editChunkDirectory(dimensionId));
	}

	private static final String PENDING_BASE_RESET_FILE = "reset-pending.txt";
	private static final String WHOLE_WORLD_RESET = "world";
	private static final String DIMENSION_RESET_PREFIX = "dimension ";

	private static String resetBaseDimension(Realm realmInstance, String dimensionId) throws IOException {
		requestBaseReset(DIMENSION_RESET_PREFIX + RealmDimension.storedId(dimensionId));
		return Lang.t("realmscore.instance.reset_base_dimension", Realm.BASE_REALM_ID, dimensionId);
	}

	private static void requestBaseReset(String entry) throws IOException {
		Set<String> entries = new LinkedHashSet<>(readPendingBaseReset(paths.baseWorld()));
		entries.add(entry);
		Files.write(paths.baseWorld().resolve(PENDING_BASE_RESET_FILE), entries);
	}

	private static void clearOwnData(Realm realmInstance) throws IOException {
		Path ownData = realmInstance.ownDataDirectory();
		deleteRecursively(ownData.resolve("data"));
		Files.deleteIfExists(ownData.resolve("level.dat"));
		RealmPlayerSaves.clearRealmPlayerData(ownData);
		WORLD_LEVEL_DATA.remove(realmInstance.id);
		WORLD_LEVEL_STORAGES.remove(realmInstance.id);
		WORLD_LEVEL_STORAGES.remove("temporary:" + realmInstance.id);
	}

	private static void refreshDimension(Realm realmInstance, String dimensionId) throws IOException {
		if (realmInstance.isTemplateBased(dimensionId)) {
			refreshTemplateWorldspawn(realmInstance, dimensionId);
		} else if (realmInstance.getDefinedDimensions().containsKey(dimensionId)) {
			reseedDimension(realmInstance, dimensionId);
		} else {
			realmInstance.forgetWorldspawn(dimensionId);
		}
	}

	private static void applyPendingEntry(Path worldDirectory, String entry) throws IOException {
		if (entry.startsWith(DIMENSION_RESET_PREFIX)) {
			deleteRecursively(worldDirectory.resolve(DIMENSIONS_DIRECTORY).resolve(entry.substring(DIMENSION_RESET_PREFIX.length())));
		}
		if (!entry.equals(WHOLE_WORLD_RESET)) {
			return;
		}
		deleteRecursively(worldDirectory.resolve(DIMENSIONS_DIRECTORY));
		deleteRecursively(worldDirectory.resolve("data"));
		deleteRecursively(worldDirectory.resolve("players"));
		Files.deleteIfExists(worldDirectory.resolve("level.dat"));
		Files.deleteIfExists(worldDirectory.resolve("level.dat_old"));
		RealmPlayerSaves.clearRealmPlayerData(worldDirectory);
	}

	private static List<String> readPendingBaseReset(Path worldDirectory) throws IOException {
		Path file = worldDirectory.resolve(PENDING_BASE_RESET_FILE);
		return Files.isRegularFile(file) ? Files.readAllLines(file) : List.of();
	}

	public static void applyPendingBaseReset(MinecraftServer server, String worldName) {
		Path worldDirectory = server.getFile(worldName).toPath().toAbsolutePath().normalize();
		try {
			List<String> entries = readPendingBaseReset(worldDirectory);
			if (entries.isEmpty()) {
				return;
			}
			for (String entry : entries) {
				applyPendingEntry(worldDirectory, entry);
			}
			Files.delete(worldDirectory.resolve(PENDING_BASE_RESET_FILE));
			LOGGER.info(Lang.t("realmscore.log.pending_reset_applied", Realm.BASE_REALM_ID));
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.error.pending_reset_failed", worldDirectory), exception);
		}
	}

	private static void reseedDimension(Realm realmInstance, String dimensionId) {
		realmInstance.getDefinedDimensions().putIfAbsent(dimensionId, realmInstance.getBaseDimensionId(dimensionId));
		realmInstance.setDimensionSeed(dimensionId, ThreadLocalRandom.current().nextLong());
		realmInstance.forgetWorldspawn(dimensionId);
	}

	static void refreshTemplateWorldspawn(Realm realmInstance, String dimensionId) throws IOException {
		RealmTarget source = realmInstance.getDimensionSource(dimensionId);
		TilePos worldspawn = RealmTemplate.load(source != null ? source.realm() : realmInstance.realmTemplateId)
			.worldspawn(source != null ? source.dimension() : dimensionId);
		if (worldspawn == null) {
			realmInstance.forgetWorldspawn(dimensionId);
		} else {
			realmInstance.setWorldspawn(dimensionId, worldspawn);
		}
	}

	private static void finishReset(MinecraftServer server, Realm realmInstance, List<String> wereLoaded, List<Occupant> occupants) throws IOException {
		if (occupants.isEmpty() && !realmInstance.isBase() && realmInstance.isUnloadWhenIdle()) {
			unloadIfIdle(server, realmInstance, null);
			return;
		}
		for (String dimensionId : wereLoaded) {
			if (realmInstance.getDimension(dimensionId) == null) {
				createDimension(server, realmInstance, dimensionId);
			}
		}
		returnOccupants(server, realmInstance, occupants);
	}

	public static String resetTemplateDimension(MinecraftServer server, String templateId, String dimensionId) throws IOException {
		RealmTemplateManager.requireTemplate(templateId);
		if (RealmTemplate.load(templateId).dimensionBase(dimensionId) == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.template_no_dimension", templateId, dimensionId));
		}
		if (templateId.equals(RealmTemplateManager.DEFAULT_TEMPLATE) && RealmDimension.DEFAULT_DIMENSIONS.containsKey(dimensionId)) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.server_dimensions_reset"));
		}
		for (Realm editRealm : List.copyOf(REALMS_BY_ID.values())) {
			if (!editRealm.templateEdit || !templateId.equals(editRealm.realmTemplateId) || editRealm.getDimension(dimensionId) == null) {
				continue;
			}
			evacuatePlayers(server, editRealm, dimensionId);
			unloadDimension(server, editRealm, dimensionId);
			RegionFileCache.flushCache();
			deleteRecursively(editRealm.editChunkDirectory(dimensionId));
			if (editRealm.getDimensions().isEmpty()) {
				discardRealm(server, editRealm);
			}
		}
		RegionFileCache.flushCache();
		deleteRecursively(getDimensionDirectory(RealmTemplateManager.getRealmTemplateWorldDirectory(templateId), dimensionId));
		RealmTemplateManager.reseedTemplateDimension(templateId, dimensionId);
		return Lang.t("realmscore.instance.reset_template", templateId, dimensionId);
	}

	private record Occupant(PlayerServer player, String dimensionId, boolean hadSaveLocation, int saveDimensionId,
			double saveX, double saveY, double saveZ, String saveRealmId) {
	}

	static final Set<String> HELD_REALMS = new LinkedHashSet<>();

	static List<Occupant> evacuatePlayers(MinecraftServer server, Realm realmInstance, String dimensionId) {
		RealmDimension loaded = realmInstance.getDimension(dimensionId);
		WorldServer world = loaded == null ? null : loaded.getWorld();
		if (world == null || world.players.isEmpty()) {
			return List.of();
		}
		List<Occupant> occupants = new ArrayList<>();
		HELD_REALMS.add(realmInstance.id);
		try {
			for (Player player : List.copyOf(world.players)) {
				if (player instanceof PlayerServer playerServer) {
					RealmPlayerData data = (RealmPlayerData) playerServer;
					occupants.add(new Occupant(playerServer, dimensionId, data.realmscore$hasSaveLocation(),
						data.realmscore$getSaveDimensionId(), data.realmscore$getSaveX(), data.realmscore$getSaveY(),
						data.realmscore$getSaveZ(), data.realmscore$getSaveLocationRealmId()));
					sendPlayerToDimension(server, playerServer, Dimension.OVERWORLD.id, null);
				}
			}
		} finally {
			HELD_REALMS.remove(realmInstance.id);
		}
		return occupants;
	}

	private static void returnOccupants(MinecraftServer server, Realm realmInstance, List<Occupant> occupants) {
		for (Occupant occupant : occupants) {
			int dimensionId = loadRealmDimension(server, realmInstance.id, occupant.dimensionId());
			if (dimensionId < 0) {
				LOGGER.warn(Lang.t("realmscore.log.return_player_failed", realmInstance.id, occupant.dimensionId()));
				continue;
			}
			PlayerServer player = occupant.player();
			sendPlayerToDimension(server, player, dimensionId, null);
			PlayerLanding.centerChunkQueue(player);
			RealmPlayerData data = (RealmPlayerData) player;
			if (occupant.hadSaveLocation() && !realmInstance.id.equals(occupant.saveRealmId())) {
				data.realmscore$setSaveLocation(occupant.saveDimensionId(), occupant.saveX(), occupant.saveY(), occupant.saveZ(), occupant.saveRealmId());
			} else {
				data.realmscore$clearSaveLocation();
			}
		}
	}
}
