# Cartographer's Draft

Client-side JourneyMap editor for Minecraft 1.21.1. Tested with NeoForge 21.1.265,
JourneyMap 1.21.1-6.0.9 and Java 21. The mod pins that JourneyMap version because it
uses the fullscreen renderer's zoom and center accessors.

## Installation

Place the mod JAR in the client mods folder alongside JourneyMap. Singleplayer includes
the crafting recipe. For a dedicated server install Drafting-Quill-1.21.1-0.1.0-alpha.2.zip
in the world's datapacks folder and reload datapacks or restart the server.
Keep the ZIP intact. The server only needs this recipe pack. Plans stay local.
No server transfer or shared editing happens automatically.

The Alpha 1 recipe pack still works. Only install one copy.

## Map

Open JourneyMap (normally J) and click Draft. Drag the title bar to move the editor.
The Layers button folds out the layer stack and projection controls. The toolbar
uses Minecraft's GUI scale and switches to four columns on short screens.
Hover over any icon for its action. Hold Space to pan or click the pan icon.
The grid button cycles 1, 2, 4, 8 and 16 blocks and off. Chunk edges are brighter.
Zoom to at least one physical pixel per block to draw.

- Ctrl + wheel changes the brush width from 1 to 15. The cursor shows the exact footprint.
  Right-drag erases. Middle-click samples the top visible ink. Click the last swatch
  for RGB sliders and recent colours.
- Shift snaps lines to 45 degrees and constrains rectangles and ellipses to squares
  and circles. Alt draws from the centre. The ruler measures without painting.
- Road draws a brush-width centreline and optional parallel lines. Click the offset
  button to enter signed distances in blocks, for example -5,-3,3,5. Clear for none.
- For a cubic Bezier, drag between endpoints, release, then drag either gold handle.
  The road toggle adds offsets. Enter applies the preview. Escape cancels.
- Select a rectangle, then drag inside to move it or Ctrl-drag to duplicate it.
  Use arrow keys to nudge, R to rotate, M to mirror and Delete to remove selected marks.
  Ctrl+C copies. Select another layer and press Ctrl+V to paste repeatedly. Right-click ends paste.
- Use the save icon to name a selection. The stamp icon opens the library.
  Named stamps are shared locally across worlds.
- Ctrl+Z undoes and Ctrl+Y or Ctrl+Shift+Z redoes up to 40 edits per open world.
  In a text prompt Ctrl+A clears the input, Enter confirms and Escape cancels.

## Layers

Click a row to select it, double-click its name to rename, or drag to reorder.
Scroll the list with the mouse wheel. Click the colour marker to assign the current ink.
The eye toggles visibility. Alt-click it to isolate a layer on the map and repeat to restore.
The padlock protects marks. The ghost toggles projection. The bin deletes the active
unlocked layer, provided another layer remains. Undo restores it. Merge down
keeps lower-layer settings and overwrites marks at matching coordinates.
Export and import exchange a layer code via the system clipboard.

Map opacity is per layer. Ghost opacity, range, occupied-block highlights and active-only
projection are client settings. Hold F8 in the world to hide projections temporarily.
Y controls change the fixed height. Clicking the number chooses your feet height.
The mountain button samples the surface of loaded columns in projection range.
Samples stay fixed while building. Toggle terrain off and on to resample.
Green caps indicate non-replaceable blocks, without checking their material.

## Drafting Quill

Combine one feather and one stick anywhere in the inventory crafting grid.
Hold the glowing quill in your main hand and aim as you would to place a block.
Right-click adds a mark. Sneak and right-click erases one on the active layer.
The preview is red while erasing. To stamp a pattern, paste a selection or choose a named
stamp on the map, then click the Draft title bar X and close JourneyMap.
Use [ to turn and ] to mirror the held stamp. Reopen Draft to return to single marks.
Changing elevation on a populated fixed layer starts another layer to preserve the old height.
The quill enables projection for its destination. It never places real blocks.
The item is a marked vanilla feather. Other recipes accepting feathers may consume it.

## Storage and build

The drafts subfolder inside JourneyMap's world directory contains a compressed file
per dimension. Alpha 2 reads Alpha 1 plans and writes a newer format.
The first conversion saves the original alongside the plan with an .alpha1 suffix. Tool preferences and stamps live in
config/cartographersdraft.properties. Limits per dimension are
64 layers and 150000 marked cells. A single stroke can mark 65536 cells.

Use JDK 21 and Gradle 8.14.3. Copy journeymap-neoforge-1.21.1-6.0.9.jar into libs.
Run build.bat or gradle checkDraft jar quill. Outputs go to build/libs.
The build extracts JourneyMap's embedded API for compilation only.
The optional smoke directory is a separate development client test harness.
