package io.github.maxxam230.aeternum_armoreditor.client.screen.modern;

import io.github.maxxam230.aeternum_armoreditor.StandState.Part;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.client.screen.UiDraw;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * The modern editor's building blocks: light-weight, animated controls ("nodes") laid out in
 * scrolling sections. Nodes use section coordinates; the screen passes the section's on-screen origin.
 */
final class Ui {
	/** Everything a node needs while drawing one frame. */
	static final class Ctx {
		GuiGraphicsExtractor g;
		Font font;
		int mx;
		int my;
		/** False when the mouse is outside the visible part of the section (no hover there). */
		boolean mouseInside;
		/** Multiplies every colour: fades sections in and out. */
		float alpha = 1.0F;

		int c(int color) {
			return this.alpha >= 1.0F ? color : ModernTheme.alpha(color, this.alpha);
		}
	}

	/** Shown as a toast when a disabled control is clicked (e.g. "Disabled on this server"). */
	interface Refusal {
		void refused(Component reason);
	}

	static Refusal refusals = reason -> {
	};

	// ------------------------------------------------------------------ base node

	abstract static class Node {
		int x;
		int y;
		int w;
		int h;
		BooleanSupplier enabled = () -> true;
		@Nullable Supplier<Component> tooltip;
		/** Why the node is disabled, shown when it is clicked anyway. */
		@Nullable Supplier<Component> disabledReason;
		float hover;
		/** Stagger-in progress, 0..1, set by the section. */
		float appear = 1.0F;
		final Anim.Tween shake = new Anim.Tween(420L);

		/** Whether to hold back the tooltip for now (so it doesn't cover an animation). */
		boolean hideTooltip() {
			return false;
		}

		/** A tooltip the node makes up itself when it has none of its own. */
		@Nullable Component autoTooltip() {
			return null;
		}

		boolean on() {
			return this.enabled.getAsBoolean();
		}

		boolean contains(double lx, double ly) {
			return lx >= 0 && ly >= 0 && lx < this.w && ly < this.h;
		}

		final void render(Ctx c, int ox, int oy) {
			if (this.appear <= 0.0F) {
				return;
			}
			int slide = Math.round((1.0F - Anim.easeOutCubic(this.appear)) * 8.0F);
			int jiggle = Math.round(Anim.shake(this.shake.t()) * 3.0F);
			int ax = ox + this.x + jiggle;
			int ay = oy + this.y + slide;
			boolean inside = c.mouseInside && c.mx >= ax && c.my >= ay && c.mx < ax + this.w && c.my < ay + this.h;
			boolean hot = inside && this.on();
			this.hover = Anim.approach(this.hover, hot ? 1.0F : 0.0F, 16.0F);
			float saved = c.alpha;
			c.alpha = saved * Mth.clamp(this.appear * 1.5F, 0.0F, 1.0F);
			this.draw(c, ax, ay, hot);
			c.alpha = saved;
			if (inside) {
				Component tip = !this.on() && this.disabledReason != null ? this.disabledReason.get()
						: this.tooltip != null ? this.tooltip.get() : this.autoTooltip();
				if (tip != null && !this.hideTooltip()) {
					UiDraw.tooltip(c.g, c.font, tip, c.mx, c.my);
				}
				if (this.on() && this.clickable()) {
					c.g.requestCursor(CursorTypes.POINTING_HAND);
				}
			}
		}

		boolean clickable() {
			return false;
		}

		abstract void draw(Ctx c, int ax, int ay, boolean hot);

		/** A click inside the node (local coordinates). Disabled nodes shake and say why. */
		final boolean click(double lx, double ly, int button, boolean doubleClick) {
			if (!this.on()) {
				if (this.clickable()) {
					this.shake.restart();
					if (this.disabledReason != null) {
						refusals.refused(this.disabledReason.get());
					}
				}
				return this.clickable();
			}
			return this.mouseClicked(lx, ly, button, doubleClick);
		}

