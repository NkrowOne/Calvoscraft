package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Repertorio.Ritmo;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.util.ARGB;

/** Lo que comparten {@link Partitura} y {@link TecladoMusical} para dibujar sobre el juego sin ventanas: los textos sin caja, las motas de luz y la felicitación del final. */
final class Luces {
	static final int VELO = 0xFF050A18, CLARO = 0xFFDCE8FB, BLANCO = 0xFFFFFFFF, ORO = 0xFFFFE49A;
	/** El color de lo último que queda de aire, y en cuántos trozos se dibuja su anillo entero. */
	private static final int APURO = 0xFFFF8F6B, VUELTA = 56;
	/** Lo que separa la etiqueta del título. */
	private static final int ETIQUETA = 9;
	/** De la nota más grave a la más aguda. */
	private static final int[] COLORES = {0xFF6C9CFF, 0xFF55CBF4, 0xFF68E3AC, 0xFFFFD863, 0xFFFF9A75};
	private static final int MOTAS = 180;
	/** Lo que se queda «¡Muy bien!», en segundos. */
	static final float FIESTA = 3.6F;

	/** Dónde está cada mota, hacia dónde va, lo que mide y lo que le queda, de 1 a 0. */
	private final float[] x = new float[MOTAS], y = new float[MOTAS], vx = new float[MOTAS], vy = new float[MOTAS], mide = new float[MOTAS], vive = new float[MOTAS];
	private final int[] tinte = new int[MOTAS];
	private int ultima;
	private float lluvia;

	/** @param k de 0, la más grave, a 1, la más aguda */
	static int color(float k) {
		k = Math.clamp(k, 0, 1) * (COLORES.length - 1);
		int i = Math.min((int) k, COLORES.length - 2);
		return ARGB.srgbLerp(k - i, COLORES[i], COLORES[i + 1]);
	}

	static int opaco(int color, float cuanto) {
		return ARGB.color(Math.round(ARGB.alpha(color) * Math.clamp(cuanto, 0, 1)), color);
	}

	static int claro(int color, float cuanto) {
		return ARGB.srgbLerp(cuanto, color, BLANCO);
	}

	static float suave(float k) {
		k = Math.clamp(k, 0, 1);
		return k * k * (3 - 2 * k);
	}

	/** Un texto sin caja detrás, con su sombra. */
	static void flota(Pintor p, String letra, String texto, float x, float base, int color, float cuanto) {
		if (cuanto > .03F && !texto.isEmpty()) {
			p.texto(letra, texto, x + .7F, base + 1.3F, opaco(0xFF030713, cuanto * .85F));
			p.texto(letra, texto, x, base, opaco(color, cuanto));
		}
	}

	static void centrado(Pintor p, String letra, String texto, float cx, float base, int color, float cuanto) {
		flota(p, letra, texto, cx - p.mide(letra, texto) / 2F, base, color, cuanto);
	}

	/** Lo que mide la etiqueta que dice quién lleva el tiempo. */
	static float etiqueta(Pintor p, Ritmo r) {
		return p.mide("gruesa_13", r.nombre) + 16;
	}

	/** @param y la línea del título al que acompaña */
	static void etiqueta(Pintor p, Ritmo r, float x, float y, float ve) {
		float ancho = etiqueta(p, r);
		p.caja(x, y - 14.5F, ancho, 19, 9.5F, opaco(r.color, .26F * ve));
		p.borde(x, y - 14.5F, ancho, 19, 9.5F, 1, opaco(r.color, .8F * ve));
		flota(p, "gruesa_13", r.nombre, x + 8, y - .8F, claro(r.color, .7F), ve);
	}

	/** El nombre de lo que se toca y, debajo, una indicación. @param base la de la indicación */
	static void rotulo(Pintor p, String nombre, Ritmo ritmo, float ve, String dice, float veDice, float cx, float base) {
		if (Math.max(ve, veDice) < .03F) {
			return;
		}
		dice = p.recortar("fina_14", dice, p.ancho - 20);
		float titulo = p.mide("gruesa_18", nombre), lleva = ritmo == null ? 0 : ETIQUETA + etiqueta(p, ritmo), ancho = Math.max((titulo + lleva) * ve, p.mide("fina_14", dice) * veDice);
		if (!Repaso.sombrea()) {
			p.velo(cx - ancho / 2 - 60, base - 33 - 16 * ve, ancho + 120, 56 + 22 * ve, opaco(VELO, .5F * Math.max(ve, veDice)));
		}
		centrado(p, "gruesa_18", nombre, cx - lleva / 2, base - 17, BLANCO, ve);
		if (ritmo != null) {
			etiqueta(p, ritmo, cx + (titulo - lleva) / 2 + ETIQUETA, base - 17, ve);
		}
		centrado(p, "fina_14", dice, cx, base, BLANCO, veDice);
	}

