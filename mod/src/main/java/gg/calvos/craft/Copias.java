package gg.calvos.craft;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Copias periódicas con el juego en marcha, en copias/horas/FECHA, sin parar nunca el hilo principal.
 *
 * <p>Se hacen en dos pasadas, desde otro hilo y a velocidad limitada. La primera copia lo que ha cambiado mientras se
 * sigue jugando. La segunda espera al autoguardado del juego (así no añade ninguno), le pide que no escriba trozos
 * del mundo durante unos segundos y repasa solo lo que haya cambiado desde la primera.
 *
 * <p>Cada copia es una carpeta completa. Lo que no ha cambiado desde la anterior es un enlace a ella y no ocupa.
 * Nunca se enlaza un archivo vivo: el juego los modifica sin sustituirlos y cambiaría también la copia.
 */
public final class Copias {
	private static final int MINUTOS = Integer.getInteger("calvoscraft.copias", 0);
	private static final long MAXIMO = Long.getLong("calvoscraft.copiasMaxMB", 10240) << 20;
	private static final long LIBRE = 2L << 30;
	private static final long POR_SEGUNDO = 40L << 20;
	private static final long MAX_SIN_GUARDAR = TimeUnit.SECONDS.toNanos(120);
	private static final int RECIENTES = 12;
	private static final int DIAS = 7;
	private static final DateTimeFormatter NOMBRE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");
	/** Lo que no se copia: las propias copias, los registros y lo que el juego vuelve a crear solo. */
	private static final Set<String> FUERA = Set.of(
		"copias", "antes-de-restaurar", "logs", "crash-reports", ".fabric", ".polydex", "cache", "restaurar.pedido", ".calvoscraft/en-marcha", "world/session.lock"
	);
	private static final Path RAIZ = Path.of("").toAbsolutePath();
	private static final Path HORAS = RAIZ.resolve("copias/horas");
	private static final Path A_MEDIAS = HORAS.resolve(".a-medias");

	private enum Fase { REPOSO, PRIMERA, ESPERA, SEGUNDA }

	// Las cambia solo el hilo principal.
	private static Fase fase = Fase.REPOSO;
	private static long siguiente;
	private static boolean actividad = true;
	private static volatile boolean cerrando;

	private Copias() {
	}

