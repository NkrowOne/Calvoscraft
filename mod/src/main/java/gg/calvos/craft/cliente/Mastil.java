package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Pista;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Lo que se ve al tocar una canción con la guitarra ({@link Riff}): cuatro cuerdas de luz que se pierden a lo lejos, como si el mástil siguiera delante del jugador,
 * y púas de cristal que vienen por ellas hasta la línea donde se tocan. Sin caja ni marcador: los puntos y la racha flotan a los lados.
 */
final class Mastil {
	static final int[] COLORES = {0xFF6C9CFF, 0xFF58DDA0, 0xFFFFCB52, 0xFFFF7867};
	private static final int APAGADA = 0xFF8A93A6;
	/** Lo que hay de una cuerda a otra donde se tocan, cuánto se empequeñece lo lejano y lo que se abomba el mástil. */
	private static final float ENTRE = 76, HONDO = 3.2F, ABOMBA = 7;
	/** El dibujo de una púa, y dónde está su centro. */
	private static final int ANCHA = 72, ALTA = 60;
	private static final float CENTRO = .45F;
	/** Lo que ocupan por debajo los objetos y la vida, en puntos de la interfaz, y a qué altura queda la línea mientras suena la canción. */
	private static final int SUELO = 78, CERCA = 88;
	/** Dónde está el contorno de la púa de un número, por encima y, en cada cuerda, por debajo de donde se toca: la cuerda llega hasta él y no atraviesa el número. Y en cuánto se cierra al vibrar, para llegar entera. */
	private static final float ENCIMA = 17, CIERRA = 46;
	private static final float[] DEBAJO = {17.5F, 19.8F, 19.8F, 17.5F};
	private static final int TROZOS = 30, SE_VE = 5000, SE_VA = 700;
	/** Lo que dura el destello de un acierto y lo que se ve el título al empezar, en milésimas. */
	private static final int ONDA = 380;
	private static final Rotulo ROTULO = new Rotulo();
	private static final String[] NIVELES = {"", "¡Ahora, el riff entero!", "¡Ahora, con acordes!"};

	/** Algo que ha pasado en una cuerda. */
	private record Golpe(int cuerda, Puntuacion.Juicio juicio, long cuando) {
	}

	private static final List<Golpe> GOLPES = new ArrayList<>();
	private static final Luces LUCES = new Luces();
	/** Lo que vibra cada cuerda, lo que se hunde su hueco al pisar y lo que brilla. */
	private static final float[] VIBRA = new float[Pista.CUERDAS], PISA = new float[Pista.CUERDAS];
	private static float alfa, linea = -1, medio, fondo, horizonte = .3F, escena, arriba, puesto = 1;
	private static long antes, erro, terminada;
	private static int aprendidas, sostenidas;
	private static double reloj;

