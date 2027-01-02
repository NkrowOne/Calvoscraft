package gg.calvos.craft.cliente;

import gg.calvos.craft.mixin.jei.RecipeTransferErrorMissingSlotsAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.common.Internal;
import mezz.jei.common.gui.JeiTooltip;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.common.transfer.RecipeTransferUtil;
import mezz.jei.common.util.ImmutableRect2i;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Las recetas de JEI y su lista de objetos, con el marco, los márgenes, las casillas y la flecha de las demás ventanas (Recipiente).
 * JEI busca las recetas y responde al ratón; aquí se decide dónde va cada cosa y cómo se ve. Llega a través de los mixins de mixin/jei, así que sin JEI esta clase no se carga.
 *
 * Las medidas que comparte con JEI van en puntos de la interfaz del juego; las de dibujar, en unidades del pintor, que son medios puntos.
 */
public final class Recetario {
	/** El aire por dentro del marco, lo que separa dos tarjetas y lo que mide una receta de la mesa con su borde. */
	private static final int MARGEN = 8, ENTRE = 6, NORMAL = 62;
	/** El ancho de la ventana, el de lo que va a la derecha de cada receta, como poco, y el alto de los botones. */
	private static final int ANCHO = 214, LADO = 62, BOTON = 16;
	/** La franja de debajo de la cabecera, lo que ocupa en ella cada clase de receta y lo que ocupan las flechas si no caben todas. */
	private static final int FRANJA = 24, CLASE = 24, HOJAS = 54;
	/** Lo mínimo que se separa del borde de arriba de la pantalla. */
	private static final int TECHO = 12;

	/** El nombre, la figura y el color de cada clase de receta: los de la ventana en la que se hace, y cómo se dice dónde. Los nombres de JEI no caben en la cabecera. */
	private record Clase(String nombre, String figura, Tinte tinte, String donde) {
	}

	private static final Clase OTRA = new Clase(null, null, Tinte.AZUL, "Se hace en");
	private static final Map<String, Clase> CLASES = Map.ofEntries(
		Map.entry("crafting", new Clase("Fabricación", "mesa", Tinte.ACERO, "Se fabrica en")), Map.entry("stonecutting", new Clase("Cortapiedras", "cortapiedras", Tinte.ACERO, "Se corta en")), Map.entry("smithing", new Clase("Mesa de herrería", "herreria", Tinte.ACERO, "Se mejora en")),
		Map.entry("anvil", new Clase("Yunque", "yunque", Tinte.ACERO, "Se repara en")), Map.entry("grindstone", new Clase("Afiladora", "afiladora", Tinte.ACERO, "Se repara en")),
		Map.entry("smelting", new Clase("Horno", "horno", Tinte.BRONCE, "Se funde en")), Map.entry("blasting", new Clase("Alto horno", "alto_horno", Tinte.BRONCE, "Se funde en")), Map.entry("smoking", new Clase("Ahumador", "ahumador", Tinte.BRONCE, "Se cocina en")), Map.entry("campfire_cooking", new Clase("Fogata", "fogata", Tinte.BRONCE, "Se cocina en")),
		Map.entry("smelting_fuel", new Clase("Combustible", "combustible", Tinte.BRONCE, "Se quema en")), Map.entry("blasting_fuel", new Clase("Combustible", "combustible", Tinte.BRONCE, "Se quema en")), Map.entry("smoking_fuel", new Clase("Combustible", "combustible", Tinte.BRONCE, "Se quema en")),
		Map.entry("brewing", new Clase("Pociones", "pociones", Tinte.MORADO, "Se elabora en")), Map.entry("compostable", new Clase("Compostador", "compostador", Tinte.CAMPO, "Se composta en"))
	);

	private static Clase clase = OTRA;
	/** Dónde está la ventana, el ancho que queda para las tarjetas, cuántas caben a lo ancho, según los ajustes, y cuántas recetas hay a la vista. */
	private static ImmutableRect2i marco = ImmutableRect2i.EMPTY;
	private static int cabe, tope = 2;
	/** Cuántas clases de receta hay a la vista en la franja (0 si solo hay una: no hay nada que elegir), si no caben todas y dónde está el ratón. */
	private static int clases, ratonX, ratonY;
	private static boolean hojas;
	/** Mientras se dibuja la ventana: lo demás (la lista, el buscador) va siempre en azul. */
	private static boolean dentro;
	private static final Map<String, Boolean> SUYAS = new HashMap<>();

	private Recetario() {
	}

	// ---- Cuándo ----

