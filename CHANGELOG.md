# Changelog

## 1.4.2 for Minecraft 1.20.1

- Fixed: the local mode could remove monsters that the game would not make disappear on its own, such as shulkers and zombie villagers being cured. They are now kept, including those added by other mods. Wardens are still removed.
- Forge: the local mode now also keeps monsters that another mod prevents from disappearing.

## 1.4.1 for Minecraft 1.20.1

- Works on Forge and Fabric, with the same settings as the 1.16.5 version.
- The config file is read again while the game is running.
- Includes the `onDeath` fix from version 1.4.1 for Minecraft 1.16.5.

## 1.4.0

- New `LOCAL` mode: peace only around the place where the player respawns, without changing the difficulty.
- New `onDeath` and `onRespawn` lists to run your own commands or datapack functions.

## 1.3.0

- Works in single player, not only on dedicated servers.
- New config file: every part can be changed or turned off.

## 1.2.2

- Dawn, clear weather and 3 seconds of Peaceful after a player death.
