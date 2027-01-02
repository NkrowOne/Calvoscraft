package gg.calvos.craft.juego;

import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.grave.GraveManager;
import eu.pb4.graves.grave.PositionedItemStack;
import eu.pb4.graves.other.VanillaInventoryMask;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que hay en una tumba. De lejos, con la brújula, se mira y su dueño puede viajar hasta ella pagando, dejarla abierta a otros o eliminarla; junto a ella se recoge.
 * Qué se guarda y quién puede abrirla lo sigue decidiendo Universal Graves.
 */
public final class MenuTumba extends Botonera {
	private static final Lamina LAMINA = new Lamina("menu_tumba.json", "tumba");
	private static final int CLARO = 0xF4F7FF, SUAVE = 0xC3CFEA, SALUDO = 0xD5E3FA, AVISO = 0xFFC46B, VERDE = 0xA6F08A, VELO = 0x6E7686;
	/** Dónde empieza el nombre, a la derecha de la lápida. */
	private static final int LETRERO = 40;
	/** Dónde empieza lo que se lee junto a la brújula, y cuánto cabe. */
	private static final int JUNTO = 55, CABE = 107;
	private static final int PRIMERO = 9, POR_PAGINA = 36;
	/** Los objetos que tienen dibujo en gris (herramientas/generar_grises.py). */
	private static final Map<String, Boolean> GRISES = new ConcurrentHashMap<>();
	/** Fila de arriba: la experiencia y lo que llevaba puesto. */
	private static final int EXPERIENCIA = 2, PUESTO = 4;
	/** Casco, peto, grebas, botas y la otra mano, por su número en el inventario. */
	private static final List<Integer> CUERPO = List.of(39, 38, 37, 36, 40);
	/** Desde aquí se toca una tumba. */
	private static final double ALCANCE = 6;

	/** Lo que no se puede deshacer se pregunta antes. */
	private enum Pregunta {
		ABRIR, SOLTAR, ELIMINAR, VIAJAR
	}

	private final Grave tumba;
	private final boolean cerca;
	private int pagina;
	private Pregunta pregunta;
	private String puesta = "";
	/** Qué huecos del cuerpo están vacíos, un bit por cada uno. */
	private int vacios;
	private int cuantos, sueltos;
	/** Las casillas de lo que es personal de otro. */
	private final List<Integer> grises = new ArrayList<>();

	private MenuTumba(int id, Inventory inventario, ServerPlayer j, Grave tumba, boolean cerca) {
		super(id, inventario, j);
		this.tumba = tumba;
		this.cerca = cerca;
		this.colocar();
	}

	/** @return falso si ha de salir el menú del mod: el de quien administra tumbas a distancia */
	public static boolean abrir(ServerPlayer j, Grave tumba, boolean modificar, boolean traer) {
		boolean junto = junto(j, tumba);
		if (traer || modificar && !junto) {
			return false;
		}
		mostrar(j, estado(j, tumba), (id, inventario) -> new MenuTumba(id, inventario, j, tumba, junto && tumba.canTakeFrom(j)));
		return true;
	}

	/** A quien toca la tumba de otro mientras está protegida: el mod no dice nada. */
	public static void ajena(ServerPlayer j, BlockPos sitio) {
		Grave tumba = GraveManager.INSTANCE == null ? null : GraveManager.INSTANCE.getByLocation(j.level(), sitio);
		if (tumba != null && !tumba.hasAccess(j)) {
			Proteccion.decir(j, "tumba", tumba.isTimeProtected() ? "&fLa tumba está protegida. Podrás abrirla dentro de &e" + MuertesSeguidas.minutos(tumba) : "&fLa tumba está protegida: solo puede abrirla su propietario");
		}
	}

	private static GlobalPos sitio(Grave tumba) {
		return tumba.getLocation().asGlobalPos();
	}

	private static boolean junto(ServerPlayer j, Grave tumba) {
		GlobalPos s = sitio(tumba);
		return j.level().dimension() == s.dimension() && j.position().distanceTo(Vec3.atCenterOf(s.pos())) < ALCANCE;
	}

	/** Lo que está puesto ahora se puede hacer todavía. */
	private boolean puede() {
		return this.cerca && !this.tumba.isRemoved() && junto(this.jugador, this.tumba) && this.tumba.canTakeFrom(this.jugador);
	}

	static String estado(ServerPlayer j, Grave tumba) {
		if (!tumba.isProtected()) {
			return "Sin protección";
		}
		if (!tumba.isTimeProtected()) {
			return "Protegida";
		}
		long quedan = MuertesSeguidas.segundos(tumba);
		return quedan < 60 ? "Queda menos de 1 min" : "Protegida " + quedan / 60 + " min más";
	}