		boolean mouseClicked(double lx, double ly, int button, boolean doubleClick) {
			return false;
		}

		boolean mouseDragged(double lx, double ly, double dx, double dy) {
			return false;
		}

		void mouseReleased() {
		}

		boolean mouseScrolled(double amount) {
			return false;
		}
	}

	// ------------------------------------------------------------------ text

	static final class Label extends Node {
		private final Supplier<Component> text;
		private final int color;
		private final boolean heading;

		Label(Supplier<Component> text, int color, boolean heading) {
			this.text = text;
			this.color = color;
			this.heading = heading;
		}

		static Label heading(Component text) {
			return new Label(() -> text, ModernTheme.TEXT_MUTED, true);
		}

		static Label muted(Supplier<Component> text) {
			return new Label(text, ModernTheme.TEXT_DIM, false);
		}

		@Override
		void draw(Ctx c, int ax, int ay, boolean hot) {
			Component t = this.text.get();
			if (this.heading) {
				String s = t.getString().toUpperCase(java.util.Locale.ROOT);
				c.g.text(c.font, c.font.plainSubstrByWidth(s, this.w), ax, ay + 2, c.c(this.color), false);
				int lineX = ax + Math.min(this.w, c.font.width(s) + 6);
				if (lineX < ax + this.w) {
					c.g.fill(lineX, ay + 6, ax + this.w, ay + 7, c.c(ModernTheme.BORDER));
				}
			} else {
				c.g.textWithWordWrap(c.font, t, ax, ay + 1, this.w, c.c(this.color), false);
			}
		}
	}

	/** Lines needed to wrap a text into a width (for sizing muted labels). */
	static int wrappedHeight(Font font, Component text, int width) {
		return Math.max(1, font.split(text, width).size()) * 9 + 2;
	}

	// ------------------------------------------------------------------ button

	enum Style { NORMAL, PRIMARY, GHOST, DANGER }

	static final class Button extends Node {
		private final Supplier<Component> label;
		private final Runnable action;
		Style style = Style.NORMAL;
		BooleanSupplier selected = () -> false;
		/** A part colour dot before the label, or 0. */
		int dot;
		private final Anim.Tween press = new Anim.Tween(420L);
		/** A short red warning flash (e.g. a move button that hit its limit). */
		final Anim.Tween warn = new Anim.Tween(700L);
		private float rippleX;
		private float rippleY;

		Button(Supplier<Component> label, Runnable action) {
			this.label = label;
			this.action = action;
		}

		Button(Component label, Runnable action) {
			this(() -> label, action);
		}

		/** The full label while it is cut short on screen, else null. */
		private @Nullable Component cutLabel;

		@Override
		@Nullable Component autoTooltip() {
			return this.cutLabel;
		}

		Button style(Style style) {
			this.style = style;
			return this;
		}

		/** No tooltip while the red limit flash plays, so the flash stays visible. */
		@Override
		boolean hideTooltip() {
			return this.warn.running();
		}

		Button tip(Component tip) {
			this.tooltip = () -> tip;
			return this;
		}

		Button when(BooleanSupplier enabled, Supplier<Component> reason) {
			this.enabled = enabled;
			this.disabledReason = reason;
			return this;
		}

		@Override
		boolean clickable() {
			return true;
		}

