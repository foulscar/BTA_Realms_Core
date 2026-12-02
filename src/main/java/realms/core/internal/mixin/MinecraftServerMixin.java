package realms.core.internal.mixin;

import realms.core.internal.realm.RealmRestore;
import realms.core.internal.realm.RealmReset;
import static realms.core.internal.realm.RealmReset.applyPendingBaseReset;
import realms.core.internal.realm.RealmInstanceManager;
import net.minecraft.core.net.PropertyManager;
import net.minecraft.core.world.save.ISaveFormat;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
	@Inject(method = "initWorld(Lnet/minecraft/core/world/save/ISaveFormat;Ljava/lang/String;J)V", at = @At("HEAD"))
	private void realmscore$applyPendingBaseReset(ISaveFormat saveFormat, String worldName, long seed, CallbackInfo ci) {
		RealmReset.applyPendingBaseReset((MinecraftServer) (Object) this, worldName);
	}

	@Inject(method = "initWorld(Lnet/minecraft/core/world/save/ISaveFormat;Ljava/lang/String;J)V", at = @At("TAIL"))
	private void realmscore$loadRealms(ISaveFormat saveFormat, String worldName, long seed, CallbackInfo ci) {
		RealmRestore.loadRealms((MinecraftServer) (Object) this, worldName);
	}

	@Redirect(method = "startServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/net/PropertyManager;getStringProperty(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"))
	private String realmscore$defaultLevelName(PropertyManager properties, String key, String defaultValue) {
		String fallback = "level-name".equals(key) ? RealmInstanceManager.BASE_WORLD_NAME : defaultValue;
		return properties.getStringProperty(key, fallback);
	}
}
