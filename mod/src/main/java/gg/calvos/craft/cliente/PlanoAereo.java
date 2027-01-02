package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.DesdeElAire.Vista;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;

/**
 * La ciudad desde el aire ({@link DesdeElAire}) dentro de una ventana: desde dónde se mira, cómo se vuela de un sitio a otro, y el plano pequeño de la esquina.
 * Se puede arrastrar y, con la rueda, acercar. La usan la Inmobiliaria y los postes de viaje.
 */
final class PlanoAereo {
	/** Lo que mide de alto la ciudad entera, en su esquina, y lo que se separa del borde. */
	static final float CHICO = 116, DENTRO = 10;
	/** Cuánto tiempo sin verse hace falta para que empiece de nuevo. */
	private static final int OLVIDA = 1500;

	/** Desde dónde se mira ahora, y de dónde a dónde se va. Cada vez que el servidor contesta la ventana es otra, y nada de esto cambia. */
	private static Vista vista, desde, hasta;
	private static long salida, tarda, visto;
	/** La última cosa sobre la que se ha volado. */
	private static String sobre = "";

	private final VentanaPropia ventana;
	/** Si se acaba de abrir, y no es la respuesta a un clic. */
	final boolean nuevo = Util.getMillis() - visto > OLVIDA;
	private float escala = 1.5F, tapa;
	private float[] sitio = new float[4], chico = new float[4];
	private boolean arrastrando;

	PlanoAereo(VentanaPropia ventana) {
		this.ventana = ventana;
		if (this.nuevo) {
			vista = hasta = null;
			sobre = "";
		}
	}

	/** Dónde va. @param tapa lo que ocupa por abajo la ficha de lo elegido */
	void poner(Pintor p, float x, float y, float w, float h, float tapa) {
		visto = Util.getMillis();
		this.escala = p.escala();
		this.sitio = new float[] {x, y, w, h};
		this.tapa = tapa;
	}

	// ---- Desde dónde se mira ----

	/** Encima de ese sitio, que queda en el medio de lo que no tapa la ficha. Cada punto del dibujo ocupa un número entero de píxeles de la pantalla. @param puntos cuántos, con el plano a su tamaño de siempre */
	Vista encima(float x, float y, float z, int puntos) {
		float zoom = Math.max(1, Math.round(puntos * this.sitio[2] * this.escala / 690)) / this.escala;
		return new Vista(DesdeElAire.u(x), DesdeElAire.v(y, z) + this.tapa / 2 / zoom, zoom);
	}

	/** @param cual el nombre de lo que hay allí. @param cuanto lo que se tarda, en milisegundos, o 0 para que dependa de lo lejos que esté */
	void volar(Vista a, String cual, int cuanto) {
		if (!DesdeElAire.hay() || this.sitio[2] == 0) {
			return;
		}
		sobre = cual;
		desde = vista == null ? a : vista;
		hasta = a;
		salida = Util.getMillis();
		tarda = cuanto > 0 ? cuanto : (long) Mth.clamp(320 + 1.1F * Mth.length(a.u() - desde.u(), a.v() - desde.v()), 380, 1250);
	}

	/** Si ya se ha volado a algún sitio y no es a ese. */
	boolean lejosDe(String cual) {
		return vista != null && !cual.equals(sobre);
	}

	/** De 0 a 1, lo que se ha llegado ya: las señales del suelo se encienden al final. */
	float llega() {
		return hasta == null ? 1 : Mth.clamp(((float) (Util.getMillis() - salida) / tarda - .55F) / .45F, 0, 1);
	}

	private void mirar(float w, float h) {
		if (hasta != null) {
			float t = Mth.clamp((float) (Util.getMillis() - salida) / tarda, 0, 1), e = t * t * t * (t * (6 * t - 15) + 10);
			float lejos = Mth.length(hasta.u() - desde.u(), hasta.v() - desde.v()), sube = Mth.clamp(lejos / 1400, 0, .5F) * Mth.sin(Mth.PI * e);
			vista = new Vista(Mth.lerp(e, desde.u(), hasta.u()), Mth.lerp(e, desde.v(), hasta.v()), Math.max(Mth.lerp(e, desde.zoom(), hasta.zoom()) * (1 - sube), 1 / this.escala));
			if (t >= 1) {
				hasta = null;
			}
		}
		vista = vista.en(w, h);
	}

