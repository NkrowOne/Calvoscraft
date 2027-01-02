package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.juego.Proteccion;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Dónde está cada cosa de la ciudad para quien la busca: edificios, fuente, noria, vecinos, Nube, la Luna y la avioneta. */
public final class Lugares {
	/** Lo que puede faltar para darlo por visitado: la acera de delante vale. */
	private static final double ACERA = 4;

	private record Caja(double x0, double z0, double x1, double z1, double y) {
	}

	private static final Map<String, Caja> CAJAS = new HashMap<>();

	static {
		double suelo = Plano.SPAWN.getY();
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("edificios")) {
			JsonObject o = e.getAsJsonObject();
			CAJAS.put(o.get("n").getAsString(), new Caja(o.get("x0").getAsDouble(), o.get("z0").getAsDouble(), o.get("x1").getAsDouble() + 1, o.get("z1").getAsDouble() + 1, suelo));
		}
		JsonObject f = Boceto.DATOS.getAsJsonArray("particulas").get(0).getAsJsonObject();
		alrededor("FUENTE", f.get("x").getAsDouble(), f.get("z").getAsDouble(), 6.5, suelo); // Lo que mide el pilón, para que también valga la acera.
		JsonObject n = Boceto.DATOS.getAsJsonArray("norias").get(0).getAsJsonObject();
		alrededor("NORIA", n.get("x").getAsDouble(), n.get("z").getAsDouble(), 6, suelo);
	}

	private Lugares() {
	}

	private static void alrededor(String nombre, double x, double z, double r, double y) {
		CAJAS.put(nombre, new Caja(x - r, z - r, x + r, z + r, y));
	}

	public static boolean existe(String sitio) {
		return CAJAS.containsKey(sitio);
	}

	/** El punto de ese sitio más cercano al jugador, a la altura de la calle. */
	public static Vec3 cerca(ServerPlayer j, String sitio) {
		Caja c = CAJAS.get(sitio);
		return new Vec3(Mth.clamp(j.getX(), c.x0, c.x1), c.y, Mth.clamp(j.getZ(), c.z0, c.z1));
	}

	public static boolean dentro(ServerPlayer j, String sitio) {
		Vec3 p = cerca(j, sitio);
		return Proteccion.ciudad(j) && Math.hypot(p.x - j.getX(), p.z - j.getZ()) < ACERA;
	}

	/** Dentro de sus paredes, en la planta de la calle. */
	public static boolean enLocal(ServerPlayer j, String sitio) {
		return Proteccion.ciudad(j) && enLocal(j.position(), sitio);
	}

	public static boolean enLocal(Vec3 p, String sitio) {
		Caja c = CAJAS.get(sitio);
		return c != null && p.x >= c.x0 && p.x <= c.x1 && p.z >= c.z0 && p.z <= c.z1 && p.y >= c.y - 1 && p.y <= c.y + 5;
	}

	/** Dónde está ahora alguien de la ciudad: un vecino, Ivy o Nube. */
	public static Vec3 quien(String quien) {
		return quien.equals("ivy") ? Ivy.donde() : quien.equals("nube") ? Nube.donde() : Vecinos.donde(quien);
	}

	public static boolean enNoria(ServerPlayer j) {
		return Noria.montado(j.getUUID());
	}

	public static boolean deNoche(ServerPlayer j) {
		long hora = Math.floorMod(j.level().getOverworldClockTime(), 24000L);
		return hora > 12800 && hora < 23200;
	}

	/** Si la tiene en el centro de la vista y sin nada delante. */
	public static boolean mira(ServerPlayer j, String que) {
		if (j.level().dimension() != Level.OVERWORLD) {
			return false;
		}
		Vec3 ojos = j.getEyePosition(), hacia;
		double abierto;
		if (que.equals("luna")) {
			if (!deNoche(j) || j.level().isRaining()) {
				return false;
			}
			double a = Math.toRadians(j.level().environmentAttributes().getDimensionValue(EnvironmentAttributes.MOON_ANGLE));
			hacia = new Vec3(-Math.sin(a), Math.cos(a), 0);
			abierto = 9;
		} else {
			hacia = Vida.avioneta(j.level().getServer().getTickCount()).subtract(ojos).normalize();
			abierto = 8;
		}
		return j.getLookAngle().dot(hacia) > Math.cos(Math.toRadians(abierto))
			&& j.level().clip(new ClipContext(ojos, ojos.add(hacia.scale(70)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, j)).getType() == HitResult.Type.MISS;
	}
}