		@Override
		void draw(Ctx c, int ax, int ay, boolean hot) {
			GuiGraphicsExtractor g = c.g;
			boolean on = this.on();
			float p = this.press.t();
			// Press: squash by a pixel, then spring back. Hover: lift by a pixel.
			int squash = p < 1.0F ? Math.round((float) Math.sin(p * Math.PI) * 1.2F) : 0;
			int lift = Math.round(this.hover);
			int x0 = ax + squash;
			int y0 = ay - lift + squash;
			int x1 = ax + this.w - squash;
			int y1 = ay + this.h - lift - squash;
			int r = Math.min(4, this.h / 3);
			boolean sel = this.selected.getAsBoolean();
			if (on && this.hover > 0.01F && this.style != Style.GHOST) {
				ModernTheme.shadow(g, x0, y0, x1, y1, r, 0.5F * this.hover * c.alpha);
			}
			switch (this.style) {
				case PRIMARY -> {
					if (on) {
						ModernTheme.roundRect(g, x0, y0, x1, y1, r, c.c(ModernTheme.ACCENT));
						ModernTheme.accentBar(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, c.alpha * (0.85F + 0.15F * this.hover));
						g.fill(x0 + r, y0 + 1, x1 - r, y0 + 2, c.c(0x40FFFFFF));
					} else {
						ModernTheme.surface(g, x0, y0, x1, y1, r, c.c(0xFF1A1E27), c.c(0x14FFFFFF));
					}
				}
				case GHOST -> {
					int bg = sel ? ModernTheme.ACCENT_SOFT : ModernTheme.alpha(0x18FFFFFF, this.hover);
					ModernTheme.roundRect(g, x0, y0, x1, y1, r, c.c(bg));
					if (sel) {
						ModernTheme.roundOutline(g, x0, y0, x1, y1, r, c.c(ModernTheme.alpha(ModernTheme.ACCENT, 0.6F)));
					}
				}
				case DANGER -> ModernTheme.surface(g, x0, y0, x1, y1, r,
						c.c(ModernTheme.mix(0xFF3A1E24, 0xFF552630, this.hover)), c.c(ModernTheme.alpha(ModernTheme.DANGER, 0.4F + 0.4F * this.hover)));
				default -> {
					int bg = !on ? 0xFF181C24 : sel ? ModernTheme.mix(0xFF2C3766, 0xFF36438A, this.hover)
							: ModernTheme.mix(ModernTheme.SURFACE_HI, ModernTheme.SURFACE_HOT, this.hover);
					int border = sel ? ModernTheme.alpha(ModernTheme.ACCENT, 0.8F)
							: ModernTheme.mix(ModernTheme.BORDER, ModernTheme.alpha(ModernTheme.ACCENT, 0.55F), this.hover);
					ModernTheme.roundRect(g, x0, y0, x1, y1, r, c.c(bg));
					if (on) {
						g.fill(x0 + r, y0 + 1, x1 - r, y0 + 2, c.c(ModernTheme.alpha(ModernTheme.HIGHLIGHT, 0.7F + this.hover)));
					}
					ModernTheme.roundOutline(g, x0, y0, x1, y1, r, c.c(on ? border : 0x10FFFFFF));
				}
			}
			// Ripple from the click point, clipped to the button.
			if (p < 1.0F && on) {
				g.enableScissor(x0 + 1, y0 + 1, x1 - 1, y1 - 1);
				float e = Anim.easeOutCubic(p);
				int radius = Math.round(e * Math.max(this.w, this.h));
				int cx = x0 + Math.round(this.rippleX);
				int cy = y0 + Math.round(this.rippleY);
				ModernTheme.roundRect(g, cx - radius, cy - radius, cx + radius, cy + radius, 8,
						c.c(ModernTheme.alpha(0x50FFFFFF, 1.0F - e)));
				g.disableScissor();
			}
			float wp = this.warn.t();
			if (wp < 1.0F) {
				ModernTheme.roundRect(g, x0, y0, x1, y1, r, c.c(ModernTheme.alpha(0xB0F04848, 1.0F - Anim.easeOutCubic(wp))));
			}
			Component text = this.label.get();
			int color = !on ? ModernTheme.TEXT_DIM : this.style == Style.PRIMARY ? 0xFFFFFFFF
					: sel ? 0xFFFFFFFF : ModernTheme.mix(ModernTheme.TEXT, 0xFFFFFFFF, this.hover);
			int dotW = this.dot != 0 ? 8 : 0;
			String s = text.getString();
			int room = Math.max(0, this.w - 6 - dotW);
			this.cutLabel = null;
			if (c.font.width(s) > room) {
				// Too long: cut with an ellipsis, and show the whole label as a tooltip unless there is one.
				s = c.font.plainSubstrByWidth(s, Math.max(0, room - c.font.width("…"))) + "…";
				this.cutLabel = text;
			}
			int tw = c.font.width(s) + dotW;
			int tx = x0 + (x1 - x0 - tw) / 2;
			int ty = y0 + (y1 - y0 - 8) / 2;
			if (this.dot != 0) {
				ModernTheme.roundRect(g, tx, ty + 1, tx + 5, ty + 6, 2, c.c(on ? this.dot : ModernTheme.TEXT_DIM));
			}
			g.text(c.font, s, tx + dotW, ty, c.c(color), false);
		}

