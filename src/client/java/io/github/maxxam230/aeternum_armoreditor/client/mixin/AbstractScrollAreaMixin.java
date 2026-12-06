package io.github.maxxam230.aeternum_armoreditor.client.mixin;

import io.github.maxxam230.aeternum_armoreditor.client.screen.UiDraw;
import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla scroll areas on this mod's screens get the same slim scrollbar as the Guide, in either style. */
@Mixin(AbstractScrollArea.class)
public abstract class AbstractScrollAreaMixin {
	@Shadow
	protected abstract int scrollBarX();

	@Shadow
	public abstract int scrollBarY();

	@Shadow
	protected abstract int scrollerHeight();

	@Shadow
	protected abstract boolean scrollable();

	@Shadow
	protected abstract boolean isOverScrollbar(double x, double y);

	@Inject(method = "extractScrollbar", at = @At("HEAD"), cancellable = true)
	private void aeternum$slimScrollbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
		if (!(Minecraft.getInstance().gui.screen() instanceof ModernSkin.Themed)) {
			return;
		}
		ci.cancel();
		if (!this.scrollable()) {
			return;
		}
		AbstractWidget self = (AbstractWidget) (Object) this;
		boolean modern = UiDraw.modern();
		int x = this.scrollBarX() + 2;
		int barY = this.scrollBarY();
		graphics.fill(x, self.getY(), x + 2, self.getBottom(), modern ? 0x20FFFFFF : 0xFF8B8B8B);
		graphics.fill(x, barY, x + 2, barY + this.scrollerHeight(), modern ? 0xFF7C93FF : 0xFF373737);
		if (this.isOverScrollbar(mouseX, mouseY)) {
			graphics.requestCursor(CursorTypes.POINTING_HAND);
		}
	}
}
