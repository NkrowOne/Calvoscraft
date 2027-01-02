package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.mixin.AbstractContainerScreenAccessor;
import gg.calvos.craft.red.MuestrarioPayload.Grupo;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTab.Type;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * El modo creativo. Las clases de objetos, que Minecraft saca por fuera en pestañas, van dentro de la ventana, debajo de la cabecera: arriba, los botones Minecraft y CalvosCraft, que cambian las clases de la fila de abajo, y las barras guardadas, la búsqueda y el inventario. Cada clase tiene su color, y la cabecera lleva el de la elegida.
 * Las medidas van en puntos de la interfaz del juego y cuentan desde donde empieza el dibujo de Minecraft (leftPos, topPos).
 */
public final class Creativo {
	/** Dónde empieza y acaba la franja de las clases; cuánto baja lo del jugador para que se distinga de la lista, y cuánto van a la derecha las casillas de los dos, para que queden en el centro y una columna debajo de la otra. */
	static final int FRANJA = -34, CONTENIDO = 12, BAJA = 8, LATERAL = 9;
	/** Los márgenes de dentro. */
	static final float IZQUIERDA = 7.5F, DERECHA = 187.5F;
	/** Las dos filas: dónde empiezan y lo que miden. */
	private static final float FILA = FRANJA + 2.5F, ALTO = 20, FILA2 = FRANJA + 24.5F, ALTO2 = 19;
	/** Lo que hay de un botón a otro; lo que miden los de Minecraft y CalvosCraft; lo que va de una herramienta a la siguiente, y lo que ocupa como mucho una clase, si hay pocas. */
	private static final float AIRE = 1, MINECRAFT = 54, CALVOSCRAFT = 64, HERRAMIENTA = 20, PASO = 30.5F;
	/** El buscador: lo que mide y dónde empieza a escribirse. */
	private static final float BUSCA = 84, RENGLON = 16, LUPA = 18;
	/** Lo que ocupan las flechas para pasar de página, si algún mod añade tantas clases que no caben en una. */
	private static final int HOJAS = 26;
	/** Lo que mide la lista de alto; su barra, igual. La barra va en el margen de la derecha: desde dónde se puede coger y dónde se dibuja. */
	public static final int LISTA = 90, AGARRE = 180;
	static final float BARRA = 181.5F;
	static final int GROSOR = 6;
	/** Las casillas de la ventana del inventario: la primera de la armadura, la otra mano y la de eliminar. */
	static final int ARMADURA = 5, MANO = 45, ELIMINAR = 46;

	private Creativo() {
	}

	/** Lo que se sabe de la ventana. */
	public interface Interior {
		CreativeModeTab calvoscraft$elegida();

		EditBox calvoscraft$busca();
	}

	static CreativeModeTab elegida(Recipiente r) {
		return ((Interior) r.pantalla).calvoscraft$elegida();
	}

	static boolean inventario(Recipiente r) {
		return elegida(r).getType() == Type.INVENTORY;
	}

	private static List<ItemStack> objetos(Recipiente r) {
		return ((CreativeModeInventoryScreen.ItemPickerMenu) r.pantalla.getMenu()).items;
	}

	/** Si se ha buscado algo que no existe. */
	static boolean nada(Recipiente r) {
		return elegida(r).getType() == Type.SEARCH && objetos(r).isEmpty();
	}

	/** Si hay clases de otros mods en una página a la que no lleva el botón de la ciudad. */
	private static boolean hojas(AbstractContainerScreen<?> s) {
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		CreativeModeTab nuestra = PestanasPropias.primera();
		return f.hasAdditionalPages() && CreativeModeTabs.tabs().stream().anyMatch(t -> !t.isAlignedRight() && f.getPage(t) > 0 && (nuestra == null || f.getPage(t) != f.getPage(nuestra)));
	}

	// ---- El color de cada clase y los objetos que la anuncian ----

	private record Aspecto(Tinte color, List<Item> muestra) {
		Aspecto(Tinte color, Item... muestra) {
			this(color, List.of(muestra));
		}
	}

