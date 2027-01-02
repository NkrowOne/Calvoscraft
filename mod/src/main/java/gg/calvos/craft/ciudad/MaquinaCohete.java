package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que se ve de El Cohete: sale de su plataforma y sube hacia la Luna hasta que explota o hasta que quien juega cobra.
 * Las reglas y los premios están en {@link gg.calvos.craft.juego.Cohete}. En Bedrock lo mueve el propio juego, con estas mismas cuentas: ver «cohete» en herramientas/bedrock_maquinas.py.
 */
public final class MaquinaCohete extends Recreativa {
	/** La altura de la plataforma y la de la Luna, lo que sobresale y lo que mide. */
	static final float ABAJO = 21.5F, ARRIBA = 44, SALE = 3.4F, MIDE = 0.62F;
	/** Cuántas veces la apuesta se ganan al despegar y en la Luna, y lo que tarda en llegar a ella, en tics. */
	public static final double EMPIEZA = 0.5;
	public static final int LUNA = 100, SUBE = 340;
	/** Menos de 1: al principio sube deprisa y después cada vez más despacio. Así también se ve moverse en los vuelos cortos. */
	public static final float CURVA = 0.65F;
	/** Lo que tarda en haber otro en la plataforma y en aparecer del todo. */
	public static final int VUELVE = 22;
	static final int CRECE = 6;
	/** De su centro a la llama, en puntos. */
	static final float LLAMA = 2.5F;

	private static final List<MaquinaCohete> TODAS = new ArrayList<>();

	private enum Fase {
		LISTO, VUELA, FUERA
	}

	private final Vida.Pieza nave, llama, enBedrock;
	private Fase fase = Fase.LISTO;
	/** Los tics que lleva en esa fase. */
	private int t, vuelve = VUELVE;
	/** Hasta dónde llegó el último, para la pantalla. */
	private String ultimo;

	private MaquinaCohete(ServerLevel nivel, Puesto sitio) {
		super(nivel, sitio, "casino/cohete", -5.7F, 57);
		this.nave = this.suelta("casino/nave", medio -> this.postura(false, 0));
		this.llama = this.suelta("casino/llama", medio -> this.postura(true, 0));
		Vec3 p = sitio.en(0, 24, 0);
		this.enBedrock = Vida.poner(p.x, p.y, p.z, () -> new FigurasBedrock.Ancla(nivel, "cohete").con("giro", sitio.giro()).con("fase", this.fase.ordinal()));
		this.descansa();
	}

	static void preparar(ServerLevel nivel) {
		preparar(nivel, "cohetes", TODAS, MaquinaCohete::new);
	}

	public static List<MaquinaCohete> todas() {
		return TODAS;
	}

	// --- El vuelo --------------------------------------------------------------------------------------------------------

	private double alto(double tic) {
		return ABAJO + (ARRIBA - ABAJO) * Math.pow(Math.clamp(tic / SUBE, 0, 1), CURVA);
	}

	/** @param dentro cuántos tics más adelante */
	private Transformation postura(boolean llama, int dentro) {
		double n = this.t + dentro, alto = this.fase == Fase.VUELA ? this.alto(n) : ABAJO;
		double mide = MIDE * (this.fase == Fase.LISTO ? Math.clamp(n / CRECE, 0.001, 1) : this.fase == Fase.FUERA ? 0 : 1), gira = this.fase == Fase.VUELA ? 2.2 * Math.sin(n * 0.5) : 0;
		if (llama) {
			double fuerza = this.fase == Fase.VUELA ? Math.min(1, n / 5) * (1.05 + 0.25 * Math.sin(n * 1.7)) : 0;
			return this.en(0.04 * gira * LLAMA, alto - LLAMA, SALE, gira, mide * fuerza);
		}
		return this.en(0, alto, SALE, gira, mide);
	}

	private void mover(int dentro, int tics) {
		Puesto.mover(this.nave, this.postura(false, dentro), tics);
		Puesto.mover(this.llama, this.postura(true, dentro), tics);
	}

	private void pasar(Fase f) {
		this.fase = f;
		this.t = 0;
		Puesto.decir(this.enBedrock, "fase", f.ordinal());
	}

	/** Si hay un cohete en la plataforma. */
	public boolean listo() {
		return this.fase == Fase.LISTO;
	}

	public void despega() {
		this.pasar(Fase.VUELA);
		this.saltan(ParticleTypes.CLOUD, this.sitio.en(0, ABAJO - 4, SALE + 1), 10, 0.12, 0.03);
	}

	/** Un tic del vuelo. @param veces cuántas veces la apuesta se ganan ahora: «x3,42» @param gana si ya se ganaría más de lo apostado */
	public void sube(String veces, int monedas, boolean gana) {
		if (this.t % Puesto.PASO == 0) {
			this.escribir(luz(veces, gana ? VERDE : BLANCO).append(luz("  ¤" + monedas, ORO)), monedas);
		}
		if (this.t % 4 == 0) {
			this.saltan(ParticleTypes.WHITE_SMOKE, this.cola(), 1, 0.03, 0.01);
		}
	}

	/** Explota. */
	public void explota(String veces) {
		this.vuelve = VUELVE;
		Vec3 p = this.cohete();
		this.ultimo = veces;
		this.pasar(Fase.FUERA);
		this.mover(0, 0);
		this.nivel.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y, p.z, 0, 1.1, 0, 0, 1);  // sin cantidad, el primer número es lo que se encoge: que quepa en el cielo de la máquina
		this.saltan(ParticleTypes.FLAME, p, 16, 0.08, 0.06);
		this.saltan(ParticleTypes.LARGE_SMOKE, p, 8, 0.1, 0.02);
		this.saltan(ParticleTypes.LAVA, p, 5, 0.05, 0);
		this.escribir(luz("¡Bum!  " + veces, ROJO), 0);
	}

	/** Quien juega cobra: el cohete se deshace en fuegos artificiales. @param chispas cuántas, o 0 si no ha ganado nada @param quieto cuántos tics se queda la cifra en la pantalla */
	public void cobra(String veces, int monedas, int chispas, int quieto) {
		this.vuelve = quieto;
		Vec3 p = this.cohete();
		this.ultimo = veces;
		this.pasar(Fase.FUERA);
		this.mover(0, 0);
		this.chispas(p, chispas);
		this.escribir(luz(veces, chispas > 0 ? VERDE : BLANCO).append(luz("  +¤" + monedas, ORO)), monedas);
	}

	public void tick() {
		this.t++;
		if (this.fase == Fase.FUERA && this.t >= this.vuelve) {
			this.pasar(Fase.LISTO);
			this.descansa();
		}
		if (this.fase == Fase.VUELA ? this.t % Puesto.PASO == 0 : this.fase == Fase.LISTO && this.t <= CRECE + Puesto.PASO) {
			this.mover(Puesto.LLEGA, Puesto.LLEGA);
		}
	}

	private void descansa() {
		this.escribir(this.ultimo == null ? luz("¡Despega!", VERDE) : luz("Último ", BLANCO).append(luz(this.ultimo, ORO)), 0);
	}

	// --- Dónde está --------------------------------------------------------------------------------------------------------

	/** El cohete, ahora mismo, un poco por delante. */
	public Vec3 cohete() {
		return this.sitio.en(0, this.fase == Fase.VUELA ? this.alto(this.t) : ABAJO, SALE + 2);
	}

	private Vec3 cola() {
		return this.cohete().add(0, -5 * TALLA / 16, 0);
	}
}
