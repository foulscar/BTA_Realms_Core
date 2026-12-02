---
sidebar_position: 3
---

# Known limitations

- **Mod dimensions.** Some mod dimensions log a "Dimension load order issue" at startup. Their numeric IDs are stored in realm data, so changing a mod's dimension IDs breaks any realm built on them.
- **Loaded realm dimensions.** The mod can have at most 128 realm dimensions loaded at once, with runtime IDs 0 to 127, because clients receive the dimension ID as a byte. When every ID is in use, the mod does not load another realm dimension. It logs a warning, and players are not sent into it.
- **No legacy migration.** Old pre-release data layouts are not converted.
- **Testing.** The player-facing flows (transfers, respawns, login restore) have not been exercised on a live server yet. Back up before relying on the mod.
