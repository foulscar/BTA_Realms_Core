package realms.core.internal.util;

import net.minecraft.core.lang.I18n;

public final class Lang {
	private Lang() {
	}

	public static String t(String key, Object... args) {
		try {
			return I18n.getInstance().translateKeyAndFormat(key, args);
		} catch (AssertionError | NullPointerException e) {
			return String.format(key, args);
		}
	}
}
