package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** Mientras se toca un instrumento, cómo se deja: la tecla y lo que hace, pequeño y en una esquina. Es la misma para todos ({@link Solista}). */
final class Salida {
	/** Lo que separa de los bordes, lo que mide de alto la tecla y lo que se sigue viendo al callar, en milésimas. */
	private static final int BORDE = 16, TECLA = 17, SE_QUEDA = 2200;
	private static final String DICE = "Dejar de tocar";

	private static float alfa;
	private static long antes;

	private Salida() {
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "dejar_de_tocar"), Salida::dibujar);
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - antes) / 1000F, 0, .1F);
		antes = ahora;
		boolean toca = Solista.ocupado() || Solista.quieta() < SE_QUEDA && Solista.haTocado();
		alfa += ((toca ? 1 : 0) - alfa) * Math.min(1, dt * (toca ? 4 : 9));
		if (alfa < .02F || Minecraft.getInstance().gui.screen() != null) {
			return;
		}
		Pintor p = new Pintor(g);
		p.alfa = alfa;
		String tecla = Solista.teclaDeDejarlo();
		float ancho = p.mide("gruesa_10", tecla) + 14, x = p.ancho - BORDE - p.mide("gruesa_13", DICE), y = p.alto - BORDE;
		p.velo(x - ancho - 40, y - 34, p.ancho - x + ancho + 60, 56, Luces.opaco(Luces.VELO, .45F));
		p.caja(x - ancho - 8, y - TECLA + 4.5F, ancho, TECLA, 5, Luces.opaco(Luces.BLANCO, .16F));
		p.borde(x - ancho - 8, y - TECLA + 4.5F, ancho, TECLA, 5, 1.1F, Luces.opaco(Luces.CLARO, .7F));
		Luces.flota(p, "gruesa_10", tecla, x - ancho - 1, y - .5F, Luces.BLANCO, .95F);
		Luces.flota(p, "gruesa_13", DICE, x, y, Luces.CLARO, .9F);
		p.fin();
	}
}
