package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.client.library.PlayerLibrary;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A library card: a sunken frame with a little 3D armor stand in the preset's pose, holding example
 * gear, with the name underneath. Hover lifts the card and slowly turns the stand.
 */
public class PresetCard extends AbstractWidget {
	public static final int WIDTH = 72;
	public static final int HEIGHT = 84;
	private static final int PREVIEW_H = 68;
	private static final java.util.concurrent.atomic.AtomicInteger NEXT_PREVIEW_ID = new java.util.concurrent.atomic.AtomicInteger(-1_000_000);

	/** What a card shows: a built-in preset or one of the player's saved ones. */
	public interface Model {
		Component title();

		/** Stable id for the "Recent" list: "preset:<key>" or "saved:<created>". */
		default String id() {
			return "";
		}

		/** The full stand state to show (pose, and settings for Build/saved presets). */
		StandState previewState();

		/** Gear per {@link PlayerLibrary#GEAR_SLOTS} index. */
		ItemStack gear(int slot);

		void applyTo(StandState target);

		default boolean isSaved() {
			return false;
		}

		default PlayerLibrary.@Nullable Entry entry() {
			return null;
		}
	}

	public static Model of(PosePresets.Preset preset) {
		StandState state = new StandState();
		preset.applyTo(state);
		return new Model() {
			@Override
			public Component title() {
				return Component.translatable(preset.translationKey());
			}

			@Override
			public String id() {
				return "preset:" + preset.key();
			}

			@Override
			public StandState previewState() {
				return state;
			}

			@Override
			public ItemStack gear(int slot) {
				return switch (slot) {
					case 0 -> preset.gear().headStack();
					case 4 -> preset.gear().mainHandStack();
					case 5 -> preset.gear().offHandStack();
					default -> ItemStack.EMPTY;
				};
			}

			@Override
			public void applyTo(StandState target) {
				preset.applyTo(target);
			}
		};
	}

	public static Model of(PlayerLibrary.Entry entry) {
		return new Model() {
			@Override
			public Component title() {
				return Component.literal(entry.name);
			}

			@Override
			public String id() {
				return "saved:" + entry.created;
			}

			@Override
			public StandState previewState() {
				StandState shown = new StandState();
				entry.applyTo(shown);
				shown.showArms = entry.includesSettings ? entry.state.showArms : true;
				return shown;
			}

			@Override
			public ItemStack gear(int slot) {
				return entry.gear(slot);
			}

			@Override
			public void applyTo(StandState target) {
				entry.applyTo(target);
			}

			@Override
			public boolean isSaved() {
				return true;
			}

			@Override
			public PlayerLibrary.Entry entry() {
				return entry;
			}
		};
	}

	private final Model model;
	private final ItemStack @Nullable [] previewGear;
	private final Consumer<PresetCard> onApply;
	private final @Nullable Consumer<PresetCard> onContext;
	private @Nullable ArmorStand fake;
	private float hoverProgress;

	/**
	 * @param previewGear per {@link PlayerLibrary#GEAR_SLOTS} slot: a non-empty stack replaces the card's own example item
	 */
	public PresetCard(int x, int y, Model model, ItemStack @Nullable [] previewGear,
					  Consumer<PresetCard> onApply, @Nullable Consumer<PresetCard> onContext) {
		super(x, y, WIDTH, HEIGHT, model.title());
		this.model = model;
		this.previewGear = previewGear;
		this.onApply = onApply;
		this.onContext = onContext;
	}

	public Model model() {
		return this.model;
	}

	private @Nullable ArmorStand fake() {
		Minecraft minecraft = Minecraft.getInstance();
		if (this.fake == null && minecraft.level != null) {
			// A detached, client-only stand used purely for rendering; it is never added to the world.
			this.fake = new ArmorStand(EntityTypes.ARMOR_STAND, minecraft.level);
			// Renderers read the entity id (e.g. as an item animation seed); use negative ids so a
			// preview stand can never be mistaken for a real, server-assigned entity.
			this.fake.setId(NEXT_PREVIEW_ID.getAndDecrement());
			this.model.previewState().applyTo(this.fake);
			for (int i = 0; i < PlayerLibrary.GEAR_SLOTS.length; i++) {
				ItemStack stack = this.previewGear != null && !this.previewGear[i].isEmpty()
						? this.previewGear[i].copy()
						: this.model.gear(i).copy();
				this.fake.setItemSlot(PlayerLibrary.GEAR_SLOTS[i], stack);
			}
		}
		return this.fake;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		boolean hot = this.isHoveredOrFocused();
		this.hoverProgress = Math.max(0.0F, Math.min(1.0F, this.hoverProgress + (hot ? 0.2F : -0.2F)));
		int lift = Math.round(this.hoverProgress * 2.0F);
		int x0 = this.getX();
		int y0 = this.getY() - lift;
		int x1 = x0 + WIDTH;
		int y1 = y0 + PREVIEW_H;

		if (hot && !UiDraw.modern()) {
			graphics.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xFFFFFFFF);
		}
		UiDraw.inset(graphics, x0, y0, x1, y1, hot);
		int cx = (x0 + x1) / 2;
		int floorY = y1 - 10;
		UiDraw.floor(graphics, cx, floorY, 22);

		ArmorStand stand = this.fake();
		if (stand != null) {
			StandState state = this.model.previewState();
			float size = state.small ? 46.0F : 28.0F;
			float spin = hot ? (Util.getMillis() % 7200L) / 20.0F : 0.0F;
			UiDraw.View view = new UiDraw.View(x0 + 1, y0 + 1, x1 - 1, y1 - 1, floorY, -25.0F + spin, -10.0F, size);
			UiDraw.stand(graphics, stand, state, view, state.offsetY);
		}

		if (this.model.isSaved()) {
			graphics.text(Minecraft.getInstance().font, "★", x0 + 3, y0 + 3, UiDraw.accent(), true);
		}

		Font font = Minecraft.getInstance().font;
		String title = font.plainSubstrByWidth(this.model.title().getString(), WIDTH);
		graphics.text(font, title, x0 + (WIDTH - font.width(title)) / 2, y1 + 5, hot ? (UiDraw.modern() ? 0xFFFFFFFF : 0xFF000000) : UiDraw.textDark(), false);
		if (hot) {
			graphics.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
		}
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo buttonInfo) {
		return buttonInfo.button() == InputConstants.MOUSE_BUTTON_LEFT
				|| (this.onContext != null && buttonInfo.button() == InputConstants.MOUSE_BUTTON_RIGHT);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && this.onContext != null) {
			this.onContext.accept(this);
		} else {
			this.onApply.accept(this);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, this.model.title());
	}
}
