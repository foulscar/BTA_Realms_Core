package realms.core.internal.mixin;

import realms.core.internal.route.PersonalInvites;
import realms.core.internal.route.PlayerLanding;
import realms.core.internal.realm.RealmUnloading;
import realms.core.internal.storage.RealmPlayerSaves;
import realms.core.internal.realm.RealmRegistry;
import realms.core.internal.route.RealmRoutes;
import realms.core.internal.storage.RealmPlayerData;
import net.minecraft.core.data.registry.Registries;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.net.packet.Packet;
import net.minecraft.core.player.gamemode.Gamemode;
import net.minecraft.core.net.packet.PacketRespawn;
import net.minecraft.core.world.Dimension;
import net.minecraft.core.world.PortalHandler;
import net.minecraft.core.world.World;
import net.minecraft.core.entity.Entity;
import net.minecraft.core.util.helper.DyeColor;
import net.minecraft.core.world.pos.TilePos;
import net.minecraft.core.world.save.PlayerIO;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.net.PlayerList;
import net.minecraft.server.net.handler.PacketHandlerServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
	@Unique
	private static final ThreadLocal<Integer> realmscore$sourceDimension = new ThreadLocal<>();

	@Unique
	private static final ThreadLocal<Integer> realmscore$respawnDimension = new ThreadLocal<>();

	@ModifyVariable(method = "sendPlayerToOtherDimension", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int realmscore$routeTransfer(int targetDimension, PlayerServer player) {
		return RealmRoutes.resolveTransferTarget(player.dimension, targetDimension);
	}

	@ModifyVariable(method = "recreatePlayerEntity", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int realmscore$routeRespawn(int targetDimension, PlayerServer player) {
		int resolved = RealmRoutes.resolveRespawnTarget(player.dimension, targetDimension);
		realmscore$respawnDimension.set(resolved);
		return resolved;
	}

	@Redirect(
		method = "recreatePlayerEntity",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/entity/player/PlayerServer;getPlayerSpawnPoint()Lnet/minecraft/core/world/pos/TilePos;"
		)
	)
	private TilePos realmscore$respawnSpawnPoint(PlayerServer player) {
		Integer dimension = realmscore$respawnDimension.get();
		return RealmPlayerSaves.spawnPointForDimension(player, dimension == null ? player.dimension : dimension);
	}

	@Redirect(
		method = "recreatePlayerEntity",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/entity/player/PlayerServer;setGamemodeOnLogin(Lnet/minecraft/core/player/gamemode/Gamemode;)V"
		)
	)
	private void realmscore$applyRespawnDimension(PlayerServer newPlayer, Gamemode gamemode) {
		newPlayer.setGamemodeOnLogin(gamemode);
		Integer dimension = realmscore$respawnDimension.get();
		if (dimension != null) {
			newPlayer.dimension = dimension;
		}
	}

	@Redirect(
		method = "sendPlayerToOtherDimension",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/core/world/PortalHandler;teleportEntity(Lnet/minecraft/core/world/World;Lnet/minecraft/core/entity/Entity;Lnet/minecraft/core/util/helper/DyeColor;Lnet/minecraft/core/world/Dimension;Lnet/minecraft/core/world/Dimension;)V"
		)
	)
	private void realmscore$connectPortal(PortalHandler handler, World world, Entity entity, DyeColor portalColor, Dimension lastDim, Dimension newDim) {
		if (RealmRoutes.bypassesPortalConnection()) {
			return;
		}
		handler.teleportEntity(world, entity, portalColor, lastDim, newDim);
	}

	@Inject(method = "sendPlayerToOtherDimension", at = @At("HEAD"))
	private void realmscore$captureSource(PlayerServer player, int targetDimension, net.minecraft.core.util.helper.DyeColor portalColor, boolean forceRespawn, CallbackInfo ci) {
		realmscore$sourceDimension.set(player.dimension);
	}

	@Inject(method = "recreatePlayerEntity", at = @At("HEAD"))
	private void realmscore$captureRespawnSource(PlayerServer player, int targetDimension, CallbackInfoReturnable<PlayerServer> cir) {
		PlayerLanding.releaseHold(player);

		PlayerLanding.placeLoadingPumpkin(player);
		realmscore$sourceDimension.set(player.dimension);
	}

	@Inject(
		method = "sendPlayerToOtherDimension",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/net/PlayerList;syncPlayerDimension(Lnet/minecraft/server/entity/player/PlayerServer;)V",
			shift = At.Shift.BEFORE
		)
	)
	private void realmscore$pumpkinBeforeChunkDrop(PlayerServer player, int targetDimension, net.minecraft.core.util.helper.DyeColor portalColor, boolean forceRespawn, CallbackInfo ci) {
		Integer source = realmscore$sourceDimension.get();
		if (PlayerLanding.sameBaseDimension(source == null ? player.dimension : source, targetDimension)) {
			PlayerLanding.placeLoadingPumpkin(player);
		}
	}

	@Inject(method = "sendPlayerToOtherDimension", at = @At("TAIL"))
	private void realmscore$clearSource(PlayerServer player, int targetDimension, net.minecraft.core.util.helper.DyeColor portalColor, boolean generatePortal, CallbackInfo ci) {
		Integer source = realmscore$sourceDimension.get();
		realmscore$sourceDimension.remove();
		int from = source == null ? player.dimension : source;
		boolean explicit = PlayerLanding.applyTransferCoordinates(player, from, generatePortal);
		if (PlayerLanding.sameBaseDimension(from, player.dimension)) {
			PlayerLanding.holdUntilChunksSent(player, explicit);
		}

		if (source != null && !RealmRoutes.inSameRealm(source, player.dimension)) {
			PersonalInvites.cancelFrom(MinecraftServer.getInstance(), player.uuid);
			RealmUnloading.onPlayerLeftDimension(MinecraftServer.getInstance(), source, player);
		}
	}

	@Inject(method = "recreatePlayerEntity", at = @At("TAIL"))
	private void realmscore$clearRespawnSource(PlayerServer player, int targetDimension, CallbackInfoReturnable<PlayerServer> cir) {
		realmscore$respawnDimension.remove();
		PlayerServer respawned = cir.getReturnValue();
		Integer source = realmscore$sourceDimension.get();
		realmscore$sourceDimension.remove();

		if (respawned != null) {
			if (source != null && !RealmRoutes.inSameRealm(source, respawned.dimension)) {
				PersonalInvites.cancelFrom(MinecraftServer.getInstance(), player.uuid);
			}
			PlayerLanding.carryLoadingPumpkin(player, respawned);
			if (PlayerLanding.sameBaseDimension(source == null ? player.dimension : source, respawned.dimension)) {
				PlayerLanding.holdUntilChunksSent(respawned);
			} else {
				PlayerLanding.releaseHold(respawned);
			}
		}
		if (source != null) {
			RealmUnloading.onPlayerLeftDimension(MinecraftServer.getInstance(), source, player);
		}
	}

	@Inject(method = "playerLoggedOut", at = @At("HEAD"))
	private void realmscore$releaseHoldBeforeLogout(PlayerServer player, CallbackInfo ci) {
		PlayerLanding.releaseHold(player);
	}

	@Inject(method = "playerLoggedOut", at = @At("TAIL"))
	private void realmscore$unloadAfterLogout(PlayerServer player, CallbackInfo ci) {
		PersonalInvites.onLogout(MinecraftServer.getInstance(), player.uuid);
		RealmUnloading.onPlayerLeftDimension(MinecraftServer.getInstance(), player.dimension, player);
	}

	@Redirect(
		method = {"sendPlayerToOtherDimension", "recreatePlayerEntity"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/net/handler/PacketHandlerServer;sendPacket(Lnet/minecraft/core/net/packet/Packet;)V"
		)
	)
	private void realmscore$remapRespawn(PacketHandlerServer handler, Packet packet) {
		if (!(packet instanceof PacketRespawn respawn)) {
			handler.sendPacket(packet);
			return;
		}

		int targetServerDimension = respawn.respawnDimensionId;
		int targetClientDimension = RealmRegistry.getClientDimensionId(targetServerDimension);
		Integer sourceServerDimension = realmscore$sourceDimension.get();
		int sourceClientDimension = sourceServerDimension == null
			? targetClientDimension
			: RealmRegistry.getClientDimensionId(sourceServerDimension);
		boolean realmTransition = sourceServerDimension != null
			&& sourceServerDimension != targetServerDimension
			&& (RealmRegistry.isRealmDimension(sourceServerDimension) || RealmRegistry.isRealmDimension(targetServerDimension));

		if (realmTransition && sourceClientDimension == targetClientDimension) {
			Dimension alternate = findAlternateClientDimension(targetClientDimension);
			if (alternate != null) {
				int worldTypeId = Registries.WORLD_TYPES.getNumericIdOfItem(alternate.defaultWorldType);
				handler.sendPacket(new PacketRespawn(alternate.id, worldTypeId));
			}
		}

		respawn.respawnDimensionId = targetClientDimension;
		handler.sendPacket(respawn);
	}

	@Redirect(
		method = {"playerLoggedOut", "savePlayerStates"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/core/world/save/PlayerIO;save(Lnet/minecraft/core/entity/player/Player;)V"
		)
	)
	private void realmscore$preserveEphemeralPlayerSave(PlayerIO playerIO, Player player) {
		realmscore$savePlayerData(playerIO, player);
	}

	@Unique
	private static void realmscore$savePlayerData(PlayerIO playerIO, Player player) {
		if (!(player instanceof PlayerServer serverPlayer)) {
			return;
		}
		RealmPlayerData data = (RealmPlayerData) serverPlayer;
		if (RealmRegistry.isPersistentDimension(serverPlayer.dimension) || !data.realmscore$hasSaveLocation()) {
			RealmPlayerSaves.savePlayerData(playerIO, player);
			return;
		}

		int dimension = serverPlayer.dimension;
		double x = serverPlayer.x;
		double y = serverPlayer.y;
		double z = serverPlayer.z;
		serverPlayer.dimension = data.realmscore$getSaveDimensionId();
		serverPlayer.x = data.realmscore$getSaveX();
		serverPlayer.y = data.realmscore$getSaveY();
		serverPlayer.z = data.realmscore$getSaveZ();
		try {
			RealmPlayerSaves.savePlayerData(playerIO, player);
		} finally {
			serverPlayer.dimension = dimension;
			serverPlayer.x = x;
			serverPlayer.y = y;
			serverPlayer.z = z;
		}
	}

	@Inject(
		method = "sendPlayerToOtherDimension",
		at = @At("HEAD")
	)
	private void realmscore$saveBeforeEphemeralTransfer(PlayerServer player, int targetDimension, net.minecraft.core.util.helper.DyeColor portalColor, boolean forceRespawn, CallbackInfo ci) {
		PlayerLanding.releaseHold(player);
		RealmPlayerData data = (RealmPlayerData) player;
		if (!RealmRegistry.isPersistentDimension(player.dimension) && RealmRegistry.isPersistentDimension(targetDimension)) {
			data.realmscore$clearSaveLocation();
		}
		RealmPlayerSaves.beginPlayerTransfer(
			((PlayerListAccessor) this).realmscore$getPlayerIo(),
			player,
			targetDimension
		);
		if (!RealmRegistry.isRealmDimension(targetDimension)) {
			return;
		}
		if (!RealmRegistry.isPersistentDimension(targetDimension)) {
			data.realmscore$setSaveLocation(
				player.dimension,
				player.x,
				player.y,
				player.z,
				RealmRegistry.isPersistentDimension(player.dimension)
					? RealmRegistry.getRealmId(player.dimension)
					: null
			);
			RealmPlayerSaves.savePlayerData(
				((PlayerListAccessor) this).realmscore$getPlayerIo(),
				player
			);
		}
	}

	@Unique
	private static Dimension findAlternateClientDimension(int currentDimensionId) {
		for (int id = 0; id <= 2; id++) {
			Dimension dimension = Dimension.getDimensionList().get(id);
			if (dimension != null && dimension.id != currentDimensionId) {
				return dimension;
			}
		}
		return null;
	}
}
