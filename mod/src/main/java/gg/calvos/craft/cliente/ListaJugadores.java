package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

/** PROPUESTAS de la lista de jugadores: datos inventados, para elegir el diseño. */
public final class ListaJugadores {
	enum Lugar {
		CIUDAD("En la ciudad", "ciudad", 0xFF5EB2F5), PARCELA("En su parcela", "parcela", 0xFF58C47A), SALVAJE("Mundo salvaje", "salvaje", 0xFFF0A429),
		NETHER("En el Nether", "nether", 0xFFF77575), END("En el End", "end", 0xFF6FD6C0), JUEGOS("En una partida", "juegos", 0xFFC79BFF);

		final String nombre, icono;
		final int color;

		Lugar(String nombre, String icono, int color) {
			this.nombre = nombre;
			this.icono = icono;
			this.color = color;
		}
	}

	record Fila(String nombre, Identifier piel, String titulo, int tono, Lugar lugar, int ms, boolean ausente, boolean admin, boolean yo) {
	}

	private static final int BLANCO = 0xFFF4F7FF, SUAVE = 0xFFA5B4D4, APAGADO = 0xFF7283AB, ORO = 0xFFFFCC4D, VERDE = 0xFF58C47A, CORAL = 0xFFF77575;
	private static final int NOCHE = 0xFF0D1428, CARTA = 0xFF1C2947, CARTA2 = 0xFF243458, LILA = 0xFF8B5CF0, MORADO = 0xFF5B34B8;
	private static long inicio, ultimo;

	private ListaJugadores() {
	}

	public static boolean dibujar(GuiGraphicsExtractor g) {
		int cual = Integer.getInteger("lista", 0);
		if (cual == 0) {
			return false;
		}
		long ahora = Util.getMillis();
		if (ahora - ultimo > 200) {
			inicio = ahora;
		}
		ultimo = ahora;
		float t = Math.min(1, (ahora - inicio) / 220F);
		float entra = 1 - (1 - t) * (1 - t) * (1 - t);
		List<Fila> filas = demo(Integer.getInteger("cuantos", 14));
		if (cual != 2) {
			g.blurBeforeThisStratum();
		}
		Pintor p = new Pintor(g);
		p.alfa = entra;
		switch (cual) {
			case 1 -> tarjetas(p, filas, entra);
			case 2 -> lateral(p, filas, entra);
			default -> marcador(p, filas, entra);
		}
		p.fin();
		return true;
	}

	private static int senal(int ms) {
		return ms < 80 ? VERDE : ms < 160 ? ORO : CORAL;
	}

	/** Tres barras y los milisegundos, alineado a la derecha. */
	private static void conexion(Pintor p, Fila f, float x, float centro, int apagada) {
		int llenas = f.ms < 80 ? 3 : f.ms < 160 ? 2 : 1;
		for (int i = 0; i < 3; i++) {
			float h = 4 + 3 * i;
			p.caja(x - 11 + 4 * i, centro + 5 - h, 3, h, 1, i < llenas ? senal(f.ms) : apagada);
		}
		p.derecha("fina_10", f.ms + " ms", x - 16, centro + 4, SUAVE);
	}

	private static void nombre(Pintor p, String letra, Fila f, float x, float base, float cabe) {
		if (f.admin) {
			p.imagen("corona", x, base - 9, 10, 10, ORO);
			x += 13;
			cabe -= 13;
		}
		p.texto(letra, p.recortar(letra, f.nombre, cabe), x, base, f.ausente ? SUAVE : BLANCO);
	}

	private static void lugar(Pintor p, Fila f, float x, float base) {
		p.imagen(f.ausente ? "ausente" : f.lugar.icono, x, base - 9, 11, 11, f.ausente ? APAGADO : f.lugar.color);
		p.texto("fina_10", f.ausente ? "Ausente" : f.lugar.nombre, x + 14, base, f.ausente ? APAGADO : SUAVE);
	}

	/** Etiqueta del título, como las del chat, con el fondo tenue. */
	private static void etiqueta(Pintor p, Fila f, float x, float centro) {
		int w = p.mide("gruesa_10", f.titulo) + 14;
		p.caja(x, centro - 7.5F, w, 15, 7.5F, 0x2E000000 | f.tono & 0xFFFFFF);
		p.texto("gruesa_10", f.titulo, x + 7, centro + 3.5F, f.tono);
	}

