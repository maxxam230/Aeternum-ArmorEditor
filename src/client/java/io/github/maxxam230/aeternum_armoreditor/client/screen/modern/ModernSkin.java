package io.github.maxxam230.aeternum_armoreditor.client.screen.modern;

import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Re-skins vanilla buttons, sliders and text fields on this mod's screens when the modern style is
 * chosen (see the client mixins). Screens opt in with {@link Themed}; other screens stay vanilla.
 */
public final class ModernSkin {
	/** Marker for this mod's screens that follow the editor style. */
	public interface Themed {
	}

	private static final Map<Object, float[]> HOVER = new WeakHashMap<>();

	/** Whether vanilla widgets drawn right now should use the modern look. */
	public static boolean active() {
		return ClientConfig.get().modern() && Minecraft.getInstance().gui.screen() instanceof Themed;
	}

	/** Smoothed 0..1 hover amount per widget. */
	public static float hover(Object key, boolean hot) {
		float[] value = HOVER.computeIfAbsent(key, k -> new float[1]);
		value[0] = Anim.approach(value[0], hot ? 1.0F : 0.0F, 16.0F);
		return value[0];
	}

	/** A button body: lighter and accent-rimmed on hover, accent-filled when selected (tabs). */
	public static void button(GuiGraphicsExtractor g, Object key, int x, int y, int w, int h, boolean active, boolean hot, boolean selected) {
		float t = hover(key, active && hot);
		int radius = Math.min(4, h / 3);
		if (!active) {
			ModernTheme.surface(g, x, y, x + w, y + h, radius, 0xFF161A22, 0x12FFFFFF);
			return;
		}
		if (selected) {
			ModernTheme.roundRect(g, x, y, x + w, y + h, radius, ModernTheme.mix(0xFF2C3766, 0xFF36438A, t));
			ModernTheme.roundOutline(g, x, y, x + w, y + h, radius, ModernTheme.alpha(ModernTheme.ACCENT, 0.75F + 0.25F * t));
			return;
		}
		ModernTheme.roundRect(g, x, y, x + w, y + h, radius, ModernTheme.mix(ModernTheme.SURFACE_HI, ModernTheme.SURFACE_HOT, t));
		g.fill(x + radius, y + 1, x + w - radius, y + 2, ModernTheme.alpha(ModernTheme.HIGHLIGHT, 0.6F + t));
		ModernTheme.roundOutline(g, x, y, x + w, y + h, radius,
				ModernTheme.mix(ModernTheme.BORDER, ModernTheme.alpha(ModernTheme.ACCENT, 0.7F), t));
	}

	/** A slider: thin track, accent fill up to the knob, round knob that grows on hover, label on top. */
	public static void slider(GuiGraphicsExtractor g, Object key, int x, int y, int w, int h, double value, boolean active,
							  boolean hot, Component message, float alpha) {
		Font font = Minecraft.getInstance().font;
		float t = hover(key, active && hot);
		int radius = Math.min(4, h / 3);
		ModernTheme.roundRect(g, x, y, x + w, y + h, radius, ModernTheme.alpha(ModernTheme.SURFACE, alpha));
		ModernTheme.roundOutline(g, x, y, x + w, y + h, radius,
				ModernTheme.mix(ModernTheme.BORDER, ModernTheme.alpha(ModernTheme.ACCENT, 0.6F), t));
		int trackY = y + h - 5;
		int x0 = x + 5;
		int x1 = x + w - 5;
		int knobX = x0 + (int) Math.round(value * (x1 - x0));
		g.fill(x0, trackY, x1, trackY + 2, 0x30FFFFFF);
		if (active) {
			ModernTheme.accentBar(g, x0, trackY, Math.max(x0 + 2, knobX), trackY + 2, alpha);
		}
		float knob = 2.5F + 1.0F * t;
		ModernTheme.circle(g, knobX, trackY + 1, knob, active ? 0xFFFFFFFF : 0xFF5F6878);
		int color = active ? ModernTheme.TEXT : ModernTheme.TEXT_DIM;
		String text = font.plainSubstrByWidth(message.getString(), w - 6);
		g.text(font, text, x + (w - font.width(text)) / 2, y + (h - 10) / 2, color, false);
	}

	/** A text field: sunken, accent rim when focused. */
	public static void field(GuiGraphicsExtractor g, Object key, int x, int y, int w, int h, boolean focused, boolean active) {
		float t = hover(key, focused);
		ModernTheme.roundRect(g, x, y, x + w, y + h, 3, active ? ModernTheme.WELL : 0xFF14171E);
		ModernTheme.roundOutline(g, x, y, x + w, y + h, 3,
				ModernTheme.mix(ModernTheme.BORDER_STRONG, ModernTheme.ACCENT, t));
	}

	/** An inventory-style slot. */
	public static void slot(GuiGraphicsExtractor g, int x, int y, int size) {
		ModernTheme.roundRect(g, x, y, x + size, y + size, 3, 0xFF0F131A);
		ModernTheme.roundOutline(g, x, y, x + size, y + size, 3, 0x22FFFFFF);
	}

	private ModernSkin() {
	}
}
