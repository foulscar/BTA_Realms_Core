package realms.core;

import realms.core.internal.realm.RealmRegistry;

/** The ID of a realm: letters, digits, dots, dashes and underscores. An invalid ID cannot be constructed. */
public record RealmId(String value) {
	public RealmId {
		RealmRegistry.validateRealmId(value);
	}

	public static RealmId of(String value) {
		return new RealmId(value);
	}

	@Override
	public String toString() {
		return value;
	}
}
