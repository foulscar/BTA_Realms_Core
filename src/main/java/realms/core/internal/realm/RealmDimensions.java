package realms.core.internal.realm;

import realms.core.internal.storage.RealmChunkLoader;
import realms.core.internal.util.Lang;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.core.data.registry.Registries;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.chunk.ChunkLoader;
import net.minecraft.core.world.settings.WorldConfiguration;
import net.minecraft.core.world.type.WorldType;
import net.minecraft.core.world.type.WorldTypeGroups;
import net.minecraft.core.world.type.WorldTypes;
import net.minecraft.core.world.type.drift.WorldTypeDrift;
import net.minecraft.core.world.type.nether.WorldTypeNether;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.EntityTrackerImpl;
import net.minecraft.server.player.PlayerManager;
import net.minecraft.server.world.WorldManager;
import net.minecraft.server.world.WorldServer;
import realms.core.internal.mixin.DimensionAccessor;
import realms.core.internal.mixin.PlayerListAccessor;
import realms.core.internal.mixin.PlayerManagerAccessor;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static realms.core.internal.realm.PersonalRealms.isPersonalRealm;
import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.getDimensionDirectory;
import static realms.core.internal.template.RealmTemplateManager.getRealmTemplateWorldDirectory;

public final class RealmDimensions {
	public static final WorldType DEFAULT_WORLD_TYPE = WorldTypes.OVERWORLD_EXTENDED;
	private RealmDimensions() {
	}

