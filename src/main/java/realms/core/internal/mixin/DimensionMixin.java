package realms.core.internal.mixin;

import realms.core.internal.realm.RealmRegistry;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.World;
import net.minecraft.core.world.save.DimensionData;
import net.minecraft.server.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Dimension.class)
public abstract class DimensionMixin {
	@Inject(method = "getDimensionData(Lnet/minecraft/core/world/World;)Lnet/minecraft/core/world/save/DimensionData;", at = @At("HEAD"), cancellable = true)
	private void realmscore$foreignRealmDimensionData(World world, CallbackInfoReturnable<DimensionData> cir) {
		Dimension self = (Dimension) (Object) this;
		if (world.dimension == self || !RealmRegistry.isRealmDimension(self.id)) {
			return;
		}
		WorldServer live = RealmRegistry.getLoadedRealmWorld(self.id);
		cir.setReturnValue(live != null ? live.getDimensionData() : world.getLevelStorage().getDimensionDataOrDefault(self));
	}
}
