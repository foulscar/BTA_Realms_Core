package realms.core.internal.realm;

import static realms.core.internal.realm.PersonalRealms.OWNER_PROPERTY;
import static realms.core.internal.realm.PersonalRealms.isPersonalRealm;
import realms.core.internal.storage.MetadataTags;
import realms.core.internal.util.Lang;
import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.world.Dimension;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.WorldServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static realms.core.internal.storage.MetadataTags.DIMENSION_PREFIX;

public final class RealmRegistry {
	private RealmRegistry() {
	}

	public static final String WORLD_METADATA_FILE = "realm.dat";
	static final String REALM_ID_KEY = "realm.id";
	static final String REALM_TYPE_KEY = "realm.type";
	static final Set<Path> SKIPPED_WORLD_DIRECTORIES = new HashSet<>();

	public static final Map<String, Realm> REALMS_BY_ID = new HashMap<>();

	public static final Map<Integer, RealmDimension> DIMENSIONS_BY_ID = new HashMap<>();

	public static MinecraftServer loadedServer;
	public static RealmPaths paths;

	public static CompoundTag registry;

	public static Realm getRealm(String realmId) {
		return REALMS_BY_ID.get(realmId);
	}

	public static int getRuntimeDimensionId(String realmId, String dimensionId) {
		Realm realm = requireRealm(realmId);
		if (realm.isServerDimension(dimensionId)) {
			return realm.getBaseDimensionId(dimensionId);
		}
		RealmDimension dimension = realm.getDimension(dimensionId);
		if (dimension == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_no_loaded_dimension", realmId, dimensionId));
		}
		return dimension.runtimeDimensionId;
	}

	public static String getRealmId(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		return dimension == null ? null : dimension.realm.id;
	}

	public static String getDimensionId(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		return dimension == null ? null : dimension.id;
	}

	public static int getRuntimeDimensionIdIfLoaded(String realmId, String dimensionId) {
		Realm realmInstance = REALMS_BY_ID.get(realmId);
		if (realmInstance != null && realmInstance.isServerDimension(dimensionId)) {
			int serverId = realmInstance.getBaseDimensionId(dimensionId);
			return Dimension.getDimensionList().containsKey(serverId) ? serverId : -1;
		}
		RealmDimension dimension = realmInstance == null ? null : realmInstance.getDimension(dimensionId);
		return dimension == null || dimension.getWorld() == null ? -1 : dimension.runtimeDimensionId;
	}

	public static Realm requireRealm(String realmId) {
		Realm realmInstance = REALMS_BY_ID.get(realmId);
		if (realmInstance == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.unknown_realm", realmId));
		}
		return realmInstance;
	}

	public static int getClientDimensionId(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		return dimension == null ? runtimeDimensionId : dimension.parentDimensionId;
	}

	public static boolean isRealmDimension(int runtimeDimensionId) {
		return DIMENSIONS_BY_ID.containsKey(runtimeDimensionId);
	}

	public static Long getRealmDimensionSeed(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		return dimension == null ? null : dimension.seed;
	}

	public static WorldServer getLoadedRealmWorld(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		return dimension == null ? null : dimension.getWorld();
	}

	public static boolean isPersistentDimension(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		return dimension == null || dimension.isPersistent();
	}

	static void clearRealmRegistry(String realmId) {
		for (String key : new ArrayList<>(MetadataTags.keys(registry))) {
			if (realmId.equals(realmIdOfKey(key))) {
				MetadataTags.remove(registry, key);
			}
		}
	}

	public static Path getPersistentWorldDirectory(String realmId) {
		validateRealmId(realmId);
		if (realmId.equals(Realm.BASE_REALM_ID)) {
			return paths.baseWorld();
		}
		if (isPersonalRealm(realmId)) {
			return paths.personal().resolve(personalFolderName(realmId));
		}
		return paths.persistent().resolve(realmId);
	}

	private static String personalFolderName(String realmId) {
		String owner = MetadataTags.get(registry, realmKey(realmId, OWNER_PROPERTY));
		if (owner == null) {
			throw new IllegalStateException(Lang.t("realmscore.error.personal_no_owner", realmId));
		}
		return owner;
	}

	static final String DIMENSIONS_DIRECTORY = "dimensions";

	public static Path getDimensionDirectory(Path realmDirectory, String dimensionId) {
		return realmDirectory.resolve(DIMENSIONS_DIRECTORY).resolve(RealmDimension.storedId(dimensionId));
	}

	public static void createTemporaryDirectory(String realmId) throws IOException {
		Files.createDirectories(paths.temporary().resolve(realmId));
	}

	public static void deleteRecursively(Path root) throws IOException {
		if (!Files.exists(root)) {
			return;
		}
		try (Stream<Path> walk = Files.walk(root)) {
			for (Path path : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
				Files.delete(path);
			}
		}
	}

	public static String realmKey(String realmId, String property) {
		return "realm." + realmId + "." + property;
	}

