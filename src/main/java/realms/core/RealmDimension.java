package realms.core;

import net.minecraft.core.util.helper.DyeColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.world.WorldServer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3dc;
import realms.core.internal.realm.RealmInstanceManager;
import realms.core.internal.realm.RealmRegistry;
import realms.core.internal.route.RealmTransfer;
import realms.core.internal.util.Vectors;

import java.util.Objects;

/**
 * A handle to one dimension of a {@link Realm}, such as {@code DEFAULT:overworld}. It wraps a BTA {@code Dimension} that is
 * created when the dimension is first loaded; {@link #getWorld()} returns BTA's world for it.
 */
public final class RealmDimension {
	private final Realm realm;
	private final String id;

	private RealmDimension(Realm realm, String id) {
		this.realm = realm;
		this.id = id;
	}

	/** The dimension ID is validated here. */
	@NotNull
	public static RealmDimension of(@NotNull Realm realm, @NotNull String id) {
		realms.core.internal.realm.RealmDimension.validateDimensionId(id);
		return new RealmDimension(Objects.requireNonNull(realm), id);
	}

	/** The realm dimension a BTA dimension ID belongs to, or null if it is not a realm dimension. */
	@Nullable
	public static RealmDimension fromRuntimeId(int runtimeDimensionId) {
		String realmId = RealmRegistry.getRealmId(runtimeDimensionId);
		return realmId == null ? null : of(Realm.of(RealmId.of(realmId)), RealmRegistry.getDimensionId(runtimeDimensionId));
	}

	@NotNull
	public Realm getRealm() {
		return realm;
	}

	@NotNull
	public String getId() {
		return id;
	}

	/** The BTA dimension ID this dimension is based on, or null if the realm or dimension is unknown. */
	@Nullable
	public Integer getBaseDimensionId() {
		var loaded = RealmRegistry.getRealm(realm.getId().value());
		return loaded == null ? null : loaded.getBaseDimensionId(id);
	}

	public boolean isLoaded() {
		return getRuntimeDimensionId() >= 0;
	}

	/** The ID of the BTA {@code Dimension} while loaded, or -1. */
	public int getRuntimeDimensionId() {
		return RealmRegistry.getRuntimeDimensionIdIfLoaded(realm.getId().value(), id);
	}

	/** Loads the dimension if needed and returns its runtime ID, or -1 if it cannot be loaded. */
	public int load(@NotNull MinecraftServer server) {
		return RealmInstanceManager.loadRealmDimension(server, realm.getId().value(), id);
	}

	/** BTA's world while loaded, or null. */
	@Nullable
	public WorldServer getWorld() {
		var loaded = RealmRegistry.getRealm(realm.getId().value());
		var dimension = loaded == null ? null : loaded.getDimension(id);
		return dimension == null ? null : dimension.getWorld();
	}

	/** Sends the player here. A null position keeps the player's own. */
	public void sendPlayer(@NotNull MinecraftServer server, @NotNull PlayerServer player, @NotNull DyeColor portalColor, @Nullable Vector3dc position) {
		RealmTransfer.sendPlayerToRealm(server, player, realm.getId().value(), id, portalColor, Vectors.copyOf(position));
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof RealmDimension dimension && realm.equals(dimension.realm) && id.equals(dimension.id);
	}

	@Override
	public int hashCode() {
		return Objects.hash(realm, id);
	}

	@Override
	public String toString() {
		return realm + ":" + id;
	}
}
