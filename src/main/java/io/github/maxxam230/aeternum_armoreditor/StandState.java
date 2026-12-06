package io.github.maxxam230.aeternum_armoreditor;

import net.minecraft.core.Rotations;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * A complete, mutable snapshot of everything the editor can change on an armor stand.
 * Sent as a whole on every update, so packets are idempotent and order-tolerant.
 * Public fields keep it trivially serialisable with Gson for the player's preset library.
 */
public final class StandState {
	public static final int PART_COUNT = 6;

	/** Pose rotations, indexed by {@link Part#ordinal()}, each as {x, y, z} in degrees. */
	public final float[][] pose = new float[PART_COUNT][3];
	public boolean showArms;
	public boolean small;
	public boolean basePlate = true;
	public boolean invisible;
	public boolean nameVisible;
	public boolean noGravity;
	/** Invulnerable ("Protected"): survival players can't break the stand. */
	public boolean invulnerable;
	/** "Lock items": nobody can take or swap the stand's items by right-clicking it in the world. */
	public boolean itemsLocked;
	public float yaw;
	/** Position offset in blocks from the stand's home (where it was placed). */
	public float offsetX;
	public float offsetY;
	public float offsetZ;

	public enum Part {
		HEAD("head", ArmorStand.DEFAULT_HEAD_POSE),
		BODY("body", ArmorStand.DEFAULT_BODY_POSE),
		LEFT_ARM("left_arm", ArmorStand.DEFAULT_LEFT_ARM_POSE),
		RIGHT_ARM("right_arm", ArmorStand.DEFAULT_RIGHT_ARM_POSE),
		LEFT_LEG("left_leg", ArmorStand.DEFAULT_LEFT_LEG_POSE),
		RIGHT_LEG("right_leg", ArmorStand.DEFAULT_RIGHT_LEG_POSE);

		public final String key;
		public final Rotations defaultPose;

		Part(String key, Rotations defaultPose) {
			this.key = key;
			this.defaultPose = defaultPose;
		}

		/** The part on the other side of the body, or itself for head/body. */
		public Part mirror() {
			return switch (this) {
				case LEFT_ARM -> RIGHT_ARM;
				case RIGHT_ARM -> LEFT_ARM;
				case LEFT_LEG -> RIGHT_LEG;
				case RIGHT_LEG -> LEFT_LEG;
				default -> this;
			};
		}
	}

	public static StandState of(ArmorStand stand) {
		StandState s = new StandState();
		s.set(Part.HEAD, stand.getHeadPose());
		s.set(Part.BODY, stand.getBodyPose());
		s.set(Part.LEFT_ARM, stand.getLeftArmPose());
		s.set(Part.RIGHT_ARM, stand.getRightArmPose());
		s.set(Part.LEFT_LEG, stand.getLeftLegPose());
		s.set(Part.RIGHT_LEG, stand.getRightLegPose());
		s.showArms = stand.showArms();
		s.small = stand.isSmall();
		s.basePlate = stand.showBasePlate();
		s.invisible = stand.isInvisible();
		s.nameVisible = stand.isCustomNameVisible();
		s.noGravity = stand.isNoGravity();
		s.invulnerable = stand.isPermanentlyInvulnerable();
		s.yaw = Mth.wrapDegrees(stand.getYRot());
		return s;
	}

	/** Like {@link #of(ArmorStand)}, with the position offset measured from {@code home}. */
	public static StandState of(ArmorStand stand, Vec3 home) {
		StandState s = of(stand);
		s.offsetX = (float) (stand.getX() - home.x);
		s.offsetY = (float) (stand.getY() - home.y);
		s.offsetZ = (float) (stand.getZ() - home.z);
		return s;
	}

	public StandState copy() {
		StandState s = new StandState();
		s.copyFrom(this);
		return s;
	}

	/** Overwrites everything in this state with {@code other}. */
	public void copyFrom(StandState other) {
		this.copyPoseFrom(other);
		this.copySettingsFrom(other);
		this.invulnerable = other.invulnerable;
		this.itemsLocked = other.itemsLocked;
	}

	/** Whether every value equals the one in {@code other}. */
	public boolean sameAs(StandState other) {
		for (int i = 0; i < PART_COUNT; i++) {
			if (!java.util.Arrays.equals(this.pose[i], other.pose[i])) {
				return false;
			}
		}
		return this.showArms == other.showArms && this.small == other.small && this.basePlate == other.basePlate
				&& this.invisible == other.invisible && this.nameVisible == other.nameVisible
				&& this.noGravity == other.noGravity && this.invulnerable == other.invulnerable
				&& this.itemsLocked == other.itemsLocked && this.yaw == other.yaw
				&& this.offsetX == other.offsetX && this.offsetY == other.offsetY && this.offsetZ == other.offsetZ;
	}

	/** Copies only the six part rotations. */
	public void copyPoseFrom(StandState other) {
		for (int i = 0; i < PART_COUNT; i++) {
			System.arraycopy(other.pose[i], 0, this.pose[i], 0, 3);
		}
	}

	/** Copies the stand settings (flags, facing, position offset), but not the pose, Protected or Lock items. */
	public void copySettingsFrom(StandState other) {
		this.showArms = other.showArms;
		this.small = other.small;
		this.basePlate = other.basePlate;
		this.invisible = other.invisible;
		this.nameVisible = other.nameVisible;
		this.noGravity = other.noGravity;
		this.yaw = other.yaw;
		this.offsetX = other.offsetX;
		this.offsetY = other.offsetY;
		this.offsetZ = other.offsetZ;
	}