	private static final Map<ResourceKey<CreativeModeTab>, Aspecto> ASPECTOS = Map.ofEntries(
		Map.entry(CreativeModeTabs.BUILDING_BLOCKS, new Aspecto(Tinte.BRONCE, Items.STONE_BRICKS, Items.OAK_STAIRS)),
		Map.entry(CreativeModeTabs.COLORED_BLOCKS, new Aspecto(Tinte.ROSA)),
		Map.entry(CreativeModeTabs.NATURAL_BLOCKS, new Aspecto(Tinte.CAMPO, Items.OAK_SAPLING, Items.POPPY, Items.PUMPKIN)),
		Map.entry(CreativeModeTabs.FUNCTIONAL_BLOCKS, new Aspecto(Tinte.CARTON, Items.LANTERN, Items.CRAFTING_TABLE, Items.FURNACE)),
		Map.entry(CreativeModeTabs.REDSTONE_BLOCKS, new Aspecto(Tinte.ROJO, Items.PISTON, Items.REPEATER, Items.OBSERVER)),
		Map.entry(CreativeModeTabs.TOOLS_AND_UTILITIES, new Aspecto(Tinte.ACERO, Items.DIAMOND_AXE, Items.COMPASS, Items.FISHING_ROD)),
		Map.entry(CreativeModeTabs.COMBAT, new Aspecto(Tinte.INDIGO, Items.DIAMOND_SWORD, Items.SHIELD, Items.BOW)),
		Map.entry(CreativeModeTabs.FOOD_AND_DRINKS, new Aspecto(Tinte.ORO, Items.APPLE, Items.CAKE, Items.COOKED_BEEF)),
		Map.entry(CreativeModeTabs.INGREDIENTS, new Aspecto(Tinte.MORADO, Items.DIAMOND, Items.EMERALD, Items.GOLD_INGOT)),
		Map.entry(CreativeModeTabs.SPAWN_EGGS, new Aspecto(Tinte.VERDE)),
		Map.entry(CreativeModeTabs.OP_BLOCKS, new Aspecto(Tinte.ACERO, Items.COMMAND_BLOCK, Items.STRUCTURE_BLOCK, Items.BARRIER)));

	private static Aspecto aspecto(CreativeModeTab t) {
		return BuiltInRegistries.CREATIVE_MODE_TAB.getResourceKey(t).map(ASPECTOS::get).orElse(null);
	}

	static Tinte color(CreativeModeTab t) {
		Grupo g = PestanasPropias.grupo(t);
		Aspecto a = aspecto(t);
		return g == null ? a == null ? Tinte.AZUL : a.color : switch (g) {
			case ARMAS -> Tinte.ROJO;
			case ASPECTOS -> Tinte.ORO;
			case INSTRUMENTOS -> Tinte.MUSICA;
			case JUGUETES -> Tinte.ROSA;
			case GORROS -> Tinte.MORADO;
			case FOTOS -> Tinte.INDIGO;
		};
	}

	/** Dos o tres objetos de la clase, de pie en el paisaje de la cabecera. */
	static void adornar(Recipiente r, float desde, float hasta, float suelo) {
		CreativeModeTab t = elegida(r);
		if (t.getType() != Type.CATEGORY) {
			return;
		}
		Aspecto a = aspecto(t);
		List<ItemStack> todos = List.copyOf(t.getDisplayItems());
		int n = todos.size();
		List<ItemStack> van = a != null && !a.muestra.isEmpty() ? a.muestra.stream().map(ItemStack::new).toList() : n < 3 ? List.of() : List.of(todos.get(n * 4 / 5), todos.get(n / 2), todos.get(n / 6));
		int caben = Math.min(van.size(), (int) ((hasta + 8 - desde - 12) / 34));
		for (int i = 0; i < caben && caben > 1; i++) {
			float x = hasta + 8 - 17 - 34 * i;
			r.p.caja(x - 13, suelo - 12, 26, 5, 2.5F, 0x46000000);
			r.p.objeto(van.get(i), x, suelo - 24 - (i == 1 ? 3 : 0), 32);
		}
	}

	// ---- Las clases de objetos ----

	private static int pagina(AbstractContainerScreen<?> s, CreativeModeTab t) {
		return ((FabricCreativeModeInventoryScreen) s).getPage(t);
	}

	/** Las de la fila de abajo: las de esta página y, si se ven, las herramientas de administración. */
	private static List<CreativeModeTab> fila(AbstractContainerScreen<?> s) {
		return CreativeModeTabs.tabs().stream().filter(t -> t.getType() == Type.CATEGORY && visible(s, t)).sorted(Comparator.comparing(CreativeModeTab::isAlignedRight).thenComparing(t -> t.row() == CreativeModeTab.Row.BOTTOM).thenComparing(CreativeModeTab::column)).toList();
	}

