# Aeternum Armor Editor: plan

## Project overview
- An armor stand editor mod for **Fabric, Minecraft 26.3** (Java 25, Mojang names).
- Sneak + right-click a stand to open the editor. It needs no commands or operator status, and is survival-safe: the server checks every change.
- It must be installed on both client and server.

**Code layout**
- `src/main/java/.../`: common and server code.
  - `AeternumArmorEditor`: networking, the edit checks, sessions, owner protection and item lock.
  - `ServerConfig`, `StandState` (the state sent over the network) and `network/*` payloads.
  - `menu/StandEquipmentMenu`: the item container.
  - `mixin/ArmorStandAccessor`.
- `src/client/java/.../client/`: client code.
  - `EditorSession` (undo, clipboard, server sync), `EditorController` (shared editing actions), `ClientConfig`, `EditorKeys`, `library/PlayerLibrary`.
  - `client/ModMenuIntegration`: the optional ModMenu entry point that opens the config screen.
  - `screen/`: the **Classic** UI, the default: `ArmorStandEditorScreen`, the library, guide, save, settings and equipment screens, `UiDraw`, `LibraryModel` and `EditorHost`.
  - `screen/ModConfigScreen`: the ModMenu config screen (own settings plus world/server settings).
  - `screen/modern/`: the optional **Modern** UI: `ModernEditorScreen`, `Ui` widgets, `ModernTheme`, `Anim` and `ModernSkin`.
  - `mixin/`: re-skins vanilla buttons, sliders and text fields in the Modern style, and draws the outline for invisible stands.
  - `mixin/AbstractScrollAreaMixin`: gives vanilla scroll areas on the mod's screens the Guide's slim scrollbar, in either style.
- Text: `src/main/resources/assets/aeternum-armoreditor/lang/en_us.json`. User docs: `README.md`.
- Build with `./gradlew build`. Test with `./gradlew runClient`.

**Rules for the team**
- Small steps. Lambdas are fine.
- Classic stays the default, and every feature works in both styles.
- Ask the user when something is unclear.

## Status
Every planned feature is written, and the mod builds (2026-12-06): the ▲/▼ fix, the 16-block walk limit, owner-only protection, Lock items, the Modern style with animations, the lang strings and the README.
Also built and building (2026-12-06), not tested in game: the 3-block move range (servers can set up to 8), the ModMenu config screen, and the server check that a move lands within reach on a spot the player may build at.
**None of it has been tested in game yet.** Nothing is committed.

## Tasks

### A. In-game testing (user runs `./gradlew runClient`; fixes go to the coder)
- [ ] A1. ▲/▼ with Gravity off move the **real** stand and the preview; the readout under the pad updates; ⌂ returns it.
- [ ] A2. ▲ with Gravity on turns Gravity off (action-bar message); Ctrl+Z restores both height and Gravity.
- [ ] A3. Walk mode (H): a warning appears near the limit, and the session ends at 16 blocks (the outline disappears).
- [ ] A4. Owner-only protection, which needs a second player: the other player is refused ("Protected by …"), an operator can still edit, and with `protectedOwnerOnly=false` anyone can edit. Older protected stands stay editable.
- [ ] A5. Lock items:
  - Another player can't swap items by right-clicking, and the action bar says the items are locked.
  - The Equipment menu still works, and unlocking restores vanilla behaviour.
  - A map-maker `DisabledSlots` lock still refuses the editor.
- [ ] A6. Style switch: the ◧ button in both editors keeps the pose, undo history and selected part. The setting persists after a restart, and Classic is the default in a new config.
- [ ] A7. Modern layouts:
  - wide, medium and narrow, at GUI scales 1–4 and at 320×240
  - nothing is clipped, and every section scrolls
- [ ] A8. Modern feature parity: work through the Classic checklist in Modern:
  - part picking, typed angles, symmetry, mirror
  - the library: hover preview, preview slots, Recent, saved-preset menu
  - save, guide, settings, equipment, walk mode, keybinds, tour, hints
- [ ] A9. Animations: smooth at 30, 60 and 144+ FPS; with Animations off everything snaps; input never waits for an animation.
- [ ] A10. No raw `gui.aeternum-armoreditor.*` keys anywhere; the other screens look right in both styles.
- [ ] A11. Move range: the default is 3, ±3 works on each axis, the 4th block shows the limit message, and the guide shows "3 blocks". Repeat at 8. A move into spawn protection or a claim is refused, and stepping at the edge of reach still works.
- [ ] A12. ModMenu screen:
  - It opens from the title screen and from the pause menu, in both styles.
  - It scrolls at GUI scales 1–4 and at 320×240, and Done stays visible.
  - Settings persist, and the slider saves on release.
  - On a remote server only the note shows.
  - Vanilla screens keep the vanilla scrollbar.
  - The game starts without ModMenu installed.

