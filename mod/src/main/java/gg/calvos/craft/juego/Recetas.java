package gg.calvos.craft.juego;

import com.google.gson.JsonParser;
import eu.pb4.polydex.api.v1.recipe.PageBuilder;
import eu.pb4.polydex.api.v1.recipe.PolydexCategory;
import eu.pb4.polydex.api.v1.recipe.PolydexEntry;
import eu.pb4.polydex.api.v1.recipe.PolydexIngredient;
import eu.pb4.polydex.api.v1.recipe.PolydexPage;
import eu.pb4.polydex.api.v1.recipe.PolydexPageUtils;
import eu.pb4.polydex.api.v1.recipe.PolydexStack;
import eu.pb4.polymer.core.api.item.PolymerCreativeModeTabUtils;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

/** Las recetas de Polydex, para enseñarlas en ventanas nuestras: la de entrada, la lista y la de cada objeto ({@link MenuRecetas}). En Bedrock, {@link RecetasBedrock}. */
final class Recetas {
	static final String TITULO = "Recetas", FIGURA = "recetas";
	/** Lo que se puede fabricar ya, y lo primero que se enseña a quien no puede fabricar nada. */
	static final String AHORA = "ahora", PRIMERO = "madera";

	/** @param llano el nombre sin tildes ni mayúsculas */
	record Objeto(PolydexEntry entrada, ItemStack icono, String nombre, String llano) {
	}

	enum Tema {
		CONSTRUCCION("Construcción", "Bloques, escaleras y vallas", "bricks", "concurso"),
		MUEBLES("Muebles", "Decoración para tu casa", "red_bed", "cama"),
		EQUIPO("Herramientas y combate", "Armas, armaduras y útiles", "iron_pickaxe", "armeria"),
		COMIDA("Comida y bebida", "Platos, postres y bebidas", "pumpkin_pie", "mercado"),
		MAQUINAS("Redstone y transporte", "Mecanismos, raíles y barcas", "redstone", "viaje"),
		MATERIALES("Materiales", "Lingotes, tintes y otros", "iron_ingot", "salvaje");

		final String nombre, ayuda, icono, foto;

		Tema(String nombre, String ayuda, String icono, String foto) {
			this.nombre = nombre;
			this.ayuda = ayuda;
			this.icono = icono;
			this.foto = foto;
		}
	}

	/** Una casilla de la receta: lo que se enseña y lo demás que también vale. */
	record Casilla(int columna, int fila, ItemStack ver, List<ItemStack> valen) {
		boolean vale(ItemStack i) {
			return this.valen.stream().anyMatch(v -> v.is(i.getItem()) && (v.getComponentsPatch().isEmpty() || ItemStack.isSameItemSameComponents(v, i)));
		}
	}

	/** @param mesa si va en la cuadrícula de la mesa de trabajo, donde importa el sitio de cada cosa */
	record Receta(boolean mesa, List<Casilla> casillas, List<ItemStack> salen, ItemStack donde, List<String> notas) {
		/** El de su objeto: el del icono de Polydex es más largo. */
		String sitio(ServerPlayer j) {
			return nombre(j, new ItemStack(this.donde.getItem()));
		}
	}

	/** Un material, sumadas todas sus casillas. */
	record Material(ItemStack ver, String nombre, boolean otros, int pide, int tiene) {
		boolean basta() {
			return this.tiene >= this.pide;
		}
	}

	private Recetas() {
	}

	/** Ese nombre en medio de una frase: «tablones de roble», pero «TNT». */
	static String enFrase(String nombre) {
		return nombre.length() > 1 && Character.isLowerCase(nombre.charAt(1)) ? Character.toLowerCase(nombre.charAt(0)) + nombre.substring(1) : nombre;
	}

	static String nombre(ServerPlayer j, ItemStack i) {
		return Formularios.sinColor(Formularios.texto(j, i.getHoverName())).strip();
	}

	/** Los textos de Minecraft en español, que un servidor no trae: los descarga Polydex al arrancar. */
	private static Map<String, String> deMinecraft = Map.of();

