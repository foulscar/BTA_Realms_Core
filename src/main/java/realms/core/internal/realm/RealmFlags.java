package realms.core.internal.realm;

import realms.core.internal.storage.RealmFlag;
import realms.core.internal.storage.MetadataTags;
import realms.core.internal.route.RouteTarget;
import realms.core.internal.template.RealmTemplate;
import realms.core.internal.template.RealmTemplateManager;
import realms.core.internal.util.Lang;
import net.minecraft.server.MinecraftServer;
import java.io.IOException;
import java.util.List;
import static realms.core.internal.realm.RealmRegistry.REALMS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.realmExists;
import static realms.core.internal.realm.RealmRegistry.realmKey;
import static realms.core.internal.realm.RealmRegistry.registry;
import static realms.core.internal.realm.RealmRegistry.saveRegistry;
import static realms.core.internal.realm.RealmRegistry.setRealmProperty;
import static realms.core.internal.storage.MetadataTags.DIMENSION_PREFIX;
import static realms.core.internal.storage.MetadataTags.PERSISTENT_PREFIX;
import static realms.core.internal.storage.MetadataTags.ROUTE_PREFIX;
import static realms.core.internal.storage.MetadataTags.WORLD_TYPE_PREFIX;
import static realms.core.internal.route.RealmRoutes.renameRouteTarget;
import static realms.core.internal.route.RealmRoutes.setRoute;
import static realms.core.internal.realm.RealmUnloading.changeWorldType;
import static realms.core.internal.realm.RealmUnloading.discardIfEmpty;
import static realms.core.internal.realm.RealmInstanceManager.ensureLoaded;
import static realms.core.internal.realm.RealmCreation.registerRealm;
import static realms.core.internal.realm.RealmInstanceManager.requirePersistentRealm;
import static realms.core.internal.realm.RealmUnloading.unloadIfIdle;

/** Realm flags and per-dimension persistence. */
public final class RealmFlags {
	private RealmFlags() {
	}