	/** Propuesta 1: el mundo se desenfoca y cada jugador tiene su tarjeta. */
	private static void tarjetas(Pintor p, List<Fila> filas, float entra) {
		int n = filas.size(), cols = n <= 4 ? 2 : n <= 21 ? 3 : 4;
		boolean justa = n > 21;
		int w = justa ? 190 : 216, h = justa ? 40 : 46, aire = 8, cara = justa ? 26 : 30;
		int porCol = (n + cols - 1) / cols, total = cols * w + (cols - 1) * aire;
		p.caja(0, 0, p.ancho, p.alto, 0, 0xB80A1022, 0xD80A1022, false);
		float x0 = (p.ancho - total) / 2F, y0 = Math.max(18, (p.alto - (60 + porCol * (h + aire))) / 2F - 10) + (1 - entra) * 14;
		p.imagen("logo", x0, y0, 184, 40, 0xFFFFFFFF);
		String max = "/ 30";
		float x = x0 + total - p.mide("fina_12", max);
		p.texto("fina_12", max, x, y0 + 28, SUAVE);
		String cuantos = Integer.toString(n);
		x -= p.mide("gruesa_26", cuantos) + 5;
		p.texto("gruesa_26", cuantos, x, y0 + 28, BLANCO);
		p.derecha("fina_12", "Jugadores conectados", x - 10, y0 + 28, SUAVE);
		y0 += 56;
		for (int i = 0; i < n; i++) {
			Fila f = filas.get(i);
			float cx = x0 + i % cols * (w + aire), cy = y0 + i / cols * (h + aire);
			int fondo = f.yo ? 0xFF4A2F96 : CARTA;
			if (f.yo) {
				p.caja(cx, cy, w, h, 9, fondo, 0xFF6D45D6, true);
			} else {
				p.caja(cx, cy, w, h, 9, fondo, f.ausente ? CARTA : 0xFF22325A, true);
			}
			float m = (h - cara) / 2F;
			p.cara(f.piel, true, cx + m, cy + m, cara, 6, fondo);
			float tx = cx + m + cara + 9;
			nombre(p, "gruesa_13", f, tx, cy + h / 2F - 1.5F, w - m - cara - 9 - 26);
			if (f.titulo != null && !f.ausente) {
				p.texto("gruesa_10", f.titulo, tx, cy + h / 2F + 12, f.tono);
			} else {
				p.texto("fina_10", f.ausente ? "Ausente" : f.lugar.nombre, tx, cy + h / 2F + 12, f.yo ? 0xFFD9CCFF : SUAVE);
			}
			p.imagen(f.ausente ? "ausente" : f.lugar.icono, cx + w - 23, cy + h / 2F - 15, 13, 13, f.ausente ? APAGADO : f.lugar.color);
			for (int k = 0; k < 3; k++) {
				float a = 3 + 2.5F * k;
				p.caja(cx + w - 22 + 4 * k, cy + h / 2F + 12 - a, 3, a, 1, k < (f.ms < 80 ? 3 : f.ms < 160 ? 2 : 1) ? senal(f.ms) : 0x33FFFFFF);
			}
		}
	}