	public void set(Part part, Rotations r) {
		this.set(part, r.x(), r.y(), r.z());
	}

	public void set(Part part, float x, float y, float z) {
		this.pose[part.ordinal()][0] = x;
		this.pose[part.ordinal()][1] = y;
		this.pose[part.ordinal()][2] = z;
	}

	public Rotations get(Part part) {
		float[] p = this.pose[part.ordinal()];
		return new Rotations(p[0], p[1], p[2]);
	}

	/** Wraps every angle into [-180, 180) and rejects NaN/infinite values. */
	public StandState sanitize() {
		for (float[] p : this.pose) {
			for (int i = 0; i < 3; i++) {
				p[i] = Float.isFinite(p[i]) ? Mth.wrapDegrees(p[i]) : 0.0F;
			}
		}
		this.yaw = Float.isFinite(this.yaw) ? Mth.wrapDegrees(this.yaw) : 0.0F;
		this.offsetX = finiteOrZero(this.offsetX);
		this.offsetY = finiteOrZero(this.offsetY);
		this.offsetZ = finiteOrZero(this.offsetZ);
		return this;
	}

	/** Limits the offset to +-range blocks on every axis. */
	public void clampOffset(double range) {
		float r = (float) range;
		this.offsetX = Mth.clamp(this.offsetX, -r, r);
		this.offsetY = Mth.clamp(this.offsetY, -r, r);
		this.offsetZ = Mth.clamp(this.offsetZ, -r, r);
	}

	private static float finiteOrZero(float value) {
		return Float.isFinite(value) ? value : 0.0F;
	}

	/** Applies pose, flags and facing (not position) to an armor stand. Works on both logical sides. */
	public void applyTo(ArmorStand stand) {
		stand.setHeadPose(this.get(Part.HEAD));
		stand.setBodyPose(this.get(Part.BODY));
		stand.setLeftArmPose(this.get(Part.LEFT_ARM));
		stand.setRightArmPose(this.get(Part.RIGHT_ARM));
		stand.setLeftLegPose(this.get(Part.LEFT_LEG));
		stand.setRightLegPose(this.get(Part.RIGHT_LEG));

		// setSmall is private; write the synced flag byte directly (dimensions refresh via onSyncedDataUpdated).
		byte flags = stand.getEntityData().get(ArmorStand.DATA_CLIENT_FLAGS);
		flags = setBit(flags, ArmorStand.CLIENT_FLAG_SMALL, this.small);
		flags = setBit(flags, ArmorStand.CLIENT_FLAG_SHOW_ARMS, this.showArms);
		flags = setBit(flags, ArmorStand.CLIENT_FLAG_NO_BASEPLATE, !this.basePlate);
		stand.getEntityData().set(ArmorStand.DATA_CLIENT_FLAGS, flags);

		stand.setInvisible(this.invisible);
		stand.setCustomNameVisible(this.nameVisible && stand.hasCustomName());
		stand.setNoGravity(this.noGravity);
		stand.setPermanentlyInvulnerable(this.invulnerable);

		stand.setYRot(this.yaw);
		stand.setYBodyRot(this.yaw);
		stand.setYHeadRot(this.yaw);
	}

	/** The world position this state places the stand at. */
	public Vec3 targetPosition(Vec3 home) {
		return home.add(this.offsetX, this.offsetY, this.offsetZ);
	}

	/** Moves the stand to home + offset. Returns whether it actually moved. */
	public boolean applyPosition(ArmorStand stand, Vec3 home) {
		Vec3 target = this.targetPosition(home);
		if (target.distanceToSqr(stand.position()) < 1.0E-6) {
			return false;
		}
		stand.snapTo(target.x, target.y, target.z);
		return true;
	}

	private static byte setBit(byte flags, int bit, boolean value) {
		return (byte) (value ? flags | bit : flags & ~bit);
	}

	public void write(FriendlyByteBuf buf) {
		for (float[] p : this.pose) {
			buf.writeFloat(p[0]);
			buf.writeFloat(p[1]);
			buf.writeFloat(p[2]);
		}
		int flags = (this.showArms ? 1 : 0)
				| (this.small ? 2 : 0)
				| (this.basePlate ? 4 : 0)
				| (this.invisible ? 8 : 0)
				| (this.nameVisible ? 16 : 0)
				| (this.noGravity ? 32 : 0)
				| (this.invulnerable ? 64 : 0)
				| (this.itemsLocked ? 128 : 0);
		buf.writeByte(flags);
		buf.writeFloat(this.yaw);
		buf.writeFloat(this.offsetX);
		buf.writeFloat(this.offsetY);
		buf.writeFloat(this.offsetZ);
	}

	public static StandState read(FriendlyByteBuf buf) {
		StandState s = new StandState();
		for (float[] p : s.pose) {
			p[0] = buf.readFloat();
			p[1] = buf.readFloat();
			p[2] = buf.readFloat();
		}
		int flags = buf.readByte();
		s.showArms = (flags & 1) != 0;
		s.small = (flags & 2) != 0;
		s.basePlate = (flags & 4) != 0;
		s.invisible = (flags & 8) != 0;
		s.nameVisible = (flags & 16) != 0;
		s.noGravity = (flags & 32) != 0;
		s.invulnerable = (flags & 64) != 0;
		s.itemsLocked = (flags & 128) != 0;
		s.yaw = buf.readFloat();
		s.offsetX = buf.readFloat();
		s.offsetY = buf.readFloat();
		s.offsetZ = buf.readFloat();
		return s.sanitize();
	}
}
