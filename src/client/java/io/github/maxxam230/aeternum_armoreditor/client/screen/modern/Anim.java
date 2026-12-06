package io.github.maxxam230.aeternum_armoreditor.client.screen.modern;

import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * A tiny animation engine for the modern style: frame-time based (smooth at any FPS), with springs,
 * easing curves and timed tweens. Everything snaps instantly when animations are turned off.
 */
public final class Anim {
	/** Seconds since the previous frame (at most 0.1), from the game's own frame clock. */
	public static float dt() {
		return Mth.clamp(Minecraft.getInstance().getDeltaTracker().getRealtimeDeltaTicks() / 20.0F, 0.0F, 0.1F);
	}

	public static boolean enabled() {
		return ClientConfig.get().animations;
	}

	/** Below 30 FPS the purely decorative motion (idle sway, shine, typing hints) is left out. */
	public static boolean reduced() {
		return !enabled() || Minecraft.getInstance().getFps() < 30;
	}

	public static long millis() {
		return Util.getMillis();
	}

	/** Exponential smoothing towards a target; {@code speed} ~ 1/seconds (10 = snappy, 4 = soft). */
	public static float approach(float current, float target, float speed) {
		if (!enabled()) {
			return target;
		}
		float t = 1.0F - (float) Math.exp(-speed * dt());
		float next = current + (target - current) * t;
		return Math.abs(target - next) < 0.0005F ? target : next;
	}

	// ------------------------------------------------------------------ easing

	public static float easeOutCubic(float t) {
		t = Mth.clamp(t, 0.0F, 1.0F);
		float u = 1.0F - t;
		return 1.0F - u * u * u;
	}

	public static float easeInOutCubic(float t) {
		t = Mth.clamp(t, 0.0F, 1.0F);
		return t < 0.5F ? 4.0F * t * t * t : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3) / 2.0F;
	}

	/** Overshoots a little, then settles: for things popping in. */
	public static float easeOutBack(float t) {
		t = Mth.clamp(t, 0.0F, 1.0F);
		float c1 = 1.70158F;
		float c3 = c1 + 1.0F;
		float u = t - 1.0F;
		return 1.0F + c3 * u * u * u + c1 * u * u;
	}

	/** A small damped wobble that ends at 0: for "no" shakes. */
	public static float shake(float t) {
		t = Mth.clamp(t, 0.0F, 1.0F);
		return (float) (Math.sin(t * Math.PI * 6.0) * (1.0F - t));
	}

	// ------------------------------------------------------------------ springs and tweens

	/** A damped spring: set {@link #target}, call {@link #update()} every frame, read {@link #value}. */
	public static final class Spring {
		public float value;
		public float velocity;
		public float target;
		private final float stiffness;
		private final float damping;

		/** @param stiffness ~170 for UI, @param damping ~20 for little overshoot, ~12 for bouncy */
		public Spring(float value, float stiffness, float damping) {
			this.value = value;
			this.target = value;
			this.stiffness = stiffness;
			this.damping = damping;
		}

		public static Spring ui(float value) {
			return new Spring(value, 220.0F, 24.0F);
		}

		public static Spring bouncy(float value) {
			return new Spring(value, 260.0F, 15.0F);
		}

		public float update() {
			if (!enabled()) {
				this.snap(this.target);
				return this.value;
			}
			// Small fixed sub-steps keep the spring stable at low frame rates.
			float remaining = dt();
			while (remaining > 0.0F) {
				float h = Math.min(remaining, 1.0F / 240.0F);
				float accel = this.stiffness * (this.target - this.value) - this.damping * this.velocity;
				this.velocity += accel * h;
				this.value += this.velocity * h;
				remaining -= h;
			}
			if (Math.abs(this.target - this.value) < 0.001F && Math.abs(this.velocity) < 0.01F) {
				this.snap(this.target);
			}
			return this.value;
		}

		public void snap(float value) {
			this.value = value;
			this.target = value;
			this.velocity = 0.0F;
		}

		public boolean settled() {
			return this.value == this.target && this.velocity == 0.0F;
		}
	}

	/** A fixed-length 0→1 progress clock. */
	public static final class Tween {
		private long start = -1L;
		private final long duration;

		public Tween(long durationMillis) {
			this.duration = durationMillis;
		}

		public Tween restart() {
			this.start = millis();
			return this;
		}

		/** Linear progress 0..1 (1 when never started or animations are off). */
		public float t() {
			if (this.start < 0L || !enabled()) {
				return 1.0F;
			}
			return Mth.clamp((millis() - this.start) / (float) this.duration, 0.0F, 1.0F);
		}

		public boolean running() {
			return this.t() < 1.0F;
		}
	}

	private Anim() {
	}
}
