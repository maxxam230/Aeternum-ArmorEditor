package io.github.maxxam230.aeternum_armoreditor.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * A small popup grid of the items in the player's inventory, for choosing a library preview item.
 * Only copies are used; nothing in the inventory is moved.
 */
public final class ItemPickerPopup {
	private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");
	private static final int COLUMNS = 9;
	private static final int MAX_ROWS = 4;
	private static final int CELL = 18;

	/** What a click did. */
	public sealed interface Result permits Pick, Close, Nothing {
	}

	public record Pick(ItemStack stack) implements Result {
	}

	public record Close() implements Result {
	}

	public record Nothing() implements Result {
	}

	public final int slot;
	private final Component title;
	/** Cell 0 is "empty"; the rest are distinct inventory items. */
	private final List<ItemStack> items = new ArrayList<>();
	private final int x;
	private final int y;
	private final int w;
	private final int h;
	private final int rows;
	private final int visibleRows;
	private int scrollRow;

	public ItemPickerPopup(int slot, Component slotName, Inventory inventory, Predicate<ItemStack> fits,
					List<ItemStack> first, int anchorX, int anchorY, int screenW, int screenH) {
		this.slot = slot;
		this.title = Component.translatable("gui.aeternum-armoreditor.library.pick", slotName);
		this.items.add(ItemStack.EMPTY);
		// Items listed first (e.g. what the stand holds), then the inventory.
		for (ItemStack stack : first) {
			this.addUnique(stack);
		}
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (!stack.isEmpty() && fits.test(stack)) {
				this.addUnique(stack);
			}
		}
		this.rows = (this.items.size() + COLUMNS - 1) / COLUMNS;
		this.visibleRows = Math.min(this.rows, MAX_ROWS);
		this.w = COLUMNS * CELL + 8;
		this.h = 16 + this.visibleRows * CELL + (this.items.size() == 1 ? 12 : 0) + 6;
		// Above the slot that opened it, kept on screen.
		this.x = Mth.clamp(anchorX - this.w / 2, 2, Math.max(2, screenW - this.w - 2));
		int above = anchorY - this.h - 4;
		this.y = above >= 2 ? above : Math.min(anchorY + CELL + 4, Math.max(2, screenH - this.h - 2));
	}

	private void addUnique(ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}
		for (ItemStack existing : this.items) {
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack)) {
				return;
			}
		}
		this.items.add(stack.copyWithCount(1));
	}

	private @Nullable Integer cellAt(double mx, double my) {
		int gx = this.x + 4;
		int gy = this.y + 16;
		if (mx < gx || my < gy || mx >= gx + COLUMNS * CELL || my >= gy + this.visibleRows * CELL) {
			return null;
		}
		int index = ((int) (my - gy) / CELL + this.scrollRow) * COLUMNS + (int) (mx - gx) / CELL;
		return index < this.items.size() ? index : null;
	}

	public boolean isMouseOver(double mx, double my) {
		return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
	}

	/** Only a left click on an item cell picks; a right click, or a click anywhere else, closes the popup. */
	public Result click(double mx, double my, int button) {
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return new Close();
		}
		Integer index = this.cellAt(mx, my);
		return index == null ? new Close() : new Pick(this.items.get(index).copy());
	}

	public void scroll(double amount) {
		this.scrollRow = Mth.clamp(this.scrollRow - (int) Math.signum(amount), 0, Math.max(0, this.rows - this.visibleRows));
	}

	public void extract(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		UiDraw.panel(g, this.x, this.y, this.w, this.h);
		g.text(font, font.substrByWidth(this.title, this.w - 10).getString(), this.x + 5, this.y + 5, UiDraw.textDark(), false);
		Integer hovered = this.cellAt(mouseX, mouseY);
		int gx = this.x + 4;
		int gy = this.y + 16;
		for (int r = 0; r < this.visibleRows; r++) {
			for (int c = 0; c < COLUMNS; c++) {
				int index = (r + this.scrollRow) * COLUMNS + c;
				if (index >= this.items.size()) {
					break;
				}
				int cx = gx + c * CELL;
				int cy = gy + r * CELL;
				UiDraw.slot(g, cx, cy);
				ItemStack stack = this.items.get(index);
				if (stack.isEmpty()) {
					g.text(font, "✘", cx + 6, cy + 5, 0xFFB03030, false);
				} else {
					g.item(stack, cx + 1, cy + 1);
				}
				if (hovered != null && hovered == index) {
					g.fill(cx + 1, cy + 1, cx + 17, cy + 17, UiDraw.modern() ? 0x50FFFFFF : 0x80FFFFFF);
				}
			}
		}
		if (this.rows > this.visibleRows) {
			// Scrollbar along the right edge.
			int trackY = gy;
			int trackH = this.visibleRows * CELL;
			int barH = Math.max(6, trackH * this.visibleRows / this.rows);
			int barY = trackY + (trackH - barH) * this.scrollRow / Math.max(1, this.rows - this.visibleRows);
			g.fill(this.x + this.w - 3, barY, this.x + this.w - 1, barY + barH, UiDraw.modern() ? ModernTheme.ACCENT : 0xFF6B6B6B);
		}
		if (this.items.size() == 1) {
			g.text(font, Component.translatable("gui.aeternum-armoreditor.library.pick.empty_inventory"),
					this.x + 5, gy + CELL + 2, UiDraw.textMuted(), false);
		}
		if (hovered != null) {
			ItemStack stack = this.items.get(hovered);
			g.setTooltipForNextFrame(stack.isEmpty()
					? Component.translatable("gui.aeternum-armoreditor.library.pick.clear").withStyle(ChatFormatting.GRAY)
					: stack.getHoverName(), mouseX, mouseY);
		}
	}
}
