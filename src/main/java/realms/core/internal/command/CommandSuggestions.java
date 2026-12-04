package realms.core.internal.command;

import realms.core.internal.realm.Realm;
import realms.core.internal.realm.RealmDimension;
import realms.core.internal.realm.RealmDimensions;
import realms.core.internal.realm.RealmSettings;
import realms.core.internal.realm.RealmTarget;
import realms.core.internal.storage.MetadataTags;
import realms.core.internal.template.RealmTemplate;
import realms.core.internal.template.RealmTemplateManager;
import com.mojang.brigadier.arguments.ArgumentTypeString;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.server.MinecraftServer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import static realms.core.internal.realm.RealmRestore.loadRealms;
import static realms.core.internal.realm.RealmRestore.loadRegistryDimensions;
import static realms.core.internal.realm.RealmRegistry.getRealm;
import static realms.core.internal.realm.RealmRegistry.listRealmIds;
import static realms.core.internal.command.CommandSupport.getTarget;

/** Tab-completion for realm, template, dimension, key and value arguments. */
final class CommandSuggestions {
	private CommandSuggestions() {
	}

	static CompletableFuture<Suggestions> suggestRealms(CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		MinecraftServer server = MinecraftServer.getInstance();
		loadRealms(server);
		return suggest(listRealmIds(), builder);
	}

	static CompletableFuture<Suggestions> suggestRealmTargets(CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		loadRealms(MinecraftServer.getInstance());
		List<String> targets = new ArrayList<>();
		for (String realmId : listRealmIds()) {
			targets.add(realmId);
			Realm loaded = getRealm(realmId);
			List<String> dimensions = loaded != null ? loaded.getDimensionIds() : RealmDimension.defaultAndModIds();
			if (loaded == null) {
				dimensions.addAll(loadRegistryDimensions(realmId).keySet());
			}
			dimensions.forEach(dimension -> targets.add(realmId + ":" + dimension));
		}
		return suggest(targets, builder);
	}

	private interface Suggester {
		List<String> list() throws IOException;
	}

	private static CompletableFuture<Suggestions> suggestFrom(SuggestionsBuilder builder, Suggester suggester) {
		try {
			loadRealms(MinecraftServer.getInstance());
			return suggest(suggester.list(), builder);
		} catch (IOException exception) {
			return builder.buildFuture();
		}
	}

	static CompletableFuture<Suggestions> suggestPersonalTemplate(CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		return suggestFrom(builder, () -> {
			List<String> names = new ArrayList<>(RealmTemplateManager.listTemplates());
			names.add(RealmSettings.NO_TEMPLATE);
			return names;
		});
	}

	static CompletableFuture<Suggestions> suggestTemplateTargets(CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		return suggestFrom(builder, () -> {
			List<String> targets = new ArrayList<>();
			for (String template : RealmTemplateManager.listTemplates()) {
				targets.add(template);
				List<String> dimensions = new ArrayList<>(RealmDimension.DEFAULT_DIMENSIONS.keySet());
				dimensions.addAll(RealmTemplate.load(template).dimensions().keySet());
				dimensions.forEach(dimension -> targets.add(template + ":" + dimension));
			}
			return targets;
		});
	}

	static CompletableFuture<Suggestions> suggestBasesForDimensionTarget(CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		try {
			if (!getTarget(context).contains(":")) {
				return builder.buildFuture();
			}
		} catch (RuntimeException exception) {
			return builder.buildFuture();
		}
		return suggest(RealmDimensions.baseChoiceNames(), builder);
	}

	static CompletableFuture<Suggestions> suggestInstanceCreateTargets(CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		return suggestFrom(builder, () -> {
			List<String> targets = new ArrayList<>(RealmTemplateManager.listTemplates());
			listRealmIds().forEach(realm -> targets.add(realm + ":"));
			return targets;
		});
	}

	static CompletableFuture<Suggestions> suggestTemplatePrefixes(CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		return suggestFrom(builder, () -> RealmTemplateManager.listTemplates().stream().map(template -> template + ":").toList());
	}

