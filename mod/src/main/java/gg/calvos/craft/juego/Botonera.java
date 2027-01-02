package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.Precio;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.phys.Vec3;

/**
 * Un cofre cuyos objetos son botones, así que funciona con Minecraft sin mods.
 * Con los gráficos del servidor el cofre se tapa con un dibujo ({@link Lamina}); sin ellos se ven iconos normales.
 */
abstract class Botonera extends ChestMenu {
	protected static final int HUECOS = 54;
	private static final int FUERA = -999;
	/** A esta distancia de donde se abrió, dejan de atender. */
	private static final double LEJOS = 6;
	/** Donde cae el ratón al abrir el menú: ahí no sale la descripción, que taparía medio menú nada más verlo. */
	private static final int RATON = 49;
	/** Sin el inventario del jugador, sus casillas son parte del panel: las tres filas de debajo del cofre, y la última, donde van los botones del pie. */
	protected static final int FICHA = HUECOS, PIE = 81;

	protected final Map<Integer, Consumer<ServerPlayer>> acciones = new HashMap<>();
	protected final ServerPlayer jugador;
	/** De dónde viene este menú: su botón de salir vuelve allí ({@link #salir}). */
	protected final Camino.Paso suPaso;
	private final Vec3 sitio;
	protected boolean dibujado;
	/** Quien juega en Bedrock no ve un cofre: ve una lista de botones ({@link Formularios}). */
	protected final boolean tactil;
	/** Con el modpack tampoco, en los que tienen allí su ventana ({@link VentanaDeMenu}). */
	protected final boolean propia;
	/** La última que se le ha enviado. */
	private VentanaDeMenu enviada;
	/** El último menú que ha visto cada uno en una ventana. */
	private static final Map<UUID, Botonera> PROPIAS = new HashMap<>();
	/** Lo que hay donde estaría el inventario, o null si se enseña. */
	private SimpleContainer abajo;
	/** Las casillas del inventario, y si alguna vez se han tapado con otras del panel. */
	private List<Slot> suyas;
	private boolean tapado;
	/** Cuándo contestó por última vez, y lo que puede tardar en llegarle, en ticks. */
	private int contestado = -1000;
	private static final int DE_CAMINO = 20;
	/** Si ya se le ha vuelto a enviar la casilla de la mano: ver {@link #broadcastChanges}. */
	private boolean repasado;

	Botonera(int id, Inventory inventario, ServerPlayer j) {
		super(MenuType.GENERIC_9x6, id, inventario, new SimpleContainer(HUECOS), 6);
		this.jugador = j;
		this.suPaso = Camino.menu(j, this.getClass().getName(), q -> this.reabrir());
		this.sitio = j.position();
		this.tactil = Formularios.usa(j);
		this.propia = id == 0 && this.enVentana() && VentanaDeMenu.usa(j);
		this.dibujado = this.propia;
	}

	/** Lo abre con esa frase arriba: un cofre, una lista de botones en Bedrock o, si la tiene, su ventana del modpack. @param crear con su número y el inventario */
	static void mostrar(ServerPlayer j, String frase, BiFunction<Integer, Inventory, ? extends Botonera> crear) {
		Botonera b = crear.apply(0, j.getInventory());
		if (b.tactil || b.propia) {
			b.enviar(frase);
		} else {
			relevar(j);
			j.openMenu(new SimpleMenuProvider((id, inventario, quien) -> crear.apply(id, inventario), b.titulo(frase)));
		}
	}

	/** Lo abre como toque: un cofre en Java y una lista de botones en Bedrock, con la frase arriba. */
	static void mostrar(ServerPlayer j, MenuProvider menu, String frase) {
		if (Formularios.usa(j) && menu.createMenu(0, j.getInventory(), j) instanceof Botonera b) {
			b.enviar(frase);
		} else {
			relevar(j);
			j.openMenu(menu);
		}
	}

	/** Quita el que tenga abierto sin decírselo a su juego: otro menú ocupa enseguida su sitio, y así el ratón no salta al centro. */
	private static void relevar(ServerPlayer j) {
		if (j.containerMenu instanceof Botonera b) {
			b.contestado = -1000;
		}
		if (j.containerMenu != j.inventoryMenu) {
			j.doCloseContainer();
		}
	}

