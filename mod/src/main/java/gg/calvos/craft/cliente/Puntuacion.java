package gg.calvos.craft.cliente;

import java.util.Locale;
import net.minecraft.util.ARGB;

/**
 * Los puntos, la racha y cómo ha ido una canción, iguales para todos los instrumentos: la guitarra los lleva en {@link Riff} y los que se tocan con la altura del ratón, en {@link Actuacion}.
 * Aquí se cuentan y se dibujan. Sin caja: flotan a los lados de lo que se toca.
 */
final class Puntuacion {
	/** Cómo ha salido una nota. */
	enum Juicio {
		CLAVADA("¡Clavada!", 100), BIEN("Bien", 75), JUSTA("Por los pelos", 50), FALLADA("", 0);

		final String dice;
		final int vale;

		Juicio(String dice, int vale) {
			this.dice = dice;
			this.vale = vale;
		}
	}

	/** Cada cuántas seguidas sube lo que valen, y lo más que llegan a valer. */
	static final int TRAMO = 10, TOPE = 4;
	/** Las seguidas que se celebran. */
	private static final int[] CELEBRA = {25, 50, 100, 150, 200, 300, 400, 500};
	/** Lo que se ven el juicio de una nota y un aviso, en milésimas. */
	private static final int LETRERO = 620, AVISO = 1900;
	private static final int DORADA = 0xFFFFB01F;
	private static final String[] ELOGIOS = {"A la próxima sale", "Le vas cogiendo el punto", "Va sonando", "¡Bien tocada!", "¡Qué bien suena!", "¡De diez!"};

	private static int tocadas, pasadas, racha, mejor;
	private static float puntos;
	// Lo que se ve, que siempre va un poco por detrás.
	private static float vistos, sube, llama;
	private static Juicio ultimo;
	private static String aviso = "";
	private static long juzgada, dicha, avisada;

	private Puntuacion() {
	}

	// ---- Contar ----

	static void empezar() {
		tocadas = pasadas = racha = mejor = 0;
		puntos = vistos = 0;
		ultimo = null;
		aviso = "";
	}

	/** @param vale cuánto más vale que una sencilla: 1, lo mismo */
	static void juzgar(Juicio como, float vale) {
		pasadas++;
		Ademanes.acierto(como.vale);
		if (como == Juicio.FALLADA) {
			racha = 0;
			return;
		}
		tocadas++;
		racha++;
		mejor = Math.max(mejor, racha);
		puntos += como.vale * vale * multiplica();
		long ahora = Solista.ahora();
		// Si se repite, se queda como está: en las notas rápidas, parpadearía.
		dicha = como != ultimo || ahora - juzgada > LETRERO ? ahora : dicha;
		ultimo = como;
		juzgada = ahora;
		for (int n : CELEBRA) {
			if (racha == n) {
				avisar("¡" + n + " seguidas!");
				Plano.fuego(16);
			}
		}
	}

	/** Lo que se gana mientras algo suena bien. */
	static void sumar(float cuanto) {
		puntos += cuanto * multiplica();
	}

	static void avisar(String que) {
		aviso = que;
		avisada = Solista.ahora();
	}

	static int multiplica() {
		return Math.min(TOPE, 1 + racha / TRAMO);
	}

	static int racha() {
		return racha;
	}

	static int tocadas() {
		return tocadas;
	}

	static int porcentaje() {
		return pasadas == 0 ? 0 : tocadas == pasadas ? 100 : Math.min(99, Math.round(100F * tocadas / pasadas));
	}

	/** De 0 a 5. */
	private static int estrellas() {
		int p = porcentaje();
		return p >= 95 ? 5 : p >= 85 ? 4 : p >= 70 ? 3 : p >= 50 ? 2 : p >= 25 ? 1 : 0;
	}

	// ---- Dibujarlo ----

	private static float acerca(float a, float b, float dt, float prisa) {
		return a + (b - a) * Math.min(1, dt * prisa);
	}

	/** Cuánto brilla todo por estar en lo más alto, de 0 a 1. */
	static float llama() {
		return llama;
	}

	static void arder(boolean anda, float dt) {
		llama = acerca(llama, anda && multiplica() == TOPE ? 1 : 0, dt, 3);
	}

	private static String conMiles(int n) {
		return String.format(Locale.ROOT, "%,d", n).replace(',', ' ');
	}

