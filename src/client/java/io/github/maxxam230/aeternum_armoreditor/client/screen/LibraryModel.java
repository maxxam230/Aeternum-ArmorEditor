package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.client.library.PlayerLibrary;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The library's data, shared by the classic library screen and the modern editor's library: which
 * cards a tab and search show, the "Recent" list, the preview items and the hover preview.
 */
public final class LibraryModel {
	/** Tabs: recent, the player's library, everything, then each built-in category. */
	public enum Tab {
		RECENT, MINE, ALL, EVERYDAY, ACTION, COMBAT, WORK, BUILD;

		PosePresets.@Nullable Category category() {
			return switch (this) {
				case EVERYDAY -> PosePresets.Category.EVERYDAY;
				case ACTION -> PosePresets.Category.ACTION;
				case COMBAT -> PosePresets.Category.COMBAT;
				case WORK -> PosePresets.Category.WORK;
				case BUILD -> PosePresets.Category.BUILD;
				default -> null;
			};
		}

		public Component label() {
			return Component.translatable("gui.aeternum-armoreditor.library.tab." + this.name().toLowerCase(Locale.ROOT));
		}
	}

	/** The tab last used, in either style. */
	public static Tab lastTab = Tab.ALL;

	/** Copies of the items chosen for previewing, shared by every library this session. */
	public static final ItemStack[] PREVIEW_GEAR = {
			ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
	};

	private static final int RECENT_LIMIT = 8;

	/** Tabs worth showing: Recent and Mine only when they have something. */
	public static List<Tab> visibleTabs() {
		List<Tab> tabs = new ArrayList<>();
		for (Tab t : Tab.values()) {
			if (!isEmpty(t)) {
				tabs.add(t);
			}
		}
		return tabs;
	}

	public static boolean isEmpty(Tab tab) {
		return (tab == Tab.MINE && PlayerLibrary.get().isEmpty()) || (tab == Tab.RECENT && recentModels().isEmpty());
	}

	/** The last tab, unless it has become empty. */
	public static Tab initialTab() {
		return isEmpty(lastTab) ? Tab.ALL : lastTab;
	}

	/** Every card a tab and search allow. */
	public static List<PresetCard.Model> models(Tab tab, String search) {
		List<PresetCard.Model> models = new ArrayList<>();
		if (tab == Tab.RECENT) {
			models.addAll(recentModels());
		}
		if (tab == Tab.MINE || (tab == Tab.ALL && !PlayerLibrary.get().isEmpty())) {
			for (PlayerLibrary.Entry entry : PlayerLibrary.get().entries()) {
				models.add(PresetCard.of(entry));
			}
		}
		if (tab != Tab.MINE && tab != Tab.RECENT) {
			for (PosePresets.Preset preset : PosePresets.ALL) {
				if (tab == Tab.ALL || preset.category() == tab.category()) {
					models.add(PresetCard.of(preset));
				}
			}
		}
		String query = search.trim().toLowerCase(Locale.ROOT);
		if (!query.isEmpty()) {
			models.removeIf(m -> !m.title().getString().toLowerCase(Locale.ROOT).contains(query));
		}
		return models;
	}

	// ------------------------------------------------------------------ recent poses

	/** The recently applied poses that still exist, newest first. */
	public static List<PresetCard.Model> recentModels() {
		List<PresetCard.Model> result = new ArrayList<>();
		for (String id : ClientConfig.get().recentPoses) {
			PresetCard.Model model = modelById(id);
			if (model != null) {
				result.add(model);
			}
		}
		return result;
	}

	private static PresetCard.@Nullable Model modelById(String id) {
		if (id.startsWith("preset:")) {
			String key = id.substring("preset:".length());
			for (PosePresets.Preset preset : PosePresets.ALL) {
				if (preset.key().equals(key)) {
					return PresetCard.of(preset);
				}
			}
		} else if (id.startsWith("saved:")) {
			for (PlayerLibrary.Entry entry : PlayerLibrary.get().entries()) {
				if (id.equals("saved:" + entry.created)) {
					return PresetCard.of(entry);
				}
			}
		}
		return null;
	}

	public static void remember(PresetCard.Model model) {
		String id = model.id();
		if (id.isEmpty()) {
			return;
		}
		List<String> recent = ClientConfig.get().recentPoses;
		recent.remove(id);
		recent.addFirst(id);
		while (recent.size() > RECENT_LIMIT) {
			recent.removeLast();
		}
		ClientConfig.get().save();
	}

