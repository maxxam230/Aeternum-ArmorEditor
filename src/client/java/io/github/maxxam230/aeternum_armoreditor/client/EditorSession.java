package io.github.maxxam230.aeternum_armoreditor.client;

import net.minecraft.client.gui.screens.Screen;
import io.github.maxxam230.aeternum_armoreditor.ServerConfig;
import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.network.OpenEditorPayload;
import io.github.maxxam230.aeternum_armoreditor.network.StandActionPayload;
import io.github.maxxam230.aeternum_armoreditor.network.UpdateStandPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Everything about one editing session that outlives a single screen: the stand, its desired state,
 * undo/redo history and network syncing. Shared by the editor, the library and the guide.
 */
public final class EditorSession {
	private static final int HISTORY_LIMIT = 64;
	private static final double CLOSE_DISTANCE = 10.0;

	/** The session whose stand is being edited right now (used by the glow outline). */
	private static @Nullable EditorSession active;

	/** Shared between sessions so a pose can be copied from one stand to another. */
	public static @Nullable StandState clipboard;

	public final ArmorStand stand;
	public final Vec3 home;
	public final int features;
	public final float nudgeRange;
	public final StandState state;
	public final StandState original;
	/** Who protected the stand ("" when unknown or not protected). */
	public final String protectedBy;

	private final Deque<StandState> undo = new ArrayDeque<>();
	private final Deque<StandState> redo = new ArrayDeque<>();
	/** The redo steps set aside by {@link #beginEdit}, put back by {@link #endEdit} if the edit changed nothing. */
	private Deque<StandState> stashedRedo = new ArrayDeque<>();
	/** The redo steps from before the last {@link #beginEdit}, put back by {@link #takeBack}. */
	private Deque<StandState> lastEditRedo = new ArrayDeque<>();
	private boolean editOpen;
	private boolean dirty;
	private int sendCooldown;
	private Vec3 lastOffset;

	/** Walk mode: the editor is closed so the player can move; this is the screen to bring back. */
	public @Nullable Screen walkScreen;
	/** The editor to return to when the equipment menu closes. */
	public @Nullable Screen equipmentReturn;
	/** Ticks left to wait for the server to open the equipment menu. */
	public int equipmentPending;

	public EditorSession(ArmorStand stand, OpenEditorPayload payload) {
		this.stand = stand;
		this.home = payload.home();
		this.features = payload.features();
		this.nudgeRange = payload.nudgeRange();
		this.state = StandState.of(stand, this.home);
		this.state.invulnerable = payload.protectedStand(); // not synced to clients, so the server tells us
		this.state.itemsLocked = payload.itemsLocked();
		this.protectedBy = payload.protectedBy();
		this.original = this.state.copy();
		this.lastOffset = new Vec3(this.state.offsetX, this.state.offsetY, this.state.offsetZ);
		active = this;
	}

	public static @Nullable EditorSession active() {
		return active;
	}

	public boolean allows(int feature) {
		return (this.features & feature) != 0;
	}

	public boolean allowsInvisible() {
		return this.allows(ServerConfig.FEATURE_INVISIBLE);
	}

	public boolean allowsGravity() {
		return this.allows(ServerConfig.FEATURE_GRAVITY);
	}

	public boolean allowsNudge() {
		return this.allows(ServerConfig.FEATURE_NUDGE);
	}

	public boolean allowsEquipment() {
		return this.allows(ServerConfig.FEATURE_EQUIPMENT);
	}

	public boolean allowsInvulnerable() {
		return this.allows(ServerConfig.FEATURE_INVULNERABLE);
	}

	public boolean allowsItemLock() {
		return this.allows(ServerConfig.FEATURE_ITEM_LOCK);
	}

	public boolean isWalking() {
		return this.walkScreen != null;
	}

	// ------------------------------------------------------------------ history

	/** Records an undo snapshot. Call before any user-initiated change. */
	public void beginEdit() {
		this.endEdit();
		this.stashedRedo = new ArrayDeque<>(this.redo);
		this.lastEditRedo = new ArrayDeque<>(this.redo);
		push(this.undo, this.state.copy());
		this.redo.clear();
		this.editOpen = true;
	}

	/**
	 * Closes an edit started with {@link #beginEdit}. If nothing changed, its undo step is dropped again
	 * and the redo steps come back. Safe to call any time.
	 */
	public void endEdit() {
		if (!this.editOpen) {
			return;
		}
		this.editOpen = false;
		StandState top = this.undo.peek();
		if (top != null && top.sameAs(this.state)) {
			this.undo.pop();
			this.redo.clear();
			this.redo.addAll(this.stashedRedo);
		}
		this.stashedRedo = new ArrayDeque<>();
	}

