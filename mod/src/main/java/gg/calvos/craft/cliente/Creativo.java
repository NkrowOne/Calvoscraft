package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.mixin.AbstractContainerScreenAccessor;
import java.util.List;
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
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTab.Type;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * El modo creativo. Las clases de objetos, que Minecraft saca por fuera en pestañas, van en dos filas dentro de la ventana, debajo de la cabecera y en el mismo orden que allí: a la izquierda, las clases; a la derecha, detrás de una raya, las barras guardadas, la búsqueda, los objetos de la ciudad y el inventario. El buscador, en la cabecera.
 * Las medidas van en puntos de la interfaz del juego y cuentan desde donde empieza el dibujo de Minecraft (leftPos, topPos).
 */
public final class Creativo {
	/** Dónde empieza y acaba la franja de las clases; cuánto baja lo del jugador para que se distinga de la lista, y cuánto van a la derecha las casillas de los dos, para que queden en el centro y una columna debajo de la otra. */
	static final int FRANJA = -34, CONTENIDO = 12, BAJA = 8, LATERAL = 9;
	/** Los márgenes de dentro. */
	static final float IZQUIERDA = 7.5F, DERECHA = 187.5F;
	/** Lo que mide cada clase de alto, lo que hay de una fila a la siguiente y de una clase a otra, y lo que ocupa la raya. */
	private static final float ALTO = 20, FILA = 21.5F, AIRE = 2, RAYA = 5;
	/** Las columnas de clases y las que hay en total. */
	private static final int CLASES = 5, COLUMNAS = 7;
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

	// ---- Las clases de objetos ----

	/** Lo que hay de una columna a la siguiente. Con las herramientas de administración a la vista hace falta una más: su sitio es el de los objetos de la ciudad. */
	private static float paso() {
		return (DERECHA - IZQUIERDA - RAYA + AIRE) / (COLUMNAS + (PestanasPropias.primera() != null && administra() ? 1 : 0));
	}

	/** Izquierda, arriba y ancho. El inventario ocupa dos sitios si al lado no hay nada. */
	private static float[] sitio(CreativeModeTab t) {
		boolean suya = t.isAlignedRight() && t.getType() == Type.CATEGORY, solo = t.getType() == Type.INVENTORY && !administra() && PestanasPropias.primera() == null;
		float[] m = sitio(suya && PestanasPropias.primera() != null ? COLUMNAS : t.column(), t.row() == CreativeModeTab.Row.TOP ? 0 : 1);
		return solo ? new float[]{m[0] - paso(), m[1], m[2] + paso()} : m;
	}

	private static float[] sitio(int columna, int fila) {
		return new float[]{IZQUIERDA + paso() * columna + (columna < CLASES ? 0 : RAYA), FRANJA + 2.5F + FILA * fila, paso() - AIRE};
	}

	private static boolean en(float[] m, double x, double y) {
		return m != null && x >= m[0] - 1 && x < m[0] + m[2] + 1 && y >= m[1] - .75F && y < m[1] + ALTO + .75F;
	}

	/** Si están a la vista las herramientas de administración. */
	private static boolean administra() {
		return CreativeModeTabs.tabs().stream().anyMatch(t -> t.isAlignedRight() && t.getType() == Type.CATEGORY);
	}

	// ---- La puerta a los objetos de la ciudad ----

	/** Junto al inventario. Null si no hay nada nuestro que enseñar. */
	private static float[] puerta() {
		return PestanasPropias.primera() == null ? null : sitio(CLASES, 1);
	}

	private static boolean enLaPuerta(double x, double y) {
		return en(puerta(), x, y);
	}

	private static boolean enLoNuestro(AbstractContainerScreen<?> s) {
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		return f.getCurrentPage() == f.getPage(PestanasPropias.primera());
	}