	/** A qué distancia está, o en qué mundo. */
	static String donde(ServerPlayer j, Grave tumba) {
		GlobalPos s = sitio(tumba);
		if (j.level().dimension() == s.dimension()) {
			return "A " + Math.round(j.position().distanceTo(Vec3.atCenterOf(s.pos()))) + " m";
		}
		return s.dimension() == Level.NETHER ? "En el Nether" : s.dimension() == Level.END ? "En el End" : s.dimension() == Level.OVERWORLD ? "En el mundo normal" : "En otro mundo";
	}

	private static String coordenadas(Grave tumba) {
		var p = sitio(tumba).pos();
		return p.getX() + ", " + p.getY() + ", " + p.getZ();
	}

	private String nombre() {
		return this.tumba.isOwner(this.jugador) ? "Tu tumba" : "Tumba de " + this.tumba.getProfile().name();
	}

	/** Los que tienen algo, por su número dentro de la tumba. */
	private List<Integer> llenos() {
		Container c = this.tumba.asInventory();
		List<Integer> l = new ArrayList<>();
		for (int n = 0; n < c.getContainerSize(); n++) {
			if (!c.getItem(n).isEmpty()) {
				l.add(n);
			}
		}
		return l;
	}

	/** Lo que llevaba puesto: su número dentro de la tumba, o -1, en el orden de CUERPO. */
	private int[] puesto(List<Integer> llenos) {
		int[] l = {-1, -1, -1, -1, -1};
		for (int n : llenos) {
			PositionedItemStack i = this.tumba.getItems().get(n);
			int donde = i.inventoryMask() == VanillaInventoryMask.INSTANCE ? CUERPO.indexOf(i.slot()) : -1;
			if (donde >= 0 && l[donde] < 0) {
				l[donde] = n;
			}
		}
		return l;
	}

	private int paginas() {
		return Math.max(1, (this.sueltos + POR_PAGINA - 1) / POR_PAGINA);
	}

	/** Dejarla abierta a todos, y eliminarla de lejos, solo lo decide su dueño. Otro tampoco la rompe si guarda algo personal: ahí lo espera su dueño. */
	private boolean ofrece(Pregunta p) {
		return switch (p) {
			case ABRIR -> this.tumba.isProtected() && this.tumba.isOwner(this.jugador);
			case SOLTAR -> this.cerca && !this.tumba.isProtected() && !this.guardaAlgoPersonal();
			case ELIMINAR, VIAJAR -> !this.cerca && this.tumba.isOwner(this.jugador);
		};
	}

	private boolean guardaAlgoPersonal() {
		Container dentro = this.tumba.asInventory();
		for (int i = 0; i < dentro.getContainerSize(); i++) {
			if (Personales.intransferible(this.jugador, dentro.getItem(i)) != null) {
				return true;
			}
		}
		return false;
	}

