package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Precio;
import gg.calvos.craft.Marca;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.PaqueteRecursos;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.util.Util;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * El mismo panel de las ventanas para quien entra sin el modpack: va dibujado con letras propias en el texto, como en los cofres ({@link Lamina}).
 * Cada dibujo sale del centro de su línea y vuelve a él, así que todas quedan alineadas midan lo que midan.
 * El dibujo sale de herramientas/generar_ventana_sin_mods.py.
 */
public final class VentanaDibujada {
	private static final Lamina LAMINA = new Lamina("ventana.json", "ventana");
	/** Las fotos de lo que traen nuestros mods (herramientas/generar_experiencias.py). */
	private static final Lamina FOTOS = new Lamina("experiencias.json", "experiencia");
	private static final double TITULO = 12, FINA = 8, GRUESA = 8.5, CIFRA = 10, BOTON = 9;
	private static final int CENTRO = 8, MARGEN = 14, RENGLON = 9, LOSA = 64, ALTO_LOSA = 16;
	/** Las mismas que en el generador. */
	private static final int PODIO = 240, ALTO_PODIO = 8, CARA = 8;
	private static final int CABECERA = 27, HUECO = 23, CASILLA = 43, FILA = 22, PIE = 9, BASE = 24;
	/** La primera línea del texto y lo que miden los botones que solo hacen sitio. */
	private static final int PRIMERA = 4, INVISIBLE = 2;
	private static final int ANCHO_ICONO = 18;
	/** Con tantas filas ya no cabe una vacía. */
	private static final int SIN_SEPARAR = 6;
	/** Lo que Minecraft deja a los lados del texto, y algo de holgura para sus redondeos: si se pasa por poco, parte la línea. */
	private static final int BORDES = 8 + 4;
	/** Lo que mide «Descargar CalvosCraft Launcher» en la letra gruesa de Minecraft. */
	private static final int LETRERO = 200;
	private static final int BLANCO = 0xF4F7FF, SUAVE = 0xA5B4D4, APAGADO = 0x7283AB, ORO = 0xFFCC4D, VERDE = 0x58C47A, CORAL = 0xF77575, CIELO = 0x8FBBE6, HUNDIDA = 0x0B1226;
	/** Lo que ocupa el paisaje de la cabecera, a la derecha. */
	private static final int PAISAJE = 200;

	/** La de cada premio de una lista, menos el primero: con el modpack van sueltos. */
	private static final Pattern MAYUSCULA = Pattern.compile(", \\p{Lu}");

	/** Un trozo de texto seguido, con su letra, su color y lo que hace al pulsarlo. */
	private record Tramo(String texto, boolean gruesa, int color, Style estilo) {
	}

	/** Letras que la nuestra no tiene, por otras que sí. */
	private static final Map<String, String> PARECIDAS = Map.of("→", "›", "←", "‹", "★", "•", "■", "•", "▶", "›", "✔", "•", "✖", "×", "✕", "×", "\u00A0", " ");

	private VentanaDibujada() {
	}

	static boolean usa(ServerPlayer j) {
		return Modpack.de(j) == Modpack.Estado.NO && PaqueteRecursos.tiene(j);
	}

	/** La ventana dibujada, o null si no se puede: entonces sale la de siempre. */
	static Dialog de(Component titulo, boolean cerrable, DialogAction despues, List<DialogBody> cuerpo, List<Input> campos, List<ActionButton> botones, ActionButton salida, int columnas) {
		try {
			return dibujar(titulo, cerrable, despues, cuerpo, campos, botones, salida, columnas);
		} catch (RuntimeException e) {
			// Es solo un adorno: que falle no puede detener el servidor.
			CalvosCraft.LOG.error("No se ha podido dibujar la ventana «{}»", titulo.getString(), e);
			return null;
		}
	}

	/** Lo que mide el botón de salir cuando va en la fila de los demás, y la fila más ancha que cabe. */
	private static final int SALIDA = 80, MAYOR = 384;
	/** El panel más estrecho en el que tres cifras caben en columnas. */
	private static final int CON_CIFRAS = 324;

