# Iris & Oculus Shader Switcher

> Cycles through shader packs by hotkey, keeps each pack's own option file with the profile, and switches by dimension.

---

## What it does

Iris and Oculus store the options of a shader pack in one file per pack (`<pack>.txt`). This mod saves the selected pack together with that file as a named profile, so the same pack can be kept at, for example, a playable setting and a screenshot setting, and switched between the two without opening the shader options screen every time.

One hotkey cycles through the saved profiles and then OFF, another saves the current pack and its settings as a new profile, and another binds the current profile to the dimension you are in, so entering that dimension switches to it by itself. With no saved profiles the cycle key simply turns shaders on and off.

A profile saved while the pack is still at its default settings stays that way: switching back to it removes the option file, so every value returns to the default. An option file whose contents no profile's snapshot already holds is copied to `config/shaderswitcher/profiles/_backup/` before it is removed or replaced, and a snapshot discarded because every value went back to the default is moved there instead of being deleted.

It adds no blocks, items, screens or commands. Only the client needs it.

## Requirements

| Minecraft | Loader | Shader loader |
|---|---|---|
| 1.21.1 | NeoForge 21.1 or newer | Iris |
| 1.21.1 | Fabric | Iris |
| 1.20.1 | Forge 47 or newer | Oculus |
| 1.20.1 | Fabric | Iris |
| 26.3 | NeoForge 26.3 or newer | Iris |
| 26.3 | Fabric | Iris |
| 26.4 | NeoForge 26.4 or newer | Iris |
| 26.4 | Fabric | Iris |

Iris/Oculus is optional: without it the mod loads and stays inactive, and builds from before the `net.irisshaders.iris` package are left inactive with a single warning line. It is referenced at compile time only and is never bundled.

## Installation

Put the jar in the `mods` folder next to Iris or Oculus. The cycle key is `H`; Save and Bind are unbound until you set them in `Options → Controls → Key Binds` under "Shader Switcher". Profiles are kept in `config/shaderswitcher.json` and `config/shaderswitcher/profiles/`.

## Reporting a problem

Use the comment section on the CurseForge project page, or send a message to [@kuronami333](https://x.com/kuronami333) on X. Please include the mod list and the log.
