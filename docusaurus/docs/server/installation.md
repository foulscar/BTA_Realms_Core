---
sidebar_position: 1
---

# Installation

## Requirements

- A Better than Adventure **8.0.1** server running the BTA Fabric loader.
- [HalpLibe](https://github.com/Turnip-Labs/halplibe) 6.2.0 for BTA 8.0.1.
- Java 17 or newer.

## Install

1. Stop the server.
2. Put `realmscore-<version>.jar` in the server's `mods` folder.
3. Start the server. The first start creates the `realms_*` folders described in [Disk layout](disk-layout.md).

Players connect with an unmodified client.

## The default world folder changes

When `level-name` is **not** set in `server.properties`, Realms! Core makes the server use `realms_PERSISTENT/DEFAULT` as its world folder instead of `world`. That folder is the **DEFAULT realm**: your normal survival world.

:::warning Existing worlds
If your server already has a world in `world/`, set `level-name=world` in `server.properties` before you install the mod. Otherwise the server starts a new world in `realms_PERSISTENT/DEFAULT`.
:::

## Permissions

`/realms personal` (when enabled) and `/realms help` are open to every player. Everything else needs **admin** (operator) rights.

## Updating

Replace the jar and restart. Realm and template data are stored next to your worlds and are not touched by the jar. The mod does not migrate data written by older, pre-release layouts.
