package gg.calvos.craft.cliente;

import com.google.gson.JsonArray;
import gg.calvos.craft.ciudad.Boceto;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** El menú de la Calvomática se mueve: corren las bombillas del cartel, brillan las cápsulas y pasa un reflejo por el botón. El dibujo quieto es de herramientas/generar_menu_calvomatica.py. */
public final class LucesMaquina {
	private static JsonArray luces;
	/** Donde chispean el cristal y las monedas, en píxeles del cofre. */
	private static final float[][] CHISPAS = {{34, 27}, {58, 33}, {46, 41}, {27.5F, 103.5F}, {41, -4}, {85, 95}, {7, 95}, {51, -5}};

	private LucesMaquina() {
	}

	/** Con el origen en la esquina del cofre. */
	public static void pintar(AbstractContainerScreen<?> pantalla, GuiGraphicsExtractor g) {
		if (!NocheTumba.es(pantalla, "calvomatica")) {
			return;
		}
		if (luces == null) {
			luces = Boceto.json("menu_calvomatica.json").getAsJsonArray("luces");
		}
		double t = System.currentTimeMillis() % 3_600_000 / 1000.0;
		Pintor p = new Pintor(g);
		for (int i = 0; i < luces.size(); i++) {
			float x = luces.get(i).getAsJsonArray().get(0).getAsFloat(), y = luces.get(i).getAsJsonArray().get(1).getAsFloat();
			// Un grupo de cada cuatro va encendido y da la vuelta al cartel.
			p.alfa = (float) Math.pow(0.5 + 0.5 * Math.cos((i - t * 5) * Math.PI / 2), 2);
			NocheTumba.punto(p, x, y, 2.6F, 0x40FFC850);
			NocheTumba.punto(p, x, y, 1.7F, 0x70FFDC78);
			NocheTumba.punto(p, x, y, 0.95F, 0xFFFFFCE8);
		}
		for (int i = 0; i < CHISPAS.length; i++) {
			double fase = (t * 0.55 + i * 0.37) % 1;
			if (fase < 0.35) {
				p.alfa = (float) Math.sin(fase / 0.35 * Math.PI);
				estrella(p, CHISPAS[i][0], CHISPAS[i][1], 2.6F * p.alfa);
			}
		}
		if (!pantalla.getTitle().getString().contains("Te faltan")) {
			reflejo(p, (float) (t % 3.2 / 0.7));
		}
		p.alfa = 1;
		p.fin();
	}

	private static void estrella(Pintor p, float x, float y, float r) {
		float u = p.unidad();
		NocheTumba.punto(p, x, y, r * 0.8F, 0x38FFFFFF);
		p.caja((x - r) / u, (y - 0.22F) / u, 2 * r / u, 0.44F / u, 0.22F / u, 0xE6FFFFFF);
		p.caja((x - 0.22F) / u, (y - r) / u, 0.44F / u, 2 * r / u, 0.22F / u, 0xE6FFFFFF);
	}

	/** Pasa de lado a lado del botón, inclinado; con más de 1, ya ha pasado. */
	private static void reflejo(Pintor p, float cuanto) {
		if (cuanto > 1) {
			return;
		}
		float u = p.unidad(), centro = 93 + 100 * cuanto - 10;
		p.alfa = 1;
		for (int f = 0; f < 18; f++) {
			float a = Math.max(94.5F, centro - f * 0.45F), b = Math.min(171.5F, centro + 9 - f * 0.45F);
			if (b > a) {
				p.caja(a / u, (87.6F + f) / u, (b - a) / u, 1 / u, 0, 0x48FFFFFF);
			}
		}
	}
}
