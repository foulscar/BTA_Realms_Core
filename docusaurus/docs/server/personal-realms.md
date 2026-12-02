---
sidebar_position: 5
---

# Personal realms

Personal realms give every player a private persistent realm of their own. The feature is **off by default**.

## Turn it on

```text
/realms settings personalRealms true
/realms settings personalTemplate <template|none>   optional
```

`personalRealms` is read once at startup and cached; if you edit `config/realmscore.properties` by hand, restart the server.

## For players

```text
/realms personal
```

The first use creates the realm `personal_<username>`; later uses take the player back to it. It is built from the template set by `personalTemplate` (`DEFAULT` if none), shares the player's normal inventory, and unloads when empty.

Players cannot create realms whose names start with `personal`.

## Renames

Realms are stored under the player's UUID, so they survive username changes. When a player changes username, their realm is renamed at their next login or `/realms personal`:

- if the new name is taken, a numeric suffix is added,
- the old name stays reserved for that player.

## Turning it off

Turning the feature off hides `/realms personal` and stops restoring players into their personal realm at login. Nothing is deleted; the realm files stay on disk.

## Templates

Existing personal realms keep the template they were created from. Because realms read a template's chunks for unvisited areas, saving or resetting that template also changes the unvisited areas of personal realms made from it.
