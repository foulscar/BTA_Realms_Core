package realms.core.internal.mixin;

import net.minecraft.server.player.PlayerManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerManager.class)
public interface PlayerManagerAccessor {
	@Accessor("viewRadius")
	int realmscore$getViewRadius();
}
