package realms.core.internal.realm;

import realms.core.internal.storage.RealmFlag;
import realms.core.internal.storage.MetadataTags;
import realms.core.internal.storage.RealmLevelData;
import realms.core.internal.util.Lang;
import net.minecraft.core.world.pos.TilePos;
import net.minecraft.core.world.save.LevelData;
import net.minecraft.server.MinecraftServer;
import com.mojang.nbt.tags.CompoundTag;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import static realms.core.internal.realm.RealmInstanceManager.usesFreshWorld;
import static realms.core.internal.realm.RealmRegistry.REALMS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.createTemporaryDirectory;
import static realms.core.internal.realm.RealmRegistry.loadedServer;
import static realms.core.internal.realm.RealmRegistry.realmIdOfKey;
import static realms.core.internal.realm.RealmRegistry.realmKey;
import static realms.core.internal.realm.RealmRegistry.realmPropertyOfKey;
import static realms.core.internal.realm.RealmRegistry.registry;
import static realms.core.internal.realm.RealmRegistry.saveRegistry;
import static realms.core.internal.realm.RealmRegistry.validateRealmId;
import static realms.core.internal.realm.RealmRegistry.validateTemplateId;
import static realms.core.internal.storage.MetadataTags.DIMENSION_PREFIX;
import static realms.core.internal.storage.MetadataTags.PERSISTENT_PREFIX;
import static realms.core.internal.route.RealmRoutes.loadRegistryRoutes;
import static realms.core.internal.realm.RealmFlags.realmFlag;
import static realms.core.internal.realm.RealmInstanceManager.LOGGER;
import static realms.core.internal.realm.RealmInstanceManager.ensureLoaded;
import static realms.core.internal.realm.RealmInstanceManager.loadRealmDimension;

/** Restores realms from the registry and persists dimension entries. */
public final class RealmRestore {
	private RealmRestore() {
	}

	public static Realm loadPersistentRealm(MinecraftServer server, String realmId) {
		try {
			ensureLoaded(server);
			Realm loaded = REALMS_BY_ID.get(realmId);
			if (loaded != null) {
				return loaded;
			}
			validateRealmId(realmId);
			boolean isBaseRealm = realmId.equals(Realm.BASE_REALM_ID);
			if (!isBaseRealm && !registry.containsKey(realmKey(realmId, "origin"))) {
				return null;
			}

			String realmTemplate = MetadataTags.get(registry, realmKey(realmId, "template"), isBaseRealm ? "DEFAULT" : "");
			if (!realmTemplate.isEmpty() && !realmTemplate.equals("DEFAULT")) {
				validateTemplateId(realmTemplate);
			}
			boolean sharePlayerSaves = realmFlag(realmId, RealmFlag.SHARE_PLAYER_SAVES);
			String origin = RealmDimension.idFromStored(MetadataTags.get(registry, realmKey(realmId, "origin"), RealmDimension.DEFAULT_ORIGIN));
			Realm realmInstance = new Realm(realmId, realmTemplate.isEmpty() ? null : realmTemplate, origin, sharePlayerSaves, false, loadRegistryRoutes(realmId));
			restoreDimensions(realmInstance);
			restoreSeed(realmInstance);
			restoreFlags(realmInstance);
			createTemporaryDirectory(realmId);
			REALMS_BY_ID.put(realmId, realmInstance);
			return realmInstance;
		} catch (IOException | NumberFormatException exception) {
			throw new IllegalStateException(Lang.t("realmscore.error.unable_load_persistent_realm", realmId), exception);
		}
	}

	private static void restoreDimensions(Realm realmInstance) throws IOException {
		String realmId = realmInstance.id;
		forEachRegistryDimension(realmId, (dimensionId, entry) -> {
			realmInstance.getDefinedDimensions().put(dimensionId, entry.base());
			if (entry.source() != null) {
				realmInstance.getDimensionSources().put(dimensionId, entry.source());
			}
			if (entry.worldType() != null) {
				realmInstance.setDimensionWorldType(dimensionId, entry.worldType());
			}
			if (entry.seed() != null) {
				realmInstance.setDimensionSeed(dimensionId, entry.seed());
			}
			if (entry.worldspawn() != null) {
				realmInstance.setWorldspawn(dimensionId, entry.worldspawn());
			}
		});
		String persistentPrefix = realmKey(realmId, PERSISTENT_PREFIX);
		for (String key : MetadataTags.keys(registry)) {
			boolean persistent = key.startsWith(persistentPrefix) && realmId.equals(realmIdOfKey(key)) && Boolean.parseBoolean(MetadataTags.get(registry, key));
			if (persistent) {
				realmInstance.getPersistentDimensions().add(RealmDimension.idFromStored(key.substring(persistentPrefix.length())));
			}
		}
	}

	private static void restoreSeed(Realm realmInstance) throws IOException {
		if (realmInstance.isBase()) {
			return;
		}
		LevelData levelData = usesFreshWorld(realmInstance)
			? RealmLevelData.readLevelData(RealmLevelData.getOwnLevelDataDirectory(realmInstance.id, true).resolve("level.dat"))
			: null;
		realmInstance.setSeed(levelData == null ? ThreadLocalRandom.current().nextLong() : levelData.getRandomSeed());
	}

