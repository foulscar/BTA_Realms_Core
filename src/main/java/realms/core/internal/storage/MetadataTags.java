package realms.core.internal.storage;

import realms.core.internal.route.RouteTarget;
import realms.core.internal.util.Lang;
import com.mojang.nbt.NbtIo;
import com.mojang.nbt.tags.CompoundTag;
import com.mojang.nbt.tags.StringTag;
import com.mojang.nbt.tags.Tag;
import net.minecraft.core.world.pos.TilePos;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Reads and writes realm.dat and template.dat: a compressed NBT compound whose keys are NBT names. Most values are string
 * tags; a dimension's entry is a compound (see {@link #BASE_KEY} and {@link #WORLDSPAWN_KEY}).
 */
public final class MetadataTags {
	public static final String BASE_KEY = "base";
	private static final String WORLDSPAWN_KEY = "spawn";

	public static final String DIMENSION_PREFIX = "dimension.";
	public static final String PERSISTENT_PREFIX = "persistent.";
	public static final String SEED_PREFIX = "seed.";
	public static final String WORLD_TYPE_PREFIX = "worldType.";
	public static final String ROUTE_PREFIX = "route.";

	public static final List<String> FLAGS = RealmFlag.KEYS;

	private static final List<String> LEADING_KEYS = Stream.concat(
		Stream.of("realm.id", "realm.type", "template.id", "template.type", "template", "origin", "owner"), FLAGS.stream()).toList();
	private static final List<String> FAMILY_PREFIXES = List.of(DIMENSION_PREFIX, PERSISTENT_PREFIX, SEED_PREFIX, WORLD_TYPE_PREFIX, ROUTE_PREFIX);
	private static final Comparator<String> KEY_ORDER = Comparator
		.comparingInt(MetadataTags::keyRank)
		.thenComparing(MetadataTags::routeId, Comparator.nullsFirst(Comparator.naturalOrder()))
		.thenComparing(Comparator.naturalOrder());

	private MetadataTags() {
	}

	private static int keyRank(String key) {
		int leading = LEADING_KEYS.indexOf(key);
		if (leading >= 0) {
			return leading;
		}
		for (int family = 0; family < FAMILY_PREFIXES.size(); family++) {
			if (key.startsWith(FAMILY_PREFIXES.get(family))) {
				return LEADING_KEYS.size() + family;
			}
		}
		return LEADING_KEYS.size() + FAMILY_PREFIXES.size();
	}

	private static Integer routeId(String key) {
		if (!key.startsWith(ROUTE_PREFIX)) {
			return null;
		}
		try {
			return Integer.parseInt(key.substring(ROUTE_PREFIX.length()));
		} catch (NumberFormatException exception) {
			return null;
		}
	}

	public static Map<Integer, RouteTarget> readRoutes(CompoundTag tags, String prefix, Predicate<String> accept, String fileName) throws IOException {
		Map<Integer, RouteTarget> routes = new HashMap<>();
		for (String key : keys(tags)) {
			if (!key.startsWith(prefix) || !accept.test(key)) {
				continue;
			}
			try {
				routes.put(Integer.parseInt(key.substring(prefix.length())), RouteTarget.fromTag(getCompound(tags, key)));
			} catch (IllegalArgumentException exception) {
				throw new IOException(Lang.t("realmscore.route.invalid_entry", key, fileName), exception);
			}
		}
		return routes;
	}

	private static CompoundTag ordered(CompoundTag tags) {
		CompoundTag copy = new CompoundTag();
		copy.setValue(new LinkedHashMap<>());
		for (String key : tags.getValue().keySet().stream().sorted(KEY_ORDER).toList()) {
			Tag<?> tag = tags.getTag(key);
			copy.put(key, tag instanceof CompoundTag ? ordered((CompoundTag) tag) : tag);
		}
		return copy;
	}

	public static CompoundTag read(Path file) throws IOException {
		if (!Files.isRegularFile(file)) {
			return new CompoundTag();
		}
		try (var input = Files.newInputStream(file)) {
			return NbtIo.readCompressed(input);
		}
	}

	public static void write(Path file, CompoundTag tags) throws IOException {
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		try (var output = Files.newOutputStream(temporary)) {
			NbtIo.writeCompressed(ordered(tags), output);
		}
		try {
			Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException exception) {
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	public static String get(CompoundTag tags, String key) {
		Tag<?> tag = tags.getTag(key);
		return tag instanceof StringTag ? ((StringTag) tag).getValue() : null;
	}

	public static String get(CompoundTag tags, String key, String fallback) {
		String value = get(tags, key);
		return value != null ? value : fallback;
	}

	public static void set(CompoundTag tags, String key, String value) {
		tags.putString(key, value);
	}

	public static void setRoute(CompoundTag tags, String key, RouteTarget route) {
		tags.putCompound(key, route.toTag());
	}

	public static void remove(CompoundTag tags, String key) {
		tags.getValue().remove(key);
	}

	public static void putIfAbsent(CompoundTag tags, String key, String value) {
		if (!tags.containsKey(key)) {
			tags.putString(key, value);
		}
	}

	public static void clear(CompoundTag tags) {
		tags.getValue().clear();
	}

	public static CompoundTag getCompound(CompoundTag tags, String key) {
		Tag<?> tag = tags.getTag(key);
		return tag instanceof CompoundTag ? (CompoundTag) tag : null;
	}

	public static void copy(CompoundTag target, String targetKey, CompoundTag source, String sourceKey) {
		target.put(targetKey, source.getTag(sourceKey));
	}

	public static void putAll(CompoundTag target, CompoundTag source) {
		for (String key : keys(source)) {
			copy(target, key, source, key);
		}
	}

	public static TilePos getWorldspawn(CompoundTag entry) {
		CompoundTag spawn = getCompound(entry, WORLDSPAWN_KEY);
		if (spawn == null || !spawn.containsKey("X")) {
			return null;
		}
		return new TilePos(spawn.getInteger("X"), spawn.getInteger("Y"), spawn.getInteger("Z"));
	}

	public static void putWorldspawn(CompoundTag entry, TilePos worldspawn) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("X", worldspawn.x);
		tag.putInt("Y", worldspawn.y);
		tag.putInt("Z", worldspawn.z);
		entry.putCompound(WORLDSPAWN_KEY, tag);
	}

	public static Set<String> keys(CompoundTag tags) {
		return Set.copyOf(tags.getValue().keySet());
	}
}
