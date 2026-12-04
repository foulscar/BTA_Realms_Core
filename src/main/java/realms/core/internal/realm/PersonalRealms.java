package realms.core.internal.realm;

import realms.core.internal.storage.MetadataTags;
import realms.core.internal.storage.RealmFlag;
import realms.core.internal.route.RouteTarget;
import realms.core.internal.template.RealmTemplateManager;
import realms.core.internal.util.Lang;
import net.minecraft.server.MinecraftServer;
import com.mojang.nbt.tags.CompoundTag;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Stream;
import static realms.core.internal.realm.RealmRegistry.REALMS_BY_ID;
import static realms.core.internal.realm.RealmRegistry.deleteRecursively;
import static realms.core.internal.realm.RealmRegistry.paths;
import static realms.core.internal.realm.RealmRegistry.realmExists;
import static realms.core.internal.realm.RealmRegistry.realmIdOfKey;
import static realms.core.internal.realm.RealmRegistry.realmKey;
import static realms.core.internal.realm.RealmRegistry.realmPropertyOfKey;
import static realms.core.internal.realm.RealmRegistry.registry;
import static realms.core.internal.realm.RealmRegistry.saveRegistry;
import static realms.core.internal.realm.RealmRegistry.setRealmProperty;
import static realms.core.internal.storage.MetadataTags.ROUTE_PREFIX;
import static realms.core.internal.storage.RealmPlayerSaves.playerSaveIndex;
import static realms.core.internal.storage.RealmPlayerSaves.savePlayerSaveIndex;
import static realms.core.internal.route.RealmRoutes.renameRouteTarget;
import static realms.core.internal.realm.RealmFlags.setDimensionPersistent;
import static realms.core.internal.realm.RealmInstanceManager.LOGGER;
import static realms.core.internal.realm.RealmCreation.createRealm;
import static realms.core.internal.realm.RealmUnloading.discardRealm;
import static realms.core.internal.realm.RealmInstanceManager.ensureLoaded;
import static realms.core.internal.realm.RealmRestore.loadPersistentRealm;
import static realms.core.internal.realm.RealmCreation.rollbackRegistry;
import static realms.core.internal.realm.RealmUnloading.unloadRealm;

/** Personal realm IDs, ownership, renaming and name reservations. */
public final class PersonalRealms {
	private PersonalRealms() {
	}

	static final String RESERVED_PREFIX = "personal";

	private static final String PERSONAL_PREFIX = "personal_";

	static final String OWNER_PROPERTY = "owner";

	private static final int MAX_NAME_SUFFIX = 1000;

	private static final String NAME_RESERVATIONS_FILE = "name-reservations.properties";

	private static String personalRealmId(String playerName) {
		return PERSONAL_PREFIX + playerName;
	}

	static boolean isPersonalRealm(String realmId) {
		return realmId != null && realmId.startsWith(PERSONAL_PREFIX);
	}

	private static String personalRealmOwnedBy(UUID playerId) {
		String owner = playerId.toString();
		for (String key : MetadataTags.keys(registry)) {
			String realmId = realmIdOfKey(key);
			if (OWNER_PROPERTY.equals(realmPropertyOfKey(key)) && owner.equals(MetadataTags.get(registry, key)) && isPersonalRealm(realmId)) {
				return realmId;
			}
		}
		return null;
	}

	public static void syncPersonalRealmId(MinecraftServer server, UUID playerId, String playerName) {
		if (!RealmSettings.personalRealmsEnabled()) {
			return;
		}
		try {
			ensureLoaded(server);
			String owned = personalRealmOwnedBy(playerId);
			if (owned != null) {
				renamePersonalRealm(server, playerId, owned, playerName);
			}
		} catch (IOException | RuntimeException exception) {
			LOGGER.warn(Lang.t("realmscore.log.personal_rename_failed", playerName), exception);
		}
	}

