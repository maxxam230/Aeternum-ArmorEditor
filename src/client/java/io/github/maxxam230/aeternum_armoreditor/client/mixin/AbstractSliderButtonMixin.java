package io.github.maxxam230.aeternum_armoreditor.client.mixin;

import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Modern style: sliders on this mod's screens get a thin accent track and a round knob. */
@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin {
	@Shadow
	protected double value;

	@Shadow
	protected abstract void handleCursor(GuiGraphicsExtractor graphics);

	@Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
	private void aeternum$modernSlider(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		if (!ModernSkin.active()) {
			return;
		}
		AbstractWidget self = (AbstractWidget) (Object) this;
		ModernSkin.slider(graphics, self, self.getX(), self.getY(), self.getWidth(), self.getHeight(), this.value,
				self.active, self.isHoveredOrFocused(), self.getMessage(), self.getAlpha());
		this.handleCursor(graphics);
		ci.cancel();
	}
}
