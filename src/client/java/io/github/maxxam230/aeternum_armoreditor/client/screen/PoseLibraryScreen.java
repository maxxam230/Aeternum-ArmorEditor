package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import io.github.maxxam230.aeternum_armoreditor.client.EditorKeys;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.client.library.PlayerLibrary;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import java.util.function.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A visual library of pose cards: built-in presets by category, plus the player's own saved presets. */
public class PoseLibraryScreen extends Screen implements io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin.Themed {
	private static final int GAP_X = 8;
	private static final int GAP_Y = 4;
	private static final int FOOTER_H = 28;
	private static final int MAX_COLUMNS = 6;
	private static final int MAX_ROWS = 3;

	// Layout, recomputed in init() from the screen size so the library fits at every GUI scale.
	private int columns = 4;
	private int rows = 2;
	private int panelW;
	private int panelH;
	private int cardsTop;
	/** Short screens / narrow panels: one header row with a ◀ category ▶ picker instead of the tab row. */
	private boolean compactHeader;
	private final List<LibraryModel.Tab> visibleTabs = new ArrayList<>();

	private final EditorHost editor;
	private final EditorSession session;
	private LibraryModel.Tab tab;
	private final LibraryModel.HoverPreview hover;
	private int page;
	private String search = "";
	private int left;
	private int top;
	private EditBox searchBox;
	private final List<PresetCard> cards = new ArrayList<>();
	private final List<Button> menuButtons = new ArrayList<>();
	private @Nullable PresetCard menuCard;
	private @Nullable MenuBackground menuBackground;
	private Button prevPage;
	private Button nextPage;
	private boolean narrowFooter;
	private EquipmentRow previewRow;
	private @Nullable ItemPickerPopup picker;
	/** The category dropdown of the compact header. */
	private @Nullable PopupMenu categoryMenu;
	private final HintBar hints = new HintBar(HintBar.Context.LIBRARY);

	public PoseLibraryScreen(EditorHost editor, EditorSession session) {
		super(Component.translatable("gui.aeternum-armoreditor.library.title"));
		this.editor = editor;
		this.session = session;
		this.tab = LibraryModel.initialTab();
		this.hover = new LibraryModel.HoverPreview(session);
	}

