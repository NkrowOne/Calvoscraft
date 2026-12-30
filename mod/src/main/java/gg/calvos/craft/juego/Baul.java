package gg.calvos.craft.juego;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Cofre personal al que se llega desde cualquier punto de la ciudad, para dejar cosas de supervivencia a salvo: en los cofres de las parcelas podría haber objetos creados.
 * No es el baúl morado de las parcelas, que guarda el inventario mientras se construye (ver Obra y BaulMorado).
 * Va en el archivo del jugador, junto a su inventario: así un apagón no puede duplicar ni perder nada entre los dos.
 */
public final class Baul extends SimpleContainer {
	/** Los que tiene quien lo amplía, en páginas; los demás usan solo los {@link #NORMAL} primeros. */
	private static final int HUECOS = 108, NORMAL = 54, PAGINA = 36;

	private record Datos(List<ItemStackWithSlot> objetos, List<ItemStack> pendientes) {
		static final Codec<Datos> CODEC = RecordCodecBuilder.create(i -> i.group(
			tolerante(ItemStackWithSlot.CODEC).fieldOf("objetos").forGetter(Datos::objetos), tolerante(ItemStack.CODEC).fieldOf("pendientes").forGetter(Datos::pendientes)
		).apply(i, Datos::new));
	}

	private static final AttachmentType<Baul> TIPO = AttachmentRegistry.create(
		Identifier.fromNamespaceAndPath(CalvosCraft.ID, "baul"), b -> b.initializer(Baul::new).persistent(Datos.CODEC.xmap(Baul::leer, Baul::escribir)).copyOnDeath()
	);

	private static final Lamina LAMINA = new Lamina("menu_baul.json", "baul");

	/** A quién se le ha dejado algo aquí mientras construía. */
	private static final Set<UUID> PREMIADOS = new HashSet<>();

	/** Lo que no cabe: va entrando según queda sitio. */
	private final List<ItemStack> pendientes = new ArrayList<>();
	private int usables = NORMAL;

	private Baul() {
		super(HUECOS);
	}

	public static void registrar() {
		// Con cargar la clase basta, pero antes de que entre nadie.
	}

	/** Como en el inventario normal: si un objeto es de un mod que ya no está, se pierde ese y no el baúl entero. */
	static <A> Codec<List<A>> tolerante(Codec<A> uno) {
		return Codec.of(uno.listOf(), new Decoder<>() {
			@Override
			public <T> DataResult<Pair<List<A>, T>> decode(DynamicOps<T> formato, T datos) {
				return formato.getList(datos).map(cada -> {
					List<A> l = new ArrayList<>();
					cada.accept(x -> uno.parse(formato, x).resultOrPartial(e -> CalvosCraft.LOG.error("Objeto ilegible en un baúl: {}", e)).ifPresent(l::add));
					return Pair.of(l, datos);
				});
			}
		});
	}

	private static Baul leer(Datos d) {
		Baul b = new Baul();
		for (ItemStackWithSlot i : d.objetos) {
			if (i.isValidInContainer(HUECOS)) {
				b.setItem(i.slot(), i.stack());
			}
		}
		b.pendientes.addAll(d.pendientes);
		return b;
	}

	private Datos escribir() {
		return new Datos(
			IntStream.range(0, HUECOS).filter(i -> !this.getItem(i).isEmpty()).mapToObj(i -> new ItemStackWithSlot(i, this.getItem(i))).toList(), List.copyOf(this.pendientes)
		);
	}

	private static Baul de(ServerPlayer j) {
		Baul b = j.getAttachedOrCreate(TIPO);
		b.usables = Parcelas.cuenta(j.getUUID()).baul ? HUECOS : NORMAL;
		return b;
	}

	/** Al guardar algo se rellena solo hasta donde llega el suyo. */
	@Override
	public ItemStack addItem(ItemStack que) {
		ItemStack resto = que.copy();
		for (boolean juntar : new boolean[] {true, false}) {
			for (int i = 0; i < this.usables && !resto.isEmpty(); i++) {
				ItemStack hay = this.getItem(i);
				if (juntar && ItemStack.isSameItemSameComponents(hay, resto)) {
					int n = Math.min(resto.getCount(), this.getMaxStackSize(hay) - hay.getCount());
					if (n > 0) {
						hay.grow(n);
						resto.shrink(n);
					}
				} else if (!juntar && hay.isEmpty()) {
					this.setItem(i, resto.copyAndClear());
				}
			}
		}
		this.setChanged();
		return resto;
	}

