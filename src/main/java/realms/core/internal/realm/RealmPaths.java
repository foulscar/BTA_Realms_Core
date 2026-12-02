package realms.core.internal.realm;

import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** The folders realms live in, next to the server's own world folder. */
public record RealmPaths(Path baseWorld, Path persistent, Path personal, Path temporary, Path templates, Path playerSaveIndex) {
	public static RealmPaths create(MinecraftServer server, String worldName) throws IOException {
		Path siblings = server.getFile("").toPath().toAbsolutePath().normalize();
		Path persistent = siblings.resolve("realms_PERSISTENT");
		Path personal = siblings.resolve("realms_PERSONAL");
		Path templates = siblings.resolve("realms_TEMPLATES");
		Files.createDirectories(persistent);
		Files.createDirectories(personal);
		Files.createDirectories(templates);
		return new RealmPaths(
			server.getFile(worldName).toPath().toAbsolutePath().normalize(),
			persistent,
			personal,
			siblings.resolve("realms_TEMPORARY"),
			templates,
			persistent.resolve("player-save-index.properties")
		);
	}
}
