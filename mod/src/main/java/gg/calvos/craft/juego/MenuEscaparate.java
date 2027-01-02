package gg.calvos.craft.juego;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import gg.calvos.craft.Marca;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Una tienda en la que cada artículo se ve en grande: gira sobre una tarima, solo o puesto en la espalda del jugador, con su ficha al lado y todos debajo, en un estante y con su precio.
 * Abajo, «Cerrar» y lo principal; entre el estante y el pie, lo demás que se puede hacer con él y las páginas. Si no hay nada que poner ahí, la escena y la ficha crecen.
 * Ocupa también el sitio del inventario, que aquí no se ve. El dibujo y las posturas salen de herramientas/generar_escaparate.py.
 */
abstract class MenuEscaparate extends Botonera {
	/** Las mismas cifras que en el generador. */
	private static final int PASOS = 90, VISTA = 29, CRECE = 18;
	private static final Lamina LAMINA = new Lamina("menu_escaparate.json", "escaparate");
	private static final int CLARO = 0xF4F7FF, SUAVE = 0xC9D3EA, APAGADO = 0xA5B4D4, TINTA = 0x3A2408, ORO = 0xFFD66E, REBAJA = 0x7FE09A;
	/** La ficha de la derecha: dónde empieza el texto y lo que puede medir. Con la escena alta caben dos renglones más. */
	private static final int FICHA = 102, ANCHO = 65, RENGLONES = 8;
	private static final int POR_FILA = 9;
	/** En qué casillas del estante va cada artículo, según cuántos haya: a la misma distancia del centro por los dos lados. */
	private static final int[][] COLUMNAS = {{4}, {3, 5}, {2, 4, 6}, {1, 3, 5, 7}, {0, 2, 4, 6, 8}, {1, 2, 3, 5, 6, 7}, {1, 2, 3, 4, 5, 6, 7}, {0, 1, 2, 3, 5, 6, 7, 8}, {0, 1, 2, 3, 4, 5, 6, 7, 8}};
	/** Dónde empieza cada pestaña y cuánto mide, según cuántas haya: las mismas medidas que en el generador. */
	private static final int[][] DOS = {{5, 81}, {90, 81}}, TRES = {{5, 54}, {61, 54}, {117, 54}}, CUATRO = {{5, 37}, {44, 32}, {78, 45}, {125, 46}};
	/** Desde este precio hay que hacer clic dos veces, como en el resto de las tiendas. */
	protected static final int CARO = Compras.CARO;

	/**
	 * @param tipo la línea bajo el nombre, de ese color; @param icono el de la tira; @param vista el de herramientas/generar_escaparate.py
	 * @param tela el color de lo que va teñido, o -1; @param suyo si ya lo tiene
	 */
	record Articulo(String clave, String nombre, String tipo, int color, String que, ItemStack icono, String vista, int tela, boolean suyo) {
	}

	/** Oro, lo principal; azul, lo demás que se puede hacer, del color del puesto; gris, lo que ahora no. El verde solo lo lleva el botón que espera el segundo clic. */
	enum Tono { ORO, VERDE, GRIS, AZUL }

	/** Un botón. El primero es el principal y va en el pie; los demás, en la franja de debajo del estante. */
	record Accion(String texto, Tono tono, Consumer<ServerPlayer> hacer) {
	}

	/** Un sitio de la franja. @param dibujo lo que mide su imagen @param columna la primera de sus casillas */
	private record Sitio(double x, double ancho, int dibujo, int columna, int casillas) {
	}