	@Override
	protected void init() {
		this.visibleTabs.clear();
		this.visibleTabs.addAll(LibraryModel.visibleTabs());
		this.columns = Mth.clamp((this.width - 8 - 16 + GAP_X) / (PresetCard.WIDTH + GAP_X), 2, MAX_COLUMNS);
		this.panelW = 16 + this.columns * PresetCard.WIDTH + (this.columns - 1) * GAP_X;
		int tabsWidth = (this.visibleTabs.size() - 1) * 3;
		for (LibraryModel.Tab t : this.visibleTabs) {
			tabsWidth += this.font.width(tabLabel(t)) + 10;
		}
		// The full header (title row, then a tab row) needs 46px. Use the one-row header when the screen is
		// too short for two rows of cards with it, or when the tabs don't fit at their label widths.
		this.compactHeader = tabsWidth > this.panelW - 16
				|| this.height - 4 < 46 + 2 * (PresetCard.HEIGHT + GAP_Y) + FOOTER_H;
		this.cardsTop = this.compactHeader ? 24 : 46;
		this.rows = Mth.clamp((this.height - 4 - this.cardsTop - FOOTER_H) / (PresetCard.HEIGHT + GAP_Y), 1, MAX_ROWS);
		this.panelH = this.cardsTop + this.rows * (PresetCard.HEIGHT + GAP_Y) + FOOTER_H;
		this.left = (this.width - this.panelW) / 2;
		this.top = Math.max(0, (this.height - this.panelH - 14) / 2); // room for the hint strip
		this.menuCard = null;
		this.picker = null;
		this.categoryMenu = null;
		this.menuButtons.clear();

		String previous = this.searchBox != null ? this.searchBox.getValue() : this.search;
		int searchW = this.compactHeader ? Math.min(110, (this.panelW - 16) / 2 - 4) : 110;
		this.searchBox = new EditBox(this.font, this.left + this.panelW - 8 - searchW, this.top + 5, searchW, 14,
				Component.translatable("gui.aeternum-armoreditor.library.search"));
		this.searchBox.setHint(Component.translatable("gui.aeternum-armoreditor.library.search").withStyle(ChatFormatting.GRAY));
		this.searchBox.setValue(previous);
		this.searchBox.setResponder(value -> {
			this.search = value;
			this.page = 0;
			this.rebuildCards();
		});
		this.addRenderableWidget(this.searchBox);

		if (this.compactHeader) {
			// ◀ Category ▶ in the space left of the search box; the label is drawn in extractBackground.
			int pickerW = this.pickerWidth();
			this.addRenderableWidget(Button.builder(Component.literal("◀"), b -> this.cycleTab(-1))
					.bounds(this.left + 8, this.top + 4, 16, 16).build());
			this.addRenderableWidget(Button.builder(Component.literal("▶"), b -> this.cycleTab(1))
					.bounds(this.left + 8 + pickerW - 16, this.top + 4, 16, 16).build());
			// The category name is a dropdown listing every category, so the tabs are easy to find.
			this.addRenderableWidget(Button.builder(tabLabel(this.tab).copy().append(" ▾"), b -> this.openCategoryMenu())
					.bounds(this.left + 8 + 17, this.top + 4, pickerW - 34, 16)
					.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.library.categories.tooltip")))
					.build());
		} else {
			int x = this.left + 8;
			for (LibraryModel.Tab t : this.visibleTabs) {
				int w = this.font.width(tabLabel(t)) + 10;
				Button button = Button.builder(this.tabMessage(t), b -> this.selectTab(t)).bounds(x, this.top + 24, w, 18).build();
				button.setOverrideRenderHighlightedSprite(() -> this.tab == t || button.isHoveredOrFocused());
				this.addRenderableWidget(button);
				x += w + 3;
			}
		}

		int footerY = this.top + this.panelH - 26;
		// Narrow panels (3 columns) squeeze the footer: smaller arrows and a shorter Back button.
		this.narrowFooter = this.panelW < 300;
		int arrowW = this.narrowFooter ? 16 : 20;
		int pageTextW = this.narrowFooter ? 30 : 46;
		this.prevPage = this.addRenderableWidget(Button.builder(Component.literal("◀"), b -> this.turnPage(-1))
				.bounds(this.left + 8, footerY, arrowW, 20).build());
		this.nextPage = this.addRenderableWidget(Button.builder(Component.literal("▶"), b -> this.turnPage(1))
				.bounds(this.left + 8 + arrowW + pageTextW, footerY, arrowW, 20).build());

		// Preview items: what every card holds/wears. Copies only; nothing is taken from the inventory.
		int slotsX = this.left + 8 + 2 * arrowW + pageTextW + 4;
		this.previewRow = this.addRenderableWidget(new EquipmentRow(slotsX, footerY + 1, i -> LibraryModel.PREVIEW_GEAR[i],
				this::openPicker, slot -> this.setPreview(slot, ItemStack.EMPTY),
				Component.translatable("gui.aeternum-armoreditor.library.preview_slot.hint")));
		this.addRenderableWidget(Button.builder(Component.literal("⟲"), b -> this.useStandGear())
				.bounds(slotsX + EquipmentRow.SLOT * 6 + 2, footerY + 1, 18, 18)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.library.use_gear.tooltip")))
				.build());
		int backX = slotsX + EquipmentRow.SLOT * 6 + 2 + 18 + 4;
		int backW = Math.min(70, this.left + this.panelW - 8 - backX);
		this.addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> this.onClose())
				.bounds(this.left + this.panelW - 8 - backW, footerY, backW, 20).build());

		this.rebuildCards();
	}

	private void setPreview(int slot, ItemStack stack) {
		LibraryModel.setPreview(slot, stack);
		EditorSession.playClick();
		this.rebuildCards();
	}

	/** Fills the preview slots with what the real stand has; a second click (when they match) clears them. */
	private void useStandGear() {
		LibraryModel.useStandGear(this.session.stand);
		EditorSession.playClick();
		this.rebuildCards();
	}

	private void openPicker(int slot) {
		this.endHoverPreview();
		this.closeMenu();
		Predicate<ItemStack> fits = LibraryModel.fitsPreviewSlot(this.session.stand, slot);
		int anchorX = this.previewRow.getX() + slot * EquipmentRow.SLOT + EquipmentRow.SLOT / 2;
		this.picker = new ItemPickerPopup(slot, EquipmentRow.slotName(slot), this.minecraft.player.getInventory(), fits,
				LibraryModel.pickerFirst(this.session.stand, slot), anchorX, this.previewRow.getY(), this.width, this.height);
		this.previewRow.setHighlighted(slot);
		EditorSession.playClick();
	}

	private void closePicker() {
		this.picker = null;
		if (this.previewRow != null) {
			this.previewRow.setHighlighted(-1);
		}
	}


	private static Component tabLabel(LibraryModel.Tab tab) {
		return tab.label();
	}

	private Component tabMessage(LibraryModel.Tab t) {
		return this.tab == t ? tabLabel(t).copy().withStyle(ChatFormatting.YELLOW) : tabLabel(t);
	}

	private void selectTab(LibraryModel.Tab t) {
		this.tab = t;
		LibraryModel.lastTab = t;
		this.page = 0;
		this.rebuildWidgets();
	}

	private int pickerWidth() {
		return this.panelW - 16 - this.searchBox.getWidth() - 6;
	}

	private void openCategoryMenu() {
		this.endHoverPreview();
		this.closeMenu();
		int width = 40;
		List<PopupMenu.Item> items = new ArrayList<>();
		for (LibraryModel.Tab t : this.visibleTabs) {
			width = Math.max(width, this.font.width(tabLabel(t)) + 12);
			items.add(new PopupMenu.Item(this.tabMessage(t), () -> this.selectTab(t)));
		}
		int ax = this.left + 8 + this.pickerWidth() / 2;
		this.categoryMenu = new PopupMenu(items, width, ax, this.top + 4, this.top + 20, this.width, this.height, () -> this.categoryMenu = null);
		EditorSession.playClick();
	}

	private void cycleTab(int direction) {
		int i = Math.max(0, this.visibleTabs.indexOf(this.tab));
		this.selectTab(this.visibleTabs.get(Math.floorMod(i + direction, this.visibleTabs.size())));
	}

	private void turnPage(int direction) {
		this.page += direction;
		this.rebuildCards();
	}

	private List<PresetCard.Model> models() {
		return LibraryModel.models(this.tab, this.search);
	}

	private void rebuildCards() {
		this.closeMenu();
		for (PresetCard card : this.cards) {
			this.removeWidget(card);
		}
		this.cards.clear();

		List<PresetCard.Model> models = this.models();
		int perPage = this.columns * this.rows;
		int pages = Math.max(1, (models.size() + perPage - 1) / perPage);
		this.page = Math.max(0, Math.min(this.page, pages - 1));
		this.prevPage.active = this.page > 0;
		this.nextPage.active = this.page < pages - 1;

		ItemStack[] previewGear = LibraryModel.previewGear();
		for (int i = 0; i < perPage; i++) {
			int index = this.page * perPage + i;
			if (index >= models.size()) {
				break;
			}
			int cx = this.left + 8 + (i % this.columns) * (PresetCard.WIDTH + GAP_X);
			int cy = this.top + this.cardsTop + (i / this.columns) * (PresetCard.HEIGHT + GAP_Y);
			PresetCard.Model model = models.get(index);
			PresetCard card = new PresetCard(cx, cy, model, previewGear, this::apply, model.isSaved() ? this::openMenu : null);
			card.setTooltip(Tooltip.create(model.isSaved()
					? Component.translatable("gui.aeternum-armoreditor.library.card.saved_tooltip")
					: Component.translatable("gui.aeternum-armoreditor.library.card.tooltip")));
			this.cards.add(this.addRenderableWidget(card));
		}
	}

	private int pageCount() {
		int perPage = this.columns * this.rows;
		return Math.max(1, (this.models().size() + perPage - 1) / perPage);
	}

	// ------------------------------------------------------------------ hover preview

	private void tickHoverPreview() {
		PresetCard hovered = null;
		if (this.picker == null && this.categoryMenu == null && this.menuButtons.isEmpty()) {
			for (PresetCard card : this.cards) {
				if (card.isHovered()) {
					hovered = card;
					break;
				}
			}
		}
		this.hover.tick(hovered != null ? hovered.model() : null);
	}

	private void endHoverPreview() {
		this.hover.end();
	}

	// ------------------------------------------------------------------ actions


	private void apply(PresetCard card) {
		this.endHoverPreview();
		this.editor.controller().applyModel(card.model());
		this.editor.returnFromChild();
	}

	private void openMenu(PresetCard card) {
		this.endHoverPreview(); // "Update with current" must save the real pose, not the previewed one
		this.closeMenu();
		this.menuCard = card;
		PlayerLibrary.Entry entry = card.model().entry();
		if (entry == null) {
			return;
		}
		int mx = Math.min(card.getX() + 8, this.left + this.panelW - 8 - 100);
		int my = Math.min(card.getY() + 14, this.top + this.panelH - 4 * 18 - 6);
		this.menuBackground = new MenuBackground(mx - 3, my - 3, 106, 4 * 18 + 4);
		this.menuButton(mx, my, "apply", () -> this.apply(card));
		this.menuButton(mx, my + 18, "rename", () -> this.minecraft.gui.setScreen(SavePresetScreen.rename(this, this.session, entry)));
		this.menuButton(mx, my + 36, "update", () -> {
			PlayerLibrary.get().update(entry, this.session.state, this.session.stand);
			EditorSession.playClick();
			this.rebuildWidgets();
		});
		this.menuButton(mx, my + 54, "delete", () -> this.minecraft.gui.setScreen(new ConfirmScreen(
				confirmed -> {
					if (confirmed) {
						PlayerLibrary.get().remove(entry);
						if (PlayerLibrary.get().isEmpty() && this.tab == LibraryModel.Tab.MINE) {
							this.tab = LibraryModel.Tab.ALL;
						}
					}
					this.minecraft.gui.setScreen(this);
				},
				Component.translatable("gui.aeternum-armoreditor.library.delete.title"),
				Component.translatable("gui.aeternum-armoreditor.library.delete.message", entry.name))));
	}

	private void menuButton(int x, int y, String key, Runnable action) {
		Button button = Button.builder(Component.translatable("gui.aeternum-armoreditor.library.menu." + key), b -> {
			this.closeMenu();
			action.run();
		}).bounds(x, y, 100, 16).build();
		// Input only: the menu is drawn by hand in extractRenderState so it sits above the card previews.
		this.menuButtons.add(this.addWidget(button));
	}

	private void closeMenu() {
		this.menuCard = null;
		this.menuBackground = null;
		for (Button button : this.menuButtons) {
			this.removeWidget(button);
		}
		this.menuButtons.clear();
	}

	/** Where the right-click menu's panel is drawn. */
	private record MenuBackground(int x, int y, int w, int h) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		if (this.menuBackground != null) {
			graphics.nextStratum();
			UiDraw.panel(graphics, this.menuBackground.x, this.menuBackground.y, this.menuBackground.w, this.menuBackground.h);
			for (Button button : this.menuButtons) {
				button.extractRenderState(graphics, mouseX, mouseY, a);
			}
		}
		if (this.picker != null) {
			graphics.nextStratum();
			this.picker.extract(graphics, this.font, mouseX, mouseY);
		}
		if (this.categoryMenu != null) {
			this.categoryMenu.extract(graphics, mouseX, mouseY, a);
		}
		this.hints.extract(graphics, this.font, this.left, this.top, this.panelW, this.panelH, this.width, this.height, mouseX, mouseY);
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.categoryMenu != null) {
			return this.categoryMenu.mouseClicked(event, doubleClick);
		}
		if (this.picker != null) {
			switch (this.picker.click(event.x(), event.y(), event.button())) {
				case ItemPickerPopup.Pick pick -> {
					int slot = this.picker.slot;
					this.closePicker();
					this.setPreview(slot, pick.stack());
				}
				case ItemPickerPopup.Close close -> this.closePicker();
				case ItemPickerPopup.Nothing nothing -> {
				}
			}
			return true;
		}
		if (this.menuButtons.isEmpty() && this.hints.mouseClicked(event.x(), event.y())) {
			return true;
		}
		if (!this.menuButtons.isEmpty()) {
			for (Button button : List.copyOf(this.menuButtons)) {
				if (button.isMouseOver(event.x(), event.y())) {
					return button.mouseClicked(event, doubleClick);
				}
			}
			this.closeMenu();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape() && this.categoryMenu != null) {
			this.categoryMenu = null;
			return true;
		}
		if (event.isEscape() && this.picker != null) {
			this.closePicker();
			return true;
		}
		if (event.isEscape() && !this.menuButtons.isEmpty()) {
			this.closeMenu();
			return true;
		}
		if (!this.searchBox.isFocused() && EditorKeys.is(EditorKeys.LIBRARY, event)) {
			this.onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (this.categoryMenu != null) {
			return true;
		}
		if (this.picker != null) {
			if (this.picker.isMouseOver(x, y)) {
				this.picker.scroll(scrollY);
			}
			return true;
		}
		if (scrollY != 0 && this.menuButtons.isEmpty()) {
			int before = this.page;
			this.page = Math.max(0, Math.min(this.page - (int) Math.signum(scrollY), this.pageCount() - 1));
			if (before != this.page) {
				this.rebuildCards();
			}
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public void tick() {
		if (!this.session.tick()) {
			this.session.close();
			this.minecraft.gui.setScreen(null);
		}
		this.tickHoverPreview();
	}

	@Override
	public void removed() {
		this.endHoverPreview();
	}

	@Override
	public void onClose() {
		this.editor.returnFromChild();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		UiDraw.panel(graphics, this.left, this.top, this.panelW, this.panelH);
		if (!this.compactHeader) {
			graphics.text(this.font, this.title, this.left + 8, this.top + 8, UiDraw.textDark(), false);
		}

		int footerY = this.top + this.panelH - 26;
		int arrowW = this.narrowFooter ? 16 : 20;
		int pageTextW = this.narrowFooter ? 30 : 46;
		String pageText = this.narrowFooter ? (this.page + 1) + "/" + this.pageCount() : (this.page + 1) + " / " + this.pageCount();
		graphics.text(this.font, pageText, this.left + 8 + arrowW + (pageTextW - this.font.width(pageText)) / 2, footerY + 6, UiDraw.textDark(), false);

		if (this.cards.isEmpty()) {
			Component empty = Component.translatable(this.tab == LibraryModel.Tab.MINE
					? "gui.aeternum-armoreditor.library.empty_mine" : "gui.aeternum-armoreditor.library.empty");
			graphics.centeredText(this.font, empty, this.left + this.panelW / 2, this.top + this.cardsTop + this.rows * (PresetCard.HEIGHT + GAP_Y) / 2 - 4, UiDraw.textMuted());
		}
	}
}