	public static String resolveRealmId(String realmId, UUID playerId) {
		if (realmId == null || !isPersonalRealm(realmId)) {
			return realmId;
		}
		try {
			if (!playerId.toString().equals(loadNameReservations().getProperty(realmId))) {
				return realmId;
			}
		} catch (IOException exception) {
			LOGGER.warn(Lang.t("realmscore.log.reservations_read_failed"), exception);
			return realmId;
		}
		String current = personalRealmOwnedBy(playerId);
		return current == null ? realmId : current;
	}

	private static String renamePersonalRealm(MinecraftServer server, UUID playerId, String oldId, String playerName) throws IOException {
		String base = personalRealmId(playerName);
		Properties reservations = loadNameReservations();
		String target = null;
		for (int suffix = 1; suffix <= MAX_NAME_SUFFIX && target == null; suffix++) {
			String candidate = suffix == 1 ? base : base + "_" + suffix;
			if (candidate.equals(oldId)) {
				return oldId;
			}
			if (!personalNameTaken(candidate, playerId, reservations)) {
				target = candidate;
			}
		}
		if (target == null) {
			throw new IllegalStateException(Lang.t("realmscore.error.personal_no_free_name", playerName));
		}
		moveRealm(server, oldId, target, playerId);
		LOGGER.info(Lang.t("realmscore.log.personal_renamed", oldId, target));
		return target;
	}

	private static boolean personalNameTaken(String candidate, UUID playerId, Properties reservations) {
		String owner = MetadataTags.get(registry, realmKey(candidate, OWNER_PROPERTY));
		if (owner != null) {
			return !owner.equals(playerId.toString());
		}
		if (realmExists(candidate)) {
			return true;
		}
		String reservedFor = reservations.getProperty(candidate);
		return reservedFor != null && !reservedFor.equals(playerId.toString());
	}

	private static void moveRealm(MinecraftServer server, String oldId, String newId, UUID playerId) throws IOException {
		ensureLoaded(server);
		Realm loaded = REALMS_BY_ID.get(oldId);
		if (loaded != null) {
			if (loaded.hasPlayersOtherThan(null)) {
				throw new IllegalStateException(Lang.t("realmscore.error.personal_in_use"));
			}
			unloadRealm(server, loaded);
		}
		CompoundTag registrySnapshot = new CompoundTag();
		MetadataTags.putAll(registrySnapshot, registry);
		try {
			for (String key : MetadataTags.keys(registry).stream().filter(key -> oldId.equals(realmIdOfKey(key))).toList()) {
				MetadataTags.copy(registry, realmKey(newId, realmPropertyOfKey(key)), registry, key);
				MetadataTags.remove(registry, key);
			}
			for (String key : MetadataTags.keys(registry)) {
				String property = realmPropertyOfKey(key);
				if (property != null && property.startsWith(ROUTE_PREFIX)) {
					renameRoute(registry, key, oldId, newId);
				}
			}
			saveRegistry();
		} catch (IOException | RuntimeException exception) {
			MetadataTags.clear(registry);
			MetadataTags.putAll(registry, registrySnapshot);
			throw exception;
		}
		for (Realm other : REALMS_BY_ID.values()) {
			other.routes.replaceAll((dimensionId, target) -> renameRouteTarget(target, oldId, newId));
		}
		String owner = playerId.toString();
		if (oldId.equals(playerSaveIndex.getProperty(owner))) {
			playerSaveIndex.setProperty(owner, newId);
			savePlayerSaveIndex();
		}
		Properties reservations = loadNameReservations();
		reservations.remove(newId);
		reservations.setProperty(oldId, owner);
		saveNameReservations(reservations);
		renameRoutesInTemplates(oldId, newId);
		try {
			deleteRecursively(paths.temporary().resolve(oldId));
			deleteRecursively(paths.temporary().resolve(newId));
		} catch (IOException exception) {
			LOGGER.warn(Lang.t("realmscore.log.temp_delete_failed", oldId), exception);
		}
	}

	private static boolean renameRoute(CompoundTag tags, String key, String oldId, String newId) {
		RouteTarget route;
		try {
			route = RouteTarget.fromTag(MetadataTags.getCompound(tags, key));
		} catch (IllegalArgumentException exception) {
			return false;
		}
		RouteTarget renamed = renameRouteTarget(route, oldId, newId);
		MetadataTags.setRoute(tags, key, renamed);
		return !renamed.equals(route);
	}

