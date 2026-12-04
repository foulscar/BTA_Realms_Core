package realms.core.internal.template;

import realms.core.internal.storage.RealmFlag;
import static realms.core.internal.realm.RealmRegistry.deleteRecursively;
import static realms.core.internal.realm.RealmRegistry.paths;
import realms.core.internal.storage.MetadataTags;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.realm.RealmSettings;
import realms.core.internal.route.RouteTarget;
import realms.core.internal.storage.RealmLevelData;
import realms.core.internal.util.Lang;
import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.world.ProgressListener;
import net.minecraft.core.world.pos.TilePos;
import net.minecraft.core.world.save.mcregion.RegionFileCache;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

import static realms.core.internal.storage.MetadataTags.DIMENSION_PREFIX;
import static realms.core.internal.storage.MetadataTags.PERSISTENT_PREFIX;
import static realms.core.internal.storage.MetadataTags.ROUTE_PREFIX;
import static realms.core.internal.storage.MetadataTags.SEED_PREFIX;
import static realms.core.internal.storage.MetadataTags.WORLD_TYPE_PREFIX;
import static realms.core.internal.realm.RealmRegistry.getDimensionDirectory;
import static realms.core.internal.realm.RealmRegistry.validateTemplateId;

public final class RealmTemplateManager {
	static final String TEMPLATE_METADATA_FILE = "template.dat";
	public static final String DEFAULT_TEMPLATE = "DEFAULT";
	static final String ORIGIN_KEY = "origin";
	public static final String FLAG_KEYS = String.join(", ", RealmFlag.KEYS) + ", origin or persistent.<dimension>";
	private static final java.util.regex.Pattern REGION_FILE = java.util.regex.Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mcr");
	private static final String PENDING_DIRECTORY = "pending_templates";
	/** Templates created but not yet saved; their working copy lives in temporary space, not in the templates folder. */
	private static final Set<String> PENDING_TEMPLATES = ConcurrentHashMap.newKeySet();

	private RealmTemplateManager() {
	}

	public static boolean isLoadableTemplate(String realmTemplateId) {
		if (realmTemplateId.equals(DEFAULT_TEMPLATE)) {
			return true;
		}
		if (!Files.isDirectory(getRealmTemplateWorldDirectory(realmTemplateId))) {
			return false;
		}
		try {
			return realmTemplateId.equals(MetadataTags.get(loadTemplateMetadata(realmTemplateId), "template.id", realmTemplateId));
		} catch (IOException exception) {
			return false;
		}
	}

	public static void requireTemplate(String realmTemplateId) throws IOException {
		validateTemplateId(realmTemplateId);
		if (!isLoadableTemplate(realmTemplateId)) {
			throw new IOException(Lang.t("realmscore.template.unknown", realmTemplateId));
		}
	}

	public static boolean templateExists(String realmTemplateId) {
		validateTemplateId(realmTemplateId);
		return isLoadableTemplate(realmTemplateId);
	}

	public static List<String> listTemplates() throws IOException {
		List<String> names = new ArrayList<>();
		names.add(DEFAULT_TEMPLATE);
		try (var stream = Files.list(paths.templates())) {
			stream.filter(Files::isDirectory).map(path -> path.getFileName().toString()).filter(name -> !name.equals(DEFAULT_TEMPLATE) && isLoadableTemplate(name)).sorted().forEach(names::add);
		}
		return names;
	}

	public static void createTemplate(String templateId, String sourceId) throws IOException {
		validateTemplateId(templateId);
		if (templateId.equals(DEFAULT_TEMPLATE)) {
			throw new IOException(Lang.t("realmscore.template.default_exists"));
		}
		if (PENDING_TEMPLATES.contains(templateId) || Files.exists(paths.templates().resolve(templateId))) {
			throw new IOException(Lang.t("realmscore.template.already_exists", templateId));
		}
		if (sourceId != null) {
			requireTemplate(sourceId);
			RealmTemplate.load(sourceId);
		}
		Path target = pendingDirectory(templateId);
		deleteRecursively(target);
		Files.createDirectories(target.getParent());
		PENDING_TEMPLATES.add(templateId);
		try {
			if (sourceId == null) {
				RealmLevelData.createFreshWorld(target);
				writeMetadata(target, defaultMetadata());
				return;
			}
			copyTree(getRealmTemplateWorldDirectory(sourceId), target);
			if (!Files.exists(target.resolve(TEMPLATE_METADATA_FILE))) {
				writeMetadata(target, defaultMetadata());
			}
			reseedCopy(templateId);
		} catch (IOException | RuntimeException exception) {
			try {
				discardPendingTemplate(templateId);
			} catch (IOException cleanup) {
				exception.addSuppressed(cleanup);
			}
			throw exception;
		}
	}

