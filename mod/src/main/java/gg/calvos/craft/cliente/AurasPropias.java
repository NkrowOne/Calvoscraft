package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Las auras: a la izquierda, el propio jugador de cuerpo entero con el aura que se mira, en movimiento, y a la derecha las dieciocho y lo que se puede hacer con la elegida (juego/VentanaAuras.java).
 * La que se señala se ve puesta antes de elegirla, también las que aún no se tienen. El personaje gira al arrastrarlo.
 */
final class AurasPropias {
	private static final int ANCHO = 880, ALTO = 500, CAB = 54, M = 14, AIRE = 7;
	/** Los bloques que se ven a lo alto y a lo ancho, los que mide la tarima y desde cuántos grados por encima se mira. */
	private static final float ALTOS = 3.3F, ANCHOS = 3, TARIMA = 2.3F, CABECEO = 11.5F;
	/** Lo que tarda en pasar de una a otra, en milisegundos. */
	private static final float CAMBIA = 220;
	/** Hacia dónde está vuelto, en grados. Se conserva al ponérsela o comprarla, que abre la ventana otra vez. */
	private static float giro, impulso;
	private static long ultima;

	private final VentanaPropia ventana;
	private final Map<String, String> marcas;
	private Boton elegida;
	/** El aura que se ve, la de antes y desde cuándo. */
	private Escenario.Aura puesta, anterior;
	private long desde;
	/** Ya ha hecho un clic en comprar. */
	private boolean seguro, cogido;
	private float[] escena = {0, 0, 0, 0};

	AurasPropias(VentanaPropia ventana, Map<String, String> marcas) {
		this.ventana = ventana;
		this.marcas = marcas;
	}

	private List<Boton> auras() {
		return this.ventana.botones().stream().filter(b -> b.marcas.containsKey("aura")).toList();
	}

	private static boolean en(Boton b, String estado) {
		return b.marcas.get("estado").equals(estado);
	}

	private static int color(Boton b) {
		return 0xFF000000 | Integer.parseInt(b.marcas.get("color"));
	}

	// ---- Lo que se pulsa ----

	boolean pulsar(Boton b) {
		if (b.marcas.containsKey("aura")) {
			if (b != this.elegida) {
				this.elegida = b;
				this.seguro = false;
				return true;
			}
		} else if (!b.marcas.containsKey("hacer")) {
			return false;
		}
		// El botón grande, u otro clic en la elegida.
		if (this.elegida.marcas.containsKey("confirma") && !this.elegida.marcas.containsKey("falta") && !this.seguro) {
			this.seguro = true;
		} else {
			this.elegida.elegir();
		}
		return true;
	}

	boolean coger(float x, float y) {
		float[] q = this.escena;
		this.cogido = x >= q[0] && x < q[0] + q[2] && y >= q[1] && y < q[1] + q[3];
		return this.cogido;
	}

	boolean arrastrar(float cuanto) {
		if (this.cogido) {
			giro += cuanto * .9F;
			impulso = cuanto * .9F;
		}
		return this.cogido;
	}

	void soltar() {
		this.cogido = false;
	}

	// ---- El dibujo ----

