package gg.calvos.craft.ciudad;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que hace un cerdo desde que se coloca en la salida hasta que vuelve a su cajón, escrito de antemano: en cada tic, dónde está, hacia dónde mira, qué gesto hace y a quién sigue con la cabeza.
 * Se escribe en orden, paso a paso: se da la vuelta, corre, salta al podio… Como ya se sabe cuándo llega a cada sitio, cada gesto empieza justo a tiempo.
 */
public final class GuionCerdo {
	/** Los juegos muestran dónde está algo con estos tics de retraso: lo que depende del sitio, como un salto, empieza esos tics más tarde. */
	public static final int RETRASO = 2;
	/** Lo que corre hacia el podio y de vuelta, en bloques por tic, y lo que tarda en coger esa velocidad y en dejarla. */
	private static final double VELOZ = 0.36, LENTO = 0.09, LLEGA = 0.19;
	private static final int ARRANCA = 8, FRENA = 6;
	/** En cuántos trozos se mide cada tramo de un camino. */
	private static final int TROZOS = 24;
	/** Lo que sube al saltar al podio, por encima de la recta: así libra el cristal y el canto de su escalón. */
	private static final double BRINCO = 2.6;
	private static final float ESTE = -90, SUR = 0, OESTE = 90, NORTE = 180;
	/** Del gesto de saltar, en tics: cuándo deja el suelo, cuándo lo toca y cuándo acaba. */
	private static final float DESPEGA = tics("despega"), ATERRIZA = tics("aterriza"), ACABA = Esqueleto.de("cerdo1").dura("salta") * 20;
	/** Los gestos que se repiten mientras duran. */
	private static final Set<String> SEGUIDOS = Set.of("barro", "celebra");

	private final MesasCasino.Pista pista;
	private final int cual;
	private final Vec3[] sitios;
	private final float[] miran, ritmos;
	private final String[] gestos;
	/** A qué cerdo sigue con la cabeza, o -1. */
	private final int[] siguen;
	/** Hasta qué tic está escrito dónde está, y cuánto lleva de la vuelta que da en su cajón. */
	private int va;
	private double vuelta;

	private static float tics(String marca) {
		return Esqueleto.de("cerdo1").marca("salta", marca) * 20;
	}

	/** Empieza en su cajón, mirando a la taquilla. @param dura en tics */
	public GuionCerdo(MesasCasino.Pista pista, int cual, int dura) {
		this.pista = pista;
		this.cual = cual;
		this.sitios = new Vec3[dura + 1];
		this.miran = new float[dura + 1];
		this.ritmos = new float[dura + 1];
		this.gestos = new String[dura + 1];
		this.siguen = new int[dura + 1];
		Arrays.fill(this.siguen, -1);
		this.sitios[0] = pista.enRedondo(cual, 0);
		this.miran[0] = OESTE;
	}

	/** El último tic en el que ya se sabe dónde está. */
	public int va() {
		return this.va;
	}

	private void paso(Vec3 p, float mira) {
		if (this.va < this.sitios.length - 1) {
			float antes = this.miran[this.va++];
			this.sitios[this.va] = p;
			this.miran[this.va] = antes + Mth.wrapDegrees(mira - antes);
		}
	}

	/** Se queda donde está hasta ese tic. */
	public GuionCerdo hasta(int tic) {
		while (this.va < Math.min(tic, this.sitios.length - 1)) {
			this.paso(this.sitios[this.va], this.miran[this.va]);
		}
		return this;
	}

	/** Lo hace desde ese tic hasta el otro, en lugar de lo que ya hubiera escrito. */
	public GuionCerdo hace(double desde, double hasta, String gesto, float ritmo) {
		for (int i = Math.max(0, (int) Math.round(desde)); i < Math.min(this.gestos.length, Math.round(hasta)); i++) {
			this.gestos[i] = gesto;
			this.ritmos[i] = ritmo;
		}
		return this;
	}

	/** Entre esos tics, sigue con la cabeza a otro cerdo. */
	public GuionCerdo sigue(int desde, int hasta, int quien) {
		if (desde < Math.min(hasta, this.siguen.length)) {
			Arrays.fill(this.siguen, desde, Math.min(hasta, this.siguen.length), quien);
		}
		return this;
	}

	/** El salto de quien está en el aire entre esos dos momentos. @return cuándo ha acabado de posarse */
	private double vuela(double sale, double cae) {
		float ritmo = (float) ((ATERRIZA - DESPEGA) / (cae - sale));
		double desde = sale + RETRASO - DESPEGA / ritmo, acaba = desde + ACABA / ritmo;
		this.hace(desde, acaba, "salta", ritmo);
		return acaba;
	}

