package gg.calvos.craft.cliente;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

/**
 * El menú rápido de Emotecraft (tecla B) viene vacío. Se colocan ocho gestos la primera vez, y solo a quien no haya elegido ninguno: si
 * después los quita, no vuelven. Se hace antes de cargar los mods porque Emotecraft lee su archivo al iniciarse.
 */
public final class GestosDeSerie implements PreLaunchEntrypoint {
	/** Los identificadores de los gestos que trae Emotecraft, en el orden de las casillas: de izquierda a derecha y de arriba abajo. */
	private static final String[] GESTOS = {
		"33b912f8-0aa0-45e6-a2d4-9b5677e6f35c", // Saludar
		"96506a5e-a69c-4a18-9add-d43dfd272fa6", // Aplaudir
		"931b2bda-a25e-4e55-957a-88c46f5e9a7b", // Señalar
		"3045b335-12ca-4ddb-aca5-0aef450a5e4c", // Llamar la atención
		"0de63fbe-2f20-44e0-8969-479b76ceeb6b", // Llevarse la mano a la cara
		"a2969c42-520f-4c5c-a024-a7d0a2b7b4d1", // Llorar
		"ebfb1e69-330a-4970-8bca-f5625c90681a", // Voltereta
		"d877a4b8-3046-4d41-8324-a58e230f4a60", // Caramelldansen
	};
	/** La última versión del archivo que guardaba identificadores. Al leerla, Emotecraft los cambia por los gestos y la actualiza. */
	private static final int CON_IDENTIFICADORES = 4;

	@Override
	public void onPreLaunch() {
		FabricLoader fabric = FabricLoader.getInstance();
		if (fabric.getEnvironmentType() != EnvType.CLIENT || !fabric.isModLoaded("emotecraft")) {
			return;
		}
		Path marca = fabric.getConfigDir().resolve("calvoscraft-gestos.txt");
		if (Files.exists(marca)) {
			return;
		}
		try {
			colocar(fabric.getConfigDir().resolve("emotecraft.json"));
			Files.writeString(marca, "Los gestos de serie ya se han colocado. Si eliminas este archivo y el menú rápido está vacío, se colocarán de nuevo.\n");
		} catch (Exception e) {
			LoggerFactory.getLogger("CalvosCraft").warn("No se han podido colocar los gestos de serie", e);
		}
	}

	private static void colocar(Path archivo) throws Exception {
		JsonObject ajustes = Files.exists(archivo) ? JsonParser.parseString(Files.readString(archivo)).getAsJsonObject() : new JsonObject();
		// Las teclas asignadas a gestos cambiaron de formato a la vez que el menú: con alguna guardada no se puede usar la versión anterior.
		if (!vacio(ajustes.get("fastmenu")) || !vacio(ajustes.get("keys"))) {
			return;
		}
		JsonObject pagina = new JsonObject();
		for (int i = 0; i < GESTOS.length; i++) {
			pagina.addProperty(Integer.toString(i), GESTOS[i]);
		}
		JsonObject menu = new JsonObject();
		menu.add("0", pagina);
		ajustes.addProperty("config_version", CON_IDENTIFICADORES);
		ajustes.add("fastmenu", menu);
		Path nuevo = archivo.resolveSibling("emotecraft.json.nuevo");
		Files.createDirectories(archivo.getParent());
		Files.writeString(nuevo, new GsonBuilder().setPrettyPrinting().create().toJson(ajustes));
		Files.move(nuevo, archivo, StandardCopyOption.REPLACE_EXISTING);
	}

	private static boolean vacio(JsonElement e) {
		return e == null || e.isJsonNull() || e.isJsonObject() && e.getAsJsonObject().isEmpty() || e.isJsonArray() && e.getAsJsonArray().isEmpty();
	}
}
