package io.github.maxxam230.aeternum_armoreditor.client.mixin;

import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Modern style: text fields on this mod's screens become dark, rounded wells with an accent focus rim. */
@Mixin(EditBox.class)
public abstract class EditBoxMixin {
	@WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
	private void aeternum$modernField(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y,
									  int width, int height, Operation<Void> original) {
		if (ModernSkin.active()) {
			EditBox self = (EditBox) (Object) this;
			ModernSkin.field(graphics, self, x, y, width, height, self.isFocused(), self.isActive());
		} else {
			original.call(graphics, pipeline, sprite, x, y, width, height);
		}
	}
}