	/** Lleva de las pestañas de Minecraft a las nuestras, y al revés. @return si el clic era para ella */
	public static boolean cruzar(AbstractContainerScreen<?> s, double raton, double altura) {
		if (!Recipiente.lleva(s) || !enLaPuerta(raton - ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), altura - ((AbstractContainerScreenAccessor) s).calvoscraft$arriba())) {
			return false;
		}
		CreativeModeTab a = enLoNuestro(s) ? CreativeModeTabs.getDefaultTab() : PestanasPropias.primera();
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		f.switchToPage(f.getPage(a));
		f.setSelectedTab(a);
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
		return true;
	}

	private static void puerta(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, int raton, int altura) {
		float[] m = puerta();
		if (m == null) {
			return;
		}
		int x = ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), y = ((AbstractContainerScreenAccessor) s).calvoscraft$arriba();
		boolean encima = enLaPuerta(raton - x, altura - y), nuestro = enLoNuestro(s);
		float a = 2 * (x + m[0]), b = 2 * (y + m[1]), w = 2 * m[2];
		Pintor p = Pintor.enPuntos(g);
		if (encima) {
			Recipiente.pestana(p, Recipiente.color(), a, b, w, 2 * ALTO, false, true);
		}
		// Redonda, a diferencia de las clases: no enseña objetos, lleva a los de la ciudad y, desde allí, a los del juego.
		p.imagenDe(nuestro ? "recipiente/aro" : "recipiente/emblema", a + w / 2 - 17, b + ALTO - 17, 34, 0xFFFFFFFF);
		if (nuestro) {
			p.objeto(new ItemStack(Items.GRASS_BLOCK), a + w / 2, b + ALTO, 20);
		}
		p.fin();
		if (encima) {
			g.requestCursor(CursorTypes.POINTING_HAND);
			g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, List.of(Component.literal(nuestro ? "Minecraft" : "CalvosCraft"), Component.literal(nuestro ? "Vuelve a los bloques y objetos del juego" : "Armas, instrumentos, juguetes, gorros y tus fotos").withColor(0xB4BED6)), raton, altura);
		}
	}

	/** Si esa clase está en la página que se ve. */
	public static boolean visible(AbstractContainerScreen<?> s, CreativeModeTab t) {
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		return t.shouldDisplay() && f.getPage(t) == f.getCurrentPage();
	}

	/** Su nombre, al pasar por encima. @return si el ratón está ahí */
	public static boolean rotulo(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, CreativeModeTab t, int raton, int altura) {
		if (!encima(t, raton - ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), altura - ((AbstractContainerScreenAccessor) s).calvoscraft$arriba())) {
			return false;
		}
		g.setTooltipForNextFrame(Minecraft.getInstance().font, Component.literal(nombre(t)), raton, altura);
		return true;
	}

	/** @param x desde donde empieza la ventana, e y, igual */
	public static boolean encima(CreativeModeTab t, double x, double y) {
		return en(sitio(t), x, y);
	}

	static String nombre(CreativeModeTab t) {
		return t.getType() == Type.INVENTORY ? "Inventario" : t.getDisplayName().getString();
	}

	public static void clase(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, CreativeModeTab t, boolean elegida, int raton, int altura) {
		int x = ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), y = ((AbstractContainerScreenAccessor) s).calvoscraft$arriba();
		float[] m = sitio(t);
		float a = 2 * (x + m[0]), b = 2 * (y + m[1]), w = 2 * m[2];
		boolean encima = !elegida && encima(t, raton - x, altura - y);
		Pintor p = Pintor.enPuntos(g);
		// Sin recuadro en las demás: se ven antes los dibujos, y la elegida destaca.
		if (elegida || encima) {
			Recipiente.pestana(p, Recipiente.color(), a, b, w, 2 * ALTO, elegida, encima);
		}
		if (m[2] > 30) {
			p.objeto(t.getIconItem(), a + 17, b + 18.5F, 24);
			p.texto("gruesa_13", nombre(t), a + 32, b + 23.5F, elegida || encima ? Recipiente.BLANCO : Recipiente.color().rotulo);
		} else {
			p.objeto(t.getIconItem(), a + w / 2, b + 18.5F, 32);
		}
		p.fin();
		if (encima) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
		if (t.getType() == Type.INVENTORY) {
			puerta(g, s, raton, altura);
		}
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
		r.caja(sitio(CLASES, 0)[0] - (RAYA + AIRE + .5F) / 2, FRANJA + 6, .5F, CONTENIDO - FRANJA - 12, 0, ARGB.color(130, t.filo));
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