	static String deMinecraft(String clave) {
		if (deMinecraft.isEmpty() && PolydexPageUtils.isReady()) {
			try {
				Map<String, String> m = new HashMap<>();
				JsonParser.parseString(Files.readString(FabricLoader.getInstance().getGameDir().resolve(".polydex/vanilla_translations/es_es.json"))).getAsJsonObject().entrySet().forEach(e -> m.put(e.getKey(), e.getValue().getAsString()));
				deMinecraft = m;
			} catch (IOException | RuntimeException e) {
				deMinecraft = Map.of("", "");
				CalvosCraft.LOG.warn("Las recetas se buscarán por su nombre en inglés: no están los textos de Minecraft en español", e);
			}
		}
		return deMinecraft.get(clave);
	}

	/** Lo último que se ha calculado para un jugador: recorrerlas todas es lento y casi siempre sale lo mismo. */
	private record Leido(List<Objeto> lista, int hasta) {
		static List<Objeto> de(Map<ServerPlayer, Leido> donde, ServerPlayer j, int dura, Function<ServerPlayer, List<Objeto>> calcula) {
			int ahora = CalvosCraft.servidor().getTickCount();
			Leido l = donde.get(j);
			if (l == null || ahora > l.hasta) {
				l = new Leido(calcula.apply(j), ahora + dura);
				donde.put(j, l);
			}
			return l.lista;
		}
	}

	private static final Map<ServerPlayer, Leido> OBJETOS = new WeakHashMap<>(), POSIBLES = new WeakHashMap<>(), GRATIS = new WeakHashMap<>();

	/** Todo lo que tiene receta y puede ver ese jugador, en el orden de Polydex. */
	static List<Objeto> objetos(ServerPlayer j) {
		return PolydexPageUtils.isReady() ? Leido.de(OBJETOS, j, 60 * 20, Recetas::leerObjetos) : List.of();
	}

	private static List<Objeto> leerObjetos(ServerPlayer j) {
		List<Objeto> l = new ArrayList<>();
		for (PolydexEntry e : PolydexPageUtils.getAllEntries(true)) {
			if (e.getVisiblePagesSize(j) > 0 && !BuiltInRegistries.ITEM.getKey(e.stack().toItemStack(j).getItem()).getNamespace().equals("universal_graves")) {
				l.add(objeto(j, e));
			}
		}
		return l;
	}

	static Objeto objeto(ServerPlayer j, PolydexEntry e) {
		String nombre = Formularios.sinColor(Formularios.texto(j, e.stack().getName())).strip();
		return new Objeto(e, e.stack().toItemStack(j), nombre, Ordenes.llana(nombre));
	}

	/** Lo de los mods, que no sale en el inventario del modo creativo, y los muebles de Minecraft: lo que se coge gratis en él ({@link MenuMuebles}). Ninguno tiene su entrada de Polydex. */
	static List<Objeto> gratis(ServerPlayer j) {
		return Leido.de(GRATIS, j, 60 * 20, Recetas::leerGratis);
	}

	private static List<Objeto> leerGratis(ServerPlayer j) {
		Set<ItemStack> van = ItemStackLinkedSet.createTypeAndComponentsSet();
		for (CreativeModeTab t : PolymerCreativeModeTabUtils.getCreativeModeTabs(j)) {
			if (!PolymerCreativeModeTabUtils.getId(t).getNamespace().equals(CalvosCraft.ID)) { // Los nuestros van aparte: Muestrario.
				PolymerCreativeModeTabUtils.getContentsFor(j, t).main().forEach(i -> van.add(i.copyWithCount(1)));
			}
		}
		objetos(j).stream().map(Objeto::icono).filter(i -> tema(i) == Tema.MUEBLES).forEach(i -> van.add(i.copyWithCount(1)));
		return van.stream().map(i -> suelto(j, i)).toList();
	}

	static Objeto suelto(ServerPlayer j, ItemStack i) {
		String nombre = nombre(j, i);
		return new Objeto(null, i, nombre, Ordenes.llana(nombre));
	}

	/** Lo que lleva esas letras en el nombre; delante, lo que más se parece. */
	static List<Objeto> buscar(ServerPlayer j, String que) {
		return buscar(objetos(j), que);
	}

	static List<Objeto> buscar(List<Objeto> l, String que) {
		String busca = Ordenes.llana(que.strip());
		return l.stream().filter(o -> o.llano.contains(busca))
			.sorted(Comparator.comparing((Objeto o) -> !o.llano.equals(busca)).thenComparing(o -> !o.llano.startsWith(busca)).thenComparing(o -> o.llano.length())).toList();
	}

