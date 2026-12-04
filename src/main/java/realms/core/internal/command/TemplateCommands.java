package realms.core.internal.command;

import static realms.core.internal.realm.RealmReset.resetTemplateDimension;
import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.realm.RealmDimensions;
import realms.core.internal.realm.RealmFlags;
import realms.core.internal.realm.RealmTarget;
import realms.core.internal.template.RealmTemplate;
import realms.core.internal.template.RealmTemplateManager;
import realms.core.internal.util.Lang;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import java.io.IOException;
import static realms.core.internal.realm.RealmCreation.createRealm;
import static realms.core.internal.realm.RealmRestore.loadRealms;
import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.route.RealmTransfer.sendPlayerToRealm;
import static realms.core.internal.command.CommandSupport.argument;
import static realms.core.internal.command.CommandSupport.getTarget;
import static realms.core.internal.command.CommandSupport.literal;
import static realms.core.internal.command.CommandSupport.requirePlayer;
import static realms.core.internal.command.CommandSupport.requireWholeRealm;
import static realms.core.internal.command.CommandSupport.run;
import static realms.core.internal.command.CommandSupport.setNode;
import static realms.core.internal.command.CommandSupport.stringArgument;
import static realms.core.internal.command.CommandSupport.targetCommand;

/** The {@code /realms template} subcommands. */
final class TemplateCommands {
	private TemplateCommands() {
	}

	static ArgumentBuilderLiteral<CommandSource> templateNode(String name) {
		return literal(name)
			.requires(source -> source.hasAdmin())
			.executes(context -> listTemplates(context.getSource()))
			.then(literal("list").executes(context -> listTemplates(context.getSource())))
			.then(literal("create")
				.then(argument("target", CommandSuggestions::suggestTemplatePrefixes)
					.executes(context -> createTemplate(context.getSource(), getTarget(context), null, null))
					.then(literal("from")
						.then(argument("source", CommandSuggestions::suggestTemplateTargets)
							.executes(context -> createTemplate(context.getSource(), getTarget(context), stringArgument(context, "source"), null))))
					.then(argument("base", CommandSuggestions::suggestBasesForDimensionTarget)
						.executes(context -> createTemplate(context.getSource(), getTarget(context), null, stringArgument(context, "base"))))))
			.then(targetCommand("info", CommandSuggestions::suggestTemplates, TemplateCommands::templateInfo))
			.then(targetCommand("edit", CommandSuggestions::suggestTemplateTargets, TemplateCommands::editTemplate))
			.then(literal("save").executes(context -> saveTemplate(context.getSource())))
			.then(targetCommand("reset", CommandSuggestions::suggestTemplateTargets, TemplateCommands::resetTemplate)
				.executes(context -> resetCurrentTemplate(context.getSource())))
			.then(setNode(CommandSuggestions::suggestTemplates, false, TemplateCommands::setTemplate));
	}

	private static int resetCurrentTemplate(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		RealmDimension here = DIMENSIONS_BY_ID.get(player.world.dimension.id);
		if (here == null || !here.realm.templateEdit) {
			source.sendMessage(Lang.t("realmscore.command.not_editing_template"));
			return 0;
		}
		return resetTemplate(source, here.realm.realmTemplateId + ":" + here.id);
	}

	static int resetTemplate(CommandSource source, String target) {
		return run(source, () -> {
			RealmTarget parsed = RealmTarget.parse(target);
			if (parsed.dimension() == null) {
				source.sendMessage(Lang.t("realmscore.command.reset_dimension_hint"));
				return 0;
			}
			source.sendMessage(resetTemplateDimension(MinecraftServer.getInstance(), parsed.realm(), parsed.dimension()));
			return 1;
		});
	}

	private static int listTemplates(CommandSource source) {
		loadRealms(MinecraftServer.getInstance());
		RealmInfo.sendTemplateList(source);
		return 1;
	}

	static int templateInfo(CommandSource source, String target) {
		return run(source, () -> {
			String name = requireWholeRealm(target);
			RealmTemplateManager.requireTemplate(name);
			RealmInfo.sendTemplateDetails(source, name);
			return 1;
		});
	}

