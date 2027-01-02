package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.texto;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.maxhenkel.audioplayer.api.AudioPlayerApi;
import de.maxhenkel.audioplayer.api.data.AudioData;
import de.maxhenkel.audioplayer.api.data.AudioFileMetadata;
import de.maxhenkel.audioplayer.api.importer.AudioImportInfo;
import de.maxhenkel.audioplayer.api.importer.AudioImporter;
import de.maxhenkel.audioplayer.api.importer.ImportedAudio;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.InstrumentItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.SkullBlock;

/** Las ventanas de /musica: grabar una canción del servidor o propia en un disco, y subir las propias. */
public final class MenuMusica {
	private static final int ANCHO = 230, MEDIO = 150;
	private static final int POR_PAGINA = 12;
	private static final String[] DISCOS = {"music_disc_cat", "music_disc_blocks", "music_disc_otherside", "music_disc_far", "music_disc_mall", "music_disc_chirp"};
	/** Donde se deja el archivo. Se cambia solo para las pruebas. */
	private static final String FILEBIN = System.getProperty("calvoscraft.filebin", "https://filebin.net/");
	/** Sin letras ni números que se confundan: en Bedrock hay que escribirlo a mano en el navegador. */
	private static final String LETRAS = "abcdefghjkmnpqrstuvwxyz23456789";
	private static final SecureRandom AZAR = new SecureRandom();
	/** La carpeta de Filebin de cada uno: la misma hasta que sube algo, por si cierra la ventana. */
	private static final Map<UUID, String> SITIOS = new HashMap<>();
	private static final Set<UUID> SUBIENDO = new HashSet<>();

	private MenuMusica() {
	}

	/** Si AudioPlayer sabe reproducir algo desde este objeto. */
	private static boolean sirve(ItemStack i) {
		return i.has(DataComponents.JUKEBOX_PLAYABLE) || i.getItem() instanceof InstrumentItem || i.getItem() instanceof BlockItem b && b.getBlock() instanceof SkullBlock;
	}

	private static ItemStack enMano(ServerPlayer j) {
		return j.getItemInHand(InteractionHand.MAIN_HAND);
	}

	private static String indicacion(ServerPlayer j) {
		if (sirve(enMano(j))) {
			return "&aElige la canción que quieres grabar en el objeto de tu mano.";
		}
		return Obra.activa(j) ? "&fElige una canción y recibirás un disco con ella. Colócalo en un tocadiscos." : "&fPara grabar una canción, sujeta un disco de música, un cuerno de cabra o una cabeza.";
	}

	private static String quienOye(ServerPlayer j) {
		return Bedrock.es(j) ? "Las canciones nuevas se oyen en Bedrock a partir de la siguiente vez que entres."
			: Modpack.de(j) == Modpack.Estado.NO ? "Para oírlas necesitas el CalvosCraft Launcher. En Bedrock se oyen sin instalar nada."
			: "La oye quien esté a menos de 40 bloques, también en Bedrock.";
	}

	private static ActionButton cancion(AudioFileMetadata m, int n, int ancho) {
		return boton(DISCOS[Math.floorMod(n, DISCOS.length)], "&e" + Musica.nombre(m), "&7Grabar en un disco", ancho, orden("/musica grabar " + m.getAudioId()));
	}

	static void abrir(ServerPlayer j) {
		if (Necesita.antes(j, Necesita.Experiencia.MUSICA, "/musica")) {
			return;
		}
		List<ActionButton> botones = new ArrayList<>();
		int n = 0;
		for (AudioFileMetadata m : Musica.delServidor()) {
			botones.add(cancion(m, n++, MEDIO));
		}
		int mias = Musica.de(j.getUUID()).size();
		if (mias > 0) {
			botones.add(boton("jukebox", "&aMis canciones", "&7Has subido " + mias, MEDIO, orden("/musica mias")));
		}
		botones.add(boton("note_block", "&aSubir una canción", "&7Un archivo MP3 o WAV", MEDIO, orden("/musica subir")));
		if (AudioPlayerApi.instance().getAudioData(enMano(j)).isPresent()) {
			botones.add(boton("barrier", "&cBorrar la grabación", "&7Del objeto que llevas en la mano", MEDIO, orden("/musica borrar")));
		}
		Ventanas.abrir(
			j, "&e&lMúsica", true, DialogAction.CLOSE, List.of(texto(indicacion(j) + "\n&7" + quienOye(j))), List.of(), botones, boton("Cerrar", null, 100, null), 2
		);
	}

