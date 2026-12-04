package realms.core.internal.command;

import realms.core.internal.realm.RealmSettings;
import realms.core.internal.util.Lang;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.core.net.command.CommandSource;
import java.util.ArrayList;
import java.util.List;
import static realms.core.internal.command.CommandSupport.literal;
import static realms.core.internal.command.CommandSupport.run;
import static realms.core.internal.command.CommandSupport.stringArgument;
import static realms.core.internal.command.CommandSupport.valueArgument;
import static realms.core.internal.command.CommandSuggestions.suggest;

/** The {@code /realms settings} subcommands. */
final class SettingsCommands {
	private SettingsCommands() {
	}

	static ArgumentBuilderLiteral<CommandSource> settingsNode() {
		SuggestionProvider<CommandSource> booleans = (context, builder) -> suggest(List.of("true", "false"), builder);
		ArgumentBuilderLiteral<CommandSource> node = literal("settings")
			.requires(source -> source.hasAdmin())
			.executes(context -> settings(context.getSource()));
		List<String> flagKeys = new ArrayList<>(RealmSettings.KEYS);
		flagKeys.addAll(RealmSettings.PERSONAL_KEYS);
		for (String key : flagKeys) {
			node.then(literal(key).then(valueArgument(booleans)
				.executes(context -> setSetting(context.getSource(), key, stringArgument(context, "value")))));
		}
		node.then(literal(RealmSettings.PERSONAL_REALMS).then(valueArgument(booleans)
			.executes(context -> setPersonalRealms(context.getSource(), stringArgument(context, "value")))));
		node.then(literal("personalTemplate").then(valueArgument(CommandSuggestions::suggestPersonalTemplate)
			.executes(context -> setPersonalTemplate(context.getSource(), stringArgument(context, "value")))));
		return node;
	}

	private static int settings(CommandSource source) {
		return run(source, () -> {
			RealmSettings.send(source);
			return 1;
		});
	}

	private static int setSetting(CommandSource source, String key, String value) {
		return run(source, () -> {
			RealmSettings.set(key, value);
			source.sendMessage(Lang.t("realmscore.command.set_setting", key, value));
			return 1;
		});
	}

	private static int setPersonalRealms(CommandSource source, String value) {
		return run(source, () -> {
			RealmSettings.setPersonalRealms(value);
			source.sendMessage(Lang.t("realmscore.command.set_personal_realms", value,
				Lang.t(value.equals("true") ? "realmscore.command.personal_now" : "realmscore.command.personal_no_longer")));
			return 1;
		});
	}

	private static int setPersonalTemplate(CommandSource source, String value) {
		return run(source, () -> {
			RealmSettings.setPersonalRealmTemplate(value);
			source.sendMessage(Lang.t("realmscore.command.set_personal_template", value));
			return 1;
		});
	}
}
