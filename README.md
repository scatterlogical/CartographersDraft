# Cartographer's Draft

Client-side JourneyMap editor for Minecraft 1.21.1. Tested with NeoForge 21.1.265,
JourneyMap 1.21.1-6.0.9 and Java 21. The mod pins that JourneyMap version because it
uses the fullscreen renderer's zoom and center accessors.

## Installation

Place the mod JAR in the client mods folder alongside JourneyMap. Singleplayer includes
the crafting recipe. For a dedicated server install Drafting-Quill-1.21.1-0.1.0-alpha.1.zip
in the world's datapacks folder and reload datapacks or restart the server.
Keep the ZIP intact. The server only needs this recipe pack. Plans stay local.
No server transfer or shared editing happens automatically.

## Map

Open JourneyMap (normally J). Click Draft near the left edge. Use the scroll wheel to
zoom and Pan to drag the map. Click Pan again or choose a tool to resume drawing.
Zoom in to at least one physical pixel per block. Grid appears at six pixels per block
with stronger chunk borders. Done leaves visible drafts on the map.

- Pen draws a continuous stroke. Erase or right-drag removes marks on the active layer.
- W + and W - change width from 1 to 15. Even widths extend further north and west.
- Line, Box, Fill, Oval and Disc use two inclusive corners. Hold Shift for square
  bounds or a circle, or to constrain a line to one axis. Ruler leaves no marks.
  Measurements show the inclusive dimensions, cell count and center-to-center distance.
- Pick a swatch for new marks. Click the percentage to cycle the layer opacity.
  Label writes text on one cell. Press Enter to commit or Escape to cancel.
- Select by dragging a rectangle. Choose Move or Copy, then click the new northwest
  corner. R or Turn rotates clockwise. M or Mirror flips horizontally. Copies repeat
  until cancelled. Empty cells are transparent. Occupied cells replace destination ink.
  Delete removes selected source marks. Right-click cancels a selection.
- Ctrl+Z undoes and Ctrl+Y or Ctrl+Shift+Z redoes, up to 40 edits per open world.
- Prev and Next change layers. Click the layer name to rename it. New adds a layer.
  Shown toggles visibility. Lock protects marks. Shift-click Drop to remove a layer.
  Export copies a layer code. Import adds one from the clipboard.
- Ghost toggles world projection for that layer. Y- and Y+ change elevation.
  Clicking the Y value sets the layer to your feet. Projection uses absolute elevation.
  Only visible projected layers render, within 96 blocks, in loaded replaceable spaces.
  Placing a solid block hides its ghost. Breaking the block reveals it again.

## Drafting Quill

Combine one feather and one stick anywhere in the inventory crafting grid.
Hold the glowing quill in your main hand and aim as you would to place a block.
Right-click adds a mark. Sneak and right-click erases one on the active layer.
The preview is red while erasing. To stamp a pattern, Select and Copy on the map,
then click Done and close the map. Reopen Draft to return to single marks.
Changing elevation on a populated layer starts another layer to preserve the old height.
The quill enables projection for its destination. It never places real blocks.
The item is a marked vanilla feather. Other recipes accepting feathers may consume it.

## Storage and build

The drafts subfolder inside JourneyMap's world directory contains a compressed file
per dimension. Back up these files with your map data. Limits per dimension are
64 layers and 150000 marked cells. A single stroke can mark 65536 cells.

Use JDK 21 and Gradle 8.14.3. Copy journeymap-neoforge-1.21.1-6.0.9.jar into libs.
Run build.bat or gradle checkDraft jar quill. Outputs go to build/libs.
The build extracts JourneyMap's embedded API for compilation only.
The optional smoke directory is a separate development client test harness.
