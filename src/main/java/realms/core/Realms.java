package realms.core;

import net.minecraft.core.util.helper.DyeColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3dc;
import realms.core.internal.realm.RealmRegistry;
import realms.core.internal.route.RealmTransfer;
import realms.core.internal.util.Vectors;

/**
 * Entry points of the public API of Realms! Core, which is {@code realms.core}; everything in {@code realms.core.internal}
 * is an implementation detail and may change without notice.
 *
 * <p>{@link Realm}, {@link Template} and {@link RealmDimension} are handles identified by {@link RealmId}, {@link TemplateId}
 * and a dimension ID. They wrap BTA's own worlds and {@code Dimension}s; BTA still creates and runs them. Positions are JOML's
 * {@link Vector3dc}, as BTA uses. This class translates BTA runtime dimension IDs, the IDs of BTA's {@code Dimension}s.
 */
public final class Realms {
	private Realms() {
	}

	public static boolean isRealmDimension(int runtimeDimensionId) {
		return RealmRegistry.isRealmDimension(runtimeDimensionId);
	}

	/** The realm a BTA dimension belongs to, or null if it is not a realm dimension. */
	@Nullable
	public static Realm getRealm(int runtimeDimensionId) {
		String realm = RealmRegistry.getRealmId(runtimeDimensionId);
		return realm == null ? null : Realm.of(RealmId.of(realm));
	}

	/** The realm dimension a BTA dimension is, or null if it is not a realm dimension. */
	@Nullable
	public static RealmDimension getDimension(int runtimeDimensionId) {
		return RealmDimension.fromRuntimeId(runtimeDimensionId);
	}

	/** Sends the player to a BTA dimension; routing is bypassed. A null position keeps the player's own. */
	public static void sendPlayerToDimension(@NotNull MinecraftServer server, @NotNull PlayerServer player, int runtimeDimensionId, @NotNull DyeColor portalColor, @Nullable Vector3dc position) {
		RealmTransfer.sendPlayerToDimension(server, player, runtimeDimensionId, portalColor, Vectors.copyOf(position));
	}
}
