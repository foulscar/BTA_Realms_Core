package realms.core.internal.realm;

import realms.core.internal.util.Lang;
import net.minecraft.core.world.Dimension;
import net.minecraft.server.world.WorldServer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A wrapper around one BTA {@code Dimension}, owned by a realm and based on a vanilla (or mod) dimension. Loading it registers a
 * BTA {@code Dimension} under a runtime ID; BTA still creates and runs the {@code World}. This class only holds the realm's
 * ID for it and its settings.
 */
public final class RealmDimension {
	public static final Map<String, Integer> DEFAULT_DIMENSIONS = new LinkedHashMap<>();

	static {
		DEFAULT_DIMENSIONS.put("overworld", 0);
		DEFAULT_DIMENSIONS.put("nether", 1);
		DEFAULT_DIMENSIONS.put("drift", 2);
	}

	public static final String DEFAULT_ORIGIN = "0";

	public static String idFromStored(String saved) {
		if (saved != null && saved.matches("\\d+")) {
			String name = implicitIdFor(Integer.parseInt(saved));
			if (name != null) {
				return name;
			}
		}
		return saved;
	}

	public static String storedId(String dimensionId) {
		Integer id = DEFAULT_DIMENSIONS.get(dimensionId);
		return id != null ? Integer.toString(id) : dimensionId;
	}

	public static String defaultIdFor(int vanillaDimensionId) {
		for (Map.Entry<String, Integer> entry : DEFAULT_DIMENSIONS.entrySet()) {
			if (entry.getValue() == vanillaDimensionId) {
				return entry.getKey();
			}
		}
		return null;
	}

	static Map<String, Integer> modDimensions() {
		Map<String, Integer> names = new LinkedHashMap<>();
		for (Dimension dimension : Dimension.getDimensionList().values()) {
			int id = dimension.id;
			if (DEFAULT_DIMENSIONS.containsValue(id) || RealmRegistry.isRealmDimension(id)) {
				continue;
			}
			String name = dimension.languageKey;
			if (!isUsableModId(name) || names.containsKey(name)) {
				name = "dimension_" + id;
				for (int suffix = 2; names.containsKey(name); suffix++) {
					name = "dimension_" + id + "_" + suffix;
				}
			}
			names.put(name, id);
		}
		return names;
	}

	private static boolean isUsableModId(String name) {
		if (name == null || DEFAULT_DIMENSIONS.containsKey(name) || name.matches("-?\\d+")) {
			return false;
		}
		try {
			validateDimensionId(name);
			return true;
		} catch (IllegalArgumentException exception) {
			return false;
		}
	}

	static Integer modDimensionId(String name) {
		return modDimensions().get(name);
	}

	public static String implicitIdFor(int dimensionId) {
		String name = defaultIdFor(dimensionId);
		if (name != null) {
			return name;
		}
		for (Map.Entry<String, Integer> entry : modDimensions().entrySet()) {
			if (entry.getValue() == dimensionId) {
				return entry.getKey();
			}
		}
		return null;
	}

	public static List<String> defaultAndModIds() {
		List<String> names = new ArrayList<>(DEFAULT_DIMENSIONS.keySet());
		names.addAll(modDimensions().keySet());
		return names;
	}

	public static List<Integer> defaultAndModDimensionIds() {
		List<Integer> ids = new ArrayList<>(DEFAULT_DIMENSIONS.values());
		ids.addAll(modDimensions().values());
		return ids;
	}

	/** A base is any server dimension (vanilla or mod) that is not itself a realm dimension. */
	public static int parseBase(String value) {
		Integer id = DEFAULT_DIMENSIONS.get(value);
		if (id == null) {
			id = modDimensionId(value);
		}
		if (id == null) {
			try {
				int parsed = Integer.parseInt(value);
				if (isBaseDimension(parsed)) {
					id = parsed;
				}
			} catch (NumberFormatException ignored) {
			}
		}
		if (id != null) {
			return id;
		}
		throw new IllegalArgumentException(Lang.t("realmscore.error.base_must_be_one_of", String.join(", ", defaultAndModIds())));
	}

	static boolean isBaseDimension(int dimensionId) {
		return Dimension.getDimensionList().containsKey(dimensionId) && !RealmRegistry.isRealmDimension(dimensionId);
	}

	public static void validateDimensionId(String dimensionId) {
		if (dimensionId == null || !dimensionId.matches("[A-Za-z0-9._-]+") || dimensionId.matches("\\.+")) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.dimension_name_invalid"));
		}
		if (dimensionId.matches("-?\\d+")) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.dimension_name_digits"));
		}
	}

	public final Realm realm;
	public final String id;
	public final int runtimeDimensionId;
	final int parentDimensionId;
	private WorldServer world;
	long seed;

	RealmDimension(Realm realm, String id, int runtimeDimensionId, int parentDimensionId) {
		this.realm = realm;
		this.id = id;
		this.runtimeDimensionId = runtimeDimensionId;
		this.parentDimensionId = parentDimensionId;
	}

	public String getId() {
		return id;
	}

	public boolean isPersistent() {
		return realm.isDimensionPersistent(id);
	}

	public Realm getRealm() {
		return realm;
	}

	public int getRuntimeDimensionId() {
		return runtimeDimensionId;
	}

	public WorldServer getWorld() {
		return world;
	}

	void attachWorld(WorldServer world) {
		this.world = world;
	}

	WorldServer detachWorld() {
		WorldServer previous = world;
		world = null;
		return previous;
	}
}
