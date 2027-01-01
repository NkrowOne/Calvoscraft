package gg.calvos.craft.juego;

import gg.calvos.craft.juego.Formularios.Boton;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Cómo se ve un menú en Bedrock cuando no es una lista: una tienda con su ficha, «Mi perfil» con sus páginas, unas tarjetas, o el tapete de la ruleta.
 * Un formulario solo lleva un título, un texto y botones: lo demás va escrito delante de lo que se lee, en campos que miden siempre lo mismo, y lo separa herramientas/ventanas_bedrock.py.
 * Los puestos y los campos son los mismos allí. Nada puede parecer un número: Bedrock lo convertiría y no lo escribiría. Por eso el color va en letras y las cifras llevan un relleno que no se ve.
 */
final class Aspecto {
	private static final int PESTANAS = 7, ARTICULOS = 48, ACCIONES = 3, FICHAS = 50, POCAS = 5, CIFRA = 24, DIBUJO = 24;
	/** Lo que miden, en «Mi perfil», la foto, el nombre y lo que va a la derecha de una tarjeta. */
	private static final int FOTO = 33, NOMBRE = 40, CUENTA = 16;
	private static final String FOTOS = "textures/ui/calvos/";
	/** La barra de una tarjeta, en el sitio del precio: justo los bytes de {@link #CIFRA}. */
	private static final String BARRA = "textures/ui/calvos/b/b%02d";
	private static final Boton VACIO = new Boton(campos('z', ""), null, () -> {
	});

	/** De qué color es un botón: oro, verde, gris, azul marino o rojo. */
	enum Papel {
		ORO('o'), VERDE('v'), GRIS('g'), AZUL('n'), ROJO('r');

		private final char letra;

		Papel(char letra) {
			this.letra = letra;
		}
	}

	/** Un botón de la ficha. */
	record Toque(Papel papel, String texto, Runnable accion) {
	}

	private final ServerPlayer j;
	private final String ventana, figura, dibujo, nombre, frase;
	/** En «Mi perfil», la letra de su página. */
	private char reparto = '.';
	private final List<Boton> pestanas = new ArrayList<>(), puestos = new ArrayList<>();
	private List<Boton> entrada;

	private Aspecto(ServerPlayer j, String ventana, String figura, String dibujo, String nombre, String frase) {
		this.j = j;
		this.ventana = ventana;
		this.figura = figura;
		this.dibujo = dibujo;
		this.nombre = nombre;
		this.frase = frase;
	}

	/** Con toldo, quien atiende, los artículos y la ficha del que se toca. @param puesto la clave de la tienda (ver Mostrador) */
	static Aspecto tienda(ServerPlayer j, String puesto, String nombre, String frase) {
		return new Aspecto(j, "tienda", puesto, "ui/calvos/cara-" + puesto, nombre, frase);
	}

	/**
	 * «Mi perfil»: las pestañas, la campana y una página, con el mismo reparto que en Java.
	 *
	 * @param tema la figura de {@link Titulos} que da el color y el paisaje
	 * @param reparto la letra de la página: «c», la ciudad; «f», fuera de ella; «p», el progreso; «d» o «e», filas a la izquierda y a la derecha tres o cuatro pares de azulejos; «h», la casa, y «l», una lista de fichas
	 * @param van cuánto lleva de lo que pide el siguiente rango
	 */
	static Aspecto perfil(ServerPlayer j, String tema, char reparto, String rango, int van, int de) {
		Aspecto a = new Aspecto(j, "perfil", tema, dibujada("perfil"), j.getGameProfile().name(), barra(van, de) + rango);
		a.reparto = reparto;
		return a;
	}

	static Aspecto ruleta(ServerPlayer j, String figura, String nombre, String texto) {
		return new Aspecto(j, "ruleta", figura, dibujada(figura), nombre, texto);
	}

	// --- Las demás listas ---------------------------------------------------------------------------------------------

