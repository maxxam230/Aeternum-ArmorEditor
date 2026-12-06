package io.github.maxxam230.aeternum_armoreditor.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * Six equipment slots (head, chest, legs, feet, main hand, off hand) drawn like inventory slots.
 * Used by the editor (showing the real stand; a click opens the equipment menu) and by the library
 * (showing preview items; a click picks an item, a right-click clears it).
 */
public class EquipmentRow extends AbstractWidget {
	public static final int SLOT = 18;
	private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");
	private static final Identifier[] EMPTY_ICONS = {
			Identifier.withDefaultNamespace("container/slot/helmet"),
			Identifier.withDefaultNamespace("container/slot/chestplate"),
			Identifier.withDefaultNamespace("container/slot/leggings"),
			Identifier.withDefaultNamespace("container/slot/boots"),
			Identifier.withDefaultNamespace("container/slot/sword"),
			Identifier.withDefaultNamespace("container/slot/shield"),
	};
	private static final String[] SLOT_KEYS = {"head", "chest", "legs", "feet", "mainhand", "offhand"};

	private final IntFunction<ItemStack> items;
	private final IntConsumer onClickSlot;
	private final @Nullable IntConsumer onRightClickSlot;
	private final Component hint;
	private int highlighted = -1;
	private java.util.function.BooleanSupplier locked = () -> false;

	public EquipmentRow(int x, int y, IntFunction<ItemStack> items, IntConsumer onClickSlot,
						@Nullable IntConsumer onRightClickSlot, Component hint) {
		super(x, y, SLOT * 6, SLOT, Component.translatable("gui.aeternum-armoreditor.equipment"));
		this.items = items;
		this.onClickSlot = onClickSlot;
		this.onRightClickSlot = onRightClickSlot;
		this.hint = hint;
	}

	/** Shows a padlock when the stand's items are locked ("Lock items"). */
	public void setLocked(java.util.function.BooleanSupplier locked) {
		this.locked = locked;
	}

	/** Marks a slot as selected (e.g. while the item picker is open for it); -1 for none. */
	public void setHighlighted(int slot) {
		this.highlighted = slot;
	}

	public static Component slotName(int slot) {
		return Component.translatable("gui.aeternum-armoreditor.slot." + SLOT_KEYS[slot]);
	}

	/** The silhouette sprite shown in an empty slot. */
	public static Identifier emptyIcon(int slot) {
		return EMPTY_ICONS[slot];
	}

	private int slotAt(double mouseX) {
		return (int) ((mouseX - this.getX()) / SLOT);
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		int hovered = this.isHovered() ? this.slotAt(mouseX) : -1;
		boolean isLocked = this.locked.getAsBoolean();
		for (int i = 0; i < 6; i++) {
			int x = this.getX() + i * SLOT;
			int y = this.getY();
			UiDraw.slot(graphics, x, y);
			ItemStack stack = this.items.apply(i);
			if (stack.isEmpty()) {
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, EMPTY_ICONS[i], x + 1, y + 1, 16, 16);
			} else {
				graphics.item(stack, x + 1, y + 1);
				graphics.itemDecorations(Minecraft.getInstance().font, stack, x + 1, y + 1);
			}
			if (!this.active) {
				graphics.fill(x + 1, y + 1, x + 17, y + 17, 0x808B8B8B);
			} else if (i == hovered || i == this.highlighted) {
				graphics.fill(x + 1, y + 1, x + 17, y + 17, 0x80FFFFFF);
			}
			if (isLocked) {
				UiDraw.slotLock(graphics, x, y);
			}
		}
		if (hovered >= 0 && hovered < 6) {
			ItemStack stack = this.items.apply(hovered);
			List<Component> lines = new ArrayList<>();
			lines.add(stack.isEmpty() ? slotName(hovered) : stack.getHoverName());
			if (isLocked) {
				lines.add(Component.translatable("gui.aeternum-armoreditor.lock_items.marker").withStyle(ChatFormatting.GOLD));
			}
			lines.add((this.active ? this.hint : Component.translatable("gui.aeternum-armoreditor.disabled_by_server"))
					.copy().withStyle(ChatFormatting.GRAY));
			UiDraw.tooltip(graphics, Minecraft.getInstance().font, lines, mouseX, mouseY);
		}
		if (this.active && hovered >= 0) {
			graphics.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
		}
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo buttonInfo) {
		return buttonInfo.button() == InputConstants.MOUSE_BUTTON_LEFT
				|| (this.onRightClickSlot != null && buttonInfo.button() == InputConstants.MOUSE_BUTTON_RIGHT);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		int slot = this.slotAt(event.x());
		if (slot < 0 || slot >= 6) {
			return;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && this.onRightClickSlot != null) {
			this.onRightClickSlot.accept(slot);
		} else {
			this.onClickSlot.accept(slot);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, this.getMessage());
	}
}
