package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;

/**
 * Una tienda en la que cada artículo se ve en grande: gira sobre una tarima o puesto en un maniquí, con su ficha al lado y los demás debajo.
 * Ocupa también el sitio del inventario, que aquí no se ve. El dibujo y las posturas salen de herramientas/generar_escaparate.py.
 * Donde algo se vende también por {@link Cupones}, un botón cambia todos los precios a cupones; hasta que lo pulsa por primera vez en esa tienda, se le señala.
 */
abstract class MenuEscaparate extends Botonera {
	/** Las mismas cifras que en el generador. */
	private static final int PASOS = 90, VISTA = 29;
	private static final Lamina LAMINA = new Lamina("menu_escaparate.json", "escaparate");
	private static final int CLARO = 0xF4F7FF, SUAVE = 0xC9D3EA, TINTA = 0x3A2408, ORO = 0xFFD66E, TUYO = 0x3E7F5A, CREMA = 0xFFE2D6;
	/** La ficha de la derecha: dónde empieza el texto y lo que puede medir. */
	private static final int FICHA = 102, ANCHO = 65, RENGLONES = 8;
	/** Los renglones que deja libres el botón de los cupones, y los que deja su indicación. */
	private static final int CON_CUPONES = 5, CON_INDICACION = 2;
	/** Dónde van y lo que miden las pestañas, si son dos, tres o cuatro: con cuatro, justo sobre sus casillas. */
	private static final int[][] DOS = {{5, 81}, {90, 81}}, TRES = {{5, 54}, {61, 54}, {117, 54}}, CUATRO = {{5, 37}, {44, 34}, {80, 52}, {134, 37}};
	/** Las dos mitades del botón de los cupones: las casillas de la derecha de la última fila del cofre. */
	private static final int MONEDAS = 50, CUPONES = 52;
	private static final int POR_FILA = 9, FILAS = 2;
	private static final List<String> INDICACION = List.of("Pulsa aquí y verás", "los precios en cupones");
	private static final int BRONCE = 0x4A2C0A;
	/** Desde este precio hay que hacer clic dos veces, como en el resto de las tiendas. */
	protected static final int CARO = 300;

	/**
	 * @param tipo la línea bajo el nombre, de ese color; @param icono el de la tira; @param vista el de herramientas/generar_escaparate.py
	 * @param tela el color de lo que va teñido, o -1; @param suyo si ya lo tiene
	 */
	record Articulo(String clave, String nombre, String tipo, int color, String que, ItemStack icono, String vista, int tela, boolean suyo) {
	}

	enum Tono { ORO, VERDE, GRIS, AZUL, CUPON }

	/** Un botón de abajo. El primero va a todo lo ancho; si no hay más, también a todo lo alto. */
	record Accion(String texto, Tono tono, Consumer<ServerPlayer> hacer) {
	}

	protected int pestana;
	private String elegido;
	private String armado;
	/** Si ha pulsado el botón que enseña los precios en cupones. */
	private boolean enCupones;
	private int paso;

	protected MenuEscaparate(int id, Inventory inventario, ServerPlayer j, int pestana, String elegido) {
		super(id, inventario, j);
		this.pestana = pestana;
		this.elegido = elegido;
	}

	/** Con Bedrock o sin los gráficos del servidor no hay escaparate. */
	static boolean cabe(ServerPlayer j) {
		return !Formularios.usa(j) && gg.calvos.craft.PaqueteRecursos.tiene(j);
	}

	/** La clave del puesto y su nombre. */
	protected abstract String puesto();

	protected abstract String nombre();

	protected abstract String quien();

	protected abstract List<String> pestanas();

	protected abstract List<Articulo> articulos();

	/** Tres como mucho. */
	protected abstract List<Accion> acciones(Articulo a);

	/** Lo que va en su etiqueta cuando caben todos en un estante: su precio, 0 si solo se gana o -1 si no lleva. */
	protected int cuesta(Articulo a) {
		return -1;
	}

	/** Lo que cuesta en cupones, o 0 si solo se vende por monedas. */
	protected int cupones(Articulo a) {
		return 0;
	}

	/** Si en esta pestaña algo se vende de las dos maneras: entonces se puede elegir en qué se ven los precios. */
	private boolean elige() {
		return this.tinte() < 0 && Cupones.ve(this.jugador) && this.articulos().stream().anyMatch(a -> this.cupones(a) > 0 && this.cuesta(a) > 0);
	}

	/** Si los precios se ven ahora en cupones. */
	protected final boolean enCupones() {
		return this.elige() ? this.enCupones : this.articulos().stream().anyMatch(a -> this.cupones(a) > 0 && this.cuesta(a) <= 0);
	}

	/** Si aún no ha pulsado el botón en esta tienda. */
	private boolean indica() {
		return !Parcelas.cuenta(this.jugador.getUUID()).cuponesVistos.contains(this.puesto());
	}

