# Aeternum Armor Editor

A vanilla-style armor stand editor for Fabric (Minecraft 26.3). It needs no commands and no operator status.

![Editor](docs/editor.png)

**Requirements**
- Minecraft 26.3
- Fabric Loader 0.20.1+
- Fabric API
- ModMenu (optional, adds a config button)
- Install on both the client and the server

## How to use

**Sneak + right-click** an armor stand with an **empty main hand**. While you sneak and look at a stand, a hint in the action bar reminds you. The first time you open the editor, a short tour shows you around. Press **F1** (or the **?** button) at any time for the full in-game guide.

### Editor
- **Live 3D preview.** Click a body part to select it, drag to turn the view, right-drag to pose the selected part (hold Shift to roll), and scroll to zoom. Below the preview are the stand's six equipment slots: click them to open the **Equipment menu**.
- **Pose.** Pick Head, Body, an arm or a leg, then set Pitch, Yaw and Roll with the sliders or with the −/+ buttons (Shift changes by 15°). Double-click a slider to type an exact angle.
  - **Reset Part** puts the part back to its default.
  - **Mirror** copies a limb's pose to the other side once.
  - **↔ Symmetry** keeps both sides mirrored while you pose.
- **Stand.** Show Arms, Small, Base Plate, Invisible, **Gravity**, Show Name (the stand must have a name tag), and Facing.
  - **Move pad** (3×3): ← → ↑ ↓ nudge the stand by 1/16 block (Shift: 1/4) relative to where you're looking, ▲ ▼ move it up and down (they switch Gravity off for you so the stand stays put, in the same undo step), and **⌂** in the middle moves it back to where it was placed.
  - A readout under the pad shows how far the stand is from where it was placed, and the preview shows its height.
  - **Face Me** turns the stand toward you.
  - **Protected** makes the stand unbreakable in survival (also against explosions, fire and arrows). The stand then belongs to you: only you and operators can edit it, unprotect it or change its items (the tooltip shows who protected it). Turn it off to remove the stand. Creative players can still break protected stands, as in vanilla.
- **Undo / Redo** (Ctrl+Z / Ctrl+Y). The **⋯** button holds **Copy / Paste** (a pose between stands) and **Random**.
- **⚙ Settings:** choose the editor style, and turn the action-bar hint, tips bar, invisible-stand outline, library hover preview, animations and sounds on or off.
- **Dock button** (■ / ◀ / ▶): moves the editor to the left or right edge in a compact layout, so the real stand stays visible.
- **Walk mode:** press **H** to close the editor and walk around the stand (it keeps its gold outline); press **H** again to come back with your undo history intact. Walking more than **16 blocks** away ends the session (the action bar warns you as you get close).
- **Tips strip** under every screen with hints and shortcuts for that screen. Click it for the next tip.

### Equipment menu
A chest-style screen with the stand's head, chest, legs, feet and both hand slots next to a 3D view, above your inventory. Click, drag, shift-click and number keys work as in any container, and **Swap Hands** swaps the two hand items. Open it with the slots under the preview or the **Gear…** button. Slots that can't take an item turn red and their tooltip says why; the **Show Arms** switch is right there for the hand slots. **Lock items** stops other players from taking or swapping the stand's items by right-clicking it; you can still change them in this menu. Locked stands show a 🔒 in the editor. Armour slots only take items that fit (plus any block on the head if the server allows it); hand slots need Show Arms.

### Modern style
Besides the default **Classic** (vanilla-looking) editor there is an optional **Modern** style: a dark, animated layout that adapts to your screen size, with a large 3D viewport and a sidebar with **Pose, Stand, Move, Items** and **Library** tabs (a bottom sheet on small screens). It has every feature of the classic editor, and the library, save, guide, settings and equipment screens follow the style too. Switch with the **◧** button in either editor's header (your pose, undo history and selected part are kept) or in **⚙ Settings**. Animations can be turned off in Settings.

### Finding invisible stands
While you sneak, invisible armor stands within 8 blocks get a white outline (only you see it).

### Pose Library
Cards with mini 3D stands holding example gear, in the categories **Everyday, Action, Combat, Work** and **Build**. You can search and turn pages. **Hover** a card for a moment to see the pose on your real stand (it goes back when you move away). The **Recent** tab lists the last 8 poses you applied. The six **preview slots** at the bottom let you pick items from your inventory (click a slot) that every card then shows; right-click clears a slot and ⟲ copies your stand's current items. Preview only: nothing leaves your inventory.