	private Mastil() {
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "mastil"), Mastil::dibujar);
	}

	static void cambiar() {
		GOLPES.clear();
		terminada = 0;
	}

	/** Si está en medio de una canción: sobran los objetos, la vida y el punto de mira. */
	static boolean enEscena() {
		return escena > .5F;
	}

	/** A qué altura se juntan las cuerdas a lo lejos: 0, arriba del todo; 1, abajo. */
	static float horizonte() {
		return horizonte;
	}

	// ---- Lo que va pasando ----

	/** Ha pulsado sin que fuera ninguna. */
	static void falsa(int dedos) {
		erro = Solista.ahora();
	}

	static void juzga(Riff.Viene v) {
		long ahora = Solista.ahora();
		if (v.juicio != Puntuacion.Juicio.FALLADA) {
			for (int c = 0; c < Pista.CUERDAS; c++) {
				if (v.nota.lleva(c)) {
					GOLPES.add(new Golpe(c, v.juicio, ahora));
					VIBRA[c] = 1;
				}
			}
			aprendidas++;
			Plano.golpe((v.juicio == Puntuacion.Juicio.CLAVADA ? .8F : .4F) + .2F * (v.nota.cuantas() - 1));
		}
	}

	/** Ha hecho vibrar una nota larga. */
	static void vibrada() {
		sostenidas++;
	}

	static void sube(int nivel) {
		Puntuacion.avisar(NIVELES[nivel]);
		Plano.fuego(10);
	}

	// ---- El mástil, en perspectiva ----

	/** Cuánto se empequeñece lo que está a esas milésimas de tocarse: 1 en la línea. */
	private static float escala(float ms) {
		return 1 / Math.max(.3F, 1 + HONDO * ms / Riff.SE_VE);
	}

	private static float momento(float escala) {
		return (1 / escala - 1) / HONDO * Riff.SE_VE;
	}

	/** @param lado de -1,5 a 1,5: cada cuerda y lo que hay entre ellas */
	private static float x(float lado, float s) {
		return medio + lado * ENTRE * s;
	}

	private static float y(float lado, float s) {
		return fondo + (linea - fondo) * s + ABOMBA * s * lado * lado / 2.25F;
	}

	/** A qué escala está lo que queda a esa altura de la línea. */
	private static float desde(float alto) {
		return 1 + alto / (linea - fondo);
	}

	private static float lado(int cuerda) {
		return cuerda - (Pista.CUERDAS - 1) / 2F;
	}

	/** Lo que se ve de lo que está a esas milésimas: aparece poco a poco a lo lejos y se deshace al pasar. */
	private static float seVe(float ms, float y, float abajo) {
		return Luces.suave((1 - ms / Riff.SE_VE) / .22F) * Luces.suave((abajo - y) / 46);
	}

	private static float acerca(float a, float b, float dt, float prisa) {
		return a + (b - a) * Math.min(1, dt * prisa);
	}

	// ---- El dibujo ----

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker tics) {
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - antes) / 1000F, 0, .1F);
		antes = ahora;
		boolean anda = Riff.anda();
		escena = Solista.conRiff() ? acerca(escena, anda || Riff.acabada() && terminada > 0 && ahora - terminada < Repaso.SE_VE ? 1 : 0, dt, 6) : 0;
		if (!Solista.conRiff() || Minecraft.getInstance().gui.screen() != null) {
			alfa = 0;
			return;
		}
		long quieta = Solista.quieta();
		boolean repasa = Riff.acabada() && !anda && terminada > 0 && ahora - terminada < Repaso.SE_VE;
		alfa = acerca(alfa, Cancionero.abierto() ? 0 : anda || repasa || quieta < SE_VE ? 1 : 1 - Math.clamp((quieta - SE_VE) / (float) SE_VA, 0, 1), dt, 9);
		if (alfa < .02F) {
			return;
		}
		reloj += dt;
		Pintor p = new Pintor(g);
		p.alfa = alfa;
		float suelo = p.alto - SUELO / p.unidad(), donde = (suelo - 42) * (1 - escena) + (p.alto - CERCA) * escena, abajo = suelo * (1 - escena) + (p.alto + 30) * escena;
		linea = linea < 0 || alfa < .1F ? donde : acerca(linea, donde, dt, 9);
		medio = p.ancho / 2F;
		fondo = linea - .54F * p.alto;
		horizonte = fondo / p.alto;
		Puntuacion.arder(anda, dt);

		// Al acabar, el mástil se va y quedan quien toca y cómo le ha ido.
		puesto = acerca(puesto, repasa ? 0 : 1, dt, 5);
		p.alfa = alfa * puesto;
		sombra(p, abajo);
		if (anda) {
			compases(p, abajo);
		}
		for (int c = 0; c < Pista.CUERDAS; c++) {
			cuerda(p, c, dt, abajo);
		}
		if (anda) {
			for (Riff.Viene v : Riff.notas()) {
				cola(p, v, abajo);
			}
		}
		for (int c = 0; c < Pista.CUERDAS; c++) {
			hueco(p, c, dt, ahora);
		}
		if (anda) {
			for (int i = Riff.notas().size() - 1; i >= 0; i--) {
				nota(p, Riff.notas().get(i), abajo);
			}
		}
		golpes(p, ahora);
		p.alfa = alfa;
		LUCES.dibuja(p, dt);
		if (anda) {
			float lejos = lado(Pista.CUERDAS - 1) * ENTRE + 62;
			Puntuacion.dibuja(p, medio - lejos, medio + lejos, linea - 8, ahora, dt);
			Puntuacion.juicio(p, medio + lejos, linea - 39, false, ahora);
		}
		rotulos(p, ahora, dt);
		p.fin();
	}

	/** Una sombra que da fondo a las cuerdas, sin bordes. */
	private static void sombra(Pintor p, float abajo) {
		float[] x = new float[TROZOS], y = new float[TROZOS], ancho = new float[TROZOS];
		int[] color = new int[TROZOS];
		for (int i = 0; i < TROZOS; i++) {
			float s = .22F + 1.35F * i / (TROZOS - 1), ms = momento(s);
			x[i] = x(0, s);
			y[i] = y(0, s);
			ancho[i] = (Pista.CUERDAS * ENTRE + 190) * s;
			color[i] = Luces.opaco(ARGB.srgbLerp(Puntuacion.llama() * .35F, Luces.VELO, 0xFF2A1604), .78F * seVe(ms, y[i], abajo));
		}
		p.luz(x, y, ancho, color, TROZOS);
	}

	/** Un arco de luz en cada pulso, más claro al empezar el compás: se ve venir el ritmo. */
	private static void compases(Pintor p, float abajo) {
		Pista t = Riff.pista();
		float pulso = t.compas / t.pulsos;
		for (int k = Math.max(0, (int) Math.floor((Riff.pos() - t.empieza - 200) / pulso)); k < t.pulsos * t.compases(); k++) {
			float ms = t.empieza + k * pulso - Riff.pos();
			if (ms > Riff.SE_VE) {
				break;
			}
			float s = escala(ms), fuerte = k % t.pulsos == 0 ? .34F : .15F;
			int n = 9;
			float[] x = new float[n], y = new float[n], ancho = new float[n];
			int[] color = new int[n];
			for (int i = 0; i < n; i++) {
				float u = 2F * i / (n - 1) - 1, lado = u * (Pista.CUERDAS / 2F + .1F);
				x[i] = x(lado, s);
				y[i] = y(lado, s);
				ancho[i] = (k % t.pulsos == 0 ? 2 : 1.4F) * Math.max(.6F, s);
				color[i] = Luces.opaco(Luces.CLARO, fuerte * (1 - u * u * u * u) * seVe(ms, y[i], abajo) * (ms < 0 ? Math.max(0, 1 + ms / 150) : 1));
			}
			p.cinta(x, y, ancho, color, n);
		}
	}

	/** Una cuerda: quieta, un hilo; al tocarla, se abre y vibra. */
	private static void cuerda(Pintor p, int c, float dt, float abajo) {
		boolean sujeta = false;
		for (Riff.Viene v : Riff.notas()) {
			sujeta |= v.sujeta && v.nota.lleva(c);
		}
		VIBRA[c] = sujeta ? acerca(VIBRA[c], .55F + .45F * Riff.vibra(), dt, 9) : VIBRA[c] * (float) Math.exp(-dt * 4.2);
		tramo(p, c, .22F, desde(-ENCIMA * hunde(c)), abajo);
		tramo(p, c, 1.57F, desde(DEBAJO[c] * hunde(c)), abajo);
	}

	/** Un trozo de cuerda, desde lejos hasta la púa de su número: uno le llega por encima y otro por debajo. */
	private static void tramo(Pintor p, int c, float lejos, float cerca, float abajo) {
		float e = VIBRA[c], lado = lado(c), late = (float) Math.sin(reloj * (62 + 9 * c));
		float[] x = new float[TROZOS], y = new float[TROZOS], fina = new float[TROZOS], lente = new float[TROZOS], unLado = new float[TROZOS], otroLado = new float[TROZOS];
		int[] color = new int[TROZOS], luz = new int[TROZOS], borde = new int[TROZOS];
		int suyo = ARGB.srgbLerp(Puntuacion.llama() * .7F, COLORES[c], Luces.ORO);
		for (int i = 0; i < TROZOS; i++) {
			float s = lejos + (cerca - lejos) * i / (TROZOS - 1), ms = momento(s), forma = (float) Math.sin(Math.PI * Math.clamp((s - .3F) / 1.2F, 0, 1));
			float cierra = Luces.suave(Math.abs(s - cerca) * (linea - fondo) / CIERRA), abre = forma * e * 7 * s * cierra;
			x[i] = x(lado, s);
			y[i] = y(lado, s);
			float ve = seVe(ms, y[i], abajo);
			fina[i] = Math.max(.7F, (2.7F - .35F * c) * s);
			lente[i] = 2 * abre + (7 + 12 * e + 5 * Puntuacion.llama()) * s;
			unLado[i] = x[i] - abre * (.82F + .18F * late);
			otroLado[i] = x[i] + abre * (.82F - .18F * late);
			float abierta = Math.min(1, abre / 2);
			color[i] = Luces.opaco(ARGB.srgbLerp(.35F + .5F * e, Luces.CLARO, suyo), ve * (.62F + .3F * e) * (1 - .75F * abierta));
			luz[i] = Luces.opaco(suyo, ve * cierra * Math.min(.8F, .16F + .2F * Puntuacion.llama() + .6F * e));
			borde[i] = Luces.opaco(Luces.claro(suyo, .4F), ve * abierta * (.5F + .4F * e));
		}
		p.luz(x, y, lente, luz, TROZOS);
		if (e > .05F) {
			p.cinta(unLado, y, fina, borde, TROZOS);
			p.cinta(otroLado, y, fina, borde, TROZOS);
		}
		p.cinta(x, y, fina, color, TROZOS);
	}

	/** Una pieza de cristal de las de herramientas/generar_mastil.py, centrada ahí. */
	static void pinta(Pintor p, String cual, float x, float y, float s, int color) {
		p.girar(x, y, s, 0);
		p.imagenDe("mastil/" + cual, -ANCHA / 2F, -ALTA * CENTRO, ANCHA, ALTA, color);
		p.soltar();
	}

	/** Lo que mide la púa de un número, que al pisarlo se hunde. */
	private static float hunde(int c) {
		return 1 - .07F * PISA[c];
	}

	/** Por dónde se toca: el hueco de una púa. Al pisar su número se llena y se hunde. */
	private static void hueco(Pintor p, int c, float dt, long ahora) {
		boolean pisa = (Riff.pisa() & 1 << c) != 0;
		PISA[c] = acerca(PISA[c], pisa ? 1 : 0, dt, pisa ? 40 : 14);
		float x = x(lado(c), 1), y = y(lado(c), 1), s = hunde(c), falla = Math.max(0, 1 - (ahora - erro) / 220F) * (pisa ? 1 : 0);
		int color = ARGB.srgbLerp(falla, COLORES[c], 0xFFFF5A5A);
		pinta(p, "pua_lleno", x, y, s, Luces.opaco(color, .12F + .6F * PISA[c]));
		pinta(p, "pua_hueco", x, y, s, Luces.opaco(Luces.claro(color, .25F + .4F * PISA[c]), .8F + .2F * PISA[c]));
		Luces.centrado(p, "gruesa_18", String.valueOf(c + 1), x, y + 4, Luces.claro(color, .6F + .4F * PISA[c]), .92F);
	}

	/** Lo que se sostiene: una cinta por la cuerda, que ondea con el vibrato. */
	private static void cola(Pintor p, Riff.Viene v, float abajo) {
		if (v.nota.dura() <= 0 || v.juicio != null && v.juicio != Puntuacion.Juicio.FALLADA && !v.sujeta) {
			return;
		}
		boolean mal = v.juicio == Puntuacion.Juicio.FALLADA;
		float desde = v.nota.empieza() - Riff.pos(), hasta = Math.min(v.fin() - Riff.pos(), Riff.SE_VE);
		desde = v.sujeta ? 0 : Math.max(desde, -200);
		if (hasta - desde < 10) {
			return;
		}
		int n = 26;
		float s0 = Math.min(escala(desde), desde(-ENCIMA)), s1 = escala(hasta);
		if (s1 >= s0) {
			return;
		}
		for (int c = 0; c < Pista.CUERDAS; c++) {
			if (!v.nota.lleva(c)) {
				continue;
			}
			float[] x = new float[n], y = new float[n], ancho = new float[n], dentro = new float[n];
			int[] color = new int[n], luz = new int[n];
			for (int i = 0; i < n; i++) {
				float s = s0 + (s1 - s0) * i / (n - 1), ms = momento(s), onda = v.sujeta ? Riff.vibra() * 9 * s * (float) Math.sin(ms * .021 + reloj * 34) * Math.min(1, ms / 90) : 0;
				x[i] = x(lado(c), s) + onda;
				y[i] = y(lado(c), s);
				float ve = seVe(ms, y[i], abajo);
				ancho[i] = (v.sujeta ? 17 : 14) * s;
				dentro[i] = (v.sujeta ? 9 + 5 * Riff.vibra() : 5) * s;
				color[i] = Luces.opaco(mal ? APAGADA : COLORES[c], ve * (mal ? .25F : v.sujeta ? .8F : .5F));
				luz[i] = Luces.opaco(Luces.claro(mal ? APAGADA : COLORES[c], .7F), ve * (mal ? .1F : v.sujeta ? .95F : .4F));
			}
			p.cinta(x, y, ancho, color, n);
			p.luz(x, y, dentro, luz, n);
		}
	}

	private static void nota(Pintor p, Riff.Viene v, float abajo) {
		boolean mal = v.juicio == Puntuacion.Juicio.FALLADA;
		if (v.juicio != null && !mal && !v.sujeta) {
			return;
		}
		float ms = v.sujeta ? 0 : v.nota.empieza() - Riff.pos(), s = escala(ms);
		if (ms > Riff.SE_VE || ms < -420) {
			return;
		}
		float ve = seVe(ms, y(0, s), abajo) * (mal ? Math.clamp(1 + (ms + 145) / 260, 0, 1) * .7F : 1), antesX = 0, antesY = 0;
		int cuantas = 0;
		for (int c = 0; c < Pista.CUERDAS; c++) {
			if (!v.nota.lleva(c)) {
				continue;
			}
			float x = x(lado(c), s), y = y(lado(c), s);
			if (cuantas++ > 0) {
				// Las que van a la vez, unidas.
				p.cinta(new float[]{antesX, x}, new float[]{antesY, y}, new float[]{5 * s, 5 * s}, new int[]{Luces.opaco(Luces.BLANCO, .55F * ve), Luces.opaco(Luces.BLANCO, .55F * ve)}, 2);
			}
			antesX = x;
			antesY = y;
		}
		for (int c = 0; c < Pista.CUERDAS; c++) {
			if (!v.nota.lleva(c)) {
				continue;
			}
			float x = x(lado(c), s), y = y(lado(c), s);
			int color = mal ? APAGADA : COLORES[c], halo = 96;
			if (!mal) {
				p.girar(x, y, s, 0);
				p.imagenDe("escena/brillo", -halo / 2F, -halo * .36F, halo, Math.round(halo * .72F), Luces.opaco(color, ve * (v.sujeta ? .75F : .42F)));
				p.soltar();
			}
			pinta(p, "pua", x, y, s, Luces.opaco(Luces.claro(color, v.sujeta ? .35F : .08F), ve));
			pinta(p, "pua_luz", x, y, s, Luces.opaco(Luces.BLANCO, ve * (mal ? .3F : 1)));
		}
	}

	/** Al acertar: un destello, el contorno que se abre y motas. */
	private static void golpes(Pintor p, long ahora) {
		GOLPES.removeIf(k -> ahora - k.cuando > ONDA);
		for (Golpe k : GOLPES) {
			float hace = (ahora - k.cuando) / (float) ONDA, x = x(lado(k.cuerda), 1), y = y(lado(k.cuerda), 1);
			boolean clavada = k.juicio == Puntuacion.Juicio.CLAVADA;
			int color = clavada ? Luces.ORO : COLORES[k.cuerda];
			if (hace < .08F) {
				for (int i = 0; i < (clavada ? 7 : 3); i++) {
					LUCES.salta(x + (float) (Math.random() - .5) * 30, y - 4, clavada ? 190 : 110, 0, color);
				}
			}
			float va = 1 - (1 - hace) * (1 - hace);
			int halo = Math.round(clavada ? 170 : 120);
			p.imagenDe("escena/brillo", x - halo / 2F, y - halo * .4F, halo, Math.round(halo * .8F), Luces.opaco(Luces.claro(color, .4F), .95F * (1 - hace) * (1 - hace)));
			pinta(p, "pua_hueco", x, y, 1 + .75F * va, Luces.opaco(Luces.claro(color, .3F), (1 - hace) * (clavada ? 1 : .7F)));
		}
	}

	// ---- Los textos ----

	private static String indicacion() {
		if (Riff.acabada()) {
			return "Haz clic derecho para repetirla.";
		}
		if (!Riff.anda()) {
			return "Haz clic derecho para empezar la canción.";
		}
		if (aprendidas < 6) {
			return "Cuando la púa llegue a la línea, pulsa su número y haz clic derecho.";
		}
		for (Riff.Viene v : Riff.notas()) {
			if (v.sujeta && v.fin() - Riff.pos() > 200 && sostenidas < 3) {
				return "Mantén el clic y agita el ratón para hacer vibrar la cuerda.";
			}
		}
		return "";
	}

	private static void rotulos(Pintor p, long ahora, float dt) {
		boolean fin = Riff.acabada();
		terminada = !fin ? 0 : terminada == 0 ? ahora : terminada;
		long hace = ahora - terminada;
		String dice = fin && hace < Repaso.TERMINA ? "" : indicacion();
		// Con la cámara de concierto, arriba: a lo lejos está quien toca.
		arriba = acerca(arriba, Plano.deConcierto() ? 1 : 0, dt, 7);
		float alto = y(0, .24F) * (1 - arriba) + Repaso.CIELO * p.alto * arriba;
		if (fin) {
			Repaso.dibuja(p, hace / 1000F);
		}
		ROTULO.dibuja(p, dice, false, false, medio, fin ? Repaso.indicacion(p) : alto - 12, dt);
		if (Riff.anda()) {
			Puntuacion.aviso(p, medio, alto - (dice.isEmpty() ? 24 : 36), ahora);
		}
	}
}