	/** Lo que separa dos datos de una ficha, y el guion que lleva delante un precio: la moneda y su cifra no se pueden partir en dos líneas. */
	private static final Pattern RENGLON_NUEVO = Pattern.compile("§r§[7r] - | +- +(?=(?:§.)*[\uE000-\uF8FF])");
	private static final Pattern SALDO_DETRAS = Pattern.compile("(?:§.)* +[-·] +(?:§.)*\\P{L}+$"), LINEA_DE_SALDO = Pattern.compile("(?m)^(?:§.)*(?:Tus m|M)onedas:.*\\R?");
	/** Las letras que caben en un renglón de la lista, en qué mide cada renglón y cada botón, y lo que se ve sin desplazarla. */
	private static final int RENGLON = 50, ANCHO = 80, ALTO = 11, ALTO_BOTON = 40, A_LA_VISTA = 195, LARGO = 4;

	/**
	 * Si una lista queda mejor como tarjetas: tiene bastantes botones, y todos con su dibujo.
	 */
	static boolean caben(List<Boton> botones) {
		List<Boton> l = botones.stream().filter(b -> !salida(b)).toList();
		return l.size() >= POCAS && l.size() <= FICHAS && l.stream().allMatch(b -> b.imagen() != null) && l.size() >= botones.size() - 1;
	}

	private static boolean salida(Boton b) {
		String t = Formularios.sinColor(b.texto());
		return t.equals("Volver") || t.equals("Cerrar");
	}

	/** Una lista de siempre con el color y la figura de su tema en la cabecera. Si el texto dejaría los botones fuera de la vista, va a su lado. */
	static void lista(ServerPlayer j, String figura, String titulo, String texto, List<Boton> botones, BooleanSupplier vale, Runnable alCerrar) {
		String nombre = SALDO_DETRAS.matcher(titulo).replaceFirst("").strip(), cual = figura != null ? figura : Titulos.enBedrock(nombre);
		int renglones = renglones(texto, RENGLON);
		boolean alLado = !botones.isEmpty() && renglones >= LARGO && renglones * ALTO + botones.size() * ALTO_BOTON > A_LA_VISTA;
		boolean saldo = !nombre.equals(titulo.strip()) || alLado && LINEA_DE_SALDO.matcher(texto).find();
		Formularios.lista(j, new Aspecto(j, alLado ? "partes" : "listas", cual, dibujada(cual), nombre, "").titulo(saldo), saldo ? LINEA_DE_SALDO.matcher(texto).replaceAll("").strip() : texto, botones, vale, alCerrar);
	}

	private static int renglones(String texto, int letras) {
		return Formularios.sinColor(texto).strip().lines().mapToInt(l -> Math.max(1, Math.ceilDiv(l.length(), letras))).sum();
	}

	/** El título de una ventana de escribir. @param de el de la ventana de la que sale: da el color y la figura */
	static String campos(ServerPlayer j, String de, String titulo) {
		String cual = Titulos.enBedrock(SALDO_DETRAS.matcher(de).replaceFirst("").strip());
		return new Aspecto(j, "campos", cual, dibujada(cual), titulo, "").titulo(false);
	}

	private static String dibujada(String figura) {
		return Misiones.vecinos().contains(figura) ? "calvoscraft/" + figura : "ui/calvos/figura-" + figura.replace('_', '-');
	}

	/** Una lista cualquiera, en tarjetas. Las monedas ya van en la cabecera: se quitan del título y del texto. Los datos que una lista junta con un guion van cada uno en su línea. */
	static void fichas(ServerPlayer j, String figura, String titulo, String texto, List<Boton> botones, BooleanSupplier vale, Runnable alCerrar) {
		String nombre = SALDO_DETRAS.matcher(titulo).replaceFirst("").strip(), cual = figura != null ? figura : Titulos.enBedrock(nombre);
		String cuerpo = LINEA_DE_SALDO.matcher(texto).replaceAll("").strip();
		// Con una sola fila y poco texto, la ventana es más baja.
		Aspecto a = new Aspecto(j, botones.stream().filter(b -> !salida(b)).count() <= POCAS && renglones(cuerpo, ANCHO) <= LARGO - 1 ? "franja" : "fichas", cual, dibujada(cual), nombre, "");
		List<Boton> l = new ArrayList<>();
		l.add(botones.stream().filter(Aspecto::salida).findFirst().map(b -> boton('n', "", Formularios.sinColor(b.texto()), null, b.accion())).orElse(VACIO));
		botones.stream().filter(b -> !salida(b)).forEach(b -> l.add(boton('a', "", RENGLON_NUEVO.matcher(b.texto()).replaceAll("\n§r"), b.imagen(), b.accion())));
		Formularios.lista(j, a.titulo(), cuerpo, l, vale, alCerrar);
	}