		@Override
		boolean mouseClicked(double lx, double ly, int button, boolean doubleClick) {
			if (button != InputConstants.MOUSE_BUTTON_LEFT) {
				return false;
			}
			this.rippleX = (float) lx;
			this.rippleY = (float) ly;
			this.press.restart();
			EditorSession.playClick();
			this.action.run();
			return true;
		}
	}

	// ------------------------------------------------------------------ switch

	static final class Switch extends Node {
		private final Component label;
		private final BooleanSupplier getter;
		private final Consumer<Boolean> setter;
		private final Anim.Spring knob;

		Switch(Component label, BooleanSupplier getter, Consumer<Boolean> setter) {
			this.label = label;
			this.getter = getter;
			this.setter = setter;
			this.knob = Anim.Spring.bouncy(getter.getAsBoolean() ? 1.0F : 0.0F);
		}

		/** The full label while it is cut short on screen, else null. */
		private @Nullable Component cutLabel;

		@Override
		@Nullable Component autoTooltip() {
			return this.cutLabel;
		}

		Switch tip(Supplier<Component> tip) {
			this.tooltip = tip;
			return this;
		}

		Switch when(BooleanSupplier enabled, Supplier<Component> reason) {
			this.enabled = enabled;
			this.disabledReason = reason;
			return this;
		}

		@Override
		boolean clickable() {
			return true;
		}

		@Override
		void draw(Ctx c, int ax, int ay, boolean hot) {
			GuiGraphicsExtractor g = c.g;
			boolean on = this.on();
			boolean value = this.getter.getAsBoolean();
			this.knob.target = value ? 1.0F : 0.0F;
			float t = Mth.clamp(this.knob.update(), -0.15F, 1.15F);
			if (this.hover > 0.01F) {
				ModernTheme.roundRect(g, ax - 3, ay, ax + this.w + 3, ay + this.h, 4, c.c(ModernTheme.alpha(0x10FFFFFF, this.hover)));
			}
			int tw = 22;
			int th = 12;
			int tx = ax + this.w - tw;
			int ty = ay + (this.h - th) / 2;
			int off = ModernTheme.mix(0xFF2A3140, 0xFF3A4356, this.hover);
			int track = on ? ModernTheme.mix(off, ModernTheme.ACCENT, Mth.clamp(t, 0.0F, 1.0F)) : 0xFF1D2129;
			ModernTheme.roundRect(g, tx, ty, tx + tw, ty + th, 6, c.c(track));
			if (on && value) {
				ModernTheme.roundOutline(g, tx - 1, ty - 1, tx + tw + 1, ty + th + 1, 7, c.c(ModernTheme.alpha(ModernTheme.ACCENT, 0.25F)));
			}
			float kx = tx + 6 + t * (tw - 12);
			ModernTheme.circle(g, kx, ty + 6, 4.5F, c.c(on ? 0xFFFFFFFF : 0xFF4A5262));
			int color = !on ? ModernTheme.TEXT_DIM : ModernTheme.mix(ModernTheme.TEXT, 0xFFFFFFFF, this.hover);
			String s = this.label.getString();
			int room = this.w - tw - 6;
			this.cutLabel = null;
			if (c.font.width(s) > room) {
				s = c.font.plainSubstrByWidth(s, Math.max(0, room - c.font.width("…"))) + "…";
				this.cutLabel = this.label;
			}
			g.text(c.font, s, ax, ay + (this.h - 8) / 2, c.c(color), false);
			if (!on && this.disabledReason != null) {
				ModernTheme.padlock(g, tx - 10, ty + 1, c.c(ModernTheme.TEXT_DIM));
			}
		}

