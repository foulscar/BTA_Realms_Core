package realms.core.internal.command;

import realms.core.internal.util.Lang;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.ArgumentTypeString;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import com.mojang.brigadier.builder.ArgumentBuilderRequired;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.core.net.command.util.Iterables;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import static realms.core.internal.command.CommandSupport.literal;
import static realms.core.internal.command.CommandSupport.stringArgument;

/** The {@code /realms help} branch, modeled on BTA's {@code /help} with a description for each command. */
final class HelpCommand {
	private static final String ROOT = "realms";
	private static final String COMMAND_COLOR = "§a";
	private static final String ARGUMENT_COLOR = "§9";
	private static final String SEPARATOR_COLOR = "§8";

	private HelpCommand() {
	}

	static ArgumentBuilderLiteral<CommandSource> helpNode(CommandDispatcher<CommandSource> dispatcher) {
		return literal("help")
			.executes(context -> help(dispatcher, context.getSource(), ROOT))
			.then(ArgumentBuilderRequired.<CommandSource, String>argument("subcommand", ArgumentTypeString.greedyString())
				.suggests((context, builder) -> suggestCommands(dispatcher, context, builder))
				.executes(context -> help(dispatcher, context.getSource(), ROOT + " " + stringArgument(context, "subcommand"))));
	}

	private static int help(CommandDispatcher<CommandSource> dispatcher, CommandSource source, String input) throws CommandSyntaxException {
		if (!source.messageMayBeMultiline()) {
			source.sendMessage(Lang.t("realmscore.help.single_line"));
			return 0;
		}
		ParseResults<CommandSource> parsed = dispatcher.parse(input, source);
		if (parsed.getContext().getNodes().isEmpty() || parsed.getReader().canRead()) {
			throw new SimpleCommandExceptionType(() -> Lang.t("realmscore.help.unknown", input)).create();
		}
		CommandNode<CommandSource> node = Iterables.getLast(parsed.getContext().getNodes()).getNode();
		Map<CommandNode<CommandSource>, String> usage = dispatcher.getSmartUsage(node, source);
		source.sendMessage(Lang.t("realmscore.help.header", "/" + input));
		for (String line : usage.values()) {
			source.sendMessage(COMMAND_COLOR + "/" + input + "§r" + (line.isEmpty() ? "" : " " + ARGUMENT_COLOR + line + "§r") + describe(input, line));
		}
		if (usage.size() > 1) {
			source.sendMessage(Lang.t("realmscore.help.footer", ROOT));
		}
		return usage.size();
	}

	private static String describe(String input, String usageLine) {
		String firstWord = usageLine.split("[ (\\[<]", 2)[0];
		String key = "realmscore.help.desc." + (input + " " + firstWord).trim().replace(' ', '.');
		String description = Lang.t(key);
		return description.equals(key) ? "" : " " + SEPARATOR_COLOR + "- §r" + description;
	}

	private static CompletableFuture<Suggestions> suggestCommands(CommandDispatcher<CommandSource> dispatcher, CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		String input = ROOT + " " + builder.getRemaining();
		ParseResults<CommandSource> parsed = dispatcher.parse(input, context.getSource());
		return dispatcher.getCompletionSuggestions(parsed, input.length()).thenApply(suggestions -> {
			SuggestionsBuilder rebased = builder.createOffset(builder.getStart());
			for (Suggestion suggestion : suggestions.getList()) {
				rebased.suggest(suggestion.apply(input).substring(ROOT.length() + 1));
			}
			return rebased.build();
		});
	}
}
