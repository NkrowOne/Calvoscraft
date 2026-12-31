package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;

/**
 * «Mi perfil» con sus pestañas. El servidor (juego/Perfil.java) manda todos los botones de una vez, cada uno con la pestaña en la que va y cómo se dibuja;
 * aquí se enseñan solo los de la que está abierta. Mide siempre lo mismo, para que al cambiar de pestaña nada se mueva.
 */
final class PerfilPropio {
	private static final int ANCHO = 780, CABECERA = 104, DENTRO = 348, MARGEN = 16, AIRE = 8, TITULO = 24, LADO = 270, PIE = 40, FILA = 75, AVISO = 54;
	private static final int BOTON = 0x590A1838, ROJO = 0xFFF0504C, TINTA = 0xFF3E2608;
	/** La que se vio la última vez: al volver de otro menú se abre en ella. */
	private static String ultima = "hoy";

	private final VentanaPropia ventana;
	private final Map<String, String> marcas;
	private String abierta;
	private boolean avisos;
	private boolean leidos;
	private float ax, ay, aw, ah;

	PerfilPropio(VentanaPropia ventana, Map<String, String> marcas) {
		this.ventana = ventana;
		this.marcas = marcas;
		this.abierta = marcas.getOrDefault("abre", ultima);
		if (this.abierta.equals("avisos")) {
			this.abierta = "hoy";
			this.avisos = true;
		}
		ultima = this.abierta;
	}

	// ---- Lo que responde ----

	/** @return si ya está hecho: cambiar de pestaña y abrir los avisos no salen de la ventana */
	boolean pulsar(Boton b) {
		String zona = zona(b);
		if (zona.equals("pestana")) {
			this.abierta = ultima = b.marcas.get("clave");
			this.avisos = false;
			return true;
		}
		if (zona.equals("campana")) {
			this.avisos = !this.avisos;
			return true;
		}
		return false;
	}

	/** Con los avisos abiertos, pulsar en otro sitio solo los cierra. */
	boolean cerrarAvisos(float x, float y) {
		if (!this.avisos || x >= this.ax && x <= this.ax + this.aw && y >= this.ay && y <= this.ay + this.ah) {
			return false;
		}
		this.avisos = false;
		return true;
	}

	private void leer() {
		if (!this.leidos && Minecraft.getInstance().getConnection() != null) {
			this.leidos = true;
			Minecraft.getInstance().getConnection().sendCommand("perfil vistos");
		}
	}

	private static String zona(Boton b) {
		return b.marcas.getOrDefault("zona", "");
	}

	private List<Boton> zonas(String zona) {
		return this.ventana.botones().stream().filter(b -> zona(b).equals(zona)).toList();
	}

	private List<Boton> de(String pestana) {
		return this.ventana.botones().stream().filter(b -> pestana.equals(b.marcas.get("de"))).toList();
	}

	// ---- El dibujo ----

