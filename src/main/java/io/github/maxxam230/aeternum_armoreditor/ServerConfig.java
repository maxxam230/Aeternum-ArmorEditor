package io.github.maxxam230.aeternum_armoreditor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Server-side feature switches, stored in config/aeternum-armoreditor-server.json. */
public final class ServerConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("aeternum-armoreditor-server.json");
	public static final double MAX_NUDGE_RANGE = 8.0;
	public static final int MAX_UPDATES_PER_SECOND = 60;
	/** save() can be called from the client's config screen and the server at the same time. */
	private static final Object SAVE_LOCK = new Object();

	public boolean allowInvisible = true;
	public boolean allowGravity = true;
	public boolean allowNudge = true;
	public boolean allowEquipment = true;
	/** Lets players make stands invulnerable ("Protected") so they can't be broken in survival. */
	public boolean allowInvulnerable = true;
	/** Only the player who protected a stand (or an operator) may edit or unprotect it. */
	public boolean protectedOwnerOnly = true;
	/** Lets players lock a stand's items so nobody can take or swap them by right-clicking the stand. */
	public boolean allowItemLock = true;
	/** Lets any block go on a stand's head (vanilla only allows helmets, pumpkins and skulls). */
	public boolean allowAnyBlockOnHead = true;
	/** How far (blocks, per axis) a stand may be moved from where it was placed (0 to 8). */
	public double nudgeRange = 3.0;
	public int maxUpdatesPerSecond = 20;
	/** When false, only reach is checked (useful on creative build servers with their own protection). */
	public boolean requireBuildPermission = true;

	// The integrated server reads this while the client's config screen may replace or edit it.
	private static volatile ServerConfig instance = new ServerConfig();

	public static ServerConfig get() {
		return instance;
	}

	public static void load() {
		ServerConfig config = new ServerConfig();
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				ServerConfig read = GSON.fromJson(reader, ServerConfig.class);
				if (read != null) {
					config = read;
				}
			} catch (Exception e) {
				AeternumArmorEditor.LOGGER.error("Could not read {}, using defaults", FILE, e);
			}
		}
		config.sanitize();
		instance = config;
		config.save(); // writes defaults for any missing keys
	}

	/** Keeps values in their allowed ranges. */
	private void sanitize() {
		this.nudgeRange = Math.max(0.0, Math.min(this.nudgeRange, MAX_NUDGE_RANGE));
		this.maxUpdatesPerSecond = Math.max(1, Math.min(this.maxUpdatesPerSecond, MAX_UPDATES_PER_SECOND));
	}

	/** Writes this config to the config file, via a temp file so a crash never leaves it half-written. */
	public void save() {
		synchronized (SAVE_LOCK) {
			this.sanitize();
			Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
			try {
				try (Writer writer = Files.newBufferedWriter(tmp)) {
					GSON.toJson(this, writer);
				}
				try {
					Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
				} catch (AtomicMoveNotSupportedException e) {
					Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
				}
			} catch (IOException e) {
				AeternumArmorEditor.LOGGER.error("Could not write {}", FILE, e);
			}
		}
	}

	/** Feature bits sent to the client so disabled options can be greyed out. */
	public int featureFlags() {
		return (this.allowInvisible ? 1 : 0)
				| (this.allowGravity ? 2 : 0)
				| (this.allowNudge ? 4 : 0)
				| (this.allowEquipment ? 8 : 0)
				| (this.allowInvulnerable ? 16 : 0)
				| (this.allowItemLock ? 32 : 0);
	}

	public static final int FEATURE_INVISIBLE = 1;
	public static final int FEATURE_GRAVITY = 2;
	public static final int FEATURE_NUDGE = 4;
	public static final int FEATURE_EQUIPMENT = 8;
	public static final int FEATURE_INVULNERABLE = 16;
	public static final int FEATURE_ITEM_LOCK = 32;
}