	float[] pintar(Pintor p, Boton salida) {
		List<Boton> l = this.auras();
		if (this.elegida == null) {
			this.elegida = l.stream().filter(b -> b.marcas.get("aura").equals(this.marcas.get("auras"))).findFirst()
				.or(() -> l.stream().filter(b -> en(b, "EN_USO")).findFirst()).orElse(l.getFirst());
		}
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), lista = Math.clamp(Math.round(w * .46F), 318, 392);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F);
		VentanaPropia.tintar(Tinte.MORADO);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "ciudad_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, x, y, w, l, salida);
		Boton mira = l.stream().filter(b -> b.isMouseOver(this.ventana.ratonX * p.unidad(), this.ventana.ratonY * p.unidad())).findFirst().orElse(this.elegida);
		this.escena(p, x + M, y + CAB + M, w - lista - 3 * M, h - CAB - 2 * M, mira);
		this.lista(p, x + w - M - lista, y + CAB + M, lista, h - CAB - 2 * M, l, mira);
		return new float[] {x, y, w, h};
	}

	private void cabecera(Pintor p, float x, float y, float w, List<Boton> l, Boton salida) {
		float der = x + w - M, izq = x + 16;
		if (salida != null) {
			// Como en las demás ventanas: la flecha, a la izquierda; el aspa, a la derecha.
			boolean vuelve = salida.marcas.containsKey("volver");
			float sx = vuelve ? izq : der - 32, k = salida.hundido;
			salida.visible = true;
			this.ventana.colocar(salida, sx, y + 11, 32, 32);
			p.caja(sx + k, y + 11 + k, 32 - 2 * k, 32 - 2 * k, 8, ARGB.srgbLerp(salida.sobre, 0x90081024, 0xC8081024));
			p.borde(sx + k, y + 11 + k, 32 - 2 * k, 32 - 2 * k, 8, 1, ARGB.srgbLerp(salida.sobre, 0x38FFFFFF, 0xA0FFFFFF));
			p.icono(vuelve ? "flecha" : "cerrar", sx + 16, y + 27, 14, 0xFFFFFFFF);
			izq += vuelve ? 44 : 0;
			der -= vuelve ? 0 : 42;
		}
		p.figura("auras", izq, y + 3, 48);
		p.texto("gruesa_18", "Auras", izq + 60, y + 26, 0xFFFFFFFF);
		String dice = this.marcas.get("dice");
		long suyas = l.stream().filter(b -> !en(b, "FALTA")).count();
		p.texto("fina_12", dice != null ? dice : "Tienes " + suyas + " de " + l.size(), izq + 60, y + 43, dice != null ? VentanaPropia.ORO : VentanaPropia.ACOMPANA);
		int monedas = Integer.parseInt(this.marcas.getOrDefault("monedas", "0"));
		float ancho = Monedas.todo(monedas, 22);
		p.caja(der - ancho - 20, y + 10, ancho + 20, 34, 9, 0x70081024);
		Monedas.pintar(p, monedas, der - 10, y + 38, 22, 0);
	}

	/** El personaje en su tarima. La luz, el cielo y el aro del suelo son del color del aura. */
	private void escena(Pintor p, float x, float y, float w, float h, Boton mira) {
		this.escena = new float[] {x, y, w, h};
		long ahora = Util.getMillis();
		Escenario.Aura a = Escenario.Aura.de(mira.marcas.get("aura"));
		if (a != this.puesta) {
			this.anterior = this.puesta;
			this.desde = this.puesta == null ? 0 : ahora;
			this.puesta = a;
		}
		float va = Mth.clamp((ahora - this.desde) / CAMBIA, 0, 1);
		int tono = a == null ? VentanaPropia.BARRA : a.color, luz = ARGB.srgbLerp(va, this.anterior == null ? tono : this.anterior.color, tono);
		// Después de soltarlo sigue un poco y se para; si ya estaba quieto en la mano, no.
		float paso = Math.min(60, ahora - ultima) / 16F;
		ultima = ahora;
		if (!this.cogido) {
			giro += impulso * paso;
		}
		impulso *= (float) Math.pow(this.cogido ? .6 : .88, paso);
		float bloque = Math.min(h / ALTOS, w / ANCHOS), medio = x + w / 2, tw = TARIMA * bloque, th = tw * 146 / 512, pies = y + h - th * .72F - 26, suelo = pies - .28F * bloque;
		p.caja(x - 1, y - 1, w + 2, h + 2, 13, VentanaPropia.FILO);
		p.caja(x, y, w, h, 12, ARGB.srgbLerp(.16F, 0xFF0E1230, luz), ARGB.srgbLerp(.34F, 0xFF141838, luz), false);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		int cw = Math.round(Math.max(w * 2.1F, 780)), ch = Math.round(cw * 72 / 780F);
		p.alfa = .5F;
		p.imagenDe("escena/ciudad", medio - cw * .716F, suelo - ch + 1, cw, ch, ARGB.srgbLerp(.35F, 0xFFFFFFFF, luz));
		p.alfa = 1;
		p.caja(x, suelo, w, y + h - suelo - 12, 0, ARGB.srgbLerp(.20F, 0xFF12152E, luz), 0xFF0B0E20, false);
		p.caja(x, y + h - 24, w, 24, 12, 0xFF0B0E20);
		p.caja(x, suelo, w, 1, 0, ARGB.color(70, luz));
		// La luz de detrás y la que cae desde arriba.
		float pulso = .5F + .5F * Mth.sin(ahora / 900F);
		int halo = Math.round(3.3F * bloque), foco = Math.round(1.9F * bloque), largo = Math.round(4.4F * bloque);
		p.imagenDe("escena/brillo", medio - halo / 2F, pies - 1.05F * bloque - halo / 2F, halo, halo, ARGB.color(Math.round(110 + 26 * pulso), luz));
		p.imagenDe("escena/brillo", medio - foco / 2F, pies - 2.1F * bloque - largo / 2F, foco, largo, ARGB.color(56, 0xFFFFFFFF));
		// La tarima, con su reflejo en el suelo.
		p.imagenDe("escena/brillo", medio - tw * .78F, pies - th * .1F, Math.round(tw * 1.56F), Math.round(th * 1.5F), ARGB.color(96, luz));
		p.imagenDe("escena/tarima", medio - tw / 2, pies - th * .28F, Math.round(tw), Math.round(th), ARGB.srgbLerp(.28F, 0xFFD8DCF0, luz));
		p.imagenDe("escena/tarima_luz", medio - tw / 2, pies - th * .28F, Math.round(tw), Math.round(th), ARGB.srgbLerp(.25F + .2F * pulso, luz, 0xFFFFFFFF));
		p.imagenDe("escena/brillo", medio - tw * .42F, pies - th * .36F, Math.round(tw * .84F), Math.round(th * .72F), ARGB.color(Math.round(70 + 40 * pulso), luz));
		p.imagenDe("escena/brillo", medio - .5F * bloque, pies - .13F * bloque, Math.round(bloque), Math.round(.26F * bloque), 0xC0000000);
		float vuelta = giro * Mth.DEG_TO_RAD;
		this.aura(p, medio, pies, bloque, vuelta, va, false);
		this.personaje(p, x, y, w, h, medio, pies, bloque);
		this.aura(p, medio, pies, bloque, vuelta, va, true);
		p.sinRecortar();
		p.borde(x, y, w, h, 12, 1, ARGB.color(120, luz));
		if (mira != this.elegida || en(mira, "FALTA")) {
			this.chapa(p, "Vista previa", x + 12, y + 12, 0xFFFFFFFF, 0xB0081024);
		} else if (en(mira, "EN_USO")) {
			this.chapa(p, "La llevas puesta", x + 12, y + 12, 0xFF0F2A18, VentanaPropia.VERDE);
		}
		if (Math.abs(giro) < 1) {
			String t = "Arrastra para girar";
			p.texto("fina_12", t, medio - p.mide("fina_12", t) / 2F, y + h - 9, 0x90FFFFFF);
		}
	}

	private void chapa(Pintor p, String t, float x, float y, int letra, int fondo) {
		p.caja(x, y, p.mide("gruesa_10", t) + 16, 20, 10, fondo);
		p.texto("gruesa_10", t, x + 8, y + 13.5F, letra);
	}

	private void aura(Pintor p, float medio, float pies, float bloque, float vuelta, float va, boolean delante) {
		if (va < 1 && this.anterior != null) {
			p.alfa = 1 - va;
			Escenario.aura(p, this.anterior, medio, pies, bloque, vuelta, delante);
		}
		if (this.puesta != null) {
			p.alfa = va;
			Escenario.aura(p, this.puesta, medio, pies, bloque, vuelta, delante);
		}
		p.alfa = 1;
	}

	private void personaje(Pintor p, float x, float y, float w, float h, float medio, float pies, float bloque) {
		LocalPlayer yo = Minecraft.getInstance().player;
		if (yo == null) {
			return;
		}
		AvatarRenderState s = CapaEspalda.solo(yo);
		s.bodyRot = 180 + giro;
		s.ageInTicks = Util.getMillis() % 3_600_000 / 50F;
		// Mira hacia el ratón mientras está de frente.
		float frente = Math.max(0, Mth.cos(giro * Mth.DEG_TO_RAD));
		s.yRot = frente * 28 * (float) Math.atan((this.ventana.ratonX - medio) / 160);
		s.xRot = frente * 18 * (float) Math.atan((this.ventana.ratonY - pies + 1.6F * bloque) / 160);
		float u = p.unidad();
		int x0 = Math.round(x * u), y0 = Math.round(y * u), x1 = Math.round((x + w) * u), y1 = Math.round((y + h) * u);
		this.ventana.lienzo.pose().pushMatrix();
		this.ventana.lienzo.pose().identity();
		this.ventana.lienzo.entity(s, bloque * u, new Vector3f(0, (pies * u - (y0 + y1) / 2F) / (bloque * u), 0), new Quaternionf().rotateZ(Mth.PI).rotateX(-CABECEO * Mth.DEG_TO_RAD), null, x0, y0, x1, y1);
		this.ventana.lienzo.pose().popMatrix();
	}

	/** Las dieciocho, por familias, y debajo la que se mira. */
	private void lista(Pintor p, float x, float y, float w, float h, List<Boton> l, Boton mira) {
		float lado = (w - 5 * AIRE) / 6, ficha = 132, alto = Math.min(lado + 12, (h - ficha) / 3 - 30);
		for (int f = 0; f < 3; f++) {
			float fy = y + f * (alto + 30);
			VentanaPropia.seccion(p, l.get(6 * f).marcas.get("familia"), x, fy + 13, w);
			for (int i = 0; i < 6; i++) {
				this.casilla(p, l.get(6 * f + i), x + i * (lado + AIRE), fy + 21, lado, alto);
			}
		}
		this.ficha(p, x, y + h - ficha, w, ficha, mira);
	}

	private void casilla(Pintor p, Boton b, float x, float y, float w, float h) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		boolean esta = b == this.elegida, puesta = en(b, "EN_USO"), suya = !en(b, "FALTA");
		int color = color(b);
		float baja = 1.5F * b.hundido, sube = 2 * b.sobre;
		p.caja(x, y + 2, w, h, 9, 0x70000000);
		p.caja(x, y + baja, w, h - baja, 9, ARGB.srgbLerp((suya ? .30F : .14F) + .12F * b.sobre, VentanaPropia.CARTA, color), ARGB.srgbLerp((suya ? .12F : .05F) + .08F * b.sobre, VentanaPropia.HUNDIDA, color), false);
		p.caja(x + 8, y + baja + 1, w - 16, 1, 0, 0x30FFFFFF);
		float fig = Math.min(w - 12, h - 24), cx = x + w / 2, cy = y + baja + 4 + fig / 2;
		int halo = Math.round(fig * 1.6F);
		p.imagenDe("escena/brillo", cx - halo / 2F, cy - halo / 2F, halo, halo, ARGB.color(Math.round((suya ? 80 : 40) + 70 * b.sobre), color));
		Escenario.Aura a = Escenario.Aura.de(b.marcas.get("aura"));
		if (a != null) {
			p.particula(a.icono, cx, cy - sube, fig + 3 * b.sobre, 0, suya || esta ? 0xFFFFFFFF : ARGB.srgbLerp(b.sobre, 0xD0E0E4F4, 0xFFFFFFFF));
		}
		// Una línea para todas: el precio, dónde se consigue o si ya es suya.
		String pie = puesta ? "Puesta" : suya ? "Tuya" : b.marcas.get("pie");
		p.centrado("gruesa_10", corto(pie), cx, y + h - 6, w - 6, puesta ? VentanaPropia.VERDE : suya ? VentanaPropia.ACOMPANA : pie.startsWith("¤") ? VentanaPropia.ORO : VentanaPropia.SUAVE);
		p.borde(x, y + baja, w, h - baja, 9, esta ? 2.5F : 1, esta ? VentanaPropia.ORO : ARGB.srgbLerp(b.sobre, puesta ? VentanaPropia.VERDE : ARGB.srgbLerp(.35F, VentanaPropia.FILO, color), 0xFFFFFFFF));
	}

	/** «3 de 10 vales» y «Último rango» no caben en la casilla: lo entero se lee en la ficha. */
	private static String corto(String pie) {
		return pie.endsWith(" vales") ? "Vales" : pie.equals("Último rango") ? "Rango" : pie;
	}

	private void ficha(Pintor p, float x, float y, float w, float h, Boton mira) {
		VentanaPropia.hueco(p, x, y, w, h);
		int color = color(mira);
		p.caja(x + 12, y + 14, 4, 18, 2, color);
		String nombre = VentanaPropia.plano(mira.getMessage()), pie = mira.marcas.get("pie");
		p.texto("gruesa_18", nombre, x + 24, y + 29, 0xFFFFFFFF);
		p.texto("gruesa_13", pie, x + w - 14 - p.mide("gruesa_13", pie), y + 28, en(mira, "FALTA") ? VentanaPropia.ORO : VentanaPropia.VERDE);
		List<String> l = p.partir("fina_12", mira.ayuda == null ? "" : mira.ayuda, w - 26, 2);
		for (int i = 0; i < l.size(); i++) {
			p.texto("fina_12", l.get(i), x + 13, y + 50 + 15 * i, VentanaPropia.ACOMPANA);
		}
		Boton hacer = this.ventana.botones().stream().filter(b -> b.marcas.containsKey("hacer")).findFirst().orElseThrow();
		hacer.visible = true;
		float bx = x + 12, by = y + h - 50, bw = w - 24, bh = 40;
		this.ventana.colocar(hacer, bx, by, bw, bh);
		// Mientras se señala otra, lo que se podría hacer con ella, apagado: el botón es de la elegida.
		Map<String, String> m = mira.marcas;
		p.alfa = mira == this.elegida ? 1 : .5F;
		boolean falta = m.containsKey("falta"), quita = en(mira, "EN_USO");
		String t = m.get("texto");
		int letra = VentanaPropia.TINTA;
		if (this.seguro && mira == this.elegida) {
			VentanaPropia.macizo(p, bx, by, bw, bh, 0xFF7BE39A, 0xFF3FAE62, 0xFFC9FFD8, hacer.sobre, hacer.hundido);
			t = "Confirma con otro clic" + (m.get("confirma").isEmpty() ? "" : ": " + m.get("confirma"));
			letra = 0xFF0C2A16;
		} else if (falta) {
			VentanaPropia.macizo(p, bx, by, bw, bh, 0xFF4A4E66, 0xFF383B50, 0xFF676C88, hacer.sobre * .4F, hacer.hundido);
			letra = 0xFFC9CCDC;
		} else if (quita) {
			VentanaPropia.macizo(p, bx, by, bw, bh, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO, hacer.sobre, hacer.hundido);
			letra = 0xFFFFFFFF;
		} else {
			VentanaPropia.dorado(p, bx, by, bw, bh, hacer.sobre, hacer.hundido);
		}
		p.centrado("gruesa_13", t, bx + bw / 2, by + 23.5F + 2 * hacer.hundido, bw - 20, letra);
		p.alfa = 1;
	}
}
