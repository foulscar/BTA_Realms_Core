---
sidebar_position: 4
---

# Examples

## A temporary minigame arena

```java
public static Realm startMatch(MinecraftServer server, Template arenaTemplate, List<PlayerServer> players) throws IOException {
    Realm arena = Realm.create(server, null, arenaTemplate);
    arena.setUnloadWhenIdle(server, true);
    for (PlayerServer player : players) {
        arena.sendPlayer(server, player);
    }
    return arena;
}
```

A realm's dimensions are persistent only where the template marks them so. A template without persistent dimensions gives a temporary realm. With `unloadWhenIdle` on, as in this example, it is deleted after the last player leaves.

## A persistent resource world

```java
Realm resources = Realm.create(server, RealmId.of("resources"), Template.DEFAULT);
resources.setFlag(server, "persistent.overworld", "true");
resources.setFlag(server, "unloadWhenIdle", "false");
resources.setFlag(server, "loadOnStartup", "true");
```

## Detecting whether a world is a realm

```java
public static String describe(WorldServer world) {
    int id = world.dimension.id;
    if (!Realms.isRealmDimension(id)) {
        return "plain BTA dimension";
    }
    RealmDimension dimension = Realms.getDimension(id);
    return dimension.getRealm().getId() + ":" + dimension.getId();
}
```

## Adding a custom dimension to a template

```java
Template hub = Template.of(TemplateId.of("hub"));
hub.create(null);
hub.addDimension("sky", 0, null);
```
