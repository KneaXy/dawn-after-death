<img src="logo.png" alt="Dawn After Death logo" width="128">

# Dawn After Death

**Dying at night in a hard modpack should not mean dying again right away.**

When a player dies, the world:
- goes back to dawn of the same day
- clears rain and thunder
- switches to Peaceful for 3 seconds, then restores your difficulty

Works in **single player** and on **servers**. Every part can be changed or turned off, and you can add **your own commands**.

## Settings
Edit `config/dawn-after-death.toml`. Changes are used a few seconds after you save the file, no restart needed. A missing or wrong setting uses its default value.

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
Minecraft **1.20.1**, with **Forge 47** or **Fabric** (Fabric API is not needed). Each one has its own file.
- **Single player:** install it in your game.
- **Server:** install it on the server only. Players do not need it.

## Building

The project does not use Gradle. On Windows, you need PowerShell 7, a JDK (17 to 25), and Minecraft 1.20.1 installed and started once with both Forge 47.4.10 and Fabric:

```powershell
./build.ps1
```

If your game is not in the default CurseForge folder, add `-Install "path\to\Install"`. The two files are created in `build`.

- `common`: the whole mod, written with Mojang's official names.
- `forge` and `fabric`: only what each loader needs to find the mod.
- `tools`: converts the names for each loader.

The 1.16.5 version is in the `main` branch.

## Reporting a bug

Open an issue with your Forge or Fabric version, your mod list and the `logs/latest.log` file. Remove any private information from the log first.

## License

The source code is public, but this is **not** an open source license. See [LICENSE](LICENSE).

You can read the code, change it for your own use, and share the original mod with credit, including in modpacks. Please ask before publishing a modified version or reusing the code in another project.

Designed and tested by KneaXy, with code written by AI tools (Claude and Codex).