	/** El dibujo de una figura de {@link Titulos}, para una tarjeta. */
	static String figura(String cual) {
		return switch (cual) {
			case "launcher" -> "ui/calvos/icono_corona";
			case "mochila" -> "items/bundle";
			default -> cual.startsWith("juego_") ? "ui/calvos/" + cual : "ui/calvos/figura-" + cual.replace('_', '-');
		};
	}

	// --- Lo que lleva -------------------------------------------------------------------------------------------------

	private String leer(String t) {
		return Formularios.texto(this.j, Texto.de(t)).replace("§7", "§r");
	}

	/** Sin colores: el del botón depende de su fondo. */
	private String liso(String t) {
		return Formularios.sinColor(Formularios.texto(this.j, Texto.de(t)));
	}

	private static Boton boton(char papel, String precio, String texto, String imagen, Runnable accion) {
		return new Boton(campos(papel, precio) + (texto.matches("[\\d .]+") ? "§r" : "") + texto, imagen, accion);
	}

	/** Lo que va delante de lo que se lee en un botón: su papel, si lleva precio y el precio. */
	private static String campos(char papel, String precio) {
		return papel + (precio.isEmpty() ? "." : "|") + AvisosBedrock.campo(CIFRA, precio, true);
	}

	Aspecto pestana(String nombre, boolean esta, Runnable abrir) {
		this.pestanas.add(boton(esta ? 's' : 'n', "", this.liso(nombre), null, abrir));
		return this;
	}

	/**
	 * Un artículo y su ficha, que se enseña sin preguntar al servidor.
	 *
	 * @param precio lo que cuesta, o 0
	 * @param estado en lugar del precio, siete letras sin acentos como mucho («Tuyo», «Agotado»), o null
	 * @param puede si lo puede comprar: si no, el precio va en rojo, y el estado, en gris
	 * @param primero si es el que sale al abrir
	 */
	Aspecto articulo(ItemStack ver, String nombre, int precio, String estado, boolean puede, List<Component> que, List<Toque> toques, boolean primero) {
		if (this.puestos.size() >= ARTICULOS * (2 + ACCIONES)) {
			return this;
		}
		StringBuilder texto = new StringBuilder();
		que.forEach(c -> texto.append(texto.isEmpty() ? "" : "\n").append(Formularios.texto(this.j, c).replace("§7", "§r")));
		List<Boton> l = new ArrayList<>(List.of(
			boton(estado != null ? puede ? 't' : 'x' : precio <= 0 ? 'i' : puede ? 'a' : 'r', estado != null ? estado : precio > 0 ? String.valueOf(precio) : "", this.liso(nombre), Formularios.imagen(this.j, ver), () -> {
			}),
			boton('a', "", texto.isEmpty() ? " " : texto.toString(), null, () -> {
			})
		));
		for (int n = 0; n < ACCIONES; n++) {
			l.add(n < toques.size() ? boton(toques.get(n).papel.letra, "", this.liso(toques.get(n).texto), null, toques.get(n).accion) : VACIO);
		}
		this.puestos.addAll(l);
		if (primero || this.entrada == null) {
			this.entrada = l;
		}
		return this;
	}

