package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** Quién tiene qué: parcelas, monedas y cosméticos. Vive en world/calvoscraft/datos.json, junto al mundo, para que entren en la misma copia. */
public final class Parcelas {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static final class Titulo {
		public UUID dueno;
		public Set<UUID> amigos = new HashSet<>();
	}

	/** Lo que cada jugador lleva ganado. Se cambia con {@link #cambiar}, que lo guarda. */
	public static final class Cuenta {
		public int monedas;
		/** Tiradas gratis de la Calvomática. */
		public int fichas;
		/** Último día en que se recogió el regalo, y cuántos seguidos van. */
		public long dia;
		public int racha;
		public int mejorRacha;
		/** Tiradas desde el último premio dorado. */
		public int sinOro;
		public Set<String> auras = new TreeSet<>();
		public String aura;
	}

	private static final class Datos {
		Map<Integer, Titulo> parcelas = new TreeMap<>();
		Map<UUID, String> nombres = new HashMap<>();
		Map<UUID, Integer> calvas = new HashMap<>();
		Set<UUID> kits = new HashSet<>();
		Map<UUID, Cuenta> cuentas = new HashMap<>();
		/** Qué dibujo de la azotea de espera está puesto en el mundo. */
		String espera;
	}

	private static Datos datos = new Datos();
	private static Path archivo;

	private Parcelas() {
	}

	public static void cargar(MinecraftServer servidor) {
		archivo = servidor.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/datos.json");
		datos = new Datos();
		if (!Files.exists(archivo)) {
			return;
		}
		// Si el archivo está dañado, arrancar en blanco regalaría las parcelas de todos: mejor no arrancar.
		try (Reader r = Files.newBufferedReader(archivo)) {
			Datos leidos = GSON.fromJson(r, Datos.class);
			if (leidos == null) {
				throw new IOException("archivo vacío");
			}
			datos = leidos;
		} catch (IOException | RuntimeException e) {
			throw new IllegalStateException("No se puede leer " + archivo + "; restaura una copia antes de arrancar", e);
		}
	}

	private static void guardar() {
		try {
			Files.createDirectories(archivo.getParent());
			Path nuevo = archivo.resolveSibling("datos.json.nuevo");
			Files.writeString(nuevo, GSON.toJson(datos));
			Files.move(nuevo, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			CalvosCraft.LOG.error("No se han podido guardar las parcelas", e);
			throw new UncheckedIOException(e);
		}
	}

	public static Titulo titulo(int id) {
		return datos.parcelas.get(id);
	}

	/** Las parcelas de un jugador, de la más pequeña a la más grande. */
	public static List<Plano.Parcela> de(UUID jugador) {
		return datos.parcelas.entrySet().stream()
			.filter(e -> e.getValue().dueno.equals(jugador)).map(e -> Plano.PARCELAS.get(e.getKey() - 1)).sorted(Comparator.comparing(Plano.Parcela::tamano)).toList();
	}

	/** El tamaño que le toca conseguir ahora, o null si ya las tiene todas. */
	public static Plano.Tamano siguiente(UUID jugador) {
		List<Plano.Tamano> tiene = de(jugador).stream().map(Plano.Parcela::tamano).toList();
		return Arrays.stream(Plano.Tamano.values()).filter(t -> !tiene.contains(t)).findFirst().orElse(null);
	}

	public static boolean libre(Plano.Parcela p) {
		return !datos.parcelas.containsKey(p.id()) && !Vaciado.enMarcha(p);
	}

	public static Plano.Parcela primeraLibre(Plano.Tamano t) {
		return Plano.PARCELAS.stream().filter(p -> p.tamano() == t && libre(p)).findFirst().orElse(null);
	}

	public static long libres(Plano.Tamano t) {
		return Plano.PARCELAS.stream().filter(p -> p.tamano() == t && libre(p)).count();
	}

	public static void asignar(Plano.Parcela p, UUID dueno) {
		Titulo t = new Titulo();
		t.dueno = dueno;
		de(dueno).forEach(otra -> t.amigos.addAll(titulo(otra.id()).amigos));
		datos.parcelas.put(p.id(), t);
		guardar();
	}

	public static void liberar(Plano.Parcela p) {
		datos.parcelas.remove(p.id());
		guardar();
	}

	/** Un amigo lo es en todas las parcelas del dueño. */
	public static void ponerAmigo(UUID dueno, UUID amigo) {
		de(dueno).forEach(p -> titulo(p.id()).amigos.add(amigo));
		guardar();
	}

	public static boolean quitarAmigo(UUID dueno, UUID amigo) {
		boolean estaba = false;
		for (Plano.Parcela p : de(dueno)) {
			estaba |= titulo(p.id()).amigos.remove(amigo);
		}
		guardar();
		return estaba;
	}

	public static boolean puede(int id, UUID jugador) {
		Titulo t = datos.parcelas.get(id);
		return t != null && (t.dueno.equals(jugador) || t.amigos.contains(jugador));
	}

	public static void recordar(UUID id, String nombre) {
		if (!nombre.equals(datos.nombres.put(id, nombre))) {
			guardar();
		}
	}

	public static String nombre(UUID id) {
		return datos.nombres.getOrDefault(id, "desconocido");
	}

	/** Los de Bedrock llevan un punto delante, así que vale con o sin él. */
	public static UUID buscar(String nombre) {
		UUID id = exacto(nombre);
		return id != null ? id : exacto("." + nombre);
	}

	private static UUID exacto(String nombre) {
		for (Map.Entry<UUID, String> e : datos.nombres.entrySet()) {
			if (e.getValue().equalsIgnoreCase(nombre)) {
				return e.getKey();
			}
		}
		return null;
	}

	public static List<String> nombres() {
		return datos.nombres.values().stream().sorted().toList();
	}

	/** true solo la primera vez que se pide para este jugador. */
	public static boolean estrenarKit(UUID id) {
		boolean nuevo = datos.kits.add(id);
		if (nuevo) {
			guardar();
		}
		return nuevo;
	}

	private static final Cuenta VACIA = new Cuenta();

	/** Solo para leer. */
	public static Cuenta cuenta(UUID id) {
		return datos.cuentas.getOrDefault(id, VACIA);
	}

	public static void cambiar(UUID id, Consumer<Cuenta> cambio) {
		cambio.accept(datos.cuentas.computeIfAbsent(id, k -> new Cuenta()));
		guardar();
	}

	/** Cobra si hay bastante; si no, no toca nada. */
	public static boolean pagar(UUID id, int precio) {
		if (cuenta(id).monedas < precio) {
			return false;
		}
		cambiar(id, c -> c.monedas -= precio);
		return true;
	}

	static boolean salaDeEspera(String version) {
		return version.equals(datos.espera);
	}

	static void guardarSalaDeEspera(String version) {
		datos.espera = version;
		guardar();
	}

	public static int sumarCalva(UUID id) {
		int total = datos.calvas.merge(id, 1, Integer::sum);
		guardar();
		return total;
	}

	public static List<Map.Entry<UUID, Integer>> topCalvas() {
		return datos.calvas.entrySet().stream().sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed()).limit(10).toList();
	}
}
