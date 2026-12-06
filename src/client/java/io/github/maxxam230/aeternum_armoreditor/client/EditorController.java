package io.github.maxxam230.aeternum_armoreditor.client;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.StandState.Part;
import io.github.maxxam230.aeternum_armoreditor.client.screen.EditorHost;
import io.github.maxxam230.aeternum_armoreditor.client.screen.LibraryModel;
import io.github.maxxam230.aeternum_armoreditor.client.screen.PosePresets;
import io.github.maxxam230.aeternum_armoreditor.client.screen.PresetCard;
import io.github.maxxam230.aeternum_armoreditor.network.StandActionPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.Locale;
import java.util.Random;

/**
 * Every editing action of the editor, shared by the classic and the modern style so both behave
 * exactly the same. Screens only lay out controls and call in here.
 */
public final class EditorController {
	/** What the owning screen wants to hear about. */
	public interface Listener {
		/** Widgets should re-read the state (values, enabled buttons). */
		void refresh();

		/** Short feedback, e.g. "Gravity turned off". Classic shows it in its hint strip, modern as a toast. */
		void notify(Component message);

		/** A move in direction {@code dir} (see {@link #nudgePosition}) was refused because it is out of range. */
		default void limitHit(int dir) {
		}

		/** The whole pose changed at once (preset, undo, paste…); {@code from} is how it looked before. */
		default void poseJumped(StandState from) {
		}
	}

	public final EditorSession session;
	public final StandState state;
	public final ClientConfig config = ClientConfig.get();
	private final Random random = new Random();
	private final Listener listener;

	public EditorController(EditorSession session, Listener listener) {
		this.session = session;
		this.state = session.state;
		this.listener = listener;
	}

	public Part part() {
		return this.config.selectedPart;
	}

	/** An edit as one undo step: snapshot, change, sync, refresh. No step is recorded when nothing changed. */
	public void edit(Runnable change) {
		StandState before = this.state.copy();
		change.run();
		this.session.changed();
		if (!this.state.sameAs(before)) {
			this.session.recordUndo(before);
		}
		this.listener.refresh();
	}

	/** Like {@link #edit}, for changes that replace the whole pose (animated in the modern style). */
	private void jump(Runnable change) {
		StandState from = this.state.copy();
		this.edit(change);
		this.listener.poseJumped(from);
	}

	// ------------------------------------------------------------------ pose

	public void selectPart(Part part) {
		this.config.selectedPart = part;
		this.listener.refresh();
	}

	/** With symmetry on, mirror the selected limb onto the other side as (x, -y, -z). */
	public void afterPartEdit() {
		Part part = this.part();
		if (this.config.symmetry && part.mirror() != part) {
			float[] p = this.state.pose[part.ordinal()];
			this.state.set(part.mirror(), p[0], -p[1], -p[2]);
		}
	}

	public float angle(int axis) {
		return this.state.pose[this.part().ordinal()][axis];
	}

	/** Sets an axis of the selected part without an undo step (sliders and drags record their own). */
	public void setAngle(int axis, float value) {
		this.state.pose[this.part().ordinal()][axis] = value;
		this.afterPartEdit();
		this.session.changed();
	}

	/** One step of 1° (Shift: 15°). */
	public void nudgeAngle(int axis, int direction) {
		float step = Minecraft.getInstance().hasShiftDown() ? 15.0F : 1.0F;
		this.edit(() -> {
			this.state.pose[this.part().ordinal()][axis] += direction * step;
			this.afterPartEdit();
		});
	}

	/** A typed value for an axis (0-2) or, with axis -1, the stand's facing. */
	public void commitTyped(int axis, float value, boolean recordUndo) {
		if (recordUndo) {
			this.session.beginEdit();
		}
		if (axis < 0) {
			this.state.yaw = Mth.wrapDegrees(value);
		} else {
			this.state.pose[this.part().ordinal()][axis] = value;
			this.afterPartEdit();
		}
		this.session.changed();
		this.session.endEdit();
		this.listener.refresh();
	}

	public void resetPart() {
		this.jump(() -> {
			this.state.set(this.part(), this.part().defaultPose);
			this.afterPartEdit();
		});
	}

	public boolean canMirror() {
		return this.part().mirror() != this.part();
	}

	public void mirrorPart() {
		if (!this.canMirror()) {
			return;
		}
		Part target = this.part().mirror();
		float[] p = this.state.pose[this.part().ordinal()];
		this.jump(() -> this.state.set(target, p[0], -p[1], -p[2]));
	}

	public void toggleSymmetry() {
		this.config.symmetry = !this.config.symmetry;
		this.listener.refresh();
	}

	public void randomize() {
		this.jump(() -> PosePresets.randomize(this.state, this.random));
	}

