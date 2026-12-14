---
sidebar_position: 3
---

# Concepts

Realms, dimensions and templates are wrappers around BTA's existing world and `Dimension` implementation. BTA still creates, ticks, saves and sends the worlds; Realms! Core groups them, stores settings beside them and routes players between them.

## Realm

A **realm** is a named container of dimensions with its own settings. Realm names use letters, digits, `.`, `-` and `_`.

A realm has:

- an **origin**: the dimension players arrive in (the overworld unless changed),
- **flags** (see [Flags](flags.md)),
- **routes** (see [Routing](routing.md)),
- the **template** it was made from, if any.

### The DEFAULT realm

`DEFAULT` is your server's normal world. It is always loaded, can never be unloaded or deleted, and its flags are fixed (`sharePlayerSaves=true`, `unloadWhenIdle=false`, `loadOnStartup=true`, `respawnInRealm=true`, `savePlayerCoords=false`). You can still add custom dimensions to it.

## Dimension

A **dimension** is a world inside a realm, addressed as `realm:dimension`, for example `DEFAULT:nether`.

- Every realm and template has `overworld`, `nether` and `drift`, based on BTA's three dimensions.
- You can add **custom dimensions** that are based on one of those or on a dimension added by another mod, optionally with a different world type.
- Dimension names use letters, digits, `.`, `-` and `_`, and cannot be only digits.
- Dimensions added by other mods work like the vanilla three. `DEFAULT` uses them directly; every other realm gets its own copy, which can be saved, reset and reseeded like any other dimension.

Players only ever see BTA's base dimension; which realm dimension they are in is the server's business.

## Template

A **template** is a saved set of dimensions (terrain, settings, spawn points) that realms are created from. Templates live in `realms_TEMPLATES/`. The built-in `DEFAULT` template is virtual: it always exists and generates fresh worlds.

## Persistent or temporary

Persistence is set **per dimension**.

- A **persistent** dimension is written to disk and survives restarts.
- A **temporary** dimension is never saved and is deleted when its realm unloads.

A realm is persistent when at least one of its dimensions is. Persistent realms are stored under `realms_PERSISTENT/` and come back after a restart; realms with only temporary dimensions are scratch worlds. A dimension added to a persistent realm is persistent by default; set `persistent.<dimension>` to `false` before loading it to make it temporary.

## Loaded or unloaded

A realm that is **loaded** has dimensions running in memory. Realms load when someone enters them, when you run `/realms instance load`, or at startup if `loadOnStartup` is on. With `unloadWhenIdle` on, a realm unloads as soon as its last player leaves.
