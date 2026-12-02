package realms.core.internal.route;

import realms.core.internal.realm.Realm;
import realms.core.internal.util.Lang;
import net.minecraft.core.util.helper.DyeColor;
import org.joml.Vector3dc;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;

import static realms.core.internal.realm.RealmInstanceManager.loadRealmDimension;
import static realms.core.internal.realm.RealmInstanceManager.requirePersistentRealm;
import static realms.core.internal.route.RealmRoutes.EXPLICIT_TRANSFER;
import static realms.core.internal.route.RealmRoutes.TRANSFER_COORDINATES;

public final class RealmTransfer {
	private RealmTransfer() {
	}

	public static void sendPlayerToRealm(MinecraftServer server, PlayerServer player, String realmId, DyeColor portalColor) {
		sendPlayerToRealm(server, player, realmId, null, portalColor, null);
	}

	public static void sendPlayerToRealm(MinecraftServer server, PlayerServer player, String realmId, String dimensionId, DyeColor portalColor) {
		sendPlayerToRealm(server, player, realmId, dimensionId, portalColor, null);
	}

	public static void sendPlayerToRealm(MinecraftServer server, PlayerServer player, String realmId, String dimensionId, DyeColor portalColor, Vector3dc coordinates) {
		Realm realmInstance = requirePersistentRealm(server, realmId);
		String target = dimensionId == null ? realmInstance.originDimensionId : dimensionId;
		int runtimeId = loadRealmDimension(server, realmId, target);
		if (runtimeId < 0) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.realm_cannot_load_dimension", realmId, target));
		}
		sendPlayerToDimension(server, player, runtimeId, portalColor, coordinates);
	}

	public static void sendPlayerToDimension(MinecraftServer server, PlayerServer player, int dimensionId, DyeColor portalColor) {
		sendPlayerToDimension(server, player, dimensionId, portalColor, null);
	}

	public static void sendPlayerToDimension(MinecraftServer server, PlayerServer player, int dimensionId, DyeColor portalColor, Vector3dc coordinates) {
		boolean previous = EXPLICIT_TRANSFER.get();
		Vector3dc previousCoordinates = TRANSFER_COORDINATES.get();
		EXPLICIT_TRANSFER.set(true);
		TRANSFER_COORDINATES.set(coordinates);
		try {
			server.playerList.sendPlayerToOtherDimension(player, dimensionId, portalColor, false);
		} finally {
			EXPLICIT_TRANSFER.set(previous);
			if (previousCoordinates == null) {
				TRANSFER_COORDINATES.remove();
			} else {
				TRANSFER_COORDINATES.set(previousCoordinates);
			}
		}
	}
}
