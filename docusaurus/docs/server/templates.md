---
sidebar_position: 3
---

# Templates

A template stores the terrain and settings that new realms are copied from. Realms created from the same template start from the same layout.

## Create and edit

```text
/realms template create <name>
/realms template create <name> from <other>      copy an existing template
/realms template create <name>:<dim> <base>      add a custom dimension
/realms template edit <name>:<dim>               step into a scratch copy to build in
/realms template save                            write your edits back into the template
```

`<base>` is `overworld`, `nether` or `drift` (or `0`, `1`, `2`), or a world type, which is based on the overworld, nether or drift according to its class.

Editing happens in a temporary realm called `<name>_edit`. It unloads when idle and its scratch files are deleted, so **unsaved edits are lost**. Run `/realms template save` first. A new template's folder is only written to disk on that first save; if you leave without saving, the template is dropped.

## Inspect and change

```text
/realms template list
/realms template info <name>
/realms template set <name> <key> <value>
/realms template reset [<name>:<dim>]
```

`template reset` deletes a template dimension's saved terrain so it regenerates. Players editing it are sent to the overworld and their unsaved edits are dropped.

Template keys are the [flags](flags.md), `origin`, `persistent.<dimension>` and `route.<id>`.

## Templates and existing realms

Realms created from a template read the template's chunks for areas players have not visited yet. If you save the template again, or reset it, unvisited areas of realms made from it change; areas players already visited do not.

## The DEFAULT template

`DEFAULT` is built in. It generates fresh worlds, its flags are fixed, and its folder is only created when something is stored in it.
