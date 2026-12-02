package realms.core.internal.command;

import static realms.core.internal.realm.PersonalRealms.getOrCreatePersonalRealm;
import realms.core.internal.realm.RealmSettings;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import static realms.core.internal.route.RealmTransfer.sendPlayerToRealm;
import static realms.core.internal.command.CommandSupport.literal;
import static realms.core.internal.command.CommandSupport.requirePlayer;
import static realms.core.internal.command.CommandSupport.run;

/** The {@code /realms personal} branch. */
final class PersonalCommand {
	private PersonalCommand() {
	}

	static ArgumentBuilderLiteral<CommandSource> personalNode() {
		return ArgumentBuilderLiteral.<CommandSource>literal("personal")
			.requires(source -> RealmSettings.personalRealmsEnabled() && source.getSender() instanceof PlayerServer)
			.executes(context -> personal(context.getSource()));
	}

	private static int personal(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		return run(source, () -> {
			MinecraftServer server = MinecraftServer.getInstance();
			sendPlayerToRealm(server, player, getOrCreatePersonalRealm(server, player.uuid, player.username).id, null, null);
			return 1;
		});
	}
}
