package gg.calvos.craft.musica;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * Un instrumento que canta: un saxofón barítono o un violín. Cambia de nota como uno de verdad, sin resbalar: con las llaves o con los dedos en la cuerda.
 * Cada nota es otra grabación, con su timbre. Al pasar a la siguiente sin soltar, el tono salta en unas milésimas, el aire da un bache y la nueva entra con algo más de empuje (medido en solos de
 * saxofonistas); en el violín, si la anterior ha durado un poco, con su propio golpe de arco. Deslizarse es solo un adorno: entrar desde abajo, doblar un poco la nota,
 * sacudirla y dejarla caer al soltar. Solo cuando la canción lo pide resbala de verdad hasta otra nota ({@link #DESLIZA}), con la boca y las llaves a medio pisar. El saxofón, además, ruge cuanto más fuerte se sopla, como cuando se canta dentro de él.
 * Las grabaciones están en calvoscraft/timbres: en cada una va la nota sostenida y, detrás, tres veces su ataque ({@link #SOSTENIDA}); en la 0 del saxofón, el ruido de ocho llaves.
 */
public final class Voz implements Instrumento {
	/** Lo que mide cada cosa en la grabación, en muestras: la nota sostenida, un ataque, el silencio que va delante de él y el ruido de una llave. */
	private static final int SOSTENIDA = 149940, ATAQUE = 22050, HUECO = 882, LLAVE = 7056;
	private static final int ATAQUES = 3, LLAVES = 8;
	/** Muestras entre dos decisiones: 0,7 ms. */
	private static final int PASO = 32;
	private static final float DT = PASO / (float) HZ;
	/** En muestras: desde dónde está ya firme una nota sostenida, lo que dura el empalme al dar la vuelta en ella y lo que se mira para que las dos ondas coincidan. */
	private static final int FIRME = 7000, EMPALME = 5200, MIRA = 520;
	/** Entre cuántos sitios se elige al dar la vuelta, y lo que se suben las notas que se grabaron tocando suave. */
	private static final int PRUEBA = 6;
	private static final float SUAVES = 2.2387F;
	/** De decibelios a logaritmo natural. */
	private static final float DB = .1151293F;
	/** Lo más que ruge, de 0 a 1, en el golpe de una nota y al sostenerla: más arriba, lo que hay entre los armónicos suena tanto como ellos y la nota se rompe. */
	private static final float GOLPE = .34F, SOSTENIDO = .25F;
	/** Con qué fuerza y con cuánta sacudida empieza a rugir una nota sostenida, y los segundos que tarda en crecer y en irse: sube poco a poco y se queda en su tope. */
	private static final float RUGE_DESDE = .66F, SACUDE_DESDE = .3F, CRECE = .7F, AMAINA = .15F;
	/** Lo deprisa que se descontrola la caña al rugir, y cuántas muestras se adelanta o se retrasa. */
	private static final float LOCO = .03F, TIEMBLA = 11;
	/** En segundos: lo que tarda en seguir a la mano al deslizarse, lo que dura el paso de una grabación a otra por el camino y lo que tarda en posarse en la nota. */
	private static final float RESBALA = .012F, RELEVA = .055F, POSA = .07F;
	/** Lo que tarda la mano en decir por dónde va, en segundos: lo normal, lo menos y lo más. */
	private static final float CADA = .03F, CADA_MIN = .006F, CADA_MAX = .12F;

	/** En qué se diferencia un instrumento de otro, además de en sus grabaciones. De serie, el saxofón. */
	private static final class Caracter {
		/** Las notas que hay grabadas, de grave a aguda: las demás salen de la más cercana. */
		final int[] tomas;
		/** Lo que se sube entero, en decibelios, para que ninguno tape a los demás. */
		float gana = 8;
		/** Cuántos segundos tiene que durar una nota para que la siguiente, sin soltar, entre con su propio ataque. Las más seguidas van ligadas; en un saxofón, todas. Y lo que tarda el ataque en dar paso a la nota sostenida. */
		float articula = 1000, une = .1F;
		/** El silencio que queda entre la anterior y ese ataque, en segundos: el de la lengua, o el del arco al cambiar de sentido. */
		float corte;
		/** En semitonos: desde cuánto más abajo entra al empezar una frase, lo que eso varía, y desde cuánto dentro de ella. Y lo que baja al soltar. */
		float entra = .35F, varia = .75F, dentro = .12F, cede = .35F;
		/** En segundos: lo que tarda en cambiar de nota y lo que se añade por cada semitono. En decibelios, lo que baja el aire mientras tanto. Y cuánto suena la llave. */
		float cambia = .009F, salto = .0011F, bache = 4.5F, llave = .035F;
		/** El vibrato de una nota larga: cuándo empieza, en segundos, cuánto se mueve, en semitonos, y las veces por segundo. */
		float tarda = .38F, vibra = .16F, veces = 4.9F;
		/** Al sacudirla: cuánto se mueve, en semitonos. Y qué parte de lo que se mueve va hacia arriba, en el vibrato y al sacudir. */
		float sacude = .55F, arriba, sacudeArriba;
		/** Cuánto aire se oye, y si ruge. */
		float aire = 1;
		boolean ruge = true;
		/** Lo que tarda en irse al soltar, en segundos. Y si se deja caer: en cuánto cae, y si baja por las llaves o, como un dedo por la cuerda, sin escalones. */
		float seVa = .038F, cayendo = .36F;
		boolean escalones = true;

		private Caracter(int... tomas) {
			this.tomas = tomas;
		}

		static Caracter de(String clave) {
			return switch (clave) {
				case "violin" -> {
					// Su vibrato ya está en las grabaciones.
					Caracter c = new Caracter(55, 57, 60, 64, 67, 69, 72, 76, 79, 81, 84);
					c.gana = 1.8F;
					c.articula = .13F;
					// Su ataque es media nota de verdad: cuanto más dura, mejor.
					c.une = .3F;
					c.corte = .026F;
					c.entra = 0;
					c.varia = .05F;
					c.dentro = 0;
					c.cede = 0;
					c.cambia = .005F;
					c.salto = .0003F;
					c.bache = 2;
					c.llave = 0;
					c.vibra = 0;
					c.veces = 5.8F;
					c.sacude = .5F;
					c.arriba = c.sacudeArriba = .4F;
					c.aire = .1F;
					c.ruge = false;
					c.seVa = .06F;
					c.cayendo = .8F;
					c.escalones = false;
					yield c;
				}
				default -> new Caracter(IntStream.rangeClosed(37, 68).toArray());
			};
		}
	}

	private final Caracter caracter;
	private final Piano.Notas notas;
	private final Random azar;
	private final Ahogo ahogo;

	/** Lo que pide quien toca: la nota, lo que la dobla, la fuerza, cuánto sacude la mano y cuántos semitonos cae al soltar. Y las veces que ha empezado a soplar. */
	private volatile int nota = 50, cae, veces;
	private volatile float dobla, fuerza = .7F, sacude;
	private volatile boolean sopla;
	/** Si se desliza, hasta qué altura, y las veces que la mano ha dicho por dónde va. */
	private volatile boolean resbala;
	private volatile float meta;
	private volatile int avisos;

	/** Un trozo de grabación que suena: una nota sostenida, en la que se puede dar vueltas, o un ataque. */
	private final class Toma {
		final short[] x;
		final int nota, desde, hasta;
		final boolean fuerte, vuelve;
		/** Por dónde va, por dónde iba antes de dar la vuelta, y cuánto avanza en cada muestra. */
		double lee, leia, paso, dPaso;
		/** Lo que lleva de la vuelta, de 0 a 1; lo que pesa respecto a las demás y lo que eso cambia en cada muestra; y lo que se sube, a cuánto va y en cuántos segundos llega. */
		float cruce = 1, peso, cambia, gana = 1, dGana, ganaA = 1, tarda = .2F;
		/** Lo que se subía donde estaba antes de dar la vuelta, y lo que se parecen las dos ondas al encajar: 1, iguales. */
		float ganaba = 1, parecido;
		/** Si ya se va, la altura a la que se queda: así no resbala hacia la que llega. */
		float suya = Float.NaN;

		Toma(int nota, short[] x, boolean fuerte, int desde, int cuantas, boolean vuelve) {
			this.nota = nota;
			this.x = x;
			this.fuerte = fuerte;
			this.desde = desde;
			this.hasta = Math.min(desde + cuantas, x.length);
			this.lee = desde + 1;
			this.vuelve = vuelve;
		}

		/** La onda en ese punto, entre dos muestras. */
		float en(double donde) {
			int i = (int) donde;
			if (i <= this.desde || i + 2 >= this.hasta) {
				return 0;
			}
			float f = (float) (donde - i), a = this.x[i - 1], b = this.x[i], c = this.x[i + 1], d = this.x[i + 2];
			return b + .5F * f * (c - a + f * (2 * a - 5 * b + 4 * c - d + f * (3 * (b - c) + d - a)));
		}

		/** Las que se grabaron tocando suave se suben, para que al pasar de unas a otras no se note. */
		float sube() {
			return this.fuerte ? 1 : SUAVES;
		}

		boolean acabada() {
			return !this.vuelve && this.lee + 4 >= this.hasta || this.peso <= 0 && this.cambia < 0;
		}

		/** Busca por dónde entrar para que las dos ondas vayan a la vez. @param iguala si además hay que subirla o bajarla para que suene igual de fuerte */
		double encaja(Toma otra, double adonde, float suyaPaso, boolean iguala) {
			float vuelta = (float) (HZ / (440 * Math.pow(2, (this.nota - 69) / 12.0))), suyo = -Float.MAX_VALUE;
			double mejor = adonde;
			float aaM = 1, bbM = 1;
			int mira = Math.max(MIRA, (int) (1.6F * vuelta));
			for (float d = 0; d < vuelta; d += 1.5F) {
				float ab = 0, bb = 1, aa = 1;
				for (int k = 0; k < mira; k += 5) {
					float a = otra.en(otra.lee + k * otra.paso), b = this.en(adonde + d + k * suyaPaso);
					ab += a * b;
					bb += b * b;
					aa += a * a;
				}
				float c = ab / (float) Math.sqrt(bb);
				if (c > suyo) {
					suyo = c;
					mejor = adonde + d;
					aaM = aa;
					bbM = bb;
				}
			}
			if (iguala) {
				this.gana = Math.clamp((float) Math.sqrt(aaM / bbM) * otra.gana * otra.sube() / this.sube(), .4F, 2.6F);
			}
			this.parecido = suyo / (float) Math.sqrt(aaM);
			return mejor;
		}

		/** Se acaba lo sostenido: vuelve a un sitio de más atrás. De unos cuantos al azar, el que más se parece a lo que está sonando: así no se nota la costura. */
		private void volver() {
			double mejor = this.desde + FIRME * 2;
			float suyo = -Float.MAX_VALUE, sube = 1, subia = this.gana;
			for (int i = 0; i < PRUEBA; i++) {
				this.gana = subia;
				double donde = this.encaja(this, this.desde + FIRME * 2 + Voz.this.azar.nextFloat() * Math.max(0, this.hasta - this.desde - 4 * FIRME - 2 * EMPALME), (float) this.paso, true);
				float vale = this.parecido - .5F * Math.abs((float) Math.log(this.gana / subia));
				if (vale > suyo) {
					suyo = vale;
					mejor = donde;
					sube = this.gana;
				}
			}
			this.leia = this.lee;
			this.lee = mejor;
			this.ganaba = subia;
			this.gana = sube;
			this.tarda = .5F;
			this.cruce = 0;
		}

		void prepara(float altura) {
			double va = Math.pow(2, ((Float.isNaN(this.suya) ? altura : this.suya) - this.nota) / 12);
			this.paso = this.paso == 0 ? va : this.paso;
			this.dPaso = (va - this.paso) / PASO;
			this.dGana = (this.ganaA - this.gana) * (1 - (float) Math.exp(-DT / this.tarda)) / PASO;
			if (this.vuelve && this.cruce >= 1 && this.lee + (EMPALME + 2 * PASO) * this.paso + 4 > this.hasta) {
				this.volver();
			}
		}

		float muestra(float tembleque) {
			float s = this.en(this.lee + tembleque) * this.gana;
			this.paso += this.dPaso;
			this.lee += this.paso;
			if (this.cruce < 1) {
				float w = suave(this.cruce);
				s = s * w + this.en(this.leia + tembleque) * this.ganaba * (1 - w);
				this.leia += this.paso;
				this.cruce += 1F / EMPALME;
			}
			this.peso = Math.clamp(this.peso + this.cambia, 0, 1);
			this.gana += this.dGana;
			return s * suave(this.peso) * this.sube();
		}
	}

	private final List<Toma> tomas = new ArrayList<>(6);
	private Toma actual, llave;
	/** Si lo que suena es un ataque al que le falta su nota sostenida. */
	private boolean unir;
	private int ultimoAtaque, vistas, queda;
	private boolean sonando, suelta;
	/** Cuántos segundos hace que empezó la nota, que se soltó, que se sopló por última vez y que la mano no se mueve. */
	private float tNota, tSuelta, tFrase = 9, tQuieta;
	/** De qué nota viene el tono, a cuál va, cuánto hace que salió y cuánto tarda en llegar. */
	private float de, a, tCambio = 1, dura = .015F;
	/** Si acaba de deslizarse y aún no se ha posado en una nota; si este cambio de nota no lleva bache, porque viene de ahí; los semitonos por segundo que corre, y cuánto hace que cambió de grabación. */
	private boolean venia, liso;
	private float corre, relevo;
	/** Por dónde va al deslizarse, a cuántos semitonos por segundo, cuánto hace del último aviso de la mano, cada cuánto llegan y los que ya se han visto. */
	private float sigue, rumbo, sinAviso, cada = CADA;
	private int vistos;
	/** Los adornos del tono, en semitonos: lo que se dobla, desde cuánto más abajo entra y en cuántos segundos llega, y lo que se va él solo. */
	private float curva, entra, entraDura, deriva, derivaA;
	/** El vibrato: cuánto hay, por dónde va y lo deprisa que va esta vez. */
	private float vibrando, balanceo, compas = 1;
	/** La fuerza, sin saltos; el empujón del principio, lo que se ha ido al soltar, lo que esta nota suena más o menos que las demás y lo que baja por quedarse sin aire, en decibelios. Y lo que baja al soltar, en semitonos. */
	private float firme, empuje, ido, fantasma, ahogado, baja;
	/** El rugido: cuánto hay, el del golpe, lo que tarda en irse y el de la nota sostenida; por dónde va la voz que canta dentro del tubo y cómo es; y la lengua, que también tiembla. */
	private float ruge, rugeA, rugeCae, ronca, voz, vozHz = 90, vozDesvia, vozFuerza = 1, vozFuerzaA = 1, lengua, lenguaHz = 27, loco1, loco2;
	/** El volumen, los agudos, lo que tapa al soltar y el aire, con lo que cambia cada uno en una muestra; y los filtros. */
	private float nivel, dNivel, brillo = 1, dBrillo, tapa = 1, dTapa, soplido, dSoplido, ventolera, grave, cerrado, aire1, aire2, aire3;
	private volatile boolean callada = true;

	/** @param notas las grabaciones: cuando aún no ha llegado una, la nota espera */
	public Voz(String clave, Piano.Notas notas, long semilla) {
		this.caracter = Caracter.de(clave);
		this.notas = notas;
		this.azar = new Random(semilla);
		this.ahogo = new Ahogo(this.azar);
	}

	/** Si ese instrumento es de estos. */
	public static boolean es(String clave) {
		return clave.equals("saxofon") || clave.equals("violin");
	}

	/** Las que hay que tener abiertas, primero las que más se tocan. @param fuertes o las suaves, y con ellas el ruido de las llaves, que es la 0 */
	public static List<Integer> tomas(String clave, boolean fuertes) {
		Caracter c = Caracter.de(clave);
		int medio = (c.tomas[0] + c.tomas[c.tomas.length - 1]) / 2;
		IntStream llaves = fuertes || c.llave == 0 ? IntStream.empty() : IntStream.of(0);
		return IntStream.concat(Arrays.stream(c.tomas), llaves).boxed().sorted(Comparator.comparingInt(n -> Math.abs(n - medio))).toList();
	}

	/** La grabada más cercana a esa nota. */
	private int cercana(int n) {
		int mejor = this.caracter.tomas[0];
		for (int t : this.caracter.tomas) {
			mejor = Math.abs(t - n) < Math.abs(mejor - n) ? t : mejor;
		}
		return mejor;
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		if (que == NOTA || que == DESLIZA) {
			this.nota = Math.clamp(n, this.caracter.tomas[0] - 2, this.caracter.tomas[this.caracter.tomas.length - 1] + 2);
			this.dobla = que == NOTA ? dobla : 0;
			this.meta = this.nota + dobla;
			this.resbala = que == DESLIZA;
			this.fuerza = Math.clamp(fuerza, 0, 1);
			if (!this.sopla) {
				this.veces++;
			}
			this.avisos += que == DESLIZA ? 1 : 0;
			this.callada = false;
			this.sopla = true;
		} else if (que == PALANCA) {
			// Lo que la mano sacude: vibrato hondo y, del todo, rugido.
			this.sacude = Math.clamp(fuerza, 0, 1);
		} else {
			this.cae = que == CALLA ? Math.clamp(n, 0, 12) : 0;
			this.sopla = this.resbala = false;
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

	/** La nota sostenida de esa grabación. @return null si aún no se ha abierto */
	private Toma sostenida(int n, boolean fuerte) {
		short[] x = this.notas.de(n, fuerte);
		return x == null || x.length < SOSTENIDA ? null : new Toma(n, x, fuerte, 0, SOSTENIDA, true);
	}

	/** Lo que suena se va en ese rato, en segundos: llega otra cosa. */
	private void apartar(float en) {
		for (Toma t : this.tomas) {
			t.cambia = -1 / (en * HZ);
		}
	}

	/** Lo que suena se queda a esta altura mientras se va. */
	private void plantar() {
		float ahora = this.altura() + this.ocurre();
		for (Toma t : this.tomas) {
			t.suya = Float.isNaN(t.suya) ? ahora : t.suya;
		}
	}

	/** @param cuanto de 0 a 1; @param cae lo que tarda en irse, en segundos */
	private void rugir(float cuanto, float cae) {
		this.rugeA = Math.max(this.rugeA, cuanto);
		this.rugeCae = cae;
		// La voz canta otra nota, nunca la misma.
		this.vozHz = (float) (440 * Math.pow(2, (this.nota - 69) / 12.0));
		while (this.vozHz > 125) {
			this.vozHz /= 2;
		}
		this.vozHz *= (float) Math.pow(2, (this.al(2.4F) + (this.azar.nextBoolean() ? 4 : -3)) / 12);
	}

	/** Con la lengua o con el arco: una nota nueva, por su ataque. @param sigue si la anterior no se ha soltado @return si ya está abierta su grabación */
	private boolean atacar(boolean sigue) {
		int n = this.nota, grabada = this.cercana(n), cual = this.azar.nextInt(ATAQUES);
		boolean fuerte = this.fuerza > .5F;
		short[] x = this.notas.de(grabada, fuerte);
		if (x == null) {
			return false;
		}
		// Nunca el mismo dos veces seguidas.
		cual = cual == this.ultimoAtaque ? (cual + 1) % ATAQUES : cual;
		this.ultimoAtaque = cual;
		this.plantar();
		for (Toma t : this.tomas) {
			t.ganaA = t.gana *= (float) Math.exp(-this.ido * DB);
		}
		this.apartar(sigue ? this.caracter.corte > 0 ? .012F : .018F : .009F);
		this.actual = new Toma(grabada, x, fuerte, SOSTENIDA + HUECO + cual * (ATAQUE + HUECO), ATAQUE, false);
		this.actual.peso = this.actual.cambia = 1;
		this.actual.lee -= sigue ? this.caracter.corte * HZ : 0;
		this.tomas.add(this.actual);
		this.unir = true;
		this.de = this.a = n;
		this.tCambio = 1;
		this.venia = this.liso = false;
		this.curva = this.dobla;
		// Entra desde abajo: más, al empezar una frase y cuanto más fuerte; a veces, casi nada.
		boolean frase = this.tFrase > .22F;
		this.entra = frase ? this.caracter.entra + this.caracter.varia * this.azar.nextFloat() * this.fuerza : this.caracter.dentro * (1 + 1.7F * this.azar.nextFloat());
		this.entraDura = frase ? .07F + .07F * this.azar.nextFloat() : .04F;
		this.firme = sigue ? this.firme : this.fuerza;
		this.empuje = sigue ? .4F + .8F * this.azar.nextFloat() : 1;
		this.fantasma = this.al(.8F);
		this.tNota = this.tQuieta = this.ido = this.vibrando = this.baja = 0;
		this.rugeA = 0;
		this.ronca *= .4F;
		if (this.caracter.ruge && this.fuerza > .78F) {
			this.rugir((this.fuerza - .55F) * 2.1F, .11F + .2F * this.azar.nextFloat());
		} else if (this.caracter.ruge && this.fuerza > .6F && this.azar.nextInt(4) == 0) {
			this.rugir(.35F + .3F * this.azar.nextFloat(), .09F);
		}
		this.sonando = true;
		this.suelta = false;
		return true;
	}

	/** Pasado el ataque, sigue la misma nota, pero de las que se sostienen. */
	private void sostener() {
		Toma t = this.sostenida(this.actual.nota, this.firme > .5F);
		if (t == null) {
			return;
		}
		t.paso = this.actual.paso;
		t.lee = t.encaja(this.actual, FIRME + this.azar.nextInt(FIRME), (float) t.paso, true);
		float cruza = Math.min(.7F * this.caracter.une, .1F);
		t.tarda = 3 * cruza;
		this.apartar(cruza);
		t.cambia = 1 / (cruza * HZ);
		this.actual = t;
		this.tomas.add(t);
		this.unir = false;
	}

	/** Sin soltar: otra llave, otra nota. */
	private void cambiar(int n) {
		Toma t = this.sostenida(this.cercana(n), this.fuerza > .5F);
		if (t == null) {
			return;
		}
		float salto = Math.abs(n - this.a), corta = suave((.16F - this.tNota) / .1F);
		float ahora = this.altura();
		this.de = ahora;
		this.a = n;
		this.tCambio = 0;
		this.liso = false;
		this.dura = (this.caracter.cambia + this.caracter.salto * salto) * (1 + this.al(.25F));
		float paso = (float) Math.pow(2, (ahora + this.ocurre() - t.nota) / 12);
		t.lee = t.encaja(this.actual, FIRME * .55F + this.azar.nextInt(FIRME), paso, false);
		float cruza = this.dura * 1.25F + .006F;
		this.apartar(cruza);
		t.cambia = 1 / (cruza * HZ);
		this.tomas.add(t);
		this.actual = t;
		this.unir = false;
		// El empujón de la nueva y, en las rápidas, unas más que otras.
		this.empuje = (1.2F + 2.2F * this.azar.nextFloat()) * (1 - .6F * corta);
		this.fantasma = this.al(.7F + 1.3F * corta) - .8F * corta * this.azar.nextFloat();
		this.entra = this.azar.nextInt(5) == 0 && corta < .3F ? this.caracter.dentro * (2 + 2.5F * this.azar.nextFloat()) : 0;
		this.entraDura = .07F;
		this.tNota = this.tQuieta = 0;
		this.vibrando *= .3F;
		this.ventolera = 1;
		if (this.caracter.ruge && this.fuerza > .8F && this.azar.nextInt(3) == 0) {
			this.rugir(.5F + .4F * this.azar.nextFloat(), .12F);
		}
		// El ruido de la llave.
		short[] l = this.caracter.llave == 0 ? null : this.notas.de(0, false);
		if (l != null && l.length >= LLAVES * LLAVE && this.azar.nextInt(3) > 0) {
			this.llave = new Toma(60, l, true, this.azar.nextInt(LLAVES) * LLAVE, LLAVE, false);
			this.llave.peso = 1;
			this.llave.paso = 1.1 + .5 * this.azar.nextFloat();
			this.llave.gana = this.llave.ganaA = this.caracter.llave * (1 + 1.4F * this.azar.nextFloat());
		}
	}

	/** Hacia donde va la mano, sin escalones. Por el camino se pasa de una grabación a otra sin que se note: las dos van a la misma altura. */
	private void resbalar() {
		float antes = this.altura();
		if (!this.venia) {
			this.sigue = antes;
			this.cada = this.sinAviso = CADA;
		}
		this.sinAviso += DT;
		if (this.avisos != this.vistos) {
			// La mano avisa a saltos, en cada imagen o en cada mensaje: se va de uno a otro en lo que tarda en llegar el siguiente.
			this.vistos = this.avisos;
			this.cada += (Math.clamp(this.sinAviso, CADA_MIN, CADA_MAX) - this.cada) * .4F;
			this.sinAviso = 0;
			this.rumbo = (this.meta - this.sigue) / (1.1F * this.cada);
		}
		float paso = this.rumbo * DT;
		this.sigue = Math.abs(this.meta - this.sigue) <= Math.abs(paso) ? this.meta : this.sigue + paso;
		float va = antes + (this.sigue - antes) * (1 - (float) Math.exp(-DT / RESBALA));
		this.de = this.a = va;
		this.tCambio = 1;
		this.venia = this.liso = true;
		this.tQuieta = 0;
		this.corre += (Math.abs(va - antes) / DT - this.corre) * (1 - (float) Math.exp(-DT / .03F));
		this.relevo += DT;
		int cerca = this.cercana(Math.round(va));
		if (!this.unir && this.relevo > RELEVA && Math.abs(va - this.actual.nota) > Math.abs(va - cerca) + .7F) {
			Toma t = this.sostenida(cerca, this.firme > .5F);
			if (t != null) {
				t.lee = t.encaja(this.actual, FIRME + this.azar.nextInt(FIRME), (float) Math.pow(2, (va + this.ocurre() - cerca) / 12), true);
				t.tarda = .35F;
				this.apartar(RELEVA);
				t.cambia = 1 / (RELEVA * HZ);
				this.tomas.add(t);
				this.actual = t;
				this.relevo = 0;
			}
		}
	}

	/** Ya ha llegado: se posa en la nota, o salta a ella si no es donde estaba. */
	private void posarse(int n) {
		this.venia = false;
		if (Math.abs(n - this.a) < 1.7F) {
			this.de = this.altura();
			this.a = n;
			this.tCambio = 0;
			this.dura = POSA;
		} else {
			this.a = Math.round(this.a);
		}
	}

	/** De una nota a otra: el centro del tono, sin adornos. */
	private float altura() {
		return this.de + (this.a - this.de) * suave(this.tCambio / this.dura);
	}

	/** Los adornos del tono, en semitonos. */
	private float ocurre() {
		float e = this.entra > 0 && this.entraDura > 0 ? this.entra * (1 - suave((this.tNota - .012F) / this.entraDura)) : 0;
		float sacude = Math.min(1, 2 * this.sacude), arriba = this.caracter.arriba + (this.caracter.sacudeArriba - this.caracter.arriba) * sacude, baja = this.vibrando * (.5F - .5F * (float) Math.cos(2 * Math.PI * this.balanceo) - arriba);
		return this.curva - e - baja + this.deriva - this.baja - this.ahogo.semitonos();
	}

	private void calcular() {
		boolean sopla = this.sopla;
		if (this.veces != this.vistas && this.atacar(false)) {
			this.vistas = this.veces;
		}
		if (!sopla && this.sonando && !this.suelta) {
			this.suelta = true;
			this.tSuelta = 0;
			this.baja = 0;
			this.ahogado = this.ahogo.decibelios();
			this.ahogo.corta();
		}
		if (!this.sonando) {
			this.nivel = this.dNivel = 0;
			this.tFrase += DT;
			return;
		}
		this.corre *= (float) Math.exp(-DT / .06F);
		if (!this.suelta && this.resbala) {
			this.resbalar();
		} else if (!this.suelta && this.venia) {
			this.posarse(this.nota);
		}
		if (!this.suelta && !this.resbala && this.nota != Math.round(this.a) && this.tCambio >= this.dura && (this.tNota < this.caracter.articula || !this.atacar(true))) {
			this.cambiar(this.nota);
		}
		this.tNota += DT;
		this.tCambio += DT;
		this.tFrase = this.suelta ? this.tFrase + DT : 0;
		if (this.unir && this.tNota > this.caracter.une) {
			this.sostener();
		}
		float k = 1 - (float) Math.exp(-DT / .022F);
		float antes = this.curva;
		this.curva += (this.dobla - this.curva) * k;
		this.tQuieta = Math.abs(this.curva - antes) < 1.5F * DT ? this.tQuieta + DT : 0;
		this.firme += (this.fuerza - this.firme) * (1 - (float) Math.exp(-DT / .07F));
		if (!this.suelta) {
			this.ahogo.sopla(this.firme, DT);
			this.ahogado = this.ahogo.decibelios();
		}
		if (this.azar.nextInt(140) == 0) {
			this.derivaA = this.al(.05F);
		}
		this.deriva += (this.derivaA - this.deriva) * .006F;
		// El vibrato llega tarde, baja de la nota y vuelve, y corre un poco más al final.
		float hondo = this.caracter.vibra * (1 + this.firme) * suave((this.tNota - this.caracter.tarda) / .7F) * suave(this.tQuieta / .2F);
		hondo = Math.max(hondo, this.caracter.sacude * this.sacude);
		this.vibrando += ((this.suelta ? 0 : hondo) - this.vibrando) * (1 - (float) Math.exp(-DT / .09F));
		if (this.balanceo >= 1) {
			this.balanceo -= 1;
			this.compas = 1 + this.al(.06F);
		}
		this.balanceo += (this.caracter.veces + .7F * suave((this.tNota - .5F) / 1.5F) + this.sacude) * this.compas * DT;
		float ola = (float) Math.cos(2 * Math.PI * this.balanceo) * Math.min(1, this.vibrando / .3F);

		// El rugido: el del golpe se va solo, y el de la nota sostenida depende de lo fuerte que se sople y de lo que se sacuda. Manda el mayor: nunca se suman.
		this.rugeA *= (float) Math.exp(-DT / Math.max(.02F, this.rugeCae));
		float pide = this.suelta || !this.caracter.ruge ? 0 : SOSTENIDO * (1 - this.ahogo.cuanto()) * Math.clamp(Math.max((this.firme - RUGE_DESDE) / (1 - RUGE_DESDE), .9F * (this.sacude - SACUDE_DESDE) / (1 - SACUDE_DESDE)), 0, 1);
		this.ronca += (pide - this.ronca) * (1 - (float) Math.exp(-DT / (pide > this.ronca ? CRECE : AMAINA)));
		float meta = this.suelta || !this.caracter.ruge ? 0 : Math.max(GOLPE * Math.min(1, 1.2F * this.rugeA), this.ronca);
		if (this.tNota < .03F) {
			meta *= .3F;
		}
		this.ruge += (meta - this.ruge) * (1 - (float) Math.exp(-DT / .018F));
		if (this.azar.nextInt(24) == 0) {
			this.vozDesvia = this.al(.07F);
			this.vozFuerzaA = 1 + this.al(.6F);
			this.lenguaHz = 26 + this.al(7);
		}

		this.vozFuerza += (this.vozFuerzaA - this.vozFuerza) * .12F;
		this.empuje *= (float) Math.exp(-DT / .13F);
		// El bache del cambio de nota, y los agudos, que tardan algo más en volver.
		float bache = this.liso ? 0 : this.tCambio < .2F ? (float) Math.exp(-Math.pow((this.tCambio - this.dura * .6F) / (this.dura * .75F + .004F), 2)) : 0;
		float tapon = this.liso ? 0 : this.tCambio < .3F ? (float) Math.exp(-Math.max(0, this.tCambio - this.dura * .5F) / .022F) * (this.tCambio < this.dura * .5F ? this.tCambio / (this.dura * .5F) : 1) : 0;
		this.ventolera *= (float) Math.exp(-DT / .03F);
		// Con las llaves a medio pisar, el sonido se ahoga un poco por el camino.
		float ahoga = Math.min(1, this.corre / 10);
		this.ventolera = Math.max(this.ventolera, .3F * ahoga);
		float db = -10 * (1 - this.firme) * (1 - .25F * this.firme) + this.empuje + this.fantasma - this.caracter.bache * bache + .9F * ola - 1.8F * ahoga - this.ahogado;
		float claro = (this.actual.fuerte ? -2 + 9 * (this.firme - .6F) : -5 + 11 * this.firme) + .7F * this.empuje - 5.5F * tapon - 4 * ahoga + 1.3F * ola - 6 * this.ahogo.cuanto();
		float tapa = 1;
		if (this.suelta) {
			this.tSuelta += DT;
			if (this.cae > 0) {
				// Se deja caer: baja cada vez más deprisa, y el volumen se va después.
				float u = this.tSuelta / this.caracter.cayendo, cuanto = this.cae * (.35F * u + .75F * u * u), pisa = (float) Math.floor(cuanto);
				this.baja = this.caracter.escalones ? .6F * (pisa + suave((cuanto - pisa - .35F) / .4F)) + .4F * cuanto : cuanto;
				this.ido = 9 * suave(u) + 75 * Math.max(0, u - .85F) * Math.max(0, u - .85F) * 4 + 30 * Math.max(0, u - .9F);
				tapa = 1 - .62F * suave(u);
			} else {
				float cu = Math.min(1, this.tSuelta / .13F);
				this.ido = 8.686F * ((float) Math.sqrt(this.tSuelta * this.tSuelta + .0009F) - .03F) / this.caracter.seVa;
				this.baja = this.caracter.cede * cu * cu;
				tapa = 1 - .9F * suave(cu * 1.1F);
			}
		}
		float altura = this.altura() + this.ocurre();
		this.tomas.removeIf(Toma::acabada);
		for (Toma t : this.tomas) {
			t.prepara(altura);
		}
		float nivel = (float) Math.exp((db + this.caracter.gana - this.ido) * DB) / 32768;
		this.nivel = this.tNota <= DT * 1.5F && this.tFrase == 0 && this.nivel == 0 ? nivel : this.nivel;
		this.dNivel = (nivel - this.nivel) / PASO;
		this.dBrillo = ((float) Math.exp(claro * DB) - this.brillo) / PASO;
		this.dTapa = (tapa - this.tapa) / PASO;
		float aire = this.caracter.aire * (.006F + .012F * (1 - this.firme) + .05F * this.ventolera * (.4F + .6F * this.firme) + .03F * this.ruge + .03F * this.ahogo.cuanto()) * (float) Math.exp(-this.ido * DB);
		this.dSoplido = (aire - this.soplido) / PASO;
		if (this.suelta && this.ido > 62) {
			this.sonando = false;
			this.tomas.clear();
			this.ruge = this.rugeA = this.ronca = 0;
			this.llave = null;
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
			float s = 0, tembleque = 0, abre = 1;
			if (this.ruge > .004F) {
				// Se canta otra nota dentro del tubo y la caña se vuelve loca: cada vibración llega un poco antes o un poco después, y los graves apenas se enteran, pero los agudos se deshacen.
				float h = Math.min(1, this.ruge), r = this.azar.nextFloat() * 2 - 1;
				this.voz += this.vozHz * (1 + this.vozDesvia) / HZ;
				this.voz -= this.voz >= 1 ? 1 : 0;
				this.loco1 += LOCO * (r - this.loco1);
				this.loco2 += LOCO * (this.loco1 - this.loco2);
				this.lengua += this.lenguaHz * (1 + 4 * this.vozDesvia) / HZ;
				this.lengua -= this.lengua >= 1 ? 1 : 0;
				float canta = (float) Math.sin(2 * Math.PI * this.voz), bate = (float) Math.sin(2 * Math.PI * this.lengua);
				tembleque = h * TIEMBLA * (this.loco2 * 11 + .55F * canta * this.vozFuerza) ;
				abre = 1 + h * (.26F * this.vozFuerza * canta + .3F * bate * this.vozFuerza + 2.6F * this.loco2);
			}
			for (int k = 0; k < this.tomas.size(); k++) {
				s += this.tomas.get(k).muestra(tembleque);
			}
			s *= abre;
			this.nivel += this.dNivel;
			this.brillo += this.dBrillo;
			this.tapa += this.dTapa;
			this.soplido += this.dSoplido;
			this.grave += .215F * (s - this.grave);
			s = this.grave + (s - this.grave) * this.brillo;
			s *= this.nivel;
			if (this.ruge > .004F) {
				s += Math.min(1, this.ruge) * ((float) Math.tanh(s * 1.9F) / 1.9F - s);
			}
			// El aire: turbulento, y solo mientras la caña está abierta.
			float r = this.azar.nextFloat() * 2 - 1;
			this.aire1 += .3F * (r - this.aire1);
			this.aire2 += .3F * (this.aire1 - this.aire2);
			this.aire3 += .09F * (this.aire2 - this.aire3);
			s += (this.aire2 - this.aire3) * 1.8F * this.soplido * (.35F + 2.6F * Math.min(.5F, Math.abs(s)));
			if (this.llave != null) {
				s += this.llave.muestra(0) / 32768;
				this.llave = this.llave.acabada() ? null : this.llave;
			}
			this.cerrado += this.tapa * (s - this.cerrado);
			izq[i] = der[i] = this.cerrado + jadeo;
		}
		this.callada = !this.sonando && !this.sopla && !this.ahogo.jadea();
	}
}
