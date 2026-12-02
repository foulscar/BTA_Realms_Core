package realms.core.internal.realm;

import realms.core.internal.storage.RealmFlag;
import static realms.core.internal.realm.RealmFlags.setUnloadWhenIdle;
import realms.core.internal.route.RouteTarget;
import realms.core.internal.storage.RealmLevelData;
import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.world.pos.TilePos;

import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A wrapper around the game's own worlds, not a new world system. A realm only groups the BTA {@code Dimension}s (and their
 * {@code World}s) it loads, plus the metadata this mod stores: template, origin, flags and routes. BTA owns the actual worlds.
 */
public final class Realm {
	public static final String BASE_REALM_ID = "DEFAULT";

	public final String id;
	public final String realmTemplateId;
	public String originDimensionId;
	public boolean sharePlayerSaves;
	public final boolean templateEdit;
	public final Map<Integer, RouteTarget> routes;
	private final Map<String, Integer> definedDimensions = new LinkedHashMap<>();
	private final Map<String, RealmTarget> dimensionSources = new LinkedHashMap<>();
	private final Map<String, RealmDimension> dimensions = new LinkedHashMap<>();
	private final Set<String> persistentDimensions = new LinkedHashSet<>();
	private final Map<String, String> dimensionWorldTypes = new LinkedHashMap<>();
	private final Map<String, Long> dimensionSeeds = new LinkedHashMap<>();
	private final Map<String, TilePos> worldspawns = new LinkedHashMap<>();
	private long seed;
	private boolean unloadWhenIdle = true;
	private boolean loadOnStartup;
	private boolean respawnInRealm = true;
	private boolean savePlayerCoords;

	public Realm(
		String id,
		String realmTemplateId,
		String originDimensionId,
		boolean sharePlayerSaves,
		boolean templateEdit,
		Map<Integer, RouteTarget> routes
	) {
		this.id = id;
		this.realmTemplateId = realmTemplateId;
		this.originDimensionId = originDimensionId;
		this.sharePlayerSaves = sharePlayerSaves;
		this.templateEdit = templateEdit;
		this.routes = routes;
	}

	public String getId() {
		return id;
	}

	public boolean isPersistent() {
		return isBase() || !persistentDimensions.isEmpty();
	}

	String registryKey(String property) {
		return RealmRegistry.realmKey(id, property);
	}

	public String routeKey(int requestedDimensionId) {
		return RealmRegistry.routeKey(id, requestedDimensionId);
	}

	void setProperty(String property, String value) {
		RealmRegistry.setRealmProperty(id, property, value);
	}

	void setRegistryDimension(String dimensionId, CompoundTag entry) {
		RealmRegistry.setRealmDimension(id, dimensionId, entry);
	}

	void clearRegistry() {
		RealmRegistry.clearRealmRegistry(id);
	}

	public int runtimeDimensionIdIfLoaded(String dimensionId) {
		return RealmRegistry.getRuntimeDimensionIdIfLoaded(id, dimensionId);
	}

	public Path persistentDirectory() {
		return RealmRegistry.getPersistentWorldDirectory(id);
	}

	public Path persistentDimensionDirectory(String dimensionId) {
		return RealmRegistry.getDimensionDirectory(persistentDirectory(), dimensionId);
	}

	public Path editChunkDirectory(String dimensionId) {
		return RealmRegistry.getEditChunkDirectory(id, dimensionId);
	}

	public Path ownDataDirectory() {
		return RealmLevelData.getOwnLevelDataDirectory(id, isPersistent());
	}

	public boolean isDimensionPersistent(String dimensionId) {
		return persistentDimensions.contains(dimensionId) || isServerDimension(dimensionId);
	}

	Set<String> getPersistentDimensions() {
		return persistentDimensions;
	}

	public boolean isBase() {
		return id.equals(BASE_REALM_ID);
	}

	void setOriginDimensionId(String originDimensionId) {
		this.originDimensionId = originDimensionId;
	}

	void setSharePlayerSaves(boolean sharePlayerSaves) {
		this.sharePlayerSaves = sharePlayerSaves;
	}

	boolean isUnloadWhenIdle() {
		return unloadWhenIdle;
	}

	public void setUnloadWhenIdle(boolean unloadWhenIdle) {
		this.unloadWhenIdle = unloadWhenIdle;
	}

	boolean isLoadOnStartup() {
		return loadOnStartup;
	}

	void setLoadOnStartup(boolean loadOnStartup) {
		this.loadOnStartup = loadOnStartup;
	}

	public boolean isRespawnInRealm() {
		return respawnInRealm;
	}

	public static boolean effectiveSavePlayerCoords(boolean sharePlayerSaves, boolean savePlayerCoords) {
		return !sharePlayerSaves || savePlayerCoords;
	}

