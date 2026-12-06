# Credits

Void Client is free software licensed under the **GNU General Public License v3.0 or later**
(see [LICENSE](LICENSE)). Parts of it are based on other GPL/MIT projects listed below.

## Meteor Client

- Project: <https://github.com/MeteorDevelopment/meteor-client>
- Copyright (c) Meteor Development
- License: GNU General Public License v3.0
- Base commit: [`e558115690`](https://github.com/MeteorDevelopment/meteor-client/tree/e55811569069a1d00ec55532e5c9fdf9d10f23f8)
- Movement, Combat, World, Misc (and the files ported with them) use Meteor's Minecraft 26.1 tree,
  [`efb676db75`](https://github.com/MeteorDevelopment/meteor-client/tree/efb676db75f62853cf3e3c95af75d673839a0829),
  because the base commit already targets a newer Minecraft. Each file's `Original:` link names the commit it came from.

The module system in `src/client/java/com/axell/voidclient/client/meteor/` (modules, categories,
settings, keybinds, friends, rotation/inventory helpers, 3D renderer) and the `Module*Mixin` classes
are ported from Meteor Client and adapted to Void Client (Minecraft 1.21.10 – 26.1.2, Void's dashboard,
save folder and compatibility layer).

Following GPL-3.0 section 5(a), every ported file:

1. keeps Meteor's original copyright header,
2. states `Modified for Void Client by xVoid Axell, 2026`,
3. links the original file at the base commit (`Original: https://github.com/MeteorDevelopment/meteor-client/blob/...`).

This is checked on every build by [`.github/scripts/check-meteor-headers.sh`](.github/scripts/check-meteor-headers.sh).
Files written from scratch for Void inside that package (for example `VoidCore.java`) carry Void's own header instead.

The HUD inventory textures `assets/void_client/textures/hud/container*.png` are copied from Meteor Client
(`assets/meteor-client/textures/`, GPL-3.0) for the Inventory HUD element.

Void Client is **not** affiliated with or endorsed by Meteor Development. Please report bugs in the ported
features to this repository, not to Meteor.

When Meteor and Void both have a feature, Void keeps its own version:

| Meteor module | Kept Void feature |
|---|---|
| Fullbright | Fullbright |
| AutoTotem | Auto-Totem |
| Criticals | Auto Critical |
| VeinMiner | Vein & Tree |
| Waypoints | Waypoints |
| InfinityMiner | Auto Pilot |

## Libraries

| Library | Author | License | Use |
|---|---|---|---|
| [Orbit](https://github.com/MeteorDevelopment/orbit) | Meteor Development | MIT | event bus for the module system (bundled) |
| [Starscript](https://github.com/MeteorDevelopment/starscript) | Meteor Development | MIT | template language of the Text HUD (bundled) |
| [Fabric API](https://github.com/FabricMC/fabric) | FabricMC | Apache-2.0 | mod loader API |
