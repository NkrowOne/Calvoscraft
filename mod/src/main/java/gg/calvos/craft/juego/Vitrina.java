package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import eu.pb4.polymer.resourcepack.api.ResourcePackBuilder;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * El objeto elegido en el Mercado, en la Armería y en los progresos, a más del doble de su tamaño. Los dibujos grandes de los objetos de Minecraft vienen hechos
 * (herramientas/generar_iconos_menu.py); los de otros mods y los de las armas con aspecto se preparan al arrancar, con el paquete de recursos.
 */
public final class Vitrina {
	/** El mismo que en generar_iconos_menu.py. */
	private static final float AUMENTO = 2.2F;
	private static final String GRANDE = "grande/";
	/** Los que se han preparado, por espacio y nombre de su dibujo. */
	private static final Set<String> HECHOS = ConcurrentHashMap.newKeySet();

	private Vitrina() {
	}

	/** El objeto para la vitrina: uno solo, grande si tiene dibujo. */
	static ItemStack poner(ItemStack i) {
		ItemStack uno = i.copyWithCount(1);
		Identifier dibujo = uno.get(DataComponents.ITEM_MODEL);
		if (dibujo == null) {
			return uno;
		}
		boolean deMinecraft = dibujo.getNamespace().equals("minecraft");
		if (!(deMinecraft ? Vitrina.class.getResource("/assets/" + CalvosCraft.ID + "/items/" + GRANDE + "minecraft/" + dibujo.getPath() + ".json") != null : HECHOS.contains(dibujo.toString()))) {
			return uno;
		}
		if (!BuiltInRegistries.ITEM.getKey(uno.getItem()).getNamespace().equals("minecraft")) {
			// Polymer le pone a cada objeto de un mod su propio dibujo: aquí va otro con su nombre.
			ItemStack otro = new ItemStack(Items.PAPER);
			otro.set(DataComponents.ITEM_NAME, uno.getHoverName());
			uno = otro;
		}
		return Botonera.con(uno, GRANDE + dibujo.getNamespace() + "/" + dibujo.getPath());
	}

	/** Con el paquete ya montado: los muebles que vende el Mercado, los objetos de otros mods que llevan los progresos y nuestras armas, escudos y piezas de la base. */
	public static void preparar(ResourcePackBuilder paquete) {
		Set<String> cuales = new LinkedHashSet<>(Mercado.muebles());
		cuales.addAll(MenuPerfil.ajenos());
		Path nuestros = FabricLoader.getInstance().getModContainer(CalvosCraft.ID).orElseThrow().findPath("assets/" + CalvosCraft.ID + "/items").orElseThrow();
		for (String carpeta : List.of("arma", "base")) {
			try (Stream<Path> archivos = Files.list(nuestros.resolve(carpeta))) {
				archivos.map(a -> a.getFileName().toString()).filter(a -> a.endsWith(".json")).forEach(a -> cuales.add(CalvosCraft.ID + ":" + carpeta + "/" + a.replace(".json", "")));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		for (String cual : cuales) {
			Identifier id = Identifier.parse(cual);
			JsonObject suyo = leer(paquete, "assets/" + id.getNamespace() + "/items/" + id.getPath() + ".json");
			if (suyo != null) {
				paquete.addData("assets/" + CalvosCraft.ID + "/items/" + GRANDE + id.getNamespace() + "/" + id.getPath() + ".json", grande(paquete, suyo).toString().getBytes(StandardCharsets.UTF_8));
				HECHOS.add(cual);
			}
		}
	}

	private static JsonObject leer(ResourcePackBuilder paquete, String archivo) {
		byte[] datos = paquete.getData(archivo);
		return datos == null ? null : JsonParser.parseString(new String(datos, StandardCharsets.UTF_8)).getAsJsonObject();
	}

	private static JsonObject grande(ResourcePackBuilder paquete, JsonObject suyo) {
		JsonObject modelo = suyo.getAsJsonObject("model"), todo = new JsonObject(), mas = new JsonObject();
		JsonArray uno = new JsonArray();
		uno.add(modelo);
		Vector3f mueve = mueve(pose(paquete, modelo)).add(new Vector3f((1 - AUMENTO) / 2));
		mas.add("translation", lista(mueve.x, mueve.y, mueve.z));
		mas.add("left_rotation", lista(0, 0, 0, 1));
		mas.add("scale", lista(AUMENTO, AUMENTO, AUMENTO));
		mas.add("right_rotation", lista(0, 0, 0, 1));
		JsonObject junto = new JsonObject();
		junto.addProperty("type", "minecraft:composite");
		junto.add("models", uno);
		junto.add("transformation", mas);
		suyo.entrySet().forEach(e -> todo.add(e.getKey(), e.getValue()));
		todo.addProperty("oversized_in_gui", true);
		todo.add("model", junto);
		return todo;
	}

	private static JsonArray lista(float... n) {
		JsonArray l = new JsonArray();
		for (float x : n) {
			l.add(x);
		}
		return l;
	}

	/** Cómo se coloca en un menú: lo de su modelo o lo del primero de sus padres que lo diga. Vacío si es un bloque corriente, que queda en el centro. */
	private static JsonObject pose(ResourcePackBuilder paquete, JsonObject definicion) {
		JsonObject m = definicion;
		while (!m.has("model") || !m.get("model").isJsonPrimitive()) {
			if (m.has("base")) {
				break;
			}
			m = m.has("models") ? m.getAsJsonArray("models").get(0).getAsJsonObject() : m.has("on_false") ? m.getAsJsonObject("on_false") : enMenu(m);
			if (m == null) {
				return new JsonObject();
			}
		}
		String nombre = m.get(m.has("base") ? "base" : "model").getAsString();
		while (nombre != null) {
			Identifier id = Identifier.parse(nombre);
			JsonObject modelo = leer(paquete, "assets/" + id.getNamespace() + "/models/" + id.getPath() + ".json");
			if (modelo == null) {
				return new JsonObject();
			}
			if (modelo.has("display") && modelo.getAsJsonObject("display").has("gui")) {
				return modelo.getAsJsonObject("display").getAsJsonObject("gui");
			}
			nombre = modelo.has("parent") ? modelo.get("parent").getAsString() : null;
		}
		return new JsonObject();
	}

	/** De un dibujo que cambia, el que se ve en un menú. */
	private static JsonObject enMenu(JsonObject m) {
		if (m.has("cases")) {
			for (var c : m.getAsJsonArray("cases")) {
				if (c.getAsJsonObject().get("when").toString().contains("\"gui\"")) {
					return c.getAsJsonObject().getAsJsonObject("model");
				}
			}
		}
		return m.getAsJsonObject("fallback");
	}

	/** El juego gira, encoge y mueve un objeto después de agrandarlo: sin esto, los que no están en el centro de su casilla saldrían más desviados. */
	private static Vector3f mueve(JsonObject pose) {
		Vector3f t = vector(pose, "translation", 0), giro = vector(pose, "rotation", 0), medida = vector(pose, "scale", 1);
		double grado = Math.PI / 180;
		return new Quaternionf().rotationXYZ((float) (giro.x * grado), (float) (giro.y * grado), (float) (giro.z * grado)).conjugate().transform(t.mul((AUMENTO - 1) / 16)).div(medida);
	}

	private static Vector3f vector(JsonObject de, String cual, float si) {
		if (!de.has(cual)) {
			return new Vector3f(si);
		}
		JsonArray l = de.getAsJsonArray(cual);
		return new Vector3f(l.get(0).getAsFloat(), l.get(1).getAsFloat(), l.get(2).getAsFloat());
	}
}
