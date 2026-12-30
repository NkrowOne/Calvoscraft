package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Administracion.orden;
import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.deJugador;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import de.maxhenkel.audioplayer.api.AudioPlayerApi;
import de.maxhenkel.audioplayer.api.data.AudioFileMetadata;
import de.maxhenkel.audioplayer.audioloader.AudioStorageManager;
import de.maxhenkel.audioplayer.audioloader.Metadata;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Quién puede subir canciones y cuántas, y cómo se retira una: /admin musica. */
final class Canciones {
	/** Por jugador. Los administradores no tienen límite. */
	static final int PROPIAS = 10;
	/** Lo que pueden ocupar en el disco todas juntas. */
	private static final long TOTAL = 1_000_000_000L;
	private static final int ANCHO = 150, POR_PAGINA = 12;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static final class Datos {
		/** Quien sube un archivo que ya había subido otro: AudioPlayer guarda uno solo, a nombre del primero. */
		final Map<UUID, Set<UUID>> compartidas = new HashMap<>();
		/** Las huellas de las que ha retirado un administrador: no se pueden volver a subir. */
		final Set<String> retiradas = new HashSet<>();
		final Set<UUID> vetados = new HashSet<>();
		boolean cerradas;
	}

	private static Datos datos = new Datos();
	private static Path archivo;

	private Canciones() {
	}

