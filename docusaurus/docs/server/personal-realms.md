---
sidebar_position: 5
---

# Personal realms

Personal realms give every player a private persistent realm of their own. The feature is **off by default**.

## Turn it on

```text
/realms settings personalRealms true
/realms settings personalTemplate <template|none>   optional, default none (DEFAULT)
```

The template is shared by all players. Only operators can change it, with `/realms settings`; players cannot pick their own.

`personalRealms` is read once at startup and cached; if you edit `config/realmscore.properties` by hand, restart the server.

## For players

```text
/realms personal [enter]   go to your realm (the first use creates it)
/realms personal leave     return to the overworld from any personal realm
/realms personal info      show your realm's details
/realms personal reset     wipe your realm and start it over
/realms personal invite <player>   invite an online player to your realm
/realms personal accept <player>  accept a pending invite from that player
```

To leave any personal realm, yours or one you were invited to, run `/realms personal leave`. Entering a personal realm shows this reminder in chat.

The first `enter` creates the realm `personal_<username>`; later uses take the player back to it. `info` never creates the realm. `reset` deletes everything in the realm, including its saved player data, and regenerates it the next time it loads; it is not undoable. It is built from the template set by `personalTemplate` (`DEFAULT` if none), shares the player's normal inventory, and unloads when empty.

Players cannot create realms whose names start with `personal`.

## Invites

While you are inside your realm, `/realms personal invite <player>` sends an online player a temporary invite. They accept with `/realms personal accept <player>`, naming the inviter, and arrive at your current position in the realm, placed on the ground like any other arrival. Other rules:

- invitees can hold invites from several players at once; the name picks which one to accept,
- an invite expires after 60 seconds,
- you can only have one pending invite to the same player, and can send a new invite only every 10 seconds,
- accepting an invite cancels the invitee's other pending invites, and tells those senders,
- leaving your realm, logging out, or the invitee logging out cancels the invite,
- players invited into your realm leave it with `/realms personal leave`, like any personal realm,
- invites are kept in memory only and are lost on server restart.

## Renames

Realms are stored under the player's UUID, so they survive username changes. When a player changes username, their realm is renamed at their next login or `/realms personal`:

- if the new name is taken, a numeric suffix is added,
- the old name stays reserved for that player.

## Turning it off

Turning the feature off hides `/realms personal` and stops restoring players into their personal realm at login. Nothing is deleted; the realm files stay on disk.

## Templates

Existing personal realms keep the template they were created from. Because realms read a template's chunks for unvisited areas, saving or resetting that template also changes the unvisited areas of personal realms made from it.
