package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Camino.Barra;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Lo que se ve al tocar con {@link Solista}, flotando sobre el juego y sin ventana: la voz del instrumento es una luz que sube y baja con el ratón y deja una estela;
 * las notas de la melodía, o de la canción, llegan por la derecha y se llenan de color mientras suenan. Las seguidas van unidas en una cinta, que enseña el camino de una a otra.
 * Arriba y abajo se mide en semitonos, con las alturas como en MIDI.
 */
final class Partitura {
	private static final float ANCHO = 660, NOTAS = 150, ORILLA = 110;
	/** Lo que hay debajo, en puntos de la interfaz: los objetos, la vida, la armadura y la línea de avisos. */
	private static final int SUELO = 78;
	/** Lo que corre la estela, en unidades por segundo, lo que se recuerda y lo que tarda en irse, en milésimas. */
	private static final float CORRE = 84, CORRE_TEMA = 112;
	private static final int RECUERDA = 3600, SE_VE = 5000, SE_VA = 700, CALLADO = 800;
	private static final int PUNTOS = 480, TRAMOS = 24;
	/** Cuántas milésimas puede haber entre dos notas que se dibujan unidas. */
	private static final int JUNTAS = 80;

	private static final long[] CUANDO = new long[PUNTOS];
	private static final float[] DONDE = new float[PUNTOS], FUERZA = new float[PUNTOS];
	/** Donde se prepara la estela: {@link Pintor} se queda con una copia de lo que dibuja. */
	private static final float[] X = new float[PUNTOS], Y = new float[PUNTOS], HALO = new float[PUNTOS], CUERPO = new float[PUNTOS], ALMA = new float[PUNTOS];
	private static final int[] LUZ = new int[PUNTOS], COLOR = new int[PUNTOS], BLANCO = new int[PUNTOS];
	private static int ultimo = -1, cuantos;
	/** Lo que lleva tocado desde que abrió el juego, en segundos: las indicaciones se van quitando. Y, de ello, lo acompañado por la mano izquierda. */
	private static float tocado, acompanado;
	private static float alfa, linea = -1, posicion, brilla, titulo, pista, lluvia, corre = CORRE;
	private static final Luces LUCES = new Luces();
	private static String dicho = "";
	private static long antes, terminada;
	private static int iba = -1;
	private static boolean salta;
	private static float salpicado;
	/** Lo que se ve de la escala: la altura que queda en medio, lo que sube cada semitono y entre cuáles se reparten los colores. */
	private static float centro = -1, sube = 9, grave = 60, aguda = 84;

	private Partitura() {
	}

