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
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTab.Type;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

/**
 * El modo creativo, con el reparto de Minecraft: las pestañas, en sus dos filas, encima y debajo de la lista, pero dentro de la ventana; el nombre de la elegida, sobre la lista; y los objetos de la ciudad, en una pestaña más, al lado del inventario.
 * Las medidas van en puntos de la interfaz del juego y cuentan desde donde empieza el dibujo de Minecraft (leftPos, topPos).
 */
public final class Creativo {
	/** Dónde empieza la ventana, contando lo que mide la cabecera de las demás; cuánto baja lo del jugador, lo que se alarga para la segunda fila de pestañas, y cuánto van a la derecha las casillas, para que queden en el centro y las de la lista encima de las del jugador. */
	static final int CONTENIDO = 1, BAJA = 5, FALDON = 23, LATERAL = 9;
	/** Dónde empieza y acaba lo que hay entre las dos filas de pestañas. */
	private static final float ARRIBA = -3, ABAJO = 142;
	/** Los márgenes de dentro, y dónde se apoya el nombre de la pestaña. */
	static final float IZQUIERDA = 17.5F, DERECHA = 187.5F, RENGLON = 11;
	/** Las pestañas: dónde empiezan y acaban, lo que hay de una a otra como mucho, lo que mide cada una, lo que sobresale la elegida y lo que separa las del final, como en Minecraft. */
	private static final float PRIMERA = 2, ULTIMA = 193, PASO = 27, AIRE = 2, ALTO = 22, ASOMA = 2.5F, HUECO = 4;
	/** El buscador: lo que mide y dónde empieza a escribirse. */
	private static final float BUSCA = 84, BUSCA_ALTO = 15, LUPA = 18;
	/** Lo que ocupan las flechas para pasar de página, si algún mod añade sus pestañas. */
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

	/** Si algún mod ha añadido pestañas: no caben con las de Minecraft y van en otra página. */
	private static boolean hojas(AbstractContainerScreen<?> s) {
		return CreativeModeTabs.tabs().stream().anyMatch(t -> ((FabricCreativeModeInventoryScreen) s).getPage(t) > 0);
	}

	// ---- Las pestañas ----

	private static boolean arriba(CreativeModeTab t) {
		return t.row() == CreativeModeTab.Row.TOP && !PestanasPropias.es(t);
	}

	/** El orden en su fila. La nuestra va justo delante del inventario. */
	private static float orden(CreativeModeTab t) {
		return PestanasPropias.es(t) ? 5.5F : t.column();
	}

	/** Si va al final de su fila, separada de las demás. */
	private static boolean alFinal(CreativeModeTab t) {
		return t.isAlignedRight() || PestanasPropias.es(t);
	}

	/** Si esa pestaña está en la página que se ve. */
	public static boolean visible(AbstractContainerScreen<?> s, CreativeModeTab t) {
		FabricCreativeModeInventoryScreen f = (FabricCreativeModeInventoryScreen) s;
		return t.shouldDisplay() && (t.isAlignedRight() || f.getPage(t) == f.getCurrentPage());
	}

	/** Dónde empieza y lo que mide de ancho. */
	private static float[] sitio(AbstractContainerScreen<?> s, CreativeModeTab t) {
		List<CreativeModeTab> fila = CreativeModeTabs.tabs().stream().filter(q -> arriba(q) == arriba(t) && visible(s, q)).sorted(Comparator.comparingDouble(Creativo::orden)).toList();
		float paso = Math.min(PASO, (ULTIMA - PRIMERA - HUECO + AIRE) / fila.size());
		int n = fila.indexOf(t);
		return new float[]{alFinal(t) ? ULTIMA + AIRE - paso * (fila.size() - n) : PRIMERA + paso * n, paso - AIRE};
	}

	/** @param x desde donde empieza la ventana, e y, igual */
	public static boolean encima(AbstractContainerScreen<?> s, CreativeModeTab t, double x, double y) {
		float[] m = sitio(s, t);
		return x >= m[0] - AIRE / 2 && x < m[0] + m[1] + AIRE / 2 && (arriba(t) ? y >= ARRIBA - ALTO - ASOMA && y < ARRIBA : y >= ABAJO && y < ABAJO + ALTO + ASOMA);
	}

