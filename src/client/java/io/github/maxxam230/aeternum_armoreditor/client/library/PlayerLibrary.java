package io.github.maxxam230.aeternum_armoreditor.client.library;

import io.github.maxxam230.aeternum_armoreditor.AeternumArmorEditor;
import io.github.maxxam230.aeternum_armoreditor.StandState;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The player's own saved presets, kept on their computer in config/aeternum-armoreditor/library.json,
 * so the library follows them across worlds and servers.
 */
public final class PlayerLibrary {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("aeternum-armoreditor").resolve("library.json");
	/** Gear slots stored for the card preview, in this order. */
	public static final EquipmentSlot[] GEAR_SLOTS = {
			EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
			EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
	};

	/** One saved preset. The gear is display-only: it decorates the card and is never given to anyone. */
	public static final class Entry {
		public String name = "";
		public long created;
		public boolean includesSettings;
		public StandState state = new StandState();
		/** Item stacks per {@link #GEAR_SLOTS} index, encoded with ItemStack.OPTIONAL_CODEC; may be null. */
		public @Nullable JsonElement[] gear = new JsonElement[GEAR_SLOTS.length];

		private transient ItemStack @Nullable [] decodedGear;

		public ItemStack gear(int slot) {
			if (this.decodedGear == null) {
				this.decodedGear = new ItemStack[GEAR_SLOTS.length];
				HolderLookup.Provider registries = registries();
				for (int i = 0; i < GEAR_SLOTS.length; i++) {
					JsonElement json = this.gear != null && i < this.gear.length ? this.gear[i] : null;
					ItemStack stack = ItemStack.EMPTY;
					if (json != null && registries != null) {
						stack = ItemStack.OPTIONAL_CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), json)
								.resultOrPartial(error -> AeternumArmorEditor.LOGGER.warn("Library item skipped: {}", error))
								.orElse(ItemStack.EMPTY);
					}
					this.decodedGear[i] = stack;
				}
			}
			return this.decodedGear[slot];
		}

		/** Captures the stand's equipment for the card preview. */
		public void captureGear(ArmorStand stand) {
			HolderLookup.Provider registries = registries();
			this.gear = new JsonElement[GEAR_SLOTS.length];
			this.decodedGear = null;
			if (registries == null) {
				return;
			}
			for (int i = 0; i < GEAR_SLOTS.length; i++) {
				ItemStack stack = stand.getItemBySlot(GEAR_SLOTS[i]);
				if (!stack.isEmpty()) {
					this.gear[i] = ItemStack.OPTIONAL_CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), stack)
							.result().orElse(null);
				}
			}
		}

		/** Applies this preset: always the pose, plus stand settings if they were saved. */
		public void applyTo(StandState target) {
			target.copyPoseFrom(this.state);
			if (this.includesSettings) {
				boolean nameVisible = target.nameVisible;
				target.copySettingsFrom(this.state);
				target.nameVisible = nameVisible; // the name belongs to the stand, not the preset
			}
		}
	}

	private static @Nullable PlayerLibrary instance;
	private final List<Entry> entries = new ArrayList<>();

	public static PlayerLibrary get() {
		if (instance == null) {
			instance = new PlayerLibrary();
			instance.load();
		}
		return instance;
	}

	private static HolderLookup.@Nullable Provider registries() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null ? minecraft.level.registryAccess() : null;
	}

	/** Newest first. */
	public List<Entry> entries() {
		return this.entries;
	}

	public boolean isEmpty() {
		return this.entries.isEmpty();
	}

	public Entry add(String name, StandState state, boolean includeSettings, ArmorStand stand) {
		Entry entry = new Entry();
		entry.name = name;
		entry.created = System.currentTimeMillis();
		entry.includesSettings = includeSettings;
		entry.state = state.copy();
		entry.captureGear(stand);
		this.entries.add(entry);
		this.sortAndSave();
		return entry;
	}

	public void update(Entry entry, StandState state, ArmorStand stand) {
		entry.state = state.copy();
		entry.captureGear(stand);
		this.sortAndSave();
	}

	public void rename(Entry entry, String name) {
		entry.name = name;
		this.sortAndSave();
	}

	public void remove(Entry entry) {
		this.entries.remove(entry);
		this.sortAndSave();
	}

	private void sortAndSave() {
		this.entries.sort(Comparator.comparingLong((Entry e) -> e.created).reversed());
		this.save();
	}

	private void load() {
		this.entries.clear();
		if (!Files.exists(FILE)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(FILE)) {
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			for (JsonElement element : root.getAsJsonArray("presets")) {
				Entry entry = GSON.fromJson(element, Entry.class);
				if (entry != null && entry.state != null && entry.name != null) {
					entry.state.sanitize();
					this.entries.add(entry);
				}
			}
			this.entries.sort(Comparator.comparingLong((Entry e) -> e.created).reversed());
		} catch (Exception e) {
			AeternumArmorEditor.LOGGER.error("Could not read the preset library {}", FILE, e);
		}
	}

	private void save() {
		try {
			Files.createDirectories(FILE.getParent());
			JsonObject root = new JsonObject();
			root.addProperty("version", 1);
			root.add("presets", GSON.toJsonTree(this.entries));
			try (Writer writer = Files.newBufferedWriter(FILE)) {
				GSON.toJson(root, writer);
			}
		} catch (Exception e) {
			AeternumArmorEditor.LOGGER.error("Could not save the preset library {}", FILE, e);
		}
	}
}