	@Override
	protected void rellenar() {
		this.grises.clear();
		List<Integer> llenos = this.llenos();
		this.cuantos = llenos.size();
		int[] puesto = this.puesto(llenos);
		List<Integer> sueltos = llenos.stream().filter(n -> Arrays.stream(puesto).noneMatch(m -> m == n)).toList();
		this.sueltos = sueltos.size();
		this.pagina = Math.min(this.pagina, this.paginas() - 1);
		Container dentro = this.tumba.asInventory();
		this.vacios = 0;
		for (int i = 0; i < puesto.length; i++) {
			if (puesto[i] < 0) {
				this.vacios |= 1 << i;
			}
		}
		if (this.pregunta != null) {
			if (!this.tactil) {
				this.vestir(puesto, dentro, false);
			}
			if (this.entero()) {
				// De lejos la pregunta va debajo: arriba sigue a la vista lo que hay dentro.
				this.guardados(sueltos, dentro, false);
			}
			this.preguntar();
			return;
		}
		int experiencia = this.tumba.getXp();
		if (experiencia > 0 && (this.tactil || this.paginas() == 1)) {
			// En una lista no hay sitios: en otra casilla, para que las flechas no la tapen.
			this.getContainer().setItem(this.tactil ? 1 : EXPERIENCIA, icono(Items.EXPERIENCE_BOTTLE, "&fExperiencia: &a" + experiencia, this.cerca ? "&7La recuperas al recoger la tumba" : "&7La tumba también la guarda"));
		}
		if (this.tactil && !this.cerca) {
			// Aquí nada se toca: en una lista es más claro un párrafo que un botón por objeto.
			this.lista(PUESTO, "Llevabas puesto", Arrays.stream(puesto).filter(n -> n >= 0).mapToObj(dentro::getItem).toList());
			this.lista(PRIMERO, "Dentro hay", sueltos.stream().map(dentro::getItem).toList());
		} else {
			this.vestir(puesto, dentro, this.cerca);
			this.guardados(sueltos, dentro, this.cerca);
			if (this.paginas() > 1) {
				this.boton(EXPERIENCIA, 1, 1, icono(Items.ARROW, "&fAnterior"), x -> this.pasar(-1), 44, 20.4, 15.4, 11);
				this.boton(EXPERIENCIA + 1, 1, 1, icono(Items.ARROW, "&fSiguiente"), x -> this.pasar(1), 61, 20.4, 15.4, 11);
			}
		}
		int pie = this.pie();
		double y = this.altoPie();
		if (this.cerca) {
			Pregunta otra = this.ofrece(Pregunta.ABRIR) ? Pregunta.ABRIR : this.ofrece(Pregunta.SOLTAR) ? Pregunta.SOLTAR : null;
			ItemStack todo = icono(Items.CHEST, "&fRecoger los objetos", "&7Cada objeto vuelve a su hueco" + (this.tumba.getXp() > 0 ? ", con tu experiencia" : ""));
			if (otra == null) {
				this.boton(pie, 9, 1, todo, x -> this.recogerTodo(), 5, y, 166, 14.6);
				return;
			}
			this.boton(pie, 5, 1, todo, x -> this.recogerTodo(), 5, y, 91, 14.6);
			ItemStack i = otra == Pregunta.ABRIR ? icono(Items.IRON_DOOR, "&6Dejar que otros la abran", "&7Cualquiera podrá recoger sus objetos") : icono(Items.HOPPER, "&cSoltar los objetos", "&7La tumba se rompe y los objetos caen a su lado");
			this.boton(pie + 5, 4, 1, i, x -> this.cambiar(otra), 98.6, y, 72.4, 14.6);
			return;
		}
		boolean suya = this.ofrece(Pregunta.ELIMINAR);
		ItemStack brujula = icono(Items.RECOVERY_COMPASS, "&f" + donde(this.jugador, this.tumba) + " &7(" + coordenadas(this.tumba) + ")", "&7La brújula señala hacia ella", "&7Acércate y haz clic en ella para recoger tus objetos");
		if (this.entero()) {
			// Más grande y separada del borde. Lo que dice ya se lee a su lado.
			brujula.set(DataComponents.ITEM_NAME, Marca.poner(Component.empty(), "rotulo"));
			this.poner(FICHA, this.callado(con(brujula, "chico/grande_recovery_compass")));
		} else {
			this.nota(suya ? 0 : pie, 1, brujula);
		}
		if (!suya) {
			if (this.entero()) {
				this.boton(pie, 3, 1, this.callado(this.iconoSalir()), x -> this.salir());
			}
			return;
		}
		ItemStack viajar = icono(Items.ENDER_PEARL, "&f" + Compras.rotulo("Viajar", ViajeTumba.PRECIO), "&7Apareces junto a tu tumba");
		ItemStack eliminar = icono(Items.TNT, "&cEliminar la tumba", "&7Tus objetos caen al suelo junto a ella");
		// La flecha de volver, si se viene de otra ventana, le quita su hueco al botón de viajar.
		int d = this.vuelve() ? 1 : 0;
		double izquierda = d == 0 ? 5 : 25.6;
		if (d == 1) {
			this.boton(pie, 1, 1, this.iconoSalir(), x -> this.salir(), 5, y, 18, 14.6);
		}
		if (this.ofrece(Pregunta.ABRIR)) {
			this.boton(pie + d, 4 - d, 1, viajar, x -> this.viajar(), izquierda, y, 78.4 - izquierda, 14.6);
			this.boton(pie + 4, 3, 1, icono(Items.IRON_DOOR, "&6Dejar que otros la abran", "&7Cualquiera podrá recoger sus objetos"), x -> this.cambiar(Pregunta.ABRIR), 81.4, y, 51.2, 14.6);
			this.boton(pie + 7, 2, 1, eliminar, x -> this.cambiar(Pregunta.ELIMINAR), 135.4, y, 35.6, 14.6);
		} else {
			this.boton(pie + d, 5 - d, 1, viajar, x -> this.viajar(), izquierda, y, 96 - izquierda, 14.6);
			this.boton(pie + 5, 4, 1, eliminar, x -> this.cambiar(Pregunta.ELIMINAR), 98.6, y, 72.4, 14.6);
		}
	}