	/** null si lleva algo que no sabemos dibujar. */
	private static Dialog dibujar(Component titulo, boolean cerrable, DialogAction despues, List<DialogBody> cuerpo, List<Input> campos, List<ActionButton> botones, ActionButton salida, int columnas) {
		JsonArray bases = LAMINA.datos.getAsJsonArray("bases");
		List<ActionButton> todos = new ArrayList<>(botones);
		if (columnas > 1) {
			todos.removeIf(VentanaDibujada::vacio); // Con una sola columna separan unos botones de otros.
		}
		int discretos = (int) todos.stream().filter(VentanaDibujada::discreto).count();
		if (discretos > 0 && discretos < todos.size()) {
			while (columnas > 1 && (todos.size() - discretos) % columnas != 0) {
				todos.add(todos.size() - discretos, invisible());
			}
			for (int c = 0; c < columnas; c++) {
				todos.add(todos.size() - discretos, invisible()); // Aire entre lo principal y lo secundario.
			}
		}
		while (!todos.isEmpty() && vacio(todos.getLast())) {
			todos.removeLast();
		}
		List<String> temas = temas(todos);
		int titulos = -1; // En qué fila van los nombres de los temas.
		if (!temas.isEmpty()) {
			columnas = temas.size();
			titulos = agrupar(todos, temas);
			if (titulos < 0 || titulos > 2 || !campos.isEmpty()) {
				return null;
			}
		}
		// Con tres cifras, tan ancha como para que salgan en columnas: en lista ocupan más y se leen peor.
		boolean cifras = cuerpo.stream().anyMatch(b -> b instanceof PlainMessage m && m.contents().getSiblings().stream().filter(q -> Marca.leer(q).containsKey("cifra")).count() == 3);
		if (cifras && !temas.isEmpty()) {
			int cada = (CON_CIFRAS - 20 - 2 * (columnas - 1)) / columnas;
			todos.replaceAll(b -> b.button().width() < cada && Marca.leer(b.button().label()).containsKey("grupo") ? ancho(b, cada) : b);
		}
		columnas = Math.min(columnas, Math.max(1, todos.size() + (salida == null ? 0 : 1)));
		int suyo = todos.stream().mapToInt(b -> b.button().width()).max().orElse(150);
		if (salida != null && columnas > 1 && temas.isEmpty() && discretos == 0 && todos.size() == columnas && columnas * (suyo + 2) + SALIDA <= MAYOR) {
			// Cabe todo en una fila: sola en la de abajo quedaría a un lado.
			todos.add(ancho(salida, SALIDA));
			columnas++;
		} else if (salida != null) {
			// La última de su fila, y del ancho de las demás si van varias.
			while (columnas > 1 && todos.size() % columnas != columnas - 1) {
				todos.add(invisible());
			}
			ActionButton cierra = columnas == 1 ? salida : ancho(temas.isEmpty() && discretos == 0 ? salida : Ventanas.discreto(salida), suyo);
			if (columnas == 3 && todos.size() > 3 && vacio(todos.get(todos.size() - 2)) && vacio(todos.getLast())) {
				todos.set(todos.size() - 1, cierra); // Sola en su fila, en el centro.
				todos.add(invisible());
			} else {
				todos.add(cierra);
			}
		}
		while (todos.size() % columnas != 0) {
			todos.add(invisible());
		}
		int filas = todos.size() / columnas;
		int fila = (columnas - 1) * 2;
		for (int c = 0; c < columnas; c++) {
			int mayor = 0;
			for (int i = c; i < todos.size(); i += columnas) {
				mayor = Math.max(mayor, todos.get(i).button().width());
			}
			fila += mayor;
		}
		boolean podio = cuerpo.stream().anyMatch(b -> b instanceof PlainMessage m && Marca.leer(m.contents()).containsKey("podio"));
		boolean tablas = !podio && cuerpo.stream().anyMatch(b -> b instanceof PlainMessage m && Marca.leer(m.contents()).containsKey("tabla"));
		int hueco = tablas ? Math.max(fila + 20, 304) : podio ? Math.max(fila + 20, PODIO + 2 * MARGEN) : cifras ? Math.max(fila + 20, CON_CIFRAS) : fila + 20; // Con una tabla, el más ancho.
		int ancho = LAMINA.datos.getAsJsonObject("cabecera").keySet().stream().mapToInt(Integer::parseInt).filter(a -> a >= hueco).min().orElse(0);
		if (ancho == 0 || filas > LAMINA.datos.get("filas").getAsInt() || campos.size() >= bases.size()) {
			return null;
		}
		List<MutableComponent> lineas = new ArrayList<>();
		int cabe = ancho - 2 * MARGEN, x = CENTRO - cabe / 2;
		for (DialogBody b : cuerpo) {
			Component c = switch (b) {
				case PlainMessage m -> m.contents();
				case ItemBody i -> i.description().map(PlainMessage::contents).orElse(null);
				default -> null;
			};
			if (c == null) {
				continue;
			}
			if (!lineas.isEmpty()) {
				lineas.add(Component.empty());
			}
			if (!escribir(lineas, c, x, cabe)) {
				return null;
			}
		}
		Map<String, String> marcas = Marca.leer(titulo);
		if (marcas.containsKey("pagina")) {
			String[] p = marcas.get("pagina").split("/");
			String t = "Página " + p[0] + " de " + p[1] + (marcas.containsKey("cuantos") ? " · " + marcas.get("cuantos") : "");
			if (!lineas.isEmpty()) {
				lineas.add(Component.empty());
			}
			lineas.add(LAMINA.escribir("ventana_fina", FINA, x, t, APAGADO));
		}
		String nombre = conocido(titulo.getString().strip(), TITULO);
		if (nombre == null) {
			return null;
		}
		int total = Math.max(3, lineas.isEmpty() ? 0 : PRIMERA + lineas.size()), izquierda = CENTRO - ancho / 2;
		int fin = RENGLON * (total - 1) + HUECO + CASILLA * campos.size() + FILA * filas - 2 + PIE;
		String losas = LAMINA.datos.get("losas").getAsString();
		if (CABECERA + ALTO_LOSA * losas.length() < fin - ALTO_LOSA) {
			return null;
		}
		MutableComponent texto = Component.empty();
		// Minecraft mide la altura con el ancho de la línea más larga: una tiene que medir de verdad lo que el panel o partiría las demás.
		int medio = ancho / 2 + 2;
		String figura = marcas.get("figura"), tema = nombre.startsWith("¿Seguro") || marcas.containsKey("peligro") ? "alerta" : figura == null || figura.startsWith("juego_") && !figura.equals(Contrarreloj.FIGURA) ? "ayuda" : figura, escena = Titulos.escena(tema);
		int azul = Titulos.color(tema), panel = MenuMisiones.panel(azul);
		for (int n = 0; n < total; n++) {
			if (n == total - 1) {
				texto.append(espacio(medio));
			}
			if (n == 0) {
				// Primero todo el fondo: si fuera línea a línea, cada una taparía el pie de las letras de la anterior.
				for (int k = 0; CABECERA + ALTO_LOSA * k < fin - BASE; k++) {
					texto.append(aLoAncho(losas.substring(k, k + 1), izquierda, ancho, panel));
				}
				texto.append(enSitio(LAMINA.datos.getAsJsonObject("cabecera").get(Integer.toString(ancho)).getAsString(), izquierda, azul));
				if (escena != null && izquierda + (figura != null ? 37 : MARGEN) + LAMINA.ancho(nombre, TITULO) < izquierda + ancho - PAISAJE * .62) {
					texto.append(enSitio(LAMINA.datos.getAsJsonObject("escenas").get(escena).getAsString(), izquierda + ancho - PAISAJE, 0xFFFFFF));
				}
				int tx = izquierda + MARGEN;
				if (figura != null && Titulos.figura(figura) != null) {
					texto.append(Component.literal(Lamina.mover(izquierda + 7 - CENTRO)).withStyle(s -> s.withFont(Lamina.letra("ventana")))).append(Titulos.figura(figura).withStyle(Style::withoutShadow))
						.append(Component.literal(Lamina.mover(CENTRO - izquierda - 7)).withStyle(s -> s.withFont(Lamina.letra("ventana"))));
					tx = izquierda + 37;
				}
				texto.append(LAMINA.escribir("ventana_titulo", TITULO, tx, recortar(nombre, TITULO, izquierda + ancho - 10 - tx), 0xFFFFFF));
			}
			if (n == total - 1) {
				String b = bases.get(campos.size()).getAsJsonArray().get(filas - 1).getAsString();
				for (int k = izquierda + LOSA; k < izquierda + ancho - LOSA; k += LOSA) {
					texto.append(LAMINA.en(b.substring(1, 2), Math.min(k, izquierda + ancho - LOSA * 2), LOSA, panel));
				}
				texto.append(LAMINA.en(b.substring(0, 1), izquierda, LOSA, panel)).append(LAMINA.en(b.substring(2), izquierda + ancho - LOSA, LOSA, panel));
			}
			if (n == total - 1 && titulos >= 0) {
				int cada = (fila + 2) / columnas;
				for (int c = 0; c < columnas; c++) {
					int tx = CENTRO - fila / 2 + cada * c;
					texto.append(LAMINA.escribir("ventana_tema" + titulos, GRUESA, tx + 3, temas.get(c), CIELO));
				}
			}
			if (n >= PRIMERA && n - PRIMERA < lineas.size()) {
				texto.append(lineas.get(n - PRIMERA));
			}
			texto.append(n < total - 1 ? Component.literal("\n") : espacio(medio));
		}
		// Una fila más, invisible: la ventana recorta lo que queda por debajo del último botón, y ahí acaba el panel.
		todos.replaceAll(VentanaDibujada::rotular);
		todos.add(invisible());
		return new MultiActionDialog(
			new CommonDialogData(
				Component.empty(), Optional.of(titulo), cerrable, false, despues, List.of(new PlainMessage(texto.withStyle(Style::withoutShadow), 2 * medio + BORDES)),
				campos.stream().map(VentanaDibujada::casilla).toList()
			),
			todos, Optional.empty(), columnas
		);
	}

