package gg.calvos.craft.juego;

import gg.calvos.craft.Precio;
import gg.calvos.craft.juego.Formularios.Boton;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Cómo se ve un menú en Bedrock cuando no es una lista: una tienda con su ficha, «Mi perfil» con sus páginas, unas tarjetas, o el tapete de la ruleta o de la Veintiuna.
 * Un formulario solo lleva un título, un texto y botones: lo demás va escrito delante de lo que se lee, en campos que miden siempre lo mismo, y lo separa herramientas/ventanas_bedrock.py.
 * Los puestos y los campos son los mismos allí. Nada puede parecer un número: Bedrock lo convertiría y no lo escribiría. Por eso el color va en letras y las cifras llevan un relleno que no se ve.
 */
final class Aspecto {
	/** Las pestañas que se ven, el estante vacío o la campana, y «Volver»: los mismos que en herramientas/ventanas_bedrock.py. */
	private static final int PESTANAS = 8, ESTANTE_VACIO = 6, SALIDA = 7, ARTICULOS = 48, ACCIONES = 3, FICHAS = 50, POCAS = 5, CIFRA = 24, DIBUJO = 24;
	/** Las pestañas que caben en una tienda. */
	static final int EN_FILA = ESTANTE_VACIO;
	/** Lo que miden, en «Mi perfil», la foto, el nombre y lo que va a la derecha de una tarjeta. */
	private static final int FOTO = 33, NOMBRE = 40, CUENTA = 16;
	private static final String FOTOS = "textures/ui/calvos/";
	/** La barra de una tarjeta, en el sitio del precio: justo los bytes de {@link #CIFRA}. */
	private static final String BARRA = "textures/ui/calvos/b/b%02d";
	/** Cómo lleva un botón su precio, o un artículo lo de debajo: no lo lleva, lo lleva además de lo que dice, o no dice nada más. */
	private static final char SIN_PRECIO = '.', AL_LADO = '|', SOLO_PRECIO = 'u';
	/** Cómo va un artículo que no lleva nada debajo y cuyo nombre no cabe en tres renglones de una tarjeta, en un móvil: con el dibujo menor. */
	private static final char NOMBRE_LARGO = 'l';
	private static final int ANCHO_NOMBRE = 72, RENGLONES_NOMBRE = 3;
	private static final Boton VACIO = new Boton(campos('z', SIN_PRECIO, ""), null, () -> {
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
	/** En «Mi perfil», la letra de su página; en una tienda, si lleva toldo. */
	private char reparto = '.';
	private static final char CON_TOLDO = 't', SIN_TOLDO = 's';
	private final List<Boton> pestanas = new ArrayList<>(), puestos = new ArrayList<>();
	/** Lo que se ve en la ficha al abrir, y si es un artículo o solo lo que explica. */
	private List<Boton> entrada;
	private Boton sinNada = VACIO, volver = VACIO;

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
		Aspecto a = new Aspecto(j, "tienda", puesto, "ui/calvos/cara-" + puesto, nombre, frase);
		a.reparto = CON_TOLDO;
		return a;
	}

	/** Lo mismo, donde no atiende nadie: sin toldo, con el paisaje y la figura de su cabecera en Java. */
	static Aspecto taquilla(ServerPlayer j, String figura, String nombre, String frase) {
		Aspecto a = new Aspecto(j, "tienda", figura, dibujada(figura), nombre, frase);
		a.reparto = SIN_TOLDO;
		return a;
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

	/** La mesa de la Veintiuna. Lleva, por este orden, las dos manos, las reglas, las cuatro fichas y tres botones. */
	static Aspecto naipes(ServerPlayer j, String figura, String nombre, String texto) {
		return new Aspecto(j, "naipes", figura, dibujada(figura), nombre, texto);
	}

	// --- Las demás listas ---------------------------------------------------------------------------------------------

	/** Lo que separa dos datos de una ficha, y el guion que lleva delante un precio: la moneda y su cifra no se pueden partir en dos líneas. */
	private static final Pattern RENGLON_NUEVO = Pattern.compile("§r§[7r] - | +(?:§.)*- +(?=(?:§.)*[\uE000-\uF8FF])"), GUION = Pattern.compile(" (?:§.)*- ");
	private static final Pattern SALDO_DETRAS = Pattern.compile("(?:§.)* +[-·] +(?:§.)*\\P{L}+$"), LINEA_DE_SALDO = Pattern.compile("(?m)^(?:§.)*(?:Tus m|M)onedas:.*\\R?"), EN_BLANCO = Pattern.compile("\\n(?:(?:§.)*\\n)+");
	/** Las letras que caben en un renglón de la lista, en qué mide cada renglón y cada botón, lo que se ve sin desplazarla y los renglones que dejan entera la primera fila de fichas. */
	private static final int RENGLON = 50, RENGLON_FICHA = 21, ANCHO = 80, ALTO = 11, ALTO_BOTON = 40, A_LA_VISTA = 195, EN_CORTO = 102, LARGO = 4, SOBRE_FICHAS = 12;

	/**
	 * Si una lista queda mejor como tarjetas: tiene bastantes botones, y todos con su dibujo.
	 */
	static boolean caben(List<Boton> botones) {
		List<Boton> l = botones.stream().filter(b -> !salida(b)).toList();
		return l.size() >= POCAS && l.size() <= FICHAS && l.stream().allMatch(b -> b.imagen() != null) && l.size() >= botones.size() - 1;
	}

	private static boolean salida(Boton b) {
		return vuelve(b) || cierra(b);
	}

	private static boolean vuelve(Boton b) {
		return Formularios.sinColor(b.texto()).equals("Volver");
	}

	private static boolean cierra(Boton b) {
		return Formularios.sinColor(b.texto()).equals("Cerrar");
	}

	/** «Cerrar» sobra, porque ya está el aspa: lo que hacía lo hace ella. */
	private static Runnable alCerrar(List<Boton> botones, Runnable alCerrar) {
		return botones.stream().filter(Aspecto::cierra).findFirst().map(Boton::accion).orElse(alCerrar);
	}

	/**
	 * Una lista de siempre con el color y la figura de su tema en la cabecera. Si el texto dejaría los botones fuera de la vista, va a su lado.
	 *
	 * @param retrato el dibujo de lo que se trata, que se enseña sobre el texto, o null
	 */
	static void lista(ServerPlayer j, String figura, String retrato, String titulo, String texto, List<Boton> todos, BooleanSupplier vale, Runnable alCerrar) {
		List<Boton> botones = new ArrayList<>(todos);
		botones.removeIf(Aspecto::cierra);
		String nombre = SALDO_DETRAS.matcher(titulo).replaceFirst("").strip(), cual = figura != null ? figura : Titulos.enBedrock(nombre);
		int renglones = renglones(texto, RENGLON);
		int mide = renglones * ALTO + botones.size() * ALTO_BOTON;
		boolean alLado = !botones.isEmpty() && (retrato != null || renglones >= LARGO && mide > A_LA_VISTA);
		boolean saldo = !nombre.equals(titulo.strip()) || alLado && LINEA_DE_SALDO.matcher(texto).find();
		if (alLado) {
			// Los dos primeros no salen en la lista: ver APARTE en herramientas/ventanas_bedrock.py.
			Boton volver = botones.stream().filter(Aspecto::vuelve).findFirst().orElse(null);
			botones.remove(volver);
			botones.addAll(0, List.of(aparte(volver == null ? null : "Volver", null, volver == null ? null : volver.accion()), aparte(retrato == null ? null : " ", retrato, null)));
		}
		Formularios.lista(j, new Aspecto(j, alLado ? "partes" : mide <= EN_CORTO ? "cortas" : "listas", cual, dibujada(cual), nombre, "").titulo(saldo), saldo ? LINEA_DE_SALDO.matcher(texto).replaceAll("").strip() : texto, botones, vale, alCerrar(todos, alCerrar));
	}

	private static Boton aparte(String texto, String imagen, Runnable accion) {
		return boton('~', texto == null ? "" : "|", texto == null ? "" : texto, imagen, accion == null ? () -> {
		} : accion);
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
		if (renglones(cuerpo, ANCHO) > SOBRE_FICHAS) { // Si no, las primeras fichas saldrían cortadas por abajo.
			cuerpo = EN_BLANCO.matcher(cuerpo).replaceAll("\n");
		}
		// Con una sola fila y poco texto, la ventana es más baja.
		Aspecto a = new Aspecto(j, botones.stream().filter(b -> !salida(b)).count() <= POCAS && renglones(cuerpo, ANCHO) <= LARGO - 1 ? "franja" : "fichas", cual, dibujada(cual), nombre, "");
		List<Boton> l = new ArrayList<>();
		l.add(botones.stream().filter(Aspecto::vuelve).findFirst().map(b -> boton('n', "", "Volver", null, b.accion())).orElse(VACIO));
		botones.stream().filter(b -> !salida(b)).forEach(b -> l.add(boton('a', "", enRenglones(b.texto()), b.imagen(), b.accion())));
		Formularios.lista(j, a.titulo(), cuerpo, l, vale, alCerrar(botones, alCerrar));
	}

	/** Dos datos que no caben en el mismo renglón de una tarjeta van cada uno en el suyo, sin el guion que los separa. */
	private static String enRenglones(String texto) {
		return RENGLON_NUEVO.matcher(texto).replaceAll("\n§r").lines().map(l -> Formularios.sinColor(l).length() > RENGLON_FICHA ? GUION.matcher(l).replaceAll("\n§r") : l).collect(Collectors.joining("\n"));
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
		return boton(papel, precio.isEmpty() ? SIN_PRECIO : AL_LADO, precio, texto, imagen, accion);
	}

	private static Boton boton(char papel, char como, String precio, String texto, String imagen, Runnable accion) {
		// Bedrock no escribe lo que empieza por una cifra.
		return new Boton(campos(papel, como, precio) + (!texto.isEmpty() && Character.isDigit(texto.charAt(0)) ? "§r" : "") + texto, imagen, accion);
	}

	/** Un campo que siempre mide lo mismo. FormulariosGeyser manda dobles los «%»: el relleno es menor para que siga midiéndolo. */
	private static String campo(int cuanto, String texto, boolean detras) {
		return AvisosBedrock.campo(cuanto - (int) texto.chars().filter(c -> c == '%').count(), texto, detras);
	}

	/** Lo que va delante de lo que se lee en un botón: su papel, si lleva precio, si es el que se acaba de tocar y el precio. */
	private static String campos(char papel, char como, String precio) {
		return "" + papel + como + SIN_FOCO + campo(CIFRA, precio, true);
	}

	// --- El botón que se acaba de tocar: ver Formularios.conFoco ------------------------------------------------------

	/** Dónde va en los campos, lo que lleva y, en las listas que solo tienen texto, lo que se añade al final, que no se ve: TOCADO, en herramientas/ventanas_bedrock.py. */
	private static final int FOCO = 2;
	private static final char SIN_FOCO = 'n', CON_FOCO = 't';
	private static final String TOCADO = "§k§r";
	private static final Set<String> SOLO_TEXTO = Set.of("listas", "cortas", "partes");

	/** El botón que en la ventana nueva queda donde estaba ese. En una tienda, la ficha que se ve al abrir es la del artículo que se tenía elegido. */
	static int mismoSitio(String titulo, int cual) {
		int puesto = cual - PESTANAS, de = 2 + ACCIONES;
		return titulo.startsWith("tienda:") && puesto >= de && puesto % de >= 2 ? PESTANAS + puesto % de : cual;
	}

	/** El mismo botón, marcado, o null si no conviene: en una lista que ha cambiado, o que vuelve a empezar por arriba, en ese puesto puede haber otra cosa. @param igual si dice lo mismo que el que se tocó */
	static Boton conFoco(String titulo, int cual, Boton b, boolean igual) {
		boolean suelta = SOLO_TEXTO.contains(titulo.substring(0, titulo.indexOf(':'))) && !b.texto().startsWith("~");
		if (b == VACIO || (suelta || titulo.startsWith("fichas:")) && !igual) {
			return null;
		}
		return new Boton(suelta ? b.texto() + TOCADO : b.texto().substring(0, FOCO) + CON_FOCO + b.texto().substring(FOCO + 1), b.imagen(), b.accion());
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
		return this.articulo(estado != null ? estado.isEmpty() ? 'i' : puede ? 't' : 'x' : precio <= 0 ? 'i' : puede ? 'a' : 'r', estado != null ? estado : precio > 0 ? Texto.numero(precio) : "", nombre, Formularios.imagen(this.j, ver), que, toques, primero);
	}

	/** Un artículo con lo que lleve debajo ya escrito. @param papel «a», un precio; «r», uno que no puede pagar; «t», en verde; «x», apagado, o «i», nada */
	Aspecto articulo(char papel, String debajo, String nombre, String imagen, List<Component> que, List<Toque> toques, boolean primero) {
		return this.articulo(papel, debajo, nombre, imagen, null, que, toques, primero);
	}

	/** @param foto la que se ve en su ficha en lugar del dibujo, con su propio fondo, o null */
	Aspecto articulo(char papel, String debajo, String nombre, String imagen, String foto, List<Component> que, List<Toque> toques, boolean primero) {
		if (this.puestos.size() >= ARTICULOS * (2 + ACCIONES)) {
			return this;
		}
		List<Boton> l = this.ficha(debajo.isEmpty() && papel != 'd' ? 'i' : papel, debajo, nombre, imagen, foto, que, toques);
		this.puestos.addAll(l);
		if (primero || this.entrada == null) {
			this.entrada = l;
		}
		return this;
	}

	/** Lo que se ve en la ficha al abrir si no se elige ningún artículo. Va antes que ellos. */
	Aspecto entrada(String nombre, String imagen, List<Component> que, List<Toque> toques) {
		return this.entrada(nombre, imagen, null, que, toques);
	}

	/** @param foto como en {@link #articulo(char, String, String, String, String, List, List, boolean)} */
	Aspecto entrada(String nombre, String imagen, String foto, List<Component> que, List<Toque> toques) {
		this.entrada = this.ficha('i', "", nombre, imagen, foto, que, toques);
		return this;
	}

	/** El botón de la cabecera, junto a las monedas: a la ventana de la que se viene. */
	Aspecto volver(Runnable accion) {
		this.volver = boton('n', "", "Volver", null, accion);
		return this;
	}

	/** Lo que se lee en el estante de una tienda cuando no hay nada. */
	Aspecto sinNada(String texto, String imagen) {
		this.sinNada = boton('n', "", texto, imagen, () -> {
		});
		return this;
	}

	/** Lo que se lee bajo el dibujo de lo que ya es suyo: con su marca, si además lo lleva puesto. */
	String tuyo(boolean puesto) {
		return puesto ? this.leer("✔") + " En uso" : "Tuyo";
	}

	private static boolean largo(String nombre) {
		int renglones = 1, van = 0;
		for (String palabra : nombre.split("[ \n]")) {
			int ancho = Ganadores.Ganado.ancho(palabra + " ");
			if (van > 0 && van + ancho > ANCHO_NOMBRE) {
				renglones++;
				van = 0;
			}
			van += ancho;
		}
		return renglones > RENGLONES_NOMBRE;
	}

	private List<Boton> ficha(char papel, String debajo, String nombre, String imagen, String foto, List<Component> que, List<Toque> toques) {
		StringBuilder texto = new StringBuilder();
		que.forEach(c -> texto.append(texto.isEmpty() ? "" : "\n").append(Formularios.texto(this.j, c).replace("§7", "§r")));
		String n = this.liso(nombre);
		List<Boton> l = new ArrayList<>(List.of(
			boton(papel, !debajo.isEmpty() ? AL_LADO : largo(n) ? NOMBRE_LARGO : SIN_PRECIO, debajo, n, imagen, () -> {
			}),
			boton('a', "", texto.isEmpty() ? " " : texto.toString(), foto, () -> {
			})
		));
		for (int k = 0; k < ACCIONES; k++) {
			l.add(k < toques.size() ? this.conPrecio(toques.get(k)) : VACIO);
		}
		return l;
	}

	/** Un botón de una ficha. Su precio viaja aparte, sin la moneda: se dibuja sobre oscuro, a la derecha o, si no dice nada más, en el centro. */
	private Boton conPrecio(Toque t) {
		String[] partes = Precio.partes(t.texto);
		String cuesta = partes == null ? t.texto : partes[1], que = partes == null ? "" : partes[0];
		boolean monedas = cuesta.matches("¤\\d[\\d \u202F]*");
		return boton(t.papel.letra, !monedas ? SIN_PRECIO : que.isEmpty() ? SOLO_PRECIO : AL_LADO, monedas ? cuesta.substring(1) : "", this.liso(monedas ? que : partes == null ? t.texto : que + " " + cuesta), null, t.accion);
	}

	/** En el estante, algo que no se vende: al tocarlo se hace en el momento. */
	Aspecto directo(String imagen, String nombre, Runnable accion) {
		return this.directo(imagen, nombre, "", accion);
	}

	/** @param debajo lo que se lee bajo su nombre */
	Aspecto directo(String imagen, String nombre, String debajo, Runnable accion) {
		if (this.puestos.size() >= ARTICULOS * (2 + ACCIONES)) {
			return this;
		}
		this.puestos.add(boton(debajo.isEmpty() ? 'd' : 'e', debajo, this.liso(nombre), imagen, accion));
		for (int n = 0; n <= ACCIONES; n++) {
			this.puestos.add(VACIO);
		}
		return this;
	}

	/** Un objeto que se coge al tocarlo, con cuántos van. */
	Aspecto objeto(ItemStack i, Runnable accion) {
		return this.directo(Formularios.imagen(this.j, i), cuantos(this.j, i), accion);
	}

	static String cuantos(ServerPlayer j, ItemStack i) {
		return Toldo.nombre(j, i) + (i.getCount() > 1 ? " ×" + i.getCount() : "");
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
				case "juego_creeper" -> "asalto";
				case Contrarreloj.FIGURA -> "crono_rio";
				default -> cual;
			};
			// Las mismas que deja fuera ventanas_bedrock.py: una ruta más larga que su campo no se puede escribir.
			if (!suya.startsWith("juego_") && !suya.startsWith("mueble_") && suya.length() <= FOTO - FOTOS.length() - 2 && HAY_FOTO.computeIfAbsent(suya, c -> Aspecto.class.getResource("/assets/calvoscraft/textures/gui/foto/" + c + ".png") != null)) {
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
		String cuenta = c.como == '|' && this.reparto == 'p' ? campo(CUENTA, "§r" + c.cuenta, false) : c.como == '|' || c.como == 'c' ? campo(CUENTA, c.cuenta, true) : centrado(CUENTA, c.cuenta);
		String texto = (c.foto.isEmpty() ? "." : "|") + campo(FOTO, c.foto, false) + campo(NOMBRE, this.liso(c.nombre), false) + cuenta + this.leer(c.detalle);
		this.puestos.add(new Boton("" + c.papel + c.como + SIN_FOCO + campo(CIFRA, c.precio, true) + texto, c.imagen, c.accion));
		return this;
	}

	/** Como {@link AvisosBedrock#campo}, con los espacios que hagan falta repartidos a los lados. */
	private static String centrado(int cuanto, String texto) {
		String campo = campo(cuanto, texto, false);
		return campo.endsWith("  ") ? " " + campo.substring(0, campo.length() - 1) : campo;
	}

	/** La siguiente casilla del tapete. @param lineas las fichas que lleva en sus bordes: 1, a la izquierda; 2, debajo, y 4, en la esquina @param cuanto lo que hay apostado en ella, o vacío */
	Aspecto casilla(int lineas, String cuanto, Runnable accion) {
		this.puestos.add(boton((char) ('a' + (cuanto.isEmpty() ? 0 : 1) + 2 * lineas), cuanto, "", null, accion));
		return this;
	}

	/** El siguiente puesto de la ruleta. @param elegido si es la ficha que se está usando @param cuanto lo que hay apostado, o vacío */
	Aspecto casilla(boolean elegido, String cuanto, String imagen, Runnable accion) {
		this.puestos.add(boton(elegido ? 's' : cuanto.isEmpty() ? 'a' : 'b', cuanto, "", imagen, accion));
		return this;
	}

	// --- La Veintiuna -------------------------------------------------------------------------------------------------

	/** Las cartas que caben en una mano. */
	private static final int CARTAS = 8;

	/** Una mano: de quién es, lo que suma (0, si aún no hay cartas) y sus cartas, del 0 al 52. */
	record Mano(String quien, int suma, List<Integer> cartas) {
	}

	/** Las dos manos y, si no hay ninguna en la mesa, las reglas. */
	Aspecto manos(Mano suya, Mano mia, String reglas) {
		for (Mano m : List.of(suya, mia)) {
			this.puestos.add(m.cartas.isEmpty() ? VACIO : boton(m.suma > 21 ? 'x' : m.suma == 21 ? 's' : 'a', String.valueOf(m.suma), this.liso(m.quien), null, () -> {
			}));
		}
		for (Mano m : List.of(suya, mia)) {
			List<Integer> l = m.cartas.subList(Math.max(0, m.cartas.size() - CARTAS), m.cartas.size());
			l.forEach(c -> this.puestos.add(boton('a', "", " ", String.format(Locale.ROOT, "ui/calvos/n/c%02d", c), () -> {
			})));
			this.hueco(CARTAS - l.size());
		}
		return suya.cartas.isEmpty() && mia.cartas.isEmpty() ? this.rotulo(reglas) : this.hueco(1);
	}

	Aspecto toque(Toque t) {
		this.puestos.add(this.conPrecio(t));
		return this;
	}

	// --- Mandarlo -----------------------------------------------------------------------------------------------------

	private String titulo() {
		return this.titulo(true);
	}

	private String titulo(boolean conMonedas) {
		int saldo = Parcelas.cuenta(this.j.getUUID()).monedas;
		String monedas = !conMonedas ? "" : saldo > 9_999_999 ? saldo / 1_000_000 + " M" : Texto.numero(saldo);
		return this.ventana + ":" + enLetras(Titulos.color(this.figura)) + (monedas.isEmpty() ? "." : "|") + campo(CIFRA, monedas, true) + paisaje(Titulos.escena(this.figura)) + this.reparto + marca(this.dibujo) + this.liso(this.nombre);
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
		if (!this.ventana.equals("ruleta") && !this.ventana.equals("naipes")) {
			l.addAll(this.pestanas);
			while (l.size() < PESTANAS) {
				l.add(VACIO);
			}
			l.set(SALIDA, this.volver);
		}
		if (this.ventana.equals("tienda")) {
			l.set(ESTANTE_VACIO, this.puestos.isEmpty() ? this.sinNada : VACIO);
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
