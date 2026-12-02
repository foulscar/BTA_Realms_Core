package realms.core.internal.command;

import realms.core.internal.storage.RealmFlag;
import java.util.EnumSet;
import static realms.core.internal.realm.RealmFlags.realmFlag;
import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.route.RouteTarget;
import realms.core.internal.storage.MetadataTags;
import realms.core.internal.template.RealmTemplate;
import realms.core.internal.template.RealmTemplateManager;
import realms.core.internal.util.Lang;
import net.minecraft.core.net.command.CommandSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

import static realms.core.internal.realm.RealmRestore.loadRegistryDimensions;
import static realms.core.internal.realm.RealmRegistry.REALMS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.getRealm;
import static realms.core.internal.realm.RealmRegistry.listLoadedRealmIds;
import static realms.core.internal.realm.RealmRegistry.realmIdOfKey;
import static realms.core.internal.realm.RealmRegistry.realmKey;
import static realms.core.internal.realm.RealmRegistry.registry;

/**
 * Formats realm and template output with colour only: §a for realm and template names, §6 for headers and labels,
 * §2 for dimension names, §8 for branch characters, §9 for flag names, §d for true and §e for false.
 */
public final class RealmInfo {
	private static final String INDENT = "§r    ";

	private RealmInfo() {
	}

	static void sendOverview(CommandSource source) {
		source.sendMessage(section(Lang.t("realmscore.info.loaded_realms"), listLoadedRealmIds().size()));
		try {
			source.sendMessage(section(Lang.t("realmscore.info.templates"), RealmTemplateManager.listTemplates().size()));
		} catch (IOException exception) {
			source.sendMessage(Lang.t("realmscore.info.unable_list_templates", exception.getMessage()));
		}
	}

	static void sendRealmList(CommandSource source) {
		List<String> names = listLoadedRealmIds();
		source.sendMessage(section(Lang.t("realmscore.info.loaded_realms"), names.size()));
		if (names.isEmpty()) {
			source.sendMessage(branch() + Lang.t("realmscore.info.none"));
		}
		for (String name : names) {
			source.sendMessage(branch() + title(name));
		}
	}

	static void sendTemplateList(CommandSource source) {
		try {
			List<String> names = RealmTemplateManager.listTemplates();
			source.sendMessage(section(Lang.t("realmscore.info.templates"), names.size()));
			names.forEach(name -> source.sendMessage(branch() + title(name)));
		} catch (IOException exception) {
			source.sendMessage(Lang.t("realmscore.info.unable_list_templates", exception.getMessage()));
		}
	}

	static void sendRealmDetails(CommandSource source, String name) {
		Realm loaded = getRealm(name);
		lines(loaded != null ? describeLoaded(loaded) : describeUnloaded(name)).forEach(source::sendMessage);
	}

	static void sendTemplateDetails(CommandSource source, String name) {
		lines(describeTemplate(name)).forEach(source::sendMessage);
	}

	private record Entry(String heading, List<String> children) {
	}

	private static List<String> lines(Entry entry) {
		List<String> lines = new ArrayList<>();
		lines.add(entry.heading);
		for (String child : entry.children) {
			lines.add(child.startsWith(" ") ? INDENT + branch() + child.substring(1) : branch() + child);
		}
		return lines;
	}

	private static Entry describeLoaded(Realm realm) {
		List<String> children = new ArrayList<>();
		String tags = Lang.t(realm.isPersistent() ? "realmscore.info.tag.persistent" : "realmscore.info.tag.temporary");
		if (realm.templateEdit) {
			tags += " " + Lang.t("realmscore.info.tag.template_edit");
		}
		if (realm.isBase()) {
			tags += " " + Lang.t("realmscore.info.tag.server_world");
		}
		children.add(label(Lang.t("realmscore.info.label.dimensions")));
		for (String dimension : realm.getDimensionIds()) {
			children.add(" " + dimensionLine(dimension, realm.isDimensionPersistent(dimension), realm.runtimeDimensionIdIfLoaded(dimension) >= 0));
		}
		children.add(label(Lang.t("realmscore.info.label.origin")) + dimension(realm.originDimensionId));
		children.add(label(Lang.t("realmscore.info.label.template")) + (realm.realmTemplateId == null ? Lang.t("realmscore.info.none") : title(realm.realmTemplateId)));
		addFlags(children, realm::storedFlag);
		addRoutes(children, realm.routes);
		if (!realm.isBase()) {
			int players = realm.getDimensions().stream().mapToInt(dimension -> dimension.getWorld() == null ? 0 : dimension.getWorld().players.size()).sum();
			children.add(label(Lang.t("realmscore.info.label.players")) + players);
		}
		return new Entry(title(realm.id) + " " + tags, children);
	}

