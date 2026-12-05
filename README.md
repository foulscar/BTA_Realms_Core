![Realms! Core](docusaurus/static/img/realms_header.png)

# Realms! Core

> 📖 **Read the documentation: <https://foulscar.github.io/BTA_Realms_Core>**
>
> [Installation](https://foulscar.github.io/BTA_Realms_Core/server/installation) · [Quick start](https://foulscar.github.io/BTA_Realms_Core/server/quick-start) · [Commands](https://foulscar.github.io/BTA_Realms_Core/server/commands) · [Mod developer API](https://foulscar.github.io/BTA_Realms_Core/api/overview)

Realms! Core is a server-side Fabric mod for [Better than Adventure](https://www.betterthanadventure.net/) 8.0.1. It adds **realms**: named groups of dimensions that can be created, loaded, unloaded and deleted while the server is running.

It is also a **library with a public API**: other mods can create and manage realms, templates and dimensions through the `realms.core` package. See the [API overview](https://foulscar.github.io/BTA_Realms_Core/api/overview).

## Features

- **Templates**: saved sets of dimensions (chunk-data and settings) that realms are copied from.
- **Realms (instances)**: created from a template, named automatically or by you. Loaded on demand, unloaded when idle.
- **Per-dimension persistence**: persistent dimensions survive restarts; temporary ones are deleted when their realm unloads.
- **Flags**: per-realm behaviour for shared player saves, unloading, loading at startup, respawn location and saved position.
- **Routing**: send a nether or drift portal to another dimension, another realm, or a fixed position.
- **Personal realms** (optional): one persistent realm per player, created on first use. Players can invite online friends into their realm with `/realms personal invite <player>`; invitees accept with `/realms personal accept <player>`.
- **Public API**: depend on the mod and manage realms from your own code (`Realm`, `Template`, `RealmDimension`, `Realms`).

Realms are a wrapper: BTA still generates, ticks, saves and networks the worlds. Realms! Core groups, configures and routes them.

## Requirements

- Better than Adventure **8.0.1** with the BTA Fabric loader
- [HalpLibe](https://github.com/Turnip-Labs/halplibe) 6.2.0 for BTA 8.0.1
- Java 17 or newer

## Install

Download `realmscore-<version>.jar` from the [Releases](https://github.com/foulscar/BTA_Realms_Core/releases) page and copy it into the server's `mods/` directory and start the server. If your server already has a world in `world/`, set `level-name=world` in `server.properties` before the first start. See [Installation](https://foulscar.github.io/BTA_Realms_Core/server/installation).

## Quick start

Run in game as an operator:

```text
/realms template create lobby
/realms template edit lobby:overworld
/realms template save
/realms instance create arena from lobby
/realms instance enter arena
/realms instance leave
/realms instance unload arena
```

Run `/realms template save` before leaving the edit copy, or your edits are lost. `/realms help` lists every command. See [Quick start](https://foulscar.github.io/BTA_Realms_Core/server/quick-start).

## For mod developers

Add `"realmscore": "*"` to `depends` in your `fabric.mod.json` and compile against the jar. Only the `realms.core` package is API; everything under `realms.core.internal` can change at any time. See [Mod developers](https://foulscar.github.io/BTA_Realms_Core/api/overview) and the [examples](https://foulscar.github.io/BTA_Realms_Core/api/examples).

## Documentation

| I want to... | Read |
| --- | --- |
| Install the mod | [Installation](https://foulscar.github.io/BTA_Realms_Core/server/installation) |
| Try the commands | [Quick start](https://foulscar.github.io/BTA_Realms_Core/server/quick-start) |
| Understand realms, templates and dimensions | [Concepts](https://foulscar.github.io/BTA_Realms_Core/server/concepts) |
| Look up a command | [Commands](https://foulscar.github.io/BTA_Realms_Core/server/commands) |
| Configure flags, routing, settings | [Flags](https://foulscar.github.io/BTA_Realms_Core/server/flags) · [Routing](https://foulscar.github.io/BTA_Realms_Core/server/routing) · [Settings](https://foulscar.github.io/BTA_Realms_Core/server/settings) |
| Find where data is stored | [Disk layout](https://foulscar.github.io/BTA_Realms_Core/server/disk-layout) |
| Write a mod that uses realms | [Mod developers](https://foulscar.github.io/BTA_Realms_Core/api/overview) |