	private static List<String> temas(List<ActionButton> botones) {
		return botones.stream().map(b -> Marca.leer(b.button().label()).get("grupo")).filter(Objects::nonNull).distinct().toList();
	}

	/** Cada tema en su columna, con una fila vacía encima para su nombre. @return cuál es esa fila */
	private static int agrupar(List<ActionButton> botones, List<String> temas) {
		int n = temas.size();
		List<List<ActionButton>> suyos = temas.stream().map(t -> botones.stream().filter(b -> t.equals(Marca.leer(b.button().label()).get("grupo"))).toList()).toList();
		int primero = botones.indexOf(suyos.getFirst().getFirst());
		List<ActionButton> l = new ArrayList<>(botones.subList(0, primero));
		while (l.size() % n != 0) {
			l.add(invisible());
		}
		int titulos = l.size() / n;
		for (int c = 0; c < n; c++) {
			l.add(invisible());
		}
		for (int f = 0; f < suyos.stream().mapToInt(List::size).max().orElse(0); f++) {
			for (List<ActionButton> s : suyos) {
				l.add(f < s.size() ? s.get(f) : invisible());
			}
		}
		for (int c = 0; l.size() / n < SIN_SEPARAR && c < n; c++) {
			l.add(invisible()); // Aire antes de lo último, si no hace falta desplazarse.
		}
		botones.stream().skip(primero).filter(b -> !Marca.leer(b.button().label()).containsKey("grupo")).map(Ventanas::discreto).forEach(l::add);
		botones.clear();
		botones.addAll(l);
		return titulos;
	}

	/** Un dibujo de varios trozos que ya vuelve solo a donde empezó. */
	private static MutableComponent enSitio(String dibujo, int x, int color) {
		return LAMINA.pieza(Lamina.mover(x - CENTRO) + dibujo + Lamina.mover(CENTRO - x), color);
	}

