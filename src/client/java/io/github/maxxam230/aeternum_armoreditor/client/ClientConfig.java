package io.github.maxxam230.aeternum_armoreditor.client;

import io.github.maxxam230.aeternum_armoreditor.AeternumArmorEditor;
import io.github.maxxam230.aeternum_armoreditor.StandState.Part;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Client preferences, stored in config/aeternum-armoreditor-client.json. */
public final class ClientConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("aeternum-armoreditor-client.json");

	public enum Dock { CENTER, LEFT, RIGHT }

	/** Classic: the vanilla-style gray editor (default). Modern: the dark, animated, responsive editor. */
	public enum EditorStyle { CLASSIC, MODERN }

	// Remembered editor view.
	public Part selectedPart = Part.RIGHT_ARM;
	public float previewYaw = -25.0F;
	public float previewPitch = -8.0F;
	public float zoom = 1.0F;
	public Dock dock = Dock.CENTER;
	public boolean symmetry = false;
	public EditorStyle editorStyle = EditorStyle.CLASSIC;
	/** Animations in the modern style (turn off for instant changes). */
	public boolean animations = true;

	// Behaviour.
	/** The "Sneak + right-click to edit" action-bar hint. */
	public boolean showHint = true;
	/** The rotating tips strip under each editor screen. */
	public boolean showHints = true;
	/** Outline invisible armor stands nearby while sneaking. */
	public boolean outlineInvisible = true;
	/** Hovering a library card briefly shows that pose on the real stand. */
	public boolean libraryHoverPreview = true;
	/** Poses applied most recently, newest first ("preset:<key>" or "saved:<created>"). */
	public java.util.List<String> recentPoses = new java.util.ArrayList<>();
	public boolean sounds = true;
	public boolean seenTour = false;

	public boolean modern() {
		return this.editorStyle == EditorStyle.MODERN;
	}

	private static ClientConfig instance;

	public static ClientConfig get() {
		if (instance == null) {
			instance = load();
		}
		return instance;
	}

	private static ClientConfig load() {
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				ClientConfig read = GSON.fromJson(reader, ClientConfig.class);
				if (read != null) {
					if (read.selectedPart == null) read.selectedPart = Part.RIGHT_ARM;
					if (read.dock == null) read.dock = Dock.CENTER;
					if (read.editorStyle == null) read.editorStyle = EditorStyle.CLASSIC;
					if (read.recentPoses == null) read.recentPoses = new java.util.ArrayList<>();
					return read;
				}
			} catch (Exception e) {
				AeternumArmorEditor.LOGGER.error("Could not read {}, using defaults", FILE, e);
			}
		}
		return new ClientConfig();
	}

	public void save() {
		try (Writer writer = Files.newBufferedWriter(FILE)) {
			GSON.toJson(this, writer);
		} catch (Exception e) {
			AeternumArmorEditor.LOGGER.error("Could not write {}", FILE, e);
		}
	}
}
