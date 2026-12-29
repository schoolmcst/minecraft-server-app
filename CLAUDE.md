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
  `Official` adds the entry to the Minecraft Launcher's list and opens it. `Hands` then keeps that launcher out of sight and
  presses Play in it (see "Starting without the Minecraft Launcher in the way"). `SignIn` and `Game` are the direct start,
  finished but not switched on.
- Modded worlds: `.minecraft/oxygen-worlds/<id>` (pack.json, mods, saves). `Relaunch` starts the game again with the same
  arguments plus `-Doxygen.home`, `-Doxygen.pack`, `-Dfabric.addMods`; the sign-in token is passed on the command line
  only, never written to the file `.start.txt`.
- `tools/art.py` draws every picture and writes the font files (run it after changing the look), `tools/chain.py` plays the
  whole chain, `tools/release.py` puts a release together.

## The look (0.4, 29 Dec 2026)
The owner sent three pictures of other clients' menus and wanted "the themes of these combined": a pixel sunrise with the
character in the middle, a gold Play button and a servers panel; northern lights over a lake, dark see-through buttons and an
orange-to-pink highlight; square tiles with white pixel tools on them. OXYGEN's version of that is drawn from scratch: no
layouts, logos or art taken over. The first try had pixels everywhere, and they said: "Make it less pixelated in the settings tab
area, and any other side tab and also change up the game version search bar and horizontal bar. It looks bad." So now:
- **Pixels only for the landscape and what stands in it**: lake, bank, the name, the gold Play button (`Ui.gold`, `Pen.gold`), the
  four tools on the main menu's tiles, and what is on the game's own screen (HUD letters). **Everything there is to read or to set
  is smooth**: dark glass with round corners, a thin light line, thin round icons, Poppins (regular for texts, medium for names
  and buttons, bold for headings). The sunrise gradient (gold, coral, rose) marks what is chosen or under the mouse; one gold
  button per page is the main action. Few words, large, and shown to them before it is published.
- **`tools/art.py`** makes every picture and font in 7 seconds and copies the launcher's share. It uses `scene/pixel.py` (the
  landscape in four lights: `back`, `clouds`, `land`, `near`, blurred `soft_*`, plus `aurora` and `bubbles`), `icons.py` (44 icons as SVG
  lines, one sheet per size in real pixels; `check()` compares the order with `ui/Sign.java` and `Look.Icon`), `signs.py` (the pixel
  tools), `letters.py` (our two pixel fonts, a square is a tenth of the size) and `buttons()` (a built-in resource pack for the
  game's own menus). It needs `rsvg-convert`.
- **`ui/Ui`** draws shapes in real pixels: `corners.png` has a smooth corner for every size, so edges are never blurred.
  `Ui.pane` is glass; with `sky` on (main menu) `Sky.frost` puts the blurred landscape behind it. All other pages use the
  game's own blur (`OxScreen.extractBackground`), also over the lake.
- **`ui/Sky`** draws the landscape in layers that move: stars, northern lights in columns, clouds, their reflections, glitter,
  bubbles. `Sky.title` adds the bank and is for the main menu, `Sky.draw` is darker and for everything else. The time of day is
  the setting `look.sky` (Daybreak unless changed). How strong the northern lights are is written in `pixel.py`, `Sky.java` and `Look.java`.
- **Main menu** (`TitleMenu`): has its own units, the window is always at least 480 by 270 of them, so it is large at every GUI
  scale. `Ui.scale` turns the mouse into these units. The player is drawn by `cosmetics/Person`, which needs no world.
- **Lettering**: the game copies letters pixel by pixel, so they must be made for exactly the size they are shown at. Normal
  menus have one font per GUI scale (`Skin.body` and so on), the main menu a ladder of sizes in real pixels (`Ui.large`).
- **Launcher** (`Look.java`, `Window.java`): the same with Java2D. `Look.Pen` draws in real pixels at every Windows scale (100, 125,
  150 % ...), `Look.Air` is the landscape and the glass on it (`Hero.arrange` says where). Everything stands in the middle, one
  below the other: the name, the player, Play, "Change version", what is going on, and the bar with the settings. The version list
  used to be a column on the left; after two looks for it the owner said "Please change this bar. I don't like it. It doesn't look
  good. Make it something different.", so **no list at the side**: `Versions.java` is a page over the whole window with tiles, a
  search and four kinds. The player's own character stands there (`You.java`) once OXYGEN's menu has been open in the game,
  which leaves a copy of the skin in `.minecraft/oxygen/you.png`; until then our explorer does. The tests press Play, "Change
  version" and a tile by their places (`tools/hidden.py`, `tools/direct.py`), so change those when they move.

## Ship an update
1. Change the code. For a new client: `version` in `client/gradle.properties`. For a new launcher: `VERSION` in
   `launcher/src/Kit.java`. Write what's new in plain words in `NOTES.md` (lines starting with `- `; the launcher shows them,
   but only if they fit: about 300 letters together).
