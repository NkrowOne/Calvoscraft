package gg.calvos.craft.juego;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import gg.calvos.craft.Marca;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Una tienda en la que cada artículo se ve en grande: gira sobre una tarima, solo o puesto en la espalda del jugador, con su ficha al lado y los demás debajo.
 * Ocupa también el sitio del inventario, que aquí no se ve. El dibujo y las posturas salen de herramientas/generar_escaparate.py.
 */
abstract class MenuEscaparate extends Botonera {
	/** Las mismas cifras que en el generador. */
	private static final int PASOS = 90, VISTA = 29;
	private static final Lamina LAMINA = new Lamina("menu_escaparate.json", "escaparate");
	private static final int CLARO = 0xF4F7FF, SUAVE = 0xC9D3EA, TINTA = 0x3A2408, ORO = 0xFFD66E, REBAJA = 0x7FE09A, TUYO = 0x3E7F5A;
	/** La ficha de la derecha: dónde empieza el texto y lo que puede medir. */
	private static final int FICHA = 102, ANCHO = 65, RENGLONES = 8;
	private static final int POR_FILA = 9, FILAS = 2;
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

	enum Tono { ORO, VERDE, GRIS, AZUL }

	/** Un botón de abajo. El primero va a todo lo ancho; si no hay más, también a todo lo alto. @param icono el que lleva en la lista de Bedrock, o null para el del propio artículo */
	record Accion(String texto, Tono tono, String icono, Consumer<ServerPlayer> hacer) {
	}

	protected int pestana;
	private String elegido;
	private String armado;
	private int paso;
	/** En Bedrock: si está eligiendo el color, y el dibujo de los botones que no son un artículo. */
	private boolean colores;
	private final Map<Integer, String> imagenes = new HashMap<>();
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
		return Formularios.usa(j) || gg.calvos.craft.PaqueteRecursos.tiene(j);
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

	/** Lo que cuesta sin descuento. */
	protected int antes(Articulo a) {
		return this.cuesta(a);
	}

	private boolean rebajado(Articulo a) {
		return !a.suyo && this.cuesta(a) < this.antes(a);
	}

	/** En la lista de Bedrock, lo que distingue a ese artículo antes de su precio, o nada. */
	protected String detalle(Articulo a) {
		return "";
	}

	/** Lo que se prueba el jugador: cómo va en su espalda. Null si no es para llevar puesto, y entonces gira solo. */
	protected Puesta puesta(Articulo a) {
		return null;
	}

	/** En qué casilla de las dos filas va cada uno. */
	protected int lugar(int n) {
		return n;
	}

	/** El color de su casilla mientras no es suyo, o -1. */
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

	/** Lo que dice el botón de comprar; tras el primer clic, que es para confirmar. @param cual lo mismo que en {@link #confirmado} */
	protected final String paraComprar(String cual, int precio) {
		return (cual.equals(this.armado) ? "Confirmar por ¤" : "Comprar por ¤") + Texto.numero(precio);
	}

	protected final int tengo() {
		return Parcelas.cuenta(this.jugador.getUUID()).monedas;
	}

