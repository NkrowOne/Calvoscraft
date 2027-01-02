package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Compas;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.musica.Percusion;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Lo que se ve al tocar la percusión ({@link Golpeo}), flotando sobre el juego como en {@link Partitura}. La mano es una luz que deja su estela, y cada golpe, una cuenta en ella.
 * En los que chocan, dos parches de luz que tiemblan; en los que llevan algo dentro, las semillas vuelan alrededor de la mano. En los ritmos, los golpes llegan por la derecha y esperan.
 */
final class Vaiven {
	private static final float ANCHO = 660, ALTO = 136;
	/** Lo que la mano se aparta del medio, arriba y abajo. */
	private static final float RECORRE = 46;
	/** Lo que hay debajo, en puntos de la interfaz, y el hueco para lo que se lleva en las manos: como en {@link Cordaje}. */
	private static final int SUELO = 78, HUECO = 20;
	/** Lo que queda por debajo con la cámara de concierto: como en {@link Partitura}. */
	private static final float BORDE = 36;
	private static final int SE_VE = 5000, SE_VA = 700, CALLADO = 900;
	/** Lo que corre la estela, en unidades por segundo; lo que se recuerda de la mano y de cada golpe, en milésimas. */
	private static final float CORRE = 120;
	private static final int RECUERDA = 1500, DURA = 3200, PUNTOS = 256, CUENTAS = 64, TRAMOS = 60;
	/** Lo que ocupa un tic de un ritmo. */
	private static final float TIC = 4.8F;
	/** Lo que corre una canción con su base, en unidades por milésima. */
	private static final float POR_MS = .15F;
	private static final int SEMILLAS = 16;

	private static final long[] CUANDO = new long[PUNTOS];
	private static final float[] DONDE = new float[PUNTOS], VIVA = new float[PUNTOS];
	private static int ultimo = -1, cuantos;
	/** Los golpes dados: cuándo, dónde, cuál y con cuánta fuerza. */
	private static final long[] DADO = new long[CUENTAS];
	private static final float[] ALTURA = new float[CUENTAS], BRIO = new float[CUENTAS];
	private static final byte[] CUAL = new byte[CUENTAS];
	private static int dados;
	/** Cuándo se dio por última vez abajo y arriba, y con cuánta fuerza. */
	private static final long[] TOCO = new long[2];
	private static final float[] FUERZA = new float[2];
	/** Cada semilla: dónde está respecto a la mano, a cuánto va y lo que tarda en seguirla. */
	private static final float[] SX = new float[SEMILLAS], SY = new float[SEMILLAS], VX = new float[SEMILLAS], VY = new float[SEMILLAS];
	private static final Rotulo ROTULO = new Rotulo();
	private static float alfa, linea = -1, brilla, tocado, posicion, salta, tiembla, puesto = 1;
	/** Cuánto manda la cámara de concierto, de 0 a 1: si lo de Minecraft se aparta, y si lo que se toca va abajo y su título arriba. */
	private static float escena, baja;
	private static long antes, terminada;
	private static final Luces LUCES = new Luces();

	private Vaiven() {
	}

	/** Si está a la vista: mientras tanto, el punto de mira estorba. */
	static boolean seVe() {
		return alfa > .3F;
	}

