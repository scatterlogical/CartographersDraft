# Cartographer's Draft - Alpha 2

## Editor layout

- [ ] Put collapsible tools and layers panels on opposite sides of JourneyMap.
- [ ] Replace text-heavy controls with icons. Show delayed tooltips explaining each action and its shortcut.
- [ ] Show coordinates, active layer, brush size and selection measurements in a compact status bar.
- [ ] Keep the panels and status bar clear of JourneyMap controls at 4x GUI scale.
- [ ] Hold Space to pan temporarily. Restore the previous tool on release.
- [ ] Remember tool settings between sessions.

## Layers

- [ ] Replace Prev/Next cycling with a scrollable list. Click a row to select it.
- [ ] Give each row independent visibility, lock and world projection toggles.
- [ ] Add colour-coded layer indicators.
- [ ] Alt-click visibility to isolate a layer, then restore the previous visibility settings.
- [ ] Drag layers to reorder them and update drawing order.
- [ ] Double-click a layer name to rename it.
- [ ] Add Duplicate and Merge Down actions.
- [ ] Fix layer deletion. Provide an obvious Delete action, explain when unavailable and support undo.
- [ ] Give the selected layer an opacity slider and projection height controls.

## Drawing

- [ ] Preview the exact pen and eraser footprint before drawing, including even widths. Show pen colour and opacity.
- [ ] Use Ctrl + mouse wheel to adjust brush size without zooming the map.
- [ ] Middle-click to sample colour with the eyedropper.
- [ ] Add a custom colour picker and recently used swatches.
- [ ] Hold Shift to constrain lines to 45-degree increments.
- [ ] Hold Alt to draw shapes from their centre.
- [ ] Show live block dimensions beside the cursor.
- [ ] Support adjustable grid spacing and distinct chunk boundaries.

## Roads and curves

- [ ] Add parallel line and offset tools. Draw a centreline, set the road width and preview boundaries at configurable block offsets on either side.
- [ ] Support multiple offsets for features such as pavements, kerbs and railway boundaries.
- [ ] Add Bézier curves with draggable control points and a live block-snapped preview for winding roads and organic footprints.
- [ ] Check that the committed blocks match the preview on diagonals, tight bends and curved offsets.

## Selection and stamps

- [ ] Drag a selection directly to move it. Ctrl-drag to duplicate it.
- [ ] Add rotation and mirror handles.
- [ ] Nudge the selection one block at a time with the arrow keys.
- [ ] Show selection dimensions and the number of marked blocks.
- [ ] Copy and paste between layers.
- [ ] Save reusable selections as named stamps.

## World projections and Drafting Quill

- [ ] Add optional terrain-following projections for roads and landscaping. Keep fixed-height projection available.
- [ ] Highlight completed blocks so builders can distinguish them from unfinished marks.
- [ ] Make projection range and opacity adjustable independently of map appearance.
- [ ] Allow projection of the selected layer alone.
- [ ] Rotate and mirror stamps with the quill before placing them.
- [ ] Add a temporary projection visibility hotkey that preserves per-layer settings.
