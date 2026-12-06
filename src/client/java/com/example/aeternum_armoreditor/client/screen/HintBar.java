package com.example.aeternum_armoreditor.client.screen;

import com.example.aeternum_armoreditor.client.ClientConfig;
import com.example.aeternum_armoreditor.client.EditorKeys;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A slim "Tip:" strip under (or above) a screen's panel that cycles through hints for that screen.
 * Hints are lang keys {@code gui.aeternum-armoreditor.hint.<context>.<n>}, counted at runtime, so
 * adding a hint only needs a new lang line. Hints may use these key names as arguments:
 * %1$s walk mode, %2$s library, %3$s guide, %4$s reset part, %5$s mirror.
 */
public final class HintBar {
	private static final long SHOW_MILLIS = 7000L;
	private static final long FADE_MILLIS = 250L;
	private static final long NOTICE_MILLIS = 2600L;
	private static final int HEIGHT = 12;
	private static final Map<Context, Integer> COUNTS = new EnumMap<>(Context.class);

	public enum Context {
		EDITOR_PREVIEW, EDITOR_POSE, EDITOR_STAND, LIBRARY, SAVE, EQUIPMENT, GUIDE, WALK;

		String key() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	private boolean modern;
	private Context context;
	private int index;
	private long shownAt = Util.getMillis();
	private int x0;
	private int y0;
	private int x1;
	private int y1;
	private boolean visible;
	private Component notice = Component.empty();
	private boolean noticeWarn;
	private long noticeUntil;

	public HintBar(Context context) {
		this.context = context;
		this.index = randomStart(context);
	}

	/** Uses the Modern editor's wording where a hint has a ".modern" variant. */
	public HintBar modern() {
		this.modern = true;
		return this;
	}

	public Context context() {
		return this.context;
	}

	/** Switches to another set of hints (e.g. when the editor changes tab). */
	public void setContext(Context context) {
		if (this.context != context) {
			this.context = context;
			this.index = randomStart(context);
			this.shownAt = Util.getMillis();
		}
	}

	/** Shows a short message in the strip instead of the hints for a moment (in a warning colour if {@code warn}). */
	public void notice(Component text, boolean warn) {
		this.notice = text;
		this.noticeWarn = warn;
		this.noticeUntil = Util.getMillis() + NOTICE_MILLIS;
	}

	public boolean noticeActive() {
		return Util.getMillis() < this.noticeUntil;
	}

	/** When the current hint appeared (the modern status line types it out from here). */
	public long shownAt() {
		return this.shownAt;
	}

	public void next() {
		this.index++;
		this.shownAt = Util.getMillis();
	}

	/** The hint showing now, advancing every few seconds. */
	public Component current() {
		long now = Util.getMillis();
		if (now - this.shownAt > SHOW_MILLIS) {
			this.next();
		}
		return hint(this.context, this.index, this.modern || UiDraw.modern());
	}

	public static Component hint(Context context, int index) {
		return hint(context, index, false);
	}

	/** With {@code modern}, a hint may have a ".modern" variant that uses the Modern editor's wording. */
	public static Component hint(Context context, int index, boolean modern) {
		int count = count(context);
		if (count == 0) {
			return Component.empty();
		}
		String key = "gui.aeternum-armoreditor.hint." + context.key() + "." + Math.floorMod(index, count);
		if (modern && net.minecraft.locale.Language.getInstance().has(key + ".modern")) {
			key += ".modern";
		}
		return Component.translatable(key,
				EditorKeys.HIDE.getTranslatedKeyMessage(),
				EditorKeys.LIBRARY.getTranslatedKeyMessage(),
				EditorKeys.GUIDE.getTranslatedKeyMessage(),
				EditorKeys.RESET_PART.getTranslatedKeyMessage(),
				EditorKeys.MIRROR.getTranslatedKeyMessage());
	}

	public static int count(Context context) {
		return COUNTS.computeIfAbsent(context, c -> {
			int n = 0;
			while (net.minecraft.locale.Language.getInstance().has("gui.aeternum-armoreditor.hint." + c.key() + "." + n)) {
				n++;
			}
			return n;
		});
	}

	/** Forget cached counts (e.g. after a language change). */
	public static void clearCache() {
		COUNTS.clear();
	}

	private static int randomStart(Context context) {
		int count = count(context);
		return count == 0 ? 0 : ThreadLocalRandom.current().nextInt(count);
	}

