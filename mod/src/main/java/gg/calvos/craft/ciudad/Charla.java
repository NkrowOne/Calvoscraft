package gg.calvos.craft.ciudad;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Guardado;
import gg.calvos.craft.juego.Misiones;
import gg.calvos.craft.juego.Parcelas;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Elige qué dice cada personaje según el jugador y el momento, sin repetirse, y recuerda por qué capítulo de su historia va cada uno.
 * Las frases están en calvoscraft/vecinos.json y lo recordado, en world/calvoscraft/charlas.json.
 */
public final class Charla {
	/** Minutos entre un capítulo y el siguiente. */
	private static final int ENTRE_CAPITULOS = 8;
	private static final int DUELO = 10 * 60 * 20;
	private static final ZoneId ZONA = ZoneId.of("Europe/Madrid");
	private static final Gson GSON = new Gson();

	/** Un personaje y todo lo que sabe decir. {n} es el nombre del jugador y {racha}, sus días seguidos. */
	static final class Repertorio {
		String id;
		String nombre;
		double alto;
		/** Por dónde pasea; -1 si solo atiende un puesto. */
		int ruta;
		/** La clave de su puesto en ciudad.json, o null si pasea. */
		String puesto;
		/** Si atiende una mesa, sin toldo ni mostrador: su nombre va encima de la cabeza, como el de quien pasea. */
		boolean mesa;
		/** Si tiene mal genio: a quien le pega mucho, le da un empujón. */
		boolean genio;
		int sentido;
		String mano;
		/** Sus gestos ({@link Ademan}): cómo saluda a quien se acerca, los de cuando habla y qué hace si alguien toca música a su lado, «baila» u «oidos». */
		String saluda, musica;
		List<String> habla;
		List<String> ropa;
		String hola;
		List<String> frases, manana, noche, lluvia, finde, parcela, sinparcela, racha, derrota, historia, fin;
		List<String> regalo, celebra, celebraRacha, celebraSemana, celebraMes;
		/** Solo quien tiene puesto: frases cortas para la cabecera de su menú. */
		List<String> tienda;
	}

	/** Lo que un personaje recuerda de un jugador. */
	private static final class Ficha {
		int visitas;
		int capitulo;
		long minuto;
	}

	private static Map<UUID, Map<String, Ficha>> fichas = new HashMap<>();
	private static Path archivo;
	private static boolean porGuardar;
	private static final Map<UUID, Map<String, Set<String>>> DICHAS = new HashMap<>();
	private static final Map<UUID, Integer> CAIDAS = new HashMap<>();

	private Charla() {
	}

	static void registrar() {
		ServerLivingEntityEvents.AFTER_DEATH.register((victima, fuente) -> {
			if (victima instanceof ServerPlayer j && fuente.getEntity() != null && fuente.getEntity() != j) {
				CAIDAS.put(j.getUUID(), CalvosCraft.servidor().getTickCount());
				DICHAS.getOrDefault(j.getUUID(), Map.of()).values().forEach(d -> d.remove("derrota"));
			}
		});
	}

	static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/charlas.json");
		fichas = new HashMap<>();
		porGuardar = false;
		if (!Files.exists(archivo)) {
			return;
		}
		// Son solo recuerdos: si el archivo está mal, se empieza de nuevo.
		try (Reader r = Files.newBufferedReader(archivo)) {
			Map<UUID, Map<String, Ficha>> leidas = GSON.fromJson(r, new TypeToken<Map<UUID, Map<String, Ficha>>>() { }.getType());
			if (leidas != null) {
				fichas = leidas;
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se pueden leer las charlas con los vecinos; se empieza de cero", e);
		}
	}

	static void guardar() {
		if (!porGuardar || archivo == null) {
			return;
		}
		porGuardar = false;
		Guardado.apuntar(archivo, () -> GSON.toJson(fichas));
	}

	static boolean conoce(ServerPlayer j, Repertorio r) {
		return fichas.getOrDefault(j.getUUID(), Map.of()).containsKey(r.id);
	}

