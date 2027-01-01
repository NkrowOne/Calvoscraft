package gg.calvos.craft.cliente;

import gg.calvos.craft.Marca;
import gg.calvos.craft.Precio;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Los premios de La Veta, La Caída y la Megaloot, cada uno en la máquina en pequeño: la pared que se rompe, el tablero por el que baja la bola y los cinco rodillos.
 * Las cantidades llegan del servidor en una tabla (Ventanas.vista); sin el modpack, se lee esa tabla. Los dibujos salen de herramientas/generar_menu_maquinas.py, con estas mismas medidas.
 */
final class TableroPremios implements VentanaPropia.Pieza {
	/** Lo que mide el tablero con sitio de sobra, y lo menos en lo que cabe. Los marcos están hechos para ALTO. */
	private static final int ALTO = 206, MINIMO = 172, ESTRECHO = 560, ENCENDIDAS = 420;

	private final String cual;
	private final Map<String, String> marcas;
	private final List<List<Component>> filas;
	private float alto = ALTO;

	TableroPremios(String cual, Map<String, String> marcas, List<List<Component>> filas) {
		this.cual = cual;
		this.marcas = marcas;
		this.filas = filas;
	}

	/** En una pantalla baja, las filas se juntan antes que esconder el botón de jugar. La letra no encoge: se emborronaría. */
	void apretar(float sobra) {
		this.alto = Math.clamp(Math.round(ALTO - sobra), MINIMO, ALTO);
	}

	@Override
	public float alto() {
		return this.alto;
	}

	@Override
	public void pintar(Pintor p, float x, float y, float w) {
		p.girar(p.encajar(x), p.encajar(y), Math.min(1, w / ESTRECHO), 0);
		long t = Util.getMillis();
		float ancho = Math.max(w, ESTRECHO);
		switch (this.cual) {
			case "veta" -> this.veta(p, ancho, t);
			case "caida" -> this.caida(p, ancho, t);
			default -> this.mega(p, ancho, t);
		}
		p.soltar();
	}

	private String celda(int fila, int columna) {
		return VentanaPropia.plano(this.filas.get(fila).get(columna));
	}

	private static void centrado(Pintor p, String letra, String t, float cx, float base, int color) {
		p.texto(letra, t, cx - p.mide(letra, t) / 2F, base, color);
	}

	/** Las bombillas de un marco de ese grosor, que se turnan para encenderse. @param apagadas si además hay que dibujar las demás */
	private static void bombillas(Pintor p, float w, float h, float m, long t, boolean apagadas) {
		float a = w - m, b = h - m;
		int nx = Math.round(a / 28) * 2, ny = Math.round(b / 28) * 2, turno = (int) (t / ENCENDIDAS % 2);
		for (int i = apagadas ? 0 : turno; i < 2 * (nx + ny); i += apagadas ? 1 : 2) {
			int k = i;
			float bx, by;
			if (k < nx) {
				bx = k * a / nx;
				by = 0;
			} else if ((k -= nx) < ny) {
				bx = a;
				by = k * b / ny;
			} else if ((k -= ny) < nx) {
				bx = a - k * a / nx;
				by = b;
			} else {
				bx = 0;
				by = b - (k - nx) * b / ny;
			}
			p.imagenDe(i % 2 == turno ? "suerte/bombilla" : "suerte/bombilla_apagada", m / 2 + bx - 9, m / 2 + by - 9, 18, 0xFFFFFFFF);
		}
	}

	/** Lo que se enciende cuando el ejemplo da ese premio. @param fuerza de 0 a 1 */
	private static void encendido(Pintor p, float x, float y, float w, float h, float fuerza) {
		if (fuerza > .01F) {
			p.caja(x, y, w, h, 6, ARGB.color(Math.round(96 * fuerza), 0xFFC94A));
			p.borde(x, y, w, h, 6, 1.5F, ARGB.color(Math.round(255 * fuerza), 0xFFE9A8));
		}
	}

