package gg.calvos.craft.cliente;

import gg.calvos.craft.Marca;
import gg.calvos.craft.Precio;
import gg.calvos.craft.ciudad.MaquinaCohete;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Los premios de las máquinas grandes del Casino, cada uno en la suya en pequeño y en movimiento: la pared que se rompe, el tablero por el que baja la bola, los cinco rodillos, el cohete, la torre y la garra.
 * Las cantidades llegan del servidor en una tabla (Ventanas.vista); sin el modpack, se lee esa tabla. Los dibujos salen de herramientas/generar_menu_maquinas.py y generar_menu_recreativas.py, con estas mismas medidas.
 */
final class TableroPremios implements VentanaPropia.Pieza {
	/** Lo que mide el tablero con sitio de sobra, y lo menos en lo que cabe. Los marcos están hechos para ALTO. */
	private static final int ALTO = 206, MINIMO = 172, ESTRECHO = 560, ENCENDIDAS = 420;
	/** Las que sabe dibujar de las que llegan en «maqueta» (Ventanas.vista); de las demás se ve la tabla. */
	static final Set<String> MAQUETAS = Set.of("cohete", "torre", "garra");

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
			case "cohete" -> this.cohete(p, ancho, t);
			case "torre" -> this.torre(p, ancho, t);
			case "garra" -> this.garra(p, ancho, t);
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

