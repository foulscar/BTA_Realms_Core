---
sidebar_position: 3
---

# Known limitations

- **Mod dimensions.** Dimensions registered by other mods are not part of any realm except `DEFAULT`; other realms get temporary copies that cannot be saved, reset or reseeded. Some mod dimensions log a "Dimension load order issue" at startup.
- **Templates and mod dimensions.** Templates do not capture copies of mod dimensions.
- **Dimension IDs.** Realm dimensions get runtime IDs that are sent to clients as a byte; IDs of 128 and above arrive as negative numbers.
- **No legacy migration.** Old pre-release data layouts are not converted.
- **Testing.** The player-facing flows (transfers, respawns, login restore) have not been exercised on a live server yet. Back up before relying on the mod.
