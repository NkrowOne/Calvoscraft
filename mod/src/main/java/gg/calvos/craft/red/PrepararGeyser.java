package gg.calvos.craft.red;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

/**
 * Geyser define sus entidades nada más cargar y solo escucha a tiempo a sus extensiones, que busca en su carpeta. Se le deja allí una
 * que únicamente señala a {@link ExtensionGeyser}, que va en este mod: así las dos partes son siempre de la misma versión.
 */
public final class PrepararGeyser implements PreLaunchEntrypoint {
	private static final String FICHA = """
		id: calvoscraft
		name: CalvosCraft
		main: gg.calvos.craft.red.ExtensionGeyser
		api: 2.11.0
		version: 1.0.0
		authors: [Calvos Inc.]
		""";

	@Override
	public void onPreLaunch() {
		if (!FabricLoader.getInstance().isModLoaded("geyser-fabric")) {
			return;
		}
		Path jar = FabricLoader.getInstance().getConfigDir().resolve("Geyser-Fabric/extensions/calvoscraft.jar");
		try {
			Files.createDirectories(jar.getParent());
			try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(jar))) {
				z.putNextEntry(new ZipEntry("extension.yml"));
				z.write(FICHA.getBytes(StandardCharsets.UTF_8));
				z.closeEntry();
			}
		} catch (IOException e) {
			LoggerFactory.getLogger("CalvosCraft").error("Los jugadores de Bedrock no verán la noria: no se ha podido preparar Geyser", e);
		}
	}
}