	static void mias(ServerPlayer j, int pagina) {
		List<AudioFileMetadata> l = Musica.de(j.getUUID());
		int paginas = Math.max(1, (l.size() + POR_PAGINA - 1) / POR_PAGINA), p = Math.clamp(pagina, 1, paginas);
		List<ActionButton> botones = new ArrayList<>();
		for (int i = (p - 1) * POR_PAGINA; i < Math.min(l.size(), p * POR_PAGINA); i++) {
			botones.add(cancion(l.get(i), i, MEDIO));
		}
		if (p > 1) {
			botones.add(Ventanas.con(boton("&fAnterior", null, MEDIO, orden("/musica mias " + (p - 1))), "anterior"));
		}
		if (p < paginas) {
			botones.add(Ventanas.con(boton("&fSiguiente", null, MEDIO, orden("/musica mias " + (p + 1))), "siguiente"));
		}
		if (!l.isEmpty()) {
			botones.add(boton("barrier", "&cEliminar una canción", "&7Tienes " + l.size() + (Administracion.puede(j) ? "" : " de " + Canciones.PROPIAS), MEDIO, orden("/musica eliminar")));
		} else {
			botones.add(boton("note_block", "&aSubir una canción", "&7Un archivo MP3 o WAV", ANCHO, orden("/musica subir")));
		}
		Ventanas.abrir(
			j, "&e&lMis canciones", true, DialogAction.CLOSE, List.of(texto(l.isEmpty() ? "&fTodavía no has subido ninguna canción." : indicacion(j) + "\n&7" + quienOye(j))), List.of(), botones,
			boton("Volver", null, 100, orden("/musica")), l.isEmpty() ? 1 : 2
		);
	}

	// ---- Eliminar ----

	static void eliminar(ServerPlayer j) {
		List<AudioFileMetadata> l = Musica.de(j.getUUID());
		if (l.isEmpty()) {
			mias(j, 1);
			return;
		}
		// Un administrador puede tener más: las siguientes salen al eliminar estas.
		List<ActionButton> botones = l.stream().limit(20).map(m -> boton("barrier", "&c" + Musica.nombre(m), null, MEDIO, orden("/musica eliminar " + m.getAudioId()))).toList();
		Ventanas.abrir(
			j, "&e&lEliminar una canción", true, DialogAction.CLOSE, List.of(texto("&fElige la canción que quieres eliminar.")), List.of(), botones, boton("Volver", null, 100, orden("/musica mias")), 2
		);
	}

	static void eliminar(ServerPlayer j, String cual, boolean seguro) {
		AudioFileMetadata m = Musica.de(j.getUUID()).stream().filter(x -> x.getAudioId().toString().equals(cual)).findFirst().orElse(null);
		if (m == null) {
			j.sendSystemMessage(Texto.aviso("&cEsa canción ya no está disponible. ").append(Texto.boton("&e[Elegir otra]", "/musica", "&7Abre la música")));
			return;
		}
		String que = Musica.nombre(m);
		if (!seguro) {
			Ventanas.abrir(
				j, "&l¿Seguro que quieres eliminarla?", true, DialogAction.CLOSE, List.of(texto("&fVas a eliminar &e«" + que + "»&f. Sus discos quedarán sin sonido. &cNo se puede deshacer.")), List.of(),
				List.of(boton("No, conservarla", null, MEDIO, orden("/musica mias")), boton("&cSí, eliminarla", null, MEDIO, orden("/musica eliminar " + cual + " confirmar"))), null, 2
			);
			return;
		}
		Canciones.quitar(m, j.getUUID());
		j.sendSystemMessage(Texto.aviso("&aHas eliminado ").append(Component.literal("«" + que + "»").withStyle(ChatFormatting.YELLOW)));
		mias(j, 1);
	}

	// ---- Grabar ----

