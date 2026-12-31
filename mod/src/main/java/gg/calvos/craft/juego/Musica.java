package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import de.maxhenkel.audioplayer.api.AudioPlayerApi;
import de.maxhenkel.audioplayer.api.ChannelReference;
import de.maxhenkel.audioplayer.api.data.AudioFileMetadata;
import de.maxhenkel.audioplayer.api.events.AudioEvents;
import de.maxhenkel.audioplayer.api.events.PostPlayEvent;
import de.maxhenkel.audioplayer.api.importer.AudioImportInfo;
import de.maxhenkel.audioplayer.api.importer.AudioImporter;
import de.maxhenkel.audioplayer.api.importer.ImportedAudio;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Las canciones de AudioPlayer, también en Bedrock. En Java suenan por el chat de voz, que Bedrock no tiene. Allí cada canción se
 * convierte en un paquete de sonido, que se entrega al entrar ({@link Reparto}), y se manda reproducir cuando empieza a sonar en Java.
 * Bedrock no sabe reproducir un sonido desde la mitad: quien se acerca con la canción empezada la oye desde el principio.
 */
public final class Musica {
	/** Quien entrega los paquetes: lo pone la extensión de Geyser. */
	public interface Reparto {
		/** Si este jugador recibió la canción al entrar. */
		boolean tiene(UUID jugador, UUID cancion);
	}

	/** @param oyen los de Bedrock que la tienen puesta */
	private record Sonando(UUID cancion, ChannelReference<?> canal, ResourceKey<Level> mundo, Vec3 sitio, float alcance, Holder<SoundEvent> sonido, int desde, Set<UUID> oyen) {
	}

	public static volatile Reparto reparto;

	private static final Path CARPETA = FabricLoader.getInstance().getGameDir().resolve("cache/musica-bedrock");
	/** Las del servidor, en el orden de sus nombres de archivo. */
	private static final Path SERVIDOR = FabricLoader.getInstance().getConfigDir().resolve("calvoscraft/musica");
	/** Lo que recibe cada jugador al entrar, como mucho. La canción más larga ocupa unos 2 MB. */
	private static final int CUANTAS = 24;
	private static final int GUARDADAS = 80;
	private static final long PESO = 16L << 20;
	/** Lo que hay que alejarse de más para que deje de sonar: así no empieza de nuevo por dar un paso atrás. */
	private static final int MARGEN = 12;
	private static final int SEGUNDOS = 300;

