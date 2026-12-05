package realms.core.internal.route;

import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.storage.MetadataTags;
import realms.core.internal.util.Lang;
import org.joml.Vector3dc;

import java.io.IOException;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static realms.core.internal.realm.RealmRestore.loadPersistentRealm;
import static realms.core.internal.realm.RealmInstanceManager.loadRealmDimension;
import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.WORLD_METADATA_FILE;
import static realms.core.internal.realm.RealmRegistry.getRealm;
import static realms.core.internal.realm.RealmRegistry.loadedServer;
import static realms.core.internal.realm.RealmRegistry.realmIdOfKey;
import static realms.core.internal.realm.RealmRegistry.realmKey;
import static realms.core.internal.realm.RealmRegistry.registry;
import static realms.core.internal.realm.RealmRegistry.requireRealm;
import static realms.core.internal.realm.RealmRegistry.saveRegistry;

public final class RealmRoutes {
	static final Logger LOGGER = LoggerFactory.getLogger("realmscore");

	private RealmRoutes() {
	}

	static final ThreadLocal<Boolean> EXPLICIT_TRANSFER = ThreadLocal.withInitial(() -> false);

	static final ThreadLocal<Vector3dc> TRANSFER_COORDINATES = new ThreadLocal<>();

	/** Set for transfers whose coordinates are a landing spot: the player is snapped to ground and held like any arrival. */
	static final ThreadLocal<Boolean> TRANSFER_LANDING = ThreadLocal.withInitial(() -> false);

	/** Set when the resolved route has connectPortal=false, so the transfer arrives without a portal. */
	static final ThreadLocal<Boolean> TRANSFER_BYPASS_PORTAL = new ThreadLocal<>();

	public static boolean bypassesPortalConnection() {
		return Boolean.TRUE.equals(TRANSFER_BYPASS_PORTAL.get());
	}

	public static void clearRoute(String realmId, int requestedDimensionId) throws IOException {
		changeRoute(requireRealm(realmId), requestedDimensionId, null);
	}

	public static void setRoute(String realmId, int requestedDimensionId, RouteTarget target) throws IOException {
		changeRoute(requireRealm(realmId), requestedDimensionId, target);
	}

	private static void changeRoute(Realm realmInstance, int requestedDimensionId, RouteTarget target) throws IOException {
		RouteTarget previous = target == null ? realmInstance.routes.remove(requestedDimensionId) : realmInstance.routes.put(requestedDimensionId, target);
		if (!realmInstance.isPersistent()) {
			return;
		}
		storeRoute(realmInstance, requestedDimensionId, target);
		try {
			saveRegistry();
		} catch (IOException exception) {
			if (previous == null) {
				realmInstance.routes.remove(requestedDimensionId);
			} else {
				realmInstance.routes.put(requestedDimensionId, previous);
			}
			storeRoute(realmInstance, requestedDimensionId, previous);
			throw exception;
		}
	}

	private static void storeRoute(Realm realm, int requestedDimensionId, RouteTarget route) {
		if (route == null) {
			MetadataTags.remove(registry, realm.routeKey(requestedDimensionId));
		} else {
			MetadataTags.setRoute(registry, realm.routeKey(requestedDimensionId), route);
		}
	}

	public static Realm realmOfDimension(int dimensionId) {
		RealmDimension dimension = DIMENSIONS_BY_ID.get(dimensionId);
		if (dimension != null) {
			return dimension.realm;
		}
		return RealmDimension.implicitIdFor(dimensionId) != null ? getRealm(Realm.BASE_REALM_ID) : null;
	}

	public static boolean inSameRealm(int dimensionA, int dimensionB) {
		Realm realm = realmOfDimension(dimensionA);
		return realm != null && realm == realmOfDimension(dimensionB);
	}