	private static void restoreFlags(Realm realmInstance) {
		for (RealmFlag flag : RealmFlag.values()) {
			if (flag != RealmFlag.SHARE_PLAYER_SAVES) {
				realmInstance.setFlag(flag, realmFlag(realmInstance.id, flag));
			}
		}
	}

	static CompoundTag dimensionEntry(Realm realmInstance, String dimensionId) {
		CompoundTag entry = new CompoundTag();
		MetadataTags.set(entry, MetadataTags.BASE_KEY, Integer.toString(realmInstance.getBaseDimensionId(dimensionId)));
		String worldType = realmInstance.getDimensionWorldType(dimensionId);
		if (worldType != null) {
			MetadataTags.set(entry, "worldType", worldType);
		}
		Long seed = realmInstance.getDimensionSeed(dimensionId);
		if (seed != null) {
			MetadataTags.set(entry, "seed", Long.toString(seed));
		}
		RealmTarget source = realmInstance.getDimensionSources().get(dimensionId);
		if (source != null) {
			MetadataTags.set(entry, "from", source.realm() + ":" + source.dimension());
		}
		TilePos worldspawn = realmInstance.getWorldspawn(dimensionId);
		if (worldspawn != null) {
			MetadataTags.putWorldspawn(entry, worldspawn);
		}
		return entry;
	}

	static void persistDimension(Realm realmInstance, String dimensionId) throws IOException {
		if (realmInstance.isPersistent()) {
			if (realmInstance.isDimensionPersistent(dimensionId)) {
				realmInstance.setRegistryDimension(dimensionId, dimensionEntry(realmInstance, dimensionId));
			} else {
				MetadataTags.remove(registry, realmInstance.registryKey(DIMENSION_PREFIX + dimensionId));
			}
			saveRegistry();
		}
	}

	/** Whether a dimension of a realm stored in the registry is based on a template, matching {@link Realm#isTemplateBased}. */
	public static boolean isRegistryTemplateBased(String realmId, String dimensionId) {
		String template = MetadataTags.get(registry, realmKey(realmId, "template"), "");
		if (!template.isEmpty() && !template.equals(Realm.BASE_REALM_ID)) {
			return true;
		}
		CompoundTag entry = MetadataTags.getCompound(registry, realmKey(realmId, DIMENSION_PREFIX + dimensionId));
		return entry != null && MetadataTags.get(entry, "from") != null;
	}

	public static Map<String, Integer> loadRegistryDimensions(String realmId) {
		Map<String, Integer> dimensions = new java.util.TreeMap<>();
		forEachRegistryDimension(realmId, (name, entry) -> dimensions.put(name, entry.base()));
		return dimensions;
	}

	private record DimensionEntry(int base, String worldType, Long seed, RealmTarget source, TilePos worldspawn) {
	}

	private interface DimensionVisitor {
		void visit(String name, DimensionEntry entry);
	}

	private static void forEachRegistryDimension(String realmId, DimensionVisitor visitor) {
		String prefix = realmKey(realmId, DIMENSION_PREFIX);
		for (String key : MetadataTags.keys(registry)) {
			if (!key.startsWith(prefix) || !realmId.equals(realmIdOfKey(key))) {
				continue;
			}
			CompoundTag entry = MetadataTags.getCompound(registry, key);
			if (entry == null) {
				throw new IllegalArgumentException(Lang.t("realmscore.error.dimension_entry_not_compound", key));
			}
			int base = RealmDimension.parseBase(MetadataTags.get(entry, MetadataTags.BASE_KEY, ""));
			String seed = MetadataTags.get(entry, "seed");
			String from = MetadataTags.get(entry, "from");
			visitor.visit(key.substring(prefix.length()), new DimensionEntry(base, MetadataTags.get(entry, "worldType"),
				seed == null ? null : Long.parseLong(seed), from == null ? null : RealmTarget.parse(from), MetadataTags.getWorldspawn(entry)));
		}
	}

	public static void loadRealms(MinecraftServer server) {
		if (loadedServer == server) {
			return;
		}
		try {
			ensureLoaded(server);
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.error.unable_load_realms"), exception);
		}
	}

	public static void loadRealms(MinecraftServer server, String worldName) {
		if (loadedServer == server) {
			return;
		}
		try {
			ensureLoaded(server, worldName);
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.error.unable_load_realms_world", worldName), exception);
		}
		loadStartupRealms(server);
	}

	private static void loadStartupRealms(MinecraftServer server) {
		Set<String> names = new java.util.TreeSet<>();
		for (String key : MetadataTags.keys(registry)) {
			if ("loadOnStartup".equals(realmPropertyOfKey(key)) && Boolean.parseBoolean(MetadataTags.get(registry, key))) {
				names.add(realmIdOfKey(key));
			}
		}
		for (String name : names) {
			try {
				Realm realm = loadPersistentRealm(server, name);
				if (realm != null && realm.shouldLoadOnStartup()) {
					loadRealmDimension(server, name, realm.originDimensionId);
					LOGGER.info(Lang.t("realmscore.log.startup_loaded", name));
				}
			} catch (RuntimeException exception) {
				LOGGER.warn(Lang.t("realmscore.log.startup_load_failed", name, exception.getMessage()));
			}
		}
	}
}
