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

	/** Oro, lo principal; azul, lo demás que se puede hacer; gris, lo que ahora no. El verde solo lo lleva el botón que espera el segundo clic. */
	enum Tono { ORO, VERDE, GRIS, AZUL }

	/** Un botón de abajo. El primero va a todo lo ancho; si no hay más, también a todo lo alto. */
	record Accion(String texto, Tono tono, Consumer<ServerPlayer> hacer) {
	}

	protected int pestana;
	private String elegido;
	private String armado;
	private int paso;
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

	/** Si no caben todos, la última casilla pasa a la página siguiente. */
	private int paginas() {
		int n = this.articulos().size(), caben = POR_FILA * FILAS;
		return n <= caben ? 1 : Math.ceilDiv(n, caben - 1);
	}

	/** La del elegido. */
	private int pagina() {
		String clave = this.elegido().clave;
		return this.paginas() == 1 ? 0 : this.articulos().stream().map(Articulo::clave).toList().indexOf(clave) / (POR_FILA * FILAS - 1);
	}

	private List<Articulo> visibles() {
		int caben = POR_FILA * FILAS - 1, desde = this.pagina() * caben;
		List<Articulo> l = this.articulos();
		return this.paginas() == 1 ? l : l.subList(desde, Math.min(l.size(), desde + caben));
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
		List<Articulo> l = this.visibles();
		boolean estante = l.size() <= POR_FILA && this.paginas() == 1;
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
			String texto = LAMINA.ancho(x.texto, 6) > c[2] - 8 ? breve(x.texto) : x.texto;
			boolean chica = LAMINA.ancho(texto, 7) > c[2] - 8;
			t.append(LAMINA.centrar(letra + (chica ? "_chico" : ""), chica ? 6 : 7, c[0] + c[2] / 2, texto, tinta));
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
		return LAMINA.en(datos().getAsJsonArray(cual).get(n / POR_FILA).getAsString(), 7 + 18 * (n % POR_FILA), 18, color);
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
		List<Articulo> l = this.visibles();
		int paginas = this.paginas();
		if (paginas > 1) {
			int ultima = POR_FILA * FILAS - 1;
			this.poner(HUECOS + ultima, icono(Items.ARROW, "&fVer más &7· " + (this.pagina() + 1) + " de " + paginas));
			this.acciones.put(HUECOS + ultima, x -> this.elegir(this.articulos().get((this.pagina() + 1) % paginas * ultima).clave));
		}
		for (int n = 0; n < l.size(); n++) {
			Articulo a = l.get(n);
			ItemStack i = a.icono.copy();
			i.remove(DataComponents.LORE);
			i.set(DataComponents.ITEM_NAME, Texto.de("&f" + a.nombre + (a.suyo ? " &7· &aTuyo" : "")));
			this.poner(HUECOS + n, i);
			this.acciones.put(HUECOS + n, x -> this.elegir(a.clave));
			if (l.size() <= POR_FILA && paginas == 1) {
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

	protected void irA(int cual) {
		this.pestana = cual;
		this.elegir(null);
	}

	protected void elegir(String clave) {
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
