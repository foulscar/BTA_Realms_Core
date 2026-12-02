package realms.core.internal.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.core.world.save.PlayerIO;
import net.minecraft.server.net.PlayerList;
import net.minecraft.server.player.PlayerManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerList.class)
public interface PlayerListAccessor {
	@Accessor("playerManagers")
	Int2ObjectMap<PlayerManager> realmscore$getPlayerManagers();

	@Accessor("playerIo")
	PlayerIO realmscore$getPlayerIo();
}
