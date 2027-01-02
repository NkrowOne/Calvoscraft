package gg.calvos.craft.musica;

import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Una gaita. Son grabaciones de una de verdad (calvoscraft/timbres/gaita): el puntero, que se toca, y los dos bordones, el roncón y el ronquillo, que suenan siempre con él.
 * El aire no viene de la boca, sino de un odre: el puntero no se puede callar entre dos notas, así que los dedos saltan de una a otra, y dos iguales se separan con otra muy breve.
 * Al soltar, los bordones aguantan un rato con el aire que queda; si no se sigue tocando, el odre se vacía, y caen y tiemblan hasta callar.
 */
public final class Gaita implements Instrumento {
	/** Las notas grabadas del puntero; de cada una hay dos. */
	private static final int[] PUNTERO = {71, 72, 74, 76, 77, 79, 81, 83, 84};
	/** Las de los bordones: dos octavas y una por debajo del do del puntero. */
	private static final int RONCON = 48, RONQUILLO = 60;
	private static final float DT = Tubo.DT;
	/** Lo que suena cada tubo. */
	private static final float SUENA = .86F, SUENA_RONCON = .17F, SUENA_RONQUILLO = .16F;
	/** En segundos: lo que tarda un dedo en abrir o cerrar un agujero, lo que tarda la altura en llegar, y lo que se apaga el puntero al soltar. */
	private static final float DEDO = .006F, LLEGA = .0022F, CIERRA = .034F;
	/** En segundos: lo que dura un adorno, y cuánto hace como mucho que se soltó una nota para que volver a tocarla sea repetirla. */
	private static final float ADORNO = .038F, REPITE = .14F;
	/** En segundos: lo que aguantan los bordones sin tocar y lo que tarda entonces el odre en vaciarse; lo que tarda en vaciarse de golpe, y en llenarse. */
	private static final float AGUANTA = .9F, SE_VACIA = .8F, DE_GOLPE = 1.6F, SE_LLENA = .045F;
	/** Al vaciarse: cuántos semitonos caen el puntero y los bordones, las veces por segundo que tiemblan, y con qué parte del aire calla el puntero. */
	private static final float CAE_EL_PUNTERO = 7, CAEN_LOS_BORDONES = 6, TIEMBLA = 5.3F, CALLA_ANTES = .36F;

	private final Piano.Notas notas;
	private final Random azar;
	private final Tubo puntero, roncon, ronquillo;

	// Las órdenes de quien toca, y las veces que ha empezado una nota.
	private volatile int nota = 72, veces;
	private volatile float dobla;
	private volatile boolean sopla, desinfla;

	/** Si el puntero suena; la nota que se toca, la que tienen puesta los dedos, que puede ser un adorno, y los segundos que le faltan a este. */
	private boolean abierto;
	private int tocada = -1, puesta = 72, vistas;
	private float adorno;
	/** En segundos: lo que lleva la nota, lo que hace que calló el puntero y lo que lleva quieta la mano. */
	private float tNota, tCallado = 9, tQuieta;
	/** La altura del puntero, sin saltos, y lo que dobla la mano. */
	private float altura = 72, curva;
	/** El aire del odre, de 0 a 1; lo que llevan sonando los bordones, en segundos, y si se está vaciando de golpe. */
	private float aire, tBordon;
	private boolean golpe;
	/** El brazo no aprieta siempre igual: por dónde va la presión, hacia dónde y cuándo cambia. Y lo que se aparta esta nota, en semitonos. */
	private float brazo, brazoA, brazoFalta, aparta;
	/** El vibrato de los dedos: cuánto hay y por dónde va. */
	private float vibra, vuelta;
	/** El volumen del puntero y el de los bordones, con lo que cambian en cada muestra; y el aire que se escapa. */
	private float nivel, dNivel, bordon, dBordon, escape, dEscape, a1, a2, a3;
	private int queda;
	private volatile boolean callada = true;

	/** @param notas las grabaciones: cuando aún no ha llegado una, la nota espera */
	public Gaita(Piano.Notas notas, long semilla) {
		this.notas = notas;
		this.azar = new Random(semilla);
		this.puntero = new Tubo(this.azar);
		this.roncon = new Tubo(this.azar);
		this.ronquillo = new Tubo(this.azar);
	}