	/** Propuesta 2: un panel que entra por la derecha y agrupa a cada uno por el lugar donde está. */
	private static void lateral(Pintor p, List<Fila> filas, float entra) {
		int n = filas.size();
		List<Object> todo = new ArrayList<>();
		for (Lugar l : Lugar.values()) {
			List<Fila> suyas = filas.stream().filter(f -> f.lugar == l).toList();
			if (!suyas.isEmpty()) {
				todo.add(l);
				todo.addAll(suyas);
			}
		}
		float cabe1 = p.alto - 96;
		int rotulos = todo.size() - n, cols = n * 23 + rotulos * 30 > cabe1 ? 2 : 1, w = cols == 2 ? 236 : 276, aire = 16, ancho = cols * w + (cols - 1) * aire + 36;
		float x0 = p.ancho - ancho * entra, alto = p.alto;
		p.caja(x0 - 40, 0, 40, alto, 0, 0x00060A18, 0x66060A18, true);
		p.caja(x0, 0, ancho + 4, alto, 0, 0xFA121B36, 0xFA0C1226, false);
		p.caja(x0, 0, ancho + 4, 66, 0, 0xFF7C4FE0, 0xFF4B2C9E, true);
		p.imagen("logo", x0 + 18, 16, 152, 33, 0xFFFFFFFF);
		String cuantos = n + " de 30";
		int cw = p.mide("gruesa_13", cuantos) + 28;
		p.caja(x0 + ancho - 18 - cw, 21, cw, 24, 12, 0x66120A30);
		p.caja(x0 + ancho - 18 - cw + 9, 30, 6, 6, 3, 0xFF7CEBA0);
		p.texto("gruesa_13", cuantos, x0 + ancho - 18 - cw + 20, 37.5F, BLANCO);
		float arriba = 80, y = arriba, x = x0 + 18, tope = (alto - arriba - 16);
		float fila = Math.min(26, cols == 1 ? (tope - rotulos * 30) / n : (tope * 2 - 30 - rotulos * 30) / n);
		float media = cols == 1 ? tope + 99 : (n * fila + rotulos * 30) / 2 + fila;
		boolean segunda = false;
		for (int i = 0; i < todo.size(); i++) {
			boolean rotulo = todo.get(i) instanceof Lugar;
			if (cols == 2 && !segunda && y - arriba + (rotulo ? 30 + fila : fila) > media) {
				segunda = true;
				x += w + aire;
				y = arriba;
			}
			if (todo.get(i) instanceof Lugar l) {
				long hay = filas.stream().filter(f -> f.lugar == l).count();
				p.imagen(l.icono, x, y + 5, 12, 12, l.color);
				int tw = p.texto("gruesa_10", l.nombre, x + 17, y + 14.5F, l.color);
				p.texto("fina_10", Long.toString(hay), x + 17 + tw + 6, y + 14.5F, APAGADO);
				y += 23;
				continue;
			}
			Fila f = (Fila) todo.get(i);
			int fondo = f.yo ? 0xFF33285F : ARGB.srgbLerp(y / alto, 0xFF121B36, 0xFF0C1226);
			if (f.yo) {
				p.caja(x - 5, y, w + 10, fila - 1, 7, 0xFF33285F);
				p.caja(x - 5, y + fila / 2 - 7, 3, 13, 1.5F, ORO);
			}
			float arribaFila = y;
			y += (fila - 25) / 2;
			p.cara(f.piel, true, x + 2, y + 3, 18, 4, fondo);
			float cabe = w - 62;
			nombre(p, "gruesa_13", f, x + 28, y + 16.5F, cabe);
			float tx = x + 28 + (f.admin ? 13 : 0) + p.mide("gruesa_13", f.nombre) + 8;
			if (f.ausente) {
				p.imagen("ausente", tx, y + 7, 10, 10, APAGADO);
			} else if (f.titulo != null && tx + p.mide("gruesa_10", f.titulo) + 14 < x + w - 18) {
				etiqueta(p, f, tx, y + 12);
			}
			for (int k = 0; k < 3; k++) {
				float a = 4 + 3 * k;
				p.caja(x + w - 13 + 4 * k, y + 17 - a, 3, a, 1, k < (f.ms < 80 ? 3 : f.ms < 160 ? 2 : 1) ? senal(f.ms) : 0x33FFFFFF);
			}
			y = arribaFila;
			y += fila;
			if (i + 1 < todo.size() && todo.get(i + 1) instanceof Lugar) {
				y += 7;
			}
		}
	}