	static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/musica.json");
		datos = new Datos();
		try {
			if (Files.exists(archivo)) {
				Datos d = GSON.fromJson(Files.readString(archivo), Datos.class);
				if (d != null && d.compartidas != null && d.retiradas != null && d.vetados != null) {
					datos = d;
				}
			}
		} catch (IOException | RuntimeException e) {
			// Sin saber qué se ha retirado ni a quién se ha vetado, las subidas esperan a que un administrador las abra.
			datos.cerradas = true;
			CalvosCraft.LOG.error("No se ha podido leer musica.json: las subidas quedan cerradas", e);
		}
	}

	private static void guardar() {
		try {
			Archivos.escribir(archivo, GSON.toJson(datos));
		} catch (IOException e) {
			CalvosCraft.LOG.error("No se ha podido guardar musica.json", e);
		}
	}

	// ---- Límites ----

	/** Por qué no puede subir otra, o null si puede. */
	static String impide(ServerPlayer j) {
		if (Administracion.puede(j)) {
			return null;
		}
		return datos.cerradas ? "Ahora mismo no se pueden subir canciones."
			: datos.vetados.contains(j.getUUID()) ? "La administración te ha retirado el permiso para subir canciones."
			: Musica.de(j.getUUID()).size() >= PROPIAS ? "Ya tienes " + PROPIAS + " canciones, que es el máximo. Elimina una para subir otra."
			: ocupan() >= TOTAL ? "El servidor no admite más canciones por ahora." : null;
	}

	static boolean retirada(String huella) {
		return datos.retiradas.contains(huella);
	}

	static boolean compartida(UUID cancion, UUID jugador) {
		return datos.compartidas.getOrDefault(cancion, Set.of()).contains(jugador);
	}

	/** El archivo ya lo había subido otro: ahora es también suya. */
	static void compartir(UUID cancion, UUID jugador) {
		datos.compartidas.computeIfAbsent(cancion, x -> new HashSet<>()).add(jugador);
		guardar();
	}

	private static long pesa(UUID cancion) {
		try {
			return Files.size(AudioStorageManager.instance().getExistingSoundFile(cancion));
		} catch (IOException e) {
			return 0;
		}
	}

	private static long ocupan() {
		return AudioPlayerApi.instance().getAllMetadata().stream().mapToLong(m -> pesa(m.getAudioId())).sum();
	}

	private static String megas(long bytes) {
		return String.format(Locale.of("es"), "%.1f MB", bytes / 1e6);
	}

	// ---- Eliminar ----

	/** El propio jugador deja de tenerla. Si también es de otro, el archivo se queda. */
	static void quitar(AudioFileMetadata m, UUID jugador) {
		UUID id = m.getAudioId();
		Set<UUID> otros = datos.compartidas.getOrDefault(id, new HashSet<>());
		if (!otros.remove(jugador)) {
			if (otros.isEmpty()) {
				borrar(id);
				return;
			}
			UUID hereda = otros.iterator().next();
			otros.remove(hereda);
			AudioStorageManager.metadataManager().modifyMetadataIfExists(id, x -> x.setOwner(new Metadata.Owner(hereda, Parcelas.nombre(hereda))));
		}
		if (otros.isEmpty()) {
			datos.compartidas.remove(id);
		}
		guardar();
	}

	/** Deja de sonar en el momento y los discos que la llevan se quedan sin sonido. */
	private static void borrar(UUID id) {
		Musica.detener(id);
		AudioStorageManager a = AudioStorageManager.instance();
		a.getFileMetadataManager().getMetadata().remove(id);
		a.getFileMetadataManager().saveAsync();
		AudioPlayerApi.instance().invalidateCachedAudio(id);
		try {
			Files.deleteIfExists(a.getSoundFile(id, "mp3"));
			Files.deleteIfExists(a.getSoundFile(id, "wav"));
			Musica.olvidar(id);
		} catch (IOException e) {
			CalvosCraft.LOG.error("No se ha podido eliminar la canción {}", id, e);
		}
		datos.compartidas.remove(id);
		guardar();
	}

	// ---- Administración ----

	private static AudioFileMetadata cual(ServerPlayer j, String id) {
		try {
			UUID u = UUID.fromString(id);
			AudioFileMetadata m = Musica.esDelServidor(u) ? null : AudioPlayerApi.instance().getAudioFileMetadata(u).orElse(null);
			if (m != null) {
				return m;
			}
		} catch (IllegalArgumentException e) {
			// Se trata igual que una que ya no existe.
		}
		lista(j, 1, "&fEsa canción ya no está.");
		return null;
	}

	private static String dueno(AudioFileMetadata m) {
		return m.getOwner() == null ? null : m.getOwner().getName();
	}

	/** Primero las que suenan en este momento y después las últimas que se han subido. */
	static void lista(ServerPlayer j, int pagina, String aviso) {
		List<AudioFileMetadata> todas = Musica.porFecha().filter(m -> !Musica.esDelServidor(m.getAudioId()))
			.sorted(Comparator.comparing((AudioFileMetadata m) -> !Musica.suenaAhora(m.getAudioId()))).toList();
		int paginas = Math.max(1, (todas.size() + POR_PAGINA - 1) / POR_PAGINA), esta = Math.clamp(pagina, 1, paginas);
		List<ActionButton> botones = new ArrayList<>();
		todas.stream().skip((esta - 1L) * POR_PAGINA).limit(POR_PAGINA).forEach(m -> {
			String de = dueno(m), ayuda = (Musica.suenaAhora(m.getAudioId()) ? "&aSuena ahora · " : "&7") + (de == null ? "Sin dueño" : de);
			String abrir = "/admin musica cancion " + m.getAudioId();
			botones.add(de == null ? boton("music_disc_cat", Musica.nombre(m), ayuda, ANCHO, orden(abrir)) : deJugador(de, Musica.nombre(m), ayuda, ANCHO, orden(abrir)));
		});
		if (esta > 1) {
			botones.add(Ventanas.con(boton("Anterior", null, ANCHO, orden("/admin musica " + (esta - 1))), "anterior"));
		}
		if (esta < paginas) {
			botones.add(Ventanas.con(boton("Siguiente", null, ANCHO, orden("/admin musica " + (esta + 1))), "siguiente"));
		}
		botones.add(
			datos.cerradas ? boton("note_block", "Permitir subidas", "&7Todos podrán subir canciones", ANCHO, orden("/admin musica abrir"))
				: boton("barrier", "&cCerrar las subidas", "&7Solo subirán administradores", ANCHO, orden("/admin musica cerrar"))
		);
		String cuerpo = (todas.isEmpty() ? "&fNingún jugador ha subido canciones todavía." : "&fHay " + todas.size() + (todas.size() == 1 ? " canción" : " canciones") + " de los jugadores. Elige una para ver quién la ha subido o retirarla.")
			+ "\n&7Entre todas, con las del servidor, ocupan " + megas(ocupan()) + " de 1 GB.";
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&lCanciones de los jugadores"), paginas > 1 ? "v=1;pagina=" + esta + "/" + paginas + ";cuantos=" + todas.size() + " canciones" : "v=1"), true, DialogAction.CLOSE,
			Administracion.cuerpo(aviso, Ventanas.texto(cuerpo)), List.of(), botones, boton("Volver", null, 100, orden("/admin servidor")), 2
		);
	}

	static void ficha(ServerPlayer j, String id, String aviso) {
		AudioFileMetadata m = cual(j, id);
		if (m == null) {
			return;
		}
		String de = dueno(m), sitio = Musica.dondeSuena(m.getAudioId());
		List<ActionButton> botones = new ArrayList<>();
		botones.add(boton("music_disc_cat", "Grabar en un disco", "&7Sujeta uno en la mano para escucharla", ANCHO, orden("/musica grabar " + id)));
		if (sitio != null) {
			botones.add(boton("ender_pearl", "Ir a donde suena", null, ANCHO, orden("/execute in " + sitio.substring(0, sitio.indexOf(' ')) + " run tp @s " + sitio.substring(sitio.indexOf(' ') + 1))));
		}
		botones.add(boton("barrier", "&cRetirar la canción", "&7No se podrá volver a subir", ANCHO, orden("/admin musica retirar " + id)));
		if (de != null) {
			boolean vetado = datos.vetados.contains(m.getOwner().getUUID());
			botones.add(boton(vetado ? "note_block" : "iron_door", vetado ? "Devolver el permiso" : "&cQuitar el permiso", "&7" + de + (vetado ? " podrá subir canciones" : " no podrá subir más"), ANCHO, orden("/admin musica " + (vetado ? "permitir " : "vetar ") + id)));
		}
		String cuerpo = "&fLa ha subido &e" + (de == null ? "un jugador desconocido" : de) + (m.getCreated() == null ? "" : " &f" + Administradores.hace(m.getCreated())) + ". Ocupa " + megas(pesa(m.getAudioId())) + "."
			+ (sitio == null ? "" : "\n&aSuena ahora en " + sitio.substring(sitio.indexOf(' ') + 1));
		Administracion.ventana(j, Musica.nombre(m), Administracion.con(aviso, cuerpo), List.of(), botones, "/admin musica", 2);
	}

	static void retirar(ServerPlayer j, String id, boolean seguro) {
		AudioFileMetadata m = cual(j, id);
		if (m == null) {
			return;
		}
		if (!seguro) {
			Administracion.confirmar(
				j, "¿Retirar «" + Musica.nombre(m) + "»?", "&fDejará de sonar en este momento, y los discos que la llevan se quedarán sin sonido. &cNo se puede deshacer.", "Conservarla", "&cRetirar",
				"/admin musica retirar " + id + " confirmar", "/admin musica cancion " + id
			);
			return;
		}
		String que = Musica.nombre(m), de = dueno(m);
		if (m.getSha256() != null) {
			datos.retiradas.add(m.getSha256());
		}
		borrar(m.getAudioId());
		Administradores.apuntar(j, "Retira la canción «" + que + "»" + (de == null ? "" : " de " + de));
		lista(j, 1, "&aHas retirado «" + que + "».");
	}

	static void vetar(ServerPlayer j, String id, boolean si) {
		AudioFileMetadata m = cual(j, id);
		if (m == null || m.getOwner() == null) {
			return;
		}
		if (si) {
			datos.vetados.add(m.getOwner().getUUID());
		} else {
			datos.vetados.remove(m.getOwner().getUUID());
		}
		guardar();
		Administradores.apuntar(j, (si ? "Quita a " : "Devuelve a ") + dueno(m) + " el permiso para subir canciones");
		ficha(j, id, si ? "&a" + dueno(m) + " ya no puede subir canciones." : "&a" + dueno(m) + " puede volver a subir canciones.");
	}

	static void cerrar(ServerPlayer j, boolean si) {
		datos.cerradas = si;
		guardar();
		Administradores.apuntar(j, si ? "Cierra las subidas de canciones" : "Permite las subidas de canciones");
		lista(j, 1, si ? "&aSolo los administradores pueden subir canciones." : "&aTodos pueden volver a subir canciones.");
	}
}