	/** Lo que no se come del mod de cocina. */
	private static final Pattern DE_CASA = Pattern.compile("cabinet|sign|stove|cooking_pot|skillet|cutting_board|basket|tatami|rug|safety_net|straw_bed|rope");

	static Tema tema(ItemStack i) {
		Identifier id = BuiltInRegistries.ITEM.getKey(i.getItem());
		String mod = id.getNamespace(), n = id.getPath();
		if (mod.equals("farmersdelight") && n.endsWith("knife")) {
			return Tema.EQUIPO;
		}
		if (mod.equals("farmersdelight") && DE_CASA.matcher(n).find() || n.endsWith("_cushion")) {
			return Tema.MUEBLES;
		}
		if (i.has(DataComponents.FOOD) || i.has(DataComponents.POTION_CONTENTS) || mod.contains("brewery") || mod.contains("farmersdelight") || n.equals("cake")) {
			return Tema.COMIDA;
		}
		if (i.has(DataComponents.TOOL) || i.has(DataComponents.WEAPON) || i.has(DataComponents.EQUIPPABLE) && !(i.getItem() instanceof BlockItem) || i.has(DataComponents.MAX_DAMAGE)
			|| n.endsWith("arrow") || n.equals("compass") || n.equals("clock") || n.equals("spyglass") || n.equals("lead") || n.equals("bucket")) {
			return Tema.EQUIPO;
		}
		if (!mod.equals("minecraft")) {
			return i.getItem() instanceof BlockItem || !mod.equals("universal_graves") ? Tema.MUEBLES : Tema.MATERIALES;
		}
		if (n.contains("redstone") && !n.equals("redstone_block") || n.endsWith("rail") || n.endsWith("minecart") || n.endsWith("_boat") || n.endsWith("_raft") || n.contains("piston") || n.equals("lever")
			|| n.endsWith("button") || n.endsWith("pressure_plate") || List.of("repeater", "comparator", "observer", "dropper", "dispenser", "hopper", "crafter", "target", "daylight_detector", "tripwire_hook", "tnt", "note_block").contains(n)) {
			return Tema.MAQUINAS;
		}
		if (n.endsWith("_bed") || n.endsWith("carpet") || n.endsWith("banner") || n.endsWith("candle") || n.endsWith("lantern") || n.endsWith("sign") || n.endsWith("shelf") || n.contains("pot") && !n.contains("potato")
			|| List.of("painting", "item_frame", "glow_item_frame", "armor_stand", "bookshelf", "chest", "ender_chest", "barrel", "jukebox", "end_crystal", "torch", "campfire", "soul_campfire", "candle").contains(n)) {
			return Tema.MUEBLES;
		}
		return i.getItem() instanceof BlockItem && !n.endsWith("seeds") ? Tema.CONSTRUCCION : Tema.MATERIALES;
	}

	// --- Leer una página ---------------------------------------------------------------------------------

	/** Apunta lo que Polydex pondría en su cofre: así vale para las recetas de cualquier mod. */
	private static final class Hoja implements PageBuilder {
		private record Trozo(int x, int y, List<ItemStack> valen) {
		}

		private final ServerPlayer j;
		private final ContextMap contexto;
		private final List<Trozo> entra = new ArrayList<>(), sale = new ArrayList<>();
		private final List<String> notas = new ArrayList<>();
		/** Si la página enseña dónde se fabrica, eso. */
		private ItemStack mesa = ItemStack.EMPTY;

		Hoja(ServerPlayer j) {
			this.j = j;
			this.contexto = SlotDisplayContext.fromLevel(j.level());
		}

		private static List<ItemStack> llenos(Collection<ItemStack> l) {
			return l.stream().filter(i -> !i.isEmpty()).toList();
		}

		private void entra(int x, int y, Collection<ItemStack> que) {
			this.entra.add(new Trozo(x, y, llenos(que)));
		}

		private void sale(int x, int y, Collection<ItemStack> que) {
			if (!llenos(que).isEmpty()) {
				this.sale.add(new Trozo(x, y, llenos(que)));
			}
		}

		@Override
		public void set(int x, int y, ItemStack que) {
			this.mesa = que;
		}

		@Override
		public void set(int x, int y, ItemStack... que) {
		}

		@Override
		public void set(int x, int y, SlotDisplay que) {
		}

		/** Los letreros: el tiempo de cocción, la experiencia… */
		@Override
		public void set(int x, int y, GuiElementBuilder que) {
			String t = nombre(this.j, que.asStack());
			if (!t.isEmpty()) {
				this.notas.add(t);
			}
		}

