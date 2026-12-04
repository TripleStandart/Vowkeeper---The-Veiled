package net.veiled.client.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

import net.veiled.client.SettingsScreen;

/** Mod Menu (only loaded when Mod Menu is installed): The Veiled's settings button */
public class VeiledModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() { return SettingsScreen::new; }
}
