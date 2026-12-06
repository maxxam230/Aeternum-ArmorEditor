package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.StandState.Part;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Built-in presets. Angles are degrees; for arms/legs negative X swings forward,
 * and positive Z moves the right limb outward (negative Z for the left limb).
 *
 * <p>Most presets only change the pose. "Build" presets are decoration tricks: they also make the
 * stand small/invisible, switch off gravity and sink or raise it, so the held item or head block
 * ends up exactly where it should (on the floor, floating, ...).
 */
public final class PosePresets {
	public enum Category {
		EVERYDAY, ACTION, COMBAT, WORK, BUILD;

		public String key() {
			return this.name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	/** Example items shown on the preset's card. */
	public record Gear(@Nullable Item mainHand, @Nullable Item offHand, @Nullable Item head) {
		static final Gear NONE = new Gear(null, null, null);

		public ItemStack mainHandStack() {
			return this.mainHand == null ? ItemStack.EMPTY : new ItemStack(this.mainHand);
		}

		public ItemStack offHandStack() {
			return this.offHand == null ? ItemStack.EMPTY : new ItemStack(this.offHand);
		}

		public ItemStack headStack() {
			return this.head == null ? ItemStack.EMPTY : new ItemStack(this.head);
		}
	}

	/** Stand settings a Build preset applies along with the pose. */
	public record Settings(boolean small, boolean invisible, boolean basePlate, boolean noGravity, float offsetY) {
	}

	public record Preset(String key, Category category, float[][] pose, Gear gear, @Nullable Settings settings) {
		/** Applies the pose (and for Build presets the stand settings) to {@code state}. */
		public void applyTo(StandState state) {
			for (Part part : Part.values()) {
				float[] p = this.pose[part.ordinal()];
				state.set(part, p[0], p[1], p[2]);
			}
			state.showArms = true; // every preset poses the arms
			if (this.settings != null) {
				state.small = this.settings.small;
				state.invisible = this.settings.invisible;
				state.basePlate = this.settings.basePlate;
				state.noGravity = this.settings.noGravity;
				state.offsetX = 0.0F;
				state.offsetY = this.settings.offsetY;
				state.offsetZ = 0.0F;
			}
		}

		public String translationKey() {
			return "gui.aeternum-armoreditor.preset." + this.key;
		}
	}

	private static final List<Preset> PRESETS = new ArrayList<>();
	public static final List<Preset> ALL = java.util.Collections.unmodifiableList(PRESETS);

	private static void add(String key, Category category, Gear gear, @Nullable Settings settings, float... v) {
		if (v.length != 18) {
			throw new IllegalArgumentException("Preset " + key + " needs 18 angles");
		}
		float[][] pose = new float[6][];
		for (int i = 0; i < 6; i++) {
			pose[i] = new float[]{v[i * 3], v[i * 3 + 1], v[i * 3 + 2]};
		}
		PRESETS.add(new Preset(key, category, pose, gear, settings));
	}

	private static Gear gear(@Nullable Item main, @Nullable Item off, @Nullable Item head) {
		return new Gear(main, off, head);
	}

	private static Settings build(boolean small, boolean invisible, boolean noGravity, float offsetY) {
		return new Settings(small, invisible, false, noGravity, offsetY);
	}

	static {
		Category E = Category.EVERYDAY, A = Category.ACTION, C = Category.COMBAT, W = Category.WORK, B = Category.BUILD;
		//                                                              head           body          left arm          right arm          left leg         right leg
		add("default", E, Gear.NONE, null,                              0, 0, 0,       0, 0, 0,      -10, 0, -10,      -15, 0, 10,        -1, 0, -1,       1, 0, 1);
		add("attention", E, Gear.NONE, null,                            0, 0, 0,       0, 0, 0,      0, 0, -2,         0, 0, 2,           0, 0, 0,         0, 0, 0);
		add("wave", E, Gear.NONE, null,                                 -5, 0, 5,      0, 0, 0,      -10, 0, -10,      -20, 0, 135,       -1, 0, -1,       1, 0, 1);
		add("salute", E, Gear.NONE, null,                               0, 0, 0,       0, 0, 0,      0, 0, -5,         -125, 0, -45,      0, 0, 0,         0, 0, 0);
		add("point", E, gear(null, Items.COMPASS, null), null,          0, -10, 0,     0, 0, 0,      -10, 0, -10,      -90, -10, 0,       -1, 0, -1,       1, 0, 1);
		add("think", E, gear(null, Items.BOOK, null), null,             15, 0, 6,      0, 0, 0,      -50, 0, 30,       -120, 0, -35,      -1, 0, -1,       1, 0, 1);
		add("sit", E, Gear.NONE, null,                                  0, 0, 0,       0, 0, 0,      -35, 0, -8,       -35, 0, 8,         -90, -10, 0,     -90, 10, 0);
		add("cheer", E, gear(Items.CAKE, null, null), null,             -20, 0, 0,     0, 0, 0,      -15, 0, -160,     -15, 0, 160,       -1, 0, -1,       1, 0, 1);
		add("lantern", E, gear(Items.LANTERN, null, null), null,        5, 0, 0,       0, 0, 0,      -5, 0, -5,        -75, 0, 5,         -1, 0, -1,       1, 0, 1);
		add("reader", E, gear(Items.WRITABLE_BOOK, Items.BOOK, null), null, 25, 0, 0,  0, 0, 0,      -60, 15, -10,     -60, -15, 10,      -1, 0, -1,       1, 0, 1);

		add("walk", A, Gear.NONE, null,                                 0, 0, 0,       0, 0, 0,      30, 0, -5,        -30, 0, 5,         -25, 0, -2,      25, 0, 2);
		add("run", A, Gear.NONE, null,                                  -5, 0, 0,      6, 0, 0,      60, 0, -10,       -70, 0, 10,        -60, 0, -2,      45, 0, 2);
		add("jump", A, Gear.NONE, null,                                 -15, 0, 0,     0, 0, 0,      -20, 0, -120,     -20, 0, 120,       -30, 0, -10,     -30, 0, 10);
		add("dance", A, Gear.NONE, null,                                -5, 15, 10,    0, 10, 5,     -20, 0, -140,     -40, 0, 40,        -5, 0, -15,      40, 0, 5);
		add("zombie", A, gear(Items.ROTTEN_FLESH, null, null), null,    5, 0, 0,       0, 0, 0,      -90, 0, 0,        -90, 0, 0,         -1, 0, -1,       1, 0, 1);

		add("guard", C, gear(Items.IRON_SWORD, Items.SHIELD, null), null, 0, 10, 0,    0, 10, 0,     -60, 30, -10,     -50, -20, 15,      -15, 0, -6,      12, 0, 6);
		add("strike", C, gear(Items.DIAMOND_SWORD, null, null), null,   5, -20, 0,     0, -15, 0,    -20, 0, -20,      -150, -30, 20,     -25, 0, -6,      20, 0, 6);
		add("archer", C, gear(Items.BOW, Items.ARROW, null), null,      0, -40, 0,     0, -10, 0,    -90, 30, 0,       -90, -45, 0,       -10, 0, -6,      10, 0, 6);
		add("crossbow", C, gear(Items.CROSSBOW, null, null), null,      0, -15, 0,     0, -5, 0,     -85, 40, 0,       -90, -10, 0,       -12, 0, -5,      10, 0, 5);
		add("trident", C, gear(Items.TRIDENT, null, null), null,        -10, 0, 0,     -4, 0, 0,     -40, 0, -30,      -170, 0, 10,       -25, 0, -6,      20, 0, 6);

		add("miner", W, gear(Items.IRON_PICKAXE, Items.TORCH, null), null, 15, 0, 0,   4, 0, 0,      -45, 0, -10,      -110, 0, 15,       -10, 0, -3,      10, 0, 3);
		add("farmer", W, gear(Items.IRON_HOE, Items.WHEAT, null), null, 20, 0, 0,      4, 0, 0,      -40, 0, -10,      -70, 0, 10,        -5, 0, -3,       5, 0, 3);
		add("lumberjack", W, gear(Items.IRON_AXE, Items.OAK_LOG, null), null, 0, -20, 0, 0, -10, 0, -50, 0, -15,      -140, -20, 30,     -20, 0, -6,      15, 0, 6);
		add("fisher", W, gear(Items.FISHING_ROD, null, null), null,     10, 0, 0,      0, 0, 0,      -15, 0, -10,      -60, 0, 0,         -1, 0, -1,       1, 0, 1);
		add("shopkeeper", W, gear(Items.EMERALD, Items.CHEST, null), null, 0, 0, 0,    0, 0, 0,      -55, 0, -5,       -70, 0, 5,         -1, 0, -1,       1, 0, 1);
		add("showcase", W, gear(Items.GRASS_BLOCK, null, null), null,   10, 0, 0,      0, 0, 0,      -10, 0, -10,      -80, 0, 0,         -1, 0, -1,       1, 0, 1);

		// Build tricks. Offsets are blocks from the stand's home; tune in-game if your resource pack moves items.
		add("item_on_floor", B, gear(Items.IRON_SWORD, null, null), build(true, true, true, -0.62F),
				0, 0, 0, 0, 0, 0, 0, 0, 0, -90, 0, 0, 0, 0, 0, 0, 0, 0);
		add("map_on_floor", B, gear(Items.FILLED_MAP, null, null), build(true, true, true, -0.62F),
				0, 0, 0, 0, 0, 0, 0, 0, 0, -90, 0, 0, 0, 0, 0, 0, 0, 0);
		add("block_on_floor", B, gear(null, null, Items.BARREL), build(true, true, true, -0.72F),
				0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
		add("floating_block", B, gear(null, null, Items.AMETHYST_BLOCK), build(false, true, true, 0.5F),
				0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
		add("sword_in_stone", B, gear(Items.IRON_SWORD, null, null), build(false, true, true, -0.4F),
				0, 0, 0, 0, 0, 0, 0, 0, 0, 90, 0, 0, 0, 0, 0, 0, 0, 0);
		add("leaning_tool", B, gear(Items.IRON_PICKAXE, null, null), build(false, true, true, -0.3F),
				0, 0, 0, 0, 0, 0, 0, 0, 0, -20, 0, 0, 0, 0, 0, 0, 0, 0);
		add("upright_item", B, gear(Items.TOTEM_OF_UNDYING, null, null), build(true, true, true, -0.3F),
				0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
		add("hanging_item", B, gear(Items.LANTERN, null, null), build(false, true, true, 0.4F),
				0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
		add("block_stack", B, gear(Items.CRAFTING_TABLE, null, Items.BOOKSHELF), build(true, true, true, -0.72F),
				0, 0, 0, 0, 0, 0, 0, 0, 0, -90, 0, 0, 0, 0, 0, 0, 0, 0);
		add("weapon_rack", B, gear(Items.DIAMOND_SWORD, Items.IRON_SWORD, null), build(false, true, true, 0.0F),
				0, 0, 0, 0, 0, 0, -90, -25, 0, -90, 25, 0, 0, 0, 0, 0, 0, 0);
	}

	/** A natural-looking random pose: limbs stay within comfortable ranges. */
	public static void randomize(StandState state, Random random) {
		state.set(Part.HEAD, range(random, -30, 25), range(random, -45, 45), range(random, -12, 12));
		state.set(Part.BODY, range(random, -6, 6), range(random, -10, 10), range(random, -4, 4));
		state.set(Part.LEFT_ARM, range(random, -150, 40), range(random, -30, 30), range(random, -80, 5));
		state.set(Part.RIGHT_ARM, range(random, -150, 40), range(random, -30, 30), range(random, -5, 80));
		state.set(Part.LEFT_LEG, range(random, -50, 35), range(random, -10, 10), range(random, -12, 2));
		state.set(Part.RIGHT_LEG, range(random, -50, 35), range(random, -10, 10), range(random, -2, 12));
	}

	private static float range(Random random, int min, int max) {
		return min + random.nextInt(max - min + 1);
	}

	private PosePresets() {
	}
}
