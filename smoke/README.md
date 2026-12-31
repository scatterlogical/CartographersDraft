# Disposable client smoke test

Run this separate Gradle project from an empty development game directory only.
It automatically creates a fresh flat test world, crafts the quill with the recipe
manager, equips the local test player, posts a use event, and opens JourneyMap.
The harness never connects to a server. No test classes ship in the mod JAR.

Place the built JAR and JourneyMap in run/mods. Optionally include MapScribble 0.6.0.
Set onboardAccessibility to false and guiScale to 4 in run/options.txt.
Use gradle runClient with JDK 21 and Gradle 8.14.3. Dismiss first-run JourneyMap
release notes if present. Check the SMOKE entries and run/screenshots.

After the automatic screenshots, write commands to run/actions and create an empty
run/go file to dispatch them. Wait for a new frame between UI state changes.
Supported commands are click X Y, click X Y ENDX ENDY, map, close, shot NAME and quit.
Coordinates are scaled GUI units. Clicks simulate NeoForge press and release events.

For GUI checks use scale N (2, 3 or 4), pointer X Y (physical pixels) and key K
(GLFW key number). Four-coordinate clicks also dispatch a drag event.