	/** Si está a la vista: mientras tanto, el punto de mira estorba. */
	static boolean seVe() {
		return alfa > .3F;
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "partitura"), Partitura::dibujar);
	}

	/** Otra escala u otra melodía: lo dibujado ya no vale. */
	static void cambiar() {
		cuantos = 0;
		posicion = 0;
		terminada = 0;
		iba = -1;
		centro = -1;
	}

	/** @param donde a qué altura; @param fuerza 0 si no suena */
	static void anotar(long ahora, float donde, float fuerza) {
		if (cuantos > 0 && ahora - CUANDO[ultimo] < 8) {
			return;
		}
		ultimo = (ultimo + 1) % PUNTOS;
		cuantos = Math.min(cuantos + 1, PUNTOS);
		CUANDO[ultimo] = ahora;
		DONDE[ultimo] = donde;
		FUERZA[ultimo] = fuerza;
	}

	private static int color(float altura) {
		return Luces.color((altura - grave) / Math.max(1, aguda - grave));
	}

	/** Las primeras veces, cómo se toca; después, solo en silencio, cómo se cambia. */
	private static String indicacion(Solista.Vista v, boolean callado) {
		if (v.tema() != null) {
			return callado || Actuacion.anda() ? Actuacion.indicacion() : "";
		}
		if (v.completa()) {
			return callado ? "Haz clic derecho para repetirla, o agáchate y haz clic derecho para elegir otra." : "";
		}
		if (tocado < 4) {
			return "Mantén el clic derecho y mueve el ratón arriba y abajo.";
		}
		if (Solista.acompanado() && acompanado < 7) {
			return "La mano izquierda toca sola el acompañamiento.";
		}
		if (tocado < 11 && !v.timbre().fuelle()) {
			return "Gira la rueda del ratón para tocar más fuerte o más suave.";
		}
		if (v.melodia() != null && tocado < 40) {
			return "Sigue las notas a tu ritmo: te esperan.";
		}
		return !callado ? "" : v.melodia() == null ? "Agáchate y haz clic derecho para seguir una melodía." : "Agáchate y haz clic derecho para cambiar de melodía.";
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - antes) / 1000F, 0, .1F);
		antes = ahora;
		Solista.Vista v = Solista.vista();
		if (v == null || Minecraft.getInstance().gui.screen() != null) {
			alfa = 0;
			return;
		}
		if (v.suena()) {
			tocado += dt;
			acompanado += Solista.acompanado() ? dt : 0;
		}
		alfa += ((v.quieta() < SE_VE ? 1 : 1 - Math.clamp((v.quieta() - SE_VE) / (float) SE_VA, 0, 1)) - alfa) * Math.min(1, dt * 9);
		if (alfa < .02F) {
			return;
		}
		Pintor p = new Pintor(g);
		p.alfa = alfa;
		float w = Math.min(ANCHO, p.ancho - 16), izq = (p.ancho - w) / 2, der = izq + w, arriba = p.alto - SUELO / p.unidad() - NOTAS;
		encuadrar(v, dt);
		boolean fuera = !Minecraft.getInstance().options.getCameraType().isFirstPerson();
		p.velo(izq - 40, arriba - 40, w + 80, NOTAS + 80, ARGB.color(fuera ? 90 : 120, Luces.VELO));

		boolean llegan = v.melodia() != null || v.tema() != null;
		corre = v.tema() == null ? CORRE : CORRE_TEMA;
		float donde = izq + w * (llegan ? .3F : .62F);
		linea = linea < 0 || alfa < .1F ? donde : linea + (donde - linea) * Math.min(1, dt * 6);
		brilla += ((v.suena() ? .55F + .45F * v.fuerza() : 0) - brilla) * Math.min(1, dt * (v.suena() ? 22 : 9));
		float cy = alto(v.altura(), arriba);
		int suyo = color(v.altura());
		lineas(p, v, izq, der, arriba);
		if (v.melodia() != null) {
			melodia(p, v, arriba, izq, der, cy, dt, ahora);
		} else if (v.tema() != null) {
			tema(p, v.tema(), arriba, izq, der, cy, ahora);
		}
		estela(p, ahora, arriba, izq);
		chispas(p, v, cy, suyo, dt);

		// La voz: una luz, no un botón.
		float r = 4.2F + 2.6F * brilla, late = 1 + .06F * (float) Math.sin(ahora / 90.0) * brilla;
		int halo = Math.round((26 + 62 * brilla) * late), cerca = Math.round((15 + 19 * brilla) * late);
		p.imagenDe("escena/brillo", linea - halo / 2F, cy - halo / 2F, halo, Luces.opaco(suyo, .3F + .5F * brilla));
		p.imagenDe("escena/brillo", linea - cerca / 2F, cy - cerca / 2F, cerca, Luces.opaco(Luces.claro(suyo, .5F), .5F + .5F * brilla));
		p.caja(linea - r, cy - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(suyo, .35F + .6F * brilla), .85F + .15F * brilla));
		nombres(p, v, arriba, cy - r - 8);

		// El nombre y las indicaciones solo están cuando no se toca.
		boolean callado = v.tema() == null ? !v.suena() && v.quieta() > CALLADO : !Actuacion.anda(), fiesta = v.completa() && ahora - terminada < Luces.FIESTA * 1000;
		String dice = indicacion(v, callado);
		titulo += ((callado && !fiesta ? 1 : 0) - titulo) * Math.min(1, dt * 7);
		boolean cambia = !dice.equals(dicho);
		pista += ((dice.isEmpty() || cambia || fiesta ? 0 : 1) - pista) * Math.min(1, dt * 7);
		if (cambia && (pista < .06F || dicho.isEmpty())) {
			dicho = dice;
		}
		Luces.rotulo(p, v.nombre(), titulo, dicho, pista, p.ancho / 2F, arriba - 9);
		if (v.completa()) {
			LUCES.fiesta(p, p.ancho / 2F, arriba + NOTAS / 2, (ahora - terminada) / 1000F, dt, v.tema() == null ? "Has tocado la melodía completa" : Actuacion.resultado());
		}
		p.fin();
	}

	private static float alto(float altura, float arriba) {
		return arriba + NOTAS / 2 - (altura - centro) * sube;
	}

	/** Enseña la parte que hace falta: en una melodía, sus notas; al tocar libre, las que quedan cerca, y sigue a la luz si se aleja. */
	private static void encuadrar(Solista.Vista v, float dt) {
		float cada = 8.6F, medio = centro < 0 ? v.altura() : centro;
		grave = v.escala()[0];
		aguda = v.escala()[v.escala().length - 1];
		if (v.melodia() != null) {
			int[] notas = IntStream.iterate(0, i -> i < v.melodia().pasos().length, i -> i + 2).map(i -> v.melodia().pasos()[i]).filter(n -> n != Timbre.SILENCIO).map(n -> Timbre.DO + n).sorted().toArray();
			grave = notas[0];
			aguda = notas[notas.length - 1];
		}
		if (v.melodia() != null || v.tema() != null) {
			medio = (grave + aguda) / 2;
			cada = Math.clamp(NOTAS / (aguda - grave + 3.5F), 5, 13);
		}
		float cabe = NOTAS / 2 / cada - 2;
		medio = Math.clamp(medio, v.altura() - cabe, v.altura() + cabe);
		centro = centro < 0 ? medio : centro + (medio - centro) * Math.min(1, dt * 6);
		sube = alfa < .1F ? cada : sube + (cada - sube) * Math.min(1, dt * 6);
	}

	/** En una melodía, el de la nota que suena. Al tocar libre, también los de sus vecinas, que pasan junto a la luz. */
	private static void nombres(Pintor p, Solista.Vista v, float arriba, float encima) {
		boolean llegan = v.melodia() != null || v.tema() != null;
		for (int n : v.escala()) {
			float cerca = Luces.suave(1 - Math.abs(n - v.altura()) / 4.6F);
			if (llegan ? n != v.nota() : cerca < .05F) {
				continue;
			}
			String t = Timbre.nombre(n);
			int c = Luces.claro(color(n), .6F);
			if (llegan) {
				Luces.flota(p, "gruesa_13", t, linea - p.mide("gruesa_13", t) / 2F, encima, c, .6F + .4F * brilla);
			} else {
				boolean esta = n == v.nota();
				Luces.flota(p, esta ? "gruesa_15" : "gruesa_10", t, linea + 22, alto(n, arriba) + (esta ? 5 : 3.5F), c, (esta ? .75F + .25F * brilla : .75F * cerca) * dentro(alto(n, arriba), arriba));
			}
		}
	}

	/** Lo que se ve de algo que está a esa altura: por arriba y por abajo, la partitura también se deshace. */
	private static float dentro(float y, float arriba) {
		return Luces.suave((Math.min(y - arriba, arriba + NOTAS - y) + 12) / 26);
	}

	/** Lo que se ve de algo que está ahí: por los lados, la partitura se deshace. */
	static float orilla(float x, float izq, float der) {
		return Luces.suave(Math.min(x - izq, der - x) / ORILLA);
	}

	/** Una línea por nota, casi invisible, que se enciende cerca de la luz. */
	private static void lineas(Pintor p, Solista.Vista v, float izq, float der, float arriba) {
		float[] x = new float[TRAMOS + 1], y = new float[TRAMOS + 1], grosor = new float[TRAMOS + 1];
		int[] color = new int[TRAMOS + 1];
		for (int n : v.escala()) {
			float cerca = Luces.suave(1 - Math.abs(n - v.altura()) / 2.6F) * (.45F + .55F * brilla), tenue = Math.floorMod(n, 12) == 0 ? .2F : .085F, cy = p.encajar(alto(n, arriba)) + .5F, ve = dentro(cy, arriba);
			if (ve < .02F) {
				continue;
			}
			for (int k = 0; k <= TRAMOS; k++) {
				x[k] = izq + (der - izq) * k / TRAMOS;
				y[k] = cy;
				grosor[k] = 1;
				float d = (x[k] - linea) / 120, luz = cerca * (float) Math.exp(-d * d);
				color[k] = Luces.opaco(ARGB.srgbLerp(luz, Luces.CLARO, color(n)), ve * orilla(x[k], izq, der) * (tenue + .7F * luz));
			}
			p.cinta(x, y, grosor, color, TRAMOS + 1);
		}
	}

	/** Lo que ha sonado, de ahora hacia la izquierda, como la cola de un cometa. */
	private static void estela(Pintor p, long ahora, float arriba, float izq) {
		float[] x = X, y = Y, halo = HALO, cuerpo = CUERPO, alma = ALMA;
		int[] luz = LUZ, color = COLOR, blanco = BLANCO;
		int van = 0;
		for (int k = 0; k <= cuantos; k++) {
			int i = Math.floorMod(ultimo - k, PUNTOS);
			float hace = k == cuantos ? RECUERDA + 1 : ahora - CUANDO[i], cx = linea - hace / 1000 * corre;
			boolean fin = hace > RECUERDA || cx < izq;
			if (!fin && FUERZA[i] > 0) {
				float queda = 1 - (linea - cx) / Math.max(1, linea - izq), fresca = queda * queda;
				int suyo = color(DONDE[i]);
				x[van] = k == 0 ? linea : cx;
				y[van] = alto(DONDE[i], arriba);
				cuerpo[van] = (2.2F + 6.5F * FUERZA[i]) * (.45F + .55F * queda);
				halo[van] = cuerpo[van] * 2 + 16 * fresca + 5;
				alma[van] = cuerpo[van] * .42F * queda;
				luz[van] = Luces.opaco(suyo, .42F * queda);
				color[van] = Luces.opaco(suyo, .15F * Luces.suave(queda * 5) + .8F * queda);
				blanco[van++] = Luces.opaco(Luces.BLANCO, .85F * fresca);
			} else {
				p.luz(x, y, halo, luz, van);
				p.cinta(x, y, cuerpo, color, van);
				p.cinta(x, y, alma, blanco, van);
				van = 0;
			}
			if (fin) {
				return;
			}
		}
	}

	/** Las notas de la melodía, que llegan por la derecha y esperan junto a la luz. */
	private static void melodia(Pintor p, Solista.Vista v, float arriba, float izq, float der, float cy, float dt, long ahora) {
		int[] pasos = v.melodia().pasos();
		float inicio = 0;
		for (int i = 0; i < v.van(); i++) {
			inicio += pasos[2 * i + 1] * .05F;
		}
		float esta = pasos[2 * v.van() + 1] * .05F, meta = inicio + (v.completa() ? esta : v.empezada() ? Math.min(v.lleva(), esta) : 0);
		posicion = Math.abs(meta - posicion) > 6 ? meta : posicion + (meta - posicion) * Math.min(1, dt * 16);
		float t = 0;
		int sigue = v.empezada() ? v.van() + 1 : v.van(), toca = -1;
		while (2 * sigue < pasos.length && pasos[2 * sigue] == Timbre.SILENCIO) {
			sigue++;
		}
		List<Barra> l = new ArrayList<>();
		for (int i = 0; 2 * i < pasos.length; i++) {
			float dura = pasos[2 * i + 1] * .05F, x = linea + (t - posicion) * CORRE, w = dura * CORRE - 3;
			t += dura;
			if (x > der) {
				break;
			}
			if (pasos[2 * i] == Timbre.SILENCIO || x + w < izq) {
				continue;
			}
			int n = Timbre.DO + pasos[2 * i], otra = 2 * i + 2 < pasos.length ? pasos[2 * i + 2] : Timbre.SILENCIO;
			toca = i == sigue && !v.completa() ? l.size() : toca;
			l.add(new Barra(x, w, alto(n, arriba), color(n), otra != Timbre.SILENCIO && otra != pasos[2 * i]));
		}
		notas(p, l, toca, 60, izq, der, cy, ahora);
		if (v.empezada() || v.completa()) {
			Camino.tocado(p, l, grosor(), izq - 20, linea, izq, der);
		}
	}

	/** Las notas de la canción, que no esperan: se llena lo que se ha tocado de cada una. */
	private static void tema(Pintor p, Tema t, float arriba, float izq, float der, float cy, long ahora) {
		float pos = Actuacion.pos();
		List<Barra> l = new ArrayList<>();
		int toca = -1, desde = -1, fin = Math.round((pos + 200) / Actuacion.MARCA);
		for (int i = 0; i < t.cuantas(); i++) {
			float x = linea + (t.empieza(i) - pos) / 1000 * corre, w = Math.max(grosor(), (t.acaba(i) - t.empieza(i)) / 1000F * corre - 2);
			if (x > der) {
				break;
			}
			if (x + w < izq) {
				continue;
			}
			toca = i == Actuacion.van() && Actuacion.anda() ? l.size() : toca;
			l.add(new Barra(x, w, alto(Actuacion.nota(i), arriba), color(Actuacion.nota(i)), t.parte() != Tema.Parte.RITMO && i + 1 < t.cuantas() && t.empieza(i + 1) - t.acaba(i) < JUNTAS && t.nota(i + 1) != t.nota(i)));
		}
		notas(p, l, toca, 90, izq, der, cy, ahora);
		// Lo que ha sonado bien, a trozos.
		for (int k = Math.round((pos + (izq - linea) * 1000 / corre) / Actuacion.MARCA); k <= fin; k++) {
			boolean bien = k < fin && Actuacion.bien(k);
			if (bien && desde < 0) {
				desde = k;
			} else if (!bien && desde >= 0) {
				Camino.tocado(p, l, grosor(), linea + (desde * Actuacion.MARCA - pos) / 1000 * corre, linea + (k * Actuacion.MARCA - pos) / 1000 * corre, izq, der);
				desde = -1;
			}
		}
	}

	/** Lo que tiene de alto una nota. */
	private static float grosor() {
		return Math.clamp(sube * 1.25F, 9, 13);
	}

	/** Las que llegan. @param toca el lugar de la que toca ahora, o -1; @param lejos a qué distancia de la luz empieza a encenderse */
	private static void notas(Pintor p, List<Barra> l, int toca, float lejos, float izq, float der, float cy, long ahora) {
		float h = grosor(), junto = toca < 0 ? 0 : Luces.suave(1 - (l.get(toca).x() - linea) / lejos);
		if (junto > 0) {
			// La que toca ahora respira, y unas motas de luz van hacia ella.
			Barra b = l.get(toca);
			float late = junto * (.35F + .35F * (.5F + .5F * (float) Math.sin(ahora / 210.0)));
			p.luz(new float[]{b.x() - 5, b.x() + 3, b.fin() - 3, b.fin() + 5}, new float[]{b.y(), b.y(), b.y(), b.y()}, new float[]{h * 2, h * 3.3F, h * 3.3F, h * 2}, new int[]{Luces.opaco(b.color(), 0), Luces.opaco(b.color(), late * orilla(b.x(), izq, der)), Luces.opaco(b.color(), late * orilla(Math.min(b.fin(), der), izq, der)), Luces.opaco(b.color(), 0)}, 4);
			guia(p, cy, b.y(), junto, b.color(), ahora);
		}
		Camino.dibuja(p, l, h, izq, der);
	}

	/** Las chispas de empezar bien una nota, a esa altura. */
	static void salpica(float altura) {
		salta = true;
		salpicado = altura;
	}

	/** De la luz a la nota que toca, si está lejos. */
	private static void guia(Pintor p, float desde, float hasta, float cuanto, int color, long ahora) {
		float lejos = Luces.suave((Math.abs(hasta - desde) / sube - 1.4F) / 2) * cuanto;
		if (lejos < .05F) {
			return;
		}
		for (int k = 0; k < 4; k++) {
			float va = (ahora / 900F + k / 4F) % 1, ve = (float) Math.sin(Math.PI * va) * lejos, r = 1 + 1.4F * ve, y = desde + (hasta - desde) * Luces.suave(va);
			p.caja(linea - r, y - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(color, .6F), ve));
		}
	}

	/** Al empezar una nota de la melodía saltan unas cuantas; mientras suena bien, alguna suelta. */
	private static void chispas(Pintor p, Solista.Vista v, float cy, int color, float dt) {
		if (v.melodia() != null && v.suena()) {
			int va = v.empezada() ? v.van() : iba;
			if (va != iba) {
				for (int k = 0; k < 14; k++) {
					LUCES.salta(linea, cy, 100, -CORRE * .35F, color);
				}
				iba = va;
			}
			lluvia += dt * (v.empezada() ? 18 : 0);
			for (; lluvia > 1; lluvia--) {
				LUCES.salta(linea, cy, 42, -CORRE * .35F, color);
			}
		}
		if (v.tema() != null) {
			for (int k = 0; salta && k < 14; k++) {
				LUCES.salta(linea, cy, 100, -corre * .35F, color(salpicado));
			}
			salta = false;
			lluvia += v.suena() && Actuacion.bien(Math.round(Actuacion.pos()) / Actuacion.MARCA) ? dt * 18 : 0;
			for (; lluvia > 1; lluvia--) {
				LUCES.salta(linea, cy, 42, -corre * .35F, color);
			}
		}
		if (!v.completa()) {
			terminada = 0;
		} else if (terminada == 0) {
			terminada = antes;
			iba = -1;
		}
		LUCES.dibuja(p, dt);
	}
}
