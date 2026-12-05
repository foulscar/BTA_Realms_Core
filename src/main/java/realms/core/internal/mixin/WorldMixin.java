package realms.core.internal.mixin;

import realms.core.internal.storage.RealmLevelData;
import realms.core.internal.realm.RealmRegistry;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.World;
import net.minecraft.core.world.save.DimensionData;
import net.minecraft.core.world.save.LevelData;
import net.minecraft.core.world.save.LevelStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin {
	@Shadow
	@Final
	public Dimension dimension;

	@Shadow
	@Final
	@Mutable
	private LevelData levelData;

	@Shadow
	@Final
	@Mutable
	private LevelStorage levelStorage;

	@Shadow
	@Final
	private DimensionData dimensionData;

	@Inject(
		method = "<init>(Lnet/minecraft/core/world/World;Lnet/minecraft/core/world/settings/WorldConfiguration;Lnet/minecraft/core/world/Dimension;)V",
		at = @At("TAIL")
	)
	private void realmscore$loadRealmLevelData(World parent, net.minecraft.core.world.settings.WorldConfiguration configuration, Dimension dimension, CallbackInfo ci) {
		this.levelData = RealmLevelData.loadRealmLevelData(dimension.id, this.levelData);
		this.levelStorage = RealmLevelData.getRealmLevelStorage(dimension.id, this.levelStorage);
	}

	@Inject(method = "getRandomSeed", at = @At("HEAD"), cancellable = true)
	private void realmscore$realmDimensionSeed(CallbackInfoReturnable<Long> cir) {
		Long seed = RealmRegistry.getRealmDimensionSeed(dimension.id);
		if (seed != null) {
			cir.setReturnValue(seed);
		}
	}

	@Inject(method = "saveWorld", at = @At("HEAD"), cancellable = true)
	private void realmscore$skipEphemeralWorldSave(boolean saveChunks, net.minecraft.core.world.ProgressListener listener, boolean saveLevelData, CallbackInfo ci) {
		if (!RealmRegistry.isPersistentDimension(dimension.id)) {
			ci.cancel();
		}
	}

	@Inject(method = "saveWorldData", at = @At("HEAD"), cancellable = true)
	private void realmscore$saveRealmLevelData(CallbackInfo ci) {
		if (RealmRegistry.isRealmDimension(dimension.id)) {
			RealmLevelData.saveRealmLevelData(dimension.id, levelData);
			// Per-dimension data holds the weather state; vanilla saves it here, but we cancel that path.
			levelStorage.saveDimensionData(dimension.id, dimensionData);
			ci.cancel();
		}
	}

	@Inject(method = "pauseScreenSave", at = @At("HEAD"), cancellable = true)
	private void realmscore$skipEphemeralPauseSave(int value, CallbackInfoReturnable<Boolean> cir) {
		if (!RealmRegistry.isPersistentDimension(dimension.id)) {
			cir.setReturnValue(true);
		}
	}
}
