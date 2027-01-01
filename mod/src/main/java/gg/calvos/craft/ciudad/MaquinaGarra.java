package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que se ve de La Garra: la pinza va y viene por su riel, baja donde se para, cierra y, si agarra un peluche, lo lleva hasta la boca de los premios.
 * Las reglas y los premios están en {@link gg.calvos.craft.juego.Garra}. En Bedrock la mueve el propio juego, con estas mismas cuentas: ver «garra» en herramientas/bedrock_maquinas.py.
 */
public final class MaquinaGarra extends Recreativa {
	public static final int COLUMNAS = 5;
	/** Los montones de peluches, en puntos: dónde está el primero, lo que se separan y su altura; la del riel; y dónde está la boca de los premios. */
	static final float PRIMERA = -8.6F, ENTRE = 6.2F, SUELO = 22, RIEL = 47, TOLVA = -15.6F;
	/** La altura de la pinza mientras pasea y hasta dónde baja; lo que queda el peluche por debajo de ella; y lo que mide. */
	static final float PASEA = 40, BAJA = 30.4F, CUELGA = 4.6F, PELUCHE = 0.92F, DELANTE = 1.4F;
	/** Lo que tarda en ir de una punta a la otra, en bajar, en cerrar, en subir, en llevarlo a la boca y en soltarlo, en tics. */
	public static final int CRUZA = 56, CAE = 20, CIERRA = 6, SUBE = 20, LLEVA = 18, SUELTA = 12;
	/** Cuándo se le escurre, si no lo agarra bien: a mitad de la subida. */
	private static final int ESCURRE = CAE + CIERRA + 11, VUELVE = 9;

	private static final List<MaquinaGarra> TODAS = new ArrayList<>();

	private enum Fase {
		QUIETA, PASEA, BAJA
	}

	private final Vida.Pieza pinza, cable, enBedrock;
	private Adorno.Figura peluche;
	private Fase fase = Fase.QUIETA;
	private int t;
	private int columna;
	private boolean agarra;
	private double desde;

	private MaquinaGarra(ServerLevel nivel, Puesto sitio) {
		super(nivel, sitio, "casino/garra", -5.7F, 55);
		this.cable = this.suelta("casino/garra_cable", medio -> this.hilo(0));
		this.pinza = this.suelta("casino/pinza", medio -> this.postura(0));
		Vec3 p = sitio.en(0, 24, 0);
		this.enBedrock = Vida.poner(p.x, p.y, p.z, () -> new FigurasBedrock.Ancla(nivel, "garra").con("giro", sitio.giro()).con("fase", 0));
		this.descansa();
	}

	static void preparar(ServerLevel nivel) {
		preparar(nivel, "garras", TODAS, MaquinaGarra::new);
	}

	public static List<MaquinaGarra> todas() {
		return TODAS;
	}

	// --- El paseo ----------------------------------------------------------------------------------------------------------

	/** Por dónde va a esos tics de empezar: sale de la boca y va y viene por encima de los peluches, despacio en las puntas. */
	private static double paseo(double tic) {
		double izquierda = TOLVA, derecha = PRIMERA + ENTRE * (COLUMNAS - 1);
		if (tic < CRUZA) {
			return izquierda + (derecha - izquierda) * suave(tic / CRUZA);
		}
		double u = (tic / CRUZA) % 2; // de 1 a 2 vuelve; de 0 a 1 va
		return PRIMERA + (derecha - PRIMERA) * suave(u < 1 ? u : 2 - u);
	}

	/** Casi a la misma velocidad, sin tirones en las puntas. */
	private static double suave(double u) {
		double s = Math.clamp(u, 0, 1);
		return 0.55 * s + 0.45 * s * s * (3 - 2 * s);
	}

	private static double monton(int columna) {
		return PRIMERA + ENTRE * columna;
	}

	/** El montón que tiene debajo ahora. */
	public int debajo() {
		return Math.clamp(Math.round((paseo(this.t) - PRIMERA) / ENTRE), 0, COLUMNAS - 1);
	}

	/** Dónde está la pinza en ese tic: lado y alto. */
	private double[] pinza(double tic) {
		if (this.fase == Fase.QUIETA) {
			return new double[] {TOLVA, PASEA};
		}
		if (this.fase == Fase.PASEA) {
			return new double[] {paseo(tic), PASEA};
		}
		double aqui = monton(this.columna), baja = Math.clamp(tic / CAE, 0, 1), sube = Math.clamp((tic - CAE - CIERRA) / SUBE, 0, 1), lleva = Math.clamp((tic - CAE - CIERRA - SUBE) / LLEVA, 0, 1);
		return new double[] {this.desde + (aqui - this.desde) * Math.min(1, baja * 3) + (TOLVA - aqui) * suave(lleva), PASEA + (BAJA - PASEA) * (suave(baja) - suave(sube))};
	}

	private Transformation postura(double tic) {
		double[] p = this.pinza(tic);
		double gira = this.fase == Fase.PASEA ? 5 * Math.cos(tic * Math.PI / CRUZA) : 0;
		return this.en(p[0], p[1], DELANTE, gira, 1);
	}

	/** El cable, del riel a la pinza: el dibujo mide un punto de alto y se estira. */
	private Transformation hilo(double tic) {
		double[] p = this.pinza(tic);
		float largo = (float) Math.max(0.5, RIEL - p[1] - 2.6);
		Transformation f = this.en(p[0], RIEL - largo / 2, DELANTE, 0, 1);
		org.joml.Vector3f talla = new org.joml.Vector3f(TALLA, TALLA * largo, TALLA);
		return new Transformation(f.translation(), f.leftRotation(), talla, null);
	}

