---
sidebar_position: 2
---

# Classes

## Realm

```java
Realm realm = Realm.of(RealmId.of("arena"));
```

| Method | Description |
| --- | --- |
| `static Realm of(RealmId)` | Handle for an ID. Nothing is created. |
| `static Realm create(MinecraftServer, RealmId, Template)` | Create a realm. Both ID and template may be `null`: no ID generates a name, no template uses `Template.DEFAULT`. |
| `getId()` | The ID. |
| `isLoaded()` | Whether any dimension is running. |
| `getTemplate()` | The template it was made from, or `null` if the realm is not loaded. |
| `getOriginDimension()` | Where players arrive, or `null` if the realm is not loaded. |
| `getDimension(String)` | A dimension by name. |
| `getDimensions()` | Every dimension the realm can load, loaded or not. Empty if the realm is not loaded. |
| `addDimension(server, id, baseDimensionId, worldType)` | Add a custom dimension. `baseDimensionId` is `0` overworld, `1` nether or `2` drift; `worldType` may be `null`. |
| `setFlag(server, key, value)` | Set a flag or key, using the same keys and values as `/realms instance set`. |
| `setUnloadWhenIdle(server, boolean)` | Shortcut for the `unloadWhenIdle` flag. |
| `sendPlayer(server, player)` | Send a player to the origin dimension. |
| `routeToBtaDimension`, `routeToLocal`, `routeTo`, `clearRoute` | Portal routing, see [Routing](routing.md). |

## Template

```java
Template lobby = Template.of(TemplateId.of("lobby"));
if (!lobby.exists()) {
    lobby.create(null);
}
```

| Method | Description |
| --- | --- |
| `Template.DEFAULT` | The built-in template. |
| `static Template of(TemplateId)` | Handle for an ID. |
| `static List<Template> list()` | All templates. |
| `getId()`, `exists()` | Identity and existence. |
| `create(Template source)` | Create the template, optionally as a copy of `source` (`null` for a fresh one). Unlike `/realms template create`, which waits for a first save, the template is published immediately. |
| `setFlag(key, value)` | Set a flag or key. |
| `addDimension(id, baseDimensionId, worldType)` | Add a custom dimension. |

## RealmDimension

```java
RealmDimension dimension = realm.getOriginDimension();
dimension.load(server);
WorldServer world = dimension.getWorld();
```

| Method | Description |
| --- | --- |
| `static of(Realm, String)` | Handle for a named dimension. |
| `static fromRuntimeId(int)` | Handle for a loaded dimension's runtime ID, or `null`. |
| `getRealm()`, `getId()` | Owning realm and dimension name. |
| `getBaseDimensionId()` | The BTA dimension it is based on. |
| `isLoaded()` | Whether it is running. |
| `getRuntimeDimensionId()` | The BTA dimension ID used while it is loaded. |
| `load(server)` | Load it and return its runtime dimension ID. |
| `getWorld()` | The BTA `WorldServer`, once loaded. |
| `sendPlayer(server, player, Vector3dc)` | Teleport a player here. A `null` position uses the saved or spawn position. |

## Realms

Static lookups for working with BTA dimension IDs:

| Method | Description |
| --- | --- |
| `isRealmDimension(int)` | Whether a runtime dimension ID belongs to a realm. |
| `getRealm(int)` | The realm of a runtime dimension ID, or `null`. |
| `getDimension(int)` | The `RealmDimension` of a runtime dimension ID, or `null`. |
| `isPersonalDimension(int)` | Whether a runtime dimension ID belongs to a personal realm. |
| `getDimensionName(int)` | The `realm:dimension` name of a runtime dimension ID, or `null` if unknown. Names stay the same between runs; runtime IDs can be reused. |
| `getRuntimeDimensionId(String)` | The runtime ID of a `realm:dimension` name, or `-1` if it is malformed or the dimension is not loaded. |
| `getDimensionDataDirectory(int)` | Where the dimension's chunks are written, as an `Optional<Path>`. Empty if the dimension is not persistent, so its data lasts only as long as it does. |
| `getDimensionStorageDirectory(int)` | Where the dimension's own data goes: its data directory when saved, otherwise the realm's temporary folder. Empty for a non-realm ID. |
| `getDimensionSourceDirectory(int)` | The template folder the dimension was created from, which unvisited chunks are read from. Empty if there is none. |
| `sendPlayerToDimension(server, player, id, Vector3dc)` | Send a player to a dimension **without** routing. |

## IDs

`RealmId.of(String)` and `TemplateId.of(String)` validate on creation and throw `IllegalArgumentException` for bad values. `.value()` gives the string. `TemplateId.DEFAULT` names the built-in template.