	private static MutableComponent aLoAncho(String losa, int x, int ancho, int color) {
		StringBuilder s = new StringBuilder(Lamina.mover(x - CENTRO));
		int van = 0;
		while (van < ancho) {
			int sitio = Math.min(van, ancho - LOSA);
			s.append(Lamina.mover(sitio - van)).append(losa).append(Lamina.mover(-1));
			van = sitio + LOSA;
		}
		return LAMINA.pieza(s + Lamina.mover(CENTRO - x - ancho), color);
	}

	/** Una barra de ese largo, con trozos de 1, 2, 4... píxeles. */
	private static MutableComponent tira(int x, int largo, int color) {
		String tiras = LAMINA.datos.get("tiras").getAsString();
		StringBuilder s = new StringBuilder(Lamina.mover(x - CENTRO));
		int van = 0;
		for (int i = tiras.length() - 1; i >= 0; i--) {
			while (largo - van >= 1 << i) {
				s.append(tiras.charAt(i)).append(Lamina.mover(-1));
				van += 1 << i;
			}
		}
		return LAMINA.pieza(s + Lamina.mover(CENTRO - x - van), color);
	}

	// ---- El texto ----

	/** @return si se ha podido escribir todo */
	private static boolean escribir(List<MutableComponent> lineas, Component c, int x, int cabe) {
		Map<String, String> marcas = Marca.leer(c);
		if (marcas.containsKey("foto")) {
			int ancho = FOTOS.datos.get("ancho").getAsInt(), desde = x + (cabe - ancho) / 2;
			lineas.add(FOTOS.pieza(Lamina.mover(desde - CENTRO) + FOTOS.datos.getAsJsonObject("fotos").get(marcas.get("foto")).getAsString() + Lamina.mover(CENTRO - desde)));
			for (int i = RENGLON; i < FOTOS.datos.get("alto").getAsInt(); i += RENGLON) {
				lineas.add(Component.empty());
			}
			return ancho <= cabe;
		}
		if (marcas.containsKey("podio")) {
			return podio(lineas, c, marcas.get("tabla"), x, cabe);
		}
		if (marcas.containsKey("tabla")) {
			return tabla(lineas, c, marcas.get("tabla"), x, cabe);
		}
		List<Component> cifras = c.getSiblings().stream().filter(q -> Marca.leer(q).containsKey("cifra")).toList();
		if (cabe >= CON_CIFRAS - 2 * MARGEN && cifras.size() == 3 && !marcas.containsKey("cartel")) {
			// Con sitio de sobra, en columnas: arriba qué es y debajo cuánto.
			MutableComponent arriba = Component.empty(), abajo = Component.empty();
			for (int i = 0; i < 3; i++) {
				String[] que = cifras.get(i).getString().strip().split(": ", 2);
				String nombre = que.length < 2 ? null : conocido(que[0], FINA), cuanto = que.length < 2 ? null : conocido(que[1], GRUESA);
				if (nombre == null || cuanto == null) {
					return false;
				}
				int cx = x + cabe * i / 3;
				arriba.append(LAMINA.escribir("ventana_fina", FINA, cx, recortar(nombre, FINA, cabe / 3.0 - 6), SUAVE));
				abajo.append(LAMINA.escribir("ventana_gruesa", GRUESA, cx, recortar(cuanto, GRUESA, cabe / 3.0 - 6), ORO));
			}
			lineas.add(arriba);
			lineas.add(abajo);
			return true;
		}
		if (marcas.containsKey("cifras")) {
			if (marcas.containsKey("cartel")) {
				// El bote, con su nombre encima y las cifras grandes; debajo, las demás en su renglón.
				String[] bote = cifras.getFirst().getString().strip().split(": ", 2);
				String nombre = conocido(bote[0], GRUESA);
				if (nombre == null) {
					return false;
				}
				int cuanto = Integer.parseInt(marcas.get("cuanto"));
				lineas.add(LAMINA.escribir("ventana_gruesa", GRUESA, x + (cabe - LAMINA.ancho(nombre, GRUESA)) / 2, nombre, ORO));
				lineas.add(Component.empty());
				lineas.add(Monedero.en(x + (cabe + Monedero.ancho(cuanto)) / 2, CENTRO, cuanto));
				cifras = c.getSiblings().stream().filter(q -> Marca.leer(q).containsKey("cifras")).flatMap(q -> q.getSiblings().stream()).filter(q -> Marca.leer(q).containsKey("cifra")).toList();
				if (!cifras.isEmpty()) {
					lineas.add(Component.empty());
				}
			} else if (cifras.size() < 3 && Marca.leer(cifras.getFirst()).containsKey("monedas")) {
				// Las monedas, en grande y en el centro: ocupan dos renglones.
				int tengo = Integer.parseInt(cifras.getFirst().getString().replaceAll("\\D", ""));
				lineas.add(Component.empty());
				lineas.add(Monedero.en(x + (cabe + Monedero.ancho(tengo)) / 2, CENTRO, tengo));
				cifras = cifras.subList(1, cifras.size());
			}
			for (Component f : cifras) {
				String[] que = f.getString().strip().split(": ", 2);
				if (que.length < 2) {
					continue;
				}
				String nombre = conocido(que[0], FINA), cuanto = conocido(que[1], GRUESA);
				if (nombre == null || cuanto == null) {
					return false;
				}
				lineas.add(LAMINA.escribir("ventana_fina", FINA, x, nombre, SUAVE).append(LAMINA.escribir("ventana_gruesa", GRUESA, x + cabe - LAMINA.ancho(cuanto, GRUESA), cuanto, ORO)));
			}
			return true;
		}
		if (marcas.containsKey("barra")) {
			String[] n = marcas.get("barra").split("/");
			int van = Math.clamp(Math.round((float) cabe * Integer.parseInt(n[0]) / Integer.parseInt(n[1])), 0, cabe);
			lineas.add(tira(x, cabe, HUNDIDA).append(tira(x, van, ORO)));
			List<Component> resto = c.getSiblings();
			return resto.size() < 2 || parrafo(lineas, resto.getLast(), x, cabe);
		}
		return parrafo(lineas, c, x, cabe);
	}

