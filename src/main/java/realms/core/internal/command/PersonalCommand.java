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
import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmSettings;
import realms.core.internal.route.RealmRoutes;
import realms.core.internal.util.Lang;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;

/** The {@code /realms personal} branch: bare or {@code enter} goes to your realm, {@code leave} returns you, {@code info} shows it, {@code reset} wipes it. */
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
			.then(literal("reset").executes(context -> reset(context.getSource())));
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
			MinecraftServer server = MinecraftServer.getInstance();
			String personal = personalRealmIdOf(server, player.uuid);
			Realm here = RealmRoutes.realmOfDimension(player.world.dimension.id);
			if (personal == null || here == null || !personal.equals(here.id)) {
				source.sendMessage(Lang.t("realmscore.command.not_in_personal"));
				return 0;
			}
			sendPlayerToDimension(server, player, OVERWORLD_DIMENSION_ID);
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
