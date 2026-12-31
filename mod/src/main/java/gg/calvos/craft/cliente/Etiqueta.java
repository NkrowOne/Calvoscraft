package gg.calvos.craft.cliente;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * La descripción de lo que se señala en los menús del servidor: una tarjeta con su diseño, al lado del panel y a la altura del ratón.
 * La de Minecraft sale encima del ratón y tapa justo lo que se está leyendo.
 */
public final class Etiqueta {
	/** Lo que sobresale el marco del dibujo por cada lado del cofre. */
	private static final int MARCO = 4;
	/** Y por arriba, el más alto: el de los puestos, con su toldo (herramientas/puesto.py). */
	private static final int TOLDO = 17;
	private static final int FONDO = 0xF5101A35, BORDE = 0xFF3A5EA0;
	private static final float HUECO = 8, MARGEN = 6, AIRE = 11, COMODO = 250, MINIMO = 130;

	private Etiqueta() {
	}

	/** Si ese punto queda fuera del panel de un menú del servidor. */
	public static boolean fuera(int izquierda, int arriba, int ancho, int alto, double x, double y) {
		return x < izquierda - MARCO || x >= izquierda + ancho + MARCO || y < arriba - TOLDO || y >= arriba + alto + MARCO;
	}

	/** @return si ya no debe salir la de Minecraft */
	public static boolean pintar(AbstractContainerScreen<?> pantalla, Slot hueco, GuiGraphicsExtractor g, int izquierda, int ancho, int raton) {
		if (!MenusPropios.es(pantalla)) {
			return false;
		}
		if (hueco == null || !hueco.hasItem() || !pantalla.getMenu().getCarried().isEmpty() || BotonesDibujados.evidente(hueco)) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		ItemStack i = hueco.getItem();
		List<Component> lineas = Screen.getTooltipFromItem(mc, i);
		if (lineas.isEmpty()) {
			return true;
		}
		if (i.getTooltipImage().isPresent()) {
			// Un saco enseña lo que lleva dentro: eso solo lo dibuja Minecraft. Fuera del panel también.
			g.setTooltipForNextFrame(mc.font, lineas, i.getTooltipImage(), izquierda + ancho + MARCO - 6, raton, i.get(DataComponents.TOOLTIP_STYLE));
			return true;
		}
		g.nextStratum();
		Pintor p = new Pintor(g);
		float u = p.unidad();
		junto(p, lineas, (izquierda - MARCO) / u, (izquierda + ancho + MARCO) / u, raton / u);
		p.fin();
		return true;
	}

	/** Lo que cabe a los lados de un panel. */
	static boolean cabe(Pintor p, float izquierda, float derecha) {
		return Math.max(izquierda, p.ancho - derecha) - HUECO - MARGEN >= MINIMO;
	}

	/** A la derecha del panel; si allí hay poco sitio y a la izquierda hay más, a la izquierda. La primera línea es el nombre. */
	static void junto(Pintor p, List<Component> lineas, float izquierda, float derecha, float centro) {
		float der = p.ancho - derecha - HUECO - MARGEN, izq = izquierda - HUECO - MARGEN;
		boolean alla = der < MINIMO && izq > der;
		float sitio = Math.clamp(alla ? izq : der, MINIMO, COMODO) - 2 * AIRE;
		List<VentanaPropia.Parrafo> parrafos = new ArrayList<>();
		float w = 0, h = 2 * AIRE - 5;
		for (int n = 0; n < lineas.size(); n++) {
			Component c = lineas.get(n);
			if (c.getString().isBlank()) {
				parrafos.add(null);
				h += 7;
				continue;
			}
			if (n == 0) {
				c = Component.empty().withStyle(ChatFormatting.BOLD).append(c);
			}
			VentanaPropia.Parrafo q = new VentanaPropia.Parrafo(p, c, sitio);
			parrafos.add(q);
			w = Math.max(w, q.ancho());
			h += q.alto() + (n == 0 && lineas.size() > 1 ? 3 : 0);
		}
		w += 2 * AIRE;
		float x = alla ? izquierda - HUECO - w : Math.min(derecha + HUECO, p.ancho - w - MARGEN);
		float y = Math.max(MARGEN, Math.min(centro - Math.min(h / 2, 24), p.alto - h - MARGEN));
		caja(p, x, y, w, h);
		y += AIRE - 3;
		for (int n = 0; n < parrafos.size(); n++) {
			VentanaPropia.Parrafo q = parrafos.get(n);
			if (q == null) {
				y += 7;
				continue;
			}
			q.pintar(p, x + AIRE, y, w);
			y += q.alto() + (n == 0 ? 3 : 0);
		}
	}

	static void caja(Pintor p, float x, float y, float w, float h) {
		p.caja(x - 1, y + 2, w + 2, h + 1, 10, 0x55000000);
		p.caja(x, y, w, h, 9, FONDO);
		p.borde(x, y, w, h, 9, 1, BORDE);
	}
}
