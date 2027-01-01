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
