---
sidebar_position: 1
---

# Installation

## Requirements

- Better than Adventure **8.0.1** with the BTA Fabric loader.
- [HalpLibe](https://github.com/Turnip-Labs/halplibe) 6.2.0 for BTA 8.0.1.
- Java 17 or newer.

The mod is server-side only. Clients are not modified.

## Install

Copy `realmscore-<version>.jar` into the server's `mods/` directory and start the server. On first start the mod creates the `realms_*` directories described in [Disk layout](disk-layout.md).

## Level folder

If `level-name` is not set in `server.properties`, the mod sets the server's world folder to `realms_PERSISTENT/DEFAULT` instead of `world`. That folder is the [DEFAULT realm](concepts.md#the-default-realm).

:::warning Existing worlds
If your server already has a world in `world/`, set `level-name=world` in `server.properties` before the first start with the mod. Otherwise the server creates an empty level in `realms_PERSISTENT/DEFAULT` and leaves `world/` unused.
:::

## Permissions

`/realms help` and `/realms personal` (when [personal realms](personal-realms.md) are enabled) are open to all players. All other subcommands require operator rights.

## Updating

Stop the server, replace the jar, and start it again. Realm and template data is stored beside your worlds and is not changed by the jar. Data written by pre-release layouts is not migrated; see [Known limitations](limitations.md).