	// ------------------------------------------------------------------ clipboard and history

	public void copy() {
		EditorSession.clipboard = this.state.copy();
		this.listener.notify(Component.translatable("gui.aeternum-armoreditor.copied"));
		this.listener.refresh();
	}

	public boolean canPaste() {
		return EditorSession.clipboard != null;
	}

	public void paste() {
		StandState source = EditorSession.clipboard;
		if (source != null) {
			this.jump(() -> this.state.copyPoseFrom(source));
		}
	}

	public void undo() {
		if (this.session.canUndo()) {
			StandState from = this.state.copy();
			this.session.undo();
			this.listener.refresh();
			this.listener.poseJumped(from);
		}
	}

	public void redo() {
		if (this.session.canRedo()) {
			StandState from = this.state.copy();
			this.session.redo();
			this.listener.refresh();
			this.listener.poseJumped(from);
		}
	}

	/** Applies a library card (one undo step) and remembers it under "Recent". */
	public void applyModel(PresetCard.Model model) {
		LibraryModel.remember(model);
		this.jump(() -> model.applyTo(this.state));
		EditorSession.play(SoundEvents.ARMOR_STAND_PLACE, 1.2F, 0.5F);
	}

	// ------------------------------------------------------------------ stand

	/** Turns the stand to look at the player. */
	public void faceMe() {
		var player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		double dx = player.getX() - this.session.stand.getX();
		double dz = player.getZ() - this.session.stand.getZ();
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		this.edit(() -> this.state.yaw = Math.round(yaw));
	}

	public void setYaw(float yaw) {
		this.state.yaw = Mth.wrapDegrees(yaw);
		this.session.changed();
	}

	/** Whether ▲/▼ can work: the stand floats already, or gravity may be turned off for it. */
	public boolean canMoveVertically() {
		return this.state.noGravity || this.session.allowsGravity();
	}

	/**
	 * Moves the stand by 1/16 block (Shift: 1/4), relative to the player's view snapped to the nearest
	 * axis: 0 left, 1 right, 2 away, 3 toward, 4 up, 5 down, 6 back home.
	 * Up and down turn gravity off first (same undo step), otherwise the stand would just fall back.
	 */
	public void nudgePosition(int dir) {
		var player = Minecraft.getInstance().player;
		if (player == null || !this.session.allowsNudge()) {
			return;
		}
		boolean vertical = dir == 4 || dir == 5;
		boolean turnOffGravity = false;
		if (vertical && !this.state.noGravity) {
			if (!this.session.allowsGravity()) {
				this.listener.notify(Component.translatable("gui.aeternum-armoreditor.move.needs_no_gravity"));
				return;
			}
			turnOffGravity = true;
		}
		float step = Minecraft.getInstance().hasShiftDown() ? 0.25F : 1.0F / 16.0F;
		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		float fx = -Mth.sin(yawRad);
		float fz = Mth.cos(yawRad);
		// Snap the look direction to the nearest axis so steps stay on the block grid.
		if (Math.abs(fx) > Math.abs(fz)) {
			fx = Math.signum(fx);
			fz = 0.0F;
		} else {
			fx = 0.0F;
			fz = Math.signum(fz);
		}
		float rx = -fz;
		float rz = fx;
		final float mfx = fx;
		final float mfz = fz;
		final boolean gravityOff = turnOffGravity;
		float beforeX = this.state.offsetX;
		float beforeY = this.state.offsetY;
		float beforeZ = this.state.offsetZ;
		this.edit(() -> {
			if (gravityOff) {
				this.state.noGravity = true;
			}
			switch (dir) {
				case 0 -> { this.state.offsetX -= rx * step; this.state.offsetZ -= rz * step; }
				case 1 -> { this.state.offsetX += rx * step; this.state.offsetZ += rz * step; }
				case 2 -> { this.state.offsetX += mfx * step; this.state.offsetZ += mfz * step; }
				case 3 -> { this.state.offsetX -= mfx * step; this.state.offsetZ -= mfz * step; }
				case 4 -> this.state.offsetY += step;
				case 5 -> this.state.offsetY -= step;
				default -> {
					this.state.offsetX = 0.0F;
					this.state.offsetY = 0.0F;
					this.state.offsetZ = 0.0F;
				}
			}
		});
		boolean moved = beforeX != this.state.offsetX || beforeY != this.state.offsetY || beforeZ != this.state.offsetZ;
		if (gravityOff) {
			this.listener.notify(Component.translatable("gui.aeternum-armoreditor.move.gravity_off"));
		} else if (!moved && dir != 6) {
			this.listener.limitHit(dir);
			this.listener.notify(Component.translatable("gui.aeternum-armoreditor.move.limit", formatBlocks(this.session.nudgeRange)));
		} else {
			this.listener.notify(this.positionText());
		}
	}

