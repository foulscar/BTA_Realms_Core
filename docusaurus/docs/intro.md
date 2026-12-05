---
slug: /intro
sidebar_position: 1
---

![Realms! Core](/img/realms_header.png)

# Realms! Core

Realms! Core is a server-side Fabric mod for [Better than Adventure](https://www.betterthanadventure.net/) 8.0.1. It adds **realms**: named groups of dimensions that can be created, loaded, unloaded and deleted while the server is running.

Clients are not modified. Players connect with an unmodified BTA 8.0.1 client.

## Realms are a wrapper

BTA already has worlds and dimensions, and it owns their generation, ticking, saving and network protocol. Realms! Core does not replace any of that. It sits above BTA's implementation:

- A **realm** is a named container with its own settings: an origin dimension, flags, routes, and the template it came from.
- A **dimension** inside a realm is a real BTA `Dimension` backed by a real `WorldServer`. The mod registers it at runtime under an internal ID.
- The mod writes its own metadata (`realm.dat`, `template.dat`) next to BTA's chunk data, and decides where players and portal requests go.

The world itself still lives where BTA puts it. Realms! Core groups, configures and routes; it does not generate or store terrain.

## What it provides

- **Templates**: saved sets of dimensions (terrain and settings) that realms are copied from.
- **Realms (instances)**: created from a template, named automatically or by you. Loaded on demand, unloaded when idle.
- **Persistence per dimension**: a persistent dimension is saved to disk and survives restarts; a temporary one is deleted when its realm unloads.
- **Flags**: per-realm behaviour for shared player saves, unloading, loading at startup, respawn location and saved position.
- **Routing**: a portal request from a realm's nether or drift can be sent to another dimension, another realm, or a fixed position in either.
- **Personal realms** (optional): one persistent realm per player, created on first use. Players can invite online friends into their realm, with a temporary invite that expires and is cancelled when either side leaves or logs out.

Typical uses are minigame and event worlds created from a template and discarded afterwards, persistent side worlds that are reset on a schedule, per-player worlds, and portals between worlds.

## How it works

1. **Startup.** The mod loads the realm registry and any realm with `loadOnStartup` set. The `DEFAULT` realm wraps the server's own world.
2. **Loading.** Each dimension of a realm gets a `Dimension` and a `WorldServer`, a runtime ID from 0 to 127, and an entry in the server's world map.
3. **Transfers.** When a player changes dimension, the mod resolves the destination (the realm's origin, a configured route, or a named dimension), then moves the player there.
4. **Client view.** Clients only ever receive BTA's base dimension ID for a dimension. The realm a player is in is server-side state.
5. **Unloading.** A realm with `unloadWhenIdle` unloads when its last player leaves. Its temporary dimensions are deleted.

Runtime IDs are assigned when a dimension loads, so use realm and dimension names, not IDs, to refer to things.

## What to do next

| I want to... | Read |
| --- | --- |
| Install the mod | [Installation](server/installation.md) |
| Try the commands | [Quick start](server/quick-start.md) |
| Understand realms, templates and dimensions | [Concepts](server/concepts.md) |
| Look up a command | [Commands](server/commands.md) |
| Find where data is stored | [Disk layout](server/disk-layout.md) |
| Write a mod that uses realms | [Mod developers](api/overview.md) |
