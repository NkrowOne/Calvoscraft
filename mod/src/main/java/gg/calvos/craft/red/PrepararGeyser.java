package gg.calvos.craft.red;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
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
		nombres();
		frases();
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

	/** Los textos de los mods, que Geyser no conoce: sin esto, en Bedrock una mesa se llama «item.tsa.oak_table». Los busca en el idioma en_us cuando faltan en el del jugador. */
	private static void nombres() {
		JsonObject todos = new JsonObject();
		Path datos = FabricLoader.getInstance().getModContainer("calvoscraft").flatMap(m -> m.findPath("resourcepacks/servidor/data")).orElseThrow();
		try (Stream<Path> l = Files.walk(datos)) {
			for (Path p : l.filter(q -> q.endsWith("lang/es_es.json")).sorted().toList()) {
				JsonParser.parseString(Files.readString(p)).getAsJsonObject().entrySet().forEach(e -> todos.add(e.getKey(), e.getValue()));
			}
			// El logo, los títulos y los iconos del chat: letras con dibujo del paquete de Bedrock (herramientas/generar_menus_bedrock.py).
			Path letras = FabricLoader.getInstance().getModContainer("calvoscraft").flatMap(m -> m.findPath("calvoscraft/letras_bedrock.json")).orElseThrow();
			JsonParser.parseString(Files.readString(letras)).getAsJsonObject().entrySet().forEach(e -> todos.add(e.getKey(), e.getValue()));
			Path salida = FabricLoader.getInstance().getConfigDir().resolve("Geyser-Fabric/locales/overrides/en_us.json");
			Files.createDirectories(salida.getParent());
			Files.writeString(salida, todos.toString());
		} catch (IOException e) {
			LoggerFactory.getLogger("CalvosCraft").error("Los jugadores de Bedrock verán sin traducir los objetos de los mods", e);
		}
	}

	/** Lo que dice Geyser cuando echa a alguien o no le deja entrar. Sin esto, al reiniciar se leía «Apagando el proxy de Geyser». En inglés también: es el idioma que usa si no conoce el del jugador. */
	private static void frases() {
		Path idiomas = FabricLoader.getInstance().getConfigDir().resolve("Geyser-Fabric/languages");
		try {
			byte[] frases = Files.readAllBytes(FabricLoader.getInstance().getModContainer("calvoscraft").flatMap(m -> m.findPath("calvoscraft/geyser.properties")).orElseThrow());
			Files.createDirectories(idiomas);
			for (String idioma : new String[] {"es_ES", "es_MX", "en_US"}) {
				Files.write(idiomas.resolve(idioma + ".properties"), frases);
			}
		} catch (IOException e) {
			LoggerFactory.getLogger("CalvosCraft").error("Los jugadores de Bedrock leerán los avisos de Geyser sin adaptar", e);
		}
	}
}