	/** Si enseña debajo el inventario del jugador. Solo hace falta donde se eligen o se mueven sus objetos. Puede cambiar de una pestaña a otra. */
	protected boolean inventario() {
		return false;
	}

	/** Cambia las casillas del inventario por otras del panel. Al jugador se le envían como suyas, así que vale también sin el modpack; al cerrar recupera las de verdad. */
	private void montar() {
		if (this.suyas == null) {
			this.suyas = List.copyOf(this.slots.subList(HUECOS, this.slots.size()));
		}
		if (this.inventario()) {
			if (this.abajo != null) {
				this.abajo = null;
				for (int n = 0; n < this.suyas.size(); n++) {
					this.slots.set(HUECOS + n, this.suyas.get(n));
				}
			}
			return;
		}
		if (this.abajo != null) {
			return;
		}
		this.tapado = true;
		this.abajo = new SimpleContainer(this.slots.size() - HUECOS);
		for (int n = HUECOS; n < this.slots.size(); n++) {
			Slot antes = this.slots.get(n), nuevo = new Slot(this.abajo, n - HUECOS, antes.x, antes.y);
			nuevo.index = antes.index;
			this.slots.set(n, nuevo);
		}
	}

	/** Si el dibujo ocupa el panel entero: hay sitio para la ficha y el pie va abajo del todo. En Bedrock y sin los gráficos del servidor, todo cabe en el cofre. */
	protected final boolean entero() {
		return this.dibujado && !this.tactil && this.abajo != null;
	}

	/** El de su cabecera: del mismo color van los botones del pie que no son el principal. */
	protected int tono() {
		return MenuMisiones.AZUL;
	}

	/** La primera casilla de los botones del pie. */
	protected final int pie() {
		return this.entero() ? PIE : 45;
	}

	/** Dónde empieza el dibujo de los botones del pie. */
	protected final double altoPie() {
		return this.entero() ? 198 : 110;
	}

	protected final void poner(int hueco, ItemStack i) {
		if (hueco < HUECOS) {
			this.getContainer().setItem(hueco, i);
		} else {
			if (hueco >= PIE && this.dibujado) {
				// Son sus casillas de la mano: sin esto, el juego escribiría «Volver» en la pantalla, como al cambiar de objeto.
				i = sinRecuadro(i.copy());
				i.set(DataComponents.CUSTOM_NAME, Component.empty());
			}
			this.abajo.setItem(hueco - HUECOS, i);
		}
	}

	protected final ItemStack puesto(int hueco) {
		return hueco < HUECOS ? this.getContainer().getItem(hueco) : this.abajo.getItem(hueco - HUECOS);
	}

	static void mostrar(ServerPlayer j, MenuProvider menu) {
		mostrar(j, menu, "");
	}

	/** En Bedrock, el botón que va el primero de la lista, o -1. */
	protected int primero() {
		return -1;
	}

	/** En Bedrock, el dibujo de un botón si no vale el de su objeto. */
	protected String imagen(int hueco) {
		return null;
	}

	/** En Bedrock, la figura de la cabecera, como en {@link Titulos}, o null si se sabe por el título. */
	protected String figura() {
		return null;
	}

	/** En Bedrock, el dibujo de lo que se trata, para enseñarlo en grande junto a los botones, o null. */
	protected String retrato() {
		return null;
	}

	/** En Bedrock, lo que pasa al tocar el aspa. */
	protected void alCerrar() {
	}

	/** En Bedrock, cómo se ve si no es una lista, o null. */
	protected Aspecto aspecto(String frase) {
		return null;
	}

	private void enviar(String frase) {
		if (this.propia) {
			this.enviada = this.ventana(frase);
			PROPIAS.put(this.jugador.getUUID(), this);
			this.enviada.enviar(this.suPaso, this.vuelve() ? this::salir : null);
		} else {
			Formularios.de(this.suPaso, () -> this.listar(frase));
		}
	}

