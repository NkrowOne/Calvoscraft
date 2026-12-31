package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Timbre;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** Lo que se ve al tocar con {@link Solista}: las notas de la escala, la bola que mueve el ratón y la cinta que va dibujando lo que suena. Las notas de una melodía llegan por la derecha. */
final class Partitura {
	private static final int FONDO = 0xD0131D38, FONDO2 = 0xB40F172D, FILO = 0x507FB0E6, CLARO = 0xFFC9DBF5, BLANCO = 0xFFFFFFFF;
	/** De la nota más grave a la más aguda. */
	private static final int[] COLORES = {0xFF5B8DF5, 0xFF4FC3E8, 0xFF62DDA4, 0xFFFFD25A, 0xFFFF8F6B};
	private static final float ANCHO = 430, CABECERA = 24, NOTAS = 118, PIE = 20, NOMBRES = 34, SUELTO = 5;
	/** Lo que hay debajo, en puntos de la interfaz: los objetos, la vida, la armadura y la línea de avisos. */
	private static final int SUELO = 80;
	/** Lo que corre la cinta, en unidades por segundo, lo que se recuerda y lo que tarda en irse, en milésimas. */
	private static final float CORRE = 64;
	private static final int RECUERDA = 4000, SE_VE = 4500, SE_VA = 400;
	private static final int PUNTOS = 600;

	private static final long[] CUANDO = new long[PUNTOS];
	private static final float[] DONDE = new float[PUNTOS], FUERZA = new float[PUNTOS];
	private static int ultimo = -1, cuantos;
	/** Lo que lleva tocado desde que abrió el juego, en segundos: las indicaciones se van quitando. */
	private static float tocado;
	private static float alfa, linea = -1, posicion, pie = 1;
	private static long antes;

