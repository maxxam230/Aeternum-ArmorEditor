package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.client.library.PlayerLibrary;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** A small popup to save the current stand to the player's library, or to rename a saved preset. */
public class SavePresetScreen extends Screen implements io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin.Themed {
	private static final int PANEL_W = 236;
	private static final int PANEL_H = 116;
	private static boolean lastIncludeSettings = false;

	private final Screen parent;
	private final EditorSession session;
	private final PlayerLibrary.@Nullable Entry renaming;
	private boolean includeSettings = lastIncludeSettings;
	private EditBox nameBox;
	private Button saveButton;
	private int left;
	private int top;
	private final HintBar hints = new HintBar(HintBar.Context.SAVE);

	private SavePresetScreen(Screen parent, EditorSession session, PlayerLibrary.@Nullable Entry renaming) {
		super(Component.translatable(renaming == null
				? "gui.aeternum-armoreditor.save.title" : "gui.aeternum-armoreditor.save.rename_title"));
		this.parent = parent;
		this.session = session;
		this.renaming = renaming;
	}

	public static SavePresetScreen save(Screen parent, EditorSession session) {
		return new SavePresetScreen(parent, session, null);
	}

	public static SavePresetScreen rename(Screen parent, EditorSession session, PlayerLibrary.Entry entry) {
		return new SavePresetScreen(parent, session, entry);
	}

	@Override
	protected void init() {
		this.left = (this.width - PANEL_W) / 2;
		this.top = (this.height - PANEL_H) / 2;

		String previous = this.nameBox != null ? this.nameBox.getValue() : this.defaultName();
		this.nameBox = new EditBox(this.font, this.left + 8, this.top + 22, 140, 18, Component.translatable("gui.aeternum-armoreditor.save.name"));
		this.nameBox.setMaxLength(32);
		this.nameBox.setValue(previous);
		this.nameBox.setResponder(value -> this.saveButton.active = !value.isBlank());
		this.addRenderableWidget(this.nameBox);
		this.setInitialFocus(this.nameBox);

		if (this.renaming == null) {
			ToggleWidget include = this.addRenderableWidget(new ToggleWidget(this.left + 8, this.top + 48, 140,
					Component.translatable("gui.aeternum-armoreditor.save.include_settings"),
					() -> this.includeSettings, v -> {
				this.includeSettings = v;
				lastIncludeSettings = v;
				this.rebuildWidgets();
			}));
			include.setTooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.save.include_settings.tooltip")));
		}

		this.saveButton = this.addRenderableWidget(Button.builder(Component.translatable(
						this.renaming == null ? "gui.aeternum-armoreditor.save.save" : "gui.aeternum-armoreditor.save.rename"), b -> this.confirm())
				.bounds(this.left + 8, this.top + PANEL_H - 28, 68, 20).build());
		this.saveButton.active = !this.nameBox.getValue().isBlank();
		this.addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> this.onClose())
				.bounds(this.left + 80, this.top + PANEL_H - 28, 68, 20).build());

		// Live card preview of what will be saved.
		PresetCard.Model preview = this.renaming != null ? PresetCard.of(this.renaming) : this.previewModel();
		PresetCard card = new PresetCard(this.left + PANEL_W - 8 - PresetCard.WIDTH, this.top + 22, preview,
				this.renaming == null ? standGear(this.session.stand) : null, c -> { }, null);
		card.active = false;
		this.addRenderableWidget(card);
	}

	private static ItemStack[] standGear(net.minecraft.world.entity.decoration.ArmorStand stand) {
		ItemStack[] gear = new ItemStack[PlayerLibrary.GEAR_SLOTS.length];
		for (int i = 0; i < gear.length; i++) {
			gear[i] = stand.getItemBySlot(PlayerLibrary.GEAR_SLOTS[i]);
		}
		return gear;
	}

	private PresetCard.Model previewModel() {
		StandState shown = new StandState();
		shown.copyPoseFrom(this.session.state);
		if (this.includeSettings) {
			shown.copySettingsFrom(this.session.state);
		} else {
			shown.showArms = true;
		}
		Component name = Component.literal(this.nameBox == null ? this.defaultName() : this.nameBox.getValue());
		return new PresetCard.Model() {
			@Override
			public Component title() {
				return name;
			}

			@Override
			public StandState previewState() {
				return shown;
			}

			@Override
			public ItemStack gear(int slot) {
				return ItemStack.EMPTY;
			}

			@Override
			public void applyTo(StandState target) {
			}
		};
	}

	private String defaultName() {
		if (this.renaming != null) {
			return this.renaming.name;
		}
		int n = PlayerLibrary.get().entries().size() + 1;
		return Component.translatable("gui.aeternum-armoreditor.save.default_name", n).getString();
	}

	private void confirm() {
		String name = this.nameBox.getValue().trim();
		if (name.isEmpty()) {
			return;
		}
		if (this.renaming != null) {
			PlayerLibrary.get().rename(this.renaming, name);
		} else {
			PlayerLibrary.get().add(name, this.session.state, this.includeSettings, this.session.stand);
		}
		EditorSession.play(SoundEvents.BOOK_PAGE_TURN, 1.0F, 0.6F);
		this.onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && this.nameBox.isFocused()) {
			this.confirm();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!this.session.tick()) {
			this.session.close();
			this.minecraft.gui.setScreen(null);
		}
	}

	@Override
	public void onClose() {
		if (this.parent instanceof EditorHost editor) {
			editor.returnFromChild();
		} else {
			this.minecraft.gui.setScreen(this.parent);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		this.hints.extract(graphics, this.font, this.left, this.top, PANEL_W, PANEL_H, this.width, this.height, mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		return this.hints.mouseClicked(event.x(), event.y()) || super.mouseClicked(event, doubleClick);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		UiDraw.panel(graphics, this.left, this.top, PANEL_W, PANEL_H);
		graphics.text(this.font, this.title, this.left + 8, this.top + 8, UiDraw.textDark(), false);
		if (this.renaming == null) {
			graphics.textWithWordWrap(this.font, Component.translatable(this.includeSettings
							? "gui.aeternum-armoreditor.save.hint_full" : "gui.aeternum-armoreditor.save.hint_pose"),
					this.left + 8, this.top + 66, 140, UiDraw.textMuted(), false);
		}
	}
}
