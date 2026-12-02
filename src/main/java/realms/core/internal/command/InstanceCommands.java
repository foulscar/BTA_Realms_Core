package realms.core.internal.command;

import static realms.core.internal.realm.RealmFlags.setRealmFlag;
import static realms.core.internal.realm.RealmReset.resetDimension;
import static realms.core.internal.realm.RealmReset.resetRealm;
import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.realm.RealmDimensions;
import realms.core.internal.realm.RealmTarget;
import realms.core.internal.route.RealmRoutes;
import realms.core.internal.template.RealmTemplate;
import realms.core.internal.template.RealmTemplateManager;
import realms.core.internal.util.Lang;
import com.mojang.brigadier.builder.ArgumentBuilderLiteral;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import java.io.IOException;
import static realms.core.internal.realm.RealmCreation.addRealmDimension;
import static realms.core.internal.realm.RealmCreation.createRealm;
import static realms.core.internal.realm.RealmRestore.loadPersistentRealm;
import static realms.core.internal.realm.RealmInstanceManager.loadRealmDimension;
import static realms.core.internal.realm.RealmRestore.loadRealms;
import static realms.core.internal.realm.RealmUnloading.unloadLoaded;
import static realms.core.internal.realm.RealmRegistry.DIMENSIONS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.listLoadedRealmIds;
import static realms.core.internal.realm.RealmRegistry.realmExists;
import static realms.core.internal.route.RealmTransfer.sendPlayerToDimension;
import static realms.core.internal.route.RealmTransfer.sendPlayerToRealm;
import static realms.core.internal.command.RealmCommand.OVERWORLD_DIMENSION_ID;
import static realms.core.internal.command.CommandSupport.argument;
import static realms.core.internal.command.CommandSupport.getTarget;
import static realms.core.internal.command.CommandSupport.literal;
import static realms.core.internal.command.CommandSupport.requirePlayer;
import static realms.core.internal.command.CommandSupport.requireWholeRealm;
import static realms.core.internal.command.CommandSupport.run;
import static realms.core.internal.command.CommandSupport.setNode;
import static realms.core.internal.command.CommandSupport.stringArgument;
import static realms.core.internal.command.CommandSupport.targetCommand;
import static realms.core.internal.command.TemplateCommands.sendBaseHints;

/** The {@code /realms instance} subcommands. */
final class InstanceCommands {
	private InstanceCommands() {
	}

	static ArgumentBuilderLiteral<CommandSource> instanceNode(String name) {
		return literal(name)
			.requires(source -> source.hasAdmin())
			.executes(context -> list(context.getSource()))
			.then(literal("list").executes(context -> list(context.getSource())))
			.then(literal("create")
				.executes(context -> create(context.getSource(), null, null))
				.then(argument("target", CommandSuggestions::suggestInstanceCreateTargets)
					.executes(context -> createInstance(context.getSource(), getTarget(context), null, null))
					.then(literal("from")
						.then(argument("source", CommandSuggestions::suggestTemplateTargets)
							.executes(context -> createInstance(context.getSource(), getTarget(context), null, stringArgument(context, "source")))))
					.then(argument("name", CommandSuggestions::suggestBasesForDimensionTarget)
						.executes(context -> createInstance(context.getSource(), getTarget(context), stringArgument(context, "name"), null)))))
			.then(targetCommand("info", CommandSuggestions::suggestRealms, InstanceCommands::realmInfo)
				.executes(context -> currentRealmInfo(context.getSource())))
			.then(targetCommand("unload", CommandSuggestions::suggestRealmTargets, InstanceCommands::unloadInstance))
			.then(targetCommand("reset", CommandSuggestions::suggestRealmTargets, InstanceCommands::resetInstance)
				.executes(context -> resetCurrentInstance(context.getSource())))
			.then(targetCommand("enter", CommandSuggestions::suggestRealmTargets, InstanceCommands::enter))
			.then(literal("leave").executes(context -> leave(context.getSource())))
			.then(targetCommand("load", CommandSuggestions::suggestRealmTargets, InstanceCommands::load))
			.then(setNode(CommandSuggestions::suggestRealms, true, InstanceCommands::setInstance));
	}

	private static int list(CommandSource source) {
		loadRealms(MinecraftServer.getInstance());
		RealmInfo.sendRealmList(source);
		return listLoadedRealmIds().size();
	}

	static int realmInfo(CommandSource source, String target) {
		loadRealms(MinecraftServer.getInstance());
		return run(source, () -> {
			String name = requireWholeRealm(target);
			if (!realmExists(name)) {
				source.sendMessage(Lang.t("realmscore.error.unknown_realm", name));
				return 0;
			}
			RealmInfo.sendRealmDetails(source, name);
			return 1;
		});
	}

	private static int currentRealmInfo(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		Realm here = RealmRoutes.realmOfDimension(player.world.dimension.id);
		if (here == null) {
			source.sendMessage(Lang.t("realmscore.command.not_in_instance_info"));
			return 0;
		}
		return realmInfo(source, here.id);
	}

	static int unloadInstance(CommandSource source, String target) {
		return run(source, () -> {
			RealmTarget parsed = RealmTarget.parse(target);
			source.sendMessage(unloadLoaded(MinecraftServer.getInstance(), parsed.realm(), parsed.dimension()));
			return 1;
		});
	}

	private static int createInstance(CommandSource source, String target, String second, String sourceTarget) {
		try {
			RealmTarget parsed = RealmTarget.parse(target);
			if (parsed.dimension() == null) {
				return createRealmFrom(source, parsed, second, sourceTarget);
			}
			return createDimensionIn(source, parsed, second, sourceTarget);
		} catch (IOException | IllegalArgumentException | IllegalStateException exception) {
			source.sendMessage(exception.getMessage());
			return 0;
		}
	}

