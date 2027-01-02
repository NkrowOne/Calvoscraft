package gg.calvos.craft.cliente;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;

/**
 * Los mensajes que salen encima de la barra de objetos: letras perfiladas sobre una sombra que se deshace y, debajo, un filo dorado que se apaga hacia los lados.
 * Sin recuadro ni fondo ovalado, a propósito.
 */
public final class AvisoDeAbajo {
	private static final int SOMBRA = 0x8C22325C, PERFIL = 0x1B2645, ORO = 0xFFFFC94D;
	/** El perfil de las letras, en puntos de la interfaz. */
	private static final float GROSOR = 0.75F;
	/** Lo que sobresale el filo por cada lado del texto y lo que mide como poco, en medios puntos. */
	private static final float SALE = 34, MINIMO = 200;

	private AvisoDeAbajo() {
	}

	/** @param centro y arriba, donde empieza la línea, en puntos @param color el del juego, que trae lo que le queda por apagarse */
	public static void dibujar(GuiGraphicsExtractor g, Font f, Component texto, float centro, int arriba, int color) {
		int w = f.width(texto);
		if (w == 0) {
			return;
		}
		float medio = Math.max(w + SALE, MINIMO / 2);
		Pintor p = Pintor.enPuntos(g);
		p.alfa = ARGB.alpha(color) / 255F;
		p.velo(2 * centro - medio * 1.45F, 2 * arriba - 16, medio * 2.9F, 52, SOMBRA);
		p.caja(2 * centro - medio, 2 * arriba + 24, medio, 2, 0, ORO & 0xFFFFFF, ORO, true);
		p.caja(2 * centro, 2 * arriba + 24, medio, 2, 0, ORO, ORO & 0xFFFFFF, true);
		p.fin();
		FormattedCharSequence letras = texto.getVisualOrderText(), detras = salida -> letras.accept((i, s, c) -> salida.accept(i, s.withColor(PERFIL), c));
		int perfil = ARGB.color(ARGB.alpha(color), PERFIL);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				if (dx != 0 || dy != 0) {
					escribir(g, f, detras, centro - w / 2F + dx * GROSOR, arriba + dy * GROSOR, perfil);
				}
			}
		}
		escribir(g, f, letras, centro - w / 2F, arriba, color);
	}

	private static void escribir(GuiGraphicsExtractor g, Font f, FormattedCharSequence t, float x, float y, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.text(f, t, 0, 0, color, false);
		g.pose().popMatrix();
	}
}