	/** Si con el modpack tiene su propia ventana: entonces la hace {@link #ventana}. */
	protected boolean enVentana() {
		return false;
	}

	protected VentanaDeMenu ventana(String frase) {
		throw new UnsupportedOperationException();
	}

	/** Un clic en una ventana del modpack. La que no conteste se queda esperando: si ya no vale, hay que cerrarla. */
	static void tocar(ServerPlayer j, CompoundTag clic) {
		Botonera b = PROPIAS.get(j.getUUID());
		Runnable que = b == null || b.jugador != j || !b.suPaso.es(clic) || !b.stillValid(j) ? null : b.enviada.de(clic);
		if (que == null) {
			j.connection.send(ClientboundClearDialogPacket.INSTANCE);
		} else if (b.toca()) {
			clic.getString(VentanaDeMenu.MIRA).ifPresent(b::mirando);
			Camino.en(j, b.suPaso, que);
		}
	}

	/** Lo que tenía elegido allí al hacer clic. */
	protected void mirando(String clave) {
	}

	static void olvidar(UUID id) {
		PROPIAS.remove(id);
	}

	private void listar(String frase) {
		Aspecto a = this.aspecto(frase);
		if (a != null) {
			if (this.vuelve()) {
				a.volver(() -> {
					this.sonar();
					this.salir();
				});
			}
			a.mandar(() -> this.stillValid(this.jugador), this::alCerrar);
			return;
		}
		StringBuilder texto = new StringBuilder(Formularios.texto(this.jugador, Texto.de("&f" + frase)));
		List<Formularios.Boton> botones = new ArrayList<>(), ultimos = new ArrayList<>();
		for (int n = 0; n < HUECOS; n++) {
			ItemStack i = this.getContainer().getItem(n);
			if (i.isEmpty()) {
				continue;
			}
			Consumer<ServerPlayer> accion = this.acciones.get(n);
			if (accion == null) {
				texto.append(texto.isEmpty() ? "" : "\n\n").append(Formularios.parrafo(this.jugador, i));
				continue;
			}
			String dibujo = this.imagen(n);
			if (dibujo == null && i.is(Items.ARROW) && Formularios.sinColor(Formularios.texto(this.jugador, i.getHoverName())).equals("Volver")) {
				dibujo = "ui/calvos/icono_volver";
			}
			Formularios.Boton b = Formularios.boton(this.jugador, i, dibujo, () -> {
				this.sonar();
				accion.accept(this.jugador);
			});
			if (n == this.primero()) {
				botones.addFirst(b);
			} else if (i.is(Items.ARROW)) {
				ultimos.add(b);
			} else {
				botones.add(b);
			}
		}
		if (this.vuelve() && ultimos.stream().noneMatch(b -> SALEN.contains(Formularios.sinColor(b.texto())))) {
			ultimos.add(Formularios.boton(this.jugador, this.iconoSalir(), "ui/calvos/icono_volver", () -> {
				this.sonar();
				this.salir();
			}));
		}
		botones.addAll(ultimos);
		Formularios.lista(this.jugador, this.figura(), this.retrato(), this.titulo(frase), texto + "\n", botones, () -> this.stillValid(this.jugador), this::alCerrar);
	}

	private static final List<String> SALEN = List.of("Volver", "Cerrar");

	/** Pone los botones según cómo estén las cosas ahora. */
	protected abstract void rellenar();

	protected abstract Component titulo(String frase);

	/** Quién lo dice, para quien no ve el dibujo. */
	protected abstract void decir(String frase);

	protected final void colocar() {
		if (this.propia) {
			return;
		}
		this.montar();
		this.dibujado = PaqueteRecursos.tiene(this.jugador);
		this.acciones.clear();
		this.getContainer().clearContent();
		if (this.abajo != null) {
			this.abajo.clearContent();
		}
		this.rellenar();
	}

	static ItemStack icono(Item item, String nombre, String... lineas) {
		ItemStack i = new ItemStack(item);
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		i.set(DataComponents.LORE, new ItemLore(Arrays.stream(lineas).<Component>map(Botonera::linea).toList()));
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		return i;
	}

