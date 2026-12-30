package gg.calvos.craft.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

/**
 * Con quién se ha coincidido de cerca en CalvosCraft, para que el launcher lo muestre en «Amigos». Se queda en el ordenador de
 * cada jugador: ni el servidor ni los demás lo reciben. Solo el nombre y cuándo fue, nunca dónde.
 */
final class Recientes {
	/** Cuatro chunks, en bloques. La altura no cuenta. */
	private static final double ALCANCE = 64;
	private static final int CADA = 20;
	private static final long GUARDAR_CADA = 60;
	private static final int MAXIMO = 50;
	private static final long CADUCA = 30L * 24 * 3600;

	private final Path archivo;
	/** Nombre y última vez, en segundos desde 1970. */
	private final Map<String, Long> vistos;
	private int turno;
	private long guardado;
	private boolean cambios;

	Recientes(Path archivo) {
		this.archivo = archivo;
		this.vistos = leer(archivo);
	}

	void mirar(Minecraft juego) {
		if (++turno % CADA != 0 || juego.player == null || juego.level == null || juego.getConnection() == null) {
			return;
		}
		long ahora = System.currentTimeMillis() / 1000;
		boolean nuevo = false;
		for (AbstractClientPlayer otro : juego.level.players()) {
			// Quien observa sin participar o va invisible no debe quedar anotado, y quien no está en la lista de jugadores no es una persona.
			if (otro == juego.player || otro.isSpectator() || otro.isInvisible() || juego.getConnection().getPlayerInfo(otro.getUUID()) == null
				|| Math.hypot(otro.getX() - juego.player.getX(), otro.getZ() - juego.player.getZ()) > ALCANCE) {
				continue;
			}
			nuevo |= vistos.put(otro.getGameProfile().name(), ahora) == null;
			cambios = true;
		}
		if (nuevo || ahora - guardado >= GUARDAR_CADA) {
			guardar();
		}
	}

	void guardar() {
		if (!cambios) {
			return;
		}
		cambios = false;
		guardado = System.currentTimeMillis() / 1000;
		vistos.values().removeIf(cuando -> guardado - cuando > CADUCA);
		JsonArray lista = new JsonArray();
		vistos.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).limit(MAXIMO).forEach(e -> {
			JsonObject uno = new JsonObject();
			uno.addProperty("name", e.getKey());
			uno.addProperty("seen", e.getValue());
			lista.add(uno);
		});
		try {
			Archivos.escribir(archivo, lista.toString());
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se han podido guardar los jugadores recientes", e);
		}
	}

	private static Map<String, Long> leer(Path archivo) {
		Map<String, Long> vistos = new HashMap<>();
		try {
			if (Files.isRegularFile(archivo)) {
				for (JsonElement e : JsonParser.parseString(Files.readString(archivo)).getAsJsonArray()) {
					vistos.put(e.getAsJsonObject().get("name").getAsString(), e.getAsJsonObject().get("seen").getAsLong());
				}
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se han podido leer los jugadores recientes: se empieza de nuevo", e);
		}
		return vistos;
	}
}