	private static void renameRoutesInTemplates(String oldId, String newId) {
		try (Stream<Path> templates = Files.list(paths.templates())) {
			for (Path directory : templates.filter(Files::isDirectory).filter(path -> RealmTemplateManager.isLoadableTemplate(path.getFileName().toString())).toList()) {
				CompoundTag metadata = RealmTemplateManager.loadTemplateMetadata(directory.getFileName().toString());
				boolean changed = false;
				for (String key : MetadataTags.keys(metadata)) {
					if (key.startsWith(ROUTE_PREFIX)) {
						changed |= renameRoute(metadata, key, oldId, newId);
					}
				}
				if (changed) {
					RealmTemplateManager.writeMetadata(directory, metadata);
				}
			}
		} catch (IOException exception) {
			LOGGER.warn(Lang.t("realmscore.log.template_routes_update_failed", oldId), exception);
		}
	}

	private static Properties loadNameReservations() throws IOException {
		Properties reservations = new Properties();
		Path path = paths.personal().resolve(NAME_RESERVATIONS_FILE);
		if (Files.isRegularFile(path)) {
			try (var input = Files.newInputStream(path)) {
				reservations.load(input);
			}
		}
		return reservations;
	}

	private static void saveNameReservations(Properties reservations) throws IOException {
		Path path = paths.personal().resolve(NAME_RESERVATIONS_FILE);
		Path temporary = path.resolveSibling(NAME_RESERVATIONS_FILE + ".tmp");
		try (var output = Files.newOutputStream(temporary)) {
			reservations.store(output, Lang.t("realmscore.file.reservations_comment"));
		}
		Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
	}

	/** The current id of the player's personal realm, or null if they have none. Creates nothing. */
	public static String personalRealmIdOf(MinecraftServer server, UUID playerId) throws IOException {
		ensureLoaded(server);
		return personalRealmOwnedBy(playerId);
	}

	public static Realm getOrCreatePersonalRealm(MinecraftServer server, UUID playerId, String playerName) throws IOException {
		String owned = personalRealmOwnedBy(playerId);
		if (owned != null) {
			return loadPersistentRealm(server, renamePersonalRealm(server, playerId, owned, playerName));
		}
		String name = personalRealmId(playerName);
		Realm existing = loadPersistentRealm(server, name);
		if (existing != null) {
			throw new IllegalStateException(Lang.t("realmscore.error.personal_belongs_other", name));
		}
		if (personalNameTaken(name, playerId, loadNameReservations())) {
			throw new IllegalStateException(Lang.t("realmscore.error.personal_reserved", name));
		}
		String template = RealmSettings.personalRealmTemplate();
		Realm realmInstance = null;
		try {
			setRealmProperty(name, OWNER_PROPERTY, playerId.toString());
			realmInstance = createRealm(server, name, template, false, null, true);
			realmInstance.setSharePlayerSaves(RealmSettings.get(RealmSettings.PERSONAL_SHARE_PLAYER_SAVES));
			realmInstance.setUnloadWhenIdle(RealmSettings.get(RealmSettings.PERSONAL_UNLOAD_WHEN_IDLE));
			realmInstance.setFlag(RealmFlag.RESPAWN_IN_REALM, RealmSettings.get(RealmSettings.PERSONAL_RESPAWN_IN_REALM));
			realmInstance.setFlag(RealmFlag.SAVE_PLAYER_COORDS, RealmSettings.get(RealmSettings.PERSONAL_SAVE_PLAYER_COORDS));
			realmInstance.setLoadOnStartup(false);

			setDimensionPersistent(realmInstance, realmInstance.originDimensionId, true);
			return realmInstance;
		} catch (IOException | RuntimeException exception) {
			if (realmInstance != null) {
				discardRealm(server, realmInstance);
			}
			rollbackRegistry(name, exception);
			throw exception;
		}
	}
}