	/** Si esa pieza es la de JEI o la nuestra, y no la de un paquete de recursos que haya puesto el jugador. */
	private static boolean deSerie(String pieza) {
		return SUYAS.computeIfAbsent(pieza, q -> Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath("jei", "textures/gui/sprites/" + q + ".png")).filter(x -> !x.sourcePackId().startsWith("file/")).isPresent());
	}

	/** Si la ventana de recetas lleva nuestro marco. */
	public static boolean activo() {
		return deSerie("gui_background_v2");
	}

	/** Si la lista de objetos, con su buscador, está a la vista. */
	public static boolean conLista() {
		return activo() && Internal.getClientToggleState().isOverlayEnabled();
	}

	static void olvidar() {
		SUYAS.clear();
	}

	/** El nombre del botón y las teclas de JEI, que no se ven en ningún otro sitio. */
	static Component ayuda(String nombre) {
		IInternalKeyMappings teclas = Internal.getKeyMappings();
		List<Component> l = new ArrayList<>();
		if (!teclas.getShowRecipe().isUnbound()) {
			l.add(Component.literal("\n").append(teclas.getShowRecipe().getTranslatedKeyMessage().copy().withStyle(ChatFormatting.GOLD)).append(": cómo se hace"));
		}
		if (!teclas.getShowUses().isUnbound()) {
			l.add(Component.literal("\n").append(teclas.getShowUses().getTranslatedKeyMessage().copy().withStyle(ChatFormatting.GOLD)).append(": para qué sirve"));
		}
		MutableComponent t = Component.literal(nombre);
		if (!l.isEmpty()) {
			MutableComponent a = Component.literal("\nCon el ratón sobre un objeto:").withStyle(ChatFormatting.GRAY);
			l.forEach(a::append);
			t.append(a);
		}
		return t;
	}

	/** Las recetas de una mesa (Estacion.recetas). */
	static void abrir(String mesa) {
		Internal.getJeiRuntime().getGuiRuntime().getRecipesGui().showTypes(List.of(switch (mesa) {
			case "yunque" -> RecipeTypes.ANVIL;
			case "herreria" -> RecipeTypes.SMITHING;
			case "afiladora" -> RecipeTypes.GRINDSTONE;
			case "cortapiedras" -> RecipeTypes.STONECUTTING;
			case "pociones" -> RecipeTypes.BREWING;
			default -> RecipeTypes.CRAFTING;
		}));
	}

	// ---- El reparto ----

	/** Dónde va la ventana: con dos recetas de la mesa queda centrada, y de una clase a otra no se mueve. */
	public static ImmutableRect2i sitio(ImmutableRect2i suyo, int ancho, int alto) {
		int w = Math.max(suyo.width(), Math.min(ANCHO, ancho - 24)), suelo = suyo.y() + suyo.height(), filas = Math.max(1, (suelo - TECHO - alto(0, NORMAL)) / (NORMAL + ENTRE));
		int y = Math.max(TECHO, (alto - alto(filas, NORMAL)) / 2);
		return new ImmutableRect2i((ancho - w) / 2, y, w, suelo - y);
	}

	private static int alto(int filas, int receta) {
		return Recipiente.CABECERA + FRANJA + 2 * MARGEN + filas * (receta + ENTRE) - ENTRE;
	}

	/** Donde van las tarjetas. @param barra lo que ocupa la de desplazamiento, si la hay */
	public static ImmutableRect2i dentro(ImmutableRect2i area, int barra) {
		return new ImmutableRect2i(area.x() + MARGEN, area.y() + Recipiente.CABECERA + FRANJA + MARGEN, Math.max(0, area.width() - 2 * MARGEN - barra), Math.max(0, area.height() - Recipiente.CABECERA - FRANJA - 2 * MARGEN));
	}

	/** Antes de repartir las recetas de una clase. */
	public static void empezar(IRecipeCategory<?> cual, ImmutableRect2i tarjetas) {
		Identifier q = cual.getRecipeType().getUid();
		clase = q.getNamespace().equals("minecraft") ? CLASES.getOrDefault(q.getPath(), OTRA) : OTRA;
		cabe = tarjetas.width();
	}

	/** Lo que mide una tarjeta, con lo que va a la derecha de la receta; 0 si no cabe y los botones se quedan donde los pone JEI. */
	public static int tarjeta(int receta) {
		if (!activo() || receta + LADO > cabe) {
			return 0;
		}
		int n = Math.clamp((cabe + ENTRE) / (receta + LADO + ENTRE), 1, tope);
		return (cabe - (n - 1) * ENTRE) / n;
	}

	public static int filas(int alto, int receta) {
		return Math.max(1, (alto + ENTRE) / (receta + ENTRE));
	}

	public static int columnas(int ancho, int receta, int maximo) {
		tope = maximo;
		return Math.clamp((ancho + ENTRE) / (receta + ENTRE), 1, maximo);
	}

	/** El sitio de cada receta: desde arriba y con la misma separación, haya las que haya. */
	public static ImmutableRect2i sitio(int cual, int columnas, ImmutableRect2i tarjetas, int alto, int ancho) {
		int columna = (tarjetas.width() - (columnas - 1) * ENTRE) / columnas;
		return new ImmutableRect2i(tarjetas.x() + cual % columnas * (columna + ENTRE) + Math.max(0, columna - ancho) / 2, tarjetas.y() + cual / columnas * (alto + ENTRE), ancho, alto);
	}

	/**
	 * La ventana, con el alto de lo que lleva.
	 * @param filas las de una página llena si hay varias páginas: así no cambia de tamaño al pasarlas
	 */
	public static ImmutableRect2i medir(ImmutableRect2i ideal, int pantalla, int ancho, int alto, int filas) {
		int w = Math.max(ideal.width(), ancho + 2 * MARGEN);
		return marco = new ImmutableRect2i((pantalla - w) / 2, ideal.y(), w, Math.min(ideal.height(), alto(Math.max(1, filas), alto)));
	}

	/** Dónde tiene que colocar JEI las clases de receta: en la franja. Él las sube 21 puntos y las mete 2 por cada lado. */
	public static ImmutableRect2i clases(int cuantas) {
		int w = marco.width() - 2 * MARGEN;
		hojas = cuantas * CLASE > w;
		return new ImmutableRect2i(marco.x() + MARGEN - 2, marco.y() + Recipiente.CABECERA + 21, w + 4 - (hojas ? HOJAS + 4 : 0), CLASE);
	}

	/** Las flechas para ver las demás, si no caben todas. */
	public static ImmutableRect2i hojas() {
		return hojas ? new ImmutableRect2i(marco.x() + marco.width() - MARGEN - HOJAS, marco.y() + Recipiente.CABECERA + (FRANJA - 16) / 2, HOJAS, 16) : ImmutableRect2i.EMPTY;
	}

	public static void aLaVista(int cuantas) {
		clases = cuantas;
	}

	public static void raton(int x, int y) {
		ratonX = x;
		ratonY = y;
	}

	/** Los botones de la cabecera, de derecha a izquierda: 0, volver; 1, página siguiente; 2, página anterior. */
	public static ImmutableRect2i boton(int cual) {
		int x = marco.x() + marco.width() - MARGEN - Recipiente.ANCHO_RECETAS, y = marco.y() + (Recipiente.CABECERA - BOTON) / 2;
		return switch (cual) {
			case 0 -> new ImmutableRect2i(x, y, Recipiente.ANCHO_RECETAS, BOTON);
			case 1 -> new ImmutableRect2i(x - 4 - 14, y, 14, BOTON);
			default -> new ImmutableRect2i(x - 4 - 14 - PAGINA - 14, y, 14, BOTON);
		};
	}

	private static final int PAGINA = 26;
	/** El de los datos de una receta en assets/jei/gui/colors.json. */
	private static final int DATOS = 0xFFC2D0EC;

	/** Donde se lee el nombre: al pulsarlo, JEI enseña todas las recetas de esa clase. */
	public static ImmutableRect2i titulo(boolean paginas) {
		int fin = boton(paginas ? 2 : 0).x() - 4;
		return new ImmutableRect2i(marco.x() + MARGEN, marco.y() + 2, Math.max(0, fin - marco.x() - MARGEN), Recipiente.CABECERA - 4);
	}

	// ---- La ventana ----

	public static void dentro(boolean si) {
		dentro = si;
	}

	private static Tinte color() {
		return clase.tinte;
	}

	private static Tinte tinte() {
		return dentro ? color() : Tinte.AZUL;
	}

	/** La experiencia, el tiempo, los pasos…, con la letra de la ventana de cada clase: en assets/jei/gui/colors.json solo cabe un color. */
	public static int letra(int color) {
		return color == DATOS && activo() ? tinte().rotulo : color;
	}

	/** El marco y la cabecera. @param pagina «1/3», o null si solo hay una */
	public static void pintar(GuiGraphicsExtractor g, IRecipeCategory<?> cual, List<IFocus<?>> busca, String pagina) {
		Pintor p = Pintor.enPuntos(g);
		Tinte t = color();
		float x = 2 * marco.x(), y = 2 * marco.y(), w = 2 * marco.width(), h = 2 * marco.height(), d = 2 * Recipiente.CABECERA;
		Recipiente.marco(p, t, t.cuerpo, t.cuerpo2, x, y, w, h);
		p.caja(x, y + d, w, 2 * FRANJA, 0, ARGB.color(120, t.pie2));
		p.caja(x, y + d + 2 * FRANJA - 1, w, 1, 0, ARGB.color(120, t.filo));
		int lado = 44;
		float fx = x + 2 * MARGEN - 2, fy = y + (d - lado) / 2, letras = fx + lado + 9, hasta = 2 * boton(pagina == null ? 0 : 2).x() - 8;
		String deQue = clase.nombre == null ? cual.getTitle().getString() : clase.nombre, nombre = busca.isEmpty() ? deQue : nombre(busca.getFirst().getTypedValue());
		String frase = busca.isEmpty() ? "Todas las recetas" : busca.getFirst().getRole() == RecipeIngredientRole.OUTPUT ? "Cómo se hace" : "Para qué sirve";
		if (!busca.isEmpty() && p.mide("gruesa_13", frase + " · " + deQue) <= hasta - letras) {
			frase += " · " + deQue;
		}
		// Con páginas, sus botones ocupan el sitio del paisaje y el número no se leería encima.
		Recipiente.cabecera(p, t, x, y, w, d, pagina != null ? x + w : Recipiente.fin(p, nombre, frase, letras, hasta));
		p.imagenDe("escena/brillo", fx - lado / 2F, y + d / 2 - lado, lado * 2, ARGB.color(70, t.barra));
		if (clase.figura == null) {
			p.figura("recetas", fx, fy, lado);
		} else {
			p.imagenDe("recipiente/figura/" + clase.figura, fx, fy, lado, 0xFFFFFFFF);
		}
		Recipiente.rotulos(p, t, nombre, frase, letras, y, d, hasta);
		if (pagina != null) {
			ImmutableRect2i antes = boton(2);
			p.centrado("gruesa_13", pagina, 2 * (antes.x() + antes.width()) + PAGINA, y + d / 2 + 4.5F, 2 * PAGINA - 4, Recipiente.BLANCO);
		}
		p.fin();
	}

	private static <T> String nombre(ITypedIngredient<T> cual) {
		return Internal.getJeiRuntime().getIngredientManager().getIngredientHelper(cual.getType()).getDisplayName(cual.getIngredient());
	}

	/** «Se fabrica en…», en la franja: con los nombres si solo hay una clase de receta; si hay varias, a la derecha de ellas. Cada mueble se puede pulsar para ver su receta. */
	public static void muebles(GuiGraphicsExtractor g, List<IRecipeSlotDrawable> cuales) {
		Pintor p = Pintor.enPuntos(g);
		Tinte t = color();
		int y = marco.y() + Recipiente.CABECERA + (FRANJA - 18) / 2, n = cuales.size();
		float izquierda = marco.x() + MARGEN, derecha = izquierda + marco.width() - 2 * MARGEN, letra = p.mide("gruesa_13", clase.donde) / 2 + 5, libre = derecha - izquierda - (clases == 0 ? 0 : clases * CLASE + 8);
		List<String> nombres = new ArrayList<>();
		float todo = letra;
		for (IRecipeSlotDrawable m : cuales) {
			String nombre = m.getDisplayedIngredient().map(Recetario::nombre).orElse("");
			nombres.add(nombre);
			todo += 18 + 4 + p.mide("gruesa_13", nombre) / 2 + 8;
		}
		boolean conNombre = clases == 0 && todo - 8 <= libre, conLetra = conNombre || letra + 18 * n <= libre;
		int caben = hojas ? 0 : conNombre ? n : Math.clamp((int) (libre - (conLetra ? letra : 0)) / 18, 0, n);
		float x = clases == 0 ? izquierda : derecha - 18 * caben - (conLetra ? letra : 0);
		if (conLetra && caben > 0) {
			p.texto("gruesa_13", clase.donde, 2 * x + 1, 2 * y + 22.5F, t.rotulo);
			x += letra;
		} else if (clases > 0 && caben > 0) {
			// Sin sitio para las palabras, una línea los separa de las clases de receta.
			p.caja(2 * x - 9, 2 * y + 3, 1.5F, 30, .7F, ARGB.color(150, t.filo));
		}
		for (int i = 0; i < n; i++) {
			if (i >= caben) {
				cuales.get(i).setPosition(-3000, -3000);
				continue;
			}
			int a = Math.round(x);
			Recipiente.casilla(p, 2 * a, 2 * y, t.casilla, ARGB.color(Recipiente.FILO, t.contorno));
			cuales.get(i).setPosition(a + 1, y + 1);
			x = a + 18;
			if (conNombre) {
				x += 4 + p.texto("gruesa_13", nombres.get(i), 2 * x + 8, 2 * y + 22.5F, Recipiente.BLANCO) / 2 + 8;
			}
		}
		p.fin();
	}

	public static void botonVolver(GuiGraphicsExtractor g, boolean encima) {
		ImmutableRect2i b = boton(0);
		Pintor p = Pintor.enPuntos(g);
		Recipiente.boton(p, "volver", 2 * b.x(), 2 * b.y(), 2 * b.width(), 2 * b.height(), color(), encima);
		p.fin();
	}

	// ---- Cada receta ----

	/** Lo que se ve debajo de una receta. @param w lo que mide la tarjeta, con el nombre del resultado a la derecha; si solo es la receta, sin nombre */
	public static void tarjeta(GuiGraphicsExtractor g, IRecipeLayoutDrawable<?> receta, int x, int y, int w, int h, boolean entera, boolean botones, boolean encima) {
		Tinte t = color();
		Pintor p = Pintor.enPuntos(g);
		float a = 2 * x, b = 2 * y, c = 2 * w, d = 2 * h;
		p.caja(a, b + 2, c, d, 10, 0x38000000);
		p.caja(a, b, c, d, 10, ARGB.srgbLerp(.50F, t.cuerpo, t.carta), ARGB.srgbLerp(.62F, t.cuerpo2, t.carta), false);
		p.caja(a + 10, b + 1, c - 20, 1, 0, 0x22FFFFFF);
		p.borde(a, b, c, d, 10, 1, encima ? ARGB.color(210, t.contorno) : ARGB.color(96, t.contorno));
		if (entera) {
			String nombre = resultado(receta);
			float izquierda = a + 2 * receta.getRectWithBorder().getWidth() + 4, cabe = a + c - 12 - izquierda - (botones ? 0 : 2 * BOTON + 6);
			int lineas = Math.max(1, (int) ((d - 16 - (botones ? 2 * BOTON + 4 : 0)) / 15));
			List<String> trozos = p.partir("gruesa_13", nombre, cabe, Math.min(3, lineas)), nota = enDosPorDos(receta) ? p.partir("gruesa_13", "También en tu inventario", cabe, 3) : List.of();
			if (trozos.size() + nota.size() > lineas || nota.size() > 2) {
				nota = List.of();
			}
			float alto = (trozos.size() + nota.size()) * 15, base = botones ? b + 21 : b + (d - alto) / 2 + 11.5F;
			for (String s : trozos) {
				p.texto("gruesa_13", s, izquierda, base, Recipiente.BLANCO);
				base += 15;
			}
			for (String s : nota) {
				p.texto("gruesa_13", s, izquierda, base + 1, t.rotulo);
				base += 15;
			}
		}
		p.fin();
	}

	/** Si cabe en la cuadrícula de 2×2 del inventario: JEI solo enseña la mesa de trabajo. */
	private static boolean enDosPorDos(IRecipeLayoutDrawable<?> receta) {
		if (!deLaMesa(receta)) {
			return false;
		}
		List<IRecipeSlotView> piden = receta.getRecipeSlotsView().getSlotViews(RecipeIngredientRole.INPUT);
		return IntStream.range(0, piden.size()).allMatch(i -> i % 3 < 2 && i < 6 || piden.get(i).isEmpty());
	}

	private static boolean deLaMesa(IRecipeLayoutDrawable<?> receta) {
		return receta.getRecipeCategory().getRecipeType().equals(RecipeTypes.CRAFTING);
	}

	// ---- Lo que falta ----

	/** Los ingredientes que faltan en la receta que se está dibujando. */
	private static Collection<IRecipeSlotView> faltan = List.of();

	public static void faltan(Collection<IRecipeSlotView> cuales) {
		faltan = cuales;
	}

	public static boolean falta(IRecipeSlotView cual) {
		return faltan.stream().anyMatch(v -> v == cual);
	}

	/**
	 * Los ingredientes que no llevas. JEI lo sabe si la receta se hace en la mesa que está abierta; las de la mesa de trabajo se miran también desde el inventario o un cofre,
	 * para saber si se pueden hacer antes de ir hasta ella.
	 */
	public static Collection<IRecipeSlotView> losQueFaltan(IRecipeLayoutDrawable<?> receta, IRecipeTransferError pega) {
		Player yo = Minecraft.getInstance().player;
		if (pega instanceof RecipeTransferErrorMissingSlotsAccessor q) {
			return q.calvoscraft$cuales();
		}
		if (yo == null || pega == null || pega.getType().allowsTransfer || !deLaMesa(receta)) {
			return List.of();
		}
		Map<Slot, ItemStack> hay = new HashMap<>();
		Stream.concat(yo.inventoryMenu.slots.stream().filter(s -> s.index > 0 && s.index < 5 || s.index > 8 && s.index < 45), yo.containerMenu instanceof AbstractCraftingMenu m && m != yo.inventoryMenu ? m.getInputGridSlots().stream() : Stream.empty())
			.filter(Slot::hasItem).forEach(s -> hay.put(s, s.getItem()));
		List<IRecipeSlotView> piden = receta.getRecipeSlotsView().getSlotViews(RecipeIngredientRole.INPUT);
		return RecipeTransferUtil.getRecipeTransferOperations(Internal.getJeiRuntime().getJeiHelpers().getStackHelper(), hay, piden, Collections.nCopies(piden.size(), yo.inventoryMenu.slots.get(1))).missingItems;
	}

	/** La casilla de un ingrediente que falta, en rojo y detrás de él: así se sigue viendo qué es. Las medidas son las de JEI. */
	public static void rojo(GuiGraphicsExtractor g, int x, int y) {
		Pintor p = Pintor.enPuntos(g);
		Recipiente.falta(p, 2 * x - 2, 2 * y - 2);
		p.fin();
	}

	public static void signo(GuiGraphicsExtractor g, int x, int y) {
		Pintor p = Pintor.enPuntos(g);
		Recipiente.signoFalta(p, 2 * x - 2, 2 * y - 2);
		p.fin();
	}

	/** «8 × Pepita de hierro», una línea por ingrediente. */
	private static void nombres(Collection<IRecipeSlotView> cuales, ITooltipBuilder texto) {
		Map<String, Integer> cuantos = new LinkedHashMap<>();
		for (IRecipeSlotView v : cuales) {
			v.getDisplayedIngredient().ifPresent(q -> {
				boolean otros = v.getDisplayedIngredients().map(Recetario::nombre).distinct().limit(2).count() > 1;
				cuantos.merge(nombre(q) + (otros ? " o similar" : ""), q.getItemStack().map(ItemStack::getCount).orElse(1), Integer::sum);
			});
		}
		texto.add(Component.literal(cuales.size() == 1 ? "Te falta:" : "Te faltan:"));
		cuantos.forEach((que, n) -> texto.add(Component.literal(n + " × " + que).withColor(Recipiente.FALTA_LETRA & 0xFFFFFF)));
	}

	/** El nombre de lo que se consigue; si la receta no da nada (un combustible), el de lo que se gasta. */
	private static String resultado(IRecipeLayoutDrawable<?> receta) {
		for (RecipeIngredientRole r : List.of(RecipeIngredientRole.OUTPUT, RecipeIngredientRole.INPUT)) {
			for (IRecipeSlotView s : receta.getRecipeSlotsView().getSlotViews(r)) {
				var hay = s.getDisplayedIngredient();
				if (hay.isPresent()) {
					return nombre(hay.get());
				}
			}
		}
		return "";
	}

	/** El sitio de los botones de una tarjeta: 0, colocar; 1, guardar; los demás, sobre ese. */
	public static ImmutableRect2i boton(int cual, int x, int y, int w, int h, int receta, boolean colocar) {
		int fin = x + w - 6, abajo = y + h - 6 - BOTON, izquierda = x + receta + 2;
		if (!colocar) {
			// Sin el de colocar, guardar va arriba a la derecha, o en el centro si la tarjeta es baja.
			return new ImmutableRect2i(fin - BOTON, Math.max(y + (Math.min(h, 28) - BOTON) / 2, abajo) - (cual - 1) * (BOTON + 2), BOTON, BOTON);
		}
		return cual == 0 ? new ImmutableRect2i(izquierda, abajo, fin - BOTON - 3 - izquierda, BOTON) : new ImmutableRect2i(fin - BOTON, abajo - (cual - 1) * (BOTON + 2), BOTON, BOTON);
	}

	/** «Colocar» lleva los ingredientes a la mesa; si no se puede, dice por qué. */
	public static void colocar(GuiGraphicsExtractor g, ImmutableRect2i b, IRecipeTransferError pega, boolean encima) {
		Pintor p = Pintor.enPuntos(g);
		Tinte t = color();
		float x = 2 * b.x(), y = 2 * b.y(), w = 2 * b.width(), h = 2 * b.height();
		if (pega == null || pega.getType().allowsTransfer) {
			VentanaPropia.dorado(p, x, y, w, h, encima ? 1 : 0, 0);
			p.centrado("gruesa_13", "Colocar", x + w / 2, y + h / 2 + 3, w - 10, 0xFF3A2405);
		} else {
			p.caja(x, y, w, h - 1, 8, ARGB.color(120, t.pie2));
			p.borde(x, y, w, h - 1, 8, 1, ARGB.color(90, t.contorno));
			p.centrado("gruesa_13", motivo(pega), x + w / 2, y + h / 2 + 3.5F, w - 8, pega.getMissingCountHint() > 0 ? 0xFFFFB4A4 : t.rotulo);
		}
		p.fin();
	}

	private static String motivo(IRecipeTransferError pega) {
		int faltan = pega.getMissingCountHint();
		if (faltan > 0) {
			return faltan == 1 ? "Falta 1" : "Faltan " + faltan;
		}
		JeiTooltip texto = new JeiTooltip();
		pega.getTooltip(texto);
		for (Component c : texto.getLegacyComponents()) {
			if (c.getContents() instanceof TranslatableContents q) {
				if (q.getKey().endsWith("too.large.player.inventory")) {
					return "Usa la mesa";
				}
				if (q.getKey().endsWith("inventory.full")) {
					return "Sin espacio";
				}
			}
		}
		return "No se puede";
	}

	/** Lo que se lee con el ratón encima de «Colocar». El de JEI ocupaba media ventana y tapaba el propio botón. */
	public static void consejo(IRecipeLayoutDrawable<?> receta, IRecipeTransferError pega, ITooltipBuilder texto) {
		if (pega == null || pega.getType().allowsTransfer) {
			texto.add(Component.literal("Coloca los ingredientes"));
			texto.add(Component.literal("Con Mayús, para fabricar varios").withStyle(ChatFormatting.GRAY));
			return;
		}
		Collection<IRecipeSlotView> faltan = losQueFaltan(receta, pega);
		if (pega.getMissingCountHint() == 0) {
			pega.getTooltip(texto);
		}
		if (!faltan.isEmpty()) {
			nombres(faltan, texto);
		}
	}

	// ---- Las piezas sueltas ----

	/** Las que se estiran: paneles, botones y pestañas de los lados. @return si ya se ha dibujado la nuestra */
	public static boolean pieza(GuiGraphicsExtractor g, String cual, int x, int y, int w, int h) {
		if (w <= 0 || h <= 0) {
			return true;
		}
		if (!deSerie(cual)) {
			return false;
		}
		Tinte t = tinte();
		float a = 2 * x, b = 2 * y, c = 2 * w, d = 2 * h;
		switch (cual) {
			// Las dibuja la ventana, y lo que JEI saca por los lados va dentro de ella.
			case "gui_background_v2", "single_recipe_background_v2" -> {
				return dentro;
			}
			case "catalyst_tab_v2", "recipe_options_tab_v2", "recipe_catalyst_slot_background_v2" -> {
				return dentro && activo();
			}
			case "button_enabled_v2", "button_highlight_v2", "button_pressed_v2", "button_pressed_highlight_v2" -> {
				Pintor p = Pintor.enPuntos(g);
				boolean pulsado = cual.startsWith("button_pressed");
				VentanaPropia.macizo(p, a, b, c, d, pulsado ? t.cabecera2 : t.boton, pulsado ? t.boton2 : t.boton2, pulsado ? Recipiente.ORO : t.filo, cual.contains("highlight") ? 1 : 0, 0);
				p.fin();
			}
			case "button_disabled_v2" -> {
				Pintor p = Pintor.enPuntos(g);
				p.caja(a, b, c, d - 1, 8, ARGB.color(110, t.pie2));
				p.borde(a, b, c, d - 1, 8, 1, ARGB.color(70, t.contorno));
				p.fin();
			}
			case "scrollbar_background_v2" -> {
				Pintor p = Pintor.enPuntos(g);
				p.caja(a, b, c, d, 8, ARGB.color(150, t.pie2));
				p.borde(a, b, c, d, 8, 1, ARGB.color(80, t.contorno));
				p.fin();
			}
			case "scrollbar_marker_v2" -> {
				Pintor p = Pintor.enPuntos(g);
				p.caja(a + 1, b + 1, c - 2, d - 2, 6, t.barra, t.barra2, false);
				p.fin();
			}
			case "ingredient_list_background_v2", "bookmark_list_background_v2" -> {
				Pintor p = Pintor.enPuntos(g);
				Recipiente.marco(p, t, t.pie, t.pie2, a + 2, b + 2, c - 4, d - 4);
				p.fin();
			}
			case "ingredient_list_slot_background_v2", "bookmark_list_slot_background_v2" -> {
				Pintor p = Pintor.enPuntos(g);
				p.caja(a, b, c, d, 8, ARGB.srgbLerp(.55F, t.pie, t.casilla));
				p.borde(a, b, c, d, 8, 1, ARGB.color(80, t.contorno));
				p.fin();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Las de tamaño fijo. Las medidas de fuera son lo que JEI tapa de cada lado para animarlas. */
	public static boolean dibujo(GuiGraphicsExtractor g, String cual, int x, int y, int w, int h, int arriba, int abajo, int izquierda, int derecha) {
		if (!deSerie(cual)) {
			return false;
		}
		Tinte t = tinte();
		float a = 2 * x, b = 2 * y, c = 2 * w, d = 2 * h;
		switch (cual) {
			case "slot" -> {
				Pintor p = Pintor.enPuntos(g);
				int s = Math.clamp(Math.round(2 * p.escala()), 2, 8);
				p.imagenDe("recipiente/casilla_" + s, a, b, 36, t.casilla);
				p.imagenDe("recipiente/filo_" + s, a, b, 36, ARGB.color(Recipiente.FILO, t.contorno));
				p.fin();
			}
			case "output_slot" -> {
				Pintor p = Pintor.enPuntos(g);
				Recipiente.resultado(p, t, a + c / 2, b + d / 2, 48, true);
				p.fin();
			}
			case "recipe_arrow", "recipe_arrow_filled" -> {
				Pintor p = Pintor.enPuntos(g);
				boolean llena = cual.endsWith("filled");
				if (llena) {
					p.recortar(a + 2 * izquierda, b + 2 * arriba, c - 2 * (izquierda + derecha), d - 2 * (arriba + abajo));
					p.imagenDe("recipiente/flecha", a, b + 1, 44, 29, Recipiente.ORO);
					p.sinRecortar();
				} else {
					Recipiente.flecha(p, t, a, b + 1, 44, 29, 0);
				}
				p.fin();
			}
			case "icons/flame", "icons/flame_empty" -> {
				Pintor p = Pintor.enPuntos(g);
				p.recortar(a + 2 * izquierda, b + 2 * arriba, c - 2 * (izquierda + derecha), d - 2 * (arriba + abajo));
				boolean viva = cual.endsWith("flame");
				p.imagenDe(viva ? "recipiente/llama" : "recipiente/llama_hueco", a, b, 28, viva ? 0xFFFFFFFF : ARGB.color(215, t.contorno));
				p.sinRecortar();
				p.fin();
			}
			case "recipe_plus_sign" -> {
				Pintor p = Pintor.enPuntos(g);
				p.imagenDe("recipiente/mas", a + 3, b + 3, 20, ARGB.color(225, t.contorno));
				p.fin();
			}
			case "icons/recipe_bookmark" -> {
				Pintor p = Pintor.enPuntos(g);
				p.imagenDe("recipiente/marca", a + c / 2 - 10, b + d / 2 - 10, 20, Recipiente.BLANCO);
				p.fin();
			}
			case "icons/arrow_next_v2", "icons/arrow_previous_v2" -> {
				Pintor p = Pintor.enPuntos(g);
				p.flecha(a + c / 2, b + d / 2, 9, cual.contains("next") ? 90 : 270, Recipiente.BLANCO);
				p.fin();
			}
			// El soporte para pociones, como en su ventana: del ingrediente baja un tubo a cada frasco y se llena de dorado.
			case "brewing_stand_background_v2" -> {
				Pintor p = Pintor.enPuntos(g);
				tubos(p, a, b + 1.5F, 0x50000000, 1);
				tubos(p, a, b, ARGB.color(225, t.contorno), 1);
				for (int[] q : FRASCOS) {
					Recipiente.casilla(p, a + 2 * q[0], b + 2 * q[1], t.casilla, ARGB.color(Recipiente.FILO, t.contorno));
				}
				// La casilla de lo que sale la dibuja JEI encima: aquí, su borde de oro.
				Recipiente.resultado(p, t, a + 2 * 89, b + 2 * 10, 48, true);
				p.fin();
			}
			case "brewing_stand_arrow" -> {
				Pintor p = Pintor.enPuntos(g);
				tubos(p, a - 86, b - 4, Recipiente.ORO, (h - arriba - abajo) / (float) h);
				p.fin();
			}
			case "brewing_stand_bubbles", "brewing_stand_blaze_heat" -> {
			}
			case "tab_selected", "tab_unselected" -> {
				if (!dentro || !activo()) {
					return false;
				}
				pestana(g, a, b, cual.equals("tab_selected"));
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Dónde pone JEI los tres frascos y el ingrediente, desde la esquina de su dibujo. */
	private static final int[][] FRASCOS = {{0, 35}, {23, 42}, {46, 35}, {23, 1}};

	/** @param parte cuánto ha bajado, de 0 a 1: primero hasta el cruce, después a los lados y al final a los frascos */
	private static void tubos(Pintor p, float x, float y, int color, float parte) {
		float baja = Math.clamp(parte / .35F, 0, 1), abre = Math.clamp((parte - .35F) / .4F, 0, 1), cae = Math.clamp((parte - .75F) / .25F, 0, 1);
		if (baja > 0) {
			p.caja(x + 61.5F, y + 38, 5, 18 * baja + 28 * Math.clamp((parte - .35F) / .65F, 0, 1), 2.4F, color);
		}
		if (abre > 0) {
			p.caja(x + 64 - 48.5F * abre, y + 51, 97 * abre, 5, 2.4F, color);
		}
		if (cae > 0) {
			p.caja(x + 15.5F, y + 52, 5, 18 * cae, 2.4F, color);
			p.caja(x + 107.5F, y + 52, 5, 18 * cae, 2.4F, color);
		}
	}

	private static void pestana(GuiGraphicsExtractor g, float x, float y, boolean elegida) {
		Pintor p = Pintor.enPuntos(g);
		Recipiente.pestana(p, color(), x, y, elegida, 2 * ratonX >= x && 2 * ratonX < x + 2 * CLASE && 2 * ratonY >= y && 2 * ratonY < y + 2 * FRANJA);
		p.fin();
	}

	// ---- La lista de objetos ----

	/** Lo que se le quita al borde de su panel por cada lado: así cabe una columna más. */
	public static final int MENOS_BORDE = 2;
	/** Dónde acaba el icono del chat de voz, en la esquina de abajo a la izquierda. */
	public static final int VOZ = 36;
	/** Lo que ocupa «100/146» entre las dos flechas de la página, y lo mínimo que mide cada una. */
	private static final int NUMERO = 33, FLECHA = 10;

	public static int flecha(int lado, int barra) {
		return Math.min(lado, Math.max(FLECHA, (barra - NUMERO) / 2));
	}

	/** La página de la lista, entre sus dos flechas. */
	public static void pagina(GuiGraphicsExtractor g, String cual, ImmutableRect2i antes, ImmutableRect2i despues) {
		Pintor p = Pintor.enPuntos(g);
		Tinte t = tinte();
		float x = 2 * (antes.x() + antes.width()) + 6, y = 2 * antes.y(), w = 2 * despues.x() - 6 - x, h = 2 * antes.height();
		// Cuando la lista es estrecha no cabe «1/46»: queda solo la página en la que está.
		String cabe = p.mide("gruesa_13", cual) <= w - 6 ? cual : cual.replaceAll("/.*", "");
		if (p.mide("gruesa_13", cabe) <= w - 4) {
			p.caja(x, y, w, h - 1, 8, ARGB.color(215, t.pie2));
			p.borde(x, y, w, h - 1, 8, 1, ARGB.color(110, t.contorno));
			p.centrado("gruesa_13", cabe, x + w / 2, y + h / 2 + 4, w, Recipiente.BLANCO);
		}
		p.fin();
	}

	/** El buscador: con su lupa y, mientras está vacío, lo que se puede escribir. */
	public static boolean buscador(GuiGraphicsExtractor g, ImmutableRect2i donde, boolean escribiendo, boolean vacio, boolean nada) {
		if (donde.isEmpty() || !deSerie("search_background_v2")) {
			return false;
		}
		Pintor p = Pintor.enPuntos(g);
		Tinte t = Tinte.AZUL;
		float x = 2 * donde.x(), y = 2 * donde.y(), w = 2 * donde.width() - 6, h = 2 * donde.height();
		Recipiente.buscador(p, t, x, y, w, h, escribiendo, nada);
		if (vacio && !escribiendo) {
			for (String pista : new String[]{"Buscar objeto…", "Buscar…"}) {
				if (p.mide("gruesa_13", pista) <= w - 45) {
					Recipiente.pista(p, t, pista, x, y, h, false);
					break;
				}
			}
		}
		p.fin();
		return true;
	}

	/** Lo que ocupa la lupa a la izquierda de lo escrito. */
	public static final int LUPA = 14;
}