	private static int createTemplate(CommandSource source, String target, String sourceTarget, String base) {
		try {
			RealmTarget parsed = RealmTarget.parse(target);
			if (parsed.dimension() == null) {
				if (base != null) {
					source.sendMessage(Lang.t("realmscore.command.base_only_new_dimension"));
					return 0;
				}
				RealmTarget sourceParsed = sourceTarget == null ? null : RealmTarget.parse(sourceTarget);
				if (sourceParsed != null && sourceParsed.dimension() != null) {
					source.sendMessage(Lang.t("realmscore.command.copy_template_whole", target));
					return 0;
				}
				RealmTemplateManager.createTemplate(parsed.realm(), sourceParsed == null ? null : sourceParsed.realm());
				source.sendMessage(sourceParsed == null
					? Lang.t("realmscore.command.created_template", parsed.realm())
					: Lang.t("realmscore.command.created_template_from", parsed.realm(), sourceParsed.realm()));
			} else if (sourceTarget != null) {
				RealmTarget sourceParsed = RealmTarget.parse(sourceTarget);
				if (sourceParsed.dimension() == null) {
					source.sendMessage(Lang.t("realmscore.command.copy_dimension_template", target));
					return 0;
				}
				RealmTemplateManager.copyDimension(parsed.realm(), parsed.dimension(), sourceParsed.realm(), sourceParsed.dimension());
				source.sendMessage(Lang.t("realmscore.command.created_template_dimension_from", parsed.dimension(), parsed.realm(), sourceTarget));
			} else if (base != null) {
				RealmDimensions.BaseChoice choice = RealmDimensions.parseBaseChoice(base);
				RealmTemplateManager.addDimension(parsed.realm(), parsed.dimension(), choice.base(), choice.worldType());
				source.sendMessage(Lang.t("realmscore.command.created_template_dimension", parsed.dimension(), base, parsed.realm()));
			} else {
				sendBaseHints(source);
				return 0;
			}
		} catch (IOException | IllegalArgumentException exception) {
			source.sendMessage(exception.getMessage());
			return 0;
		}
		return editTemplate(source, target);
	}

	static void sendBaseHints(CommandSource source) {
		source.sendMessage(Lang.t("realmscore.command.hint_from"));
		for (String base : RealmDimension.DEFAULT_DIMENSIONS.keySet()) {
			source.sendMessage(Lang.t("realmscore.command.hint_base_default", base));
		}
		for (String worldType : RealmDimensions.worldTypeNames()) {
			source.sendMessage(Lang.t("realmscore.command.hint_world_type", worldType, RealmDimension.implicitIdFor(RealmDimensions.baseOfWorldType(worldType))));
		}
	}

	static int editTemplate(CommandSource source, String target) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		return run(source, () -> {
			MinecraftServer server = MinecraftServer.getInstance();
			RealmTarget parsed = RealmTarget.parse(target);
			String name = parsed.realm();
			RealmTemplateManager.requireTemplate(name);
			if (name.equals(RealmTemplateManager.DEFAULT_TEMPLATE)
				&& (parsed.dimension() == null || RealmDimension.DEFAULT_DIMENSIONS.containsKey(parsed.dimension()))) {
				source.sendMessage(Lang.t("realmscore.command.only_custom_default"));
				return 0;
			}
			if (parsed.dimension() != null && RealmTemplate.load(name).dimensionBase(parsed.dimension()) == null) {
				source.sendMessage(Lang.t("realmscore.error.template_no_dimension", name, parsed.dimension()));
				return 0;
			}
			Realm realmInstance = createRealm(server, null, name, true, parsed.dimension());
			sendPlayerToRealm(server, player, realmInstance.id);
			source.sendMessage(Lang.t("realmscore.command.editing_template", target));
			source.sendMessage(Lang.t("realmscore.command.editing_template_temporary"));
			return 1;
		});
	}

	private static int saveTemplate(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		RealmDimension here = DIMENSIONS_BY_ID.get(player.world.dimension.id);
		Realm realmInstance = here == null ? null : here.realm;
		if (realmInstance == null || !realmInstance.templateEdit) {
			source.sendMessage(Lang.t("realmscore.command.stand_in_template_edit"));
			return 0;
		}
		String name = realmInstance.realmTemplateId;
		return run(source, () -> {
			RealmTemplateManager.requireTemplate(name);
			int saved = 0;
			for (RealmDimension dimension : realmInstance.getDimensions()) {
				if (dimension.getWorld() == null || (name.equals(RealmTemplateManager.DEFAULT_TEMPLATE) && RealmDimension.DEFAULT_DIMENSIONS.containsKey(dimension.id))) {
					continue;
				}
				RealmTemplateManager.flushRealmChunks(dimension.getWorld());
				saved += RealmTemplateManager.saveRealmChunks(
					realmInstance.editChunkDirectory(dimension.id),
					dimension.id,
					name);
				RealmTemplateManager.saveWorldspawn(name, dimension.id, dimension.getWorld().getSpawnPoint());
			}
			RealmTemplateManager.publishTemplate(name);
			source.sendMessage(Lang.t("realmscore.command.saved_chunks", saved, name));
			return saved;
		});
	}

	static int setTemplate(CommandSource source, String target, String key, String value) {
		return run(source, () -> {
			String name = requireWholeRealm(target);
			RealmTemplateManager.setMetadata(name, key, value);
			RealmFlags.mirrorTemplateEdit(name, key, value);
			source.sendMessage(Lang.t("realmscore.command.set_template", key, value, name));
			return 1;
		});
	}
}