	private static Path pendingDirectory(String realmTemplateId) {
		return paths.temporary().resolve(PENDING_DIRECTORY).resolve(realmTemplateId);
	}

	/** Writes an unsaved template to the templates folder. Only the first save creates that folder. */
	public static void publishTemplate(String realmTemplateId) throws IOException {
		if (!PENDING_TEMPLATES.contains(realmTemplateId)) {
			return;
		}
		Path target = paths.templates().resolve(realmTemplateId);
		try {
			copyTree(pendingDirectory(realmTemplateId), target);
		} catch (IOException exception) {
			try {
				deleteRecursively(target);
			} catch (IOException cleanup) {
				exception.addSuppressed(cleanup);
			}
			throw exception;
		}
		PENDING_TEMPLATES.remove(realmTemplateId);
	}

	/** Drops an unsaved template when its edit realm closes. A saved template only loses its temporary copy. */
	public static void discardPendingTemplate(String realmTemplateId) throws IOException {
		PENDING_TEMPLATES.remove(realmTemplateId);
		deleteRecursively(pendingDirectory(realmTemplateId));
	}

	private static void reseedCopy(String templateId) throws IOException {
		Path directory = getRealmTemplateWorldDirectory(templateId);
		Files.deleteIfExists(directory.resolve("level.dat"));
		RealmLevelData.createFreshWorld(directory);
		editMetadata(templateId, metadata -> {
			for (String key : List.copyOf(MetadataTags.keys(metadata))) {
				if (key.startsWith(SEED_PREFIX)) {
					MetadataTags.set(metadata, key, newSeed());
				}
			}
		});
	}

	private static CompoundTag defaultMetadata() throws IOException {
		CompoundTag metadata = new CompoundTag();
		MetadataTags.set(metadata, "sharePlayerSaves", Boolean.toString(RealmSettings.get(RealmSettings.DEFAULT_SHARE_PLAYER_SAVES)));
		MetadataTags.set(metadata, "unloadWhenIdle", Boolean.toString(RealmSettings.get(RealmSettings.DEFAULT_UNLOAD_WHEN_IDLE)));
		MetadataTags.set(metadata, "respawnInRealm", Boolean.toString(RealmSettings.get(RealmSettings.DEFAULT_RESPAWN_IN_REALM)));
		MetadataTags.set(metadata, "savePlayerCoords", Boolean.toString(RealmSettings.get(RealmSettings.DEFAULT_SAVE_PLAYER_COORDS)));
		MetadataTags.set(metadata, ORIGIN_KEY, RealmDimension.DEFAULT_ORIGIN);
		return metadata;
	}

	public static void writeMetadata(Path templateDirectory, CompoundTag metadata) throws IOException {
		Files.createDirectories(templateDirectory);
		String templateId = templateDirectory.getFileName().toString();
		CompoundTag written = new CompoundTag();
		MetadataTags.putAll(written, metadata);
		MetadataTags.set(written, "template.id", templateId);
		MetadataTags.set(written, "template.type", templateId.equals(DEFAULT_TEMPLATE) ? "template_DEFAULT" : "template");
		MetadataTags.write(templateDirectory.resolve(TEMPLATE_METADATA_FILE), written);
	}

	public static Path getRealmTemplateWorldDirectory(String realmTemplateId) {
		if (realmTemplateId == null) {
			return null;
		}
		if (PENDING_TEMPLATES.contains(realmTemplateId)) {
			return pendingDirectory(realmTemplateId);
		}
		return paths.templates().resolve(realmTemplateId);
	}

	public static CompoundTag loadTemplateMetadata(String realmTemplateId) throws IOException {
		Path directory = getRealmTemplateWorldDirectory(realmTemplateId);
		if (directory == null) {
			return new CompoundTag();
		}
		return MetadataTags.read(directory.resolve(TEMPLATE_METADATA_FILE));
	}