	/**
	 * Draws the strip below the panel, or above it when there is no room below. On screens too small
	 * for either it is skipped, so it never covers controls.
	 */
	public void extract(GuiGraphicsExtractor g, Font font, int panelX, int panelY, int panelW, int panelH,
						int screenW, int screenH, int mouseX, int mouseY) {
		this.visible = false;
		boolean notice = this.noticeActive();
		if (!notice && (!ClientConfig.get().showHints || count(this.context) == 0)) {
			return;
		}
		int y;
		if (panelY + panelH + 2 + HEIGHT <= screenH) {
			y = panelY + panelH + 2;
		} else if (panelY - 2 - HEIGHT >= 0) {
			y = panelY - 2 - HEIGHT;
		} else {
			return;
		}
		Component prefix = notice ? Component.empty() : Component.translatable("gui.aeternum-armoreditor.hint.prefix");
		Component text = notice ? this.notice : this.current();
		int width = Math.min(screenW - 4, Math.max(panelW, Math.min(420, font.width(prefix) + 4 + font.width(text) + 12)));
		int x = Math.max(2, Math.min(panelX + (panelW - width) / 2, screenW - width - 2));
		this.x0 = x;
		this.y0 = y;
		this.x1 = x + width;
		this.y1 = y + HEIGHT;
		this.visible = true;

		boolean hovered = mouseX >= this.x0 && mouseX < this.x1 && mouseY >= this.y0 && mouseY < this.y1;
		if (UiDraw.modern()) {
			com.example.aeternum_armoreditor.client.screen.modern.ModernTheme.roundRect(g, this.x0, this.y0, this.x1, this.y1, 4, hovered ? 0xE0202634 : 0xC0141821);
		} else {
			g.fill(this.x0, this.y0, this.x1, this.y1, hovered ? 0xC0000000 : 0x90000000);
		}

		long age = Util.getMillis() - this.shownAt;
		float fade = Math.min(1.0F, age / (float) FADE_MILLIS);
		int alpha = Math.max(16, (int) (fade * 255));
		int tx = this.x0 + 5;
		int ty = this.y0 + 2;
		if (!notice) {
			g.text(font, prefix, tx, ty, ARGB.color(alpha, UiDraw.modern() ? 0x9DB0FF : 0xFFE080), false);
			tx += font.width(prefix) + 4;
		}
		drawFitted(g, font, text, tx, ty, this.x1 - 5 - tx, ARGB.color(notice ? 255 : alpha, notice && this.noticeWarn ? 0xFF7A6B : 0xE8E8E8));
		if (hovered && !notice) {
			g.setComponentTooltipForNextFrame(font, java.util.List.of(text,
					Component.translatable("gui.aeternum-armoreditor.hint.next").withStyle(net.minecraft.ChatFormatting.GRAY)), mouseX, mouseY);
		}
	}

	/** Whether the strip fits below or above the panel on this screen. */
	public static boolean fitsOutside(int panelY, int panelH, int screenH) {
		return panelY + panelH + 2 + HEIGHT <= screenH || panelY - 2 - HEIGHT >= 0;
	}

	/**
	 * Draws the current hint as one line inside a panel (dark text, no strip), for screens with no room
	 * around the panel. Clicking it still shows the next hint.
	 */
	public void extractInline(GuiGraphicsExtractor g, Font font, int x, int y, int width, int mouseX, int mouseY) {
		this.visible = false;
		boolean notice = this.noticeActive();
		if (!notice && (!ClientConfig.get().showHints || count(this.context) == 0)) {
			return;
		}
		Component text = notice ? this.notice : this.current();
		this.x0 = x;
		this.y0 = y - 2;
		this.x1 = x + width;
		this.y1 = y + 10;
		this.visible = true;
		boolean hovered = mouseX >= this.x0 && mouseX < this.x1 && mouseY >= this.y0 && mouseY < this.y1;
		long age = Util.getMillis() - this.shownAt;
		int alpha = Math.max(16, (int) (Math.min(1.0F, age / (float) FADE_MILLIS) * 255));
		int tx = x;
		if (!notice) {
			Component prefix = Component.translatable("gui.aeternum-armoreditor.hint.prefix");
			g.text(font, prefix, x, y, ARGB.color(alpha, UiDraw.modern() ? 0x7C93FF : 0x8A6A00), false);
			tx = x + font.width(prefix) + 3;
		}
		int color = notice && this.noticeWarn ? 0xB02020 : UiDraw.modern() ? 0xE9EDF4 : 0x404040;
		drawFitted(g, font, text, tx, y, this.x1 - tx, ARGB.color(notice ? 255 : alpha, color));
		if (hovered && !notice) {
			g.setComponentTooltipForNextFrame(font, java.util.List.of(text,
					Component.translatable("gui.aeternum-armoreditor.hint.next").withStyle(net.minecraft.ChatFormatting.GRAY)), mouseX, mouseY);
		}
	}

	/**
	 * Draws one line of text in {@code width} pixels. Text that is too long drifts sideways (with a pause at
	 * both ends) instead of being cut off, so the whole tip can be read at every GUI scale.
	 */
	private static void drawFitted(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int width, int color) {
		int overflow = font.width(text) - width;
		if (overflow <= 0) {
			g.text(font, text, x, y, color, false);
			return;
		}
		long travel = overflow * 25L;
		long cycle = 2 * (travel + 1200L);
		long t = (Util.getMillis() - 250L) % cycle;
		long leg = travel + 1200L;
		long phase = t < leg ? t : cycle - t;
		int shift = (int) Math.min(overflow, Math.max(0L, phase - 600L) * overflow / Math.max(1L, travel));
		g.enableScissor(x, y - 2, x + width, y + 10);
		g.text(font, text, x - shift, y, color, false);
		g.disableScissor();
	}

	/** Click the strip for the next hint. */

	public boolean mouseClicked(double x, double y) {
		if (this.visible && x >= this.x0 && x < this.x1 && y >= this.y0 && y < this.y1) {
			this.next();
			com.example.aeternum_armoreditor.client.EditorSession.playClick();
			return true;
		}
		return false;
	}
}
