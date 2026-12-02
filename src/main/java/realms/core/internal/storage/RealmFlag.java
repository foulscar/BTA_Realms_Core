package realms.core.internal.storage;

import java.util.Arrays;
import java.util.List;

public enum RealmFlag {
	SHARE_PLAYER_SAVES("sharePlayerSaves", true, true),
	UNLOAD_WHEN_IDLE("unloadWhenIdle", true, false),
	LOAD_ON_STARTUP("loadOnStartup", false, true),
	RESPAWN_IN_REALM("respawnInRealm", true, true),
	SAVE_PLAYER_COORDS("savePlayerCoords", false, false);

	public static final List<String> KEYS = Arrays.stream(values()).map(RealmFlag::key).toList();

	private final String key;
	private final boolean templateDefault;
	private final boolean baseValue;

	RealmFlag(String key, boolean templateDefault, boolean baseValue) {
		this.key = key;
		this.templateDefault = templateDefault;
		this.baseValue = baseValue;
	}

	public String key() {
		return key;
	}

	public boolean templateDefault() {
		return templateDefault;
	}

	public boolean baseValue() {
		return baseValue;
	}

	public static RealmFlag of(String key) {
		return Arrays.stream(values()).filter(flag -> flag.key.equals(key)).findFirst().orElse(null);
	}
}
