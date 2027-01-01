package gg.calvos.craft.cliente;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

/**
 * Teclas y opciones de otros mods que chocan con las nuestras. El modpack ya trae los valores buenos (modpack/ajustes), pero solo valen para instalaciones nuevas: aquí se cambian una vez a
 * quien ya jugaba, y solo las que siguen como vienen de serie. Se hace antes de cargar los mods, porque cada uno lee su archivo al iniciarse.
 */
public final class AjustesDeLosMods implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		FabricLoader fabric = FabricLoader.getInstance();
		Path ajustes = fabric.getConfigDir(), marca = ajustes.resolve("calvoscraft-ajustes.txt");
		if (fabric.getEnvironmentType() != EnvType.CLIENT || Files.exists(marca)) {
			return;
		}
		try {
			// La R recarga los shaders de Iris en plena partida, y el juego se para varios segundos. En los menús es la tecla de las recetas.
			Path opciones = fabric.getGameDir().resolve("options.txt");
			if (Files.exists(opciones)) {
				String antes = Files.readString(opciones);
				cambia(opciones, antes, antes.replaceAll("(?m)^(key_iris\\.keybind\\.reload:)key\\.keyboard\\.r(?=\\s*$)", "$1key.keyboard.unknown"));
			}
			// Andar a la izquierda (A) y pulsar C, la tecla de «Mi perfil», abría los ajustes de MaLiLib.
			json(ajustes.resolve("malilib.json"), todo -> tecla(todo, "Generic", "openGuiConfigs", "A,C", ""));
			boolean usaPlanos = usaPlanos(fabric.getGameDir().resolve("schematics"));
			json(ajustes.resolve("litematica.json"), todo -> {
				// La I es la mochila.
				tecla(todo, "Hotkeys", "renderInfoOverlay", "I", "J,I");
				valor(todo, "InfoOverlays", "blockInfoLinesEnabled", true, false);
				// Con un palo en la mano, los clics y la rueda del ratón movían planos en vez de jugar. A quien los usa se le deja.
				if (!usaPlanos) {
					valor(todo, "Generic", "toolItemEnabled", true, false);
				}
			});
			Files.createDirectories(ajustes);
			Files.writeString(marca, "Las teclas y opciones de otros mods que chocaban con las de CalvosCraft ya se han cambiado. Si eliminas este archivo, se revisarán de nuevo.\n");
		} catch (Exception e) {
			LoggerFactory.getLogger("CalvosCraft").warn("No se han podido revisar los ajustes de los mods", e);
		}
	}

	private static boolean usaPlanos(Path carpeta) throws IOException {
		if (!Files.isDirectory(carpeta)) {
			return false;
		}
		try (Stream<Path> dentro = Files.walk(carpeta, 4)) {
			return dentro.anyMatch(Files::isRegularFile);
		}
	}

	private interface Retoque {
		void en(JsonObject todo);
	}

	private static void json(Path archivo, Retoque retoque) throws IOException {
		if (!Files.exists(archivo)) {
			return;
		}
		String antes = Files.readString(archivo);
		if (!(JsonParser.parseString(antes) instanceof JsonObject todo)) {
			return;
		}
		JsonObject como = todo.deepCopy();
		retoque.en(todo);
		if (!todo.equals(como)) {
			cambia(archivo, antes, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(todo));
		}
	}

	private static void tecla(JsonObject todo, String grupo, String cual, String deSerie, String nueva) {
		if (todo.get(grupo) instanceof JsonObject g && g.get(cual) instanceof JsonObject t && t.get("keys") instanceof JsonPrimitive p && p.isString() && p.getAsString().equals(deSerie)) {
			t.addProperty("keys", nueva);
		}
	}

	private static void valor(JsonObject todo, String grupo, String cual, boolean deSerie, boolean nuevo) {
		if (todo.get(grupo) instanceof JsonObject g) {
			JsonElement v = g.get(cual);
			if (v instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean() == deSerie) {
				g.addProperty(cual, nuevo);
			}
		}
	}

	private static void cambia(Path archivo, String antes, String despues) throws IOException {
		if (!despues.equals(antes)) {
			Path nuevo = archivo.resolveSibling(archivo.getFileName() + ".nuevo");
			Files.writeString(nuevo, despues);
			Files.move(nuevo, archivo, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
