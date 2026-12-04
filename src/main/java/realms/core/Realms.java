package realms.core;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3dc;
import realms.core.internal.realm.RealmRegistry;
import realms.core.internal.realm.RealmDimensions;
import realms.core.internal.route.RealmTransfer;
import realms.core.internal.util.Vectors;

import java.nio.file.Path;
import java.util.Optional;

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

	/**
	 * The directory a dimension's chunks are written to, which is where data that belongs to the dimension should be
	 * stored. Empty if the BTA dimension is not a realm dimension, or if its chunks are not written to disk (a
	 * non-persistent realm), in which case the data lasts only as long as the dimension does.
	 */
	public static Optional<Path> getDimensionDataDirectory(int runtimeDimensionId) {
		return Optional.ofNullable(RealmDimensions.getWriteDirectory(runtimeDimensionId));
	}

	/**
	 * The directory where a realm dimension's own data is stored. This is its data directory when that is saved; otherwise
	 * it is the realm's temporary folder, which is deleted with the realm. Empty if the BTA dimension is not a realm
	 * dimension.
	 */
	public static Optional<Path> getDimensionStorageDirectory(int runtimeDimensionId) {
		return Optional.ofNullable(RealmDimensions.getStorageDirectory(runtimeDimensionId));
	}

	/**
	 * The folder of the template dimension a realm dimension was created from. Chunks that are not saved in the realm are
	 * read from this folder. Empty if the BTA dimension is not a realm dimension or its template has no folder for it.
	 */
	public static Optional<Path> getDimensionSourceDirectory(int runtimeDimensionId) {
		return Optional.ofNullable(RealmDimensions.getSourceDirectory(runtimeDimensionId));
	}

	/** Whether a BTA dimension belongs to a personal realm. */
	public static boolean isPersonalDimension(int runtimeDimensionId) {
		return RealmDimensions.isPersonal(runtimeDimensionId);
	}

	/**
	 * The {@code realm:dimension} name of a BTA dimension, such as {@code DEFAULT:overworld} for a base dimension. Null if
	 * the BTA dimension is unknown. Names do not change between runs, unlike runtime IDs, which can be reused.
	 */
	@Nullable
	public static String getDimensionName(int runtimeDimensionId) {
		RealmDimension dimension = RealmDimension.fromRuntimeId(runtimeDimensionId);
		if (dimension != null) {
			return dimension.toString();
		}
		String base = realms.core.internal.realm.RealmDimension.implicitIdFor(runtimeDimensionId);
		return base == null ? null : realms.core.internal.realm.Realm.BASE_REALM_ID + ":" + base;
	}

	/**
	 * The BTA runtime ID of a {@code realm:dimension} name, or -1 if the name is malformed, names no realm or dimension, or
	 * the dimension is not loaded. Numeric dimension IDs are not names and always give -1.
	 */
	public static int getRuntimeDimensionId(@NotNull String name) {
		int separator = name.indexOf(':');
		if (separator < 0) {
			return -1;
		}
		try {
			return RealmDimension.of(Realm.of(RealmId.of(name.substring(0, separator))), name.substring(separator + 1))
				.getRuntimeDimensionId();
		} catch (IllegalArgumentException invalid) {
			return -1;
		}
	}

	/** Sends the player to a BTA dimension; routing is bypassed. A null position keeps the player's own. */
	public static void sendPlayerToDimension(@NotNull MinecraftServer server, @NotNull PlayerServer player, int runtimeDimensionId, @Nullable Vector3dc position) {
		RealmTransfer.sendPlayerToDimension(server, player, runtimeDimensionId, Vectors.copyOf(position));
	}
}
