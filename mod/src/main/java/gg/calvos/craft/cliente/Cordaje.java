package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Cuerdas;
import gg.calvos.craft.juego.Cuerdas.Paso;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Lo que se ve al tocar una guitarra ({@link Rasgueo}), flotando sobre el juego como en {@link Partitura}: seis cuerdas de luz que vibran al pulsarlas,
 * los dedos en sus trastes a la izquierda y la mano que rasguea. En las piezas, lo que toca llega por la derecha y espera junto a la mano.
 */
final class Cordaje {
	private static final float ANCHO = 660, ALTO = 150;
	/** Dónde empiezan las cuerdas, lo que hay entre una y otra, dónde queda la cejuela y lo que ocupa un traste. */
	private static final float PRIMERA = 38, ENTRE = 20.5F, CEJUELA = 44, TRASTE = 34;
	/** Cuántos trastes se ven a la vez. */
	private static final int SE_VEN = 5;
	/** Lo que hay debajo, en puntos de la interfaz: los objetos, la vida, la armadura y la línea de avisos. Y el hueco para la guitarra que se lleva en las manos. */
	private static final int SUELO = 78, HUECO = 20;
	private static final int SE_VE = 5000, SE_VA = 700, CALLADO = 900;
	/** Lo que corre la estela de la mano, en unidades por segundo, y lo que se recuerda, en milésimas. */
	private static final float CORRE = 150;
	private static final int RECUERDA = 420, PUNTOS = 64, TRAMOS = 60;
	/** Lo que ocupa un tic de una pieza, y lo mínimo entre dos pulsaciones. */
	private static final float TIC = 4.8F, JUNTAS = 19;
	/** Lo que tarda en apagarse la vibración de cada cuerda, en milésimas, y lo que se separa. */
	private static final int[] DURA = {1500, 1300, 1100, 900, 750, 620};
	private static final float[] VIBRA = {8, 7.6F, 7, 6.2F, 5.4F, 4.6F}, GROSOR = {2.6F, 2.25F, 1.9F, 1.6F, 1.35F, 1.15F};

	private static final long[] CUANDO = new long[PUNTOS];
	private static final float[] DONDE = new float[PUNTOS];
	private static int ultimo = -1, cuantos;
	private static float alfa, linea = -1, brilla, titulo, pista, tocado, numeros;
	private static String dicho = "";
	private static long antes, terminada;
	private static final Luces LUCES = new Luces();
	/** Cada dedo de la mano izquierda: en qué traste está y cuánto se ve; y el traste desde el que se enseña el mástil. */
	private static final float[] DEDO = new float[6], ESTA = new float[6];
	private static float mastil;
	/** Cuánto se ve cada acorde como el elegido. */
	private static final float[] PESO = new float[6];
	/** Las que acaban de pulsarse, para que salten motas al dibujarlas. */
	private static final float[] SALTA = new float[6];

	// La pieza: dónde queda cada paso y por dónde va, que se mueve a su ritmo hacia el que toca.
	private static Cuerdas.Pieza pieza;
	private static float[] sitio = {};
	private static float posicion, desde;
	private static int va = -1;
	private static long salio;

	private Cordaje() {
	}

