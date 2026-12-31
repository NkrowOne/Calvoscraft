package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.PaqueteRecursos;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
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

	protected final Map<Integer, Consumer<ServerPlayer>> acciones = new HashMap<>();
	protected final ServerPlayer jugador;
	private final Vec3 sitio;
	protected boolean dibujado;
	/** Quien juega en Bedrock no ve un cofre: ve una lista de botones ({@link Formularios}). */
	protected final boolean tactil;

	Botonera(int id, Inventory inventario, ServerPlayer j) {
		super(MenuType.GENERIC_9x6, id, inventario, new SimpleContainer(HUECOS), 6);
		this.jugador = j;
		this.sitio = j.position();
		this.tactil = Formularios.usa(j);
	}

	/** Lo abre como toque: un cofre en Java y una lista de botones en Bedrock, con la frase arriba. */
	static void mostrar(ServerPlayer j, MenuProvider menu, String frase) {
		if (Formularios.usa(j) && menu.createMenu(0, j.getInventory(), j) instanceof Botonera b) {
			b.enviar(frase);
		} else {
			j.openMenu(new MenuProvider() {
				private AbstractContainerMenu abierto;

				@Override
				public AbstractContainerMenu createMenu(int id, Inventory inventario, Player quien) {
					return this.abierto = menu.createMenu(id, inventario, quien);
				}

				/** Minecraft lo pide después de crear el menú. */
				@Override
				public Component getDisplayName() {
					return this.abierto instanceof Botonera b ? b.rotular(menu.getDisplayName()) : menu.getDisplayName();
				}
			});
		}
	}

	/** Si enseña debajo el inventario del jugador. Solo hace falta donde se eligen o se mueven sus objetos. */
	protected boolean inventario() {
		return false;
	}

	/** Un panel sin cortar. */
	protected static final int ENTERO = 0;

	/** Dónde termina el panel: justo después de lo último que lleva dibujado. */
	protected int corte() {
		return this.inventario() ? ENTERO : 126;
	}

	/** Dice al modpack dónde cortar el panel y si puede quitar el inventario. Sin el modpack sigue ahí: el cofre de Minecraft siempre lo lleva. */
	private Component rotular(Component titulo) {
		int corte = this.dibujado ? this.corte() : ENTERO;
		return corte == ENTERO ? titulo : Marca.poner(Component.empty().append(titulo), Marca.CORTE + "=" + corte + (this.inventario() ? "" : ";" + Marca.SIN_INVENTARIO));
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

	private void enviar(String frase) {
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
			Formularios.Boton b = Formularios.boton(this.jugador, i, this.imagen(n), () -> {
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
		botones.addAll(ultimos);
		Formularios.lista(this.jugador, this.titulo(frase), texto + "\n", botones, () -> this.stillValid(this.jugador), () -> {
		});
	}

	/** Pone los botones según cómo estén las cosas ahora. */
	protected abstract void rellenar();

	protected abstract Component titulo(String frase);

	/** Quién lo dice, para quien no ve el dibujo. */
	protected abstract void decir(String frase);

	protected final void colocar() {
		this.dibujado = PaqueteRecursos.tiene(this.jugador);
		this.acciones.clear();
		this.getContainer().clearContent();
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

	static ItemStack con(ItemStack i, String modelo) {
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, modelo));
		return i;
	}

	/** Con dibujo, enseña el objeto del botón en esa casilla suya: es su icono. */
	protected final void icono(int hueco, ItemStack icono) {
		if (this.dibujado) {
			ItemStack i = icono.copy();
			i.set(DataComponents.ITEM_NAME, this.getContainer().getItem(hueco).get(DataComponents.ITEM_NAME));
			this.getContainer().setItem(hueco, i);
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
	private static double[] caja(int hueco, int ancho, int alto) {
		int c = hueco % 9, f = hueco / 9;
		boolean pie = f == 5;
		if (ancho == 9 && alto == 1) {
			return new double[] {5, 17.2 + 18 * f, 166, 16.6};
		}
		double x = c == 0 ? 5 : c == 3 ? 61.5 : c == 6 && ancho == 3 ? 118 : 7.4 + 18 * c;
		double fin = c + ancho == 9 ? 171 : c == 0 && ancho == 3 ? 58 : c == 3 && ancho == 3 ? 114.5 : 6.6 + 18 * (c + ancho);
		return new double[] {x, pie ? 108 : 17.6 + 18 * f, fin - x, pie ? 14.6 : 18 * alto - 2.2};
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
					this.getContainer().setItem(n, this.dibujado ? marcar(callar(n, con(icono.copy(), "nada")), hueco, sitio) : icono);
					this.acciones.put(n, accion);
				}
			}
		}
	}

	private static ItemStack callar(int hueco, ItemStack i) {
		return hueco == RATON ? sinRecuadro(i) : i;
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
			this.getContainer().setItem(n, this.dibujado ? callar(n, con(icono.copy(), "nada")) : icono);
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
		this.getContainer().setItem(hueco, i);
		this.acciones.put(hueco, accion);
	}

	/** El rótulo de una fila de cosas: su objeto, y pasando por encima se lee el nombre. Bedrock no admite rótulos entre botones. */
	protected final void rotuloFila(int hueco, Item icono, String nombre) {
		if (!this.tactil) {
			ItemStack i = icono(icono, nombre);
			i.set(DataComponents.ITEM_NAME, Marca.poner(Texto.de(nombre), "rotulo"));
			this.getContainer().setItem(hueco, i);
		}
	}

	/** Se queda abierto y contesta en la cabecera. */
	protected final void contestar(String frase) {
		this.colocar();
		if (this.tactil) {
			this.enviar(frase);
			return;
		}
		this.jugador.connection.send(new ClientboundOpenScreenPacket(this.containerId, this.getType(), this.rotular(this.titulo(frase))));
		this.sendAllDataToRemote();
		if (!this.dibujado) {
			this.decir(frase);
		}
	}

	/** Un formulario se cierra solo al tocar un botón. */
	protected final void cerrar() {
		if (!this.tactil) {
			this.jugador.closeContainer();
		}
	}

	protected final void irse(Consumer<ServerPlayer> accion) {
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
		Consumer<ServerPlayer> accion = hueco >= HUECOS ? this.propio(hueco) : this.acciones.get(hueco);
		if (accion != null && tipo == ContainerInput.PICKUP && this.toca()) {
			this.sonar();
			accion.accept(this.jugador);
		} else {
			this.sendAllDataToRemote();
		}
	}

	@Override
	public ItemStack quickMoveStack(Player quien, int hueco) {
		return ItemStack.EMPTY;
	}
}