		@Override
		public void setOutput(int x, int y, ItemStack... que) {
			this.sale(x, y, Arrays.asList(que));
		}

		@Override
		public void setOutput(int x, int y, PolydexStack<?>... que) {
			this.sale(x, y, Arrays.stream(que).map(i -> i.toItemStack(this.j)).toList());
		}

		@Override
		public void setOutput(int x, int y, SlotDisplay que) {
			this.sale(x, y, que.resolveForStacks(this.contexto));
		}

		@Override
		public void setIngredient(int x, int y, ItemStack... que) {
			this.entra(x, y, Arrays.asList(que));
		}

		@Override
		public void setIngredient(int x, int y, Ingredient que) {
			this.setIngredient(x, y, que.display());
		}

		@Override
		public void setIngredient(int x, int y, Optional<Ingredient> que) {
			if (que.isPresent()) {
				this.setIngredient(x, y, que.get());
			} else {
				this.setEmpty(x, y);
			}
		}

		@Override
		public void setIngredient(int x, int y, SlotDisplay que) {
			this.entra(x, y, que.resolveForStacks(this.contexto));
		}

		@Override
		public void setIngredient(int x, int y, PolydexIngredient<?> que) {
			this.entra(x, y, que.asStacks().stream().map(i -> {
				ItemStack uno = i.toItemStack(this.j).copy();
				if (que.amount() > 0) {
					uno.setCount((int) Math.min(que.amount(), uno.getMaxStackSize()));
				}
				return uno;
			}).toList());
		}

		@Override
		public void setIngredient(int x, int y, PolydexIngredient<?> que, Consumer<GuiElementBuilder> retoque) {
			this.setIngredient(x, y, que);
		}

		@Override
		public void setEmpty(int x, int y) {
			this.entra(x, y, List.of());
		}

		@Override
		public boolean hasTextures() {
			return true;
		}
	}

	/** Las de ese objeto, sin repetir: algunos mods ponen la misma en una página por cada objeto de su grupo. */
	static List<Receta> leer(ServerPlayer j, PolydexEntry e) {
		Map<String, Receta> l = new LinkedHashMap<>();
		for (PolydexPage p : e.getVisiblePages(j)) {
			try {
				Receta r = leer(j, e, p);
				if (!r.salen.isEmpty() || !r.casillas.isEmpty()) {
					l.putIfAbsent(r.donde.getItem() + "" + r.casillas.stream().map(c -> c.columna + "," + c.fila + c.valen).toList() + r.salen, r);
				}
			} catch (RuntimeException x) {
				CalvosCraft.LOG.warn("No se puede leer la receta {}", p.identifier(), x);
			}
		}
		// Delante, las que se pueden hacer ya.
		return l.values().stream().sorted(Comparator.comparing(r -> !materiales(j, r).stream().allMatch(Material::basta))).toList();
	}

	private static Receta leer(ServerPlayer j, PolydexEntry e, PolydexPage p) {
		Hoja h = new Hoja(j);
		try {
			p.createPage(e, j, h);
		} catch (NullPointerException x) {
			// La olla falla con los platos que no piden recipiente: lo demás ya está apuntado.
			CalvosCraft.LOG.debug("Receta a medias: {}", p.identifier(), x);
		}
		if (h.sale.isEmpty()) {
			h.sale(0, 0, List.of(e.stack().toItemStack(j)));
		}
		boolean mesa = h.entra.size() == 9;
		int x0 = h.entra.stream().mapToInt(Hoja.Trozo::x).min().orElse(0), y0 = h.entra.stream().mapToInt(Hoja.Trozo::y).min().orElse(0);
		List<Hoja.Trozo> con = h.entra.stream().filter(t -> !t.valen.isEmpty()).limit(9).toList();
		List<Casilla> casillas = new ArrayList<>();
		for (int i = 0; i < con.size(); i++) {
			Hoja.Trozo t = con.get(i);
			int sitio = mesa ? Math.min(2, t.y - y0) * 3 + Math.min(2, t.x - x0) : con.size() == 1 ? 4 : i; // Fuera de la mesa de trabajo, el sitio no importa.
			// Si valen varias cosas, se enseña la que más tenga encima.
			ItemStack ver = t.valen.stream().max(Comparator.comparingInt(v -> cuantos(j, List.of(v)))).orElseThrow();
			casillas.add(new Casilla(sitio % 3, sitio / 3, ver, t.valen));
		}
		List<ItemStack> salen = new ArrayList<>();
		for (Hoja.Trozo t : h.sale) {
			// La olla enseña el plato dentro y servido: con uno basta.
			if (salen.size() < 3 && salen.stream().noneMatch(i -> ItemStack.isSameItemSameComponents(i, t.valen.getFirst()))) {
				salen.add(t.valen.getFirst());
			}
		}
		ItemStack donde = p.typeIcon(e, j);
		if (!h.mesa.isEmpty() && donde.getItem() instanceof BlockItem && p.identifier().equals(BuiltInRegistries.ITEM.getKey(donde.getItem()))) {
			donde = new ItemStack(h.mesa.getItem()); // La carpintería pone de icono el propio mueble.
		}
		return new Receta(mesa, casillas, salen, donde, h.notas);
	}