	/** La franja: dónde empieza el dibujo de sus botones y su primera casilla. */
	private static final double FRANJA = 179;
	private static final int MEDIO = HUECOS + 2 * POR_FILA;
	private static final List<Sitio> SOLO = List.of(new Sitio(5, 166, 166, 0, 9)), MITADES = List.of(new Sitio(5, 82, 82, 0, 4), new Sitio(89, 82, 82, 5, 4)),
		TERCIOS = List.of(new Sitio(5, 53, 53, 0, 3), new Sitio(61.5, 53, 54, 3, 3), new Sitio(118, 53, 53, 6, 3)), CON_PAGINAS = List.of(new Sitio(5, 109.5, 110, 0, 6), TERCIOS.get(2));
	/** Lo que mide cada flecha de las páginas. */
	private static final int FLECHA = 15;

	protected int pestana;
	/** Lo que dice quien atiende mientras no haya otra cosa que contestar. */
	protected String saludo = "";
	private String elegido;
	private String armado;
	private int paso;
	/** Si no hay nada que poner en la franja, se pinche lo que se pinche. */
	private boolean alta;
	/** En Bedrock: si está eligiendo el color. */
	private boolean colores;
	private final ResolvableProfile cara;

	protected MenuEscaparate(int id, Inventory inventario, ServerPlayer j, int pestana, String elegido) {
		super(id, inventario, j);
		// Sin la firma, que abulta el doble que la skin y aquí no hace falta: se manda en cada paso de la vuelta.
		var piel = ImmutableMultimap.<String, Property>builder();
		j.getGameProfile().properties().get("textures").forEach(t -> piel.put("textures", new Property("textures", t.value())));
		this.cara = ResolvableProfile.createResolved(new GameProfile(j.getUUID(), j.getGameProfile().name(), new PropertyMap(piel.build())));
		this.pestana = pestana;
		this.elegido = elegido;
	}

	/** Dibujado, con los gráficos del servidor; en Bedrock, los mismos artículos y botones en una lista. En Java sin ellos no hay escaparate, sino ventanas. */
	static boolean cabe(ServerPlayer j) {
		return Formularios.usa(j) || gg.calvos.craft.PaqueteRecursos.tiene(j) || VentanaDeMenu.usa(j);
	}

	/** Lo abre con esa frase de quien atiende. @param crear con su número y el inventario */
	static void recibir(ServerPlayer j, String frase, BiFunction<Integer, Inventory, MenuEscaparate> crear) {
		mostrar(j, frase, (id, inventario) -> {
			MenuEscaparate m = crear.apply(id, inventario);
			m.saludo = frase;
			return m;
		});
	}

	/** La clave del puesto y su nombre. */
	protected abstract String puesto();

	protected abstract String nombre();

	protected abstract String quien();

	protected abstract List<String> pestanas();

	protected abstract List<Articulo> articulos();

	/** Tres como mucho si hay varias páginas, y cuatro si no las hay. En Bedrock, siempre tres. */
	protected abstract List<Accion> acciones(Articulo a);

	/** Lo que va en su etiqueta: su precio, 0 si solo se gana o -1 si no se compra. */
	protected int cuesta(Articulo a) {
		return -1;
	}

	/** Lo que va en su etiqueta si no se compra: cuántos tiene de los que hay dentro, o vacío. */
	protected String cuenta(Articulo a) {
		return "";
	}

	/** Lo que cuesta sin descuento. */
	protected int antes(Articulo a) {
		return this.cuesta(a);
	}

	private boolean rebajado(Articulo a) {
		return this.cuesta(a) >= 0 && !a.suyo && this.cuesta(a) < this.antes(a);
	}

	/** En la lista de Bedrock, lo que distingue a ese artículo antes de su precio, o nada. */
	protected String detalle(Articulo a) {
		return "";
	}

	/** Lo que se prueba el jugador: cómo va en su espalda. Null si no es para llevar puesto, y entonces gira solo. */
	protected Puesta puesta(Articulo a) {
		return null;
	}

	/** El color de su casilla mientras no es suyo, o -1. */
	protected int fondo(Articulo a) {
		return -1;
	}

	/** Lo que alimenta, en medios muslos de la barra del juego, o 0 si no se come. */
	protected int hambre(Articulo a) {
		return 0;
	}

