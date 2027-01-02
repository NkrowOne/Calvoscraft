package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Conjunta;
import gg.calvos.craft.juego.Repertorio.Ficha;
import gg.calvos.craft.juego.Repertorio.Ritmo;
import gg.calvos.craft.juego.Tema;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Mientras se toca un instrumento, abajo a la derecha: qué se está tocando y las teclas para cambiar de canción, de manera de tocar o dejarlo. Es igual para todos ({@link Solista}).
 * Los textos empiezan todos a la misma altura, y las teclas quedan fuera, a su izquierda.
 */
final class Salida {
	/** Lo que separa de los bordes, lo que mide de alto una tecla y lo que hay entre dos líneas. */
	private static final int BORDE = 18, TECLA = 17, LINEA = 23;

	private static float alfa, sitio, titulo;
	private static long antes;

	private Salida() {
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "dejar_de_tocar"), Salida::dibujar);
	}

	private static float acerca(float a, float b, float cuanto) {
		return a + (b - a) * Math.min(1, cuanto);
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - antes) / 1000F, 0, .1F);
		antes = ahora;
		boolean ve = Solista.conTeclas();
		alfa = acerca(alfa, ve ? 1 : 0, dt * (ve ? 5 : 9));
		if (alfa < .02F || Minecraft.getInstance().gui.screen() != null || Solista.cuantas() == 0) {
			return;
		}
		Pintor p = new Pintor(g);
		p.alfa = alfa;
		Ficha f = Solista.ficha();
		Ritmo ritmo = Solista.ritmo();
		Options o = Minecraft.getInstance().options;
		String manera = Solista.otraManera(), cuantas = Solista.cual() + " de " + Solista.cuantas();
		Tema otra = Banda.otraParte();
		boolean juntos = Banda.mio() != null;
		// Si alguien invita a tocar con él, esa tecla es para unirse.
		String[] dice = {Banda.oferta() != null ? "" : "Otra canción", juntos ? otra == null ? "" : "Cambiar a " + Conjunta.de(otra).parte(otra).suya : manera == null ? "" : "Cambiar a " + manera, "Dejar de tocar"};
		KeyMapping[] teclas = {o.keySwapOffhand, o.keyDrop, o.keyShift};
		float ancho = Math.max(p.mide("gruesa_18", f.titulo()), p.mide("fina_14", f.autor()));
		for (String d : dice) {
			ancho = Math.max(ancho, p.mide("gruesa_13", d));
		}
		ancho = Math.max(ancho, p.mide("gruesa_13", dice[0]) + 10 + p.mide("fina_14", cuantas));
		// Con otro título, los textos no dan un salto: se apartan.
		sitio = sitio == 0 || alfa < .1F ? ancho : acerca(sitio, ancho, dt * 14);
		// Mientras se enseña en grande, aquí no se repite.
		titulo = acerca(titulo, Solista.enGrande() ? 0 : 1, dt * 6);
		float x = p.ancho - BORDE - sitio, y = p.alto - BORDE;
		p.velo(x - 120, y - 158, sitio + 230, 250, Luces.opaco(Luces.VELO, .66F));
		for (int i = dice.length - 1; i >= 0; i--) {
			if (dice[i].isEmpty()) {
				continue;
			}
			// En una canción, las manos están ocupadas: esa tecla no cambia nada.
			float vale = i == 1 && !juntos && Solista.enCancion() ? .35F : 1;
			tecla(p, teclas[i].getTranslatedKeyMessage().getString().replaceFirst(" (izdo|dcho|izquierda|derecha)\\.?$", ""), x - 11, y, vale);
			Luces.flota(p, "gruesa_13", dice[i], x, y, Luces.CLARO, .92F * vale);
			if (i == 0) {
				Luces.flota(p, "fina_14", cuantas, x + p.mide("gruesa_13", dice[0]) + 10, y, Luces.CLARO, .7F);
			}
			y -= LINEA;
		}
		y -= 5;
		if (!f.autor().isEmpty()) {
			Luces.flota(p, "fina_14", f.autor(), x, y, Luces.BLANCO, .88F * titulo);
			y -= 18;
		}
		Luces.flota(p, "gruesa_18", f.titulo(), x, y, Luces.BLANCO, titulo);
		if (ritmo != null) {
			Luces.etiqueta(p, ritmo, x, y - 23, titulo);
		}
		p.fin();
	}

	/** Una tecla que acaba en «der», con su letra en el centro. */
	static void tecla(Pintor p, String cual, float der, float y, float ve) {
		float mide = p.mide("gruesa_10", cual), ancho = Math.max(TECLA, mide + 12), x = der - ancho;
		p.caja(x, y - TECLA + 4.5F, ancho, TECLA, 5, Luces.opaco(Luces.BLANCO, .16F * ve));
		p.borde(x, y - TECLA + 4.5F, ancho, TECLA, 5, 1.1F, Luces.opaco(Luces.CLARO, .7F * ve));
		Luces.flota(p, "gruesa_10", cual, x + (ancho - mide) / 2, y - .5F, Luces.BLANCO, .95F * ve);
	}
}