	/** Cuánto multiplica cada grupo seguido. Se enciende el del ejemplo. */
	static void grupos(Pintor p, String que, String[] veces, float x, float y, float w, float h) {
		float lado = Math.min(36, (w - 28 - 6 * (veces.length - 1)) / veces.length), alto = 26, arriba = y + (h - 54) / 2;
		p.texto("fina_12", que, x + 14, arriba + 10, VentanaPropia.SUAVE);
		int va = grupo();
		for (int i = 0; i < veces.length; i++) {
			float cx = x + 14 + i * (lado + 6), cy = arriba + 22;
			boolean si = i == va;
			p.caja(cx, cy, lado, alto, 6, si ? 0xFFFFDC7C : VentanaPropia.CARTA, si ? 0xFFF2AE38 : VentanaPropia.CARTA, false);
			centrado(p, "gruesa_13", veces[i], cx + lado / 2, cy + alto / 2 + 4.5F, si ? VentanaPropia.TINTA : VentanaPropia.BLANCO);
		}
	}

	/** Cuánto falta para el premio asegurado. */
	static void seguro(Pintor p, String que, String cuanto, Map<String, String> q, float x, float y, float w, float h) {
		String[] van = q.get("van").split("/");
		cuanto = cuanto.substring(0, 1).toUpperCase(Locale.ROOT) + cuanto.substring(1);
		float cabe = Math.min(1, (h - 8) / 64), arriba = y + (h - 64 * cabe) / 2, largo = w - 28;
		p.texto("fina_12", que, x + 14, arriba + 10 * cabe, VentanaPropia.SUAVE);
		p.texto(p.mide("gruesa_18", cuanto) < largo ? "gruesa_18" : "gruesa_13", cuanto, x + 14, arriba + 31 * cabe, VentanaPropia.BLANCO);
		p.texto("fina_10", q.get("nota"), x + 14, arriba + 46 * cabe, VentanaPropia.SUAVE);
		p.caja(x + 14, arriba + 54 * cabe, largo, 8, 4, 0xFF140C12);
		p.caja(x + 14, arriba + 54 * cabe, Math.max(8, largo * Integer.parseInt(van[0]) / Integer.parseInt(van[1])), 8, 4, 0xFFFFDC7C, 0xFFF2AE38, false);
	}

