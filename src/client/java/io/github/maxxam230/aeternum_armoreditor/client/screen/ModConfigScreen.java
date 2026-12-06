package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.ServerConfig;
import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import io.github.maxxam230.aeternum_armoreditor.client.EditorController;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin;
import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;

/**
 * The mod's config screen (opened from ModMenu): the player's own settings plus the world/server
 * settings. Works from the main menu and in-game; server settings are read-only on a remote server.
 */
public class ModConfigScreen extends Screen implements ModernSkin.Themed {
	private static final int PANEL_W = 250;
	private static final int CONTENT_W = PANEL_W - 30;
	private static final int HEADER = 22;
	private static final int FOOTER = 34;

	private final Screen parent;
	private int left;
	private int top;
	private int panelH;
	/** True on a remote server: the server section is read-only and our local file is left alone. */
	private boolean serverLocked = true;

	public ModConfigScreen(Screen parent) {
		super(Component.translatable("gui.aeternum-armoreditor.config.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		ClientConfig client = ClientConfig.get();
		ServerConfig server = ServerConfig.get();
		// On someone else's server our local file has no effect, so the server settings are read-only.
		this.serverLocked = this.minecraft.getConnection() != null && !this.minecraft.hasSingleplayerServer();

		LinearLayout content = LinearLayout.vertical().spacing(4);
		content.addChild(new Label(this.font, Component.translatable("gui.aeternum-armoreditor.config.section.client"), true));
		content.addChild(Button.builder(ClientSettingsScreen.styleLabel(client.editorStyle), b -> {
					client.editorStyle = client.modern() ? ClientConfig.EditorStyle.CLASSIC : ClientConfig.EditorStyle.MODERN;
					client.save();
					EditorSession.playClick();
					this.rebuildWidgets();
				})
				.width(CONTENT_W)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.settings.style.tooltip")))
				.build());
		for (ClientSettingsScreen.Option option : ClientSettingsScreen.options(client)) {
			content.addChild(ClientSettingsScreen.toggleWidget(0, 0, CONTENT_W, option));
		}

		content.addChild(new Label(this.font, Component.translatable("gui.aeternum-armoreditor.config.section.server"), true),
				settings -> settings.paddingTop(8));
		if (this.serverLocked) {
			// Our local file isn't what the remote server uses, so don't show its values at all.
			content.addChild(new Label(this.font, Component.translatable("gui.aeternum-armoreditor.config.server_locked"), false));
		} else {
			content.addChild(new Label(this.font, Component.translatable("gui.aeternum-armoreditor.config.server_applies"), false));
			this.serverToggle(content, "allow_invisible", () -> server.allowInvisible, v -> server.allowInvisible = v);
			this.serverToggle(content, "allow_gravity", () -> server.allowGravity, v -> server.allowGravity = v);
			this.serverToggle(content, "allow_nudge", () -> server.allowNudge, v -> server.allowNudge = v);
			this.serverToggle(content, "allow_equipment", () -> server.allowEquipment, v -> server.allowEquipment = v);
			this.serverToggle(content, "allow_invulnerable", () -> server.allowInvulnerable, v -> server.allowInvulnerable = v);
			this.serverToggle(content, "protected_owner_only", () -> server.protectedOwnerOnly, v -> server.protectedOwnerOnly = v);
			this.serverToggle(content, "allow_item_lock", () -> server.allowItemLock, v -> server.allowItemLock = v);
			this.serverToggle(content, "allow_any_block_on_head", () -> server.allowAnyBlockOnHead, v -> server.allowAnyBlockOnHead = v);
			this.serverToggle(content, "require_build_permission", () -> server.requireBuildPermission, v -> server.requireBuildPermission = v);
			this.serverSlider(content, "nudge_range", 0.0, ServerConfig.MAX_NUDGE_RANGE, 0.25,
					() -> server.nudgeRange, v -> server.nudgeRange = v,
					v -> Component.translatable("gui.aeternum-armoreditor.config.nudge_range", EditorController.formatBlocks((float) v)));
			this.serverSlider(content, "max_updates_per_second", 1.0, 60.0, 1.0,
					() -> server.maxUpdatesPerSecond, v -> server.maxUpdatesPerSecond = (int) v,
					v -> Component.translatable("gui.aeternum-armoreditor.config.max_updates_per_second", (int) v));
		}

		// The list scrolls when the window is too small; the panel shrinks to fit and Done stays at the bottom.
		ScrollableLayout scroll = new ScrollableLayout(this.minecraft, content, 0, ScrollableLayout.ReserveStrategy.RIGHT);
		scroll.arrangeElements();
		scroll.setMaxHeight(Math.max(40, this.height - 8 - HEADER - FOOTER));
		this.panelH = HEADER + scroll.getHeight() + FOOTER;
		this.left = (this.width - PANEL_W) / 2;
		this.top = Math.max(0, (this.height - this.panelH) / 2);
		scroll.setX(this.left + 10);
		scroll.setY(this.top + HEADER);
		scroll.visitWidgets(this::addRenderableWidget);

		this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> this.onClose())
				.bounds(this.left + (PANEL_W - 100) / 2, this.top + this.panelH - 28, 100, 20).build());
	}

