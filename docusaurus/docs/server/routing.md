---
sidebar_position: 4
---

# Routing

Routing decides where a portal (or a respawn) leads. Without routing, going through a nether portal in a realm leads to **that realm's** nether, and going back leads to its overworld, so every realm behaves like a complete world of its own.

A **route** overrides this for one dimension of one realm. Routes belong to a realm or template and are stored with it.

## Setting a route

```text
/realms instance set <realm> route.<id> <destination>
/realms template set <template> route.<id> <destination>
```

`<id>` is the BTA dimension the player is leaving towards: `0` overworld, `1` nether, `2` drift. Use `none` to remove the route.

## Destinations

| Destination | Meaning |
| --- | --- |
| `dimension:<id>` | A BTA dimension, by ID, as a literal. |
| `local:<dimension>` | A named dimension of the same realm. |
| `realm:<realm>` | The origin dimension of another realm. |
| `realm:<realm>:<dimension>` | A specific dimension of another realm. |

Add `;coordinates=x,y,z` to arrive at a fixed position:

```text
/realms instance set lobby route.1 realm:survival:nether;coordinates=0,70,0
```

## Respawns

Respawns follow the same routes, except that a respawn that already lands in the same realm stays there.

## Loading

The destination loads automatically when a player is sent to it. A temporary destination that is not loaded cannot be reached; load it first with `/realms instance load`.
