package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Los puestos de la ciudad con alguien que atiende. Cada uno tiene su sitio en ciudad.json, con esta misma clave, y su vecino lo nombra en vecinos.json («puesto»).
 * Un clic en el vecino o en cualquier bloque del puesto abre su menú.
 */
public final class Mostrador {
	private static final Map<String, Consumer<ServerPlayer>> PUESTOS = new LinkedHashMap<>();
	private static final double[] HUECOS = {0, 1, -1};
	private static final double CERCA = 8;

	static {
		PUESTOS.put("mercado", Mercado::abrir);
		PUESTOS.put(Armeria.CLAVE, Armeria::abrir);
		PUESTOS.put("inmobiliaria", MenuInmobiliaria::abrir);
	}

	private Mostrador() {
	}

	/** Lo que pasa al hacer clic en quien lo atiende. */
	public static void abrir(ServerPlayer j, String clave) {
		PUESTOS.get(clave).accept(j);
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

	/** Lleva hasta el puesto; si ya se está delante, o la ciudad aún no lo tiene, abre su menú. */
	static void ir(ServerPlayer j, String clave) {
		if (Combate.enCombate(j)) {
			return;
		}
		JsonObject m = Boceto.DATOS.getAsJsonObject(clave);
		if (m == null) {
			abrir(j, clave);
			return;
		}
		JsonObject l = m.getAsJsonObject("llegada");
		double x = l.get("x").getAsDouble(), y = l.get("y").getAsDouble(), z = l.get("z").getAsDouble();
		if (j.level().dimension() == Level.OVERWORLD && j.distanceToSqr(x, y, z) < CERCA * CERCA) {
			abrir(j, clave);
			return;
		}
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		// Cada uno a un hueco libre del mostrador: dos en el mismo punto se ven por dentro.
		double giro = Math.toRadians(l.get("giro").getAsDouble()), lx = Math.cos(giro), lz = Math.sin(giro), lado = 0;
		for (double d : HUECOS) {
			double ox = x + d * lx, oz = z + d * lz;
			lado = d;
			if (nivel.players().stream().noneMatch(o -> o != j && o.distanceToSqr(ox, y, oz) < 0.7)) {
				break;
			}
		}
		double sx = x + lado * lx, sz = z + lado * lz;
		double tx = m.get("x").getAsDouble() - sx, tz = m.get("z").getAsDouble() - sz;
		j.teleportTo(nivel, sx, y, sz, Set.of(), (float) Math.toDegrees(Math.atan2(-tx, tz)), 0, true);
	}
}
