---
sidebar_position: 2
---

# Disk layout

Everything lives next to your world, inside the server directory.

```text
config/realmscore.properties             mod-wide settings
realms_PERSISTENT/
  DEFAULT/                               the main world (default level-name)
    dimensions/<name>/                   persistent custom dimensions of DEFAULT
  <realm>/                               a persistent realm
    realm.dat                            realm settings
    level.dat, data/
    dimensions/<dim>/                    chunk data per dimension
    players/<uuid>.dat                   private player saves
  player-save-index.properties           which realm holds a player's private save
realms_PERSONAL/<player uuid>/           personal realms, same layout as a persistent realm
realms_TEMPLATES/<template>/
  template.dat                           template settings
  dimensions/<dim>/                      template terrain
realms_TEMPORARY/<realm>/                scratch space, deleted when the realm is discarded and wiped on startup
```

Every loaded realm gets a `realms_TEMPORARY/<realm>/` folder, including realms with no persistent dimensions. On startup the whole `realms_TEMPORARY/` folder is deleted, so nothing in it survives a restart.

## Backups

Back up `realms_PERSISTENT`, `realms_PERSONAL`, `realms_TEMPLATES` and `config/realmscore.properties`. `realms_TEMPORARY` can be ignored.

## Folder names

A realm folder is only loaded when the realm's stored ID matches its folder name (personal realms are matched by player UUID instead). Do not rename folders by hand.
