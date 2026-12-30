# Possession (Fabric, Minecraft 1.21.11)

Not yet compiled or tested in game. Back up your world first.

## Build
1. Install JDK 21 (for example from adoptium.net).
2. Open a terminal in this folder.
3. Windows: `gradlew.bat build`   Mac/Linux: `sh gradlew build`
4. The mod is `build/libs/possession-1.0.0.jar` (not the `-sources` file).

## Install
Install Fabric Loader for 1.21.11, then put `possession-1.0.0.jar` and Fabric API into the `mods` folder.
In multiplayer only the server (or the person hosting) needs it.

## Play
- `/possess <player>` to take over their body
- `/unpossess` to give it back

Needs operator, or cheats enabled.

You take their position, inventory, armor, offhand, ender chest, health, hunger, XP,
effects and game mode. They watch through your eyes until you leave.
You still look like yourself (your skin and name), and it works on players only.

Possession also ends if either of you disconnects, the server stops, or one of you would die
(the body survives on half a heart). A game crash during possession can scramble inventories.