	public static void registrar() {
		if (MINUTOS <= 0) {
			return;
		}
		siguiente = System.nanoTime() + TimeUnit.MINUTES.toNanos(Math.max(0, MINUTOS - minutosDesdeUltima()));
		ServerPlayerEvents.JOIN.register(j -> actividad = true);
		ServerLifecycleEvents.AFTER_SAVE.register((s, completo, forzado) -> {
			if (!completo && !cerrando) {
				Autoguardado.alTerminar(() -> trasGuardar(s));
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> cerrando = true);
	}

	private static long minutosDesdeUltima() {
		try {
			List<Path> hay = lista();
			return hay.isEmpty() ? MINUTOS : Math.max(0, Duration.between(LocalDateTime.parse(hay.getFirst().getFileName().toString(), NOMBRE), LocalDateTime.now()).toMinutes());
		} catch (IOException | RuntimeException e) {
			return MINUTOS;
		}
	}

	private static void trasGuardar(MinecraftServer s) {
		if (fase == Fase.REPOSO && actividad && System.nanoTime() - siguiente >= 0) {
			siguiente = System.nanoTime() + TimeUnit.MINUTES.toNanos(MINUTOS);
			fase = Fase.PRIMERA;
			lanzar(() -> primera(s));
		} else if (fase == Fase.ESPERA) {
			fase = Fase.SEGUNDA;
			actividad = !s.getPlayerList().getPlayers().isEmpty();
			List<ServerLevel> pausados = new ArrayList<>();
			for (ServerLevel nivel : s.getAllLevels()) {
				if (!nivel.noSave) {
					nivel.noSave = true;
					pausados.add(nivel);
				}
			}
			lanzar(() -> segunda(s, pausados));
		}
	}

	private static void lanzar(Runnable tarea) {
		Thread.ofPlatform().name("Copias").daemon().priority(Thread.MIN_PRIORITY).start(tarea);
	}

	private static void primera(MinecraftServer s) {
		Fase despues = Fase.REPOSO;
		try {
			Files.createDirectories(A_MEDIAS);
			if (haySitio()) {
				new Pasada(false, Long.MAX_VALUE).hacer(true, true);
				despues = Fase.ESPERA;
			}
		} catch (Exception e) {
			avisar(e);
		}
		Fase f = despues;
		s.execute(() -> {
			fase = f;
			// Sin nadie dentro, el juego deja de guardar solo: se le pide, que no molesta a nadie.
			if (f == Fase.ESPERA && !cerrando && s.getPlayerList().getPlayers().isEmpty()) {
				s.saveEverything(true, false, false);
			}
		});
	}

	private static void segunda(MinecraftServer s, List<ServerLevel> pausados) {
		long inicio = System.nanoTime();
		String nombre = LocalDateTime.now().format(NOMBRE);
		try {
			Pasada p = new Pasada(true, inicio + MAX_SIN_GUARDAR);
			try {
				for (ServerLevel nivel : pausados) {
					nivel.getChunkSource().chunkMap.synchronize(false).get(60, TimeUnit.SECONDS);
				}
				esperarCalma();
				p.hacer(true, false);
			} finally {
				// Pase lo que pase, el juego vuelve a guardar. Al cerrarse, lo reactiva él mismo.
				s.execute(() -> pausados.forEach(nivel -> nivel.noSave = false));
			}
			long pausa = System.nanoTime() - inicio;
			p.limite = Long.MAX_VALUE;
			p.hacer(false, true);
			p.retirarSobrantes();
			Files.move(A_MEDIAS, HORAS.resolve(nombre), StandardCopyOption.ATOMIC_MOVE);
			limpiar();
			CalvosCraft.LOG.info("Copia periódica guardada en copias/horas/{} ({} archivos, {} cambiados). Las copias periódicas ocupan {} MB. Autoguardado en espera: {} s",
				nombre, p.vistos.size(), p.nuevos, ocupan(lista()) >> 20, TimeUnit.NANOSECONDS.toSeconds(pausa));
		} catch (Exception e) {
			avisar(e);
		}
		s.execute(() -> fase = Fase.REPOSO);
	}

	private static void avisar(Exception e) {
		if (!cerrando) {
			CalvosCraft.LOG.warn("AVISO: no se ha podido hacer la copia periódica. Se volverá a intentar en {} minutos.", MINUTOS, e);
		}
	}

	/** Los trozos ya están escritos; quedan las criaturas y otros datos, que el juego escribe por su cuenta. Si no para, se sigue. */
	private static void esperarCalma() throws IOException, InterruptedException {
		for (int i = 0; i < 4 && !cerrando; i++) {
			long[] ultimo = {0};
			recorrer((r, a) -> {
				if (r.startsWith("world/") && !esBase(r)) {
					ultimo[0] = Math.max(ultimo[0], a.lastModifiedTime().toMillis());
				}
			});
			if (System.currentTimeMillis() - ultimo[0] > 1500) {
				return;
			}
			Thread.sleep(1000);
		}
	}

	private static boolean esBase(String r) {
		return r.endsWith(".sqlite") || r.endsWith(".db");
	}

	private static boolean igual(BasicFileAttributes a, BasicFileAttributes b) {
		return a != null && b != null && a.size() == b.size() && a.lastModifiedTime().to(TimeUnit.MICROSECONDS) == b.lastModifiedTime().to(TimeUnit.MICROSECONDS);
	}

	/** Nada si no existe o no es un archivo normal. */
	private static BasicFileAttributes datos(Path p) throws IOException {
		try {
			BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
			return a.isRegularFile() ? a : null;
		} catch (NoSuchFileException e) {
			return null;
		}
	}

	private interface Visita {
		void archivo(String relativa, BasicFileAttributes datos) throws IOException;
	}

	private static void recorrer(Visita v) throws IOException {
		Files.walkFileTree(RAIZ, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) {
				return FUERA.contains(RAIZ.relativize(d).toString()) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
				String r = RAIZ.relativize(f).toString();
				if (a.isRegularFile() && !FUERA.contains(r)) {
					v.archivo(r, a);
				}
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFileFailed(Path f, IOException e) throws IOException {
				// El juego puede eliminar un archivo entre que se ve y se lee.
				if (e instanceof NoSuchFileException) {
					return FileVisitResult.CONTINUE;
				}
				throw e;
			}

			@Override
			public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
				if (e != null && !(e instanceof NoSuchFileException)) {
					throw e;
				}
				return FileVisitResult.CONTINUE;
			}
		});
	}

