package realms.core.internal.util;

import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class Vectors {
	private Vectors() {
	}

	public static Vector3dc checked(double x, double y, double z) {
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.transfer_coordinates_finite"));
		}
		return new Vector3d(x, y, z);
	}

	public static Vector3dc copyOf(Vector3dc position) {
		return position == null ? null : checked(position.x(), position.y(), position.z());
	}
}
