package gg.calvos.craft.cliente;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.ErrorScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.WarningScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * La ventana de las pantallas de Minecraft y de los mods que solo ponían sus botones, sus textos y sus listas encima del juego.
 * Mide lo que hay y lo rodea: no mueve nada. Las formas y la letra de dentro son cosa de Piel.
 */
public final class Marco {
	/** Las que no tienen lista y también la llevan: preguntan o avisan de algo. */
	private static final List<Class<? extends Screen>> AVISOS = List.of(ConfirmScreen.class, AlertScreen.class, ErrorScreen.class, DisconnectedScreen.class, WarningScreen.class, DirectJoinServerScreen.class, ManageServerScreen.class);
	/** De los mods, las que ya traen su propio panel. */
	private static final List<String> CON_PANEL = List.of("de.maxhenkel.", "fi.dy.masa.", "xaero.", "snownee.", "mezz.", "io.github.kosmx.emotes.arch.screen.ingame.FastMenuScreen", "io.github.kosmx.emotes.arch.screen.ingame.PlaybackFadeScreen", "io.github.kosmx.emotes.arch.screen.components.PreviewScreen");

	private Marco() {
	}

	/** Al acabar de dibujar el fondo de una pantalla. */
	public static void dibujar(Screen s, GuiGraphicsExtractor g) {
		if (!Piel.activa() || s.isInGameUi() || Sociales.lleva(s) || CON_PANEL.stream().anyMatch(s.getClass().getName()::startsWith)) {
			return;
		}
		int x0 = s.width, y0 = s.height, x1 = 0, y1 = 0, lista = Integer.MAX_VALUE, pie = 0, titulo = 0;
		boolean pestanas = false, alLado = false;
		List<AbstractSelectionList<?>> listas = new ArrayList<>();
		for (GuiEventListener h : s.children()) {
			if (h instanceof AbstractSelectionList<?> l) {
				listas.add(l);
				x0 = Math.min(x0, l.getRowLeft() - 4);
				x1 = Math.max(x1, l.getRowRight() + 18);
				y0 = Math.min(y0, l.getY());
				y1 = Math.max(y1, l.getBottom());
				lista = Math.min(lista, l.getY());
				pie = Math.max(pie, l.getBottom());
			} else if (h instanceof TabNavigationBar b) {
				y0 = Math.min(y0, b.getY());
				pestanas = true;
				for (GuiEventListener t : b.children()) {
					if (t instanceof AbstractWidget w) {
						x0 = Math.min(x0, w.getX());
						x1 = Math.max(x1, w.getRight());
						lista = Math.min(lista, w.getBottom() + 2);
					}
				}
			} else if (h instanceof AbstractWidget w && w.visible && w.getWidth() > 0 && w.getRight() > 0 && w.getX() < s.width && w.getBottom() > 0 && w.getY() < s.height) {
				x0 = Math.min(x0, w.getX());
				x1 = Math.max(x1, w.getRight());
				y0 = Math.min(y0, w.getY());
				y1 = Math.max(y1, w.getBottom());
				alLado |= w.getClass().getSimpleName().equals("GuideWidget");
				if (w instanceof StringWidget t && titulo == 0 && t.getMessage().equals(s.getTitle())) {
					titulo = w.getBottom() + 7;
				}
			}
		}
		boolean conLista = pie > 0 || pestanas;
		if (x1 <= x0 || !conLista && AVISOS.stream().noneMatch(c -> c.isInstance(s))) {
			return;
		}
		x0 -= 14;
		x1 += 14;
		// Las de gestos tienen la lista en medio y su ayuda a la derecha: alrededor de todo, la ventana quedaría descentrada.
		boolean entera = alLado || x1 - x0 > s.width * .9F;
		if (entera) {
			x0 = 0;
			y0 = 0;
			x1 = s.width;
			y1 = s.height;
		} else {
			// Los rótulos que se escriben encima de un campo no son piezas de la pantalla: se les deja sitio.
			y0 = Math.max(3, y0 - (conLista || titulo > 0 ? 9 : 26));
			y1 = Math.min(s.height - 4, y1 + 11);
		}
		float x = 2 * x0, y = 2 * y0, w = 2 * (x1 - x0), h = 2 * (y1 - y0);
		VentanaPropia.tintar(Tinte.AZUL);
		Pintor p = Pintor.enPuntos(g);
		if (entera) {
			p.caja(x, y, w, h, 0, ARGB.color(238, VentanaPropia.PANEL), ARGB.color(238, VentanaPropia.PANEL2), false);
		} else {
			VentanaPropia.marco(p, x, y, w, h);
		}
		// Con dos listas a distinta altura no hay una cabecera común: cada una va en su hueco.
		boolean varias = listas.stream().mapToInt(AbstractSelectionList::getY).distinct().count() > 1;
		for (AbstractSelectionList<?> l : varias ? listas : List.<AbstractSelectionList<?>>of()) {
			VentanaPropia.hueco(p, 2 * l.getX() + 4, 2 * l.getY() - 4, 2 * l.getWidth() - 8, 2 * l.getHeight() + 8);
		}
		float cabeza = 2 * (conLista ? lista - 1 : titulo) - y;
		if (cabeza > 24 && !varias) {
			if (entera) {
				p.caja(x, y, w, cabeza, 0, VentanaPropia.AZUL, VentanaPropia.AZUL2, true);
			} else {
				VentanaPropia.cabecera(p, x, y, w, cabeza, null, 0, 0);
			}
			VentanaPropia.bajoCabecera(p, x, y + cabeza, w);
		}
		if (pie > 0 && !varias && 2 * pie < y + h - 20) {
			p.caja(x, 2 * pie + 1, w, 1, 0, VentanaPropia.LINEA);
		}
		p.fin();
	}

	/** Las rayas que separan la cabecera y el pie en las pantallas de Minecraft: las pone la ventana. */
	public static boolean sobra(Identifier dibujo) {
		return Piel.activa() && dibujo.getPath().endsWith("_separator.png") && dibujo.getPath().startsWith("textures/gui/");
	}

	/** La fila elegida de una lista: encendida con el color de la ventana. */
	public static boolean elegida(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (!Piel.activa()) {
			return false;
		}
		VentanaPropia.tintar(Tinte.AZUL);
		Pintor p = Pintor.enPuntos(g);
		p.caja(2 * x, 2 * y, 2 * w, 2 * h, 8, ARGB.srgbLerp(.12F, VentanaPropia.OTRO, 0xFFFFFFFF), VentanaPropia.OTRO2, false);
		p.borde(2 * x, 2 * y, 2 * w, 2 * h, 8, 1, ARGB.srgbLerp(.5F, VentanaPropia.OTRO, 0xFFFFFFFF));
		p.fin();
		return true;
	}
}
