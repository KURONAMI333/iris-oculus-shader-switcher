# Iris & Oculus Shader Switcher

A client-only mod for Minecraft 1.21.1 (NeoForge and Fabric) that works with Iris or Oculus.

Shader packs together with their per-pack option files are saved as profiles in `config/shaderswitcher.json` (snapshots in `config/shaderswitcher/profiles/`). A hotkey cycles through the saved profiles plus OFF, another saves the current pack as a new profile, and another binds the current profile to the current dimension for automatic switching. With no saved profiles, the cycle key simply toggles shaders on and off.

Iris/Oculus is optional: without it the mod loads and stays inactive. It is referenced at compile time only and is never bundled.