2. Push to `oxygen`. GitHub Actions builds it, runs it on Linux and Windows, makes the installer, and only if all of that
   passes and a version number is new it commits `release/`. The launcher reads
   `https://raw.githubusercontent.com/schoolmcst/minecraft-server-app/oxygen/release/version.json` each time it opens.
3. Without a new version number the tests run and nothing is published.
- The installer only carries a starter: it runs the newest launcher it has downloaded, so people never need to reinstall.
- `tools/chain.py` finds buttons by name through the log that `-Doxygen.clicks=true` writes (`Tell.java`) and uses the real
  mouse on them. The "Joining a server" part runs two games: a host (`-Doxygen.test=host`) and OXYGEN joining it.
- Not covered by any test: a real Microsoft account, and Play in the real Minecraft Launcher. `chain.py` starts the game from the
  version file the way that launcher does, `hidden.py` presses Play in a stand-in.
- `chain.py` starts the game with the Java that the Minecraft Launcher ships (`runtime.py`) and with every setting from
  Mojang's version file, also the ones that launcher adds by itself (`default-user-jvm`: ZGC and others). It leaves those
  out when an entry has `javaArgs`, so `Official.usual` repeats them next to a memory size chosen in OXYGEN.
- `[look]` in the commit message: only builds, takes a picture of every screen on Linux (3 minutes) and pushes them to
  `oxygen-pictures`. Nothing is published. For working on the looks.
- `[names]` with `[look]`: also writes down the classes listed in `tools/names.txt` (folder `names` in that branch), to look up
  names in the game.
- Test pictures: put `[pictures]` in the commit message and the run pushes its pictures and logs to a branch
  `oxygen-pictures`. Deleting branches was refused from Claude's session (403), so that branch and `oxygen-try` (a
  finished one-time test, see "Java on Windows") stay until the owner deletes them on GitHub. Neither is used by anything.
- This sandbox can't reach Mojang, Fabric or Gradle, so real builds only happen on GitHub Actions. Job logs:
  `gh api repos/schoolmcst/minecraft-server-app/actions/jobs/<id>/logs`.

## A new Minecraft version
Change `minecraft_version`, `loader_version`, `fabric_api_version` in `client/gradle.properties` and `GAME` in
`tools/chain.py`, fix what no longer compiles, push. `release.py` keeps the clients of older versions in `release/`, so
each Minecraft version keeps its last OXYGEN.

## Starting without the Minecraft Launcher in the way (29 Dec 2026)
The owner asked that "the regular Minecraft launcher doesn't open" when they press Play. Two ways, the first one is live:

