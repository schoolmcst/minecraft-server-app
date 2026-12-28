# OXYGEN (notes for Claude)

The owner's own Minecraft client (GitHub `schoolmcst`). They ask for changes in chat; make them, test them, ship them.
OXYGEN lives only on this branch (`oxygen`). The branch `main` is the Minecraft Server app: never change it from here.

## What the owner asked for
- Their own client for Minecraft in general, in place of Lunar: a new main menu, a client menu with cosmetics, a custom
  crosshair, their servers, and modded worlds made inside the game. FPS boost and shaders.
- **No features on by default.** Popular features are welcome, but every one starts switched off.
- Newest Minecraft first, every version startable.
- Everything drawn here is original. No logos, art or characters of Lunar, Minecraft or anyone else. No cheats. Keep the
  line "Not an official Minecraft product". Minimap and freelook are left out because Hypixel doesn't allow them.

## Parts
- `client/`: Fabric mod (Java 25, unobfuscated 26.x names, package `io.github.schoolmcst.oxygen`).
  `menu/` title, client menu, pause buttons, waypoints. `features/` the switchable ones, HUD editor, crosshair.
  `cosmetics/`, `servers/`, `worlds/` (modded worlds, Modrinth, restart, shader packs), `ui/` (Ui = small immediate-mode
  kit, Skin = colors and fonts, Sky = the landscape behind the menus). Settings: `.minecraft/config/oxygen.json`, shared with modded worlds.
- `launcher/`: plain Java 21 Swing, no libraries. `Prepare` fills `.minecraft/oxygen/<mc>/mods` and writes
  `versions/oxygen-<mc>` (Fabric's profile plus `-Dfabric.modsFolder`, so the player's own mods folder stays out of it).
  `Official` adds the entry to the Minecraft Launcher's list and opens it. The Microsoft sign-in never touches OXYGEN.
- Modded worlds: `.minecraft/oxygen-worlds/<id>` (pack.json, mods, saves). `Relaunch` starts the game again with the same
  arguments plus `-Doxygen.home`, `-Doxygen.pack`, `-Dfabric.addMods`; the sign-in token is passed on the command line
  only, never written to the file `.start.txt`.
- `tools/art.py` draws every picture and writes the font files (run it after changing the look), `tools/scene/` renders the
  landscape, `tools/chain.py` plays the whole chain, `tools/release.py` puts a release together.

## The look (0.2.0)
The owner asked for "glassy and cleaner", and turned down a main menu with one row of small tiles on a plain blue sky
("looks small and not good"). So: big, few words, a real scene behind the glass, and shown to them before it is published.
- **Landscape**: `tools/scene/scene.cpp` is our own path tracer; it makes up floating islands from code. `make.sh` renders four
  times of day (`dawn day dusk night`), each as `far` (2560x1080) and `near` (the ledge the player stands on, with its outline
  in `near_edge.png`), plus soft copies. It takes about half an hour on two cores; `develop.py` alone (brightness, colors)
  takes seconds as long as the `.bin` files are in `/tmp/oxygen-scene`. Then run `tools/art.py`: the launcher gets its copies.
- `Sky.title` shows it sharp on the main menu, `Sky.draw` soft and darker everywhere else. `Sky.frost` is what panes of glass
  show: the soft pictures at the same place. JPEGs are read through STB in `Sky.Picture`, because the game only reads PNG.
- **Main menu** (`TitleMenu`): has its own units, the window is always at least 480 by 270 of them, so it is large at every GUI
  scale. `Ui.scale` turns the mouse into these units. The player is drawn by `cosmetics/Person`, which needs no world; the
  ledge, its shadow and the player's size (62% of the height, feet at 80%) belong together.
- **Lettering**: the game copies letters pixel by pixel, so they must be made for exactly the size they are shown at. Normal
  menus have one font per GUI scale (`Skin.body` and so on), the main menu a ladder of sizes in real pixels (`Ui.large`).
- **Glass**: `Ui.pane` = frost, shadow, tint, light. `lit` turns it into white glass with dark lettering (under the mouse).
  In a world the game's own blur is behind panes. The game's own buttons are a built-in resource pack from `buttons()` in art.py.
- The launcher (`Look.java`, `Window.java`) draws the same things with Java2D.

## Ship an update
1. Change the code. For a new client: `version` in `client/gradle.properties`. For a new launcher: `VERSION` in
   `launcher/src/Kit.java`. Write what's new in plain words in `NOTES.md` (lines starting with `- `; the launcher shows them).
2. Push to `oxygen`. GitHub Actions builds it, runs it on Linux and Windows, makes the installer, and only if all of that
   passes and a version number is new it commits `release/`. The launcher reads
   `https://raw.githubusercontent.com/schoolmcst/minecraft-server-app/oxygen/release/version.json` each time it opens.
3. Without a new version number the tests run and nothing is published.
- The installer only carries a starter: it runs the newest launcher it has downloaded, so people never need to reinstall.
- `tools/chain.py` finds buttons by name through the log that `-Doxygen.clicks=true` writes (`Tell.java`) and uses the real
  mouse on them. The "Joining a server" part runs two games: a host (`-Doxygen.test=host`) and OXYGEN joining it.
- Not covered by any test: a real Microsoft account and the Minecraft Launcher itself. `chain.py` starts the game from the
  version file the way that launcher does.
- If a Windows run fails with 3221225477 while the game starts, that is GitHub's machine: run it again.
- `[look]` in the commit message: only builds, takes a picture of every screen on Linux (3 minutes) and pushes them to
  `oxygen-pictures`. Nothing is published. For working on the looks.
- `[names]` with `[look]`: also writes down the classes listed in `tools/names.txt` (folder `names` in that branch), to look up
  names in the game.
- Test pictures: put `[pictures]` in the commit message and the run pushes its pictures and logs to a branch
  `oxygen-pictures`. Deleting branches was refused from Claude's session (403), so that branch and `oxygen-try` (a
  finished one-time test) stay until the owner deletes them on GitHub. Neither is used by anything.
- This sandbox can't reach Mojang, Fabric or Gradle, so real builds only happen on GitHub Actions. Job logs:
  `gh api repos/schoolmcst/minecraft-server-app/actions/jobs/<id>/logs`.

## A new Minecraft version
Change `minecraft_version`, `loader_version`, `fabric_api_version` in `client/gradle.properties` and `GAME` in
`tools/chain.py`, fix what no longer compiles, push. `release.py` keeps the clients of older versions in `release/`, so
each Minecraft version keeps its last OXYGEN.
