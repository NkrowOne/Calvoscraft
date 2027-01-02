package gg.calvos.craft.juego;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Cofre personal al que se llega desde cualquier punto de la ciudad, para dejar cosas de supervivencia a salvo: en los cofres de las parcelas podría haber objetos creados.
 * No es el baúl morado de las parcelas, que guarda el inventario mientras se construye (ver Obra y BaulMorado).
 * Va en el archivo del jugador, junto a su inventario: así un apagón no puede duplicar ni perder nada entre los dos.
 */
public final class Baul extends SimpleContainer {
	/** Lo que cabe en cada paso, lo que cuesta llegar a él desde el anterior y cuántas filas se ven a la vez: si no caben todas, va por páginas. */
	private static final int[] TAMANOS = {9, 18, 27, 54, 108}, PRECIOS = {0, 200, 400, 1000, 2500}, FILAS = {1, 2, 3, 3, 4};
	private static final int HUECOS = TAMANOS[TAMANOS.length - 1];
	static final String AMPLIAR = "Ampliar el baúl";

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
	/** Cuántos objetos se han dejado en el baúl de cada uno porque no le cabían (0, por otro motivo) y aún no se le ha dicho: un solo aviso, aunque sean varios. */
	private static final Map<UUID, Integer> AVISOS = new HashMap<>();