	// --- Los pasos ---------------------------------------------------------------------------------------------------

	/** Da la vuelta en su cajón, andando en redondo. @param hasta en vueltas: 0,25, mirando a la grada; 0,5, a la pista; 1, otra vez a la taquilla */
	public GuionCerdo gira(double hasta, int tics) {
		double de = this.vuelta;
		for (int i = 1; i <= tics; i++) {
			double a = de + (hasta - de) * i / tics;
			this.paso(this.pista.enRedondo(this.cual, a), (float) (OESTE - 360 * a));
		}
		this.vuelta = hasta % 1;
		return this;
	}

	/**
	 * Corre la carrera entera, hasta parar en su cajón.
	 * @param cuando en qué tic de la carrera pasa por cada punto de la pista
	 * @param donde por dónde va en cada tic
	 * @param cae dónde tropieza, o 0
	 * @param levantarse lo que tarda en levantarse, en tics
	 */
	public GuionCerdo carrera(DoubleUnaryOperator cuando, DoubleUnaryOperator donde, int tics, double cae, int levantarse) {
		int sale = this.va;
		for (int i = 1; i <= tics; i++) {
			double s = donde.applyAsDouble(i);
			this.paso(this.pista.en(this.cual, s), this.pista.rumbo(s));
			if (this.pista.enBarro(s)) {
				this.hace(this.va + RETRASO, this.va + RETRASO + 1, "barro", 1);
			}
		}
		for (double s : this.pista.saltos()) {
			this.vuela(sale + cuando.applyAsDouble(s - MesasCasino.Pista.VUELA), sale + cuando.applyAsDouble(s + MesasCasino.Pista.VUELA));
		}
		if (cae > 0) {
			double c = sale + cuando.applyAsDouble(cae) + RETRASO;
			this.hace(c, c + levantarse, "tropieza", 1);
		}
		this.vuelta = 0;
		return this;
	}

	/** Lo que tarda a su paso del cajón, cuando ya mira a la pista, al pie del podio. */
	public int alPodio(int puesto) {
		return tics(largo(this.camino(this.pista.enRedondo(this.cual, 0.5), ESTE, this.pista.alPie(puesto), NORTE)));
	}

	/** Y del pie del podio a su cajón. */
	public int aCasa(int puesto) {
		return tics(largo(this.camino(this.pista.alPie(puesto), SUR, this.pista.enRedondo(this.cual, 0), OESTE)));
	}

	/** Del cajón al pie del podio y, de un salto, a su escalón, de cara a la grada. @param hasta en qué tic llega al pie @param salto en tics @return cuándo ha acabado de posarse */
	public int sube(int puesto, int hasta, int salto) {
		this.corre(this.pista.alPie(puesto), NORTE, hasta);
		return this.salta(this.pista.podio(puesto), SUR, salto);
	}

	/** De un salto a la pista y, corriendo, a su cajón. */
	public GuionCerdo baja(int puesto, int salto) {
		this.salta(this.pista.alPie(puesto), SUR, salto);
		this.vuelta = 0;
		return this.corre(this.pista.enRedondo(this.cual, 0), OESTE, 0);
	}

	private int salta(Vec3 a, float mira, int tics) {
		Vec3 de = this.sitios[this.va];
		float g = this.miran[this.va], gira = mira - Mth.wrapDegrees(g);
		int acaba = (int) Math.ceil(this.vuela(this.va, this.va + tics));
		for (int i = 1; i <= tics; i++) {
			double u = (double) i / tics;
			this.paso(de.lerp(a, u).add(0, BRINCO * 4 * u * (1 - u), 0), g + gira * (float) u);
		}
		return acaba;
	}

