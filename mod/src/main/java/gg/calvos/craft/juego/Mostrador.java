package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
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
		PUESTOS.put(Sastreria.CLAVE, Sastreria::abrir);
		PUESTOS.put(Bazar.CLAVE, Bazar::abrir);
		PUESTOS.put(Arsenal.CLAVE, Arsenal::abrir);
		PUESTOS.put(Instrumentos.CLAVE, Instrumentos::abrir);
		PUESTOS.put(Comida.CLAVE, Comida::abrir);
		PUESTOS.put(Barra.CLAVE, Barra::abrir);
		PUESTOS.put(Paqueteria.CLAVE, Paqueteria::abrir);
		PUESTOS.put(MenuTaller.CLAVE, MenuTaller::abrir);
		// Uno por mesa del Casino. Los que no estén en la ciudad no salen.
		for (int i = 0; i < 8; i++) {
			int mesa = i;
			PUESTOS.put(MesasCasino.VEINTIUNA_DE + i, j -> Veintiuna.abrir(j, mesa));
			PUESTOS.put(MesasCasino.RULETA_DE + i, j -> MesaRuleta.abrir(j, mesa));
		}
	}

	/** A menos de estos bloques del puesto, su orden abre el menú en vez de señalar el camino. */
	private static final int CERCA = 6;
	/** Quien acaba de tener abierto el menú de un puesto lo vuelve a abrir con su orden si no se ha movido de ahí: sale de él con «Volver» y quiere regresar. */
	private static final int SIN_MOVERSE = 3;
	private static final long RECIENTE = 5 * 60_000L;
	private static final Map<UUID, Visto> VISTOS = new HashMap<>();

	private record Visto(String clave, BlockPos donde, long cuando) {
	}

	private Mostrador() {
	}

	/** El jugador tiene delante el menú de ese puesto. */
	static void visto(ServerPlayer j, String clave) {
		// Quien lo reabre sin estar junto al puesto sigue donde lo abrió: si contara desde aquí, andando poco a poco se lo llevaría puesto.
		boolean sigue = !junto(j, clave) && reciente(j, clave);
		VISTOS.put(j.getUUID(), new Visto(clave, sigue ? VISTOS.get(j.getUUID()).donde : j.blockPosition(), System.currentTimeMillis()));
	}

	public static void salir(UUID id) {
		VISTOS.remove(id);
	}

	/** Si su orden abre el menú sin más: está junto al puesto o acaba de salir de su menú. */
	static boolean aMano(ServerPlayer j, String clave) {
		return junto(j, clave) || reciente(j, clave);
	}

	/**
	 * Ninguna tienda se abre de lejos: la orden, el botón del chat o el de una ventana que enseñe o venda algo de un puesto pregunta antes aquí.
	 * @return si puede seguir; si no, se le ha señalado el camino
	 */
	static boolean atiende(ServerPlayer j, String clave) {
		if (aMano(j, clave) || Vecinos.quienAtiende(clave) == null) {
			visto(j, clave);
			return true;
		}
		Seguimiento.encontrado(j, Vecinos.quienAtiende(clave)); // Si ya se lo señalaba, que no deje de hacerlo.
		guiar(j, clave);
		return false;
	}

	private static boolean junto(ServerPlayer j, String clave) {
		if (clave.equals(Instrumentos.CLAVE) && Prueba.dentro(j)) {
			return true;
		}
		JsonObject m = Boceto.DATOS.getAsJsonObject(clave);
		return m != null && Proteccion.ciudad(j) && Math.abs(j.getX() - m.get("x").getAsDouble()) <= CERCA && Math.abs(j.getZ() - m.get("z").getAsDouble()) <= CERCA && Math.abs(j.getY() - m.get("y").getAsDouble()) <= CERCA;
	}

	private static boolean reciente(ServerPlayer j, String clave) {
		Visto v = VISTOS.get(j.getUUID());
		return v != null && v.clave.equals(clave) && System.currentTimeMillis() - v.cuando < RECIENTE && v.donde.closerThan(j.blockPosition(), SIN_MOVERSE);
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

	/** Señala el camino hasta quien atiende el puesto, para hablar con él; si ya se estaba señalando, deja de hacerlo. Si la ciudad aún no tiene el puesto o el jugador lo tiene a mano, abre su menú. */
	static void guiar(ServerPlayer j, String clave) {
		String quien = Vecinos.quienAtiende(clave);
		if (quien == null || aMano(j, clave)) {
			abrir(j, clave);
			return;
		}
		j.sendSystemMessage(Descubre.camino(clave, Seguimiento.puesto(j, quien, Descubre.acude(Descubre.nombre(clave)))));
	}
}
