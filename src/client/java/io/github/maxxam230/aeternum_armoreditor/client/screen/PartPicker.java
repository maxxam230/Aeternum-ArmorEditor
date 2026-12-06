package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.StandState.Part;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Projects the armor stand model's limbs into GUI space, mirroring the transforms used by
 * {@link UiDraw#stand} (GUI rotation, body yaw, the living renderer's flip and the model's part poses),
 * so clicks on the preview can select a body part.
 */
public final class PartPicker {
	/** Pivot (model pixels) and the limb's far end relative to the pivot, before rotation. */
	private static final float[][] PIVOT = {
			{0, 1, 0},      // head
			{0, 0, 0},      // body
			{5, 2, 0},      // left arm
			{-5, 2, 0},     // right arm
			{1.9F, 12, 0},  // left leg
			{-1.9F, 12, 0}, // right leg
	};
	private static final float[][] TIP = {
			{0, -7, 0},
			{0, 11, 0},
			{1, 10, 0},
			{-1, 10, 0},
			{0, 11, 0},
			{0, 11, 0},
	};
	private static final float PICK_RADIUS = 7.0F;

	/** Screen-space start and end of a part's segment. */
	public record Segment(Vector2f from, Vector2f to) {
	}

	public static Segment project(Part part, StandState state, UiDraw.View view, float scale) {
		int i = part.ordinal();
		float[] p = state.pose[i];
		Quaternionf partRotation = new Quaternionf().rotationZYX(p[2] * Mth.DEG_TO_RAD, p[1] * Mth.DEG_TO_RAD, p[0] * Mth.DEG_TO_RAD);
		Vector3f pivot = new Vector3f(PIVOT[i]);
		Vector3f tip = partRotation.transform(new Vector3f(TIP[i])).add(pivot);
		// A point a little way along the limb works better as the "from" end than the joint itself.
		Vector3f start = partRotation.transform(new Vector3f(TIP[i]).mul(0.15F)).add(pivot);
		return new Segment(toScreen(babyScale(start, scale), view), toScreen(babyScale(tip, scale), view));
	}

	/** The small stand uses HumanoidModel.BABY_TRANSFORMER: scaled about the neck, then shifted so the feet stay put. */
	private static Vector3f babyScale(Vector3f modelPixels, float factor) {
		return modelPixels.mul(factor).add(0.0F, 24.016F * (1.0F - factor), 0.0F);
	}

	private static Vector2f toScreen(Vector3f modelPixels, UiDraw.View view) {
		// LivingEntityRenderer: scale(-1, -1, 1) then translate(0, -1.501, 0); model units are 1/16 block.
		Vector3f v = new Vector3f(-modelPixels.x / 16.0F, 1.501F - modelPixels.y / 16.0F, modelPixels.z / 16.0F);
		// ArmorStandRenderer.setupRotations: rotate Y by 180 - bodyRot, with bodyRot = 180 + yaw.
		new Quaternionf().rotateY(-view.yaw() * Mth.DEG_TO_RAD).transform(v);
		// GUI: rotateZ(PI) * rotateX(pitch), after a translation that puts the feet on the floor line.
		new Quaternionf().rotateZ(Mth.PI).rotateX(view.pitch() * Mth.DEG_TO_RAD).transform(v);
		return new Vector2f(view.centerX() + v.x * view.size(), view.floorY() + v.y * view.size());
	}

	/** The part whose segment is closest to the point, if any is within a few pixels. */
	public static @Nullable Part pick(double mouseX, double mouseY, StandState state, UiDraw.View view, float scale) {
		Part best = null;
		float bestDistance = PICK_RADIUS;
		for (Part part : Part.values()) {
			if (!state.showArms && (part == Part.LEFT_ARM || part == Part.RIGHT_ARM)) {
				continue;
			}
			Segment s = project(part, state, view, scale);
			float d = distanceToSegment((float) mouseX, (float) mouseY, s.from, s.to);
			if (d < bestDistance) {
				bestDistance = d;
				best = part;
			}
		}
		return best;
	}

	private static float distanceToSegment(float px, float py, Vector2f a, Vector2f b) {
		float dx = b.x - a.x;
		float dy = b.y - a.y;
		float lengthSq = dx * dx + dy * dy;
		float t = lengthSq < 1.0E-4F ? 0.0F : Mth.clamp(((px - a.x) * dx + (py - a.y) * dy) / lengthSq, 0.0F, 1.0F);
		float cx = a.x + t * dx - px;
		float cy = a.y + t * dy - py;
		return Mth.sqrt(cx * cx + cy * cy);
	}

	private PartPicker() {
	}
}
