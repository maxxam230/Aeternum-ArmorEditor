package io.github.maxxam230.aeternum_armoreditor.client.screen.modern;

import io.github.maxxam230.aeternum_armoreditor.StandState.Part;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** Colours and drawing primitives of the modern style: dark glass, soft shadows, rounded corners. */
public final class ModernTheme {
	// Surfaces, darkest to lightest.
	public static final int SCRIM = 0x8C05070C;
	public static final int GLASS = 0xEB121620;
	public static final int SURFACE = 0xFF1B202B;
	public static final int SURFACE_HI = 0xFF252C3A;
	public static final int SURFACE_HOT = 0xFF2E3648;
	public static final int WELL = 0xFF0D1017;
	public static final int BORDER = 0x1FFFFFFF;
	public static final int BORDER_STRONG = 0x38FFFFFF;
	public static final int HIGHLIGHT = 0x14FFFFFF;

	// Text.
	public static final int TEXT = 0xFFE9EDF4;
	public static final int TEXT_MUTED = 0xFF98A2B3;
	public static final int TEXT_DIM = 0xFF5F6878;

	// Accents.
	public static final int ACCENT = 0xFF7C93FF;
	public static final int ACCENT_2 = 0xFFB68CFF;
	public static final int ACCENT_SOFT = 0x337C93FF;
	public static final int SUCCESS = 0xFF4ADE80;
	public static final int WARNING = 0xFFFBBF24;
	public static final int DANGER = 0xFFF87171;

	/** Each body part has its own colour, used for chips, glow lines and joint dots. */
	public static int partColor(Part part) {
		return switch (part) {
			case HEAD -> 0xFFFFC857;
			case BODY -> 0xFF7C93FF;
			case LEFT_ARM -> 0xFF4ADE80;
			case RIGHT_ARM -> 0xFFF472B6;
			case LEFT_LEG -> 0xFF38BDF8;
			case RIGHT_LEG -> 0xFFFB923C;
		};
	}

	// ------------------------------------------------------------------ colour maths

	/** Multiplies a colour's alpha by {@code alpha} (0..1). */
	public static int alpha(int color, float alpha) {
		int a = Mth.clamp(Math.round(ARGB.alpha(color) * alpha), 0, 255);
		return (a << 24) | (color & 0xFFFFFF);
	}

	public static int mix(int from, int to, float t) {
		t = Mth.clamp(t, 0.0F, 1.0F);
		return ARGB.color(
				Math.round(Mth.lerp(t, ARGB.alpha(from), ARGB.alpha(to))),
				Math.round(Mth.lerp(t, ARGB.red(from), ARGB.red(to))),
				Math.round(Mth.lerp(t, ARGB.green(from), ARGB.green(to))),
				Math.round(Mth.lerp(t, ARGB.blue(from), ARGB.blue(to))));
	}

	// ------------------------------------------------------------------ shapes

	/** Per-row inset of a rounded corner of radius r (row 0 is the outermost). */
	private static final int[][] CORNERS = new int[9][];

	static {
		for (int r = 0; r < CORNERS.length; r++) {
			CORNERS[r] = new int[r];
			for (int i = 0; i < r; i++) {
				CORNERS[r][i] = (int) Math.ceil(r - Math.sqrt(r * r - (double) (r - i) * (r - i)) - 0.15);
			}
		}
	}

	/** A filled rectangle with rounded corners. */
	public static void roundRect(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int radius, int color) {
		if (x1 <= x0 || y1 <= y0 || ARGB.alpha(color) == 0) {
			return;
		}
		int r = Math.min(radius, Math.min((x1 - x0) / 2, (y1 - y0) / 2));
		r = Mth.clamp(r, 0, CORNERS.length - 1);
		int[] inset = CORNERS[r];
		for (int i = 0; i < r; i++) {
			g.fill(x0 + inset[i], y0 + i, x1 - inset[i], y0 + i + 1, color);
			g.fill(x0 + inset[i], y1 - i - 1, x1 - inset[i], y1 - i, color);
		}
		g.fill(x0, y0 + r, x1, y1 - r, color);
	}

	/** A 1px rounded outline. */
	public static void roundOutline(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int radius, int color) {
		if (x1 - x0 < 2 || y1 - y0 < 2 || ARGB.alpha(color) == 0) {
			return;
		}
		int r = Mth.clamp(Math.min(radius, Math.min((x1 - x0) / 2, (y1 - y0) / 2)), 0, CORNERS.length - 1);
		int[] inset = CORNERS[r];
		g.fill(x0 + (r > 0 ? inset[0] : 0), y0, x1 - (r > 0 ? inset[0] : 0), y0 + 1, color);
		g.fill(x0 + (r > 0 ? inset[0] : 0), y1 - 1, x1 - (r > 0 ? inset[0] : 0), y1, color);
		g.fill(x0, y0 + r, x0 + 1, y1 - r, color);
		g.fill(x1 - 1, y0 + r, x1, y1 - r, color);
		for (int i = 1; i < r; i++) {
			// The curve between rows: one pixel on each side per row.
			int prev = inset[i - 1];
			int cur = inset[i];
			int len = Math.max(1, prev - cur);
			g.fill(x0 + cur, y0 + i, x0 + cur + len, y0 + i + 1, color);
			g.fill(x1 - cur - len, y0 + i, x1 - cur, y0 + i + 1, color);
			g.fill(x0 + cur, y1 - i - 1, x0 + cur + len, y1 - i, color);
			g.fill(x1 - cur - len, y1 - i - 1, x1 - cur, y1 - i, color);
		}
	}