	private void enCupones(boolean si) {
		this.enCupones = si;
		this.armado = null;
		if (this.indica()) {
			Parcelas.cambiar(this.jugador.getUUID(), c -> c.cuponesVistos.add(this.puesto()));
		}
		this.contestar(si ? "Precios en cupones." : "Precios en monedas.");
	}

	/** Han llegado sus cupones con la tienda abierta. */
	final void alRecibir(String frase) {
		this.contestar(frase);
	}

	/** En qué casilla va cada uno. */
	protected int lugar(int n) {
		return n;
	}

	/** El color de su casilla, o -1. */
	protected int fondo(Articulo a) {
		return -1;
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

	protected final int tengo() {
		return Parcelas.cuenta(this.jugador.getUUID()).monedas;
	}

	/** @param cual lo que se confirma con otro clic; @param cuanto null si ya se lee en el botón @return si ya se puede cobrar */
	protected final boolean confirmado(String cual, String cuanto) {
		if (cual.equals(this.armado)) {
			this.armado = null;
			return true;
		}
		this.armado = cual;
		this.contestar("Confirma con otro clic" + (cuanto == null ? "." : ": " + cuanto + "."));
		return false;
	}

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Chat.vecino(this.quien(), frase));
	}

	// --- El dibujo ---------------------------------------------------------------------------------------------

	private static JsonObject datos() {
		return LAMINA.datos;
	}

	private static String clase(Tono t) {
		return t.name().toLowerCase(java.util.Locale.ROOT);
	}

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
		var d = datos();
		Articulo a = this.elegido();
		boolean elige = this.elige(), cupones = this.enCupones();
		MutableComponent t = (cupones ? Toldo.cabecera(this.puesto(), this.nombre(), frase, false, Cupones.saldo(this.jugador.getUUID()), LAMINA.en(d.get("monedero").getAsString(), 118, 56, 0xFFFFFF), CREMA) : Toldo.cabecera(this.jugador, this.puesto(), this.nombre(), frase, false)).append(LAMINA.pieza(d.getAsJsonObject("cuerpo").getAsJsonArray(this.puesto()).get(this.articulos().size() <= POR_FILA ? 1 : 0).getAsString()));
		List<String> pestanas = this.pestanas();
		for (int k = 0; k < pestanas.size(); k++) {
			double[] c = this.deLaPestana(k);
			boolean esta = k == this.pestana;
			t.append(LAMINA.en(d.getAsJsonObject("pestana").getAsJsonObject(esta ? "oro" : "azul").get(String.valueOf((int) c[1])).getAsString(), (int) c[0], (int) c[1] + 1, 0xFFFFFF))
				.append(pestanas.size() < 4 ? LAMINA.centrar("escaparate_pestana", 7, c[0] + c[1] / 2, pestanas.get(k), esta ? TINTA : CLARO) : LAMINA.centrar("escaparate_pestana_chica", 6, c[0] + c[1] / 2, pestanas.get(k), esta ? TINTA : CLARO));
		}
		List<Articulo> l = this.articulos();
		boolean estante = l.size() <= POR_FILA;
		for (int n = 0; n < l.size(); n++) {
			if (estante) {
				this.etiqueta(t, n, l.get(n), cupones);
			} else if (l.get(n).suyo) {
				t.append(this.casilla("relleno", n, TUYO));
			} else if (this.fondo(l.get(n)) >= 0) {
				t.append(this.casilla("material", n, this.fondo(l.get(n))));
			}
			if (l.get(n).clave.equals(a.clave)) {
				t.append(this.casilla("cerco", n, ORO));
			}
		}
		List<String> nombre = LAMINA.partir(a.nombre, 8.5, ANCHO);
		for (int k = 0; k < Math.min(2, nombre.size()); k++) {
			t.append(LAMINA.escribir("escaparate_nombre" + (nombre.size() == 1 ? 1 : k), 8.5, FICHA, nombre.get(k), CLARO));
		}
		t.append(LAMINA.escribir("escaparate_tipo", 5.8, FICHA, a.tipo, a.color));
		if (this.tinte() >= 0) {
			t.append(LAMINA.pieza(d.get("colores").getAsString())).append(LAMINA.en(d.getAsJsonArray("color").get(this.tinte() / 4).getAsString(), 100 + 17 * (this.tinte() % 4), 17, 0xFFFFFF));
		} else {
			List<String> que = LAMINA.partir(a.que, 6, ANCHO);
			int caben = !elige ? RENGLONES : this.indica() ? CON_INDICACION : CON_CUPONES;
			for (int punto = a.que.length() - 1; que.size() > caben && (punto = a.que.lastIndexOf(". ", punto - 1)) > 0;) {
				// Mejor una frase entera que dos a medias.
				que = LAMINA.partir(a.que.substring(0, punto + 1), 6, ANCHO);
			}
			for (int k = 0; k < Math.min(caben, que.size()); k++) {
				t.append(LAMINA.escribir("escaparate_linea" + k, 6, FICHA, k == caben - 1 && que.size() > caben ? LAMINA.recortar(que.get(k) + "……", 6, ANCHO) : que.get(k), SUAVE));
			}
		}
		if (elige) {
			t.append(LAMINA.pieza(d.getAsJsonArray("elige").get(cupones ? 1 : 0).getAsString()));
			t.append(LAMINA.centrar("escaparate_elige", 5, 122.6, "Monedas", cupones ? SUAVE : TINTA)).append(LAMINA.centrar("escaparate_elige", 5, 154.8, "Cupones", cupones ? 0xFFFFFF : SUAVE));
			if (this.indica()) {
				t.append(LAMINA.pieza(d.get("indicacion").getAsString()));
				for (int k = 0; k < INDICACION.size(); k++) {
					t.append(LAMINA.centrar("escaparate_indica" + k, 6.2, 134, INDICACION.get(k), BRONCE));
				}
			}
		}
		List<Accion> acciones = this.acciones(a);
		for (int k = 0; k < acciones.size(); k++) {
			Accion x = acciones.get(k);
			double[] c = sitio(k, acciones.size());
			boolean ancho = c[2] == 166;
			int tinta = x.tono == Tono.ORO || x.tono == Tono.VERDE ? TINTA : CLARO;
			if (acciones.size() == 1) {
				t.append(LAMINA.en(d.getAsJsonObject("alto").get(clase(x.tono)).getAsString(), 5, 167, 0xFFFFFF));
				if (LAMINA.ancho(x.texto, 10) <= 154) {
					t.append(LAMINA.centrar("escaparate_alto", 10, 88, x.texto, tinta));
				} else {
					t.append(LAMINA.centrar("escaparate_alto_chico", 7, 88, LAMINA.recortar(x.texto, 7, 158), tinta));
				}
				break;
			}
			t.append(LAMINA.en(d.getAsJsonObject("botones").getAsJsonArray(clase(x.tono)).get(k == 0 ? 0 : 1).getAsJsonArray().get(ancho ? 0 : 1).getAsString(), (int) c[0], (int) c[2] + 1, 0xFFFFFF));
			String letra = "escaparate_boton" + (k == 0 ? 0 : 1);
			boolean chica = LAMINA.ancho(x.texto, 7) > c[2] - 8;
			t.append(LAMINA.centrar(letra + (chica ? "_chico" : ""), chica ? 6 : 7, c[0] + c[2] / 2, x.texto, tinta));
		}
		return t;
	}

	private void etiqueta(MutableComponent t, int n, Articulo a, boolean cupones) {
		int precio = this.cuesta(a), enCupones = cupones ? this.cupones(a) : 0;
		if (precio < 0 && !a.suyo) {
			return;
		}
		if (enCupones > 0 && !a.suyo) {
			t.append(LAMINA.en(datos().getAsJsonObject("etiquetas").get("cupon").getAsString(), 7 + 18 * n, 18, 0xFFFFFF))
				.append(LAMINA.centrar("escaparate_precio", 6, 16 + 18 * n, String.valueOf(enCupones), enCupones > Cupones.saldo(this.jugador.getUUID()) ? Toldo.GRIS : CREMA));
			return;
		}
		if (cupones && precio > 0 && !a.suyo) {
			// Solo con monedas: se ve, pero apagado.
			t.append(LAMINA.en(datos().getAsJsonObject("etiquetas").get("precio").getAsString(), 7 + 18 * n, 18, 0x6A7288));
			t.append(LAMINA.centrar(precio > 9_999 ? "escaparate_precio_largo" : "escaparate_precio", precio > 9_999 ? 5 : 6, 16 + 18 * n, String.valueOf(precio), 0x8E97AD));
			return;
		}
		t.append(LAMINA.en(datos().getAsJsonObject("etiquetas").get(a.suyo ? "tuyo" : precio == 0 ? "premio" : "precio").getAsString(), 7 + 18 * n, 18, 0xFFFFFF));
		if (precio > 0 && !a.suyo) {
			boolean largo = precio > 9_999;
			t.append(LAMINA.centrar(largo ? "escaparate_precio_largo" : "escaparate_precio", largo ? 5 : 6, 16 + 18 * n, String.valueOf(precio), precio > this.tengo() ? Toldo.GRIS : ORO));
		}
	}

	private MutableComponent casilla(String cual, int n, int color) {
		int c = this.lugar(n);
		return LAMINA.en(datos().getAsJsonArray(cual).get(c / POR_FILA).getAsString(), 7 + 18 * (c % POR_FILA), 18, color);
	}

	/** Dónde va cada botón: x, y, ancho y alto. */
	private static double[] sitio(int k, int cuantos) {
		return k == 0 ? new double[] {5, 179, 166, cuantos == 1 ? 33.6 : 14.4} : new double[] {k == 1 ? 5 : 89, 198, cuantos == 2 ? 166 : 82, 14.4};
	}

	// --- Las casillas --------------------------------------------------------------------------------------------

	private void tapa(int fila, int columna, int ancho, ItemStack icono, Consumer<ServerPlayer> accion, double[] c) {
		int primera = fila * 9 + columna;
		for (int n = primera; n < primera + ancho; n++) {
			this.poner(HUECOS + n, marcar(con(icono.copy(), "nada"), HUECOS + primera, c));
			this.acciones.put(HUECOS + n, accion);
		}
	}

	@Override
	protected void rellenar() {
		List<String> pestanas = this.pestanas();
		for (int k = 0; k < pestanas.size(); k++) {
			int cual = k;
			double[] c = this.deLaPestana(k);
			int primera = columna(c[0]), siguiente = k + 1 < pestanas.size() ? columna(this.deLaPestana(k + 1)[0]) : POR_FILA;
			this.boton(primera, siguiente - primera, 1, icono(Items.PAPER, "&f" + pestanas.get(k)), x -> this.irA(cual), c[0], 20, c[1], 13);
		}
		List<Articulo> l = this.articulos();
		for (int n = 0; n < Math.min(l.size(), POR_FILA * FILAS); n++) {
			Articulo a = l.get(n);
			ItemStack i = a.icono.copy();
			i.remove(DataComponents.LORE);
			i.set(DataComponents.ITEM_NAME, Texto.de("&f" + a.nombre + (a.suyo ? " &7· &aTuyo" : "")));
			this.poner(HUECOS + this.lugar(n), i);
			this.acciones.put(HUECOS + this.lugar(n), x -> this.elegir(a.clave));
			if (l.size() <= POR_FILA) {
				this.poner(HUECOS + POR_FILA + n, con(icono(Items.PAPER, "&f" + a.nombre + (a.suyo ? " &7· &aTuyo" : "")), "nada"));
				this.acciones.put(HUECOS + POR_FILA + n, x -> this.elegir(a.clave));
			}
		}
		if (this.elige()) {
			this.boton(MONEDAS, 2, 1, icono(Items.PAPER, "&fVer los precios en monedas"), x -> this.enCupones(false), 101.6, 111.8, 32.6, 12);
			this.boton(CUPONES, 2, 1, icono(Items.PAPER, "&fVer los precios en cupones"), x -> this.enCupones(true), 133.8, 111.8, 32.6, 12);
		}
		if (this.tinte() >= 0) {
			int k = 0;
			for (String color : Mochila.COLORES.keySet()) {
				int cual = k;
				this.boton(27 + k / 4 * 9 + 5 + k % 4, 1, 1, icono(Items.DYE.pick(Mochila.TINTES.get(color)), (k == this.tinte() ? "&a&l" : "&f") + Character.toUpperCase(color.charAt(0)) + color.substring(1)), x -> {
					this.armado = null;
					this.tenir(cual);
				}, 101 + 17 * (k % 4), 71.8 + 18 * (k / 4), 15, 16.4);
				k++;
			}
		}
		List<Accion> acciones = this.acciones(this.elegido());
		for (int k = 0; k < acciones.size(); k++) {
			Accion a = acciones.get(k);
			double[] c = sitio(k, acciones.size());
			boolean ancho = c[2] == 166;
			this.tapa(k == 0 ? 2 : 3, k == 2 ? 5 : 0, ancho ? 9 : 4, icono(Items.PAPER, "&f" + Cupones.enPalabras(a.texto)), a.hacer, c);
			if (acciones.size() == 1) {
				this.tapa(3, 0, 9, icono(Items.PAPER, "&f" + Cupones.enPalabras(a.texto)), a.hacer, c);
			}
		}
		this.girar();
	}

	private void irA(int cual) {
		this.pestana = cual;
		this.elegir(null);
	}

	private void elegir(String clave) {
		this.armado = null;
		this.elegido = clave;
		this.paso = 0;  // De frente.
		this.alElegir(this.elegido());
		this.contestar(this.elegido().nombre + ".");
	}

	protected void alElegir(Articulo a) {
	}

	/** Enseña el paso de la vuelta que toca. */
	private void girar() {
		Articulo a = this.elegido();
		ItemStack i = con(new ItemStack(Items.PAPER), "escaparate/" + a.vista);
		i.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) this.paso), List.of(), List.of(), a.tela < 0 ? List.of() : List.of(0xFF000000 | a.tela)));
		this.getContainer().setItem(VISTA, this.callado(i));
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