	private static int createRealmFrom(CommandSource source, RealmTarget parsed, String second, String sourceTarget) {
		if (sourceTarget == null) {
			return second == null && !RealmTemplateManager.templateExists(parsed.realm())
				? create(source, null, parsed.realm())
				: create(source, parsed.realm(), second);
		}
		RealmTarget sourceParsed = RealmTarget.parse(sourceTarget);
		if (sourceParsed.dimension() != null) {
			source.sendMessage(Lang.t("realmscore.command.copy_dimension_instance", parsed.realm()));
			return 0;
		}
		return create(source, sourceParsed.realm(), parsed.realm());
	}

	private static int createDimensionIn(CommandSource source, RealmTarget parsed, String second, String sourceTarget) throws IOException {
		MinecraftServer server = MinecraftServer.getInstance();
		int base;
		String worldType = null;
		RealmTarget copyFrom = null;
		if (sourceTarget != null) {
			copyFrom = RealmTarget.parse(sourceTarget);
			Integer sourceBase = copyFrom.dimension() == null ? null : RealmTemplate.load(copyFrom.realm()).dimensionBase(copyFrom.dimension());
			if (sourceBase == null) {
				source.sendMessage(Lang.t("realmscore.command.source_must_exist"));
				return 0;
			}
			RealmTemplateManager.requireTemplate(copyFrom.realm());
			base = sourceBase;
		} else if (second != null) {
			RealmDimensions.BaseChoice choice = RealmDimensions.parseBaseChoice(second);
			base = choice.base();
			worldType = choice.worldType();
		} else {
			sendBaseHints(source);
			return 0;
		}
		if (loadPersistentRealm(server, parsed.realm()) == null) {
			createRealm(server, parsed.realm(), copyFrom == null ? null : copyFrom.realm());
			source.sendMessage(Lang.t("realmscore.command.created_realm", parsed.realm()));
		}
		String added = addRealmDimension(server, parsed.realm(), parsed.dimension(), base, worldType, copyFrom);
		source.sendMessage(copyFrom == null
			? Lang.t("realmscore.command.added_dimension", added, parsed.realm(), parsed.realm(), added)
			: Lang.t("realmscore.command.added_dimension_copy", added, sourceTarget, parsed.realm(), parsed.realm(), added));
		return 1;
	}

	private static int resetCurrentInstance(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		RealmDimension here = DIMENSIONS_BY_ID.get(player.world.dimension.id);
		if (here == null) {
			String serverDimension = RealmDimension.implicitIdFor(player.world.dimension.id);
			if (serverDimension == null) {
				source.sendMessage(Lang.t("realmscore.command.not_in_instance_reset"));
				return 0;
			}
			return resetInstance(source, Realm.BASE_REALM_ID + ":" + serverDimension);
		}
		if (here.realm.templateEdit) {
			source.sendMessage(Lang.t("realmscore.command.editing_template_reset"));
			return 0;
		}
		return resetInstance(source, here.realm.id + ":" + here.id);
	}

	static int resetInstance(CommandSource source, String target) {
		return run(source, () -> {
			RealmTarget parsed = RealmTarget.parse(target);
			source.sendMessage(parsed.dimension() == null
				? resetRealm(MinecraftServer.getInstance(), parsed.realm())
				: resetDimension(MinecraftServer.getInstance(), parsed.realm(), parsed.dimension()));
			return 1;
		});
	}

	private static int create(CommandSource source, String templateId, String realmId) {
		return run(source, () -> {
			Realm realmInstance = createRealm(MinecraftServer.getInstance(), realmId, templateId);
			source.sendMessage(Lang.t("realmscore.command.created_realm_from_template",
				Lang.t(realmInstance.isPersistent() ? "realmscore.word.persistent" : "realmscore.word.temporary"),
				realmInstance.id, realmInstance.realmTemplateId, realmInstance.id));
			return 1;
		});
	}

	static int setInstance(CommandSource source, String target, String key, String value) {
		return run(source, () -> {
			String realmId = requireWholeRealm(target);
			setRealmFlag(MinecraftServer.getInstance(), realmId, key, value);
			source.sendMessage(Lang.t("realmscore.command.set_realm", key, value, realmId));
			return 1;
		});
	}

	static int load(CommandSource source, String target) {
		return run(source, () -> {
			MinecraftServer server = MinecraftServer.getInstance();
			RealmTarget parsed = RealmTarget.parse(target);
			Realm realmInstance = loadPersistentRealm(server, parsed.realm());
			if (realmInstance == null) {
				source.sendMessage(Lang.t("realmscore.error.unknown_realm", parsed.realm()));
				return 0;
			}
			String dimensionId = parsed.dimensionOr(realmInstance.originDimensionId);
			if (loadRealmDimension(server, parsed.realm(), dimensionId) < 0) {
				source.sendMessage(Lang.t("realmscore.error.realm_cannot_load_dimension", parsed.realm(), dimensionId));
				return 0;
			}
			source.sendMessage(Lang.t("realmscore.command.loaded_dimension", dimensionId, parsed.realm()));
			return 1;
		});
	}

	static int enter(CommandSource source, String target) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		return run(source, () -> {
			RealmTarget parsed = RealmTarget.parse(target);
			sendPlayerToRealm(MinecraftServer.getInstance(), player, parsed.realm(), parsed.dimension(), null);
			return 1;
		});
	}

	private static int leave(CommandSource source) {
		PlayerServer player = requirePlayer(source);
		if (player == null) {
			return 0;
		}
		sendPlayerToDimension(MinecraftServer.getInstance(), player, OVERWORLD_DIMENSION_ID, null);
		return 1;
	}
}