	private static final Set<UUID> CATALOGO = new LinkedHashSet<>();
	private static final List<Sonando> SUENAN = new ArrayList<>();
	/** Las que no se han podido convertir: no se intenta otra vez hasta el siguiente arranque. */
	private static final Set<UUID> FALLIDAS = ConcurrentHashMap.newKeySet();
	private static final Set<UUID> EN_COLA = ConcurrentHashMap.newKeySet();
	private static final ExecutorService TALLER = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("calvoscraft-musica").factory());
	private static volatile List<UUID> primeras = List.of();
	private static boolean cargado;

	private Musica() {
	}

	public static void registrar() {
		AudioEvents.POST_PLAY_MUSIC_DISC.register(Musica::suena);
		AudioEvents.POST_PLAY_NOTE_BLOCK.register(Musica::suena);
		AudioEvents.POST_PLAY_GOAT_HORN.register(Musica::suena);
	}

	// ---- El catálogo ----

	static List<AudioFileMetadata> delServidor() {
		return CATALOGO.stream().flatMap(id -> AudioPlayerApi.instance().getAudioFileMetadata(id).stream()).toList();
	}

	static boolean esDelServidor(UUID cancion) {
		return CATALOGO.contains(cancion);
	}

	/** Lo que ha subido, primero lo último. */
	static List<AudioFileMetadata> de(UUID jugador) {
		return porFecha().filter(m -> esDe(m, jugador) && !CATALOGO.contains(m.getAudioId())).toList();
	}

	static boolean esDe(AudioFileMetadata m, UUID jugador) {
		return m.getOwner() != null && m.getOwner().getUUID().equals(jugador) || Canciones.compartida(m.getAudioId(), jugador);
	}

	static String nombre(AudioFileMetadata m) {
		String n = m.getFileName() == null ? "" : m.getFileName().replaceAll("[§&\\s\\p{Cntrl}]+", " ").strip();
		return n.isEmpty() ? "Canción sin nombre" : n.length() > 40 ? n.substring(0, 39).strip() + "…" : n;
	}

	static Stream<AudioFileMetadata> porFecha() {
		return AudioPlayerApi.instance().getAllMetadata().stream().sorted(Comparator.comparing((AudioFileMetadata m) -> m.getCreated() == null ? 0L : m.getCreated()).reversed());
	}

	/** Las de la carpeta del servidor se dan de alta en AudioPlayer. Si ya lo están, las reconoce por su contenido y no las repite. */
	private static void cargar(MinecraftServer s) {
		if (!Files.isDirectory(SERVIDOR)) {
			return;
		}
		List<Path> archivos;
		try (Stream<Path> l = Files.list(SERVIDOR)) {
			archivos = l.filter(p -> p.toString().endsWith(".mp3") || p.toString().endsWith(".wav")).sorted().toList();
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se puede leer la música del servidor", e);
			return;
		}
		// AudioPlayer las atiende de una en una y contesta en el hilo del juego: llegan en su orden.
		for (Path p : archivos) {
			AudioPlayerApi.instance().importAudio(new DeCarpeta(p), (ServerPlayer) null, false).whenComplete((audio, fallo) -> {
				if (fallo != null) {
					CalvosCraft.LOG.warn("No se ha podido cargar la canción {}", p.getFileName(), fallo);
					return;
				}
				CATALOGO.add(audio.getAudioId());
				primeras = List.copyOf(CATALOGO);
				convertir(s, audio.getAudioId());
			});
		}
	}

	private record DeCarpeta(Path archivo) implements AudioImporter {
		@Override
		public AudioImportInfo onPreprocess(ServerPlayer j) {
			// «1 Nombre.mp3»: el número solo las ordena.
			return new AudioImportInfo(this.archivo.getFileName().toString().replaceFirst("^\\d+ ", ""));
		}

		@Override
		public byte[] onProcess(ServerPlayer j) throws IOException {
			return Files.readAllBytes(this.archivo);
		}

		@Override
		public void onPostprocess(ServerPlayer j, ImportedAudio audio) {
		}

		@Override
		public String getHandlerName() {
			return "calvoscraft";
		}
	}

	// ---- Los paquetes de Bedrock ----

	private static Path paquete(UUID cancion) {
		return CARPETA.resolve(cancion + ".mcpack");
	}

	/** Las que se entregan al entrar: las del servidor y las que han sonado o se han subido hace menos. La llama Geyser desde otro hilo. */
	public static Map<UUID, Path> paquetes() {
		Set<UUID> orden = new LinkedHashSet<>(primeras);
		if (Files.isDirectory(CARPETA)) {
			try (Stream<Path> l = Files.list(CARPETA)) {
				l.filter(p -> p.toString().endsWith(".mcpack")).sorted(Comparator.comparingLong(Musica::fecha).reversed())
					.forEach(p -> orden.add(UUID.fromString(p.getFileName().toString().replace(".mcpack", ""))));
			} catch (IOException e) {
				CalvosCraft.LOG.warn("No se pueden leer las canciones de Bedrock", e);
			}
		}
		Map<UUID, Path> dar = new LinkedHashMap<>();
		long pesan = 0;
		for (UUID id : orden) {
			Path p = paquete(id);
			long pesa = p.toFile().length();
			if (pesa > 0 && dar.size() < CUANTAS && pesan + pesa <= PESO) {
				dar.put(id, p);
				pesan += pesa;
			}
		}
		return dar;
	}

	private static long fecha(Path p) {
		return p.toFile().lastModified();
	}

	/** Si no está ya hecha, la convierte sin detener el juego. */
	static void convertir(MinecraftServer s, UUID cancion) {
		if (reparto == null || FALLIDAS.contains(cancion) || Files.exists(paquete(cancion)) || !EN_COLA.add(cancion)) {
			return;
		}
		Path audios = s.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("audio_player_data");
		TALLER.execute(() -> {
			Path sonido = CARPETA.resolve(cancion + ".ogg");
			try {
				Files.createDirectories(CARPETA);
				Path mp3 = audios.resolve(cancion + ".mp3"), wav = audios.resolve(cancion + ".wav");
				// En un solo canal: Bedrock no sitúa en el mundo los sonidos en estéreo. Lo que pase del límite se corta, igual que en Java.
				List<ProcessBuilder> pasos = new ArrayList<>();
				if (Files.exists(mp3)) {
					pasos.add(programa("mpg123", "-q", "--mono", "-r", "44100", "-n", Integer.toString(SEGUNDOS * 44100 / 1152), "-w", "-", mp3.toString()));
					pasos.add(programa("oggenc", "-Q", "--ignorelength", "-b", "56", "-o", sonido.toString(), "-"));
				} else {
					pasos.add(programa("oggenc", "-Q", "--downmix", "--resample", "44100", "-b", "56", "-o", sonido.toString(), wav.toString()));
				}
				List<Process> hechos = ProcessBuilder.startPipeline(pasos);
				for (Process p : hechos) {
					if (!p.waitFor(120, TimeUnit.SECONDS)) {
						hechos.forEach(Process::destroyForcibly);
						throw new IOException("La conversión tarda demasiado");
					}
				}
				if (hechos.getLast().exitValue() != 0 || Files.size(sonido) < 1000) {
					throw new IOException("La conversión ha terminado con el código " + hechos.getLast().exitValue());
				}
				empaquetar(cancion, sonido);
			} catch (IOException e) {
				FALLIDAS.add(cancion);
				CalvosCraft.LOG.warn("La canción {} no sonará en Bedrock", cancion, e);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} finally {
				sonido.toFile().delete();
				EN_COLA.remove(cancion);
			}
		});
	}

	private static ProcessBuilder programa(String... orden) {
		return new ProcessBuilder(orden).redirectError(ProcessBuilder.Redirect.DISCARD);
	}

	private static Identifier sonido(UUID cancion) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "musica." + cancion);
	}

	private static void empaquetar(UUID cancion, Path ogg) throws IOException {
		Path nuevo = CARPETA.resolve(cancion + ".nuevo");
		try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(nuevo))) {
			escribir(z, "manifest.json", manifiesto(cancion).toString().getBytes(StandardCharsets.UTF_8));
			escribir(z, "sounds/sound_definitions.json", definicion(cancion).toString().getBytes(StandardCharsets.UTF_8));
			escribir(z, "sounds/calvoscraft/" + cancion + ".ogg", Files.readAllBytes(ogg));
		}
		Files.move(nuevo, paquete(cancion), StandardCopyOption.REPLACE_EXISTING);
	}

	private static void escribir(ZipOutputStream z, String nombre, byte[] datos) throws IOException {
		z.putNextEntry(new ZipEntry(nombre));
		z.write(datos);
		z.closeEntry();
	}

	private static JsonObject manifiesto(UUID cancion) {
		JsonObject cabeza = new JsonObject();
		cabeza.addProperty("name", "CalvosCraft: música");
		cabeza.addProperty("description", "Una canción del servidor");
		cabeza.addProperty("uuid", propio("paquete", cancion));
		cabeza.add("version", version(1, 0, 0));
		cabeza.add("min_engine_version", version(1, 21, 0));
		JsonObject modulo = new JsonObject();
		modulo.addProperty("type", "resources");
		modulo.addProperty("uuid", propio("sonido", cancion));
		modulo.add("version", version(1, 0, 0));
		JsonArray modulos = new JsonArray();
		modulos.add(modulo);
		JsonObject m = new JsonObject();
		m.addProperty("format_version", 2);
		m.add("header", cabeza);
		m.add("modules", modulos);
		return m;
	}

	private static JsonObject definicion(UUID cancion) {
		JsonObject archivo = new JsonObject();
		archivo.addProperty("name", "sounds/calvoscraft/" + cancion);
		archivo.addProperty("stream", true);
		archivo.addProperty("volume", 1);
		archivo.addProperty("load_on_low_memory", true);
		JsonArray archivos = new JsonArray();
		archivos.add(archivo);
		JsonObject d = new JsonObject();
		d.addProperty("category", "record");
		d.addProperty("min_distance", 4);
		d.addProperty("max_distance", 40);
		d.add("sounds", archivos);
		JsonObject todas = new JsonObject();
		todas.add(sonido(cancion).toString(), d);
		JsonObject o = new JsonObject();
		o.addProperty("format_version", "1.20.20");
		o.add("sound_definitions", todas);
		return o;
	}

	private static JsonArray version(int... partes) {
		JsonArray a = new JsonArray();
		for (int p : partes) {
			a.add(p);
		}
		return a;
	}

	/** Siempre el mismo para la misma canción: así el dispositivo del jugador reconoce la que ya tiene. */
	private static String propio(String que, UUID cancion) {
		return UUID.nameUUIDFromBytes(("calvoscraft/" + que + "/" + cancion).getBytes(StandardCharsets.UTF_8)).toString();
	}

	// ---- Que suenen ----

	private static void suena(PostPlayEvent e) {
		MinecraftServer s = e.getLevel().getServer();
		UUID cancion = e.getSoundId();
		if (cancion == null) {
			return;
		}
		s.execute(() -> {
			Path p = paquete(cancion);
			if (Files.exists(p)) {
				try {
					Files.setLastModifiedTime(p, FileTime.fromMillis(System.currentTimeMillis()));
				} catch (IOException x) {
					CalvosCraft.LOG.debug("No se puede cambiar la fecha de {}", p, x);
				}
			} else {
				convertir(s, cancion);
			}
			Holder<SoundEvent> sonido = Holder.direct(SoundEvent.createFixedRangeEvent(sonido(cancion), e.getDistance()));
			Sonando x = new Sonando(cancion, e.getChannel(), e.getLevel().dimension(), e.getPosition(), e.getDistance(), sonido, s.getTickCount(), new HashSet<>());
			SUENAN.add(x);
			repartir(x, e.getLevel());
		});
	}

	/** Se la pone a los de Bedrock que están cerca y se la quita a los que se han ido. */
	private static void repartir(Sonando x, ServerLevel nivel) {
		for (ServerPlayer j : nivel.players()) {
			if (!Bedrock.es(j)) {
				continue;
			}
			double lejos = j.position().distanceTo(x.sitio);
			if (lejos > x.alcance + MARGEN) {
				if (x.oyen.remove(j.getUUID())) {
					callar(j, x);
				}
			} else if (lejos <= x.alcance && x.oyen.add(j.getUUID())) {
				if (reparto.tiene(j.getUUID(), x.cancion)) {
					j.connection.send(new ClientboundSoundPacket(x.sonido, SoundSource.RECORDS, x.sitio.x, x.sitio.y, x.sitio.z, 1, 1, 0));
				} else {
					j.sendSystemMessage(Texto.de("&fEsta canción es nueva. Vuelve a entrar en el servidor para oírla"), true);
				}
			}
		}
		x.oyen.removeIf(id -> nivel.getPlayerByUUID(id) == null);
	}

	/** Bedrock calla a la vez todas las copias de la misma canción: si oye otra, empieza de nuevo. */
	private static void callar(ServerPlayer j, Sonando x) {
		j.connection.send(new ClientboundStopSoundPacket(x.sonido.value().location(), SoundSource.RECORDS));
		SUENAN.stream().filter(o -> o != x && o.cancion.equals(x.cancion)).forEach(o -> o.oyen.remove(j.getUUID()));
	}

	static boolean suenaAhora(UUID cancion) {
		return SUENAN.stream().anyMatch(x -> x.cancion.equals(cancion));
	}

	/** Si suena alguna a esa distancia o menos. */
	public static boolean suenaCerca(ServerLevel nivel, Vec3 sitio, double lejos) {
		return SUENAN.stream().anyMatch(x -> x.mundo == nivel.dimension() && x.sitio.closerThan(sitio, Math.min(lejos, x.alcance)));
	}

	/** El mundo y las coordenadas, o null si no suena. */
	static String dondeSuena(UUID cancion) {
		return SUENAN.stream().filter(x -> x.cancion.equals(cancion)).findFirst()
			.map(x -> x.mundo.identifier() + " " + (int) Math.floor(x.sitio.x) + " " + (int) Math.floor(x.sitio.y) + " " + (int) Math.floor(x.sitio.z)).orElse(null);
	}

	/** En el siguiente repaso de los que suenan se le quita también a Bedrock. */
	static void detener(UUID cancion) {
		SUENAN.stream().filter(x -> x.cancion.equals(cancion)).forEach(x -> x.canal.stopPlaying());
	}

	static void olvidar(UUID cancion) throws IOException {
		Files.deleteIfExists(paquete(cancion));
	}

	public static void tick(MinecraftServer s) {
		if (!cargado) {
			Canciones.cargar(s);
			cargado = true; // En el primer instante de juego: AudioPlayer abre su almacén al terminar de arrancar.
			cargar(s);
		}
		if (s.getTickCount() % 5 == 0) {
			for (Iterator<Sonando> i = SUENAN.iterator(); i.hasNext();) {
				Sonando x = i.next();
				ServerLevel nivel = s.getLevel(x.mundo);
				// Una que no llega a empezar no se da nunca por terminada.
				boolean fin = x.canal.isStopped() || !x.canal.isInitialized() && s.getTickCount() - x.desde > 600;
				if (fin) {
					i.remove();
				}
				if (nivel == null) {
					continue;
				}
				if (fin) {
					x.oyen.stream().map(nivel::getPlayerByUUID).forEach(j -> {
						if (j instanceof ServerPlayer p) {
							callar(p, x);
						}
					});
				} else {
					repartir(x, nivel);
				}
			}
		}
		if (reparto != null && s.getTickCount() % 600 == 0) {
			repasar(s);
		}
	}

	/** Prepara las últimas que se han subido, también con /audioplayer, y elimina las que ya no existen. */
	private static void repasar(MinecraftServer s) {
		porFecha().limit(CUANTAS).forEach(m -> convertir(s, m.getAudioId()));
		Set<UUID> hay = new HashSet<>();
		AudioPlayerApi.instance().getAllMetadata().forEach(m -> hay.add(m.getAudioId()));
		if (hay.isEmpty()) {
			return;
		}
		TALLER.execute(() -> {
			if (!Files.isDirectory(CARPETA)) {
				return;
			}
			try (Stream<Path> l = Files.list(CARPETA)) {
				int van = 0;
				for (Path p : l.filter(q -> q.toString().endsWith(".mcpack")).sorted(Comparator.comparingLong(Musica::fecha).reversed()).toList()) {
					// Las más antiguas se quitan: si vuelven a sonar, se convierten otra vez.
					if (++van > GUARDADAS || !hay.contains(UUID.fromString(p.getFileName().toString().replace(".mcpack", "")))) {
						Files.delete(p);
					}
				}
			} catch (IOException e) {
				CalvosCraft.LOG.warn("No se pueden repasar las canciones de Bedrock", e);
			}
		});
	}
}
