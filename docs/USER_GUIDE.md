# Aeternum Armor Editor: User Guide

## 1. Install
1. Install **Fabric Loader 0.20.1+** for **Minecraft 26.3**.
2. Put **Fabric API** and `aeternum-armoreditor-1.0.0.jar` in your `mods` folder.
3. On a server, install the mod on the **server too**. ModMenu is optional; it adds a settings screen.

## 2. Open the editor
**Sneak + right-click** an armor stand with an **empty main hand**. The first time, a short tour shows you around. Press **F1** or **?** for the full in-game guide.

## 3. Pose a stand
1. Click a body part in the 3D preview, or press **1–6**: Head, Body, Left Arm, Right Arm, Left Leg, Right Leg.
2. Turn it with the **Pitch / Yaw / Roll** sliders or the **−/+** buttons. Shift makes 15° steps.
3. **Double-click** a slider to type an exact angle. **Enter** saves it, and **Esc** cancels.
4. **Right-drag** in the preview to pose the selected part directly. Hold Shift to roll it.
5. **Mirror** copies a limb to the other side. **↔ Symmetry** keeps both sides matched.
6. **Undo / Redo**: Ctrl+Z / Ctrl+Y (Ctrl+Shift+Z also redoes).

## 4. Stand settings
On the **Stand** tab you can change:
- Show Arms, Small, Base Plate, Invisible, Gravity, Show Name and Facing.
- **Face Me** turns the stand toward you.
- **Protected** makes the stand unbreakable in survival. Only you and operators can then edit it.

## 5. Move a stand
- **← → ↑ ↓** nudge the stand 1/16 block. With Shift it's 1/4 block.
- **▲ ▼** move it up and down. They turn Gravity off for you.
- **⌂** moves it back to where it was placed.
- By default the stand can move up to **3 blocks** per axis from where it was placed. Servers can set this from 0 to 8.

## 6. Items
- Click the six slots under the preview, or **Gear…**, to open the **Equipment menu**. It works like a chest.
- **Lock items** stops other players from taking or swapping the stand's items by right-clicking.

## 7. Pose Library (press L)
- Ready-made poses in **Everyday, Action, Combat, Work** and **Build** (decoration tricks such as an item on the floor or a sword in stone).
- **Hover** a card to try the pose on your stand, and **click** to apply it. Applying a pose never takes or gives items.
- The **preview slots** let you see any item on the cards. They're for show only.
- Press **Save** in the editor to add your own pose to **My Library**. Right-click a saved card to rename, update or delete it.

## 8. Copy, paste and walk mode
- The **⋯** menu has **Copy / Paste** (move a pose between stands) and **Random**.
- Press **H** to close the editor and walk around the stand. Press **H** again to come back with your undo history intact. Walking more than 16 blocks away ends the session.

## 9. Styles and settings
- The **◧** button switches between **Classic** (the default, vanilla-looking) and **Modern** (dark and animated).
- **⚙ Settings** turns hints, tips, the invisible-stand outline, the hover preview, animations and sounds on or off.
- With ModMenu: **Mods → Aeternum Armor Editor → Configure**.
- Rebind keys under **Controls → Armor Stand Editor**.

## 10. Tips
- Sneak near **invisible stands** to see their white outline.
- The dock button (■ ◀ ▶) moves the editor to the side of the screen, so you can see the real stand.

## 11. For server owners
Edit `config/aeternum-armoreditor-server.json`, or use the ModMenu screen in singleplayer:
- Turn features off: invisible, gravity, moving, equipment, protection, item lock, any block on the head.
- Set `nudgeRange` (0–8) and the rate limit.

Every edit is checked by the server for reach, build permission (spawn protection and claim mods count) and these settings.

## Problems?
Report bugs at https://github.com/maxxam230/Aeternum-ArmorEditor/issues
