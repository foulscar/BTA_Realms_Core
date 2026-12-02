package realms.core.internal.mixin;

import realms.core.internal.route.PlayerLanding;
import com.mojang.nbt.tags.CompoundTag;
import realms.core.internal.storage.RealmPlayerData;
import realms.core.internal.storage.RealmPlayerSaves;
import realms.core.internal.realm.RealmRegistry;
import net.minecraft.server.entity.player.PlayerServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerServer.class)
public abstract class PlayerServerMixin implements RealmPlayerData {
	private static final String PERSISTENT_REALM_KEY = "RealmsCorePersistentRealm";
	private static final String PERSISTENT_REALM_DIMENSION_KEY = "RealmsCorePersistentRealmDimensionName";

	@Unique
	private String realmscore$lastPersistentRealmId;

	@Unique
	private String realmscore$lastPersistentRealmDimensionId;

	@Unique
	private int realmscore$saveDimensionId;

	@Unique
	private double realmscore$saveX;

	@Unique
	private double realmscore$saveY;

	@Unique
	private double realmscore$saveZ;

	@Unique
	private String realmscore$saveLocationRealmId;

	@Unique
	private String realmscore$saveLocationRealmDimensionId;

	@Unique
	private boolean realmscore$hasSaveLocation;

	@Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
	private void realmscore$savePersistentRealm(CompoundTag data, CallbackInfo ci) {
		String realmId = this.realmscore$saveLocationRealmId;
		String dimensionId = this.realmscore$saveLocationRealmDimensionId;
		if (realmId == null) {
			PlayerServer player = (PlayerServer) (Object) this;
			if (RealmRegistry.isPersistentDimension(player.dimension)) {
				realmId = RealmRegistry.getRealmId(player.dimension);
				dimensionId = RealmRegistry.getDimensionId(player.dimension);
			}
		}
		data.putString(PERSISTENT_REALM_KEY, realmId == null ? "" : realmId);
		data.putString(PERSISTENT_REALM_DIMENSION_KEY, dimensionId == null ? "" : dimensionId);
		RealmPlayerSaves.recordRealmCoords((PlayerServer) (Object) this);
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void realmscore$tickLandingHold(CallbackInfo ci) {
		PlayerLanding.tickLandingHold((PlayerServer) (Object) this);
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void realmscore$loadPersistentRealm(CompoundTag data, CallbackInfo ci) {
		String value = data.getString(PERSISTENT_REALM_KEY);
		this.realmscore$lastPersistentRealmId = value.isEmpty() ? null : value;
		String dimensionId = data.getString(PERSISTENT_REALM_DIMENSION_KEY);
		this.realmscore$lastPersistentRealmDimensionId = dimensionId.isEmpty() ? null : dimensionId;
	}

	@Override
	public String realmscore$getLastPersistentRealmId() {
		return this.realmscore$lastPersistentRealmId;
	}

	@Override
	public String realmscore$getLastPersistentRealmDimensionId() {
		return this.realmscore$lastPersistentRealmDimensionId;
	}

	@Override
	public void realmscore$setSaveLocation(int dimensionId, double x, double y, double z, String realmId) {
		this.realmscore$saveDimensionId = dimensionId;
		this.realmscore$saveX = x;
		this.realmscore$saveY = y;
		this.realmscore$saveZ = z;
		this.realmscore$saveLocationRealmId = realmId;
		this.realmscore$saveLocationRealmDimensionId = realmId == null ? null : RealmRegistry.getDimensionId(dimensionId);
		this.realmscore$hasSaveLocation = true;
	}

	@Override
	public void realmscore$clearSaveLocation() {
		this.realmscore$saveLocationRealmId = null;
		this.realmscore$hasSaveLocation = false;
	}

	@Override
	public int realmscore$getSaveDimensionId() {
		return this.realmscore$saveDimensionId;
	}

	@Override
	public double realmscore$getSaveX() {
		return this.realmscore$saveX;
	}

	@Override
	public double realmscore$getSaveY() {
		return this.realmscore$saveY;
	}

	@Override
	public double realmscore$getSaveZ() {
		return this.realmscore$saveZ;
	}

	@Override
	public String realmscore$getSaveLocationRealmId() {
		return this.realmscore$saveLocationRealmId;
	}

	@Override
	public boolean realmscore$hasSaveLocation() {
		return this.realmscore$hasSaveLocation;
	}
}
