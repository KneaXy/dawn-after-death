# Changelog

## 1.4.2

- Fixed: the local mode could remove monsters that the game would not make disappear on its own, such as shulkers and zombie villagers being cured. They are now kept, including those added by other mods.
- The local mode now also keeps monsters that another mod prevents from disappearing, such as Piglin Prisoners from Bygone Nether.

## 1.4.1

- Fixed: with an instant respawn, `onDeath` commands could run on the player's old body and have no effect.

## 1.4.0

- New `LOCAL` mode: peace only around the place where the player respawns, without changing the difficulty.
- New `onDeath` and `onRespawn` lists to run your own commands or datapack functions.

## 1.3.0

- Works in single player, not only on dedicated servers.
- New config file: every part can be changed or turned off.

## 1.2.2

- Dawn, clear weather and 3 seconds of Peaceful after a player death.