	private static Entry describeUnloaded(String name) {
		Set<String> persistent = new HashSet<>();
		String prefix = realmKey(name, MetadataTags.PERSISTENT_PREFIX);
		for (String key : MetadataTags.keys(registry)) {
			if (key.startsWith(prefix) && name.equals(realmIdOfKey(key)) && Boolean.parseBoolean(MetadataTags.get(registry, key))) {
				persistent.add(RealmDimension.idFromStored(key.substring(prefix.length())));
			}
		}
		List<String> children = new ArrayList<>();
		children.add(label(Lang.t("realmscore.info.label.dimensions")));
		List<String> dimensions = RealmDimension.defaultAndModIds();
		dimensions.addAll(loadRegistryDimensions(name).keySet());
		dimensions.forEach(dimension -> children.add(" " + dimensionLine(dimension, persistent.contains(dimension), false)));

		addFlags(children, flag -> realmFlag(name, flag));
		return new Entry(title(name) + " " + Lang.t("realmscore.info.tag.unloaded"), children);
	}

	private static Entry describeTemplate(String name) {
		try {
			RealmTemplate template = RealmTemplate.load(name);
			Set<String> persistent = template.persistentDimensions();
			List<String> children = new ArrayList<>();
			List<String> dimensions = new ArrayList<>(RealmDimension.DEFAULT_DIMENSIONS.keySet());
			dimensions.addAll(template.dimensions().keySet());
			children.add(label(Lang.t("realmscore.info.label.dimensions")));
			dimensions.forEach(dimension -> children.add(" " + dimensionLine(dimension, persistent.contains(dimension), isLoadedFromTemplate(name, dimension))));
			children.add(label(Lang.t("realmscore.info.label.origin")) + dimension(template.origin()));
			Set<RealmFlag> enabled = EnumSet.noneOf(RealmFlag.class);
			for (RealmFlag flag : RealmFlag.values()) {
				if (template.flag(flag)) {
					enabled.add(flag);
				}
			}
			addFlags(children, enabled::contains);
			addRoutes(children, template.routes());
			return new Entry(title(name), children);
		} catch (IOException | RuntimeException exception) {
			return new Entry(title(name) + " " + Lang.t("realmscore.info.tag.unreadable"), List.of(exception.getMessage()));
		}
	}

	public static String section(String title, int count) {
		return gold(title) + " (" + count + ")";
	}

	private static boolean isLoadedFromTemplate(String templateId, String dimension) {
		return REALMS_BY_ID.values().stream()
			.anyMatch(realm -> templateId.equals(realm.realmTemplateId) && realm.runtimeDimensionIdIfLoaded(dimension) >= 0);
	}

	private static String dimensionLine(String dimension, boolean persistent, boolean loaded) {
		return dimension(dimension) + " " + flagName(Lang.t("realmscore.info.label.persistent")) + ": " + bool(persistent) + " " + flagName(Lang.t("realmscore.info.label.loaded")) + ": " + bool(loaded);
	}

	private static void addFlags(List<String> children, Predicate<RealmFlag> flags) {
		children.add(label(Lang.t("realmscore.info.label.flags")));
		for (RealmFlag flag : RealmFlag.values()) {
			boolean value = flags.test(flag);
			if (flag == RealmFlag.SAVE_PLAYER_COORDS) {
				value = Realm.effectiveSavePlayerCoords(flags.test(RealmFlag.SHARE_PLAYER_SAVES), value);
			}
			children.add(" " + flagName(Lang.t("realmscore.info.flag." + flag.key().replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT))) + ": " + bool(value));
		}
	}

	public static String header(String text) {
		return gold(text);
	}

	public static String setting(String key, boolean value) {
		return branch() + flagName(key) + ": " + bool(value);
	}

	public static String setting(String key, String value) {
		return branch() + flagName(key) + ": " + title(value);
	}

	private static void addRoutes(List<String> children, Map<Integer, RouteTarget> routes) {
		if (routes.isEmpty()) {
			return;
		}
		children.add(label(Lang.t("realmscore.info.label.routes")));
		new TreeMap<>(routes).forEach((requested, target) ->
			children.add(" " + dimension(Integer.toString(requested)) + " → " + target.serialize()));
	}

	private static String label(String text) {
		return gold(text) + ": ";
	}

	private static String title(String name) {
		return "§a" + name + "§r";
	}

	private static String gold(String text) {
		return "§6" + text + "§r";
	}

	private static String dimension(String text) {
		return "§2" + text + "§r";
	}

	private static String branch() {
		return "§8└ §r";
	}

	private static String flagName(String text) {
		return "§9" + text + "§r";
	}

	private static String bool(boolean value) {
		return Lang.t(value ? "realmscore.word.true" : "realmscore.word.false");
	}
}
