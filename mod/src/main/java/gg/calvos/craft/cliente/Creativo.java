package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.mixin.AbstractContainerScreenAccessor;
import java.util.Comparator;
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
 * El modo creativo. Las clases de objetos, que Minecraft saca por fuera en pestañas, van en una lista a la izquierda, con su nombre; encima se elige entre los objetos del juego y los de la ciudad, y debajo están el inventario y las barras guardadas. El buscador, siempre en la cabecera.
 * A la derecha se ven ocho filas en lugar de cinco: las tres que añade el mixin (CreativeModeInventoryScreenMixin) ocupan lo que ocupaban las pestañas.
 * Las medidas van en puntos de la interfaz del juego y cuentan desde donde empieza el dibujo de Minecraft (leftPos, topPos).
 */
public final class Creativo {
	/** Las filas de la lista, con nuestro marco y sin él. */
	private static final int FILAS = 8, DE_SERIE = 5;
	/** Dónde empieza lo de dentro; cuánto baja lo del jugador para dejar sitio a las filas nuevas, y cuánto van a la derecha las casillas de los dos, para que quede una columna debajo de la otra. */
	static final int CONTENIDO = 15, BAJA = 65, LATERAL = 9;
	/** Lo que sobresale la lista de las clases por la izquierda, y dónde acaba. */
	static final int SOBRA = 104;
	static final float CORTE = 8;
	private static final float DERECHA = 190;
	/** Los márgenes de la lista de las clases, lo que mide de alto lo que se pulsa arriba y abajo, y dónde empiezan esas dos filas. */
	private static final float IZQUIERDA = -102, ANCHO = 104, ALTO = 17, ARRIBA = 15, ABAJO = 182;
	/** Desde dónde y hasta dónde va la lista, y lo más que mide cada clase. */
	private static final float DESDE = 38, HASTA = 176, FILA = 18;
	/** El buscador: lo que mide y dónde empieza a escribirse. */
	private static final float BUSCA = 92, RENGLON = 16, LUPA = 18;
	/** Lo que ocupan las flechas para pasar de página, si algún mod añade tantas clases que no caben en las dos. */
	private static final int HOJAS = 26;
	/** Lo que mide la lista de alto; su barra, igual. La barra va en el margen de la derecha: desde dónde se puede coger y dónde se dibuja. */
	public static final int CABEN = 9 * FILAS, LISTA = 18 * FILAS, AGARRE = 180;
	static final float BARRA = 182.5F;
	static final int GROSOR = 6;
	/** Las casillas de la ventana del inventario: la primera de la armadura, la otra mano y la de eliminar. */
	static final int ARMADURA = 5, MANO = 45, ELIMINAR = 46;
	private static int filas = DE_SERIE;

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

	/** Con un paquete de texturas que cambie la ventana, se queda la de Minecraft, con sus cinco filas. Se decide al abrirla. */
	public static int contar() {
		return filas = Contenedores.deSerie(Estacion.CREATIVO.dibujo) ? FILAS : DE_SERIE;
	}

	public static int filas() {
		return filas;
	}

	/** Si hay clases de otros mods en una página a la que no lleva ninguno de los dos botones de arriba. */
	private static boolean hojas(AbstractContainerScreen<?> s) {
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		CreativeModeTab nuestra = PestanasPropias.primera();
		return f.hasAdditionalPages() && CreativeModeTabs.tabs().stream().anyMatch(t -> !t.isAlignedRight() && f.getPage(t) > 0 && (nuestra == null || f.getPage(t) != f.getPage(nuestra)));
	}

	// ---- Las clases de objetos ----

	/** Las de la página que se ve, en su orden. Las herramientas de administración, al final y solo con las de Minecraft. */
	private static List<CreativeModeTab> clases(AbstractContainerScreen<?> s) {
		boolean nuestro = enLoNuestro(s);
		return CreativeModeTabs.tabs().stream().filter(t -> t.isAlignedRight() ? t.getType() == Type.CATEGORY && !nuestro : visible(s, t))
			.sorted(Comparator.comparing(CreativeModeTab::isAlignedRight).thenComparing(CreativeModeTab::row).thenComparing(CreativeModeTab::column)).toList();
	}

