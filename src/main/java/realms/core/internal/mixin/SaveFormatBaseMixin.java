package realms.core.internal.mixin;

import realms.core.internal.util.Lang;
import realms.core.internal.storage.RealmLevelData;
import com.mojang.nbt.NbtIo;
import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.save.SaveFormatBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Mixin(SaveFormatBase.class)
public abstract class SaveFormatBaseMixin {
	@Inject(method = "getDimensionDataRaw", at = @At("HEAD"), cancellable = true)
	private void realmscore$loadRealmData(String worldName, Dimension dimension, CallbackInfoReturnable<CompoundTag> cir) {
		Path path = RealmLevelData.getDimensionDataReadPath(dimension.id);
		if (path == null || !Files.exists(path)) {
			return;
		}
		try (var input = Files.newInputStream(path)) {
			cir.setReturnValue(NbtIo.readCompressed(input).getCompound("Data"));
		} catch (IOException exception) {
			throw new IllegalStateException(Lang.t("realmscore.error.unable_load_dimension_data", dimension.id), exception);
		}
	}
}
