package io.github.maxxam230.aeternum_armoreditor.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** A vanilla checkbox with dark, shadowless label text so it reads well on the classic gray panel. */
public class ToggleWidget extends AbstractButton {
	private static final Identifier BOX = Identifier.withDefaultNamespace("widget/checkbox");
	private static final Identifier BOX_HIGHLIGHTED = Identifier.withDefaultNamespace("widget/checkbox_highlighted");
	private static final Identifier BOX_SELECTED = Identifier.withDefaultNamespace("widget/checkbox_selected");
	private static final Identifier BOX_SELECTED_HIGHLIGHTED = Identifier.withDefaultNamespace("widget/checkbox_selected_highlighted");
	private static final int BOX_SIZE = 14;

	private final BooleanSupplier getter;
	private final Consumer<Boolean> setter;
	/** Modern style: where the switch knob is, 0 (off) to 1 (on), eased. */
	private float knob = -1.0F;

	public ToggleWidget(int x, int y, int width, Component label, BooleanSupplier getter, Consumer<Boolean> setter) {
		super(x, y, width, BOX_SIZE, label);
		this.getter = getter;
		this.setter = setter;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		this.setter.accept(!this.getter.getAsBoolean());
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		boolean on = this.getter.getAsBoolean();
		boolean hot = this.isHoveredOrFocused() && this.active;
		if (UiDraw.modern()) {
			this.extractSwitch(graphics, on, hot);
			return;
		}
		Identifier sprite = on ? (hot ? BOX_SELECTED_HIGHLIGHTED : BOX_SELECTED) : (hot ? BOX_HIGHLIGHTED : BOX);
		float alpha = this.active ? this.alpha : this.alpha * 0.5F;
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, this.getX(), this.getY(), BOX_SIZE, BOX_SIZE, ARGB.white(alpha));
		int color = !this.active ? 0xFF8B8B8B : hot ? 0xFF1F1F1F : 0xFF404040;
		var font = Minecraft.getInstance().font;
		graphics.text(font, font.substrByWidth(this.getMessage(), Math.max(0, this.getWidth() - BOX_SIZE - 4)).getString(), this.getX() + BOX_SIZE + 4, this.getY() + (BOX_SIZE - font.lineHeight) / 2 + 1, color, false);
	}

	/** Modern style: a pill switch with a sliding knob, label on the right. */
	private void extractSwitch(GuiGraphicsExtractor graphics, boolean on, boolean hot) {
		if (this.knob < 0.0F) {
			this.knob = on ? 1.0F : 0.0F;
		}
		this.knob = io.github.maxxam230.aeternum_armoreditor.client.screen.modern.Anim.approach(this.knob, on ? 1.0F : 0.0F, 18.0F);
		int x = this.getX();
		int y = this.getY() + 2;
		float t = this.knob;
		int off = hot ? 0xFF3A4356 : 0xFF2A3140;
		int track = io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernTheme.mix(off, io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernTheme.ACCENT, t);
		if (!this.active) {
			track = 0xFF20242D;
		}
		io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernTheme.roundRect(graphics, x, y, x + 18, y + 10, 5, track);
		float kx = x + 5 + t * 8;
		io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernTheme.circle(graphics, kx, y + 5, 4, this.active ? 0xFFFFFFFF : 0xFF5F6878);
		int color = !this.active ? 0xFF5F6878 : hot ? 0xFFFFFFFF : io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernTheme.TEXT;
		var font = Minecraft.getInstance().font;
		graphics.text(font, font.substrByWidth(this.getMessage(), Math.max(0, this.getWidth() - 22)).getString(), x + 22, this.getY() + (BOX_SIZE - font.lineHeight) / 2 + 1, color, false);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, Component.translatable(
				this.getter.getAsBoolean() ? "gui.aeternum-armoreditor.narrate.on" : "gui.aeternum-armoreditor.narrate.off", this.getMessage()));
	}
}
