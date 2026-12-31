package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * Los puestos de la ciudad con alguien que atiende. Cada uno tiene su sitio en ciudad.json, con esta misma clave, y su vecino lo nombra en vecinos.json («puesto»).
 * Un clic en el vecino o en cualquier bloque del puesto abre su menú.
 */
public final class Mostrador {
	private static final Map<String, Consumer<ServerPlayer>> PUESTOS = new LinkedHashMap<>();

	static {
		PUESTOS.put("mercado", Mercado::abrir);
		PUESTOS.put(Armeria.CLAVE, Armeria::abrir);
		PUESTOS.put("inmobiliaria", MenuInmobiliaria::abrir);
	}

	private Mostrador() {
	}

	/** Lo que pasa al hacer clic en quien lo atiende. */
	public static void abrir(ServerPlayer j, String clave) {
		Seguimiento.encontrado(j, Vecinos.quienAtiende(clave));
		PUESTOS.getOrDefault(clave, q -> {
		}).accept(j); // Un puesto puede estar ya en la ciudad y no tener menú todavía.
	}

	/** El puesto del que es ese bloque, o null. */
	static String en(BlockPos p) {
		for (String clave : PUESTOS.keySet()) {
			JsonObject m = Boceto.DATOS.getAsJsonObject(clave);
			if (m == null || Math.abs(p.getX() - m.get("x").getAsDouble()) > 5 || Math.abs(p.getZ() - m.get("z").getAsDouble()) > 5) {
				continue;
			}
			double giro = Math.toRadians(m.get("giro").getAsDouble()), dx = p.getX() + 0.5 - m.get("x").getAsDouble(), dz = p.getZ() + 0.5 - m.get("z").getAsDouble();
			long delante = Math.round(-dx * Math.sin(giro) + dz * Math.cos(giro)), lado = Math.round(dx * Math.cos(giro) + dz * Math.sin(giro));
			int alto = p.getY() - m.get("y").getAsInt();
			if (delante >= -2 && delante <= 1 && Math.abs(lado) <= 3 && alto >= 0 && alto <= 4) {
				return clave;
			}
		}
		return null;
	}

	/** Señala el camino hasta quien atiende el puesto, para hablar con él; si ya se estaba señalando, deja de hacerlo. Si la ciudad aún no tiene el puesto, abre su menú. */
	static void guiar(ServerPlayer j, String clave) {
		String quien = Vecinos.quienAtiende(clave);
		if (quien == null) {
			abrir(j, clave);
			return;
		}
		String nombre = Misiones.corto(quien);
		j.sendSystemMessage(
			Seguimiento.puesto(j, quien)
				? Texto.aviso("&fSigue la flecha de la parte superior de la pantalla y habla con &e" + nombre + "&f.")
				: Texto.aviso("&fYa no se muestra el camino hasta &e" + nombre + "&f.")
		);
	}
}