	public static void setMetadata(String realmTemplateId, String key, String value) throws IOException {
		requireTemplate(realmTemplateId);
		RealmFlag flag = RealmFlag.of(key);
		if (realmTemplateId.equals(DEFAULT_TEMPLATE) && flag != null) {
			throw new IOException(Lang.t("realmscore.error.default_flags_fixed", key, flag.templateDefault()));
		}
		CompoundTag metadata = loadTemplateMetadata(realmTemplateId);
		RealmTemplate template = new RealmTemplate(realmTemplateId, metadata);
		String storedKey = key;
		String storedValue = value;
		RouteTarget route = null;
		if (key.startsWith(PERSISTENT_PREFIX)) {
			String dimensionId = RealmDimension.idFromStored(key.substring(PERSISTENT_PREFIX.length()));
			requireDimension(template, dimensionId, dimensionId);
			requireBoolean(key, value);
			storedKey = PERSISTENT_PREFIX + RealmDimension.storedId(dimensionId);
		} else if (flag != null) {
			requireBoolean(key, value);
			if (flag == RealmFlag.SAVE_PLAYER_COORDS && value.equals("false") && !template.flag(RealmFlag.SHARE_PLAYER_SAVES)) {
				throw new IOException(Lang.t("realmscore.error.save_player_coords_requires_share"));
			}
		} else if (key.equals(ORIGIN_KEY)) {
			String origin = RealmDimension.idFromStored(value);
			requireDimension(template, origin, value);
			storedValue = RealmDimension.storedId(origin);
		} else if (key.startsWith(ROUTE_PREFIX)) {
			try {
				Integer.parseInt(key.substring(ROUTE_PREFIX.length()));
				route = RouteTarget.parse(value);
			} catch (IllegalArgumentException exception) {
				throw new IOException(Lang.t("realmscore.error.invalid_route", key, exception.getMessage()), exception);
			}
		} else {
			throw new IOException(Lang.t("realmscore.error.unknown_template_key", key, FLAG_KEYS));
		}
		if (key.startsWith(ROUTE_PREFIX)) {
			MetadataTags.setRoute(metadata, key, route);
		} else {
			MetadataTags.set(metadata, storedKey, storedValue);
		}
		requireLoadOnStartup(Lang.t("realmscore.word.owner_template", realmTemplateId), readFlag(metadata, RealmFlag.LOAD_ON_STARTUP.key(), RealmFlag.LOAD_ON_STARTUP.templateDefault()),
			readFlag(metadata, RealmFlag.UNLOAD_WHEN_IDLE.key(), RealmFlag.UNLOAD_WHEN_IDLE.templateDefault()), !template.persistentDimensions().isEmpty());
		writeMetadata(getRealmTemplateWorldDirectory(realmTemplateId), metadata);
	}

	private static void requireBoolean(String key, String value) throws IOException {
		if (!value.equals("true") && !value.equals("false")) {
			throw new IOException(Lang.t("realmscore.error.must_be_boolean", key));
		}
	}

	private static void requireDimension(RealmTemplate template, String dimensionId, String shown) throws IOException {
		if (template.dimensionBase(dimensionId) == null) {
			throw new IOException(Lang.t("realmscore.error.template_no_dimension_quoted", template.id(), shown));
		}
	}

	@FunctionalInterface
	private interface MetadataEdit {
		void apply(CompoundTag metadata) throws IOException;
	}

	private static void editMetadata(String realmTemplateId, MetadataEdit edit) throws IOException {
		CompoundTag metadata = loadTemplateMetadata(realmTemplateId);
		edit.apply(metadata);
		writeMetadata(getRealmTemplateWorldDirectory(realmTemplateId), metadata);
	}