	private static final class Pasada {
		final boolean definitiva;
		final Path anterior;
		final Set<String> vistos = new HashSet<>();
		final ByteBuffer bloque = ByteBuffer.allocateDirect(1 << 20);
		long limite;
		int nuevos;
		private long turno = System.nanoTime();

		Pasada(boolean definitiva, long limite) throws IOException {
			this.definitiva = definitiva;
			this.limite = limite;
			List<Path> hay = lista();
			anterior = hay.isEmpty() ? null : hay.getFirst();
		}

		/** Mundo: lo que solo está quieto mientras el juego no guarda. Resto: ajustes, cuentas y bases de datos. */
		void hacer(boolean mundo, boolean resto) throws IOException, InterruptedException {
			Map<String, BasicFileAttributes> archivos = new TreeMap<>(Comparator.comparing((String r) -> r.endsWith(".mca")).thenComparing(Comparator.naturalOrder()));
			recorrer((r, a) -> {
				boolean esMundo = r.startsWith("world/") && !esBase(r);
				if (esMundo ? mundo : resto) {
					archivos.put(r, a);
				}
			});
			for (String r : archivos.keySet()) {
				uno(r);
			}
		}

		private void uno(String r) throws IOException, InterruptedException {
			Path origen = RAIZ.resolve(r);
			Path destino = A_MEDIAS.resolve(r);
			Path previo = anterior == null ? null : anterior.resolve(r);
			for (int intento = 0; ; intento++) {
				BasicFileAttributes a = datos(origen);
				if (a == null) {
					return;
				}
				vistos.add(r);
				// Una base de datos con el diario abierto está a mitad de un cambio.
				boolean abierta = esBase(r) && Files.exists(Path.of(origen + "-journal"));
				if (!abierta) {
					if (igual(a, datos(destino))) {
						return;
					}
					Files.createDirectories(destino.getParent());
					if (previo != null && igual(a, datos(previo))) {
						enlazar(previo, destino);
						return;
					}
					// El primer intento va a velocidad limitada; los demás, seguidos, para acabar entre dos cambios.
					if (!copiar(origen, destino, a, intento == 0)) {
						return;
					}
					if (!definitiva || igual(a, datos(origen)) && !(esBase(r) && Files.exists(Path.of(origen + "-journal")))) {
						nuevos++;
						return;
					}
				} else if (!definitiva) {
					return;
				}
				// El juego escribe las criaturas aunque no guarde el mundo. Cada escritura va a un hueco libre del archivo,
				// así que una copia hecha en milésimas, aunque coincida con una, vale más que la de hace una hora.
				if (!esBase(r) && intento == 3) {
					nuevos++;
					return;
				}
				if (intento == 9) {
					if (previo != null && datos(previo) != null) {
						enlazar(previo, destino);
					} else {
						Files.deleteIfExists(destino);
						vistos.remove(r);
					}
					CalvosCraft.LOG.warn("AVISO: {} no ha dejado de cambiar. La copia periódica lleva {}.", r, previo != null && datos(previo) != null ? "su versión anterior" : "todo lo demás");
					return;
				}
				Thread.sleep((esBase(r) ? 300L : 50L) * (intento + 1));
			}
		}

