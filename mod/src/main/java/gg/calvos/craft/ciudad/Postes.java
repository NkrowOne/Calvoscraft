package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Los postes para ir de un barrio a otro. Los dibuja herramientas/generar_postes.py; el sitio de cada uno, sus losas y los bloques que chocan son de herramientas/ciudad/postes.py.
 * El menú es {@link gg.calvos.craft.juego.MenuPostes}.
 */
public final class Postes {
	private static final String ETIQUETA = "calvoscraft_poste_";
	/** A qué altura quedan el centro del poste y el del bloque de cielo, que se apoya en una esquina. */
	private static final double CUERPO = 0.75, CIELO = 2.07;
	private static final Quaternionf ESQUINA = new Quaternionf().rotationTo(new Vector3f(-1, -1, -1).normalize(), new Vector3f(0, -1, 0));
	private static final float ANCHO = 1.4F, ALTO = 2.6F;
	private static final Brightness LUZ = new Brightness(11, 15), PLENA = new Brightness(15, 15);
	/** Gira ocho veces más deprisa que la avioneta de {@link Vida}: una vuelta en 21 segundos. */
	private static final int DEPRISA = 8;

	/** @param barrio su clave en los dibujos; el de la plaza es «centro» */
	public record Poste(String id, String nombre, String barrio, double x, double y, double z, double aX, double aZ, float giro) {
		private static Poste de(JsonObject o) {
			JsonArray a = o.getAsJsonArray("llega");
			return new Poste(o.get("id").getAsString(), o.get("n").getAsString(), o.get("barrio").getAsString(), o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(),
				a.get(0).getAsDouble(), a.get(1).getAsDouble(), o.get("giro").getAsFloat());
		}
	}

	public static final List<Poste> TODOS = Boceto.DATOS.getAsJsonArray("postes").asList().stream().map(JsonElement::getAsJsonObject).map(Poste::de).toList();
	private static final List<Vida.Pieza> CIELOS = new ArrayList<>();

	private Postes() {
	}

	/** El que tiene esa clave, o null. */
	public static Poste de(String id) {
		return TODOS.stream().filter(m -> m.id.equals(id)).findFirst().orElse(null);
	}

	/** El que se ha tocado, o null. */
	public static Poste de(Entity e) {
		return TODOS.stream().filter(m -> e.entityTags().contains(ETIQUETA + m.id)).findFirst().orElse(null);
	}

	/** El que tiene ese bloque, o null: desde un poco más lejos se tocan ellos y no la zona. */
	public static Poste en(BlockPos p) {
		return TODOS.stream().filter(m -> p.getX() == Mth.floor(m.x) && p.getZ() == Mth.floor(m.z) && p.getY() >= m.y && p.getY() < m.y + ALTO).findFirst().orElse(null);
	}

	private static int fase(int ciclo) {
		return ciclo * 3 * DEPRISA % 256;
	}

	private static float rumbo(int t) {
		return fase(t / Vida.CICLO + 1) * 360 / 256F;
	}

	static void preparar(ServerLevel nivel) {
		CIELOS.clear();
		for (Poste m : TODOS) {
			Vida.poner(m.x, m.y + CUERPO, m.z, () -> {
				Adorno.Figura f = figura(nivel, "poste/" + m.id, LUZ, null);
				f.setYRot(m.giro);
				return f;
			});
			for (String pieza : List.of("poste/cielo_" + m.barrio, "poste/marco")) {
				CIELOS.add(Vida.poner(m.x, m.y + CIELO, m.z, () -> {
					Adorno.Figura f = figura(nivel, pieza, PLENA, ESQUINA);
					f.setPosRotInterpolationDuration(Noria.TRAMO);
					f.setYRot(rumbo(nivel.getServer().getTickCount()));
					return f;
				}));
			}
			Vida.poner(m.x, m.y + CUERPO, m.z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("poste/" + m.id)).con("giro", m.giro));
			// En Bedrock el cielo gira solo: ver postes() en herramientas/generar_bedrock.py.
			Vida.poner(m.x, m.y + CIELO, m.z, () -> new FigurasBedrock.Ancla(nivel, "cielo").con("cual", FigurasBedrock.cielo(m.barrio)));
			Vida.poner(m.x, m.y, m.z, () -> new Adorno.Zona(nivel, ANCHO, ALTO, ETIQUETA + m.id, j -> true));
		}
	}

	private static Adorno.Figura figura(ServerLevel nivel, String modelo, Brightness luz, Quaternionf giro) {
		Adorno.Figura f = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
		f.setTransformation(Adorno.forma(0, 0, 0, giro, 1));
		f.setBrightnessOverride(luz);
		f.setViewRange(2);
		return f;
	}

	/** Cada ciclo de {@link Vida}. */
	static void girar(int t) {
		for (Vida.Pieza p : CIELOS) {
			if (p.viva()) {
				p.entidad.setYRot(rumbo(t));
				p.entidad.needsSync = true;
			}
		}
	}

	/** Lo lleva delante de ese poste, de espaldas a él. */
	public static void llevar(ServerPlayer j, Poste a) {
		brillo(j);
		j.teleportTo(j.level().getServer().overworld(), a.aX, a.y, a.aZ, Set.of(), a.giro, 0, true);
		brillo(j);
	}

	private static void brillo(ServerPlayer j) {
		j.level().sendParticles(ParticleTypes.END_ROD, j.getX(), j.getY() + 1, j.getZ(), 24, 0.35, 0.7, 0.35, 0.06);
		j.level().playSound(null, j.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1);
	}
}