	// --- Con el modpack ------------------------------------------------------------------------------------------

	@Override
	protected boolean enVentana() {
		return true;
	}

	/** La lápida, dónde está y, en grande, lo que guarda (cliente/TumbaPropia.java). Lo que no se puede deshacer lo pregunta ella. */
	@Override
	protected VentanaDeMenu ventana(String frase) {
		String estado = estado(this.jugador, this.tumba);
		VentanaDeMenu v = new VentanaDeMenu(this.jugador, "tumba", "tumba", this.nombre());
		if (!frase.equals(estado)) {
			v.dato("dice", frase);
		}
		if (!this.tumba.isOwner(this.jugador)) {
			v.dato("de", this.tumba.getProfile().name()).dato("cara", this.tumba.getProfile().id());
		}
		if (this.tumba.isProtected()) {
			v.dato("protegida", this.tumba.isTimeProtected() ? MuertesSeguidas.segundos(this.tumba) : -1);
		}
		BlockPos p = sitio(this.tumba).pos();
		boolean aqui = this.jugador.level().dimension() == sitio(this.tumba).dimension();
		v.dato("sitio", p.getX() + "/" + p.getY() + "/" + p.getZ()).dato("donde", aqui ? "" : donde(this.jugador, this.tumba)).dato("experiencia", this.tumba.getXp());
		if (this.cerca) {
			v.dato("cerca", "").hace("recoger", this::recogerTodo).hace("soltar_mio", IntStream.range(0, Inventory.INVENTORY_SIZE).<Runnable>mapToObj(n -> () -> this.hacerSitio(n)).toArray(Runnable[]::new));
		}
		for (Pregunta q : Pregunta.values()) {
			if (this.ofrece(q)) {
				v.dato("ofrece_" + q.name().toLowerCase(Locale.ROOT), q == Pregunta.VIAJAR ? ViajeTumba.PRECIO : "").hace(q.name().toLowerCase(Locale.ROOT), () -> this.decidido(q));
			}
		}
		if (this.ofrece(Pregunta.VIAJAR)) {
			v.dato("monedas", Parcelas.cuenta(this.jugador.getUUID()).monedas);
		}
		List<Integer> llenos = this.llenos();
		int[] puesto = this.puesto(llenos);
		Container dentro = this.tumba.asInventory();
		for (int n : llenos) {
			ItemStack i = dentro.getItem(n).copy();
			String de = Personales.intransferible(this.jugador, i);
			int cuerpo = IntStream.range(0, puesto.length).filter(k -> puesto[k] == n).findFirst().orElse(-1);
			v.cosa(String.valueOf(n), "", null, de == null ? i : this.vetado(i, de), (cuerpo < 0 ? "dentro" : "puesto=" + cuerpo) + (de == null ? "" : ";" + VentanaDeMenu.marca("ajeno", de)), this.cerca ? List.of(() -> this.recoger(n)) : List.of());
		}
		return v;
	}

	// --- En Bedrock, con el mismo reparto que una tienda ------------------------------------------------------------

