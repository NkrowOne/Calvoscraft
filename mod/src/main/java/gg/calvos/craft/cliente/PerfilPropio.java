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
	private static final int ANCHO = 780, CABECERA = 104, DENTRO = 348, MARGEN = 16, AIRE = 8, TITULO = 24, LADO = 270, PIE = 40, PUERTA = 58, VOLVER = 32, JUNTOS = 7, FILA = 75, AVISO = 54, ARRIBA = 40;
	private static final int ROJO = 0xFFF0504C;
	private static final String NOTIFICACIONES = "notificaciones";
	/** Las dos últimas son las páginas que se abren desde Ciudad. */
	private static final String CIUDAD = "ciudad", TIENDAS = "tiendas", FUERA = "fuera";
	/** Lo que se ve la foto del fondo de una tarjeta, de 0 a 1. */
	private static final float FOTO = .88F;
	private static final Map<String, Tinte> TINTES = Map.of("hoy", Tinte.AZUL, "progreso", Tinte.BRONCE, "casa", Tinte.VERDE, "ciudad", Tinte.INDIGO, TIENDAS, Tinte.INDIGO, FUERA, Tinte.CAMPO, "amigos", Tinte.ROSA, "ajustes", Tinte.ACERO);
	/** Lo que se vio la última vez: al volver de otra ventana se abre igual. */
	private static String ultima = "hoy";
	private static boolean conAvisos, conNotificaciones;

	private final VentanaPropia ventana;
	private final Map<String, String> marcas;
	private String abierta;
	private boolean avisos;
	/** La página de Ajustes en la que se elige qué avisos salen. */
	private boolean notificaciones;
	private boolean leidos;
	private float ax, ay, aw, ah;
	private final long abierto = System.nanoTime();

	PerfilPropio(VentanaPropia ventana, Map<String, String> marcas) {
		this.ventana = ventana;
		this.marcas = marcas;
		String abre = marcas.get("abre");
		this.avisos = abre == null ? conAvisos : abre.equals("avisos");
		this.notificaciones = abre == null ? conNotificaciones : abre.equals(NOTIFICACIONES);
		this.abierta = abre == null ? ultima : this.avisos ? "hoy" : this.notificaciones ? "ajustes" : abre;
		this.recordar();
	}

	private void recordar() {
		ultima = this.abierta;
		conAvisos = this.avisos;
		conNotificaciones = this.notificaciones;
	}

	// ---- Lo que responde ----

	/** @return si ya está hecho: cambiar de pestaña y abrir los avisos no salen de la ventana */
	boolean pulsar(Boton b) {
		boolean hecho = this.cambiar(b);
		this.recordar();
		return hecho;
	}

	private boolean cambiar(Boton b) {
		String zona = zona(b);
		if (zona.equals("pestana")) {
			this.abierta = b.marcas.get("clave");
			this.avisos = this.notificaciones = false;
			return true;
		}
		if (NOTIFICACIONES.equals(b.marcas.get("abre"))) {
			this.abierta = "ajustes";
			this.avisos = false;
			this.notificaciones = true;
			return true;
		}
		if (b.marcas.containsKey("abre")) {
			this.abierta = b.marcas.get("abre");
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
		this.recordar();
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
		Tinte tinte = TINTES.getOrDefault(this.abierta, Tinte.AZUL);
		VentanaPropia.tintar(tinte);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CABECERA, null, 0, 0);
		p.imagenDe("escena/" + tinte.escena, x, y + 72 - 72 * w / 780F, w, Math.round(72 * w / 780F), 0xFFFFFFFF);
		// Una repisa oscura para las pestañas: así el paisaje no se mezcla con ellas.
		p.caja(x, y + 72, w, CABECERA - 72, 0, 0x66000000);
		VentanaPropia.bajoCabecera(p, x, y + CABECERA, w);
		this.cabecera(p, x, y, w, salida);
		if (this.notificaciones) {
			this.notificaciones(p, x + MARGEN, y + CABECERA + MARGEN, w - 2 * MARGEN);
		} else if (this.de(this.abierta).stream().anyMatch(b -> zona(b).equals("portada"))) {
			this.conFotos(p, x + MARGEN, y + CABECERA + MARGEN, w - 2 * MARGEN);
		} else if (this.abierta.equals(TIENDAS)) {
			this.tiendas(p, x + MARGEN, y + CABECERA + MARGEN, w - 2 * MARGEN);
		} else {
			this.cuerpo(p, x + MARGEN, y + CABECERA + MARGEN, w - 2 * MARGEN);
		}
		if (this.avisos) {
			this.avisos(p, x + w - MARGEN - 424, y + 58);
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
		float cx = x + MARGEN, der = x + w - MARGEN;
		if (salida != null) {
			// Como en las demás ventanas: la flecha, a la izquierda; el aspa, a la derecha.
			boolean vuelve = salida.marcas.containsKey("volver");
			float sx = vuelve ? cx - 2 : der - 32;
			this.cuadro(p, salida, sx, y + 20);
			p.icono(vuelve ? "flecha" : "cerrar", sx + 16, y + 36, 14, 0xFFFFFFFF);
			cx += vuelve ? 42 : 0;
			der -= vuelve ? 0 : 41;
		}
		p.caja(cx - 2, y + 11, 50, 50, 10, VentanaPropia.FILO);
		p.cara(VentanaPropia.piel(quien), true, cx, y + 13, 46, 8, VentanaPropia.FILO);
		float tx = cx + 59;
		p.texto("gruesa_18", p.recortar("gruesa_18", quien, 300), tx, y + 33, 0xFFFFFFFF);
		for (Boton b : this.zonas("rango")) {
			String t = VentanaPropia.plano(b.getMessage());
			float largo = p.mide("fina_12", t);
			this.poner(b, tx - 4, y + 37, largo + 128, 20, true);
			p.texto("fina_12", t, tx, y + 51, ARGB.srgbLerp(b.sobre, 0xFFFFFFFF, VentanaPropia.ORO));
			barra(p, tx + largo + 10, y + 43, 110, 8, hecho, 100);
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
			int cuantas = Math.max(0, Monedas.leer(VentanaPropia.plano(b.getMessage())));
			float ancho = Monedas.todo(cuantas, 26);
			this.poner(b, der - 6 - ancho, y + 14, ancho, 44, true);
			Monedas.pintar(p, cuantas, der - 6, y + 48 + b.hundido, 26, b.sobre);
		}
		List<Boton> pestanas = this.zonas("pestana");
		float cada = (w - 2 * MARGEN - 7 * (pestanas.size() - 1)) / Math.max(1, pestanas.size()), px = x + MARGEN;
		for (Boton b : pestanas) {
			boolean esta = b.marcas.get("clave").equals(this.abierta.equals(TIENDAS) || this.abierta.equals(FUERA) ? CIUDAD : this.abierta);
			this.poner(b, px, y + 70, cada, 34, !this.avisos); // Los avisos abiertos tapan dos pestañas y «Gestionar» cae encima de una.
			Tinte suyo = TINTES.getOrDefault(b.marcas.get("clave"), Tinte.AZUL);
			if (esta) {
				p.caja(px - 1.5F, y + 68, cada + 3, 38, 10, VentanaPropia.FILO);
				p.caja(px, y + 69.5F, cada, 26, 9, ARGB.srgbLerp(.5F, VentanaPropia.PANEL, VentanaPropia.CARTA2), VentanaPropia.PANEL, false);
				p.caja(px, y + 86, cada, 20, 0, VentanaPropia.PANEL);
				p.caja(px + 14, y + 70, cada - 28, 3, 1.5F, VentanaPropia.ORO);
			} else {
				p.caja(px, y + 73, cada, 28, 8, ARGB.srgbLerp(b.sobre * .3F, suyo.boton, 0xFFFFFFFF), ARGB.srgbLerp(b.sobre * .3F, suyo.boton2, 0xFFFFFFFF), false);
				p.borde(px, y + 73, cada, 28, 8, 1, ARGB.srgbLerp(b.sobre, ARGB.srgbLerp(.45F, suyo.boton, suyo.filo), 0xFFFFFFFF));
			}
			String n = VentanaPropia.plano(b.getMessage());
			p.texto("gruesa_13", n, px + (cada - p.mide("gruesa_13", n)) / 2, y + 92, esta ? VentanaPropia.ORO : 0xFFFFFFFF);
			cuantos(p, b, px + cada - 14, y + 87);
			px += cada + 7;
		}
	}

	private void cuadro(Pintor p, Boton b, float x, float y) {
		this.poner(b, x, y, 32, 32, true);
		float k = b.hundido;
		p.caja(x + k, y + k, 32 - 2 * k, 32 - 2 * k, 8, ARGB.srgbLerp(b.sobre, 0x90081024, 0xC8081024));
		p.borde(x + k, y + k, 32 - 2 * k, 32 - 2 * k, 8, 1, ARGB.srgbLerp(b.sobre, 0x38FFFFFF, 0xA0FFFFFF));
	}

	/** La bolita roja con cuántos hay, si hay alguno. */
	private static void cuantos(Pintor p, Boton b, float cx, float cy) {
		String n = b.marcas.get("cuantos");
		if (n != null) {
			bolita(p, n, cx, cy);
		}
	}

	/** La misma bolita, con una exclamación, si hay algo que espera al jugador ahí o más adelante. */
	static void avisa(Pintor p, Boton b, float cx, float cy) {
		if (b.marcas.containsKey("destaca")) {
			bolita(p, "!", cx, cy);
		}
	}

	static void bolita(Pintor p, String n, float cx, float cy) {
		float w = Math.max(17, p.mide("gruesa_10", n) + 9);
		p.caja(cx - w / 2, cy - 8.5F, w, 17, 8.5F, ROJO);
		p.texto("gruesa_10", n, cx - p.mide("gruesa_10", n) / 2F, cy + 3.5F, 0xFFFFFFFF);
	}

	private static void barra(Pintor p, float x, float y, float w, float h, int van, int de) {
		p.caja(x, y, w, h, h / 2, 0xFF060A18);
		p.borde(x, y, w, h, h / 2, 1, 0x30FFFFFF);
		if (van > 0) {
			float lleno = Math.max(h, w * Math.min(van, de) / Math.max(1, de));
			if (van >= de) {
				p.caja(x, y, lleno, h, h / 2, VentanaPropia.VERDE);
			} else {
				p.caja(x, y, lleno, h, h / 2, 0xFFF0A429, 0xFFFFDC7C, true);
			}
			p.caja(x + h / 2, y + 1.5F, Math.max(0, lleno - h), 1.5F, 0, 0x66FFFFFF);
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
				VentanaPropia.seccion(p, s.getKey(), sx, y + 13, sw);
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
		List<List<Map.Entry<String, List<Boton>>>> bandas = bandas(secciones);
		int titulos = (int) bandas.stream().filter(l -> !l.getFirst().getKey().isEmpty()).count(), todas = bandas.stream().mapToInt(PerfilPropio::filas).sum();
		// Todas las filas miden lo mismo, sean de la sección que sean.
		float cada = (alto - titulos * TITULO - MARGEN * (bandas.size() - 1) - AIRE * (todas - bandas.size())) / Math.max(1, todas);
		for (List<Map.Entry<String, List<Boton>>> banda : bandas) {
			int filas = filas(banda);
			float h = filas * cada + (filas - 1) * AIRE, baja = banda.getFirst().getKey().isEmpty() ? 0 : TITULO, px = x;
			int botones = banda.stream().mapToInt(s -> s.getValue().size()).sum();
			float ancho = (w - MARGEN * (banda.size() - 1) - AIRE * (botones - banda.size())) / botones;
			for (Map.Entry<String, List<Boton>> s : banda) {
				int n = s.getValue().size();
				float sw = banda.size() == 1 ? w : n * ancho + (n - 1) * AIRE;
				if (baja > 0) {
					VentanaPropia.seccion(p, s.getKey(), px, y + 13, sw);
				}
				this.rejilla(p, s.getValue(), banda.size() == 1 ? columnas(s.getValue()) : n, px, y + baja, sw, h);
				px += sw + MARGEN;
			}
			y += baja + h + MARGEN;
		}
	}

	/** Las secciones, de arriba abajo. Las de azulejos van juntas en la misma fila si caben. */
	private static List<List<Map.Entry<String, List<Boton>>>> bandas(Map<String, List<Boton>> secciones) {
		List<Map.Entry<String, List<Boton>>> juntas = secciones.entrySet().stream().filter(s -> zona(s.getValue().getFirst()).equals("azulejo")).toList();
		if (juntas.stream().mapToInt(s -> s.getValue().size()).sum() > JUNTOS) {
			return secciones.entrySet().stream().map(List::of).toList();
		}
		List<List<Map.Entry<String, List<Boton>>>> l = new ArrayList<>();
		for (Map.Entry<String, List<Boton>> s : secciones.entrySet()) {
			if (!juntas.contains(s)) {
				l.add(List.of(s));
			} else if (s.equals(juntas.getFirst())) {
				l.add(juntas);
			}
		}
		return l;
	}

	private static int filas(List<Map.Entry<String, List<Boton>>> banda) {
		return banda.size() > 1 ? 1 : filasDe(banda.getFirst().getValue());
	}

	// ---- Ciudad ----

	/** Las actividades de la ciudad, o lo que se hace fuera de ella: lo principal, grande; debajo, lo demás. Al pie, lo que lleva a otras páginas. */
	private void conFotos(Pintor p, float x, float y, float w) {
		List<Boton> todas = this.de(this.abierta), puertas = todas.stream().filter(b -> zona(b).equals("puerta")).toList();
		float arriba = this.titulo(p, todas, x, y, w), libre = DENTRO - arriba - AIRE - (puertas.isEmpty() ? 3 : PUERTA + AIRE + 4), grande = Math.round(libre * .58F);
		this.fotos(p, todas.stream().filter(b -> zona(b).equals("portada")).toList(), x, y + arriba, w, grande, true);
		this.fotos(p, todas.stream().filter(b -> zona(b).equals("estampa")).toList(), x, y + arriba + grande + AIRE, w, libre - grande, false);
		float cada = (w - AIRE * (puertas.size() - 1)) / Math.max(1, puertas.size());
		for (Boton b : puertas) {
			this.puerta(p, b, x, y + DENTRO - PUERTA, cada);
			x += cada + AIRE;
		}
	}

	/** El nombre de la primera sección y, si es una página que se abre desde otra, el botón que vuelve a ella. @return lo que ocupa de alto */
	private float titulo(Pintor p, List<Boton> todas, float x, float y, float w) {
		String seccion = todas.getFirst().marcas.getOrDefault("sec", "");
		for (Boton b : todas) {
			if (zona(b).equals("arriba")) {
				String t = VentanaPropia.plano(b.getMessage());
				float bw = p.mide("gruesa_13", t) + 44, bx = x + w - bw;
				this.poner(b, bx, y, bw, 28, !this.avisos);
				VentanaPropia.macizo(p, bx, y, bw, 28, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO, b.sobre, b.hundido);
				p.icono("anterior", bx + 16, y + 12.5F + 2 * b.hundido, 10, 0xFFFFFFFF);
				p.texto("gruesa_13", t, bx + 29, y + 17 + 2 * b.hundido, 0xFFFFFFFF);
				VentanaPropia.seccion(p, seccion, x, y + 18, w - bw - 12);
				return VOLVER;
			}
		}
		VentanaPropia.seccion(p, seccion, x, y + 13, w);
		return TITULO;
	}

	private void fotos(Pintor p, List<Boton> l, float x, float y, float w, float h, boolean grande) {
		float cada = (w - AIRE * (l.size() - 1)) / Math.max(1, l.size());
		for (Boton b : l) {
			this.portada(p, b, x, y, cada, h, grande);
			x += cada + AIRE;
		}
	}

	/** Una foto que llena la tarjeta, con su nombre abajo sobre lo oscuro. */
	private void portada(Pintor p, Boton b, float x, float y, float w, float h, boolean grande) {
		this.poner(b, x, y, w, h, !this.avisos);
		fondo(p, b, x, y, w, h);
		y += 2 * b.hundido;
		float alto = h - 5, base = y + h - 3, centro = base - (grande ? 31 : 25);
		Fotos.entera(p, b.marcas, x + 1, y + 1, w - 2, alto, b.marcas.containsKey("lejos") ? .4F : 1);
		float velo = Math.min(alto, grande ? 80 : 64);
		p.caja(x + 1, base - velo - 1, w - 2, velo, 9, 0x000B0E24, 0xE60B0E24, false);
		p.borde(x, y, w, h - 3, 10, b.sobre > .02F ? 1.5F : 1, ARGB.srgbLerp(b.sobre, 0x60FFFFFF, VentanaPropia.BARRA));
		int lado = grande ? 44 : 32;
		float tx = x + 10 + lado + (grande ? 11 : 8), cabe = x + w - 10 - tx;
		figura(p, b, x + 10 + lado / 2F, centro, lado, b.sobre);
		p.texto(grande ? "gruesa_18" : "gruesa_13", p.recortar(grande ? "gruesa_18" : "gruesa_13", VentanaPropia.plano(b.getMessage()), cabe), tx, centro - 1, blanco(b));
		if (b.ayuda != null) {
			String d = p.recortar("fina_12", b.ayuda, cabe);
			p.texto("fina_12", d, tx, centro + (grande ? 17 : 15), 0xFFD5DAF0);
			b.cortado = !d.equals(b.ayuda);
		}
		avisa(p, b, x + w - 16, y + 16);
	}

	private void puerta(Pintor p, Boton b, float x, float y, float w) {
		this.poner(b, x, y, w, PUERTA, !this.avisos);
		fondo(p, b, x, y, w, PUERTA);
		float baja = 2 * b.hundido, c = y + PUERTA / 2F - 1.5F + baja, der = x + w - 16, tx = x + 62;
		Fotos.lado(p, b.marcas, x + 1, y + 1 + baja, w - 2, PUERTA - 5 - baja, tx + largo(p, b), der - 10, FOTO + .12F * b.sobre);
		p.icono("siguiente", der, c, 12, ARGB.srgbLerp(b.sobre, VentanaPropia.BARRA, VentanaPropia.BLANCO));
		figura(p, b, x + 32, c, 40, b.sobre);
		p.texto("gruesa_15", VentanaPropia.plano(b.getMessage()), tx, c - 2, VentanaPropia.BLANCO);
		if (b.ayuda != null) {
			p.texto("fina_12", p.recortar("fina_12", b.ayuda, der - 20 - tx), tx, c + 15, VentanaPropia.SUAVE);
		}
		avisa(p, b, x + 52, c - 18);
	}

	/** Las tiendas y los lugares, en líneas cortas de tres en tres. Arriba, lo que vuelve a las actividades. */
	private void tiendas(Pintor p, float x, float y, float w) {
		List<Boton> todas = this.de(TIENDAS);
		Map<String, List<Boton>> secciones = new LinkedHashMap<>();
		for (Boton b : todas) {
			if (!zona(b).equals("arriba")) {
				secciones.computeIfAbsent(b.marcas.getOrDefault("sec", ""), s -> new ArrayList<>()).add(b);
			}
		}
		int filas = secciones.values().stream().mapToInt(l -> Math.ceilDiv(l.size(), 3)).sum();
		float cw = (w - 2 * AIRE) / 3, ch = (DENTRO - VOLVER - TITULO * (secciones.size() - 1) - MARGEN * (secciones.size() - 1) - AIRE * (filas - secciones.size())) / Math.max(1, filas);
		boolean primera = true;
		for (Map.Entry<String, List<Boton>> s : secciones.entrySet()) {
			if (primera) {
				y += this.titulo(p, todas, x, y, w);
				primera = false;
			} else {
				VentanaPropia.seccion(p, s.getKey(), x, y + 13, w);
				y += TITULO;
			}
			for (int i = 0; i < s.getValue().size(); i++) {
				this.linea(p, s.getValue().get(i), x + i % 3 * (cw + AIRE), y + i / 3 * (ch + AIRE), cw, ch);
			}
			y += Math.ceilDiv(s.getValue().size(), 3) * (ch + AIRE) - AIRE + MARGEN;
		}
	}

	private void linea(Pintor p, Boton b, float x, float y, float w, float h) {
		this.poner(b, x, y, w, h, !this.avisos);
		fondo(p, b, x, y, w, h);
		float c = y + h / 2 - 1.5F + 2 * b.hundido, tx = x + 64, cabe = w - 76;
		figura(p, b, x + 33, c, 42, b.sobre);
		p.texto("gruesa_15", p.recortar("gruesa_15", VentanaPropia.plano(b.getMessage()), cabe), tx, c - 2, blanco(b));
		if (b.ayuda != null) {
			String d = p.recortar("fina_12", b.ayuda, cabe);
			p.texto("fina_12", d, tx, c + 15, VentanaPropia.SUAVE);
			b.cortado = !d.equals(b.ayuda);
		}
	}

	private static int columnas(List<Boton> l) {
		return zona(l.getFirst()).equals("azulejo") ? l.size() > 15 ? 6 : l.size() == 5 || l.size() > 8 ? 5 : 4 : 3;
	}

	private static int filasDe(List<Boton> l) {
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
	private static void fondo(Pintor p, Boton b, float x, float y, float w, float h) {
		VentanaPropia.tarjeta(p, x, y, w, h, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.BARRA, b.sobre, b.hundido);
	}

	private static void figura(Pintor p, Boton b, float cx, float cy, int lado, float sobre) {
		float antes = p.alfa;
		p.alfa *= b.marcas.containsKey("lejos") ? .45F : 1;
		VentanaPropia.posada(p, b.marcas.get("figura"), cx, cy, lado, sobre);
		p.alfa = antes;
	}

	private static int blanco(Boton b) {
		return b.marcas.containsKey("lejos") ? VentanaPropia.SUAVE : VentanaPropia.BLANCO;
	}

	private void azulejo(Pintor p, Boton b, float x, float y, float w, float h) {
		this.poner(b, x, y, w, h, !this.avisos);
		fondo(p, b, x, y, w, h);
		y += 2 * b.hundido;
		boolean cabe = h >= 104;
		int lado = Math.round(Math.min(76, h - (cabe ? 58 : 36)));
		float todo = lado + (cabe ? 40 : 21), arriba = y + (h - todo) / 2, cx = x + w / 2;
		figura(p, b, cx, arriba + lado / 2F, lado, b.sobre);
		p.centrado("gruesa_13", VentanaPropia.plano(b.getMessage()), cx, arriba + lado + 15, w - 10, blanco(b));
		cuantos(p, b, cx + lado / 2F, arriba + 8);
		avisa(p, b, x + w - 16, y + 16);
		b.cortado = b.ayuda != null && !cabe;
		if (cabe && b.ayuda != null) {
			b.cortado = !p.centrado("fina_12", b.ayuda, cx, arriba + lado + 32, w - 10, VentanaPropia.SUAVE);
		}
	}

	private void ficha(Pintor p, List<Boton> juntos, float x, float y, float w, float h) {
		Boton b = juntos.getFirst();
		boolean conBotones = b.marcas.containsKey("pulsa"), cuenta = b.marcas.containsKey("cuenta");
		int lado = h >= 120 ? 60 : h >= 104 ? 50 : 36;
		float abajo = conBotones ? h >= 104 ? 40 : 38 : cuenta ? 34 : 0, arriba = y + (h - lado - abajo) / 2, medio = arriba + lado / 2F, tx = x + 14 + lado + 11, cabe = w - 14 - lado - 11 - 12;
		if (!conBotones) {
			this.poner(b, x, y, w, h, !this.avisos);
			fondo(p, b, x, y, w, h);
		} else {
			VentanaPropia.tarjeta(p, x, y, w, h, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.BARRA, 0, 0);
		}
		String grande = b.marcas.get("grande");
		if (grande != null) {
			cabe -= p.mide("gruesa_18", grande) + 8;
			p.texto("gruesa_18", grande, x + w - 14 - p.mide("gruesa_18", grande), medio + 7, 0xFFFFD66E);
		} else if (b.marcas.containsKey("puesto")) {
			cabe -= 44;
			interruptor(p, x + w - 51, medio - 11, b.marcas.get("puesto").equals("1"));
		}
		figura(p, b, x + 12 + lado / 2F, medio, lado, conBotones ? 0 : b.sobre);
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
		avisa(p, b, x + w - 16, y + 16);
		if (cuenta) {
			String[] n = b.marcas.get("cuenta").split("/");
			int van = Integer.parseInt(n[0]), de = Integer.parseInt(n[1]);
			barra(p, x + 14, py, w - 28, 7, van, de);
			p.texto("gruesa_13", van + " de " + de, x + 14, py + 23, van >= de ? VentanaPropia.VERDE : 0xFFFFD66E);
		}
	}

	static void interruptor(Pintor p, float x, float y, boolean si) {
		p.caja(x, y, 38, 22, 11, 0x60000000);
		p.caja(x + 1, y + 1, 36, 20, 10, si ? VentanaPropia.VERDE : VentanaPropia.HUNDIDA);
		p.caja(x + (si ? 19 : 3), y + 3, 16, 16, 8, 0xFFFFFFFF);
	}

	/** Arriba, lo de silenciarlas un rato; debajo, un interruptor por tipo, en dos columnas. */
	private void notificaciones(Pintor p, float x, float y, float w) {
		List<Boton> todas = this.de(NOTIFICACIONES);
		boolean calla = false;
		List<Boton> tipos = new ArrayList<>();
		for (Boton b : todas) {
			if (zona(b).equals("arriba")) {
				calla = "0".equals(b.marcas.get("puesto"));
				this.arriba(p, b, x, y, w, calla);
			} else if (zona(b).equals("interruptor")) {
				tipos.add(b);
			}
		}
		int filas = Math.max(1, Math.ceilDiv(tipos.size(), 2));
		float cw = (w - AIRE) / 2, ch = (DENTRO - ARRIBA - AIRE * filas) / filas;
		for (int i = 0; i < tipos.size(); i++) {
			Boton b = tipos.get(i);
			Boton antes = todas.get(todas.indexOf(b) - 1); // Como poco, el de silenciarlas todas.
			this.tipo(p, b, zona(antes).equals("dentro") ? antes : null, x + i % 2 * (cw + AIRE), y + ARRIBA + AIRE + i / 2 * (ch + AIRE), cw, ch, calla);
		}
	}

	private void arriba(Pintor p, Boton b, float x, float y, float w, boolean calla) {
		VentanaPropia.seccion(p, "Notificaciones", x, y + 25, 0);
		p.texto("fina_12", VentanaPropia.plano(b.getMessage()), x + p.mide("gruesa_15", "Notificaciones") + 24, y + 24, calla ? 0xFFFFD66E : VentanaPropia.SUAVE);
		float bw = p.mide("gruesa_13", b.marcas.get("pulsa")) + 32;
		this.poner(b, x + w - bw, y + 4, bw, 32, !this.avisos);
		if (calla) {
			VentanaPropia.dorado(p, x + w - bw, y + 4, bw, 32, b.sobre, b.hundido);
		} else {
			VentanaPropia.macizo(p, x + w - bw, y + 4, bw, 32, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO, b.sobre, b.hundido);
		}
		p.texto("gruesa_13", b.marcas.get("pulsa"), x + w - bw + 16, y + 23 + 2 * b.hundido, calla ? VentanaPropia.TINTA : 0xFFFFFFFF);
	}

	/** @param discord el que activa los mensajes privados de Ivy, o null */
	private void tipo(Pintor p, Boton b, Boton discord, float x, float y, float w, float h, boolean calla) {
		boolean si = b.marcas.get("puesto").equals("1"), sale = si && !calla;
		this.poner(b, x, y, w, h, !this.avisos);
		fondo(p, b, x, y, w, h);
		float c = y + h / 2 - 1.5F + 2 * b.hundido, der = x + w - 14, tx = x + h - 2;
		float antes = p.alfa;
		p.alfa *= sale ? 1 : .5F;
		VentanaPropia.posada(p, b.marcas.get("figura"), x + h / 2, c, Math.round(h - 20), b.sobre);
		interruptor(p, der - 38, c - 11, si);
		p.alfa = antes;
		der -= 50;
		if (discord != null) {
			boolean esta = discord.marcas.get("puesto").equals("1");
			this.poner(discord, der - 32, c - 16, 32, 32, !this.avisos);
			discord.cortado = true; // Solo lleva el dibujo: al pasar el ratón dice qué es.
			// El logo de Discord ya es azul: encendido va sobre blanco y apagado, sobre lo oscuro.
			VentanaPropia.macizo(p, der - 32, c - 16, 32, 32, esta ? 0xFFFFFFFF : VentanaPropia.HUNDIDA, esta ? 0xFFDDE3FF : VentanaPropia.HUNDIDA, esta ? 0xFFFFFFFF : VentanaPropia.FILO, discord.sobre, discord.hundido);
			p.imagen("discord", der - 26, c - 9 + 2 * discord.hundido, 20, 15, esta ? 0xFFFFFFFF : 0x70FFFFFF);
			der -= 42;
		}
		float cabe = der - tx;
		p.texto("gruesa_15", p.recortar("gruesa_15", VentanaPropia.plano(b.getMessage()), cabe), tx, c - 2, sale ? VentanaPropia.BLANCO : VentanaPropia.SUAVE);
		if (b.ayuda != null) {
			String d = p.recortar("fina_12", b.ayuda, cabe);
			p.texto("fina_12", d, tx, c + 15, si ? VentanaPropia.SUAVE : 0xFFFFD66E);
			b.cortado = !d.equals(b.ayuda);
		}
	}

	/** Lo que ocupan a lo ancho su nombre y su explicación. */
	private static float largo(Pintor p, Boton b) {
		return Math.max(p.mide("gruesa_15", VentanaPropia.plano(b.getMessage())), b.ayuda == null ? 0 : p.mide("fina_12", b.ayuda));
	}

	/** Un botón dentro de una fila o de una ficha. @param hueco más apagado: el que acompaña */
	private static void pastilla(Pintor p, Boton b, float x, float y, float w, float h, boolean hueco) {
		boolean oro = b.marcas.containsKey("destaca"), lejos = b.marcas.containsKey("lejos");
		if (oro) {
			VentanaPropia.dorado(p, x, y, w, h, b.sobre, b.hundido);
		} else if (lejos) {
			p.caja(x, y, w, h - 3, 8, VentanaPropia.HUNDIDA);
		} else if (hueco) {
			VentanaPropia.macizo(p, x, y, w, h, VentanaPropia.CARTA2, VentanaPropia.CARTA, VentanaPropia.OTRO, b.sobre, b.hundido);
		} else {
			VentanaPropia.macizo(p, x, y, w, h, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO, b.sobre, b.hundido);
		}
		y += 2 * b.hundido - 1.5F;
		String t = p.recortar("gruesa_13", b.marcas.getOrDefault("pulsa", ""), w - 8);
		p.texto("gruesa_13", t, x + (w - p.mide("gruesa_13", t)) / 2, y + h / 2 + 4.5F, lejos ? VentanaPropia.APAGADO : oro ? VentanaPropia.TINTA : 0xFFFFFFFF);
	}

	private void fila(Pintor p, Boton b, float x, float y, float w, float h, boolean responde) {
		this.poner(b, x, y, w, h, responde);
		if (b.marcas.containsKey("destaca")) {
			VentanaPropia.tarjeta(p, x, y, w, h, VentanaPropia.CARTA2, VentanaPropia.OTRO, VentanaPropia.ORO, .35F + .65F * b.sobre, b.hundido);
		} else {
			fondo(p, b, x, y, w, h);
		}
		float c = y + h / 2, der = x + w - 13, tx = x + h;
		String derecha = b.marcas.containsKey("pulsa") ? b.marcas.get("pulsa") : null;
		boolean foto = Fotos.lado(p, b.marcas, x + 1, y + 1 + 2 * b.hundido, w - 2, h - 5 - 2 * b.hundido, tx + largo(p, b), derecha != null ? der - p.mide("gruesa_13", derecha) - 28 : b.marcas.containsKey("cuenta") ? der - 86 : der, FOTO + .12F * b.sobre);
		if (foto && derecha == null && b.marcas.containsKey("cuenta")) {
			// La cifra y su barra van encima de la foto: ahí se oscurece para que se lean.
			p.caja(der - 130, y + 1 + 2 * b.hundido, x + w - 1 - der + 130, h - 5 - 2 * b.hundido, 9, 0x000B1428, 0xD00B1428, true);
		}
		String cara = b.marcas.get("cara"), estado = b.marcas.get("puesto");
		if (cara != null) {
			p.cara(VentanaPropia.piel(cara), true, x + (h - 38) / 2, c - 19, 38, 7, ARGB.srgbLerp(.3F + .7F * b.sobre, VentanaPropia.CARTA, VentanaPropia.CARTA2));
		} else {
			figura(p, b, x + h / 2, c, Math.round(h - 18), b.sobre);
		}
		avisa(p, b, x + 15, y + 14 + 2 * b.hundido);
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
		p.texto("gruesa_15", p.recortar("gruesa_15", VentanaPropia.plano(b.getMessage()), cabe), tx, c - 2, VentanaPropia.BLANCO);
		if (estado != null) {
			p.caja(tx, c + 7, 7, 7, 3.5F, estado.equals("1") ? VentanaPropia.VERDE : VentanaPropia.APAGADO);
			tx += 13;
			cabe -= 13;
		}
		if (b.ayuda != null) {
			String todo = this.alDia(b), d = p.recortar("fina_12", todo, cabe);
			p.texto("fina_12", d, tx, c + 15, VentanaPropia.SUAVE);
			b.cortado = !d.equals(todo);
		}
	}

	/** Su explicación, con los segundos que quedan de verdad: el servidor solo los dice al abrir la ventana. */
	private String alDia(Boton b) {
		String queda = b.marcas.get("queda");
		if (queda == null) {
			return b.ayuda;
		}
		long faltan = Integer.parseInt(queda) - (System.nanoTime() - this.abierto) / 1_000_000_000;
		return b.ayuda.replace(queda + " s", Math.max(0, faltan) + " s");
	}

	private void pie(Pintor p, Boton b, float x, float y, float w) {
		this.poner(b, x, y, w, PIE, !this.avisos);
		VentanaPropia.macizo(p, x, y, w, PIE, VentanaPropia.CARTA2, VentanaPropia.CARTA, VentanaPropia.OTRO, b.sobre, b.hundido);
		y += 2 * b.hundido - 1.5F;
		if (b.marcas.get("figura").equals("discord")) {
			p.imagen("discord", x + 14, y + 11, 24, 18, 0xFFFFFFFF);
		} else {
			p.figura(b.marcas.get("figura"), x + 10, y + 4, 32);
		}
		int van = p.texto("gruesa_13", VentanaPropia.plano(b.getMessage()), x + 50, y + 24.5F, VentanaPropia.BLANCO);
		if (b.ayuda != null) {
			p.texto("fina_12", p.recortar("fina_12", b.ayuda, w - van - 90), x + 60 + van, y + 24.5F, VentanaPropia.SUAVE);
		}
		p.icono("siguiente", x + w - 16, y + PIE / 2F, 10, ARGB.srgbLerp(b.sobre, VentanaPropia.BARRA, VentanaPropia.BLANCO));
	}

	/** Los que ha guardado la campana, debajo de ella. */
	private void avisos(Pintor p, float x, float y) {
		this.leer();
		List<Boton> l = this.de("avisos");
		float w = 424, h = 40 + (l.isEmpty() ? 44 : l.size() * (AVISO + 6) + 6);
		this.ax = x;
		this.ay = y;
		this.aw = w;
		this.ah = h;
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.seccion(p, "Avisos", x + 14, y + 26, 0);
		for (Boton b : this.zonas("gestionar")) {
			String t = VentanaPropia.plano(b.getMessage());
			float bw = p.mide("gruesa_13", t) + 22;
			this.poner(b, x + w - 8 - bw, y + 8, bw, 26, true);
			VentanaPropia.macizo(p, x + w - 8 - bw, y + 8, bw, 26, VentanaPropia.CARTA2, VentanaPropia.CARTA, VentanaPropia.OTRO, b.sobre, b.hundido);
			p.texto("gruesa_13", t, x + w + 3 - bw, y + 24 + 2 * b.hundido, 0xFFFFFFFF);
		}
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
