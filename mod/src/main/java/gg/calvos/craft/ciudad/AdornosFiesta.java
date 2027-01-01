package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Fiestas;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que una fiesta pone en la plaza mientras dura: lo que cuelga, el confeti y lo que hay que recoger en su historia (ver {@link Fiestas}).
 * No toca ningún bloque: son figuras que no se guardan con el mundo. Cada jugador recibe solo las suyas, según vea los gráficos del servidor, no los vea o juegue en Bedrock.
 * Los modelos los dibuja herramientas/generar_carnaval.py.
 */
public final class AdornosFiesta {
	private static final Brightness TARDE = new Brightness(12, 15), PLENA = new Brightness(15, 15);
	/** El confeti: cada cuántos segundos, a cuántos bloques del centro de la plaza y desde qué altura. */
	private static final int CADA = 9, CADA_GRANDE = 4;
	private static final double ANCHO = 13, ALTO = 82, CENTRO_Z = 11;
	private static final List<Vida.Pieza> PIEZAS = new ArrayList<>(), HARINA = new ArrayList<>();
	private static int[] colores = {0xFFFFFF};
	private static int segundos;

	private AdornosFiesta() {
	}

	public static void poner(ServerLevel nivel, List<Fiestas.Colgante> adornos, List<String> tonos, List<Fiestas.Trozo> trozos) {
		quitar();
		colores = tonos.stream().mapToInt(Adorno::color).toArray();
		for (Fiestas.Colgante c : adornos) {
			colgar(nivel, c);
		}
		for (Fiestas.Trozo t : trozos) {
			trozo(nivel, t);
		}
	}

	public static void quitar() {
		PIEZAS.forEach(Vida::quitar);
		PIEZAS.clear();
		rastro(null, List.of());
	}

	/** La harina en el suelo. Solo existe mientras alguien la sigue, y cada uno ve la suya. */
	public static void rastro(ServerLevel nivel, List<Fiestas.Huella> huellas) {
		if (huellas.isEmpty() == HARINA.isEmpty()) {
			return;
		}
		HARINA.forEach(Vida::quitar);
		HARINA.clear();
		for (Fiestas.Huella h : huellas) {
			// Cada una un pelo más alta que la anterior: donde se cruzan, no parpadean.
			double y = h.sitio().y + 0.012 + 0.006 * (HARINA.size() % 3);
			HARINA.add(Vida.poner(h.sitio().x, y, h.sitio().z, () -> {
				Adorno.Figura f = new Adorno.Figura(nivel, "carnaval/harina", j -> Adorno.conGraficos(j) && h.ve(j));
				f.setTransformation(Adorno.forma(0, 0, 0, frente(h.giro()), 1));
				f.setBrightnessOverride(null);
				f.setViewRange(0.6F);
				return f;
			}));
		}
	}

	/** Estos modelos tienen la cara al norte y el juego pone las piezas de espaldas: sin girarlos miran al sur. */
	static Quaternionf frente(float giro) {
		return new Quaternionf().rotateY((float) Math.toRadians(-giro));
	}