	/** Edit realms take their flags, routes and origin from their template, so they cannot be changed directly. */
	public static void requireNotTemplateEdit(String realmId) {
		Realm realmInstance = REALMS_BY_ID.get(realmId);
		if (realmInstance != null && realmInstance.templateEdit) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.template_edit_fixed", realmId, realmInstance.realmTemplateId));
		}
	}

	public static void setUnloadWhenIdle(MinecraftServer server, String realmId, boolean unloadWhenIdle) throws IOException {
		requireNotTemplateEdit(realmId);
		ensureLoaded(server);
		Realm realmInstance = REALMS_BY_ID.get(realmId);
		if (realmInstance == null) {
			if (!realmExists(realmId)) {
				throw new IllegalArgumentException(Lang.t("realmscore.error.unknown_realm", realmId));
			}
			RealmTemplateManager.requireLoadOnStartup(Lang.t("realmscore.word.owner_realm", realmId), Boolean.parseBoolean(MetadataTags.get(registry, realmKey(realmId, "loadOnStartup"), "false")), unloadWhenIdle, true);
			setRealmProperty(realmId, "unloadWhenIdle", Boolean.toString(unloadWhenIdle));
			saveRegistry();
		} else {
			RealmTemplateManager.requireLoadOnStartup(Lang.t("realmscore.word.owner_realm", realmId), realmInstance.isLoadOnStartup(), unloadWhenIdle, true);
			realmInstance.setUnloadWhenIdle(unloadWhenIdle);
			if (realmInstance.isPersistent()) {
				setRealmProperty(realmId, "unloadWhenIdle", Boolean.toString(unloadWhenIdle));
				saveRegistry();
			}
			unloadIfIdle(server, realmInstance, null);
		}
	}

	public static void setRealmFlag(MinecraftServer server, String realmId, String key, String value) throws IOException {
		requireNotTemplateEdit(realmId);
		Realm realmInstance = requirePersistentRealm(server, realmId);
		try {
			applyKey(server, realmInstance, key, value);
		} finally {
			discardIfEmpty(server, realmInstance);
		}
	}

	/**
	 * Mirrors a template key just set by {@code /realms template set} onto the live edit instances of that template, so
	 * routing and flags apply at once. Edit instances stay temporary: their persistent dimensions are never touched.
	 */
	public static void mirrorTemplateEdit(String templateId, String key, String value) throws IOException {
		for (Realm realmInstance : List.copyOf(REALMS_BY_ID.values())) {
			if (!realmInstance.templateEdit || !templateId.equals(realmInstance.realmTemplateId)) {
				continue;
			}
			if (key.startsWith(ROUTE_PREFIX)) {
				int requestedDimensionId = Integer.parseInt(key.substring(ROUTE_PREFIX.length()));
				setRoute(realmInstance.id, requestedDimensionId, renameRouteTarget(RouteTarget.parse(value), templateId, realmInstance.id));
			} else if (key.equals("origin")) {
				realmInstance.setOriginDimensionId(RealmDimension.idFromStored(value));
			} else {
				RealmFlag flag = RealmFlag.of(key);
				if (flag != null) {
					realmInstance.setFlag(flag, RealmTemplate.load(templateId).flag(flag));
				}
			}
		}
	}

	private static void applyKey(MinecraftServer server, Realm realmInstance, String key, String value) throws IOException {
		if (key.startsWith(PERSISTENT_PREFIX)) {
			setDimensionPersistent(realmInstance, RealmDimension.idFromStored(key.substring(PERSISTENT_PREFIX.length())), parseFlag(key, value));
			return;
		}
		if (key.startsWith(WORLD_TYPE_PREFIX)) {
			changeWorldType(server, realmInstance, key.substring(WORLD_TYPE_PREFIX.length()), value);
			return;
		}
		RealmFlag flag = RealmFlag.of(key);
		if (flag != null) {
			if (realmInstance.isBase()) {
				throw new IllegalArgumentException(Lang.t("realmscore.error.default_flags_fixed", key, flag.baseValue()));
			}
			setFlagValue(server, realmInstance, flag, value);
			return;
		}
		if (key.equals("origin")) {
			setOrigin(realmInstance, value);
			return;
		}
		if (!key.startsWith(ROUTE_PREFIX)) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.unknown_realm_key", key, RealmTemplateManager.FLAG_KEYS));
		}
		int requestedDimensionId = Integer.parseInt(key.substring(ROUTE_PREFIX.length()));
		setRoute(realmInstance.id, requestedDimensionId, RouteTarget.parse(value));
	}

	private static void setOrigin(Realm realmInstance, String value) throws IOException {
		String origin = RealmDimension.idFromStored(value);
		if (realmInstance.getBaseDimensionId(origin) == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_no_dimension", realmInstance.id, value));
		}
		realmInstance.setOriginDimensionId(origin);
		persistRealmProperty(realmInstance, "origin", RealmDimension.storedId(origin));
	}

	static void setDimensionPersistent(Realm realmInstance, String dimensionId, boolean persistent) throws IOException {
		if (realmInstance.getBaseDimensionId(dimensionId) == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_no_dimension", realmInstance.id, dimensionId));
		}
		if (realmInstance.isServerDimension(dimensionId)) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.server_dimensions_persistent"));
		}
		if (realmInstance.getDimension(dimensionId) != null) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.dimension_loaded", dimensionId));
		}
		String key = PERSISTENT_PREFIX + RealmDimension.storedId(dimensionId);
		if (persistent) {
			realmInstance.getPersistentDimensions().add(dimensionId);
			registerRealm(realmInstance);
		} else if (realmInstance.getPersistentDimensions().contains(dimensionId)) {
			RealmTemplateManager.requireLoadOnStartup(Lang.t("realmscore.word.owner_realm", realmInstance.id), realmInstance.isLoadOnStartup(), realmInstance.isUnloadWhenIdle(), realmInstance.getPersistentDimensions().size() > 1);
			realmInstance.getPersistentDimensions().remove(dimensionId);
			MetadataTags.remove(registry, realmInstance.registryKey(key));
			MetadataTags.remove(registry, realmInstance.registryKey(DIMENSION_PREFIX + dimensionId));
			if (realmInstance.isPersistent()) {
				saveRegistry();
			} else {
				realmInstance.clearRegistry();
				saveRegistry();
			}
		}
	}

	private static void setFlagValue(MinecraftServer server, Realm realmInstance, RealmFlag flag, String value) throws IOException {
		String key = flag.key();
		boolean enabled = parseFlag(key, value);
		switch (flag) {
			case UNLOAD_WHEN_IDLE -> setUnloadWhenIdle(server, realmInstance.id, enabled);
			case LOAD_ON_STARTUP -> {
				RealmTemplateManager.requireLoadOnStartup(Lang.t("realmscore.word.owner_realm", realmInstance.id), enabled, realmInstance.isUnloadWhenIdle(), realmInstance.isPersistent());
				realmInstance.setLoadOnStartup(enabled);
				persistRealmProperty(realmInstance, key, value);
			}
			case SHARE_PLAYER_SAVES, RESPAWN_IN_REALM -> {
				realmInstance.setFlag(flag, enabled);
				persistRealmProperty(realmInstance, key, value);
			}
			case SAVE_PLAYER_COORDS -> {
				if (!enabled && !realmInstance.sharePlayerSaves) {
					throw new IllegalArgumentException(Lang.t("realmscore.error.save_player_coords_requires_share"));
				}
				realmInstance.setSavePlayerCoords(enabled);
				persistRealmProperty(realmInstance, key, value);
			}
		}
	}

	public static boolean realmFlag(String realmId, RealmFlag flag) {
		if (realmId.equals(Realm.BASE_REALM_ID)) {
			return flag.baseValue();
		}
		return Boolean.parseBoolean(MetadataTags.get(registry, realmKey(realmId, flag.key()), String.valueOf(flag.templateDefault())));
	}

	private static boolean parseFlag(String key, String value) {
		if (!value.equals("true") && !value.equals("false")) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.must_be_boolean", key));
		}
		return Boolean.parseBoolean(value);
	}

	private static void persistRealmProperty(Realm realmInstance, String key, String value) throws IOException {
		if (realmInstance.isPersistent()) {
			realmInstance.setProperty(key, value);
			saveRegistry();
		}
	}
}