	private static MutableComponent cara(String quien, int x) {
		return Component.empty().append(espacio(x - CENTRO)).append(retrato(quien)).append(espacio(CENTRO - x - CARA));
	}

	/** La cara de un jugador dentro de un texto. Un nombre que Minecraft no admite echaría del servidor a quien abre la ventana: se pone la cara de serie. */
	private static Component retrato(String quien) {
		return Component.object(new PlayerSprite(StringUtil.isValidPlayerName(quien) ? ResolvableProfile.createUnresolved(quien) : ResolvableProfile.createUnresolved(Util.NIL_UUID), true), Component.empty());
	}

	private static List<String> celdas(Component fila) {
		return fila.getSiblings().stream().filter(q -> Marca.leer(q).containsKey("celda")).map(q -> q.getString().strip()).toList();
	}

	/** Los tres primeros, cada uno encima de su cajón, y los demás debajo, en una línea. */
	private static boolean podio(List<MutableComponent> lineas, Component c, String columnas, int x, int cabe) {
		String que = columnas.substring(columnas.lastIndexOf(',') + 1).toLowerCase(Locale.ROOT);
		List<List<String>> filas = c.getSiblings().stream().map(VentanaDibujada::celdas).filter(f -> f.size() == 3).toList();
		MutableComponent[] suyas = new MutableComponent[ALTO_PODIO];
		Arrays.setAll(suyas, i -> Component.empty());
		suyas[0].append(enSitio(LAMINA.datos.get("podio").getAsString(), CENTRO - PODIO / 2, 0xFFFFFF));
		int[] centros = {CENTRO, CENTRO - 80, CENTRO + 80};
		for (int i = 0; i < 3; i++) {
			if (i >= filas.size()) {
				suyas[i + 2].append(LAMINA.centrar("ventana_fina", FINA, centros[i], "Libre", APAGADO));
				continue;
			}
			String quien = filas.get(i).get(1), nombre = conocido(quien, GRUESA), cuanto = conocido(cuantos(filas.get(i).get(2), que), FINA);
			if (nombre == null || cuanto == null) {
				return false;
			}
			nombre = recortar(nombre, GRUESA, 76 - CARA - 3);
			int desde = (int) Math.round(centros[i] - (LAMINA.ancho(nombre, GRUESA) + CARA + 3) / 2);
			suyas[i + 1].append(cara(quien, desde)).append(LAMINA.escribir("ventana_gruesa", GRUESA, desde + CARA + 3, nombre, BLANCO));
			suyas[i + 2].append(LAMINA.centrar("ventana_fina", FINA, centros[i], cuanto, ORO));
		}
		lineas.addAll(List.of(suyas));
		for (List<String> f : filas.subList(Math.min(3, filas.size()), filas.size())) {
			String nombre = conocido(f.get(1), GRUESA), cuanto = conocido(f.get(2), GRUESA);
			if (nombre == null || cuanto == null) {
				return false;
			}
			int izquierda = CENTRO - PODIO / 2 + 2, derecha = CENTRO + PODIO / 2 - 2;
			lineas.add(LAMINA.escribir("ventana_fina", FINA, izquierda, f.getFirst(), APAGADO).append(cara(f.get(1), izquierda + 14))
				.append(LAMINA.escribir("ventana_gruesa", GRUESA, izquierda + 14 + CARA + 4, nombre, BLANCO))
				.append(LAMINA.escribir("ventana_gruesa", GRUESA, derecha - LAMINA.ancho(cuanto, GRUESA), cuanto, ORO)));
		}
		return true;
	}

	/** «14 victorias», pero «1 victoria»; un tiempo, tal cual. */
	private static String cuantos(String n, String que) {
		return n.contains(":") ? n : n + " " + (n.equals("1") ? que.substring(0, que.length() - 1) : que);
	}

	/** Lo que necesita cada columna de una tabla para no cortar nada. */
	private static double[] pide(Component c, String[] cs) {
		double[] pide = Arrays.stream(cs).map(q -> conocido(q.split(":")[0], FINA)).mapToDouble(t -> t == null ? 0 : LAMINA.ancho(t, FINA) + 5).toArray();
		for (Component fila : c.getSiblings()) {
			List<Component> celdas = fila.getSiblings().stream().filter(q -> Marca.leer(q).containsKey("celda")).toList();
			for (int i = 0; i < Math.min(celdas.size(), cs.length); i++) {
				boolean persona = Marca.leer(celdas.get(i)).containsKey("cara");
				double mide = (persona ? CARA + 4 : 0) + 5;
				List<Tramo> tramos = tramos(celdas.get(i));
				for (Tramo t : tramos == null ? List.<Tramo>of() : tramos) {
					double alto = persona || t.gruesa ? GRUESA : FINA;
					String s = conocido(t.texto.replace('\n', ' '), alto);
					mide += s == null ? 0 : LAMINA.ancho(s, alto);
				}
				pide[i] = Math.max(pide[i], mide);
			}
		}
		return pide;
	}

