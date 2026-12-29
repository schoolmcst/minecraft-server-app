<p align="center"><img src="launcher/res/icon.png" width="112" alt="OXYGEN"></p>

# OXYGEN

A Minecraft client with its own main menu, client menu, cosmetics and modded worlds. Nothing extra is switched on until
you want it.

![OXYGEN's main menu: a pixel lake at sunrise, big buttons and your servers](docs/menu.png)

**[Download for Windows](https://github.com/schoolmcst/minecraft-server-app/raw/oxygen/release/OXYGEN-setup.exe)**

1. Open `OXYGEN-setup.exe`. Windows may say it doesn't know the app, because it isn't signed with a paid certificate:
   choose **More info**, then **Run anyway**.
2. Open **OXYGEN** from the desktop and press **Play**. Under it, **Change version** has all other Minecraft versions.
3. Minecraft opens. OXYGEN uses the normal Minecraft Launcher for that, but out of sight: it opens it, presses **Play** in it
   and closes it again once the game is there. If that launcher needs something from you, it shows up. The first time it may
   point out that this is a modified version, which is normal for anything with mods: tick the box, press **Play** there, and
   it stays out of sight from then on.

You need Minecraft: Java Edition, and you must have opened the normal Minecraft Launcher and signed in once. OXYGEN never
asks for your Microsoft password.

On a Mac or Linux, install Java 21 or newer and open
[oxygen-launcher.jar](https://github.com/schoolmcst/minecraft-server-app/raw/oxygen/release/oxygen-launcher.jar).
That way isn't tested as much as Windows, and there you press Play in the Minecraft Launcher yourself.

## In the game (Minecraft 26.4.1)

- **Main menu**: big glass buttons over a pixel lake at sunrise with northern lights, your own player wearing what you
  picked, and your servers with who's online. **Continue** takes you straight back into the last world or server. Day, sunset,
  night or your own clock are under Client, Look.
- **Client menu** (Right Shift): 22 features, **all off** until you turn them on.
  - On screen: FPS, ping, coordinates, keystrokes, clicks per second, armor, effect timers, food, combo, item count,
    clock, day counter, play timer, server name, memory. Drag them anywhere, scroll to change the size.
  - Playing: zoom (C), always sprint, toggle sneak, waypoints (B) with a marker where you died.
  - View: full brightness, low fire, hide rain and snow.
- **Crosshair**: seven shapes with your own size, gap, thickness and color.
- **Cosmetics**: capes, trails, wings and a halo. They are drawn on your own screen, so other players don't see them.
- **Modded worlds**: name a world, pick mods from [Modrinth](https://modrinth.com) and play. Mods can only load while the
  game starts, so it restarts once. Every modded world has its own folder and mods, and your normal worlds stay as they are.
- **Servers**: your servers with who's online, and the ones from the
  [Minecraft Server app](https://github.com/schoolmcst/minecraft-server-app) if you run it on the same computer.
- **Shaders**: get shader packs without leaving the game.

## Other Minecraft versions

**Change version** under Play shows every version, from the newest snapshot to the oldest ones. **OXYGEN** on a version means
OXYGEN's own menus are there. A small lightning bolt means it starts with the FPS boost, and with shaders where Iris supports
it. The rest start as plain Minecraft.

## Good to know

- No cheats. Minimaps and freelook are left out on purpose, because servers like Hypixel don't allow them. Servers have
  their own rules, so check them before you use a feature on one.
- It updates itself when you open it.
- Worlds, settings and servers are your normal ones, from the normal `.minecraft` folder. OXYGEN's mods are kept apart in
  `.minecraft/oxygen`.
- To remove it: uninstall OXYGEN in Windows settings, then delete `.minecraft/oxygen` if you like. Modded worlds are in
  `.minecraft/oxygen-worlds`, so keep that folder if you still want them.

## Made with

[Fabric](https://fabricmc.net), [Sodium](https://modrinth.com/mod/sodium) for speed and [Iris](https://modrinth.com/mod/iris)
for shaders. They are downloaded from their own pages, not copied here. The pixel letters, icons and landscape are drawn for
OXYGEN; small text is Poppins (SIL Open Font License).

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
