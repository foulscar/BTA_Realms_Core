package realms.core.internal.mixin;

import realms.core.internal.realm.RealmDimensions;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.chunk.ChunkLoader;
import net.minecraft.core.world.save.LevelStorageServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelStorageServer.class)
public abstract class LevelStorageServerMixin {
	@Inject(method = "getChunkLoader", at = @At("HEAD"), cancellable = true)
	private void realmscore$useRealmStorage(Dimension dimension, CallbackInfoReturnable<ChunkLoader> cir) {
		ChunkLoader loader = RealmDimensions.createChunkLoader(dimension.id);
		if (loader != null) {
			cir.setReturnValue(loader);
		}
	}
}