	/** Si está a la vista: mientras tanto, el punto de mira estorba. */
	static boolean seVe() {
		return alfa > .3F;
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "cordaje"), Cordaje::dibujar);
	}

	/** Otros acordes u otra pieza. */
	static void cambiar() {
		cuantos = 0;
		terminada = 0;
		pieza = null;
		va = -1;
		Arrays.fill(PESO, 0);
	}

	/** Suena una cuerda. */
	static void salta(int c, float fuerza) {
		SALTA[c] = fuerza;
	}

	private static float acerca(float a, float b, float dt, float prisa) {
		return a + (b - a) * Math.min(1, dt * prisa);
	}

	private static float alto(float cuerda, float arriba) {
		return arriba + PRIMERA + cuerda * ENTRE;
	}

	/** El color de una nota, de la más grave a la más aguda que se suele pulsar. */
	private static int color(int c, int traste) {
		return Luces.color((Cuerdas.nota(c, Math.max(0, traste)) - 40) / 32F);
	}

	/** Lo que no está en su ficha: al principio, qué más se puede hacer; después, solo en silencio, cómo se cambia. */
	private static String indicacion(Rasgueo.Vista v, boolean callado) {
		if (v.completa()) {
			return callado ? "Haz clic derecho para repetirla, o agáchate y haz clic derecho para elegir otra." : "";
		}
		if (tocado < 4 || Solista.dejado()) {
			return "";
		}
		if (tocado < 14 && v.serie() != null) {
			return "Cambia de acorde con los números del 1 al " + v.serie().acordes().size() + " o con la rueda del ratón.";
		}
		if (v.pieza() != null && tocado < 40) {
			return "Pulsa las cuerdas iluminadas a tu ritmo: te esperan.";
		}
		return !callado ? "" : v.pieza() == null ? "Agáchate y haz clic derecho para seguir una melodía." : "Agáchate y haz clic derecho para cambiar de melodía.";
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - antes) / 1000F, 0, .1F);
		antes = ahora;
		if (!Solista.conCuerdas() || Minecraft.getInstance().gui.screen() != null) {
			alfa = 0;
			return;
		}
		Rasgueo.Vista v = Rasgueo.vista();
		long quieta = Solista.quieta();
		tocado += v.pulsa() ? dt : 0;
		alfa = acerca(alfa, quieta < SE_VE ? 1 : 1 - Math.clamp((quieta - SE_VE) / (float) SE_VA, 0, 1), dt, 9);
		if (alfa < .02F) {
			return;
		}
		Pintor p = new Pintor(g);
		p.alfa = alfa;
		float w = Math.min(ANCHO, p.ancho - 16), izq = (p.ancho - w) / 2, der = izq + w, arriba = p.alto - SUELO / p.unidad() - HUECO - ALTO;
		boolean fuera = !Minecraft.getInstance().options.getCameraType().isFirstPerson();
		p.velo(izq - 40, arriba - 40, w + 80, ALTO + 80, ARGB.color(fuera ? 90 : 120, Luces.VELO));
		p.perfil = Luces.PERFIL;

		float donde = izq + w * (v.pieza() == null ? .8F : .45F);
		linea = linea < 0 || alfa < .1F ? donde : acerca(linea, donde, dt, 6);
		brilla = acerca(brilla, v.pulsa() ? 1 : 0, dt, v.pulsa() ? 22 : 9);
		mastil(p, v, dt, izq, arriba);
		for (int c = 0; c < 6; c++) {
			cuerda(p, v, c, ahora, izq, der, arriba);
		}
		dedos(p, v, ahora, dt, izq, arriba);
		if (v.pieza() != null) {
			pieza(p, v, ahora, der, arriba);
		}
		mano(p, v, ahora, arriba, dt);
		p.perfil = 0;
		boolean callado = !v.pulsa() && quieta > CALLADO, fiesta = v.completa() && ahora - terminada < Luces.FIESTA * 1000;
		if (v.serie() != null) {
			acordes(p, v, dt, arriba);
		}

		String dice = indicacion(v, callado);
		titulo = acerca(titulo, (callado || Solista.presenta()) && !fiesta ? 1 : 0, dt, 7);
		boolean cambia = !dice.equals(dicho);
		pista = acerca(pista, dice.isEmpty() || cambia || fiesta ? 0 : 1, dt, 7);
		if (cambia && (pista < .06F || dicho.isEmpty())) {
			dicho = dice;
		}
		Luces.rotulo(p, Solista.nombre(), titulo, dicho, pista, p.ancho / 2F, arriba - 9);
		if (!v.completa()) {
			terminada = 0;
		} else {
			terminada = terminada == 0 ? ahora : terminada;
			LUCES.fiesta(p, p.ancho / 2F, arriba + ALTO / 2, (ahora - terminada) / 1000F, dt, "Has tocado la melodía completa");
		}
		p.fin();
	}

	// ---- El mástil y los dedos ----

	private static float traste(float t, float izq) {
		return izq + CEJUELA + (t - mastil) * TRASTE;
	}

	/** Lo que se ve de un traste: por los dos lados, el mástil se deshace. */
	private static float dentro(float x, float izq) {
		return Luces.suave((x - izq - 6) / 34) * Luces.suave((izq + CEJUELA + (SE_VEN + 1.1F) * TRASTE - x) / 40);
	}

	/** Los trastes, casi invisibles, que se deslizan cuando la mano izquierda cambia de sitio. */
	private static void mastil(Pintor p, Rasgueo.Vista v, float dt, float izq, float arriba) {
		mastil = acerca(mastil, posicionDelMastil(v), dt, 7);
		float y0 = alto(0, arriba) - 7, y1 = alto(5, arriba) + 7, medio = (y0 + y1) / 2;
		for (int t = Math.max(0, (int) mastil - 1); t <= mastil + SE_VEN + 1; t++) {
			float x = traste(t, izq), ve = dentro(x, izq);
			if (ve > .02F) {
				float cuerpo = t == 0 ? 3 : 1.3F, fuerte = (t == 0 ? .6F : .3F) * ve;
				p.cinta(new float[]{x, x, x, x}, new float[]{y0, y0 + 12, y1 - 12, y1}, new float[]{cuerpo, cuerpo, cuerpo, cuerpo}, new int[]{Luces.opaco(Luces.CLARO, 0), Luces.opaco(Luces.CLARO, fuerte), Luces.opaco(Luces.CLARO, fuerte), Luces.opaco(Luces.CLARO, 0)}, 4);
			}
			// Las marcas que llevan las guitarras para orientarse.
			float m = traste(t - .5F, izq), seVe = dentro(m, izq) * .3F;
			if (t > 0 && (t % 12 == 0 || t % 12 == 3 || t % 12 == 5 || t % 12 == 7 || t % 12 == 9) && seVe > .02F) {
				for (float y : t % 12 == 0 ? new float[]{medio - ENTRE, medio + ENTRE} : new float[]{medio}) {
					p.caja(m - 2, y - 2, 4, 4, 2, Luces.opaco(Luces.CLARO, seVe));
				}
				Luces.centrado(p, "gruesa_10", String.valueOf(t), m, y1 + 10, Luces.CLARO, seVe * 1.9F);
			}
		}
	}

	/** Desde qué traste conviene enseñarlo, según lo que se pulsa ahora y lo que viene enseguida. */
	private static float posicionDelMastil(Rasgueo.Vista v) {
		int baja = 99, alta = 0;
		if (v.pieza() == null) {
			return 0;
		}
		List<Paso> pasos = v.pieza().pasos();
		for (int i = v.paso(), lleva = 0; i < pasos.size() && (lleva < 24 || i < v.paso() + 2); lleva += pasos.get(i++).dura()) {
			int suBaja = 99, suAlta = 0;
			for (int t : pasos.get(i).trastes()) {
				suBaja = t > 0 ? Math.min(suBaja, t) : suBaja;
				suAlta = Math.max(suAlta, t);
			}
			// Si no cabe junto a lo de ahora, espera a que le toque.
			if (Math.max(alta, suAlta) - Math.min(baja, suBaja) >= SE_VEN && alta > 0) {
				break;
			}
			baja = Math.min(baja, suBaja);
			alta = Math.max(alta, suAlta);
		}
		return alta <= SE_VEN ? 0 : baja - 1 - Math.max(0, SE_VEN - (alta - baja + 1)) / 2;
	}

	private static void dedos(Pintor p, Rasgueo.Vista v, long ahora, float dt, float izq, float arriba) {
		int[] t = v.dedos();
		for (int c = 0; c < 6; c++) {
			if (t[c] > 0) {
				DEDO[c] = ESTA[c] < .1F ? t[c] : acerca(DEDO[c], t[c], dt, 16);
			}
			ESTA[c] = acerca(ESTA[c], t[c] > 0 ? 1 : 0, dt, t[c] > 0 ? 14 : 18);
			float x = traste(DEDO[c] - .5F, izq), y = alto(c, arriba), ve = ESTA[c] * dentro(x, izq);
			if (ve < .03F) {
				continue;
			}
			float suena = energia(v, c, ahora), r = 6.4F + 1.2F * suena;
			int color = color(c, Math.round(DEDO[c])), halo = Math.round(28 + 16 * suena);
			p.imagenDe("escena/brillo", x - halo / 2F, y - halo / 2F, halo, Luces.opaco(color, ve * (.3F + .55F * suena)));
			p.caja(x - r, y - r, 2 * r, 2 * r, r, Luces.opaco(color, ve * (.82F + .18F * suena)));
			p.borde(x - r, y - r, 2 * r, 2 * r, r, 1, Luces.opaco(Luces.claro(color, .6F), ve));
		}
	}

	// ---- Las cuerdas ----

	/** Lo que aún vibra, de 1 a 0. Al taparla se para enseguida. */
	private static float energia(Rasgueo.Vista v, int c, long ahora) {
		long hace = ahora - v.toco()[c];
		if (v.toco()[c] == 0 || hace < 0) {
			return 0;
		}
		float queda = (float) Math.exp(-2.6 * hace / DURA[c]) * (.35F + .65F * v.brio()[c]);
		return v.suena()[c] ? queda : queda * (float) Math.exp(-(ahora - Math.max(v.calla(), v.toco()[c])) / 55.0);
	}

	/** Vibra entre el dedo y el puente, como se ve de verdad: una lente borrosa con los bordes marcados. Recién pulsada, el pico está donde la ha tocado la mano. */
	private static void cuerda(Pintor p, Rasgueo.Vista v, int c, long ahora, float izq, float der, float arriba) {
		float cy = p.encajar(alto(c, arriba)) + .5F, e = energia(v, c, ahora);
		int traste = v.dedos()[c], suya = color(c, e > .02F ? v.traste()[c] : traste);
		float desde = Math.max(izq - 30, traste(Math.max(0, e > .02F ? v.traste()[c] : traste), izq)), hasta = der + 30, pico = Math.clamp((linea - desde) / (hasta - desde), .1F, .9F);
		float recien = (float) Math.exp(-(ahora - v.toco()[c]) / 90.0), muda = traste == Cuerdas.MUDA && v.pieza() == null ? .4F : 1;
		float[] x = new float[TRAMOS + 1], y = new float[TRAMOS + 1], abajo = new float[TRAMOS + 1], recta = new float[TRAMOS + 1], grosor = new float[TRAMOS + 1], fino = new float[TRAMOS + 1], lente = new float[TRAMOS + 1];
		int[] base = new int[TRAMOS + 1], borde = new int[TRAMOS + 1], luz = new int[TRAMOS + 1];
		float late = (float) Math.sin(ahora / (9.0 + c * .7));
		for (int k = 0; k <= TRAMOS; k++) {
			x[k] = izq + (der - izq) * k / TRAMOS;
			float u = (x[k] - desde) / (hasta - desde), forma = 0;
			if (u > 0) {
				float curva = (float) Math.sin(Math.PI * u), punta = u < pico ? u / pico : (1 - u) / (1 - pico);
				forma = curva + (punta - curva) * recien;
			}
			float abre = forma * e * VIBRA[c], ve = Partitura.orilla(x[k], izq, der);
			recta[k] = cy;
			y[k] = cy - abre * (.82F + .18F * late);
			abajo[k] = cy + abre * (.82F - .18F * late);
			grosor[k] = GROSOR[c];
			fino[k] = Math.max(1, GROSOR[c] * .7F);
			lente[k] = 2 * abre + 5 + 5 * e;
			int tinte = ARGB.srgbLerp(Math.min(1, e * 1.6F), Luces.CLARO, suya);
			// Donde se abre, la cuerda quieta deja de verse.
			float abierta = Math.min(1, abre / 2.2F);
			base[k] = Luces.opaco(tinte, ve * muda * (.6F + .35F * e) * (1 - .8F * abierta));
			borde[k] = Luces.opaco(Luces.claro(suya, .35F), ve * abierta * (.55F + .4F * e));
			luz[k] = Luces.opaco(suya, ve * Math.min(1, forma * 1.5F + .15F) * Math.min(.62F, e * .85F));
		}
		if (e > .02F) {
			p.luz(x, recta, lente, luz, TRAMOS + 1);
			p.cinta(x, y, fino, borde, TRAMOS + 1);
			p.cinta(x, abajo, fino, borde, TRAMOS + 1);
		}
		p.cinta(x, recta, grosor, base, TRAMOS + 1);
	}

	// ---- La mano que rasguea ----

	private static void mano(Pintor p, Rasgueo.Vista v, long ahora, float arriba, float dt) {
		if (cuantos == 0 || ahora - CUANDO[ultimo] >= 6) {
			ultimo = (ultimo + 1) % PUNTOS;
			cuantos = Math.min(cuantos + 1, PUNTOS);
			CUANDO[ultimo] = ahora;
			// Un clic sin mover el ratón la lleva al otro lado: se ve pasar.
			DONDE[ultimo] = cuantos == 1 ? v.mano() : acerca(DONDE[Math.floorMod(ultimo - 1, PUNTOS)], v.mano(), dt, Math.abs(v.mano() - DONDE[Math.floorMod(ultimo - 1, PUNTOS)]) > 1.5F ? 22 : 45);
		}
		float mano = DONDE[ultimo], cy = alto(mano, arriba);
		int color = Luces.color(.1F + .8F * mano / 5);
		float[] x = new float[PUNTOS], y = new float[PUNTOS], halo = new float[PUNTOS], cuerpo = new float[PUNTOS];
		int[] luz = new int[PUNTOS], tinte = new int[PUNTOS];
		int van = 0;
		for (int k = 0; k < cuantos; k++) {
			int i = Math.floorMod(ultimo - k, PUNTOS);
			float hace = ahora - CUANDO[i], queda = 1 - hace / RECUERDA;
			if (queda <= 0) {
				break;
			}
			x[van] = linea - hace / 1000 * CORRE;
			y[van] = alto(DONDE[i], arriba);
			halo[van] = 8 + 20 * queda;
			cuerpo[van] = 1 + 5 * queda;
			luz[van] = Luces.opaco(color, .4F * queda * brilla);
			tinte[van++] = Luces.opaco(Luces.claro(color, .3F + .5F * queda), .75F * queda * queda * brilla);
		}
		p.luz(x, y, halo, luz, van);
		p.cinta(x, y, cuerpo, tinte, van);
		for (int c = 0; c < 6; c++) {
			if (SALTA[c] > 0 && ahora >= v.toco()[c]) {
				for (int k = 0; k < (v.pieza() == null ? 2 : 7) + 3 * SALTA[c]; k++) {
					LUCES.salta(linea, alto(c, arriba), 50 + 90 * SALTA[c], -15, color(c, v.traste()[c]));
				}
				SALTA[c] = 0;
			}
		}
		p.perfil = 0;
		LUCES.dibuja(p, dt);
		p.perfil = Luces.PERFIL;
		float r = 4.2F + 1.8F * brilla;
		int lejos = Math.round(26 + 44 * brilla), cerca = Math.round(15 + 15 * brilla);
		p.imagenDe("escena/brillo", linea - lejos / 2F, cy - lejos / 2F, lejos, Luces.opaco(color, .3F + .45F * brilla));
		p.imagenDe("escena/brillo", linea - cerca / 2F, cy - cerca / 2F, cerca, Luces.opaco(Luces.claro(color, .5F), .5F + .5F * brilla));
		p.caja(linea - r, cy - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(color, .35F + .6F * brilla), .85F + .15F * brilla));
	}

	// ---- Los acordes ----

	/** Sus nombres, sueltos sobre las cuerdas. Los números salen mientras sirven para elegirlos. */
	private static void acordes(Pintor p, Rasgueo.Vista v, float dt, float arriba) {
		List<Cuerdas.Acorde> l = v.serie().acordes();
		float cada = 62, base = arriba + 17, x0 = p.ancho / 2F - cada * (l.size() - 1) / 2;
		numeros = acerca(numeros, Solista.conNumeros() ? 1 : 0, dt, 9);
		for (int i = 0; i < l.size(); i++) {
			PESO[i] = acerca(PESO[i], i == v.acorde() ? 1 : 0, dt, 16);
			String nombre = l.get(i).nombre();
			float cx = x0 + i * cada, es = PESO[i], medio = Math.max(p.mide("gruesa_15", nombre), p.mide("gruesa_18", nombre) * es) / 2F;
			if (es > .03F) {
				p.imagenDe("escena/brillo", cx - 38, base - 24, 76, 36, Luces.opaco(Luces.ORO, .22F * es));
				Luces.centrado(p, "gruesa_18", nombre, cx, base, Luces.ORO, es);
			}
			Luces.centrado(p, "gruesa_15", nombre, cx, base, Luces.CLARO, .9F * (1 - es));
			Luces.flota(p, "gruesa_10", String.valueOf(i + 1), cx - medio - 9, base - 5, es > .5F ? Luces.ORO : Luces.CLARO, (.8F + .1F * es) * numeros);
		}
	}

	// ---- La pieza ----

	/** Lo que toca llega por la derecha a su ritmo y se queda junto a la mano hasta que se pulsa. */
	private static void pieza(Pintor p, Rasgueo.Vista v, long ahora, float der, float arriba) {
		List<Paso> pasos = v.pieza().pasos();
		if (pieza != v.pieza()) {
			pieza = v.pieza();
			sitio = new float[pasos.size()];
			for (int i = 1; i < sitio.length; i++) {
				float ocupa = pasos.get(i - 1).dura() * TIC;
				sitio[i] = sitio[i - 1] + Math.max(JUNTAS, ocupa < 90 ? ocupa : 90 + (ocupa - 90) * .45F);
			}
			va = -1;
		}
		if (va != v.paso()) {
			desde = va < 0 || v.paso() < va ? sitio[v.paso()] - (v.paso() == 0 ? 60 : 0) : posicion;
			salio = ahora;
			va = v.paso();
		}
		float dura = va == 0 ? 500 : pasos.get(va - 1).dura() * 50 * .94F;
		posicion = desde + (sitio[va] - desde) * Math.clamp((ahora - salio) / dura, 0, 1);
		if (v.completa()) {
			return;
		}
		for (int i = va; i < sitio.length; i++) {
			float x = linea + sitio[i] - posicion;
			if (x > der) {
				break;
			}
			int[] t = pasos.get(i).trastes();
			boolean toca = i == va;
			float ve = Luces.suave((der - x) / 110) * (toca ? 1 : .78F), junto = toca ? Luces.suave(1 - (x - linea) / 70) : 0, late = .5F + .5F * (float) Math.sin(ahora / 210.0);
			int una = -1, otra = -1;
			for (int c = 0; c < 6; c++) {
				if (t[c] != Cuerdas.MUDA && (!toca || (v.faltan() & 1 << c) != 0)) {
					una = una < 0 ? c : una;
					otra = c;
				}
			}
			if (una < 0) {
				continue;
			}
			if (otra > una) {
				// Las que van a la vez, unidas por un hilo de luz.
				float y0 = alto(una, arriba), y1 = alto(otra, arriba);
				int arribaColor = Luces.opaco(color(una, t[una]), ve * (.55F + .3F * junto)), abajoColor = Luces.opaco(color(otra, t[otra]), ve * (.55F + .3F * junto));
				p.luz(new float[]{x, x}, new float[]{y0, y1}, new float[]{9, 9}, new int[]{arribaColor, abajoColor}, 2);
				p.cinta(new float[]{x, x}, new float[]{y0, y1}, new float[]{1.6F, 1.6F}, new int[]{arribaColor, abajoColor}, 2);
			}
			for (int c = una; c <= otra; c++) {
				if (t[c] == Cuerdas.MUDA || toca && (v.faltan() & 1 << c) == 0) {
					continue;
				}
				int color = color(c, t[c]);
				float y = alto(c, arriba), r = 6.6F + .8F * junto;
				if (junto > 0) {
					int halo = Math.round(34 + 12 * late);
					p.imagenDe("escena/brillo", x - halo / 2F, y - halo / 2F, halo, Luces.opaco(color, junto * (.5F + .35F * late)));
				}
				p.caja(x - r, y - r, 2 * r, 2 * r, r, Luces.opaco(color, ve * (.8F + .15F * junto)));
				p.borde(x - r, y - r, 2 * r, 2 * r, r, 1, Luces.opaco(Luces.claro(color, .5F), ve));
			}
			if (toca && junto > 0) {
				guia(p, v, una, otra, t, junto, ahora, arriba);
			}
		}
	}

	/** De la mano a la cuerda que toca, si está lejos. */
	private static void guia(Pintor p, Rasgueo.Vista v, int una, int otra, int[] t, float junto, long ahora, float arriba) {
		int c = Math.abs(v.mano() - una) < Math.abs(v.mano() - otra) ? una : otra;
		float lejos = Luces.suave((Math.abs(c - v.mano()) - .9F) / 1.1F) * junto, de = alto(v.mano(), arriba), a = alto(c, arriba);
		for (int k = 0; k < 4 && lejos > .05F; k++) {
			float va = (ahora / 900F + k / 4F) % 1, ve = (float) Math.sin(Math.PI * va) * lejos, r = 1 + 1.4F * ve, y = de + (a - de) * Luces.suave(va);
			p.caja(linea - r, y - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(color(c, t[c]), .6F), ve));
		}
	}
}
