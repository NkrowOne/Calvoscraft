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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** Quién tiene qué parcela. Vive en world/calvoscraft/datos.json, junto al mundo, para que entren en la misma copia. */
public final class Parcelas {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static final class Titulo {
		public UUID dueno;
		public Set<UUID> amigos = new HashSet<>();
	}

	/** Último día en que se recogió el regalo y cuántos seguidos van. */
	public static final class Racha {
		public long dia;
		public int seguidos;
	}

	private static final class Datos {
		Map<Integer, Titulo> parcelas = new TreeMap<>();
		Map<UUID, String> nombres = new HashMap<>();
		Map<UUID, Integer> calvas = new HashMap<>();
		Set<UUID> kits = new HashSet<>();
		Map<UUID, Racha> regalos = new HashMap<>();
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

	public static Plano.Parcela de(UUID jugador) {
		for (Map.Entry<Integer, Titulo> e : datos.parcelas.entrySet()) {
			if (e.getValue().dueno.equals(jugador)) {
				return Plano.PARCELAS.get(e.getKey() - 1);
			}
		}
		return null;
	}

	public static Plano.Parcela primeraLibre() {
		return Plano.PARCELAS.stream().filter(p -> !datos.parcelas.containsKey(p.id()) && !Vaciado.enMarcha(p)).findFirst().orElse(null);
	}

	public static long libres() {
		return Plano.PARCELAS.size() - datos.parcelas.size();
	}

	public static void asignar(Plano.Parcela p, UUID dueno) {
		Titulo t = new Titulo();
		t.dueno = dueno;
		datos.parcelas.put(p.id(), t);
		guardar();
	}

	public static void liberar(Plano.Parcela p) {
		datos.parcelas.remove(p.id());
		guardar();
	}

	public static boolean ponerAmigo(Plano.Parcela p, UUID amigo) {
		boolean cambio = datos.parcelas.get(p.id()).amigos.add(amigo);
		guardar();
		return cambio;
	}

	public static boolean quitarAmigo(Plano.Parcela p, UUID amigo) {
		boolean cambio = datos.parcelas.get(p.id()).amigos.remove(amigo);
		guardar();
		return cambio;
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

	public static UUID buscar(String nombre) {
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

	public static boolean regaloPendiente(UUID id, long hoy) {
		Racha r = datos.regalos.get(id);
		return r == null || r.dia < hoy;
	}

	/** Marca el regalo de hoy como recogido y devuelve los días seguidos. */
	public static int recogerRegalo(UUID id, long hoy) {
		Racha r = datos.regalos.computeIfAbsent(id, k -> new Racha());
		r.seguidos = r.dia == hoy - 1 ? r.seguidos + 1 : 1;
		r.dia = hoy;
		guardar();
		return r.seguidos;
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
