# Cartographer's Draft - Alpha 3 backlog

- [ ] Add BDcraft texture support following Gastronomancy's JournalSkin approach.
  Allow client resource packs to override the editor window, foldouts, tool icons,
  button states and theme colours. Keep built-in defaults for missing overrides
  and refresh on resource reload.
- [ ] Check the Drafting Quill in hand and inventory alongside the editor with
  Scatternauts Full and Lite and with no BDcraft pack. Verify at 4x GUI scale.
- [ ] Add a "Show ghosts through blocks" toggle to the Layers projection controls.
  Default it off and remember the client setting. When enabled, draw ghosts
  through terrain, including planned tunnel blocks inside solid rock. Respect
  ghost opacity, range, layer visibility, projection toggles, active-only mode
  and F8. Verify from outside a hillside and inside a partially dug tunnel.
- [ ] Make the in-world ghost shortcut rebindable in Controls (default F8).
  Tap to toggle all world projections on or off. Hold to hide temporarily
  and restore the previous state on release. A hold must never also toggle.
  Show brief on/off feedback on tap. Preserve per-layer settings, through-block
  mode and map drawings. Test both gestures starting with ghosts on and off.
- [ ] Filter map drafts as the player scrolls through JourneyMap cave levels.
  Use the selected map level, independent of player elevation. Show fixed-height
  layers whose Y falls within the displayed level. Keep surface-following plans
  out of cave views. Allow a shaft or ramp to span multiple selected levels.
  Respect visibility and isolation without changing saved toggles or world ghosts.
  Restore normal map visibility on returning to surface mode. Test overlapping
  tunnels at the same X/Z, adjacent level boundaries and negative Y.
- [ ] Right-drag on the map erases with the selected drawing tool. Use the same
  footprint as left-drag for pen, line, rectangle, circle and Bezier curves,
  including width, fill or outline, modifiers and road offsets. Preview erased
  cells in red. Keep the tool selected and undo each erase in one step.
  Preserve right-click cancellation for active selections, paste and pending curves.
- [ ] Add an optional "Show drafts on minimap" setting, off by default.
  Respect layer visibility and cave-level filtering for the minimap's own view.
- [ ] Add a master eye button on the main map to hide or restore all drafts
  in one click. Keep the button accessible while hidden. Preserve individual
  layer visibility and isolation. Remember both map settings independently
  and leave in-world ghost visibility unchanged.
