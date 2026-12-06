package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.client.EditorController;
import io.github.maxxam230.aeternum_armoreditor.client.EditorKeys;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** An in-game manual: tabs on the left, scrollable text on the right, a few illustrated with posed stands. */
public class GuideScreen extends Screen implements io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin.Themed {
	private static final int MAX_W = 360;
	private static final int MAX_H = 232;
	private static final int CONTENT_TOP = 22;

	private enum Page {
		START("start", "wave"),
		POSING("posing", "point"),
		LIBRARY("library", "guard"),
		BUILD("build", "item_on_floor"),
		KEYS("keys", null),
		SERVER("server", null);

		final String key;
		final @Nullable String illustration;

		Page(String key, @Nullable String illustration) {
			this.key = key;
			this.illustration = illustration;
		}
	}

	/** One rendered row: wrapped text, optionally with a key shown on the right. */
	private record Line(FormattedCharSequence text, int color, @Nullable Component key) {
	}

	private static Page lastPage = Page.START;

	private final EditorHost editor;
	private final EditorSession session;
	private Page page = lastPage;
	private final List<Line> lines = new ArrayList<>();
	private double scroll;
	private int left;
	private int top;
	// Sized from the screen in init() so the guide fits at every GUI scale.
	private int panelW = MAX_W;
	private int panelH = MAX_H;
	private int tabW = 96;
	private boolean illustrated;
	private final HintBar hints = new HintBar(HintBar.Context.GUIDE);

	public GuideScreen(EditorHost editor, EditorSession session) {
		super(Component.translatable("gui.aeternum-armoreditor.guide.title"));
		this.editor = editor;
		this.session = session;
	}

