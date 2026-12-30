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
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Lleva a un mundo ya creado los cambios del dibujo de la ciudad, sin entrar en ninguna parcela ni salir de la muralla.
 * Con el mundo se guarda una copia del último dibujo aplicado: solo se cambia lo que cambia entre los dos,
 * y se respeta lo que un administrador haya construido a mano ({@link Retoques}).
 *
 * Si la ciudad ha crecido hacia el norte, el mundo sigue con la de antes hasta comprobar que allí no hay nada de los jugadores ({@link Ampliacion}).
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
	/** Lo que falta por generar del terreno donde irá el barrio norte. */
	private static final Deque<ChunkPos> SIN_VER = new ArrayDeque<>();
	/** El dibujo con el que se hizo el mundo, o null si es de antes de guardar la copia. */
	private static Boceto.Dibujo antes;
	private static int cambiados;
	/** Por qué fila va la zona que se está cambiando, y cuántos bloques llevaba la obra al empezarla. */
	private static int fila;
	/** Al acabar el barrio se da otra vuelta: mientras se hacía, el agua y la arena de las zonas de al lado han podido entrar. */
	private static boolean repaso;
	private static int previos;
	/** La obra del barrio norte, mientras dura. */
	private static Ampliacion barrio;
	/** Lo que han construido los jugadores donde iría el barrio norte: mientras haya algo, no se empieza. */
	private static List<Ampliacion.Hallazgo> estorbos = List.of();

	private Obras() {
	}

	private static Path carpeta(MinecraftServer s) {
		return s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft");
	}

	private static Path copia(MinecraftServer s) {
		return carpeta(s).resolve("ciudad.bin");
	}

	/** Las alturas del terreno que había al norte. Existe en los mundos en los que el barrio se ha construido después, y en ellos se queda. */
	private static Path relieve(MinecraftServer s) {
		return carpeta(s).resolve("relieve.bin");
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

	private static int norte(Boceto.Dibujo d) {
		return d == null ? Plano.LLANO : d.norte();
	}

	/** Antes de que se genere nada: decide con qué ciudad trabaja este mundo, la que crece hacia el norte o la de antes. */
	public static void abrir(MinecraftServer s, boolean mundoNuevo) {
		PENDIENTES.clear();
		SIN_COMPARAR.clear();
		SIN_VER.clear();
		antes = null;
		barrio = null;
		repaso = false;
		estorbos = List.of();
		cambiados = 0;
		fila = 0;
		Boceto.usar(null);
		Retoques.abrir(retoques(s));
		boolean crecio = !mundoNuevo && Files.exists(relieve(s));
		Plano.ampliada(true, crecio);
		if (mundoNuevo) {
			return;
		}
		byte[] viejo = guardado(s);
		if (viejo != null && Arrays.equals(viejo, Boceto.archivo())) {
			return;
		}
		antes = viejo == null ? null : new Boceto.Dibujo(viejo, false);
		if (!crecio && norte(antes) < Plano.LLANO_NORTE) {
			Plano.ampliada(false, true);
			Boceto.usar(antes);
		}
	}

	public static void preparar(ServerLevel nivel, boolean mundoNuevo) {
		if (mundoNuevo) {
			guardar(nivel);
			return;
		}
		if (!Plano.ampliada()) {
			SIN_VER.addAll(Ampliacion.zona());
			CalvosCraft.LOG.info("La ciudad crece hacia el norte: antes de empezar se mira si allí hay construcciones de jugadores");
			return;
		}
		if (antes == null && Files.exists(copia(nivel.getServer()))) {
			return;
		}
		if (norte(antes) < Plano.LLANO_NORTE) {
			barrio = Ampliacion.leer(relieve(nivel.getServer()));
			CalvosCraft.LOG.info("Sigue la obra del barrio norte");
		}
		empezar();
	}

	private static void empezar() {
		repaso = false;
		int r = Boceto.radio() >> 4;
		List<ChunkPos> todos = new ArrayList<>();
		for (int x = -r; x < r; x++) {
			for (int z = -Boceto.norte() >> 4; z < r; z++) {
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

	/** Con el terreno del norte ya a la vista: si no hay nada de los jugadores, o si un administrador lo acepta, empieza la obra. */
	private static void decidir(ServerLevel nivel, boolean aceptado) {
		MinecraftServer s = nivel.getServer();
		try {
			List<Ampliacion.Hallazgo> hallazgos = new ArrayList<>();
			Ampliacion a = Ampliacion.estudiar(nivel, antes, norte(antes), hallazgos);
			if (!aceptado && !hallazgos.isEmpty()) {
				estorbos = List.copyOf(hallazgos);
				CalvosCraft.LOG.warn("El barrio norte no se construye todavía: hay construcciones de jugadores en su sitio. La ciudad sigue como estaba");
				estorbos.forEach(h -> CalvosCraft.LOG.warn("  {}", h));
				return;
			}
			Ampliacion.copiar(nivel, carpeta(s).resolve("antes-del-barrio-norte"));
			a.guardar(relieve(s));
			barrio = a;
		} catch (UncheckedIOException e) {
			CalvosCraft.LOG.error("El barrio norte no se construye: no se ha podido guardar la copia del mundo. La ciudad sigue como estaba", e);
			return;
		}
		estorbos = List.of();
		Boceto.usar(null);
		Plano.ampliada(true, true);
		empezar();
	}

	/** Lo que hay de los jugadores donde iría el barrio norte. */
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
			return "Se está mirando el terreno del barrio norte.";
		}
		if (!estorbos.isEmpty()) {
			return "El barrio norte está en espera: hay construcciones de jugadores en su sitio.";
		}
		if (!PENDIENTES.isEmpty()) {
			return "La ciudad está en obras: faltan " + PENDIENTES.size() + " zonas.";
		}
		return Plano.ampliada() ? Retoques.zonas() == 0 ? "La ciudad está al día." : "La ciudad está al día. Zonas construidas a mano que se han respetado: " + Retoques.zonas() + "." : "El barrio norte no se ha podido construir. Consulta el registro del servidor.";
	}

	/** Si la parcela ya está hecha y se puede reclamar. */
	public static boolean disponible(Plano.Parcela p) {
		return Plano.existe(p) && (barrio == null || !Plano.esDelNorte(p));
	}

	/** Pide el terreno que falta, unos pocos chunks a la vez, sin parar el juego mientras se genera. */
	private static void generar(ServerLevel nivel) {
		SIN_VER.removeIf(c -> cargado(nivel, c, 0));
		pedir(nivel, SIN_VER, 0);
	}

	/** Si esa zona y sus vecinas, hasta esa distancia, ya se pueden leer sin esperar. */
	private static boolean cargado(ServerLevel nivel, ChunkPos c, int lejos) {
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
	private static void pedir(ServerLevel nivel, Deque<ChunkPos> zonas, int lejos) {
		if (nivel.getServer().getTickCount() % CADA_PEDIDO == 0) {
			zonas.stream().limit(A_LA_VEZ).forEach(c -> nivel.getChunkSource().addTicketWithRadius(TicketType.PORTAL, c, lejos));
		}
	}

	public static void tick(ServerLevel nivel) {
		if (SIN_VER.isEmpty() && PENDIENTES.isEmpty() && barrio == null) {
			return;
		}
		long fin = System.nanoTime() + (nivel.getServer().getPlayerCount() == 0 ? SIN_GENTE : CON_GENTE);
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
		if (PENDIENTES.isEmpty() && barrio != null && !repaso) {
			repaso = true;
			PENDIENTES.addAll(Ampliacion.zona());
			return;
		}
		if (PENDIENTES.isEmpty() && (barrio == null || barrio.mudar(nivel))) {
			guardar(nivel);
			antes = null;
			barrio = null;
			CalvosCraft.LOG.info("Ciudad al día: {} bloques cambiados", cambiados);
		}
	}

	/** Una fila de bloques de esa zona, para no dar tirones. @return si ya era la última */
	private static boolean renovar(ServerLevel nivel, ChunkPos chunk) {
		boolean delNorte = barrio != null && chunk.getMinBlockZ() <= -Plano.BORDE;
		if (fila < 16) {
			if (fila == 0) {
				previos = cambiados;
			}
			columnas(nivel, chunk, chunk.getMinBlockX() + fila, delNorte);
			fila++;
			return false;
		}
		rematar(nivel, chunk, delNorte);
		return true;
	}

	private static void columnas(ServerLevel nivel, ChunkPos chunk, int x, boolean delNorte) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
			if (repaso && !Plano.enCiudad(x, z)) {
				continue;
			}
			if (delNorte) {
				cambiados += Ampliacion.muro(nivel, x, z);
				Plano.Parcela p = Plano.parcelaEn(x, z);
				if (Plano.esNueva(x, z) || p != null && Plano.esDelNorte(p)) {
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
	private static void rematar(ServerLevel nivel, ChunkPos chunk, boolean delNorte) {
		if (delNorte && !repaso) {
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
