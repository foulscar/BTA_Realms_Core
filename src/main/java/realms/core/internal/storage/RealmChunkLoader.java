package realms.core.internal.storage;

import net.minecraft.core.world.World;
import net.minecraft.core.world.chunk.ChunkLoader;
import net.minecraft.core.world.chunk.ChunkLoaderRegion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class RealmChunkLoader implements ChunkLoader {
	private final ChunkLoaderRegion persistent;
	private final List<ChunkLoaderRegion> fallbacks;

	public RealmChunkLoader(Path persistentDirectory, List<Path> fallbackDirectories) throws IOException {
		if (persistentDirectory != null) {
			Files.createDirectories(persistentDirectory);
			this.persistent = new ChunkLoaderRegion(persistentDirectory.toFile());
		} else {
			this.persistent = null;
		}
		this.fallbacks = new ArrayList<>();
		for (Path directory : fallbackDirectories) {
			if (Files.isDirectory(directory)) {
				this.fallbacks.add(new ChunkLoaderRegion(directory.toFile()));
			}
		}
	}

	@Override
	public net.minecraft.core.world.chunk.Chunk loadChunk(World world, int x, int z) throws IOException {
		net.minecraft.core.world.chunk.Chunk chunk = persistent == null ? null : persistent.loadChunk(world, x, z);
		if (chunk != null) {
			return chunk;
		}
		for (ChunkLoaderRegion fallback : fallbacks) {
			chunk = fallback.loadChunk(world, x, z);
			if (chunk != null) {
				return chunk;
			}
		}
		return null;
	}

	@Override
	public void saveChunk(World world, net.minecraft.core.world.chunk.Chunk chunk) throws IOException {
		if (persistent != null) {
			persistent.saveChunk(world, chunk);
		}
	}

	@Override
	public boolean chunkExists(World world, int x, int z) {
		if (persistent != null && persistent.chunkExists(world, x, z)) {
			return true;
		}
		return fallbacks.stream().anyMatch(fallback -> fallback.chunkExists(world, x, z));
	}

	@Override
	public boolean isSaving() {
		if (persistent != null && persistent.isSaving()) {
			return true;
		}
		return fallbacks.stream().anyMatch(ChunkLoaderRegion::isSaving);
	}
}
