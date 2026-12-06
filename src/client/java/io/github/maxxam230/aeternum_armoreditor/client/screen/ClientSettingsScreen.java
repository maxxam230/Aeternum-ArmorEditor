package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** The player's own editor settings (stored in config/aeternum-armoreditor-client.json). */
public class ClientSettingsScreen extends Screen implements ModernSkin.Themed {
	private static final int PANEL_W = 230;
	private static final int ROW = 18;

	private final EditorHost host;
	private final EditorSession session;
	/** The style the editor had when Settings opened; a change reopens the editor in the new style. */
	private final ClientConfig.EditorStyle styleAtOpen;
	private int left;
	private int top;
	private int panelH;

	public ClientSettingsScreen(EditorHost host) {
		super(Component.translatable("gui.aeternum-armoreditor.settings.title"));
		this.host = host;
		this.session = host.session();
		this.styleAtOpen = ClientConfig.get().editorStyle;
	}

	@Override
	protected void init() {
		ClientConfig config = ClientConfig.get();
		this.panelH = 24 + 22 + options(config).size() * ROW + 8 + 20 + 8;
		this.left = (this.width - PANEL_W) / 2;
		this.top = Math.max(0, (this.height - this.panelH) / 2);
		int y = this.top + 22;
		// Editor style: Classic (default) or Modern. Rebuilds this screen so it shows the new look at once.
		this.addRenderableWidget(Button.builder(styleLabel(config.editorStyle), b -> {
					config.editorStyle = config.modern() ? ClientConfig.EditorStyle.CLASSIC : ClientConfig.EditorStyle.MODERN;
					config.save();
					EditorSession.playClick();
					this.rebuildWidgets();
				})
				.bounds(this.left + 10, y, PANEL_W - 20, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.settings.style.tooltip")))
				.build());
		y += 24;
		for (Option option : options(config)) {
			this.addRenderableWidget(toggleWidget(this.left + 10, y, PANEL_W - 20, option));
			y += ROW;
		}
		this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> this.onClose())
				.bounds(this.left + (PANEL_W - 100) / 2, this.top + this.panelH - 28, 100, 20).build());
	}

	static Component styleLabel(ClientConfig.EditorStyle style) {
		return Component.translatable("gui.aeternum-armoreditor.settings.style",
				Component.translatable("gui.aeternum-armoreditor.style." + style.name().toLowerCase(Locale.ROOT)));
	}

	/** One of the player's on/off settings; {@code key} is the lang key suffix under gui.aeternum-armoreditor.settings. */
	record Option(String key, BooleanSupplier getter, Consumer<Boolean> setter) {
	}

	/** The player's on/off settings, shared with {@link ModConfigScreen}. */
	static List<Option> options(ClientConfig config) {
		return List.of(
				new Option("hint", () -> config.showHint, v -> config.showHint = v),
				new Option("tips", () -> config.showHints, v -> config.showHints = v),
				new Option("outline", () -> config.outlineInvisible, v -> config.outlineInvisible = v),
				new Option("hover_preview", () -> config.libraryHoverPreview, v -> config.libraryHoverPreview = v),
				new Option("animations", () -> config.animations, v -> config.animations = v),
				new Option("sounds", () -> config.sounds, v -> config.sounds = v));
	}

	/** A toggle for one client setting that saves the client config on every change. */
	static ToggleWidget toggleWidget(int x, int y, int width, Option option) {
		ToggleWidget toggle = new ToggleWidget(x, y, width,
				Component.translatable("gui.aeternum-armoreditor.settings." + option.key()), option.getter(), v -> {
			option.setter().accept(v);
			ClientConfig.get().save();
		});
		toggle.setTooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.settings." + option.key() + ".tooltip")));
		return toggle;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		UiDraw.panel(graphics, this.left, this.top, PANEL_W, this.panelH);
		graphics.text(this.font, this.title, this.left + 8, this.top + 8, UiDraw.textDark(), false);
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
		ClientConfig.get().save();
		if (ClientConfig.get().editorStyle != this.styleAtOpen) {
			this.minecraft.gui.setScreen(EditorScreens.create(this.session));
		} else {
			this.host.returnFromChild();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}
}