	/** Lo que se dice al hacerle clic: se presenta, sigue su historia o comenta lo que toque. La de los vecinos se sigue con sus misiones. */
	static String responder(ServerPlayer j, Repertorio r) {
		Ficha f = fichas.computeIfAbsent(j.getUUID(), k -> new HashMap<>()).computeIfAbsent(r.id, k -> new Ficha());
		porGuardar = true;
		long minuto = System.currentTimeMillis() / 60000;
		if (f.visitas++ == 0) {
			return rellenar(r.hola, j);
		}
		if (caido(j) && dichas(j, r).add("derrota")) {
			return rellenar(una(r.derrota, j.getRandom()), j);
		}
		if (!Misiones.tiene(r.id) && f.capitulo < r.historia.size() && minuto - f.minuto >= ENTRE_CAPITULOS) {
			f.minuto = minuto;
			return rellenar(r.historia.get(f.capitulo++), j);
		}
		return comentar(j, r);
	}

	/** Un comentario suelto, sin repetir hasta haberlo dicho todo. */
	static String comentar(ServerPlayer j, Repertorio r) {
		Set<String> dichas = dichas(j, r);
		RandomSource azar = j.getRandom();
		List<String> ahora = delMomento(j, r);
		ahora.removeIf(dichas::contains);
		// La mitad de las veces, algo que tenga que ver con lo que está pasando.
		List<String> opciones = ahora;
		if (ahora.isEmpty() || azar.nextBoolean()) {
			opciones = new ArrayList<>(r.frases);
			opciones.removeIf(dichas::contains);
			if (opciones.isEmpty()) {
				dichas.clear();
				opciones = r.frases;
			}
		}
		String frase = una(opciones, azar);
		dichas.add(frase);
		return rellenar(frase, j);
	}

	private static List<String> delMomento(ServerPlayer j, Repertorio r) {
		List<String> l = new ArrayList<>();
		if (j.level().isRaining()) {
			l.addAll(r.lluvia);
		}
		long hora = Math.floorMod(j.level().getOverworldClockTime(), 24000L);
		if (hora < 5000 || hora > 23000) {
			l.addAll(r.manana);
		} else if (hora > 13000) {
			l.addAll(r.noche);
		}
		DayOfWeek dia = LocalDate.now(ZONA).getDayOfWeek();
		if (dia == DayOfWeek.SATURDAY || dia == DayOfWeek.SUNDAY) {
			l.addAll(r.finde);
		}
		l.addAll(Parcelas.de(j.getUUID()).isEmpty() ? r.sinparcela : r.parcela);
		if (racha(j) >= 3) {
			l.addAll(r.racha);
		}
		Ficha f = fichas.getOrDefault(j.getUUID(), Map.of()).get(r.id);
		if (Misiones.tiene(r.id) ? Misiones.terminada(j.getUUID(), r.id) : f != null && f.capitulo >= r.historia.size()) {
			l.addAll(r.fin);
		}
		return l;
	}

	private static Set<String> dichas(ServerPlayer j, Repertorio r) {
		return DICHAS.computeIfAbsent(j.getUUID(), k -> new HashMap<>()).computeIfAbsent(r.id, k -> new HashSet<>());
	}

	static boolean caido(ServerPlayer j) {
		Integer t = CAIDAS.get(j.getUUID());
		return t != null && CalvosCraft.servidor().getTickCount() - t < DUELO;
	}

	/** Días seguidos recogiendo el regalo, si la racha sigue en pie. */
	static int racha(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		return c.dia >= LocalDate.now(ZONA).toEpochDay() - 1 ? c.racha : 0;
	}

	static String una(List<String> l, RandomSource azar) {
		return l.get(azar.nextInt(l.size()));
	}

	static String rellenar(String frase, ServerPlayer j) {
		return frase.replace("{n}", j.getGameProfile().name()).replace("{racha}", Integer.toString(racha(j)));
	}

	static void olvidar(UUID id) {
		DICHAS.remove(id);
		CAIDAS.remove(id);
		Bocadillo.olvidar(id);
	}
}