	static void grabar(ServerPlayer j, String cual) {
		UUID id;
		try {
			id = UUID.fromString(cual);
		} catch (IllegalArgumentException e) {
			abrir(j);
			return;
		}
		AudioFileMetadata m = AudioPlayerApi.instance().getAudioFileMetadata(id).orElse(null);
		if (m == null || !Musica.esDelServidor(id) && !Musica.esDe(m, j.getUUID()) && !Administracion.puede(j)) {
			j.sendSystemMessage(Texto.aviso("&cEsa canción ya no está disponible. ").append(Texto.boton("&e[Elegir otra]", "/musica", "&7Abre la música")));
			return;
		}
		ItemStack i = enMano(j);
		boolean nuevo = !sirve(i) && Obra.activa(j);
		if (nuevo) {
			i = new ItemStack(Items.MUSIC_DISC_CAT);
		} else if (!sirve(i)) {
			j.sendSystemMessage(Texto.aviso("&fSujeta en la mano un disco de música, un cuerno de cabra o una cabeza y elige de nuevo la canción."));
			return;
		}
		AudioPlayerApi.instance().createAudioData(m).saveToItem(i, Component.literal(Musica.nombre(m)));
		if (nuevo && !j.getInventory().add(i)) {
			j.sendSystemMessage(Texto.aviso("&fNo tienes sitio en el inventario para el disco."));
			return;
		}
		j.inventoryMenu.broadcastChanges();
		Musica.convertir(j.level().getServer(), id);
		j.sendSystemMessage(Texto.aviso("&aHas grabado ").append(Component.literal("«" + Musica.nombre(m) + "»").withStyle(ChatFormatting.YELLOW)).append(Texto.de(
			i.has(DataComponents.JUKEBOX_PLAYABLE) ? "&f. Coloca el disco en un tocadiscos para oírla." : i.getItem() instanceof InstrumentItem ? "&f. Toca el cuerno para oírla." : "&f. Coloca la cabeza sobre un bloque musical y tócalo para oírla."
		)));
	}

	static void borrar(ServerPlayer j, boolean seguro) {
		ItemStack i = enMano(j);
		if (AudioPlayerApi.instance().getAudioData(i).isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&fEl objeto de tu mano no tiene ninguna canción grabada."));
			return;
		}
		if (!seguro) {
			Administracion.confirmar(j, "¿Seguro que quieres borrar la grabación?", "&fEl objeto de tu mano dejará de sonar. Podrás grabar otra canción.", "No, conservarla", "&cSí, borrarla", "/musica borrar confirmar", "/musica");
			return;
		}
		AudioData.clear(j.level().getServer(), i);
		j.inventoryMenu.broadcastChanges();
		j.sendSystemMessage(Texto.aviso("&aHas borrado la grabación. &fPuedes grabar otra con &e/musica"));
	}

	// ---- Subir ----

	private static boolean puede(ServerPlayer j) {
		String pega = Canciones.impide(j);
		if (pega != null) {
			j.sendSystemMessage(Texto.aviso("&c" + pega));
		}
		return pega == null;
	}

	static void subir(ServerPlayer j) {
		if (!puede(j)) {
			return;
		}
		String sitio = SITIOS.computeIfAbsent(j.getUUID(), x -> {
			StringBuilder s = new StringBuilder("calvos-");
			for (int i = 0; i < 7; i++) {
				s.append(LETRAS.charAt(AZAR.nextInt(LETRAS.length())));
			}
			return s.toString();
		});
		String web = FILEBIN + sitio;
		long megas = AudioPlayerApi.instance().getMaxUploadSize() / 1_000_000;
		Ventanas.abrir(
			j, "&e&lSubir una canción", true, DialogAction.NONE,
			List.of(texto(
				"&e1. &fAbre esta página en el navegador:\n&b" + web.replaceFirst("^https?://", "") + "\n&e2. &fSube tu archivo MP3 o WAV, de hasta " + megas + " MB y 5 minutos.\n"
					+ "&e3. &fVuelve al juego y pulsa «Ya la he subido».\n&7Usa solo música que tengas permiso para compartir."
			)),
			List.of(),
			List.of(
				boton("spyglass", "&bAbrir la página", "&7Abre tu navegador", MEDIO, new StaticAction(new ClickEvent.OpenUrl(URI.create(web)))),
				Ventanas.principal(boton("note_block", "&a&lYa la he subido", "&7La canción se añade a las tuyas", MEDIO, orden("/musica subida")))
			),
			boton("Volver", null, 100, orden("/musica")), 2
		);
	}

