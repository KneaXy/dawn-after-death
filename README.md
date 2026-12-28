<img src="logo.png" alt="Dawn After Death logo" width="128">

# Dawn After Death

**Dying at night in a hard modpack should not mean dying again right away.**

When a player dies, the world:
- goes back to dawn of the same day
- clears rain and thunder
- switches to Peaceful for 3 seconds, then restores your difficulty

Works in **single player** and on **servers**. Every part can be changed or turned off, and you can add **your own commands**.

## Settings
Edit `config/dawn-after-death.toml`, then restart the game or the server.

| Setting | Default | What it does |
|---|---|---|
| `enabled` | `true` | Turns the whole mod on or off |
| `changeTime` | `true` | Changes the time after a death |
| `timeOfDay` | `0` | Time to set: 0 = dawn, 6000 = noon, 12000 = sunset |
| `clearRain` | `true` | Stops the rain |
| `clearThunder` | `true` | Stops the thunder |
| `changeDifficulty` | `true` | Gives a short time of peace |
| `peaceMode` | `WORLD` | `WORLD`: for everyone. `LOCAL`: only around the place where the player respawns |
| `seconds` | `3` | How long it lasts, from 1 to 3600 |
| `temporaryDifficulty` | `PEACEFUL` | `WORLD` only: `PEACEFUL`, `EASY` or `NORMAL` |
| `localRadius` | `48` | `LOCAL` only: distance in blocks, from 1 to 128 |
| `neverRemove` | empty | `LOCAL` only: monsters to keep, such as `"somemod:*"` |
| `onDeath` | empty | Commands to run when a player dies |
| `onRespawn` | empty | Commands to run when the player respawns |

## Local peace
With `peaceMode = "LOCAL"`, the difficulty does not change. Monsters around the respawn place are removed, and new ones cannot appear there until the time is over.

Bosses, named monsters, tamed creatures and monsters that cannot despawn are kept.

## Your own commands
```toml
[commands]
onDeath = ["say Someone died!", "function mypack:death"]
onRespawn = ["effect give @s minecraft:resistance 10 1"]
```
- `@s` is the player, and `~ ~ ~` is their position.
- Use `function` to run a full script from a datapack.
- Commands have full server permissions, so only let people you trust edit this file.
- If a command does nothing or has a mistake, the reason is written in the log.

## Good to know
- Time, weather and the `WORLD` mode affect **everyone**, not only the player who died. On a larger server, use `LOCAL` and turn off the time and weather changes.
- In `WORLD` mode, Peaceful removes most hostile mobs around players, including ones you may want to keep. Use `LOCAL` or `EASY` to avoid this.
- In `LOCAL` mode, monsters summoned nearby by your own commands are removed too, unless they have a name.
- Dying gives a real advantage, so it may not suit competitive servers.
- Your difficulty is restored even if the game or server stops during that time.
- If you change the difficulty yourself during that time, your choice is kept.
- Hardcore worlds always stay on Hard.

## Installation
Minecraft **1.16.5** with Forge **36.2.42**. The version for Minecraft 1.20.1 (Forge and Fabric) is in the [`1.20.1` branch](https://github.com/KneaXy/dawn-after-death/tree/1.20.1).
- **Single player:** install it in your game.
- **Server:** install it on the server only. Players do not need it.

## Building

The project does not use Gradle. On Windows, with PowerShell 7, a JDK (9 to 25) and Forge 1.16.5-36.2.42 already installed and started once:

```powershell
./build.ps1
```

If your game is not in the default CurseForge folder, add `-Libraries "path\to\libraries"`. The file is created in `build`.

The code uses SRG names such as `func_241755_D_`, because it is compiled directly against the installed game.

## Reporting a bug

Open an issue with your Forge version, your mod list and the `logs/latest.log` file. Remove any private information from the log first.

## License

The source code is public, but this is **not** an open source license. See [LICENSE](LICENSE).

You can read the code, change it for your own use, and share the original mod with credit, including in modpacks. Please ask before publishing a modified version or reusing the code in another project.

Designed and tested by KneaXy, with code written by AI tools (Claude and Codex).