		@Override
		boolean mouseClicked(double lx, double ly, int button, boolean doubleClick) {
			if (button != InputConstants.MOUSE_BUTTON_LEFT) {
				return false;
			}
			EditorSession.playClick();
			this.setter.accept(!this.getter.getAsBoolean());
			return true;
		}
	}

	// ------------------------------------------------------------------ slider

	/** An angle slider: label and value pill on top, track below. Click the pill to type a value. */
	static final class Slider extends Node {
		private final Component label;
		final float min;
		final float max;
		private final DoubleSupplier getter;
		private final DoubleConsumer setter;
		private final Runnable onBegin;
		private final Consumer<Slider> onType;
		int color = ModernTheme.ACCENT;
		private float shown = Float.NaN;
		private final Anim.Spring fill = Anim.Spring.ui(0.0F);
		private boolean dragging;
		private long lastScroll;

		Slider(Component label, float min, float max, DoubleSupplier getter, DoubleConsumer setter, Runnable onBegin, Consumer<Slider> onType) {
			this.label = label;
			this.min = min;
			this.max = max;
			this.getter = getter;
			this.setter = setter;
			this.onBegin = onBegin;
			this.onType = onType;
		}

		/** The model value mapped into this slider's range (stand yaw is [-180, 180) but shown as [0, 360)). */
		float value() {
			float v = (float) this.getter.getAsDouble();
			while (v < this.min) v += 360.0F;
			while (v > this.max) v -= 360.0F;
			return v;
		}

		Component label() {
			return this.label;
		}

		/** The full label while it is cut short on screen, else null. */
		private @Nullable Component cutLabel;

		@Override
		@Nullable Component autoTooltip() {
			return this.cutLabel;
		}

		/** The value pill, in local coordinates: x, y, w, h. */
		int[] pill() {
			return new int[]{this.w - 38, 0, 38, 12};
		}

		@Override
		boolean clickable() {
			return true;
		}

		@Override
		void draw(Ctx c, int ax, int ay, boolean hot) {
			GuiGraphicsExtractor g = c.g;
			float v = this.value();
			if (Float.isNaN(this.shown)) {
				this.shown = v;
				this.fill.snap((v - this.min) / (this.max - this.min));
			}
			// The number counts towards new values; the fill follows with a spring.
			this.shown = this.dragging ? v : Anim.approach(this.shown, v, 14.0F);
			this.fill.target = (v - this.min) / (this.max - this.min);
			if (this.dragging) {
				this.fill.snap(this.fill.target);
			}
			float f = Mth.clamp(this.fill.update(), 0.0F, 1.0F);

			String text = this.label.getString();
			int room = this.w - 38 - 6;
			this.cutLabel = null;
			if (c.font.width(text) > room) {
				text = c.font.plainSubstrByWidth(text, Math.max(0, room - c.font.width("…"))) + "…";
				this.cutLabel = this.label;
			}
			g.text(c.font, text, ax, ay + 2, c.c(ModernTheme.TEXT_MUTED), false);
			int[] pill = this.pill();
			boolean pillHot = hot && c.mx >= ax + pill[0] && c.my < ay + pill[3];
			ModernTheme.roundRect(g, ax + pill[0], ay + pill[1], ax + pill[0] + pill[2], ay + pill[1] + pill[3], 4,
					c.c(pillHot ? ModernTheme.SURFACE_HOT : ModernTheme.SURFACE_HI));
			if (pillHot) {
				ModernTheme.roundOutline(g, ax + pill[0], ay + pill[1], ax + pill[0] + pill[2], ay + pill[1] + pill[3], 4,
						c.c(ModernTheme.alpha(ModernTheme.ACCENT, 0.7F)));
			}
			String number = Math.round(this.shown) + "°";
			g.text(c.font, number, ax + pill[0] + (pill[2] - c.font.width(number)) / 2, ay + 2, c.c(ModernTheme.TEXT), false);

			int trackY = ay + 18;
			int x0 = ax + 4;
			int x1 = ax + this.w - 4;
			int knobX = x0 + Math.round(f * (x1 - x0));
			ModernTheme.roundRect(g, x0, trackY, x1, trackY + 3, 1, c.c(0x26FFFFFF));
			// Fill from the zero point (centre for ±180° ranges) to the knob, in the part colour.
			float zero = Mth.clamp((0.0F - this.min) / (this.max - this.min), 0.0F, 1.0F);
			int zx = x0 + Math.round(zero * (x1 - x0));
			int fa = Math.min(zx, knobX);
			int fb = Math.max(zx, knobX);
			if (fb > fa) {
				g.fill(fa, trackY, fb, trackY + 3, c.c(this.color));
			}
			float knob = 3.5F + 1.5F * Math.max(this.hover, this.dragging ? 1.0F : 0.0F);
			if (this.dragging) {
				ModernTheme.circle(g, knobX, trackY + 1.5F, knob + 3.0F, c.c(ModernTheme.alpha(this.color, 0.25F)));
			}
			ModernTheme.circle(g, knobX, trackY + 1.5F, knob, c.c(0xFFFFFFFF));
			ModernTheme.circle(g, knobX, trackY + 1.5F, Math.max(1.0F, knob - 2.0F), c.c(this.color));
		}

