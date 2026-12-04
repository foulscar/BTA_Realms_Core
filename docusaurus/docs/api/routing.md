---
sidebar_position: 3
---

# Routing

`requestedDimensionId` is the BTA dimension a portal or respawn asks for: `0`, `1` or `2`. A route replaces what the realm does for that request. See the server-owner [Routing](../server/routing.md) page for the player-facing behaviour.

| Method | Destination |
| --- | --- |
| `routeToBtaDimension(requested, destinationId, position)` | A local dimension, by its BTA dimension ID. Throws if no dimension has that ID. |
| `routeToLocal(requested, dimension, position)` | A dimension of the same realm. |
| `routeTo(requested, RealmDimension, position)` | A dimension of any realm. |
| `routeTo(requested, Realm, position)` | A realm's origin dimension. |
| `clearRoute(requested)` | Go back to the default behaviour. |

All of them are called on the source `Realm`, take a nullable `Vector3dc position` and declare `IOException`. Routes are stored with the realm.

```java
Realm lobby = Realm.of(RealmId.of("lobby"));
Realm survival = Realm.of(RealmId.of("survival"));

lobby.routeTo(1, survival, null);
lobby.routeTo(2, survival.getDimension("nether"), new Vector3d(0, 70, 0));
lobby.clearRoute(1);
```
