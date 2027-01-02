# OXYGEN (notes for Claude)

The owner's own Minecraft client (GitHub `schoolmcst`). They ask for changes in chat; make them, test them, ship them.
OXYGEN lives only on this branch (`oxygen`). The branch `main` is the Minecraft Server app: never change it from here.

## What the owner asked for
- Their own client for Minecraft in general, in place of Lunar: a new main menu, a client menu with cosmetics, a custom
  crosshair, their servers, and modded worlds made inside the game. FPS boost and shaders.
- **No features on by default.** Popular features are welcome, but every one starts switched off.
- Newest Minecraft first, every version startable.
- (29 Dec 2026) "I want you to also add it so you can easily access different modded versions and swap between fabric, vanilla or
  cursed forge and make sure that for all of them you use whatever you can to optimize the game as best you can and do more research
  to see what other features should be added" -> launcher 0.5, see "Ways to play".
- Everything drawn here is original. No logos, art or characters of Lunar, Minecraft or anyone else. No cheats. Keep the
  line "Not an official Minecraft product". Minimap and freelook are left out because Hypixel doesn't allow them.

## Parts
- `client/`: Fabric mod (Java 25, unobfuscated 26.x names, package `io.github.schoolmcst.oxygen`).
  `menu/` title, pause menu, client menu, waypoints. `features/` the switchable ones, HUD editor, crosshair.
  `cosmetics/` (capes, hats, pets, wings, trails, skins), `servers/`, `worlds/` (world list, modded worlds, Modrinth, restart, shader packs), `ui/`
  (Ui = small immediate-mode kit, Skin = colors and fonts, Sky = the landscape behind the menus, Letters = the game's own menus, Glass = its
  inventories, Photo = pictures from files). Settings: `.minecraft/config/oxygen.json`, shared with modded worlds.
- `launcher/`: plain Java 21 Swing, no libraries. `Setup` is what Play starts (a version with a `Loader`, or a `Pack`), `Prepare`
  gets everything for it and writes its version file. `Official` adds the entry to the Minecraft Launcher's list and opens it. `Hands`
  then keeps that launcher out of sight and presses Play in it (see "Starting without the Minecraft Launcher in the way"). `SignIn`
  and `Game` are the direct start, finished but not switched on. The pages over the window are `Versions`, `PackPage`, `ModPage`,
  `WorldPage`, `PhotoPage`, `ServerPage`, `LooksPage` and `YearPage`, all built on `Page` (search, tabs, soft scrolling, tiles).
- Modded worlds: `.minecraft/oxygen-worlds/<id>` (pack.json, mods, saves). `Relaunch` starts the game again with the same
  arguments plus `-Doxygen.home`, `-Doxygen.pack`, `-Dfabric.addMods`; the sign-in token is passed on the command line
  only, never written to the file `.start.txt`.
- `tools/art.py` draws every picture and writes the font files (run it after changing the look), `tools/chain.py` plays the
  whole chain, `tools/release.py` puts a release together.

## Ways to play (launcher 0.5, 29 Dec 2026)
- **`Loader`**: OXYGEN (Fabric with our client), Vanilla, Fabric, Forge, NeoForge; Quilt only for packs that need it. The buttons
  under Play switch between them, each remembers its own version (`version.<loader>` in `launcher.properties`; none = the newest).
- **Folders**: OXYGEN and Fabric share `.minecraft/oxygen/<mc>/mods` (`-Dfabric.modsFolder`) and play in the normal `.minecraft`.
  Forge and NeoForge play in `.minecraft/oxygen/<mc>-forge` or `-neoforge`, packs in `.minecraft/oxygen-packs/<id>`, because their mods
  change worlds. `Prepare.borrow` copies keys, volume and servers there once. `ours.txt` lists what OXYGEN put into a mods folder
  (file, tab, Modrinth project); everything else in there is the player's and is never touched.