		private void setFromMouse(double lx) {
			float t = Mth.clamp((float) ((lx - 4) / Math.max(1, this.w - 8)), 0.0F, 1.0F);
			float raw = this.min + t * (this.max - this.min);
			float step = Minecraft.getInstance().hasShiftDown() ? 15.0F : 1.0F;
			this.setter.accept(Mth.clamp(Math.round(raw / step) * step, this.min, this.max));
		}

		@Override
		boolean mouseClicked(double lx, double ly, int button, boolean doubleClick) {
			if (button != InputConstants.MOUSE_BUTTON_LEFT) {
				return false;
			}
			int[] pill = this.pill();
			if (ly < pill[3] + 2 && lx >= pill[0]) {
				this.onType.accept(this);
				return true;
			}
			if (ly >= 12) {
				if (doubleClick) {
					this.onType.accept(this);
					return true;
				}
				this.onBegin.run();
				this.dragging = true;
				this.setFromMouse(lx);
				return true;
			}
			return false;
		}

		@Override
		boolean mouseDragged(double lx, double ly, double dx, double dy) {
			if (this.dragging) {
				this.setFromMouse(lx);
				return true;
			}
			return false;
		}

		@Override
		void mouseReleased() {
			this.dragging = false;
		}

		@Override
		boolean mouseScrolled(double amount) {
			long now = Anim.millis();
			if (now - this.lastScroll > 700L) {
				this.onBegin.run(); // one undo step per burst of scrolling
			}
			this.lastScroll = now;
			float step = Minecraft.getInstance().hasShiftDown() ? 15.0F : 1.0F;
			float next = Mth.clamp(this.value() + (float) Math.signum(amount) * step, this.min, this.max);
			this.setter.accept(next);
			return true;
		}
	}

	// ------------------------------------------------------------------ part chips

	/** Six body-part chips (3 × 2); the selection highlight slides between them. */
	static final class PartChips extends Node {
		private static final Part[] ORDER = {Part.HEAD, Part.LEFT_ARM, Part.RIGHT_ARM, Part.BODY, Part.LEFT_LEG, Part.RIGHT_LEG};
		private final Supplier<Part> selected;
		private final Consumer<Part> select;
		private final Anim.Spring hx = Anim.Spring.ui(0.0F);
		private final Anim.Spring hy = Anim.Spring.ui(0.0F);
		private boolean placed;
		private final float[] chipHover = new float[6];

