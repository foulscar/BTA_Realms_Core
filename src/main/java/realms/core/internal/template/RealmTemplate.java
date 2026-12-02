package realms.core.internal.template;

import realms.core.internal.storage.RealmFlag;
import realms.core.internal.storage.MetadataTags;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.route.RouteTarget;
import realms.core.internal.util.Lang;
import static realms.core.internal.storage.MetadataTags.DIMENSION_PREFIX;
import static realms.core.internal.storage.MetadataTags.PERSISTENT_PREFIX;
import static realms.core.internal.storage.MetadataTags.ROUTE_PREFIX;
import static realms.core.internal.storage.MetadataTags.SEED_PREFIX;
import static realms.core.internal.storage.MetadataTags.WORLD_TYPE_PREFIX;
import static realms.core.internal.template.RealmTemplateManager.DEFAULT_TEMPLATE;
import static realms.core.internal.template.RealmTemplateManager.ORIGIN_KEY;
import static realms.core.internal.template.RealmTemplateManager.TEMPLATE_METADATA_FILE;

import com.mojang.nbt.tags.CompoundTag;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.world.pos.TilePos;

/**
 * A wrapper around a saved world folder that new realms are copied from, plus its stored metadata, read-only. It is not a BTA
 * type: BTA only ever sees the realm and dimensions created from it. {@link RealmTemplateManager} creates and edits templates. */
public record RealmTemplate(String id, CompoundTag metadata) {
	public static RealmTemplate load(String id) throws IOException {
		return new RealmTemplate(id, RealmTemplateManager.loadTemplateMetadata(id));
	}

	Path worldDirectory() {
		return RealmTemplateManager.getRealmTemplateWorldDirectory(id);
	}

	public String origin() {
		return RealmDimension.idFromStored(MetadataTags.get(metadata, ORIGIN_KEY, RealmDimension.DEFAULT_ORIGIN));
	}

	public Map<String, Integer> dimensions() throws IOException {
		Map<String, Integer> dimensions = new LinkedHashMap<>();
		for (String key : MetadataTags.keys(metadata).stream().sorted().toList()) {
			if (!key.startsWith(DIMENSION_PREFIX)) {
				continue;
			}
			try {
				CompoundTag entry = MetadataTags.getCompound(metadata, key);
				dimensions.put(key.substring(DIMENSION_PREFIX.length()), RealmDimension.parseBase(entry == null ? "" : MetadataTags.get(entry, MetadataTags.BASE_KEY, "")));
			} catch (IllegalArgumentException exception) {
				throw new IOException(Lang.t("realmscore.error.invalid_dimension_entry", key, TEMPLATE_METADATA_FILE), exception);
			}
		}
		return dimensions;
	}

	public Integer dimensionBase(String dimensionId) throws IOException {
		Integer base = RealmDimension.DEFAULT_DIMENSIONS.get(dimensionId);
		return base != null ? base : dimensions().get(dimensionId);
	}

	public Map<String, String> dimensionWorldTypes() {
		Map<String, String> worldTypes = new LinkedHashMap<>();
		for (String key : MetadataTags.keys(metadata).stream().sorted().toList()) {
			if (key.startsWith(WORLD_TYPE_PREFIX)) {
				worldTypes.put(key.substring(WORLD_TYPE_PREFIX.length()), MetadataTags.get(metadata, key));
			}
		}
		return worldTypes;
	}

	public TilePos worldspawn(String dimensionId) {
		CompoundTag entry = MetadataTags.getCompound(metadata, DIMENSION_PREFIX + dimensionId);
		return entry == null ? null : MetadataTags.getWorldspawn(entry);
	}

	public Long dimensionSeed(String dimensionId) throws IOException {
		String value = MetadataTags.get(metadata, SEED_PREFIX + dimensionId);
		if (value == null) {
			return null;
		}
		try {
			return Long.parseLong(value);
		} catch (NumberFormatException exception) {
			throw new IOException(Lang.t("realmscore.error.invalid_seed", dimensionId, id, value), exception);
		}
	}

	public Set<String> persistentDimensions() throws IOException {
		Set<String> ids = new LinkedHashSet<>();
		for (String key : new TreeSet<>(MetadataTags.keys(metadata))) {
			if (key.startsWith(PERSISTENT_PREFIX) && RealmTemplateManager.readFlag(metadata, key, false)) {
				ids.add(RealmDimension.idFromStored(key.substring(PERSISTENT_PREFIX.length())));
			}
		}
		return ids;
	}

	public boolean flag(RealmFlag flag) throws IOException {
		return DEFAULT_TEMPLATE.equals(id) ? flag.templateDefault() : RealmTemplateManager.readFlag(metadata, flag.key(), flag.templateDefault());
	}

	public Map<Integer, RouteTarget> routes() throws IOException {
		return MetadataTags.readRoutes(metadata, ROUTE_PREFIX, key -> true, TEMPLATE_METADATA_FILE);
	}
}
