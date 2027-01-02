package gg.calvos.craft.cliente;

import com.mojang.math.Transformation;
import gg.calvos.craft.cliente.VentanaPropia.Boton;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Vector3f;

/**
 * La Calvomática (juego/MenuCalvomatica.java). A la izquierda, la máquina de la plaza y, delante, los premios de la cápsula elegida, que van saliendo uno tras otro; debajo, el que se mira y los botones de tirar.
 * A la derecha, las tres cápsulas, lo que falta para el ultrarraro seguro y todos los premios. Señalar uno lo enseña, y con un clic se queda.
 */
final class CalvomaticaPropia extends MenuPropio {
	private static final float FICHA = 138, CAPSULA = 62, SEGURO = 28, PIE = 30, ENTRE = 5, TITULO = 23;
	private static final int COLUMNAS = 10;
	/** De qué color es cada cápsula, y su modelo. */
	private static final int[] COLORES = {0xFFE0473F, 0xFF3C8DE2, 0xFF9C5FD8};
	private static final String[] MODELOS = {"rojo", "azul", "morado"};
	/** Cada cuánto sale un premio, lo que tarda en caer la cápsula y en abrirse, en milisegundos. */
	private static final int TURNO = 3000, CAE = 420, ABRE = 320;
	/** Lo que mide la máquina, en bloques de su modelo: 16 puntos, uno (herramientas/calvomatica.py). */
	private static final float ALTA = 5.1F, BASE = -1.5F;
	private static final int GRATIS = 0xFFE3CFFF;

	/** Lo bajado en la lista. Cada vez que el servidor contesta la ventana es otra. */
	private static float bajado;
	private static String deCual;

	private final String[] niveles, vales, pesos;
	private final int[] tintes;
	private final int capsula;
	private final Figura base = new Figura(objeto("calvomatica/base")), tapa = puesta("tapa", 2), cristal = puesta("cristal", 21 / 16F);
	private final Figura[] bolas = Arrays.stream(MODELOS).map(m -> new Figura(objeto("calvomatica/capsula_" + m))).toArray(Figura[]::new);
	private final Parrafo que = new Parrafo();
	private List<Boton> capsulas, premios;
	private Boton tirar, varias, coleccion, ayuda;
	/** El que está sobre la tarima, desde cuándo, y si ha salido solo. */
	private Boton sale;
	private long desde;
	private boolean solo;
	private int turno;
	private float sobra;
	private float[] sitio = new float[4];

	CalvomaticaPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.capsula = Integer.parseInt(marcas.get("capsula"));
		this.niveles = marcas.get("niveles").split("/");
		this.pesos = marcas.get("pesos").split("/");
		this.vales = marcas.get("vales").split("/");
		this.tintes = Arrays.stream(marcas.get("tintes").split("/")).mapToInt(t -> ARGB.opaque(Integer.parseInt(t))).toArray();
		if (!this.sigue || !Objects.equals(deCual, marcas.get("capsula"))) {
			deCual = marcas.get("capsula");
			bajado = 0;
		}
	}

	/** Una de las piezas de la máquina, a esa altura sobre la de abajo. */
	private static Figura puesta(String pieza, float sube) {
		return new Figura(objeto("calvomatica/" + pieza), ItemDisplayContext.NONE, new Transformation(new Vector3f(0, sube, 0), null, null, null));
	}

	private void preparar() {
		if (this.tirar != null) {
			return;
		}
		this.capsulas = this.piezas().stream().filter(b -> b.marcas.containsKey("capsula")).toList();
		this.premios = this.piezas().stream().filter(b -> b.marcas.containsKey("nivel")).toList();
		this.tirar = this.nuevo("Tirar", () -> this.tocar("tirar", 0));
		this.varias = this.nuevo("Tirar varias veces", () -> this.tocar("varias", 0));
		this.coleccion = this.nuevo("Mi colección", () -> this.tocar("coleccion", 0));
		this.ayuda = this.nuevo("Cómo funciona", () -> this.tocar("ayuda", 0));
		this.sale = this.premios.getFirst();
		this.desde = Util.getMillis();
		this.solo = true;
	}

	@Override
	boolean es(Boton b) {
		return b == this.elegida || b.marcas.containsKey("capsula") && Integer.parseInt(b.marcas.get("capsula")) == this.capsula;
	}

	@Override
	boolean alPulsar(Boton b) {
		if (!b.marcas.containsKey("capsula")) {
			this.elegida = b == this.elegida ? null : b;
		} else if (!this.es(b)) {
			this.tocar(b.marcas.get("pieza"), 0);
		}
		return true;
	}

	@Override
	boolean rueda(float cuanto) {
		bajado = Mth.clamp(bajado - 44 * Math.signum(cuanto), 0, this.sobra);
		return this.sobra > 0;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .40F), 306, 360);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(Tinte.AZUL);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, null, 0, 0);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		Boton lleva = this.capsulas.get(this.capsula);
		this.cabecera(p, "calvomatica", "Calvomática", nombre(lleva) + ": " + lleva.ayuda.toLowerCase(java.util.Locale.ROOT), x, y, w, salida);
		this.girar();
		this.elegir();
		this.maquina(p, x + M, arriba, izq, alto - FICHA - 10);
		this.ficha(p, x + M, arriba + alto - FICHA, izq, FICHA);
		float an = (dw - 16) / 3;
		for (Boton b : this.capsulas) {
			this.capsula(p, b, dx + Integer.parseInt(b.marcas.get("capsula")) * (an + 8), arriba, an);
		}
		this.seguro(p, dx, arriba + CAPSULA + 9, dw);
		float ly = arriba + CAPSULA + SEGURO + 17;
		this.lista(p, dx, ly, dw, arriba + alto - PIE - 9 - ly);
		float medio = (dw - 8) / 2;
		this.macizo(p, this.coleccion, Color.OTRO, "Mi colección", dx, arriba + alto - PIE, medio, PIE);
		this.macizo(p, this.ayuda, Color.OTRO, "Cómo funciona", dx + medio + 8, arriba + alto - PIE, medio, PIE);
		return new float[] {x, y, w, h};
	}

	private int nivel(Boton b) {
		return Integer.parseInt(b.marcas.get("nivel"));
	}

	// ---- La máquina ----

	/** El premio que se enseña: el que se señala, el que se ha dejado puesto o, si no, uno tras otro. */
	private void elegir() {
		long ahora = Util.getMillis();
		Boton senala = this.senalada(this.premios), fijo = senala == null ? this.elegida : senala;
		if (fijo != null) {
			if (fijo != this.sale) {
				this.sale = fijo;
				this.desde = ahora;
				this.solo = false;
			}
		} else if (ahora - this.desde > TURNO) {
			// Salteados, para que se mezclen los niveles.
			int n = this.premios.size(), paso = n % 7 == 0 ? 5 : 7;
			this.turno = (this.turno + paso) % n;
			this.sale = this.premios.get(this.turno);
			this.desde = ahora;
			this.solo = true;
		}
	}

	private void maquina(Pintor p, float x, float y, float w, float h) {
		int color = this.tintes[this.nivel(this.sale)], luz = this.luz(color);
		this.escena = new float[] {x, y, w, h};
		float ancha = Math.min(w * .44F / TARIMA, h / 3.4F), px = x + w - TARIMA * ancha / 2 - 8, th = TARIMA * ancha * 146 / 512, pies = y + h - th * .72F - 20;
		fondo(p, "feria", .62F, x, y, w, h, px, y + h * .62F, pies, ancha, luz);
		// La máquina, tal como está en la plaza, vuelta un poco hacia el premio.
		float bloque = (h - 14) / ALTA, mx = x + w * .295F, suelo = y + h - 12 - .55F * bloque, vuelta = 180 - 16;
		sombra(p, mx, suelo + .25F * bloque, 3.8F * bloque);
		for (Figura f : List.of(this.base, this.cristal, this.tapa)) {
			this.pieza(p, f, x, y, w, h, mx, suelo, BASE, bloque, AurasPropias.CABECEO, vuelta);
		}
		this.bombillas(p, mx, suelo, bloque, vuelta);
		podio(p, px, pies, ancha, luz);
		this.premio(p, x, y, w, h, px, pies, ancha, pies - y - 16, color);
		if (this.elegida == null && Math.abs(giro) < 1) {
			p.texto("fina_10", "Arrastra para girar", x + w - 10 - p.mide("fina_10", "Arrastra para girar"), y + h - 8, 0x90FFFFFF);
		}
		enmarcar(p, x, y, w, h, luz);
	}

	/** Las del cuello: se encienden por turnos, dando la vuelta. */
	private void bombillas(Pintor p, float medio, float suelo, float bloque, float vuelta) {
		float t = Util.getMillis() % 3_600_000 / 1000F;
		for (int k = 0; k < 24; k++) {
			float a = Mth.TWO_PI * (k + .5F) / 24, r = 17.9F / 16;
			float[] q = cae(r * Mth.sin(a), (27.7F - 24) / 16, r * Mth.cos(a), medio, suelo, BASE, bloque, AurasPropias.CABECEO, vuelta);
			if (q[2] > -.25F) {
				continue;
			}
			float luce = (float) Math.pow(.5F + .5F * Mth.cos((k - 5 * t) * Mth.PI / 2), 2), mide = .085F * bloque;
			p.caja(q[0] - 2.4F * mide, q[1] - 2.4F * mide, 4.8F * mide, 4.8F * mide, 2.4F * mide, ARGB.color(Math.round(70 * luce), 0xFFFFC850));
			p.caja(q[0] - mide, q[1] - mide, 2 * mide, 2 * mide, mide, ARGB.color(Math.round(60 + 195 * luce), 0xFFFFF6D8));
		}
	}

	/** El premio sobre su tarima. Los que salen solos vienen en su cápsula, que cae y se abre. */
	private void premio(Pintor p, float x, float y, float w, float h, float medio, float pies, float ancha, float cabe, int color) {
		float lado = Math.min(medio - x, x + w - medio), ya = Util.getMillis() - this.desde - (this.solo ? CAE : 0);
		if (ya < 0) {
			float va = 1 + ya / CAE, cae = va * va, mide = ancha * 1.15F;
			sombra(p, medio, pies, mide * .9F * va);
			this.pieza(p, this.bolas[this.capsula], x, y, w, h, medio, pies - (1 - cae) * (cabe - .4F * mide), -3 / 16F, mide / (6 / 16F) * .62F, AurasPropias.CABECEO, 200 * va);
			return;
		}
		float va = Mth.clamp(ya / ABRE, 0, 1), vuelve = va - 1, crece = 1 + 2.2F * vuelve * vuelve * vuelve + 1.2F * vuelve * vuelve; // Se pasa un poco y vuelve.
		float centro = pies - cabe * .36F, brilla = Mth.clamp(1 - ya / 700, 0, 1);
		int halo = Math.round(cabe * (1.5F + .5F * brilla));
		p.imagenDe("escena/brillo", medio - halo / 2F, centro - halo / 2F, halo, halo, ARGB.color(Math.round(110 + 145 * brilla), color));
		LocalPlayer yo = Minecraft.getInstance().player;
		Map<String, String> m = this.sale.marcas;
		if (yo != null && (m.containsKey("gorro") || m.containsKey("aura"))) {
			// Lo que se lleva puesto, en el propio jugador.
			float bloque = cabe * crece / 2.55F, vuelta = this.vuelta();
			Escenario.Aura aura = m.containsKey("aura") ? Escenario.Aura.de(m.get("aura")) : null;
			sombra(p, medio, pies, bloque);
			if (aura != null) {
				Escenario.aura(p, aura, medio, pies, bloque, vuelta * Mth.DEG_TO_RAD, false);
			}
			this.personaje(p, con(yo, m.get("gorro")), medio - lado, y, 2 * lado, h, medio, pies, bloque, AurasPropias.CABECEO, vuelta, true);
			if (aura != null) {
				Escenario.aura(p, aura, medio, pies, bloque, vuelta * Mth.DEG_TO_RAD, true);
			}
		} else {
			this.posar(p, this.sale, List.of(), medio - lado, y, 2 * lado, h, medio, pies, ancha * 1.35F * crece, cabe * .78F * crece);
		}
		if (ya < 620) { // Los papelillos de la cápsula.
			float vuela = ya / 620F;
			for (int k = 0; k < 16; k++) {
				float a = k * 2.399F, lejos = cabe * (.16F + .36F * (1 - (1 - vuela) * (1 - vuela))) * (.7F + .3F * (k * 37 % 10) / 10F), mide = 1.5F + k % 3 * .6F;
				p.caja(medio + lejos * Mth.cos(a) - mide, centro + lejos * .8F * Mth.sin(a) + 26 * vuela * vuela - mide, 2 * mide, 2 * mide, .6F, ARGB.color(Math.round(255 * (1 - vuela)), k % 3 == 0 ? 0xFFFFFFFF : k % 3 == 1 ? color : COLORES[this.capsula]));
			}
		}
	}

	private void ficha(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		Boton b = this.sale;
		int n = this.nivel(b), color = this.tintes[n];
		float tx = x + 14, an = w - 28;
		this.grande(p, nombre(b), tx, y + 26, an);
		p.texto("gruesa_10", this.niveles[n], tx, y + 42, color);
		float sigue = tx + p.mide("gruesa_10", this.niveles[n]) + 5;
		p.desde("fina_12", "· sale en el " + b.marcas.get("cada") + " de las tiradas", sigue, y + 42.5F, x + w - 14 - sigue, VentanaPropia.ACOMPANA);
		boolean tuyo = b.marcas.containsKey("tuyo");
		this.que.pintar(p, Objects.requireNonNullElse(b.ayuda, ""), tx, y + 47, an, tuyo ? 1 : 2, false, VentanaPropia.BLANCO);
		if (tuyo) {
			int da = Integer.parseInt(this.vales[n]);
			hecho(p, tx + 7.5F, y + 74, 15);
			p.desde("fina_12", "Ya lo tienes. Repetido, son " + da + (da == 1 ? " vale" : " vales"), tx + 21, y + 78, an - 21, VentanaPropia.VERDE);
		}
		boolean dos = this.hay("a1");
		float bw = dos ? (w - 24 - 7) * .53F : w - 24;
		this.accion(p, this.tirar, this.marcas.get("a0"), x + 12, y + h - 50, bw, 38);
		if (dos) {
			this.accion(p, this.varias, this.marcas.get("a1"), x + 12 + bw + 7, y + h - 50, w - 24 - 7 - bw, 38);
		}
	}

	// ---- Las cápsulas ----

	private void capsula(Pintor p, Boton b, float x, float y, float w) {
		int n = Integer.parseInt(b.marcas.get("capsula")), color = COLORES[n];
		float h = CAPSULA, e = this.destaca(b), s = b.sobre;
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		x -= 2 * e;
		y -= 1.5F * e - 1.5F * b.hundido;
		w += 4 * e;
		h += 3 * e;
		carta(p, x, y, w, h, 10, color, ARGB.srgbLerp(.14F + .16F * s, VentanaPropia.CARTA, color), ARGB.srgbLerp(.07F + .12F * s, VentanaPropia.HUNDIDA, color), ARGB.srgbLerp(s, ARGB.srgbLerp(.35F, VentanaPropia.FILO, color), 0xFFFFFFFF), e);
		float lado = h - 12, cx = x + 8 + lado / 2, t = Util.getMillis() % 3_600_000 / 1000F, bota = e * Math.abs(Mth.sin(t * 2.6F)) * 3.5F;
		p.velo(cx - lado * .46F, y + h - 19, lado * .92F, 13, 0x90000000);
		this.pieza(p, this.bolas[n], x + 2, y + 2, lado + 14, h - 4, cx, y + h / 2 - bota, 0, lado / (6 / 16F) * (.80F + .05F * s), 14, 24 + 30 * Mth.sin(t * .9F + n) * Math.max(e, s));
		float tx = x + lado + 16, an = x + w - 8 - tx;
		p.desde("gruesa_13", b.marcas.get("corto"), tx, y + 25, an, VentanaPropia.BLANCO);
		if (b.marcas.containsKey("gratis")) {
			int g = Integer.parseInt(b.marcas.get("gratis"));
			p.desde("gruesa_10", Texto.numero(g) + (g == 1 ? " tirada gratis" : " tiradas gratis"), tx, y + 44, an, GRATIS);
		} else {
			int cuesta = Integer.parseInt(b.marcas.get("cuesta"));
			p.desde("gruesa_13", "¤" + Texto.numero(cuesta), tx, y + 45, an, cuesta > this.cuanto("monedas") ? 0xFFFF938A : VentanaPropia.ORO);
		}
	}

	/** Lo que falta para que el ultrarraro sea seguro. */
	private void seguro(Pintor p, float x, float y, float w) {
		VentanaPropia.hueco(p, x, y, w, SEGURO);
		int quedan = this.cuanto("quedan"), de = this.cuanto("de");
		boolean ya = quedan <= 1;
		String t = ya ? "¡Ultrarraro en la próxima tirada!" : "Ultrarraro seguro en " + quedan + " tiradas";
		float an = p.mide("gruesa_10", t);
		p.texto("gruesa_10", t, x + 12, y + SEGURO / 2 + 3.5F, ya ? ARGB.srgbLerp(.5F + .5F * Mth.sin(Util.getMillis() / 260F), VentanaPropia.ORO, 0xFFFFFFFF) : VentanaPropia.ORO);
		barra(p, x + an + 24, y + SEGURO / 2 - 4, w - an - 36, 8, (de - quedan) / (float) Math.max(1, de - 1), VentanaPropia.ORO);
	}

	// ---- Los premios ----

	private void lista(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		float ax = x + 9, libre = w - 18, lado = (float) Math.floor((libre - (COLUMNAS - 1) * ENTRE) / COLUMNAS);
		ax += (libre - COLUMNAS * (lado + ENTRE) + ENTRE) / 2;
		List<List<Boton>> grupos = new ArrayList<>();
		float todo = 4;
		for (int n = this.niveles.length - 1; n >= 0; n--) {
			int cual = n;
			List<Boton> l = this.premios.stream().filter(b -> this.nivel(b) == cual).toList();
			grupos.add(l);
			todo += l.isEmpty() ? 0 : TITULO + Math.ceilDiv(l.size(), COLUMNAS) * (lado + ENTRE) + 3;
		}
		this.sobra = Math.max(0, todo - h + 4);
		bajado = Mth.clamp(bajado, 0, this.sobra);
		this.sitio = new float[] {x, y, w, h};
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		float ly = y + 2 - bajado;
		for (List<Boton> l : grupos) {
			if (l.isEmpty()) {
				continue;
			}
			int n = this.nivel(l.getFirst()), color = this.tintes[n];
			if (ly + TITULO > y && ly < y + h) {
				String nombre = this.niveles[n], peso = this.pesos[n] + " %";
				p.caja(ax, ly + 7, 3, 11, 1.5F, color);
				p.texto("gruesa_10", nombre, ax + 9, ly + 16, color);
				float a = ax + 9 + p.mide("gruesa_10", nombre) + 9, z = ax + COLUMNAS * (lado + ENTRE) - ENTRE - p.mide("gruesa_10", peso);
				p.caja(a, ly + 12, z - a - 8, 1, 0, ARGB.color(70, color), ARGB.color(0, color), true);
				p.texto("gruesa_10", peso, z, ly + 16, VentanaPropia.ACOMPANA);
			}
			ly += TITULO;
			for (int pasada = 0; pasada < 2; pasada++) { // El elegido sale por delante de los demás.
				for (int k = 0; k < l.size(); k++) {
					Boton b = l.get(k);
					float by = ly + k / COLUMNAS * (lado + ENTRE);
					if (b == this.elegida == (pasada == 1) && by + lado > y && by < y + h) {
						this.celda(p, b, ax + k % COLUMNAS * (lado + ENTRE), by, lado, color, y, y + h);
					}
				}
			}
			ly += Math.ceilDiv(l.size(), COLUMNAS) * (lado + ENTRE) + 3;
		}
		p.sinRecortar();
		if (this.sobra > 0) {
			float mide = Math.max(24, (h - 12) * h / (h + this.sobra));
			p.caja(x + w - 6, y + 6, 3, h - 12, 1.5F, 0x40060A1C);
			p.caja(x + w - 6, y + 6 + (h - 12 - mide) * bajado / this.sobra, 3, mide, 1.5F, VentanaPropia.FILO);
		}
	}

	private void celda(Pintor p, Boton b, float x, float y, float lado, int color, float techo, float suelo) {
		float a = Math.max(y, techo), z = Math.min(y + lado, suelo), e = this.destaca(b), s = b.sobre;
		if (z - a > 4) {
			b.visible = true;
			this.ventana.colocar(b, x, a, lado, z - a);
		}
		// El que está sobre la tarima, también aquí: así se ve cuál es.
		float late = b == this.sale && e < .5F ? .55F + .25F * Mth.sin(Util.getMillis() / 300F) : 0;
		x -= 2 * e;
		y -= 2 * e - 1.5F * b.hundido;
		lado += 4 * e;
		carta(p, x, y, lado, lado, 7, color, ARGB.srgbLerp(.12F + .18F * s + .16F * late, VentanaPropia.CARTA, color), ARGB.srgbLerp(.16F + .16F * s + .16F * late, VentanaPropia.HUNDIDA, color), ARGB.srgbLerp(Math.max(s, late), ARGB.srgbLerp(.40F, VentanaPropia.HUNDIDA, color), 0xFFFFFFFF), e);
		if (b.marcas.containsKey("aura")) {
			p.imagenDe("aura/" + b.marcas.get("aura"), x + lado * .12F, y + lado * .12F, Math.round(lado * .76F), 0xFFFFFFFF);
		} else {
			objeto(p, this.objeto(b), x, y, lado);
		}
		if (b.marcas.containsKey("tuyo")) {
			hecho(p, x + lado - 6, y + 6, 15);
		}
	}
}
