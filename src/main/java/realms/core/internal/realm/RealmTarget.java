package realms.core.internal.realm;

/** A realm, or one named dimension of it, as typed in commands: {@code realm} or {@code realm:dimension}. */
public record RealmTarget(String realm, String dimension) {
	public static RealmTarget parse(String value) {
		int separator = value.indexOf(':');
		if (separator < 0) {
			return new RealmTarget(value, null);
		}
		String dimension = value.substring(separator + 1);
		RealmDimension.validateDimensionId(dimension);
		return new RealmTarget(value.substring(0, separator), dimension);
	}

	public String dimensionOr(String fallback) {
		return dimension == null ? fallback : dimension;
	}
}
