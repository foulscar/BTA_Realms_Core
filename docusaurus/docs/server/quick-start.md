---
sidebar_position: 2
---

# Quick start

The commands below are run in game by an operator. The console cannot run the player-context subcommands (`enter`, `leave`, `edit`, `save`).

## 1. Create a template

A template is a saved world that new realms are copied from. Create one and build in it:

```text
/realms template create lobby
/realms template edit lobby:overworld
```

You are moved into a scratch copy of the template's overworld (`<name>_edit`). Make your changes, then save them back into the template:

```text
/realms template save
```

:::caution
The scratch copy is deleted when everyone leaves it. Run `/realms template save` before you leave or your edits are lost.
:::

## 2. Create a realm from the template

```text
/realms instance create lobby
```

This creates a new, automatically named realm from the template. To choose the name yourself:

```text
/realms instance create arena from lobby
```

## 3. Go there and come back

```text
/realms instance enter arena
/realms instance leave
```

## 4. Clean up

```text
/realms instance unload arena
```

A realm with players inside cannot be unloaded.

## Next

- Keep a realm across restarts: see [Flags](flags.md).
- Send a nether portal to another realm: see [Routing](routing.md).
- Every command: see [Commands](commands.md). `/realms help` lists them in game.
