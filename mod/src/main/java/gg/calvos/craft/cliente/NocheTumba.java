package gg.calvos.craft.cliente;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import java.util.Optional;

/** El menú de la tumba se mueve un poco: tiemblan las velas y pasan luciérnagas. El dibujo quieto es de herramientas/generar_menu_tumba.py. */
public final class NocheTumba {
	/** Las tres llamas, en píxeles del cofre. */
	private static final float[][] VELAS = {{13.5F, 27}, {18.2F, 29.2F}, {32.7F, 26.5F}};
	private static final int LUCIERNAGAS = 7;

	private NocheTumba() {
	}

	static boolean es(AbstractContainerScreen<?> pantalla, String letra) {
		return pantalla.getTitle().visit((estilo, texto) -> estilo.getFont() instanceof FontDescription.Resource r && r.id().getPath().equals(letra) ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent();
	}

	/** Con el origen en la esquina del cofre. */
	public static void pintar(AbstractContainerScreen<?> pantalla, GuiGraphicsExtractor g) {
		if (!es(pantalla, "tumba")) {
			return;
		}
		double t = System.currentTimeMillis() % 3_600_000 / 1000.0;
		Pintor p = new Pintor(g);
		for (int i = 0; i < VELAS.length; i++) {
			float luz = (float) (0.75 + 0.15 * Math.sin(t * 7.3 + i * 2.1) + 0.1 * Math.sin(t * 17.9 + i * 4.7));
			float x = VELAS[i][0], y = VELAS[i][1];
			punto(p, x, y, 5.5F * luz, 0x14FFB450);
			punto(p, x, y, 3.2F * luz, 0x2AFFC060);
			punto(p, x + (float) Math.sin(t * 5 + i) * 0.2F, y - 0.3F, 0.9F * luz, 0xD0FFF0B0);
		}
		for (int i = 0; i < LUCIERNAGAS; i++) {
			float x = (float) (40 + i * 20.5 + 7 * Math.sin(t * (0.31 + i * 0.03) + i * 1.9) + 3 * Math.sin(t * 0.83 + i));
			float y = (float) (17 + 7 * Math.sin(t * (0.43 + i * 0.05) + i * 2.7) + 2 * Math.cos(t * 1.1 + i));
			p.alfa = (float) Math.pow(Math.max(0, Math.sin(t * (0.7 + i * 0.07) + i * 1.3)), 1.5);
			punto(p, x, y, 2.6F, 0x24D8FF7A);
			punto(p, x, y, 1.4F, 0x4CD8FF7A);
			punto(p, x, y, 0.55F, 0xFFF4FFC0);
		}
		p.fin();
	}

	static void punto(Pintor p, float x, float y, float r, int color) {
		float u = p.unidad();
		p.caja((x - r) / u, (y - r) / u, 2 * r / u, 2 * r / u, r / u, color);
	}
}
