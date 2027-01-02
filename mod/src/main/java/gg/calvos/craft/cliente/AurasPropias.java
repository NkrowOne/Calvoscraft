package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * Las auras: a la izquierda, el propio jugador de cuerpo entero con el aura que se mira, en movimiento, y a la derecha las dieciocho y lo que se puede hacer con la elegida (juego/VentanaColeccion.java).
 * La que se señala se ve puesta antes de elegirla, también las que aún no se tienen. El personaje gira al arrastrarlo.
 */
final class AurasPropias extends VitrinaPropia {
	/** Los bloques que se ven a lo alto y a lo ancho, y desde cuántos grados por encima se mira. */
	static final float ALTOS = 3.3F, ANCHOS = 3, CABECEO = 11.5F;

	/** El aura que se ve, la de antes y desde cuándo. */
	private Escenario.Aura puesta, anterior;
	private long desde;

	AurasPropias(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
	}

	// ---- El dibujo ----

	@Override
	float[] pintar(Pintor p, Boton salida) {
		List<Boton> l = this.piezas();
		Boton mira = this.mira(l, this.marcas.get("auras"));
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), lista = Math.clamp(Math.round(w * .46F), 318, 392);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F);
		VentanaPropia.tintar(Tinte.MORADO);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "ciudad_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "auras", "Auras", x, y, w, l, salida);
		this.escena(p, x + M, y + CAB + M, w - lista - 3 * M, h - CAB - 2 * M, mira);
		this.lista(p, x + w - M - lista, y + CAB + M, lista, h - CAB - 2 * M, l, mira);
		return new float[] {x, y, w, h};
	}

	/** El personaje en su tarima. La luz, el cielo y el aro del suelo son del color del aura. */
	private void escena(Pintor p, float x, float y, float w, float h, Boton mira) {
		this.escena = new float[] {x, y, w, h};
		long ahora = Util.getMillis();
		Escenario.Aura a = Escenario.Aura.de(mira.marcas.get("pieza"));
		if (a != this.puesta) {
			this.anterior = this.puesta;
			this.desde = this.puesta == null ? 0 : ahora;
			this.puesta = a;
		}
		float va = Mth.clamp((ahora - this.desde) / CAMBIA, 0, 1);
		int tono = a == null ? VentanaPropia.BARRA : a.color, luz = ARGB.srgbLerp(va, this.anterior == null ? tono : this.anterior.color, tono);
		this.girar();
		float bloque = Math.min(h / ALTOS, w / ANCHOS), medio = x + w / 2, pies = tarima(p, x, y, w, h, bloque, luz);
		sombra(p, medio, pies, bloque);
		float vuelta = giro * Mth.DEG_TO_RAD;
		this.aura(p, medio, pies, bloque, vuelta, va, false);
		this.personaje(p, null, x, y, w, h, medio, pies, bloque, CABECEO);
		this.aura(p, medio, pies, bloque, vuelta, va, true);
		enmarcar(p, x, y, w, h, luz);
		if (mira != this.elegida || en(mira, "FALTA")) {
			chapa(p, "Vista previa", x + 12, y + 12, 0xFFFFFFFF, 0xB0081024);
		} else if (en(mira, "EN_USO")) {
			chapa(p, "La llevas puesta", x + 12, y + 12, 0xFF0F2A18, VentanaPropia.VERDE);
		}
		if (Math.abs(giro) < 1) {
			String t = "Arrastra para girar";
			p.texto("fina_12", t, medio - p.mide("fina_12", t) / 2F, y + h - 9, 0x90FFFFFF);
		}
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

	/** Las dieciocho, por familias, y debajo la que se mira. */
	private void lista(Pintor p, float x, float y, float w, float h, List<Boton> l, Boton mira) {
		float lado = (w - 5 * AIRE) / 6, ficha = 132, alto = Math.min(lado + 12, (h - ficha) / 3 - 30);
		for (int f = 0; f < 3; f++) {
			float fy = y + f * (alto + 30);
			VentanaPropia.seccion(p, l.get(6 * f).marcas.get("grupo"), x, fy + 13, w);
			for (int i = 0; i < 6; i++) {
				if (l.get(6 * f + i) != this.elegida) {
					this.casilla(p, l.get(6 * f + i), x + i * (lado + AIRE), fy + 21, lado, alto);
				}
			}
		}
		int n = l.indexOf(this.elegida); // Sale por delante de las demás.
		this.casilla(p, this.elegida, x + n % 6 * (lado + AIRE), y + n / 6 * (alto + 30) + 21, lado, alto);
		this.ficha(p, x, y + h - ficha, w, ficha, mira);
	}

	private void casilla(Pintor p, Boton b, float x, float y, float w, float h) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		boolean puesta = en(b, "EN_USO"), suya = !en(b, "FALTA");
		int color = color(b);
		float e = this.destaca(b), baja = 1.5F * b.hundido, sube = 2 * b.sobre * (1 - e);
		x -= SALE * e;
		y -= SALE * e;
		w += 2 * SALE * e;
		h += 2 * SALE * e;
		carta(p, x, y + baja, w, h - baja, 9, color, ARGB.srgbLerp((suya ? .30F : .14F) + .12F * b.sobre, VentanaPropia.CARTA, color), ARGB.srgbLerp((suya ? .12F : .05F) + .08F * b.sobre, VentanaPropia.HUNDIDA, color),
			ARGB.srgbLerp(b.sobre, puesta ? VentanaPropia.VERDE : ARGB.srgbLerp(.35F, VentanaPropia.FILO, color), 0xFFFFFFFF), e);
		float fig = Math.min(w - 12, h - 24), cx = x + w / 2, cy = y + baja + 4 + fig / 2;
		int halo = Math.round(fig * 1.6F);
		p.imagenDe("escena/brillo", cx - halo / 2F, cy - halo / 2F, halo, halo, ARGB.color(Math.round((suya ? 80 : 40) + 70 * b.sobre), color));
		Escenario.Aura a = Escenario.Aura.de(b.marcas.get("pieza"));
		if (a != null) {
			p.particula(a.icono, cx, cy - sube, fig + 3 * Math.max(b.sobre, e), 0, suya ? 0xFFFFFFFF : ARGB.srgbLerp(Math.max(b.sobre, e), 0xD0E0E4F4, 0xFFFFFFFF));
		}
		// Una línea para todas: el precio, dónde se consigue o si ya es suya.
		String pie = puesta ? "Puesta" : suya ? "Tuya" : b.marcas.get("pie");
		p.centrado("gruesa_10", corto(pie), cx, y + h - 6, w - 6, ARGB.srgbLerp(e, puesta ? VentanaPropia.VERDE : suya ? VentanaPropia.ACOMPANA : pie.startsWith("¤") ? VentanaPropia.ORO : VentanaPropia.SUAVE, 0xFFF4F0E4));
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
		this.explicacion.pintar(p, mira.ayuda == null ? "" : mira.ayuda, x + 13, y + 40, w - 26, 2, false, VentanaPropia.ACOMPANA);
		this.boton(p, x + 12, y + h - 50, w - 24, 40, mira);
	}
}
