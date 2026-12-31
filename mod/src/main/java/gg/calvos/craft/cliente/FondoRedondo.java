package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

/** Rectángulos redondeados de bordes suaves, dibujados con vértices de color: el fondo de los nombres de la ciudad (ciudad/Globo.java) para las marcas de los mapas. */
public final class FondoRedondo {
	/** Lo que sobresale por arriba y por abajo de un letrero del mapa, y a cada lado. */
	public static final int MARGEN = 3;
	/** Lo que sobresale del icono por cada lado. */
	public static final float MARGEN_ICONO = 1.5F;
	private static final int A_LOS_LADOS = 4;
	private static final float SUAVE = 0xB8 / 255F;
	private static final int TRAMOS = 8;
	private static final String[] CALAVERA = {
		"..#####..",
		".#######.",
		".#######.",
		".#..#..#.",
		".#..#..#.",
		".###.###.",
		"..#####..",
		"..#.#.#..",
		"........."
	};
	private static final float BORDE = 0.6F;

	private final Matrix4f sitio;
	private final VertexConsumer pincel;
	private final float r;
	private final float g;
	private final float b;
	private final float a;

	private FondoRedondo(Matrix4f sitio, VertexConsumer pincel, float r, float g, float b, float a) {
		this.sitio = sitio;
		this.pincel = pincel;
		this.r = r;
		this.g = g;
		this.b = b;
		this.a = a;
	}

	/** El de un letrero, a partir del rectángulo que lo ocupa. */
	public static void letrero(Matrix4f sitio, VertexConsumer pincel, float x, float y, int ancho, int alto, float opacidad) {
		new FondoRedondo(sitio, pincel, 0x1C / 255F, 0x3A / 255F, 0x6E / 255F, SUAVE * opacidad)
			.pintar(x - A_LOS_LADOS, y - MARGEN, x + ancho + A_LOS_LADOS, y + alto + MARGEN, 8);
	}

	/** El icono de la última muerte: la calavera de Xaero viene con un cuadro negro opaco, así que se dibuja aquí, sobre su color. */
	public static void calavera(Matrix4f base, VertexConsumer pincel, int fondo, boolean oscura, float tamano, float opacidad) {
		Matrix4f sitio = new Matrix4f(base).scale(tamano, tamano, 1);
		float m = MARGEN_ICONO + 1;
		new FondoRedondo(sitio, pincel, (fondo >> 16 & 0xFF) / 255F, (fondo >> 8 & 0xFF) / 255F, (fondo & 0xFF) / 255F, SUAVE * opacidad).pintar(-5 - m, -9 - m, 4 + m, m, 4);
		// La calavera, algo más firme que su fondo: aun de lejos se reconoce.
		float firme = Math.min(1, opacidad * 1.6F);
		FondoRedondo hueso = oscura ? new FondoRedondo(sitio, pincel, 0.08F, 0.09F, 0.13F, firme) : new FondoRedondo(sitio, pincel, 0.96F, 0.97F, 1, firme);
		for (int y = 0; y < CALAVERA.length; y++) {
			for (int x = 0; x < CALAVERA[y].length(); x++) {
				if (CALAVERA[y].charAt(x) == '#') {
					float a = x - 4.5F - 0.5F, b = y - 9;
					hueso.cuadro(a, b, firme, a, b + 1, firme, a + 1, b + 1, firme, a + 1, b, firme);
				}
			}
		}
	}

	/** El del icono. */
	public static void icono(Matrix4f sitio, VertexConsumer pincel, int marco, float r, float g, float b, float a) {
		new FondoRedondo(sitio, pincel, r, g, b, a).pintar(-5 - marco - MARGEN_ICONO, -9 - MARGEN_ICONO, 4 + marco + MARGEN_ICONO, MARGEN_ICONO, 4);
	}

	private void pintar(float x0, float y0, float x1, float y1, float radio) {
		float radioReal = Math.min(radio, Math.min(x1 - x0, y1 - y0) / 2);
		int puntos = 2 * (TRAMOS + 1);
		// El lado derecho, de arriba abajo: el relleno llega hasta «dentro» y se desvanece hasta «fuera». El izquierdo es su reflejo.
		float[][] dentro = new float[puntos][];
		float[][] fuera = new float[puntos][];
		for (int i = 0; i < puntos; i++) {
			boolean arriba = i <= TRAMOS;
			double angulo = Math.PI / 2 * ((arriba ? i : i - 1) / (double) TRAMOS - 1);
			float cos = (float) Math.cos(angulo);
			float sen = (float) Math.sin(angulo);
			float cx = x1 - radioReal;
			float cy = arriba ? y0 + radioReal : y1 - radioReal;
			dentro[i] = new float[]{cx + cos * (radioReal - BORDE / 2), cy + sen * (radioReal - BORDE / 2)};
			fuera[i] = new float[]{cx + cos * (radioReal + BORDE / 2), cy + sen * (radioReal + BORDE / 2)};
		}
		float eje = x0 + x1;
		for (int i = 0; i + 1 < puntos; i++) {
			float[] d = dentro[i];
			float[] e = dentro[i + 1];
			float[] f = fuera[i];
			float[] h = fuera[i + 1];
			this.cuadro(eje - d[0], d[1], this.a, eje - e[0], e[1], this.a, e[0], e[1], this.a, d[0], d[1], this.a);
			this.cuadro(d[0], d[1], this.a, e[0], e[1], this.a, h[0], h[1], 0, f[0], f[1], 0);
			this.cuadro(eje - f[0], f[1], 0, eje - h[0], h[1], 0, eje - e[0], e[1], this.a, eje - d[0], d[1], this.a);
		}
		float[] d = dentro[0];
		float[] f = fuera[0];
		this.cuadro(eje - f[0], f[1], 0, eje - d[0], d[1], this.a, d[0], d[1], this.a, f[0], f[1], 0);
		d = dentro[puntos - 1];
		f = fuera[puntos - 1];
		this.cuadro(eje - d[0], d[1], this.a, eje - f[0], f[1], 0, f[0], f[1], 0, d[0], d[1], this.a);
	}

	/** Cuatro esquinas, cada una con su opacidad: arriba a la izquierda, abajo a la izquierda, abajo a la derecha y arriba a la derecha. */
	private void cuadro(float... v) {
		for (int i = 0; i < v.length; i += 3) {
			this.pincel.addVertex(this.sitio, v[i], v[i + 1], 0).setColor(this.r, this.g, this.b, v[i + 2]);
		}
	}
}