	static void subida(ServerPlayer j) {
		if (!puede(j)) {
			return;
		}
		UUID quien = j.getUUID();
		String sitio = SITIOS.get(quien);
		if (sitio == null) {
			subir(j);
			return;
		}
		if (!SUBIENDO.add(quien)) {
			j.sendSystemMessage(Texto.aviso("&fTu canción se está añadiendo. Espera un momento."));
			return;
		}
		j.sendSystemMessage(Texto.aviso("&fAñadiendo tu canción..."));
		Consumer<Runnable> luego = Camino.luego(j);
		AudioPlayerApi.instance().importAudio(new DeFilebin(URI.create(FILEBIN + sitio)), j, false).whenComplete((audio, fallo) -> {
			SUBIENDO.remove(quien);
			ServerPlayer ahora = CalvosCraft.servidor().getPlayerList().getPlayer(quien);
			if (fallo == null) {
				SITIOS.remove(quien);
				UUID id = audio.getAudioId();
				if (!Musica.esDelServidor(id) && AudioPlayerApi.instance().getAudioFileMetadata(id).filter(m -> !Musica.esDe(m, quien)).isPresent()) {
					Canciones.compartir(id, quien);
				}
				Musica.convertir(CalvosCraft.servidor(), id);
			}
			if (ahora == null) {
				return;
			}
			if (fallo != null) {
				ahora.sendSystemMessage(Texto.aviso(fallo instanceof Retirada ? "&cLa administración ha retirado esa canción y no se puede volver a subir." : fallo instanceof Vacio
					? "&cNo se ha encontrado ninguna canción en la página. &fComprueba que el archivo se ha subido y que es MP3 o WAV."
					: "&cNo se ha podido añadir la canción. &fComprueba que es un archivo MP3 o WAV, de hasta 10 MB y 5 minutos."));
				return;
			}
			ahora.sendSystemMessage(Texto.aviso("&aTu canción ya está en &e/musica mias"));
			CalvosCraft.servidor().execute(() -> {
				if (!ahora.hasDisconnected() && !Formularios.ocupado(ahora)) {
					luego.accept(() -> mias(ahora, 1));
				}
			});
		});
	}

	public static void salir(UUID id) {
		SITIOS.remove(id);
	}

	private static final class Vacio extends IOException {
	}

	private static final class Retirada extends IOException {
	}

	/** Como el de AudioPlayer, pero con una dirección corta: la suya lleva 36 letras y números, que en un móvil habría que escribir a mano. */
	private static final class DeFilebin implements AudioImporter {
		private final URI carpeta;
		private URI archivo;

		DeFilebin(URI carpeta) {
			this.carpeta = carpeta;
		}

		private static HttpRequest.Builder peticion(URI a) {
			return HttpRequest.newBuilder(a).timeout(Duration.ofSeconds(60)).header("Accept", "application/json").header("User-Agent", "AudioPlayer/curl");
		}

		private static HttpClient cliente() {
			return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
		}

		@Override
		public AudioImportInfo onPreprocess(ServerPlayer j) throws Exception {
			try (HttpClient http = cliente()) {
				HttpResponse<String> r = http.send(peticion(this.carpeta).build(), HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() == 404) {
					throw new Vacio();
				}
				if (r.statusCode() != 200) {
					throw new IOException("Filebin ha contestado " + r.statusCode());
				}
				JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
				if (o.has("files") && o.get("files").isJsonArray()) {
					for (JsonElement e : o.getAsJsonArray("files")) {
						JsonObject f = e.getAsJsonObject();
						String nombre = f.get("filename").getAsString();
						if (!nombre.toLowerCase().endsWith(".mp3") && !nombre.toLowerCase().endsWith(".wav") && !f.get("content-type").getAsString().startsWith("audio/")) {
							continue;
						}
						if (f.get("bytes").getAsLong() > AudioPlayerApi.instance().getMaxUploadSize()) {
							throw new IOException("El archivo es demasiado grande");
						}
						this.archivo = URI.create(this.carpeta + "/" + URLEncoder.encode(nombre, StandardCharsets.UTF_8).replace("+", "%20"));
						return new AudioImportInfo(nombre);
					}
				}
				throw new Vacio();
			}
		}

		@Override
		public byte[] onProcess(ServerPlayer j) throws Exception {
			int tope = (int) AudioPlayerApi.instance().getMaxUploadSize();
			try (HttpClient http = cliente()) {
				HttpResponse<InputStream> r = http.send(peticion(this.archivo).build(), HttpResponse.BodyHandlers.ofInputStream());
				try (InputStream e = r.body()) {
					byte[] datos = e.readNBytes(tope + 1);
					if (r.statusCode() != 200 || datos.length > tope) {
						throw new IOException("Filebin ha contestado " + r.statusCode() + " con " + datos.length + " bytes");
					}
					if (Canciones.retirada(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos)))) {
						throw new Retirada();
					}
					return datos;
				}
			}
		}

		/** Ya no hace falta allí. */
		@Override
		public void onPostprocess(ServerPlayer j, ImportedAudio audio) {
			try (HttpClient http = cliente()) {
				http.send(peticion(this.carpeta).DELETE().build(), HttpResponse.BodyHandlers.discarding());
			} catch (IOException e) {
				CalvosCraft.LOG.debug("No se ha podido eliminar {}", this.carpeta, e);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}

		@Override
		public String getHandlerName() {
			return "filebin";
		}
	}
}
