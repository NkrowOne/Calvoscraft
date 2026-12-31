package gg.calvos.craft.cliente;

import gg.calvos.craft.red.AsedioPayload;
import gg.calvos.craft.red.AsedioPayload.Alarma;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.waypoint.WaypointColor;

/** Las bases propias que están atacando o pirateando: en el minimapa, en su borde si quedan lejos, y en la tarjeta de al lado (TarjetaBase). */
public final class BaseAtacada {
	private static List<Alarma> alarmas = List.of();
	/** Cuándo han llegado: desde ahí se descuenta lo que les queda. */
	private static long llegan;

	private BaseAtacada() {
	}

	static void recibir(AsedioPayload que) {
		alarmas = que.alarmas();
		llegan = Util.getMillis();
	}

	static void vaciar() {
		alarmas = List.of();
		TarjetaBase.vaciar();
	}

	/** La más grave, o null. */
	static Alarma peor() {
		return alarmas.stream().max(Comparator.comparing(Alarma::que)).orElse(null);
	}

	/** Los segundos que le quedan a esa, con su parte. */
	static float quedan(Alarma a) {
		return Math.max(0, a.quedan() / 20F - (Util.getMillis() - llegan) / 1000F);
	}

	/** Aparte, para que sin Xaero no se cargue. */
	public static final class Marcas {
		private static final int A_LA_VISTA = 1000, LATIDO = 500, JUNTO = 24;
		private static List<Alarma> de = List.of();
		private static List<Marca> marcas = List.of();

		private Marcas() {
		}

		/** No están entre los sitios guardados del jugador: solo se dibujan mientras dura el ataque. */
		public static Stream<Waypoint> visibles(boolean enElMundo) {
			Minecraft mc = Minecraft.getInstance();
			if (alarmas.isEmpty() || mc.level == null || mc.level.dimension() != Level.OVERWORLD) {
				return Stream.empty();
			}
			if (de != alarmas) {
				de = alarmas;
				marcas = alarmas.stream().map(Marca::new).toList();
			}
			int color = (Util.getMillis() / LATIDO % 2 == 0 ? WaypointColor.RED : WaypointColor.DARK_RED).ordinal();
			marcas.forEach(w -> w.setColor(color));
			return marcas.stream().filter(w -> !enElMundo || Puntos.lejos(w.getX(), w.getZ()) <= A_LA_VISTA).map(w -> w);
		}

		/** Las que quedarían debajo de la base que se señala. */
		public static boolean tapada(Waypoint w) {
			return !alarmas.isEmpty() && alarmas.stream().anyMatch(a -> Math.hypot(a.sitio().getX() - w.getX(), a.sitio().getZ() - w.getZ()) < JUNTO);
		}

		/** En el minimapa. */
		public static float tamano(Waypoint w) {
			return w instanceof Marca ? 1.25F + .12F * Mth.sin(Util.getMillis() / (float) LATIDO * Mth.PI) : 1;
		}

		private static final class Marca extends Waypoint {
			Marca(Alarma a) {
				super(a.sitio().getX(), a.sitio().getY() + 1, a.sitio().getZ(), a.base(), "!", WaypointColor.RED);
			}

			/** Así Xaero no la esconde por estar lejos. */
			@Override
			public boolean isGlobal() {
				return true;
			}
		}
	}
}