		PartChips(Supplier<Part> selected, Consumer<Part> select) {
			this.selected = selected;
			this.select = select;
		}

		static int height() {
			return 2 * 16 + 3;
		}

		private int chipW() {
			return (this.w - 2 * 3) / 3;
		}

		@Override
		boolean clickable() {
			return true;
		}

		@Override
		void draw(Ctx c, int ax, int ay, boolean hot) {
			GuiGraphicsExtractor g = c.g;
			int cw = this.chipW();
			int ch = 16;
			Part sel = this.selected.get();
			int selIndex = 0;
			for (int i = 0; i < ORDER.length; i++) {
				if (ORDER[i] == sel) {
					selIndex = i;
				}
			}
			this.hx.target = (selIndex % 3) * (cw + 3);
			this.hy.target = (selIndex / 3) * (ch + 3);
			if (!this.placed) {
				this.hx.snap(this.hx.target);
				this.hy.snap(this.hy.target);
				this.placed = true;
			}
			float sx = this.hx.update();
			float sy = this.hy.update();
			for (int i = 0; i < ORDER.length; i++) {
				int cx = ax + (i % 3) * (cw + 3);
				int cy = ay + (i / 3) * (ch + 3);
				boolean chipHot = hot && c.mx >= cx && c.mx < cx + cw && c.my >= cy && c.my < cy + ch;
				this.chipHover[i] = Anim.approach(this.chipHover[i], chipHot ? 1.0F : 0.0F, 16.0F);
				ModernTheme.roundRect(g, cx, cy, cx + cw, cy + ch, 4,
						c.c(ModernTheme.mix(ModernTheme.SURFACE, ModernTheme.SURFACE_HI, this.chipHover[i])));
			}
			// The sliding highlight, tinted with the selected part's colour.
			int color = ModernTheme.partColor(sel);
			int hx0 = ax + Math.round(sx);
			int hy0 = ay + Math.round(sy);
			ModernTheme.roundRect(g, hx0, hy0, hx0 + cw, hy0 + ch, 4, c.c(ModernTheme.mix(0xFF1B202B, color, 0.28F)));
			ModernTheme.roundOutline(g, hx0, hy0, hx0 + cw, hy0 + ch, 4, c.c(ModernTheme.alpha(color, 0.9F)));
			for (int i = 0; i < ORDER.length; i++) {
				int cx = ax + (i % 3) * (cw + 3);
				int cy = ay + (i / 3) * (ch + 3);
				Part part = ORDER[i];
				int dot = ModernTheme.partColor(part);
				Component name = Component.translatable("gui.aeternum-armoreditor.part." + part.key);
				String s = c.font.plainSubstrByWidth(name.getString(), cw - 14);
				int tw = c.font.width(s) + 8;
				int tx = cx + (cw - tw) / 2;
				ModernTheme.roundRect(g, tx, cy + 5, tx + 5, cy + 10, 2, c.c(dot));
				g.text(c.font, s, tx + 8, cy + 4, c.c(part == sel ? 0xFFFFFFFF : ModernTheme.TEXT_MUTED), false);
			}
		}

		@Override
		boolean mouseClicked(double lx, double ly, int button, boolean doubleClick) {
			int cw = this.chipW();
			int col = (int) (lx / (cw + 3));
			int row = (int) (ly / 19);
			if (col < 0 || col > 2 || row < 0 || row > 1) {
				return false;
			}
			Part part = ORDER[row * 3 + col];
			if (part != this.selected.get()) {
				EditorSession.playClick();
				this.select.accept(part);
			}
			return true;
		}
	}

	// ------------------------------------------------------------------ custom

	interface Drawer {
		void draw(Ctx c, int ax, int ay, int w, int h, boolean hot, float hover);
	}

	interface Clicker {
		boolean click(double lx, double ly, int button, boolean doubleClick);
	}

	/** A node drawn and clicked by lambdas, for one-off pieces (readouts, slots, the compass…). */
	static final class Custom extends Node {
		private final Drawer drawer;
		private final @Nullable Clicker clicker;

