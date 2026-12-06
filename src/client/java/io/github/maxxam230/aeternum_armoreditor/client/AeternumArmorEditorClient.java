package io.github.maxxam230.aeternum_armoreditor.client;

import io.github.maxxam230.aeternum_armoreditor.AeternumArmorEditor;
import io.github.maxxam230.aeternum_armoreditor.client.screen.EditorScreens;
import io.github.maxxam230.aeternum_armoreditor.client.screen.HintBar;
import io.github.maxxam230.aeternum_armoreditor.client.screen.StandEquipmentScreen;
import io.github.maxxam230.aeternum_armoreditor.network.OpenEditorPayload;
import io.github.maxxam230.aeternum_armoreditor.network.UpdateStandPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.EntityHitResult;

public class AeternumArmorEditorClient implements ClientModInitializer {
	/** In walk mode the session ends if the player wanders further than this from the stand. */
	private static final double WALK_MAX_DISTANCE = io.github.maxxam230.aeternum_armoreditor.AeternumArmorEditor.SESSION_MAX_DISTANCE;
	/** Extra reach used to decide whether the editor can come back (matches the server's buffer). */
	private static final double REOPEN_REACH_BUFFER = 3.0;

	/** Ticks the "sneak + right-click to edit" hint has been showing; refreshed while still relevant. */
	private int hintTicks;
	private int walkTicks;

	@Override
	public void onInitializeClient() {
		EditorKeys.register();
		MenuScreens.register(AeternumArmorEditor.EQUIPMENT_MENU, StandEquipmentScreen::new);

		// Only claim the click when the server has the mod too; otherwise vanilla armor stand behaviour is kept.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide()
					&& AeternumArmorEditor.isEditGesture(player, hand, entity)
					&& ClientPlayNetworking.canSend(UpdateStandPayload.TYPE)) {
				return InteractionResult.SUCCESS; // sends the interact packet; the server decides whether to open
			}
			return InteractionResult.PASS;
		});

		ClientPlayNetworking.registerGlobalReceiver(OpenEditorPayload.TYPE, (payload, context) -> {
			Minecraft minecraft = context.client();
			if (minecraft.level != null && minecraft.level.getEntity(payload.entityId()) instanceof ArmorStand stand) {
				EditorSession previous = EditorSession.active();
				if (previous != null) {
					previous.close(); // e.g. sneak-clicking another stand while in walk mode
				}
				minecraft.gui.setScreen(EditorScreens.create(new EditorSession(stand, payload)));
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			this.tickSession(minecraft);
			this.showHint(minecraft);
		});
	}

	/** Walk mode and clean-up: a session must always have one of our screens open, or be walking. */
	private void tickSession(Minecraft minecraft) {
		EditorSession session = EditorSession.active();
		if (session == null) {
			// Clicks of the walk key made while no session is walking must not pile up.
			while (EditorKeys.HIDE.consumeClick()) {
			}
			this.walkTicks = 0;
			return;
		}
		Screen screen = minecraft.gui.screen();
		if (!session.isWalking()) {
			if (session.equipmentPending > 0) {
				session.equipmentPending--;
			}
			// The equipment menu was closed by the server, or something replaced our screens: end cleanly.
			if (screen == null && session.equipmentPending <= 0) {
				session.close();
			}
			return;
		}

		if (screen != null) {
			// Opened the inventory, chat, pause menu… while walking: walk mode (and the session) ends.
			session.close();
			return;
		}
		if (minecraft.player == null || session.stand.isRemoved()) {
			session.close();
			minecraft.gui.hud.setOverlayMessage(Component.translatable("message.aeternum-armoreditor.gone"), false);
			return;
		}
		if (minecraft.player.distanceTo(session.stand) > WALK_MAX_DISTANCE) {
			session.close();
			minecraft.gui.hud.setOverlayMessage(Component.translatable("message.aeternum-armoreditor.walk_ended"), false);
			return;
		}
		session.flushTick();

		if (this.walkTicks > 0 && EditorKeys.HIDE.consumeClick()) {
			while (EditorKeys.HIDE.consumeClick()) {
			}
			if (minecraft.player.isWithinEntityInteractionRange(session.stand, REOPEN_REACH_BUFFER)) {
				Screen back = session.walkScreen;
				session.walkScreen = null;
				this.walkTicks = 0;
				minecraft.gui.setScreen(back);
				return;
			}
			minecraft.gui.hud.setOverlayMessage(Component.translatable("message.aeternum-armoreditor.walk_closer"), false);
			this.walkTicks = 1;
			return;
		}
		if (this.walkTicks == 0) {
			// The key press that started walk mode may still be counted; drop it.
			while (EditorKeys.HIDE.consumeClick()) {
			}
		}
		// Close to the limit: warn before the session ends.
		double distance = minecraft.player.distanceTo(session.stand);
		if (distance > WALK_MAX_DISTANCE - 4.0) {
			if (this.walkTicks % 10 == 0) {
				minecraft.gui.hud.setOverlayMessage(Component.translatable("message.aeternum-armoreditor.walk_far",
						(int) Math.ceil(distance), (int) WALK_MAX_DISTANCE), false);
			}
			this.walkTicks++;
			return;
		}
		// Keep the walk-mode reminder up, alternating with a tip now and then.
		if (this.walkTicks % 40 == 0) {
			int cycle = this.walkTicks / 40;
			Component message = cycle % 3 == 2
					? HintBar.hint(HintBar.Context.WALK, cycle / 3)
					: Component.translatable("message.aeternum-armoreditor.walk_mode", EditorKeys.HIDE.getTranslatedKeyMessage());
			minecraft.gui.hud.setOverlayMessage(message, false);
		}
		this.walkTicks++;
	}

	/** While sneaking with an empty hand and looking at an armor stand, remind the player how to open the editor. */
	private void showHint(Minecraft minecraft) {
		EditorSession session = EditorSession.active();
		boolean relevant = ClientConfig.get().showHint
				&& (session == null || !session.isWalking())
				&& minecraft.gui.screen() == null
				&& minecraft.player != null
				&& minecraft.player.isShiftKeyDown()
				&& minecraft.player.getMainHandItem().isEmpty()
				&& minecraft.hitResult instanceof EntityHitResult hit
				&& hit.getEntity() instanceof ArmorStand stand
				&& !stand.isMarker()
				&& ClientPlayNetworking.canSend(UpdateStandPayload.TYPE);
		if (!relevant) {
			this.hintTicks = 0;
			return;
		}
		// Re-post every couple of seconds so it stays up without flickering.
		if (this.hintTicks % 40 == 0) {
			minecraft.gui.hud.setOverlayMessage(Component.translatable("message.aeternum-armoreditor.hint",
					minecraft.options.keyShift.getTranslatedKeyMessage(), minecraft.options.keyUse.getTranslatedKeyMessage()), false);
		}
		this.hintTicks++;
	}
}