	/** Si ha recibido algo mientras construía, para contárselo una vez al salir. */
	static boolean hayPremios(ServerPlayer j) {
		return PREMIADOS.remove(j.getUUID());
	}

	@Override
	public boolean stillValid(Player j) {
		return Proteccion.ciudad(j) && !Obra.activa(j);
	}

	private void rellenar() {
		while (!this.pendientes.isEmpty()) {
			ItemStack resto = this.addItem(this.pendientes.getFirst());
			if (!resto.isEmpty()) {
				this.pendientes.set(0, resto);
				return;
			}
			this.pendientes.removeFirst();
		}
	}

	/** Mientras se construye no se abre: por ahí saldría lo creado. @return si es el caso, y ya se le ha dicho qué hacer */
	private static boolean creando(ServerPlayer j) {
		if (!Obra.activa(j)) {
			return false;
		}
		j.sendSystemMessage(
			Texto.aviso("&fTu baúl se abre en modo supervivencia. Sal antes del modo creativo con &e/creativo&f. ").append(Texto.propio("&a[Salir y abrirlo]", Ventanas.BAUL, "&7Recuperas tu inventario y se abre tu baúl"))
		);
		return true;
	}

	private static boolean dibujado(ServerPlayer j) {
		return PaqueteRecursos.tiene(j) && !Formularios.usa(j);
	}

	/** El cofre con el diseño de los demás menús. Al llevar un dibujo propio en el título, tampoco sale al lado la lista de recetas. */
	private static MutableComponent dibujo(String cual, int faltan) {
		String frase = faltan == 0 ? "Ábrelo desde cualquier punto de la ciudad" : faltan == 1 ? "Queda 1 objeto por entrar: haz sitio" : "Quedan " + faltan + " objetos por entrar: haz sitio";
		return LAMINA.pieza(LAMINA.datos.get(cual).getAsString()).append(LAMINA.escribir("baul_frase", 6.4, 36, frase, faltan == 0 ? MenuMisiones.SALUDO : MenuMisiones.ORO));
	}

	static void abrir(ServerPlayer j) {
		if (creando(j)) {
			return;
		}
		Baul b = de(j);
		b.rellenar();
		int faltan = b.pendientes.size();
		j.openMenu(b.usables == NORMAL ? new SimpleMenuProvider((id, inventario, quien) -> ChestMenu.sixRows(id, inventario, b), dibujado(j) ? dibujo("normal", faltan) : Texto.de(faltan == 0 ? "&0Mi baúl" : "&0Mi baúl &8· Quedan " + faltan + " por entrar"))
			: new SimpleMenuProvider((id, inventario, quien) -> new Paginas(id, inventario, j, b), Paginas.titulo(j, 0, faltan)));
		j.level().playSound(null, j.blockPosition(), SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 0.5F, 1.1F);
	}

	static boolean hay(ServerPlayer j, Predicate<ItemStack> cual) {
		Baul b = de(j);
		return IntStream.range(0, b.usables).anyMatch(i -> cual.test(b.getItem(i)));
	}

	/** Saca uno. @return vacío si no hay */
	static ItemStack sacar(ServerPlayer j, Predicate<ItemStack> cual) {
		Baul b = de(j);
		return IntStream.range(0, b.usables).filter(i -> cual.test(b.getItem(i))).mapToObj(i -> b.removeItem(i, 1)).findFirst().orElse(ItemStack.EMPTY);
	}