	/** Izquierda, arriba, ancho y alto. */
	private static float[] sitio(AbstractContainerScreen<?> s, CreativeModeTab t) {
		if (t.getType() != Type.CATEGORY) {
			int n = t.getType() == Type.INVENTORY ? 1 : t.getType() == Type.SEARCH ? 2 : 3;
			return new float[]{DERECHA + AIRE - HERRAMIENTA * n, FILA, HERRAMIENTA - AIRE, ALTO};
		}
		List<CreativeModeTab> van = fila(s);
		float paso = Math.min(PASO, (DERECHA - IZQUIERDA + AIRE) / van.size());
		return new float[]{IZQUIERDA + paso * van.indexOf(t), FILA2, paso - AIRE, ALTO2};
	}

	private static boolean en(float[] m, double x, double y) {
		return x >= m[0] - AIRE / 2 && x < m[0] + m[2] + AIRE / 2 && y >= m[1] - AIRE && y < m[1] + m[3] + AIRE;
	}

	// ---- Minecraft y CalvosCraft ----

	/** La clase a la que lleva cada uno. El segundo, null si no hay nada nuestro que enseñar: entonces solo está el primero. */
	private static CreativeModeTab primera(boolean nuestra) {
		return nuestra ? PestanasPropias.primera() : CreativeModeTabs.getDefaultTab();
	}

	private static float[] puerta(boolean nuestra) {
		return new float[]{IZQUIERDA + (nuestra ? MINECRAFT + AIRE : 0), FILA, nuestra ? CALVOSCRAFT : PestanasPropias.primera() == null ? MINECRAFT + AIRE + CALVOSCRAFT : MINECRAFT, ALTO};
	}

	private static boolean enLaPuerta(boolean nuestra, double x, double y) {
		return primera(nuestra) != null && en(puerta(nuestra), x, y);
	}