		private void enlazar(Path previo, Path destino) throws IOException {
			Files.deleteIfExists(destino);
			Files.createDirectories(destino.getParent());
			try {
				Files.createLink(destino, previo);
			} catch (UnsupportedOperationException e) {
				Files.copy(previo, destino, StandardCopyOption.COPY_ATTRIBUTES);
			}
		}

		/** Falso si el archivo ha dejado de existir. */
		private boolean copiar(Path origen, Path destino, BasicFileAttributes a, boolean despacio) throws IOException, InterruptedException {
			// Se escribe aparte: el destino puede ser un enlace a la copia anterior.
			Path nuevo = A_MEDIAS.resolve(".copiando");
			try (FileChannel de = FileChannel.open(origen, StandardOpenOption.READ);
				FileChannel a2 = FileChannel.open(nuevo, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
				long sinVolcar = 0;
				while (de.read(bloque.clear()) > 0) {
					sinVolcar += bloque.flip().remaining();
					frenar(bloque.remaining(), despacio);
					while (bloque.hasRemaining()) {
						a2.write(bloque);
					}
					// Poco a poco: un volcado grande de golpe haría esperar a las lecturas del juego.
					if (sinVolcar >= 8 << 20) {
						a2.force(false);
						sinVolcar = 0;
					}
				}
				a2.force(true);
			} catch (NoSuchFileException e) {
				vistos.remove(RAIZ.relativize(origen).toString());
				return false;
			}
			Files.setPosixFilePermissions(nuevo, Files.getPosixFilePermissions(origen));
			// La hora de un archivo cambia a saltos: si se acaba de escribir, otro cambio podría llevar la misma.
			// Con una hora distinta, la próxima vez se vuelve a copiar.
			boolean reciente = System.currentTimeMillis() - a.lastModifiedTime().toMillis() < 2000;
			Files.setLastModifiedTime(nuevo, reciente ? FileTime.from(a.lastModifiedTime().toInstant().minusSeconds(1)) : a.lastModifiedTime());
			Files.move(nuevo, destino, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			return true;
		}

		private void frenar(int bytes, boolean despacio) throws IOException, InterruptedException {
			long ahora = System.nanoTime();
			if (cerrando) {
				throw new IOException("el servidor se está cerrando");
			}
			if (ahora > limite && limite != Long.MAX_VALUE) {
				throw new IOException("ha cambiado demasiado a la vez y no se puede tener el autoguardado más tiempo en espera");
			}
			turno = Math.max(turno, ahora) + bytes * TimeUnit.SECONDS.toNanos(1) / POR_SEGUNDO;
			if (despacio && turno > ahora) {
				TimeUnit.NANOSECONDS.sleep(turno - ahora);
			}
		}

		/** Lo que ya no existe, o quedó de una copia que no se terminó. */
		void retirarSobrantes() throws IOException {
			try (Stream<Path> hay = Files.walk(A_MEDIAS)) {
				for (Path p : hay.sorted(Comparator.reverseOrder()).toList()) {
					if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {
						try (Stream<Path> dentro = Files.list(p)) {
							if (dentro.findAny().isPresent() || Files.isDirectory(RAIZ.resolve(A_MEDIAS.relativize(p)))) {
								continue;
							}
						}
						Files.delete(p);
					} else if (!vistos.contains(A_MEDIAS.relativize(p).toString())) {
						Files.delete(p);
					}
				}
			}
		}
	}

	/** Cuándo se hizo la última copia periódica, o null si no hay ninguna. */
	public static LocalDateTime ultima() {
		try {
			List<Path> hay = lista();
			return hay.isEmpty() ? null : LocalDateTime.parse(hay.getFirst().getFileName().toString(), NOMBRE);
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/** De la más nueva a la más antigua. */
	private static List<Path> lista() throws IOException {
		if (!Files.isDirectory(HORAS)) {
			return List.of();
		}
		try (Stream<Path> hay = Files.list(HORAS)) {
			return hay.filter(p -> p.getFileName().toString().startsWith("20")).sorted(Comparator.reverseOrder()).toList();
		}
	}

	/** Lo que ocupan juntas: un archivo enlazado en varias cuenta una sola vez. */
	private static long ocupan(List<Path> copias) throws IOException {
		Set<Object> contados = new HashSet<>();
		long total = 0;
		for (Path c : copias) {
			try (Stream<Path> dentro = Files.walk(c)) {
				for (Path p : (Iterable<Path>) dentro::iterator) {
					BasicFileAttributes a = datos(p);
					if (a != null && contados.add(a.fileKey())) {
						total += a.size();
					}
				}
			}
		}
		return total;
	}

	/** Si el disco está justo, elimina las copias periódicas más antiguas; la última, nunca. */
	private static boolean haySitio() throws IOException {
		List<Path> hay = lista();
		long[] falta = {LIBRE};
		recorrer((r, a) -> {
			if (!igual(a, datos(A_MEDIAS.resolve(r))) && (hay.isEmpty() || !igual(a, datos(hay.getFirst().resolve(r))))) {
				falta[0] += a.size();
			}
		});
		long libre = Files.getFileStore(HORAS).getUsableSpace();
		if (libre >= falta[0]) {
			return true;
		}
		// Si ni así cupiera la nueva, no se elimina ninguna.
		if (hay.isEmpty() || libre + ocupan(hay) - ocupan(hay.subList(0, 1)) < falta[0]) {
			CalvosCraft.LOG.warn("AVISO: NO SE HA HECHO LA COPIA PERIÓDICA: hacen falta {} MB libres en el disco y hay {}.", falta[0] >> 20, libre >> 20);
			return false;
		}
		for (int i = hay.size() - 1; i > 0 && Files.getFileStore(HORAS).getUsableSpace() < falta[0]; i--) {
			CalvosCraft.LOG.info("Falta espacio: elimino la copia periódica más antigua, {}", hay.get(i).getFileName());
			eliminar(hay.get(i));
		}
		return Files.getFileStore(HORAS).getUsableSpace() >= falta[0];
	}

	/** Se conservan las últimas y, además, la última de cada día. Si aun así pasan del máximo, fuera las más antiguas. */
	private static void limpiar() throws IOException {
		List<Path> quedan = new ArrayList<>();
		Set<String> dias = new HashSet<>();
		int n = 0;
		for (Path p : lista()) {
			boolean primeraDelDia = dias.add(p.getFileName().toString().substring(0, 10));
			if (n++ < RECIENTES || primeraDelDia && dias.size() <= DIAS) {
				quedan.add(p);
			} else {
				eliminar(p);
			}
		}
		while (quedan.size() > 1 && ocupan(quedan) > MAXIMO) {
			eliminar(quedan.removeLast());
		}
	}

	private static void eliminar(Path copia) throws IOException {
		// Con otro nombre desde el principio: si se corta aquí, nadie tomará por buena media copia.
		Path fuera = copia.resolveSibling(".fuera");
		if (Files.exists(copia)) {
			borrar(fuera);
			Files.move(copia, fuera, StandardCopyOption.ATOMIC_MOVE);
		}
		borrar(fuera);
	}

	private static void borrar(Path carpeta) throws IOException {
		if (!Files.exists(carpeta)) {
			return;
		}
		try (Stream<Path> dentro = Files.walk(carpeta)) {
			for (Path p : dentro.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(p);
			}
		}
	}
}
