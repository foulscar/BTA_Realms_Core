package realms.core.internal.mixin;

import realms.core.internal.route.PlayerLanding;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.net.command.CommandSource;
import net.minecraft.core.net.command.commands.CommandSpawn;
import net.minecraft.core.world.World;
import net.minecraft.server.entity.player.PlayerServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CommandSpawn.class)
public abstract class CommandSpawnMixin {
	@Redirect(
		method = "lambda$register$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/core/net/command/CommandSource;getWorld(I)Lnet/minecraft/core/world/World;"
		)
	)
	private static World realmscore$spawnWorld(CommandSource source, int dimension) {
		Player sender = source.getSender();
		return source.getWorld(sender == null ? dimension : PlayerLanding.spawnDimensionFor(sender.dimension));
	}

	@Redirect(
		method = "lambda$register$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/core/net/command/CommandSource;teleportPlayerToPos(Lnet/minecraft/core/entity/player/Player;DDD)V"
		)
	)
	private static void realmscore$holdAfterSpawnTeleport(CommandSource source, Player player, double x, double y, double z) {
		source.teleportPlayerToPos(player, x, y, z);
		if (player instanceof PlayerServer server) {
			PlayerLanding.holdUntilChunksSent(server);
		}
	}
}
