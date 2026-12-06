package com.example.aeternum_armoreditor.client.screen;

import com.example.aeternum_armoreditor.client.ClientConfig;
import com.example.aeternum_armoreditor.client.EditorSession;
import com.example.aeternum_armoreditor.client.screen.modern.ModernEditorScreen;
import net.minecraft.client.gui.screens.Screen;

/** Picks the classic or modern editor for the player's chosen style. */
public final class EditorScreens {
	public static Screen create(EditorSession session) {
		return ClientConfig.get().modern() ? new ModernEditorScreen(session) : new ArmorStandEditorScreen(session);
	}

	/** Switches styles mid-session: same session, undo history and selected part, other look. */
	public static Screen switchStyle(EditorSession session) {
		ClientConfig config = ClientConfig.get();
		config.editorStyle = config.modern() ? ClientConfig.EditorStyle.CLASSIC : ClientConfig.EditorStyle.MODERN;
		config.save();
		EditorSession.playClick();
		return create(session);
	}

	private EditorScreens() {
	}
}