	private static void copyTree(Path source, Path target) throws IOException {
		try (Stream<Path> walk = Files.walk(source)) {
			for (Path path : walk.toList()) {
				Path destination = target.resolve(source.relativize(path).toString());
				if (Files.isDirectory(path)) {
					Files.createDirectories(destination);
				} else {
					Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}

	private static String newSeed() {
		return Long.toString(ThreadLocalRandom.current().nextLong());
	}

	public static void requireLoadOnStartup(String owner, boolean loadOnStartup, boolean unloadWhenIdle, boolean persistent) {
		if (!loadOnStartup) {
			return;
		}
		if (!persistent) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.load_on_startup_needs_persistent", owner));
		}
		if (unloadWhenIdle) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.load_on_startup_needs_keep", owner));
		}
	}

	public static void addDimension(String realmTemplateId, String dimensionId, int baseDimensionId, String worldType) throws IOException {
		requireTemplate(realmTemplateId);
		RealmDimension.validateDimensionId(dimensionId);
		editMetadata(realmTemplateId, metadata -> {
			if (RealmDimension.DEFAULT_DIMENSIONS.containsKey(dimensionId) || metadata.containsKey(DIMENSION_PREFIX + dimensionId)) {
				throw new IOException(Lang.t("realmscore.error.template_already_has_dimension", realmTemplateId, dimensionId));
			}
			CompoundTag entry = new CompoundTag();
			MetadataTags.set(entry, MetadataTags.BASE_KEY, Integer.toString(baseDimensionId));
			metadata.putCompound(DIMENSION_PREFIX + dimensionId, entry);
			if (worldType != null) {
				MetadataTags.set(metadata, WORLD_TYPE_PREFIX + dimensionId, worldType);
			}
			MetadataTags.set(metadata, SEED_PREFIX + dimensionId, newSeed());
		});
	}

	public static void saveWorldspawn(String realmTemplateId, String dimensionId, TilePos spawn) throws IOException {
		requireTemplate(realmTemplateId);
		editMetadata(realmTemplateId, metadata -> {
			CompoundTag entry = MetadataTags.getCompound(metadata, DIMENSION_PREFIX + dimensionId);
			if (entry != null) {
				MetadataTags.putWorldspawn(entry, spawn);
			}
		});
	}

	public static void reseedTemplateDimension(String realmTemplateId, String dimensionId) throws IOException {
		editMetadata(realmTemplateId, metadata -> MetadataTags.set(metadata, SEED_PREFIX + dimensionId, newSeed()));
	}

	public static void copyDimension(String realmTemplateId, String dimensionId, String sourceTemplateId, String sourceDimensionId) throws IOException {
		requireTemplate(sourceTemplateId);
		RealmTemplate source = RealmTemplate.load(sourceTemplateId);
		Integer base = source.dimensionBase(sourceDimensionId);
		if (base == null) {
			throw new IOException(Lang.t("realmscore.error.template_no_dimension", sourceTemplateId, sourceDimensionId));
		}
		addDimension(realmTemplateId, dimensionId, base, source.dimensionWorldTypes().get(sourceDimensionId));
		TilePos worldspawn = source.worldspawn(sourceDimensionId);
		if (worldspawn != null) {
			saveWorldspawn(realmTemplateId, dimensionId, worldspawn);
		}
		Path sourceDirectory = getDimensionDirectory(source.worldDirectory(), sourceDimensionId);
		if (!Files.isDirectory(sourceDirectory)) {
			return;
		}
		Path target = getDimensionDirectory(getRealmTemplateWorldDirectory(realmTemplateId), dimensionId);
		copyTree(sourceDirectory, target);
	}

	static boolean readFlag(CompoundTag metadata, String key, boolean fallback) throws IOException {
		String value = MetadataTags.get(metadata, key);
		if (value == null) {
			return fallback;
		}
		if (value.equals("true") || value.equals("false")) {
			return Boolean.parseBoolean(value);
		}
		throw new IOException(Lang.t("realmscore.error.invalid_value", key, TEMPLATE_METADATA_FILE, value));
	}

	public static void flushRealmChunks(net.minecraft.server.world.WorldServer world) {
		world.getChunkProvider().saveChunks(true, new ProgressListener() {
			@Override
			public void progressStart(String title) {
			}

			@Override
			public void progressStop() {
			}

			@Override
			public void progressStage(String stage) {
			}

			@Override
			public void progressStagePercentage(int percentage) {
			}
		});
	}

	public static int saveRealmChunks(Path source, String dimensionId, String realmTemplateId) throws IOException {
		if (!Files.isDirectory(source)) {
			return 0;
		}
		Path target = getDimensionDirectory(getRealmTemplateWorldDirectory(realmTemplateId), dimensionId);
		Files.createDirectories(target);
		int saved = 0;
		Path sourceRegions = source.resolve("region");
		if (!Files.isDirectory(sourceRegions)) {
			return 0;
		}
		List<Path> regions;
		try (Stream<Path> files = Files.list(sourceRegions)) {
			regions = files.filter(path -> REGION_FILE.matcher(path.getFileName().toString()).matches()).toList();
		}
		for (Path region : regions) {
			var matcher = REGION_FILE.matcher(region.getFileName().toString());
			if (!matcher.matches()) {
				continue;
			}
			int regionX = Integer.parseInt(matcher.group(1));
			int regionZ = Integer.parseInt(matcher.group(2));
			for (int x = regionX * 32; x < regionX * 32 + 32; x++) {
				for (int z = regionZ * 32; z < regionZ * 32 + 32; z++) {
					saved += copyChunk(source, target, x, z) ? 1 : 0;
				}
			}
		}
		return saved;
	}

	private static boolean copyChunk(Path source, Path target, int x, int z) throws IOException {
		if (!RegionFileCache.chunkExists(source.toFile(), x, z)) {
			return false;
		}
		byte[] data;
		try (DataInputStream input = RegionFileCache.getChunkInputStream(source.toFile(), x, z)) {
			data = input.readAllBytes();
		}
		try (DataOutputStream output = RegionFileCache.getChunkOutputStream(target.toFile(), x, z)) {
			output.write(data);
		}
		return true;
	}
}
