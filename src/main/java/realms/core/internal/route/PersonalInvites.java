package realms.core.internal.route;

import realms.core.internal.realm.Realm;
import realms.core.internal.util.Lang;
import realms.core.internal.util.Vectors;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static realms.core.internal.realm.PersonalRealms.personalRealmIdOf;
import static realms.core.internal.route.RealmTransfer.sendPlayerToLanding;

/**
 * Temporary invites from a player in their personal realm to an online player. Held in memory only. An invite expires
 * after {@link #TIMEOUT_SECONDS}, and is cancelled when its sender leaves their realm or either player logs out.
 * A player can have one pending invite to any given invitee, and can send a new invite only every
 * {@link #COOLDOWN_SECONDS}. An invitee can hold invites from several senders and picks one with {@code accept <player>}.
 */
public final class PersonalInvites {
	public static final int TIMEOUT_SECONDS = 60;
	public static final int COOLDOWN_SECONDS = 10;

	private static final List<Invite> PENDING = new ArrayList<>();
	private static final Map<UUID, Long> LAST_SENT = new HashMap<>();

	private record Invite(UUID sender, String senderName, UUID invitee, long expiresAtMillis) {
	}

	private PersonalInvites() {
	}

	public static boolean isInPersonalRealm(MinecraftServer server, PlayerServer player) throws IOException {
		String personal = personalRealmIdOf(server, player.uuid);
		Realm here = RealmRoutes.realmOfDimension(player.dimension);
		return personal != null && here != null && personal.equals(here.id);
	}

	public static List<String> onlineNames(MinecraftServer server) {
		List<String> names = new ArrayList<>();
		for (PlayerServer player : server.playerList.playerEntities) {
			names.add(player.username);
		}
		return names;
	}

	/** Names of the players holding a live invite to this player, for tab completion on {@code accept}. */
	public static List<String> pendingSenderNames(UUID invitee) {
		prune(System.currentTimeMillis());
		List<String> names = new ArrayList<>();
		for (Invite invite : PENDING) {
			if (invite.invitee().equals(invitee)) {
				names.add(invite.senderName());
			}
		}
		return names;
	}

	public static void invite(MinecraftServer server, PlayerServer sender, String inviteeName) throws IOException {
		if (!isInPersonalRealm(server, sender)) {
			throw new IllegalStateException(Lang.t("realmscore.command.not_in_personal"));
		}
		PlayerServer invitee = findOnline(server, inviteeName);
		if (invitee == null) {
			throw new IllegalArgumentException(Lang.t("realmscore.command.invite_offline", inviteeName));
		}
		if (invitee.uuid.equals(sender.uuid)) {
			throw new IllegalArgumentException(Lang.t("realmscore.command.invite_self"));
		}
		if (invitee.dimension == sender.dimension) {
			throw new IllegalArgumentException(Lang.t("realmscore.command.invite_already_here", invitee.username));
		}
		long now = System.currentTimeMillis();
		prune(now);
		if (hasPending(sender.uuid, invitee.uuid)) {
			throw new IllegalStateException(Lang.t("realmscore.command.invite_duplicate", invitee.username));
		}
		Long last = LAST_SENT.get(sender.uuid);
		if (last != null && now - last < COOLDOWN_SECONDS * 1000L) {
			long remaining = (COOLDOWN_SECONDS * 1000L - (now - last) + 999) / 1000;
			throw new IllegalStateException(Lang.t("realmscore.command.invite_cooldown", String.valueOf(remaining)));
		}
		PENDING.add(new Invite(sender.uuid, sender.username, invitee.uuid, now + TIMEOUT_SECONDS * 1000L));
		LAST_SENT.put(sender.uuid, now);
		sender.sendMessage(Lang.t("realmscore.command.invite_sent", invitee.username, String.valueOf(TIMEOUT_SECONDS)));
		invitee.sendMessage(Lang.t("realmscore.command.invite_received", sender.username, sender.username, String.valueOf(TIMEOUT_SECONDS)));
	}

