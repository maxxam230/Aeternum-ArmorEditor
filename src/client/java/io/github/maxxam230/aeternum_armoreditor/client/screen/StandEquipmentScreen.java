package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.menu.StandEquipmentMenu;
import io.github.maxxam230.aeternum_armoreditor.network.StandActionPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The stand's equipment next to the player's inventory, like a chest. Items move with the normal
 * container controls (click, drag, shift-click, number keys); the server does the actual moving.
 */
public class StandEquipmentScreen extends AbstractContainerScreen<StandEquipmentMenu> implements io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin.Themed {
	private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");
	/** The 3D stand box between the armour column and the hand slots. */
	private static final int PREVIEW_X0 = 26;
	private static final int PREVIEW_Y0 = 8;
	private static final int PREVIEW_X1 = 75;
	private static final int PREVIEW_Y1 = 78;

	private final HintBar hints = new HintBar(HintBar.Context.EQUIPMENT);

	public StandEquipmentScreen(StandEquipmentMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, 176, 172);
		this.titleLabelX = 98;
		this.titleLabelY = 8;
		this.inventoryLabelY = 80; // below the stand slots, which end at y 79
	}

	private @Nullable EditorSession session() {
		EditorSession session = EditorSession.active();
		return session != null && session.stand == this.menu.stand() ? session : null;
	}

	@Override
	protected void init() {
		super.init();
		EditorSession session = this.session();
		if (session != null) {
			session.equipmentPending = 0; // arrived
		}
		Button swap = this.addRenderableWidget(Button.builder(Component.translatable("gui.aeternum-armoreditor.swap_hands"), b -> {
					EditorSession s = this.session();
					if (s != null) {
						s.sendAction(StandActionPayload.Action.SWAP_HANDS);
						EditorSession.playClick();
					}
				})
				.bounds(this.leftPos + 97, this.topPos + 17, 76, 16)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.swap_hands.tooltip")))
				.build());
		swap.active = session != null;
		// Hand slots need arms; offer the switch right here instead of only refusing the item.
		ToggleWidget arms = this.addRenderableWidget(new ToggleWidget(this.leftPos + 97, this.topPos + 35, 76,
				Component.translatable("gui.aeternum-armoreditor.show_arms"),
				() -> session != null ? session.state.showArms : this.menu.stand() != null && this.menu.stand().showArms(),
				v -> {
					if (session != null) {
						session.beginEdit();
						session.state.showArms = v;
						session.changed();
						session.flush();
					}
				}));
		arms.active = session != null;
		// Lock items: strangers can't take or swap the stand's items by right-clicking it.
		ToggleWidget lock = this.addRenderableWidget(new ToggleWidget(this.leftPos + 97, this.topPos + 50, 76,
				Component.translatable("gui.aeternum-armoreditor.lock_items"),
				() -> session != null && session.state.itemsLocked,
				v -> {
					if (session != null) {
						session.beginEdit();
						session.state.itemsLocked = v;
						session.changed();
						session.flush();
					}
				}));
		lock.active = session != null && session.allowsItemLock();
		lock.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(session != null && !session.allowsItemLock()
				? "gui.aeternum-armoreditor.disabled_by_server" : "gui.aeternum-armoreditor.lock_items.tooltip")));
		this.addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> this.onClose())
				.bounds(this.leftPos + 97, this.topPos + 66, 76, 16)
				.build());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int x = this.leftPos;
		int y = this.topPos;
		UiDraw.panel(graphics, x, y, this.imageWidth, this.imageHeight);
		for (Slot slot : this.menu.slots) {
			UiDraw.slot(graphics, x + slot.x - 1, y + slot.y - 1);
		}
		// Tint stand slots that can't take items right now: hands without arms, or the carried item not fitting.
		ArmorStand tintStand = this.menu.stand();
		ItemStack carried = this.menu.getCarried();
		for (int i = 0; i < StandEquipmentMenu.STAND_SLOTS && tintStand != null; i++) {
			Slot slot = this.menu.slots.get(i);
			boolean noArms = i >= 4 && !tintStand.showArms();
			boolean wontFit = !carried.isEmpty() && !this.menu.fits(i, carried);
			if (noArms || wontFit) {
				graphics.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0x60E04040);
			}
		}

		int x0 = x + PREVIEW_X0;
		int y0 = y + PREVIEW_Y0;
		int x1 = x + PREVIEW_X1;
		int y1 = y + PREVIEW_Y1;
		UiDraw.inset(graphics, x0, y0, x1, y1, false);
		ArmorStand stand = this.menu.stand();
		if (stand != null) {
			EditorSession session = this.session();
			StandState state = session != null ? session.state : StandState.of(stand);
			int floorY = y1 - 8;
			UiDraw.floor(graphics, (x0 + x1) / 2, floorY, 18);
			// Turn slowly towards the mouse, like the player model in the inventory.
			float yaw = -25.0F + (float) (mouseX - (x0 + x1) / 2) * 0.4F;
			UiDraw.View view = new UiDraw.View(x0 + 1, y0 + 1, x1 - 1, y1 - 1, floorY, yaw, -8.0F, state.small ? 52.0F : 30.0F);
			UiDraw.stand(graphics, stand, state, view, 0.0F);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics, int xm, int ym) {
		graphics.text(this.font, this.title, this.titleLabelX, this.titleLabelY, UiDraw.textDark(), false);
		graphics.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, UiDraw.textDark(), false);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		EditorSession session = this.session();
		if (session != null && session.state.itemsLocked) {
			for (int i = 0; i < StandEquipmentMenu.STAND_SLOTS; i++) {
				Slot slot = this.menu.slots.get(i);
				UiDraw.slotLock(graphics, this.leftPos + slot.x - 1, this.topPos + slot.y - 1);
			}
		}
		this.explainHoveredSlot(graphics, mouseX, mouseY);
		this.hints.extract(graphics, this.font, this.leftPos, this.topPos, this.imageWidth, this.imageHeight, this.width, this.height, mouseX, mouseY);
	}

	/** Says why a stand slot won't take an item, instead of silently refusing it. */
	private void explainHoveredSlot(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int index = this.hoveredSlot != null ? this.menu.slots.indexOf(this.hoveredSlot) : -1;
		ArmorStand stand = this.menu.stand();
		if (index < 0 || index >= StandEquipmentMenu.STAND_SLOTS || stand == null) {
			return;
		}
		ItemStack carried = this.menu.getCarried();
		Component reason = null;
		if (index >= 4 && !stand.showArms() && (!carried.isEmpty() || !this.hoveredSlot.hasItem())) {
			reason = Component.translatable("gui.aeternum-armoreditor.equipment.needs_arms");
		} else if (!carried.isEmpty() && !this.menu.fits(index, carried)) {
			reason = Component.translatable("gui.aeternum-armoreditor.equipment.does_not_fit");
		}
		if (reason != null) {
			graphics.setComponentTooltipForNextFrame(this.font, java.util.List.of(
					EquipmentRow.slotName(index), reason.copy().withStyle(net.minecraft.ChatFormatting.RED)), mouseX, mouseY);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (this.hints.mouseClicked(event.x(), event.y())) {
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		EditorSession session = this.session();
		if (session != null) {
			session.flushTick();
		}
	}

	@Override
	public void onClose() {
		EditorSession session = this.session();
		Screen back = session != null ? session.equipmentReturn : null;
		super.onClose(); // closes the menu on the server
		if (session != null && back != null && EditorSession.active() == session) {
			session.equipmentReturn = null;
			this.minecraft.gui.setScreen(back);
		}
	}
}
