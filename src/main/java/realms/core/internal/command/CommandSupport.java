package realms.core.internal.command;

import realms.core.internal.realm.RealmTarget;
import realms.core.internal.util.Lang;
import com.mojang.brigadier.arguments.ArgumentTypeString;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import com.mojang.brigadier.builder.ArgumentBuilderRequired;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.server.entity.player.PlayerServer;
import java.io.IOException;
import static realms.core.internal.command.CommandSuggestions.suggestKeys;
import static realms.core.internal.command.CommandSuggestions.suggestValues;

/** Brigadier builders and argument helpers shared by the command classes. */
final class CommandSupport {
	private CommandSupport() {
	}

	static ArgumentBuilderLiteral<CommandSource> literal(String name) {
		return ArgumentBuilderLiteral.<CommandSource>literal(name);
	}

	static ArgumentBuilderRequired<CommandSource, String> argument(String name, SuggestionProvider<CommandSource> suggestions) {
		return ArgumentBuilderRequired.<CommandSource, String>argument(name, RealmTargetArgument.target()).suggests(suggestions);
	}

	static String stringArgument(CommandContext<CommandSource> context, String name) {
		return ArgumentTypeString.getString(context, name);
	}

	static ArgumentBuilderLiteral<CommandSource> targetCommand(String name, SuggestionProvider<CommandSource> suggestions, TargetAction action) {
		return literal(name).then(argument("target", suggestions).executes(context -> action.run(context.getSource(), getTarget(context))));
	}

	static ArgumentBuilderLiteral<CommandSource> setNode(SuggestionProvider<CommandSource> targets, boolean instance, SetAction action) {
		return literal("set").then(argument("target", targets)
			.then(ArgumentBuilderRequired.<CommandSource, String>argument("key", ArgumentTypeString.word())
				.suggests((context, builder) -> suggestKeys(context, builder, instance))
				.then(ArgumentBuilderRequired.<CommandSource, String>argument("value", ArgumentTypeString.greedyString())
					.suggests((context, builder) -> suggestValues(context, builder, instance))
					.executes(context -> action.run(context.getSource(), getTarget(context), stringArgument(context, "key"), stringArgument(context, "value"))))));
	}

	static ArgumentBuilderRequired<CommandSource, String> valueArgument(SuggestionProvider<CommandSource> suggestions) {
		return ArgumentBuilderRequired.<CommandSource, String>argument("value", ArgumentTypeString.word()).suggests(suggestions);
	}

	@FunctionalInterface
	interface TargetAction {
		int run(CommandSource source, String target);
	}

	@FunctionalInterface
	interface SetAction {
		int run(CommandSource source, String target, String key, String value);
	}

	@FunctionalInterface
	interface Action {
		int run() throws IOException;
	}

	static int run(CommandSource source, Action action) {
		try {
			return action.run();
		} catch (IOException | IllegalArgumentException | IllegalStateException exception) {
			source.sendMessage(exception.getMessage());
			return 0;
		}
	}

	static String getTarget(CommandContext<CommandSource> context) {
		return context.getArgument("target", String.class);
	}

	static String requireWholeRealm(String target) {
		RealmTarget parsed = RealmTarget.parse(target);
		if (parsed.dimension() != null) {
			throw new IllegalArgumentException(Lang.t("realmscore.command.whole_realm_only", parsed.realm()));
		}
		return parsed.realm();
	}

	static PlayerServer requirePlayer(CommandSource source) {
		Player sender = source.getSender();
		if (sender instanceof PlayerServer player) {
			return player;
		}
		source.sendMessage(Lang.t("realmscore.error.player_only"));
		return null;
	}
}