	private static boolean tabla(List<MutableComponent> lineas, Component c, String columnas, int x, int cabe) {
		String[] cs = columnas.split(",");
		int[] sitio = new int[cs.length + 1];
		int fijo = 0;
		for (int i = 0; i < cs.length - 1; i++) {
			fijo += Integer.parseInt(cs[i].split(":")[1]);
		}
		// Las medidas son las de la ventana del modpack, con la letra de 14 en lugar de la de 8. La última columna conserva al menos un tercio.
		double escala = Math.min(8 / 14.0, cabe * 2 / 3.0 / Math.max(1, fijo));
		for (int i = 0; i < cs.length; i++) {
			sitio[i + 1] = i == cs.length - 1 ? cabe : sitio[i] + (int) (Integer.parseInt(cs[i].split(":")[1]) * escala);
		}
		// Si así se cortaría algún texto y hay sitio para todos, cada columna mide lo que lleva.
		double[] pide = pide(c, cs);
		double suma = Arrays.stream(pide).sum();
		if (suma <= cabe && IntStream.range(0, cs.length).anyMatch(i -> pide[i] > sitio[i + 1] - sitio[i])) {
			for (int i = 0; i < cs.length - 1; i++) {
				sitio[i + 1] = sitio[i] + (int) (pide[i] + (cabe - suma) / cs.length);
			}
		}
		MutableComponent titulos = Component.empty();
		for (int i = 0; i < cs.length; i++) {
			String[] q = cs[i].split(":");
			String t = conocido(q[0], FINA);
			if (t == null) {
				return false;
			}
			titulos.append(LAMINA.escribir("ventana_fina", FINA, x + sitio[i], recortar(t, FINA, sitio[i + 1] - sitio[i] - 4), APAGADO));
		}
		lineas.add(titulos);
		for (Component fila : c.getSiblings()) {
			List<Component> celdas = fila.getSiblings().stream().filter(q -> Marca.leer(q).containsKey("celda")).toList();
			if (celdas.isEmpty()) {
				continue;
			}
			MutableComponent l = Component.empty();
			List<MutableComponent> siguen = new ArrayList<>();
			for (int i = 0; i < Math.min(celdas.size(), cs.length); i++) {
				List<Tramo> tramos = tramos(celdas.get(i));
				if (tramos == null) {
					return false;
				}
				double van = 0, hay = sitio[i + 1] - sitio[i] - 4;
				boolean persona = Marca.leer(celdas.get(i)).containsKey("cara");
				if (persona) {
					l.append(cara(celdas.get(i).getString().strip(), x + sitio[i]));
					van = CARA + 4;
				}
				for (Tramo q : tramos) {
					Tramo t = persona ? new Tramo(q.texto, true, BLANCO, q.estilo) : q;
					double alto = t.gruesa ? GRUESA : FINA;
					String s = conocido(t.texto.replace('\n', ' '), alto);
					if (s == null) {
						return false;
					}
					if (Marca.leer(celdas.get(i)).containsKey("premios")) {
						// Varios premios: los que no caben en la línea siguen en la de abajo.
						s = MAYUSCULA.matcher(s).replaceAll(m -> m.group().toLowerCase(Locale.ROOT));
						for (int corte; LAMINA.ancho(s, alto) > hay; s = s.substring(corte + 1)) {
							corte = s.lastIndexOf(' ');
							while (corte > 0 && LAMINA.ancho(s.substring(0, corte), alto) > hay) {
								corte = s.lastIndexOf(' ', corte - 1);
							}
							if (corte <= 0) {
								break;
							}
							siguen.add(poner(s.substring(0, corte), t, x + sitio[i]));
						}
						siguen.add(poner(recortar(s, alto, hay), t, x + sitio[i]));
						l.append(siguen.removeFirst());
						continue;
					}
					s = recortar(s, alto, hay - van);
					l.append(poner(s, t, x + sitio[i] + van));
					van += LAMINA.ancho(s, alto);
				}
			}
			lineas.add(l);
			lineas.addAll(siguen);
		}
		return true;
	}

