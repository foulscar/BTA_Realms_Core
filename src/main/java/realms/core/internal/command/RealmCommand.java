package realms.core.internal.command;

import realms.core.internal.realm.RealmSettings;
import realms.core.internal.util.Lang;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import net.minecraft.core.net.command.CommandSource;


import static realms.core.internal.command.HelpCommand.helpNode;
import static realms.core.internal.command.InfoCommand.info;
import static realms.core.internal.command.InfoCommand.infoNode;
import static realms.core.internal.command.PersonalCommand.personalNode;
import static realms.core.internal.command.CommandSupport.literal;
import static realms.core.internal.command.InstanceCommands.instanceNode;
import static realms.core.internal.command.TemplateCommands.templateNode;
import static realms.core.internal.command.SettingsCommands.settingsNode;

public final class RealmCommand {
	static final int OVERWORLD_DIMENSION_ID = 0;

	private RealmCommand() {
	}

	public static void register(CommandDispatcher<CommandSource> dispatcher) {
		dispatcher.register(
			ArgumentBuilderLiteral.<CommandSource>literal("realms")
				.executes(context -> rootCommand(context.getSource()))
				.then(personalNode())
				.then(infoNode())
				.then(instanceNode("instance"))
				.then(templateNode("template"))
				.then(settingsNode())
				.then(helpNode(dispatcher))
		);
	}

	private static int rootCommand(CommandSource source) {
		if (source.hasAdmin()) {
			return info(source);
		}
		if (RealmSettings.personalRealmsEnabled()) {
			source.sendMessage(Lang.t("realmscore.command.usage_personal"));
		} else {
			source.sendMessage(Lang.t("realmscore.command.unknown"));
		}
		return 0;
	}
}