	/** Accepts the invite from {@code senderName}, teleports the invitee to the sender, and cancels the invitee's other invites. */
	public static void accept(MinecraftServer server, PlayerServer invitee, String senderName) throws IOException {
		long now = System.currentTimeMillis();
		Invite invite = findFrom(invitee.uuid, senderName);
		if (invite == null) {
			throw new IllegalStateException(Lang.t("realmscore.command.invite_none", senderName));
		}
		if (now > invite.expiresAtMillis()) {
			PENDING.remove(invite);
			throw new IllegalStateException(Lang.t("realmscore.command.invite_expired"));
		}
		PlayerServer sender = online(server, invite.sender());
		if (sender == null || !isInPersonalRealm(server, sender)) {
			PENDING.remove(invite);
			throw new IllegalStateException(Lang.t("realmscore.command.invite_stale"));
		}
		if (invitee.dimension == sender.dimension) {
			throw new IllegalArgumentException(Lang.t("realmscore.command.invite_already_here", invitee.username));
		}
		PENDING.remove(invite);
		cancelTo(server, invitee, now);
		sendPlayerToLanding(server, invitee, sender.dimension, Vectors.checked(sender.x, sender.y, sender.z));
		sender.sendMessage(Lang.t("realmscore.command.invite_accepted", invitee.username));
	}

	/** Cancels every invite the player sent, telling each invitee who is still online and whose invite is still live. */
	public static void cancelFrom(MinecraftServer server, UUID sender) {
		long now = System.currentTimeMillis();
		Iterator<Invite> invites = PENDING.iterator();
		while (invites.hasNext()) {
			Invite invite = invites.next();
			if (!invite.sender().equals(sender)) {
				continue;
			}
			invites.remove();
			PlayerServer invitee = online(server, invite.invitee());
			if (invitee != null && now <= invite.expiresAtMillis()) {
				invitee.sendMessage(Lang.t("realmscore.command.invite_cancelled", invite.senderName()));
			}
		}
	}

	/** Drops the player's own pending invites and any invites they sent. */
	public static void onLogout(MinecraftServer server, UUID player) {
		PENDING.removeIf(invite -> invite.invitee().equals(player));
		cancelFrom(server, player);
	}

	/** Cancels the invitee's other pending invites once they accept one, telling each sender who is still online. */
	private static void cancelTo(MinecraftServer server, PlayerServer invitee, long now) {
		Iterator<Invite> invites = PENDING.iterator();
		while (invites.hasNext()) {
			Invite invite = invites.next();
			if (!invite.invitee().equals(invitee.uuid)) {
				continue;
			}
			invites.remove();
			PlayerServer sender = online(server, invite.sender());
			if (sender != null && now <= invite.expiresAtMillis()) {
				sender.sendMessage(Lang.t("realmscore.command.invite_superseded", invitee.username));
			}
		}
	}

	private static void prune(long now) {
		PENDING.removeIf(invite -> now > invite.expiresAtMillis());
		LAST_SENT.values().removeIf(last -> now - last >= COOLDOWN_SECONDS * 1000L);
	}

	private static boolean hasPending(UUID sender, UUID invitee) {
		for (Invite invite : PENDING) {
			if (invite.sender().equals(sender) && invite.invitee().equals(invitee)) {
				return true;
			}
		}
		return false;
	}

	private static Invite findFrom(UUID invitee, String senderName) {
		for (Invite invite : PENDING) {
			if (invite.invitee().equals(invitee) && invite.senderName().equalsIgnoreCase(senderName)) {
				return invite;
			}
		}
		return null;
	}

	private static PlayerServer findOnline(MinecraftServer server, String name) {
		for (PlayerServer player : server.playerList.playerEntities) {
			if (player.username.equalsIgnoreCase(name)) {
				return player;
			}
		}
		return null;
	}

	private static PlayerServer online(MinecraftServer server, UUID id) {
		for (PlayerServer player : server.playerList.playerEntities) {
			if (player.uuid.equals(id)) {
				return player;
			}
		}
		return null;
	}
}
