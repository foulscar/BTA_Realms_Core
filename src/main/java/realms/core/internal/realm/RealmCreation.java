package realms.core.internal.realm;

import realms.core.internal.storage.RealmFlag;
import java.util.Arrays;
import realms.core.internal.storage.RealmLevelData;
import realms.core.internal.route.RouteTarget;
import realms.core.internal.template.RealmTemplate;
import realms.core.internal.template.RealmTemplateManager;
import realms.core.internal.util.Lang;
import net.minecraft.core.data.registry.Registries;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.chunk.ChunkCoordinates;
import net.minecraft.core.world.pos.TilePos;
import net.minecraft.core.world.save.LevelData;
import net.minecraft.core.world.biome.Biome;
import net.minecraft.core.world.settings.SettingNodesValues;
import net.minecraft.core.world.settings.WorldConfiguration;
import net.minecraft.core.world.settings.WorldSettingNodes;
import net.minecraft.core.world.type.WorldType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.WorldServer;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import static realms.core.internal.realm.RealmInstanceManager.usesFreshWorld;
import static realms.core.internal.realm.RealmRestore.dimensionEntry;
import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.REALMS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.createTemporaryDirectory;
import static realms.core.internal.realm.RealmRegistry.clearRealmRegistry;
import static realms.core.internal.realm.RealmRegistry.generateRealmId;
import static realms.core.internal.realm.RealmRegistry.getPersistentWorldDirectory;
import static realms.core.internal.realm.RealmRegistry.isRealmDimension;
import static realms.core.internal.realm.RealmRegistry.realmExists;
import static realms.core.internal.realm.RealmRegistry.saveRegistry;
import static realms.core.internal.realm.RealmRegistry.setRealmDimension;
import static realms.core.internal.realm.RealmRegistry.setRealmProperty;
import static realms.core.internal.realm.RealmRegistry.validateRealmId;
import static realms.core.internal.storage.MetadataTags.PERSISTENT_PREFIX;
import static realms.core.internal.route.RealmRoutes.renameRouteTarget;
import static realms.core.internal.route.RealmRoutes.saveRoutes;
import static realms.core.internal.realm.RealmDimensions.allocateRuntimeId;
import static realms.core.internal.realm.RealmDimensions.createConfiguration;
import static realms.core.internal.realm.RealmDimensions.registerWorld;
import static realms.core.internal.realm.RealmDimensions.requireWorldType;
import static realms.core.internal.realm.PersonalRealms.RESERVED_PREFIX;
import static realms.core.internal.realm.PersonalRealms.isPersonalRealm;
import static realms.core.internal.realm.RealmReset.refreshTemplateWorldspawn;
import static realms.core.internal.realm.RealmFlags.setDimensionPersistent;
import static realms.core.internal.realm.RealmInstanceManager.LOGGER;
import static realms.core.internal.realm.RealmInstanceManager.ensureLoaded;
import static realms.core.internal.realm.RealmInstanceManager.requirePersistentRealm;
import static realms.core.internal.realm.RealmRestore.persistDimension;
import static realms.core.internal.realm.RealmUnloading.discardIfEmpty;
import static realms.core.internal.realm.RealmUnloading.discardRealm;
import static realms.core.internal.realm.RealmUnloading.removeDimension;

/** Creates realms and their dimensions. */
public final class RealmCreation {
	private RealmCreation() {
	}

	public static Realm createRealm(MinecraftServer server, String realmTemplateId) throws IOException {
		return createRealm(server, null, realmTemplateId, false, null);
	}

	public static Realm createRealm(MinecraftServer server, String realmId, String realmTemplateId) throws IOException {
		return createRealm(server, realmId, realmTemplateId, false, null);
	}

	public static Realm createRealm(MinecraftServer server, String requestedId, String realmTemplateId, boolean templateEdit, String originOverride) throws IOException {
		return createRealm(server, requestedId, realmTemplateId, templateEdit, originOverride, false);
	}

	public static boolean canRestoreRealm(String realmId) {
		return !isPersonalRealm(realmId) || RealmSettings.personalRealmsEnabled();
	}

	static Realm createRealm(MinecraftServer server, String requestedId, String realmTemplateId, boolean templateEdit, String originOverride, boolean personal) throws IOException {
		ensureLoaded(server);
		if (realmTemplateId == null) {
			realmTemplateId = "DEFAULT";
		}
		RealmTemplateManager.requireTemplate(realmTemplateId);
		RealmTemplate template = RealmTemplate.load(realmTemplateId);
		Set<String> persistentDimensions = templateEdit ? Set.of() : template.persistentDimensions();
		boolean sharePlayerSaves = template.flag(RealmFlag.SHARE_PLAYER_SAVES);
		Map<String, Integer> definedDimensions = template.dimensions();
		String origin = originOverride != null ? RealmDimension.idFromStored(originOverride) : template.origin();
		if (!RealmDimension.DEFAULT_DIMENSIONS.containsKey(origin) && !definedDimensions.containsKey(origin) && RealmDimension.modDimensionId(origin) == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.template_no_dimension", realmTemplateId, origin));
		}

		String name;
		if (requestedId == null || requestedId.isBlank()) {
			name = generateRealmId(templateEdit ? realmTemplateId + "_edit" : realmTemplateId);
		} else {
			validateRealmId(requestedId);
			if (realmExists(requestedId) || Files.exists(getPersistentWorldDirectory(requestedId))) {
				throw new IllegalArgumentException(Lang.t("realmscore.error.realm_exists", requestedId));
			}
			name = requestedId;
		}

		if (!personal && name.toLowerCase(Locale.ROOT).startsWith(RESERVED_PREFIX)) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_name_reserved_prefix", RESERVED_PREFIX));
		}

