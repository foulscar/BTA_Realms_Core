package realms.core.internal.mixin;

import realms.core.internal.realm.RealmCreation;
import realms.core.internal.realm.PersonalRealms;
import realms.core.internal.util.Lang;
import realms.core.internal.realm.RealmInstanceManager;
import realms.core.internal.storage.RealmPlayerSaves;
import realms.core.internal.realm.RealmRegistry;
import realms.core.internal.storage.RealmPlayerData;
import net.minecraft.core.world.pos.TilePos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.player.PlayerServer;
import net.minecraft.server.net.PlayerList;
import net.minecraft.server.net.handler.PacketHandlerLogin;
import net.minecraft.server.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PacketHandlerLogin.class)
public abstract class PacketHandlerLoginMixin {
	@ModifyArg(
		method = "doLogin",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/core/net/packet/PacketLogin;<init>(Ljava/lang/String;Ljava/util/UUID;IJIIILjava/lang/String;)V"
		),
		index = 4
	)
	private int realmscore$sendParentDimension(int dimensionId) {
		return RealmRegistry.getClientDimensionId(dimensionId);
	}

	@Redirect(
		method = "doLogin",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/net/PlayerList;load(Lnet/minecraft/server/entity/player/PlayerServer;)V"
		)
	)
	private void realmscore$restoreLastPersistentRealm(PlayerList playerList, PlayerServer player) {
		RealmPlayerSaves.loadPlayerData(
			player.mcServer,
			((PlayerListAccessor) playerList).realmscore$getPlayerIo(),
			player
		);
		PersonalRealms.syncPersonalRealmId(player.mcServer, player.uuid, player.username);
		RealmPlayerData realmPlayer = (RealmPlayerData) player;
		MinecraftServer server = player.mcServer;
		if (realmPlayer.realmscore$getLastPersistentRealmId() == null) {
			if (server.getDimensionWorld(player.dimension) != null && !RealmRegistry.isRealmDimension(player.dimension)) {
				return;
			}
		} else {
			String dimensionId = realmPlayer.realmscore$getLastPersistentRealmDimensionId();
			String realmId = PersonalRealms.resolveRealmId(realmPlayer.realmscore$getLastPersistentRealmId(), player.uuid);
			int runtimeId = dimensionId == null || !RealmCreation.canRestoreRealm(realmId) ? -1 : RealmInstanceManager.loadRealmDimension(
				server,
				realmId,
				dimensionId
			);
			if (runtimeId >= 0) {
				player.dimension = runtimeId;
				return;
			}
		}

		WorldServer overworld = server.getDimensionWorld(0);
		if (overworld == null) {
			throw new IllegalStateException(Lang.t("realmscore.player.spawn_unavailable", player.username));
		}
		TilePos spawn = player.getPlayerSpawnPoint();
		if (spawn == null) {
			spawn = overworld.getSpawnPoint();
		}
		player.dimension = 0;
		player.setPos(spawn.x + 0.5, spawn.y + 1.0, spawn.z + 0.5);
	}
}