1. **`Hands`** (Windows, 0.3.0). Opens the Minecraft Launcher as before, makes its window see-through within a few
   milliseconds (`Sys.sight`, also out of the task bar), reads its page the way screen readers do (`Sys.read`, MSAA through
   `oleacc`), and presses Play when the chosen entry is called "OXYGEN <mc> <version id>". Play is found by its place next to
   that entry, not by its name, because that is translated. When the game's window is there, OXYGEN hides, and 10 seconds
   later it closes the Minecraft Launcher and itself.
   - Everything unexpected (sign-in, a question, another entry) makes the window visible again with a plain sentence in
     OXYGEN, and OXYGEN goes on by itself afterwards. Never answer that launcher's questions for the player: the warning
     about modified versions is theirs to read once per version.
   - Chromium only describes a page after `WM_GETOBJECT` with 1 to `Chrome_RenderWidgetHostHWND` *and* a question for the name of
     its frame. `accDoDefaultAction` presses. Works in the launcher's Chromium 127, reads but doesn't press in today's Edge.
     A small (minimized) window has no page. UI Automation from .NET saw nothing at all.
   - `%APPDATA%\OXYGEN\last-start.txt` is the diary of the last start: what it saw and when. First thing to ask for if it fails.
     `hands=no` in `launcher.properties` switches it off.
   - `src22/Sys.java` calls Windows directly (Java 22 or newer, a multi-release jar); `src/Sys.java` is the stand-in. The
     sandbox only has Java 21: `javac --release 21 --enable-preview -cp build/classes -d /tmp/x src22/Sys.java` checks it here.
   - Seen on the owner's PC (Microsoft Store version, 3.47.2, signed in): buttons "OXYGEN 26.4.1 oxygen-26.4.1" and "PLAY".
     `tools/hidden.py` tests it against a page built like that, and against the real launcher without an account.
2. **`SignIn` + `Game`**: OXYGEN's own Microsoft sign-in (device code, in the browser) and a start with files straight from
   Mojang. Needs an app ID from Azure that Mojang has approved (form: https://aka.ms/mce-reviewappid, help article 16254801392141
   on help.minecraft.net). Until then Mojang answers 403 and OXYGEN falls back to way 1. To switch it on for everybody: put
   the ID into `launcher/signin.txt` and push; `release.py` puts it into `version.json`. Ownership is always checked with
   Minecraft's servers; no offline mode, never another launcher's ID. `tools/direct.py` plays it with the stand-in servers of
   `tools/signin.py`. State: no ID yet; registering one needs a (free) Azure account.

## Java on Windows (28 Dec 2026)
On GitHub's Windows machines the game sometimes closed while loading, with code 0xC0000005 (3221225477), 0xC0000409 or
0xC0000374 and no crash file. Cause: JDK-8394484, a bug in Java 25. When C code uses a lot of stack and calls
back into compiled Java (the shader compiler asking for an included file, on a Worker-Main thread), Java wipes out the page
that lets the stack grow, and the thread breaks a moment later. The more there is to load, the likelier: 42 of 616 starts with
OXYGEN 0.2, 2 of 252 with 0.1.1, 3 of 289 without OXYGEN. On the Java that players have: none in 688 starts.
- GitHub's Java (Temurin 25.0.5.1) has the bug: 40 of 40 threads lost the page. The Java the Minecraft Launcher ships
  (Microsoft's 25.0.5.1, `java-runtime-epsilon`) has the fix: 0 of 40, with every setting. So players are fine, and the tests
  now run on that Java. `-XX:+UnlockDiagnosticVMOptions -XX:+AlwaysPreTouchStacks` avoids it on a Java that has the bug.
- How it was found, in the branch `oxygen-try`: `tools/pairs.py` (versions take turns on the same machine, so machines can't
  fool the count), `tools/Guard.java` with `deep.c` (shows the bug directly) and `tools/dump.py` (reads a crash dump).
  Windows writes no dumps on those machines until the program that starts the game calls `SetErrorMode(0)`: the one that runs
  the steps switches crash reports off for everything it starts. `cdb.exe` is installed there.