	/** Lo reparte en líneas por palabras, sin perder los colores. */
	private static boolean parrafo(List<MutableComponent> lineas, Component c, int x, int cabe) {
		List<Tramo> tramos = tramos(c);
		if (tramos == null) {
			return false;
		}
		MutableComponent linea = Component.empty();
		double van = 0;
		boolean algo = false;
		for (Tramo t : tramos) {
			int logo = LAMINA.datos.getAsJsonObject("logos").has(t.texto) ? LAMINA.datos.getAsJsonObject("logos").get(t.texto).getAsInt() : 0;
			if (logo > 0) {
				Component dibujo = t.texto.endsWith("alerta") ? Texto.alerta() : t.texto.endsWith("menor") ? Texto.logoMenor() : Texto.logo();
				linea.append(espacio(-logo / 2)).append(dibujo).append(espacio(logo / 2 - logo));
				algo = true;
				if (!t.texto.endsWith("menor")) {
					// El grande baja hasta dos líneas más.
					lineas.add(linea);
					lineas.add(Component.empty());
					linea = Component.empty();
				}
				continue;
			}
			double alto = t.gruesa ? GRUESA : FINA;
			String[] renglones = t.texto.split("\n", -1);
			for (int r = 0; r < renglones.length; r++) {
				if (r > 0) {
					lineas.add(linea);
					linea = Component.empty();
					van = 0;
					algo = false;
				}
				String s = conocido(renglones[r], alto);
				if (s == null) {
					return false;
				}
				StringBuilder junto = new StringBuilder();
				double desde = van;
				for (String palabra : s.split(Precio.PALABRAS)) {
					double w = LAMINA.ancho(palabra.stripTrailing(), alto);
					// Un signo suelto se queda pegado a la palabra anterior, aunque sea de otro color.
					boolean signo = junto.isEmpty() && !palabra.isEmpty() && palabra.length() < 3 && ".,;:!?)»".indexOf(palabra.charAt(0)) >= 0;
					if (van + w > cabe && van > 0 && !signo) {
						linea.append(poner(junto.toString(), t, x + desde));
						junto.setLength(0);
						lineas.add(linea);
						linea = Component.empty();
						van = desde = 0;
						if (palabra.isBlank()) {
							continue;
						}
					}
					junto.append(palabra);
					van += LAMINA.ancho(palabra, alto);
					algo |= !palabra.isBlank();
				}
				if (!junto.isEmpty()) {
					linea.append(poner(junto.toString(), t, x + desde));
				}
			}
		}
		if (algo || !linea.getSiblings().isEmpty()) {
			lineas.add(linea);
		}
		return true;
	}

	/** Un hueco de esos puntos, o hacia atrás si es negativo. Solo para quien tiene los gráficos. */
	public static MutableComponent espacio(int n) {
		return Component.literal(Lamina.mover(n)).withStyle(s -> s.withFont(Lamina.letra("ventana")));
	}

	/** Con la precisión de un sexto de píxel: si se redondeara, unos tramos se comerían el espacio que los separa de los siguientes. */
	private static MutableComponent poner(String s, Tramo t, double x) {
		int antes = (int) Math.round((x - CENTRO) * 6), ida = Math.floorDiv(antes, 6), total = Math.floorMod(antes, 6) + (int) Math.round(LAMINA.ancho(s, t.gruesa ? GRUESA : FINA) * 6);
		int entero = Math.ceilDiv(total, 6);
		String texto = Lamina.mover(ida) + sextos(Math.floorMod(antes, 6)) + s + sextos(entero * 6 - total) + Lamina.mover(-ida - entero);
		MutableComponent r = Component.empty().withStyle(e -> e.withFont(Lamina.letra(t.gruesa ? "ventana_gruesa" : "ventana_fina")).withColor(t.color).withClickEvent(t.estilo.getClickEvent()).withHoverEvent(t.estilo.getHoverEvent()));
		repartir(r, texto, t.color);
		return r;
	}

	/** Las cantidades, con su moneda sin teñir. */
	private static void repartir(MutableComponent r, String texto, int color) {
		Precio.repartir(texto, r::append, n -> r.append(Component.literal(String.valueOf(Precio.MONEDA)).withColor(Precio.moneda(color))).append(Component.literal(n).withColor(Precio.tono(color))));
	}

	private static String sextos(int n) {
		return n == 0 ? "" : Character.toString(0xE120 + n);
	}

	/** null si lleva dentro un dibujo que no conocemos. */
	private static List<Tramo> tramos(Component c) {
		List<Tramo> l = new ArrayList<>();
		return recoger(c, Style.EMPTY, l) ? l : null;
	}

	private static boolean recoger(Component c, Style de, List<Tramo> l) {
		Style s = c.getStyle().applyTo(de);
		if (c.getContents() instanceof TranslatableContents t && LAMINA.datos.getAsJsonObject("logos").has(t.getKey())) {
			l.add(new Tramo(t.getKey(), false, 0xFFFFFF, s));
		} else if (c.getContents() instanceof TranslatableContents t && t.getKey().equals(Precio.CLAVE)) {
			l.add(new Tramo(Precio.MONEDA + ((Component) t.getArgs()[0]).getString(), true, color(s.getColor()), s));
		} else {
			String suyo = c.plainCopy().getString();
			if (!suyo.isEmpty()) {
				int color = color(s.getColor());
				l.add(new Tramo(suyo, s.isBold() || color != BLANCO && color != SUAVE && color != APAGADO, color, s));
			}
		}
		for (Component h : c.getSiblings()) {
			if (!recoger(h, s, l)) {
				return false;
			}
		}
		return true;
	}

	/** Los colores del chat, en los de nuestros menús. */
	private static int color(TextColor c) {
		ChatFormatting f = c == null ? null : Arrays.stream(ChatFormatting.values()).filter(q -> c.equals(TextColor.fromLegacyFormat(q))).findFirst().orElse(null);
		return switch (f) {
			case GRAY -> SUAVE;
			case DARK_GRAY -> APAGADO;
			case YELLOW, GOLD -> ORO;
			case GREEN, DARK_GREEN -> VERDE;
			case RED, DARK_RED -> CORAL;
			case AQUA, DARK_AQUA, BLUE -> CIELO;
			case null -> c == null ? BLANCO : c.getValue();
			default -> BLANCO;
		};
	}