		Custom(Drawer drawer, @Nullable Clicker clicker) {
			this.drawer = drawer;
			this.clicker = clicker;
		}

		@Override
		boolean clickable() {
			return this.clicker != null;
		}

		@Override
		void draw(Ctx c, int ax, int ay, boolean hot) {
			this.drawer.draw(c, ax, ay, this.w, this.h, hot, this.hover);
		}

		@Override
		boolean mouseClicked(double lx, double ly, int button, boolean doubleClick) {
			return this.clicker != null && this.clicker.click(lx, ly, button, doubleClick);
		}
	}

	// ------------------------------------------------------------------ sections

	/** One sidebar section: nodes stacked top to bottom, scrolled smoothly. */
	static final class Section {
		final List<Node> nodes = new ArrayList<>();
		final int width;
		int contentHeight;
		float scroll;
		float scrollTarget;
		long lastScrollActivity;
		private int cursorY;
		/** When the section was shown, for the stagger-in. */
		long shownAt;

		Section(int width) {
			this.width = width;
		}

		/** Adds a full-width node of the given height. */
		<T extends Node> T add(T node, int height) {
			node.x = 0;
			node.y = this.cursorY;
			node.w = this.width;
			node.h = height;
			this.nodes.add(node);
			this.cursorY += height + 4;
			this.contentHeight = this.cursorY;
			return node;
		}

		/** Adds nodes side by side in one row, sharing the width (weights 1 each). */
		void row(int height, Node... nodes) {
			int gap = 4;
			int each = (this.width - gap * (nodes.length - 1)) / nodes.length;
			int x = 0;
			for (int i = 0; i < nodes.length; i++) {
				Node node = nodes[i];
				node.x = x;
				node.y = this.cursorY;
				node.w = i == nodes.length - 1 ? this.width - x : each;
				node.h = height;
				this.nodes.add(node);
				x += each + gap;
			}
			this.cursorY += height + 4;
			this.contentHeight = this.cursorY;
		}

		/** Places a node at an exact spot in the current row without moving down (see {@link #advance}). */
		<T extends Node> T place(T node, int x, int dy, int w, int h) {
			node.x = x;
			node.y = this.cursorY + dy;
			node.w = w;
			node.h = h;
			this.nodes.add(node);
			return node;
		}

		void advance(int height) {
			this.cursorY += height + 4;
			this.contentHeight = this.cursorY;
		}

		int cursor() {
			return this.cursorY;
		}

		void heading(Component text) {
			if (this.cursorY > 0) {
				this.cursorY += 4;
			}
			this.add(Label.heading(text), 11);
		}

		void gap(int pixels) {
			this.cursorY += pixels;
			this.contentHeight = this.cursorY;
		}

		float maxScroll(int viewHeight) {
			return Math.max(0, this.contentHeight - viewHeight);
		}

		void scrollBy(double amount, int viewHeight) {
			this.scrollTarget = Mth.clamp(this.scrollTarget - (float) amount * 28.0F, 0.0F, this.maxScroll(viewHeight));
			this.lastScrollActivity = Anim.millis();
		}

		/** Eases the scroll and the stagger-in. */
		void animate(int viewHeight) {
			this.scrollTarget = Mth.clamp(this.scrollTarget, 0.0F, this.maxScroll(viewHeight));
			this.scroll = Anim.approach(this.scroll, this.scrollTarget, 14.0F);
			long age = Anim.millis() - this.shownAt;
			for (int i = 0; i < this.nodes.size(); i++) {
				Node node = this.nodes.get(i);
				node.appear = Anim.enabled() ? Mth.clamp((age - i * 30L) / 220.0F, 0.0F, 1.0F) : 1.0F;
			}
		}

		@Nullable Node nodeAt(double lx, double ly) {
			for (Node node : this.nodes) {
				if (node.appear > 0.5F && node.contains(lx - node.x, ly - node.y)) {
					return node;
				}
			}
			return null;
		}
	}

	private Ui() {
	}
}
