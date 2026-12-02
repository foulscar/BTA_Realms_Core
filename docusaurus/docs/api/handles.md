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
| `getTemplate()` | The template it was made from. |
| `getOriginDimension()` | Where players arrive. |
| `getDimension(String)` | A dimension by name. |
| `getDimensions()` | All dimensions. |
| `addDimension(server, id, baseDimensionId, worldType)` | Add a custom dimension. `baseDimensionId` is `0` overworld, `1` nether or `2` drift; `worldType` may be `null`. |
| `setFlag(server, key, value)` | Set a flag or key, using the same keys and values as `/realms instance set`. |
| `setUnloadWhenIdle(server, boolean)` | Shortcut for the `unloadWhenIdle` flag. |
| `sendPlayer(server, player, DyeColor)` | Send a player to the origin dimension. |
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
| `create(Template source)` | Create the template, optionally as a copy of `source` (`null` for a fresh one). |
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
| `sendPlayer(server, player, DyeColor, Vector3dc)` | Teleport a player here. A `null` position uses the saved or spawn position. |

## Realms

Static lookups for working with BTA dimension IDs:

| Method | Description |
| --- | --- |
| `isRealmDimension(int)` | Whether a runtime dimension ID belongs to a realm. |
| `getRealm(int)` | The realm of a runtime dimension ID, or `null`. |
| `getDimension(int)` | The `RealmDimension` of a runtime dimension ID, or `null`. |
| `sendPlayerToDimension(server, player, id, DyeColor, Vector3dc)` | Send a player to a dimension **without** routing. |

## IDs

`RealmId.of(String)` and `TemplateId.of(String)` validate on creation and throw `IllegalArgumentException` for bad values. `.value()` gives the string. `TemplateId.DEFAULT` names the built-in template.