		int va = -1;
		for (int f = 0; f < this.filas.size(); f++) {
			va = this.celda(f, 0).equals("x" + paga[cual]) ? f : va;
		}
		this.lista(p, Math.round(TABLERO * k) + 14, w, CASILLAS, 52, null, va, luce);
	}

	/**
	 * La tabla, a la derecha del ejemplo: una ficha de color, lo que se gana y con qué probabilidad.
	 *
	 * @param ficha lo que mide la ficha
	 * @param dibujo en vez de la ficha, ese dibujo con el número de la fila, contando desde abajo, y el nombre al lado; o null
	 * @param va la fila que da el ejemplo, o -1
	 */
	private void lista(Pintor p, float x, float w, int[] colores, float ficha, String dibujo, int va, float luce) {
		float cabeza = 31 * this.alto / ALTO, alto = (this.alto - cabeza - 4) / this.filas.size(), base = cabeza / 2 + 3.5F, premio = x + ficha + 32;
		w -= x;
		VentanaPropia.hueco(p, x, 0, w, this.alto);
		String[] columnas = this.marcas.get("tabla").split(",");
		p.texto("gruesa_10", columnas[0].split(":")[0], x + 14, base, VentanaPropia.SUAVE);
		p.texto("gruesa_10", columnas[1].split(":")[0], premio, base, VentanaPropia.SUAVE);
		p.texto("gruesa_10", columnas[2], x + w - 14 - p.mide("gruesa_10", columnas[2]), base, VentanaPropia.SUAVE);
		for (int f = 0; f < this.filas.size(); f++) {
			float fy = cabeza + f * alto, c = fy + alto / 2;
			if (f % 2 == 0) {
				p.caja(x + 4, fy, w - 8, alto - 1, 6, VentanaPropia.CARTA);
			}
			String que = this.celda(f, 0), prob = this.celda(f, 2);
			if (f == va) {
				encendido(p, x + 4, fy, w - 8, alto - 1, luce);
			}
			int color = colores[Math.min(f, colores.length - 1)];
			if (dibujo != null) {
				p.imagenDe(dibujo.formatted(this.filas.size() - 1 - f), x + 12, c - 14, 28, 0xFFFFFFFF);
				p.texto("gruesa_13", que, x + 48, c + 4.5F, VentanaPropia.BLANCO);
			} else {
				float mide = Math.min(20, alto - 2);
				p.caja(x + 12, c - mide / 2 - .5F, ficha, mide, 4, ARGB.srgbLerp(.22F, color, 0xFFFFFFFF), color, false);
				centrado(p, "gruesa_13", que, x + 12 + ficha / 2, c + 4, 0xFFFFFFFF);
			}
			boolean mayor = this.celda(f, 1).equals(this.mayor());
			p.texto(mayor ? "gruesa_18" : "gruesa_15", this.celda(f, 1), premio, c + (mayor ? 6 : 5), VentanaPropia.ORO);
			p.texto("fina_12", prob, x + w - 14 - p.mide("fina_12", prob), c + 4, VentanaPropia.BLANCO);
		}
	}

	/** El premio más alto de la tabla, que va en la primera fila o en la última. */
	private String mayor() {
		String a = this.celda(0, 1), b = this.celda(this.filas.size() - 1, 1);
		return cantidad(a) > cantidad(b) ? a : b;
	}

	private static int cantidad(String monedas) {
		return Integer.parseInt(monedas.replaceAll("\\D", ""));
	}

	/** Un número que parece al azar, de 0 a 1, y que no cambia mientras dure ese ejemplo. */
	private static double azar(long cual, int que) {
		long a = (cual * 31 + que + 1) * 0x9E3779B97F4A7C15L;
		a = (a ^ a >>> 30) * 0xBF58476D1CE4E5B9L;
		a = (a ^ a >>> 27) * 0x94D049BB133111EBL;
		return ((a ^ a >>> 31) >>> 11) * 0x1.0p-53;
	}

	// --- El Cohete: sube hasta el premio que se busca o explota antes, con las mismas probabilidades que el de verdad -----------------

	private static final int CIELO = 250;
	/** Lo que se gana, del gris al dorado. */
	private static final int[] SUBIDA = {0xFF8C96A6, 0xFF58A860, 0xFF3EB054, 0xFF3A82E8, 0xFF5860E0, 0xFF9C48DC, 0xFFE05440, 0xFFF0AE28};
	/** La altura del centro del cohete en la plataforma y en la Luna, y cuántas veces más deprisa va. */
	private static final float PLATAFORMA = 163, EN_LA_LUNA = 40, DEPRISA = 1.6F;

	private void cohete(Pintor p, float w, long ahora) {
		float k = Math.min(this.alto / ALTO, (w - 250) / CIELO);
		int vuelta = 6200, t = (int) (ahora % vuelta), acaba = 1700;
		long cual = ahora / vuelta;
		int fila = 1 + (int) (azar(cual, 0) * 3); // Cobra en x2, x3 o x5: más arriba, el ejemplo tardaría demasiado.
		double busca = veces(this.celda(fila, 0)), llega = Double.parseDouble(this.marcas.get("devuelve")) / Math.max(.008, azar(cual, 1));
		boolean explota = llega < busca;
		double fin = Math.max(1.25, Math.min(busca, llega)), tarda = Math.log(fin) / Math.log(MaquinaCohete.LUNA) * MaquinaCohete.SUBE * 50 / DEPRISA;
		double va = Math.pow(MaquinaCohete.LUNA, Math.clamp((t - 700) / tarda, 0, 1) * Math.log(fin) / Math.log(MaquinaCohete.LUNA));
		float pasa = (float) (t - 700 - tarda), sube = (float) Math.pow(Math.log(va) / Math.log(MaquinaCohete.LUNA), MaquinaCohete.CURVA), y = PLATAFORMA + (EN_LA_LUNA - PLATAFORMA) * sube;
		float luce = suave(pasa / 160F) * (1 - suave((pasa - acaba) / 200F)), medio = CIELO / 2F;
		p.girar(0, p.encajar((this.alto - ALTO * k) / 2), k, 0);
		p.imagenDe("suerte/tablero_cohete", 0, 0, CIELO, ALTO, 0xFFFFFFFF);
		if (pasa < 0) {
			if (t > 700) {
				float fuego = 22 + 5 * (float) Math.sin(ahora / 38.0);
				p.imagenDe("suerte/cohete_llama", medio - fuego / 2, y + 15, Math.round(fuego), 0xFFFFFFFF);
			}
			p.girar(medio, y, 1, t > 700 ? .035F * (float) Math.sin(ahora / 60.0) : 0);
			p.imagenDe("suerte/cohete_0_3d", -22, -22, 44, 0xFFFFFFFF);
			p.soltar();
		} else if (pasa < 520) { // Estalla en humo y llamas o en fuegos artificiales.
			float a = pasa / 520, queda = 1 - a;
			for (int i = 0; i < 14; i++) {
				double g = i * 2.4, lejos = (10 + 26 * azar(cual, 10 + i)) * (1 - queda * queda);
				float lado = (explota ? 9 : 5) * queda + 1;
				int color = explota ? i % 3 == 0 ? 0xFF5A5460 : i % 3 == 1 ? 0xFFFF8A2C : 0xFFFFD25A : SUBIDA[1 + i % 7];
				p.caja(medio + (float) (Math.cos(g) * lejos) - lado / 2, y + (float) (Math.sin(g) * lejos) + 8 * a * a - lado / 2, lado, lado, 1, ARGB.color(Math.round(255 * Math.min(1, queda * 2)), color));
			}
		}
		if (pasa > 750) { // Otro en la plataforma.
			p.girar(medio, PLATAFORMA, Math.max(.01F, suave((pasa - 750) / 250F)), 0);
			p.imagenDe("suerte/cohete_0_3d", -22, -22, 44, 0xFFFFFFFF);
			p.soltar();
		}
		// Lo que llevaría ganado, arriba, como en la pantalla de la máquina.
		if (t > 700 && pasa < acaba) {
			String dice = "x" + (va < 10 ? String.format(Locale.ROOT, "%.2f", va) : String.format(Locale.ROOT, "%.1f", va)).replace('.', ','), gana = Precio.MONEDA + String.valueOf(Math.round(va * Integer.parseInt(this.marcas.get("precio"))));
			String escrito = pasa < 0 ? dice + "   " + gana : explota ? "¡Bum!  " + dice : "Cobras  " + gana;
			float ancho = p.mide("gruesa_15", escrito) + 20;
			p.caja(MARCO + 6, MARCO + 6, ancho, 22, 5, 0xC8100E1A);
			p.texto("gruesa_15", escrito, MARCO + 16, MARCO + 22, pasa >= 0 && explota ? 0xFFFF9A84 : pasa >= 0 ? 0xFF9BF2B4 : VentanaPropia.BLANCO);
		}
		bombillas(p, CIELO, ALTO, MARCO, ahora, false);
		p.soltar();
		this.lista(p, Math.round(CIELO * k) + 14, w, SUBIDA, 52, null, explota ? -1 : fila, luce);
	}

	/** «x1,5». */
	private static double veces(String t) {
		return Double.parseDouble(t.substring(1).replace(',', '.'));
	}

	// --- La Torre: sube de planta en planta hasta que cobra o encuentra un creeper --------------------------------------------------------

	private static final int TORRE = 170, ABRE = 620;

	private void torre(Pintor p, float w, long ahora) {
		float k = Math.min(this.alto / ALTO, (w - 250) / TORRE);
		int n = this.filas.size(), vuelta = ABRE * (n + 1) + 2200, t = (int) (ahora % vuelta);
		long cual = ahora / vuelta;
		int busca = 2 + (int) (azar(cual, 0) * (n - 2)), sube = 0; // La planta en la que quiere cobrar y hasta la que llega
		while (sube < busca && azar(cual, 20 + sube) < 2 / 3.0) {
			sube++;
		}
		boolean creeper = sube < busca;
		int pasos = Math.min(busca, sube + 1), abiertos = Math.clamp((t - 300) / ABRE, 0, pasos), desde = 300 + pasos * ABRE;
		float luce = creeper ? 0 : suave((t - desde - 200) / 160F) * (1 - suave((t - vuelta + 260) / 220F)), dentro = ALTO - 2F * MARCO, alto = dentro / n, ancho = 41, paso = 46, x0 = (TORRE - 2 * paso - ancho) / 2;
		p.girar(0, p.encajar((this.alto - ALTO * k) / 2), k, 0);
		p.imagenDe("suerte/tablero_torre", 0, 0, TORRE, ALTO, 0xFFFFFFFF);
		for (int f = 0; f < n; f++) {
			float fy = MARCO + dentro - (f + 1) * alto;
			int elige = (int) (azar(cual, 40 + f) * 3);
			for (int c = 0; c < 3; c++) {
				String que = f < abiertos && c == elige ? creeper && f == sube ? "suerte/torre_no" : "suerte/torre_si" : "suerte/torre_cofre";
				p.imagenDe(que, x0 + c * paso, fy + .6F, Math.round(ancho), Math.round(alto) - 1, 0xFFFFFFFF);
			}
			if (f == abiertos && abiertos < pasos || f == abiertos && !creeper && t < desde + 500 && f < n) {
				p.borde(x0 - 3, fy - .5F, 2 * paso + ancho + 6, alto + 1, 3, 2, 0xFFFFD65C);
			}
		}
		bombillas(p, TORRE, ALTO, MARCO, ahora, false);
		p.soltar();
		this.lista(p, Math.round(TORRE * k) + 14, w, ALTURAS, 40, null, creeper ? -1 : n - busca, luce);
	}

	/** Las plantas, de la más alta a la más baja. */
	private static final int[] ALTURAS = {0xFFF0AE28, 0xFFE05440, 0xFF9C48DC, 0xFF5860E0, 0xFF3A82E8, 0xFF3EB054, 0xFF58A860, 0xFF8C96A6};

	// --- La Garra: la pinza pasea, baja a un montón y lo agarra o se le escurre, con las mismas probabilidades que la de verdad --------------

	private static final int RIEL = 22, SUELO = 166, PASEA = 1500, BAJA = 700, LLEVA = 700;

	private void garra(Pintor p, float w, long ahora) {
		float k = Math.min(this.alto / ALTO, (w - 250) / CIELO);
		int n = this.filas.size(), vuelta = PASEA + 2 * BAJA + LLEVA + 1900, t = (int) (ahora % vuelta);
		long cual = ahora / vuelta;
		int va = (int) (azar(cual, 0) * n);
		boolean agarra = azar(cual, 1) * 100 < Double.parseDouble(this.celda(n - 1 - va, 2).replace(" %", "").replace(',', '.'));
		float paso = (CIELO - 2F * MARCO) / (n + 1), boca = MARCO + paso / 2, suyo = boca + (va + 1) * paso;
		float pasea = Math.clamp(t / (float) PASEA, 0, 1), baja = suave((t - PASEA) / (float) BAJA), sube = suave((t - PASEA - BAJA - 120) / (float) BAJA), lleva = suave((t - PASEA - 2 * BAJA - 120) / (float) LLEVA);
		float final_ = CIELO - MARCO - paso / 2, x = pasea < .6F ? boca + (final_ - boca) * suave(pasea / .6F) : final_ + (suyo - final_) * suave((pasea - .6F) / .4F);
		x += (boca - suyo) * lleva;
		float y = 52 + 62 * (baja - sube), luce = agarra ? suave((t - PASEA - 2 * BAJA - LLEVA - 300) / 160F) * (1 - suave((t - vuelta + 260) / 220F)) : 0;
		boolean cerrada = t > PASEA + BAJA && lleva < 1, escurre = !agarra && sube > .5F;
		p.girar(0, p.encajar((this.alto - ALTO * k) / 2), k, 0);
		p.imagenDe("suerte/tablero_garra", 0, 0, CIELO, ALTO, 0xFFFFFFFF);
		p.caja(MARCO, RIEL, CIELO - 2 * MARCO, 3, 1, 0xFFD8DCE8, 0xFF7C8294, false);
		p.caja(boca - 16, SUELO - 14, 32, 44, 3, 0xFF8E2438, 0xFF5A1222, false);
		p.caja(boca - 12, SUELO - 10, 24, 40, 2, 0xFF1C0A12);
		for (int c = 0; c < n; c++) {
			float cx = boca + (c + 1) * paso;
			String muneco = "suerte/garra_" + c + "_3d";
			p.imagenDe(muneco, cx - 21, SUELO - 40, 30, 0xFFFFFFFF);
			p.imagenDe(muneco, cx - 9, SUELO - 40, 30, 0xFFFFFFFF);
			p.imagenDe(muneco, cx - 17, SUELO - 30, 34, 0xFFFFFFFF);
			int color = PELUCHES[c];
			p.caja(cx - paso / 2 + 1.5F, SUELO + 8, paso - 3, 16, 4, ARGB.srgbLerp(.22F, color, 0xFFFFFFFF), color, false);
			centrado(p, "gruesa_10", this.celda(n - 1 - c, 1).replaceAll("\\D", ""), cx, SUELO + 19.5F, 0xFFFFFFFF);
		}
		p.caja(x - 1, RIEL + 2, 2, y - RIEL - 14, 0, 0xFFC8CCD8);
		if (cerrada && !escurre || lleva >= 1 && agarra) {
			float cae = suave((t - PASEA - 2 * BAJA - LLEVA - 120) / 320F);
			if (cae < .9F) {
				p.imagenDe("suerte/garra_" + va + "_3d", x - 16, y + 4 + 90 * cae, 32, 0xFFFFFFFF);
			}
		} else if (escurre && sube < 1) {
			p.imagenDe("suerte/garra_" + va + "_3d", x - 16, y + 4 + 70 * (sube - .5F) * 2, 32, 0xFFFFFFFF);
		}
		p.imagenDe(cerrada ? "suerte/garra_cierra" : "suerte/garra_pinza", x - 17, y - 20, 34, 0xFFFFFFFF);
		bombillas(p, CIELO, ALTO, MARCO, ahora, false);
		p.soltar();
		this.lista(p, Math.round(CIELO * k) + 14, w, PELUCHES, 98, "suerte/garra_%d_3d", agarra ? n - 1 - va : -1, luce);
	}

	private static final int[] PELUCHES = {0xFF8C96A6, 0xFF3EB054, 0xFF3A82E8, 0xFF9C48DC, 0xFFF0AE28};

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