	/** En el estante, algo que no se vende: al tocarlo se hace en el momento. */
	Aspecto directo(String imagen, String nombre, Runnable accion) {
		this.puestos.add(boton('d', "", this.liso(nombre), imagen, accion));
		for (int n = 0; n <= ACCIONES; n++) {
			this.puestos.add(VACIO);
		}
		return this;
	}

	// --- Mi perfil ----------------------------------------------------------------------------------------------------

	private static String barra(int van, int de) {
		return String.format(Locale.ROOT, BARRA, MenuPerfil.parte(van, de));
	}

	/** Una pestaña, o la campana, que es la última. @param cuantos lo que lleva en su globo rojo, o 0 */
	Aspecto pestana(String nombre, boolean esta, int cuantos, Runnable abrir) {
		this.pestanas.add(boton(esta ? 's' : 'n', cuantos == 0 ? "" : String.valueOf(cuantos), this.liso(nombre), null, abrir));
		return this;
	}

	/** El botón de arriba de una página, o el nombre de un grupo. */
	Aspecto rotulo(String texto, Runnable accion) {
		this.puestos.add(boton('a', "", this.liso(texto), null, accion));
		return this;
	}

	Aspecto rotulo(String texto) {
		return this.rotulo(texto, () -> {
		});
	}

	Aspecto hueco(int cuantos) {
		for (int n = 0; n < cuantos; n++) {
			this.puestos.add(VACIO);
		}
		return this;
	}

	/** Una cosa de una página. Con «van» se ve su barra; con «pulsa», su botón; con «puesto», su interruptor. */
	static final class Cosa {
		private final String imagen, nombre, detalle;
		private final Runnable accion;
		private String precio = "", foto = "", cuenta = "";
		private char como = '.', papel = 'a';

		Cosa(String imagen, String nombre, String detalle, Runnable accion) {
			this.imagen = imagen;
			this.nombre = nombre;
			this.detalle = detalle;
			this.accion = accion;
		}

		Cosa lleva(int van, int de) {
			this.como = '|';
			this.precio = barra(van, de);
			this.cuenta = van + " de " + de;
			return this;
		}

		Cosa pulsa(String texto) {
			this.como = 'p';
			this.cuenta = texto;
			return this;
		}

		/** En grande, a la derecha. */
		Cosa puesto(String texto) {
			this.como = 'c';
			this.cuenta = texto;
			return this;
		}

		Cosa encendida(boolean si) {
			this.como = si ? 'y' : 'n';
			return this;
		}

		/** @param cual la foto de Java (cliente/Fotos.java) @param entera si llena la tarjeta o va a un lado del texto */
		Cosa foto(String cual, boolean entera) {
			String suya = switch (cual) {
				case "regalo" -> "ivy";
				case "registro" -> "fortaleza";
				case "parcela_mediana", "parcela_grande" -> "parcela";
				default -> cual;
			};
			if (HAY_FOTO.computeIfAbsent(suya, c -> Aspecto.class.getResource("/assets/calvoscraft/textures/gui/foto/" + c + ".png") != null)) {
				String ruta = FOTOS + (entera ? "f/" : "l/") + suya;
				this.foto = ruta + "_".repeat(FOTO - ruta.length());
			}
			return this;
		}

		Cosa avisa(boolean si) {
			this.papel = si ? 's' : this.papel;
			return this;
		}

		Cosa apagada(boolean si) {
			this.papel = si ? 'x' : this.papel;
			return this;
		}
	}

	private static final Map<String, Boolean> HAY_FOTO = new ConcurrentHashMap<>();

	Aspecto cosa(Cosa c) {
		// Las cifras van pegadas a la derecha, menos en el progreso, que están bajo la barra (y no pueden empezar por una cifra, o Bedrock no las escribe); el texto de un botón, en medio.
		String cuenta = c.como == '|' && this.reparto == 'p' ? AvisosBedrock.campo(CUENTA, "§r" + c.cuenta, false) : c.como == '|' || c.como == 'c' ? AvisosBedrock.campo(CUENTA, c.cuenta, true) : centrado(CUENTA, c.cuenta);
		String texto = (c.foto.isEmpty() ? "." : "|") + AvisosBedrock.campo(FOTO, c.foto, false) + AvisosBedrock.campo(NOMBRE, this.liso(c.nombre), false) + cuenta + this.leer(c.detalle);
		this.puestos.add(new Boton("" + c.papel + c.como + AvisosBedrock.campo(CIFRA, c.precio, true) + texto, c.imagen, c.accion));
		return this;
	}