	/** Propuesta 3: el panel de «Mi perfil» convertido en marcador, con una fila por jugador. */
	private static void marcador(Pintor p, List<Fila> filas, float entra) {
		int n = filas.size(), cols = n > 12 ? 2 : 1, w = cols == 2 ? 390 : 560, aire = 10, h = n > 24 ? 25 : 30;
		int porCol = (n + cols - 1) / cols, ancho = cols * w + (cols - 1) * aire + 28, cab = 58, alto = cab + 14 + porCol * (h + 3) + 32;
		float x0 = (p.ancho - ancho) / 2F, y0 = Math.max(12, (p.alto - alto) / 2F - 14) - (1 - entra) * 16;
		p.caja(0, 0, p.ancho, p.alto, 0, 0x660A1022);
		p.caja(x0 - 1, y0 + 3, ancho + 2, alto + 2, 16, 0x55000000);
		p.caja(x0, y0, ancho, alto, 15, 0xFF131D38, 0xFF0F172D, false);
		p.caja(x0, y0, ancho, cab, 15, 0xFF7C4FE0, 0xFF5631B0, true);
		p.caja(x0, y0 + cab - 16, ancho, 16, 0, 0xFF7C4FE0, 0xFF5631B0, true);
		p.imagen("logo", x0 + 18, y0 + 12, 157, 34, 0xFFFFFFFF);
		String cuantos = n + " de 30 jugadores";
		int cw = p.mide("gruesa_13", cuantos) + 32;
		p.caja(x0 + ancho - 16 - cw, y0 + 16, cw, 26, 13, 0x73120A30);
		p.caja(x0 + ancho - 16 - cw + 11, y0 + 26, 6, 6, 3, 0xFF7CEBA0);
		p.texto("gruesa_13", cuantos, x0 + ancho - 16 - cw + 22, y0 + 33.5F, BLANCO);
		for (int i = 0; i < n; i++) {
			Fila f = filas.get(i);
			float x = x0 + 14 + i / porCol * (w + aire), y = y0 + cab + 12 + i % porCol * (h + 3);
			int fondo = f.yo ? 0xFF3A2D6B : CARTA;
			p.caja(x, y, w, h, 7, fondo);
			if (f.yo) {
				p.borde(x, y, w, h, 7, 1, ORO);
			}
			int cara = h - 10;
			float c = y + h / 2F;
			p.cara(f.piel, true, x + 6, y + 5, cara, 4, fondo);
			float tx = x + 6 + cara + 8, fin = x + w - (cols == 2 ? 158 : 230);
			nombre(p, "gruesa_13", f, tx, c + 4.5F, fin - tx);
			tx += (f.admin ? 13 : 0) + p.mide("gruesa_13", f.nombre) + 9;
			if (f.titulo != null && tx + p.mide("gruesa_10", f.titulo) + 14 <= fin + 8) {
				etiqueta(p, f, tx, c);
			}
			lugar(p, f, fin + 12, c + 4);
			conexion(p, f, x + w - 9, c, 0x33FFFFFF);
		}
		String pie = "/ayuda   ·   discord.gg/Calvos   ·   calvos.gg";
		p.texto("fina_10", pie, x0 + (ancho - p.mide("fina_10", pie)) / 2F, y0 + alto - 12, APAGADO);
	}

	private static List<Fila> demo(int n) {
		String[] nombres = {"NkrowOne", "Marta_92", "TitoRamon", "xLunaaa", "PabloGZ", "Nerea_MC", "DaniBuilds", "SrPixel", "Claudia07", "Txema", "IreneCraft", "ElMarques", "Ruben_G", "Lola_Gamer", "Gonzalo13", "AlbaRedstone", "Kike_TNT", "MiriamPlay", "Hugo_X", "Carmen_S", "Iker2010", "SaraCreeper", "JaviMina", "Noa_Craft", "Quique", "VeroMC", "Adri_Pro", "LuciaB", "OscarEnd", "PatriM"};
		String[] caras = {"gus", "maruja", "anselmo", "lucia", "iker", "nuria", "chema", "tono", "candela", "paco", "pura", "berto", "fermin", "remedios"};
		Object[][] titulos = {{"Leyenda calva", 0xFFE0A6FF}, {"Lobo de mar", 0xFFFF8A80}, null, {"Brillo propio", 0xFFFFF3B0}, {"Máquina", 0xFFFF8AC4}, null, {"Pelón", 0xFFFFC93C}, null, {"Sin champú", 0xFF8CF0C0}, null, null};
		Random r = new Random(7);
		List<Fila> filas = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			Object[] t = titulos[i % titulos.length];
			int k = r.nextInt(100);
			Lugar l = i == 0 || k < 34 ? Lugar.CIUDAD : k < 56 ? Lugar.PARCELA : k < 80 ? Lugar.SALVAJE : k < 88 ? Lugar.NETHER : Lugar.JUEGOS;
			filas.add(new Fila(nombres[i], Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/entity/vecino_" + caras[i % caras.length] + ".png"),
				t == null ? null : (String) t[0], t == null ? 0 : (int) t[1], l, r.nextInt(10) == 0 ? 190 : 18 + r.nextInt(90), i % 9 == 5, i == 0, i == 3));
		}
		return filas;
	}
}