	/** A soft drop shadow: a few translucent rounded layers, slightly lower than the box. */
	public static void shadow(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int radius, float strength) {
		if (strength <= 0.01F) {
			return;
		}
		for (int i = 4; i >= 1; i--) {
			int a = Math.round((0x16 - i * 3) * strength);
			roundRect(g, x0 - i, y0 - i + 2, x1 + i, y1 + i + 2, radius + i, a << 24);
		}
	}

	/** A floating glass panel: shadow, translucent body, a faint top highlight and a hairline border. */
	public static void glassPanel(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int radius, float alpha) {
		shadow(g, x0, y0, x1, y1, radius, alpha);
		roundRect(g, x0, y0, x1, y1, radius, alpha(GLASS, alpha));
		g.fill(x0 + radius, y0 + 1, x1 - radius, y0 + 2, alpha(HIGHLIGHT, alpha));
		roundOutline(g, x0, y0, x1, y1, radius, alpha(BORDER, alpha));
	}

	/** A raised card or button body. */
	public static void surface(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int radius, int color, int border) {
		roundRect(g, x0, y0, x1, y1, radius, color);
		roundOutline(g, x0, y0, x1, y1, radius, border);
	}

	/** A sunken well (inputs, slots, the viewport). */
	public static void well(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int radius) {
		roundRect(g, x0, y0, x1, y1, radius, WELL);
		g.fill(x0 + radius, y0, x1 - radius, y0 + 1, 0x40000000);
		roundOutline(g, x0, y0, x1, y1, radius, BORDER);
	}

	/** A horizontal gradient, drawn in vertical strips. */
	public static void gradientH(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int left, int right) {
		int w = x1 - x0;
		if (w <= 0) {
			return;
		}
		int strips = Math.min(w, 24);
		for (int i = 0; i < strips; i++) {
			int sx0 = x0 + w * i / strips;
			int sx1 = x0 + w * (i + 1) / strips;
			g.fill(sx0, y0, sx1, y1, mix(left, right, (i + 0.5F) / strips));
		}
	}

	/** The accent gradient (blue → violet) in a rounded bar. */
	public static void accentBar(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float alpha) {
		if (x1 - x0 < 2) {
			return;
		}
		int r = Math.min(2, (y1 - y0) / 2);
		gradientH(g, x0 + r, y0, x1 - r, y1, alpha(ACCENT, alpha), alpha(ACCENT_2, alpha));
		g.fill(x0, y0 + r, x0 + r, y1 - r, alpha(ACCENT, alpha));
		g.fill(x1 - r, y0 + r, x1, y1 - r, alpha(ACCENT_2, alpha));
		if (r > 0) {
			g.fill(x0 + 1, y0 + 1, x0 + r, y1 - 1, alpha(ACCENT, alpha));
			g.fill(x1 - r, y0 + 1, x1 - 1, y1 - 1, alpha(ACCENT_2, alpha));
		}
	}

	/** A filled circle (for knobs and joint dots). */
	public static void circle(GuiGraphicsExtractor g, float cx, float cy, float radius, int color) {
		int r = Math.max(1, Math.round(radius));
		int x = Math.round(cx);
		int y = Math.round(cy);
		roundRect(g, x - r, y - r, x + r, y + r, r, color);
	}

	/** A small padlock icon, 7×9. */
	public static void padlock(GuiGraphicsExtractor g, int x, int y, int color) {
		g.fill(x + 1, y, x + 6, y + 1, color);
		g.fill(x + 1, y + 1, x + 2, y + 4, color);
		g.fill(x + 5, y + 1, x + 6, y + 4, color);
		g.fill(x, y + 4, x + 7, y + 9, color);
		g.fill(x + 3, y + 6, x + 4, y + 8, 0xC0000000);
	}

	/** A tiny padlock icon, 5×7, for the corner of a slot. */
	public static void padlockSmall(GuiGraphicsExtractor g, int x, int y, int color) {
		g.fill(x + 1, y, x + 4, y + 1, color);
		g.fill(x, y + 1, x + 1, y + 3, color);
		g.fill(x + 4, y + 1, x + 5, y + 3, color);
		g.fill(x, y + 3, x + 5, y + 7, color);
		g.fill(x + 2, y + 4, x + 3, y + 6, 0xC0000000);
	}

	private ModernTheme() {
	}
}