	/** Como {@link AvisosBedrock#campo}, con los espacios que hagan falta repartidos a los lados. */
	private static String centrado(int cuanto, String texto) {
		String campo = AvisosBedrock.campo(cuanto, texto, false);
		return campo.endsWith("  ") ? " " + campo.substring(0, campo.length() - 1) : campo;
	}

	/** El siguiente puesto de la ruleta. @param elegido si es la ficha que se está usando @param cuanto lo que hay apostado, o vacío */
	Aspecto casilla(boolean elegido, String cuanto, String imagen, Runnable accion) {
		this.puestos.add(boton(elegido ? 's' : cuanto.isEmpty() ? 'a' : 'b', cuanto, "", imagen, accion));
		return this;
	}

	Aspecto toque(Toque t) {
		this.puestos.add(boton(t.papel.letra, "", this.liso(t.texto), null, t.accion));
		return this;
	}

	// --- Mandarlo -----------------------------------------------------------------------------------------------------

	private String titulo() {
		return this.titulo(true);
	}

	private String titulo(boolean conMonedas) {
		int saldo = Parcelas.cuenta(this.j.getUUID()).monedas;
		String monedas = !conMonedas ? "" : saldo > 9_999_999 ? saldo / 1_000_000 + " M" : String.valueOf(saldo);
		return this.ventana + ":" + enLetras(Titulos.color(this.figura)) + (monedas.isEmpty() ? "." : "|") + AvisosBedrock.campo(CIFRA, monedas, true) + paisaje(Titulos.escena(this.figura)) + this.reparto + marca(this.dibujo) + this.liso(this.nombre);
	}

	/** La letra de un paisaje: la misma que en PAISAJES, en herramientas/ventanas_bedrock.py. */
	private static char paisaje(String escena) {
		return switch (escena) {
			case "amanecer" -> 'a';
			case "barrio" -> 'b';
			case "ciudad" -> 'c';
			case "cumbres" -> 'm';
			case "feria" -> 'f';
			case "noche" -> 'n';
			case "taller" -> 't';
			case "tesoro" -> 's';
			case null, default -> '.';
		};
	}

	/** Un color, con una letra de la «a» a la «p» por cada cifra. */
	private static String enLetras(int color) {
		return String.format(Locale.ROOT, "%06X", color).chars().map(c -> 'a' + Character.digit(c, 16)).collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
	}

	/** La copia de un dibujo que tiene el paquete para las cabeceras, con un nombre que mide siempre lo mismo. */
	private static String marca(String dibujo) {
		String nombre = dibujo.startsWith("calvoscraft/") ? "vecino-" + dibujo.substring(12) : dibujo.substring(dibujo.lastIndexOf('/') + 1);
		return "textures/ui/calvos/m/" + nombre + "_".repeat(Math.max(0, DIBUJO - nombre.length()));
	}

	void mandar(BooleanSupplier vale, Runnable alCerrar) {
		List<Boton> l = new ArrayList<>();
		if (!this.ventana.equals("ruleta")) {
			l.addAll(this.pestanas);
			while (l.size() < PESTANAS) {
				l.add(VACIO);
			}
		}
		if (this.ventana.equals("tienda")) {
			for (int n = 0; n < 2 + ACCIONES; n++) {
				l.add(this.entrada == null ? VACIO : this.entrada.get(n));
			}
		}
		l.addAll(this.puestos);
		while (l.getLast() == VACIO) {
			l.removeLast();
		}
		Formularios.lista(this.j, this.titulo(), this.ventana.equals("perfil") ? this.frase : this.leer("&f" + this.frase), l, vale, alCerrar);
	}
}
