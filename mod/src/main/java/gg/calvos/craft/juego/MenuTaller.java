package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.Precio;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

/**
 * El taller de Roque Yunque. Se empieza con lo que el jugador lleva en la mano, y con un clic en su inventario o en su armadura se cambia. Nada sale de su sitio hasta que paga.
 * Los trabajos están en {@link Forja}; el dibujo sale de herramientas/generar_menu_taller.py.
 * Los encantamientos y la vitrina no enseñan el inventario: debajo va la ficha de lo elegido.
 */
public final class MenuTaller extends Botonera {
	static final String CLAVE = "taller", QUIEN = "roque";
	private static final Lamina LAMINA = new Lamina("menu_taller.json", "taller");
	private static final int CLARO = 0xF4F7FF, SUAVE = 0xB9C4DA, APAGADO = 0x7C879E, TINTA = 0x3E2608, ROTO = 0xFF9A8A, NINGUNO = -1;
	/** El centro de cada columna, y su borde. */
	private static final int[] CENTRO = {34, 88, 142};
	/** Tres columnas iguales, de la primera a la última casilla del inventario. */
	private static final double[] COLUMNA = {8, 62, 116}, MEJORAS = {72.4, 90.6, 108.8};
	private static final double ANCHO = 52, LARGO = 160;
	/** Dónde van los botones de abajo en las páginas sin inventario. */
	private static final double HONDO = 198;
	/** Dónde se escribe cómo está el objeto, a cada lado del yunque. */
	private static final double IZQUIERDA = 51, DERECHA = 125, CENTRADO = 88;
	private static final int YUNQUE = 13, TARJETAS = 27, REJILLA = 27, POR_PAGINA = 9, MOCHILA = 36, BARRA = 27;
	/** Las casillas de la armadura: casco y peto a la izquierda; grebas y botas a la derecha. */
	private static final int[] PUESTO = {9, 18, 17, 26};
	/** Un color en el que se graba un nombre. */
	private record Tinta(int color, String icono) {
	}

	private static final Map<String, Tinta> TINTAS = new LinkedHashMap<>();

	static {
		TINTAS.put("blanco", new Tinta(0xFFFFFF, "white_dye"));
		TINTAS.put("dorado", new Tinta(0xFFC83D, "yellow_dye"));
		TINTAS.put("celeste", new Tinta(0x6FC7FF, "light_blue_dye"));
		TINTAS.put("verde", new Tinta(0x7BDC7B, "lime_dye"));
		TINTAS.put("rojo", new Tinta(0xFF6B5E, "red_dye"));
		TINTAS.put("violeta", new Tinta(0xC08BFF, "purple_dye"));
	}

	private static final java.util.function.Supplier<ItemStack> VITRINA = () -> icono(Items.DIAMOND_SWORD, "&fVitrina del día", "&7Tres piezas encantadas, distintas cada día");

	private enum Pagina {
		TRABAJOS, MEJORAS, VITRINA, ELEGIR
	}

	private record Elegido(int hueco, ItemStack visto) {
	}

	/** Lo que cada uno ha dejado elegido para grabar, mientras escribe el nombre. */
	private static final Map<UUID, Elegido> GRABANDO = new HashMap<>();

	private Pagina pagina;
	/** Dónde lleva lo que está sobre el yunque, y cómo estaba al ponerlo: si cambia, se vuelve a mirar antes de cobrar. */
	private int hueco;
	private ItemStack visto = ItemStack.EMPTY;
	/** Lo que se ve en la ficha: el encantamiento o la pieza de la vitrina. */
	private String elegida = "";
	private int expuesta;
	/** La página en la que se abrió. */
	private final Pagina entrada;
	/** El inventario del jugador, y lo que ocupa su sitio en las páginas donde no hace falta: así no se ve, y sus casillas sirven de botones. */
	private final List<Slot> suyas;
	private final List<Slot> tapadas = new ArrayList<>();
	private final SimpleContainer abajo = new SimpleContainer(MOCHILA);
	/** Lo que espera el segundo clic. */
	private String pendiente = "";
	private static final String DESGUACE = "desguazar";

	private MenuTaller(int id, Inventory inventario, ServerPlayer j, Pagina pagina, int hueco) {
		super(id, inventario, j);
		this.pagina = this.entrada = pagina;
		this.hueco = hueco == NINGUNO ? primero(j) : hueco;
		this.suyas = List.copyOf(this.slots.subList(HUECOS, HUECOS + MOCHILA));
		for (int n = 0; n < MOCHILA; n++) {
			Slot antes = this.suyas.get(n), nuevo = new Slot(this.abajo, n, antes.x, antes.y);
			nuevo.index = antes.index;
			this.tapadas.add(nuevo);
		}
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		int cual = primero(j);
		String frase = cual != NINGUNO && Propio.rota(j.getInventory().getItem(cual)) ? j.getInventory().getItem(cual).is(Items.SHIELD) ? "Trae, que ese ya no para ni una mosca." : "Trae, que esa ya no corta ni el aire." : Vecinos.fraseTienda(j, CLAVE);
		abrir(j, Pagina.TRABAJOS, cual, frase.isEmpty() ? "¿Qué te arreglo?" : frase);
	}

	static void vitrina(ServerPlayer j) {
		abrir(j, Pagina.VITRINA, NINGUNO, "Una pieza al día por persona.");
	}

	private static void abrir(ServerPlayer j, Pagina pagina, int hueco, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j) || Juegos.juega(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		mostrar(j, frase, (id, inventario) -> new MenuTaller(id, inventario, j, pagina, hueco));
	}

	/** Un arma inutilizada, que es a lo que habrá venido; si no lleva, lo que tiene en la mano, y si no se puede trabajar, lo más gastado de lo que lleva encima. */
	private static int primero(ServerPlayer j) {
		Inventory inv = j.getInventory();
		if (Propio.rota(inv.getSelectedItem())) {
			return inv.getSelectedSlot();
		}
		int rota = IntStream.rangeClosed(0, Inventory.SLOT_OFFHAND).filter(n -> Propio.rota(inv.getItem(n))).findFirst().orElse(NINGUNO);
		if (rota != NINGUNO) {
			return rota;
		}
		if (Forja.vale(inv.getSelectedItem())) {
			return inv.getSelectedSlot();
		}
		return IntStream.rangeClosed(0, Inventory.SLOT_OFFHAND).filter(n -> Forja.vale(inv.getItem(n))).boxed()
			.max(java.util.Comparator.comparingDouble(n -> inv.getItem(n).getDamageValue() / (double) inv.getItem(n).getMaxDamage())).orElse(NINGUNO);
	}

	/** Donde no se ve, sus casillas forman parte del panel: ver {@link #hondo}. */
	@Override
	protected boolean inventario() {
		return true;
	}

	/** Las páginas en las que no se elige nada del inventario: su sitio es para la ficha. */
	private boolean hondo() {
		return this.dibujado && !this.tactil && (this.pagina == Pagina.MEJORAS || this.pagina == Pagina.VITRINA);
	}

	/** Si se tapó el inventario, su juego cree que lo tiene vacío: hay que contárselo otra vez. */
	@Override
	public void removed(Player quien) {
		super.removed(quien);
		this.jugador.inventoryMenu.sendAllDataToRemote();
	}