	/** "X +0.06 · Y +0.25 · Z 0" relative to where the stand was placed. */
	public Component positionText() {
		return Component.translatable("gui.aeternum-armoreditor.move.position",
				formatOffset(this.state.offsetX), formatOffset(this.state.offsetY), formatOffset(this.state.offsetZ));
	}

	public static String formatOffset(float value) {
		if (Math.abs(value) < 0.001F) {
			return "0";
		}
		return (value > 0 ? "+" : "") + formatBlocks(value);
	}

	public static String formatBlocks(float value) {
		String text = String.format(Locale.ROOT, "%.3f", value);
		// 0.250 → 0.25, 1.000 → 1
		text = text.replaceAll("0+$", "");
		return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
	}

	// ------------------------------------------------------------------ screens

	/** Walk mode: close the editor (keeping the session) so the player can move around the stand. */
	public void enterWalkMode(Screen screen) {
		this.session.walkScreen = screen;
		Minecraft.getInstance().gui.setScreen(null);
		EditorSession.playClick();
	}

	/** Asks the server to open the chest-like equipment menu; it replaces the editor when it arrives. */
	public void openEquipment(Screen returnTo) {
		if (!this.session.allowsEquipment()) {
			return;
		}
		this.session.equipmentReturn = returnTo;
		this.session.equipmentPending = 20;
		this.session.sendAction(StandActionPayload.Action.OPEN_EQUIPMENT);
	}

	/** Ctrl+Z (Cmd+Z on macOS), matched by layout key code or, as a fallback, by the physical SDL key. */
	public static boolean isUndoKey(KeyEvent event) {
		return event.hasControlDownWithQuirk() && !event.hasShiftDown() && isLetter(event, 'z', InputConstants.KEY_Z);
	}

	/**
	 * Matches by layout key code. Only when the layout gives no Latin letter (non-Latin layouts) it
	 * falls back to the physical SDL scancode; otherwise QWERTZ/AZERTY would swap keys.
	 */
	private static boolean isLetter(KeyEvent event, char letter, int scancode) {
		int code = event.shortcutKey();
		if (code >= 'a' && code <= 'z') {
			return code == letter;
		}
		return event.key() == scancode;
	}

	/** Ctrl+Y or Ctrl+Shift+Z. */
	public static boolean isRedoKey(KeyEvent event) {
		if (!event.hasControlDownWithQuirk()) {
			return false;
		}
		boolean z = isLetter(event, 'z', InputConstants.KEY_Z);
		boolean y = isLetter(event, 'y', InputConstants.KEY_Y);
		return y || (z && event.hasShiftDown());
	}

	/** Shortcuts shared by both styles. Returns whether the key was used. */
	public boolean handleShortcut(KeyEvent event, EditorHost host) {
		if (isRedoKey(event)) {
			this.redo();
			return true;
		}
		if (isUndoKey(event)) {
			this.undo();
			return true;
		}
		if (EditorKeys.is(EditorKeys.HIDE, event)) {
			host.enterWalkMode();
			return true;
		}
		if (EditorKeys.is(EditorKeys.GUIDE, event)) {
			host.openGuide();
			return true;
		}
		if (EditorKeys.is(EditorKeys.LIBRARY, event)) {
			host.openLibrary();
			return true;
		}
		Part[] parts = Part.values();
		for (int i = 0; i < parts.length; i++) {
			if (EditorKeys.is(EditorKeys.ALL.get(i), event)) {
				this.selectPart(parts[i]);
				return true;
			}
		}
		if (EditorKeys.is(EditorKeys.PITCH_MINUS, event)) { this.nudgeAngle(0, -1); return true; }
		if (EditorKeys.is(EditorKeys.PITCH_PLUS, event)) { this.nudgeAngle(0, 1); return true; }
		if (EditorKeys.is(EditorKeys.YAW_MINUS, event)) { this.nudgeAngle(1, -1); return true; }
		if (EditorKeys.is(EditorKeys.YAW_PLUS, event)) { this.nudgeAngle(1, 1); return true; }
		if (EditorKeys.is(EditorKeys.ROLL_MINUS, event)) { this.nudgeAngle(2, -1); return true; }
		if (EditorKeys.is(EditorKeys.ROLL_PLUS, event)) { this.nudgeAngle(2, 1); return true; }
		if (EditorKeys.is(EditorKeys.RESET_PART, event)) { this.resetPart(); return true; }
		if (EditorKeys.is(EditorKeys.MIRROR, event) && this.canMirror()) { this.mirrorPart(); return true; }
		return false;
	}
}
