package io.github.maxxam230.aeternum_armoreditor.client;

import io.github.maxxam230.aeternum_armoreditor.client.screen.ModConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Optional ModMenu hook; only loaded when ModMenu is installed. */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return ModConfigScreen::new;
	}
}