	@Override
	public boolean stillValid(Player quien) {
		return super.stillValid(quien) && Proteccion.ciudad(this.jugador) && !Obra.activa(this.jugador);
	}

	private ItemStack objeto() {
		return this.hueco == NINGUNO ? ItemStack.EMPTY : this.jugador.getInventory().getItem(this.hueco);
	}

	private boolean paga(int cuanto) {
		return Parcelas.cuenta(this.jugador.getUUID()).monedas >= cuanto;
	}

	private int vales() {
		return Parcelas.cuenta(this.jugador.getUUID()).arreglos;
	}

	// --- La ventana del modpack ---------------------------------------------------------------------------------------

	@Override
	protected boolean enVentana() {
		return true;
	}

	@Override
	protected int tono() {
		return Toldo.color(CLAVE);
	}

	/** El yunque con lo que se ha elegido y sus trabajos, lo que lleva encima y los encantamientos que admite (cliente/TallerPropio.java). La vitrina es una tienda como las demás. */
	@Override
	protected VentanaDeMenu ventana(String frase) {
		if (!Forja.vale(this.objeto())) {
			this.hueco = NINGUNO;
		}
		this.visto = this.objeto().copy();
		boolean vitrina = this.pagina == Pagina.VITRINA;
		VentanaDeMenu v = VentanaDeMenu.tienda(this.jugador, vitrina ? "tienda" : "taller", CLAVE, "Taller", this.tono(), QUIEN, frase, frase.equals(SALUDO) || frase.equals(Vecinos.fraseTienda(this.jugador, CLAVE)))
			.pestanas(List.of("Trabajos", "Vitrina del día"), vitrina ? 1 : 0, k -> {
				if (k == 1) {
					this.verVitrina();
				} else {
					this.ir(Pagina.TRABAJOS, SALUDO);
				}
			}).hace("elige", () -> {
				this.pendiente = "";
				this.contestar(SALUDO);
			});
		return vitrina ? this.enVenta(v) : this.enElYunque(v);
	}

	private VentanaDeMenu enVenta(VentanaDeMenu v) {
		List<Forja.Pieza> l = Forja.expuestas();
		boolean ya = Forja.vendida(this.jugador);
		for (int k = 0; k < l.size(); k++) {
			Forja.Pieza p = l.get(k);
			int cual = k;
			String precio = "¤" + Texto.numero(p.precio());
			if (this.pendiente.equals(clave(p))) {
				v.dato("elegido", "v" + k);
			}
			v.cosa(
				"v" + k, p.nombre(), p.explicados().stream().map(e -> e.nombre() + ": " + Character.toLowerCase(e.que().charAt(0)) + e.que().substring(1)).collect(Collectors.joining(" ")), p.hacer(),
				VentanaDeMenu.marcas("tipo", "", "cuesta", ya ? null : p.precio(), "rotulo", ya ? "GRIS Mañana" : null, "a0",
					ya ? "GRIS Mañana habrá otras tres" : !this.paga(p.precio()) ? "GRIS " + Compras.leFaltan(this.jugador, p.precio()) : this.pendiente.equals(clave(p)) ? "VERDE " + this.confirma(precio) : "ORO " + Compras.rotulo("Comprar", p.precio())),
				List.of(() -> {
					this.expuesta = cual;
					if (ya || !this.paga(p.precio()) || this.seguro(clave(p), "¿Te la envuelvo?")) {
						this.contestar(Forja.comprar(this.jugador, p));
					}
				})
			);
		}
		return v;
	}

	private VentanaDeMenu enElYunque(VentanaDeMenu v) {
		ItemStack i = this.objeto();
		Inventory inv = this.jugador.getInventory();
		IntStream.rangeClosed(0, Inventory.SLOT_OFFHAND).filter(n -> Forja.vale(inv.getItem(n))).forEach(n -> {
			ItemStack q = inv.getItem(n);
			v.cosa("h" + n, Toldo.nombre(this.jugador, q), null, q, VentanaDeMenu.marcas("lleva", "", "puesto", n >= Inventory.INVENTORY_SIZE && n < Inventory.SLOT_OFFHAND ? "" : null, "estado", estado(q)), List.of(() -> this.elegir(n)));
		});
		int equipo = Forja.equipo(this.jugador);
		String suma = "¤" + Texto.numero(equipo);
		v.dato("equipo", equipo == 0 ? "GRIS Tu equipo está como nuevo" : this.pendiente.equals(clave(equipo)) ? "VERDE " + this.confirma(suma) : (this.paga(equipo) ? "OTRO " : "GRIS ") + Compras.rotulo("Reparar todo el equipo", equipo)).hace("equipo", () -> {
			int ahora = Forja.equipo(this.jugador);
			if (ahora < Compras.CARO || this.seguro(clave(ahora), "¿Reparo tu armadura y los objetos de tu barra?")) {
				this.contestar(Forja.repararEquipo(this.jugador));
			}
		});
		if (i.isEmpty()) {
			return v.dato("vacio", "No llevas nada que arreglar").dato("vacio2", "Trae un arma, una herramienta o una armadura.");
		}
		int cuesta = Forja.arreglo(i);
		List<ItemStack> sale = Forja.desguace(i);
		boolean espera = this.pendiente.equals(DESGUACE);
		v.dato("sobre", "h" + this.hueco)
			.dato("a0", cuesta == 0 ? "GRIS No necesita " + (Propio.noSeRompe(i) ? "mantenimiento" : "reparación") : this.vales() == 0 && !this.paga(cuesta) ? "GRIS " + Compras.leFaltan(this.jugador, cuesta) : "ORO " + this.reparar(i, cuesta))
			.dato("grabar", (this.paga(Forja.GRABADO) || i.has(DataComponents.CUSTOM_NAME) ? "OTRO " : "GRIS ") + Compras.rotulo("Grabar nombre", Forja.GRABADO))
			.dato("desguazar", sale.isEmpty() ? "GRIS No se desguaza" : espera ? "VERDE " + breve(this.confirma()) : "ROJO Desguazar")
			.hace("reparar", () -> this.hacer(q -> this.contestar(Forja.reparar(this.jugador, q))))
			.hace("grabar", () -> this.hacer(q -> this.preguntarNombre()))
			.hace("desguazar", () -> {
				if (!sale.isEmpty()) {
					this.hacer(q -> this.desguazar());
				}
			});
		if (this.vales() > 0 && cuesta > 0) {
			v.dato("vales", this.vales() == 1 ? "Te queda 1 reparación gratis" : "Te quedan " + this.vales() + " reparaciones gratis");
		}
		List<Forja.Mejora> l = Forja.mejoras(i);
		for (int n = 0; n < l.size(); n++) {
			Forja.Mejora m = l.get(n);
			int precio = m.precio();
			if (this.elegida.startsWith("mejora " + m.nombre())) { // Tras mejorarlo sigue siendo el elegido, ya con el nivel siguiente.
				v.dato("elegido", "m" + n);
			}
			v.cosa(
				"m" + n, m.siguiente(), m.que(), ItemStack.EMPTY,
				VentanaDeMenu.marcas("ahora", m.ahora(), "maximo", m.maximo(), "cuesta", precio > 0 ? precio : null, "a0",
					precio == 0 ? "GRIS Está al máximo" : !this.paga(precio) ? "GRIS " + Compras.leFaltan(this.jugador, precio) : this.pendiente.equals(clave(m)) ? "VERDE " + this.confirma("¤" + Texto.numero(precio)) : "ORO " + Compras.rotulo(m.ahora() == 0 ? "Añadir" : "Mejorar", precio)),
				List.of(() -> {
					this.elegida = clave(m);
					if (precio < Compras.CARO && precio > 0) {
						this.pendiente = clave(m);
					}
					this.subir(m);
				})
			);
		}
		return v;
	}

