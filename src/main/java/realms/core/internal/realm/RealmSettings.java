package realms.core.internal.realm;

import realms.core.internal.command.RealmInfo;
import realms.core.internal.template.RealmTemplateManager;
import realms.core.internal.util.Lang;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.net.command.CommandSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mod-wide settings in {@code config/realmscore.properties}. They are the defaults for templates created afterwards;
 * existing templates keep their own flags.
 */
public final class RealmSettings {
	public static final String DEFAULT_SHARE_PLAYER_SAVES = "defaultSharePlayerSaves";
	public static final String DEFAULT_UNLOAD_WHEN_IDLE = "defaultUnloadWhenIdle";
	public static final String DEFAULT_RESPAWN_IN_REALM = "defaultRespawnInRealm";
	public static final String DEFAULT_SAVE_PLAYER_COORDS = "defaultSavePlayerCoords";
	public static final List<String> KEYS = List.of(DEFAULT_SHARE_PLAYER_SAVES, DEFAULT_UNLOAD_WHEN_IDLE, DEFAULT_RESPAWN_IN_REALM, DEFAULT_SAVE_PLAYER_COORDS);
	public static final String PERSONAL_SHARE_PLAYER_SAVES = "personalSharePlayerSaves";
	public static final String PERSONAL_UNLOAD_WHEN_IDLE = "personalUnloadWhenIdle";
	public static final String PERSONAL_RESPAWN_IN_REALM = "personalRespawnInRealm";
	public static final String PERSONAL_SAVE_PLAYER_COORDS = "personalSavePlayerCoords";
	public static final List<String> PERSONAL_KEYS = List.of(PERSONAL_SHARE_PLAYER_SAVES, PERSONAL_UNLOAD_WHEN_IDLE, PERSONAL_RESPAWN_IN_REALM, PERSONAL_SAVE_PLAYER_COORDS);
	public static final String PERSONAL_REALMS = "personalRealms";
	private static final String PERSONAL_REALM_TEMPLATE = "personalRealmTemplate";
	public static final String NO_TEMPLATE = "none";
	private static final String FILE_NAME = "realmscore.properties";
	static final Logger LOGGER = LoggerFactory.getLogger("realmscore");

	private static Boolean personalRealms;

	private RealmSettings() {
	}

	public static boolean get(String key) throws IOException {
		requireKey(key);
		return Boolean.parseBoolean(load().getProperty(key, DEFAULT_SAVE_PLAYER_COORDS.equals(key) ? "false" : "true"));
	}

	public static void set(String key, String value) throws IOException {
		requireKey(key);
		store(key, value);
	}

	public static boolean personalRealmsEnabled() {
		if (personalRealms == null) {
			try {
				personalRealms = Boolean.parseBoolean(load().getProperty(PERSONAL_REALMS, "false"));
			} catch (IOException exception) {
				LOGGER.warn(Lang.t("realmscore.log.settings_read_failed", FILE_NAME), exception);
				return false;
			}
		}
		return personalRealms;
	}

	public static void setPersonalRealms(String value) throws IOException {
		store(PERSONAL_REALMS, value);
		personalRealms = Boolean.parseBoolean(value);
	}

	static String personalRealmTemplate() throws IOException {
		String value = personalRealmTemplateSetting();
		return value.equals(NO_TEMPLATE) ? RealmTemplateManager.DEFAULT_TEMPLATE : value;
	}

	/** The stored personalTemplate value: a template name, or {@code none} for DEFAULT (the default). */
	private static String personalRealmTemplateSetting() throws IOException {
		String value = load().getProperty(PERSONAL_REALM_TEMPLATE, NO_TEMPLATE).trim();
		return value.isEmpty() ? NO_TEMPLATE : value;
	}

	public static void setPersonalRealmTemplate(String value) throws IOException {
		if (value.equals(NO_TEMPLATE)) {
			save(PERSONAL_REALM_TEMPLATE, NO_TEMPLATE);
			return;
		}
		RealmTemplateManager.requireTemplate(value);
		save(PERSONAL_REALM_TEMPLATE, value);
	}

	public static void send(CommandSource source) throws IOException {
		source.sendMessage(RealmInfo.header(Lang.t("realmscore.settings.header")));
		source.sendMessage(RealmInfo.section(Lang.t("realmscore.settings.flag_defaults"), KEYS.size()));
		for (String key : KEYS) {
			source.sendMessage(RealmInfo.setting(displayName(key), get(key)));
		}
		source.sendMessage(RealmInfo.section(Lang.t("realmscore.settings.personal_flag_defaults"), PERSONAL_KEYS.size()));
		for (String key : PERSONAL_KEYS) {
			source.sendMessage(RealmInfo.setting(displayName(key), get(key)));
		}
		source.sendMessage(RealmInfo.section(Lang.t("realmscore.settings.features"), 2));
		source.sendMessage(RealmInfo.setting(Lang.t("realmscore.info.flag.personal_realms"), personalRealmsEnabled()));
		source.sendMessage(RealmInfo.setting(Lang.t("realmscore.info.flag.personal_template"), personalRealmTemplateSetting()));
	}

	private static String displayName(String key) {
		return switch (key) {
			case DEFAULT_SHARE_PLAYER_SAVES -> Lang.t("realmscore.info.flag.default_share_player_saves");
			case DEFAULT_UNLOAD_WHEN_IDLE -> Lang.t("realmscore.info.flag.default_unload_when_idle");
			case DEFAULT_RESPAWN_IN_REALM -> Lang.t("realmscore.info.flag.default_respawn_in_realm");
			case DEFAULT_SAVE_PLAYER_COORDS -> Lang.t("realmscore.info.flag.default_save_player_coords");
			case PERSONAL_SHARE_PLAYER_SAVES -> Lang.t("realmscore.info.flag.personal_share_player_saves");
			case PERSONAL_RESPAWN_IN_REALM -> Lang.t("realmscore.info.flag.personal_respawn_in_realm");
			case PERSONAL_SAVE_PLAYER_COORDS -> Lang.t("realmscore.info.flag.personal_save_player_coords");
			default -> Lang.t("realmscore.info.flag.personal_unload_when_idle");
		};
	}

	private static void store(String key, String value) throws IOException {
		if (!value.equals("true") && !value.equals("false")) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.must_be_boolean", key));
		}
		save(key, value);
	}

	private static void save(String key, String value) throws IOException {
		Properties properties = load();
		properties.setProperty(key, value);
		Path file = configFile();
		Files.createDirectories(file.getParent());
		try (OutputStream output = Files.newOutputStream(file)) {
			properties.store(output, Lang.t("realmscore.settings.file_comment"));
		}
	}

	private static void requireKey(String key) {
		if (!KEYS.contains(key) && !PERSONAL_KEYS.contains(key)) {
			throw new IllegalArgumentException(Lang.t("realmscore.error.unknown_setting", key, String.join(", ", KEYS) + ", " + String.join(", ", PERSONAL_KEYS)));
		}
	}

	static Properties load() throws IOException {
		Properties properties = new Properties();
		Path file = configFile();
		if (Files.isRegularFile(file)) {
			try (InputStream input = Files.newInputStream(file)) {
				properties.load(input);
			}
		}
		return properties;
	}

	private static Path configFile() {
		return FabricLoader.getInstance().getGameDir().resolve("config").resolve(FILE_NAME);
	}
}