	public boolean isSavePlayerCoords() {
		return effectiveSavePlayerCoords(sharePlayerSaves, savePlayerCoords);
	}

	public boolean storedFlag(RealmFlag flag) {
		return switch (flag) {
			case SHARE_PLAYER_SAVES -> sharePlayerSaves;
			case UNLOAD_WHEN_IDLE -> unloadWhenIdle;
			case LOAD_ON_STARTUP -> loadOnStartup;
			case RESPAWN_IN_REALM -> respawnInRealm;
			case SAVE_PLAYER_COORDS -> savePlayerCoords;
		};
	}

	void setFlag(RealmFlag flag, boolean value) {
		switch (flag) {
			case SHARE_PLAYER_SAVES -> sharePlayerSaves = value;
			case UNLOAD_WHEN_IDLE -> unloadWhenIdle = value;
			case LOAD_ON_STARTUP -> loadOnStartup = value;
			case RESPAWN_IN_REALM -> respawnInRealm = value;
			case SAVE_PLAYER_COORDS -> savePlayerCoords = value;
		}
	}

	void setSavePlayerCoords(boolean savePlayerCoords) {
		this.savePlayerCoords = savePlayerCoords;
	}

	boolean shouldLoadOnStartup() {
		return loadOnStartup && !isBase() && isPersistent() && !unloadWhenIdle;
	}

	public Collection<RealmDimension> getDimensions() {
		return List.copyOf(dimensions.values());
	}

	public RealmDimension getDimension(String dimensionId) {
		return dimensions.get(dimensionId);
	}

	public Integer getBaseDimensionId(String dimensionId) {
		Integer custom = definedDimensions.get(dimensionId);
		if (custom != null) {
			return custom;
		}
		Integer vanilla = RealmDimension.DEFAULT_DIMENSIONS.get(dimensionId);
		return vanilla != null ? vanilla : RealmDimension.modDimensionId(dimensionId);
	}

	boolean isServerDimension(String dimensionId) {
		return isBase() && !definedDimensions.containsKey(dimensionId) && getBaseDimensionId(dimensionId) != null;
	}

	public boolean isImplicitDimension(String dimensionId) {
		return !isBase() && !RealmDimension.DEFAULT_DIMENSIONS.containsKey(dimensionId) && !definedDimensions.containsKey(dimensionId)
				&& RealmDimension.modDimensionId(dimensionId) != null;
	}

	public List<String> getDimensionIds() {
		Set<String> names = new LinkedHashSet<>(RealmDimension.DEFAULT_DIMENSIONS.keySet());
		names.addAll(RealmDimension.modDimensions().keySet());
		names.addAll(definedDimensions.keySet());
		return List.copyOf(names);
	}

	public RealmTarget getDimensionSource(String dimensionId) {
		RealmTarget source = dimensionSources.get(dimensionId);
		return source != null ? source : new RealmTarget(realmTemplateId, dimensionId);
	}

	Map<String, RealmTarget> getDimensionSources() {
		return dimensionSources;
	}

	public Map<String, Integer> getDefinedDimensions() {
		return definedDimensions;
	}

	private boolean hasTemplate() {
		return realmTemplateId != null && !realmTemplateId.equals(BASE_REALM_ID);
	}

	boolean isTemplateBased(String dimensionId) {
		return hasTemplate() || dimensionSources.containsKey(dimensionId);
	}

	String getDimensionWorldType(String dimensionId) {
		return dimensionWorldTypes.get(dimensionId);
	}

	void setDimensionWorldType(String dimensionId, String worldType) {
		dimensionWorldTypes.put(dimensionId, worldType);
	}

	Long getDimensionSeed(String dimensionId) {
		return dimensionSeeds.get(dimensionId);
	}

	void setDimensionSeed(String dimensionId, long seed) {
		dimensionSeeds.put(dimensionId, seed);
	}

	TilePos getWorldspawn(String dimensionId) {
		return worldspawns.get(dimensionId);
	}

	void setWorldspawn(String dimensionId, TilePos worldspawn) {
		worldspawns.put(dimensionId, Objects.requireNonNull(worldspawn, "worldspawn of " + dimensionId));
	}

	void forgetWorldspawn(String dimensionId) {
		worldspawns.remove(dimensionId);
	}

	long getSeed() {
		return seed;
	}

	void setSeed(long seed) {
		this.seed = seed;
	}

	void addDimension(RealmDimension dimension) {
		dimensions.put(dimension.id, dimension);
	}

	void removeDimension(RealmDimension dimension) {
		dimensions.remove(dimension.id);
	}

	boolean hasPlayersOtherThan(Player leavingPlayer) {
		for (RealmDimension dimension : dimensions.values()) {
			if (dimension.getWorld() != null && dimension.getWorld().players.stream().anyMatch(player -> player != leavingPlayer)) {
				return true;
			}
		}
		return false;
	}
}
