package gg.calvos.craft.ciudad;

import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Bienvenida;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Lleva a un mundo ya creado los cambios del dibujo de la ciudad, sin entrar en ninguna parcela ni salir de la muralla.
 * Con el mundo se guarda una copia del último dibujo aplicado: solo se cambia lo que cambia entre los dos,
 * y se respeta lo que un administrador haya construido a mano ({@link Retoques}).
 *
 * Si la ciudad ha crecido hacia el norte o hacia el sur, el mundo sigue con la de antes hasta comprobar que allí no hay nada de los jugadores ({@link Ampliacion}).
 */
public final class Obras {
	private static final long CON_GENTE = 12_000_000;
	private static final long SIN_GENTE = 40_000_000;
	private static final int A_LA_VEZ = 24;
	private static final int CADA_PEDIDO = 10;
	static final int SIN_AVISOS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	/** Lo que falta por comparar con el dibujo anterior antes de cambiar nada. */
	private static final Deque<ChunkPos> SIN_COMPARAR = new ArrayDeque<>();
	private static final Deque<ChunkPos> PENDIENTES = new ArrayDeque<>();
	/** Lo que falta por generar del terreno donde irán los barrios nuevos. */
	private static final Deque<ChunkPos> SIN_VER = new ArrayDeque<>();
	/** El dibujo con el que se hizo el mundo, o null si es de antes de guardar la copia. */
	private static Boceto.Dibujo antes;
	private static int cambiados;
	/** Por qué fila va la zona que se está cambiando, y cuántos bloques llevaba la obra al empezarla. */
	private static int fila;
	/** Al acabar el barrio se da otra vuelta: mientras se hacía, el agua y la arena de las zonas de al lado han podido entrar. */
	private static boolean repaso;
	private static int previos;
	/** Las obras de los barrios nuevos, mientras duran. */
	private static final Map<Plano.Lado, Ampliacion> BARRIOS = new EnumMap<>(Plano.Lado.class);
	/** Lo que han construido los jugadores donde irían: mientras haya algo, no se empieza. */
	private static List<Ampliacion.Hallazgo> estorbos = List.of();

	private Obras() {
	}

	static Path carpeta(MinecraftServer s) {
		return s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft");
	}

	private static Path copia(MinecraftServer s) {
		return carpeta(s).resolve("ciudad.bin");
	}

	/** Las alturas del terreno que había en ese lado. Existe en los mundos en los que el barrio se ha construido después, y en ellos se queda. */
	private static Path relieve(MinecraftServer s, Plano.Lado lado) {
		return carpeta(s).resolve(lado.relieve);
	}

	/** Dónde hay cosas construidas a mano. */
	private static Path retoques(MinecraftServer s) {
		return carpeta(s).resolve("retoques.json");
	}

