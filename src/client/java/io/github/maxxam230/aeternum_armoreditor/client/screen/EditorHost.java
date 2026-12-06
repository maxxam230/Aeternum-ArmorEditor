package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.client.EditorController;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import net.minecraft.client.gui.screens.Screen;

/** An editor screen (classic or modern) that child screens (library, guide, save, settings) return to. */
public interface EditorHost {
	Screen asScreen();

	EditorController controller();

	default EditorSession session() {
		return this.controller().session;
	}

	/** Called by child screens to come back to this editor. */
	void returnFromChild();

	/** Restarts the first-time tour (from the guide). */
	void replayTour();

	void openLibrary();

	void openGuide();

	void enterWalkMode();
}
