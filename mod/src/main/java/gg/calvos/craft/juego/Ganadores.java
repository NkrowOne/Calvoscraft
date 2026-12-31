package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.LevelResource;

/** Los premios grandes que ha repartido el Casino: los mejores, uno por jugador, y los últimos. Salen en las pantallas de la entrada (PantallaCasino). */
public final class Ganadores {
	/** Lo que tiene que valer un premio, en monedas, para salir en la pantalla. */
	public static final int GRANDE = 300;
	/** Los que caben en cada pantalla. */
	public static final int CABEN = 6;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** @param valor en monedas, para ordenarlos @param objeto su clave, o null si el premio son monedas @param premio cómo se lee */
	public record Ganado(UUID quien, String juego, int valor, String objeto, int cuantos, String premio, long cuando) {
	}

	private static final class Datos {
		List<Ganado> mejores = new ArrayList<>();
		List<Ganado> ultimos = new ArrayList<>();
	}

	private static Datos datos = new Datos();
	private static Path archivo;
	private static int version;

	private Ganadores() {
	}

	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/casino.json");
		datos = new Datos();
		version++;
		if (!Files.exists(archivo)) {
			return;
		}
		try (Reader r = Files.newBufferedReader(archivo)) {
			Datos leidos = GSON.fromJson(r, Datos.class);
			if (leidos != null && leidos.mejores != null && leidos.ultimos != null) {
				datos = leidos;
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se pueden leer los premios del Casino; la pantalla empieza vacía", e);
		}
	}

	/** Apunta un premio en monedas. Los pequeños no hacen nada, así que se puede llamar siempre. @param ganado lo que gana, sin contar su apuesta */
	public static void anotar(UUID quien, String juego, int ganado) {
		anotar(new Ganado(quien, juego, ganado, null, 0, "¤" + Texto.numero(ganado), System.currentTimeMillis()));
	}

	/** Apunta un premio que no son monedas. @param valor lo que valdría en monedas, para compararlo con los demás */
	public static void anotar(UUID quien, String juego, Item objeto, int cuantos, String premio, int valor) {
		anotar(new Ganado(quien, juego, valor, BuiltInRegistries.ITEM.getKey(objeto).toString(), cuantos, premio, System.currentTimeMillis()));
	}

	private static void anotar(Ganado g) {
		if (g.valor < GRANDE) {
			return;
		}
		datos.ultimos.addFirst(g);
		recortar(datos.ultimos);
		// De cada jugador, solo su mejor premio: así caben más nombres.
		datos.mejores.add(g);
		datos.mejores.sort(Comparator.comparingInt(Ganado::valor).reversed().thenComparingLong(Ganado::cuando));
		Set<UUID> vistos = new HashSet<>();
		datos.mejores.removeIf(q -> !vistos.add(q.quien));
		recortar(datos.mejores);
		version++;
		try {
			Archivos.escribir(archivo, GSON.toJson(datos));
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se han podido guardar los premios del Casino", e);
		}
	}

	private static void recortar(List<Ganado> l) {
		while (l.size() > CABEN) {
			l.removeLast();
		}
	}

	public static List<Ganado> mejores() {
		return List.copyOf(datos.mejores);
	}

	public static List<Ganado> ultimos() {
		return List.copyOf(datos.ultimos);
	}

	/** Cambia con cada premio nuevo: la pantalla solo se rehace entonces. */
	public static int version() {
		return version;
	}
}