	public static String routeKey(String realmId, int requestedDimensionId) {
		return realmKey(realmId, MetadataTags.ROUTE_PREFIX + requestedDimensionId);
	}

	public static boolean realmExists(String realmId) {
		return REALMS_BY_ID.containsKey(realmId) || registry.containsKey(realmKey(realmId, "origin"));
	}

	public static List<String> listLoadedRealmIds() {
		return REALMS_BY_ID.keySet().stream().sorted().toList();
	}

	public static List<String> listRealmIds() {
		Set<String> names = new TreeSet<>(REALMS_BY_ID.keySet());
		for (String key : MetadataTags.keys(registry)) {
			if ("origin".equals(realmPropertyOfKey(key))) {
				names.add(realmIdOfKey(key));
			}
		}
		return new ArrayList<>(names);
	}

	private static final Pattern REALM_KEY = Pattern.compile(
		"realm\\.(.+?)\\.(id|type|persistent\\.[A-Za-z0-9._-]+|template|origin|sharePlayerSaves|unloadWhenIdle|loadOnStartup|respawnInRealm|savePlayerCoords|owner|route\\.-?\\d+|dimension\\.[A-Za-z0-9._-]+)");

	public static String realmIdOfKey(String key) {
		Matcher matcher = REALM_KEY.matcher(key);
		return matcher.matches() ? matcher.group(1) : null;
	}

	static String realmPropertyOfKey(String key) {
		Matcher matcher = REALM_KEY.matcher(key);
		return matcher.matches() ? matcher.group(2) : null;
	}

	static String generateRealmId(String baseId) {
		String base = baseId == null ? "realm" : baseId.replaceAll("[^A-Za-z0-9._-]", "_");
		if (!realmExists(base) && !Files.exists(paths.persistent().resolve(base))) {
			return base;
		}
		for (int suffix = 1; ; suffix++) {
			String candidate = base + "_" + suffix;
			if (!realmExists(candidate) && !Files.exists(paths.persistent().resolve(candidate))) {
				return candidate;
			}
		}
	}

	public static void validateTemplateId(String name) {
		if (name == null || !name.matches("[A-Za-z0-9._-]+") || name.equals(".") || name.equals("..")) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.template_name_invalid"));
		}
	}

	public static void validateRealmId(String realmId) {
		if (realmId == null || !realmId.matches("[A-Za-z0-9._-]+") || realmId.matches("\\.+")) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_name_invalid"));
		}
	}

	static void setRealmProperty(String realmId, String property, String value) {
		MetadataTags.set(registry, realmKey(realmId, property), value);
	}

	static void setRealmDimension(String realmId, String dimensionId, CompoundTag entry) {
		registry.put(realmKey(realmId, DIMENSION_PREFIX + dimensionId), entry);
	}

	static Path getEditChunkDirectory(String realmId, String dimensionId) {
		return getDimensionDirectory(paths.temporary().resolve(realmId), dimensionId);
	}

	private static String realmTypeOf(String realmId) {
		String template = MetadataTags.get(registry, realmKey(realmId, "template"), "");
		return template.isEmpty() || template.equals(Realm.BASE_REALM_ID) ? "instance_DEFAULT" : "instance";
	}

	public static void saveRegistry() throws IOException {
		MetadataTags.putIfAbsent(registry, realmKey(Realm.BASE_REALM_ID, "origin"), RealmDimension.DEFAULT_ORIGIN);
		Map<String, CompoundTag> metadataByWorld = new HashMap<>();
		for (String key : MetadataTags.keys(registry)) {
			String keyRealm = realmIdOfKey(key);
			if (keyRealm == null) {
				continue;
			}
			MetadataTags.copy(metadataByWorld.computeIfAbsent(keyRealm, ignored -> new CompoundTag()), realmPropertyOfKey(key), registry, key);
		}
		Set<Path> worldDirectories = new HashSet<>();
		for (Map.Entry<String, CompoundTag> entry : metadataByWorld.entrySet()) {
			CompoundTag metadata = entry.getValue();
			MetadataTags.set(metadata, REALM_ID_KEY, entry.getKey());
			MetadataTags.set(metadata, REALM_TYPE_KEY, realmTypeOf(entry.getKey()));
			Path worldDirectory = getPersistentWorldDirectory(entry.getKey());
			worldDirectories.add(worldDirectory);
			Files.createDirectories(worldDirectory);
			MetadataTags.write(worldDirectory.resolve(WORLD_METADATA_FILE), metadata);
		}
		for (Path root : List.of(paths.persistent(), paths.personal())) {
			try (Stream<Path> worlds = Files.list(root)) {
				for (Path worldDirectory : worlds.filter(Files::isDirectory).toList()) {
					if (!worldDirectory.equals(paths.baseWorld()) && !worldDirectories.contains(worldDirectory) && !SKIPPED_WORLD_DIRECTORIES.contains(worldDirectory)) {
						Files.deleteIfExists(worldDirectory.resolve(WORLD_METADATA_FILE));
					}
				}
			}
		}
	}
}
