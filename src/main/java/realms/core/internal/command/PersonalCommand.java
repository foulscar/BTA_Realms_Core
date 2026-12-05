package realms.core.internal.command;

import static realms.core.internal.realm.PersonalRealms.getOrCreatePersonalRealm;
import static realms.core.internal.realm.PersonalRealms.personalRealmIdOf;
import static realms.core.internal.realm.RealmReset.resetRealm;
import static realms.core.internal.route.RealmTransfer.sendPlayerToDimension;
import static realms.core.internal.route.RealmTransfer.sendPlayerToRealm;
import static realms.core.internal.command.RealmCommand.OVERWORLD_DIMENSION_ID;
import static realms.core.internal.command.CommandSupport.literal;
import static realms.core.internal.command.CommandSupport.requirePlayer;
import static realms.core.internal.command.CommandSupport.run;
import static realms.core.internal.command.CommandSupport.stringArgument;
import static realms.core.internal.command.CommandSuggestions.suggest;
import realms.core.internal.realm.RealmDimensions;
import realms.core.internal.realm.RealmSettings;
import realms.core.internal.route.PersonalInvites;
import realms.core.internal.util.Lang;
import java.util.List;
import com.mojang.brigadier.arguments.ArgumentTypeString;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import com.mojang.brigadier.builder.ArgumentBuilderRequired;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;

/** The {@code /realms personal} branch: bare or {@code enter} goes to your realm, {@code leave} returns you, {@code info} shows it, {@code reset} wipes it, {@code invite}/{@code accept} bring players to your position. */
final class PersonalCommand {
	private PersonalCommand() {
	}

	static ArgumentBuilderLiteral<CommandSource> personalNode() {
		return ArgumentBuilderLiteral.<CommandSource>literal("personal")
			.requires(source -> RealmSettings.personalRealmsEnabled() && source.getSender() instanceof PlayerServer)
			.executes(context -> enter(context.getSource()))
			.then(literal("enter").executes(context -> enter(context.getSource())))
			.then(literal("leave").executes(context -> leave(context.getSource())))
			.then(literal("info").executes(context -> info(context.getSource())))
			.then(literal("reset").executes(context -> reset(context.getSource())))
			.then(literal("invite").then(ArgumentBuilderRequired.<CommandSource, String>argument("player", ArgumentTypeString.word())
				.suggests((context, builder) -> suggest(PersonalInvites.onlineNames(MinecraftServer.getInstance()), builder))
				.executes(context -> invite(context.getSource(), stringArgument(context, "player")))))
			.then(literal("accept").then(ArgumentBuilderRequired.<CommandSource, String>argument("player", ArgumentTypeString.word())
				.suggests((context, builder) -> suggest(pendingSenders(context.getSource()), builder))
				.executes(context -> accept(context.getSource(), stringArgument(context, "player")))));
	}

	private static int invite(CommandSource source, String target) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		return run(source, () -> {
			PersonalInvites.invite(MinecraftServer.getInstance(), player, target);
			return 1;
		});
	}

	private static List<String> pendingSenders(CommandSource source) {
		return source.getSender() instanceof PlayerServer player ? PersonalInvites.pendingSenderNames(player.uuid) : List.of();
	}

	private static int accept(CommandSource source, String sender) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		return run(source, () -> {
			PersonalInvites.accept(MinecraftServer.getInstance(), player, sender);
			return 1;
		});
	}

	private static int enter(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		return run(source, () -> {
			MinecraftServer server = MinecraftServer.getInstance();
			sendPlayerToRealm(server, player, getOrCreatePersonalRealm(server, player.uuid, player.username).id);
			return 1;
		});
	}

	private static int leave(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		return run(source, () -> {
			if (!RealmDimensions.isPersonal(player.world.dimension.id)) {
				source.sendMessage(Lang.t("realmscore.command.leave_not_personal"));
				return 0;
			}
			sendPlayerToDimension(MinecraftServer.getInstance(), player, OVERWORLD_DIMENSION_ID);
			return 1;
		});
	}

	private static int info(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		return run(source, () -> {
			MinecraftServer server = MinecraftServer.getInstance();
			String personal = personalRealmIdOf(server, player.uuid);
			if (personal == null) {
				source.sendMessage(Lang.t("realmscore.command.personal_none"));
				return 0;
			}
			RealmInfo.sendRealmDetails(source, personal);
			return 1;
		});
	}

	private static int reset(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		return run(source, () -> {
			MinecraftServer server = MinecraftServer.getInstance();
			String personal = personalRealmIdOf(server, player.uuid);
			if (personal == null) {
				source.sendMessage(Lang.t("realmscore.command.personal_none"));
				return 0;
			}
			source.sendMessage(resetRealm(server, personal));
			return 1;
		});
	}
}
