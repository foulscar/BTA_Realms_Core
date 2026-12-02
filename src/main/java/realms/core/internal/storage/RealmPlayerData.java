package realms.core.internal.storage;

public interface RealmPlayerData {
	String realmscore$getLastPersistentRealmId();

	String realmscore$getLastPersistentRealmDimensionId();

	void realmscore$setSaveLocation(int dimensionId, double x, double y, double z, String realmId);

	void realmscore$clearSaveLocation();

	int realmscore$getSaveDimensionId();

	double realmscore$getSaveX();

	double realmscore$getSaveY();

	double realmscore$getSaveZ();

	boolean realmscore$hasSaveLocation();

	String realmscore$getSaveLocationRealmId();
}
