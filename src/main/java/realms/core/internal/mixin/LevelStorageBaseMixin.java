package realms.core.internal.mixin;

import realms.core.internal.util.Lang;
import realms.core.internal.storage.RealmLevelData;
import com.mojang.nbt.NbtIo;
import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.world.save.LevelStorageBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Mixin(LevelStorageBase.class)
public abstract class LevelStorageBaseMixin {
	@Inject(method = "saveDimensionDataRaw", at = @At("HEAD"), cancellable = true)
	private void realmscore$saveRealmData(int dimensionId, CompoundTag data, CallbackInfo ci) {
		if (RealmLevelData.shouldSkipDimensionDataSave(dimensionId)) {
			ci.cancel();
			return;
		}
		Path path = RealmLevelData.getDimensionDataPath(dimensionId);
		if (path == null) {
			return;
		}
		try {
			Files.createDirectories(path.getParent());
			CompoundTag root = new CompoundTag();
			root.put("Data", data);
			try (var output = Files.newOutputStream(path)) {
				NbtIo.writeCompressed(root, output);
			}
			ci.cancel();
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.error.unable_save_dimension_data", dimensionId), exception);
		}
	}
}