		Map<Integer, RouteTarget> routes = new HashMap<>();
		for (Map.Entry<Integer, RouteTarget> route : template.routes().entrySet()) {
			routes.put(route.getKey(), renameRouteTarget(route.getValue(), realmTemplateId, name));
		}
		Realm realmInstance = new Realm(name, realmTemplateId, origin, sharePlayerSaves, templateEdit, routes);
		if (!realmInstance.isBase()) {
			realmInstance.setSeed(ThreadLocalRandom.current().nextLong());
		}
		for (RealmFlag flag : RealmFlag.values()) {
			realmInstance.setFlag(flag, template.flag(flag));
		}
		realmInstance.getDefinedDimensions().putAll(definedDimensions);
		for (String dimensionId : definedDimensions.keySet()) {
			TilePos templateWorldspawn = template.worldspawn(dimensionId);
			if (templateWorldspawn != null) {
				realmInstance.setWorldspawn(dimensionId, templateWorldspawn);
			}
		}
		template.dimensionWorldTypes().forEach(realmInstance::setDimensionWorldType);
		realmInstance.getPersistentDimensions().addAll(persistentDimensions);
		boolean persistent = realmInstance.isPersistent();
		createTemporaryDirectory(name);
		REALMS_BY_ID.put(name, realmInstance);