	/** Cambia las clases de Minecraft por las nuestras, y al revés. @return si el clic era para uno de los dos botones */
	public static boolean cruzar(AbstractContainerScreen<?> s, double raton, double altura) {
		if (!Recipiente.lleva(s)) {
			return false;
		}
		double x = raton - ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), y = altura - ((AbstractContainerScreenAccessor) s).calvoscraft$arriba();
		boolean nuestra = enLaPuerta(true, x, y);
		if (!nuestra && !enLaPuerta(false, x, y)) {
			return false;
		}
		CreativeModeTab a = primera(nuestra);
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		// Si ya se está viendo una de las suyas, se queda.
		if (f.getCurrentPage() != pagina(s, a) || ((Interior) s).calvoscraft$elegida().getType() != Type.CATEGORY) {
			f.switchToPage(pagina(s, a));
			f.setSelectedTab(a);
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
		}
		return true;
	}

	private static void puerta(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, boolean nuestra, int raton, int altura) {
		if (primera(nuestra) == null) {
			return;
		}
		int x = ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), y = ((AbstractContainerScreenAccessor) s).calvoscraft$arriba();
		float[] m = puerta(nuestra);
		boolean encima = enLaPuerta(nuestra, raton - x, altura - y), elegida = ((FabricCreativeModeInventoryScreen) s).getCurrentPage() == pagina(s, primera(nuestra));
		float a = 2 * (x + m[0]), b = 2 * (y + m[1]);
		Pintor p = Pintor.enPuntos(g);
		boton(p, nuestra ? Tinte.AZUL : Tinte.VERDE, a, b, 2 * m[2], 2 * m[3], elegida, encima);
		if (nuestra) {
			p.imagenDe("recipiente/emblema", a + 4, b + ALTO - 17, 34, 0xFFFFFFFF);
		} else {
			p.objeto(new ItemStack(Items.GRASS_BLOCK), a + 20, b + ALTO, 32);
		}
		p.texto("gruesa_13", nuestra ? "CalvosCraft" : "Minecraft", a + (nuestra ? 42 : 38), b + ALTO + 4.5F, Recipiente.BLANCO);
		p.fin();
		if (encima) {
			g.requestCursor(CursorTypes.POINTING_HAND);
			g.setTooltipForNextFrame(Minecraft.getInstance().font, Component.literal(nuestra ? "Armas, instrumentos, juguetes, gorros y tus fotos" : "Bloques y objetos del juego"), raton, altura);
		}
	}

	/** Si esa clase está en la página que se ve. */
	public static boolean visible(AbstractContainerScreen<?> s, CreativeModeTab t) {
		return t.shouldDisplay() && (t.isAlignedRight() || pagina(s, t) == ((FabricCreativeModeInventoryScreen) s).getCurrentPage());
	}

	/** Su nombre, al pasar por encima. @return si el ratón está ahí */
	public static boolean rotulo(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, CreativeModeTab t, int raton, int altura) {
		if (!encima(s, t, raton - ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), altura - ((AbstractContainerScreenAccessor) s).calvoscraft$arriba())) {
			return false;
		}
		g.setTooltipForNextFrame(Minecraft.getInstance().font, Component.literal(nombre(t)), raton, altura);
		return true;
	}

	/** @param x desde donde empieza la ventana, e y, igual */
	public static boolean encima(AbstractContainerScreen<?> s, CreativeModeTab t, double x, double y) {
		return en(sitio(s, t), x, y);
	}

	static String nombre(CreativeModeTab t) {
		return t.getType() == Type.INVENTORY ? "Inventario" : t.getDisplayName().getString();
	}

	public static void clase(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, CreativeModeTab t, boolean elegida, int raton, int altura) {
		int x = ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), y = ((AbstractContainerScreenAccessor) s).calvoscraft$arriba();
		float[] m = sitio(s, t);
		float a = 2 * (x + m[0]), b = 2 * (y + m[1]);
		boolean encima = !elegida && encima(s, t, raton - x, altura - y);
		Pintor p = Pintor.enPuntos(g);
		boton(p, color(t), a, b, 2 * m[2], 2 * m[3], elegida, encima);
		p.objeto(t.getIconItem(), a + m[2], b + m[3], 32);
		p.fin();
		if (encima) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
		if (t.getType() == Type.INVENTORY) {
			puerta(g, s, false, raton, altura);
			puerta(g, s, true, raton, altura);
		}
	}

	/** Un botón de ese color; el elegido, más claro y con el filo dorado. */
	private static void boton(Pintor p, Tinte t, float x, float y, float w, float h, boolean elegido, boolean encima) {
		p.caja(x, y + 2.5F, w, h, 9, 0x50000000);
		if (elegido) {
			p.caja(x - 1.5F, y - 1.5F, w + 3, h + 3, 10, Recipiente.ORO, Recipiente.ORO2, false);
			p.caja(x + .5F, y + .5F, w - 1, h - 1, 8, ARGB.srgbLerp(.32F, t.boton, 0xFFFFFFFF), t.boton, false);
		} else {
			p.caja(x, y, w, h, 9, ARGB.srgbLerp(encima ? .15F : 0, t.boton, 0xFFFFFFFF), ARGB.srgbLerp(encima ? .1F : 0, t.boton2, 0xFFFFFFFF), false);
			p.borde(x, y, w, h, 9, 1, ARGB.color(encima ? 255 : 150, t.filo));
		}
		p.caja(x + 7, y + 1.5F, w - 14, 1, 0, 0x50FFFFFF);
	}

	// ---- La cabecera ----

	static String frase(Recipiente r) {
		CreativeModeTab t = elegida(r);
		int n = objetos(r).size();
		return switch (t.getType()) {
			case INVENTORY -> Estacion.libres(r.pantalla.getMenu().slots.subList(9, 45));
			case HOTBAR -> guardadas(Minecraft.getInstance().options.keySaveHotbarActivator, Minecraft.getInstance().options.keyLoadHotbarActivator);
			case SEARCH -> n == 0 ? "Sin resultados" : n + (((Interior) r.pantalla).calvoscraft$busca().getValue().isBlank() ? " objetos" : n == 1 ? " resultado" : " resultados");
			default -> n == 1 ? "1 objeto" : n + " objetos";
		};
	}

	/** Con qué teclas se guarda la barra y se recupera después. El modpack las deja sin asignar, porque chocaban con las suyas. */
	private static String guardadas(KeyMapping guarda, KeyMapping carga) {
		return guarda.isUnbound() || carga.isUnbound() ? "Asigna sus teclas en Opciones > Controles" : "Guardar: " + tecla(guarda) + " + número · Cargar: " + tecla(carga) + " + número";
	}

	private static String tecla(KeyMapping k) {
		return k.getTranslatedKeyMessage().getString();
	}

	/** Lo que ocupan a la derecha de la cabecera el buscador y las flechas de las páginas. */
	static int reserva(Recipiente r) {
		return elegida(r).getType() == Type.SEARCH ? Math.round(BUSCA) + 2 : hojas(r.pantalla) ? HOJAS : 0;
	}

	/** Coloca el buscador y, si las hay, las flechas de las páginas. El juego los crea antes de elegir la clase. */
	public static void colocar(AbstractContainerScreen<?> s) {
		if (!Recipiente.lleva(s)) {
			return;
		}
		int x = ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), medio = ((AbstractContainerScreenAccessor) s).calvoscraft$arriba() + FRANJA - Recipiente.CABECERA / 2;
		int desde = Math.round(DERECHA - BUSCA + LUPA), sobra = hojas(s) ? HOJAS : 0;
		CajaDelChat.letra(((Interior) s).calvoscraft$busca());
		((Interior) s).calvoscraft$busca().setRectangle(Math.round(BUSCA - LUPA) - 4 - sobra, 9, x + desde, medio - 4);
		int n = 0;
		for (AbstractWidget b : Screens.getWidgets(s)) {
			if (b.getClass().getSimpleName().equals("CreativeModeTabButton")) {
				b.setPosition(x + Math.round(DERECHA) - 10 - 12 * n++, medio - 6);
				b.visible = hojas(s);
			}
		}
	}

	// ---- Lo de dentro ----

	static void ordenar(Recipiente r) {
		if (inventario(r)) {
			for (int i = 0; i < 4; i++) {
				r.llevar(ARMADURA + i, 56 + 18 * i, 25);
			}
			r.llevar(MANO, 141, 25);
			r.llevar(ELIMINAR, 171, 25);
			return;
		}
		for (int i = 0; i < 45; i++) {
			r.llevar(i, 9 + LATERAL + 18 * (i % 9), 18 + 18 * (i / 9));
		}
	}

	static void pintar(Recipiente r) {
		Tinte t = r.tinte;
		float x = -Recipiente.LADO, w = r.ancho() + 2 * Recipiente.LADO;
		r.caja(x, FRANJA, w, CONTENIDO - FRANJA, 0, ARGB.color(120, t.pie2));
		r.caja(x, CONTENIDO - .5F, w, .5F, 0, ARGB.color(120, t.filo));
		if (elegida(r).getType() == Type.SEARCH) {
			float ancho = BUSCA - (hojas(r.pantalla) ? HOJAS : 0);
			Recipiente.buscador(r.p, t, r.u(DERECHA - BUSCA, true), r.u(FRANJA - (Recipiente.CABECERA + RENGLON) / 2, false), 2 * ancho, 2 * RENGLON, true, nada(r));
		}
		if (inventario(r)) {
			retrato(r);
			Slot s = r.hueco(ELIMINAR);
			r.casilla(s.x - 1, s.y - 1, 0xFFE39AA4, 0x90FFD5DA);
			r.p.imagenDe("recipiente/figura/papelera", r.u(s.x + .5F, true), r.u(s.y + .5F, false), 30, 0xFFFFFFFF);
			r.aLaDerecha("gruesa_13", "Eliminar", DERECHA, s.y - 4.5F, t.rotulo);
			return;
		}
		if (nada(r)) {
			r.hueco(8.5F + LATERAL, 17.5F, 161, LISTA - 1, 3.2F);
			r.aviso(8.5F + LATERAL + 80.5F, 17.5F + LISTA / 2F, 150, "Ningún objeto lleva ese nombre.", "Prueba con otra palabra.");
		}
		r.caja(BARRA, 17.5F, GROSOR, LISTA - 1, GROSOR / 2F, 0x38000000);
	}

	/** El personaje, de cintura para arriba, en su escenario. */
	private static final int[] RETRATO = {8, 16, 43, 50};

	private static void retrato(Recipiente r) {
		Tinte t = r.tinte;
		float x = RETRATO[0] - .5F, y = RETRATO[1] - .5F, w = RETRATO[2] - RETRATO[0] + 1, h = RETRATO[3] - RETRATO[1] + 1;
		r.caja(x, y, w, h, 3.2F, ARGB.srgbLerp(.10F, t.cabecera, 0xFFFFFFFF), ARGB.srgbLerp(.35F, t.cabecera2, t.pie2), false);
		r.p.imagenDe("escena/brillo", r.u(x - 6, true), r.u(y - 8, false), 96, 96, ARGB.color(120, t.cielo));
		r.borde(x, y, w, h, 3.2F, .5F, ARGB.color(130, t.contorno));
	}

	/** Dónde se dibuja el personaje, en la pantalla: los cuatro lados de su recuadro. Null si la ventana no lleva nuestro marco. */
	public static int[] retrato(AbstractContainerScreen<?> s) {
		if (!Recipiente.lleva(s)) {
			return null;
		}
		int x = ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), y = ((AbstractContainerScreenAccessor) s).calvoscraft$arriba();
		return new int[]{x + RETRATO[0], y + RETRATO[1], x + RETRATO[2], y + RETRATO[3]};
	}

	/** Lo que se lee al pasar por encima de la casilla de eliminar. */
	public static final List<Component> AVISO = List.of(Component.literal("Elimina el objeto que llevas cogido"), Component.literal("Con Mayús, elimina todo tu inventario").withColor(0xFFA99C));
}