	/** Su nombre, al pasar por encima. @return si el ratón está ahí */
	public static boolean rotulo(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, CreativeModeTab t, int raton, int altura) {
		if (!encima(s, t, raton - ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), altura - ((AbstractContainerScreenAccessor) s).calvoscraft$arriba())) {
			return false;
		}
		String nota = PestanasPropias.es(t) ? "Armas, instrumentos, juguetes, gorros y tus fotos" : t.getType() == Type.HOTBAR ? guardadas(Minecraft.getInstance().options.keySaveHotbarActivator, Minecraft.getInstance().options.keyLoadHotbarActivator) : null;
		g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, nota == null ? List.of(Component.literal(nombre(t))) : List.of(Component.literal(nombre(t)), Component.literal(nota).withColor(0xB4BED6)), raton, altura);
		return true;
	}

	static String nombre(CreativeModeTab t) {
		return t.getType() == Type.INVENTORY ? "Inventario" : t.getDisplayName().getString();
	}

	public static void clase(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, CreativeModeTab t, boolean elegida, int raton, int altura) {
		int x = ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), y = ((AbstractContainerScreenAccessor) s).calvoscraft$arriba();
		float[] m = sitio(s, t);
		boolean arriba = arriba(t), encima = !elegida && encima(s, t, raton - x, altura - y);
		float alto = elegida ? ALTO + ASOMA : ALTO, a = 2 * (x + m[0]), b = 2 * (y + (arriba ? ARRIBA - alto : ABAJO)), w = 2 * m[1], h = 2 * alto;
		Pintor p = Pintor.enPuntos(g);
		Tinte c = Recipiente.color();
		float hilo = p.hilo();
		// El lado que toca la lista no se redondea: se dibuja más larga y se recorta. La elegida, del color de la lista, tapa además la raya que las separa.
		float mas = 16, tapa = elegida ? 1 : 0;
		p.recortar(a - 2, arriba ? b - 2 : b - tapa, w + 4, h + 2 + tapa);
		float d = arriba ? b : b - mas;
		int dentro = arriba ? c.cuerpo : c.cuerpo2;
		if (elegida) {
			p.caja(a - hilo, d - hilo, w + 2 * hilo, h + mas + 2 * hilo, 9 + hilo, c.filo);
			p.caja(a, d, w, h + mas, 9, dentro);
		} else {
			p.caja(a, d, w, h + mas, 9, ARGB.color(encima ? 190 : 90, dentro));
			p.borde(a, d, w, h + mas, 9, hilo, ARGB.color(encima ? 170 : 60, c.contorno));
		}
		p.sinRecortar();
		if (elegida) {
			p.caja(a + 12, arriba ? b + 3 : b + h - 3 - 2 * hilo, w - 24, 2 * hilo, hilo, Recipiente.ORO);
		}
		float cx = a + w / 2, cy = b + h / 2 + (arriba ? 1 : -1);
		if (PestanasPropias.es(t)) {
			p.imagenDe("recipiente/emblema", cx - 17, cy - 17, 34, 0xFFFFFFFF);
		} else {
			p.objeto(t.getIconItem(), cx, cy, 32);
		}
		p.fin();
		if (encima) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	// ---- El fondo y el nombre de la pestaña ----

	/** Las dos franjas de las pestañas, más oscuras, y entre ellas, lo de dentro. */
	static void fondo(Recipiente r, float x, float y, float w, float h) {
		Tinte t = r.tinte;
		int noche = ARGB.srgbLerp(.30F, t.pie2, 0xFF0F172D);
		r.caja(x, y, w, h, 7, noche);
		r.caja(x, ARRIBA, w, ABAJO - ARRIBA, 0, t.cuerpo, t.cuerpo2, false);
		float hilo = r.p.hilo();
		r.p.caja(r.u(x, true), r.u(ARRIBA, false) - hilo, 2 * w, hilo, 0, t.filo);
		r.p.caja(r.u(x, true), r.u(ABAJO, false), 2 * w, hilo, 0, t.filo);
		CreativeModeTab e = elegida(r);
		float hasta = DERECHA - (e.getType() == Type.SEARCH ? BUSCA + 4 : hojas(r.pantalla) ? HOJAS + 4 : 0);
		String grupo = PestanasPropias.es(e) ? PestanasPropias.grupo(r.hueco(0).getItem()) : null;
		if (grupo != null) {
			r.aLaDerecha("gruesa_13", grupo, hasta, RENGLON - .5F, t.rotulo);
		}
		if (PestanasPropias.es(e)) {
			r.p.imagen("logo", r.u(IZQUIERDA, true), r.u(RENGLON, false) - 23, 138, 30, 0xFFFFFFFF);
		} else {
			r.desde("gruesa_18", nombre(e), IZQUIERDA, RENGLON, hasta - IZQUIERDA, Recipiente.BLANCO);
		}
	}

	/** Con qué teclas se guarda la barra y se recupera después. El modpack las deja sin asignar, porque chocaban con las suyas. */
	private static String guardadas(KeyMapping guarda, KeyMapping carga) {
		return guarda.isUnbound() || carga.isUnbound() ? "Asigna sus teclas en Opciones > Controles" : "Guardar: " + tecla(guarda) + " + número · Cargar: " + tecla(carga) + " + número";
	}

	private static String tecla(KeyMapping k) {
		return k.getTranslatedKeyMessage().getString();
	}

	/** Coloca el buscador y, si las hay, las flechas de las páginas. El juego los crea antes de elegir la clase. */
	public static void colocar(AbstractContainerScreen<?> s) {
		if (!Recipiente.lleva(s)) {
			return;
		}
		int x = ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda(), medio = ((AbstractContainerScreenAccessor) s).calvoscraft$arriba() + 7;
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
				r.llevar(ARMADURA + i, 60 + 18 * i, 25);
			}
			r.llevar(MANO, 138, 25);
			r.llevar(ELIMINAR, 162, 25);
			return;
		}
		for (int i = 0; i < 45; i++) {
			r.llevar(i, 9 + LATERAL + 18 * (i % 9), 18 + 18 * (i / 9));
		}
	}

	static void pintar(Recipiente r) {
		Tinte t = r.tinte;
		if (elegida(r).getType() == Type.SEARCH) {
			float ancho = BUSCA - (hojas(r.pantalla) ? HOJAS : 0);
			Recipiente.buscador(r.p, t, r.u(DERECHA - BUSCA, true), r.u(7 - BUSCA_ALTO / 2, false), 2 * ancho, 2 * BUSCA_ALTO, true, nada(r), r.p.hilo());
		}
		if (inventario(r)) {
			retrato(r);
			Slot s = r.hueco(ELIMINAR);
			r.casilla(s.x - 1, s.y - 1, 0xFFE39AA4, 0x90FFD5DA);
			r.p.imagenDe("recipiente/figura/papelera", r.u(s.x + .5F, true), r.u(s.y + .5F, false), 30, 0xFFFFFFFF);
			r.aLaDerecha("gruesa_13", "Eliminar", s.x + 17, s.y - 4.5F, t.rotulo);
			return;
		}
		if (nada(r)) {
			r.hueco(8.5F + LATERAL, 17.5F, 161, LISTA - 1, 3.2F);
			r.aviso(8.5F + LATERAL + 80.5F, 17.5F + LISTA / 2F, 150, "Ningún objeto lleva ese nombre.", "Prueba con otra palabra.");
		}
		r.caja(BARRA, 17.5F, GROSOR, LISTA - 1, GROSOR / 2F, 0x38000000);
	}

	/** El personaje, de cintura para arriba, en su escenario. */
	private static final int[] RETRATO = {18, 16, 53, 50};

	private static void retrato(Recipiente r) {
		Tinte t = r.tinte;
		float x = RETRATO[0] - .5F, y = RETRATO[1] - .5F, w = RETRATO[2] - RETRATO[0] + 1, h = RETRATO[3] - RETRATO[1] + 1;
		r.caja(x, y, w, h, 3.2F, ARGB.srgbLerp(.10F, t.cabecera, 0xFFFFFFFF), ARGB.srgbLerp(.35F, t.cabecera2, t.pie2), false);
		r.p.imagenDe("escena/brillo", r.u(x - 6, true), r.u(y - 8, false), 96, 96, ARGB.color(120, t.cielo));
		r.borde(x, y, w, h, 3.2F, r.p.hilo() / 2, ARGB.color(130, t.contorno));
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