	/** El aire de quien sopla: un anillo fino alrededor de la luz, que se va abriendo según se gasta. Solo se ve cuando ya falta bastante; con lo último, se enciende. */
	static void aliento(Pintor p, float cx, float cy, Aliento a, int color, long ahora) {
		float queda = a.queda(), ve = suave((.68F - queda) / .16F);
		if (ve < .02F) {
			return;
		}
		float apuro = suave((.3F - queda) / .2F), late = apuro * (.5F + .5F * (float) Math.sin(ahora / 58.0)), r = 13 + .9F * late;
		int suyo = ARGB.srgbLerp(apuro, claro(color, .45F), APURO), n = Math.max(2, Math.round(VUELTA * queda) + 1);
		p.borde(cx - r, cy - r, 2 * r, 2 * r, r, 1, opaco(ARGB.srgbLerp(.6F * apuro, CLARO, APURO), ve * (.16F + .2F * late)));
		if (queda < .01F) {
			return;
		}
		float[] x = new float[n], y = new float[n], grosor = new float[n], halo = new float[n];
		int[] luz = new int[n], tinte = new int[n];
		for (int k = 0; k < n; k++) {
			// Empieza arriba y da la vuelta hacia la derecha.
			double va = 2 * Math.PI * (queda * k / (n - 1) - .25);
			x[k] = cx + r * (float) Math.cos(va);
			y[k] = cy + r * (float) Math.sin(va);
			grosor[k] = 1.9F;
			halo[k] = 7;
			tinte[k] = opaco(suyo, ve * .95F);
			luz[k] = opaco(suyo, ve * (.3F + .25F * late));
		}
		p.luz(x, y, halo, luz, n);
		p.cinta(x, y, grosor, tinte, n);
		p.caja(x[n - 1] - 1.7F, y[n - 1] - 1.7F, 3.4F, 3.4F, 1.7F, opaco(claro(suyo, .5F), ve));
	}

	/** Salta una mota. @param brio lo deprisa que sale; @param deriva lo que se la lleva hacia la derecha, los dos en unidades por segundo */
	void salta(float x, float y, float brio, float deriva, int color) {
		ThreadLocalRandom azar = ThreadLocalRandom.current();
		int i = this.ultima = (this.ultima + 1) % this.x.length;
		double hacia = azar.nextDouble(2 * Math.PI);
		float corre = brio * (.3F + .7F * azar.nextFloat());
		this.x[i] = x;
		this.y[i] = y;
		this.vx[i] = (float) Math.cos(hacia) * corre + deriva;
		this.vy[i] = (float) Math.sin(hacia) * corre;
		this.mide[i] = 6 + 8 * azar.nextFloat();
		this.vive[i] = 1;
		this.tinte[i] = claro(color, .2F + .5F * azar.nextFloat());
	}

	/** Las mueve y las dibuja: frenan, suben un poco y se apagan. */
	void dibuja(Pintor p, float dt) {
		for (int i = 0; i < this.x.length; i++) {
			if (this.vive[i] <= 0) {
				continue;
			}
			this.vive[i] -= dt * 1.4F;
			this.vx[i] -= this.vx[i] * dt * 1.8F;
			this.vy[i] -= this.vy[i] * dt * 1.8F + 16 * dt;
			this.x[i] += this.vx[i] * dt;
			this.y[i] += this.vy[i] * dt;
			float k = Math.clamp(this.vive[i], 0, 1), punto = Math.max(1.6F, this.mide[i] * .13F) * (.6F + .4F * k);
			int m = Math.round(this.mide[i] * (.5F + .5F * k));
			p.imagenDe("escena/brillo", this.x[i] - m / 2F, this.y[i] - m / 2F, m, opaco(this.tinte[i], k));
			p.caja(this.x[i] - punto / 2, this.y[i] - punto / 2, punto, punto, punto / 2, opaco(BLANCO, k * .95F));
		}
	}

	/** «¡Muy bien!», con su lluvia de motas. @param lleva los segundos que hace que se terminó */
	void fiesta(Pintor p, float cx, float cy, float lleva, float dt, String dice) {
		float sale = suave(lleva / .3F), va = sale * (1 - suave((lleva - FIESTA + .7F) / .7F));
		if (va < .02F) {
			return;
		}
		// Un estallido al terminar y, después, una lluvia que se va apagando.
		boolean estalla = lleva < dt * .5F;
		this.lluvia += estalla ? 54 : lleva < 1.9F ? 46 * dt : 0;
		for (; this.lluvia > 1; this.lluvia--) {
			ThreadLocalRandom azar = ThreadLocalRandom.current();
			this.salta(cx + (azar.nextFloat() - .5F) * (estalla ? 150 : 330), cy - 8 + (azar.nextFloat() - .5F) * (estalla ? 16 : 70), estalla ? 260 : 60, 0, color(azar.nextFloat()));
			this.mide[this.ultima] *= 2.2F;
			this.vive[this.ultima] = 1.2F + azar.nextFloat();
		}
		p.velo(cx - 230, cy - 75, 460, 140, opaco(VELO, .6F * va));
		p.imagenDe("escena/brillo", cx - 170, cy - 58, 340, 104, opaco(0xFFFFC94D, .3F * va));
		p.girar(cx, cy, .8F + .2F * sale + .06F * (float) Math.sin(Math.PI * Math.min(1, lleva / .45F)), 0);
		centrado(p, "gruesa_26", "¡Muy bien!", 0, 2, ORO, va);
		centrado(p, "gruesa_13", dice, 0, 21, BLANCO, va);
		p.soltar();
	}
}