	private static int cuantos(ServerPlayer j, List<ItemStack> valen) {
		Casilla c = new Casilla(0, 0, ItemStack.EMPTY, valen);
		int n = 0;
		for (int i = 0; i < j.getInventory().getContainerSize(); i++) {
			ItemStack suyo = j.getInventory().getItem(i);
			n += !suyo.isEmpty() && c.vale(suyo) ? suyo.getCount() : 0;
		}
		return n;
	}

	static List<Material> materiales(ServerPlayer j, Receta r) {
		Map<List<Item>, List<Casilla>> juntos = new LinkedHashMap<>();
		for (Casilla c : r.casillas) {
			juntos.computeIfAbsent(c.valen.stream().map(ItemStack::getItem).toList(), k -> new ArrayList<>()).add(c);
		}
		return juntos.values().stream().map(l -> {
			Casilla c = l.getFirst();
			return new Material(c.ver, nombre(j, c.ver), c.valen.stream().map(ItemStack::getItem).distinct().count() > 1, l.stream().mapToInt(k -> k.ver.getCount()).sum(), cuantos(j, c.valen));
		}).toList();
	}

	/** Lo que puede hacer en la mesa de trabajo con lo que lleva encima. Solo se leen enteras las recetas de las que tiene algo de todo: leerlas todas detendría el servidor medio segundo. */
	private static List<Objeto> puede(ServerPlayer j) {
		List<PolydexStack<ItemStack>> lleva = new ArrayList<>();
		for (int i = 0; i < j.getInventory().getContainerSize(); i++) {
			ItemStack suyo = j.getInventory().getItem(i);
			if (!suyo.isEmpty() && lleva.stream().noneMatch(l -> ItemStack.isSameItemSameComponents(l.getBacking(), suyo))) {
				lleva.add(PolydexStack.of(suyo));
			}
		}
		return lleva.isEmpty() ? List.of() : objetos(j).stream().filter(
			o -> o.entrada.getVisiblePages(j).stream().anyMatch(p -> p.categories().contains(PolydexCategory.CRAFTING) && p.ingredients().stream().allMatch(i -> i.isEmpty() || lleva.stream().anyMatch(l -> i.matches(l, false))))
				&& leer(j, o.entrada).stream().anyMatch(r -> r.mesa && !r.casillas.isEmpty() && materiales(j, r).stream().allMatch(Material::basta))
		).toList();
	}

	// --- La ventana de entrada ---------------------------------------------------------------------------

	static void abrir(ServerPlayer j) {
		if (VentanaDeMenu.usa(j)) {
			MenuRecetas.entera(j, de(j, AHORA).isEmpty() ? PRIMERO : AHORA);
			return;
		}
		portada(j, "&fDescubre cómo se fabrica cualquier objeto del servidor.");
	}