	// --- En Bedrock, con el mismo reparto que las demás tiendas --------------------------------------------------------

	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		Aspecto l = Aspecto.tienda(this.jugador, CLAVE, "Taller", frase)
			.pestana("Trabajos", this.pagina == Pagina.TRABAJOS || this.pagina == Pagina.ELEGIR, () -> this.ir(Pagina.TRABAJOS, SALUDO)).pestana("Vitrina del día", this.pagina == Pagina.VITRINA, this::verVitrina);
		switch (this.pagina) {
			case TRABAJOS, ELEGIR -> this.enElEstante(l);
			case MEJORAS -> this.encantamientos(l.pestana("Mejorar", true, () -> {
			}));
			case VITRINA -> this.enLaVitrina(l);
		}
		return l;
	}

	private static Aspecto.Toque toque(Aspecto.Papel papel, String texto, Runnable accion) {
		return new Aspecto.Toque(papel, texto, accion);
	}

	/** Un botón que cobra: en verde, si espera el segundo toque; en gris, si no le llega. */
	private Aspecto.Toque cobra(String verbo, int precio, String espera, Runnable accion) {
		boolean confirma = this.pendiente.equals(espera), paga = this.paga(precio);
		return toque(!paga ? Aspecto.Papel.GRIS : confirma ? Aspecto.Papel.VERDE : Aspecto.Papel.ORO, !paga ? Compras.leFaltan(this.jugador, precio) : Compras.rotulo(confirma ? "Confirmar" : verbo, precio), accion);
	}

	/** Lo que lleva encima, cada cosa con lo gastada que está y sus trabajos. */
	private void enElEstante(Aspecto l) {
		l.sinNada("No llevas nada que arreglar\nTrae un arma, una herramienta o una armadura", "ui/calvos/boton/taller");
		for (int n = 0; n <= Inventory.SLOT_OFFHAND; n++) {
			if (Forja.vale(this.jugador.getInventory().getItem(n))) {
				this.pieza(l, n, this.jugador.getInventory().getItem(n).copy());
			}
		}
		int equipo = Forja.equipo(this.jugador);
		if (equipo > 0) {
			l.articulo(this.paga(equipo) ? 'a' : 'r', Texto.numero(equipo), "Todo el equipo", Formularios.imagen(this.jugador, new ItemStack(Items.IRON_CHESTPLATE)), List.of(linea("&7Repara de una vez tu armadura y los objetos de tu barra.")),
				List.of(this.cobra("Reparar todo", equipo, clave(equipo), () -> {
					int ahora = Forja.equipo(this.jugador);
					if (ahora < Compras.CARO || !this.paga(ahora) || this.seguro(clave(ahora), Compras.quedaran(this.jugador, ahora))) {
						this.pendiente = "";
						this.contestar(Forja.repararEquipo(this.jugador));
					}
				})), this.pendiente.equals(clave(equipo)));
		}
	}

	private void pieza(Aspecto l, int n, ItemStack i) {
		int cuesta = Forja.arreglo(i), queda = i.getMaxDamage() - i.getDamageValue();
		boolean rota = Propio.rota(i), mal = rota || queda * 4 < i.getMaxDamage();
		List<ItemStack> sale = Forja.desguace(i);
		ItemStack papel = i.copy();
		papel.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		List<Component> que = new ArrayList<>();
		que.add(linea(!i.isDamageableItem() ? "&aNo se desgasta" : (rota || mal ? "&c" : i.isDamaged() ? "&e" : "&a") + estado(i) + "&7: " + Texto.numero(queda) + " de " + Texto.numero(i.getMaxDamage())));
		que.addAll(FichaTactil.detalles(this.jugador, papel));
		if (!sale.isEmpty()) {
			que.add(linea("&7Si lo desguazas, recibes " + Forja.escribir(sale) + "."));
		}
		List<Aspecto.Toque> toques = new ArrayList<>();
		if (n == this.hueco && this.pendiente.equals(DESGUACE)) {
			toques.add(toque(Aspecto.Papel.VERDE, "Sí, desguazar", this.sobre(n, i, q -> this.desguazar())));
			toques.add(toque(Aspecto.Papel.GRIS, "No, conservarlo", this.sobre(NINGUNO, i, null)));
		} else {
			if (cuesta > 0) {
				boolean gratis = this.vales() > 0, paga = gratis || this.paga(cuesta);
				toques.add(toque(paga ? Aspecto.Papel.ORO : Aspecto.Papel.GRIS, paga ? this.reparar(i, cuesta) : Compras.leFaltan(this.jugador, cuesta), this.sobre(n, i, q -> this.contestar(Forja.reparar(this.jugador, q)))));
			}
			toques.add(toque(cuesta > 0 ? Aspecto.Papel.AZUL : Aspecto.Papel.ORO, cuesta > 0 ? "Mejorar" : "Mejorar o grabar", this.sobre(n, i, q -> this.ir(Pagina.MEJORAS, "Elige un encantamiento."))));
			if (!sale.isEmpty()) {
				toques.add(toque(Aspecto.Papel.ROJO, "Desguazar", this.sobre(n, i, q -> this.desguazar())));
			}
		}
		l.articulo(rota || i.isDamaged() ? 'x' : 't', rota ? "§cRoto" : i.isDamaged() ? (mal ? "§c" : "§f") + Math.max(1, 100 * queda / i.getMaxDamage()) + " %" : "Nuevo", Toldo.nombre(this.jugador, i), Formularios.imagen(this.jugador, i), que, toques, n == this.hueco);
	}

	/** Un trabajo sobre la pieza de ese hueco, que es la que se estaba viendo. Con null, solo se vuelve a mirar. */
	private Runnable sobre(int n, ItemStack visto, Consumer<ItemStack> trabajo) {
		return () -> {
			if (trabajo == null) {
				this.pendiente = "";
				this.contestar(SALUDO);
				return;
			}
			if (n != this.hueco) {
				this.pendiente = "";
			}
			this.hueco = n;
			this.visto = visto;
			this.hacer(trabajo);
		};
	}

	private void encantamientos(Aspecto l) {
		ItemStack i = this.objeto();
		String nombre = Toldo.nombre(this.jugador, i);
		List<Forja.Mejora> son = this.lista();
		Forja.Mejora mirada = this.elegida();
		for (Forja.Mejora m : son) {
			int precio = m.precio();
			List<Component> que = new ArrayList<>(List.of(linea("&f" + m.que()), linea("&7Para: &f" + nombre)));
			if (m.maximo() > 1) {
				que.add(linea("&7Nivel: &f" + m.ahora() + "&7 de &f" + m.maximo()));
			}
			l.articulo(precio == 0 ? 'x' : this.paga(precio) ? 'a' : 'r', precio == 0 ? "Tope" : Texto.numero(precio), m.siguiente(), Formularios.imagen(this.jugador, new ItemStack(precio == 0 ? Items.BOOK : Items.ENCHANTED_BOOK)), que, List.of(
				precio == 0 ? toque(Aspecto.Papel.GRIS, "Está al máximo", () -> this.subir(m)) : this.cobra(m.ahora() == 0 ? "Añadir" : "Mejorar", precio, clave(m), () -> {
					this.elegida = clave(m);
					if (precio < Compras.CARO) {
						this.pendiente = clave(m);
					}
					this.subir(m);
				})
			), m == mirada);
		}
		boolean paga = this.paga(Forja.GRABADO);
		l.articulo(paga ? 'a' : 'r', Texto.numero(Forja.GRABADO), "Grabar un nombre", Formularios.imagen(this.jugador, new ItemStack(Items.NAME_TAG)), List.of(linea("&7Escribe el nombre que quieras y elige su color."), linea("&7Para: &f" + nombre)), List.of(
			toque(paga || i.has(DataComponents.CUSTOM_NAME) ? Aspecto.Papel.ORO : Aspecto.Papel.GRIS, paga ? Compras.rotulo("Grabar", Forja.GRABADO) : i.has(DataComponents.CUSTOM_NAME) ? "Cambiar el nombre" : Compras.leFaltan(this.jugador, Forja.GRABADO),
				() -> this.hacer(q -> this.preguntarNombre()))
		), false);
	}

	private void enLaVitrina(Aspecto l) {
		List<Forja.Pieza> piezas = Forja.expuestas();
		boolean ya = Forja.vendida(this.jugador);
		for (int k = 0; k < piezas.size(); k++) {
			Forja.Pieza p = piezas.get(k);
			int cual = k;
			l.articulo(ya ? 'x' : this.paga(p.precio()) ? 'a' : 'r', ya ? "Mañana" : Texto.numero(p.precio()), p.nombre(), Formularios.imagen(this.jugador, p.hacer()),
				p.explicados().stream().map(e -> linea("&f" + e.nombre() + "&7: " + Character.toLowerCase(e.que().charAt(0)) + e.que().substring(1))).toList(),
				List.of(ya ? toque(Aspecto.Papel.GRIS, "Mañana habrá otras tres", () -> this.contestar("Mañana tendré otras tres.")) : this.cobra("Comprar", p.precio(), clave(p), () -> {
					this.expuesta = cual;
					if (p.precio() < Compras.CARO || !this.paga(p.precio()) || this.seguro(clave(p), Compras.quedaran(this.jugador, p.precio()))) {
						this.contestar(Forja.comprar(this.jugador, p));
					}
				})), k == this.expuesta);
		}
	}

	/** En una palabra o dos, lo gastado que está. */
	private static String estado(ItemStack i) {
		int queda = i.getMaxDamage() - i.getDamageValue();
		return Propio.rota(i) ? "Inutilizado" : !i.isDamaged() ? "Como nuevo" : queda * 4 >= i.getMaxDamage() * 3 ? "Poco gastado" : queda * 4 > i.getMaxDamage() ? "Gastado" : "Muy gastado";
	}

	// --- Los botones --------------------------------------------------------------------------------------------------

	@Override
	protected void rellenar() {
		if (!Forja.vale(this.objeto())) {
			this.hueco = NINGUNO;
		}
		this.visto = this.objeto().copy();
		this.abajo.clearContent();
		List<Slot> son = this.hondo() ? this.tapadas : this.suyas;
		for (int n = 0; n < MOCHILA; n++) {
			this.slots.set(HUECOS + n, son.get(n));
		}
		if (!this.tactil) {
			this.boton(0, 4, 1, icono(Items.ANVIL, "&fTrabajos", "&7Repara, mejora, graba o desguaza"), j -> this.ir(Pagina.TRABAJOS, SALUDO), 5, Toldo.PESTANAS, 82, Toldo.ALTO);
			this.boton(4, 5, 1, VITRINA.get(), j -> this.verVitrina(), 89, Toldo.PESTANAS, 82, Toldo.ALTO);
		}
		switch (this.pagina) {
			case TRABAJOS -> this.trabajos();
			case MEJORAS -> this.mejoras();
			case VITRINA -> this.laVitrina();
			case ELEGIR -> this.eleccion();
		}
	}

	private void ir(Pagina p, String frase) {
		this.pagina = p;
		this.pendiente = "";
		this.elegida = "";
		this.contestar(frase);
	}

	/** Hace el trabajo si sobre el yunque sigue lo mismo que se veía. */
	private void hacer(Consumer<ItemStack> trabajo) {
		ItemStack i = this.objeto();
		if (i.isEmpty() || !ItemStack.isSameItemSameComponents(i, this.visto)) {
			this.pendiente = "";
			this.contestar(i.isEmpty() ? "Elige antes un objeto de tu inventario." : "Ha cambiado. Míralo otra vez.");
			return;
		}
		trabajo.accept(i);
	}

	/** @return si ya era el segundo clic; tras el primero, lo que va a pasar se lee arriba, y el propio botón pide el segundo */
	private boolean seguro(String que, String aviso) {
		if (this.pendiente.equals(que)) {
			this.pendiente = "";
			return true;
		}
		this.pendiente = que;
		this.contestar(aviso);
		return false;
	}

	private static String clave(int equipo) {
		return "equipo" + equipo;
	}

	private void elegir(int hueco) {
		ItemStack i = this.jugador.getInventory().getItem(hueco);
		this.pendiente = "";
		if (!Forja.vale(i)) {
			this.contestar(i.isEmpty() ? "Ahí no llevas nada." : "Solo armas, herramientas y armaduras.");
			return;
		}
		this.hueco = hueco;
		if (this.pagina != Pagina.MEJORAS) {
			this.pagina = Pagina.TRABAJOS;
		}
		this.contestar(i.isDamaged() ? "A ver qué le has hecho." : "Bonita pieza.");
	}

	@Override
	protected Consumer<ServerPlayer> propio(int hueco) {
		if (this.hondo()) {
			return this.acciones.get(hueco);
		}
		return this.slots.get(hueco).container instanceof Inventory && this.slots.get(hueco).hasItem() ? j -> this.elegir(this.slots.get(hueco).getContainerSlot()) : null;
	}

	/** Lo que está sobre el yunque y la armadura que lleva puesta. */
	private void sobreElYunque() {
		ItemStack i = this.objeto();
		if (!i.isEmpty() && this.tactil) {
			// Un formulario no enseña la barra de desgaste ni los encantamientos.
			ItemStack papel = i.copy();
			papel.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
			List<Component> l = new ArrayList<>(FichaTactil.detalles(this.jugador, papel));
			int queda = i.getMaxDamage() - i.getDamageValue();
			l.add(linea(Propio.rota(i) ? "&cInutilizado: repáralo para volver a usarlo" : i.isDamageableItem() ? (queda * 4 < i.getMaxDamage() ? "&c" : "&f") + "Estado: " + Texto.numero(queda) + " de " + Texto.numero(i.getMaxDamage()) : "&fEstado: no se gasta"));
			papel.set(DataComponents.LORE, new ItemLore(l));
			this.getContainer().setItem(YUNQUE, papel);
		} else if (!i.isEmpty()) {
			this.getContainer().setItem(YUNQUE, i.copy());
		} else if (!this.dibujado) {
			this.getContainer().setItem(YUNQUE, icono(Items.ANVIL, "&fElige un objeto", "&7Haz clic en un arma, una herramienta", "&7o una armadura de tu inventario"));
		}
		if (this.tactil || this.hondo()) {
			return;
		}
		for (int k = 0; k < PUESTO.length; k++) {
			int suyo = 39 - k;
			ItemStack p = this.jugador.getInventory().getItem(suyo);
			if (!p.isEmpty()) {
				this.escaparate(PUESTO[k], p, List.of(linea("&eHaz clic para elegir")), j -> this.elegir(suyo));
			}
		}
	}

	@Override
	protected String retrato() {
		return this.pagina == Pagina.TRABAJOS && !this.objeto().isEmpty() ? Formularios.imagen(this.jugador, this.objeto()) : null;
	}

	/** El botón dorado de abajo, a la derecha. */
	private void principal(ItemStack icono, Consumer<ServerPlayer> accion) {
		// En un móvil salen en lista, por orden: esto va antes que las tarjetas.
		this.boton(this.tactil ? TARJETAS - 1 : this.pie() + 3, this.tactil ? 1 : 6, 1, icono, accion, Pie.DERECHA, this.altoPie(), Pie.LARGO, Pie.ALTO);
	}

	/** Un botón al pie del panel, donde estaría la barra de objetos. Va sin nombre: el juego enseñaría en la pantalla el de la casilla que se lleva en la mano. */
	private void alPie(int columna, int ancho, ItemStack icono, Consumer<ServerPlayer> accion, double x, double w) {
		for (int n = BARRA + columna; n < BARRA + columna + ancho; n++) {
			ItemStack i = this.callado(con(icono.copy(), "nada"));
			i.set(DataComponents.CUSTOM_NAME, Component.empty());
			this.abajo.setItem(n, marcar(i, HUECOS + BARRA + columna, x, HONDO, w, Pie.ALTO));
			this.acciones.put(HUECOS + n, accion);
		}
	}

	private void verVitrina() {
		this.ir(Pagina.VITRINA, Forja.vendida(this.jugador) ? "Mañana tendré otras tres." : "Una pieza al día por persona.");
	}

	private void trabajos() {
		this.sobreElYunque();
		ItemStack i = this.objeto();
		int cuesta = Forja.arreglo(i), equipo = Forja.equipo(this.jugador);
		boolean gratis = this.vales() > 0;
		if (!this.tactil || cuesta > 0) {
			this.principal(icono(Items.ANVIL, (cuesta == 0 ? "&7" : "&f") + this.reparar(i, cuesta), cuesta == 0 ? "&7No hace falta" : gratis ? "&7Te quedan " + this.vales() : Propio.rota(this.objeto()) ? "&7Está inutilizado y quedará como nuevo" : "&7Quedará como nuevo"),
				j -> this.hacer(q -> this.contestar(Forja.reparar(j, q))));
		}
		List<ItemStack> sale = Forja.desguace(i);
		this.tarjeta(0, Items.ENCHANTED_BOOK, "Mejorar", "Sube el nivel de sus encantamientos o ponle otros", !i.isEmpty(), j -> this.hacer(q -> this.ir(Pagina.MEJORAS, "Elige un encantamiento.")));
		this.tarjeta(1, Items.NAME_TAG, "Grabar nombre", "Ponle el nombre que quieras · ¤" + Forja.GRABADO, !i.isEmpty(), j -> this.hacer(q -> this.preguntarNombre()));
		this.tarjeta(2, Items.GRINDSTONE, this.pendiente.equals(DESGUACE) ? this.confirma() : "Desguazar", sale.isEmpty() ? "No se aprovecha nada" : "Recibes " + Forja.escribir(sale), !sale.isEmpty(), j -> this.hacer(q -> this.desguazar()));
		if (!this.tactil || equipo > 0) {
			this.boton(this.pie(), 3, 1, icono(Items.IRON_CHESTPLATE, equipo == 0 ? "&7Reparar el equipo" : this.pendiente.equals(clave(equipo)) ? "&a" + this.confirma("¤" + Texto.numero(equipo)) : "&f" + Compras.rotulo("Reparar el equipo", equipo), equipo == 0 ? "&7Está como nuevo" : "&7Tu armadura y tu barra de objetos"), j -> {
				int ahora = Forja.equipo(j);
				if (ahora == 0 || this.seguro(clave(ahora), Compras.quedaran(this.jugador, ahora))) {
					this.contestar(Forja.repararEquipo(j));
				}
			}, Pie.IZQUIERDA, this.altoPie(), Pie.CORTO, Pie.ALTO);
		}
		if (this.tactil) {
			this.boton(this.pie() - 1, 1, 1, VITRINA.get(), j -> this.verVitrina());
			this.boton(17, 1, 1, icono(Items.CHEST, "&fElegir otro objeto", "&7De los que llevas encima"), j -> this.ir(Pagina.ELEGIR, "¿Qué ponemos en el yunque?"));
		}
	}

	/** Lo que dice el botón principal. Las armas que no se rompen llevan mantenimiento; lo demás se repara. */
	private String reparar(ItemStack i, int cuesta) {
		String que = Propio.noSeRompe(i) ? "Mantenimiento" : "Reparar";
		return cuesta == 0 ? que : this.vales() > 0 ? que + " gratis" : Compras.rotulo(que, cuesta);
	}

	private void tarjeta(int k, Item icono, String nombre, String nota, boolean viva, Consumer<ServerPlayer> accion) {
		if (this.tactil && !viva) {
			return;
		}
		ItemStack i = icono(icono, (viva ? "&f" : "&7") + nombre, "&7" + nota);
		this.boton(TARJETAS + 3 * k, 3, 2, i, accion, COLUMNA[k], 72.4, ANCHO, 31.6);
		this.iconoDeLinea(TARJETAS + 3 * k + 1, i);
	}

	private void desguazar() {
		List<ItemStack> sale = Forja.desguace(this.objeto());
		if (this.seguro(DESGUACE, "Te doy " + Forja.escribir(sale) + ". ¿Hecho?")) {
			this.contestar(Forja.desguazar(this.jugador, this.hueco));
		}
	}

	/** Mejorar y elegir otro objeto son pasos de un trabajo. La vitrina está en una pestaña, salvo en Bedrock, que no las tiene. */
	@Override
	protected Runnable atras() {
		return this.pagina == Pagina.MEJORAS || this.pagina == Pagina.ELEGIR || this.tactil && this.pagina != this.entrada && this.pagina == Pagina.VITRINA ? () -> this.ir(Pagina.TRABAJOS, SALUDO) : null;
	}

	private static final String SALUDO = "Tú dirás.";

	@Override
	protected String alVolver() {
		return SALUDO;
	}

	@Override
	protected void soltar() {
		this.pendiente = "";
	}

	private void volver() {
		if (this.hondo()) {
			this.alPie(0, 3, this.iconoSalir(), j -> this.salir(), Pie.IZQUIERDA, Pie.CORTO);
			return;
		}
		this.boton(this.pie(), 3, 1, this.iconoSalir(), j -> this.salir(), Pie.IZQUIERDA, this.altoPie(), Pie.CORTO, Pie.ALTO);
	}

	private List<Forja.Mejora> lista() {
		return this.objeto().isEmpty() ? List.of() : Forja.mejoras(this.objeto()).stream().limit(POR_PAGINA).toList();
	}

	private static String clave(Forja.Mejora m) {
		return "mejora " + m.siguiente();
	}

	/** Lo que se lee de su precio al pasar por encima. */
	private String cuesta(String que, int precio) {
		return this.pendiente.equals(que) ? "&a" + this.confirma("¤" + Texto.numero(precio)) : (this.paga(precio) ? "&e" : "&c") + "¤" + Texto.numero(precio);
	}

	private void subir(Forja.Mejora m) {
		if (m.precio() == 0) {
			this.contestar("Más no puedo subirlo.");
		} else if (!this.paga(m.precio())) {
			this.pendiente = "";
			this.contestar(Compras.faltan(this.jugador, m.precio()));
		} else if (this.seguro(clave(m), Compras.quedaran(this.jugador, m.precio()))) {
			this.hacer(q -> this.contestar(Forja.mejorar(this.jugador, q, m)));
		}
	}

	/** El que se ha pulsado o, si no, el primero que se le puede poner. */
	private Forja.Mejora elegida() {
		List<Forja.Mejora> l = this.lista();
		return l.stream().filter(m -> this.elegida.equals(clave(m))).findFirst().or(() -> l.stream().filter(m -> m.precio() > 0).findFirst()).or(() -> l.stream().findFirst()).orElse(null);
	}

	private void mirar(Forja.Mejora m) {
		this.elegida = clave(m);
		this.contestar(m.precio() == 0 ? "Más no puedo subirlo." : "¿Te lo pongo?");
	}

	private void mejoras() {
		this.sobreElYunque();
		List<Forja.Mejora> l = this.lista();
		for (int n = 0; n < l.size(); n++) {
			Forja.Mejora m = l.get(n);
			int k = n % 3, f = n / 3;
			boolean tope = m.precio() == 0;
			this.boton(REJILLA + 9 * f + 3 * k, 3, 1, icono(tope ? Items.BOOK : Items.ENCHANTED_BOOK, (tope ? "&7" : "&f") + m.siguiente(), tope ? "&7Al máximo" : this.cuesta(clave(m), m.precio())),
				j -> {
					if (this.hondo()) {
						this.mirar(m);
					} else {
						this.subir(m);
					}
				}, COLUMNA[k], MEJORAS[f], ANCHO, 16.2);
		}
		Forja.Mejora m = this.elegida();
		if (m != null && this.hondo() && m.precio() > 0) {
			this.alPie(3, 6, icono(Items.ENCHANTED_BOOK, "&fMejorar"), j -> {
				if (this.elegida.equals(clave(m))) {
					// Elegirlo ya ha sido el primer clic.
					this.pendiente = this.elegida;
				}
				this.subir(m);
			}, Pie.DERECHA, Pie.LARGO);
		}
		this.volver();
	}

	private static String clave(Forja.Pieza p) {
		return "pieza " + p.nombre() + Forja.hoy();
	}

	private void laVitrina() {
		List<Forja.Pieza> l = Forja.expuestas();
		boolean ya = Forja.vendida(this.jugador);
		for (int k = 0; k < l.size(); k++) {
			Forja.Pieza p = l.get(k);
			ItemStack i = p.hacer();
			String nombre = (ya ? "&7" : "&f") + p.nombre();
			ItemStack boton = icono(p.item(), nombre, "&7" + String.join(", ", p.conEncantos()), ya ? "&7Hoy ya te has llevado una" : this.cuesta(clave(p), p.precio()));
			boton.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			Consumer<ServerPlayer> comprar = j -> {
				if (ya || !this.paga(p.precio()) || this.seguro(clave(p), Compras.quedaran(this.jugador, p.precio()))) {
					this.contestar(Forja.comprar(j, p));
				}
			};
			if (this.hondo()) {
				int cual = k;
				this.boton(9 + 3 * k, 3, 5, icono(p.item(), nombre), j -> {
					this.expuesta = cual;
					this.pendiente = "";
					this.contestar(ya ? "Mañana tendré otras tres." : "Buen ojo.");
				}, COLUMNA[k], 35.6, ANCHO, 89.4);
				this.icono(3 * k + 19, con(i, "chico/grande_" + BuiltInRegistries.ITEM.getKey(p.item()).getPath()));
				if (k == this.expuesta && !ya) {
					this.alPie(0, 9, icono(p.item(), nombre), comprar, Pie.IZQUIERDA, Pie.SOLO);
				}
			} else {
				this.boton(3 * k + (this.tactil ? 0 : 9), 1, 1, boton, comprar);
			}
		}
		if (this.tactil) {
			this.volver();
		}
	}

	/** En un móvil no se puede tocar el inventario: se elige de una lista. */
	private void eleccion() {
		int n = 0;
		for (int h = 0; h <= Inventory.SLOT_OFFHAND && n < this.pie(); h++) {
			ItemStack i = this.jugador.getInventory().getItem(h);
			if (Forja.vale(i)) {
				int suyo = h;
				ItemStack b = i.copy();
				b.set(DataComponents.LORE, new ItemLore(List.of(linea("&7" + Texto.numero(i.getMaxDamage() - i.getDamageValue()) + " de " + Texto.numero(i.getMaxDamage())))));
				this.getContainer().setItem(n, b);
				this.acciones.put(n++, j -> this.elegir(suyo));
			}
		}
		this.volver();
	}

	// --- Grabar un nombre ---------------------------------------------------------------------------------------------

	private void preguntarNombre() {
		GRABANDO.put(this.jugador.getUUID(), new Elegido(this.hueco, this.visto));
		this.irse(j -> preguntarNombre(j, null));
	}

	private static void preguntarNombre(ServerPlayer j, String aviso) {
		Elegido e = GRABANDO.get(j.getUUID());
		boolean tiene = e.visto.has(DataComponents.CUSTOM_NAME);
		List<ActionButton> l = new ArrayList<>();
		TINTAS.forEach((color, tinta) -> l.add(Ventanas.boton(tinta.icono, Character.toUpperCase(color.charAt(0)) + color.substring(1), null, 160, Ventanas.plantilla("taller grabar " + color + " $(nombre)"))));
		if (tiene) {
			l.add(Ventanas.boton("grindstone", "&fQuitar el nombre", "&7Es gratis", 160, Ventanas.orden("/taller borrar")));
		}
		if (e.hueco == j.getInventory().getSelectedSlot() && Armas.de(Armas.puesto(e.visto)) != null && Armas.dueno(e.visto) == null) {
			l.add(Ventanas.boton("grindstone", "&fQuitar el aspecto", "&7Es gratis", 160, Ventanas.orden("/taller quitar")));
		}
		List<net.minecraft.server.dialog.body.DialogBody> cuerpo = new ArrayList<>();
		if (aviso != null) {
			cuerpo.add(Ventanas.texto("&c" + aviso));
		}
		cuerpo.add(Ventanas.ficha(e.visto.copy(), "&fEscribe el nombre y elige su color. Cuesta &e¤" + Forja.GRABADO + "&f."));
		Ventanas.abrir(j, "&6&lGrabar un nombre", true, DialogAction.CLOSE, cuerpo, List.of(Ventanas.campo("nombre", "Nombre", Forja.LARGO)), l, Ventanas.boton("Volver", null, 120, null), 2);
	}

	/** @param color el de su botón; null para quitar el nombre */
	static void grabar(ServerPlayer j, String color, String nombre) {
		Elegido e = GRABANDO.get(j.getUUID());
		if (e == null || !Mostrador.aMano(j, CLAVE) || color != null && !TINTAS.containsKey(color)) {
			Mostrador.guiar(j, CLAVE);
			return;
		}
		ItemStack i = j.getInventory().getItem(e.hueco);
		if (!ItemStack.isSameItemSameComponents(i, e.visto)) {
			abrir(j, Pagina.TRABAJOS, NINGUNO, "Ha cambiado. Elígelo otra vez.");
			return;
		}
		int tenia = Parcelas.cuenta(j.getUUID()).monedas;
		String dice = Forja.grabar(j, i, nombre, color == null ? null : TINTAS.get(color).color);
		if (color != null && Parcelas.cuenta(j.getUUID()).monedas == tenia) {
			preguntarNombre(j, dice);
			return;
		}
		abrir(j, Pagina.TRABAJOS, e.hueco, dice);
		GRABANDO.remove(j.getUUID());
	}

	public static void salir(UUID id) {
		GRABANDO.remove(id);
	}

	// --- El dibujo ----------------------------------------------------------------------------------------------------

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Texto.aviso("&fRoque: " + frase));
	}

	private static MutableComponent arte(JsonObject de, String cual) {
		return LAMINA.pieza(de.get(cual).getAsString());
	}

	private static MutableComponent arte(JsonArray de, int cual) {
		return LAMINA.pieza(de.get(cual).getAsString());
	}

	@Override
	protected Component titulo(String frase) {
		if (!this.dibujado || this.tactil) {
			return Compras.titulo(this.jugador, "Taller");
		}
		MutableComponent t = Toldo.cabecera(this.jugador, CLAVE, "Taller", frase, !this.hondo());
		t.append(arte(LAMINA.datos.getAsJsonArray("pestanas"), this.pagina == Pagina.VITRINA ? 1 : 0));
		switch (this.pagina) {
			case VITRINA -> this.dibujarVitrina(t);
			case MEJORAS -> this.dibujarMejoras(t);
			default -> this.dibujarTrabajos(t);
		}
		return t;
	}

	/** El yunque con el objeto y, a cada lado, cómo está. */
	private void dibujarObjeto(MutableComponent t, boolean solo) {
		JsonObject d = LAMINA.datos;
		t.append(arte(d, solo ? "tira" : "objeto"));
		ItemStack i = this.objeto();
		if (i.isEmpty()) {
			t.append(LAMINA.centrar("taller_pista", 6.2, CENTRADO, "Elige un objeto de tu inventario", CLARO));
		} else {
			boolean rota = Propio.rota(i);
			int queda = rota ? 0 : i.getMaxDamage() - i.getDamageValue();
			// El nombre lo traduce cada cliente: aquí va cómo está, y el objeto lleva el suyo al pasar por encima.
			t.append(LAMINA.centrar("taller_uso", 6.2, IZQUIERDA, estado(i), rota ? ROTO : CLARO)).append(LAMINA.centrar("taller_uso", 6.2, DERECHA, Texto.numero(queda) + " de " + Texto.numero(i.getMaxDamage()), CLARO))
				.append(arte(d.getAsJsonArray("barra"), rota ? 0 : Math.clamp(Math.round(20F * queda / i.getMaxDamage()), 1, 20)));
		}
		for (int k = 0; k < PUESTO.length && !solo; k++) {
			if (this.jugador.getInventory().getItem(39 - k).isEmpty()) {
				t.append(arte(d.getAsJsonArray("puesto"), k));
			}
		}
	}

	/** @param como oro, gris si no se puede o verde si espera el segundo clic */
	private void dibujarPrincipal(MutableComponent t, String texto, String como) {
		String donde = this.hondo() ? "_hondo" : "";
		MutableComponent aparte = Pie.conPrecio(this.hondo(), Pie.DERECHA, Pie.LARGO, texto, TINTA);
		if (aparte != null) {
			t.append(arte(LAMINA.datos.getAsJsonObject("principal" + donde), como)).append(aparte);
			return;
		}
		t.append(arte(LAMINA.datos.getAsJsonObject("principal" + donde), como)).append(LAMINA.centrar("taller_pie" + donde, 7, Pie.DERECHA + Pie.LARGO / 2, texto, como.equals("gris") ? APAGADO : TINTA));
	}

	/** El botón de abajo, a la izquierda. @param como acero, gris si no se puede o verde si espera el segundo clic */
	private void dibujarSegundo(MutableComponent t, String texto, String como) {
		String donde = this.hondo() ? "_hondo" : "";
		MutableComponent aparte = Pie.conPrecio(this.hondo(), Pie.IZQUIERDA, Pie.CORTO, texto, como.equals("verde") ? TINTA : CLARO);
		if (aparte != null) {
			t.append(arte(LAMINA.datos.getAsJsonObject("volver" + donde), como)).append(aparte);
			return;
		}
		boolean chico = LAMINA.ancho(texto, 7) > Pie.CORTO - 6;
		t.append(arte(LAMINA.datos.getAsJsonObject("volver" + donde), como)).append(LAMINA.centrar("taller_pie" + donde + (chico ? "_chico" : ""), chico ? 5.6 : 7, Pie.IZQUIERDA + Pie.CORTO / 2, texto, como.equals("gris") ? APAGADO : como.equals("verde") ? TINTA : CLARO));
	}

	private void dibujarTrabajos(MutableComponent t) {
		JsonObject d = LAMINA.datos;
		this.dibujarObjeto(t, false);
		ItemStack i = this.objeto();
		int cuesta = Forja.arreglo(i), equipo = Forja.equipo(this.jugador);
		List<ItemStack> sale = Forja.desguace(i);
		boolean[] vivas = {!i.isEmpty(), !i.isEmpty(), !sale.isEmpty()};
		String[] nombres = {"Mejorar", "Grabar nombre", "Desguazar"}, notas = {"Encantamientos", i.isEmpty() ? "Nombre propio" : "¤" + Forja.GRABADO, sale.isEmpty() ? "No disponible" : "Recibes material"};
		for (int k = 0; k < 3; k++) {
			boolean espera = k == 2 && vivas[k] && this.pendiente.equals(DESGUACE);
			t.append(arte(d.getAsJsonArray("tarjetas").get(k).getAsJsonObject(), espera ? "verde" : vivas[k] ? "viva" : "gris")).append(LAMINA.centrar("taller_tarjeta", 6.8, CENTRO[k], espera ? "Confirma" : nombres[k], espera ? TINTA : vivas[k] ? CLARO : APAGADO));
			t.append(LAMINA.centrar("taller_precio", 5.8, CENTRO[k], espera ? "con otro clic" : notas[k], espera ? TINTA : vivas[k] ? SUAVE : APAGADO));
		}
		String suma = "¤" + Texto.numero(equipo);
		boolean espera = equipo > 0 && this.pendiente.equals(clave(equipo));
		this.dibujarSegundo(t, equipo == 0 ? "Equipo" : espera ? breve(this.confirma(suma)) : Precio.boton("Equipo", suma), equipo == 0 ? "gris" : espera ? "verde" : "acero");
		this.dibujarPrincipal(t, i.isEmpty() ? "Reparar" : cuesta == 0 ? "No necesita " + (Propio.noSeRompe(i) ? "mantenimiento" : "reparación") : this.reparar(i, cuesta), cuesta > 0 ? "oro" : "gris");
	}

	private void dibujarMejoras(MutableComponent t) {
		t.append(arte(LAMINA.datos, "cuerpo"));
		this.dibujarObjeto(t, true);
		List<Forja.Mejora> l = this.lista();
		Forja.Mejora elegido = this.elegida();
		for (int n = 0; n < POR_PAGINA; n++) {
			Forja.Mejora m = n < l.size() ? l.get(n) : null;
			int k = n % 3, f = n / 3;
			boolean tope = m != null && m.precio() == 0, paga = m != null && this.paga(m.precio()), elegida = m != null && m.equals(elegido);
			String como = m == null ? "vacia" : elegida ? "elegida" : tope ? "tope" : paga ? "libre" : "cara";
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("mejoras").getAsJsonObject(String.valueOf(f)).getAsJsonArray(como).get(k).getAsString()));
			if (m == null) {
				continue;
			}
			boolean cabe = LAMINA.ancho(m.siguiente(), 5.6) <= ANCHO - 5;
			t.append(LAMINA.centrar("taller_mejora" + f + (cabe ? "" : "_chica"), cabe ? 5.6 : 4.8, CENTRO[k], m.siguiente(), elegida ? TINTA : tope ? APAGADO : CLARO))
				.append(LAMINA.centrar("taller_coste" + f, 5.6, CENTRO[k], tope ? "Al máximo" : "¤" + Texto.numero(m.precio()), elegida ? TINTA : tope ? APAGADO : paga ? CLARO : Toldo.GRIS));
		}
		List<String> que = LAMINA.partir(elegido == null ? "No admite encantamientos." : elegido.que(), 6.6, LARGO - 16);
		if (elegido != null) {
			t.append(LAMINA.centrar("taller_titulo", 8.6, CENTRADO, elegido.siguiente(), CLARO))
				.append(LAMINA.centrar("taller_sub", 5.8, CENTRADO, elegido.precio() == 0 ? "Ya está al máximo" : elegido.ahora() == 0 ? "Encantamiento nuevo" : "Ahora tiene " + elegido.actual(), APAGADO));
		}
		for (int n = 0; n < Math.min(2, que.size()); n++) {
			t.append(LAMINA.centrar("taller_linea" + n, 6.6, CENTRADO, que.get(n), SUAVE));
		}
		this.dibujarSegundo(t, "Volver", "acero");
		if (elegido == null || elegido.precio() == 0) {
			this.dibujarPrincipal(t, elegido == null ? "Mejorar" : "Al máximo", "gris");
			return;
		}
		int falta = elegido.precio() - Parcelas.cuenta(this.jugador.getUUID()).monedas;
		boolean espera = this.pendiente.equals(clave(elegido));
		String precio = "¤" + Texto.numero(elegido.precio());
		this.dibujarPrincipal(t, falta > 0 ? "Te faltan ¤" + Texto.numero(falta) : espera ? this.confirma(precio) : Precio.boton("Mejorar", precio), falta > 0 ? "gris" : espera ? "verde" : "oro");
	}

	private void dibujarVitrina(MutableComponent t) {
		t.append(arte(LAMINA.datos, "cuerpo")).append(arte(LAMINA.datos, "sala"));
		List<Forja.Pieza> l = Forja.expuestas();
		boolean ya = Forja.vendida(this.jugador);
		for (int k = 0; k < l.size(); k++) {
			Forja.Pieza p = l.get(k);
			t.append(arte(LAMINA.datos.getAsJsonArray("piezas").get(k).getAsJsonObject(), ya ? "vendida" : k == this.expuesta ? "elegida" : "libre"));
			// De qué es ya lo dice su dibujo.
			List<String> nombre = LAMINA.partir(corto(p), 6.2, ANCHO - 6);
			for (int n = 0; n < Math.min(2, nombre.size()); n++) {
				t.append(LAMINA.centrar("taller_pieza" + n, 6.2, CENTRO[k], nombre.get(n), ya ? APAGADO : CLARO));
			}
			if (!ya) {
				t.append(LAMINA.centrar("taller_cuesta", 7, CENTRO[k], "¤" + Texto.numero(p.precio()), this.paga(p.precio()) ? CLARO : Toldo.GRIS));
			}
		}
		Forja.Pieza p = l.get(this.expuesta);
		t.append(LAMINA.centrar("taller_nombre", 8.6, CENTRADO, corto(p), CLARO));
		List<Forja.Encanto> encantos = p.explicados();
		for (int n = 0; n < Math.min(2, encantos.size()); n++) {
			t.append(LAMINA.centrar("taller_encanto" + n, 6.6, CENTRADO, encantos.get(n).nombre(), 0xFFD66E)).append(LAMINA.centrar("taller_que" + n, 5.8, CENTRADO, encantos.get(n).que(), SUAVE));
		}
		int falta = p.precio() - Parcelas.cuenta(this.jugador.getUUID()).monedas;
		boolean vivo = !ya && falta <= 0, espera = vivo && this.pendiente.equals(clave(p));
		String precio = "¤" + Texto.numero(p.precio());
		String texto = ya ? "Mañana habrá otras tres" : falta > 0 ? "Te faltan ¤" + Texto.numero(falta) : espera ? this.confirma(precio) : Precio.boton("Comprar", precio);
		MutableComponent aparte = Pie.conPrecio(true, Pie.IZQUIERDA, Pie.SOLO, texto, TINTA);
		t.append(arte(LAMINA.datos.getAsJsonObject("comprar"), espera ? "verde" : vivo ? "oro" : "gris")).append(aparte != null ? aparte : LAMINA.centrar("taller_pie_hondo", 7, CENTRADO, texto, vivo ? TINTA : APAGADO));
	}

	private static String corto(Forja.Pieza p) {
		return p.nombre().replace(" de diamante", "");
	}
}
