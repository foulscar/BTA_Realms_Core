package realms.core.internal.command;

import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.util.Lang;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import realms.core.internal.RealmsCore;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import static realms.core.internal.realm.RealmRestore.loadRealms;
import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.command.CommandSupport.literal;

/** The {@code /realms info} branch. */
final class InfoCommand {
	private InfoCommand() {
	}

	static ArgumentBuilderLiteral<CommandSource> infoNode() {
		return ArgumentBuilderLiteral.<CommandSource>literal("info")
			.requires(source -> source.hasAdmin())
			.executes(context -> info(context.getSource()));
	}

	static int info(CommandSource source) {
		MinecraftServer server = MinecraftServer.getInstance();
		loadRealms(server);
		String version = FabricLoader.getInstance().getModContainer(RealmsCore.MOD_ID)
			.map(container -> container.getMetadata().getVersion().getFriendlyString())
			.orElse(Lang.t("realmscore.command.version_unknown"));
		source.sendMessage(Lang.t("realmscore.command.header", version));
		if (source.getSender() instanceof PlayerServer player) {
			source.sendMessage(Lang.t("realmscore.command.you_are_in", describeLocation(player.world.dimension.id)));
			RealmDimension here = DIMENSIONS_BY_ID.get(player.world.dimension.id);
			if (here != null && here.realm.templateEdit) {
				source.sendMessage(Lang.t("realmscore.command.editing_template_info", here.realm.realmTemplateId));
			}
		}
		RealmInfo.sendOverview(source);
		source.sendMessage(Lang.t("realmscore.command.more"));
		return 1;
	}

	private static String describeLocation(int dimensionId) {
		RealmDimension realmDimension = DIMENSIONS_BY_ID.get(dimensionId);
		if (realmDimension != null) {
			return "§a" + realmDimension.realm.id + "§r:§2" + realmDimension.id + "§r";
		}
		return "§a" + Realm.BASE_REALM_ID + "§r:§2" + RealmDimension.implicitIdFor(dimensionId) + "§r";
	}
}
