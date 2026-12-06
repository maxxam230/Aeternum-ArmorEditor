package io.github.maxxam230.aeternum_armoreditor.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A small vertical menu of buttons drawn above everything else (after {@code nextStratum}), so it sits
 * over 3D previews. The owning screen forwards clicks to it first; a click outside closes it.
 */
final class PopupMenu {
	record Item(Component label, Runnable action, boolean active, @Nullable Component tooltip) {
		Item(Component label, Runnable action) {
			this(label, action, true, null);
		}
	}

	private static final int ROW = 18;

	private final List<Button> buttons = new ArrayList<>();
	private final int x;
	private final int y;
	private final int w;
	private final int h;
	private final Runnable onClose;

	/**
	 * @param anchorX the menu is centred on this x
	 * @param anchorTop the menu opens above this y (or below {@code anchorBottom} when there is no room)
	 */
	PopupMenu(List<Item> items, int width, int anchorX, int anchorTop, int anchorBottom, int screenW, int screenH, Runnable onClose) {
		this.onClose = onClose;
		this.w = width + 6;
		this.h = items.size() * ROW + 4;
		this.x = Mth.clamp(anchorX - this.w / 2, 2, Math.max(2, screenW - this.w - 2));
		this.y = anchorTop - this.h - 2 >= 2 ? anchorTop - this.h - 2 : Math.min(anchorBottom + 2, Math.max(2, screenH - this.h - 2));
		for (int i = 0; i < items.size(); i++) {
			Item item = items.get(i);
			Button button = Button.builder(item.label(), b -> {
				this.onClose.run();
				item.action().run();
			}).bounds(this.x + 3, this.y + 3 + i * ROW, width, 16).build();
			button.active = item.active();
			if (item.tooltip() != null) {
				button.setTooltip(Tooltip.create(item.tooltip()));
			}
			this.buttons.add(button);
		}
	}

	void extract(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		graphics.nextStratum();
		UiDraw.panel(graphics, this.x, this.y, this.w, this.h);
		for (Button button : this.buttons) {
			button.extractRenderState(graphics, mouseX, mouseY, a);
		}
	}

	/** Always consumes the click: runs a button, or closes the menu when clicking elsewhere. */
	boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (Button button : this.buttons) {
			if (button.isMouseOver(event.x(), event.y())) {
				button.mouseClicked(event, doubleClick);
				return true;
			}
		}
		this.onClose.run();
		return true;
	}
}