	/** El color elegido de los doce, o -1 si lo que se ve no se tiñe. */
	protected int tinte() {
		return -1;
	}

	protected void tenir(int color) {
	}

	protected final Articulo elegido() {
		List<Articulo> l = this.articulos();
		return l.stream().filter(a -> a.clave.equals(this.elegido)).findFirst().orElse(l.getFirst());
	}

	private int paginas() {
		return Math.ceilDiv(this.articulos().size(), POR_FILA);
	}

	/** Cuántos van en cada una: repartidos, para que la última no se quede casi vacía. */
	private int porPagina() {
		return Math.ceilDiv(this.articulos().size(), this.paginas());
	}

	/** La del elegido. */
	private int pagina() {
		return this.articulos().stream().map(Articulo::clave).toList().indexOf(this.elegido().clave) / this.porPagina();
	}

	private List<Articulo> visibles() {
		List<Articulo> l = this.articulos();
		int caben = this.porPagina(), desde = this.pagina() * caben;
		return l.subList(desde, Math.min(l.size(), desde + caben));
	}

	/** La de al lado; tras la última, la primera. */
	private void pasar(int cuanto) {
		this.elegir(this.articulos().get(Math.floorMod(this.pagina() + cuanto, this.paginas()) * this.porPagina()).clave);
	}

	/** El botón de algo que se paga. Tras el primer clic en algo caro, él mismo pide el segundo: cambia de texto y de color donde se acaba de pulsar. @param cual lo mismo que en {@link #seguro} @param cuanto lo que se paga, con su moneda */
	protected final Accion cobrar(String cual, String texto, String cuanto, Tono tono, Consumer<ServerPlayer> hacer) {
		return cual.equals(this.armado) ? new Accion(this.confirma(cuanto), Tono.VERDE, hacer) : new Accion(texto, tono, hacer);
	}

	protected final int tengo() {
		return Parcelas.cuenta(this.jugador.getUUID()).monedas;
	}