	private Partitura() {
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "partitura"), Partitura::dibujar);
	}

	/** Otra escala u otra melodía: lo dibujado ya no vale. */
	static void cambiar() {
		cuantos = 0;
		posicion = 0;
	}

	/** @param donde el lugar en la escala; @param fuerza 0 si no suena */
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

	private static int color(float lugar, int de) {
		float k = Math.clamp(lugar / Math.max(1, de - 1), 0, 1) * (COLORES.length - 1);
		int i = Math.min((int) k, COLORES.length - 2);
		return ARGB.srgbLerp(k - i, COLORES[i], COLORES[i + 1]);
	}

	private static int opaco(int color, float cuanto) {
		return ARGB.color(Math.round(ARGB.alpha(color) * Math.clamp(cuanto, 0, 1)), color);
	}

	private static String indicacion(Solista.Vista v, boolean corta) {
		if (v.completa()) {
			return "";
		}
		if (tocado < 4) {
			return corta ? "Mantén el clic y mueve el ratón." : "Mantén el clic derecho y mueve el ratón arriba y abajo.";
		}
		if (tocado < 12) {
			return corta ? "La rueda del ratón cambia la fuerza." : "Gira la rueda del ratón para tocar más fuerte o más suave.";
		}
		if (v.melodia() != null) {
			return tocado < 60 ? "Sigue las notas a tu ritmo: te esperan." : "";
		}
		return tocado < 30 ? corta ? "Agachado y clic: otra melodía." : "Agáchate y haz clic derecho para seguir una melodía." : "";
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
		}
		float quiere = v.quieta() < SE_VE ? 1 : 1 - Math.clamp((v.quieta() - SE_VE) / (float) SE_VA, 0, 1);
		alfa += (quiere - alfa) * Math.min(1, dt * 14);
		if (alfa < .02F) {
			return;
		}
		// Con la cámara fuera, a un lado: en el centro taparía a quien toca.
		boolean fuera = !Minecraft.getInstance().options.getCameraType().isFirstPerson();
		String dice = indicacion(v, fuera);
		pie += ((dice.isEmpty() ? 0 : 1) - pie) * Math.min(1, dt * 10);
		Pintor p = new Pintor(g);
		p.alfa = alfa;
		float w = fuera ? Math.clamp(p.ancho / 2 - 85, 200, ANCHO) : Math.min(ANCHO, p.ancho - 20), h = CABECERA + NOTAS + 6 + PIE * pie;
		float x = Math.round(fuera ? p.ancho - w - 12 : (p.ancho - w) / 2), y = Math.round(p.alto - SUELO / p.unidad() - h - 4);
		p.caja(x - 1, y + 3, w + 2, h, 13, 0x38000000);
		p.caja(x, y, w, h, 12, FONDO, FONDO2, false);
		p.borde(x, y, w, h, 12, 1, FILO);
		p.texto("gruesa_13", v.nombre(), x + 14, y + 16, BLANCO);
		String lado = v.melodia() == null ? "Agachado y clic derecho: cambiar" : v.completa() ? "" : Math.min(v.van() + 1, v.melodia().pasos().length / 2) + " de " + v.melodia().pasos().length / 2;
		if (p.mide("gruesa_13", v.nombre()) + p.mide("fina_12", lado) + 40 < w) {
			p.texto("fina_12", lado, x + w - 14 - p.mide("fina_12", lado), y + 15, opaco(CLARO, .8F));
		}

		int n = v.escala().length;
		float arriba = y + CABECERA, fila = NOTAS / n, izq = x + NOMBRES, der = x + w - 8;
		p.caja(izq, arriba, der - izq, NOTAS, 6, 0x5A060B1A);
		for (int i = 0; i < n; i++) {
			float cy = alto(i, n, arriba, fila);
			boolean suya = i == v.paso(), esDo = Math.floorMod(v.escala()[i], 12) == 0;
			p.caja(izq + 3, cy - .5F, der - izq - 6, 1, 0, suya ? opaco(color(i, n), .55F) : esDo ? 0x387FB0E6 : 0x167FB0E6);
			String nombre = Timbre.nombre(v.escala()[i]);
			if (suya) {
				p.caja(x + 5, cy - 6, NOMBRES - 9, 12, 6, opaco(color(i, n), v.suena() ? 1 : .6F));
			}
			if (suya || Math.abs(i - v.paso()) > 1 || fila > 9) {
				p.texto("gruesa_8", nombre, x + 5 + (NOMBRES - 9 - p.mide("gruesa_8", nombre)) / 2F, cy + 3, suya ? 0xFF101830 : opaco(esDo ? BLANCO : CLARO, esDo ? .95F : .55F));
			}
		}

		float donde = v.melodia() == null ? izq + (der - izq) * .8F : izq + (der - izq) * .26F;
		linea = linea < 0 || alfa < .1F ? donde : linea + (donde - linea) * Math.min(1, dt * 9);
		p.recortar(izq, arriba - 2, der - izq, NOTAS + 4);
		if (v.melodia() != null) {
			melodia(p, v, arriba, fila, der, dt, ahora);
		}
		cinta(p, ahora, n, arriba, fila, izq);
		p.caja(linea - .5F, arriba, 1, NOTAS, 0, 0x66FFFFFF);
		p.sinRecortar();

		// La bola que lleva el ratón.
		float cy = alto(Math.clamp(v.mano(), -.3F, n - .7F), n, arriba, fila), r = v.suena() ? SUELTO + 3 * v.fuerza() : SUELTO;
		int suyo = color(v.mano(), n);
		if (v.suena()) {
			int halo = Math.round(34 + 30 * v.fuerza());
			p.imagenDe("escena/brillo", linea - halo / 2F, cy - halo / 2F, halo, opaco(suyo, .75F));
		}
		p.caja(linea - r, cy - r, 2 * r, 2 * r, r, opaco(suyo, v.suena() ? 1 : .75F));
		p.caja(linea - r + 2, cy - r + 2, 2 * r - 4, 2 * r - 4, r - 2, opaco(BLANCO, v.suena() ? 1 : .55F));

		if (v.completa()) {
			String t = "¡Muy bien! Has tocado la melodía completa.";
			float tw = p.mide("gruesa_13", t) + 32, tx = izq + (der - izq - tw) / 2;
			p.caja(tx, arriba + NOTAS / 2 - 13, tw, 26, 13, 0xFFFFDC7C, 0xFFF2AE38, false);
			p.texto("gruesa_13", t, tx + 16, arriba + NOTAS / 2 + 5, VentanaPropia.TINTA);
		}
		if (pie > .5F && !dice.isEmpty()) {
			dice = p.recortar("fina_12", dice, w - 16);
			p.texto("fina_12", dice, x + (w - p.mide("fina_12", dice)) / 2F, y + h - 8, opaco(CLARO, (pie - .5F) * 2));
		}
		p.fin();
	}

	private static float alto(float lugar, int n, float arriba, float fila) {
		return arriba + (n - 1 - lugar + .5F) * fila;
	}

	/** Lo que ha sonado, de ahora hacia la izquierda. */
	private static void cinta(Pintor p, long ahora, int n, float arriba, float fila, float izq) {
		float[] x = new float[PUNTOS], y = new float[PUNTOS], grosor = new float[PUNTOS];
		int[] color = new int[PUNTOS];
		int van = 0;
		for (int k = 0; k < cuantos; k++) {
			int i = Math.floorMod(ultimo - k, PUNTOS);
			float hace = ahora - CUANDO[i], cx = linea - hace / 1000 * CORRE;
			boolean fuera = hace > RECUERDA || cx < izq - 4;
			if (FUERZA[i] > 0 && !fuera) {
				x[van] = k == 0 ? linea : cx;
				y[van] = alto(DONDE[i], n, arriba, fila);
				grosor[van] = 2.5F + 6 * FUERZA[i];
				color[van++] = opaco(color(DONDE[i], n), 1 - .85F * (linea - cx) / Math.max(1, linea - izq));
			} else {
				p.cinta(x, y, grosor, color, van);
				van = 0;
			}
			if (fuera) {
				return;
			}
		}
		p.cinta(x, y, grosor, color, van);
	}

	/** Las notas de la melodía, que llegan por la derecha y esperan en la línea. */
	private static void melodia(Pintor p, Solista.Vista v, float arriba, float fila, float der, float dt, long ahora) {
		int[] pasos = v.melodia().pasos();
		float inicio = 0;
		for (int i = 0; i < v.van(); i++) {
			inicio += pasos[2 * i + 1] * .05F;
		}
		float meta = v.completa() ? inicio + pasos[2 * v.van() + 1] * .05F : inicio + (v.empezada() ? Math.min(v.lleva(), pasos[2 * v.van() + 1] * .05F) : 0);
		posicion = Math.abs(meta - posicion) > 6 ? meta : posicion + (meta - posicion) * Math.min(1, dt * 16);
		float t = 0;
		int n = v.escala().length, sigue = v.empezada() ? v.van() + 1 : v.van();
		while (2 * sigue < pasos.length && pasos[2 * sigue] == Timbre.SILENCIO) {
			sigue++;
		}
		for (int i = 0; 2 * i < pasos.length; i++) {
			float dura = pasos[2 * i + 1] * .05F, x = linea + (t - posicion) * CORRE, w = dura * CORRE - 3;
			t += dura;
			if (x > der) {
				return;
			}
			if (pasos[2 * i] == Timbre.SILENCIO || x + w < linea - 200) {
				continue;
			}
			int lugar = Solista.lugar(Timbre.DO + pasos[2 * i]), color = color(lugar, n);
			float cy = alto(lugar, n, arriba, fila), alto = Math.min(9, fila + 1.5F);
			boolean esta = i == v.van() && v.empezada();
			p.caja(x, cy - alto / 2, w, alto, alto / 2, opaco(color, i < v.van() || v.completa() ? .12F : esta ? .5F : .62F));
			if (i == sigue && !v.completa()) {
				float late = .5F + .5F * (float) Math.sin(ahora / 160.0);
				p.borde(x - 1.5F, cy - alto / 2 - 1.5F, w + 3, alto + 3, alto / 2 + 1.5F, 1.2F, opaco(BLANCO, .35F + .55F * late));
			}
		}
	}
}