	/** Lo que no cabe: va entrando según queda sitio. */
	private final List<ItemStack> pendientes = new ArrayList<>();
	private int usables = TAMANOS[0];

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
		b.usables = TAMANOS[nivel(j.getUUID())];
		return b;
	}

	/** Cuántas veces lo ha ampliado. Quien pagó los 108 cuando era un solo paso los conserva. */
	private static int nivel(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.baul ? PRECIOS.length - 1 : Math.clamp(c.baulPasos, 0, PRECIOS.length - 1);
	}

	/** La del cofre que se abre. Antes todos tenían 54 huecos: lo que quede más allá de los suyos no se mueve de sitio, y se ve hasta que lo saque. */
	private int forma(int nivel) {
		int ultimo = IntStream.range(0, HUECOS).filter(i -> !this.getItem(i).isEmpty()).max().orElse(-1);
		while (TAMANOS[nivel] <= ultimo) {
			nivel++;
		}
		return nivel;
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
					this.setItem(i, resto.split(this.getMaxStackSize(resto)));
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
		if (Formularios.usa(j)) {
			// En el chat de Bedrock no hay botones.
			Formularios.lista(j, Texto.de("Tu baúl"), "§fTu baúl solo está disponible en modo supervivencia. Al salir del modo creativo recuperas tu inventario.\n", List.of(
				new Formularios.Boton("§fSalir y abrirlo", Formularios.imagen("purple_shulker_box"), () -> Acceso.pulsar(j, Ventanas.BAUL, null)), new Formularios.Boton("Cerrar", null, () -> {
				})
			), () -> true, () -> {
			});
			return true;
		}
		j.sendSystemMessage(
			Texto.aviso("&fTu baúl solo está disponible en modo supervivencia. Sal antes del modo creativo con &e/creativo&f. ").append(Texto.propio("&a[Salir y abrirlo]", Ventanas.BAUL, "&7Recupera tu inventario y abre tu baúl"))
		);
		return true;
	}

	private static boolean dibujado(ServerPlayer j) {
		return PaqueteRecursos.tiene(j) && !Formularios.usa(j);
	}

	static void abrir(ServerPlayer j) {
		if (creando(j)) {
			return;
		}
		Baul b = de(j);
		b.rellenar();
		if (nuevo(j)) {
			Parcelas.cambiar(j.getUUID(), c -> c.baulNuevo = false);
		}
		Hoja h = new Hoja(j, b, b.forma(nivel(j.getUUID())));
		j.openMenu(new SimpleMenuProvider((id, inventario, quien) -> new Cofre(id, inventario, j, h), Cofre.titulo(j, h)));
		j.level().playSound(null, j.blockPosition(), SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 0.5F, 1.1F);
	}

	/** Si le ha llegado algo que aún no ha visto. */
	static boolean nuevo(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).baulNuevo;
	}

	/** Si es la ventana de un baúl. */
	static boolean es(net.minecraft.world.Container c) {
		return c instanceof Hoja;
	}

	static boolean hay(ServerPlayer j, Predicate<ItemStack> cual) {
		Baul b = de(j);
		return IntStream.range(0, HUECOS).anyMatch(i -> cual.test(b.getItem(i))) || b.pendientes.stream().anyMatch(cual);
	}

	/** Saca uno. @return vacío si no hay */
	static ItemStack sacar(ServerPlayer j, Predicate<ItemStack> cual) {
		Baul b = de(j);
		ItemStack uno = IntStream.range(0, HUECOS).filter(i -> cual.test(b.getItem(i))).mapToObj(i -> b.removeItem(i, 1)).findFirst().orElse(ItemStack.EMPTY);
		if (uno.isEmpty()) {
			uno = b.pendientes.stream().filter(cual).findFirst().map(i -> i.split(1)).orElse(ItemStack.EMPTY);
			b.pendientes.removeIf(ItemStack::isEmpty);
		}
		return uno;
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
			if (!resto.isEmpty() && !ObjetoBase.es(resto)) {
				resto = b.addItem(resto);
				lleva.setItem(i, resto);
				fuera += resto.isEmpty() ? 0 : 1;
			}
		}
		if (fuera > 0) {
			j.sendSystemMessage(Texto.aviso("&cTu baúl está lleno. &fNo han cabido &e" + fuera + (fuera == 1 ? " objeto&f." : " objetos&f. ")).append(completo(j.getUUID()) ? Component.empty() : Texto.boton("&e[Ampliarlo]", "/baul ampliar", "&7Más huecos por monedas")));
			return;
		}
		j.level().playSound(null, j.blockPosition(), SoundEvents.CHEST_CLOSE, SoundSource.PLAYERS, 0.5F, 1.1F);
		j.sendSystemMessage(Texto.de("&aTus objetos están en tu baúl"), true);
	}

	/** Lo que había en los cofres de una parcela antes de que fuera creativa. */
	static void recibir(ServerPlayer j, List<ItemStack> cosas) {
		Baul b = de(j);
		b.pendientes.addAll(cosas);
		b.rellenar();
		if (!cosas.isEmpty() && !Parcelas.cuenta(j.getUUID()).baulNuevo) {
			Parcelas.cambiar(j.getUUID(), c -> c.baulNuevo = true);
		}
	}

	/** Un premio: a la mano y, lo que no quepa, al baúl. Si está construyendo, jugando una partida o sin reaparecer va entero al baúl, porque lo que lleva encima se borra. */
	static void entregar(ServerPlayer j, ItemStack premio) {
		boolean construye = Obra.activa(j), entero = construye || Juegos.juega(j) || !j.isAlive();
		if (!entero) {
			colocar(j.getInventory(), premio);
		}
		if (premio.isEmpty()) {
			return;
		}
		int faltan = premio.getCount();
		recibir(j, List.of(premio));
		if (construye) {
			PREMIADOS.add(j.getUUID());
		} else {
			AVISOS.merge(j.getUUID(), entero ? 0 : faltan, Integer::sum);
		}
	}

	/** Deja en {@code que} lo que no cabe. No vale {@link Inventory#add(ItemStack)}: a quien está en creativo, como un administrador, le borra lo que sobra. */
	private static void colocar(Inventory lleva, ItemStack que) {
		while (!que.isEmpty()) {
			int hueco = lleva.getSlotWithRemainingSpace(que);
			hueco = hueco < 0 ? lleva.getFreeSlot() : hueco;
			if (hueco < 0) {
				return;
			}
			lleva.add(hueco, que.split(que.getMaxStackSize() - lleva.getItem(hueco).getCount()));
		}
	}

	/** Al final, para que el aviso salga debajo de lo que se le haya dicho al dárselo. */
	public static void tick(MinecraftServer servidor) {
		AVISOS.forEach((id, n) -> {
			ServerPlayer j = servidor.getPlayerList().getPlayer(id);
			if (j != null) {
				j.sendSystemMessage(aviso(j, n == 0 ? "Tu premio está" : n == 1 ? "El objeto que no cabía está" : "Los objetos que no cabían están"));
			}
		});
		AVISOS.clear();
	}

	/** @param que qué está en su baúl, con el verbo */
	static Component aviso(ServerPlayer j, String que) {
		return Texto.aviso("&f" + que + " en tu baúl. ").append(
			!Proteccion.ciudad(j) ? Texto.de("&fÁbrelo cuando vuelvas a la ciudad.") : Bedrock.es(j) ? Texto.de("&fPara abrirlo: &e/baul") : Texto.boton("&e[Abrirlo]", "/baul", "&7Desde cualquier punto de la ciudad")
		);
	}

	// ---- Ampliarlo ----

	/** Lo que cabe ahora, para «Mis monedas»: el siguiente paso o, si ya no hay más, su tamaño. */
	static String estado(UUID id) {
		int n = nivel(id);
		return n == PRECIOS.length - 1 ? HUECOS + " huecos" : TAMANOS[n + 1] + " huecos por ¤" + PRECIOS[n + 1];
	}

	/** Cuántos de sus huecos tienen algo. */
	static int usados(ServerPlayer j) {
		Baul b = de(j);
		return (int) IntStream.range(0, b.usables).filter(i -> !b.getItem(i).isEmpty()).count();
	}

	static int huecos(UUID id) {
		return TAMANOS[nivel(id)];
	}

	static boolean completo(UUID id) {
		return nivel(id) == PRECIOS.length - 1;
	}

	/** El paso siguiente, con lo que cuesta. */
	static void ampliacion(ServerPlayer j) {
		int n = nivel(j.getUUID()), tengo = Parcelas.cuenta(j.getUUID()).monedas;
		boolean aqui = Proteccion.ciudad(j) && !Obra.activa(j);
		List<ActionButton> botones = new ArrayList<>();
		List<DialogBody> cuerpo = new ArrayList<>();
		if (completo(j.getUUID())) {
			cuerpo.add(Ventanas.cifras(new Ventanas.Cifra("Tu baúl", HUECOS + " huecos").con("baul")));
			cuerpo.add(Ventanas.texto("&fYa tiene el tamaño máximo."));
			if (aqui) {
				botones.add(Ventanas.principal(Ventanas.boton("purple_shulker_box", "Abrir el baúl", null, 220, Ventanas.orden("/baul"))));
			}
		} else {
			int cabe = TAMANOS[n + 1], precio = PRECIOS[n + 1];
			cuerpo.add(Ventanas.cifras(
				new Ventanas.Cifra("Ahora", TAMANOS[n] + " huecos"), new Ventanas.Cifra("Ampliado", cabe + " huecos"), new Ventanas.Cifra("Precio", "¤" + Texto.numero(precio))
			));
			if (tengo < precio) {
				cuerpo.add(Ventanas.barra(tengo, precio, "&fTienes &e¤" + Texto.numero(tengo) + "&f. Te faltan &e¤" + Texto.numero(precio - tengo) + "&f."));
				botones.add(Ventanas.principal(Ventanas.boton("gold_ingot", "Conseguir monedas", "&7Todas las formas de ganarlas", 220, Ventanas.orden("/monedas ganar"))));
			} else {
				cuerpo.add(Ventanas.texto("&fTienes &e¤" + Texto.numero(tengo) + "&f. La ampliación es permanente."));
				botones.add(Ventanas.principal(Ventanas.boton("purple_shulker_box", "&a&lAmpliar por &e¤" + Texto.numero(precio), null, 220, Ventanas.orden("/baul ampliar " + cabe))));
			}
		}
		Ventanas.abrir(
			j, "&l" + AMPLIAR, true, DialogAction.CLOSE, cuerpo, List.of(), botones.isEmpty() ? List.of(Ventanas.boton("Cerrar", null, 120, null)) : botones,
			botones.isEmpty() ? null : aqui && !completo(j.getUUID()) ? Ventanas.boton("Volver", null, 100, Ventanas.orden("/baul")) : Ventanas.boton("Cerrar", null, 100, null), 1
		);
	}

	/** @param cabe el tamaño que ha elegido: si ya lo tiene, por ejemplo por pulsar dos veces, no se cobra nada */
	static void ampliar(ServerPlayer j, int cabe) {
		int n = nivel(j.getUUID());
		if (n == PRECIOS.length - 1 || TAMANOS[n + 1] != cabe || !Parcelas.pagar(j.getUUID(), PRECIOS[n + 1], "Ampliación del baúl")) {
			ampliacion(j);
			return;
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			c.baulPasos = n + 1;
			c.baul = n + 1 == PRECIOS.length - 1;
		});
		Compras.sonar(j, true);
		j.sendSystemMessage(Texto.aviso("&aTu baúl ya tiene " + cabe + " huecos."));
		if (Proteccion.ciudad(j) && !Obra.activa(j)) {
			abrir(j);
		}
	}

	/** Lo que enseña el cofre: una página y, debajo, una fila de botones. */
	private static final class Hoja extends SimpleContainer {
		private final Baul baul;
		private final int casillas, paginas;
		private int pagina;

		/** De la forma del suyo o, si tiene cosas más allá de cuando era mayor, de la que haga falta para sacarlas. */
		Hoja(ServerPlayer j, Baul baul, int forma) {
			super(Botonera.filasDeCofre(j, FILAS[forma] * 9) * 9);
			this.baul = baul;
			this.casillas = FILAS[forma] * 9;
			this.paginas = TAMANOS[forma] / this.casillas;
		}

		int real(int i) {
			return this.pagina * this.casillas + i;
		}

		/** Cuántas casillas de la página que se ve son suyas; de las demás solo puede sacar. */
		int abiertas() {
			return Math.clamp(this.baul.usables - this.pagina * this.casillas, 0, this.casillas);
		}

		@Override
		public ItemStack getItem(int i) {
			return i < this.casillas ? this.baul.getItem(this.real(i)) : super.getItem(i);
		}

		@Override
		public ItemStack removeItem(int i, int n) {
			return i < this.casillas ? this.baul.removeItem(this.real(i), n) : ItemStack.EMPTY;
		}

		@Override
		public ItemStack removeItemNoUpdate(int i) {
			return i < this.casillas ? this.baul.removeItemNoUpdate(this.real(i)) : ItemStack.EMPTY;
		}

		@Override
		public void setItem(int i, ItemStack que) {
			if (i < this.casillas) {
				this.baul.setItem(this.real(i), que);
			} else {
				super.setItem(i, que);
			}
		}

		@Override
		public boolean stillValid(Player j) {
			return this.baul.stillValid(j);
		}
	}

	private static final class Cofre extends ChestMenu {
		/** Con dibujo, cada botón ocupa dos casillas y «Guardar todo», las tres últimas. Con una sola página, «Ampliar» ocupa las seis primeras. */
		private static final double[] X = {5, 43.5, 80}, ANCHO = {37, 35, 35};
		private final ServerPlayer jugador;
		private final Hoja hoja;
		private final boolean dibujado;

		Cofre(int id, Inventory inventario, ServerPlayer j, Hoja hoja) {
			super(Botonera.cofre(hoja.getContainerSize() / 9), id, inventario, hoja, hoja.getContainerSize() / 9);
			this.jugador = j;
			this.hoja = hoja;
			this.dibujado = dibujado(j);
			for (int i = 0; i < hoja.casillas; i++) {
				Slot antes = this.slots.get(i);
				Slot s = new Slot(hoja, i, antes.x, antes.y) {
					@Override
					public boolean mayPlace(ItemStack que) {
						return this.getContainerSlot() < hoja.abiertas();
					}
				};
				s.index = i;
				this.slots.set(i, s);
			}
			this.botones();
		}

		static Component titulo(ServerPlayer j, Hoja h) {
			int faltan = h.baul.pendientes.size();
			boolean sobra = h.casillas * h.paginas > h.baul.usables;
			if (!dibujado(j)) {
				String cual = h.paginas > 1 ? "Página " + (h.pagina + 1) + " de " + h.paginas : h.baul.usables + " huecos";
				if (Formularios.usa(j)) { // El paquete de Bedrock lo reconoce por el nombre: herramientas/generar_contenedores_bedrock.py.
					return Texto.de("&fMi baúl\n" + (faltan == 0 ? "&f" + cual : "&6Quedan " + faltan + " por entrar: haz sitio"));
				}
				return Texto.de("&0Mi baúl&8 · " + cual + (faltan == 0 ? "" : " · Quedan " + faltan + " por entrar"));
			}
			String frase = faltan == 1 ? "Queda 1 objeto por entrar: haz sitio" : faltan > 0 ? "Quedan " + faltan + " objetos por entrar: haz sitio"
				: sobra ? "De las filas apagadas solo puedes sacar" : "Ábrelo desde cualquier punto de la ciudad";
			int filas = h.casillas / 9;
			MutableComponent t = LAMINA.pieza(LAMINA.datos.getAsJsonArray("fondos").get(filas - 1).getAsString())
				.append(LAMINA.escribir("baul_frase", 6.4, 36, frase, faltan == 0 && !sobra ? MenuMisiones.SALUDO : MenuMisiones.ORO));
			for (int f = h.abiertas() / 9; f < filas; f++) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("cerradas").get(f).getAsString()));
			}
			return t.append(LAMINA.pieza(h.paginas == 1 ? LAMINA.datos.getAsJsonArray("una").get(filas - 1).getAsString()
				: LAMINA.datos.getAsJsonArray(h.paginas == 2 ? "dos" : "tres").get(h.pagina).getAsString()));
		}

		private void botones() {
			int pie = this.hoja.casillas, paginas = this.hoja.paginas;
			boolean amplia = this.hoja.baul.usables < HUECOS;
			int n = nivel(this.jugador.getUUID());
			ItemStack guardar = Botonera.icono(Items.HOPPER, "&aGuardar todo", "&7Traslada tu inventario al baúl");
			ItemStack ampliar = !amplia ? ItemStack.EMPTY : Botonera.icono(Items.CHEST, "&eAmpliar a " + TAMANOS[n + 1] + " huecos", "&7Cuesta &e¤" + Texto.numero(PRECIOS[n + 1]));
			if (this.dibujado) {
				double y = 20.9 + 2 * pie;
				for (int c = 0; c < 9; c++) {
					int p = c / 2;
					this.hoja.setItem(pie + c, c >= 6 ? Botonera.marcar(Botonera.con(guardar.copy(), "nada"), pie + 6, 117, y, 54, 13.4)
						: paginas == 1 ? Botonera.marcar(Botonera.con(ampliar.copy(), "nada"), pie, 5, y, 110, 13.4)
						: Botonera.marcar(Botonera.con(p < paginas ? this.pagina(p, Items.PAPER) : ampliar.copy(), "nada"), pie + 2 * p, X[p], y, ANCHO[p], 13.4));
				}
				return;
			}
			for (int i = pie; i < this.hoja.getContainerSize(); i++) {
				this.hoja.setItem(i, Botonera.cerrada(this.jugador));
			}
			if (Formularios.usa(this.jugador)) {
				for (int p = 0; p < paginas && paginas > 1; p++) {
					this.hoja.setItem(pie + this.sitio(3) + p, Botonera.enCofre(Items.PAPER, "Página " + (p + 1), p == this.hoja.pagina));
				}
				if (amplia) {
					this.hoja.setItem(pie + this.sitio(0), Botonera.enCofre(Items.CHEST, "Ampliar", false));
				}
				this.hoja.setItem(pie + this.sitio(8), Botonera.enCofre(Items.HOPPER, "Guardar todo", false));
				return;
			}
			for (int p = 0; p < paginas && paginas > 1; p++) {
				ItemStack i = this.pagina(p, p == this.hoja.pagina ? Items.MAP : Items.PAPER);
				i.setCount(p + 1);
				i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, p == this.hoja.pagina);
				this.hoja.setItem(pie + 3 + p, i);
			}
			if (amplia) {
				this.hoja.setItem(pie, ampliar);
			}
			this.hoja.setItem(pie + 8, guardar);
		}

		/** En qué casilla del pie va cada botón que se ve como un objeto: 0, ampliar; 3, la primera página; 8, guardar. En Bedrock van primero las páginas, como los dibuja el paquete. */
		private int sitio(int de) {
			return !Formularios.usa(this.jugador) ? de : Botonera.plaza(this.hoja.getContainerSize(), de == 3 ? 0 : de == 0 ? 3 : 4) - this.hoja.casillas;
		}

		private ItemStack pagina(int p, Item icono) {
			int hay = (int) IntStream.range(p * this.hoja.casillas, (p + 1) * this.hoja.casillas).filter(i -> !this.hoja.baul.getItem(i).isEmpty()).count();
			return Botonera.icono(icono, "&fPágina " + (p + 1), "&7Objetos: &f" + hay + " de " + this.hoja.casillas);
		}

		private boolean boton(int hueco) {
			return hueco >= this.hoja.casillas && hueco < this.hoja.getContainerSize();
		}

		@Override
		public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
			if (!this.boton(hueco)) {
				super.clicked(hueco, raton, tipo, quien);
				this.botones();
				return;
			}
			if (tipo == ContainerInput.PICKUP && this.getCarried().isEmpty()) {
				int c = hueco - this.hoja.casillas, paginas = this.hoja.paginas;
				boolean guardar = this.dibujado ? c >= 6 : c == this.sitio(8);
				int p = paginas == 1 ? -1 : this.dibujado ? c / 2 : c - this.sitio(3);
				if (guardar) {
					Baul.guardar(this.jugador);
					return;
				}
				if (this.hoja.baul.usables < HUECOS && (this.dibujado ? paginas == 1 || p >= paginas : c == this.sitio(0))) {
					this.jugador.closeContainer();
					ampliacion(this.jugador);
					return;
				}
				if (p >= 0 && p < paginas && p != this.hoja.pagina) {
					this.hoja.pagina = p;
					this.botones();
					this.jugador.connection.send(new ClientboundOpenScreenPacket(this.containerId, this.getType(), titulo(this.jugador, this.hoja)));
				}
			}
			this.sendAllDataToRemote();
		}

		@Override
		public boolean canDragTo(Slot s) {
			return !this.boton(s.index);
		}

		@Override
		public boolean canTakeItemForPickAll(ItemStack que, Slot s) {
			return !this.boton(s.index);
		}

		/** Con mayúsculas: del baúl al inventario y, al revés, primero a la página que se ve y después a las demás. */
		@Override
		public ItemStack quickMoveStack(Player quien, int hueco) {
			Slot s = this.slots.get(hueco);
			if (this.boton(hueco) || !s.hasItem()) {
				return ItemStack.EMPTY;
			}
			ItemStack que = s.getItem();
			ItemStack antes = que.copy();
			if (hueco < this.hoja.casillas) {
				if (!this.moveItemStackTo(que, this.hoja.getContainerSize(), this.slots.size(), true)) {
					return ItemStack.EMPTY;
				}
			} else {
				if (this.hoja.abiertas() > 0) {
					this.moveItemStackTo(que, 0, this.hoja.abiertas(), false);
				}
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
