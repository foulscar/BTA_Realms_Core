---
sidebar_position: 1
---

# Commands

All commands start with `/realms`. They need admin rights except `/realms help` and `/realms personal`.

In-game, `/realms help` lists every command, and `/realms help <command>` explains one and tab-completes.

## Targets

Many commands take a **target**: `realm` for a whole realm, or `realm:dimension` for one dimension, such as `arena:nether`.

## General

| Command | What it does |
| --- | --- |
| `/realms` or `/realms info` | Version, your location, and the number of loaded realms and templates. |
| `/realms help [command]` | Command list, or help for one command. |
| `/realms personal [enter]` | Go to your own persistent realm. Only available when [personal realms](personal-realms.md) are on. |
| `/realms personal leave` | Return to the overworld from any personal realm, including one you were invited to. |
| `/realms personal info` | Show your personal realm's details. |
| `/realms personal reset` | Wipe your personal realm and regenerate it from its template. Players inside are moved out first. |
| `/realms personal invite <player>` | Invite an online player to your personal realm. Only works while you are inside it. |
| `/realms personal accept <player>` | Accept a pending invite from that player and arrive at their current position, placed on the ground. |

## Instances (realms)

| Command | What it does |
| --- | --- |
| `instance list` | Loaded realms. |
| `instance info [realm]` | Dimensions, origin, template, flags, routes and players. Without a name: the realm you are in. |
| `instance create <template>` | New automatically named realm from a template. |
| `instance create <realm> from <template>` | New realm with a name you choose. |
| `instance create <name>` | When no template has that name: an empty realm of that name, made from `DEFAULT`. |
| `instance create <realm>:<dim> from <template>[:<dim>]` | Add a dimension copied from a template (creates the realm first if needed). |
| `instance create <realm>:<dim> [<base>]` | Add a custom dimension. `<base>` is `overworld`, `nether`, `drift`, or a world type. It defaults to `overworld`. |
| `instance enter <realm[:dim]>` | Move yourself in, loading it if needed. |
| `instance leave` | Leave the realm you are in. |
| `instance load <realm[:dim]>` | Load without entering. |
| `instance unload <realm[:dim]>` | Unload a dimension or the whole realm. Refused while players are inside. |
| `instance reset [realm[:dim]]` | Delete a dimension's saved data so it regenerates (or returns to its template's version). Without a dimension, the realm's own data is discarded too. Players inside are sent to the overworld first. |
| `instance set <realm> <key> <value>` | Change a [flag or key](flags.md). |

`DEFAULT` can be the realm of `create <realm>:<dim>` to add custom dimensions to the main world. The main world itself cannot be unloaded.

## Templates

| Command | What it does |
| --- | --- |
| `template list` | All templates. |
| `template info <template>` | Dimensions, origin, flags and routes. |
| `template create <template>[:<dim>] [from <source>[:<dim>] \| <base>]` | New template, copy, or custom dimension. |
| `template edit <template:dim>` | Enter a scratch copy to build in. |
| `template save` | Write the scratch copy back. |
| `template reset [template:dim]` | Delete a template dimension's terrain so it regenerates. |
| `template set <template> <key> <value>` | Change a flag or key. |

See [Templates](templates.md).

## Settings

`/realms settings` shows the mod-wide settings; `/realms settings <setting> <value>` changes one. See [Settings](settings.md).