	@Override
	protected void init() {
		this.panelW = Math.min(MAX_W, this.width - 8);
		this.panelH = Math.min(MAX_H, this.height - 8);
		int hintRoom = this.height - this.panelH >= 22 ? 14 : 0;
		this.tabW = this.panelW >= 340 ? 96 : 80;
		// Drop the illustration when it would squeeze the text column below a comfortable width.
		this.illustrated = this.page.illustration != null && this.fullContentWidth() - PresetCard.WIDTH - 8 >= 150;
		this.left = (this.width - this.panelW) / 2;
		this.top = (this.height - this.panelH - hintRoom) / 2;

		Page[] pages = Page.values();
		for (int i = 0; i < pages.length; i++) {
			Page p = pages[i];
			Component label = Component.translatable("gui.aeternum-armoreditor.guide." + p.key + ".tab");
			Button tab = Button.builder(this.page == p ? label.copy().withStyle(ChatFormatting.YELLOW) : label, b -> this.showPage(p))
					.bounds(this.left + 8, this.top + CONTENT_TOP + i * 22, this.tabW, 20).build();
			tab.setOverrideRenderHighlightedSprite(() -> this.page == p || tab.isHoveredOrFocused());
			this.addRenderableWidget(tab);
		}

		int by = this.top + this.panelH - 28;
		if (this.page == Page.START) {
			this.addRenderableWidget(Button.builder(Component.translatable("gui.aeternum-armoreditor.guide.replay_tour"), b -> this.editor.replayTour())
					.bounds(this.contentX(), by, 110, 20).build());
		} else if (this.page == Page.KEYS) {
			this.addRenderableWidget(Button.builder(Component.translatable("gui.aeternum-armoreditor.guide.change_keys"),
							b -> this.minecraft.gui.setScreen(new KeyBindsScreen(this, this.minecraft.options)))
					.bounds(this.contentX(), by, 130, 20).build());
		}
		this.addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> this.onClose())
				.bounds(this.left + this.panelW - 8 - 70, by, 70, 20).build());

		if (this.illustrated) {
			for (PosePresets.Preset preset : PosePresets.ALL) {
				if (preset.key().equals(this.page.illustration)) {
					PresetCard card = new PresetCard(this.left + this.panelW - 8 - PresetCard.WIDTH, this.top + CONTENT_TOP,
							PresetCard.of(preset), null, c -> { }, null);
					card.active = false;
					this.addRenderableWidget(card);
				}
			}
		}

		this.buildLines();
	}

	private int contentX() {
		return this.left + 8 + this.tabW + 10;
	}

	private int fullContentWidth() {
		return this.panelW - 8 - this.tabW - 10 - 8;
	}

	private int contentWidth() {
		int full = this.fullContentWidth();
		return this.illustrated ? full - PresetCard.WIDTH - 8 : full;
	}

	private int contentBottom() {
		return this.top + this.panelH - 34;
	}

	private void showPage(Page p) {
		this.page = p;
		lastPage = p;
		this.scroll = 0;
		this.rebuildWidgets();
	}

	private void buildLines() {
		this.lines.clear();
		int width = this.contentWidth();
		switch (this.page) {
			case KEYS -> {
				this.paragraph(Component.translatable("gui.aeternum-armoreditor.guide.keys.body"), width, UiDraw.textDark());
				this.blank();
				for (KeyMapping mapping : EditorKeys.ALL) {
					this.keyRow(Component.translatable(mapping.getName()), mapping.getTranslatedKeyMessage());
				}
				this.keyRow(Component.translatable("gui.aeternum-armoreditor.guide.keys.undo"), Component.literal("Ctrl + Z"));
				this.keyRow(Component.translatable("gui.aeternum-armoreditor.guide.keys.redo"), Component.literal("Ctrl + Y"));
				this.keyRow(Component.translatable("gui.aeternum-armoreditor.guide.keys.type"), Component.translatable("gui.aeternum-armoreditor.guide.keys.double_click"));
				this.keyRow(Component.translatable("gui.aeternum-armoreditor.guide.keys.big_steps"), Component.literal("Shift"));
			}
			case SERVER -> {
				this.paragraph(Component.translatable("gui.aeternum-armoreditor.guide.server.body"), width, UiDraw.textDark());
				this.blank();
				this.paragraph(Component.translatable("gui.aeternum-armoreditor.guide.server.features"), width, UiDraw.textDark());
				this.feature("gui.aeternum-armoreditor.invisible", this.session.allowsInvisible(), width);
				this.feature("gui.aeternum-armoreditor.gravity", this.session.allowsGravity(), width);
				this.feature("gui.aeternum-armoreditor.guide.server.moving", this.session.allowsNudge(), width);
				this.feature("gui.aeternum-armoreditor.equipment", this.session.allowsEquipment(), width);
				this.feature("gui.aeternum-armoreditor.guide.server.protecting", this.session.allowsInvulnerable(), width);
				this.feature("gui.aeternum-armoreditor.lock_items", this.session.allowsItemLock(), width);
				this.blank();
				this.paragraph(Component.translatable("gui.aeternum-armoreditor.guide.server.range",
						EditorController.formatBlocks(this.session.nudgeRange)), width, UiDraw.textMuted());
			}
			default -> this.paragraph(Component.translatable("gui.aeternum-armoreditor.guide." + this.page.key + ".body"), width, UiDraw.textDark());
		}
	}

	private void paragraph(Component text, int width, int color) {
		for (FormattedCharSequence line : this.font.split(text, width)) {
			this.lines.add(new Line(line, color, null));
		}
	}

	private void blank() {
		this.lines.add(new Line(FormattedCharSequence.EMPTY, 0, null));
	}

	private void keyRow(Component action, Component key) {
		int width = this.contentWidth() - this.font.width(key) - 12;
		this.lines.add(new Line(this.font.split(action, Math.max(40, width)).getFirst(), UiDraw.textDark(), key));
	}

	private void feature(String key, boolean enabled, int width) {
		Component text = Component.literal(enabled ? "✔ " : "✘ ")
				.withStyle(enabled ? (UiDraw.modern() ? ChatFormatting.GREEN : ChatFormatting.DARK_GREEN) : (UiDraw.modern() ? ChatFormatting.RED : ChatFormatting.DARK_RED))
				.append(Component.translatable(key).withStyle(ChatFormatting.RESET));
		this.paragraph(text, width, UiDraw.textDark());
	}

	private int contentHeight() {
		return this.lines.size() * 11;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		return this.hints.mouseClicked(event.x(), event.y()) || super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int visible = this.contentBottom() - (this.top + CONTENT_TOP);
		double max = Math.max(0, this.contentHeight() - visible);
		this.scroll = Mth.clamp(this.scroll - scrollY * 11, 0, max);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (EditorKeys.is(EditorKeys.GUIDE, event)) {
			this.onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!this.session.tick()) {
			this.session.close();
			this.minecraft.gui.setScreen(null);
		}
	}

	@Override
	public void onClose() {
		this.editor.returnFromChild();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		UiDraw.panel(graphics, this.left, this.top, this.panelW, this.panelH);
		graphics.text(this.font, this.title, this.left + 8, this.top + 8, UiDraw.textDark(), false);
		graphics.text(this.font, Component.translatable("gui.aeternum-armoreditor.guide." + this.page.key + ".tab"),
				this.contentX(), this.top + 8, UiDraw.textDark(), false);
		UiDraw.divider(graphics, this.contentX() - 6, this.top + CONTENT_TOP, this.contentBottom());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		this.hints.extract(graphics, this.font, this.left, this.top, this.panelW, this.panelH, this.width, this.height, mouseX, mouseY);
		int x = this.contentX();
		int y0 = this.top + CONTENT_TOP;
		int y1 = this.contentBottom();
		int right = x + this.contentWidth();
		graphics.enableScissor(x, y0, right + 1, y1);
		int y = y0 - (int) this.scroll;
		for (Line line : this.lines) {
			if (y > y0 - 11 && y < y1) {
				graphics.text(this.font, line.text(), x, y, line.color(), false);
				if (line.key() != null) {
					int kw = this.font.width(line.key());
					int kx = right - kw - 4;
					if (UiDraw.modern()) {
						io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernTheme.surface(graphics, kx - 3, y - 2, right, y + 9, 3, 0xFF252C3A, 0x38FFFFFF);
						graphics.text(this.font, line.key(), kx, y, 0xFFE9EDF4, false);
					} else {
						graphics.fill(kx - 3, y - 2, right, y + 9, 0xFF8B8B8B);
						graphics.fill(kx - 2, y - 1, right - 1, y + 8, 0xFFDADADA);
						graphics.text(this.font, line.key(), kx, y, 0xFF202020, false);
					}
				}
			}
			y += 11;
		}
		graphics.disableScissor();

		int visible = y1 - y0;
		if (this.contentHeight() > visible) {
			int barH = Math.max(12, visible * visible / this.contentHeight());
			int barY = y0 + (int) ((visible - barH) * (this.scroll / (this.contentHeight() - visible)));
			graphics.fill(right + 3, y0, right + 5, y1, UiDraw.modern() ? 0x20FFFFFF : 0xFF8B8B8B);
			graphics.fill(right + 3, barY, right + 5, barY + barH, UiDraw.modern() ? 0xFF7C93FF : 0xFF373737);
		}
	}
}
