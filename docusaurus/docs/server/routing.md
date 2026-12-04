---
sidebar_position: 4
---

# Routing

Routing decides where a portal (or a respawn) leads. Without routing, going through a nether portal in a realm leads to **that realm's** nether, and going back leads to its overworld, so every realm behaves like a complete world of its own.

A **route** overrides this for one dimension of one realm. Routes belong to a realm or template and are stored with it. A temporary realm keeps its routes only in memory, so they are lost when it is removed.

## Setting a route

```text
/realms instance set <realm> route.<id> <destination>
/realms template set <template> route.<id> <destination>
```

`<id>` is the BTA dimension the player is leaving towards: `0` overworld, `1` nether, `2` drift.

## Destinations

| Destination | Meaning |
| --- | --- |
| `local:<dimension>` | A dimension of the same realm: a default (`overworld`, `nether`, `drift`) or a custom one. |
| `local:origin` | The origin dimension of the same realm. |
| `realm:<realm>:<dimension>` | A dimension of another realm. The realm must be persistent. |
| `realm:<realm>:origin` | The origin dimension of another realm. The realm must be persistent. |

Add `;coordinates=x,y,z` to arrive at a fixed position:

```text
/realms instance set lobby route.1 realm:survival:nether;coordinates=0,70,0
```

Add `;connectPortal=false` to skip portal creation. The player arrives at the given coordinates. Without them, a realm that saves player coordinates puts the player at their saved position, and otherwise at the destination dimension's worldspawn. No portal is built on the other side. The default, `connectPortal=true`, builds a portal using BTA's or a mod's normal portal logic:

```text
/realms instance set lobby route.1 realm:survival:nether;connectPortal=false
```

## Respawns

Respawns follow the same routes, except that a respawn that already lands in the same realm stays there.

## Loading

Destinations load automatically when a player is sent to them. A dimension of the same realm that is not loaded yet is loaded on demand, and a `realm:` destination loads its persistent realm first. Only persistent realms can be route destinations.
