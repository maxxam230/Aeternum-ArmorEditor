package io.github.maxxam230.aeternum_armoreditor.client;

import io.github.maxxam230.aeternum_armoreditor.AeternumArmorEditor;
import io.github.maxxam230.aeternum_armoreditor.client.screen.ArmorStandEditorScreen;
import io.github.maxxam230.aeternum_armoreditor.client.screen.PoseLibraryScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Editor shortcuts, registered as real key mappings so players can rebind them in Controls.
 * They are only active inside the editor screens, so they never clash with gameplay keys like the hotbar.
 */
public final class EditorKeys {
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(AeternumArmorEditor.id("editor"));
	/** Every mapping, in the order the guide lists them. */
	public static final List<KeyMapping> ALL = new ArrayList<>();

	public static final KeyMapping SELECT_HEAD = key("select_head", InputConstants.KEY_1);
	public static final KeyMapping SELECT_BODY = key("select_body", InputConstants.KEY_2);
	public static final KeyMapping SELECT_LEFT_ARM = key("select_left_arm", InputConstants.KEY_3);
	public static final KeyMapping SELECT_RIGHT_ARM = key("select_right_arm", InputConstants.KEY_4);
	public static final KeyMapping SELECT_LEFT_LEG = key("select_left_leg", InputConstants.KEY_5);
	public static final KeyMapping SELECT_RIGHT_LEG = key("select_right_leg", InputConstants.KEY_6);
	public static final KeyMapping YAW_MINUS = key("yaw_minus", InputConstants.KEY_LEFT);
	public static final KeyMapping YAW_PLUS = key("yaw_plus", InputConstants.KEY_RIGHT);
	public static final KeyMapping PITCH_MINUS = key("pitch_minus", InputConstants.KEY_UP);
	public static final KeyMapping PITCH_PLUS = key("pitch_plus", InputConstants.KEY_DOWN);
	public static final KeyMapping ROLL_MINUS = key("roll_minus", InputConstants.KEY_COMMA);
	public static final KeyMapping ROLL_PLUS = key("roll_plus", InputConstants.KEY_PERIOD);
	public static final KeyMapping RESET_PART = key("reset_part", InputConstants.KEY_R);
	public static final KeyMapping MIRROR = key("mirror", InputConstants.KEY_M);
	public static final KeyMapping LIBRARY = key("library", InputConstants.KEY_L);
	public static final KeyMapping HIDE = key("hide", InputConstants.KEY_H);
	public static final KeyMapping GUIDE = key("guide", InputConstants.KEY_F1);

	private static KeyMapping key(String name, int keyCode) {
		KeyMapping mapping = new KeyMapping("key.aeternum-armoreditor." + name, InputConstants.Type.KEYBOARD, keyCode, CATEGORY);
		ALL.add(mapping);
		return mapping;
	}

	public static void register() {
		KeyMappingContext context = KeyMappingContext.forScreen(ArmorStandEditorScreen.class, PoseLibraryScreen.class,
				io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernEditorScreen.class);
		for (KeyMapping mapping : ALL) {
			// The walk-mode key also has to work in-game, to bring the editor back.
			KeyMappingHelper.registerKeyMapping(mapping, mapping == HIDE ? KeyMappingContext.ALL : context);
		}
	}

	/** True when the event is this mapping's key (ignores whether the mapping's context is active). */
	public static boolean is(KeyMapping mapping, KeyEvent event) {
		return mapping.matches(event);
	}

	private EditorKeys() {
	}
}