	/** Los puntos, que acaban en «izq», y la racha, que empieza en «der». @param y la línea de los números */
	static void dibuja(Pintor p, float izq, float der, float y, long ahora, float dt) {
		der = Math.min(der, p.ancho - 62 - p.mide("gruesa_13", "100 seguidas"));
		vistos = Math.abs(puntos - vistos) < 1 ? puntos : acerca(vistos, puntos, dt, 12);
		int por = multiplica(), color = ARGB.srgbLerp(llama, Luces.BLANCO, Luces.ORO);
		String cuantos = conMiles(Math.round(vistos));
		p.velo(izq - 130, y - 44, 170, 76, Luces.opaco(Luces.VELO, .42F));
		Luces.flota(p, "gruesa_21", cuantos, izq - p.mide("gruesa_21", cuantos), y, Luces.BLANCO, .95F);
		String cien = porcentaje() + " %";
		Luces.flota(p, "gruesa_13", cien, izq - p.mide("gruesa_13", cien), y + 17, Luces.CLARO, pasadas == 0 ? 0 : .8F);
		// Por cuánto se multiplican y, debajo, lo que falta para el siguiente.
		p.velo(der - 40, y - 44, 170, 76, Luces.opaco(Luces.VELO, .42F));
		sube = acerca(sube, por, dt, 10);
		float salta = 1 + .35F * Math.clamp(por - sube, 0, 1);
		if (llama > .02F) {
			p.imagenDe("escena/brillo", der - 34, y - 46, 96, 72, Luces.opaco(Luces.ORO, .35F * llama));
		}
		p.girar(der, y, salta, 0);
		Luces.flota(p, "gruesa_26", "×" + por, 0, 0, color, .97F);
		p.soltar();
		int lleva = por == TOPE ? TRAMO : racha % TRAMO;
		for (int i = 0; i < TRAMO; i++) {
			boolean si = i < lleva;
			float r = si ? 2.3F : 1.5F, x = der + 3 + i * 7.2F;
			p.caja(x - r, y + 11 - r, 2 * r, 2 * r, r, Luces.opaco(si ? color : Luces.CLARO, si ? .95F : .35F));
		}
		if (racha > 4) {
			Luces.flota(p, "gruesa_13", racha + " seguidas", der + 48, y - 3, Luces.CLARO, .85F);
		}
	}

	/** Cómo ha salido la última nota. @param x dónde empieza o, si va centrado, dónde está su mitad */
	static void juicio(Pintor p, float x, float y, boolean centrado, long ahora) {
		float hace = (ahora - juzgada) / (float) LETRERO;
		if (ultimo == null || hace >= 1) {
			return;
		}
		boolean clavada = ultimo == Juicio.CLAVADA;
		String letra = clavada ? "gruesa_18" : "gruesa_15";
		float sale = Luces.suave((ahora - dicha) / 75F), salta = 1 + .09F * (1 - Luces.suave(hace / .2F));
		p.girar(x, y - 7 * Luces.suave(hace), (.85F + .15F * sale) * salta, 0);
		Luces.flota(p, letra, ultimo.dice, centrado ? -p.mide(letra, ultimo.dice) / 2F : 0, 0, clavada ? Luces.ORO : Luces.CLARO, sale * (1 - Luces.suave((hace - .6F) / .4F)));
		p.soltar();
	}

	/** Lo que se celebra, en grande. @param base donde se apoya el texto */
	static void aviso(Pintor p, float medio, float base, long ahora) {
		float va = (ahora - avisada) / (float) AVISO;
		if (aviso.isEmpty() || va >= 1) {
			return;
		}
		float sale = Luces.suave(va / .1F), ve = sale * (1 - Luces.suave((va - .75F) / .25F));
		p.velo(medio - 170, base - 38, 340, 64, Luces.opaco(Luces.VELO, .4F * ve));
		p.girar(medio, base, .8F + .2F * sale + .05F * (float) Math.sin(Math.PI * Math.min(1, va / .18F)), 0);
		Luces.centrado(p, "gruesa_26", aviso, 0, 0, Luces.ORO, ve);
		p.soltar();
	}

	/** El final: cinco piezas de cristal que se van encendiendo y, debajo, cómo ha ido. @param pieza «pua» o «corchea»; @param lleva los segundos que hace que acabó; @param alfa lo que se ve el conjunto */
	static void resultado(Pintor p, Luces luces, String pieza, float lleva, float alfa) {
		int suyas = estrellas();
		float medio = p.ancho / 2F, cy = .6F * p.alto, ve = Luces.suave(lleva / .4F) * alfa;
		p.velo(medio - 290, cy - 110, 580, 250, Luces.opaco(Luces.VELO, .7F * ve));
		for (int i = 0; i < 5; i++) {
			float x = medio + (i - 2) * 58, sale = Math.clamp((lleva - .5F - .3F * i) / .22F, 0, 1);
			Mastil.pinta(p, pieza + "_hueco", x, cy, .8F, Luces.opaco(Luces.CLARO, .45F * ve));
			if (i < suyas && sale > 0) {
				float s = .8F * (1 + .5F * (float) Math.sin(Math.PI * sale) * (1 - .4F * sale));
				p.imagenDe("escena/brillo", x - 50, cy - 40, 100, 80, Luces.opaco(Luces.ORO, .6F * sale));
				Mastil.pinta(p, pieza, x, cy, s, Luces.opaco(DORADA, sale));
				Mastil.pinta(p, pieza + "_luz", x, cy, s, Luces.opaco(Luces.BLANCO, sale));
				for (int k = 0; sale < 1 && k < 4; k++) {
					luces.salta(x, cy, 170, 0, Luces.ORO);
				}
			}
		}
		float texto = Luces.suave((lleva - .6F - .3F * suyas) / .35F) * ve;
		Luces.centrado(p, "gruesa_26", ELOGIOS[suyas], medio, cy - 50, Luces.ORO, texto);
		Luces.centrado(p, "gruesa_21", conMiles(Math.round(puntos)) + " puntos", medio, cy + 54, Luces.BLANCO, texto);
		Luces.centrado(p, "gruesa_15", "Has acertado " + (tocadas == pasadas ? "todas las notas" : tocadas + " de " + pasadas + " notas") + "  ·  Mejor racha: " + mejor, medio, cy + 77, Luces.CLARO, texto);
	}
}