	/** @param cual lo que se confirma con otro clic @param queda lo que se lee arriba mientras tanto @return si ya se puede cobrar */
	protected final boolean seguro(String cual, String queda) {
		if (cual.equals(this.armado)) {
			this.armado = null;
			return true;
		}
		this.armado = cual;
		this.contestar(queda);
		return false;
	}

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Chat.vecino(this.quien(), frase));
	}

	@Override
	protected int tono() {
		return Toldo.color(this.puesto());
	}

	@Override
	protected void soltar() {
		this.armado = null;
	}

	@Override
	protected String alVolver() {
		return this.saludo;
	}

	// --- El dibujo ---------------------------------------------------------------------------------------------

	private static JsonObject datos() {
		return LAMINA.datos;
	}

	private static String clase(Tono t) {
		return t.name().toLowerCase(java.util.Locale.ROOT);
	}

	/** La casilla que hay bajo ese punto. */
	private static int columna(double x) {
		return (int) Math.round((x - 7) / 18);
	}

	private double[] deLaPestana(int k) {
		int[] c = (switch (this.pestanas().size()) {
			case 2 -> DOS;
			case 3 -> TRES;
			default -> CUATRO;
		})[k];
		return new double[] {c[0], c[1]};
	}

	@Override
	protected Component titulo(String frase) {
		if (this.tactil) {
			return Compras.titulo(this.jugador, this.nombre());
		}
		var d = datos();
		Articulo a = this.elegido();
		int color = this.tono();
		MutableComponent t = Toldo.cabecera(this.jugador, this.puesto(), this.nombre(), frase, false).append(LAMINA.pieza(d.getAsJsonObject("cuerpo").getAsJsonArray(this.puesto()).get(this.fila()).getAsString()));
		List<String> pestanas = this.pestanas();
		boolean estrecha = pestanas.size() > 3;
		for (int k = 0; k < pestanas.size(); k++) {
			double[] c = this.deLaPestana(k);
			boolean esta = k == this.pestana;
			t.append(LAMINA.en(d.getAsJsonObject("pestana").getAsJsonObject(esta ? "elegida" : this.puesto()).get(String.valueOf((int) c[1])).getAsString(), (int) c[0], (int) c[1] + 1, 0xFFFFFF))
				.append(LAMINA.centrar(estrecha ? "escaparate_pestana_chica" : "escaparate_pestana", estrecha ? 6 : 7, c[0] + c[1] / 2, pestanas.get(k), esta ? TINTA : CLARO));
		}
		List<Articulo> l = this.visibles();
		for (int n = 0; n < l.size(); n++) {
			Articulo x = l.get(n);
			int columna = COLUMNAS[l.size() - 1][n];
			this.etiqueta(t, columna, x);
			if (this.fondo(x) >= 0) {
				t.append(this.casilla("material", columna, this.fondo(x)));
			}
			if (x.clave.equals(a.clave)) {
				t.append(this.casilla("cerco", columna, ORO));
			}
		}
		List<String> nombre = LAMINA.partir(a.nombre, 8.5, ANCHO);
		for (int k = 0; k < Math.min(2, nombre.size()); k++) {
			t.append(LAMINA.escribir("escaparate_nombre" + (nombre.size() == 1 ? 1 : k), 8.5, FICHA, nombre.get(k), CLARO));
		}
		t.append(this.rebajado(a) ? LAMINA.escribir("escaparate_tipo", 5.8, FICHA, "Antes, ¤" + this.antes(a), REBAJA) : LAMINA.escribir("escaparate_tipo", 5.8, FICHA, a.tipo, a.color));
		if (this.tinte() >= 0) {
			t.append(LAMINA.pieza(d.get("colores").getAsString())).append(LAMINA.en(d.getAsJsonArray("color").get(this.tinte() / 4).getAsString(), 100 + 17 * (this.tinte() % 4), 17, 0xFFFFFF));
		} else {
			List<String> que = LAMINA.partir(a.que, 6, ANCHO);
			for (int k = 0; k < Math.min(RENGLONES + 2 * this.fila(), que.size()); k++) {
				t.append(LAMINA.escribir("escaparate_linea" + k, 6, FICHA, que.get(k), SUAVE));
			}
		}
		int medios = this.hambre(a);
		if (medios > 0) {
			JsonArray muslos = d.getAsJsonArray("hambre").get(this.fila()).getAsJsonArray();
			t.append(LAMINA.escribir("escaparate_recupera" + this.fila(), 5.8, FICHA, "Recupera", SUAVE));
			for (int k = 0; 2 * k < medios; k++) {
				t.append(LAMINA.en(muslos.get(0).getAsString(), FICHA + 8 * k, 9, 0xFFFFFF)).append(LAMINA.en(muslos.get(medios - 2 * k > 1 ? 1 : 2).getAsString(), FICHA + 8 * k, 8, 0xFFFFFF));
			}
		}
		List<Accion> acciones = this.acciones(a);
		for (int k = 1; k < acciones.size(); k++) {
			this.franja(t, this.sitios(acciones.size() - 1).get(k - 1), acciones.get(k), color);
		}
		if (this.paginas() > 1) {
			this.paginador(t, this.sitios(acciones.size() - 1).getLast(), color);
		}
		Accion principal = acciones.getFirst();
		return t.append(this.pieSalir()).append(Pie.principal(true, switch (principal.tono) {
			case ORO -> Pie.ACEPTAR;
			case VERDE -> Pie.ENTREGAR;
			case GRIS -> Pie.DEJAR;
			case AZUL -> Pie.OTRO;
		}, principal.texto, color));
	}

	/** Cuántas filas de casillas baja el estante. */
	private int fila() {
		return this.alta ? 1 : 0;
	}

	/** Los sitios de la franja para esos botones y, al final, las páginas si las hay. */
	private List<Sitio> sitios(int botones) {
		boolean paginas = this.paginas() > 1;
		return switch (botones + (paginas ? 1 : 0)) {
			case 1 -> SOLO;
			case 2 -> paginas ? CON_PAGINAS : MITADES;
			default -> TERCIOS;
		};
	}

	private void franja(MutableComponent t, Sitio s, Accion x, int color) {
		boolean verde = x.tono == Tono.VERDE, gris = x.tono == Tono.GRIS;
		String texto = LAMINA.ancho(x.texto, 6) > s.ancho - 8 ? breve(x.texto) : x.texto;
		double cabe = s.ancho - 7;
		int letra = LAMINA.ancho(texto, 7) <= cabe ? 7 : LAMINA.ancho(texto, 6) <= cabe ? 6 : 5;
		t.append(LAMINA.en(datos().getAsJsonObject("botones").getAsJsonObject(verde ? "verde" : gris ? "gris" : "otro").get(String.valueOf(s.dibujo)).getAsString(), (int) s.x, s.dibujo + 1, verde || gris ? 0xFFFFFF : Pie.claro(color)))
			.append(LAMINA.centrar("escaparate_boton" + (letra == 7 ? "" : letra == 6 ? "_chico" : "_menudo"), letra, s.x + s.ancho / 2, LAMINA.recortar(texto, letra, s.ancho - 2), verde ? TINTA : gris ? APAGADO : CLARO));
	}

	private void paginador(MutableComponent t, Sitio s, int color) {
		var flechas = datos().getAsJsonArray("flecha");
		t.append(LAMINA.en(datos().getAsJsonObject("pildora").get(String.valueOf(s.dibujo)).getAsString(), (int) s.x, s.dibujo + 1, 0xFFFFFF));
		for (int k = 0; k < 2; k++) {
			int x = (int) (k == 0 ? s.x : s.x + s.ancho - FLECHA);
			t.append(LAMINA.en(flechas.get(0).getAsString(), x, FLECHA + 1, Pie.claro(color))).append(LAMINA.en(flechas.get(1 + k).getAsString(), x, FLECHA + 1, 0xFFFFFF));
		}
		t.append(LAMINA.centrar("escaparate_boton_chico", 6, s.x + s.ancho / 2, (s.ancho > 100 ? "Página " : "") + (this.pagina() + 1) + " de " + this.paginas(), CLARO));
	}

	private void etiqueta(MutableComponent t, int columna, Articulo a) {
		int precio = this.cuesta(a);
		String cuenta = this.cuenta(a);
		if (precio < 0 && !a.suyo && cuenta.isEmpty()) {
			return;
		}
		t.append(LAMINA.en(datos().getAsJsonArray("etiquetas").get(this.fila()).getAsJsonObject().get(a.suyo ? "tuyo" : precio < 0 ? "cuenta" : precio == 0 ? "premio" : "precio").getAsString(), 7 + 18 * columna, 18, 0xFFFFFF));
		if (a.suyo || precio == 0) {
			return;
		}
		boolean largo = precio > 9_999;
		t.append(precio < 0 ? LAMINA.centrar("escaparate_cuenta" + this.fila(), 5, 16 + 18 * columna, cuenta, CLARO)
			: LAMINA.centrar((largo ? "escaparate_precio_largo" : "escaparate_precio") + this.fila(), largo ? 5 : 6, 16 + 18 * columna, String.valueOf(precio), precio > this.tengo() ? Toldo.GRIS : this.rebajado(a) ? REBAJA : ORO));
	}

	private MutableComponent casilla(String cual, int columna, int color) {
		return LAMINA.en(datos().getAsJsonArray(cual).get(this.fila()).getAsString(), 7 + 18 * columna, 18, color);
	}

	// --- Con el modpack, en su ventana (cliente/TiendaPropia.java) ---------------------------------------------------

	@Override
	protected boolean enVentana() {
		return true;
	}

	@Override
	protected VentanaDeMenu ventana(String frase) {
		List<String> pestanas = this.pestanas();
		String elegido = this.elegido().clave;
		VentanaDeMenu v = new VentanaDeMenu(this.jugador, "tienda", this.puesto(), this.nombre()).dato("color", this.tono()).dato("quien", this.quien()).dato("monedas", this.tengo())
			.dato("elegido", elegido).dato(frase.equals(this.saludo) ? "saluda" : "dice", frase).dato("pestanas", String.join("/", pestanas)).dato("pestana", this.pestana)
			.hace("pestana", IntStream.range(0, pestanas.size()).mapToObj(k -> (Runnable) () -> this.irA(k)).toArray(Runnable[]::new)).hace("elige", () -> this.elegir(this.elegido));
		if (this.tinte() >= 0) {
			v.dato("tinte", this.tinte()).dato("tintes", String.join("/", Mochila.COLORES.values().stream().map(String::valueOf).toList())).dato("colores", String.join("/", Mochila.COLORES.keySet()))
				.hace("tinte", IntStream.range(0, Mochila.COLORES.size()).mapToObj(k -> (Runnable) () -> this.tenir(k)).toArray(Runnable[]::new));
		}
		for (Articulo a : this.articulos()) {
			int precio = this.cuesta(a);
			Puesta p = this.puesta(a);
			List<String> como = new ArrayList<>(List.of(VentanaDeMenu.marca("tipo", a.tipo), VentanaDeMenu.marca("color", a.color), VentanaDeMenu.marca("vista", a.vista)));
			BiConsumer<String, Object> dato = (clave, valor) -> como.add(VentanaDeMenu.marca(clave, valor));
			if (a.suyo) {
				dato.accept("suyo", "");
			} else if (precio >= 0) {
				dato.accept("cuesta", precio);
			}
			if (this.rebajado(a)) {
				dato.accept("antes", this.antes(a));
			}
			if (!this.cuenta(a).isEmpty()) {
				dato.accept("cuenta", this.cuenta(a));
			}
			if (this.fondo(a) >= 0) {
				dato.accept("fondo", this.fondo(a));
			}
			if (this.hambre(a) > 0) {
				dato.accept("hambre", this.hambre(a));
			}
			if (p != null) {
				dato.accept("espalda", p.modelo() + "," + p.color() + "," + p.baja());
			}
			List<Accion> acciones = this.acciones(a);
			for (int k = 0; k < acciones.size(); k++) {
				dato.accept("a" + k, acciones.get(k).tono + " " + acciones.get(k).texto);
			}
			v.cosa(a.clave, a.nombre, a.que, a.icono, String.join(";", como), acciones.stream().map(x -> (Runnable) () -> x.hacer.accept(this.jugador)).toList());
		}
		return v;
	}

	/** Allí se cambia de artículo sin preguntar: con cada clic llega el que tenía delante. */
	@Override
	protected void mirando(String clave) {
		if (!clave.equals(this.elegido().clave)) {
			this.armado = null;
		}
		this.elegido = clave;
	}

	// --- Las casillas --------------------------------------------------------------------------------------------

	/** En Bedrock: los mismos artículos y botones, con la ficha de cada uno. */
	@Override
	protected Aspecto aspecto(String frase) {
		Aspecto l = Aspecto.tienda(this.jugador, this.puesto(), this.nombre(), frase);
		for (int k = 0; k < this.pestanas().size(); k++) {
			int cual = k;
			l.pestana(this.pestanas().get(k), k == this.pestana, () -> this.irA(cual));
		}
		if (this.colores) {
			int n = 0;
			for (String color : Mochila.COLORES.keySet()) {
				int cual = n++;
				l.directo(Formularios.imagen(this.jugador, this.color(color, cual)), Character.toUpperCase(color.charAt(0)) + color.substring(1), () -> {
					this.colores = false;
					this.tenir(cual);
				});
			}
			return l;
		}
		Articulo elegido = this.elegido();
		for (Articulo a : this.articulos()) {
			int precio = this.cuesta(a);
			List<Component> que = new ArrayList<>(List.of(Component.literal(a.tipo).withColor(a.color)));
			if (!a.que.isEmpty()) {
				que.add(linea("&7" + a.que));
			}
			List<Aspecto.Toque> toques = new ArrayList<>();
			for (Accion x : this.acciones(a)) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.valueOf(x.tono.name()), x.texto, () -> {
					if (!a.clave.equals(this.elegido)) {
						this.elegido = a.clave;
						this.armado = null;
					}
					x.hacer.accept(this.jugador);
				}));
			}
			if (this.tinte() >= 0 && toques.size() < 3) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.AZUL, "Cambiar el color", () -> {
					this.elegido = a.clave;
					this.colores = true;
					this.contestar("Elige un color.");
				}));
			}
			// El tipo ya va en su ficha.
			String detalle = this.rebajado(a) ? "Antes, ¤" + Texto.numero(this.antes(a)) : this.detalle(a).equals(a.tipo) ? "" : this.detalle(a);
			l.articulo(a.icono, a.nombre + (detalle.isEmpty() ? "" : "\n" + detalle), Math.max(0, precio), a.suyo ? "Tuyo" : precio == 0 ? "Premio" : null, a.suyo || precio <= this.tengo(), que, toques, a.clave.equals(elegido.clave));
		}
		return l;
	}

	private ItemStack color(String color, int k) {
		return icono(Items.DYE.pick(Mochila.TINTES.get(color)), (k == this.tinte() ? "&a&l" : "&f") + Character.toUpperCase(color.charAt(0)) + color.substring(1));
	}

	@Override
	protected void rellenar() {
		if (this.tactil) {
			return;
		}
		List<String> pestanas = this.pestanas();
		for (int k = 0; k < pestanas.size(); k++) {
			int cual = k;
			double[] c = this.deLaPestana(k);
			int primera = columna(c[0]), siguiente = k + 1 < pestanas.size() ? columna(this.deLaPestana(k + 1)[0]) : POR_FILA;
			this.boton(primera, siguiente - primera, 1, icono(Items.PAPER, "&f" + pestanas.get(k)), x -> this.irA(cual), c[0], Toldo.PESTANAS, c[1], Toldo.ALTO);
		}
		int paginas = this.paginas();
		this.alta = paginas == 1 && this.articulos().stream().allMatch(a -> this.acciones(a).size() == 1);
		List<Articulo> l = this.visibles();
		for (int n = 0; n < l.size(); n++) {
			Articulo a = l.get(n);
			int hueco = HUECOS + POR_FILA * this.fila() + COLUMNAS[l.size() - 1][n], precio = this.cuesta(a);
			String nombre = "&f" + a.nombre + (a.suyo ? " &7· &aTuyo" : precio > 0 ? " &7· &e¤" + Texto.numero(precio) : "");
			ItemStack i = a.icono.copy();
			i.remove(DataComponents.LORE);
			i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
			this.poner(hueco, i);
			this.poner(hueco + POR_FILA, con(icono(Items.PAPER, nombre), "nada"));
			for (int h : new int[] {hueco, hueco + POR_FILA}) {
				this.acciones.put(h, x -> this.elegir(a.clave));
			}
		}
		if (this.tinte() >= 0) {
			int k = 0;
			for (String color : Mochila.COLORES.keySet()) {
				int cual = k;
				this.boton(27 + k / 4 * 9 + 5 + k % 4, 1, 1, this.color(color, k), x -> {
					this.armado = null;
					this.tenir(cual);
				}, 101 + 17 * (k % 4), 71.8 + 18 * (k / 4), 15, 16.4);
				k++;
			}
		}
		List<Accion> acciones = this.acciones(this.elegido());
		for (int k = 1; k < acciones.size(); k++) {
			Sitio s = this.sitios(acciones.size() - 1).get(k - 1);
			this.boton(MEDIO + s.columna, s.casillas, 1, icono(Items.PAPER, "&f" + acciones.get(k).texto), acciones.get(k).hacer, s.x, FRANJA, s.ancho, Pie.ALTO);
		}
		if (paginas > 1) {
			Sitio s = this.sitios(acciones.size() - 1).getLast();
			this.boton(MEDIO + s.columna, 1, 1, icono(Items.ARROW, "&fPágina anterior"), x -> this.pasar(-1), s.x, FRANJA, FLECHA, Pie.ALTO);
			this.boton(MEDIO + POR_FILA - 1, 1, 1, icono(Items.ARROW, "&fPágina siguiente"), x -> this.pasar(1), s.x + s.ancho - FLECHA, FRANJA, FLECHA, Pie.ALTO);
		}
		// Al volver, donde estaba «Volver» puede quedar «Cerrar».
		this.boton(PIE, 3, 1, this.iconoSalir(), x -> this.unaVez(this::salir));
		this.boton(PIE + 3, 6, 1, icono(Items.PAPER, "&f" + acciones.getFirst().texto), acciones.getFirst().hacer);
		this.girar();
	}

	protected void irA(int cual) {
		this.pestana = cual;
		this.elegir(null);
	}

	protected void elegir(String clave) {
		// En Bedrock, el nombre ya encabeza la ficha.
		this.elegir(clave, this.tactil && clave != null ? "" : this.saludo);
	}

	/** @param frase lo que se lee arriba */
	protected final void elegir(String clave, String frase) {
		this.armado = null;
		this.elegido = clave;
		this.paso = 0;  // De frente.
		this.alElegir(this.elegido());
		this.contestar(frase);
	}

	protected void alElegir(Articulo a) {
	}

	/** Enseña el paso de la vuelta que toca. */
	private void girar() {
		Articulo a = this.elegido();
		ItemStack i = con(new ItemStack(Items.PAPER), "escaparate/" + a.vista);
		i.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) this.paso), List.of(), List.of(), a.tela < 0 ? List.of() : List.of(0xFF000000 | a.tela)));
		Puesta p = this.puesta(a);
		if (p != null) {
			// Con el modpack, en lugar del maniquí se dibuja al propio jugador (cliente/Probador.java). Sin él, el maniquí lleva su cabeza.
			i.set(DataComponents.ITEM_NAME, Marca.poner(Component.empty(), "rotulo;probador=" + p.modelo() + "," + p.color() + "," + p.baja() + "," + CRECE * this.fila()));
			if (!Espalda.conCapa(this.jugador)) {
				i.set(DataComponents.PROFILE, this.cara);
			}
		}
		this.getContainer().setItem(VISTA + POR_FILA * this.fila(), this.callado(i));
	}

	/** El juego lo llama en cada tick mientras está abierto. */
	@Override
	public void broadcastChanges() {
		if (this.jugador.containerMenu == this) {
			this.paso = (this.paso + 1) % PASOS;
			this.girar();
		}
		super.broadcastChanges();
	}

	/** El color de una línea a partir de su código de Minecraft. */
	static int color(String codigo) {
		return switch (codigo.charAt(codigo.length() - 1)) {
			case 'b' -> 0x6FD3FF;
			case 'd' -> 0xEE95FF;
			case '6' -> 0xFFC93C;
			default -> 0xDDE3F0;
		};
	}

	static List<Accion> lista(Accion... todas) {
		List<Accion> l = new ArrayList<>();
		for (Accion a : todas) {
			if (a != null) {
				l.add(a);
			}
		}
		return l;
	}
}