	/** La tumba en la ficha y, en el estante, lo que guarda. Lo que no se puede deshacer se pregunta aparte. */
	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil || this.pregunta != null) {
			return null;
		}
		ServerPlayer j = this.jugador;
		List<Integer> llenos = this.llenos();
		Container dentro = this.tumba.asInventory();
		int cuantos = llenos.size(), experiencia = this.tumba.getXp();
		List<Component> que = new ArrayList<>();
		List<Aspecto.Toque> toques = new ArrayList<>();
		if (this.cerca) {
			que.add(linea("&7Toca un objeto para llevártelo o recógelos todos: cada uno vuelve a su sitio."));
			toques.add(new Aspecto.Toque(Aspecto.Papel.ORO, "Recoger todo", this::recogerTodo));
			if (this.ofrece(Pregunta.ABRIR)) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.AZUL, "Dejar que otros la abran", () -> this.cambiar(Pregunta.ABRIR)));
			} else if (this.ofrece(Pregunta.SOLTAR)) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.ROJO, "Soltar los objetos", () -> this.cambiar(Pregunta.SOLTAR)));
			}
		} else {
			que.add(linea("&fCoordenadas: &e" + coordenadas(this.tumba)));
			que.add(linea("&7Sigue la brújula y, cuando llegues, toca la tumba para recoger tus objetos."));
			if (this.ofrece(Pregunta.VIAJAR)) {
				boolean paga = Parcelas.cuenta(j.getUUID()).monedas >= ViajeTumba.PRECIO;
				toques.add(new Aspecto.Toque(paga ? Aspecto.Papel.ORO : Aspecto.Papel.GRIS, paga ? Compras.rotulo("Viajar", ViajeTumba.PRECIO) : Compras.leFaltan(j, ViajeTumba.PRECIO), this::viajar));
			}
			if (this.ofrece(Pregunta.ABRIR)) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.AZUL, "Abrir a todos", () -> this.cambiar(Pregunta.ABRIR)));
			}
			if (this.ofrece(Pregunta.ELIMINAR)) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.ROJO, "Eliminar", () -> this.cambiar(Pregunta.ELIMINAR)));
			}
		}
		if (experiencia > 0) {
			que.add(linea("&7Experiencia guardada: &a" + experiencia));
		}
		String guarda = cuantos == 1 ? "1 objeto" : cuantos + " objetos";
		if (!this.cerca) {
			que.add(linea("&7Guarda &f" + guarda));
		}
		Aspecto l = Aspecto.taquilla(j, "tumba", this.nombre(), frase).entrada(this.cerca ? guarda : donde(j, this.tumba), "ui/calvos/boton/tumba", que, toques).sinNada("No queda nada dentro", "ui/calvos/boton/tumba");
		for (int n : llenos) {
			ItemStack i = dentro.getItem(n);
			String de = Personales.intransferible(j, i);
			if (de != null) {
				l.articulo('x', "Ajeno", Aspecto.cuantos(j, i), Formularios.imagen(j, i), List.of(linea("&cIntransferible: es de &f" + de), linea("&7Volverá a su propietario cuando reclame la tumba.")),
					this.cerca && Mochila.es(i) && i.has(DataComponents.CONTAINER) ? List.of(new Aspecto.Toque(Aspecto.Papel.ORO, "Llevarme lo que contiene", () -> this.recoger(n))) : toques, false);
			} else if (this.cerca) {
				l.objeto(i, () -> this.recoger(n));
			} else {
				List<Component> lleva = new ArrayList<>(FichaTactil.detalles(j, i));
				lleva.add(linea("&7Está dentro de la tumba."));
				l.articulo('i', "", Aspecto.cuantos(j, i), Formularios.imagen(j, i), lleva, toques, false);
			}
		}
		return l;
	}

	/** Ya ha dicho que sí. */
	private void decidido(Pregunta q) {
		String pega = q == Pregunta.VIAJAR ? ViajeTumba.impide(this.jugador, this.tumba) : null;
		if (pega != null) {
			this.contestar(pega);
			return;
		}
		this.pregunta = q;
		this.confirmar();
	}

	/** Deja en el suelo lo que hay en ese hueco de su inventario, como con la tecla de soltar. */
	private void hacerSitio(int n) {
		this.jugador.inventoryMenu.clicked(n < 9 ? InventoryMenu.USE_ROW_SLOT_START + n : n, 1, ContainerInput.THROW, this.jugador);
		this.refrescar();
	}

	/** Antes de preguntar: lo que impide salir se dice sin dar otro paso. */
	private void viajar() {
		String pega = ViajeTumba.impide(this.jugador, this.tumba);
		if (pega == null) {
			this.cambiar(Pregunta.VIAJAR);
		} else {
			this.contestar(pega);
		}
	}

	private void guardados(List<Integer> sueltos, Container dentro, boolean seCoge) {
		for (int i = 0; i < POR_PAGINA && this.pagina * POR_PAGINA + i < sueltos.size(); i++) {
			this.poner(PRIMERO + i, sueltos.get(this.pagina * POR_PAGINA + i), dentro, seCoge);
		}
	}

	private void poner(int hueco, int n, Container dentro, boolean seCoge) {
		ItemStack i = dentro.getItem(n).copy();
		String de = Personales.intransferible(this.jugador, i);
		if (de != null) {
			i = this.vetado(i, de);
			this.grises.add(hueco);
		}
		this.getContainer().setItem(hueco, i);
		if (seCoge) {
			this.acciones.put(hueco, x -> this.recoger(n));
		}
	}

	/** Lo personal de otro: con los gráficos del servidor, su dibujo en gris; sin ellos, un cristal gris con su nombre. */
	private ItemStack vetado(ItemStack i, String de) {
		boolean llena = Mochila.es(i) && i.has(DataComponents.CONTAINER);
		ItemStack v = this.dibujado && Mochila.es(i) ? icono(Items.LEATHER, "") : this.dibujado || this.tactil ? i : icono(Items.STAINED_GLASS_PANE.pick(DyeColor.LIGHT_GRAY), "");
		v.set(DataComponents.CUSTOM_NAME, Component.empty().withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)).append(i.getHoverName().copy().withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY))));
		List<Component> l = new ArrayList<>();
		l.add(linea("&cIntransferible: es de &f" + de));
		l.add(linea("&7Volverá a su propietario cuando reclame la tumba"));
		if (llena && this.cerca) {
			l.add(linea("&eHaz clic para llevarte lo que contiene"));
		}
		v.set(DataComponents.LORE, new ItemLore(l));
		v.remove(DataComponents.ENCHANTMENTS);
		v.remove(DataComponents.ATTRIBUTE_MODIFIERS);
		v.remove(DataComponents.CONTAINER);
		if (this.dibujado) {
			// Un arma con aspecto se ve como la corriente: el aspecto no es del arma.
			String modelo = Mochila.es(i) ? Mochila.aspecto(i).modelo() : Armeria.vale(i) > 0 ? Personales.clave(i) : i.get(DataComponents.ITEM_MODEL).getPath();
			if (GRISES.computeIfAbsent(modelo, k -> MenuTumba.class.getResource("/assets/" + CalvosCraft.ID + "/items/gris/" + k + ".json") != null)) {
				v.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "gris/" + modelo));
			}
		}
		return v;
	}

	private void vestir(int[] puesto, Container dentro, boolean seCoge) {
		for (int i = 0; i < puesto.length; i++) {
			if (puesto[i] >= 0) {
				this.poner(PUESTO + i, puesto[i], dentro, seCoge);
			}
		}
	}

	private void lista(int hueco, String titulo, List<ItemStack> cosas) {
		if (!cosas.isEmpty()) {
			ItemStack i = icono(Items.CHEST, "&e" + titulo);
			i.set(DataComponents.LORE, new ItemLore(cosas.stream().<Component>map(c -> Texto.de("&f").append(c.getHoverName()).append(c.getCount() > 1 ? " ×" + c.getCount() : "")).toList()));
			this.getContainer().setItem(hueco, i);
		}
	}

	private void preguntar() {
		int pie = this.pie();
		double y = this.altoPie();
		boolean abrir = this.pregunta == Pregunta.ABRIR, eliminar = this.pregunta == Pregunta.ELIMINAR, viajar = this.pregunta == Pregunta.VIAJAR;
		if (!this.dibujado) {
			this.getContainer().setItem(22, abrir
				? icono(Items.IRON_DOOR, "&c¿Seguro que quieres abrirla a todos?", "&7Cualquier jugador podrá abrir tu tumba", "&7y recoger sus objetos.", "&cNo se puede deshacer.")
				: eliminar ? icono(Items.TNT, "&c¿Seguro que quieres eliminarla?", "&7Tus objetos caen al suelo junto a ella.", "&7Cualquiera podrá recogerlos", "&7y desaparecen a los 5 minutos.")
				: viajar ? icono(Items.ENDER_PEARL, "&f¿Viajar hasta tu tumba?", "&7Apareces junto a ella", "&7y pagas ¤" + ViajeTumba.PRECIO + ".")
				: icono(Items.HOPPER, "&c¿Seguro que quieres soltar los objetos?", "&7La tumba se rompe y los objetos caen a su lado.", "&7Cualquiera podrá recogerlos", "&7y desaparecen a los 5 minutos."));
		}
		if (viajar) {
			// Aquí el «No» va a la izquierda: es donde estaba el botón que se acaba de pulsar.
			this.boton(pie, 5, 1, icono(Items.SHIELD, "&fNo, quedarme aquí"), x -> this.cambiar(null), 5, y, 91, 14.6);
			this.boton(pie + 5, 4, 1, icono(Items.ENDER_PEARL, "&a" + Compras.rotulo("Sí, viajar", ViajeTumba.PRECIO)), x -> this.confirmar(), 98.6, y, 72.4, 14.6);
			return;
		}
		this.boton(pie, 4, 1, icono(Items.BARRIER, abrir ? "&cSí, dejar que la abran" : eliminar ? "&cSí, eliminarla" : "&cSí, soltar los objetos"), x -> this.confirmar(), 5, y, 73.4, 14.6);
		this.boton(pie + 4, 5, 1, icono(Items.SHIELD, abrir ? "&fNo, mantenerla protegida" : eliminar ? "&fNo, conservarla" : "&fNo, conservarlos"), x -> this.cambiar(null), 81.4, y, 89.6, 14.6);
	}

	@Override
	protected int primero() {
		int pie = this.pie();
		return this.pregunta == Pregunta.VIAJAR ? pie + 2 : this.pregunta != null ? pie + 6 : this.cerca ? this.ofrece(Pregunta.ABRIR) || this.ofrece(Pregunta.SOLTAR) ? pie + 2 : pie + 4 : -1;
	}

	private void pasar(int paso) {
		this.pagina = Math.floorMod(this.pagina + paso, this.paginas());
		this.refrescar();
	}

	private void cambiar(Pregunta p) {
		this.pregunta = p;
		this.refrescar();
	}

	private void refrescar() {
		this.contestar(estado(this.jugador, this.tumba));
	}

	private void confirmar() {
		Pregunta p = this.pregunta;
		this.pregunta = null;
		if (this.tumba.isRemoved() || this.cerca && !this.puede()) {
			this.cerrar();
		} else if (!this.ofrece(p)) {
			this.refrescar();
		} else if (p == Pregunta.ABRIR) {
			this.tumba.disableProtection();
			this.refrescar();
		} else if (p == Pregunta.VIAJAR) {
			this.cerrar();
			ViajeTumba.salir(this.jugador, this.tumba);
		} else {
			this.cerrar();
			this.tumba.destroyGrave(CalvosCraft.servidor(), this.jugador);
		}
	}

	/** Un objeto, al inventario; lo que no quepa se queda. */
	private void recoger(int n) {
		Container dentro = this.tumba.asInventory();
		if (!this.puede() || n >= dentro.getContainerSize()) {
			this.cerrar();
			return;
		}
		ItemStack i = dentro.getItem(n);
		int antes = i.getCount();
		Object contenia = i.get(DataComponents.CONTAINER);
		if (Personales.seQueda(this.jugador, i)) {
			dentro.setChanged();
			String de = Personales.intransferible(this.jugador, i);
			if (de == null) {
				this.trasRecoger(true, false); // Una suya que ya había recuperado en la tienda.
			} else {
				this.contestar(contenia == null ? "Es intransferible: volverá a " + de : Objects.equals(contenia, i.get(DataComponents.CONTAINER)) ? Compras.LLENO : "Te llevas lo que contenía");
			}
			return;
		}
		this.jugador.getInventory().add(i);
		dentro.setChanged();
		this.trasRecoger(i.getCount() < antes, false);
	}

	private void recogerTodo() {
		if (!this.puede()) {
			this.cerrar();
			return;
		}
		int antes = this.llenos().size();
		this.tumba.quickEquip(this.jugador);
		if (!this.tumba.isRemoved() && !this.llenos().isEmpty()) {
			// La brújula ocupa el sitio de algo que llevaba: deja su hueco y vuelve si queda alguno.
			ItemStack brujula = MuertesSeguidas.quitarBrujula(this.jugador);
			if (!brujula.isEmpty()) {
				this.tumba.quickEquip(this.jugador);
				this.jugador.getInventory().add(brujula);
			}
		}
		this.trasRecoger(this.tumba.isRemoved() || this.llenos().size() < antes, true);
	}

	private void trasRecoger(boolean algo, boolean todo) {
		// Vacía, desaparece y suelta la experiencia.
		if (this.tumba.isRemoved() || this.tumba.tryBreak(CalvosCraft.servidor(), this.jugador)) {
			this.cerrar();
			return;
		}
		this.tumba.updateDisplay();
		int quedan = this.llenos().size();
		if (this.llenos().stream().allMatch(n -> Personales.intransferible(this.jugador, this.tumba.asInventory().getItem(n)) != null)) {
			this.contestar("Lo que queda es intransferible");
			return;
		}
		String resto = quedan == 1 ? "ueda 1 objeto" : "uedan " + quedan + " objetos";
		this.contestar(!algo ? Compras.LLENO : todo ? "Falta espacio: q" + resto : "Q" + resto + " dentro");
	}

	/** Cambia sola al pasar el tiempo o si otro se lleva algo. */
	@Override
	public void broadcastChanges() {
		if (this.jugador.containerMenu == this && this.jugador.tickCount % 10 == 0) {
			if (this.tumba.isRemoved() || this.cerca && !this.tumba.canTakeFrom(this.jugador)) {
				this.jugador.closeContainer();
				return;
			}
			if (this.pregunta == null && (!this.puesta.equals(this.firma()) || this.llenos().size() != this.cuantos)) {
				this.refrescar();
				return;
			}
		}
		super.broadcastChanges();
	}

	/** Lo que hace que haya que volver a dibujarlo. */
	private String firma() {
		return estado(this.jugador, this.tumba);
	}

	@Override
	protected Component titulo(String frase) {
		this.puesta = this.firma();
		if (!this.dibujado) {
			return this.tactil ? Texto.de(this.nombre()) : Texto.de("&0" + this.nombre() + (this.pregunta == null ? " &8· " + estado(this.jugador, this.tumba) : ""));
		}
		String estado = estado(this.jugador, this.tumba), nombre = this.nombre();
		MutableComponent t = Component.empty().append(LAMINA.pieza(arte(this.cerca ? "fondo" : "fondo_lejos")));
		if (frase.equals(estado)) {
			double sitio = 168 - LAMINA.ancho(estado, 7);
			if (LETRERO + LAMINA.ancho(nombre, 11) > sitio - 4) {
				// Con un nombre largo sobra decir que es una tumba: ya se ve.
				nombre = this.tumba.getProfile().name();
			}
			boolean cabe = LETRERO + LAMINA.ancho(nombre, 11) <= sitio - 4;
			t.append(LAMINA.escribir(cabe ? "tumba_nombre" : "tumba_frase", cabe ? 11 : 7, LETRERO, nombre, CLARO)).append(LAMINA.escribir("tumba_frase", 7, sitio, estado, this.tumba.isProtected() ? SALUDO : AVISO));
		} else {
			t.append(LAMINA.escribir("tumba_frase", 7, LETRERO, frase, CLARO));
		}
		t.append(LAMINA.pieza(arte("huecos")));
		for (int i = 0; i < CUERPO.size(); i++) {
			if ((this.vacios >> i & 1) == 1) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("vacios").get(i).getAsString()));
			}
		}
		for (int hueco : this.grises) {
			t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("grises").get(hueco / 9).getAsString(), 7 + 18 * (hueco % 9), 18, VELO));
		}
		if (this.pregunta != null) {
			return t.append(LAMINA.pieza(arte((this.cerca ? "pregunta_" : "lejos_") + this.pregunta.name().toLowerCase(Locale.ROOT))));
		}
		int experiencia = this.tumba.getXp();
		if (this.paginas() > 1) {
			t.append(LAMINA.pieza(arte("flechas")));
		} else if (experiencia > 0) {
			t.append(LAMINA.escribir("tumba_experiencia", 7.4, 61, experiencia > 9999 ? experiencia / 1000 + "k" : String.valueOf(experiencia), VERDE));
		}
		if (this.cerca) {
			return t.append(LAMINA.pieza(arte(this.ofrece(Pregunta.ABRIR) ? "recoger_abrir" : this.ofrece(Pregunta.SOLTAR) ? "recoger_soltar" : "recoger")));
		}
		String donde = donde(this.jugador, this.tumba);
		boolean cabe = LAMINA.ancho(donde, 15) <= CABE;
		t.append(LAMINA.pieza(arte("lugar"))).append(LAMINA.escribir(cabe ? "tumba_lejos" : "tumba_mundo", cabe ? 15 : 11, JUNTO, donde, CLARO))
			.append(LAMINA.escribir("tumba_coordenadas", 9, JUNTO, coordenadas(this.tumba), SUAVE));
		return t.append(this.ofrece(Pregunta.ELIMINAR) ? LAMINA.pieza(arte((this.ofrece(Pregunta.ABRIR) ? "lejos_viajar_abrir" : "lejos_viajar_eliminar") + (this.vuelve() ? "_volver" : ""))) : this.pieSalir());
	}

	@Override
	protected int tono() {
		return Titulos.color("tumba");
	}

	@Override
	protected void soltar() {
		this.pregunta = null;
	}

	@Override
	protected String alVolver() {
		return estado(this.jugador, this.tumba);
	}

	private static String arte(String clave) {
		return LAMINA.datos.get(clave).getAsString();
	}

	@Override
	protected void decir(String frase) {
		if (!frase.isEmpty() && !frase.equals(estado(this.jugador, this.tumba))) {
			this.jugador.sendSystemMessage(Texto.aviso("&f" + frase + "."));
		}
	}

	@Override
	protected boolean inventario() {
		return this.cerca;
	}

	/** Junto a ella se puede hacer sitio en el inventario sin cerrar. */
	@Override
	protected boolean libre(int hueco, ContainerInput tipo) {
		return this.cerca && hueco >= HUECOS && (tipo == ContainerInput.PICKUP || tipo == ContainerInput.SWAP || tipo == ContainerInput.THROW);
	}

	@Override
	public boolean stillValid(Player quien) {
		return super.stillValid(quien) && !this.tumba.isRemoved() && (!this.cerca || junto(this.jugador, this.tumba));
	}
}