	/** El texto con letras que sabemos medir, o null si lleva alguna que no. */
	private static String conocido(String t, double alto) {
		JsonObject letras = LAMINA.datos.getAsJsonObject("medidas").getAsJsonObject(Double.toString(alto));
		StringBuilder s = new StringBuilder();
		for (String c : t.codePoints().mapToObj(Character::toString).toList()) {
			if (c.charAt(0) == Precio.MONEDA) {
				s.append(c);
				continue;
			}
			String q = letras.has(c) ? c : PARECIDAS.getOrDefault(c, "");
			if (!letras.has(q)) {
				return null;
			}
			s.append(q);
		}
		return s.toString();
	}

	private static String recortar(String t, double alto, double cabe) {
		if (LAMINA.ancho(t, alto) <= cabe) {
			return t;
		}
		while (!t.isEmpty() && LAMINA.ancho(t + "…", alto) > cabe) {
			t = t.substring(0, t.length() - 1);
		}
		return t.stripTrailing() + "…";
	}

	// ---- Botones y casillas ----

	private static boolean discreto(ActionButton b) {
		return Marca.leer(b.button().label()).containsKey("discreto");
	}

	private static boolean vacio(ActionButton b) {
		return b.button().width() <= INVISIBLE;
	}

	private static ActionButton invisible() {
		return Ventanas.boton("", null, INVISIBLE, null);
	}

	private static ActionButton ancho(ActionButton b, int ancho) {
		return new ActionButton(new CommonButtonData(b.button().label(), b.button().tooltip(), ancho), b.action());
	}

	/** Con nuestra letra y, si es de un jugador, con su cara. */
	private static ActionButton rotular(ActionButton b) {
		boolean letrero = Marca.leer(b.button().label()).containsKey("imagen") && b.button().width() > LETRERO;
		MutableComponent rotulo = letrero ? launcher(b.button().label()) : rotulo(b.button().label());
		String icono = List.of("figura", "dibujo", "imagen", "icono").stream().map(Marca.leer(b.button().label())::get).filter(Objects::nonNull).findFirst().orElse(null);
		JsonObject iconos = LAMINA.datos.getAsJsonObject("iconos");
		// Solo si cabe con el nombre: uno que no cabe, Minecraft lo pasea de lado a lado.
		if (rotulo != null && icono != null && !letrero && iconos.has(icono) && ANCHO_ICONO + LAMINA.ancho(b.button().label().getString(), BOTON) <= b.button().width() - 4) {
			rotulo = Component.empty().append(LAMINA.pieza(iconos.get(icono).getAsString(), icono.equals("corona") ? ORO : 0xFFFFFF)).append(espacio(3)).append(rotulo).withStyle(Style::withoutShadow);
		}
		return rotulo == null || vacio(b) ? b : new ActionButton(new CommonButtonData(rotulo, b.button().tooltip(), b.button().width()), b.action());
	}

	private static MutableComponent rotulo(Component c) {
		boolean principal = Marca.leer(c).containsKey("principal"), discreto = Marca.leer(c).containsKey("discreto");
		MutableComponent r = Component.empty();
		String cara = Marca.leer(c).get("cara");
		if (cara != null) {
			r.append(retrato(cara)).append("  ");
		}
		List<Tramo> tramos = tramos(c);
		for (Tramo t : tramos == null ? List.<Tramo>of() : tramos) {
			String s = conocido(t.texto, BOTON);
			if (s == null) {
				return null;
			}
			int color = principal ? ORO : t.color == CORAL || t.color == SUAVE || t.color == APAGADO ? t.color : discreto ? CIELO : BLANCO;
			MutableComponent q = Component.empty().withStyle(e -> e.withFont(Lamina.letra("ventana_boton")).withColor(color));
			repartir(q, s, color);
			r.append(q);
		}
		return r.withStyle(Style::withoutShadow);
	}

	/** El del launcher lleva una corona y un resplandor colocados según lo que mide su letrero en la letra de Minecraft: el nuestro ocupa lo mismo. */
	private static MutableComponent launcher(Component c) {
		MutableComponent r = Component.empty();
		for (Component h : c.getSiblings()) {
			String t = h.getString();
			double w = LAMINA.ancho(t, CIFRA);
			if (t.isBlank() || !h.getContents().equals(PlainTextContents.EMPTY) || w > LETRERO) {
				r.append(h);
				continue;
			}
			int antes = (int) (LETRERO - w) / 2, resto = (int) Math.round((Math.ceil(w) - w) * 6);
			r.append(espacio(antes)).append(Component.literal(t + sextos(resto)).withStyle(e -> e.withFont(Lamina.letra("ventana_cifra")).withColor(ORO)))
				.append(espacio(LETRERO - antes - (int) Math.ceil(w)));
		}
		return r.withStyle(Style::withoutShadow);
	}

	private static Input casilla(Input i) {
		if (!(i.control() instanceof net.minecraft.server.dialog.input.TextInput t)) {
			return i;
		}
		MutableComponent rotulo = Component.empty();
		List<Tramo> tramos = tramos(t.label());
		for (Tramo q : tramos == null ? List.<Tramo>of() : tramos) {
			String s = conocido(q.texto, FINA);
			if (s == null) {
				return i;
			}
			rotulo.append(Component.literal(s).withStyle(e -> e.withFont(Lamina.letra("ventana_fina")).withColor(q.color == BLANCO ? SUAVE : q.color)));
		}
		return new Input(i.key(), new net.minecraft.server.dialog.input.TextInput(t.width(), rotulo.withStyle(Style::withoutShadow), t.labelVisible(), t.initial(), t.maxLength(), t.multiline()));
	}
}
