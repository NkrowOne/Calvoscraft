package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.Modpack;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Qué ha cambiado en cada actualización, de la más reciente a la más antigua: {@code /novedades} o la tecla F1. Los textos están en calvoscraft/novedades.json.
 * Una actualización sin fecha en ese archivo toma la del primer arranque con ella, que es el día en que se publica.
 */
public final class Novedades {
	private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
	private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.of("es", "ES"));

	/** @param solo «java» o «bedrock» si no es para todos; si no, null */
	private record Cambio(String texto, String solo) {
	}

	private record Apartado(String icono, String dibujo, String titulo, String solo, List<Cambio> cambios) {
	}

	/** @param version el número que se enseña, «2.0»; las anteriores a la 2.0 no llevan, y es null */
	private record Actualizacion(String id, String version, LocalDate fecha, String resumen, List<Apartado> apartados) {
	}

	private static List<Actualizacion> todas = List.of();

	private Novedades() {
	}

	public static void cargar(MinecraftServer s) {
		Path archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/novedades.json");
		JsonObject publicadas = new JsonObject();
		try {
			if (Files.exists(archivo)) {
				publicadas = JsonParser.parseString(Files.readString(archivo)).getAsJsonObject();
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se pueden leer las fechas de las novedades", e);
		}
		boolean nueva = false;
		List<Actualizacion> l = new ArrayList<>();
		for (JsonElement x : leer().getAsJsonArray("actualizaciones")) {
			JsonObject o = x.getAsJsonObject();
			String id = o.get("id").getAsString();
			if (!o.has("fecha") && !publicadas.has(id)) {
				publicadas.addProperty(id, LocalDate.now(MADRID).toString());
				nueva = true;
			}
			List<Apartado> apartados = new ArrayList<>();
			for (JsonElement y : o.getAsJsonArray("apartados")) {
				JsonObject a = y.getAsJsonObject();
				List<Cambio> cambios = new ArrayList<>();
				for (JsonElement c : a.getAsJsonArray("cambios")) {
					cambios.add(c.isJsonObject() ? new Cambio(c.getAsJsonObject().get("texto").getAsString(), solo(c.getAsJsonObject())) : new Cambio(c.getAsString(), null));
				}
				apartados.add(new Apartado(a.get("icono").getAsString(), a.has("dibujo") ? a.get("dibujo").getAsString() : null, a.get("titulo").getAsString(), solo(a), cambios));
			}
			l.add(new Actualizacion(id, o.has("version") ? o.get("version").getAsString() : null, LocalDate.parse((o.has("fecha") ? o.get("fecha") : publicadas.get(id)).getAsString()), o.has("resumen") ? o.get("resumen").getAsString() : null, apartados));
		}
		todas = l;
		if (nueva) {
			try {
				Archivos.escribir(archivo, publicadas.toString());
			} catch (IOException e) {
				CalvosCraft.LOG.warn("No se pueden guardar las fechas de las novedades", e);
			}
		}
	}

	private static JsonObject leer() {
		try (var e = new InputStreamReader(Objects.requireNonNull(Novedades.class.getResourceAsStream("/calvoscraft/novedades.json")), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(e).getAsJsonObject();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** La de la última actualización: cambia con cada una. Vacía mientras el servidor arranca. */
	public static String id() {
		return todas.isEmpty() ? "" : todas.getFirst().id;
	}

	/** La última actualización, como está en novedades.json y con su fecha. */
	static JsonObject ultima() {
		JsonObject o = leer().getAsJsonArray("actualizaciones").get(0).getAsJsonObject();
		o.addProperty("fecha", todas.getFirst().fecha.toString());
		return o;
	}

	private static String solo(JsonObject o) {
		return o.has("solo") ? o.get("solo").getAsString() : null;
	}

	/** Al entrar, una sola vez con cada actualización y si no las ha abierto antes. @return si lo ha dicho */
	static boolean avisar(ServerPlayer j) {
		if (todas.isEmpty() || todas.getFirst().resumen == null || todas.getFirst().id.equals(Parcelas.cuenta(j.getUUID()).novedades)) {
			return false;
		}
		conocer(j);
		MutableComponent linea = Texto.destacado("novedades", "&f&lNovedades&f: " + todas.getFirst().resumen + ". ");
		if (Bedrock.es(j)) {
			linea.append(Texto.boton("&a[Ver todas]", "/novedades", "&7/novedades"));
		} else if (Modpack.de(j) == Modpack.Estado.AL_DIA) {
			// La tecla que tenga puesta en Controles; de serie, F1.
			linea.append(Texto.de("Pulsa ")).append(Component.keybind("key.calvoscraft.novedades").withStyle(ChatFormatting.YELLOW)).append(Texto.de(" para verlas todas."));
		} else {
			linea.append(Texto.boton("&a[Ver todas]", "/novedades", "&7/novedades"));
		}
		j.sendSystemMessage(linea);
		return true;
	}

	/** Ya sabe lo que trae la última. A quien acaba de llegar no se le cuentan: para esa persona todo es nuevo. */
	static void conocer(ServerPlayer j) {
		if (!todas.isEmpty() && !todas.getFirst().id.equals(Parcelas.cuenta(j.getUUID()).novedades)) {
			Parcelas.cambiar(j.getUUID(), c -> c.novedades = todas.getFirst().id);
		}
	}

	/** @param cual 1 es la más reciente */
	static void abrir(ServerPlayer j, int cual) {
		if (todas.isEmpty()) {
			return;
		}
		conocer(j);
		int n = Math.clamp(cual, 1, todas.size());
		Actualizacion a = todas.get(n - 1);
		String juega = Bedrock.es(j) ? "bedrock" : "java";
		List<DialogBody> cuerpo = new ArrayList<>();
		cuerpo.add(Ventanas.texto((n == 1 ? "&fÚltima actualización: &e" : "&fActualización del &e") + DIA.format(a.fecha)));
		for (Apartado p : a.apartados) {
			List<String> cambios = p.cambios.stream().filter(c -> c.solo == null || c.solo.equals(juega)).map(Cambio::texto).toList();
			if ((p.solo == null || p.solo.equals(juega)) && !cambios.isEmpty()) {
				cuerpo.add(apartado(p.dibujo == null ? p.icono : p.icono + ";dibujo=" + p.dibujo, p.titulo, cambios));
			}
		}
		List<ActionButton> botones = new ArrayList<>();
		if (n > 1) {
			botones.add(Ventanas.con(boton("Más reciente", null, 150, orden("/novedades " + (n - 1))), "anterior"));
		}
		if (n < todas.size()) {
			botones.add(Ventanas.con(boton("Anterior", null, 150, orden("/novedades " + (n + 1))), "siguiente"));
		}
		// Con el modpack, la versión va en una placa junto al título; en las demás ventanas, en el propio título.
		boolean placa = Modpack.de(j) == Modpack.Estado.AL_DIA;
		Component titulo = Marca.poner(Texto.de("&lNovedades" + (a.version == null || placa ? "" : " de la versión " + a.version)), a.version == null || !placa ? "v=1" : "v=1;placa=Versión " + a.version);
		ActionButton cerrar = boton("Cerrar", null, 100, null);
		boolean sola = botones.isEmpty(); // Una ventana necesita al menos un botón, además del de salir.
		if (sola) {
			botones.add(cerrar);
		}
		Ventanas.abrir(
			j, sola ? titulo : Marca.poner(titulo.copy(), "pagina=" + n + "/" + todas.size() + ";cuantos=" + todas.size() + " actualizaciones"), true, DialogAction.CLOSE,
			cuerpo, List.of(), botones, sola ? null : cerrar, 2
		);
	}

	/** Con el modpack, una ficha con su objeto; sin él, el título y una línea por cambio. */
	/** @param icono el objeto que lo acompaña y, si se quiere, detrás, «;dibujo=» y uno de los de los botones (ver Dibujo) o «;fondo=» y una foto (herramientas/generar_fondos.py) */
	static DialogBody apartado(String icono, String titulo, List<String> cambios) {
		MutableComponent t = Component.empty().append(Marca.poner(Texto.de("&6&l" + titulo), "titulo"));
		for (String c : cambios) {
			t.append(Texto.de("\n&7• ")).append(Marca.poner(Texto.de("&f" + c), "cambio"));
		}
		return new PlainMessage(Marca.poner(t, "apartado=" + icono), 320);
	}
}
