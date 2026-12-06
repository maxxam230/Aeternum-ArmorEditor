package io.github.maxxam230.aeternum_armoreditor.menu;

import io.github.maxxam230.aeternum_armoreditor.AeternumArmorEditor;
import io.github.maxxam230.aeternum_armoreditor.ServerConfig;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jspecify.annotations.Nullable;

/**
 * A chest-like menu: the armor stand's six equipment slots plus the player's inventory. All item
 * movement goes through vanilla's container code on the server, so nothing can be duplicated.
 */
public class StandEquipmentMenu extends AbstractContainerMenu {
	/** Stand slots in menu order: head, chest, legs, feet, main hand, off hand. */
	public static final EquipmentSlot[] SLOTS = {
			EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
			EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
	};
	private static final Identifier[] EMPTY_ICONS = {
			Identifier.withDefaultNamespace("container/slot/helmet"),
			Identifier.withDefaultNamespace("container/slot/chestplate"),
			Identifier.withDefaultNamespace("container/slot/leggings"),
			Identifier.withDefaultNamespace("container/slot/boots"),
			Identifier.withDefaultNamespace("container/slot/sword"),
			Identifier.withDefaultNamespace("container/slot/shield")
	};
	/** Slot positions inside the 176×172 screen: armor down the left, hands right of the 3D stand. */
	public static final int[][] SLOT_POS = {{8, 8}, {8, 26}, {8, 44}, {8, 62}, {77, 44}, {77, 62}};
	public static final int STAND_SLOTS = SLOTS.length;

	/** Sent to the client when the menu opens. */
	public record OpenData(int entityId, boolean anyBlockOnHead) {
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenData> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, OpenData::entityId,
				ByteBufCodecs.BOOL, OpenData::anyBlockOnHead,
				OpenData::new);
	}

	private final @Nullable ArmorStand stand;
	private final Container container;
	private final boolean anyBlockOnHead;

	/** Client side: built from the opening data. */
	public StandEquipmentMenu(int containerId, Inventory inventory, OpenData data) {
		this(containerId, inventory,
				inventory.player.level().getEntity(data.entityId()) instanceof ArmorStand s ? s : null,
				data.anyBlockOnHead());
	}

	/** Server side, or client side once the stand is known. */
	public StandEquipmentMenu(int containerId, Inventory inventory, @Nullable ArmorStand stand, boolean anyBlockOnHead) {
		super(AeternumArmorEditor.EQUIPMENT_MENU, containerId);
		this.stand = stand;
		this.anyBlockOnHead = anyBlockOnHead;
		this.container = stand != null ? new StandContainer(stand) : new SimpleContainer(STAND_SLOTS);
		for (int i = 0; i < STAND_SLOTS; i++) {
			this.addSlot(new StandSlot(i, SLOT_POS[i][0], SLOT_POS[i][1]));
		}
		this.addStandardInventorySlots(inventory, 8, 90);
	}

	public @Nullable ArmorStand stand() {
		return this.stand;
	}

	/** Whether {@code stack} may go into stand slot {@code index}; shared by the slots and shift-click. */
	public boolean fits(int index, ItemStack stack) {
		if (this.stand == null) {
			return false;
		}
		EquipmentSlot slot = SLOTS[index];
		if (slot.getType() == EquipmentSlot.Type.HAND) {
			return this.stand.showArms();
		}
		return this.stand.getEquipmentSlotForItem(stack) == slot
				|| (slot == EquipmentSlot.HEAD && this.anyBlockOnHead && stack.getItem() instanceof BlockItem);
	}

	@Override
	public boolean stillValid(Player player) {
		if (this.stand == null) {
			return false;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			return AeternumArmorEditor.checkCanEdit(serverPlayer, this.stand) == null && ServerConfig.get().allowEquipment;
		}
		return this.stand.isAlive();
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		Slot slot = this.slots.get(slotIndex);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack original = stack.copy();
		if (slotIndex < STAND_SLOTS) {
			// Stand → inventory (hotbar last, like taking armour off).
			if (!this.moveItemStackTo(stack, STAND_SLOTS, this.slots.size(), false)) {
				return ItemStack.EMPTY;
			}
		} else {
			// Inventory → the matching armour slot first, then the main hand, then the off hand.
			boolean moved = false;
			for (int i = 0; i < STAND_SLOTS && !moved; i++) {
				Slot target = this.slots.get(i);
				if (!target.hasItem() && target.mayPlace(stack)) {
					target.setByPlayer(stack.split(1));
					moved = true;
				}
			}
			if (!moved) {
				return ItemStack.EMPTY;
			}
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return original;
	}

	/** One of the stand's equipment slots. */
	private class StandSlot extends Slot {
		private final int index;

		StandSlot(int index, int x, int y) {
			super(StandEquipmentMenu.this.container, index, x, y);
			this.index = index;
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return StandEquipmentMenu.this.fits(this.index, stack);
		}

		@Override
		public int getMaxStackSize() {
			return 1; // vanilla stands hold one item per slot
		}

		@Override
		public boolean mayPickup(Player player) {
			ItemStack stack = this.getItem();
			if (!stack.isEmpty() && !player.isCreative() && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) {
				return false; // Curse of Binding, as on players
			}
			return super.mayPickup(player);
		}

		@Override
		public @Nullable Identifier getNoItemIcon() {
			return EMPTY_ICONS[this.index];
		}
	}

	/** Reads and writes the stand's equipment directly. */
	private static final class StandContainer implements Container {
		private final ArmorStand stand;

		StandContainer(ArmorStand stand) {
			this.stand = stand;
		}

		@Override
		public int getContainerSize() {
			return STAND_SLOTS;
		}

		@Override
		public boolean isEmpty() {
			for (EquipmentSlot slot : SLOTS) {
				if (!this.stand.getItemBySlot(slot).isEmpty()) {
					return false;
				}
			}
			return true;
		}

		@Override
		public ItemStack getItem(int slot) {
			return slot >= 0 && slot < STAND_SLOTS ? this.stand.getItemBySlot(SLOTS[slot]) : ItemStack.EMPTY;
		}

		@Override
		public ItemStack removeItem(int slot, int count) {
			ItemStack current = this.getItem(slot);
			if (current.isEmpty() || count <= 0) {
				return ItemStack.EMPTY;
			}
			ItemStack taken = current.split(count);
			this.stand.setItemSlot(SLOTS[slot], current.isEmpty() ? ItemStack.EMPTY : current);
			return taken;
		}

		@Override
		public ItemStack removeItemNoUpdate(int slot) {
			ItemStack current = this.getItem(slot);
			this.stand.setItemSlot(SLOTS[slot], ItemStack.EMPTY);
			return current;
		}

		@Override
		public void setItem(int slot, ItemStack stack) {
			if (slot >= 0 && slot < STAND_SLOTS) {
				this.stand.setItemSlot(SLOTS[slot], stack);
			}
		}

		@Override
		public void setChanged() {
		}

		@Override
		public boolean stillValid(Player player) {
			return this.stand.isAlive();
		}

		@Override
		public void clearContent() {
			for (EquipmentSlot slot : SLOTS) {
				this.stand.setItemSlot(slot, ItemStack.EMPTY);
			}
		}
	}
}