	private void serverToggle(LinearLayout content, String key, BooleanSupplier getter, Consumer<Boolean> setter) {
		ToggleWidget toggle = new ToggleWidget(0, 0, CONTENT_W, Component.translatable("gui.aeternum-armoreditor.config." + key), getter, v -> {
			setter.accept(v);
			ServerConfig.get().save();
		});
		toggle.setTooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.config." + key + ".tooltip")));
		content.addChild(toggle);
	}

	private void serverSlider(LinearLayout content, String key, double min, double max, double step,
							  DoubleSupplier getter, DoubleConsumer setter, DoubleFunction<Component> label) {
		// The field follows the drag; the file is only written when the change is done.
		StepSlider slider = new StepSlider(CONTENT_W, min, max, step, getter, setter, () -> ServerConfig.get().save(), label);
		slider.setTooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.config." + key + ".tooltip")));
		content.addChild(slider);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		UiDraw.panel(graphics, this.left, this.top, PANEL_W, this.panelH);
		graphics.text(this.font, this.title, this.left + 8, this.top + 8, UiDraw.textDark(), false);
	}

	@Override
	public void onClose() {
		ClientConfig.get().save();
		if (!this.serverLocked) {
			ServerConfig.get().save();
		}
		this.minecraft.gui.setScreen(this.parent);
	}

	/** Non-interactive text in the list: a section heading with a rule under it, or a wrapped muted note. */
	private static final class Label extends AbstractWidget {
		private final Font font;
		private final boolean heading;
		private final List<FormattedCharSequence> lines;

		Label(Font font, Component text, boolean heading) {
			super(0, 0, CONTENT_W, 0, text);
			this.font = font;
			this.heading = heading;
			this.lines = font.split(text, CONTENT_W);
			this.setHeight(heading ? 12 : this.lines.size() * 10);
			this.active = false;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
			int y = this.getY();
			int color = this.heading ? UiDraw.textDark() : UiDraw.textMuted();
			for (FormattedCharSequence line : this.lines) {
				graphics.text(this.font, line, this.getX(), y + 1, color, false);
				y += 10;
			}
			if (this.heading) {
				int ruleY = this.getBottom() - 1;
				graphics.fill(this.getX(), ruleY, this.getRight(), ruleY + 1, UiDraw.modern() ? ModernTheme.BORDER : 0xFF8B8B8B);
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			output.add(NarratedElementType.TITLE, this.getMessage());
		}
	}

	/** A slider from min to max that snaps to {@code step}; arrow keys move one step. {@code commit} runs on mouse release or a key step. */
	private static final class StepSlider extends AbstractSliderButton {
		private final double min;
		private final double max;
		private final double step;
		private final DoubleSupplier getter;
		private final DoubleConsumer setter;
		private final Runnable commit;
		private final DoubleFunction<Component> label;

		StepSlider(int width, double min, double max, double step, DoubleSupplier getter, DoubleConsumer setter, Runnable commit,
				   DoubleFunction<Component> label) {
			super(0, 0, width, 20, Component.empty(), Mth.clamp((getter.getAsDouble() - min) / (max - min), 0.0, 1.0));
			this.min = min;
			this.max = max;
			this.step = step;
			this.getter = getter;
			this.setter = setter;
			this.commit = commit;
			this.label = label;
			this.updateMessage();
		}

		@Override
		protected void updateMessage() {
			this.setMessage(this.label.apply(this.getter.getAsDouble()));
		}

		@Override
		protected void applyValue() {
			double snapped = Mth.clamp(this.min + Math.round(this.value * (this.max - this.min) / this.step) * this.step, this.min, this.max);
			this.value = (snapped - this.min) / (this.max - this.min);
			if (snapped != this.getter.getAsDouble()) {
				this.setter.accept(snapped);
			}
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			if (this.canChangeValue && (event.isLeft() || event.isRight())) {
				this.setValue(this.value + (event.isLeft() ? -1 : 1) * this.step / (this.max - this.min));
				this.commit.run();
				return true;
			}
			return super.keyPressed(event);
		}

		@Override
		public void onRelease(MouseButtonEvent event) {
			super.onRelease(event);
			this.commit.run();
		}
	}
}