		try {
			if (persistent) {
				registerRealm(realmInstance);
			}

			LOGGER.info(Lang.t(persistent ? "realmscore.log.created_realm_persistent" : "realmscore.log.created_realm_temporary", name, realmTemplateId, origin));
			return realmInstance;
		} catch (RuntimeException | IOException exception) {
			discardRealm(server, realmInstance);
			if (persistent) {
				rollbackRegistry(name, exception);
			}
			throw exception;
		}
	}

	static void registerRealm(Realm realmInstance) throws IOException {
		String name = realmInstance.id;
		String template = realmInstance.realmTemplateId;
		if (usesFreshWorld(realmInstance)
			&& !Files.exists(RealmLevelData.getOwnLevelDataDirectory(name, true).resolve("level.dat"))) {
			RealmLevelData.createFreshWorld(RealmLevelData.getOwnLevelDataDirectory(name, true), realmInstance.getSeed());
		}
		setRealmProperty(name, "template", template == null ? "" : template);
		setRealmProperty(name, "origin", RealmDimension.storedId(realmInstance.originDimensionId));
		Arrays.stream(RealmFlag.values()).forEach(flag -> setRealmProperty(name, flag.key(), Boolean.toString(realmInstance.storedFlag(flag))));
		realmInstance.getDefinedDimensions().keySet().stream().filter(realmInstance::isDimensionPersistent).forEach(dimensionId ->
			setRealmDimension(name, dimensionId, dimensionEntry(realmInstance, dimensionId)));
		realmInstance.getPersistentDimensions().forEach(dimensionId -> setRealmProperty(name, PERSISTENT_PREFIX + RealmDimension.storedId(dimensionId), Boolean.TRUE.toString()));
		saveRoutes(realmInstance);
		saveRegistry();
	}

	static RealmDimension createDimension(MinecraftServer server, Realm realmInstance, String dimensionId) throws IOException {
		Integer base = realmInstance.getBaseDimensionId(dimensionId);
		if (base == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_no_dimension", realmInstance.id, dimensionId));
		}
		int parentDimensionId = base;
		WorldServer parentWorld = server.getDimensionWorld(parentDimensionId);
		if (parentWorld == null || isRealmDimension(parentDimensionId)) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.base_dimension_missing", parentDimensionId));
		}
		int id = allocateRuntimeId(Dimension.getDimensionList());
		Dimension parentDimension = parentWorld.dimension;
		String chosenName = realmInstance.getDimensionWorldType(dimensionId);
		WorldType chosenWorldType = chosenName == null ? null : Registries.WORLD_TYPES.getItem(chosenName);
		if (chosenName != null && chosenWorldType == null) {
			LOGGER.warn(Lang.t("realmscore.log.world_type_unregistered", chosenName, dimensionId, realmInstance.id));
		}
		Dimension dimension = new Dimension(
			"realmscore." + realmInstance.id + "." + dimensionId,
			parentDimension.homeDim,
			parentDimension.worldScale,
			parentDimension.portalBlock,
			chosenWorldType != null ? chosenWorldType : parentDimension.defaultWorldType
		);
		dimension.id = id;
		RealmDimension realmDimension = new RealmDimension(realmInstance, dimensionId, id, parentDimensionId);
		realmInstance.addDimension(realmDimension);
		DIMENSIONS_BY_ID.put(id, realmDimension);

		try {
			if (realmDimension.isPersistent()) {
				Files.createDirectories(realmInstance.persistentDimensionDirectory(dimensionId));
			}
			Dimension.registerDimension(id, dimension);
			Long ownSeed = realmInstance.getDimensionSeed(dimensionId);
			long seed = ownSeed != null ? ownSeed : resolveDimensionSeed(parentWorld, realmInstance, dimensionId);
			realmDimension.seed = seed;
			WorldConfiguration configuration = createConfiguration(parentWorld, seed, dimension, realmInstance.id, chosenWorldType);
			WorldServer world = new WorldServer(parentWorld, configuration, dimension);
			TilePos worldspawn = realmInstance.getWorldspawn(dimensionId);
			if (worldspawn != null) {
				world.setSpawnPoint(new ChunkCoordinates(worldspawn.x, worldspawn.y, worldspawn.z));
			} else {
				findSpawnPoint(world);
			}
			world.dontSave = !realmDimension.isPersistent() && !realmInstance.templateEdit;
			registerWorld(server, world, parentDimensionId);
			realmDimension.attachWorld(world);
			if (worldspawn == null) {
				realmInstance.setWorldspawn(dimensionId, world.getSpawnPoint());
				persistDimension(realmInstance, dimensionId);
			}
			LOGGER.info(Lang.t("realmscore.log.created_dimension", dimensionId, realmInstance.id, id));
			return realmDimension;
		} catch (RuntimeException | IOException exception) {
			removeDimension(server, realmDimension);
			throw exception;
		}
	}

	private static void findSpawnPoint(WorldServer world) {
		SettingNodesValues settings = world.getDimensionData().getDimensionSettings();
		Biome startingBiome = settings.getNodeValueOr(WorldSettingNodes.STARTING_BIOME_ENABLED, false)
				? settings.getNodeValueOr(WorldSettingNodes.STARTING_BIOME_VALUE, null)
				: null;
		world.findingSpawnPoint = true;
		try {
			world.getWorldType().getInitialSpawnLocation(world, startingBiome);
		} finally {
			world.findingSpawnPoint = false;
		}
	}

	static void rollbackRegistry(String name, Exception cause) {
		clearRealmRegistry(name);
		try {
			saveRegistry();
		} catch (IOException saveException) {
			cause.addSuppressed(saveException);
		}
	}

	private static long resolveDimensionSeed(WorldServer parentWorld, Realm realmInstance, String dimensionId) throws IOException {
		if (realmInstance.isBase()) {
			return parentWorld.getLevelData().getRandomSeed();
		}
		RealmTarget source = realmInstance.getDimensionSource(dimensionId);
		Long templateSeed = source.realm() == null ? null : RealmTemplate.load(source.realm()).dimensionSeed(source.dimension());
		if (templateSeed != null) {
			return templateSeed;
		}
		if (usesFreshWorld(realmInstance)) {
			return realmInstance.getSeed();
		}
		LevelData levelData = RealmLevelData.readLevelData(RealmTemplateManager.getRealmTemplateWorldDirectory(realmInstance.realmTemplateId).resolve("level.dat"));
		return levelData == null ? realmInstance.getSeed() : levelData.getRandomSeed();
	}

	public static String addRealmDimension(MinecraftServer server, String realmId, String dimensionId, int baseDimensionId, String worldType, RealmTarget source) throws IOException {
		Realm realmInstance = requirePersistentRealm(server, realmId);
		try {
			RealmDimension.validateDimensionId(dimensionId);
			String name = dimensionId;
			if (realmInstance.getBaseDimensionId(name) != null) {
				if (source == null) {
					throw new IllegalArgumentException(Lang.t("realmscore.error.realm_already_has_dimension", realmId, dimensionId));
				}
				for (int suffix = 1; realmInstance.getBaseDimensionId(name) != null; suffix++) {
					name = dimensionId + "_" + suffix;
				}
			}
			if (worldType != null) {
				if (realmInstance.isTemplateBased(name)) {
					throw new IllegalArgumentException(Lang.t("realmscore.error.dimension_from_template", name));
				}
				requireWorldType(worldType);
			}
			realmInstance.getDefinedDimensions().put(name, baseDimensionId);
			if (source != null) {
				realmInstance.getDimensionSources().put(name, source);
				refreshTemplateWorldspawn(realmInstance, name);
			}

			String chosenWorldType = worldType != null || source == null ? worldType
				: RealmTemplate.load(source.realm()).dimensionWorldTypes().get(source.dimension());
			if (chosenWorldType != null) {
				realmInstance.setDimensionWorldType(name, chosenWorldType);
			}
			if (!realmInstance.isTemplateBased(name)) {
				realmInstance.setDimensionSeed(name, ThreadLocalRandom.current().nextLong());
			}
			if (realmInstance.isPersistent()) {
				setDimensionPersistent(realmInstance, name, true);
			}
			return name;
		} finally {
			discardIfEmpty(server, realmInstance);
		}
	}
}