	/** Izquierda, arriba, ancho y alto. Null si no está a la vista. */
	private static float[] sitio(AbstractContainerScreen<?> s, CreativeModeTab t) {
		float mitad = (ANCHO - 2) / 2;
		return switch (t.getType()) {
			case SEARCH -> new float[]{DERECHA - BUSCA, CONTENIDO - Recipiente.AIRE - (Recipiente.CABECERA + RENGLON) / 2, BUSCA - (hojas(s) ? HOJAS : 0), RENGLON};
			case INVENTORY -> new float[]{IZQUIERDA, ABAJO, mitad, ALTO};
			case HOTBAR -> new float[]{IZQUIERDA + mitad + 2, ABAJO, mitad, ALTO};
			case CATEGORY -> {
				List<CreativeModeTab> l = clases(s);
				int n = l.indexOf(t);
				float desde = PestanasPropias.primera() == null ? ARRIBA : DESDE, paso = Math.min(FILA, (HASTA - desde) / l.size());
				yield n < 0 ? null : new float[]{IZQUIERDA, desde + n * paso, ANCHO, paso - 1};
			}
		};
	}

	private static boolean en(float[] m, double x, double y) {
		return m != null && x >= m[0] && x < m[0] + m[2] && y >= m[1] - .5F && y < m[1] + m[3] + .5F;
	}

	// ---- Los objetos del juego o los de la ciudad ----

	private static boolean enLoNuestro(AbstractContainerScreen<?> s) {
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		CreativeModeTab nuestra = PestanasPropias.primera();
		return nuestra != null && f.getCurrentPage() == f.getPage(nuestra);
	}

	/** El de Minecraft, a la izquierda; el de la ciudad, a la derecha. */
	private static float[] lado(boolean nuestro) {
		float corte = 47;
		return PestanasPropias.primera() == null ? null : new float[]{nuestro ? IZQUIERDA + corte + 2 : IZQUIERDA, ARRIBA, nuestro ? ANCHO - corte - 2 : corte, ALTO};
	}

	/** Lleva a los objetos del juego o a los de la ciudad. @return si el clic era para eso */
	public static boolean cruzar(AbstractContainerScreen<?> s, double raton, double altura) {
		if (!Recipiente.lleva(s)) {
			return false;
		}
		double x = raton - izquierda(s), y = altura - arriba(s);
		boolean nuestro = en(lado(true), x, y);
		if (!nuestro && !en(lado(false), x, y)) {
			return false;
		}
		CreativeModeTab a = nuestro ? PestanasPropias.primera() : CreativeModeTabs.getDefaultTab();
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		f.switchToPage(f.getPage(a));
		f.setSelectedTab(a);
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
		return true;
	}

	private static void lados(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, double raton, double altura) {
		if (PestanasPropias.primera() == null) {
			return;
		}
		Tinte t = Recipiente.color();
		Pintor p = Pintor.enPuntos(g);
		boolean nuestro = enLoNuestro(s);
		for (boolean suyo : new boolean[]{false, true}) {
			float[] m = lado(suyo);
			float x = 2 * (izquierda(s) + m[0]), y = 2 * (arriba(s) + m[1]), w = 2 * m[2], h = 2 * m[3];
			boolean elegido = suyo == nuestro, encima = !elegido && en(m, raton, altura);
			if (encima) {
				g.requestCursor(CursorTypes.POINTING_HAND);
			}
			Recipiente.pestana(p, t, x, y, w, h, elegido, encima);
			String nombre = suyo ? "CalvosCraft" : "Minecraft";
			float letras = Math.min(p.mide("gruesa_13", nombre), w - 36), a = x + (w - letras - 26) / 2;
			if (suyo) {
				p.imagenDe("recipiente/emblema", a - 1, y + h / 2 - 12, 23, 0xFFFFFFFF);
			} else {
				p.objeto(new ItemStack(Items.GRASS_BLOCK), a + 10, y + h / 2 - .5F, 24, true);
			}
			p.desde("gruesa_13", nombre, a + 26, y + h / 2 + 4, letras, elegido || encima ? Recipiente.BLANCO : t.rotulo);
		}
		p.fin();
	}

	private static int izquierda(AbstractContainerScreen<?> s) {
		return ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda();
	}

	private static int arriba(AbstractContainerScreen<?> s) {
		return ((AbstractContainerScreenAccessor) s).calvoscraft$arriba();
	}