	/**
	 * The directory the chunks of a runtime dimension are written to, or null if it is not a realm dimension or its
	 * chunks are not written to disk.
	 */
	public static Path getWriteDirectory(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension == null) {
			return null;
		}
		Realm realmInstance = dimension.realm;
		if (dimension.isPersistent()) {
			return realmInstance.persistentDimensionDirectory(dimension.id);
		}
		if (realmInstance.templateEdit) {
			return realmInstance.editChunkDirectory(dimension.id);
		}
		return null;
	}

	/**
	 * The directory a realm dimension's own data is stored in: its write directory, or the realm's temporary dimension
	 * folder when its chunks are not saved. Null if the runtime dimension is not a realm dimension.
	 */
	public static Path getStorageDirectory(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension == null) {
			return null;
		}
		Path writeDirectory = getWriteDirectory(runtimeDimensionId);
		return writeDirectory != null ? writeDirectory : dimension.realm.editChunkDirectory(dimension.id);
	}

	/**
	 * The folder of the template dimension a realm dimension was created from, which its chunks fall back to. Null if the
	 * runtime dimension is not a realm dimension or the template has no folder for it.
	 */
	public static Path getSourceDirectory(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension == null) {
			return null;
		}
		RealmTarget source = dimension.realm.getDimensionSource(dimension.id);
		Path templateRoot = getRealmTemplateWorldDirectory(source.realm());
		return templateRoot == null ? null : getDimensionDirectory(templateRoot, source.dimension());
	}

	public static boolean isPersonal(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		return dimension != null && isPersonalRealm(dimension.realm.id);
	}

	public static ChunkLoader createChunkLoader(int runtimeDimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(runtimeDimensionId);
		if (dimension == null) {
			return null;
		}
		Realm realmInstance = dimension.realm;
		try {
			Path writeDirectory = getWriteDirectory(runtimeDimensionId);
			List<Path> fallbackDirectories = new ArrayList<>();
			RealmTarget source = realmInstance.getDimensionSource(dimension.id);
			Path realmTemplateRoot = getRealmTemplateWorldDirectory(source.realm());
			if (realmTemplateRoot != null) {
				fallbackDirectories.add(getDimensionDirectory(realmTemplateRoot, source.dimension()));
			}
			return new RealmChunkLoader(writeDirectory, fallbackDirectories);
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.error.unable_open_storage", realmInstance.id), exception);
		}
	}

	static WorldType requireWorldType(String name) {
		WorldType worldType = Registries.WORLD_TYPES.getItem(name);
		if (worldType == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.unknown_world_type", name, String.join(", ", worldTypeNames())));
		}
		return worldType;
	}

	public static List<String> worldTypeNames() {
		return new ArrayList<>(Registries.WORLD_TYPES.keySet());
	}

	public static List<String> baseChoiceNames() {
		List<String> names = new ArrayList<>(RealmDimension.defaultAndModIds());
		names.addAll(worldTypeNames());
		return names;
	}

	/** What an argument after {@code realm:dimension} selects: its base dimension and, for a world type, that world type. */
	public record BaseChoice(int base, String worldType) {
	}

	public static BaseChoice parseBaseChoice(String value) {
		if (Registries.WORLD_TYPES.getItem(value) != null) {
			return new BaseChoice(baseOfWorldType(value), value);
		}
		try {
			return new BaseChoice(RealmDimension.parseBase(value), null);
		} catch (IllegalArgumentException exception) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.choose_base", String.join(", ", baseChoiceNames())));
		}
	}

	/** The vanilla dimension first, then mod dimensions, whose default world type is this one. */
	public static int baseOfWorldType(String worldTypeName) {
		WorldType worldType = requireWorldType(worldTypeName);
		List<Integer> candidates = new ArrayList<>(RealmDimension.DEFAULT_DIMENSIONS.values());
		candidates.addAll(RealmDimension.modDimensions().values());
		for (int id : candidates) {
			Dimension dimension = Dimension.getDimensionList().get(id);
			if (dimension != null && dimension.defaultWorldType == worldType) {
				return id;
			}
		}
		String dimension = worldType instanceof WorldTypeNether ? "nether" : worldType instanceof WorldTypeDrift ? "drift" : "overworld";
		return RealmDimension.DEFAULT_DIMENSIONS.get(dimension);
	}

	static WorldConfiguration createConfiguration(WorldServer parentWorld, long seed, Dimension dimension, String realmId, WorldType chosen) {
		WorldType worldType = chosen != null ? chosen
			: parentWorld.dimension == Dimension.OVERWORLD ? DEFAULT_WORLD_TYPE : parentWorld.getWorldType();
		WorldConfiguration configuration = new WorldConfiguration();
		configuration.setWorldTypeGroup(WorldTypeGroups.DEFAULT.with(dimension, worldType));
		configuration.setNumericSeed(seed);
		configuration.setWorldName("realm-" + realmId);
		return configuration;
	}

	static void registerWorld(MinecraftServer server, WorldServer world, int parentDimensionId) {
		int dimensionId = world.dimension.id;
		PlayerListAccessor accessor = (PlayerListAccessor) server.playerList;
		PlayerManager parentManager = accessor.realmscore$getPlayerManagers().get(parentDimensionId);
		if (parentManager == null) {
			throw new IllegalStateException(Lang.t("realmscore.error.no_player_manager", parentDimensionId));
		}
		server.dimensionWorlds.put(dimensionId, world);
		server.entityTrackerMap.put(dimensionId, new EntityTrackerImpl(server, world.dimension));
		accessor.realmscore$getPlayerManagers().put(
			dimensionId,
			new PlayerManager(server, dimensionId, ((PlayerManagerAccessor) parentManager).realmscore$getViewRadius())
		);
		world.addListener(new WorldManager(server, world));
	}

	static void unregisterDimension(MinecraftServer server, int dimensionId) {
		server.dimensionWorlds.remove(dimensionId);
		server.entityTrackerMap.remove(dimensionId);
		((PlayerListAccessor) server.playerList).realmscore$getPlayerManagers().remove(dimensionId);
		DimensionAccessor.realmscore$getDimensionList().remove(dimensionId);
	}

	private static final int MAX_RUNTIME_ID = 127;

	static int allocateRuntimeId(Int2ObjectMap<Dimension> dimensions) {
		for (int candidate = 0; candidate <= MAX_RUNTIME_ID; candidate++) {
			if (isRuntimeIdAvailable(dimensions, candidate)) {
				return candidate;
			}
		}
		throw new IllegalStateException(Lang.t("realmscore.error.dimension_ids_in_use", MAX_RUNTIME_ID + 1, MAX_RUNTIME_ID));
	}

	private static boolean isRuntimeIdAvailable(Int2ObjectMap<Dimension> dimensions, int candidate) {
		if (candidate < 0 || candidate > MAX_RUNTIME_ID) {
			return false;
		}
		for (int registeredId : dimensions.keySet()) {
			if ((registeredId & 0xFF) == candidate) {
				return false;
			}
		}
		return true;
	}
}
