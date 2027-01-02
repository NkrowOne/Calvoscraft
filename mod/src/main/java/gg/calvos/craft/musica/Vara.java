package gg.calvos.craft.musica;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * Una trompeta que se desliza como la vara de un trombón. Suenan notas grabadas de una de verdad, y la mano las acelera o las frena: la altura, el timbre y el aire se mueven juntos,
 * sin escalones y sin que nada se corte. Cada clic empieza una nota nueva, por su ataque y ya afinada.
 * Las grabaciones están en calvoscraft/timbres: pasado el principio ({@link #LLANA}) se sostienen a una altura exacta y siempre igual de fuertes, para dar vueltas en ellas.
 */
public final class Vara implements Instrumento {
	/** Muestras entre dos decisiones: 1,5 ms. */
	private static final int PASO = 64;
	private static final float DT = PASO / (float) HZ;
	/** En muestras: lo que dura el empalme al dar la vuelta y lo que se mira para que las dos ondas coincidan. Y entre cuántos sitios se elige al darla. */
	private static final int EMPALME = 4200, MIRA = 520, PRUEBA = 8;
	/** De decibelios a logaritmo natural. */
	private static final float DB = .1151293F;
	/** Al soltar: cuánto tarda en empezar a irse y lo deprisa que se va, en segundos. En un cuarto de segundo ya no se oye. */
	private static final float AGUANTA = .04F, SE_VA = .045F;
	/** Lo que tarda en irse una nota cuando otra empieza encima, y en cambiar de grabación al quedarse lejos de la que suena, en segundos. */
	private static final float PISA = .011F, CAMBIA = .24F;
	/** A cuántos semitonos de la que suena merece la pena cambiar de grabación, y el rato que la mano lleva quieta. */
	private static final float LEJOS = 2.6F, QUIETA = .09F;

	/** Las notas que hay grabadas, de la más grave a la más aguda, de dos en dos semitonos; y desde dónde se sostiene una grabación, en muestras. */
	private static final int GRAVE = 55, AGUDA = 79, LLANA = 13230;
	/** A partir de qué fuerza se usan las que se tocaron fuerte. */
	private static final float FUERTE = .5F;
	/** Lo que tarda la altura en seguir a la mano, en segundos. */
	private static final float SIGUE = .008F;
	/** Desde cuánto más abajo ataca y cuánto cae al soltar, en centésimas de semitono. */
	private static final float ENTRA = 18, CEDE = 20;
	/** Lo que tarda en aparecer el sonido tocando muy suave, en segundos: el golpe de la lengua casi no se nota. */
	private static final float SUAVE = .05F;
	/** El vibrato de una nota larga con la mano quieta: cuándo empieza, en segundos, cuánto se mueve, en centésimas de semitono, y las veces por segundo. */
	private static final float TARDA = .75F, VIBRA = 11, VECES = 5.2F;
	/** Lo que se sube entero, en decibelios, para que ningún instrumento tape a los demás. */
	private static final float GANA = 4.3F;
	/** Si se deja caer al soltar, en cuántos segundos. */
	private static final float CAYENDO = .36F;

	private final Piano.Notas notas;
	private final Random azar;
	private final Ahogo ahogo;

	// Las órdenes de quien toca.
	private volatile float pide = 67, fuerza = .6F;
	private volatile boolean sopla;
	/** Cuántas veces se ha empezado una nota, y cuántos semitonos se deja caer la última. */
	private volatile int veces, cae;

	/** Una grabación que suena: por dónde va y, mientras da la vuelta, por dónde iba. */
	private final class Toma {
		private final short[] x;
		private final int nota;
		/** Si es de las que se grabaron tocando fuerte. */
		private final boolean fuerte;
		private double lee, leia, paso, dPaso;
		private float cruce = 1;
		/** Cuánto se oye, de 0 a 1, y cuánto cambia en cada muestra. */
		private float peso, cambia;
		/** Lo que le quedaba de volumen cuando otra nota ha empezado encima. */
		private float queda = 1;
		/** Lo que se parecen las dos ondas al encajar: 1, iguales. */
		private float parecido;

		Toma(int nota, boolean fuerte, short[] x, double lee) {
			this.nota = nota;
			this.fuerte = fuerte;
			this.x = x;
			this.lee = lee;
		}

		/** Lo que dura una vibración, en muestras. */
		private float vuelta() {
			return HZ / (440 * (float) Math.pow(2, (this.nota - 69) / 12F));
		}

		private boolean sostiene() {
			return this.lee >= LLANA;
		}

		private float en(double donde) {
			int i = (int) donde;
			if (i < 1 || i + 2 >= this.x.length) {
				return 0;
			}
			float f = (float) (donde - i), a = this.x[i - 1], b = this.x[i], c = this.x[i + 1], d = this.x[i + 2];
			return b + .5F * f * (c - a + f * (2 * a - 5 * b + 4 * c - d + f * (3 * (b - c) + d - a)));
		}

		/** Entre ese sitio y una vibración más allá, donde la onda se parece más a la que está sonando en la otra. */
		private double encaja(Toma otra, double adonde) {
			float vuelta = this.vuelta(), suyo = -Float.MAX_VALUE, aa = 1;
			double mejor = adonde;
			for (float d = 0; d < vuelta; d += 1.5F) {
				float ab = 0, bb = 1;
				aa = 1;
				for (int k = 0; k < MIRA; k += 5) {
					float a = otra.en(otra.lee + k * otra.paso), b = this.en(adonde + d + k * this.paso);
					ab += a * b;
					aa += a * a;
					bb += b * b;
				}
				float c = ab / (float) Math.sqrt(bb);
				if (c > suyo) {
					suyo = c;
					mejor = adonde + d;
				}
			}
			this.parecido = suyo / (float) Math.sqrt(aa);
			return mejor;
		}

		/** Se acaba lo grabado: vuelve a un sitio de más atrás. De unos cuantos al azar, el que más se parece a lo que está sonando: así no se nota la costura. */
		private void volver() {
			double mejor = LLANA;
			float suyo = -Float.MAX_VALUE;
			for (int i = 0; i < PRUEBA; i++) {
				double donde = this.encaja(this, Vara.this.enLoLlano(this.x, .5F));
				if (this.parecido > suyo) {
					suyo = this.parecido;
					mejor = donde;
				}
			}
			this.leia = this.lee;
			this.lee = mejor;
			this.cruce = 0;
		}

		/** A qué velocidad se lee ahora, y la vuelta atrás en lo sostenido cuando se acaba. */
		private void prepara(float altura) {
			double va = Math.pow(2, (altura - this.nota) / 12);
			this.paso = this.paso == 0 ? va : this.paso;
			this.dPaso = (va - this.paso) / PASO;
			if (this.cruce >= 1 && this.lee + (EMPALME + 2 * PASO) * this.paso + 4 > this.x.length) {
				this.volver();
			}
		}

		private float muestra() {
			float s = this.en(this.lee);
			this.paso += this.dPaso;
			this.lee += this.paso;
			if (this.cruce < 1) {
				float w = suave(this.cruce);
				s = s * w + this.en(this.leia) * (1 - w);
				this.leia += this.paso;
				this.cruce += 1F / EMPALME;
			}
			this.peso = Math.clamp(this.peso + this.cambia, 0, 1);
			return s * suave(this.peso) * this.queda;
		}
	}

	private final List<Toma> tomas = new ArrayList<>(4);
	private Toma actual;
	/** La nota que se ha atacado la última vez: si se repite, suena con otra grabación. */
	private int ultima = -1;
	private int vistas;
	private boolean sonando, suelta, espera;
	private final Desliza desliza = new Desliza(SIGUE, true);
	/** La altura de ahora. */
	private float p = 67;
	/** Los segundos que lleva la nota, los que hace que se soltó y los que lleva la mano quieta. */
	private float tNota, tSuelta, tQuieta;
	private float firme, desafina, deriva, derivaA, ola, balanceo, compas = 1, vibrando;
	/** Lo que se ha ido ya al soltar y lo que falta porque se acaba el aire, en decibelios. */
	private float ido, ahogado;
	/** El volumen y el brillo de ahora, y cuánto cambian en cada muestra. */
	private float nivel, dNivel, brillo = 1, dBrillo, tapa = 1, dTapa, lp, lp2;
	private int queda;
	private volatile boolean callada = true;

	/** Si ese instrumento es de estos. */
	public static boolean es(String clave) {
		return clave.equals("trompeta");
	}

	/** Las notas que hay grabadas: primero, las que más se tocan. */
	public static List<Integer> tomas() {
		int medio = (GRAVE + AGUDA) / 2;
		return IntStream.rangeClosed(GRAVE, AGUDA).filter(n -> (n - GRAVE) % 2 == 0).boxed().sorted((a, b) -> Math.abs(a - medio) - Math.abs(b - medio)).toList();
	}

	public Vara(Piano.Notas notas, long semilla) {
		this.notas = notas;
		this.azar = new Random(semilla);
		this.ahogo = new Ahogo(this.azar);
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		if (que == NOTA || que == DESLIZA) {
			this.pide = n + dobla;
			this.fuerza = Math.clamp(fuerza, 0, 1);
			if (!this.sopla) {
				this.veces++;
			}
			this.callada = false;
			this.sopla = true;
		} else if (que == CALLA) {
			this.cae = Math.clamp(n, 0, 12);
			this.sopla = false;
		}
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	private float al(float amplitud) {
		return (this.azar.nextFloat() * 2 - 1) * amplitud;
	}

	private static float suave(float x) {
		x = Math.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	/** Un sitio en lo sostenido de una grabación. @param parte hasta dónde, de 0 a 1 */
	private double enLoLlano(short[] x, float parte) {
		return LLANA + this.azar.nextFloat() * parte * Math.max(0, x.length - LLANA - 4 * EMPALME);
	}

	/** La grabada más cercana a esa altura. @param menos una que no se quiere repetir, o -1 */
	private int cercana(float altura, int menos) {
		int mejor = GRAVE;
		for (int n = GRAVE; n <= AGUDA; n += 2) {
			if (n != menos && Math.abs(n - altura) < Math.abs(mejor - altura) || mejor == menos) {
				mejor = n;
			}
		}
		return mejor;
	}

	/** Las demás se van en este tiempo, en segundos. */
	private void apartar(float en) {
		for (Toma t : this.tomas) {
			t.cambia = -1 / (en * HZ);
		}
	}

	/** Una nota nueva, por su ataque. @return si ya está abierta su grabación */
	private boolean atacar() {
		float altura = this.pide;
		// Si se repite la misma, otra grabación de al lado: nadie ataca dos veces igual.
		int nota = this.cercana(altura, Math.abs(this.ultima - altura) < 1.2F ? this.ultima : -1);
		boolean fuerte = this.fuerza > FUERTE;
		short[] x = this.notas.de(nota, fuerte);
		if (x == null || x.length < LLANA + 4 * EMPALME) {
			return false;
		}
		float queda = (float) Math.exp(-this.ido * DB);
		for (Toma t : this.tomas) {
			t.queda *= queda;
		}
		this.apartar(PISA);
		this.actual = new Toma(nota, fuerte, x, 1);
		this.actual.peso = this.actual.cambia = 1;
		this.tomas.add(this.actual);
		this.ultima = nota;
		this.p = altura;
		this.desliza.pon(altura);
		this.firme = this.fuerza;
		this.desafina = -ENTRA * (.7F + .6F * this.azar.nextFloat());
		this.tNota = this.tQuieta = this.ido = this.vibrando = 0;
		this.sonando = true;
		this.suelta = false;
		return true;
	}

	/** Lejos de la grabación que suena, el timbre ya no es el suyo: con la mano quieta, pasa poco a poco a la de ahora. */
	private void cambiar() {
		int nota = this.cercana(this.p, -1);
		short[] x = nota == this.actual.nota ? null : this.notas.de(nota, this.actual.fuerte);
		if (x == null || x.length < LLANA + 4 * EMPALME) {
			return;
		}
		Toma t = new Toma(nota, this.actual.fuerte, x, 0);
		t.prepara(this.p);
		t.lee = t.encaja(this.actual, this.enLoLlano(x, .3F));
		this.apartar(CAMBIA);
		t.cambia = 1 / (CAMBIA * HZ);
		this.actual = t;
		this.tomas.add(t);
	}

	/** La altura va donde la mano. */
	private void seguir() {
		float antes = this.p;
		this.p = this.desliza.ve(this.pide, DT);
		this.tQuieta = Math.abs(this.p - antes) < 2.5F * DT ? this.tQuieta + DT : 0;
	}

	/** El vibrato: llega solo en las notas largas, con la mano quieta, y nunca es dos veces igual. */
	private float vibrato() {
		float meta = this.suelta ? 0 : suave((this.tNota - TARDA) / .6F) * suave(this.tQuieta / .25F);
		this.vibrando += (meta - this.vibrando) * (1 - (float) Math.exp(-DT / (meta > this.vibrando ? .12F : .05F)));
		if (this.balanceo >= 1) {
			this.balanceo -= 1;
			this.compas = 1 + this.al(.07F);
		}
		this.balanceo += VECES * this.compas * DT;
		return this.vibrando * (float) Math.sin(2 * Math.PI * this.balanceo);
	}

	/** Hacia dónde van la altura, el volumen y el brillo en el próximo milisegundo y medio. */
	private void calcular() {
		boolean sopla = this.sopla;
		if (this.veces != this.vistas) {
			this.vistas = this.veces;
			this.espera = true;
		}
		if (this.espera && this.atacar()) {
			this.espera = false;
		}
		if (!sopla) {
			this.espera = false;
			if (this.sonando && !this.suelta) {
				this.suelta = true;
				this.tSuelta = 0;
				this.ahogo.corta();
			}
		}
		if (!this.sonando) {
			this.nivel = this.dNivel = 0;
			return;
		}
		this.tNota += DT;
		this.seguir();
		this.firme += (this.fuerza - this.firme) * (1 - (float) Math.exp(-DT / .06F));
		float cae = 0;
		if (!this.suelta) {
			this.ahogo.sopla(this.firme, DT);
			this.ahogado = this.ahogo.decibelios();
			cae = this.ahogo.semitonos();
		}
		if (!this.suelta && this.actual.sostiene() && this.tomas.size() == 1 && this.tQuieta > QUIETA && Math.abs(this.p - this.actual.nota) > LEJOS) {
			this.cambiar();
		}
		this.desafina *= (float) Math.exp(-DT / .03F);
		if (this.azar.nextInt(70) == 0) {
			this.derivaA = this.al(4.5F);
		}
		this.deriva += (this.derivaA - this.deriva) * .012F;
		this.ola += DT * (5.4F + this.al(3));
		float vibra = this.vibrato(), cents = this.desafina + this.deriva + VIBRA * vibra - 100 * cae;
		// El aire nunca es constante, y el vibrato también se oye en el volumen.
		float db = GANA - 17 * (1 - this.firme) * (1 - .25F * this.firme) + .5F * (float) Math.sin(this.ola) * suave((this.tNota - .3F) / .5F) + .5F * vibra - this.ahogado;
		float claro = .9F * vibra + (this.actual.fuerte ? -2.5F + 11 * (this.firme - .5F) : -9 + 18 * this.firme) - 7 * this.ahogo.cuanto();
		// Muy suave, el ataque casi no se nota.
		float entra = SUAVE * (1 - this.firme) * (1 - this.firme);
		db += 8.686F * (float) Math.log(Math.max(1e-4F, suave((this.tNota + .0005F) / (entra + .0015F))));
		float tapa = 1;
		if (this.suelta) {
			this.tSuelta += DT;
			if (this.cae > 0) {
				// Se deja caer: baja cada vez más deprisa, y el volumen se va después.
				float u = this.tSuelta / CAYENDO;
				cents -= 100 * this.cae * (.35F * u + .75F * u * u);
				this.ido = 9 * suave(u) + 300 * Math.max(0, u - .85F) * Math.max(0, u - .85F) + 30 * Math.max(0, u - .9F);
				tapa = 1 - .62F * suave(u);
			} else {
				float cede = Math.min(1, this.tSuelta / .16F);
				this.ido = 8.686F * ((float) Math.sqrt(this.tSuelta * this.tSuelta + AGUANTA * AGUANTA) - AGUANTA) / SE_VA;
				cents -= CEDE * cede * cede;
				tapa = 1 - .93F * suave(cede * 1.1F);
			}
		}
		float altura = this.p + cents / 100;
		this.tomas.removeIf(t -> t.peso <= 0 && t.cambia < 0);
		for (Toma t : this.tomas) {
			t.prepara(altura);
		}
		float meta = (float) Math.exp((db - this.ido) * DB) / 32768;
		// Lo que suena debajo de un ataque ya lleva lo suyo: el volumen nuevo entra de golpe, con la grabación.
		this.nivel = this.tNota <= DT * 1.5F ? meta : this.nivel;
		this.dNivel = (meta - this.nivel) / PASO;
		this.dBrillo = ((float) Math.exp(claro * DB) - this.brillo) / PASO;
		// Al soltar, antes se van los agudos.
		this.dTapa = (tapa - this.tapa) / PASO;
		if (this.suelta && this.ido > 62) {
			this.sonando = false;
			this.tomas.clear();
		}
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		for (int i = 0; i < cuantas; i++) {
			if (this.queda == 0) {
				this.calcular();
				this.queda = PASO;
			}
			this.queda--;
			float jadeo = this.ahogo.bocanada();
			if (!this.sonando) {
				izq[i] = der[i] = jadeo;
				continue;
			}
			float s = 0;
			for (Toma t : this.tomas) {
				s += t.muestra();
			}
			this.nivel += this.dNivel;
			this.brillo += this.dBrillo;
			this.tapa += this.dTapa;
			// Por encima de 1700 Hz, más o menos brillo.
			this.lp += .215F * (s - this.lp);
			s = this.lp + (s - this.lp) * this.brillo;
			this.lp2 += this.tapa * (s - this.lp2);
			izq[i] = der[i] = this.lp2 * this.nivel + jadeo;
		}
		this.callada = !this.sonando && !this.sopla && !this.ahogo.jadea();
	}
}
