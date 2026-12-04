---
sidebar_position: 1
---

# Settings

Mod-wide settings live in `config/realmscore.properties` and are changed with `/realms settings`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `defaultSharePlayerSaves` | `true` | Value of `sharePlayerSaves` for **new** templates. |
| `defaultUnloadWhenIdle` | `true` | Value of `unloadWhenIdle` for **new** templates. |
| `defaultRespawnInRealm` | `true` | Value of `respawnInRealm` for **new** templates. |
| `defaultSavePlayerCoords` | `false` | Value of `savePlayerCoords` for **new** templates. |
| `personalSharePlayerSaves` | `true` | Value of `sharePlayerSaves` for **newly created** personal realms. |
| `personalUnloadWhenIdle` | `true` | Value of `unloadWhenIdle` for **newly created** personal realms. |
| `personalRespawnInRealm` | `true` | Value of `respawnInRealm` for **newly created** personal realms. |
| `personalSavePlayerCoords` | `true` | Value of `savePlayerCoords` for **newly created** personal realms. |
| `personalRealms` | `false` | Turns [personal realms](personal-realms.md) on. Read once at startup. |
| `personalTemplate` | none | Template that new personal realms are made from. Use `none` for `DEFAULT`. |

```text
/realms settings defaultUnloadWhenIdle false
/realms settings personalTemplate lobby
```

:::note
`personalRealms` is read once and cached, so editing it in the file by hand needs a restart.
:::
