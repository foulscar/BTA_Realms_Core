---
sidebar_position: 1
---

# Overview

Other mods can create and manage realms through the `realms.core` package.

:::warning Only `realms.core` is API
Everything under `realms.core.internal` (including the mod entrypoint `RealmsCore`) can change at any time. Only depend on the classes listed here.
:::

## Depending on the mod

Add the mod jar to your project and declare it as a dependency in your `fabric.mod.json`:

```json
"depends": {
  "realmscore": "*"
}
```

Compile against the jar (for example with a `modImplementation` or `compileOnly` entry in Gradle, using the jar you run your server with).

## The classes

| Class | Purpose |
| --- | --- |
| [`Realm`](handles.md#realm) | A named realm: create it, add dimensions, change flags, set routes, send players. |
| [`Template`](handles.md#template) | A saved template that realms are created from. |
| [`RealmDimension`](handles.md#realmdimension) | One dimension of a realm: load it, get its world, send players. |
| [`Realms`](handles.md#realms) | Static lookups from a runtime dimension ID. |
| `RealmId`, `TemplateId` | Validated ID records. |

## Handles

`Realm`, `Template` and `RealmDimension` are **handles**: lightweight references identified by ID. Getting a handle does not create or load anything, and a handle stays valid when the realm unloads. Two handles with the same ID are equal.

## Conventions

- Methods take the `MinecraftServer` when they may load worlds or write to disk.
- Methods that touch disk declare `IOException`.
- Positions are JOML `Vector3dc`. A `null` position means "use the default arrival point".
- Invalid IDs, unknown flags and illegal changes throw `IllegalArgumentException` or `IllegalStateException` with a readable message.
- Call everything from the server thread.
- Realm and dimension IDs use letters, digits, `.`, `-` and `_`.
- Worlds are plain BTA `WorldServer`s. Portal colours (BTA `DyeColor`) only matter for travel through a native portal; the API's explicit transfer methods do not take one.
