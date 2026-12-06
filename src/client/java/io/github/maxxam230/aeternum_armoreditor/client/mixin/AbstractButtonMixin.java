package io.github.maxxam230.aeternum_armoreditor.client.mixin;

import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

/** Modern style: vanilla buttons on this mod's screens get the dark rounded look. */
@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
	@Shadow
	private @Nullable Supplier<Boolean> overrideRenderHighlightedSprite;

	@Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
	private void aeternum$modernSprite(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!ModernSkin.active()) {
			return;
		}
		AbstractWidget self = (AbstractWidget) (Object) this;
		boolean hot = self.isHoveredOrFocused();
		// Tabs and toggles mark their selected state through the highlight override.
		boolean selected = this.overrideRenderHighlightedSprite != null && this.overrideRenderHighlightedSprite.get() && !hot;
		ModernSkin.button(graphics, self, self.getX(), self.getY(), self.getWidth(), self.getHeight(), self.active, hot, selected);
		ci.cancel();
	}
}