- **Build** presets are decoration tricks: an item lying on the floor, a block on the floor, a floating block, a sword in stone, a leaning tool, an item on a shelf, a hanging item, a mini block stack, and a weapon rack. Besides the pose, they also set size, invisibility, gravity and a small height offset.
- **My Library:** press **Save** in the editor to store the current pose, optionally with the stand settings. The saved card shows the gear the stand had when you saved. Right-click a saved card to **Apply / Rename / Update / Delete** it. The library is stored on your computer (`config/aeternum-armoreditor/library.json`), so it follows you to every world and server.

### Keybinds
All shortcuts can be rebound under **Controls → Armor Stand Editor**. They only work inside the editor, so they never clash with your hotbar.

| Action | Default |
|---|---|
| Select Head / Body / L Arm / R Arm / L Leg / R Leg | 1–6 |
| Turn part left / right | ← / → |
| Tilt part forward / back | ↑ / ↓ |
| Roll part | , / . |
| Reset part / Mirror | R / M |
| Pose Library / Guide | L / F1 |
| Walk around (toggle) | H |

### Config screen (ModMenu)
If you have **ModMenu** installed (optional), you can change the settings in game: **Mods → Aeternum Armor Editor → Configure**. The screen has your own settings and, in singleplayer or when you host the world, the world/server settings too. On a remote server those are set by the server, so the screen only shows a note.

## Rules (survival-friendly)
The server checks every edit:
- You must be within reach of the stand. An editing session ends once you are more than 16 blocks away.
- You must be allowed to build at that spot. Adventure mode and spawn protection are respected, as are claim mods that hook `mayInteract`.
- Stands a map maker locked (`Invulnerable` or `DisabledSlots`) can't be edited. A stand protected through the editor can only be edited by the player who protected it and by operators (unless `protectedOwnerOnly` is false). Stands protected by an older version have no owner and stay editable for anyone allowed to build there.
- Items are only ever moved by the server through a normal container menu, so they can't be duplicated. Armor slots only accept items that fit them, plus any block on the head if the server allows it.
- A stand can be moved at most `nudgeRange` blocks per axis from where it was placed (3 by default; servers can set 0–8). Its original position is remembered across restarts.
- A big move must land within your reach, on a spot where you may build.
- Updates are rate-limited per player.

### Server config: `config/aeternum-armoreditor-server.json`
| Key | Default | Meaning |
|---|---|---|
| `allowInvisible` | true | Players may make stands invisible |
| `allowGravity` | true | Players may turn gravity off |
| `allowNudge` | true | Players may move stands |
| `allowEquipment` | true | The Equipment menu and Swap Hands |
| `allowInvulnerable` | true | Players may make stands Protected (unbreakable) |
| `protectedOwnerOnly` | true | Only the player who protected a stand (and operators) may edit it |
| `allowItemLock` | true | Players may lock a stand's items against right-click swapping |
| `allowAnyBlockOnHead` | true | Any block may go on a stand's head |
| `nudgeRange` | 3.0 | Maximum distance (blocks, per axis, 0–8) from where the stand was placed |
| `maxUpdatesPerSecond` | 20 | Rate limit per player |
| `requireBuildPermission` | true | Require build rights at the stand |

Features you turn off appear greyed out in the editor, with the tooltip "Disabled on this server".

### Client config: `config/aeternum-armoreditor-client.json`
This file remembers your editor style (`editorStyle`: `CLASSIC` or `MODERN`), last selected part, preview angle, zoom, dock position and symmetry setting. It also has switches for the action-bar hint (`showHint`), the tips strip (`showHints`), the invisible-stand outline (`outlineInvisible`), the library hover preview (`libraryHoverPreview`), animations in the Modern style (`animations`) and the UI sounds (all also in the in-game ⚙ settings), your recent poses, and records whether you've seen the tour.

**Full user guide:** [docs/USER_GUIDE.md](docs/USER_GUIDE.md)

## Installation
Install the mod on **both the client and the server**, together with Fabric API. Each side falls back to plain vanilla behavior when the other side doesn't have the mod.

Language: English.

## Bug reports
Please report bugs on the [GitHub issue tracker](https://github.com/maxxam230/Aeternum-ArmorEditor/issues).

## License
MIT, see [LICENSE](LICENSE).