	private static void guardar(ServerLevel nivel) {
		Path copia = copia(nivel.getServer());
		try {
			Archivos.escribir(copia, Boceto.archivo());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static byte[] guardado(MinecraftServer s) {
		try {
			return Files.exists(copia(s)) ? Files.readAllBytes(copia(s)) : null;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static int llega(Boceto.Dibujo d, Plano.Lado lado) {
		return d == null ? Plano.LLANO : d.llega(lado);
	}

	/** Si ese barrio no estaba en el dibujo que tenía el mundo. */
	private static boolean falta(Plano.Lado lado) {
		return llega(antes, lado) < lado.llano();
	}

	/** Antes de que se genere nada: decide con qué ciudad trabaja este mundo, la que ha crecido o la de antes. */
	public static void abrir(MinecraftServer s, boolean mundoNuevo) {
		PENDIENTES.clear();
		SIN_COMPARAR.clear();
		SIN_VER.clear();
		antes = null;
		BARRIOS.clear();
		repaso = false;
		estorbos = List.of();
		cambiados = 0;
		fila = 0;
		Boceto.usar(null);
		Retoques.abrir(retoques(s));
		for (Plano.Lado l : Plano.Lado.values()) {
			l.poner(true, !mundoNuevo && Files.exists(relieve(s, l)));
		}
		if (mundoNuevo) {
			return;
		}
		byte[] viejo = guardado(s);
		if (viejo != null && Arrays.equals(viejo, Boceto.archivo())) {
			return;
		}
		antes = viejo == null ? null : new Boceto.Dibujo(viejo, false);
		List<Plano.Lado> faltan = Arrays.stream(Plano.Lado.values()).filter(Obras::falta).toList();
		// Con las alturas ya medidas, la obra estaba empezada y se retoma.
		if (faltan.stream().anyMatch(l -> !Files.exists(relieve(s, l)))) {
			faltan.forEach(l -> l.poner(false, true));
			Boceto.usar(antes);
		}
	}

	public static void preparar(ServerLevel nivel, boolean mundoNuevo) {
		Contorno.preparar(nivel, mundoNuevo);
		if (mundoNuevo) {
			guardar(nivel);
			return;
		}
		for (Plano.Lado l : Plano.Lado.values()) {
			if (!l.hecho()) {
				SIN_VER.addAll(Ampliacion.zona(l));
				CalvosCraft.LOG.info("La ciudad crece con el {}: antes de empezar se mira si allí hay construcciones de jugadores", l.nombre);
			}
		}
		if (!SIN_VER.isEmpty()) {
			return;
		}
		if (antes == null && Files.exists(copia(nivel.getServer()))) {
			return;
		}
		for (Plano.Lado l : Plano.Lado.values()) {
			if (falta(l)) {
				BARRIOS.put(l, Ampliacion.leer(relieve(nivel.getServer(), l), l));
				CalvosCraft.LOG.info("Sigue la obra del {}", l.nombre);
			}
		}
		empezar();
	}

	private static void empezar() {
		repaso = false;
		int r = Boceto.radio() >> 4;
		List<ChunkPos> todos = new ArrayList<>();
		for (int x = -r; x < r; x++) {
			for (int z = -Boceto.llega(Plano.Lado.NORTE) >> 4; z < Boceto.llega(Plano.Lado.SUR) >> 4; z++) {
				todos.add(new ChunkPos(x, z));
			}
		}
		todos.sort(Comparator.comparingInt(c -> Plano.radio(c.getMiddleBlockX(), c.getMiddleBlockZ())));
		PENDIENTES.addAll(todos);
		if (antes != null) {
			SIN_COMPARAR.addAll(todos);
		}
		CalvosCraft.LOG.info("La ciudad tiene un dibujo nuevo: se aplica poco a poco, sin tocar las parcelas");
	}

	/** Con el terreno ya a la vista: si no hay nada de los jugadores, o si un administrador lo acepta, empieza la obra. */
	private static void decidir(ServerLevel nivel, boolean aceptado) {
		MinecraftServer s = nivel.getServer();
		try {
			List<Ampliacion.Hallazgo> hallazgos = new ArrayList<>();
			List<Ampliacion.Hallazgo> hondos = new ArrayList<>();
			List<Ampliacion.Tumba> tumbas = new ArrayList<>();
			Map<Plano.Lado, Ampliacion> nuevos = new EnumMap<>(Plano.Lado.class);
			for (Plano.Lado l : Plano.Lado.values()) {
				if (falta(l)) {
					nuevos.put(l, Files.exists(relieve(s, l)) ? Ampliacion.leer(relieve(s, l), l) : Ampliacion.estudiar(nivel, antes, l, hallazgos, hondos, tumbas));
				}
			}
			if (!hondos.isEmpty()) {
				CalvosCraft.LOG.info("Bajo tierra, fuera de la muralla nueva, hay bloques que no son del terreno. La obra no llega hasta ellos y se quedan como están:");
				hondos.forEach(h -> CalvosCraft.LOG.info("  {}", h));
			}
			// Las tumbas no esperan a nadie: se llevan fuera con todo lo que guardan. La que no se pueda mover hace esperar, como una construcción.
			for (Ampliacion.Tumba t : tumbas) {
				if (!Tumbas.apartar(nivel, t.sitio(), t.x(), t.z(), Ampliacion.CERCA)) {
					hallazgos.add(new Ampliacion.Hallazgo(t.sitio(), 1, nivel.getBlockState(t.sitio()).getBlock().getName().getString()));
				}
			}
			if (!aceptado && !hallazgos.isEmpty()) {
				estorbos = List.copyOf(hallazgos);
				CalvosCraft.LOG.warn("La ampliación de la ciudad no empieza todavía: hay construcciones de jugadores en su sitio. La ciudad sigue como estaba");
				estorbos.forEach(h -> CalvosCraft.LOG.warn("  {}", h));
				return;
			}
			for (Map.Entry<Plano.Lado, Ampliacion> e : nuevos.entrySet()) {
				Ampliacion.copiar(nivel, carpeta(s).resolve(e.getKey().copia), e.getKey());
				e.getValue().guardar(relieve(s, e.getKey()));
			}
			BARRIOS.putAll(nuevos);
		} catch (UncheckedIOException e) {
			CalvosCraft.LOG.error("La ampliación de la ciudad no empieza: no se ha podido guardar la copia del mundo. La ciudad sigue como estaba", e);
			return;
		}
		estorbos = List.of();
		Boceto.usar(null);
		BARRIOS.keySet().forEach(l -> l.poner(true, true));
		empezar();
	}

	/** Lo que hay de los jugadores donde irían los barrios nuevos. */
	public static List<String> estorbos() {
		return estorbos.stream().map(Ampliacion.Hallazgo::toString).toList();
	}

	/** Un administrador da permiso para construir encima. @return si había algo que aceptar */
	public static boolean aceptar(ServerLevel nivel) {
		if (estorbos.isEmpty()) {
			return false;
		}
		decidir(nivel, true);
		return estorbos.isEmpty();
	}

	/** Qué pasa ahora mismo con la obra, en una frase. */
	public static String estado() {
		if (!SIN_VER.isEmpty()) {
			return "Se está mirando el terreno de la ampliación.";
		}
		if (!estorbos.isEmpty()) {
			return "La ampliación de la ciudad está en espera: hay construcciones de jugadores en su sitio.";
		}
		if (!PENDIENTES.isEmpty()) {
			return "La ciudad está en obras: faltan " + PENDIENTES.size() + " zonas.";
		}
		if (!Arrays.stream(Plano.Lado.values()).allMatch(Plano.Lado::hecho)) {
			return "La ampliación de la ciudad no se ha podido construir. Consulta el registro del servidor.";
		}
		return Retoques.zonas() == 0 ? "La ciudad está al día." : "La ciudad está al día. Zonas construidas a mano que se han respetado: " + Retoques.zonas() + ".";
	}

	/** Si la parcela ya está hecha y se puede reclamar. */
	public static boolean disponible(Plano.Parcela p) {
		return Plano.existe(p) && BARRIOS.keySet().stream().noneMatch(l -> l.tiene(p));
	}

	/** Si esa columna es de un barrio que se está construyendo: lo que hubiera allí se ha mirado ya al empezar. */
	static boolean rehace(int x, int z) {
		return BARRIOS.values().stream().anyMatch(b -> b.rehace(x, z));
	}

	/** Si queda algo por hacer: hasta entonces el servidor no se detiene, aunque no haya nadie. */
	public static boolean enMarcha() {
		return !SIN_VER.isEmpty() || !SIN_COMPARAR.isEmpty() || !PENDIENTES.isEmpty() || repaso && !BARRIOS.isEmpty() || estorbos.isEmpty() && Contorno.enMarcha();
	}

	/** Pide el terreno que falta, unos pocos chunks a la vez, sin parar el juego mientras se genera. */
	private static void generar(ServerLevel nivel) {
		SIN_VER.removeIf(c -> cargado(nivel, c, 0));
		pedir(nivel, SIN_VER, 0);
	}

	/** Si esa zona y sus vecinas, hasta esa distancia, ya se pueden leer sin esperar. */
	static boolean cargado(ServerLevel nivel, ChunkPos c, int lejos) {
		for (int x = -lejos; x <= lejos; x++) {
			for (int z = -lejos; z <= lejos; z++) {
				if (nivel.getChunkSource().getChunkNow(c.x() + x, c.z() + z) == null) {
					return false;
				}
			}
		}
		return true;
	}

	/** Mantiene cargadas, o a punto, las primeras zonas de la lista. */
	static void pedir(ServerLevel nivel, Deque<ChunkPos> zonas, int lejos) {
		if (nivel.getServer().getTickCount() % CADA_PEDIDO == 0) {
			zonas.stream().limit(A_LA_VEZ).forEach(c -> nivel.getChunkSource().addTicketWithRadius(TicketType.PORTAL, c, lejos));
		}
	}

	public static void tick(ServerLevel nivel) {
		long fin = System.nanoTime() + (nivel.getServer().getPlayerCount() == 0 ? SIN_GENTE : CON_GENTE);
		if (SIN_VER.isEmpty() && PENDIENTES.isEmpty() && BARRIOS.isEmpty()) {
			if (estorbos.isEmpty()) {
				Contorno.tick(nivel, fin);
			}
			return;
		}
		if (!SIN_VER.isEmpty()) {
			generar(nivel);
			if (SIN_VER.isEmpty()) {
				decidir(nivel, false);
			}
			return;
		}
		if (!SIN_COMPARAR.isEmpty()) {
			pedir(nivel, SIN_COMPARAR, 0);
			while (!SIN_COMPARAR.isEmpty() && System.nanoTime() < fin && cargado(nivel, SIN_COMPARAR.peek(), 0)) {
				Retoques.mirar(nivel, SIN_COMPARAR.poll(), antes);
			}
			if (SIN_COMPARAR.isEmpty()) {
				Retoques.cerrar(retoques(nivel.getServer()));
			}
			return;
		}
		pedir(nivel, PENDIENTES, 1);
		// Si aún no está cargada, se espera al siguiente tick: leerla aquí pararía el juego entero.
		// Las de al lado también cuentan: al cambiar un bloque del borde se miran las tolvas vecinas.
		while (!PENDIENTES.isEmpty() && System.nanoTime() < fin && cargado(nivel, PENDIENTES.peek(), 1)) {
			if (renovar(nivel, PENDIENTES.peek())) {
				PENDIENTES.poll();
				fila = 0;
			}
		}
		if (PENDIENTES.isEmpty() && !BARRIOS.isEmpty() && !repaso) {
			repaso = true;
			BARRIOS.keySet().forEach(l -> PENDIENTES.addAll(Ampliacion.zona(l)));
			return;
		}
		if (PENDIENTES.isEmpty() && BARRIOS.values().stream().allMatch(b -> b.mudar(nivel))) {
			guardar(nivel);
			antes = null;
			BARRIOS.clear();
			CalvosCraft.LOG.info("Ciudad al día: {} bloques cambiados", cambiados);
		}
	}

	/** Una fila de bloques de esa zona, para no dar tirones. @return si ya era la última */
	private static boolean renovar(ServerLevel nivel, ChunkPos chunk) {
		Ampliacion barrio = BARRIOS.values().stream().filter(b -> b.toca(chunk)).findFirst().orElse(null);
		if (fila < 16) {
			if (fila == 0) {
				previos = cambiados;
			}
			columnas(nivel, chunk, chunk.getMinBlockX() + fila, barrio);
			fila++;
			return false;
		}
		rematar(nivel, chunk, barrio);
		return true;
	}

	private static void columnas(ServerLevel nivel, ChunkPos chunk, int x, Ampliacion barrio) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
			if (repaso && !Plano.enCiudad(x, z)) {
				continue;
			}
			if (barrio != null) {
				cambiados += barrio.muro(nivel, x, z);
				if (barrio.rehace(x, z)) {
					cambiados += barrio.columna(nivel, x, z);
					continue;
				}
			}
			// Ni parcelas ni nada de fuera de la muralla: ahí puede haber cosas de los jugadores. Tampoco lo construido a mano en las calles.
			if (Plano.zona(x, z) > 0 || !Plano.enCiudad(x, z) || Retoques.respeta(x, z)) {
				continue;
			}
			for (int y = Boceto.yMin(); y < Boceto.yFin(); y++) {
				BlockState nuevo = Boceto.en(x, y, z);
				BlockState viejo = antes == null ? null : antes.en(x, y, z);
				if (nuevo == viejo) {
					continue;
				}
				BlockState hay = nivel.getBlockState(pos.set(x, y, z));
				if (hay != nuevo && (viejo == null || hay.is(viejo.getBlock()) || hay.canBeReplaced() || tierra(hay) && tierra(viejo))) {
					// Lo de un estante es decorado: si se deja dentro, cae al suelo y cualquiera se lo lleva.
					if (viejo != null && nivel.getBlockEntity(pos) instanceof ShelfBlockEntity estante) {
						estante.clearContent();
					}
					nivel.setBlock(pos, nuevo, SIN_AVISOS);
					cambiados++;
				}
			}
		}
	}

	/** El césped se vuelve tierra donde pasta una oveja o donde lo tapa algo, y la tierra vuelve a ser césped. */
	private static boolean tierra(BlockState b) {
		return b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.DIRT);
	}

	/** Lo que se hace con la zona ya cambiada: el clima, los seres que había y los jugadores que hayan quedado dentro de un muro. */
	private static void rematar(ServerLevel nivel, ChunkPos chunk, Ampliacion barrio) {
		if (barrio != null && !repaso) {
			barrio.clima(nivel, nivel.getChunk(chunk.x(), chunk.z()));
			barrio.apuntar(nivel, chunk);
		}
		for (Plano.Parcela p : Plano.PARCELAS) {
			// Los carteles de madera que hubo en medio del camino no salían en el dibujo.
			if (chunk.contains(p.umbral()) && nivel.getBlockState(p.umbral()).is(BlockTags.STANDING_SIGNS)) {
				nivel.setBlock(p.umbral(), Blocks.AIR.defaultBlockState(), SIN_AVISOS);
			}
		}
		if (cambiados > previos) {
			for (ServerPlayer j : nivel.players()) {
				if (chunk.contains(j.blockPosition()) && j.isInWall()) {
					Bienvenida.alSpawn(j);
				}
			}
		}
	}
}
