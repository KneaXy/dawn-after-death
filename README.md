<img src="logo.png" alt="Dawn After Death logo" width="128">

# Dawn After Death

**Dying at night in a hard modpack should not mean dying again right away.**

When a player dies, the server:
- goes back to dawn of the same day
- clears rain and thunder
- switches to Peaceful for about 3 seconds, then restores your difficulty

## Good to know
- It affects **the whole server**, not only the player who died. It is made for small groups playing together.
- Peaceful removes most hostile mobs around players, including ones you may want to keep.
- Dying gives a real advantage, so it may not suit competitive servers.
- Your difficulty is restored even if the server stops during those 3 seconds.
- If you change the difficulty yourself during that time, your choice is kept.

## Installation
Minecraft **1.16.5** with Forge **36.2.42**, on a **dedicated server**. Players do not need it. It does nothing in single player. No settings.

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
