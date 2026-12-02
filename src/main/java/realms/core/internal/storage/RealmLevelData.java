package realms.core.internal.storage;

import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.realm.RealmTarget;
import realms.core.internal.util.Lang;
import com.mojang.nbt.NbtIo;
import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.save.ISaveFormat;
import net.minecraft.core.world.save.LevelData;
import net.minecraft.core.world.save.LevelStorage;
import net.minecraft.core.world.save.SaveFormats;
import net.minecraft.core.world.settings.WorldConfiguration;
import net.minecraft.core.world.type.WorldTypeGroups;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.WorldServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.getDimensionDirectory;
import static realms.core.internal.realm.RealmRegistry.getPersistentWorldDirectory;
import static realms.core.internal.realm.RealmRegistry.isPersistentDimension;
import static realms.core.internal.realm.RealmRegistry.paths;
import static realms.core.internal.template.RealmTemplateManager.getRealmTemplateWorldDirectory;
import static realms.core.internal.realm.RealmDimensions.DEFAULT_WORLD_TYPE;

public final class RealmLevelData {
	private RealmLevelData() {
	}

	public static final Map<String, LevelData> WORLD_LEVEL_DATA = new HashMap<>();

	public static final Map<String, LevelStorage> WORLD_LEVEL_STORAGES = new HashMap<>();
	private static final int SAVE_FORMAT_VERSION = 19135;

	private static Path getPersistentDirectory(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		return dimension == null || !dimension.isPersistent()
			? null
			: dimension.realm.persistentDimensionDirectory(dimension.id);
	}

	public static boolean shouldSkipDimensionDataSave(int runtimeDimensionId) {
		return DIMENSIONS_BY_ID.containsKey(runtimeDimensionId) && !isPersistentDimension(runtimeDimensionId);
	}

	public static Path getDimensionDataPath(int runtimeDimensionId) {
		Path persistent = getPersistentDirectory(runtimeDimensionId);
		return persistent == null ? null : persistent.resolve("dimension.dat");
	}