	// ------------------------------------------------------------------ preview items

	public static ItemStack @Nullable [] previewGear() {
		for (ItemStack stack : PREVIEW_GEAR) {
			if (!stack.isEmpty()) {
				return PREVIEW_GEAR;
			}
		}
		return null;
	}

	public static void setPreview(int slot, ItemStack stack) {
		PREVIEW_GEAR[slot] = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
	}

	/** Fills the preview slots with what the real stand has; a second use (when they match) clears them. Returns true when it cleared them. */
	public static boolean useStandGear(ArmorStand stand) {
		boolean same = true;
		ItemStack[] standGear = new ItemStack[6];
		for (int i = 0; i < 6; i++) {
			standGear[i] = stand.getItemBySlot(PlayerLibrary.GEAR_SLOTS[i]).copyWithCount(1);
			same &= ItemStack.matches(standGear[i], PREVIEW_GEAR[i]);
		}
		for (int i = 0; i < 6; i++) {
			PREVIEW_GEAR[i] = same ? ItemStack.EMPTY : standGear[i];
		}
		return same;
	}

	/**
	 * Which inventory items the item picker offers for a preview slot. The preview is only cosmetic, so
	 * the head slot takes any block (the server's allowAnyBlockOnHead only limits real equipping).
	 */
	public static Predicate<ItemStack> fitsPreviewSlot(ArmorStand stand, int slot) {
		EquipmentSlot equipmentSlot = PlayerLibrary.GEAR_SLOTS[slot];
		// Read the Equippable component directly: the stand's own check also needs the slot to be enabled.
		return switch (equipmentSlot) {
			case HEAD -> stack -> equippableSlot(stack) == EquipmentSlot.HEAD || stack.getItem() instanceof BlockItem;
			case CHEST, LEGS, FEET -> stack -> equippableSlot(stack) == equipmentSlot;
			default -> stack -> true;
		};
	}

	private static @Nullable EquipmentSlot equippableSlot(ItemStack stack) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		return equippable == null ? null : equippable.slot();
	}

	/** Items the picker lists first: whatever the stand has in that slot (if it fits the slot). */
	public static List<ItemStack> pickerFirst(ArmorStand stand, int slot) {
		ItemStack stack = stand.getItemBySlot(PlayerLibrary.GEAR_SLOTS[slot]);
		if (stack.isEmpty() || !fitsPreviewSlot(stand, slot).test(stack)) {
			return List.of();
		}
		return List.of(stack.copyWithCount(1));
	}

	/** Whether the preview slots currently hold exactly what the stand wears and holds. */
	public static boolean matchesStandGear(ArmorStand stand) {
		boolean any = false;
		for (int i = 0; i < 6; i++) {
			if (!ItemStack.matches(stand.getItemBySlot(PlayerLibrary.GEAR_SLOTS[i]).copyWithCount(1), PREVIEW_GEAR[i])) {
				return false;
			}
			any |= !PREVIEW_GEAR[i].isEmpty();
		}
		return any;
	}

	// ------------------------------------------------------------------ hover preview

	/** Shows a hovered card's pose on the real stand after a short delay, and puts it back afterwards. */
	public static final class HoverPreview {
		private static final int DELAY_TICKS = 5;
		private final EditorSession session;
		private PresetCard.@Nullable Model model;
		private int ticks;
		/** The stand as it was before the preview, or null when no preview is showing. */
		private @Nullable StandState snapshot;

		public HoverPreview(EditorSession session) {
			this.session = session;
		}

		/** Call every tick with the card under the mouse (or null). */
		public void tick(PresetCard.@Nullable Model hovered) {
			if (!ClientConfig.get().libraryHoverPreview) {
				hovered = null;
			}
			if (hovered != this.model) {
				this.end();
				this.model = hovered;
				return;
			}
			if (hovered != null && this.snapshot == null && ++this.ticks >= DELAY_TICKS) {
				this.snapshot = this.session.state.copy();
				hovered.applyTo(this.session.state);
				this.session.changed();
			}
		}

		/** Puts the stand back the way it was before the preview. */
		public void end() {
			if (this.snapshot != null) {
				this.session.state.copyFrom(this.snapshot);
				this.snapshot = null;
				this.session.changed();
			}
			this.model = null;
			this.ticks = 0;
		}

		public boolean showing() {
			return this.snapshot != null;
		}
	}

	private LibraryModel() {
	}
}