	/** Todo lo que lleva encima, de una vez. */
	static void guardar(ServerPlayer j) {
		if (creando(j)) {
			return;
		}
		j.closeContainer();
		j.inventoryMenu.removed(j);
		Baul b = de(j);
		Inventory lleva = j.getInventory();
		int fuera = 0;
		for (int i = 0; i < lleva.getContainerSize(); i++) {
			ItemStack resto = lleva.getItem(i);
			if (!resto.isEmpty()) {
				resto = b.addItem(resto);
				lleva.setItem(i, resto);
				fuera += resto.isEmpty() ? 0 : 1;
			}
		}
		if (fuera > 0) {
			j.sendSystemMessage(Texto.aviso("&cTu baúl está lleno. &fNo han cabido &e" + fuera + (fuera == 1 ? " objeto&f." : " objetos&f.")));
			return;
		}
		j.level().playSound(null, j.blockPosition(), SoundEvents.CHEST_CLOSE, SoundSource.PLAYERS, 0.5F, 1.1F);
		j.sendSystemMessage(Texto.de("&aTodo está guardado en tu baúl"), true);
	}

	/** Lo que había en los cofres de una parcela antes de que fuera creativa. */
	static void recibir(ServerPlayer j, List<ItemStack> cosas) {
		Baul b = de(j);
		b.pendientes.addAll(cosas);
		b.rellenar();
	}

	/** Un premio: a la mano o, si está construyendo o aún no ha reaparecido, al baúl, porque lo que lleva encima se borra. */
	static void entregar(ServerPlayer j, ItemStack premio) {
		if (Obra.activa(j) || Juegos.juega(j)) {
			recibir(j, List.of(premio));
			PREMIADOS.add(j.getUUID());
		} else if (!j.isAlive()) {
			recibir(j, List.of(premio));
			j.sendSystemMessage(Texto.aviso("&fTu premio está en tu baúl. ").append(Texto.boton("&e[Abrirlo]", "/baul", "&7Se abre desde cualquier punto de la ciudad")));
		} else {
			j.getInventory().placeItemBackInInventory(premio, Prediction.SERVER_ONLY);
		}
	}

	/** Lo que enseña el cofre del ampliado: una página y, debajo, una fila de botones. */
	private static final class Hoja extends SimpleContainer {
		private final Baul baul;
		private int pagina;

		Hoja(Baul baul) {
			super(PAGINA + 9);
			this.baul = baul;
		}

		@Override
		public ItemStack getItem(int i) {
			return i < PAGINA ? this.baul.getItem(this.pagina * PAGINA + i) : super.getItem(i);
		}

		@Override
		public ItemStack removeItem(int i, int n) {
			return i < PAGINA ? this.baul.removeItem(this.pagina * PAGINA + i, n) : ItemStack.EMPTY;
		}

		@Override
		public ItemStack removeItemNoUpdate(int i) {
			return i < PAGINA ? this.baul.removeItemNoUpdate(this.pagina * PAGINA + i) : ItemStack.EMPTY;
		}

		@Override
		public void setItem(int i, ItemStack que) {
			if (i < PAGINA) {
				this.baul.setItem(this.pagina * PAGINA + i, que);
			} else {
				super.setItem(i, que);
			}
		}

		@Override
		public boolean stillValid(Player j) {
			return this.baul.stillValid(j);
		}
	}

	private static final class Paginas extends ChestMenu {
		private static final int CUANTAS = HUECOS / PAGINA, PRIMERO = PAGINA + 3, GUARDAR = PAGINA + 8;
		private final ServerPlayer jugador;
		/** Con dibujo, cada página ocupa dos casillas y «Guardar todo», las tres últimas. */
		private static final double[] X = {5, 43.5, 80}, ANCHO = {37, 35, 35};
		private final Hoja hoja;
		private final boolean dibujado;

		Paginas(int id, Inventory inventario, ServerPlayer j, Baul b) {
			this(id, inventario, j, new Hoja(b));
		}

		private Paginas(int id, Inventory inventario, ServerPlayer j, Hoja hoja) {
			super(MenuType.GENERIC_9x5, id, inventario, hoja, 5);
			this.jugador = j;
			this.hoja = hoja;
			this.dibujado = dibujado(j);
			this.botones();
		}