- **`Loaders`**: Forge and NeoForge come with installers that work without a window, on any Java. They run in
  `%APPDATA%/OXYGEN/loaders/<name>/work` and what they made moves to `.minecraft/libraries`. The installers of 1.7.10 to 1.10.2 can't do that, so
  `early()` does their work: it only puts files into place. A Forge entry needs `versions/<id>/<id>.jar` to be the real game.
  Forge's own files say: "Please do not automate the download and installation of Forge. Our efforts are supported by ads from the
  download page. If you MUST automate this, please consider supporting the project through https://www.patreon.com/LexManos/". Every
  launcher does it anyway, so there is a "Support Forge" button on the version page and a line in the README. Keep both.
- **`Speed`** is the FPS boost: lists of jobs, for each job the first mod that is out for this version and loader, plus what they need.
  Only mods that change the speed and not the game. `quiet` ones draw nothing and may be added to modpacks. Known traps: Embeddium
  contains Rubidium and UniMixins contains GTNHMixins (`Modrinth.INSIDE`, the game doesn't start with both), Iris wants one certain
  Sodium, light mods only below 1.20, ModernFix on old Forge complains about LazyDFU unless its setting is there, FerriteCore 3 needs the folder
  `config` to exist. Forge from 1.21 on has hardly any speed mods. Java settings: Mojang's own since 26.1, before that G1 as the Minecraft
  Launcher does it plus three, or ZGC on Java 21 with 12 GB and 8 threads or more.
- **`Pack`**: modpacks from Modrinth (`.mrpack`, checksums, settings that the player changed survive updates), and those of the CurseForge
  app and Prism Launcher, which stay where and as they are. **CurseForge can't be browsed**: its API and downloads need a key that its
  terms forbid to share, so never put one into this public repo. A field for the player's own key would be allowed.
- **`Crash`**: when the game closed with a report, or never got going, it says why in plain words and offers one click against it. A speed mod
  that did it is switched off without asking and gets another try when a newer version is out. `Window.before` also looks when OXYGEN opens again.
- `Worlds` (backups are Minecraft's own zip files in `backups`), `Pictures` (icons; WebP through TwelveMonkeys from Maven Central, checked by SHA-1), `Drop`
  (files dropped onto the window).
- **Tests**: `tools/kinds.py` sets a kind up with the launcher and starts the game from the files it wrote, the way the Minecraft Launcher does:
  `forge:1.20.1`, `pack:<name>`, `broken:fabric:1.20.1` (a mod is missing, the crash helper has to know), `look` (pictures of every page with real
  data). The job "Kinds" in the workflow plays a few of them every time; `[kinds]` in the commit message plays only the list `many` there
  and publishes nothing. Played so far on Linux and Windows: Forge 1.7.10 to 26.4.1 (18 versions), NeoForge 1.20.4 to 26.4.1 (8), Fabric 1.14.4
  to 26.4.1 (12), Vanilla 1.7.10, 1.8.9, 1.21.11 and 26.4.1, and seven modpacks.
- `[ask]` runs `tools/ask.py` on a machine with the whole internet and puts its answers into the branch `oxygen-look`.

## Launcher 0.6 (30 Dec 2026)
The owner wrote: "I want you to add more to the thing make it even better". They were told what comes, in two updates: this one, and one for
the game (own pause menu and world list, skins, hats and pets, more features to switch on, all off).
- **`Jump`** is where a start goes: `Setup.to(Jump)`. `Prepare` writes it into the version file (`--quickPlayMultiplayer`, `--quickPlaySingleplayer`,
  before 1.20 `--server` and `--port`, and no worlds there), Vanilla gets a version file of its own for it (`oxygen-<mc>-vanilla`), and
  `Prepare.forget` takes it out again once the game is there. The cards next to Play are `Look.Go`, made in `Window.cards`.
- **`Servers`** reads and writes the game's own list (`servers.dat`, `Nbt`), **`Ping`** asks servers who is on, with the SRV records that
  most addresses for home servers need (`Sys.service` on Windows, a question to the name server elsewhere). `Servers.fit` finds the version for what the
  server says, with **`res/versions.txt`** (version, protocol, texture format). A newer version than in there still works: then what is
  chosen is started. To write the file again: push with `[ask]` and take `answers/protocols.txt` from the branch `oxygen-look`.
- **`Looks`** and `LooksPage`: shaders and texture packs from Modrinth. Shaders are switched on in `iris.properties` or `oculus.properties`, texture packs in
  `options.txt`. A pack that the game thinks is for another version has to stand in `incompatibleResourcePacks` too, and one that isn't must not: `fits`
  compares the number in its `pack.mcmeta`. Otherwise the game leaves it out without a word.
- **`Year`** reads the game's logs, statistics and screenshots of the year (only on this computer, nothing is sent), `Poster` draws the picture,
  `YearPage` shows it. The character offers it from 20 December to 31 January; a click on the character always opens it.
- **New Year**: on 31 December and 1 January it is night over the lake, with fireworks (`Look.party`, in the game `Sky.party`; `-Doxygen.party=true` to see it).
- Without the window: `--on <server>`, `--into <world>`, `--ask <server>`, `--shader <name>`, `--texture <name>`, `--year <year>` after `--prepare`.
- Tests: `join:<loader>:<version>` and `looks:<loader>:<version>` in `kinds.py`, and the last part of `chain.py`. Played on Linux and Windows: joining with Vanilla
  1.8.9 and 26.4.1, Forge 1.12.2, 1.20.1 and 26.4.1, NeoForge 1.21.1, Fabric 1.21.11; shader and texture pack with Fabric 26.4.1, Forge 1.20.1 and NeoForge 1.21.1.
- Ideas that nobody has asked for yet: an own CurseForge key.

## Game 0.5 (31 Dec 2026)
The second half of "add more to the thing make it even better".
- **`PauseMenu`** (over the game's `PauseScreen`, `PauseScreenMixin`): the game's buttons stay on the screen, only hidden, and are pressed
  from OXYGEN's tiles. `Role` knows them by the keys of their texts; what it doesn't know (other mods, server links) becomes a small button by
  itself. On servers it lists who is on. `Figure` is the character that this and the main menu share.
- **`WorldsScreen`** in place of the game's list (`GuiMixin`), with "Full list" for the game's own. Opening, editing and deleting go through
  the game's own code. Switches for both are on the Look page, with the smooth letters.
- **`Letters`**: while a menu of the game is being drawn (`ScreenMixin`), its lettering tool is swapped for one that has OXYGEN's fonts
  (`GuiGraphicsMixin`, `TextCollectorMixin`), without the pixel shadow and with real bold letters (`strong`), and it measures with them too (`FontMixin`,
  `EditBoxMixin`). Not for inventories, chat, signs, books, advancements and the death screen (`Letters.menu`).
- **`Skins`**: files in `.minecraft/oxygen/skins`, three of our own (`tools/skins.py`), others by the name of a player. "Wear it" sends the file to
  `api.minecraftservices.com/minecraft/profile/skins` with the sign-in that the game itself was started with. That sign-in never goes
  anywhere else and is never written down. The tests set `oxygen.skins` to a stand-in, which only counts for localhost.
- **`Wear`** and `tools/wear.py`: hats and pets are lists of boxes (`wear.json`), with a picture of each for the wardrobe (`wear.png`); `marks.png` has
  the pictures of wings and trails.
- New features: compass, speed, reach, stopwatch, biome, chat times, block outline, time of day, scoreboard off, own name, no hurt shake. All off.
- 0.5.1: **`Sets`** (features that go together, with one click) and **`Quality`** (the game's video settings in three steps, on the Look page). Both
  keep what was there before as "Yours", and only touch the features and settings that they list. **`Room`** notes where the game draws effects, boss
  bars, the scores and the list of players in this frame (`RoomMixin`, `RoomBossMixin`, `RoomPlayersMixin`), and `HudLayer.makeRoom` moves our things out
  of the way: left of the scores, down under the rest, never onto the crosshair. The test's `crowded-*` pictures show it.
- 0.5.2 / launcher 0.6.1: **`NewYear`** (menus count down on 31 December, large numbers for the last ten seconds, client-side fireworks for 80 seconds
  from midnight; switch on the Look page from 26 December to 1 January) and **`Eve`** (the launcher's character counts down). `NewYear.pretend` and
  `-Doxygen.now=2026-12-31T23:59:50` set the clock for tests.
- The game puts shapes that are one pixel high into the wrong layer, so round things never have a straight part of one pixel (`Ui.open`).

## Game 0.6 (31 Dec 2026)
"Do more".
- **`Look`**: what somebody wears, as a short text (`c=aurora;h=crown`) with a checksum in one of two 8 by 16 corners of the skin that are on no part of the body.
  `Skins.share` writes it into the skin that is worn now and sends that to Minecraft's skin server, only after a click on "Show friends"; `SkinDownloadMixin` reads it
  out of every skin that the game gets. So it works on every server, and the owner's server app has nothing to do with it. `AvatarRendererMixin` hangs the look
  onto the character that is drawn (`Look.KEY`), and `CosmeticLayer` draws from that, for you and for others. Only names from our own lists count.
- **`Dance`**: 16 moves, each a function of time for the whole body, the hips and the limbs. `HumanoidModelMixin` poses the body, its armor and its cape,
  `AvatarRendererMixin` moves the whole of it. `DanceWheel` opens while X is held. All made up here, none taken from another game. Who else sees them: see Game 1.1.
- Six more features: `Light` (marks through the game's own gizmos), `Details` (tooltips), `TntMixin`, `PingMixin`, `ItemEntityMixin`, the glow in `HudLayer`.
- Launcher 0.7: **`Share`** ("Share" on the page of the mods). It writes a normal `.mrpack` with one more file, `oxygen.json`, to the desktop. Mods from Modrinth are only
  named in it, others are inside. Dropped onto another OXYGEN, the mods go to the ones of the same kind and version (an older version of the same mod is replaced); in
  other launchers it is a modpack.
- **`Again`**: "Try again" and "Keep trying" (every ten seconds) on the game's own page for a lost connection, and plain words for the two most common reasons.
- The stopwatch moved from K to J, because Iris switches shaders with K (and reloads them with R, and lists them with I).

## Game 0.7 (31 Dec 2026)
Still "Do more".
- **Inventories in dark glass** (`ui/Glass`, switch `look.glass`, **off by default** like every feature): the game draws its inventories as always and gets other pictures,
  so nothing moves. `tools/glass.py` draws them from the places of the slots: one picture for the back of each kind (`textures/glass/<name>.png`, laid out like the
  game's), and one sheet with everything on top (`parts.png` and `glass.json`: name of the game's sprite, place on the sheet, border, 1 if it is white and gets the accent
  color). `GuiGraphicsMixin` swaps in `blit` and `blitSprite`, `ink` turns the game's dark lettering light, `readable` helps with headings that a server wrote in
  black. Only where the game's own picture would be shown (`sourcePackId` is `vanilla`): a resource pack wins. The hotbar, experience bar and effects (`hud/`) and
  the messages at the corner (`toast/`, between `ToastManagerMixin`'s two marks) go the same way, and so does the page of the advancements. A new kind of inventory needs a line in `Glass.KINDS` and one in `BACKS`.
- The test opens every kind once as the game draws it (`theirs-*`) and once in glass (`glass-*`). A left click is `InputConstants.MOUSE_BUTTON_LEFT` there, not 0.
- **More to wear**: `tools/cloth.py` has the newer capes and wings (SVG), `tools/wear.py` the boxes for hats and pets. How boxes can move: `Wear.move` (left, right, tail,
  drop, flame, spin, sway). `Cosmetics.EXTRAS` and `TRAILS` are in the order of `wear.marks()`. Names must never change, they are in people's skins.
- `Cosmetics.surprise`: an outfit by chance, `back` undoes it (only while the game runs).
- 0.7.0 went out with a button that the mouse could not reach: `ClientMenu.mouseClicked` started to turn the character first. The tests only used `press(id)`, which
  skips the mouse. Now `click(id)` in `ScreensTest` is a real click, and `reach` checks on every OXYGEN page that a click in the middle of each button gets there.
- Launcher 0.7.1: **`Wear`** puts hat, pet, wings, halo and atoms onto your character on the bank (`You`), from the same `wear.json` and wing pictures (`tools/art.py` copies
  them to `launcher/res`). It reads `wear.*` in `.minecraft/config/oxygen.json` every two seconds. Boxes show their front and right side, sorted from far to near; what is
  behind the middle of the head is drawn before it. New ways for boxes to move go into `cosmetics/Wear` and here.

## Game 0.8 (1 Jan 2027)
"Add more", right after 0.7.
- **Photo mode** (`photo/`, key F8, also in the pause menu and the client menu): `Studio` holds what it changes (pose, turn, lens, light) and the mixins ask it; `StudioScreen`
  is the live page; `PrintScreen` the one after the shot; **`Darkroom`** makes looks, frames and shapes with plain Java 2D and knows nothing of the game, so the launcher compiles
  the same file (`launcher/build.sh`) for its **`EditPage`** (the brush on a screenshot). Try it without the game: a small `main` with `Darkroom.make`.
  The camera stays the game's own view from the front; it only goes a little lower (`Studio.lift`, at most 1.2 blocks). No free camera: servers count that as cheating.
  The picture is taken in `tick` from the last frame that was drawn without any button. F1's switch hides the HUD and is put back.
- **Auras** (`cosmetics/Aura`, `tools/aura.py`): two squares per picture that turn against each other, drawn in `LivingEntityRendererMixin` before the body moves. In a world they
  are cut into pieces that lie on whatever block is there; in menus one flat piece. The order of `Aura.ALL` is the one of the wardrobe's sheet; names must never change. The
  sheet `marks.png` is 3968 wide now: with one more thing on it, it needs a second row (old graphics cards stop at 4096).
- `Look` has a sixth part, `a=` for the aura. Older versions skip what they don't know.
- **Dances and poses** are one list (`Dance.ALL`, poses have `still()`). A tiny renderer with stand-ins for the game's classes is the quickest way to see a new one.
- New features: `Seen`, `Breaking`, `Faces` (the game can put a player's face into a text: `PlayerSprite`), `Quick` with `QuickWheel` (`Wheel` is what both wheels have in common; H, because G is
  the game's own "quick actions"), `Hints`, `Hits` (a second `OverlayTexture` in your color; the game's own can't be written to later), `HandsMixin`, `GameRendererMixin` (steady
  view), `Badge`.
- Launcher 0.7.2: every download tries again up to three times when a server breaks off or is busy (`Kit.send`; Forge's did that in a test run), the aura under your character, and `EditPage`. `Page.show` hides itself once first, otherwise a page that follows another one has no size.
- The year page reads Minecraft's logs, which have no dates in them: only a step back of more than two hours is midnight (`Year.Log`); smaller ones are the clock change in autumn or two
  games in one file. The first test run in 2027 failed because of that: `tools/chain.py` had started two games in one folder. Every game gets its own working folder now.

## Game 0.9 (1 Jan 2027)
"Add in a block outline". There had been a plain one since 0.5 (color, thickness, rainbow), but they hadn't found it, so it was made new and put where one sees it.
- `features/Outline`: Fabric's events around the game's own outline (`AFTER_BLOCK_OUTLINE_EXTRACTION` to look, `BEFORE_BLOCK_OUTLINE` to keep the game's away, `COLLECT_SUBMITS` to
  draw). Edges and boxes of the shape are kept as 0..1 inside the box around it; only that box moves, so a slab turns into a chest smoothly. Lines are the game's own line type with a
  color at each end, the fill is the same type as the auras. Lines that meet are drawn a little longer, or thick ones would have a notch in every corner. If drawing fails once, the
  game draws its own again. `GameModeAccessor` says how far you are with mining.
- Who had chosen a color before keeps it (`Outline.paint`); everybody else starts with the colors of the menu.
- `features/OutlineView` and `tools/outline.py`: the small island in the settings. The numbers of its projection are in both files. In a scene that is drawn flat, the three edges at
  the far corner have to be left out by hand.
- A color of your own (`Skin.picked`, `Skin.own`): one more after the eight plain ones, kept as `.hue` and `.tone` next to the key. For the outline, the crosshair and the hit color. Not for
  the accent of the menus, which is made of pictures.
- The client menu has a page of its own for the outline (`ClientMenu.outline`), and the crosshair page a button that leads there.
- **Shaders**: `entityTranslucentEmissive` is drawn like the eyes of spiders by shader packs, which turned the fill (and the auras of 0.8) blindingly white. `Shine` takes the ordinary
  translucent way while a pack is on, checked with MakeUp, Complementary and BSL. `debugQuads` is no way out: two of them draw each half of a square in one flat color. Whatever is new in the
  world has to be tried with a pack: `[look] [only shining] [shaders]` or `[look] [only outlines] [shaders]`; `[only ...]` takes a part of `ScreensTest` and is done in four minutes.
- Launcher 0.7.3: **`Loaders.stock`** gets the files that Forge's and NeoForge's installers would download, eight at once and with patience. The installers give up on a file after five
  seconds, and on 1 January Forge's server took 10 to 18 for each, so nothing with Forge could be set up (the test run said so). They find the files in their places then.

## Game 1.0 and launcher 0.8 (1 Jan 2027)
"Add on more look at the most best things form other shit". Looked at what the big clients have and at the 250 client mods with the most followers on Modrinth (`tools/ask.py loved`), and made
the ones that were missing, all off at first: 3D skins, motion blur, colors, food preview, picked up, inventory helper, playing together, and a page of the best mods in the launcher.
- **Play together** (`servers/Together`, `TogetherScreen`, `Tunnel`): the game opens the world to the house, **e4mc** 6.2.3 (MIT) makes an address out of that which works from everywhere. As a mod
  it kills the start of 26.4.1 (its changes to the login don't fit), so it is used as a library: `Tunnel` gets its jar from Modrinth and its network part from its own page (fingerprints of both
  are in the source), loads them in a class loader of their own, hands over how the game greets a connection and on which threads (`ListenerMixin`), and switches the direct way from computer to
  computer off. The address comes as a line for the chat, `ChatMixin` catches it. A newer e4mc: new address and sums in `Tunnel`, `tools/ask.py tunnel` shows them.
  `KnockMixin` asks before anybody new comes in (`together.ask`, on), who was let in once is kept in `together.friends`. On the other side `Again` tries every four seconds while the answer is
  "has to let you in first". With `mc.allowsMultiplayer()` off (family settings) nothing of it is there. The test goes through the real service: `Stranger` says the first words of
  Minecraft's login from outside, is turned away, and comes in after a yes. When the service doesn't answer, the pages are tested with `Together.pretend`.
- **3D skins** (`cosmetics/Depth`): a mesh from the painted pixels of the skin's second layer, made once per skin. `SkinDownloadMixin` and our own skins bring the picture, `AvatarRendererMixin`
  hides the flat layer, also for the sleeve in front of you.
- **Motion blur and colors** (`features/Lens`): post effects of the game (`post_effect/*.json`, `shaders/post/*.fsh`). The game fills its list of effects anew in every frame, so `GameRendererMixin` adds
  ours at the end of `update`. `tools/looks.py` paints the tiles with the numbers from `Lens.java`.
- **Inventory helper** (`features/Bags`): ordinary clicks only, one after the other. Sorting swaps over a free place of the hotbar. Off on Hypixel, in the creative inventory and in the menus that
  servers build out of chests.
- **Best mods** (`Best`, `ModPage`): project ids and plain words by hand; Modrinth says which of them there are for the version and the loader. `[look] [best] [only best]` starts the game with all of them.
  That is how these dropped out: Subtle Effects (on 1 January it lets heads circle around every player) and Hold My Items (two torches together with First-person Model).
  `tools/bundles.py` draws the pictures of the sets.
- `launcher/test/Shots.java` with `tools/ask.py shots` opens the launcher with the real Modrinth, gets the three sets and takes pictures. It found that since 29 December no mod had brought along
  what it needs (`Mods.get` looked for a mod in a list into which it had just put it).
- `tools/chain.py` ends with two real games on Windows and on Linux: one opens its world for friends, the other joins it over the service's address, waits, tries again by itself and comes in.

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
  landscape in four lights: `back`, `clouds`, `land`, `near`, blurred `soft_*`, plus `aurora` and `bubbles`), `icons.py` (75 icons as SVG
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
  150 % ...; `atX` and `atY` say which pixel a place is, the same one for every component), `Look.Air` is the landscape and the glass
  on it (`Hero.arrange` says where). Everything stands in the middle, one below the other: the name, the player, Play, what to play with,
  "Change version", and the bar with the settings, mods, worlds and screenshots. What there is to say, the player's character says in a bubble. The version list
  used to be a column on the left; after two looks for it the owner said "Please change this bar. I don't like it. It doesn't look
  good. Make it something different.", so **no list at the side**: `Versions.java` is a page over the whole window with tiles, a
  search and the loaders above them. The player's own character stands there (`You.java`) once OXYGEN's menu has been open in the game,
  which leaves a copy of the skin in `.minecraft/oxygen/you.png`; until then our explorer does. The tests find buttons by their names:
  `-Doxygen.tell=<file>` writes down what can be pressed and where (`Tell.java`, `Window.press` in `tools/window.py`).

## Game 1.1 (1 Jan 2027)
The owner said "Yes" to: "Want voice chat on your own server, and friends there seeing your dances? That needs a small change to your Minecraft Server app, so I'll only do it if
you say yes." So `main` was changed too, for exactly this: server app 5.5 (its CLAUDE.md says what). Every further change there needs a new yes.
- **`servers/Relay`**: two channels over the server. `oxygen:dance`, game to server: text with the dance's id, empty when it is over; server to game: UUID, text, int with the
  milliseconds since it began. `oxygen:server`, once: lines like `voice=2.6.25`. The plugin of the server app (`plugin/src/xraywatch/Dances.java` on `main`) speaks the same, and
  `Relay` itself is the server's side in worlds of your own. Said again every 2 seconds, over after 5 seconds of silence. Ids of dances must never change. `ScreensTest.friends` has the
  plugin's bytes written down: if one side changes, change both.
- **`Dance.heard` and `theirs`**: what others do, on this computer's clock. `look.others` switches it off together with what others wear.
- **`servers/Talk`, `TalkScreen`**: a server has voice chat when it listens for channels named `voicechat:*`. Then there is a note over the game for 18 seconds (key Y, `letInKey`), and a row in
  the pause menu. `Modrinth.fitting` takes the newest version of the same line that the server has (2.6 with 2.6: the versions in between don't talk to each other). It goes into the
  launcher's mods folder, so it shows up there like any other mod. `Relaunch.andClose(mc, null, server)` starts again with `--quickPlayMultiplayer`. Not offered on `e4mc.link`: voices
  need a port of their own, which doesn't come through there.
- `ChatMixin.oxygen$thread`: Simple Voice Chat 2.6.28 writes "Microphone unavailable" into the chat from its own thread. On 26.4.1 that closes the whole game when one of the letters is new
  (seen in the Windows test, on a machine without a microphone). Lines from other threads wait for the game's own now. The server app's page doesn't know this: friends with plain Fabric and no
  microphone can still be hit by it until the mod is fixed.
- **OXYGEN only plays on the newest Minecraft, and servers (Paper) are weeks behind.** That is why the server app has ViaVersion now. The launcher asks a server with the number of the version
  that is chosen, and a server with ViaVersion answers with the same, so it stays with OXYGEN.
- 1.1.1: a question at the top (`Ui.ask`: voice chat, somebody who wants to play with you) goes below the bars of bosses and the game's own messages at the corner when they would cover it.
  Those messages are drawn after everything of ours, so `Room.Of.TOASTS` is where they were a frame ago. "Chat messages can't be verified" comes at every join on a server for friends.
- Tests: `[only friends]`, and "Dances and voice chat on a server" in `chain.py`: two real games see each other dance, and one gets voice chat from the real Modrinth, starts again by itself
  and is connected. Never tested: a real Paper server (its terms are the owner's to accept), real accounts, the owner's playit account.

## Ship an update
1. Change the code. For a new client: `version` in `client/gradle.properties`. For a new launcher: `VERSION` in
   `launcher/src/Kit.java`. Write what's new in plain words in `NOTES.md` (lines starting with `- `; the launcher shows them,
   but only if they fit: about 300 letters together).
2. Push to `oxygen`. GitHub Actions builds it, runs it on Linux and Windows, makes the installer, and only if all of that
   passes and a version number is new it commits `release/`. The launcher reads
   `https://raw.githubusercontent.com/schoolmcst/minecraft-server-app/oxygen/release/version.json` each time it opens.
3. Without a new version number the tests run and nothing is published. Each part has its own: a new launcher leaves the client that is out as it
   is, and the other way round, so half-finished work on one of them can wait (`release.py`).
- The installer only carries a starter: it runs the newest launcher it has downloaded, so people never need to reinstall.
- `tools/chain.py` finds buttons by name through the log that `-Doxygen.clicks=true` writes (`Tell.java`) and uses the real
  mouse on them. The "Joining a server" part runs two games: a host (`-Doxygen.test=host`) and OXYGEN joining it.
- Not covered by any test: a real Microsoft account, and Play in the real Minecraft Launcher. `chain.py` starts the game from the
  version file the way that launcher does, `hidden.py` presses Play in a stand-in.
- `chain.py` starts the game with the Java that the Minecraft Launcher ships (`runtime.py`) and with every setting from
  Mojang's version file, also the ones that launcher adds by itself (`default-user-jvm`: ZGC and others). It leaves those
  out when an entry has `javaArgs`, so `Speed.java` repeats them next to a memory size chosen in OXYGEN.
- `[look]` in the commit message: only builds, takes a picture of every screen on Linux (3 minutes) and pushes them to
  `oxygen-look`. Nothing is published. For working on the looks. It can run next to a whole run; any other push stops the run before it.
- `[speed]` with `[look]`: the same with Sodium, Iris, ImmediatelyFast, Entity Culling and Mod Menu in the game (`tools/speedmods.py`), because they
  bring their own menus along and change how things are drawn.
- `[names]` with `[look]`: also writes down the classes listed in `tools/names.txt` (folder `names` in that branch), to look up
  names in the game.
- Test pictures: put `[pictures]` in the commit message and the run pushes its pictures and logs to a branch
  `oxygen-pictures`. Deleting branches was refused from Claude's session (403), so that branch, `oxygen-look` and `oxygen-try` (a
  finished one-time test, see "Java on Windows") stay until the owner deletes them on GitHub. None is used by anything.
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