	/** Si esa clase está en la página que se ve. */
	public static boolean visible(AbstractContainerScreen<?> s, CreativeModeTab t) {
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		return t.shouldDisplay() && f.getPage(t) == f.getCurrentPage();
	}

	/** Lo que se lee al pasar por encima. Las clases ya llevan su nombre a la vista. @return si el ratón está ahí */
	public static boolean rotulo(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, CreativeModeTab t, int raton, int altura) {
		if (!encima(s, t, raton - izquierda(s), altura - arriba(s))) {
			return false;
		}
		if (t.getType() == Type.HOTBAR) {
			g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, List.of(Component.literal("Barras de objetos guardadas"), Component.literal("Guarda hasta nueve barras y recupéralas cuando quieras").withColor(0xB4BED6)), raton, altura);
		}
		return true;
	}

	/** @param x desde donde empieza la ventana, e y, igual */
	public static boolean encima(AbstractContainerScreen<?> s, CreativeModeTab t, double x, double y) {
		// El buscador abierto ya no es un botón: en él se escribe.
		return !(t.getType() == Type.SEARCH && ((Interior) s).calvoscraft$elegida() == t) && en(sitio(s, t), x, y);
	}

	static String nombre(CreativeModeTab t) {
		return t.getType() == Type.INVENTORY ? "Inventario" : t.getType() == Type.SEARCH ? "Buscar objetos" : t.getDisplayName().getString();
	}

	public static void clase(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, CreativeModeTab t, boolean elegida, int raton, int altura) {
		float[] m = sitio(s, t);
		if (t.getType() == Type.SEARCH) {
			lados(g, s, raton - izquierda(s), altura - arriba(s));
			if (encima(s, t, raton - izquierda(s), altura - arriba(s))) {
				g.requestCursor(CursorTypes.IBEAM);
			}
			return;
		}
		if (m == null) {
			return;
		}
		Tinte c = Recipiente.color();
		float x = 2 * (izquierda(s) + m[0]), y = 2 * (arriba(s) + m[1]), w = 2 * m[2], h = 2 * m[3];
		boolean encima = !elegida && encima(s, t, raton - izquierda(s), altura - arriba(s));
		int letra = elegida || encima ? Recipiente.BLANCO : c.rotulo;
		Pintor p = Pintor.enPuntos(g);
		if (t.getType() != Type.CATEGORY) {
			Recipiente.pestana(p, c, x, y, w, h, elegida, encima);
			p.objeto(t.getIconItem(), x + 17, y + h / 2 - .5F, 24, true);
			p.desde("gruesa_13", t.getType() == Type.HOTBAR ? "Barras" : nombre(t), x + 33, y + h / 2 + 4, w - 39, letra);
		} else {
			if (elegida) {
				p.caja(x, y, w, h, 7, ARGB.srgbLerp(.25F, c.casilla, c.boton), ARGB.srgbLerp(.55F, c.casilla, c.boton2), false);
				p.borde(x, y, w, h, 7, 1, c.contorno);
				p.caja(x + 3, y + 5, 3, h - 10, 1.5F, Recipiente.ORO);
			} else if (encima) {
				p.caja(x, y, w, h, 7, ARGB.color(130, c.casilla));
			}
			p.objeto(t.getIconItem(), x + 24, y + h / 2, h > 30 ? 30 : 24, h <= 30);
			float hasta = x + w - 10;
			if (PestanasPropias.es(t)) {
				String n = String.valueOf(t.getDisplayItems().size());
				hasta -= p.mide("gruesa_13", n);
				p.texto("gruesa_13", n, hasta, y + h / 2 + 4, elegida ? c.acompana : c.suave);
				hasta -= 6;
			}
			p.desde("gruesa_13", nombre(t), x + 41, y + h / 2 + 4, hasta - x - 41, letra);
		}
		p.fin();
		if (encima) {
			g.requestCursor(CursorTypes.POINTING_HAND);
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
		return Math.round(BUSCA) + 6;
	}

	/** Coloca el buscador y, si las hay, las flechas de las páginas. El juego los crea antes de elegir la clase. */
	public static void colocar(AbstractContainerScreen<?> s) {
		if (!Recipiente.lleva(s)) {
			return;
		}
		int x = ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), medio = ((AbstractContainerScreenAccessor) s).calvoscraft$arriba() + CONTENIDO - Recipiente.AIRE - Recipiente.CABECERA / 2;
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
				r.llevar(ARMADURA + i, 82, 21 + 20 * i);
			}
			r.llevar(MANO, 108, 21);
			r.llevar(ELIMINAR, 108, 81);
			return;
		}
		for (int i = 0; i < 9 * filas; i++) {
			r.llevar(i, 9 + LATERAL + 18 * (i % 9), 18 + 18 * (i / 9));
		}
	}

	static void pintar(Recipiente r) {
		Tinte t = r.tinte;
		clases(r);
		float[] m = sitio(r.pantalla, CreativeModeTabs.searchTab());
		boolean busca = elegida(r).getType() == Type.SEARCH;
		Recipiente.buscador(r.p, t, r.u(m[0], true), r.u(m[1], false), 2 * m[2], 2 * m[3], busca, nada(r));
		if (!busca) {
			Recipiente.pista(r.p, t, "Buscar objetos", r.u(m[0], true), r.u(m[1], false), 2 * m[3], false);
		}
		if (inventario(r)) {
			retrato(r);
			r.nombre("Otra mano", MANO, true);
			Slot s = r.hueco(ELIMINAR);
			r.casilla(s.x - 1, s.y - 1, 0xFFE39AA4, 0x90FFD5DA);
			r.p.imagenDe("recipiente/figura/papelera", r.u(s.x + .5F, true), r.u(s.y + .5F, false), 30, 0xFFFFFFFF);
			r.nombre("Eliminar objeto", ELIMINAR, true);
			return;
		}
		if (nada(r)) {
			r.hueco(8.5F + LATERAL, 17.5F, 161, LISTA - 1, 3.2F);
			r.aviso(8.5F + LATERAL + 80.5F, 17.5F + LISTA / 2F, 150, "Ningún objeto lleva ese nombre.", "Prueba con otra palabra.");
		}
		r.caja(BARRA, 17.5F, GROSOR, LISTA - 1, GROSOR / 2F, 0x38000000);
	}

	/** El fondo de la lista de las clases, más oscuro que el de los objetos, y lo que no cambia de una a otra. */
	private static void clases(Recipiente r) {
		Tinte t = r.tinte;
		float x = -Recipiente.LADO - SOBRA, y = CONTENIDO - Recipiente.AIRE + .5F, w = CORTE - x, h = r.abajo() - y, medio = h - 7;
		int media = ARGB.srgbLerp(medio / h, t.pie, t.pie2);
		r.caja(x, y, w, medio, 0, t.pie, media, false);
		r.caja(x, y + medio - 7, w - 7, 14, 7, media, t.pie2, false);
		r.caja(x + w - 14, y + medio, 14, 7, 0, media, t.pie2, false);
		r.caja(CORTE - .5F, y, .5F, h, 0, ARGB.color(150, t.filo));
		r.p.caja(r.u(x, true), r.u(y, false), 2 * w, 8, 0, 0x30000000, 0, false);
		float filo = HASTA + 2.5F;
		r.caja(IZQUIERDA, filo, ANCHO, .5F, 0, ARGB.color(90, t.filo));
		if (PestanasPropias.primera() != null) {
			r.caja(IZQUIERDA, DESDE - 3.5F, ANCHO, .5F, 0, ARGB.color(90, t.filo));
		}
	}

	/** El personaje, de cuerpo entero, en su escenario. */
	private static final int[] RETRATO = {18, 19, 74, 99};

	private static void retrato(Recipiente r) {
		Tinte t = r.tinte;
		float x = RETRATO[0] - .5F, y = RETRATO[1] - .5F, w = RETRATO[2] - RETRATO[0] + 1, h = RETRATO[3] - RETRATO[1] + 1;
		r.caja(x, y, w, h, 3.2F, ARGB.srgbLerp(.10F, t.cabecera, 0xFFFFFFFF), ARGB.srgbLerp(.35F, t.cabecera2, t.pie2), false);
		r.p.imagenDe("escena/brillo", r.u(x - 8, true), r.u(y, false), 144, 160, ARGB.color(120, t.cielo));
		r.p.imagenDe("escena/brillo", r.u(x + 7, true), r.u(y + h - 15, false), 86, 20, 0xA0000000);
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
