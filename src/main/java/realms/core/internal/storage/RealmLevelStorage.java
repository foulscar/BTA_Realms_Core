package realms.core.internal.storage;

import realms.core.internal.util.Lang;
import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.chunk.ChunkLoader;
import net.minecraft.core.world.save.DimensionData;
import net.minecraft.core.world.save.LevelData;
import net.minecraft.core.world.save.LevelStorage;
import net.minecraft.core.world.save.PlayerIO;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

final class RealmLevelStorage implements LevelStorage {
	private final LevelStorage delegate;
	private final Path dataDirectory;
	private final Path realmTemplateDataDirectory;
	private final Path defaultDataDirectory;
	private net.minecraft.core.world.saveddata.SavedDataStorage savedDataStorage;

	RealmLevelStorage(LevelStorage delegate, Path dataDirectory, Path realmTemplateDataDirectory, Path defaultDataDirectory) {
		this.delegate = delegate;
		this.dataDirectory = dataDirectory;
		this.realmTemplateDataDirectory = realmTemplateDataDirectory;
		this.defaultDataDirectory = defaultDataDirectory;
	}

	@Override
	public LevelData getLevelData() {
		return delegate.getLevelData();
	}

	@Override
	public CompoundTag getLevelDataRaw() {
		return delegate.getLevelDataRaw();
	}

	@Override
	public void checkSessionLock() {
		delegate.checkSessionLock();
	}

	@Override
	public ChunkLoader getChunkLoader(Dimension dimension) {
		return delegate.getChunkLoader(dimension);
	}

	@Override
	public void saveLevelDataAndPlayerData(LevelData levelData, List<Player> players) {
		delegate.saveLevelDataAndPlayerData(levelData, players);
	}

	@Override
	public void saveLevelData(LevelData levelData) {
		delegate.saveLevelData(levelData);
	}

	@Override
	public void saveLevelDataRaw(CompoundTag data) {
		delegate.saveLevelDataRaw(data);
	}

	@Override
	public DimensionData getDimensionData(Dimension dimension) {
		return delegate.getDimensionData(dimension);
	}

	@Override
	public DimensionData getDimensionDataOrDefault(Dimension dimension) {
		return delegate.getDimensionDataOrDefault(dimension);
	}

	@Override
	public CompoundTag getDimensionDataRaw(Dimension dimension) {
		return delegate.getDimensionDataRaw(dimension);
	}

	@Override
	public void saveDimensionData(int dimensionId, DimensionData data) {
		delegate.saveDimensionData(dimensionId, data);
	}

	@Override
	public void saveDimensionDataRaw(int dimensionId, CompoundTag data) {
		delegate.saveDimensionDataRaw(dimensionId, data);
	}

	@Override
	public void save(Player player) {
		delegate.save(player);
	}

	@Override
	public void load(Player player) {
		delegate.load(player);
	}

	@Override
	public PlayerIO getPlayerFileData() {
		return delegate.getPlayerFileData();
	}

	@Override
	public CompoundTag getPlayerData(String username, UUID uuid) {
		return delegate.getPlayerData(username, uuid);
	}

	@Override
	public java.io.File getDataFile(String name) {
		Path target = dataDirectory.resolve(name).normalize();
		if (!target.startsWith(dataDirectory)) {
			throw new IllegalArgumentException(Lang.t("realmscore.world.invalid_file_name", name));
		}
		try {
			Files.createDirectories(target.getParent());
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.world.unable_create_directory", target.getParent()), exception);
		}
		if (!Files.exists(target)) {
			Path source = null;
			if (realmTemplateDataDirectory != null) {
				Path realmTemplateFile = realmTemplateDataDirectory.resolve(name).normalize();
				if (realmTemplateFile.startsWith(realmTemplateDataDirectory) && Files.isRegularFile(realmTemplateFile)) {
					source = realmTemplateFile;
				}
			}
			if (source == null && defaultDataDirectory != null) {
				Path defaultFile = defaultDataDirectory.resolve(name).normalize();
				if (defaultFile.startsWith(defaultDataDirectory) && Files.isRegularFile(defaultFile)) {
					source = defaultFile;
				}
			}
			if (source != null) {
				try {
					Files.createDirectories(target.getParent());
					Files.copy(source, target);
				} catch (IOException exception) {
					throw new IllegalStateException(Lang.t("realmscore.world.unable_copy_file", source, target), exception);
				}
			}
		}
		return target.toFile();
	}

	@Override
	public net.minecraft.core.world.saveddata.SavedDataStorage getSavedDataStorage() {
		if (savedDataStorage == null) {
			savedDataStorage = new net.minecraft.core.world.saveddata.SavedDataStorage(this);
		}
		return savedDataStorage;
	}
}
