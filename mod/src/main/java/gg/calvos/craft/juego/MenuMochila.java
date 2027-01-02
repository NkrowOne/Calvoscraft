package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Las mochilas de la sastrería: se elige el estilo, el tamaño y el color, y se compra. También amplía la que ya se lleva. El dibujo sale de herramientas/generar_menu_mochila.py. */
final class MenuMochila extends Botonera {
	/** Desde este precio hay que hacer clic dos veces, como en los demás puestos. */
	private static final int CARO = Compras.CARO;
	private static final Lamina LAMINA = new Lamina("menu_mochila.json", "mochila");
	private static final List<String> ESTILOS = List.copyOf(Mochila.ESTILOS.keySet()), COLORES = List.copyOf(Mochila.COLORES.keySet());
	private static final List<Item> MUESTRAS = List.of(Items.LEATHER, Items.IRON_INGOT, Items.BARREL), TAMANOS = List.of(Items.CHEST, Items.BARREL, Items.ENDER_CHEST);
	private static final int TINTA = 0x3A2408, VERDE = 0x0A2C18, CLARO = 0xF4F7FF;
	private Mochila.Aspecto elegida;
	/** Lo caro que ya lleva un clic. */
	private String armado;

	private MenuMochila(int id, Inventory inventario, ServerPlayer j, Mochila.Aspecto a) {
		super(id, inventario, j);
		this.elegida = a;
		this.colocar();
	}

	/** Lo que cuesta de una vez una de ese tamaño: lo mismo que comprar la pequeña y ampliarla. */
	static int precio(int talla) {
		int p = 0;
		for (int t = 0; t <= talla; t++) {
			p += Mochila.PRECIOS[t];
		}
		return p;
	}

	/** Las que se ven en cada estante de la sastrería: ocho combinaciones distintas de estilo y color. */
	static Mochila.Aspecto muestra(int talla, int n) {
		return new Mochila.Aspecto(ESTILOS.get((n + talla) % ESTILOS.size()), talla, COLORES.get((n * 5 + talla * 3) % COLORES.size()));
	}