	private static void portada(ServerPlayer j, String frase) {
		List<ActionButton> l = new ArrayList<>();
		l.add(Ventanas.principal(Ventanas.boton("spyglass", "&lBuscar", null, 155, Ventanas.plantilla("recetas $(objeto)"))));
		l.add(Ventanas.boton("crafting_table", "&fPuedo fabricar ahora", "&7Con los materiales que llevas encima", 155, Ventanas.orden("/recetas tema ahora")));
		if (RecetasBedrock.usa(j)) {
			l.add(Ventanas.boton("bookshelf", "&fTodos los objetos", "&7La lista completa, por páginas", 155, Ventanas.orden("/recetas todas")));
		}
		for (Tema t : Tema.values()) {
			l.add(Ventanas.boton(t.icono + ";fondo=" + t.foto, "&f" + t.nombre, "&7" + t.ayuda, 155, Ventanas.orden("/recetas tema " + t.name().toLowerCase(Locale.ROOT))));
		}
		Ventanas.abrir(j, TITULO, true, DialogAction.CLOSE, List.of(Ventanas.texto(frase)), List.of(Ventanas.campo("objeto", "Nombre del objeto", 40)), l, Ventanas.boton("Cerrar", null, 100, null), 2);
	}

	/** Los apartados de un tema, cada uno con su foto. */
	private static void apartados(ServerPlayer j, Tema t) {
		List<ActionButton> l = CatalogoRecetas.de(t).stream().map(a -> Ventanas.boton(a.icono + (t == Tema.MUEBLES ? ";fondo=" + a.foto() : ""), "&f" + a.nombre, "&7" + a.ayuda, 155, Ventanas.orden("/recetas tema " + a.name().toLowerCase(Locale.ROOT)))).toList();
		Ventanas.abrir(j, TITULO, true, DialogAction.CLOSE, List.of(Ventanas.texto("&f" + t.nombre + ". Elige un apartado.")), List.of(), l, Ventanas.boton("Volver", null, 100, Ventanas.orden("/recetas")), 2);
	}

	static void escrito(ServerPlayer j, String que) {
		if (Ordenes.llana(que.strip()).isEmpty()) {
			abrir(j);
			return;
		}
		if (VentanaDeMenu.usa(j)) {
			MenuRecetas.buscada(j, que);
			return;
		}
		List<Objeto> l = buscar(j, que);
		if (l.isEmpty()) {
			String frase = "&fNo hay ninguna receta con «" + Escritura.limpio(que.strip()) + "». Prueba con una palabra más corta.";
			if (RecetasBedrock.usa(j)) {
				RecetasBedrock.otra(j, frase);
				return;
			}
			portada(j, frase);
		} else if (l.size() == 1) {
			MenuRecetas.ver(j, l.getFirst());
		} else {
			MenuRecetas.lista(j, "«" + Escritura.limpio(que.strip()) + "»", l);
		}
	}

	static void todas(ServerPlayer j) {
		MenuRecetas.lista(j, "Objetos", objetos(j));
	}

	static Tema tema(String cual) {
		return Arrays.stream(Tema.values()).filter(t -> t.name().equalsIgnoreCase(cual)).findFirst().orElse(null);
	}

	static CatalogoRecetas.Apartado apartado(String cual) {
		return Arrays.stream(CatalogoRecetas.Apartado.values()).filter(a -> a.name().equalsIgnoreCase(cual)).findFirst().orElse(null);
	}

	/** Los de un tema, los de un apartado o, con «ahora», los que puede fabricar con lo que lleva. */
	static List<Objeto> de(ServerPlayer j, String cual) {
		if (cual.equals(AHORA)) {
			return Leido.de(POSIBLES, j, 2 * 20, Recetas::puede);
		}
		CatalogoRecetas.Apartado a = apartado(cual);
		Tema t = tema(cual);
		return a != null ? CatalogoRecetas.suyos(a, objetos(j)) : t == null ? List.of() : objetos(j).stream().filter(o -> tema(o.icono) == t).toList();
	}

	static void tema(ServerPlayer j, String cual) {
		if (VentanaDeMenu.usa(j)) {
			MenuRecetas.entera(j, cual);
			return;
		}
		if (cual.equals("ahora")) {
			List<Objeto> l = de(j, AHORA);
			if (l.isEmpty()) {
				portada(j, "&fCon lo que llevas encima no puedes fabricar nada. Consigue madera y vuelve a consultarlo.");
			} else {
				MenuRecetas.lista(j, "Puedes fabricar", l);
			}
			return;
		}
		CatalogoRecetas.Apartado a = apartado(cual);
		if (a != null) {
			MenuRecetas.lista(j, a.nombre, de(j, cual), a.foto());
			return;
		}
		Tema t = tema(cual);
		if (t == null) {
			abrir(j);
		} else if (CatalogoRecetas.de(t).isEmpty()) {
			MenuRecetas.lista(j, t.nombre, de(j, cual));
		} else {
			apartados(j, t);
		}
	}
}
