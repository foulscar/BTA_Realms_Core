---
sidebar_position: 2
---

# Flags

Flags change how a realm behaves. Templates carry the same flags; a realm created from a template starts with the template's values.

Set a flag on a realm with `/realms instance set <realm> <flag> <true|false>`, or on a template with `/realms template set <template> <flag> <true|false>`.

| Flag | Default | Meaning |
| --- | --- | --- |
| `sharePlayerSaves` | `true` | Players keep their normal inventory, health and stats in this realm. When `false`, the realm keeps a **separate save** for every player, so each realm has its own inventory. |
| `unloadWhenIdle` | `true` | Unload the realm when its last player leaves. Turn it off to keep a realm running. |
| `loadOnStartup` | `false` | Load the realm when the server starts. Needs a persistent realm and `unloadWhenIdle=false`. |
| `respawnInRealm` | `true` | Respawn players who die in the realm inside it. When `false`, they respawn in the overworld (a [route](routing.md) still applies). |
| `savePlayerCoords` | `false` | Remember where each player was in the realm and put them back there next time they enter. When `false`, entering starts at the realm's spawn. Always on while `sharePlayerSaves` is `false`. |

:::note
Flags of the `DEFAULT` realm and the `DEFAULT` template are fixed and cannot be changed.
:::

## Other keys

`/realms instance set` and `/realms template set` also take:

| Key | Meaning |
| --- | --- |
| `origin` | The dimension players enter the realm in. |
| `persistent.<dimension>` | Make a dimension persistent (`true`) or temporary (`false`). On a live realm this only works while the dimension is unloaded, and never for the vanilla dimensions of `DEFAULT`. |
| `worldType.<dimension>` | Change the world type of a dimension (realms only; refused on template-based dimensions). |
| `route.<id>` | Route a dimension portal elsewhere. See [Routing](routing.md). |

## Common setups

**A temporary arena that disappears afterwards**: a template with no persistent dimensions. The realm is temporary, the realm unloads when the last player leaves, and its scratch files are deleted.

**A persistent realm that stays loaded**:

```text
/realms instance set myrealm persistent.overworld true
/realms instance set myrealm unloadWhenIdle false
/realms instance set myrealm loadOnStartup true
```

**A realm with its own inventory**:

```text
/realms instance set myrealm sharePlayerSaves false
```
