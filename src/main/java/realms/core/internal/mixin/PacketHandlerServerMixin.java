package realms.core.internal.mixin;

import realms.core.internal.route.PlayerLanding;
import net.minecraft.core.net.packet.Packet;
import net.minecraft.core.net.packet.PacketMovePlayer;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.net.handler.PacketHandlerServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PacketHandlerServer.class)
public abstract class PacketHandlerServerMixin {
	@Shadow
	private PlayerServer playerEntity;

	@Inject(method = "handleMovePlayer", at = @At("HEAD"))
	private void realmscore$recordLandingReport(PacketMovePlayer packet, CallbackInfo ci) {
		PlayerLanding.onClientMove(this.playerEntity, packet);
	}

	@ModifyVariable(method = "sendPacket", at = @At("HEAD"), argsOnly = true)
	private Packet realmscore$showLoadingPumpkin(Packet packet) {
		return PlayerLanding.maskHeadForLoading(this.playerEntity, packet);
	}
}