	private static float suave(float t) {
		t = Math.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	// --- La Veta: una pared que se rompe sola, de ejemplo, y lo que paga cada mineral -------------------------------------------

	/** De menos a más valioso. En la tabla van al revés. */
	private static final String[] MENAS = {"coal", "copper", "iron", "gold", "emerald", "diamond"};
	private static final ItemStack[] BLOQUES = {
		new ItemStack(Items.COAL_ORE), new ItemStack(Items.COPPER_ORE), new ItemStack(Items.IRON_ORE), new ItemStack(Items.GOLD_ORE), new ItemStack(Items.EMERALD_ORE), new ItemStack(Items.DIAMOND_ORE)
	};
	private static final int[] TONOS = {0x8A8F9C, 0xE07B4F, 0xE2B89A, 0xFFCC4D, 0x3FD77A, 0x59E3EE};
	/** Tres grupos seguidos: cómo está la pared, de arriba abajo; los que se rompen, y cuántas filas ha bajado cada bloque. */
	private static final String[][] PARED = {
		{"4130022035400203003211110", "0000000100011000110000000", "5555555555555555555555555"},
		{"4340022235412203233211110", "0000011100001100000000000", "0230002300023000230000000"},
		{"3333043005414303233211110", "1111001000000000000000000", "1121011210002100000000000"},
		{"1141044005414303233211110", "0000000000000000000000000", "1211002000000000000000000"}
	};
	private static final int LADO = 32, CAEN = 480, MIRA = 380, LUCE = 900, ROMPE = 260, VEZ = CAEN + MIRA + LUCE + ROMPE, FINAL = 2600, VUELTA = 3 * VEZ + FINAL;

	/** Qué grupo seguido se está rompiendo en el ejemplo, desde 0; -1, si ninguno. */
	static int grupo() {
		long t = Util.getMillis() % VUELTA;
		return t < 3L * VEZ && t % VEZ >= CAEN + MIRA ? (int) (t / VEZ) : -1;
	}

	private void veta(Pintor p, float w, long ahora) {
		float k = this.alto / ALTO;
		int cual = this.pared(p, k, ahora), va = grupo();
		float x = Math.round(186 * k) + 14, cabeza = 31 * k, alto = (this.alto - cabeza - 4) / this.filas.size();
		w -= x;
		float entre = .22F * w;
		float[] centros = {x + .44F * w, x + .44F * w + entre, x + .44F * w + 2 * entre};
		int[] bloques = {5, 7, 9};
		VentanaPropia.hueco(p, x, 0, w, this.alto);
		String[] columnas = this.marcas.get("tabla").split(",");
		for (int c = 0; c < 3; c++) {
			String nombre = columnas[c + 1].split(":")[0].replace(" bloques", "");
			float dibujo = entre > 96 ? 40 : 0, cx = centros[c] - (dibujo + p.mide("gruesa_13", nombre)) / 2;
			if (dibujo > 0) {
				monton(p, cx, 16 * k, bloques[c]);
			}
			p.texto("gruesa_13", nombre, cx + dibujo, 16 * k + 4.5F, VentanaPropia.CIELO);
		}
		for (int f = 0; f < this.filas.size(); f++) {
			int m = MENAS.length - 1 - f;
			float fy = cabeza + f * alto, c = fy + alto / 2;
			if (f % 2 == 0) {
				p.caja(x + 4, fy, w - 8, alto - 1, 6, VentanaPropia.CARTA);
			}
			p.caja(x + 4, fy, .33F * w, alto - 1, 6, ARGB.color(m == 0 ? 50 : 74, TONOS[m]), ARGB.color(0, TONOS[m]), true);
			if (m == cual) {
				encendido(p, centros[0] - entre / 2 + 6, fy + 1, entre - 12, alto - 3, this.luce);
			}
			p.objeto(BLOQUES[m], x + 25, c, 24);
			p.texto("gruesa_13", this.celda(f, 0), x + 46, c + 4.5F, VentanaPropia.BLANCO);
			for (int q = 0; q < 3; q++) {
				String letra = f == 0 ? "gruesa_18" : f == 1 ? "gruesa_15" : "gruesa_13";
				centrado(p, letra, this.celda(f, q + 1), centros[q], c + (f == 0 ? 6 : f == 1 ? 5 : 4.5F), VentanaPropia.ORO);
			}
		}
	}

	/** Lo que se ve encendido el grupo del ejemplo, de 0 a 1. */
	private float luce;

	/** La pared de ejemplo. @return el mineral que se está rompiendo, o -1 */
	private int pared(Pintor p, float k, long ahora) {
		p.girar(0, 0, k, 0);
		int t = (int) (ahora % VUELTA), i = Math.min(3, t / VEZ);
		t -= i * VEZ;
		String hay = PARED[i][0], rompen = PARED[i][1], baja = PARED[i][2];
		int cual = rompen.indexOf('1') >= 0 ? hay.charAt(rompen.indexOf('1')) - '0' : -1;
		float luce = cual < 0 ? 0 : suave((t - CAEN - MIRA) / 160F), rompe = Math.clamp((t - CAEN - MIRA - LUCE) / (float) ROMPE, 0, 1);
		p.caja(12, 22, 162, 164, 0, 0xFF17141A);
		for (int c = 0; c < 25; c++) {
			float cae = 1 - Math.min(1, t / (float) CAEN), cx = 13 + c % 5 * LADO, cy = 25 + c / 5 * LADO - (1 - (1 - cae * cae)) * (baja.charAt(c) - '0') * LADO;
			if (cy < 0) { // Aún por encima del dintel
				continue;
			}
			boolean suyo = rompen.charAt(c) == '1';
			float queda = suyo ? 1 - rompe : 1;
			if (queda <= 0) {
				continue;
			}
			p.girar(cx + LADO / 2F, cy + LADO / 2F, queda, 0);
			p.deMinecraft("block/" + MENAS[hay.charAt(c) - '0'] + "_ore", -LADO / 2F, 0, LADO);
			if (suyo) {
				p.caja(-LADO / 2F, -LADO / 2F, LADO, LADO, 0, ARGB.color(Math.round(44 * luce), 0xFFF2C0));
			} else {
				p.caja(-LADO / 2F, -LADO / 2F, LADO, LADO, 0, ARGB.color(Math.round(110 * luce), 0x0C0A10));
			}
			p.soltar();
		}
		if (luce > 0 && rompe == 0) {
			int oro = ARGB.color(Math.round(255 * luce), 0xFFD65C);
			for (int c = 0; c < 25; c++) {
				if (rompen.charAt(c) == '1') {
					float cx = 13 + c % 5 * LADO, cy = 25 + c / 5 * LADO;
					if (c < 5 || rompen.charAt(c - 5) == '0') {
						p.caja(cx - 1, cy - 1, LADO + 2, 2, 0, oro);
					}
					if (c >= 20 || rompen.charAt(c + 5) == '0') {
						p.caja(cx - 1, cy + LADO - 1, LADO + 2, 2, 0, oro);
					}
					if (c % 5 == 0 || rompen.charAt(c - 1) == '0') {
						p.caja(cx - 1, cy - 1, 2, LADO + 2, 0, oro);
					}
					if (c % 5 == 4 || rompen.charAt(c + 1) == '0') {
						p.caja(cx + LADO - 1, cy - 1, 2, LADO + 2, 0, oro);
					}
				}
			}
		}
		p.imagenDe("suerte/tablero_veta", 0, 0, 186, ALTO, 0xFFFFFFFF);
		p.soltar();
		this.luce = luce * (1 - rompe);
		centrado(p, "gruesa_13", "Ejemplo", 93 * k, 12 * k + 4.5F, 0xFFFFE9C4);
		// Lo que va ganando: cada grupo seguido vale más.
		String[] veces = this.marcas.getOrDefault("veces", "1").split("/");
		StringBuilder suma = new StringBuilder();
		int total = 0;
		for (int q = 0; q < 3; q++) {
			if (q < i || q == i && luce > 0) {
				int gana = Integer.parseInt(this.celda(MENAS.length - 1 - (PARED[q][0].charAt(PARED[q][1].indexOf('1')) - '0'), 1).replaceAll("\\D", "")) * Integer.parseInt(veces[Math.min(q, veces.length - 1)]);
				suma.append(q > 0 ? " + " : "").append(Precio.MONEDA).append(gana);
				total += gana;
			}
		}
		centrado(p, "gruesa_13", i == 3 ? "Total: " + Precio.MONEDA + total : suma.toString(), 93 * k, 195.2F * k + 4.5F, VentanaPropia.ORO);
		return cual;
	}

	/** Tantos bloques juntos, en dos filas. */
	private static void monton(Pintor p, float x, float centro, int cuantos) {
		int abajo = (cuantos + 1) / 2;
		for (int i = 0; i < cuantos; i++) {
			float bx = x + 32 - 7 * abajo + 7 * (i < abajo ? i : i - abajo), by = centro + (i < abajo ? 0 : -7);
			p.caja(bx, by, 6, 6, 1, 0xFFFFE08A, 0xFFD08A24, false);
		}
	}

	// --- La Caída: una bola baja por el tablero, de ejemplo, con las mismas probabilidades que la de verdad ------------------------

	private static final int TABLERO = 414, MARCO = 12, SALTO = 165, ENTRA = 170, LUCIDA = 1500;
	private static final int[] CASILLAS = {0xFFECB02C, 0xFFD65C26, 0xFFB02C34, 0xFF783C96, 0xFF3C60B4, 0xFF464E68, 0xFF383E54};

	private void caida(Pintor p, float w, long ahora) {
		float k = Math.min(this.alto / ALTO, (w - 264) / TABLERO);
		String[] paga = this.marcas.get("casillas").split("/");
		int n = paga.length - 1;
		float paso = (TABLERO - 2F * MARCO) / (n + 1), medio = TABLERO / 2F;
		int vuelta = n * SALTO + 2 * ENTRA + LUCIDA, t = (int) (ahora % vuelta);
		// Cada clavo, a un lado o al otro con la misma probabilidad.
		long azar = (ahora / vuelta + 1) * 0x9E3779B97F4A7C15L;
		azar = (azar ^ azar >>> 30) * 0xBF58476D1CE4E5B9L;
		azar = (azar ^ azar >>> 27) * 0x94D049BB133111EBL;
		int camino = (int) (azar ^ azar >>> 31) & (1 << n) - 1, cual = Integer.bitCount(camino);
		float luce = suave((t - ENTRA - n * SALTO - ENTRA * .7F) / 140F) * (1 - suave((t - vuelta + 260) / 220F));
		p.girar(0, p.encajar((this.alto - ALTO * k) / 2), k, 0);
		p.imagenDe("suerte/tablero_caida", 0, 0, TABLERO, ALTO, 0xFFFFFFFF);
		for (int c = 0; c <= n; c++) {
			float cx = MARCO + c * paso;
			int color = CASILLAS[Math.min(Math.min(c, n - c), CASILLAS.length - 1)];
			p.caja(cx + .5F, 168, paso - 1, 26, 2, ARGB.srgbLerp(.22F, color, 0xFFFFFFFF), color, false);
			if (c > 0) {
				p.caja(cx - 1, 156, 2, 38, 1, 0xFFFFDF8C, 0xFFB87820, false);
			}
			if (c == cual && luce > 0) {
				p.caja(cx + .5F, 168, paso - 1, 26, 2, ARGB.color(Math.round(120 * luce), 0xFFFFFF));
				p.borde(cx - 1, 166.5F, paso + 2, 29, 3, 2, ARGB.color(Math.round(255 * luce), 0xFFF3C0));
			}
			centrado(p, "gruesa_10", "x" + paga[c], cx + paso / 2, 184.5F, 0xFFFFFFFF);
		}
		float bx, by;
		if (t < ENTRA) {
			bx = medio;
			by = 14 + 10.6F * t / ENTRA * t / ENTRA;
		} else if (t < ENTRA + n * SALTO) {
			int f = (t - ENTRA) / SALTO;
			float a = (t - ENTRA) % SALTO / (float) SALTO, antes = Integer.bitCount(camino & (1 << f) - 1), lado = (camino >> f & 1) == 1 ? .5F : -.5F;
			bx = medio + (antes - f / 2F + lado * a) * paso;
			by = 24.6F + (f + a) * 10.6F - 5 * (float) Math.sin(Math.PI * a) * (1 - a * .4F);
		} else {
			float a = Math.min(1, (t - ENTRA - n * SALTO) / (float) ENTRA);
			bx = medio + (cual - n / 2F) * paso;
			by = 24.6F + n * 10.6F + 8 * a * a;
		}
		p.alfa *= t > vuelta - 200 ? (vuelta - t) / 200F : 1;
		p.imagenDe("suerte/caida_0_3d", bx - 7, by - 7, 14, 0xFFFFFFFF);
		p.alfa /= t > vuelta - 200 ? Math.max(.001F, (vuelta - t) / 200F) : 1;
		bombillas(p, TABLERO, ALTO, MARCO, ahora, false);
		p.soltar();

		float x = Math.round(TABLERO * k) + 14, cabeza = 31 * this.alto / ALTO, alto = (this.alto - cabeza - 4) / this.filas.size(), base = cabeza / 2 + 3.5F;
		w -= x;
		VentanaPropia.hueco(p, x, 0, w, this.alto);
		String[] columnas = this.marcas.get("tabla").split(",");
		p.texto("gruesa_10", columnas[0].split(":")[0], x + 14, base, VentanaPropia.SUAVE);
		p.texto("gruesa_10", columnas[1].split(":")[0], x + 84, base, VentanaPropia.SUAVE);
		p.texto("gruesa_10", columnas[2], x + w - 14 - p.mide("gruesa_10", columnas[2]), base, VentanaPropia.SUAVE);
		for (int f = 0; f < this.filas.size(); f++) {
			float fy = cabeza + f * alto, c = fy + alto / 2;
			if (f % 2 == 0) {
				p.caja(x + 4, fy, w - 8, alto - 1, 6, VentanaPropia.CARTA);
			}
			String veces = this.celda(f, 0), prob = this.celda(f, 2);
			if (veces.equals("x" + paga[cual])) {
				encendido(p, x + 4, fy, w - 8, alto - 1, luce);
			}
			int color = CASILLAS[Math.min(f, CASILLAS.length - 1)];
			p.caja(x + 12, c - 10.5F, 52, 20, 4, ARGB.srgbLerp(.22F, color, 0xFFFFFFFF), color, false);
			centrado(p, "gruesa_13", veces, x + 38, c + 4, 0xFFFFFFFF);
			p.texto(f == 0 ? "gruesa_18" : "gruesa_15", this.celda(f, 1), x + 84, c + (f == 0 ? 6 : 5), VentanaPropia.ORO);
			p.texto("fina_12", prob, x + w - 14 - p.mide("fina_12", prob), c + 4, VentanaPropia.BLANCO);
		}
	}

	// --- La Megaloot: los cinco rodillos, cada uno con una corona más que el anterior ----------------------------------------------

	private void mega(Pintor p, float w, long ahora) {
		int n = this.filas.size(), marco = 14, entre = w < 640 ? 5 : 8;
		float ancho = (w - 2F * marco - entre * (n - 1)) / n, h = this.alto - 2 * marco, junta = (ALTO - this.alto) / 7;
		p.caja(0, 0, w, this.alto, 5, 0xFF4A2808);
		p.caja(1, 1, w - 2, this.alto - 2, 4, 0xFFFFF3BE, 0xFF96581E, false);
		p.caja(2, 2, w - 4, this.alto - 4, 3.5F, 0xFFFAC454, 0xFFE8A030, false);
		p.caja(marco - 1.5F, marco - 1.5F, w - 2 * marco + 3, h + 3, 3, 0xFF5C320A);
		for (int i = 0; i < n; i++) {
			float x = marco + i * (ancho + entre), cx = x + ancho / 2, y = marco;
			List<Component> fila = this.filas.get(i);
			int tono = 0xFF000000 | VentanaPropia.tono(fila.getFirst()), claro = ARGB.srgbLerp(.30F, 0xFF120C14, tono), oscuro = ARGB.srgbLerp(.10F, 0xFF0C080E, tono);
			// Curvo, como el rodillo: más claro en el centro.
			p.caja(x, y, ancho, h * .42F, 0, oscuro, claro, false);
			p.caja(x, y + h * .42F, ancho, h * .58F, 0, claro, oscuro, false);
			if (i == n - 1) {
				float late = .5F + .5F * (float) Math.sin(ahora / 520.0);
				p.caja(x, y, ancho, h * .6F, 0, ARGB.color(Math.round(26 + 44 * late), tono), ARGB.color(0, tono), false);
			}
			p.caja(x, y, ancho, 7, 0, 0x70000000, 0, false);
			if (i > 0) {
				p.caja(x - entre + .5F, y - 1, entre - 1, h + 2, 1, 0xFFFFE08A, 0xFFB87820, true);
			}
			float corona = Math.min(22, (ancho - 10) / n);
			for (int c = 0; c < n; c++) {
				p.imagenDe("suerte/clasica_0_3d", cx + (c - n / 2F) * corona + .5F, y + 5 - junta / 2, Math.round(corona) - 1, c <= i ? 0xFFFFFFFF : 0x80281E28);
			}
			y -= junta;
			centrado(p, "gruesa_15", VentanaPropia.plano(fila.get(0)), cx, y + 43, ARGB.srgbLerp(.25F, tono, 0xFFFFFFFF));
			centrado(p, "fina_10", VentanaPropia.plano(fila.get(1)) + " de las veces", cx, y + 56, 0xFFD8D2DA);
			y -= junta;
			centrado(p, "gruesa_18", VentanaPropia.plano(fila.get(2)), cx, y + 77, VentanaPropia.ORO);
			y -= junta;
			p.caja(x + 12, y + 89, ancho / 2 - 20, 1, 0, 0x50FFFFFF);
			p.caja(cx + 8, y + 89, ancho / 2 - 20, 1, 0, 0x50FFFFFF);
			centrado(p, "fina_10", "o", cx, y + 92.5F, 0xFFD8D2DA);
			String[] dibujos = Marca.leer(fila.get(3)).get("premios").split(","), nombres = VentanaPropia.plano(fila.get(3)).split(", ");
			float cada = (this.alto - marco - y - 98) / 3;
			y += 97 + (3 - dibujos.length) * cada / 2;
			for (int k = 0; k < dibujos.length; k++) {
				float c = y + k * cada + cada / 2;
				boolean justo = ancho < 120;
				float tx = x + (justo ? 23 : 38);
				p.conRelieve(dibujos[k], x + (justo ? 4 : 7), c, justo ? 16 : 24);
				List<String> lineas = partir(p, nombres[k], x + ancho - (justo ? 1 : 3) - tx);
				for (int l = 0; l < lineas.size(); l++) {
					p.texto("fina_10", lineas.get(l), tx, c + 3.5F + (l - (lineas.size() - 1) / 2F) * 11, VentanaPropia.BLANCO);
				}
			}
		}
		bombillas(p, w, this.alto, marco, ahora, true);
	}

	/** En dos líneas como mucho. */
	private static List<String> partir(Pintor p, String t, float cabe) {
		List<String> l = new ArrayList<>();
		for (String palabra : t.split(" ")) {
			if (l.isEmpty() || l.size() < 2 && p.mide("fina_10", l.getLast() + " " + palabra) > cabe) {
				l.add(palabra);
			} else {
				l.set(l.size() - 1, l.getLast() + " " + palabra);
			}
		}
		l.replaceAll(q -> p.recortar("fina_10", q, cabe));
		return l;
	}
}