	/** @param cual lo que se confirma con otro clic @return si ya se puede cobrar */
	protected final boolean confirmado(String cual, String cuanto) {
		if (cual.equals(this.armado)) {
			this.armado = null;
			return true;
		}
		this.armado = cual;
		this.contestar(this.otroClic(cuanto));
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
		MutableComponent t = Toldo.cabecera(this.jugador, this.puesto(), this.nombre(), frase, false).append(LAMINA.pieza(d.getAsJsonObject("cuerpo").getAsJsonArray(this.puesto()).get(this.articulos().size() <= POR_FILA ? 1 : 0).getAsString()));
		List<String> pestanas = this.pestanas();
		boolean estrecha = pestanas.size() > 3;
		for (int k = 0; k < pestanas.size(); k++) {
			double[] c = this.deLaPestana(k);
			boolean esta = k == this.pestana;
			t.append(LAMINA.en(d.getAsJsonObject("pestana").getAsJsonObject(esta ? "elegida" : this.puesto()).get(String.valueOf((int) c[1])).getAsString(), (int) c[0], (int) c[1] + 1, 0xFFFFFF))
				.append(LAMINA.centrar(estrecha ? "escaparate_pestana_chica" : "escaparate_pestana", estrecha ? 6 : 7, c[0] + c[1] / 2, pestanas.get(k), esta ? TINTA : CLARO));
		}
		List<Articulo> l = this.articulos();
		boolean estante = l.size() <= POR_FILA;
		for (int n = 0; n < l.size(); n++) {
			if (estante) {
				this.etiqueta(t, n, l.get(n));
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
		t.append(this.rebajado(a) ? LAMINA.escribir("escaparate_tipo", 5.8, FICHA, "Antes, ¤" + this.antes(a), REBAJA) : LAMINA.escribir("escaparate_tipo", 5.8, FICHA, a.tipo, a.color));
		if (this.tinte() >= 0) {
			t.append(LAMINA.pieza(d.get("colores").getAsString())).append(LAMINA.en(d.getAsJsonArray("color").get(this.tinte() / 4).getAsString(), 100 + 17 * (this.tinte() % 4), 17, 0xFFFFFF));
		} else {
			List<String> que = LAMINA.partir(a.que, 6, ANCHO);
			for (int k = 0; k < Math.min(RENGLONES, que.size()); k++) {
				t.append(LAMINA.escribir("escaparate_linea" + k, 6, FICHA, que.get(k), SUAVE));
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

	private void etiqueta(MutableComponent t, int n, Articulo a) {
		int precio = this.cuesta(a);
		if (precio < 0 && !a.suyo) {
			return;
		}
		t.append(LAMINA.en(datos().getAsJsonObject("etiquetas").get(a.suyo ? "tuyo" : precio == 0 ? "premio" : "precio").getAsString(), 7 + 18 * n, 18, 0xFFFFFF));
		if (precio > 0 && !a.suyo) {
			boolean largo = precio > 9_999;
			t.append(LAMINA.centrar(largo ? "escaparate_precio_largo" : "escaparate_precio", largo ? 5 : 6, 16 + 18 * n, String.valueOf(precio), precio > this.tengo() ? Toldo.GRIS : this.rebajado(a) ? REBAJA : ORO));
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

	/** En Bedrock: la sección entera o, si se ha tocado un artículo, lo que es y lo que se puede hacer con él. */
	private void enLista() {
		this.imagenes.clear();
		int n = 0;
		if (this.colores) {
			for (String color : Mochila.COLORES.keySet()) {
				int cual = n;
				this.boton(n++, 1, 1, this.color(color, cual), x -> {
					this.colores = false;
					this.tenir(cual);
				});
			}
			return;
		}
		if (this.elegido == null) {
			for (int k = 0; k < this.pestanas().size(); k++) {
				if (k != this.pestana) {
					int cual = k;
					this.boton(n++, 1, 1, this.seccion(k), x -> this.irA(cual));
				}
			}
			for (Articulo a : this.articulos()) {
				this.escaparate(n++, limpio(a), List.of(linea(this.precio(a))), x -> this.elegir(a.clave));
			}
			return;
		}
		Articulo a = this.elegido();
		this.poner(n++, a.que.isEmpty() ? icono(Items.PAPER, "&f&l" + a.nombre, "&7" + a.tipo) : icono(Items.PAPER, "&f&l" + a.nombre, "&7" + a.tipo, "&f" + a.que));
		for (Accion x : this.acciones(a)) {
			String texto = (x.tono == Tono.GRIS ? "&7" : x.tono == Tono.ORO ? "&a&l" : "&f") + x.texto;
			ItemStack i = x.icono == null ? limpio(a) : new ItemStack(Items.PAPER);
			i.set(DataComponents.CUSTOM_NAME, linea(texto));
			i.setCount(1);
			if (x.icono != null) {
				this.imagenes.put(n, Formularios.imagen(x.icono));
			}
			this.boton(n++, 1, 1, i, x.hacer);
		}
		if (this.tinte() >= 0) {
			String color = List.copyOf(Mochila.COLORES.keySet()).get(this.tinte());
			this.boton(n++, 1, 1, icono(Items.DYE.pick(Mochila.TINTES.get(color)), "&fColor: &e" + color, "&7Toca para cambiarlo"), x -> {
				this.colores = true;
				this.contestar("Elige un color.");
			});
		}
		this.boton(n, 1, 1, icono(Items.ARROW, "&fVolver"), x -> this.irA(this.pestana));
	}

	/** El botón de otra sección, con el primero de sus artículos por dibujo. */
	private ItemStack seccion(int k) {
		int antes = this.pestana;
		this.pestana = k;
		ItemStack i = limpio(this.articulos().getFirst());
		this.pestana = antes;
		i.setCount(1);
		i.set(DataComponents.CUSTOM_NAME, linea("&e" + this.pestanas().get(k)));
		return i;
	}

	/** El objeto con el nombre que lleva en la tienda y sin su descripción. */
	private static ItemStack limpio(Articulo a) {
		ItemStack i = a.icono.copy();
		i.remove(DataComponents.LORE);
		i.set(DataComponents.CUSTOM_NAME, linea("&f" + a.nombre));
		return i;
	}

	private String precio(Articulo a) {
		int precio = this.cuesta(a);
		return (this.detalle(a).isEmpty() ? "" : "&7" + this.detalle(a) + " · ") + (a.suyo ? "&aTuyo" : precio > 0 ? (precio > this.tengo() ? "&c¤" : "&e¤") + Texto.numero(precio) + (this.rebajado(a) ? " &7(antes, ¤" + Texto.numero(this.antes(a)) + ")" : "") : "&7Se consigue jugando");
	}

	private ItemStack color(String color, int k) {
		return icono(Items.DYE.pick(Mochila.TINTES.get(color)), (k == this.tinte() ? "&a&l" : "&f") + Character.toUpperCase(color.charAt(0)) + color.substring(1));
	}

	@Override
	protected String imagen(int hueco) {
		return this.imagenes.get(hueco);
	}

	@Override
	protected void rellenar() {
		if (this.tactil) {
			this.enLista();
			return;
		}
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
		for (int k = 0; k < acciones.size(); k++) {
			Accion a = acciones.get(k);
			double[] c = sitio(k, acciones.size());
			boolean ancho = c[2] == 166;
			this.tapa(k == 0 ? 2 : 3, k == 2 ? 5 : 0, ancho ? 9 : k == 1 ? 4 : 4, icono(Items.PAPER, "&f" + a.texto), a.hacer, c);
			if (acciones.size() == 1) {
				this.tapa(3, 0, 9, icono(Items.PAPER, "&f" + a.texto), a.hacer, c);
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
		// En Bedrock, el nombre ya encabeza la ficha.
		this.contestar(!this.tactil ? this.elegido().nombre + "." : clave == null ? Vecinos.fraseTienda(this.jugador, this.puesto()) : "");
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
			i.set(DataComponents.ITEM_NAME, Marca.poner(Component.empty(), "rotulo;probador=" + p.modelo() + "," + p.color() + "," + p.baja()));
			if (!Espalda.conCapa(this.jugador)) {
				i.set(DataComponents.PROFILE, this.cara);
			}
		}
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
