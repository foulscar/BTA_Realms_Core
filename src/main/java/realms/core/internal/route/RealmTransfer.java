package realms.core.internal.route;

import realms.core.internal.realm.Realm;
import realms.core.internal.util.Lang;
import org.joml.Vector3dc;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;

import static realms.core.internal.realm.RealmInstanceManager.loadRealmDimension;
import static realms.core.internal.realm.RealmInstanceManager.requirePersistentRealm;
import static realms.core.internal.route.RealmRoutes.EXPLICIT_TRANSFER;
import static realms.core.internal.route.RealmRoutes.TRANSFER_COORDINATES;
import static realms.core.internal.route.RealmRoutes.TRANSFER_LANDING;

public final class RealmTransfer {
	private RealmTransfer() {
	}

	public static void sendPlayerToRealm(MinecraftServer server, PlayerServer player, String realmId) {
		sendPlayerToRealm(server, player, realmId, null, null);
	}

	public static void sendPlayerToRealm(MinecraftServer server, PlayerServer player, String realmId, String dimensionId) {
		sendPlayerToRealm(server, player, realmId, dimensionId, null);
	}

	public static void sendPlayerToRealm(MinecraftServer server, PlayerServer player, String realmId, String dimensionId, Vector3dc coordinates) {
		Realm realmInstance = requirePersistentRealm(server, realmId);
		String target = dimensionId == null ? realmInstance.originDimensionId : dimensionId;
		int runtimeId = loadRealmDimension(server, realmId, target);
		if (runtimeId < 0) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_cannot_load_dimension", realmId, target));
		}
		sendPlayerToDimension(server, player, runtimeId, coordinates);
	}

	public static void sendPlayerToDimension(MinecraftServer server, PlayerServer player, int dimensionId) {
		sendPlayerToDimension(server, player, dimensionId, null);
	}

	public static void sendPlayerToDimension(MinecraftServer server, PlayerServer player, int dimensionId, Vector3dc coordinates) {
		sendPlayerToDimension(server, player, dimensionId, coordinates, false);
	}

	/** Sends the player to a spot as a normal arrival would: routes are bypassed, but the spot is snapped to ground and held. */
	public static void sendPlayerToLanding(MinecraftServer server, PlayerServer player, int dimensionId, Vector3dc coordinates) {
		sendPlayerToDimension(server, player, dimensionId, coordinates, true);
	}

	private static void sendPlayerToDimension(MinecraftServer server, PlayerServer player, int dimensionId, Vector3dc coordinates, boolean landing) {
		boolean previous = EXPLICIT_TRANSFER.get();
		boolean previousLanding = TRANSFER_LANDING.get();
		Vector3dc previousCoordinates = TRANSFER_COORDINATES.get();
		EXPLICIT_TRANSFER.set(true);
		TRANSFER_LANDING.set(landing);
		TRANSFER_COORDINATES.set(coordinates);
		try {
			// No portal is generated for explicit transfers, so no portal colour applies.
			server.playerList.sendPlayerToOtherDimension(player, dimensionId, null, false);
		} finally {
			EXPLICIT_TRANSFER.set(previous);
			TRANSFER_LANDING.set(previousLanding);
			if (previousCoordinates == null) {
				TRANSFER_COORDINATES.remove();
			} else {
				TRANSFER_COORDINATES.set(previousCoordinates);
			}
		}
	}
}
