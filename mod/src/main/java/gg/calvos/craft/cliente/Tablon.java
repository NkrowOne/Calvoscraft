package gg.calvos.craft.cliente;

import java.util.Random;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;
import xaero.hud.minimap.BuiltInHudModules;

/**
 * Un tablón de madera y corcho con notas clavadas, al lado del minimapa (TarjetaMenu). Mide siempre lo mismo de alto y crece a lo ancho con sus notas.
 * Está dibujado con formas, sin imágenes: solo las figuras de textures/gui/titulo.
 */
final class Tablon {
	/** Lo que mide el tablón, menos que el minimapa de serie en cualquier ventana, y sus partes: el marco, el listón de abajo y lo que separa las notas. */
	static final float ALTO = 125, MARCO = 6, PIE = 28, NOTA = 84, SEPARA = 7;
	/** Los papeles y sus chinchetas. */
	private static final int[] PAPEL = {0xFFFFF4CF, 0xFFE4F1FF, 0xFFFBE3DC}, CHINCHETA = {0xFFE0463E, 0xFF3F7FD0, 0xFF4FA85A};
	private static final float[] GIRO = {-.022F, .018F, -.012F};
	static final int CREMA = 0xFFFFF1D6;
	static final int TINTA = 0xFF3A2A18;
	private static final int CANTO = 0xFF3A2212;
	private static final float JUNTO = 8;
	private static final boolean MINIMAPA = FabricLoader.getInstance().isModLoaded("xaerominimap");

	private Tablon() {
	}

	/** Lo que mide de ancho con esas notas. */
	static float ancho(int notas) {
		return 2 * MARCO + notas * NOTA + (notas + 1) * SEPARA;
	}

	/** La madera y el corcho, sin notas. El pie es el listón de abajo, donde va la tecla. */
	static void tabla(Pintor p, float x, float y, float w, float h) {
		p.caja(x + 2, y + 5, w, h - 1, 3, 0x66000000);
		p.caja(x, y, w, h, 3, CANTO);
		p.caja(x + 1, y + 1, w - 2, h - 3, 2, 0xFF9A6A3C, 0xFF6F4524, false);
		p.caja(x + 1, y + 1, w - 2, 1.3F, 0, 0x60FFE2B0);
		Random r = new Random(7); // Siempre el mismo dibujo.
		for (int i = 0; i < 16; i++) { // Las vetas.
			float veta = x + 4 + r.nextFloat() * (w - 40);
			p.caja(veta, i % 2 == 0 ? y + 2 + r.nextInt(3) : y + h - PIE + 3 + r.nextFloat() * (PIE - 9), 14 + r.nextInt(20), 1, 0, 0x28000000);
		}
		float cx = x + MARCO, cy = y + MARCO, cw = w - 2 * MARCO, ch = h - MARCO - PIE;
		p.caja(cx - 1, cy - 1, cw + 2, ch + 2, 0, CANTO);
		p.caja(cx, cy, cw, ch, 0, 0xFFC2925A, 0xFFB5834C, false);
		for (int i = 0; i < cw * .7F; i++) {
			p.caja(cx + 1 + r.nextInt(Math.round(cw - 4)), cy + 1 + r.nextInt(Math.round(ch - 4)), 2, 2, 0, r.nextBoolean() ? 0x309A6A38 : 0x2CFFE3B5);
		}
		// La sombra que echa el marco dentro.
		p.caja(cx, cy, cw, 5, 0, 0x60000000, 0, false);
		p.caja(cx, cy, 4, ch, 0, 0x40000000, 0, true);
	}