	/** Con la cámara de concierto, la barra de objetos y lo demás de Minecraft no se ven: en su sitio van los golpes. */
	static boolean enEscena() {
		return escena > .5F;
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "vaiven"), Vaiven::dibujar);
	}

	/** Otro instrumento u otro ritmo. */
	static void cambiar() {
		cuantos = dados = 0;
		posicion = -14;
		terminada = 0;
		TOCO[0] = TOCO[1] = 0;
	}

	/** Suena un golpe. */
	static void golpe(byte que, float fuerza) {
		long ahora = Solista.ahora();
		int i = dados++ % CUENTAS;
		DADO[i] = ahora;
		CUAL[i] = que;
		BRIO[i] = fuerza;
		ALTURA[i] = que == Percusion.AMBOS ? 0 : lado(que);
		for (int l = 0; l < 2; l++) {
			if (que == Percusion.AMBOS || que == l) {
				TOCO[l] = ahora;
				FUERZA[l] = fuerza;
			}
		}
		salta = fuerza;
	}

	private static float acerca(float a, float b, float dt, float prisa) {
		return a + (b - a) * Math.min(1, dt * prisa);
	}

	/** A qué altura va cada golpe: 1, abajo; -1, arriba. */
	static float lado(byte que) {
		return que == Percusion.ABAJO ? 1 : que == Percusion.ARRIBA ? -1 : 0;
	}

	private static int color(float lugar) {
		return Luces.color(.5F + .42F * lugar);
	}

	static int color(byte que) {
		return que >= Percusion.AMBOS ? Luces.ORO : color(lado(que));
	}

	/** Lo que no está en su ficha. Mientras suena no hay nada que leer: se dice en silencio. */
	private static String indicacion(Golpeo.Vista v, boolean callado) {
		if (Solista.ALIENTO.cortado()) {
			return Partitura.sinAire(v.clave());
		}
		if (v.tema() != null) {
			return Golpeo.acabada() ? "Haz clic derecho para repetirla."
				: !Golpeo.anda() ? "Haz clic derecho para empezar la canción."
				: Puntuacion.tocadas() >= 4 ? ""
				: v.clave().equals("silbato") ? "Haz clic derecho y mantenlo cuando cada pitido llegue a la luz."
				: "Mantén el clic derecho y mueve el ratón cuando cada golpe llegue a la luz.";
		}
		if (v.completa()) {
			return callado ? "Haz clic derecho para repetirlo." : "";
		}
		if (tocado < 4 || !callado || Solista.dejado()) {
			return "";
		}
		if (v.ritmo() != null) {
			return tocado < 12 ? "Toca a tu ritmo: cada golpe es el siguiente." : "";
		}
		if (tocado < 12) {
			switch (v.clave()) {
				case "tambor", "castanuelas", "pandereta" -> {
					return "Deja quieto el ratón sin soltar el clic para redoblar.";
				}
				case "triangulo" -> {
					return "Mueve el ratón arriba y abajo para tocarlo deprisa.";
				}
				default -> {
				}
			}
		}
		return "Pulsa la F para elegir un ritmo o una canción.";
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - antes) / 1000F, 0, .1F);
		antes = ahora;
		if (!Solista.conGolpes() || Minecraft.getInstance().gui.screen() != null) {
			alfa = escena = 0;
			return;
		}
		Golpeo.Vista v = Golpeo.vista();
		long quieta = Solista.quieta();
		tocado += v.pulsa() ? dt : 0;
		boolean cancion = v.tema() != null, anda = cancion && Golpeo.anda(), acabada = cancion && Golpeo.acabada();
		terminada = acabada && terminada == 0 ? ahora : terminada;
		boolean repasa = acabada && ahora - terminada < Repaso.SE_VE;
		escena = cancion ? acerca(escena, repasa || anda && Plano.deConcierto() ? 1 : 0, dt, 6) : 0;
		alfa = acerca(alfa, Cancionero.abierto() ? 0 : repasa || anda || quieta < SE_VE ? 1 : 1 - Math.clamp((quieta - SE_VE) / (float) SE_VA, 0, 1), dt, 9);
		if (alfa < .02F) {
			return;
		}
		Pintor p = new Pintor(g);
		// Al acabar una canción, los parches se van y queda cómo ha ido.
		puesto = acerca(puesto, repasa ? 0 : 1, dt, 5);
		p.alfa = alfa * puesto;
		baja = cancion ? acerca(baja, Plano.deConcierto() ? 1 : 0, dt, 7) : 0;
		float w = Math.min(ANCHO, p.ancho - 16), izq = (p.ancho - w) / 2, der = izq + w, arriba = p.alto - (SUELO / p.unidad() + HUECO) * (1 - baja) - BORDE * baja - ALTO, medio = arriba + ALTO / 2 + 4;
		boolean fuera = !Minecraft.getInstance().options.getCameraType().isFirstPerson(), silbato = v.clave().equals("silbato");
		p.velo(izq - 40, arriba - 40, w + 80, ALTO + 80, ARGB.color(fuera ? 90 : 120, Luces.VELO));

		float donde = izq + w * (v.ritmo() == null && v.tema() == null ? .64F : .36F);
		linea = linea < 0 || alfa < .1F ? donde : acerca(linea, donde, dt, 6);
		brilla = acerca(brilla, v.pulsa() ? 1 : 0, dt, v.pulsa() ? 22 : 9);
		tiembla = acerca(tiembla, v.redobla(), dt, 20);
		if (v.tope() && !silbato) {
			parche(p, 0, ahora, izq, der, medio + RECORRE);
			parche(p, 1, ahora, izq, der, medio - RECORRE);
		} else {
			hilo(p, izq, der, medio);
		}
		if (v.ritmo() != null) {
			ritmo(p, v, ahora, dt, izq, der, medio);
		}
		if (anda) {
			cancion(p, v, ahora, izq, der, medio);
		}
		estela(p, v, ahora, izq, medio);
		cuentas(p, ahora, izq, medio, silbato);
		mano(p, v, ahora, dt, medio);

		p.alfa = alfa;
		boolean callado = !v.pulsa() && quieta > CALLADO, fiesta = v.completa() && ahora - terminada < Luces.FIESTA * 1000;
		if (acabada) {
			Repaso.dibuja(p, (ahora - terminada) / 1000F);
		}
		ROTULO.dibuja(p, acabada && ahora - terminada < Repaso.TERMINA ? "" : indicacion(v, callado), Solista.ALIENTO.cortado(), fiesta, p.ancho / 2F, acabada ? Repaso.indicacion(p) : (arriba - 9) * (1 - baja) + Repaso.CIELO * p.alto * baja, dt);
		if (!acabada && !v.completa()) {
			terminada = 0;
		} else if (!acabada) {
			terminada = terminada == 0 ? ahora : terminada;
			LUCES.fiesta(p, p.ancho / 2F, medio, (ahora - terminada) / 1000F, dt, "Has tocado el ritmo completo");
		}
		p.fin();
	}

	// ---- Los parches ----

	/** Una línea casi invisible por donde va la mano. */
	private static void hilo(Pintor p, float izq, float der, float medio) {
		float[] x = new float[TRAMOS + 1], y = new float[TRAMOS + 1], grosor = new float[TRAMOS + 1];
		int[] color = new int[TRAMOS + 1];
		for (int k = 0; k <= TRAMOS; k++) {
			x[k] = izq + (der - izq) * k / TRAMOS;
			y[k] = p.encajar(medio) + .5F;
			grosor[k] = 1;
			color[k] = Luces.opaco(Luces.CLARO, .16F * Partitura.orilla(x[k], izq, der));
		}
		p.cinta(x, y, grosor, color, TRAMOS + 1);
	}

	/** Donde choca la mano: al darle se hunde, y la onda corre hacia los dos lados. @param cual 0, el de abajo; 1, el de arriba */
	private static void parche(Pintor p, int cual, long ahora, float izq, float der, float alto) {
		int suyo = color(cual == 0 ? 1F : -1F);
		float cy = p.encajar(alto) + .5F, hace = TOCO[cual] == 0 ? 9 : (ahora - TOCO[cual]) / 1000F, e = (float) Math.exp(-hace * 5.5) * (.35F + .65F * FUERZA[cual]), hacia = cual == 0 ? 1 : -1;
		e = Math.max(e, .42F * tiembla * (.75F + .25F * (float) Math.sin(ahora / 13.0)));
		float[] x = new float[TRAMOS + 1], y = new float[TRAMOS + 1], halo = new float[TRAMOS + 1], grosor = new float[TRAMOS + 1];
		int[] luz = new int[TRAMOS + 1], tinte = new int[TRAMOS + 1];
		for (int k = 0; k <= TRAMOS; k++) {
			x[k] = izq + (der - izq) * k / TRAMOS;
			float d = Math.abs(x[k] - linea), ola = (float) Math.exp(-d * d / (2 * (26 + 520 * hace) * (26 + 520 * hace))), ve = Partitura.orilla(x[k], izq, der);
			// Cerca del golpe se hunde y vuelve; lejos, le llega la onda.
			y[k] = cy + hacia * e * 11 * ola * (float) Math.cos(Math.max(0, hace * 34 - d / 34));
			halo[k] = 5 + 26 * e * ola;
			grosor[k] = 1.5F + 2.2F * e * ola;
			luz[k] = Luces.opaco(suyo, ve * Math.min(.7F, e * 1.1F) * ola);
			tinte[k] = Luces.opaco(ARGB.srgbLerp(Math.min(1, .3F + e * 1.6F * ola), Luces.CLARO, Luces.claro(suyo, .25F)), ve * (.34F + .6F * e * ola));
		}
		if (e > .02F) {
			p.luz(x, y, halo, luz, TRAMOS + 1);
		}
		p.cinta(x, y, grosor, tinte, TRAMOS + 1);
	}

	// ---- La mano y su estela ----

	private static void estela(Pintor p, Golpeo.Vista v, long ahora, float izq, float medio) {
		if (cuantos == 0 || ahora - CUANDO[ultimo] >= 7) {
			ultimo = (ultimo + 1) % PUNTOS;
			cuantos = Math.min(cuantos + 1, PUNTOS);
			CUANDO[ultimo] = ahora;
			DONDE[ultimo] = v.mano() + (v.redobla() > 0 ? .1F * v.redobla() * (float) Math.sin(ahora / 11.0) : 0);
			VIVA[ultimo] = v.clave().equals("silbato") ? v.sopla() : v.pulsa() ? Math.max(.16F, Math.min(1, Math.abs(v.rapidez()) / 260)) : .05F;
		}
		boolean silbato = v.clave().equals("silbato");
		float[] x = new float[PUNTOS], y = new float[PUNTOS], halo = new float[PUNTOS], cuerpo = new float[PUNTOS];
		int[] luz = new int[PUNTOS], tinte = new int[PUNTOS];
		int van = 0;
		for (int k = 0; k <= cuantos; k++) {
			int i = Math.floorMod(ultimo - k, PUNTOS);
			float hace = k == cuantos ? RECUERDA + 1 : ahora - CUANDO[i], queda = 1 - hace / RECUERDA, cx = linea - hace / 1000 * CORRE;
			boolean fin = queda <= 0 || cx < izq;
			if (!fin && VIVA[i] > 0) {
				int suyo = silbato ? color(.9F * DONDE[i]) : color(DONDE[i]);
				x[van] = k == 0 ? linea : cx;
				y[van] = medio + DONDE[i] * RECORRE;
				cuerpo[van] = silbato ? (2 + 9 * VIVA[i]) * (.4F + .6F * queda) * (.8F + .2F * (float) Math.sin(CUANDO[i] / 9.0)) : 1.2F + 3.4F * VIVA[i] * queda;
				halo[van] = cuerpo[van] * 2 + 12 * queda;
				luz[van] = Luces.opaco(suyo, .34F * queda * (.35F + .65F * VIVA[i]));
				tinte[van++] = Luces.opaco(Luces.claro(suyo, .25F + .4F * queda), queda * (.28F + .6F * VIVA[i]));
			} else {
				p.luz(x, y, halo, luz, van);
				p.cinta(x, y, cuerpo, tinte, van);
				van = 0;
			}
			if (fin) {
				return;
			}
		}
	}

	/** Un golpe es una cuenta de luz que se aleja; recién dado, un anillo que se abre. */
	private static void cuentas(Pintor p, long ahora, float izq, float medio, boolean silbato) {
		if (silbato) {
			return;
		}
		for (int k = 0; k < Math.min(dados, CUENTAS); k++) {
			int i = Math.floorMod(dados - 1 - k, CUENTAS);
			float hace = ahora - DADO[i], queda = 1 - hace / DURA, x = linea - hace / 1000 * CORRE;
			if (queda <= 0 || x < izq) {
				return;
			}
			float ve = queda * Partitura.orilla(x, izq, linea + 200), r = (2.4F + 4.8F * BRIO[i]) * (.7F + .3F * queda), abre = hace / 260;
			int suyo = color(CUAL[i]), halo = Math.round(r * (5 + 3 * (float) Math.exp(-hace / 120)));
			for (int l = CUAL[i] == Percusion.AMBOS ? -1 : 0; l < 2; l += 2) {
				float y = medio + (CUAL[i] == Percusion.AMBOS ? l : ALTURA[i]) * RECORRE;
				p.imagenDe("escena/brillo", x - halo / 2F, y - halo / 2F, halo, Luces.opaco(suyo, ve * .55F));
				p.caja(x - r, y - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(suyo, .3F + .5F * queda), ve * .92F));
				if (abre < 1) {
					float a = r + 26 * BRIO[i] * Luces.suave(abre);
					p.borde(x - a, y - a, 2 * a, 2 * a, a, 1.6F, Luces.opaco(Luces.claro(suyo, .4F), (1 - abre) * .8F));
				}
			}
		}
	}

	private static void mano(Pintor p, Golpeo.Vista v, long ahora, float dt, float medio) {
		float y = medio + DONDE[ultimo] * RECORRE;
		int suyo = color(DONDE[ultimo]);
		if (salta > 0) {
			byte que = CUAL[Math.floorMod(dados - 1, CUENTAS)];
			for (int l = que == Percusion.AMBOS ? -1 : 0; l < 2; l += 2) {
				for (int k = 0; k < 4 + 9 * salta; k++) {
					LUCES.salta(linea, medio + (que == Percusion.AMBOS ? l : lado(que)) * RECORRE, 60 + 130 * salta, -30, color(que));
				}
			}
			salta = 0;
		}
		LUCES.dibuja(p, dt);
		if (!v.tope()) {
			semillas(p, v, dt, y);
		}
		if (v.clave().equals("silbato")) {
			Luces.aliento(p, linea, y, Solista.ALIENTO, suyo, ahora);
		}
		float r = 4.4F + 2 * brilla;
		int lejos = Math.round(28 + 48 * brilla), cerca = Math.round(16 + 16 * brilla);
		p.imagenDe("escena/brillo", linea - lejos / 2F, y - lejos / 2F, lejos, Luces.opaco(suyo, .3F + .45F * brilla));
		p.imagenDe("escena/brillo", linea - cerca / 2F, y - cerca / 2F, cerca, Luces.opaco(Luces.claro(suyo, .5F), .5F + .5F * brilla));
		p.caja(linea - r, y - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(suyo, .35F + .6F * brilla), .85F + .15F * brilla));
	}

	/** Las semillas, las sonajas o el badajo: van detrás de la mano y, cuando frena, siguen volando hasta chocar. */
	private static void semillas(Pintor p, Golpeo.Vista v, float dt, float y) {
		int n = v.clave().equals("cencerro") ? 1 : SEMILLAS;
		for (int i = 0; i < n; i++) {
			// Cada una a su paso: unas llegan antes que otras.
			float sigue = 260 + 900 * ((i * 7 % SEMILLAS) / (float) SEMILLAS), reposo = n == 1 ? 0 : 15 * (float) Math.sin(i * 2.4) * (.55F + .45F * (i % 3) / 2F), va = v.dentro() * (n == 1 ? 21 : 17) + (n == 1 ? 0 : 7 * (float) Math.cos(i * 2.4));
			float azar = v.pulsa() && n > 1 ? Math.min(1, Math.abs(v.rapidez()) / 200) * 260 * (float) Math.sin(i * 91.7 + antes / 23.0) : 0;
			VX[i] += ((reposo - SX[i]) * 160 - VX[i] * 11 + azar) * dt;
			VY[i] += ((va - SY[i]) * sigue - VY[i] * (float) Math.sqrt(sigue) * 1.1F) * dt;
			SX[i] = Math.clamp(SX[i] + VX[i] * dt, -30, 30);
			SY[i] = Math.clamp(SY[i] + VY[i] * dt, -30, 30);
			float r = n == 1 ? 5.4F : 1.5F + .5F * (i % 3), x = linea + SX[i], cy = y + SY[i];
			int suyo = Luces.claro(color(v.mano() + SY[i] / 60), .35F), halo = Math.round(r * 6);
			p.imagenDe("escena/brillo", x - halo / 2F, cy - halo / 2F, halo, Luces.opaco(suyo, .25F + .35F * brilla));
			p.caja(x - r, cy - r, 2 * r, 2 * r, r, Luces.opaco(suyo, .55F + .4F * brilla));
		}
	}

	// ---- El ritmo ----

	/** Los golpes llegan por la derecha a su paso y esperan junto a la mano. */
	private static void ritmo(Pintor p, Golpeo.Vista v, long ahora, float dt, float izq, float der, float medio) {
		List<Compas.Golpe> l = v.ritmo().golpes();
		float inicio = 0;
		for (int i = 0; i < v.van() - 1; i++) {
			inicio += l.get(i).dura();
		}
		float meta = v.van() == 0 ? 0 : inicio + v.lleva() * l.get(v.van() - 1).dura();
		posicion = Math.abs(meta - posicion) > 60 ? meta - 14 : acerca(posicion, meta, dt, v.van() == 0 ? 5 : 24);
		float t = 0;
		for (int i = 0; i < l.size(); i++) {
			Compas.Golpe g = l.get(i);
			float x = linea + (t - posicion) * TIC, largo = g.suena() * TIC;
			t += g.dura();
			if (x > der) {
				return;
			}
			viene(p, v, g.que(), g.fuerte(), x, largo, i < v.van(), i == v.van() && !v.completa(), i == v.van() - 1 && !v.completa(), ahora, medio, izq, der);
		}
	}

	/** Los de una canción, que llegan a su hora: los que se dan desaparecen y los que se pasan se apagan. */
	private static void cancion(Pintor p, Golpeo.Vista v, long ahora, float izq, float der, float medio) {
		Tema t = v.tema();
		boolean primera = true;
		for (int i = Math.max(0, v.van() - 8); i < t.cuantas(); i++) {
			float x = linea + (t.empieza(i) - v.pos()) * POR_MS, largo = (t.acaba(i) - t.empieza(i)) * POR_MS;
			if (x > der) {
				return;
			}
			boolean dado = Golpeo.dado(i), toca = !dado && i >= v.van() && primera;
			primera &= !toca;
			if (i < v.van() && !dado && x < linea - 60 || t.empieza(i) < Banda.pide(t)) {
				continue;
			}
			viene(p, v, (byte) (t.nota(i) & Tema.FUERTE - 1), t.nota(i) >= Tema.FUERTE, x, largo, dado, toca, dado && v.pos() < t.acaba(i), ahora, medio, izq, der);
		}
	}

	/** Uno de los golpes que llegan. @param toca si es el siguiente; @param suena si es uno de los que se mantienen y está sonando */
	private static void viene(Pintor p, Golpeo.Vista v, byte que, boolean fuerte, float x, float largo, boolean dado, boolean toca, boolean suena, long ahora, float medio, float izq, float der) {
		boolean sigue = que == Percusion.REDOBLE || v.clave().equals("silbato");
		float ve = Luces.suave((der - x) / 110), junto = toca ? Luces.suave(1 - (x - linea) / 80) : 0, late = .5F + .5F * (float) Math.sin(ahora / 210.0);
		int suyo = color(que);
		if (sigue) {
			if (!dado || suena) {
				capsula(p, suena, x, largo, medio, izq, der, junto, late, v.clave().equals("silbato") ? color(0F) : suyo);
			}
			return;
		}
		if (dado) {
			return;
		}
		if (!toca && x < linea) {
			// Se ha pasado sin darlo.
			ve *= .5F * Luces.suave(1 - (linea - x) / 60);
		}
		if (que == Percusion.AMBOS) {
			float[] dosX = {x, x}, dosY = {medio - RECORRE, medio + RECORRE};
			int hilo = Luces.opaco(suyo, ve * (.35F + .35F * junto));
			p.luz(dosX, dosY, new float[]{9, 9}, new int[]{hilo, hilo}, 2);
			p.cinta(dosX, dosY, new float[]{1.6F, 1.6F}, new int[]{hilo, hilo}, 2);
		}
		for (int q = -1; q < 2; q += 2) {
			if (que != Percusion.AMBOS && lado(que) != q) {
				continue;
			}
			float y = medio + q * RECORRE, r = (fuerte ? 8.2F : 5.6F) + junto;
			if (junto > 0 || fuerte) {
				int halo = Math.round((fuerte ? 34 : 30) + 14 * late * junto);
				p.imagenDe("escena/brillo", x - halo / 2F, y - halo / 2F, halo, Luces.opaco(suyo, Math.max(ve * (fuerte ? .32F : 0), junto * (.5F + .35F * late))));
			}
			p.caja(x - r, y - r, 2 * r, 2 * r, r, Luces.opaco(suyo, ve * (.5F + .35F * junto)));
			p.borde(x - r, y - r, 2 * r, 2 * r, r, 1, Luces.opaco(Luces.claro(suyo, .45F), ve * (.65F + .35F * junto)));
		}
		if (toca) {
			guia(p, v, que, junto, ahora, medio);
		}
	}

	/** Lo que se mantiene: un redoble o un pitido. Se va llenando mientras suena. @param suena si es el que suena ahora */
	private static void capsula(Pintor p, boolean suena, float x, float largo, float medio, float izq, float der, float junto, float late, int suyo) {
		float fin = x + largo;
		if (fin < izq) {
			return;
		}
		float h = 15 + 2 * junto, a = Partitura.orilla(x, izq, der), b = Partitura.orilla(Math.min(fin, der), izq, der);
		if (junto > 0) {
			p.luz(new float[]{x - 5, x + 4, fin - 4, fin + 5}, new float[]{medio, medio, medio, medio}, new float[]{h * 2, h * 3, h * 3, h * 2}, new int[]{Luces.opaco(suyo, 0), Luces.opaco(suyo, junto * (.3F + .35F * late)), Luces.opaco(suyo, junto * b * (.3F + .35F * late)), Luces.opaco(suyo, 0)}, 4);
		}
		p.caja(x, medio - h / 2, largo, h, h / 2, Luces.opaco(suyo, a * (.34F + .2F * junto)), Luces.opaco(suyo, b * (.34F + .2F * junto)), true);
		p.borde(x, medio - h / 2, largo, h, h / 2, 1, Luces.opaco(Luces.claro(suyo, .35F), Math.min(a, b) * (.6F + .4F * junto)));
		float lleno = suena ? Math.clamp((linea - x) / largo, 0, 1) : 0;
		if (lleno > 0) {
			p.caja(x, medio - h / 2, Math.max(h, largo * lleno), h, h / 2, Luces.opaco(suyo, a * .85F), Luces.opaco(Luces.claro(suyo, .3F), .9F), true);
		}
	}

	/** De la mano al golpe que toca, si está lejos. */
	private static void guia(Pintor p, Golpeo.Vista v, byte que, float junto, long ahora, float medio) {
		float a = que == Percusion.AMBOS ? v.mano() > 0 ? 1 : -1 : lado(que), lejos = Luces.suave((Math.abs(a - v.mano()) - .5F) / .8F) * junto;
		for (int k = 0; k < 4 && lejos > .05F; k++) {
			float va = (ahora / 900F + k / 4F) % 1, ve = (float) Math.sin(Math.PI * va) * lejos, r = 1 + 1.4F * ve, y = medio + (v.mano() + (a - v.mano()) * Luces.suave(va)) * RECORRE;
			p.caja(linea - r, y - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(color(que), .6F), ve));
		}
	}
}