### C. UI polish pass (started 2026-12-06)
How the work runs: coder (sonnet) makes the change, reviewer (sonnet) checks it, then `tester` runs a quick game test (`GT_ONLY=1 ./gradlew runClientGameTest`; the suite is in `src/gametest/`, and a full run takes about 13 minutes with screenshots in `build/run/clientGameTest/screenshots/`). Builds never run in parallel. The full design is in the plan file `~/.claude/plans/i-want-the-moving-luminous-stonebraker-*.md`.

Done (reviewed, and most tested in game):
- [x] C1. Modern preview-item slots:
  - Clicks work and the picker sits at the slot.
  - Icons, tooltips and toasts are added.
  - The item lists are filtered per slot, with the stand's item first.
  - Multi-line tooltips wrap.
- [x] C2. A padlock on every slot (editor + Equipment menu). No empty undo steps (`EditorSession.beginEdit/endEdit`). Ctrl+Z/Y/Ctrl+Shift+Z follow the typed letter, so they work on QWERTZ and AZERTY.
- [x] C3. The Classic double-click angle box undo. Modern labels end in "…" with a full-text tooltip. Equipment menu layout. Move-limit feedback (Modern wrapped toast + red flash; Classic red notice in the hint strip).
- [~] C4. Responsive layout: Modern 4:3/320×240 uses side-by-side, the stand stays framed when offset (with a dashed home line), the Classic library has a category dropdown, and the tip strip scrolls sideways. Tester quick run (2026-12-06): Modern 320×240 side-by-side PASS, Classic dropdown PASS, Modern limit toast PASS; the rest failed (see C5).

To do, in this order:
- [ ] C5. Fixes from the C4 tester run, then small follow-ups:
  - Classic move-limit notice shows in the title row and is clipped ("ocks from where it"). Show it in the hint strip, or wrap it (`0024_limit_classic_gs2_message`).
  - Classic "Tip: …" text shares the title row and is clipped (`0038`, `0040`).
  - Modern framing at ±3: at +3 the head is cut off at the top, at -3 the feet at the bottom (`0013`, `0014`). Fit the whole stand plus its home line.
  - Modern 320×240: the left icons of the top toolbar are clipped (`0028`). The library's second card row is cut off (`0029`), which is fine if it scrolls.
  - Modern ▲ red flash is hidden under the hover tooltip; hold the tooltip back during the flash (`0011`).
  - Classic double-click, type 45, Enter: the field kept "-15" and no undo step was recorded (`0040`, `0041`). It may be the test's typing helper; check by hand first.
  - Double-click + Esc should return to the value from before the first click (passed in the test: pose unchanged, no undo step).
  - Move the misplaced Javadoc above `verticalButtons` in ArmorStandEditorScreen.
  - The tester didn't open screenshots `0030`, `0031` and `0037` (333×250).
- [ ] C6. Library cards wear themed armor plus the player's own head. This is only for show; applying a preset must never give items.
- [ ] C7. Selective copy/paste:
  - Copy opens checkboxes: Head, Body, Arms, Legs, Facing, Settings, Position.
  - Paste applies exactly what was copied.
  - Anything the server disallows is skipped, with a note.
- [ ] C8. `UiDraw.block(...)`: draws a 3D block in the stand's projection. Try a BlockDisplay render state through `g.entity`; if that fails, draw a projected wireframe.
- [ ] C9. Block props on preset cards: sit, sword_in_stone, item/map/block_on_floor, block_stack, leaning_tool, upright_item, floating_block, hanging_item, weapon_rack.
- [ ] C10. Height-guide toggle button in the viewport (on by default, saved): faint blocks 2 high behind the stand, labelled 1 and 2.
- [ ] C11. Extras:
  - distinct error and delete sounds
  - save preview slots across restarts
  - a ModMenu icon
  - optional: share a pose as text, view buttons (Front/Side/Back), library search and favourites
- [ ] C12. A final full tester run at every GUI scale, then the user's in-game checklist (A-tasks).

### Resume here (2026-12-06)
- C5 is done and was game-tested (17/17). Release 1.0.0 prep is done: the package is renamed to `io.github.maxxam230.aeternum_armoreditor`, MIT license, metadata, README, and store text in `docs/modrinth.md`.
- Still open:
  - A full tester run. It includes the new `dedicated()` step in the gametest, which has **not been compiled yet**.
  - Add `docs/editor.png`: README links it, but the file is missing. Use a Modern gs2 screenshot.
  - Then C6–C12.
- The user guide is in `docs/USER_GUIDE.md`, linked from the README. Keep it in sync with new features.
- The repo is https://github.com/maxxam230/Aeternum-ArmorEditor (public). `gh` is at `C:\Program Files\GitHub CLI\gh.exe`.
- The old design plan (Steps 1–6: lock icons, card armor, selective copy/paste, block props, height guide, QoL ideas) matches C6–C11 above.

### B. Housekeeping
- [ ] B1. Commit the work on a new branch (the current branch is `master`; the main branch is `main`). Only when the user asks.
