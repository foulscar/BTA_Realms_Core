package realms.core;

import realms.core.internal.realm.RealmCreation;
import realms.core.internal.realm.RealmFlags;
import static realms.core.internal.realm.RealmFlags.setUnloadWhenIdle;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3dc;
import realms.core.internal.realm.RealmRegistry;
import realms.core.internal.route.RealmRoutes;
import realms.core.internal.route.RealmTransfer;
import realms.core.internal.route.RouteTarget;
import realms.core.internal.util.Vectors;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/**
 * A handle to a realm by {@link RealmId}. A realm groups the BTA dimensions and worlds it loads, plus its template, origin,
 * flags and routes; BTA still creates and runs the worlds. A handle stays valid when the realm is not loaded.
 */
public final class Realm {
	private final RealmId id;

	private Realm(RealmId id) {
		this.id = id;
	}

	@NotNull
	public static Realm of(@NotNull RealmId id) {
		return new Realm(Objects.requireNonNull(id));
	}

	/** Creates a realm from a template; its dimensions are persistent as the template defines (null means {@link Template#DEFAULT}); a null ID generates one. */
	@NotNull
	public static Realm create(@NotNull MinecraftServer server, @Nullable RealmId id, @Nullable Template template) throws IOException {
		var created = RealmCreation.createRealm(server, id == null ? null : id.value(), template == null ? null : template.getId().value());
		return of(RealmId.of(created.id));
	}

	@NotNull
	public RealmId getId() {
		return id;
	}

	public boolean isLoaded() {
		return RealmRegistry.getRealm(id.value()) != null;
	}

	/** The template the realm was created from, or null if the realm is not loaded. */
	@Nullable
	public Template getTemplate() {
		var loaded = RealmRegistry.getRealm(id.value());
		return loaded == null ? null : Template.of(TemplateId.of(loaded.realmTemplateId));
	}

	/** The dimension players enter the realm in, or null if the realm is not loaded. */
	@Nullable
	public RealmDimension getOriginDimension() {
		var loaded = RealmRegistry.getRealm(id.value());
		return loaded == null ? null : getDimension(loaded.originDimensionId);
	}

	@NotNull
	public RealmDimension getDimension(@NotNull String dimensionId) {
		return RealmDimension.of(this, dimensionId);
	}

	/** Every dimension the realm can load, loaded or not. Empty if the realm is not loaded. */
	@NotNull
	public List<RealmDimension> getDimensions() {
		var loaded = RealmRegistry.getRealm(id.value());
		return loaded == null ? List.of() : loaded.getDimensionIds().stream().map(this::getDimension).toList();
	}

	/** Defines a new custom dimension, based on a BTA dimension; it is created when first loaded. Persistent realms only. */
	@NotNull
	public RealmDimension addDimension(@NotNull MinecraftServer server, @NotNull String dimensionId, int baseDimensionId, @Nullable String worldType) throws IOException {
		RealmCreation.addRealmDimension(server, id.value(), dimensionId, baseDimensionId, worldType, null);
		return getDimension(dimensionId);
	}

	/** Edits a realm flag, as {@code /realms instance set} does. */
	public void setFlag(@NotNull MinecraftServer server, @NotNull String key, @NotNull String value) throws IOException {
		RealmFlags.setRealmFlag(server, id.value(), key, value);
	}

	public void setUnloadWhenIdle(@NotNull MinecraftServer server, boolean unloadWhenIdle) throws IOException {
		RealmFlags.setUnloadWhenIdle(server, id.value(), unloadWhenIdle);
	}

	/** Sends the player to the realm's origin dimension. */
	public void sendPlayer(@NotNull MinecraftServer server, @NotNull PlayerServer player) {
		RealmTransfer.sendPlayerToRealm(server, player, id.value());
	}

	/** Routes a BTA dimension of the realm to a local dimension by its BTA ID. A null position keeps the player's own. */
	public void routeToBtaDimension(int requestedDimensionId, int destinationDimensionId, @Nullable Vector3dc position) throws IOException {
		RealmFlags.requireNotTemplateEdit(id.value());
		String destinationId = realms.core.internal.realm.RealmDimension.implicitIdFor(destinationDimensionId);
		if (destinationId == null) {
			throw new IllegalArgumentException("No dimension has BTA id " + destinationDimensionId);
		}
		RealmRoutes.setRoute(id.value(), requestedDimensionId, RouteTarget.local(destinationId, Vectors.copyOf(position)));
	}

	/** Routes a BTA dimension of the realm to a dimension of the same realm. */
	public void routeToLocal(int requestedDimensionId, @NotNull RealmDimension destination, @Nullable Vector3dc position) throws IOException {
		RealmFlags.requireNotTemplateEdit(id.value());
		RealmRoutes.setRoute(id.value(), requestedDimensionId, RouteTarget.local(destination.getId(), Vectors.copyOf(position)));
	}

	/** Routes a BTA dimension of the realm to a dimension of any realm. */
	public void routeTo(int requestedDimensionId, @NotNull RealmDimension destination, @Nullable Vector3dc position) throws IOException {
		RealmFlags.requireNotTemplateEdit(id.value());
		RealmRoutes.setRoute(id.value(), requestedDimensionId, RouteTarget.realm(destination.getRealm().getId().value(), destination.getId(), Vectors.copyOf(position)));
	}

	/** Routes a BTA dimension of the realm to the origin dimension of another realm. */
	public void routeTo(int requestedDimensionId, @NotNull Realm destination, @Nullable Vector3dc position) throws IOException {
		RealmFlags.requireNotTemplateEdit(id.value());
		RealmRoutes.setRoute(id.value(), requestedDimensionId, RouteTarget.realm(destination.id.value(), null, Vectors.copyOf(position)));
	}

	public void clearRoute(int requestedDimensionId) throws IOException {
		RealmFlags.requireNotTemplateEdit(id.value());
		RealmRoutes.clearRoute(id.value(), requestedDimensionId);
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Realm realm && id.equals(realm.id);
	}

	@Override
	public int hashCode() {
		return id.hashCode();
	}

	@Override
	public String toString() {
		return id.toString();
	}
}