	// ---- El ratón ----

	boolean coger(float x, float y) {
		float[] q = this.sitio, c = this.chico;
		this.arrastrando = false;
		if (vista != null && x >= c[0] && x < c[0] + c[2] && y >= c[1] && y < c[1] + c[3]) {
			this.volar(new Vista((x - c[0]) / DesdeElAire.chico(1, c[3]), (y - c[1]) / DesdeElAire.chico(1, c[3]), vista.zoom()), sobre, 420);
			return true;
		}
		this.arrastrando = vista != null && x >= q[0] && x < q[0] + q[2] && y >= q[1] && y < q[1] + q[3] - this.tapa;
		return this.arrastrando;
	}

	boolean arrastrar(float dx, float dy) {
		if (this.arrastrando) {
			hasta = null;
			vista = new Vista(vista.u() - dx / vista.zoom(), vista.v() - dy / vista.zoom(), vista.zoom());
		}
		return this.arrastrando;
	}

	void soltar() {
		this.arrastrando = false;
	}

	/** @return si el ratón estaba encima */
	boolean rueda(float cuanto) {
		float[] q = this.sitio;
		float x = this.ventana.ratonX, y = this.ventana.ratonY;
		if (vista == null || x < q[0] || x >= q[0] + q[2] || y < q[1] || y >= q[1] + q[3]) {
			return false;
		}
		float zoom = Mth.clamp(Math.round((hasta == null ? vista : hasta).zoom() * this.escala) + Math.signum(cuanto), 1, 7) / this.escala;
		// Lo que hay bajo el ratón se queda donde está.
		float dx = x - q[0] - q[2] / 2, dy = y - q[1] - q[3] / 2, k = 1 / vista.zoom() - 1 / zoom;
		this.volar(new Vista(vista.u() + dx * k, vista.v() + dy * k, zoom), sobre, 160);
		return true;
	}

	// ---- El dibujo ----

	/** La ciudad. Deja recortado lo que se dibuje después, hasta {@link #acabar}. @return false mientras se prepara */
	boolean pintar(Pintor p) {
		float x = this.sitio[0], y = this.sitio[1], w = this.sitio[2], h = this.sitio[3];
		if (!DesdeElAire.hay()) {
			float pulso = .5F + .5F * Mth.sin(Util.getMillis() / 260F);
			p.caja(x, y, w, h, 12, 0xFF1C3A2A, 0xFF12261F, false);
			p.centrado("gruesa_13", "Abriendo el plano de la ciudad…", x + w / 2, y + h / 2 - 30, w, ARGB.srgbLerp(pulso, VentanaPropia.ACOMPANA, VentanaPropia.BLANCO));
			return false;
		}
		if (vista == null) { // La primera vez, se llega volando desde donde está quien mira.
			LocalPlayer yo = Minecraft.getInstance().player;
			vista = new Vista(DesdeElAire.u(yo == null ? 0 : (float) yo.getX()), DesdeElAire.v(75, yo == null ? 15 : (float) yo.getZ()), 2 / this.escala);
		}
		this.mirar(w, h);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		DesdeElAire.pintar(p, vista, x, y, w, h);
		// Las sombras de unas nubes que pasan.
		float pasa = Util.getMillis() % 3_600_000 / 90F;
		for (int k = 0; k < 4; k++) {
			float u = (pasa * (1 + .15F * k) + 700 * k) % 2400 - 700, v = 250 + 430 * k, mide = (300 + 70 * k) * vista.zoom();
			p.imagenDe("escena/brillo", x + w / 2 + vista.x(u), y + h / 2 + vista.y(v), Math.round(mide * 1.7F), Math.round(mide), 0x38000A18);
		}
		return true;
	}