	/** Corre hasta ahí, saltando de frente la valla que haya en medio, y llega mirando hacia ese lado. @param hasta en qué tic llega, o 0 si va a su paso */
	private GuionCerdo corre(Vec3 a, float mira, int hasta) {
		List<Vec3> camino = this.camino(this.sitios[this.va], this.miran[this.va], a, mira);
		double largo = largo(camino), hecho = 0, recorrido = 0;
		int tics = hasta > this.va ? hasta - this.va : tics(largo), k = 1;
		double veloz = (largo - LENTO * ARRANCA / 2 - LLEGA * FRENA / 2) / (tics - (ARRANCA + FRENA) / 2.0), vuela = -1;
		for (int i = 1; i <= tics; i++) {
			double t = i - 0.5;
			recorrido += t < ARRANCA ? LENTO + (veloz - LENTO) * t / ARRANCA : t > tics - FRENA ? LLEGA + (veloz - LLEGA) * (tics - t) / FRENA : veloz;
			while (k < camino.size() - 1 && hecho + camino.get(k).distanceTo(camino.get(k - 1)) < recorrido) {
				hecho += camino.get(k).distanceTo(camino.get(k - 1));
				k++;
			}
			Vec3 de = camino.get(k - 1), hacia = camino.get(k), p = de.lerp(hacia, Math.clamp((recorrido - hecho) / Math.max(1e-6, hacia.distanceTo(de)), 0, 1));
			double sube = this.pista.sobreValla(p.x);
			this.paso(p.add(0, sube, 0), rumbo(hacia.subtract(de)));
			if (sube > 0 && vuela < 0) {
				vuela = this.va - 0.5;
			} else if (sube == 0 && vuela >= 0) {
				this.vuela(vuela, this.va - 0.5);
				vuela = -1;
			}
		}
		return this;
	}

	private static int tics(double largo) {
		return (int) Math.ceil((largo - LENTO * ARRANCA / 2 - LLEGA * FRENA / 2) / VELOZ + (ARRANCA + FRENA) / 2.0);
	}

	private static float rumbo(Vec3 hacia) {
		return (float) Math.toDegrees(Math.atan2(-hacia.x, hacia.z));
	}

	private static Vec3 frente(float mira) {
		double a = Math.toRadians(mira);
		return new Vec3(-Math.sin(a), 0, Math.cos(a));
	}

	/** Dos curvas con la valla en medio, que se cruza de frente. */
	private List<Vec3> camino(Vec3 de, float miraDe, Vec3 a, float miraA) {
		List<Vec3> l = new ArrayList<>(List.of(de));
		for (double valla : this.pista.entreMedias(de.x, a.x)) {
			double lado = Math.signum(a.x - de.x), cerca = lado * (MesasCasino.Pista.VUELA + 0.1), z = this.pista.paso(this.cual, lado);
			float mira = lado > 0 ? ESTE : OESTE;
			curva(l, miraDe, new Vec3(valla - cerca, de.y, z), mira);
			curva(l, mira, new Vec3(valla + cerca, de.y, z), mira);
			miraDe = mira;
		}
		curva(l, miraDe, new Vec3(a.x, de.y, a.z), miraA);
		return l;
	}

	private static void curva(List<Vec3> l, float miraDe, Vec3 a, float miraA) {
		Vec3 de = l.getLast();
		double d = de.distanceTo(a) * 0.45;
		Vec3 b = de.add(frente(miraDe).scale(d)), c = a.subtract(frente(miraA).scale(d));
		for (int i = 1; i <= TROZOS; i++) {
			double u = (double) i / TROZOS, v = 1 - u;
			l.add(de.scale(v * v * v).add(b.scale(3 * v * v * u)).add(c.scale(3 * v * u * u)).add(a.scale(u * u * u)));
		}
	}

	private static double largo(List<Vec3> l) {
		double d = 0;
		for (int i = 1; i < l.size(); i++) {
			d += l.get(i).distanceTo(l.get(i - 1));
		}
		return d;
	}

	// --- Hacerlo ------------------------------------------------------------------------------------------------------

	/** Lo pone como esté en ese tic. */
	public void poner(int tic) {
		int i = Math.min(tic, this.va);
		this.pista.llevar(this.cual, this.sitios[i], this.miran[i]);
		this.pista.hacer(this.cual, this.gestos[tic], this.ritmos[tic]);
		this.pista.seguir(this.cual, this.siguen[tic]);
	}

	/** Si en ese tic va corriendo por el suelo. */
	public boolean corre(int tic) {
		int i = Math.min(tic, this.va);
		return i > 0 && this.sitios[i].distanceToSqr(this.sitios[i - 1]) > 0.02 && this.sitios[i].y == this.sitios[i - 1].y;
	}

	/** Si en ese tic toca ese momento de ese gesto: cuando pisa, cuando se pega el golpe… Son las marcas de herramientas/criaturas/cerdo.py. */
	public boolean toca(int tic, String gesto, String marca) {
		if (!gesto.equals(this.gestos[tic])) {
			return false;
		}
		int desde = tic;
		while (desde > 0 && gesto.equals(this.gestos[desde - 1])) {
			desde--;
		}
		Esqueleto e = Esqueleto.de("cerdo1");
		double paso = this.ritmos[tic] / 20, t = (tic - desde) * paso - e.marca(gesto, marca);
		if (SEGUIDOS.contains(gesto)) {
			t %= e.dura(gesto);
		}
		return t >= 0 && t < paso;
	}
}