	/** Records an already-taken snapshot as an undo step (for edits that only count when something changed). */
	public void recordUndo(StandState before) {
		this.endEdit();
		push(this.undo, before);
		this.redo.clear();
	}

	/**
	 * Takes back the last edit if it started from {@code before} (e.g. the first click of a double-click),
	 * without leaving an undo or redo step for it.
	 */
	public void takeBack(StandState before) {
		this.endEdit();
		if (this.state.sameAs(before)) {
			return; // the edit changed nothing, so it left no undo step either
		}
		StandState top = this.undo.peek();
		if (top != null && top.sameAs(before)) {
			this.undo.pop();
			this.redo.clear();
			this.redo.addAll(this.lastEditRedo);
		}
		this.restore(before);
	}

	public boolean canUndo() {
		return !this.undo.isEmpty();
	}

	public boolean canRedo() {
		return !this.redo.isEmpty();
	}

	public void undo() {
		this.endEdit();
		StandState previous = this.undo.poll();
		if (previous != null) {
			push(this.redo, this.state.copy());
			this.restore(previous);
		}
	}

	public void redo() {
		this.endEdit();
		StandState next = this.redo.poll();
		if (next != null) {
			push(this.undo, this.state.copy());
			this.restore(next);
		}
	}

	/** Puts the stand back as it was when the editor opened (undoable). */
	public void revert() {
		this.endEdit();
		if (this.state.sameAs(this.original)) {
			return;
		}
		this.beginEdit();
		this.restore(this.original);
		this.endEdit();
	}

	private void restore(StandState snapshot) {
		this.state.copyFrom(snapshot);
		this.changed();
	}

	private static void push(Deque<StandState> stack, StandState snapshot) {
		if (stack.size() >= HISTORY_LIMIT) {
			stack.removeLast();
		}
		stack.push(snapshot);
	}

	// ------------------------------------------------------------------ syncing

	/** Call after every change to {@link #state}: shows it in the world at once and queues it for the server. */
	public void changed() {
		this.state.sanitize();
		this.state.clampOffset(this.nudgeRange);
		if (!this.allowsNudge()) {
			this.state.offsetX = this.original.offsetX;
			this.state.offsetY = this.original.offsetY;
			this.state.offsetZ = this.original.offsetZ;
		}
		this.state.applyTo(this.stand);
		// Like the server, only move when the offset changed, so a stand with gravity can settle.
		Vec3 offset = new Vec3(this.state.offsetX, this.state.offsetY, this.state.offsetZ);
		if (offset.distanceToSqr(this.lastOffset) > 1.0E-8) {
			this.lastOffset = offset;
			this.state.applyPosition(this.stand, this.home);
		}
		this.dirty = true;
	}

	public void sendAction(StandActionPayload.Action action) {
		if (ClientPlayNetworking.canSend(StandActionPayload.TYPE)) {
			this.flush();
			ClientPlayNetworking.send(new StandActionPayload(this.stand.getId(), action));
		}
	}

	public void flush() {
		if (this.dirty && ClientPlayNetworking.canSend(UpdateStandPayload.TYPE)) {
			ClientPlayNetworking.send(new UpdateStandPayload(this.stand.getId(), this.state.copy()));
			this.dirty = false;
			this.sendCooldown = 2; // at most 10 updates a second while dragging
		}
	}

	/** Call every client tick while any editor screen is open. Returns false when the session must end. */
	public boolean tick() {
		Minecraft minecraft = Minecraft.getInstance();
		if (this.stand.isRemoved() || minecraft.player == null
				|| minecraft.player.distanceTo(this.stand) > CLOSE_DISTANCE) {
			return false;
		}
		this.flushTick();
		return true;
	}

	/** Sends pending changes, rate-limited. */
	public void flushTick() {
		if (this.sendCooldown > 0) {
			this.sendCooldown--;
		} else {
			this.flush();
		}
	}

	/** Ends the session: sends what is left and stops the glow. */
	public void close() {
		this.sendCooldown = 0;
		this.flush();
		this.walkScreen = null;
		this.equipmentReturn = null;
		if (active == this) {
			active = null;
		}
		ClientConfig.get().save();
	}

	// ------------------------------------------------------------------ feedback

	public static void playClick() {
		play(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.25F);
	}

	public static void play(SoundEvent sound, float pitch, float volume) {
		if (ClientConfig.get().sounds) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
		}
	}
}
