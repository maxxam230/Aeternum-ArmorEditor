package io.github.maxxam230.aeternum_armoreditor.client.mixin;

import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives the armor stand being edited a soft gold outline, on this player's screen only. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	private static final int EDIT_OUTLINE = 0xFFFFC040;
	private static final int INVISIBLE_OUTLINE = 0xFFE0E0E0;
	private static final double INVISIBLE_OUTLINE_RANGE_SQR = 8.0 * 8.0;

	@Inject(method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("RETURN"))
	private void aeternum$outlineEditedStand(Entity entity, float partialTicks, CallbackInfoReturnable<EntityRenderState> cir) {
		EditorSession session = EditorSession.active();
		if (session != null && session.stand == entity) {
			cir.getReturnValue().outlineColor = EDIT_OUTLINE;
			return;
		}
		// Sneaking reveals invisible armor stands nearby, so they can be found and edited.
		if (entity instanceof ArmorStand stand && stand.isInvisible() && !stand.isMarker()
				&& ClientConfig.get().outlineInvisible) {
			Player player = Minecraft.getInstance().player;
			if (player != null && player.isShiftKeyDown() && player.distanceToSqr(stand) <= INVISIBLE_OUTLINE_RANGE_SQR) {
				cir.getReturnValue().outlineColor = INVISIBLE_OUTLINE;
			}
		}
	}
}
