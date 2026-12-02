package realms.core.internal.route;

import realms.core.internal.realm.RealmDimension;
import realms.core.internal.realm.RealmRegistry;
import realms.core.internal.util.Lang;
import realms.core.internal.util.Vectors;
import org.joml.Vector3dc;

public record RouteTarget(Kind kind, Integer runtimeDimensionId, String realmId, String dimensionId, Vector3dc coordinates) {
	enum Kind {
		GLOBAL,
		LOCAL,
		REALM
	}

	public static RouteTarget dimension(int dimensionId, Vector3dc coordinates) {
		return new RouteTarget(Kind.GLOBAL, dimensionId, null, null, coordinates);
	}

	public static RouteTarget local(String dimensionId, Vector3dc coordinates) {
		RealmDimension.validateDimensionId(dimensionId);
		return new RouteTarget(Kind.LOCAL, null, null, dimensionId, coordinates);
	}

	public static RouteTarget realm(String realmId, String dimensionId, Vector3dc coordinates) {
		RealmRegistry.validateRealmId(realmId);
		if (dimensionId != null) {
			RealmDimension.validateDimensionId(dimensionId);
		}
		return new RouteTarget(Kind.REALM, null, realmId, dimensionId, coordinates);
	}

	public static RouteTarget parse(String value) {
		if (value == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.route.missing"));
		}
		String[] parts = value.split(";", -1);
		if (parts.length > 2 || parts[0].isBlank()) {
			throw new IllegalArgumentException(Lang.t("realmscore.route.invalid_format"));
		}
		Vector3dc coordinates = null;
		if (parts.length == 2) {
			if (!parts[1].startsWith("coordinates=")) {
				throw new IllegalArgumentException(Lang.t("realmscore.route.invalid_option"));
			}
			String[] coordinateParts = parts[1].substring("coordinates=".length()).split(",", -1);
			if (coordinateParts.length != 3) {
				throw new IllegalArgumentException(Lang.t("realmscore.route.coordinates_missing"));
			}
			coordinates = Vectors.checked(
				Double.parseDouble(coordinateParts[0]),
				Double.parseDouble(coordinateParts[1]),
				Double.parseDouble(coordinateParts[2])
			);
		}
		String destination = parts[0];
		if (destination.startsWith("dimension:")) {
			return dimension(Integer.parseInt(destination.substring("dimension:".length())), coordinates);
		}
		if (destination.startsWith("local:")) {
			return local(destination.substring("local:".length()), coordinates);
		}
		if (destination.startsWith("realm:")) {
			String[] realmParts = destination.substring("realm:".length()).split(":", -1);
			if (realmParts.length > 2) {
				throw new IllegalArgumentException(Lang.t("realmscore.route.realm_format"));
			}
			return realm(realmParts[0], realmParts.length == 2 ? realmParts[1] : null, coordinates);
		}
		throw new IllegalArgumentException(Lang.t("realmscore.route.unknown_prefix"));
	}

	public String serialize() {
		String destination = switch (this.kind) {
			case GLOBAL -> "dimension:" + this.runtimeDimensionId;
			case LOCAL -> "local:" + this.dimensionId;
			case REALM -> "realm:" + this.realmId + (this.dimensionId == null ? "" : ":" + this.dimensionId);
		};
		if (this.coordinates == null) {
			return destination;
		}
		return destination + ";coordinates=" + this.coordinates.x() + "," + this.coordinates.y() + "," + this.coordinates.z();
	}
}
