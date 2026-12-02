package realms.core.internal.mixin;

import net.minecraft.core.entity.player.Player;
import net.minecraft.core.world.pos.TilePos;
import net.minecraft.server.entity.player.PlayerServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realms.core.internal.storage.RealmPlayerSaves;

@Mixin(Player.class)
public abstract class PlayerMixin {
	@Inject(method = "setPlayerSpawnPoint", at = @At("HEAD"), cancellable = true)
	private void realmscore$recordRealmSpawnPoint(TilePos spawn, CallbackInfo ci) {
		if ((Object) this instanceof PlayerServer player && RealmPlayerSaves.recordRealmSpawnPoint(player, spawn)) {
			ci.cancel();
		}
	}
}
