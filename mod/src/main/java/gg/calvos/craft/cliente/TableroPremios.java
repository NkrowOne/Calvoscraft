package gg.calvos.craft.cliente;

import gg.calvos.craft.Marca;
import gg.calvos.craft.Precio;
import gg.calvos.craft.ciudad.MaquinaCohete;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Los premios de las máquinas grandes del Casino, cada uno en la suya en pequeño y en movimiento: la pared que se rompe, el tablero por el que baja la bola, los cinco rodillos, el cohete, la torre y la garra.
 * El ejemplo se entiende sin leer nada más y es igual en todas: una mano hace clic donde hay que hacerlo, una frase corta dice qué está pasando y la fila de la tabla se ilumina a la vez. Donde se puede perder, una vuelta acaba cobrando y la siguiente, perdiendo.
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

	/** Lo que se ilumina cuando el ejemplo da ese premio, sin marco. @param fuerza de 0 a 1 */
	private static void encendido(Pintor p, float x, float y, float w, float h, float fuerza) {
		encendido(p, x, y, w, h, fuerza, 0xFFC94A);
	}

	private static void encendido(Pintor p, float x, float y, float w, float h, float fuerza, int color) {
		if (fuerza > .01F) {
			p.caja(x, y, w, h, 6, ARGB.color(Math.round(150 * fuerza), color), ARGB.color(Math.round(70 * fuerza), color), true);
		}
	}

	/** Lo que ocupa debajo del ejemplo la frase que dice qué está pasando. */
	private static final int FRASE = 28;
	private static final int GANA = 0xFF9BF2B4, PIERDE = 0xFFFF9A84;

	private void frase(Pintor p, float w, String t, int color) {
		float y = this.alto - FRASE + 4;
		p.caja(0, y, w, FRASE - 4, 6, 0xFF120E1A);
		p.centrado(p.mide("gruesa_13", t) < w - 12 ? "gruesa_13" : "gruesa_10", t, w / 2, y + 16.5F, w - 8, color);
	}

	/** Lo mismo, dentro del dibujo, arriba a la izquierda. */
	private static void dentro(Pintor p, String t, int color) {
		p.caja(MARCO + 6, MARCO + 6, p.mide("gruesa_15", t) + 20, 22, 5, 0xC8100E1A);
		p.texto("gruesa_15", t, MARCO + 16, MARCO + 22, color);
	}

	/** Por dónde va la mano. @param claves dónde empieza y, de cuatro en cuatro, cuándo sale, cuándo llega y adónde */
	private static float[] camino(float t, float x, float y, float... claves) {
		for (int i = 0; i < claves.length; i += 4) {
			float a = suave((t - claves[i]) / (claves[i + 1] - claves[i]));
			x += (claves[i + 2] - x) * a;
			y += (claves[i + 3] - y) * a;
		}
		return new float[] {x, y};
	}

	/** La mano, con la punta del dedo en ese sitio. @param desde los milisegundos que han pasado desde el clic; antes, en negativo */
	private static void mano(Pintor p, float[] donde, float desde) {
		float aprieta = suave((desde + 130) / 130F) * (1 - suave((desde - 90) / 170F)), onda = Math.clamp(desde / 420F, 0, 1);
		if (desde > 0 && onda < 1) {
			float radio = 5 + 15 * (1 - (1 - onda) * (1 - onda));
			p.borde(donde[0] - radio, donde[1] - radio, 2 * radio, 2 * radio, radio, 2.5F, ARGB.color(Math.round(230 * (1 - onda)), 0xFFFFFF));
		}
		p.girar(donde[0], donde[1], 1 - .16F * aprieta, 0);
		p.imagenDe("suerte/mano", -8, -2, 30, 0xFFFFFFFF);
		p.soltar();
	}

	/** Las monedas que saltan al cobrar. @param t de 0 a 1 */
	private static void saltan(Pintor p, float x, float y, int cuantas, float t) {
		if (t <= 0 || t >= 1) {
			return;
		}
		String moneda = String.valueOf(Precio.MONEDA);
		float medio = p.mide("gruesa_18", moneda) / 2F;
		for (int i = 0; i < cuantas; i++) {
			double g = Math.PI * (.12 + .76 * (i + .5) / cuantas), fuerza = 62 + 34 * azar(i, 3);
			p.texto("gruesa_18", moneda, x + (float) (Math.cos(g) * fuerza * t) - medio, y - (float) (Math.sin(g) * fuerza * 1.7 * t) + 96 * t * t, ARGB.color(Math.round(255 * Math.min(1, (1 - t) * 3)), 0xFFFFFF));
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
		String dice = i == 3 ? "Cobras la suma" : luce == 0 ? i == 0 ? "Caen los minerales" : "Caen otros nuevos" : i == 0 ? (int) rompen.chars().filter(q -> q == '1').count() + " iguales: premio" : i == 1 ? "Otro grupo: el doble" : "Otro más: el triple";
		centrado(p, p.mide("gruesa_13", dice) < 150 * k ? "gruesa_13" : "gruesa_10", dice, 93 * k, 12 * k + 4.5F, 0xFFFFE9C4);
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

	private static final int TABLERO = 414, MARCO = 12, SALTO = 185, SALE = 1300, ENTRA = 170, LUCIDA = 2200;
	private static final int[] CASILLAS = {0xFFECB02C, 0xFFD65C26, 0xFFB02C34, 0xFF783C96, 0xFF3C60B4, 0xFF464E68, 0xFF383E54};

	private void caida(Pintor p, float w, long ahora) {
		float k = Math.min(this.alto / ALTO, (w - 264) / TABLERO);
		String[] paga = this.marcas.get("casillas").split("/");
		int n = paga.length - 1;
		float paso = (TABLERO - 2F * MARCO) / (n + 1), medio = TABLERO / 2F;
		int vuelta = SALE + n * SALTO + 2 * ENTRA + LUCIDA, t = (int) (ahora % vuelta) - SALE;
		// Cada clavo, a un lado o al otro. Una vuelta acaba en una casilla que gana y la siguiente en una que pierde.
		int camino, cual, otra = 0;
		double veces;
		do {
			camino = (int) (azar(ahora / vuelta, otra++) * (1 << n));
			cual = Integer.bitCount(camino);
			veces = Double.parseDouble(paga[cual].replace(',', '.'));
		} while (ahora / vuelta % 2 == 0 ? veces <= 1 : veces >= 1);
		float luce = suave((t - ENTRA - n * SALTO - ENTRA * .7F) / 140F) * (1 - suave((t + SALE - vuelta + 260) / 220F));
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
				p.caja(cx + .5F, 168, paso - 1, 26, 2, ARGB.color(Math.round(150 * luce), 0xFFFFFF));
			}
			centrado(p, "gruesa_10", "x" + paga[c], cx + paso / 2, 184.5F, 0xFFFFFFFF);
		}
		float bx, by;
		if (t < ENTRA) {
			bx = medio;
			by = 14 + (t < 0 ? 0 : 10.6F * t / ENTRA * t / ENTRA);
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
		float queda = Math.clamp(Math.min((vuelta - t - SALE) / 200F, (t + SALE) / 200F), 0, 1);
		p.imagenDe("suerte/caida_0_3d", bx - 8, by - 8, 16, ARGB.color(Math.round(255 * queda), 0xFFFFFF));
		bombillas(p, TABLERO, ALTO, MARCO, ahora, false);
		int apuesta = Integer.parseInt(this.marcas.getOrDefault("precio", "0"));
		if (luce > 0) {
			dentro(p, "x" + paga[cual] + "   " + (apuesta > 0 ? (veces < 1 ? "Recuperas " : "Ganas ") + Precio.MONEDA + Math.round(veces * apuesta) : ""), veces < 1 ? PIERDE : GANA);
		} else {
			dentro(p, t < 0 ? "Suelta la bola" : "¿Dónde caerá?", VentanaPropia.BLANCO);
		}
		if (t < 700) {
			mano(p, camino(t + SALE, medio + 120, 70, 200, 1000, medio + 16, 26), t);
		}
		p.soltar();

		int va = -1;
		for (int f = 0; f < this.filas.size(); f++) {
			va = this.celda(f, 0).equals("x" + paga[cual]) ? f : va;
		}
		this.lista(p, Math.round(TABLERO * k) + 14, w, CASILLAS, 52, null, va, luce, veces < 1 ? 0xE8503C : 0xFFC94A);
	}

	/**
	 * La tabla, a la derecha del ejemplo: una ficha de color, lo que se gana y con qué probabilidad.
	 *
	 * @param ficha lo que mide la ficha
	 * @param dibujo en vez de la ficha, ese dibujo con el número de la fila, contando desde abajo, y el nombre al lado; o null
	 * @param va la fila que da el ejemplo, o -1
	 * @param tono el color con el que se ilumina
	 */
	private void lista(Pintor p, float x, float w, int[] colores, float ficha, String dibujo, int va, float luce, int tono) {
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
				encendido(p, x + 4, fy, w - 8, alto - 1, luce, tono);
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
	/** La altura del centro del cohete en la plataforma y en la Luna. */
	private static final float PLATAFORMA = 163, EN_LA_LUNA = 40;
	/** Cuándo despega, lo que se queda al cobrar y lo que se queda al explotar. */
	private static final int DESPEGA = 1500, COBRADO = 2600, PERDIDO = 2900;

	/** Una vuelta cobra en la cuarta fila y la otra explota poco antes de llegar a ella. */
	private void cohete(Pintor p, float w, long ahora) {
		float k = Math.min((this.alto - FRASE) / ALTO, (w - 250) / CIELO), medio = CIELO / 2F;
		double busca = veces(this.celda(3, 0)), antes = veces(this.celda(2, 0)), rompe = antes + (busca - antes) * .55;
		int cobra = DESPEGA + tarda(busca), rompeEn = DESPEGA + tarda(rompe), una = cobra + COBRADO, t = (int) (ahora % (una + rompeEn + PERDIDO));
		boolean explota = t >= una;
		t -= explota ? una : 0;
		int acaba = explota ? rompeEn : cobra, pasa = t - acaba, queda = explota ? PERDIDO : COBRADO;
		double va = MaquinaCohete.EMPIEZA * Math.pow(MaquinaCohete.LUNA / MaquinaCohete.EMPIEZA, Math.clamp((t - DESPEGA) / (MaquinaCohete.SUBE * 50.0), 0, (acaba - DESPEGA) / (MaquinaCohete.SUBE * 50.0)));
		float sube = (float) Math.pow(Math.max(0, tarda(va)) / (MaquinaCohete.SUBE * 50.0), MaquinaCohete.CURVA), y = PLATAFORMA + (EN_LA_LUNA - PLATAFORMA) * sube;
		String gana = Precio.MONEDA + String.valueOf(Math.round(va * Integer.parseInt(this.marcas.get("precio"))));
		p.girar(0, 0, k, 0);
		p.imagenDe("suerte/tablero_cohete", 0, 0, CIELO, ALTO, 0xFFFFFFFF);
		if (pasa < 0 || !explota && pasa < 500) {
			if (t > DESPEGA) {
				float fuego = 22 + 5 * (float) Math.sin(ahora / 38.0);
				p.imagenDe("suerte/cohete_llama", medio - fuego / 2, y + 15, Math.round(fuego), 0xFFFFFFFF);
			}
			p.girar(medio, y, 1 - .25F * suave(pasa / 500F), t > DESPEGA ? .035F * (float) Math.sin(ahora / 60.0) : 0);
			p.imagenDe("suerte/cohete_0_3d", -22, -22, 44, ARGB.color(Math.round(255 * (1 - suave(pasa / 500F))), 0xFFFFFF));
			p.soltar();
		}
		if (explota && pasa >= 0 && pasa < 900) { // Estalla en humo y llamas.
			float a = pasa / 900F, aun = 1 - a;
			for (int i = 0; i < 22; i++) {
				double g = i * 2.4, lejos = (14 + 40 * azar(7, 10 + i)) * (1 - aun * aun);
				float lado = 15 * aun + 1;
				p.caja(medio + (float) (Math.cos(g) * lejos) - lado / 2, y + (float) (Math.sin(g) * lejos) + 16 * a * a - lado / 2, lado, lado, 1, ARGB.color(Math.round(255 * Math.min(1, aun * 2)), i % 3 == 0 ? 0xFF5A5460 : i % 3 == 1 ? 0xFFFF8A2C : 0xFFFFD25A));
			}
		}
		if (pasa > queda - 600) { // Otro en la plataforma.
			p.girar(medio, PLATAFORMA, Math.max(.01F, suave((pasa - queda + 600) / 350F)), 0);
			p.imagenDe("suerte/cohete_0_3d", -22, -22, 44, 0xFFFFFFFF);
			p.soltar();
		}
		if (t > DESPEGA && pasa < queda - 600) { // Lo que llevaría ganado, como en la pantalla de la máquina.
			dentro(p, "x" + String.format(Locale.ROOT, "%.2f", va).replace('.', ',') + (pasa >= 0 && explota ? "" : "   " + gana), pasa < 0 ? va < 1 ? VentanaPropia.BLANCO : GANA : explota ? PIERDE : GANA);
		}
		if (!explota) {
			saltan(p, medio, y + 10, 9, pasa / 1100F);
		}
		bombillas(p, CIELO, ALTO, MARCO, ahora, false);
		mano(p, camino(t, 222, 176, 300, 1200, medio + 30, 150, DESPEGA + 500, DESPEGA + 1500, medio + 52, 118), t < DESPEGA + 600 || explota ? t - DESPEGA : t - cobra);
		p.soltar();
		float ancho = CIELO * k;
		if (pasa >= 0 && pasa < queda - 600) {
			this.frase(p, ancho, explota ? "¡Explota! Pierdes la apuesta" : "Cobras " + gana, explota ? PIERDE : GANA);
		} else {
			this.frase(p, ancho, t < DESPEGA || pasa >= 0 ? "Haz clic para despegar" : va < 1 ? "El premio crece al subir" : t < DESPEGA + tarda(1) + 1100 ? "Desde x1, sales ganando" : "Haz clic para cobrar", !explota && pasa < 0 && va >= 1 && t < DESPEGA + tarda(1) + 1100 ? GANA : VentanaPropia.BLANCO);
		}
		int fila = -1; // La última que ha pasado
		while (t > DESPEGA && fila + 1 < this.filas.size() && va >= veces(this.celda(fila + 1, 0)) - .004) {
			fila++;
		}
		float luce = pasa < 0 ? 1 : 1 - suave((pasa - (explota ? 700 : queda - 800)) / 300F);
		this.lista(p, Math.round(ancho) + 14, w, SUBIDA, 52, null, fila, fila < 0 ? 0 : luce, explota && pasa >= 0 ? 0xE8503C : 0xFFC94A);
	}

	/** Los milisegundos que tarda en llegar a tantas veces la apuesta, lo mismo que en la máquina. */
	private static int tarda(double veces) {
		return (int) Math.round(Math.log(veces / MaquinaCohete.EMPIEZA) / Math.log(MaquinaCohete.LUNA / MaquinaCohete.EMPIEZA) * MaquinaCohete.SUBE * 50);
	}

	/** «x1,5». */
	private static double veces(String t) {
		return Double.parseDouble(t.substring(1).replace(',', '.'));
	}

	// --- La Torre: tres plantas de ejemplo; una vuelta cobra y la otra encuentra al creeper ------------------------------------------------

	/** Lo que mide una planta, dónde acaba la última y cuántas enseña el ejemplo. */
	private static final int PLANTA = 42, PIE = 162, ENSENA = 3;
	/** Lo que tarda la primera mano en salir, lo que dura cada planta, cuándo llega el clic y cuánto se ve cada final. */
	private static final int ANTES = 600, CADA = 2100, TOCA = 850, FINAL_TORRE = 2800;
	/** Qué cofre se abre en cada planta y, en la última, dónde está el creeper. */
	private static final int[][] ABRE = {{1, 0, 2, 1}, {0, 2, 1, 1}};

	private void torre(Pintor p, float w, long ahora) {
		float k = Math.min((this.alto - FRASE) / ALTO, (w - 250) / CIELO);
		int n = this.filas.size(), cobra = ANTES + ENSENA * CADA + 950, una = cobra + FINAL_TORRE, pierde = ANTES + (ENSENA - 1) * CADA + TOCA, t = (int) (ahora % (una + pierde + FINAL_TORRE));
		boolean creeper = t >= una;
		t -= creeper ? una : 0;
		int[] abre = ABRE[creeper ? 1 : 0];
		int fin = t - (creeper ? pierde : cobra), abiertas = 0, sale = (creeper ? pierde : cobra) + FINAL_TORRE - t;
		while (abiertas < ENSENA && t >= ANTES + abiertas * CADA + TOCA) {
			abiertas++;
		}
		// La planta en la que está; cambia un rato después de abrir el cofre.
		float foco = 0;
		for (int f = 1; f <= ENSENA; f++) {
			foco += creeper && f == ENSENA ? 0 : suave((t - ANTES - (f - 1) * CADA - TOCA - 800) / 450F);
		}
		foco *= Math.clamp(sale / 300F, 0, 1);
		float sube = Math.max(0, foco - 1), tiembla = creeper && fin > 0 && fin < 420 ? (float) Math.sin(fin / 16.0) * 4 * (1 - fin / 420F) : 0;
		p.girar(0, 0, k, 0);
		p.imagenDe("suerte/tablero_torre", 0, 0, CIELO, ALTO, 0xFFFFFFFF);
		ScreenRectangle habia = p.entrar(MARCO, MARCO, CIELO - 2 * MARCO, PIE - MARCO);
		for (int f = 0; f < n; f++) {
			float y = PIE - PLANTA * (f + 1 - sube);
			if (y > PIE || y < MARCO - PLANTA) {
				continue;
			}
			int color = ALTURAS[Math.min(n - 1 - f, ALTURAS.length - 1)], clic = ANTES + f * CADA + TOCA;
			p.caja(16, y + 10, 21, 22, 4, ARGB.srgbLerp(.22F, color, 0xFFFFFFFF), color, false);
			centrado(p, "gruesa_13", this.celda(n - 1 - f, 0), 26.5F, y + 25.5F, 0xFFFFFFFF);
			for (int c = 0; c < 3; c++) {
				String que = "suerte/torre_cofre";
				float salta = 0, x = 41 + c * 65.5F;
				boolean suyo = f < ENSENA && c == abre[f], ultima = creeper && f == ENSENA - 1;
				if (f < abiertas && suyo) {
					que = ultima ? "suerte/torre_no" : "suerte/torre_si";
					salta = (float) Math.sin(Math.PI * Math.clamp((t - clic) / 360F, 0, 1)) * (ultima ? .22F : .14F);
				} else if (creeper ? ultima && fin > 800 : f == ENSENA && fin > 500) { // Lo que había en los demás, como en la máquina.
					que = !creeper && c == abre[ENSENA] ? "suerte/torre_no" : "suerte/torre_si";
				}
				p.girar(x + 31.5F + tiembla, y + 21, 1 + salta, 0);
				p.imagenDe(que, -31.5F, -17.5F, 63, 35, 0xFFFFFFFF);
				p.soltar();
				if (!suyo && que != "suerte/torre_cofre") {
					p.caja(x, y + 3.5F, 63, 35, 0, 0x8C0C0A12);
				}
			}
			float lejos = Math.clamp(Math.abs(f - foco), 0, 1);
			p.caja(MARCO, y, CIELO - 2 * MARCO, PLANTA, 0, ARGB.color(Math.round((f < foco ? 70 : 150) * lejos), 0x0C0A12));
		}
		if (creeper && fin >= 0) {
			p.caja(MARCO, MARCO, CIELO - 2 * MARCO, PIE - MARCO, 0, ARGB.color(Math.round(150 * (1 - suave(fin / 700F))), 0xE8503C));
		}
		p.salir(habia);
		// El mando, como el de la máquina: lo que se lleva ganado y el botón de cobrar.
		int llegada = Math.min(abiertas, creeper ? ENSENA - 1 : ENSENA), clicUltimo = ANTES + (abiertas - 1) * CADA + TOCA;
		boolean perdido = creeper && fin >= 0, puede = llegada > 0 && !perdido, cobrado = !creeper && fin >= 0;
		String lleva = perdido || llegada == 0 ? Precio.MONEDA + "0" : this.celda(n - llegada, 1);
		p.caja(MARCO, PIE, CIELO - 2 * MARCO, ALTO - MARCO - PIE, 0, 0xFF241C2C, 0xFF140F1A, false);
		p.caja(MARCO, PIE, CIELO - 2 * MARCO, 1.5F, 0, 0x50FFFFFF);
		float crece = llegada == 0 || perdido ? 0 : (float) Math.sin(Math.PI * Math.clamp((t - clicUltimo) / 420F, 0, 1));
		p.girar(66, PIE + 16, 1 + .25F * crece, 0);
		centrado(p, "gruesa_18", lleva, 0, 6.5F, perdido ? PIERDE : puede ? VentanaPropia.ORO : VentanaPropia.SUAVE);
		p.soltar();
		float hunde = !creeper ? suave((fin + 130) / 130F) * (1 - suave((fin - 90) / 170F)) * 2 : 0;
		p.caja(126, PIE + 5 + hunde, 104, 23 - hunde, 6, puede ? 0xFF6BDD8B : 0xFF4A4452, puede ? 0xFF2F9A50 : 0xFF38333F, false);
		centrado(p, "gruesa_13", "Cobrar", 178, PIE + 21 + hunde, puede ? 0xFFFFFFFF : 0xFF8C8594);
		if (cobrado) {
			saltan(p, 66, PIE + 8, 11, fin / 1200F);
		}
		bombillas(p, CIELO, ALTO, MARCO, ahora, false);
		float[] claves = new float[4 * (creeper ? ENSENA : ENSENA + 1)];
		for (int f = 0; f < ENSENA; f++) {
			float cam = Math.max(0, f - 1), empieza = ANTES + f * CADA;
			System.arraycopy(new float[] {empieza, empieza + 700, 41 + abre[f] * 65.5F + 36, PIE - PLANTA * (f + 1 - cam) + 24}, 0, claves, 4 * f, 4);
		}
		if (!creeper) {
			System.arraycopy(new float[] {cobra - 950, cobra - 150, 196, PIE + 18}, 0, claves, 4 * ENSENA, 4);
		}
		mano(p, camino(t, 214, 150, claves), cobrado || !creeper && t > cobra - 400 ? fin : abiertas == 0 || (t - ANTES) % CADA > TOCA - 200 && (t - ANTES) % CADA < TOCA && t < ANTES + ENSENA * CADA ? t - ANTES - abiertas * CADA - TOCA : t - clicUltimo);
		p.soltar();

		float ancho = CIELO * k;
		if (perdido) {
			this.frase(p, ancho, "¡Creeper! Lo pierdes todo", PIERDE);
		} else if (cobrado) {
			this.frase(p, ancho, "Cobras " + lleva, GANA);
		} else if (llegada == 0) {
			this.frase(p, ancho, "Elige un cofre", VentanaPropia.BLANCO);
		} else if (t - clicUltimo < 1150) {
			this.frase(p, ancho, "¡Esmeralda! Llevas " + lleva, GANA);
		} else {
			this.frase(p, ancho, llegada == ENSENA ? "Haz clic para cobrar" : "Cobra o sube a por " + this.celda(n - llegada - 1, 1), VentanaPropia.BLANCO);
		}
		float luce = perdido ? 1 - suave((fin - 900) / 400F) : Math.min(suave((t - clicUltimo) / 200F), 1 - suave((260 - sale) / 220F));
		this.lista(p, Math.round(ancho) + 14, w, ALTURAS, 40, null, n - llegada, llegada == 0 ? 0 : luce, perdido ? 0xE8503C : 0xFFC94A);
	}

	/** Las plantas, de la más alta a la más baja. */
	private static final int[] ALTURAS = {0xFFF0AE28, 0xFFE05440, 0xFF9C48DC, 0xFF5860E0, 0xFF3A82E8, 0xFF3EB054, 0xFF58A860, 0xFF8C96A6};

	// --- La Garra: la pinza pasea y baja donde se hace clic; una vuelta agarra el peluche y en la otra se escurre ------------------------------

	private static final int RIEL = 22, SUELO = 166, PASEA = 2700, BAJA = 900, LLEVA = 900, FINAL_GARRA = 2500;

	private void garra(Pintor p, float w, long ahora) {
		float k = Math.min((this.alto - FRASE) / ALTO, (w - 250) / CIELO);
		int n = this.filas.size(), una = PASEA + 2 * BAJA + LLEVA + 120 + FINAL_GARRA, otra = PASEA + 2 * BAJA + 120 + FINAL_GARRA, t = (int) (ahora % (una + otra));
		long cual = ahora / (una + otra);
		boolean agarra = t < una;
		t -= agarra ? 0 : una;
		int va = agarra ? 1 + (int) (azar(cual, 0) * 2) : 2 + (int) (azar(cual, 1) * 3);
		float paso = (CIELO - 2F * MARCO) / (n + 1), boca = MARCO + paso / 2, suyo = boca + (va + 1) * paso;
		float pasea = Math.clamp(t / (PASEA - 250F), 0, 1), baja = suave((t - PASEA) / (float) BAJA), sube = suave((t - PASEA - BAJA - 120) / (float) BAJA), lleva = agarra ? suave((t - PASEA - 2 * BAJA - 120) / (float) LLEVA) : 0;
		float final_ = CIELO - MARCO - paso / 2, x = pasea < .6F ? boca + (final_ - boca) * suave(pasea / .6F) : final_ + (suyo - final_) * suave((pasea - .6F) / .4F);
		float vuelve = agarra ? lleva : suave((t - otra + 1100) / 900F), y = 52 + 62 * (baja - sube);
		x += (boca - x) * vuelve;
		int fin = t - (agarra ? una : otra) + FINAL_GARRA;
		boolean cerrada = t > PASEA + BAJA && (agarra ? lleva < 1 : sube < .5F), escurre = !agarra && sube > .5F;
		p.girar(0, 0, k, 0);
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
		if (cerrada || agarra && lleva >= 1) {
			float cae = agarra ? suave((fin + 20) / 380F) : 0;
			if (cae < .9F) {
				p.imagenDe("suerte/garra_" + va + "_3d", x - 16, y + 4 + 90 * cae, 32, 0xFFFFFFFF);
			}
		} else if (escurre && sube < 1) {
			p.girar(x, y + 20 + 70 * (sube - .5F) * 2, 1, 1.1F * (sube - .5F));
			p.imagenDe("suerte/garra_" + va + "_3d", -16, -16, 32, 0xFFFFFFFF);
			p.soltar();
		}
		p.imagenDe(cerrada ? "suerte/garra_cierra" : "suerte/garra_pinza", x - 17, y - 20, 34, 0xFFFFFFFF);
		if (agarra) {
			saltan(p, boca + 10, SUELO - 10, 9, (fin - 250) / 1100F);
		}
		bombillas(p, CIELO, ALTO, MARCO, ahora, false);
		mano(p, camino(t, 226, 186, 500, 1400, 206, 104), t - PASEA);
		p.soltar();
		float ancho = CIELO * k;
		String gana = this.celda(n - 1 - va, 1);
		if (t < PASEA) {
			this.frase(p, ancho, "Haz clic para bajar la pinza", VentanaPropia.BLANCO);
		} else if (escurre) {
			this.frase(p, ancho, "¡Se escurre! Sin premio", PIERDE);
		} else if (agarra && fin > 250) {
			this.frase(p, ancho, "Ganas " + gana, GANA);
		} else {
			this.frase(p, ancho, lleva > 0 ? "¡Lo tienes!" : "¿Lo agarra?", lleva > 0 ? GANA : VentanaPropia.BLANCO);
		}
		float luce = suave((t - PASEA) / 200F) * (agarra ? 1 - suave((fin - FINAL_GARRA + 300) / 260F) : 1 - suave((fin - 700) / 400F));
		this.lista(p, Math.round(ancho) + 14, w, PELUCHES, 98, "suerte/garra_%d_3d", n - 1 - va, luce, escurre ? 0xE8503C : 0xFFC94A);
	}

	private static final int[] PELUCHES = {0xFF8C96A6, 0xFF3EB054, 0xFF3A82E8, 0xFF9C48DC, 0xFFF0AE28};

	// --- La Megaloot: los cinco rodillos, cada uno con una corona más que el anterior ----------------------------------------------

	/** Lo que tarda cada rodillo, lo que se queda el premio y los que va dando el ejemplo. */
	private static final int RODILLO = 620, FINAL_MEGA = 1900;
	private static final int[] SALEN = {1, 3, 0, 2, 4};

	private void mega(Pintor p, float w, long ahora) {
		int n = this.filas.size(), marco = 14, entre = w < 640 ? 5 : 8, t = (int) (ahora % (RODILLO * (n + 1) + FINAL_MEGA)), faltan = Integer.parseInt(this.marcas.getOrDefault("objetos", "0"));
		// El ejemplo: las coronas salen de izquierda a derecha y la última seguida da el premio.
		int llega = SALEN[(int) (ahora / (RODILLO * (n + 1) + FINAL_MEGA) % SALEN.length)], acaba = RODILLO * (llega + 1);
		float acabado = 1 - suave((t - RODILLO * (n + 1) - FINAL_MEGA + 300) / 260F);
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
			float sale = suave((t - RODILLO * (i + .5F)) / 200F) * acabado, premio = suave((t - acaba) / 300F) * acabado;
			if (i <= llega) {
				float brilla = i == llega ? sale : sale * (1 - premio);
				p.caja(x, y, ancho, h, 0, ARGB.color(Math.round(120 * brilla), tono), ARGB.color(Math.round(40 * brilla), tono), false);
			} else if (premio > 0) {
				p.caja(x, y, ancho, h, 0, ARGB.color(Math.round(110 * premio), 0x0C080E));
			}
			p.caja(x, y, ancho, 7, 0, 0x70000000, 0, false);
			if (i > 0) {
				p.caja(x - entre + .5F, y - 1, entre - 1, h + 2, 1, 0xFFFFE08A, 0xFFB87820, true);
			}
			float corona = Math.min(22, (ancho - 10) / n);
			for (int c = 0; c < n; c++) {
				float salta = c == i && i <= llega ? 1 + .45F * (float) Math.sin(Math.PI * Math.clamp((t - RODILLO * (i + .5F)) / 380F, 0, 1)) : 1;
				p.girar(cx + (c - n / 2F + .5F) * corona, y + 5 - junta / 2 + corona / 2, salta, 0);
				p.imagenDe("suerte/clasica_0_3d", -corona / 2 + .5F, -corona / 2, Math.round(corona) - 1, c <= i ? 0xFFFFFFFF : 0x80281E28);
				p.soltar();
			}
			y -= junta;
			centrado(p, "gruesa_15", VentanaPropia.plano(fila.get(0)), cx, y + 43, ARGB.srgbLerp(.25F, tono, 0xFFFFFFFF));
			centrado(p, "fina_10", VentanaPropia.plano(fila.get(1)) + " de las veces", cx, y + 56, 0xFFD8D2DA);
			y -= junta;
			centrado(p, "gruesa_18", VentanaPropia.plano(fila.get(2)), cx, y + 77, VentanaPropia.ORO);
			y -= junta;
			if (faltan == 0) {
				p.caja(x + 12, y + 89, ancho / 2 - 20, 1, 0, 0x50FFFFFF);
				p.caja(cx + 8, y + 89, ancho / 2 - 20, 1, 0, 0x50FFFFFF);
			} else { // Todavía no puede salir un objeto: se ven apagados y cuándo podrá.
				String cuando = faltan == 1 ? "Tras 1 tirada" : "Tras " + faltan + " tiradas";
				float mide = p.mide("gruesa_10", cuando) + 14;
				p.caja(cx - mide / 2, y + 82, mide, 14, 4, 0xB0100C14);
				centrado(p, "gruesa_10", cuando, cx, y + 92.5F, 0xFFF2DFA8);
			}
			if (faltan == 0) {
				centrado(p, "fina_10", "o", cx, y + 92.5F, 0xFFD8D2DA);
			}
			String[] dibujos = Marca.leer(fila.get(3)).get("premios").split(","), nombres = VentanaPropia.plano(fila.get(3)).split(", ");
			float cada = (this.alto - marco - y - 98) / 3;
			y += 97 + (3 - dibujos.length) * cada / 2;
			p.alfa *= faltan == 0 ? 1 : .42F;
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
			p.alfa /= faltan == 0 ? 1 : .42F;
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
