package realms.core.internal;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.net.command.CommandManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import realms.core.internal.command.RealmCommand;
import turniplabs.halplibe.HalpLibe;

public class RealmsCore implements ModInitializer {
	public static final String MOD_ID = HalpLibe.registerMod("realmscore", true);
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		CommandManager.registerServerCommand(RealmCommand::register);
		LOGGER.info("Realms! Core initialized.");
	}
}
