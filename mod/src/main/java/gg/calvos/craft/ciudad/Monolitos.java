package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Texto;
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
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;

/**
 * Los monolitos para ir de un barrio a otro. La escultura es de herramientas/monolito.py; el sitio de cada uno, su corro de losas y los bloques que chocan, de herramientas/ciudad/monolitos.py.
 * El menú es {@link gg.calvos.craft.juego.MenuMonolitos}.
 */
public final class Monolitos {
	private static final String ETIQUETA = "calvoscraft_monolito_";
	/** 8 puntos de la escultura son un bloque. */
	private static final float ESCALA = 2;
	/** A qué altura quedan el centro del cuerpo y el del cristal. */
	private static final double CUERPO = 3, CRISTAL = 3.125;
	private static final float ANCHO = 3.5F, ALTO = 6;
	private static final int FONDO = 0xD0142446;
	private static final Brightness PIEDRA = new Brightness(12, 15), PLENA = new Brightness(15, 15);
	/** Gira ocho veces más deprisa que la avioneta de {@link Vida}: una vuelta en 21 segundos. */
	private static final int DEPRISA = 8;

	/** @param barrio su clave en los dibujos; el de la plaza es «centro» */
	public record Monolito(String id, String nombre, String barrio, double x, double y, double z, double aX, double aZ, float giro) {
		private static Monolito de(JsonObject o) {
			JsonArray a = o.getAsJsonArray("llega");
			return new Monolito(o.get("id").getAsString(), o.get("n").getAsString(), o.get("barrio").getAsString(), o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(),
				a.get(0).getAsDouble(), a.get(1).getAsDouble(), o.get("giro").getAsFloat());
		}
	}

	public static final List<Monolito> TODOS = Boceto.DATOS.getAsJsonArray("monolitos").asList().stream().map(JsonElement::getAsJsonObject).map(Monolito::de).toList();
	private static final List<Vida.Pieza> CRISTALES = new ArrayList<>();

	private Monolitos() {
	}

	/** El que se ha tocado, o null. */
	public static Monolito de(Entity e) {
		return TODOS.stream().filter(m -> e.entityTags().contains(ETIQUETA + m.id)).findFirst().orElse(null);
	}

	/** El que tiene ese bloque, o null: desde un poco más lejos se tocan ellos y no la zona. */
	public static Monolito en(BlockPos p) {
		return TODOS.stream().filter(m -> Math.abs(p.getX() + 0.5 - m.x) < 2 && Math.abs(p.getZ() + 0.5 - m.z) < 2 && p.getY() >= m.y && p.getY() < m.y + ALTO).findFirst().orElse(null);
	}

	private static int fase(int ciclo) {
		return ciclo * 3 * DEPRISA % 256;
	}

	private static float rumbo(int t) {
		return fase(t / Vida.CICLO + 1) * 360 / 256F;
	}

	static void preparar(ServerLevel nivel) {
		CRISTALES.clear();
		for (Monolito m : TODOS) {
			String cristal = "monolito/" + m.barrio;
			// Vuelto hacia el camino, por donde se ve el cristal entre las dos hojas.
			Vida.poner(m.x, m.y + CUERPO, m.z, () -> {
				Adorno.Figura f = figura(nivel, "monolito/cuerpo", PIEDRA);
				f.setYRot(m.giro);
				return f;
			});
			CRISTALES.add(Vida.poner(m.x, m.y + CRISTAL, m.z, () -> {
				Adorno.Figura f = figura(nivel, cristal, PLENA);
				f.setPosRotInterpolationDuration(Noria.TRAMO);
				f.setYRot(rumbo(nivel.getServer().getTickCount()));
				return f;
			}));
			Vida.poner(m.x, m.y + CUERPO, m.z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("monolito/cuerpo")).con("giro", m.giro));
			// En Bedrock gira solo: ver obras() en herramientas/generar_bedrock.py.
			Vida.poner(m.x, m.y + CRISTAL, m.z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(cristal)));
			Vida.poner(m.x, m.y, m.z, () -> new Adorno.Zona(nivel, ANCHO, ALTO, ETIQUETA + m.id, j -> true));
			Vida.poner(m.x, m.y + ALTO + 0.35, m.z, () -> {
				Adorno.Letrero l = new Adorno.Letrero(nivel, Texto.de(" &f&lViaja por la ciudad "), 1000, FONDO, j -> true);
				l.setTransformation(new Transformation(null, null, new Vector3f(1.1F), null));
				l.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
				l.setViewRange(0.3F);
				return l;
			});
		}
	}

	private static Adorno.Figura figura(ServerLevel nivel, String modelo, Brightness luz) {
		Adorno.Figura f = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
		f.setTransformation(Adorno.forma(0, 0, 0, null, ESCALA));
		f.setBrightnessOverride(luz);
		f.setViewRange(2);
		return f;
	}

	/** Cada ciclo de {@link Vida}. */
	static void girar(int t) {
		for (Vida.Pieza p : CRISTALES) {
			if (p.viva()) {
				p.entidad.setYRot(rumbo(t));
				p.entidad.needsSync = true;
			}
		}
	}

	/** Lo lleva delante de ese monolito, de espaldas a él. */
	public static void llevar(ServerPlayer j, Monolito a) {
		brillo(j);
		j.teleportTo(j.level().getServer().overworld(), a.aX, a.y, a.aZ, Set.of(), a.giro, 0, true);
		brillo(j);
	}

	private static void brillo(ServerPlayer j) {
		j.level().sendParticles(ParticleTypes.END_ROD, j.getX(), j.getY() + 1, j.getZ(), 24, 0.35, 0.7, 0.35, 0.06);
		j.level().playSound(null, j.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1);
	}
}