	/** Dónde se ve ese sitio de la ciudad. */
	float x(float x) {
		return this.sitio[0] + this.sitio[2] / 2 + vista.x(DesdeElAire.u(x));
	}

	float y(float y, float z) {
		return this.sitio[1] + this.sitio[3] / 2 + vista.y(DesdeElAire.v(y, z));
	}

	/** Si ahí cabe algo sin que lo tape la ficha ni el borde. @param medio la mitad de su ancho */
	boolean cabe(float cx, float cy, float medio) {
		return cx - medio > this.sitio[0] && cx + medio < this.sitio[0] + this.sitio[2] && cy - 9 > this.sitio[1] && cy + 9 < this.sitio[1] + this.sitio[3] - this.tapa;
	}

	/** Quien mira, si está en la ciudad. */
	void yo(Pintor p) {
		LocalPlayer yo = Minecraft.getInstance().player;
		if (yo == null || yo.level().dimension() != Level.OVERWORLD) {
			return;
		}
		float cx = this.x((float) yo.getX()), cy = this.y((float) yo.getY(), (float) yo.getZ()), late = Util.getMillis() % 1600 / 1600F;
		p.caja(cx - 6 - 9 * late, cy - 6 - 9 * late, 12 + 18 * late, 12 + 18 * late, 6 + 9 * late, ARGB.color(Math.round(120 * (1 - late)), 0xFF6FC3FF));
		p.caja(cx - 6.5F, cy - 6.5F, 13, 13, 6.5F, 0xFFFFFFFF);
		p.caja(cx - 4.5F, cy - 4.5F, 9, 9, 4.5F, 0xFF2F8BE6);
	}

	/** El plano pequeño, en su esquina: se puede pulsar en cualquier sitio. Deja recortado lo que se dibuje en él ({@link #punto}), hasta {@link #enmarcar}. */
	void acabar(Pintor p) {
		p.sinRecortar();
		float x = this.sitio[0] + DENTRO, y = this.sitio[1] + DENTRO, an = DesdeElAire.ancho(CHICO);
		this.chico = new float[] {x, y, an, CHICO};
		p.velo(x - 8, y - 4, an + 16, CHICO + 16, 0xB0000000);
		DesdeElAire.entera(p, x, y, CHICO, 0xFFFFFFFF);
		p.recortar(x, y, an, CHICO);
	}

	/** Un sitio en el plano pequeño. @param r lo que mide. @param esta si es el elegido */
	void punto(Pintor p, float bx, float by, float bz, float r, int color, boolean esta) {
		float k = DesdeElAire.chico(1, CHICO), cx = this.chico[0] + k * DesdeElAire.u(bx), cy = this.chico[1] + k * DesdeElAire.v(by, bz);
		if (esta) {
			p.caja(cx - r - 1.5F, cy - r - 1.5F, 2 * r + 3, 2 * r + 3, r + 1.5F, 0xFFFFFFFF);
		}
		p.caja(cx - r, cy - r, 2 * r, 2 * r, r, color);
	}

	void enmarcar(Pintor p) {
		float x = this.chico[0], y = this.chico[1], an = this.chico[2], k = DesdeElAire.chico(1, CHICO), vw = this.sitio[2] / vista.zoom() * k, vh = this.sitio[3] / vista.zoom() * k;
		p.borde(x + vista.u() * k - vw / 2, y + vista.v() * k - vh / 2, vw, vh, 2, 1, 0xE0FFFFFF);
		p.sinRecortar();
		p.borde(x - .5F, y - .5F, an + 1, CHICO + 1, 3, 1, 0x90FFFFFF);
	}

	/** Las esquinas redondas y el borde, por encima de todo. */
	void rematar(Pintor p) {
		p.esquinas(this.sitio[0], this.sitio[1], this.sitio[2], this.sitio[3], 12, VentanaPropia.PANEL, VentanaPropia.PANEL2);
		p.borde(this.sitio[0], this.sitio[1], this.sitio[2], this.sitio[3], 12, 1, ARGB.color(150, VentanaPropia.FILO));
	}
}
