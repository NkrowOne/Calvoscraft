package gg.calvos.craft.cliente;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.util.ARGB;

/** El dibujo de la rueda de gestos de Emotecraft (tecla B) y de sus paneles. Solo cambia cómo se ven: las casillas, los clics y el orden son los suyos. */
public final class RuedaGestos {
	/** Lo que ocupa el nombre al pie de cada tarjeta. */
	private static final float PIE = 42;

	private RuedaGestos() {
	}

	/** Si esa casilla lleva nuestra tarjeta: la rueda redonda, que se elige en los ajustes de Emotecraft, se queda como es. */
	public static boolean esNuestra(Object casilla) {
		return Piel.sirve() && casilla.getClass().getSimpleName().equals("PlayerChooseSquareElement");
	}

	/** El fondo de una casilla, antes de que Emotecraft dibuje al personaje. */
	public static void tarjeta(GuiGraphicsExtractor g, AbstractWidget c, boolean ocupada) {
		float x = 2 * c.getX(), y = 2 * c.getY(), w = 2 * c.getWidth(), h = 2 * c.getHeight();
		VentanaPropia.tintar(Tinte.AZUL);
		Pintor p = Pintor.enPuntos(g);
		if (ocupada) {
			VentanaPropia.tarjeta(p, x, y, w, h, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.FILO, c.isHovered() ? 1 : 0, 0);
		} else {
			p.caja(x, y, w, h, 10, ARGB.color(c.isHovered() ? 0xE0 : 0xB0, VentanaPropia.PANEL2));
			p.borde(x, y, w, h, 10, c.isHovered() ? 1.5F : 1, ARGB.color(c.isHovered() ? 0xFF : 0x80, VentanaPropia.FILO));
		}
		p.fin();
	}

	/** Su número, que también es la tecla con la que se usa, y el nombre del gesto. @param nombre null si está vacía */
	static void rotulo(GuiGraphicsExtractor g, AbstractWidget c, int numero, String nombre, boolean encima) {
		float x = 2 * c.getX(), y = 2 * c.getY(), w = 2 * c.getWidth(), h = 2 * c.getHeight(), medio = x + w / 2;
		VentanaPropia.tintar(Tinte.AZUL);
		Pintor p = Pintor.enPuntos(g);
		if (nombre == null) {
			int color = encima ? VentanaPropia.BLANCO : VentanaPropia.SUAVE;
			p.caja(medio - 10, y + h / 2 - 9.5F, 20, 3, 1.5F, color);
			p.caja(medio - 1.5F, y + h / 2 - 18, 3, 20, 1.5F, color);
			p.centrado("gruesa_12", "Añadir gesto", medio, y + h / 2 + 26, w - 12, color);
		} else {
			p.caja(x + 1, y + h - 4 - PIE, w - 2, PIE, 9, ARGB.color(0, VentanaPropia.PANEL2), ARGB.color(0xF4, VentanaPropia.PANEL2), false);
			p.centrado("gruesa_12", nombre, medio, y + h - 12, w - 12, encima ? VentanaPropia.ORO : VentanaPropia.BLANCO);
		}
		p.caja(x + 6, y + 6, 18, 18, 6, ARGB.color(0xC8, VentanaPropia.PANEL2));
		p.centrado("gruesa_12", String.valueOf(numero), x + 15, y + 19, 18, encima ? VentanaPropia.ORO : VentanaPropia.BLANCO);
		p.fin();
	}

	/** El rótulo del número de página, que Emotecraft deja suelto entre las flechas. */
	static void pagina(GuiGraphicsExtractor g, float x, float y) {
		if (Piel.sirve()) {
			Pintor p = Pintor.enPuntos(g);
			p.centrado("fina_12", "Página", 2 * x, 2 * y - 16, 90, VentanaPropia.BLANCO);
			p.fin();
		}
	}

	/** Los paneles con texto de Emotecraft: la ayuda, los avisos y los menús que despliega. */
	public static boolean panel(GuiGraphicsExtractor g, int x, int y, int w, int h, float opaco) {
		if (!Piel.sirve()) {
			return false;
		}
		VentanaPropia.tintar(Tinte.AZUL);
		Pintor p = Pintor.enPuntos(g);
		p.caja(2 * x - 8, 2 * y - 4, 2 * w + 16, 2 * h + 10, 10, JuntoAlMapa.con(opaco, 0x60000000));
		p.caja(2 * x - 8, 2 * y - 6, 2 * w + 16, 2 * h + 10, 10, JuntoAlMapa.con(opaco, ARGB.color(0xF4, VentanaPropia.PANEL)), JuntoAlMapa.con(opaco, ARGB.color(0xF4, VentanaPropia.PANEL2)), false);
		p.borde(2 * x - 8, 2 * y - 6, 2 * w + 16, 2 * h + 10, 10, 1, JuntoAlMapa.con(opaco, VentanaPropia.FILO));
		p.fin();
		return true;
	}

	/** Las flechas que pasan de página. */
	public static boolean flecha(GuiGraphicsExtractor g, AbstractWidget b, boolean adelante) {
		if (!Piel.sirve()) {
			return false;
		}
		float lado = 30, cx = 2 * b.getX() + b.getWidth(), cy = 2 * b.getY() + b.getHeight();
		boolean encima = b.active && b.isHoveredOrFocused();
		VentanaPropia.tintar(Tinte.AZUL);
		Pintor p = Pintor.enPuntos(g);
		if (b.active) {
			VentanaPropia.macizo(p, cx - lado / 2, cy - lado / 2, lado, lado, VentanaPropia.AZUL, VentanaPropia.AZUL2, VentanaPropia.FILO_BOTON, encima ? 1 : 0, 0);
		}
		p.flecha(cx, cy - 1, 16, adelante ? 0 : 180, b.active ? VentanaPropia.BLANCO : ARGB.color(0x60, VentanaPropia.BLANCO));
		p.fin();
		return true;
	}
}