	static CompletableFuture<Suggestions> suggestKeys(CommandContext<CommandSource> context, SuggestionsBuilder builder, boolean instance) {
		List<String> keys = new ArrayList<>(MetadataTags.FLAGS);
		keys.add("origin");
		try {
			String realmId = RealmTarget.parse(getTarget(context)).realm();
			dimensionIdsOf(realmId, instance).forEach(dimension -> keys.add(MetadataTags.PERSISTENT_PREFIX + RealmDimension.storedId(dimension)));
			if (instance) {
				dimensionIdsOf(realmId, true).forEach(dimension -> keys.add(MetadataTags.WORLD_TYPE_PREFIX + dimension));
			}
		} catch (RuntimeException exception) {
		}
		RealmDimension.DEFAULT_DIMENSIONS.values().forEach(id -> keys.add(MetadataTags.ROUTE_PREFIX + id));
		return suggest(keys, builder);
	}

	static CompletableFuture<Suggestions> suggestValues(CommandContext<CommandSource> context, SuggestionsBuilder builder, boolean instance) {
		String key;
		String realmId;
		try {
			key = ArgumentTypeString.getString(context, "key");
			realmId = RealmTarget.parse(getTarget(context)).realm();
		} catch (RuntimeException exception) {
			return builder.buildFuture();
		}
		List<String> values = new ArrayList<>();
		if (key.equals("origin")) {
			values.addAll(dimensionIdsOf(realmId, instance));
		} else if (key.startsWith(MetadataTags.WORLD_TYPE_PREFIX)) {
			values.addAll(RealmDimensions.worldTypeNames());
		} else if (key.startsWith(MetadataTags.ROUTE_PREFIX)) {
			List<String> destinations = new ArrayList<>();
			destinations.add("local:origin");
			dimensionIdsOf(realmId, instance).forEach(dimension -> destinations.add("local:" + dimension));
			for (String realm : listRealmIds()) {
				destinations.add("realm:" + realm + ":origin");
				dimensionIdsOf(realm, true).forEach(dimension -> destinations.add("realm:" + realm + ":" + dimension));
			}
			String typed = builder.getRemaining();
			for (String destination : destinations) {
				values.add(destination);
				// Option suggestions only once the destination is fully typed.
				if (typed.equals(destination) || typed.startsWith(destination + ";")) {
					values.add(destination + ";coordinates=");
					values.add(destination + ";connectPortal=false");
				}
			}
		} else {
			values.addAll(List.of("true", "false"));
		}
		return suggest(values, builder);
	}

	private static List<String> dimensionIdsOf(String realmId, boolean instance) {
		loadRealms(MinecraftServer.getInstance());
		List<String> names = new ArrayList<>(instance ? RealmDimension.defaultAndModIds() : RealmDimension.DEFAULT_DIMENSIONS.keySet());
		try {
			if (instance) {
				Realm loaded = getRealm(realmId);
				names.addAll(loaded != null ? loaded.getDefinedDimensions().keySet() : loadRegistryDimensions(realmId).keySet());
			} else {
				names.addAll(RealmTemplate.load(realmId).dimensions().keySet());
			}
		} catch (IOException | RuntimeException exception) {
		}
		return names;
	}

	static CompletableFuture<Suggestions> suggestTemplates(CommandContext<CommandSource> context, SuggestionsBuilder builder) {
		try {
			loadRealms(MinecraftServer.getInstance());
			return suggest(RealmTemplateManager.listTemplates(), builder);
		} catch (IOException exception) {
			return builder.buildFuture();
		}
	}

	static CompletableFuture<Suggestions> suggest(List<String> names, SuggestionsBuilder builder) {
		String prefix = builder.getRemainingLowerCase();
		for (String name : names) {
			if (name.toLowerCase().startsWith(prefix)) {
				builder.suggest(name);
			}
		}
		return builder.buildFuture();
	}
}