	/** @return x, y, ancho y alto del panel */
	float[] pintar(Pintor p, Boton salida) {
		int w = Math.min(p.ancho - 32, ANCHO), h = CABECERA + DENTRO + 2 * MARGEN;
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F);
		for (Boton b : this.ventana.botones()) {
			b.visible = false;
		}
		p.caja(x - 1, y + 3, w + 2, h + 2, 15, 0x55000000);
		p.caja(x, y, w, h, 14, VentanaPropia.PANEL, VentanaPropia.PANEL2, false);
		p.caja(x, y, w, CABECERA, 14, VentanaPropia.AZUL, VentanaPropia.AZUL2, true);
		p.caja(x, y + CABECERA - 15, w, 15, 0, VentanaPropia.AZUL, VentanaPropia.AZUL2, true);
		this.cabecera(p, x, y, w, salida);
		this.cuerpo(p, x + MARGEN, y + CABECERA + MARGEN, w - 2 * MARGEN);
		if (this.avisos) {
			this.avisos(p, x + w - MARGEN - 32 - 9 - 340 + 16, y + 52);
		}
		return new float[] {x, y, w, h};
	}

	/** Lo deja donde responde al ratón. Con los avisos delante, lo de debajo no responde. */
	private void poner(Boton b, float x, float y, float w, float h, boolean responde) {
		b.visible = responde;
		b.cortado = false;
		if (responde) {
			this.ventana.colocar(b, x, y, w, h);
		} else {
			b.sobre = 0;
		}
	}

	private void cabecera(Pintor p, float x, float y, float w, Boton salida) {
		String quien = this.marcas.get("perfil");
		int hecho = Integer.parseInt(this.marcas.getOrDefault("hecho", "0"));
		p.cara(VentanaPropia.piel(quien), true, x + MARGEN, y + 13, 46, 8, ARGB.srgbLerp(.05F, VentanaPropia.AZUL, VentanaPropia.AZUL2));
		float tx = x + MARGEN + 59, der = x + w - MARGEN;
		p.texto("gruesa_18", p.recortar("gruesa_18", quien, 300), tx, y + 33, 0xFFFFFFFF);
		String t = hecho + " % completado";
		p.texto("fina_12", t, tx, y + 51, VentanaPropia.ACOMPANA);
		barra(p, tx + p.mide("fina_12", t) + 10, y + 44, 120, 6, hecho, 100);
		if (salida != null) {
			this.cuadro(p, salida, der - 32, y + 20);
			p.icono("cerrar", der - 16, y + 36, 14, 0xFFFFFFFF);
			der -= 41;
		}
		for (Boton b : this.zonas("campana")) {
			this.cuadro(p, b, der - 32, y + 20);
			p.figura("campana", der - 30, y + 22, 28);
			if (!this.leidos) {
				cuantos(p, b, der - 3, y + 21);
			}
			der -= 41;
		}
		for (Boton b : this.zonas("monedas")) {
			String n = VentanaPropia.plano(b.getMessage());
			float ancho = p.mide("gruesa_15", n) + 50;
			this.poner(b, der - ancho, y + 20, ancho, 32, true);
			p.caja(der - ancho, y + 20, ancho, 32, 16, ARGB.srgbLerp(b.sobre, 0xFF0A1022, 0xFF1B2A52));
			p.borde(der - ancho, y + 20, ancho, 32, 16, 1.5F, VentanaPropia.ORO);
			p.figura("monedas", der - ancho + 4, y + 21, 30);
			p.texto("gruesa_15", n, der - ancho + 36, y + 41.5F, 0xFFFFD66E);
		}
		List<Boton> pestanas = this.zonas("pestana");
		float cada = (w - 2 * MARGEN - 7 * (pestanas.size() - 1)) / Math.max(1, pestanas.size()), px = x + MARGEN;
		for (Boton b : pestanas) {
			boolean esta = b.marcas.get("clave").equals(this.abierta);
			this.poner(b, px, y + 70, cada, 34, true);
			int fondo = esta ? VentanaPropia.PANEL : ARGB.srgbLerp(b.sobre, 0xFF1D3F72, 0xFF2C5690);
			p.caja(px, y + 70, cada, 34, 9, fondo);
			p.caja(px, y + 90, cada, 14, 0, fondo);
			if (esta) {
				p.caja(px + 14, y + 70, cada - 28, 3, 1.5F, VentanaPropia.ORO);
			}
			String n = VentanaPropia.plano(b.getMessage());
			p.texto("gruesa_13", n, px + (cada - p.mide("gruesa_13", n)) / 2, y + 92, esta ? VentanaPropia.ORO : ARGB.srgbLerp(b.sobre, 0xFFD5E1F8, 0xFFFFFFFF));
			cuantos(p, b, px + cada - 14, y + 87);
			px += cada + 7;
		}
	}

	private void cuadro(Pintor p, Boton b, float x, float y) {
		this.poner(b, x, y, 32, 32, true);
		float k = b.hundido;
		p.caja(x + k, y + k, 32 - 2 * k, 32 - 2 * k, 8, ARGB.srgbLerp(b.sobre, BOTON, 0xA00A1838));
	}

	/** La bolita roja con cuántos hay, si hay alguno. */
	private static void cuantos(Pintor p, Boton b, float cx, float cy) {
		String n = b.marcas.get("cuantos");
		if (n != null) {
			float w = Math.max(17, p.mide("gruesa_10", n) + 9);
			p.caja(cx - w / 2, cy - 8.5F, w, 17, 8.5F, ROJO);
			p.texto("gruesa_10", n, cx - p.mide("gruesa_10", n) / 2F, cy + 3.5F, 0xFFFFFFFF);
		}
	}

	private static void barra(Pintor p, float x, float y, float w, float h, int van, int de) {
		p.caja(x, y, w, h, h / 2, 0xFF0A1022);
		if (van > 0) {
			float lleno = Math.max(h, w * Math.min(van, de) / Math.max(1, de));
			if (van >= de) {
				p.caja(x, y, lleno, h, h / 2, VentanaPropia.VERDE);
			} else {
				p.caja(x, y, lleno, h, h / 2, 0xFFF0A429, VentanaPropia.ORO, true);
			}
		}
	}

	private void cuerpo(Pintor p, float x, float y, float w) {
		List<Boton> pie = new ArrayList<>();
		Map<String, List<Boton>> secciones = new LinkedHashMap<>();
		for (Boton b : this.de(this.abierta)) {
			(zona(b).equals("pie") ? pie : secciones.computeIfAbsent(b.marcas.getOrDefault("sec", ""), s -> new ArrayList<>())).add(b);
		}
		float alto = DENTRO;
		if (!pie.isEmpty()) {
			alto -= PIE + AIRE;
			float cada = (w - AIRE * (pie.size() - 1)) / pie.size(), px = x;
			for (Boton b : pie) {
				this.pie(p, b, px, y + DENTRO - PIE, cada);
				px += cada + AIRE;
			}
		}
		if (secciones.values().stream().anyMatch(l -> zona(l.getFirst()).equals("fila"))) {
			// Lo que se lee, a la izquierda; a la derecha, lo que solo se pulsa.
			boolean primera = true;
			for (Map.Entry<String, List<Boton>> s : secciones.entrySet()) {
				float sx = primera ? x : x + w - LADO, sw = primera ? w - LADO - MARGEN : LADO;
				p.texto("gruesa_13", s.getKey(), sx + 3, y + 12, VentanaPropia.CIELO);
				if (primera) {
					float fy = y + TITULO;
					for (Boton b : s.getValue()) {
						this.fila(p, b, sx, fy, sw, FILA, !this.avisos);
						fy += FILA + AIRE;
					}
				} else {
					this.rejilla(p, s.getValue(), 2, sx, y + TITULO, sw, FILA * 4 + AIRE * 3);
				}
				primera = false;
			}
			return;
		}
		int titulos = (int) secciones.keySet().stream().filter(s -> !s.isEmpty()).count(), todas = secciones.values().stream().mapToInt(PerfilPropio::filas).sum();
		// Todas las filas miden lo mismo, sean de la sección que sean.
		float cada = (alto - titulos * TITULO - MARGEN * (secciones.size() - 1) - AIRE * (todas - secciones.size())) / Math.max(1, todas);
		for (Map.Entry<String, List<Boton>> s : secciones.entrySet()) {
			if (!s.getKey().isEmpty()) {
				p.texto("gruesa_13", s.getKey(), x + 3, y + 12, VentanaPropia.CIELO);
				y += TITULO;
			}
			int filas = filas(s.getValue());
			float h = filas * cada + (filas - 1) * AIRE;
			this.rejilla(p, s.getValue(), columnas(s.getValue()), x, y, w, h);
			y += h + MARGEN;
		}
	}

	private static int columnas(List<Boton> l) {
		return zona(l.getFirst()).equals("azulejo") ? 4 : 3;
	}

	private static int filas(List<Boton> l) {
		return Math.ceilDiv((int) l.stream().filter(b -> !zona(b).equals("dentro")).count(), columnas(l));
	}

	private void rejilla(Pintor p, List<Boton> todos, int columnas, float x, float y, float w, float h) {
		List<List<Boton>> l = new ArrayList<>();
		for (Boton b : todos) {
			if (zona(b).equals("dentro")) {
				l.getLast().add(b);
			} else {
				l.add(new ArrayList<>(List.of(b)));
			}
		}
		int filas = Math.max(1, Math.ceilDiv(l.size(), columnas));
		float cw = (w - AIRE * (columnas - 1)) / columnas, ch = (h - AIRE * (filas - 1)) / filas;
		for (int i = 0; i < l.size(); i++) {
			float cx = x + i % columnas * (cw + AIRE), cy = y + i / columnas * (ch + AIRE);
			if (zona(l.get(i).getFirst()).equals("azulejo")) {
				this.azulejo(p, l.get(i).getFirst(), cx, cy, cw, ch);
			} else {
				this.ficha(p, l.get(i), cx, cy, cw, ch);
			}
		}
	}

	/** El fondo de cualquiera de ellos: se aclara al pasar el ratón y se hunde al pulsar. */
	private static void fondo(Pintor p, Boton b, float x, float y, float w, float h, int color, int claro) {
		float k = b.hundido;
		p.caja(x + k, y + k, w - 2 * k, h - 2 * k, 9, ARGB.srgbLerp(k, ARGB.srgbLerp(b.sobre, color, claro), VentanaPropia.HUNDIDA));
		if (b.sobre > .02F) {
			p.borde(x + k, y + k, w - 2 * k, h - 2 * k, 9, 1.5F, ARGB.color(Math.round(255 * b.sobre), VentanaPropia.BARRA));
		}
	}

	private static void figura(Pintor p, Boton b, float cx, float cy, int lado) {
		int grande = Math.round(lado + 3 * b.sobre);
		if (b.marcas.containsKey("lejos")) {
			float antes = p.alfa;
			p.alfa *= .45F;
			p.figura(b.marcas.get("figura"), cx - grande / 2F, cy - grande / 2F, grande);
			p.alfa = antes;
		} else {
			p.figura(b.marcas.get("figura"), cx - grande / 2F, cy - grande / 2F, grande);
		}
	}

	private static int blanco(Boton b) {
		return b.marcas.containsKey("lejos") ? VentanaPropia.SUAVE : VentanaPropia.BLANCO;
	}

	private void azulejo(Pintor p, Boton b, float x, float y, float w, float h) {
		this.poner(b, x, y, w, h, !this.avisos);
		fondo(p, b, x, y, w, h, VentanaPropia.CARTA, VentanaPropia.CARTA2);
		boolean cabe = h >= 104;
		int lado = Math.round(Math.min(76, h - (cabe ? 58 : 36)));
		float todo = lado + (cabe ? 40 : 21), arriba = y + (h - todo) / 2, cx = x + w / 2;
		figura(p, b, cx, arriba + lado / 2F, lado);
		String nombre = p.recortar("gruesa_13", VentanaPropia.plano(b.getMessage()), w - 14);
		p.texto("gruesa_13", nombre, cx - p.mide("gruesa_13", nombre) / 2F, arriba + lado + 15, blanco(b));
		b.cortado = b.ayuda != null && !cabe;
		if (cabe && b.ayuda != null) {
			String d = p.recortar("fina_12", b.ayuda, w - 14);
			p.texto("fina_12", d, cx - p.mide("fina_12", d) / 2F, arriba + lado + 32, VentanaPropia.SUAVE);
			b.cortado = !d.equals(b.ayuda);
		}
	}

	private void ficha(Pintor p, List<Boton> juntos, float x, float y, float w, float h) {
		Boton b = juntos.getFirst();
		boolean conBotones = b.marcas.containsKey("pulsa"), cuenta = b.marcas.containsKey("cuenta");
		int lado = h >= 120 ? 60 : h >= 104 ? 50 : 36;
		float abajo = conBotones ? h >= 104 ? 40 : 38 : cuenta ? 34 : 0, arriba = y + (h - lado - abajo) / 2, medio = arriba + lado / 2F, tx = x + 14 + lado + 11, cabe = w - 14 - lado - 11 - 12;
		if (!conBotones) {
			this.poner(b, x, y, w, h, !this.avisos);
			fondo(p, b, x, y, w, h, VentanaPropia.CARTA, VentanaPropia.CARTA2);
		} else {
			p.caja(x, y, w, h, 9, VentanaPropia.CARTA);
		}
		String grande = b.marcas.get("grande");
		if (grande != null) {
			cabe -= p.mide("gruesa_18", grande) + 8;
			p.texto("gruesa_18", grande, x + w - 14 - p.mide("gruesa_18", grande), medio + 7, 0xFFFFD66E);
		} else if (b.marcas.containsKey("puesto")) {
			cabe -= 44;
			boolean si = b.marcas.get("puesto").equals("1");
			p.caja(x + w - 50, medio - 10, 36, 20, 10, si ? VentanaPropia.VERDE : 0xFF3A4A72);
			p.caja(x + w - (si ? 32 : 48), medio - 8, 16, 16, 8, 0xFFFFFFFF);
		}
		if (conBotones) {
			p.figura(b.marcas.get("figura"), x + 12, arriba, lado);
		} else {
			figura(p, b, x + 12 + lado / 2F, medio, lado);
		}
		String nombre = conBotones && b.marcas.containsKey("lejos") ? "" : b.ayuda == null ? "" : b.ayuda;
		p.texto("gruesa_15", p.recortar("gruesa_15", VentanaPropia.plano(b.getMessage()), cabe), tx, medio - 2, VentanaPropia.BLANCO);
		String detalle = b.marcas.containsKey("lejos") ? "Solo desde la ciudad" : nombre, corto = p.recortar("fina_12", detalle, cabe);
		p.texto("fina_12", corto, tx, medio + 15, VentanaPropia.SUAVE);
		float py = arriba + lado + (h >= 104 ? 10 : 8);
		if (conBotones) {
			float cada = (w - 28 - 7 * (juntos.size() - 1)) / juntos.size(), px = x + 14;
			for (Boton q : juntos) {
				this.poner(q, px, py, cada, 30, !this.avisos);
				pastilla(p, q, px, py, cada, 30, q != b);
				px += cada + 7;
			}
			return;
		}
		b.cortado = !corto.equals(detalle);
		if (cuenta) {
			String[] n = b.marcas.get("cuenta").split("/");
			int van = Integer.parseInt(n[0]), de = Integer.parseInt(n[1]);
			barra(p, x + 14, py, w - 28, 7, van, de);
			p.texto("gruesa_13", van + " de " + de, x + 14, py + 23, van >= de ? VentanaPropia.VERDE : 0xFFFFD66E);
		}
	}

	/** Un botón dentro de una fila o de una ficha. @param hueco sin relleno: el que acompaña */
	private static void pastilla(Pintor p, Boton b, float x, float y, float w, float h, boolean hueco) {
		boolean oro = b.marcas.containsKey("destaca"), lejos = b.marcas.containsKey("lejos");
		if (hueco) {
			p.caja(x, y, w, h, 8, ARGB.color(Math.round(255 * b.sobre), VentanaPropia.CARTA2));
			p.borde(x, y, w, h, 8, 1, ARGB.srgbLerp(b.sobre, 0xFF3A4F82, VentanaPropia.BARRA));
		} else if (oro) {
			p.caja(x, y, w, h, 8, ARGB.srgbLerp(b.sobre, 0xFFFFD66E, 0xFFFFE39A), ARGB.srgbLerp(b.sobre, 0xFFF3B440, 0xFFFFC75C), false);
		} else {
			p.caja(x, y, w, h, 8, lejos ? 0xFF263963 : ARGB.srgbLerp(b.sobre, VentanaPropia.AZUL, 0xFF3A72BE));
		}
		String t = p.recortar("gruesa_13", b.marcas.getOrDefault("pulsa", ""), w - 8);
		p.texto("gruesa_13", t, x + (w - p.mide("gruesa_13", t)) / 2, y + h / 2 + 4.5F, hueco || lejos ? VentanaPropia.ACOMPANA : oro ? TINTA : 0xFFFFFFFF);
	}

	private void fila(Pintor p, Boton b, float x, float y, float w, float h, boolean responde) {
		this.poner(b, x, y, w, h, responde);
		if (b.marcas.containsKey("destaca")) {
			fondo(p, b, x, y, w, h, 0xFF233F78, 0xFF2B4C8E);
			p.borde(x, y, w, h, 9, 1, 0xFF5C8FD2);
		} else {
			fondo(p, b, x, y, w, h, VentanaPropia.CARTA, VentanaPropia.CARTA2);
		}
		float c = y + h / 2, der = x + w - 13, tx = x + h;
		String cara = b.marcas.get("cara"), estado = b.marcas.get("puesto");
		if (cara != null) {
			p.cara(VentanaPropia.piel(cara), true, x + (h - 38) / 2, c - 19, 38, 7, ARGB.srgbLerp(b.sobre, VentanaPropia.CARTA, VentanaPropia.CARTA2));
		} else {
			figura(p, b, x + h / 2, c, Math.round(h - 18));
		}
		if (b.marcas.containsKey("pulsa")) {
			float bw = p.mide("gruesa_13", b.marcas.get("pulsa")) + 28;
			pastilla(p, b, der - bw, c - 14, bw, 28, false);
			der -= bw + 12;
		} else if (b.marcas.containsKey("cuenta")) {
			String[] n = b.marcas.get("cuenta").split("/");
			int van = Integer.parseInt(n[0]), de = Integer.parseInt(n[1]);
			String t = van + " de " + de;
			p.texto("gruesa_13", t, der - p.mide("gruesa_13", t), c - 2, van >= de ? VentanaPropia.VERDE : 0xFFFFD66E);
			barra(p, der - 86, c + 8, 86, 6, van, de);
			der -= 98;
		}
		float cabe = der - tx;
		boolean fuera = "0".equals(estado);
		p.texto("gruesa_15", p.recortar("gruesa_15", VentanaPropia.plano(b.getMessage()), cabe), tx, c - 2, fuera ? VentanaPropia.SUAVE : VentanaPropia.BLANCO);
		if ("1".equals(estado)) {
			p.caja(tx, c + 7, 7, 7, 3.5F, VentanaPropia.VERDE);
			tx += 13;
			cabe -= 13;
		}
		if (b.ayuda != null) {
			String d = p.recortar("fina_12", b.ayuda, cabe);
			p.texto("fina_12", d, tx, c + 15, fuera ? VentanaPropia.APAGADO : VentanaPropia.SUAVE);
			b.cortado = !d.equals(b.ayuda);
		}
	}

	private void pie(Pintor p, Boton b, float x, float y, float w) {
		this.poner(b, x, y, w, PIE, !this.avisos);
		p.caja(x, y, w, PIE, 9, ARGB.color(Math.round(255 * b.sobre), VentanaPropia.CARTA));
		p.borde(x, y, w, PIE, 9, 1, ARGB.srgbLerp(b.sobre, VentanaPropia.LINEA, VentanaPropia.BARRA));
		if (b.marcas.get("figura").equals("discord")) {
			p.imagen("discord", x + 14, y + 11, 24, 18, 0xFFFFFFFF);
		} else {
			p.figura(b.marcas.get("figura"), x + 10, y + 4, 32);
		}
		int van = p.texto("gruesa_13", VentanaPropia.plano(b.getMessage()), x + 50, y + 24.5F, VentanaPropia.BLANCO);
		if (b.ayuda != null) {
			p.texto("fina_12", p.recortar("fina_12", b.ayuda, w - van - 90), x + 60 + van, y + 24.5F, VentanaPropia.SUAVE);
		}
		p.icono("siguiente", x + w - 16, y + PIE / 2F, 10, ARGB.srgbLerp(b.sobre, VentanaPropia.APAGADO, VentanaPropia.BLANCO));
	}

	/** Lo que ha pasado mientras no estaba, debajo de la campana. */
	private void avisos(Pintor p, float x, float y) {
		this.leer();
		List<Boton> l = this.de("avisos");
		float w = 356, h = 40 + (l.isEmpty() ? 44 : l.size() * (AVISO + 6) + 6);
		this.ax = x;
		this.ay = y;
		this.aw = w;
		this.ah = h;
		p.caja(x - 2, y + 4, w + 4, h + 4, 14, 0x90000000);
		p.caja(x, y, w, h, 12, VentanaPropia.HUNDIDA);
		p.borde(x, y, w, h, 12, 1, 0xFF3A5488);
		p.texto("gruesa_15", "Avisos", x + 15, y + 26, VentanaPropia.BLANCO);
		String t = "Mientras no estabas";
		p.texto("fina_12", t, x + w - 15 - p.mide("fina_12", t), y + 25, VentanaPropia.APAGADO);
		if (l.isEmpty()) {
			p.texto("fina_12", "No tienes avisos.", x + 15, y + 58, VentanaPropia.SUAVE);
		}
		float fy = y + 40;
		for (Boton b : l) {
			this.fila(p, b, x + 8, fy, w - 16, AVISO, true);
			fy += AVISO + 6;
		}
	}
}