	static void abrir(ServerPlayer j, Mochila.Aspecto a) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		String suya = Vecinos.fraseTienda(j, Sastreria.CLAVE), frase = suya.isEmpty() ? "Elige cómo la quieres." : suya;
		MenuMochila m = new MenuMochila(0, j.getInventory(), j, a);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuMochila(id, inventario, j, a), m.titulo(frase)), frase);
	}

	/** Una línea bajo la cabecera, donde otros puestos llevan las pestañas. */
	static MutableComponent rotulo(String texto) {
		return LAMINA.centrar("mochila_resumen", 6.8, 88, texto, CLARO);
	}

	private String resumen() {
		return Mochila.ESTILOS.get(this.elegida.estilo()) + ", " + Mochila.TALLAS.get(this.elegida.talla()) + ", " + this.elegida.color();
	}

	private int tengo() {
		return Parcelas.cuenta(this.jugador.getUUID()).monedas;
	}

	@Override
	protected Component titulo(String frase) {
		if (!this.dibujado) {
			return Compras.titulo(this.jugador, "Sastrería");
		}
		var d = LAMINA.datos;
		Mochila.Aspecto a = this.elegida;
		int color = COLORES.indexOf(a.color());
		MutableComponent t = Toldo.cabecera(this.jugador, Sastreria.CLAVE, "Mochilas", frase)
			.append(LAMINA.pieza(d.get("cuerpo").getAsString()))
			.append(LAMINA.pieza(d.getAsJsonArray("estilos").get(ESTILOS.indexOf(a.estilo())).getAsString()))
			.append(LAMINA.pieza(d.getAsJsonArray("tallas").get(a.talla()).getAsString()))
			.append(LAMINA.en(d.getAsJsonArray("marcas").get(color / 6).getAsString(), 61 + 18 * (color % 6), 18, 0xFFFFFF));
		if (Mochila.mejorable(this.jugador).isEmpty()) {
			t.append(LAMINA.centrar("mochila_resumen", 6.8, 113, this.resumen(), CLARO));
		} else {
			boolean llega = this.tengo() >= Mochila.MEJORA;
			t.append(LAMINA.pieza(d.getAsJsonArray("mejora").get(llega ? 1 : 0).getAsString())).append(LAMINA.centrar("mochila_boton_mejora", 5.8, 113, "Recoger objetos por ¤" + Texto.numero(Mochila.MEJORA), TINTA));
		}
		int precio = precio(a.talla());
		boolean puede = this.tengo() >= precio;
		ItemStack suya = Mochila.ampliable(this.jugador);
		if (suya.isEmpty()) {
			return t.append(LAMINA.pieza(d.getAsJsonArray("comprar").get(puede ? 1 : 0).getAsString()))
				.append(LAMINA.centrar("mochila_boton", 6.6, 88, "Comprar por ¤" + Texto.numero(precio), TINTA));
		}
		int talla = Mochila.aspecto(suya).talla() + 1, otro = Mochila.PRECIOS[talla];
		return t.append(LAMINA.pieza(d.getAsJsonArray("ampliar").get((puede ? 1 : 0) + (this.tengo() >= otro ? 2 : 0)).getAsString()))
			.append(LAMINA.centrar("mochila_boton_chico", 5.8, 46, "Comprar por ¤" + Texto.numero(precio), TINTA))
			.append(LAMINA.centrar("mochila_boton_chico", 5.8, 130, "Ampliar la mía por ¤" + Texto.numero(otro), VERDE));
	}

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Chat.vecino(Sastreria.QUIEN, frase));
	}

	@Override
	protected void soltar() {
		this.armado = null;
	}

	private void elegir(Mochila.Aspecto a) {
		this.elegida = a;
		this.armado = null;
		this.contestar(Character.toUpperCase(this.resumen().charAt(0)) + this.resumen().substring(1) + ".");
	}

	@Override
	protected void rellenar() {
		Mochila.Aspecto a = this.elegida;
		this.boton(0, 3, 1, this.iconoSalir(), x -> this.salir(), 5, Toldo.PESTANAS, 46, Toldo.ALTO);
		ItemStack vista = Mochila.crear(a);
		if (this.dibujado) {
			vista = con(new ItemStack(Items.PAPER), a.modelo() + "_vista");
			vista.set(DataComponents.CUSTOM_MODEL_DATA, Mochila.tinte(a.tela()));
			vista = this.callado(vista);
		}
		this.getContainer().setItem(19, vista);
		for (int k = 0; k < ESTILOS.size(); k++) {
			String e = ESTILOS.get(k);
			this.boton(12 + 2 * k, 2, 1, icono(MUESTRAS.get(k), (e.equals(a.estilo()) ? "&a&l" : "&f") + Mochila.ESTILOS.get(e)), x -> this.elegir(new Mochila.Aspecto(e, this.elegida.talla(), this.elegida.color())), 61.5 + 36.4 * k, 37, 35.6, 14.2);
			int talla = k;
			this.boton(21 + 2 * k, 2, 1, icono(TAMANOS.get(k), (k == a.talla() ? "&a&l" : "&f") + "Mochila " + Mochila.TALLAS.get(k), "&7" + Mochila.HUECOS[k] + " huecos", "&e¤" + Texto.numero(precio(k))), x -> this.elegir(this.elegida.con(talla)), 61.5 + 36.4 * k, 55, 35.6, 14.2);
		}
		for (int k = 0; k < COLORES.size(); k++) {
			String c = COLORES.get(k);
			this.boton(30 + k / 6 * 9 + k % 6, 1, 1, this.color(c), x -> this.elegir(new Mochila.Aspecto(this.elegida.estilo(), this.elegida.talla(), c)), 62.2 + 18 * (k % 6), 72.4 + 18 * (k / 6), 16.4, 16.4);
		}
		ItemStack suya = Mochila.ampliable(this.jugador);
		boolean dos = !suya.isEmpty();
		this.boton(45, dos ? 4 : 9, 1, this.comprar(), x -> this.pagarla(), 5, 110, dos ? 82 : 166, 14.6);
		if (dos) {
			this.boton(49, 5, 1, this.ampliar(suya), x -> this.ampliarla(), 89, 110, 82, 14.6);
		}
		if (!this.dibujado) {
			this.boton(36, 3, 1, icono(Items.LEATHER_CHESTPLATE, "&fComplementos", "&7Para llevar a la espalda"), x -> this.irse(Taller::complementos));
			Personales.mochilas(this.jugador).stream().findFirst().ifPresent(q -> this.boton(39, 1, 1, this.perdida(q), x -> this.cobrar("perdida", q.precio(), j -> Personales.recuperar(j, q.numero(), q.precio()))));
		}
		if (!Mochila.mejorable(this.jugador).isEmpty()) {
			this.boton(3, 6, 1, this.mejora(), x -> this.mejorarla(), 55, Toldo.PESTANAS, 116, Toldo.ALTO);
		}
	}

	private ItemStack color(String c) {
		return icono(Items.DYE.pick(Mochila.TINTES.get(c)), (c.equals(this.elegida.color()) ? "&a&l" : "&f") + Character.toUpperCase(c.charAt(0)) + c.substring(1));
	}

	/** El precio, o lo que pide el botón tras el primer clic. */
	private String cuesta(String cual, int precio) {
		return cual.equals(this.armado) ? "&a" + this.confirma("¤" + Texto.numero(precio)) : (this.tengo() >= precio ? "&e" : "&c") + "¤" + Texto.numero(precio);
	}

	private ItemStack comprar() {
		int p = precio(this.elegida.talla());
		return icono(Items.EMERALD, "&a&lComprar", "&7" + this.elegida.huecos() + " huecos", this.cuesta("comprar", p));
	}

	private ItemStack ampliar(ItemStack suya) {
		int t = Mochila.aspecto(suya).talla() + 1;
		return icono(Items.ANVIL, "&a&lAmpliar la mía a " + Mochila.HUECOS[t] + " huecos", "&7Conserva su estilo, su color y lo que llevas dentro", this.cuesta("ampliar " + t, Mochila.PRECIOS[t]));
	}

	private ItemStack perdida(Personales.Perdida q) {
		Mochila.Aspecto a = Mochila.aspecto(q.objeto());
		return icono(Items.CHEST, "&a&lRecuperar mi mochila " + Mochila.TALLAS.get(a.talla()), q.activa() ? "&cAún está activa en tu tumba" + (q.espera().isEmpty() ? "" : ": " + q.espera()) : "&7Se recupera vacía" + (q.tumba() != null ? ": lo que llevaba dentro sigue en tu tumba" : ""), this.cuesta("perdida", q.precio()));
	}

	private ItemStack mejora() {
		return icono(Items.HOPPER, "&a&lRecoger objetos", "&7Con la mochila puesta, lo que recojas irá directamente a ella", this.cuesta("mejora", Mochila.MEJORA));
	}

	// --- Lo que se hace -----------------------------------------------------------------------------------

	private void cobrar(String cual, int precio, Function<ServerPlayer, String> hacer) {
		if (precio > this.tengo()) {
			this.armado = null;
			this.contestar(Compras.faltan(this.jugador, precio));
		} else if (precio >= CARO && !cual.equals(this.armado)) {
			this.armado = cual;
			this.contestar(Compras.quedaran(this.jugador, precio));
		} else {
			this.armado = null;
			this.unaVez(() -> this.contestar(hacer.apply(this.jugador)));
		}
	}

	private void pagarla() {
		Mochila.Aspecto a = this.elegida;
		this.cobrar("comprar", precio(a.talla()), j -> comprar(j, a));
	}

	/** Cobra y la entrega: puesta, si no lleva otra. @return lo que se le contesta */
	static String comprar(ServerPlayer j, Mochila.Aspecto a) {
		boolean libre = j.getInventory().getItem(Mochila.PUESTA).isEmpty();
		if (!libre && Mercado.lleno(j)) {
			return Compras.lleno(j);
		}
		if (!Parcelas.pagar(j.getUUID(), precio(a.talla()), "Mochilas")) {
			return Compras.faltan(j, precio(a.talla()));
		}
		ItemStack nueva = Mochila.crear(a);
		Personales.ponerDueno(j, nueva);
		Personales.contar(j, nueva, (libre ? " la llevas puesta" : " está en tu inventario") + " y es solo tuya. Si la pierdes, recupérala aquí.");
		Mochila.estrenar(j, nueva);
		Mercado.asentar(j);
		Compras.sonar(j, true);
		return "Compra realizada. " + (libre ? "Ábrela con /mochila." : "Úsala para abrirla.");
	}

	private void ampliarla() {
		ItemStack suya = Mochila.ampliable(this.jugador);
		if (suya.isEmpty()) {
			this.contestar("No llevas ninguna que ampliar.");
			return;
		}
		int talla = Mochila.aspecto(suya).talla() + 1;
		this.cobrar("ampliar " + talla, Mochila.PRECIOS[talla], j -> ampliar(j, suya));
	}

	/** Amplía esa, si aún la lleva. */
	static String ampliar(ServerPlayer j, ItemStack suya) {
		int talla = suya.isEmpty() ? 0 : Mochila.aspecto(suya).talla() + 1;
		if (suya.isEmpty() || Mochila.ampliable(j) != suya || !Parcelas.pagar(j.getUUID(), Mochila.PRECIOS[talla], "Mochilas")) {
			return "No se ha podido ampliar.";
		}
		Mochila.ampliar(suya);
		Mercado.asentar(j);
		Compras.sonar(j, true);
		return "Ampliada: " + Mochila.HUECOS[talla] + " huecos.";
	}

	private void mejorarla() {
		ItemStack suya = Mochila.mejorable(this.jugador);
		if (suya.isEmpty()) {
			this.contestar("La tuya ya recoge objetos.");
			return;
		}
		this.cobrar("mejora", Mochila.MEJORA, j -> mejorar(j, suya));
	}

	/** Le pone «Recoger objetos» a esa, si aún la lleva. */
	static String mejorar(ServerPlayer j, ItemStack suya) {
		if (suya.isEmpty() || Mochila.mejorable(j) != suya || !Parcelas.pagar(j.getUUID(), Mochila.MEJORA, "Mochilas")) {
			return "No se ha podido mejorar.";
		}
		Mochila.recoge(suya, 2);
		Mercado.asentar(j);
		Compras.sonar(j, true);
		return "Mejorada. Llévala puesta para que recoja.";
	}
}