	/** El peluche: dentro de la pinza y, al soltarlo, cayendo por la boca; si se escurre, de vuelta a su montón. */
	private Transformation muneco(double tic) {
		double[] p = this.pinza(tic);
		double alto = p[1] - CUELGA, suelta = tic - CAE - CIERRA - SUBE - LLEVA;
		if (!this.agarra && tic > ESCURRE) {
			double u = Math.clamp((tic - ESCURRE) / VUELVE, 0, 1), cae = this.pinza(ESCURRE)[1] - CUELGA;
			return this.en(monton(this.columna), cae + (BAJA - CUELGA - cae) * u * u, DELANTE, 26 * u, PELUCHE * (u >= 1 ? 0 : 1));
		}
		if (suelta > 0) {
			double u = Math.clamp(suelta / SUELTA, 0, 1);
			return this.en(TOLVA, alto - (alto - 17) * u * u, DELANTE, 40 * u, PELUCHE * (u > 0.85 ? 0 : 1));
		}
		return this.en(p[0], alto, DELANTE, 0, PELUCHE);
	}

	// --- La partida ----------------------------------------------------------------------------------------------------------

	private void pasar(Fase f) {
		this.fase = f;
		this.t = 0;
		if (this.enBedrock.viva()) {
			((FigurasBedrock.Ancla) this.enBedrock.entidad).con("columna", this.columna).con("desde", (float) this.desde).con("agarra", this.agarra ? 1 : 0).con("fase", f.ordinal());
		}
	}

	public boolean quieta() {
		return this.fase == Fase.QUIETA;
	}

	/** Sale a pasear. */
	public void pasea() {
		this.pasar(Fase.PASEA);
	}

	/** Lo que se lee mientras pasea. */
	public void apunta(int monedas) {
		this.escribir(luz("¿Aquí?  ", BLANCO).append(luz(String.valueOf(monedas), ORO)), monedas);
	}

	/** Baja a por el peluche que tiene debajo. */
	public void baja(int columna, boolean agarra) {
		this.desde = paseo(this.t);
		this.columna = columna;
		this.agarra = agarra;
		this.pasar(Fase.BAJA);
		this.escribir(luz("¡Va!", VERDE), 0);
	}

	/** El tic en el que pasa cada cosa desde que empieza a bajar. */
	public static int cierra() {
		return CAE + 2;
	}

	public static int escurre() {
		return ESCURRE;
	}

	/** Cuándo cae por la boca y se paga. */
	public static int cae() {
		return CAE + CIERRA + SUBE + LLEVA + SUELTA;
	}

	/** Cuándo acaba, si no lo ha agarrado. */
	public static int vuelve() {
		return CAE + CIERRA + SUBE + LLEVA;
	}

	/** Los tics que lleva bajando, o -1. */
	public int bajando() {
		return this.fase == Fase.BAJA ? this.t : -1;
	}

	public void dice(String que, boolean gana, int monedas) {
		this.escribir(luz(que, gana ? VERDE : ROJO).append(monedas > 0 ? luz(" +" + monedas, ORO) : luz("", ORO)), monedas);
	}

	/** Se queda quieta encima de la boca, lista para otro. */
	public void para() {
		this.pasar(Fase.QUIETA);
		this.soltar();
		this.mover(0, 0);
	}

	public void descansa() {
		this.escribir(luz("¡Pesca uno!", VERDE), 0);
	}

	private void soltar() {
		if (this.peluche != null) {
			this.peluche.discard();
			this.peluche = null;
		}
		this.cierra(false);
	}

	private void cierra(boolean si) {
		if (this.pinza.viva()) {
			((Adorno.Figura) this.pinza.entidad).modelo(si ? "casino/pinza_cierra" : "casino/pinza");
		}
	}

	private void mover(int dentro, int tics) {
		Puesto.mover(this.pinza, this.postura(this.t + dentro), tics);
		Puesto.mover(this.cable, this.hilo(this.t + dentro), tics);
		if (this.peluche != null) {
			this.peluche.mover(this.muneco(this.t + dentro), tics);
		}
	}

	public void tick() {
		this.t++;
		if (this.fase == Fase.QUIETA) {
			return;
		}
		if (this.fase == Fase.BAJA) {
			if (this.t == cierra()) {
				this.cierra(true);
				this.peluche = Puesto.figura(this.nivel, "casino/peluche_" + this.columna, MEDIDA, Puesto.PLENA, 0.5F, this.muneco(this.t));
				Vec3 p = this.sitio.en(0, 24, 0);
				this.peluche.setPos(p.x, p.y - MEDIDA, p.z);
				Vida.pasajera(this.nivel, this.peluche);
			} else if (this.t == (this.agarra ? vuelve() : ESCURRE)) {
				this.cierra(false);
			}
		}
		if (this.t % Puesto.PASO == 0) {
			this.mover(Puesto.LLEGA, Puesto.LLEGA);
		}
	}

	/** La boca por la que cae el premio. */
	public Vec3 boca() {
		return this.sitio.en(TOLVA, 24, 5);
	}

	/** Encima de ese montón. */
	public Vec3 encimaDe(int columna) {
		return this.sitio.en(monton(columna), BAJA, 6);
	}
}