		static Component titulo(ServerPlayer j, int pagina, int faltan) {
			if (dibujado(j)) {
				return dibujo("ampliado", faltan).append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("paginas").get(pagina).getAsString()));
			}
			return Texto.de("&0Mi baúl &8· Página " + (pagina + 1) + " de " + CUANTAS + (faltan == 0 ? "" : " · Quedan " + faltan + " por entrar"));
		}

		private void botones() {
			if (this.dibujado) {
				for (int c = 0; c < 9; c++) {
					int p = c / 2;
					this.hoja.setItem(PAGINA + c, c < 2 * CUANTAS
						? Botonera.marcar(Botonera.con(Botonera.icono(Items.PAPER, "&fPágina " + (p + 1), "&7Objetos: &f" + this.ocupados(p) + " de " + PAGINA), "nada"), PAGINA + 2 * p, X[p], 91.4, ANCHO[p], 13.4)
						: Botonera.marcar(Botonera.con(Botonera.icono(Items.HOPPER, "&aGuardar todo", "&7Pasa al baúl todo lo que llevas encima"), "nada"), PAGINA + 6, 117, 91.4, 54, 13.4));
				}
				return;
			}
			ItemStack hueco = new ItemStack(Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY));
			hueco.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, new LinkedHashSet<>()));
			for (int i = PAGINA; i < PAGINA + 9; i++) {
				this.hoja.setItem(i, hueco.copy());
			}
			for (int p = 0; p < CUANTAS; p++) {
				boolean esta = p == this.hoja.pagina;
				ItemStack i = Botonera.icono(esta ? Items.MAP : Items.PAPER, esta ? "&ePágina " + (p + 1) + " &7(la que ves)" : "&fPágina " + (p + 1), "&7Objetos: &f" + this.ocupados(p) + " de " + PAGINA);
				i.setCount(p + 1);
				i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, esta);
				this.hoja.setItem(PRIMERO + p, i);
			}
			this.hoja.setItem(GUARDAR, Botonera.icono(Items.HOPPER, "&aGuardar todo", "&7Pasa al baúl todo lo que llevas encima"));
		}

		private int ocupados(int pagina) {
			return (int) IntStream.range(pagina * PAGINA, (pagina + 1) * PAGINA).filter(i -> !this.hoja.baul.getItem(i).isEmpty()).count();
		}

		private static boolean boton(int hueco) {
			return hueco >= PAGINA && hueco < PAGINA + 9;
		}

		@Override
		public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
			if (!boton(hueco)) {
				super.clicked(hueco, raton, tipo, quien);
				this.botones();
				return;
			}
			int p = this.dibujado ? (hueco - PAGINA) / 2 : hueco - PRIMERO;
			boolean guardar = this.dibujado ? hueco >= PAGINA + 2 * CUANTAS : hueco == GUARDAR;
			if (tipo == ContainerInput.PICKUP && this.getCarried().isEmpty()) {
				if (!guardar && p >= 0 && p < CUANTAS && p != this.hoja.pagina) {
					this.hoja.pagina = p;
					this.botones();
					this.jugador.connection.send(new ClientboundOpenScreenPacket(this.containerId, this.getType(), titulo(this.jugador, p, this.hoja.baul.pendientes.size())));
				} else if (guardar) {
					Baul.guardar(this.jugador);
					return;
				}
			}
			this.sendAllDataToRemote();
		}

		@Override
		public boolean canDragTo(Slot s) {
			return !boton(s.index);
		}

		@Override
		public boolean canTakeItemForPickAll(ItemStack que, Slot s) {
			return !boton(s.index);
		}

		/** Con mayúsculas: del baúl al inventario y, al revés, primero a la página que se ve y después a las demás. */
		@Override
		public ItemStack quickMoveStack(Player quien, int hueco) {
			Slot s = this.slots.get(hueco);
			if (boton(hueco) || !s.hasItem()) {
				return ItemStack.EMPTY;
			}
			ItemStack que = s.getItem();
			ItemStack antes = que.copy();
			if (hueco < PAGINA) {
				if (!this.moveItemStackTo(que, PAGINA + 9, this.slots.size(), true)) {
					return ItemStack.EMPTY;
				}
			} else {
				this.moveItemStackTo(que, 0, PAGINA, false);
				if (!que.isEmpty()) {
					que = this.hoja.baul.addItem(que);
				}
				if (que.getCount() == antes.getCount()) {
					return ItemStack.EMPTY;
				}
			}
			s.setByPlayer(que.isEmpty() ? ItemStack.EMPTY : que);
			// Ya está todo movido: repetirlo no haría nada más.
			return ItemStack.EMPTY;
		}
	}
}
