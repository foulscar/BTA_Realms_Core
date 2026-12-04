package realms.core.internal.route;

import realms.core.internal.realm.RealmDimension;
import realms.core.internal.realm.RealmRegistry;
import realms.core.internal.util.Lang;
import realms.core.internal.util.Vectors;
import com.mojang.nbt.tags.CompoundTag;
import org.joml.Vector3dc;

/**
 * Where a route leads: {@code local:<dimension>} for a dimension of the same realm (default or custom), or
 * {@code realm:<realm>:<dimension>} for a dimension of a persistent realm. {@code local:origin} and {@code realm:<realm>:origin}
 * are origin dimensions, stored with a null {@code dimensionId}.
 */
public record RouteTarget(Kind kind, String realmId, String dimensionId, Vector3dc coordinates, boolean connectPortal) {
	private static final String KIND_KEY = "kind";
	private static final String REALM_KEY = "realm";
	private static final String DIMENSION_KEY = "dimension";
	private static final String COORDINATES_KEY = "coordinates";
	private static final String CONNECT_PORTAL_KEY = "connectPortal";
	private static final String ORIGIN = "origin";

	enum Kind {
		LOCAL,
		REALM
	}

	/** A dimension of the same realm, or its origin dimension when {@code dimensionId} is null. */
	public static RouteTarget local(String dimensionId, Vector3dc coordinates) {
		if (dimensionId != null) {
			RealmDimension.validateDimensionId(dimensionId);
		}
		return new RouteTarget(Kind.LOCAL, null, dimensionId, coordinates, true);
	}

	/** A dimension of another realm, or its origin dimension when {@code dimensionId} is null. */
	public static RouteTarget realm(String realmId, String dimensionId, Vector3dc coordinates) {
		RealmRegistry.validateRealmId(realmId);
		if (dimensionId != null) {
			RealmDimension.validateDimensionId(dimensionId);
		}
		return new RouteTarget(Kind.REALM, realmId, dimensionId, coordinates, true);
	}

	public static RouteTarget parse(String value) {
		if (value == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.route.missing"));
		}
		String[] parts = value.split(";", -1);
		if (parts[0].isBlank()) {
			throw new IllegalArgumentException(Lang.t("realmscore.route.invalid_format"));
		}
		Vector3dc coordinates = null;
		Boolean connectPortal = null;
		for (int i = 1; i < parts.length; i++) {
			if (parts[i].startsWith("coordinates=") && coordinates == null) {
				String[] coordinateParts = parts[i].substring("coordinates=".length()).split(",", -1);
				if (coordinateParts.length != 3) {
					throw new IllegalArgumentException(Lang.t("realmscore.route.coordinates_missing"));
				}
				coordinates = Vectors.checked(
					Double.parseDouble(coordinateParts[0]),
					Double.parseDouble(coordinateParts[1]),
					Double.parseDouble(coordinateParts[2])
				);
			} else if (parts[i].startsWith("connectPortal=") && connectPortal == null) {
				String option = parts[i].substring("connectPortal=".length());
				if (!option.equals("true") && !option.equals("false")) {
					throw new IllegalArgumentException(Lang.t("realmscore.route.invalid_option"));
				}
				connectPortal = Boolean.parseBoolean(option);
			} else {
				throw new IllegalArgumentException(Lang.t("realmscore.route.invalid_option"));
			}
		}
		RouteTarget target = parseDestination(parts[0], coordinates);
		return connectPortal == null ? target : target.withConnectPortal(connectPortal);
	}

	private static RouteTarget parseDestination(String destination, Vector3dc coordinates) {
		if (destination.startsWith("local:")) {
			String dimensionId = destination.substring("local:".length());
			return local(ORIGIN.equals(dimensionId) ? null : dimensionId, coordinates);
		}
		if (destination.startsWith("realm:")) {
			String[] realmParts = destination.substring("realm:".length()).split(":", -1);
			if (realmParts.length != 2) {
				throw new IllegalArgumentException(Lang.t("realmscore.route.realm_format"));
			}
			return realm(realmParts[0], ORIGIN.equals(realmParts[1]) ? null : realmParts[1], coordinates);
		}
		throw new IllegalArgumentException(Lang.t("realmscore.route.unknown_prefix"));
	}

	public RouteTarget withConnectPortal(boolean connectPortal) {
		return new RouteTarget(this.kind, this.realmId, this.dimensionId, this.coordinates, connectPortal);
	}

	/** The destination without optional fields, such as {@code realm:survival:nether} or {@code realm:survival:origin}. */
	public String destination() {
		return switch (this.kind) {
			case LOCAL -> "local:" + (this.dimensionId == null ? ORIGIN : this.dimensionId);
			case REALM -> "realm:" + this.realmId + ":" + (this.dimensionId == null ? ORIGIN : this.dimensionId);
		};
	}

	/** The persisted form: a compound holding the kind, its destination fields, optional coordinates and connectPortal. */
	public CompoundTag toTag() {
		CompoundTag tag = new CompoundTag();
		tag.putString(KIND_KEY, this.kind.name());
		switch (this.kind) {
			case LOCAL -> {
				if (this.dimensionId != null) {
					tag.putString(DIMENSION_KEY, this.dimensionId);
				}
			}
			case REALM -> {
				tag.putString(REALM_KEY, this.realmId);
				if (this.dimensionId != null) {
					tag.putString(DIMENSION_KEY, this.dimensionId);
				}
			}
		}
		if (this.coordinates != null) {
			tag.putDoubleArray(COORDINATES_KEY, new double[] {this.coordinates.x(), this.coordinates.y(), this.coordinates.z()});
		}
		tag.putBoolean(CONNECT_PORTAL_KEY, this.connectPortal);
		return tag;
	}

	public static RouteTarget fromTag(CompoundTag tag) {
		if (tag == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.route.invalid_format"));
		}
		String kind = requireKey(tag, KIND_KEY).getString(KIND_KEY);
		Vector3dc coordinates = null;
		if (tag.containsKey(COORDINATES_KEY)) {
			double[] values = tag.getDoubleArray(COORDINATES_KEY);
			if (values.length != 3) {
				throw new IllegalArgumentException(Lang.t("realmscore.route.coordinates_missing"));
			}
			coordinates = Vectors.checked(values[0], values[1], values[2]);
		}
		boolean connectPortal = tag.getBooleanOrDefault(CONNECT_PORTAL_KEY, true);
		RouteTarget target = switch (kind) {
			case "LOCAL" -> local(tag.containsKey(DIMENSION_KEY) ? tag.getString(DIMENSION_KEY) : null, coordinates);
			case "REALM" -> realm(
				requireKey(tag, REALM_KEY).getString(REALM_KEY),
				tag.containsKey(DIMENSION_KEY) ? tag.getString(DIMENSION_KEY) : null,
				coordinates
			);
			default -> throw new IllegalArgumentException(Lang.t("realmscore.route.unknown_prefix"));
		};
		return target.withConnectPortal(connectPortal);
	}

	private static CompoundTag requireKey(CompoundTag tag, String key) {
		if (!tag.containsKey(key)) {
			throw new IllegalArgumentException(Lang.t("realmscore.route.invalid_format"));
		}
		return tag;
	}
}