	public static Path getDimensionDataReadPath(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension == null) {
			return null;
		}
		Realm realmInstance = dimension.realm;
		List<Path> candidates = new ArrayList<>();
		if (dimension.isPersistent()) {
			candidates.add(realmInstance.persistentDimensionDirectory(dimension.id).resolve("dimension.dat"));
		}
		RealmTarget source = realmInstance.getDimensionSource(dimension.id);
		Path realmTemplateRoot = getRealmTemplateWorldDirectory(source.realm());
		if (realmTemplateRoot != null) {
			candidates.add(getDimensionDirectory(realmTemplateRoot, source.dimension()).resolve("dimension.dat"));
		}
		return candidates.stream().filter(Files::isRegularFile).findFirst().orElse(null);
	}

	public static LevelData loadRealmLevelData(int runtimeDimensionId, LevelData fallback) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension == null) {
			return fallback;
		}
		Realm realmInstance = dimension.realm;
		LevelData cached = WORLD_LEVEL_DATA.get(realmInstance.id);
		if (cached != null) {
			return cached;
		}
		List<Path> candidates = new ArrayList<>();
		if (realmInstance.isPersistent() || realmInstance.realmTemplateId == null) {
			candidates.add(realmInstance.ownDataDirectory().resolve("level.dat"));
		}
		if (realmInstance.realmTemplateId != null && !realmInstance.realmTemplateId.equals("DEFAULT")) {
			candidates.add(getRealmTemplateWorldDirectory(realmInstance.realmTemplateId).resolve("level.dat"));
		}
		for (Path path : candidates) {
			if (!Files.isRegularFile(path)) {
				continue;
			}
			try (var input = Files.newInputStream(path)) {
				CompoundTag root = NbtIo.readCompressed(input);
				CompoundTag data = root.getCompound("Data");
				LevelData levelData = LevelData.deserialize(data == null ? root : data);
				WORLD_LEVEL_DATA.put(realmInstance.id, levelData);
				return levelData;
			} catch (IOException exception) {
				throw new IllegalStateException(Lang.t("realmscore.world.unable_load_level_data", path), exception);
			}
		}
		WORLD_LEVEL_DATA.put(realmInstance.id, fallback);
		return fallback;
	}

	public static LevelStorage getRealmLevelStorage(int runtimeDimensionId, LevelStorage fallback) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension == null) {
			return fallback;
		}
		Realm realmInstance = dimension.realm;
		String cacheKey = realmInstance.isPersistent() ? realmInstance.id : "temporary:" + realmInstance.id;
		return WORLD_LEVEL_STORAGES.computeIfAbsent(cacheKey, ignored -> {
			Path realmTemplateData = realmInstance.realmTemplateId != null && !realmInstance.realmTemplateId.equals("DEFAULT")
				? getRealmTemplateWorldDirectory(realmInstance.realmTemplateId).resolve("data")
				: null;
			Path dataDirectory = realmInstance.isPersistent()
				? realmInstance.persistentDirectory().resolve("data")
				: paths.temporary().resolve(realmInstance.id).resolve("data");
			return new RealmLevelStorage(fallback, dataDirectory, realmTemplateData, null);
		});
	}

	public static void saveRealmLevelData(int runtimeDimensionId, LevelData levelData) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension == null || !dimension.realm.isPersistent() || dimension.realm.isBase()) {
			return;
		}
		Path worldDirectory = dimension.realm.persistentDirectory();
		try {
			writeLevelData(worldDirectory, levelData);
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.world.unable_save_level_data", worldDirectory.resolve("level.dat")), exception);
		}
	}

	public static Path getOwnLevelDataDirectory(String realmId, boolean persistent) {
		return persistent ? getPersistentWorldDirectory(realmId) : paths.temporary().resolve(realmId);
	}

	public static LevelData readLevelData(Path path) throws IOException {
		if (!Files.isRegularFile(path)) {
			return null;
		}
		try (var input = Files.newInputStream(path)) {
			CompoundTag root = NbtIo.readCompressed(input);
			CompoundTag data = root.getCompound("Data");
			return LevelData.deserialize(data == null ? root : data);
		}
	}

	private static void writeLevelData(Path worldDirectory, LevelData levelData) throws IOException {
		Path path = worldDirectory.resolve("level.dat");
		Path temporary = worldDirectory.resolve("level.dat.tmp");
		CompoundTag root = new CompoundTag();
		root.put("Data", LevelData.serialize(levelData, new CompoundTag()));
		Files.createDirectories(worldDirectory);
		try (var output = Files.newOutputStream(temporary)) {
			NbtIo.writeCompressed(root, output);
		}
		try {
			Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (java.nio.file.AtomicMoveNotSupportedException exception) {
			Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	public static void createFreshWorld(Path worldDirectory) {
		createFreshWorld(worldDirectory, ThreadLocalRandom.current().nextLong());
	}

	public static void createFreshWorld(Path worldDirectory, long seed) {
		MinecraftServer server = MinecraftServer.getInstance();
		String folderName = worldDirectory.getFileName().toString();
		ISaveFormat format = SaveFormats.createSaveFormat(SAVE_FORMAT_VERSION, worldDirectory.getParent().toFile());
		LevelStorage storage = format.getLevelStorage(folderName, true);
		WorldConfiguration configuration = new WorldConfiguration();
		configuration.setWorldTypeGroup(WorldTypeGroups.DEFAULT.with(Dimension.OVERWORLD, DEFAULT_WORLD_TYPE));
		configuration.setWorldName(folderName);
		configuration.setNumericSeed(seed);
		WorldServer world = new WorldServer(server, storage, configuration, Dimension.OVERWORLD);
		storage.saveLevelData(world.getLevelData());
	}
}