	static Component linea(String texto) {
		return Texto.de(texto).withStyle(s -> s.withItalic(false));
	}

	/** Lo que llevan en el nombre, sin que se vea, las casillas de un cofre que no son huecos. El paquete de Bedrock lo busca: tapa la cerrada y dibuja los botones (herramientas/generar_contenedores_bedrock.py). */
	static final String CERRADA = "§0§1§r", BOTON = "§0§2§r", PRINCIPAL = "§0§3§r";

	/** Una casilla que no se usa. */
	static ItemStack cerrada(ServerPlayer j) {
		ItemStack i = new ItemStack(Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY));
		if (Formularios.usa(j)) {
			i.set(DataComponents.ITEM_NAME, Component.literal(CERRADA));
		} else {
			i.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, new LinkedHashSet<>()));
		}
		return i;
	}

	/** Lo que ocupa el nombre de un botón antes de su marca. Detrás, el juego escribe cosas suyas del objeto («Almacenamiento»), y el paquete solo lee hasta aquí. */
	private static final int NOMBRE = 30;

	/** Un botón de un cofre de Bedrock, con su nombre escrito al lado. Los botones van en las seis últimas casillas, {@link #plaza}: el paquete sabe dónde dibujar cada uno. @param principal si va resaltado */
	static ItemStack enCofre(Item icono, String nombre, boolean principal) {
		ItemStack i = new ItemStack(icono);
		i.set(DataComponents.ITEM_NAME, Component.literal(AvisosBedrock.campo(NOMBRE, nombre, false) + (principal ? PRINCIPAL : BOTON)));
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		return i;
	}

	/** Qué casilla es el botón k de un cofre de Bedrock con todas esas casillas. */
	static int plaza(int todas, int k) {
		return todas - 6 + k;
	}

	/** Las filas de un cofre con esas casillas y una más de botones. En Bedrock solo los hay de tres y de seis: las que sobran se cierran. */
	static int filasDeCofre(ServerPlayer j, int casillas) {
		int filas = casillas / 9 + 1;
		return !Formularios.usa(j) ? filas : filas <= 3 ? 3 : 6;
	}

	static MenuType<ChestMenu> cofre(int filas) {
		return List.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3, MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6).get(filas - 1);
	}

	static ItemStack con(ItemStack i, String modelo) {
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, modelo));
		return i;
	}

	/** Con dibujo, enseña el objeto del botón en esa casilla suya: es su icono. */
	protected final void icono(int hueco, ItemStack icono) {
		if (this.dibujado) {
			ItemStack i = icono.copy();
			i.set(DataComponents.ITEM_NAME, this.puesto(hueco).get(DataComponents.ITEM_NAME));
			this.poner(hueco, i);
		}
	}

	/** El icono de una línea entera, a tres cuartos de su tamaño para que no toque los bordes: ver herramientas/generar_iconos_menu.py. */
	protected final void iconoDeLinea(int hueco, ItemStack icono) {
		if (this.dibujado) {
			String cual = BuiltInRegistries.ITEM.getKey(icono.getItem()).getPath();
			boolean hay = Botonera.class.getResource("/assets/" + CalvosCraft.ID + "/items/chico/" + cual + ".json") != null;
			this.icono(hueco, hay ? con(icono.copy(), "chico/" + cual) : icono);
		}
	}

	/** Dice al modpack qué casillas son el mismo botón, para que lo ilumine entero. */
	protected static ItemStack marcar(ItemStack i, int boton, double... caja) {
		i.set(DataComponents.ITEM_NAME, Marca.poner(i.getOrDefault(DataComponents.ITEM_NAME, Component.empty()).copy(), "boton=" + boton + "/" + Arrays.stream(caja).mapToObj(n -> String.valueOf(Math.round(n * 10))).collect(Collectors.joining("/"))));
		return i;
	}

	/** Lo que mide el dibujo de un botón de esas casillas en la mayoría de los menús: x, y, ancho y alto en píxeles del cofre. */
	private double[] caja(int hueco, int ancho, int alto) {
		int c = hueco % 9, f = hueco / 9;
		// La última fila del cofre es el pie solo si debajo va el inventario; con el panel entero, es una más de la lista.
		boolean pie = f == 9 || f == 5 && !this.entero();
		// Entre el cofre y las filas de debajo hay catorce píxeles sin casillas.
		double y = f < 6 ? 17.6 + 18 * f : 31.6 + 18 * f;
		if (ancho == 9 && alto == 1 && !pie) {
			return new double[] {5, y - 0.4, 166, 16.6};
		}
		double x = c == 0 ? 5 : c == 3 ? 61.5 : c == 6 && ancho == 3 ? 118 : 7.4 + 18 * c;
		double fin = c + ancho == 9 ? 171 : c == 0 && ancho == 3 ? 58 : c == 3 && ancho == 3 ? 114.5 : 6.6 + 18 * (c + ancho);
		return new double[] {x, pie ? this.altoPie() : y, fin - x, pie ? 14.6 : 18 * alto - 2.2};
	}

	/**
	 * Botón de varias casillas. Con dibujo, todas responden y no tapan nada; sin él, el icono va solo en la del medio.
	 * @param caja lo que mide su dibujo (x, y, ancho, alto), si no es lo de costumbre: el modpack ilumina justo eso
	 */
	protected final void boton(int hueco, int ancho, int alto, ItemStack icono, Consumer<ServerPlayer> accion, double... caja) {
		double[] sitio = caja.length == 4 ? caja : caja(hueco, ancho, alto);
		for (int f = 0; f < alto; f++) {
			for (int c = 0; c < ancho; c++) {
				boolean medio = f == 0 && c == ancho / 2;
				if (this.dibujado || medio) {
					int n = hueco + f * 9 + c;
					this.poner(n, this.dibujado ? marcar(callar(n, con(icono.copy(), "nada")), hueco, sitio) : icono);
					this.acciones.put(n, accion);
				}
			}
		}
	}

	private ItemStack callar(int hueco, ItemStack i) {
		return hueco == RATON && !this.explicaTodo() ? sinRecuadro(i) : i;
	}

	/** Si también explica lo que queda debajo del ratón al abrirse. */
	protected boolean explicaTodo() {
		return false;
	}

	/** Con dibujo, no sale nada al pasar por encima: para lo que ya se lee en él. */
	protected final ItemStack callado(ItemStack i) {
		return this.dibujado && !this.tactil ? sinRecuadro(i) : i;
	}

	private static ItemStack sinRecuadro(ItemStack i) {
		i.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, new LinkedHashSet<>()));
		return i;
	}

	/** Un dato que solo se lee: con dibujo, su descripción sale al pasar por todas esas casillas. */
	protected final void nota(int hueco, int ancho, ItemStack icono) {
		for (int n = hueco; n < hueco + (this.dibujado ? ancho : 1); n++) {
			this.poner(n, this.dibujado ? callar(n, con(icono.copy(), "nada")) : icono);
		}
	}

	/** Un objeto a la venta, con esas líneas debajo de las suyas. */
	protected final void muestra(int hueco, ItemStack que, List<String> notas, Consumer<ServerPlayer> accion) {
		this.escaparate(hueco, que, notas.stream().map(Botonera::linea).toList(), accion);
	}

	protected final void escaparate(int hueco, ItemStack que, List<Component> notas, Consumer<ServerPlayer> accion) {
		ItemStack i = que.copy();
		List<Component> l = new ArrayList<>(i.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
		l.addAll(notas);
		i.set(DataComponents.LORE, new ItemLore(l));
		this.poner(hueco, i);
		this.acciones.put(hueco, accion);
	}

	/** El rótulo de una fila de cosas: su objeto, y pasando por encima se lee el nombre. Bedrock no admite rótulos entre botones. */
	protected final void rotuloFila(int hueco, Item icono, String nombre) {
		if (!this.tactil) {
			ItemStack i = icono(icono, nombre);
			i.set(DataComponents.ITEM_NAME, Marca.poner(Texto.de(nombre), "rotulo"));
			this.poner(hueco, i);
		}
	}

	/** Se queda abierto y contesta en la cabecera. */
	protected final void contestar(String frase) {
		this.colocar();
		if (this.tactil || this.propia) {
			this.enviar(frase);
			return;
		}
		this.jugador.connection.send(new ClientboundOpenScreenPacket(this.containerId, this.getType(), this.titulo(frase)));
		this.sendAllDataToRemote();
		this.contestado = CalvosCraft.servidor().getTickCount();
		if (!this.dibujado) {
			this.decir(frase);
		}
	}

	/** Lo que pasa a decir el botón de algo caro tras el primer clic: se confirma donde se acaba de pulsar. Arriba se lee lo que queda ({@link Compras#quedaran}). @param cuanto lo que se paga, con su moneda */
	protected final String confirma(String cuanto) {
		return Precio.boton(this.confirma(), cuanto);
	}

	/** Lo mismo cuando no se paga nada. */
	protected final String confirma() {
		return this.tactil ? "Confirmar" : "Confirma" + CON_OTRO;
	}

	private static final String CON_OTRO = " con otro clic";

	/** Para un botón estrecho: «Confirma   ¤900». */
	protected static String breve(String texto) {
		return texto.replace(CON_OTRO, "");
	}

	/** Un formulario se cierra solo al tocar un botón. */
	protected final void cerrar() {
		if (this.propia) {
			PROPIAS.remove(this.jugador.getUUID(), this);
			this.jugador.connection.send(ClientboundClearDialogPacket.INSTANCE);
		} else if (!this.tactil) {
			this.jugador.closeContainer();
		}
	}

	// --- Salir -------------------------------------------------------------------------------------------------

	/** Un paso atrás dentro del mismo menú, o null si se ve lo primero que se abrió. */
	protected Runnable atras() {
		return null;
	}

	protected final boolean vuelve() {
		return this.suPaso.vuelve() || this.atras() != null;
	}

	/** El botón de la izquierda del pie: un paso atrás y, desde lo primero, a la ventana desde la que se abrió el menú. Si se abrió desde el juego, lo cierra. */
	protected final void salir() {
		Runnable atras = this.atras();
		if (atras != null) {
			atras.run();
		} else if (!Camino.volver(this.jugador, this.suPaso)) {
			this.cerrar();
		}
	}

	/** Lo que dice ese botón. */
	protected final String rotuloSalir() {
		return this.vuelve() ? "Volver" : "Cerrar";
	}

	/** Su objeto, para {@link #boton}. */
	protected final ItemStack iconoSalir() {
		return icono(Items.ARROW, "&f" + this.rotuloSalir());
	}

	/** Su dibujo, abajo a la izquierda y del color del menú. */
	protected final MutableComponent pieSalir() {
		return Pie.salir(this.entero(), this.vuelve(), this.tono());
	}

	/** Olvida el primer clic de algo que pide dos: si se vuelve al menú más tarde, hay que empezar otra vez. */
	protected void soltar() {
	}

	/** Se ha vuelto a él desde una ventana que abrió: se enseña como estaba, con lo que haya cambiado mientras tanto. */
	private void reabrir() {
		if (!this.stillValid(this.jugador)) {
			this.cerrar();
			return;
		}
		this.soltar();
		this.colocar();
		if (this.tactil || this.propia) {
			this.enviar(this.propia ? this.alVolver() : "");
			return;
		}
		relevar(this.jugador);
		this.jugador.connection.send(new ClientboundOpenScreenPacket(this.containerId, this.getType(), this.titulo(this.alVolver())));
		this.jugador.containerMenu = this;
		this.repasado = false;
		this.sendAllDataToRemote();
		this.contestado = CalvosCraft.servidor().getTickCount();
	}

	/** Lo que se lee arriba al volver a él. */
	protected String alVolver() {
		return "";
	}

	protected final void irse(Consumer<ServerPlayer> accion) {
		if (this.propia) {
			// Si abre otra ventana, ocupa el sitio de esta sin que se vea el juego entre las dos.
			int antes = Camino.cuenta(this.jugador);
			accion.accept(this.jugador);
			if (Camino.cuenta(this.jugador) == antes) {
				this.cerrar();
			}
			return;
		}
		this.cerrar();
		accion.accept(this.jugador);
	}

	@Override
	public boolean stillValid(Player quien) {
		return quien.position().distanceToSqr(this.sitio) < LEJOS * LEJOS;
	}

	/** Lo que pasa al hacer clic en algo del inventario propio. @return si era un botón */
	protected Consumer<ServerPlayer> propio(int hueco) {
		return null;
	}

	/** Si ese clic en el inventario propio es de los de Minecraft: mover sus cosas de sitio. */
	protected boolean libre(int hueco, ContainerInput tipo) {
		return false;
	}

	private static final Map<ServerPlayer, Integer> ULTIMO = new WeakHashMap<>();

	/** Un botón por instante: nadie pulsa más deprisa, y algunos calculan bastante. */
	private boolean toca() {
		Integer ahora = CalvosCraft.servidor().getTickCount();
		return !ahora.equals(ULTIMO.put(this.jugador, ahora));
	}

	/** Lo que separa dos clics de dos golpes distintos, en tics. */
	private static final int PAUSA = 8;
	/** El último clic en un botón que deja otro en su sitio. */
	private int golpe = -PAUSA;

	/** Para lo que deja otro botón bajo el ratón: el segundo clic de un doble clic, o el que siga sin una pausa, pulsaría también el nuevo. */
	protected final void unaVez(Runnable hacer) {
		int ahora = CalvosCraft.servidor().getTickCount();
		boolean sigue = ahora - this.golpe < PAUSA;
		this.golpe = ahora;
		if (sigue) {
			this.sendAllDataToRemote();
		} else {
			hacer.run();
		}
	}

	private void sonar() {
		Vec3 p = this.jugador.position();
		this.jugador.connection.send(new ClientboundSoundPacket(SoundEvents.UI_BUTTON_CLICK, SoundSource.MASTER, p.x, p.y, p.z, 0.3F, 1.1F, 0));
	}

	/** Nada se puede coger ni meter: todo clic es un botón o no es nada. Fuera del cofre, lo cierra; con un objeto cogido, no hace nada, para que no caiga al suelo. */
	@Override
	public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
		if (this.libre(hueco, tipo)) {
			super.clicked(hueco, raton, tipo, quien);
			return;
		}
		if (hueco == FUERA && this.getCarried().isEmpty() && tipo != ContainerInput.QUICK_CRAFT) {
			this.cerrar();
			return;
		}
		Consumer<ServerPlayer> accion = hueco >= HUECOS && this.abajo == null ? this.propio(hueco) : this.acciones.get(hueco);
		if (accion != null && tipo == ContainerInput.PICKUP && this.toca()) {
			this.sonar();
			Camino.en(this.jugador, this.suPaso, () -> accion.accept(this.jugador));
		} else {
			this.sendAllDataToRemote();
		}
	}

	/** Al abrirlo con un clic en un bloque, el servidor le envía después lo que lleva en la mano, y su objeto se vería encima del botón que ocupa esa casilla. */
	@Override
	public void broadcastChanges() {
		if (!this.repasado && this.jugador.containerMenu == this) {
			this.repasado = true;
			int mano = PIE + this.jugador.getInventory().getSelectedSlot();
			if (this.slots.get(mano).container != this.jugador.getInventory()) {
				this.jugador.connection.send(new ClientboundContainerSetSlotPacket(this.containerId, this.incrementStateId(), mano, this.slots.get(mano).getItem()));
			}
		}
		super.broadcastChanges();
	}

	@Override
	public ItemStack quickMoveStack(Player quien, int hueco) {
		return ItemStack.EMPTY;
	}

	/** Su juego cree que lleva lo que había en el panel: hay que contarle otra vez su inventario. */
	@Override
	public void removed(Player quien) {
		super.removed(quien);
		if (CalvosCraft.servidor().getTickCount() - this.contestado < DE_CAMINO) {
			// La respuesta puede llegarle con el menú ya cerrado y volver a abrirlo sin que nadie lo atienda.
			this.jugador.connection.send(new ClientboundContainerClosePacket(this.containerId));
		}
		if (this.tapado) {
			this.jugador.inventoryMenu.sendAllDataToRemote();
		}
	}
}