	/**
	 * Una nota, con su figura encima del texto. Por la izquierda, la primera empieza en {@code x + MARCO + SEPARA}, y todas, en {@code y + MARCO + 8}.
	 * @param cual el color del papel, el de la chincheta y lo torcida que está: 0, 1 o 2
	 * @param k lo que lleva puesta, de 0 a 1
	 */
	static void nota(Pintor p, String figura, String texto, float x, float y, float w, float h, int cual, float k) {
		float antes = p.alfa;
		p.alfa = antes * Math.min(1, k * 1.6F);
		// A un píxel por unidad, las letras torcidas se ven rotas.
		boolean recta = p.unidad() * Minecraft.getInstance().getWindow().getGuiScale() < 1.25F;
		p.girar(x + w / 2, y + h / 2, 1.22F - .22F * k, (recta ? 0 : GIRO[cual]) + .10F * (1 - k) * (cual == 1 ? 1 : -1));
		papel(p, w, h, cual);
		int lado = Math.round(Math.min(h * .60F, w - 18));
		p.imagenDe("escena/brillo", -lado * .45F, -h / 2 + 7 + lado * .82F, Math.round(lado * .9F), Math.round(lado * .28F), 0x70000000);
		p.figura(figura, -lado / 2F, -h / 2 + 7, lado);
		String[] lineas = partir(p, texto, w - 6);
		float base = lado / 2F + 3.5F + (lineas.length == 1 ? 3.5F : -2.5F);
		for (String l : lineas) {
			p.texto("gruesa_10", l, -p.mide("gruesa_10", l) / 2F, base, TINTA);
			base += 12;
		}
		chincheta(p, h, cual);
		p.soltar();
		p.alfa = antes;
	}

	/** El papel de una nota, vacío y alrededor del origen. */
	static void papel(Pintor p, float w, float h, int cual) {
		p.caja(-w / 2 + 2, -h / 2 + 3, w, h, 1, 0x55000000);
		p.caja(-w / 2, -h / 2, w, h, 1, PAPEL[cual], ARGB.srgbLerp(.08F, PAPEL[cual], 0xFF7A5A2A), false);
	}

	/** La que sujeta un papel de ese alto. */
	static void chincheta(Pintor p, float h, int cual) {
		p.caja(-4, -h / 2 - 3, 9, 9, 4.5F, 0x50000000);
		p.caja(-4.5F, -h / 2 - 5, 9, 9, 4.5F, CHINCHETA[cual], ARGB.srgbLerp(.35F, CHINCHETA[cual], 0xFF000000), false);
		p.caja(-2.5F, -h / 2 - 3.5F, 3, 3, 1.5F, 0xA0FFFFFF);
	}

	/** En una línea o en dos. */
	private static String[] partir(Pintor p, String texto, float w) {
		if (p.mide("gruesa_10", texto) <= w) {
			return new String[] {texto};
		}
		int corte = -1;
		for (int i = texto.indexOf(' '); i > 0 && p.mide("gruesa_10", texto.substring(0, i)) <= w; i = texto.indexOf(' ', i + 1)) {
			corte = i;
		}
		return corte < 0 ? new String[] {p.recortar("gruesa_10", texto, w)} : new String[] {texto.substring(0, corte), p.recortar("gruesa_10", texto.substring(corte + 1), w)};
	}

	/** Dónde empieza: a la derecha del minimapa y con su mismo borde superior, si está en esta esquina; si no, en la propia esquina. */
	static float[] sitio(Pintor p) {
		if (MINIMAPA) {
			float[] m = Mapa.caja();
			if (m != null && m[0] / p.unidad() < p.ancho / 4F && m[1] / p.unidad() < p.alto / 4F) {
				return new float[] {m[2] / p.unidad() + JUNTO, m[1] / p.unidad()};
			}
		}
		return new float[] {Tarjetas.MARGEN, Tarjetas.MARGEN};
	}

	/** Aparte, para que sin Xaero no se cargue. */
	private static final class Mapa {
		/** Lo que Xaero deja libre alrededor del marco, en los píxeles de su propio dibujo. */
		private static final float AIRE = 5;

		/** Izquierda, arriba y derecha del marco del minimapa, en puntos de la interfaz, o null si no se ve. */
		static float[] caja() {
			var sesion = BuiltInHudModules.MINIMAP.getCurrentSession();
			if (sesion == null || !sesion.isActive()) {
				return null;
			}
			var v = Minecraft.getInstance().getWindow();
			double escala = v.getGuiScale();
			int x = sesion.getEffectiveX(v.getGuiScaledWidth(), escala), y = sesion.getEffectiveY(v.getGuiScaledHeight(), escala), w = sesion.getWidth(escala);
			float aire = AIRE * w / sesion.getConfiguredWidth();
			return new float[] {x + aire, y + aire, x + w - aire};
		}
	}
}
