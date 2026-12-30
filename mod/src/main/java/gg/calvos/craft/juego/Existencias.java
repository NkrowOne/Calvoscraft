package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Cuánto hay de cada cosa en la armería y a qué precio, según lo que se compra y lo que llega. Vive en world/calvoscraft/armeria.json, con los precios del mercado.
 * Lo básico no se agota y su precio se mueve en un margen de 4 monedas. Lo demás baja si nadie lo compra y sube cuando escasea.
 * Lo que vende el mercado tampoco se agota: su precio se mueve en {@link #VAIVEN}, según el día y las compras.
 */
public final class Existencias {
	/** Lo básico: 2 monedas por debajo o por encima de su precio normal, 4 en total. */
	static final int MARGEN = 2;
	static final double BARATO = 0.75, CARO = 1.8;
	/** Lo que vende el mercado: hasta un 15 % por debajo o por encima de su precio normal. */
	static final double VAIVEN = 0.15;
	/** Lo que sube el precio con la estantería vacía. */
	private static final double ESCASEZ = 0.35;
	/** Hasta dónde llega lo que se recuerda de las compras: por debajo, nadie lo quiere; por encima, todos. */
	private static final double DESINTERES = -0.2, FIEBRE = 0.6;
	/** Cuánto sube cada compra, si con ella se vaciara la estantería. */
	private static final double TIRON = 0.45;
	private static final double HORA = 3_600_000;
	/** Horas en las que se olvidan dos tercios de las compras. */
	private static final double MEMORIA = 36;
	/** Uno de cada diez días, algo no llega. */
	private static final double FALTA = 0.1;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Algo que se vende. @param tope cuántas caben en la estantería, que se llena en un día; 0 si es básico y nunca falta */
	record Ficha(String id, int precio, int tope, String material) {
		boolean basica() {
			return this.tope == 0;
		}

		/** Lo que puede llevarse cada jugador en un día. */
		int alDia() {
			return Math.max(1, Mth.ceil(this.tope / 3.0));
		}
	}

	private static final class Estado {
		double quedan;
		double interes;
		long visto;
	}

	private static final class Datos {
		Map<String, Estado> cosas = new TreeMap<>();
		/** Lo que se ha llevado hoy cada jugador. */
		long dia;
		Map<UUID, Map<String, Integer>> hoy = new HashMap<>();
	}

	private static Datos datos = new Datos();
	private static Path archivo;

	private Existencias() {
	}

	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/armeria.json");
		datos = new Datos();
		if (!Files.exists(archivo)) {
			return;
		}
		// Son solo precios: si el archivo está mal, se empieza con la estantería llena.
		try (Reader r = Files.newBufferedReader(archivo)) {
			Datos leidos = GSON.fromJson(r, Datos.class);
			if (leidos != null) {
				datos = leidos;
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se pueden leer los precios de la armería; se empieza de cero", e);
		}
	}

	private static void guardar() {
		try {
			Archivos.escribir(archivo, GSON.toJson(datos));
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se han podido guardar los precios de la armería", e);
		}
	}

	/** Cómo está ahora: desde la última vez ha llegado género y se han olvidado compras. */
	private static Estado estado(Ficha f) {
		long ahora = System.currentTimeMillis();
		Estado e = datos.cosas.computeIfAbsent(f.id, k -> {
			Estado n = new Estado();
			n.quedan = f.tope;
			n.visto = ahora;
			return n;
		});
		double horas = Math.max(0, ahora - e.visto) / HORA;
		e.visto = ahora;
		e.quedan = Math.min(f.tope, e.quedan + f.tope * horas / 24);
		e.interes = DESINTERES + (e.interes - DESINTERES) * Math.exp(-horas / MEMORIA);
		return e;
	}

	private static Random azar(Ficha f, long dia) {
		return new Random((f.id + dia).hashCode() * 31L + dia);
	}

	/** Si hoy no le ha llegado. */
	static boolean falta(Ficha f) {
		return !f.basica() && azar(f, Economia.hoy()).nextDouble() < FALTA;
	}

	static int quedan(Ficha f) {
		return falta(f) ? 0 : (int) (estado(f).quedan + 1e-6);
	}

	/** Horas hasta que llegue la siguiente. */
	static int espera(Ficha f) {
		if (falta(f)) {
			return 24 - java.time.LocalTime.now(java.time.ZoneId.of("Europe/Madrid")).getHour();
		}
		double resto = 1 - estado(f).quedan;
		return Math.max(1, Mth.ceil(resto * 24 / f.tope - 1e-6));
	}

	static int precio(Ficha f) {
		Estado e = estado(f);
		double hoy = azar(f, Economia.hoy() + 7919).nextDouble() * 2 - 1;
		return f.basica() ? basico(f.precio, e.interes, hoy) : precio(f.precio, e.interes, e.quedan / f.tope, hoy);
	}

	/** @param hoy lo que se mueve porque sí, de −1 a 1 */
	static int basico(int normal, double interes, double hoy) {
		return Math.max(1, normal + (int) Mth.clamp(Math.round(hoy + (interes - DESINTERES) * 4), -MARGEN, MARGEN));
	}

	static int precio(int normal, double interes, double lleno, double hoy) {
		double p = normal * Mth.clamp(1 + interes + ESCASEZ * (1 - lleno) + 0.06 * hoy, BARATO, CARO);
		return redondo(p);
	}

	/** Redondo a partir de 100: 1.945 se lee mejor que 1.947. */
	private static int redondo(double p) {
		return (int) (p < 100 ? Math.round(p) : Math.round(p / 5) * 5);
	}

	/** El precio de hoy de algo del mercado. */
	static int mercado(Ficha f) {
		double hoy = azar(f, Economia.hoy() + 7919).nextDouble() * 2 - 1;
		return mercado(f.precio, estado(f).interes, hoy);
	}

	static int mercado(int normal, double interes, double hoy) {
		return redondo(normal * Mth.clamp(0.96 + 0.11 * hoy + 0.3 * (interes - DESINTERES), 1 - VAIVEN, 1 + VAIVEN));
	}

	private static Map<String, Integer> suyo(UUID id) {
		if (datos.dia != Economia.hoy()) {
			datos.dia = Economia.hoy();
			datos.hoy.clear();
		}
		return datos.hoy.computeIfAbsent(id, k -> new TreeMap<>());
	}

	/** Cuántas puede llevarse aún hoy. */
	static int leQuedan(UUID id, Ficha f) {
		return f.basica() ? Integer.MAX_VALUE : f.alDia() - suyo(id).getOrDefault(f.id, 0);
	}

	static void vendido(UUID id, Ficha f) {
		Estado e = estado(f);
		e.interes = Math.min(FIEBRE, e.interes + (f.basica() ? 0.05 : TIRON / f.tope));
		if (!f.basica()) {
			e.quedan = Math.max(0, e.quedan - 1);
			suyo(id).merge(f.id, 1, Integer::sum);
		}
		guardar();
	}

	/** Lo que los jugadores venden a Candela llega aquí: repone lo que más falta hace de ese material, y lo abarata un poco. */
	static void llega(List<Ficha> todas, String material, double cuanto) {
		Ficha menos = null;
		for (Ficha f : todas) {
			if (material.equals(f.material) && estado(f).quedan <= f.tope - cuanto && (menos == null || estado(f).quedan / f.tope < estado(menos).quedan / menos.tope)) {
				menos = f;
			}
		}
		if (menos == null) {
			return;
		}
		Estado e = estado(menos);
		e.quedan += cuanto;
		e.interes = Math.max(DESINTERES, e.interes - TIRON / 2 * cuanto / menos.tope);
		guardar();
	}
}