	/** Las que hay que tener abiertas, primero las que más se tocan. @param segundas o las primeras; con las segundas van los bordones */
	public static List<Integer> tomas(boolean segundas) {
		List<Integer> l = new java.util.ArrayList<>(segundas ? List.of(RONCON, RONQUILLO) : List.of());
		java.util.Arrays.stream(PUNTERO).boxed().sorted(Comparator.comparingInt(n -> Math.abs(n - 77))).forEach(l::add);
		return l;
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		if (que == NOTA || que == DESLIZA) {
			this.nota = n;
			this.dobla = dobla;
			if (!this.sopla) {
				this.veces++;
			}
			this.callada = this.desinfla = false;
			this.sopla = true;
		} else if (que == CALLA) {
			this.desinfla = n > 0;
			this.sopla = false;
		}
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	private static float suave(float x) {
		x = Math.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	private static int cercana(int n) {
		int mejor = PUNTERO[0];
		for (int t : PUNTERO) {
			mejor = Math.abs(t - n) < Math.abs(mejor - n) ? t : mejor;
		}
		return mejor;
	}

	/** La nota de la escala que va justo encima, o debajo si no hay más. */
	private static int vecina(int n) {
		for (int t : PUNTERO) {
			if (t > n) {
				return t;
			}
		}
		return PUNTERO[PUNTERO.length - 2];
	}

	/** Los dedos ponen esa nota. @param arranca si el puntero estaba callado @return si ya está abierta su grabación */
	private boolean pone(int n, boolean arranca) {
		int grabada = cercana(n);
		boolean una = this.azar.nextBoolean();
		short[] x = this.notas.de(grabada, una);
		x = x == null ? this.notas.de(grabada, !una) : x;
		if (x == null) {
			return false;
		}
		if (arranca) {
			this.altura = n + this.curva;
			this.puntero.prepara(this.altura);
			// Con el odre ya lleno, la caña responde antes.
			this.puntero.arranca(x, grabada, this.aire > .9F ? 260 : 0, .0015F);
		} else {
			this.puntero.sigue(x, grabada, DEDO * (.8F + .4F * this.azar.nextFloat()));
		}
		this.puesta = n;
		return true;
	}

	/** Otra nota. */
	private void toca(int n) {
		boolean arranca = !this.abierto, repite = n == this.tocada && (!arranca || this.tCallado < REPITE);
		int antes = repite ? this.azar.nextInt(5) < 3 || n <= 72 ? vecina(n) : 72 : 0;
		// Un gaitero adorna los saltos, pero no todos, ni cuando va deprisa.
		if (!repite && Math.abs(n - this.tocada) > 2 && (arranca ? this.tCallado > .4F : this.tNota > .2F) && this.azar.nextInt(4) == 0) {
			antes = vecina(n);
		}
		if (!this.pone(antes == 0 ? n : antes, arranca)) {
			return;
		}
		this.vistas = this.veces;
		this.adorno = antes == 0 ? 0 : ADORNO * (.85F + .35F * this.azar.nextFloat());
		this.tocada = n;
		this.abierto = true;
		this.tNota = 0;
		this.aparta = .03F * (float) this.azar.nextGaussian();
		this.vibra *= .2F;
	}

	/** Los bordones empiezan con la primera nota, uno detrás de otro. */
	private void despierta() {
		short[] a = this.notas.de(RONCON, false), b = this.notas.de(RONQUILLO, false);
		if (a == null || b == null) {
			return;
		}
		this.ronquillo.arranca(b, RONQUILLO, this.azar.nextInt(2000), .05F);
		this.roncon.arranca(a, RONCON, this.azar.nextInt(2000), .11F);
		this.tBordon = 0;
	}

	private void calcular() {
		boolean sopla = this.sopla;
		if (sopla && (this.veces != this.vistas || this.nota != this.tocada)) {
			this.toca(this.nota);
		} else if (!sopla && this.abierto && !this.desinfla) {
			this.abierto = false;
			this.tCallado = 0;
			this.puntero.aparta(CIERRA);
		}
		this.tNota += DT;
		this.tCallado = this.abierto ? 0 : this.tCallado + DT;
		if (this.adorno > 0) {
			this.adorno -= DT;
			if (this.adorno <= 0 && this.abierto) {
				this.pone(this.tocada, false);
			}
		}

		// El odre.
		if (sopla && this.abierto) {
			if (!this.roncon.suena()) {
				this.despierta();
			}
			this.golpe = false;
			this.aire += (1 - this.aire) * (1 - (float) Math.exp(-DT / SE_LLENA));
		} else if (this.desinfla) {
			this.golpe = true;
			this.aire -= DT / DE_GOLPE;
		} else if (this.tCallado > AGUANTA) {
			this.aire -= DT / SE_VACIA;
		}
		this.tBordon += DT;
		float falta = 1 - Math.clamp(this.aire, 0, 1), tiembla = falta * (float) Math.sin(2 * Math.PI * TIEMBLA * this.aire * (this.golpe ? DE_GOLPE : SE_VACIA)) * (sopla ? 0 : 1);
		if (this.golpe && this.abierto && this.aire < CALLA_ANTES) {
			this.abierto = false;
			this.puntero.aparta(.06F);
		}
		if (this.aire <= 0) {
			this.aire = 0;
			this.roncon.aparta(.02F);
			this.ronquillo.aparta(.02F);
		}

		// El brazo.
		this.brazoFalta -= DT;
		if (this.brazoFalta <= 0) {
			this.brazoFalta = .25F + .7F * this.azar.nextFloat();
			this.brazoA = Math.clamp((float) this.azar.nextGaussian(), -1.6F, 1.6F);
		}
		this.brazo += (this.brazoA - this.brazo) * (1 - (float) Math.exp(-DT / .22F));

		// Los dedos.
		float antes = this.curva;
		this.curva += (this.dobla - this.curva) * (1 - (float) Math.exp(-DT / .012F));
		this.tQuieta = Math.abs(this.curva - antes) < .8F * DT ? this.tQuieta + DT : 0;
		this.altura += (this.puesta - this.altura) * (1 - (float) Math.exp(-DT / LLEGA));
		float hondo = this.abierto ? suave((this.tNota - .5F) / .6F) * suave(this.tQuieta / .25F) : 0;
		this.vibra += (hondo - this.vibra) * (1 - (float) Math.exp(-DT / .08F));
		this.vuelta += (5.5F + .35F * this.brazo) * DT;
		this.vuelta -= (int) this.vuelta;
		// Con el dedo se tapa un poco un agujero de más abajo: la nota baja algo y se apaga, y vuelve.
		float tapa = this.vibra * (.5F - .5F * (float) Math.cos(2 * Math.PI * this.vuelta));
		float cae = this.golpe ? 1 : .35F, sube = this.tBordon < .5F && sopla ? -1.5F * (float) Math.exp(-this.tBordon / .07F) : 0;
		this.puntero.prepara(this.altura + this.curva + this.aparta + .022F * this.brazo - .17F * tapa - cae * CAE_EL_PUNTERO * falta * falta * (sopla ? 0 : 1) + .9F * tiembla);
		float grave = -cae * CAEN_LOS_BORDONES * falta * falta * (sopla ? 0 : 1) + .5F * tiembla + sube;
		this.roncon.prepara(RONCON + grave + .012F * this.brazo);
		this.ronquillo.prepara(RONQUILLO + grave * 1.1F - .014F * this.brazo + .016F);

		float paso = Math.abs(this.altura - this.puesta), bache = Math.min(1, paso * .8F);
		float suena = SUENA * (float) Math.exp((.45F * this.brazo - 1.1F * tapa - 2.2F * bache) * .1151293F) * (float) Math.sqrt(Math.max(.05F, 1 - .9F * falta * falta * (sopla ? 0 : 1)));
		this.nivel = this.nivel == 0 ? suena : this.nivel;
		this.dNivel = (suena - this.nivel) / Tubo.PASO;
		float fondo = suave(this.aire * 1.25F) * (float) Math.exp(-.3F * this.brazo * .1151293F);
		this.dBordon = (fondo - this.bordon) / Tubo.PASO;
		// El aire que se escapa al apretar el odre y al vaciarse.
		float fuga = sopla && this.tBordon < .12F ? .012F * suave(this.tBordon / .02F) * (1 - this.tBordon / .12F) : !sopla && falta > 0 && this.aire > 0 ? .006F * suave(falta * 2) * suave(this.aire * 4) : 0;
		this.dEscape = (fuga - this.escape) / Tubo.PASO;
		this.callada = !sopla && !this.abierto && this.aire <= 0 && !this.puntero.suena() && !this.roncon.suena();
		if (this.callada) {
			this.nivel = this.bordon = this.dNivel = this.dBordon = this.escape = this.dEscape = 0;
			this.desinfla = false;
		}
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		for (int i = 0; i < cuantas; i++) {
			if (this.queda == 0) {
				this.calcular();
				this.queda = Tubo.PASO;
			}
			this.queda--;
			if (this.callada) {
				izq[i] = der[i] = 0;
				continue;
			}
			this.nivel += this.dNivel;
			this.bordon += this.dBordon;
			this.escape += this.dEscape;
			float p = this.puntero.muestra() * this.nivel, r = this.roncon.muestra() * this.bordon * SUENA_RONCON, q = this.ronquillo.muestra() * this.bordon * SUENA_RONQUILLO;
			if (this.escape > 1e-5F) {
				this.a1 += .28F * (this.azar.nextFloat() * 2 - 1 - this.a1);
				this.a2 += .28F * (this.a1 - this.a2);
				this.a3 += .05F * (this.a2 - this.a3);
				p += (this.a2 - this.a3) * this.escape * 3;
			}
			// El roncón cae sobre un hombro; el ronquillo, hacia el otro lado.
			izq[i] = p + r * 1.15F + q * .9F;
			der[i] = p + r * .85F + q * 1.1F;
		}
	}
}