	public static int resolveTransferTarget(int sourceDimensionId, int targetDimensionId) {
		if (EXPLICIT_TRANSFER.get()) {
			TRANSFER_BYPASS_PORTAL.remove();
			return targetDimensionId;
		}
		Realm sourceRealm = realmOfDimension(sourceDimensionId);
		if (sourceRealm == null) {
			TRANSFER_COORDINATES.remove();
			TRANSFER_BYPASS_PORTAL.remove();
			return targetDimensionId;
		}
		RouteTarget route = sourceRealm.routes.get(targetDimensionId);
		if (route != null) {
			TRANSFER_COORDINATES.set(route.coordinates());
			TRANSFER_BYPASS_PORTAL.set(!route.connectPortal());
			return resolveRouteTarget(sourceRealm, route);
		}
		TRANSFER_COORDINATES.remove();
		TRANSFER_BYPASS_PORTAL.remove();
		return resolveLocalDimension(sourceRealm, targetDimensionId);
	}

	public static int resolveRespawnTarget(int sourceDimensionId, int targetDimensionId) {
		Realm sourceRealm = realmOfDimension(sourceDimensionId);
		if (sourceRealm == null) {
			return targetDimensionId;
		}
		RouteTarget route = sourceRealm.routes.get(targetDimensionId);
		if (route != null) {
			return resolveRouteTarget(sourceRealm, route);
		}
		if (!sourceRealm.isRespawnInRealm()) {
			return targetDimensionId;
		}
		if (realmOfDimension(targetDimensionId) == sourceRealm) {
			return targetDimensionId;
		}
		return resolveLocalDimension(sourceRealm, targetDimensionId);
	}

	private static int resolveRouteTarget(Realm sourceRealm, RouteTarget route) {
		return switch (route.kind()) {
			case LOCAL -> requireLoadedDimension(sourceRealm.id, route.dimensionId() == null ? sourceRealm.originDimensionId : route.dimensionId());
			case REALM -> {
				Realm destination = loadPersistentRealm(loadedServer, route.realmId());
				if (destination == null) {
					throw new IllegalStateException(Lang.t("realmscore.route.realm_unavailable", route.realmId()));
				}
				yield requireLoadedDimension(destination.id, route.dimensionId() == null ? destination.originDimensionId : route.dimensionId());
			}
		};
	}

	private static int requireLoadedDimension(String realmId, String dimensionId) {
		int runtimeId = loadRealmDimension(loadedServer, realmId, dimensionId);
		if (runtimeId < 0) {
			throw new IllegalStateException(Lang.t("realmscore.route.dimension_unavailable", dimensionId, realmId));
		}
		return runtimeId;
	}

	static int resolveLocalDimension(Realm realmInstance, int requestedDimensionId) {
		if (loadedServer == null) {
			return requestedDimensionId;
		}
		String dimensionId = RealmDimension.implicitIdFor(requestedDimensionId);
		if (dimensionId == null) {
			LOGGER.warn(Lang.t("realmscore.log.route_dimension_missing", realmInstance.id, requestedDimensionId, requestedDimensionId));
			return requestedDimensionId;
		}
		int runtimeId = loadRealmDimension(loadedServer, realmInstance.id, dimensionId);
		if (runtimeId < 0) {
			LOGGER.warn(Lang.t("realmscore.log.route_dimension_unavailable", realmInstance.id, dimensionId, requestedDimensionId));
			return requestedDimensionId;
		}
		return runtimeId;
	}

	public static Map<Integer, RouteTarget> loadRegistryRoutes(String realmId) throws IOException {
		return MetadataTags.readRoutes(registry, realmKey(realmId, MetadataTags.ROUTE_PREFIX), key -> realmId.equals(realmIdOfKey(key)), WORLD_METADATA_FILE);
	}

	public static RouteTarget renameRouteTarget(RouteTarget target, String oldId, String newId) {
		if (target.kind() != RouteTarget.Kind.REALM || !oldId.equals(target.realmId())) {
			return target;
		}
		return RouteTarget.realm(newId, target.dimensionId(), target.coordinates()).withConnectPortal(target.connectPortal());
	}

	public static void saveRoutes(Realm realmInstance) {
		for (Map.Entry<Integer, RouteTarget> route : realmInstance.routes.entrySet()) {
			MetadataTags.setRoute(registry, realmInstance.routeKey(route.getKey()), route.getValue());
		}
	}
}
