---
sidebar_position: 6
---

# Player saves

How a player's data behaves when they move between realms is controlled by three flags: `sharePlayerSaves`, `respawnInRealm` and `savePlayerCoords`. See [Flags](flags.md) for what each does.

## Shared and private saves

- With `sharePlayerSaves=true`, the player uses their normal player file in every such realm. Realms with this flag still remember per-player details (last position, bed spawn) in the realm's own `player_realm_data.dat`.
- With `sharePlayerSaves=false`, the realm keeps its own player file for each player (`players/<uuid>.dat` in the realm folder). Entering the realm switches to that file and leaving switches back.
- Temporary dimensions always use the normal player file.

## Positions

For realms with `savePlayerCoords=true`, the player's last position in that realm is recorded on every save and restored when they come back from another realm.

When there is no saved position, a realm transfer puts the player at the destination dimension's spawn. Portals keep their usual coordinate scaling.

Logging out and back in always returns a player to where their own save file says they were.

## Beds

A bed spawn set inside a shared-save realm applies to that realm only. `DEFAULT` keeps the shared spawn.

## Temporary dimensions

Entering a temporary dimension never becomes the player's saved position. The server remembers the last **persistent** location, and that is what is saved on quit, so a player logging out in an arena logs back in at their last persistent location.

## Login

On login the player is returned to the persistent realm and dimension they were last in, or to the overworld spawn when there is none. Personal realms are restored only while the personal realms feature is on.

## Resets

Resetting a realm deletes the per-player records it holds.