	private static void colgar(ServerLevel nivel, Fiestas.Colgante c) {
		// El sitio va abajo y el dibujo se sube: el cliente mide desde los pies lo que ocupa.
		float medio = 0.75F * c.escala();
		PIEZAS.add(Vida.poner(c.x(), c.y() - medio, c.z(), () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, c.modelo(), Adorno::conGraficos);
			f.setTransformation(Adorno.forma(0, medio, 0, frente(c.giro()), c.escala()));
			f.setBrightnessOverride(TARDE);
			f.setViewRange(1.5F);
			f.setWidth(3.2F * c.escala());
			f.setHeight(2 * medio);
			return f;
		}));
		PIEZAS.add(Vida.poner(c.x(), c.y(), c.z(), () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(c.modelo())).con("giro", c.giro())));
		if (c.liso() != null) {
			// Se lee por los dos lados: un texto solo tiene una cara.
			for (int lado = 0; lado < 2; lado++) {
				float giro = c.giro() + 180 * lado;
				PIEZAS.add(Vida.poner(c.x(), c.y(), c.z(), () -> {
					Adorno.Letrero t = new Adorno.Letrero(nivel, tira(c.liso()), 2000, 0, Adorno::sencillo);
					t.setBillboardConstraints(Display.BillboardConstraints.FIXED);
					t.setTransformation(new Transformation(null, null, new Vector3f(c.escala() * 0.62F), null));
					t.setViewRange(1);
					t.setYRot(Mth.wrapDegrees(giro));
					return t;
				}));
			}
		}
	}

	/** Banderines o farolillos hechos con letras, uno de cada color. */
	private static net.minecraft.network.chat.MutableComponent tira(String letra) {
		var t = net.minecraft.network.chat.Component.empty();
		for (int i = 0; i < 17; i++) {
			int color = colores[i % colores.length];
			t.append(net.minecraft.network.chat.Component.literal((i == 0 ? "" : " ") + letra).withColor(color));
		}
		return t;
	}

	/** Flota y da vueltas para quien lo busca. */
	private static void trozo(ServerLevel nivel, Fiestas.Trozo t) {
		PIEZAS.add(Vida.poner(t.x(), t.y(), t.z(), () -> {
			Girando f = new Girando(nivel, t.modelo(), j -> Adorno.conGraficos(j) && Fiestas.busca(j, t));
			f.setTransformation(Adorno.forma(0, 0, 0, new Quaternionf(), 1.15F));
			return f;
		}));
		PIEZAS.add(Vida.poner(t.x(), t.y(), t.z(), () -> {
			Girando f = new Girando(nivel, t.modelo(), j -> Adorno.sencillo(j) && Fiestas.busca(j, t));
			f.setItemStack(new ItemStack(Items.COD));
			f.setTransformation(Adorno.forma(0, 0, 0, new Quaternionf(), 1.8F));
			return f;
		}));
		PIEZAS.add(Vida.poner(t.x(), t.y(), t.z(), () -> new FigurasBedrock.Ancla(nivel, "obra", j -> Fiestas.busca(j, t)).con("cual", FigurasBedrock.obra(t.modelo())).con("giro", 35)));
	}

	/** Una figura con brillo, para verla de lejos, que da una vuelta cada ocho segundos. */
	private static final class Girando extends Adorno.Figura {
		private static final int PASO = 20;

		Girando(ServerLevel nivel, String modelo, java.util.function.Predicate<ServerPlayer> ve) {
			super(nivel, modelo, ve);
			this.setBrightnessOverride(PLENA);
			this.setPosRotInterpolationDuration(PASO);
			this.setGlowingTag(true);
			this.setViewRange(2);
		}

		@Override
		public void tick() {
			super.tick();
			if (this.tickCount % PASO == 0) {
				this.setYRot(this.tickCount / PASO * 45F % 360);
			}
		}
	}

	/** Una vez por segundo. @param grande si hoy es el día grande */
	public static void tick(ServerLevel nivel, boolean grande) {
		if (++segundos % (grande ? CADA_GRANDE : CADA) != 0) {
			return;
		}
		List<ServerPlayer> cerca = nivel.getPlayers(j -> Math.abs(j.getX() - 0.5) < 40 && Math.abs(j.getZ() - CENTRO_Z) < 40);
		if (!cerca.isEmpty()) {
			RandomSource azar = nivel.getRandom();
			confeti(nivel, new Vec3(0.5 + (azar.nextDouble() * 2 - 1) * ANCHO, ALTO, CENTRO_Z + (azar.nextDouble() * 2 - 1) * 9), grande ? 9 : 6, 2.2);
		}
	}

	/** Papelitos de colores. Son motas teñidas: en Bedrock solo llega el color de estas. @param cuantos de cada color */
	static void confeti(ServerLevel nivel, Vec3 p, int cuantos, double ancho) {
		for (int c : colores) {
			nivel.sendParticles(new DustParticleOptions(c, 1.3F), p.x, p.y, p.z, cuantos, ancho, ancho * 0.45, ancho, 0);
		}
	}
}
