package gg.calvos.craft.musica;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Un acordeón: cada tecla abre el paso del aire a varias lengüetas de metal, que nunca están afinadas igual del todo. De ahí sale su temblor.
 * Las teclas no dan fuerza, la da el fuelle, que empuja todo lo que suena a la vez y al llegar al final cambia de sentido.
 * La mano derecha toca la melodía, de nota en nota y sin huecos entre ellas; la izquierda, los bajos y los acordes ({@link Bajos}).
 * Las teclas y los acordes están grabados de un acordeón de verdad, y también lo que se oye al soltarlos. Los bajos se calculan con lo medido en otro y, mientras se abren las grabaciones, todo lo demás (timbres/LICENCIAS.txt).
 */
public final class Acordeon implements Instrumento {
	/** Los botones de la mano izquierda, cada uno con su grupo de doce desde el do: acordes mayores, menores, bajos y acordes de séptima. Desde GRAVE, las teclas de la derecha. */
	public static final int MAYOR = 0, MENOR = 12, BAJO = 24, SEPTIMA = 36, BOTONES = 48, GRAVE = 53, AGUDA = 89;
	/** Los registros: qué lengüetas suenan con cada tecla. Se eligen con PEDAL. */
	public static final int MUSETTE = 0, BANDONEON = 1, LLENO = 2;
	private static final int SELLO = 0x4C454E31, VUELTA = 2048, TROZO = 32;
	private static final float VOLUMEN = .155F, IZQUIERDA = .62F;
	/** Lo que tarda el fuelle en dar la vuelta, en segundos, y lo que espera como poco entre dos vueltas. */
	private static final float GIRA = .014F, VUELVE = .04F, DESCANSA = 1.5F;
	/** En segundos: lo que se juntan dos notas seguidas, lo que tarda una lengüeta en pararse al soltar la tecla y al soltarla del todo, y lo más que aguanta sola la mano izquierda. */
	private static final float JUNTA = .018F, PARA = .0085F, SUELTA_SUAVE = .05F, SOLA = 1.3F;
	/** Y lo que tarda en abrirse el paso a una grabada. */
	private static final float ENTRA = .005F;

	/** Las grabaciones que hay: la nota, desde qué muestra se repite mientras no se suelta y lo que mide esa vuelta. */
	private static final int[][] TOMAS = {
		{59, 34190, 26912}, {62, 48479, 19693}, {66, 45769, 33124}, {67, 63777, 27104}, {69, 59144, 14353}, {71, 73284, 15101},
		{72, 71757, 13398}, {74, 71497, 13480}, {76, 20944, 62543}, {78, 74581, 19369}, {79, 78989, 18651}, {81, 68632, 24346},
		{83, 67012, 13915}, {84, 73501, 34965}, {86, 40292, 17758}, {88, 33106, 58106}, {91, 14008, 49597}
	};
	/** En muestras: dónde se oye ya la nota en cada grabación, cuánto antes se empieza y lo que dura el empalme al dar la vuelta. */
	private static final int LLEGA = 1323, ANTES = 560, EMPALME = 1500;
	/** Lo que suenan las grabaciones, y lo que se oye al soltar una tecla. */
	private static final float GRABADA = .56F, AL_SOLTAR = .35F;
	/** El filtro que separa el cuerpo del sonido de los agudos, que son los que crecen con el fuelle: 1,8 kHz. */
	private static final float CUERPO = .226F;

	/** @param cuando a partir de qué muestra */
	private record Gesto(byte que, int n, float fuerza, long cuando) {
	}

	/** Una vuelta de la onda de una lengüeta: con mucho aire, más brillante; con poco, más apagada. */
	private record Onda(float[] clara, float[] oscura, float cents) {
	}

	/** @param notas de la más grave a la más aguda */
	private record Medidas(int[] notas, Onda[] largas, Onda[] cortas, Onda[][] bajos) {
	}

	private static final class Lengueta {
		final Onda onda;
		final float fuerza, izq, der;
		final double paso;
		double fase;

		Lengueta(Onda onda, double hz, float fuerza, float lugar, double fase) {
			this.onda = onda;
			this.paso = hz / HZ;
			this.fuerza = fuerza;
			this.izq = (float) Math.cos((lugar + 1) * Math.PI / 4);
			this.der = (float) Math.sin((lugar + 1) * Math.PI / 4);
			this.fase = fase;
		}
	}

	/** Una lengüeta grabada. */
	private static final class Toma {
		final short[] nota, fin;
		final int desde, vuelta;
		final double paso;
		final float fuerza, izq, der;
		/** Por dónde va, y por dónde va lo que se oye al soltar: -1, si aún no se ha soltado. */
		double va = LLEGA - ANTES, acaba = -1;
		float cuerpo, queda;

		Toma(short[] nota, short[] fin, int[] vuelta, double paso, float fuerza, float lugar) {
			this.nota = nota;
			this.fin = fin;
			this.desde = vuelta[1];
			this.vuelta = vuelta[2];
			this.paso = paso;
			this.fuerza = fuerza;
			this.izq = (float) Math.cos((lugar + 1) * Math.PI / 4);
			this.der = (float) Math.sin((lugar + 1) * Math.PI / 4);
		}

		private static float lee(short[] x, double i) {
			int j = (int) i;
			if (j < 1 || j + 2 >= x.length) {
				return 0;
			}
			float r = (float) (i - j), c = x[j - 1], d = x[j], e = x[j + 1], f = x[j + 2], u = (e - c) / 2, v = (f - d) / 2, w = d - e;
			return (d + r * (u + r * (-3 * w - 2 * u - v + r * (2 * w + u + v)))) / 32768;
		}

		/** @param afina lo que va más despacio con más aire; @param brillo cuánto se oyen los agudos */
		float sigue(double afina, float brillo) {
			float s = lee(this.nota, this.va);
			double falta = this.desde + this.vuelta - this.va;
			if (falta < EMPALME) {
				s += (lee(this.nota, this.va - this.vuelta) - s) * (float) (1 - falta / EMPALME);
			}
			this.va += this.paso * afina;
			if (this.va >= this.desde + this.vuelta) {
				this.va -= this.vuelta;
			}
			this.cuerpo += CUERPO * (s - this.cuerpo);
			return this.cuerpo + (s - this.cuerpo) * brillo;
		}

		/** Lo que se oye al soltar. */
		float suelta() {
			float s = lee(this.fin, this.acaba) * this.queda;
			this.acaba += this.paso;
			return s;
		}

		boolean acabada() {
			return this.acaba >= this.fin.length - 3;
		}
	}

	private static final class Voz {
		final int n;
		final List<Lengueta> suenan = new ArrayList<>();
		/** O, si son grabadas, estas. */
		final List<Toma> tomas = new ArrayList<>();
		/** Lo que tarda en arrancar: una lengüeta grave pesa más. */
		final float arranca;
		/** Cuánto vibra, y lo de la medida anterior. */
		float vibra = .05F, antes;
		/** Cuánto le queda antes de soltarla, en segundos, y lo que tarda entonces en pararse. */
		float queda = Float.MAX_VALUE, para = PARA;
		boolean suelta;

		Voz(int n, float arranca) {
			this.n = n;
			this.arranca = arranca;
		}
	}

	private static Medidas medidas;

	private final Piano.Notas notas;
	private final Queue<Gesto> cola = new ConcurrentLinkedQueue<>();
	private final List<Voz> voces = new ArrayList<>();
	private final Random azar = new Random();
	private int registro = MUSETTE;
	private float aire = .62F, presion, acento, pulso, claro, antesClaro, hueco, hace = 9, sentido = 1, soplo, soplo2, golpe, golpe1, golpe2, cuerpo;
	private boolean gira;
	/** Las muestras que se han calculado: así se sabe cuándo toca lo que se pide con antelación. */
	private volatile long hechas;
	private final List<Gesto> esperan = new ArrayList<>();
	/** Para dibujarlo: lo abierto que está el fuelle, de 0 a 1, y el aire que lleva. */
	private volatile float abierto = .25F, lleva;
	private volatile boolean callada = true;

	/** @param notas las grabaciones: fuerte, lo que se oye al soltar */
	public Acordeon(Piano.Notas notas) {
		this.notas = notas;
	}

	/** Las notas que hay grabadas. */
	public static List<Integer> tomas() {
		return Arrays.stream(TOMAS).map(t -> t[0]).toList();
	}

	/** Lee las medidas y calcula las ondas: conviene antes de tocar. */
	public static synchronized Medidas preparar() {
		if (medidas == null) {
			try (InputStream e = Acordeon.class.getResourceAsStream("/calvoscraft/timbres/acordeon.lenguetas")) {
				medidas = leer(new DataInputStream(new BufferedInputStream(e)));
			} catch (IOException mal) {
				throw new UncheckedIOException(mal);
			}
		}
		return medidas;
	}

	private static Medidas leer(DataInputStream e) throws IOException {
		if (e.readInt() != SELLO) {
			throw new IOException("No son las medidas de un acordeón");
		}
		int[] notas = new int[e.readUnsignedByte()];
		Onda[] largas = new Onda[notas.length], cortas = new Onda[notas.length];
		for (int i = 0; i < notas.length; i++) {
			notas[i] = e.readByte();
			float a = e.readByte() / 5F, b = e.readByte() / 5F;
			largas[i] = onda(armonicos(e), a, i);
			cortas[i] = onda(armonicos(e), b, i + 50);
		}
		Onda[][] bajos = new Onda[12][];
		for (int quedan = e.readUnsignedByte(); quedan > 0; quedan--) {
			int n = e.readByte() - 36;
			float[] cents = {e.readByte() / 5F, e.readByte() / 5F, e.readByte() / 5F, e.readByte() / 5F}, a = armonicos(e);
			bajos[n] = new Onda[4];
			// Cuatro filas, cada una una octava por encima de la anterior. De los armónicos que comparten, la más grave lleva la menor parte.
			for (int fila = 0; fila < 4; fila++) {
				float[] suyos = new float[a.length >> fila];
				for (int k = 1; k <= suyos.length; k++) {
					suyos[k - 1] = a[(k << fila) - 1] * (k % 2 == 1 || fila == 3 ? 1 : .35F);
				}
				bajos[n][fila] = onda(suyos, cents[fila], 100 + 4 * n + fila);
			}
		}
		for (int n = 0; n < 12; n++) {
			// El mi no se grabó.
			bajos[n] = bajos[n] == null ? bajos[(n + 1) % 12] : bajos[n];
		}
		return new Medidas(notas, largas, cortas, bajos);
	}

	private static float[] armonicos(DataInputStream e) throws IOException {
		float[] a = new float[e.readUnsignedByte()];
		for (int i = 0; i < a.length; i++) {
			a[i] = (float) Math.pow(10, e.readByte() / 40.0);
		}
		return a;
	}

	private static Onda onda(float[] a, float cents, int semilla) {
		float[] clara = new float[VUELTA + 1], oscura = new float[VUELTA + 1];
		double[] seno = new double[VUELTA];
		for (int i = 0; i < VUELTA; i++) {
			seno[i] = Math.sin(2 * Math.PI * i / VUELTA);
		}
		Random azar = new Random(semilla * 7919L);
		for (int k = 1; k <= a.length; k++) {
			int fase = azar.nextInt(VUELTA);
			float c = a[k - 1] * (float) Math.pow(k, .25), o = a[k - 1] * (float) Math.pow(k, -.9);
			for (int i = 0; i <= VUELTA; i++) {
				double s = seno[k * i + fase & VUELTA - 1];
				clara[i] += (float) s * c;
				oscura[i] += (float) s * o;
			}
		}
		return new Onda(clara, oscura, cents);
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		this.gesto(que, n, fuerza, dobla, 0);
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla, float tarda) {
		this.callada = false;
		this.cola.add(new Gesto(que, n, fuerza, tarda > 0 ? this.hechas + Math.round(tarda / 1000 * HZ) : 0));
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	/** Lo abierto que está el fuelle, de 0 a 1. */
	public float abierto() {
		return this.abierto;
	}

	/** El aire que pasa: 0 si no suena nada. */
	public float lleva() {
		return this.lleva;
	}

	private static double hz(double n) {
		return 440 * Math.pow(2, (n - 69) / 12);
	}

	private static int cerca(int[] notas, int n) {
		int mejor = 0;
		for (int i = 1; i < notas.length; i++) {
			mejor = Math.abs(notas[i] - n) < Math.abs(notas[mejor] - n) ? i : mejor;
		}
		return mejor;
	}

	private void pon(Voz v, Onda o, double n, double hzMas, float fuerza, float lugar) {
		v.suenan.add(new Lengueta(o, hz(n + o.cents / 100) + hzMas, fuerza * VOLUMEN, lugar, this.azar.nextDouble()));
	}

	/** Una lengüeta grabada, de la nota más cercana. @return falso si su grabación aún no está abierta */
	private boolean toma(Voz v, int n, float fuerza, float lugar) {
		if (fuerza <= 0) {
			return true;
		}
		int[] t = TOMAS[0];
		for (int[] otra : TOMAS) {
			t = Math.abs(otra[0] - n) < Math.abs(t[0] - n) ? otra : t;
		}
		short[] nota = this.notas.de(t[0], false), fin = this.notas.de(t[0], true);
		if (nota == null || fin == null) {
			return false;
		}
		v.tomas.add(new Toma(nota, fin, t, Math.pow(2, (n - t[0]) / 12.0), fuerza * GRABADA, lugar));
		return true;
	}

	/** La tecla con las grabaciones. @return falso si aún no están */
	private boolean grabada(Voz v) {
		int n = v.n;
		float lugar = .08F + (n - 70) * .009F;
		boolean esta = switch (this.registro) {
			case MUSETTE -> this.toma(v, n, 1, lugar) && this.toma(v, n - 12, .4F * grave(n), lugar - .2F);
			case BANDONEON -> this.toma(v, n, .9F, lugar) && this.toma(v, n + 12, .5F, lugar + .1F);
			default -> this.toma(v, n, .86F, lugar + .12F) && this.toma(v, n - 12, .86F * grave(n), lugar - .16F);
		};
		if (!esta) {
			v.tomas.clear();
		}
		return esta;
	}

	/** La fila grave no llega a las teclas más bajas: se va apagando. */
	private static float grave(int n) {
		return Math.clamp((n - 57) / 9F, 0, 1);
	}

	/** Las dos manos abren a la vez varias filas de lengüetas. */
	private Voz abrir(int n) {
		Medidas m = preparar();
		Voz v = new Voz(n, n >= GRAVE ? Math.clamp(.0098F - (n - 60) * .00016F, .005F, .012F) : n >= BAJO && n < SEPTIMA ? .0125F : .0095F);
		if (n >= GRAVE && this.grabada(v)) {
			v.vibra = 0;
		} else if (n >= GRAVE) {
			int i = cerca(m.notas, n), j = Math.min(i + 1, m.notas.length - 1), h = Math.max(i - 1, 0);
			float lugar = .08F + (n - 70) * .009F;
			// Lo que se aparta una lengüeta de su compañera: a esa velocidad tiembla la nota.
			double d = 2.3 + (n - 53) * .07;
			switch (this.registro) {
				case MUSETTE -> {
					this.pon(v, m.largas[i], n, 0, .62F, lugar);
					this.pon(v, m.largas[j], n, d, .5F, lugar + .22F);
					this.pon(v, m.largas[h], n, -d * .86, .46F, lugar - .22F);
				}
				case BANDONEON -> {
					this.pon(v, m.largas[i], n, 0, .74F, lugar);
					this.pon(v, m.cortas[i], n + 12, 0, .5F, lugar);
				}
				default -> {
					this.pon(v, m.largas[cerca(m.notas, n - 12)], n - 12, 0, .44F, lugar - .1F);
					this.pon(v, m.largas[i], n, 0, .5F, lugar);
					this.pon(v, m.largas[j], n, d, .4F, lugar + .2F);
					this.pon(v, m.cortas[i], n + 12, 0, .3F, lugar + .1F);
				}
			}
		} else if (n >= BAJO && n < SEPTIMA) {
			float[] cuanto = {1.5F, 1.15F, .8F, .5F};
			for (int fila = 0; fila < 4; fila++) {
				this.pon(v, m.bajos[n - BAJO][fila], 36 + n - BAJO + 12 * fila, 0, cuanto[fila] * IZQUIERDA * 1.15F, -.3F);
			}
		} else {
			// En el de séptima falta la quinta, como en los de verdad.
			for (int s : n >= SEPTIMA ? new int[] {0, 4, 10} : new int[] {0, n < MENOR ? 4 : 3, 7}) {
				int a = 55 + Math.floorMod(n % 12 + s - 7, 12), i = cerca(m.notas, a);
				if (!this.toma(v, a, .42F * IZQUIERDA, -.42F) || !this.toma(v, a + 12, .28F * IZQUIERDA, -.34F)) {
					this.pon(v, m.largas[i], a, 0, .46F * IZQUIERDA, -.42F);
					this.pon(v, m.cortas[i], a + 12, 0, .3F * IZQUIERDA, -.34F);
				}
			}
			v.vibra = v.tomas.isEmpty() ? v.vibra : 0;
		}
		return v;
	}

	/** Lo que se ha pedido para antes de esa muestra. */
	private void hacer(long hasta) {
		Gesto g;
		while ((g = this.cola.poll()) != null) {
			this.esperan.add(g);
		}
		for (int i = 0; i < this.esperan.size(); i++) {
			if (this.esperan.get(i).cuando < hasta) {
				this.hacer(this.esperan.remove(i--));
			}
		}
	}

	private void hacer(Gesto g) {
		boolean derecha = g.n >= GRAVE;
		switch (g.que) {
			case NOTA -> {
				boolean sola = true;
				for (Voz v : this.voces) {
					if (derecha && v.n == g.n && !v.suelta && v.queda == Float.MAX_VALUE) {
						// La misma, que sigue: solo cambia el aire.
						this.aire = g.fuerza;
						return;
					}
					sola &= v.suelta;
				}
				for (Voz v : this.voces) {
					if (derecha && v.n >= GRAVE) {
						v.queda = Math.min(v.queda, JUNTA);
					} else if (v.n == g.n) {
						v.suelta = true;
					}
				}
				if (derecha || sola) {
					this.aire = g.fuerza;
				}
				// Quien toca da la vuelta al fuelle entre dos notas, no en mitad de una.
				if ((sola || derecha) && this.hace > DESCANSA && (this.sentido > 0 ? this.abierto > .6F : this.abierto < .4F)) {
					this.gira = true;
				}
				this.acento = Math.max(this.acento, derecha ? .1F : .04F);
				this.golpe = Math.max(this.golpe, derecha ? .5F : .8F);
				Voz nueva = this.abrir(g.n);
				nueva.queda = derecha ? Float.MAX_VALUE : SOLA;
				this.voces.add(nueva);
			}
			case SUELTA -> {
				for (Voz v : this.voces) {
					if (v.n == g.n && !v.suelta) {
						v.suelta = true;
						this.golpe = Math.max(this.golpe, .9F);
					}
				}
			}
			case PEDAL -> this.registro = Math.clamp(g.n, MUSETTE, LLENO);
			default -> {
				// La mano izquierda va por su cuenta.
				for (Voz v : this.voces) {
					if (v.n >= GRAVE && !v.suelta) {
						v.suelta = true;
						v.para = SUELTA_SUAVE;
					}
				}
			}
		}
	}

	/** El fuelle durante un trozo. @return el aire que da */
	private float fuelle(float dt) {
		int abiertas = 0;
		for (Voz v : this.voces) {
			abiertas += v.suelta ? 0 : v.tomas.isEmpty() ? v.suenan.size() : 4;
		}
		this.hace += dt;
		if (abiertas > 0) {
			float a = this.abierto + this.sentido * this.presion * (.09F + .028F * Math.min(abiertas, 14)) * dt;
			this.abierto = Math.clamp(a, 0, 1);
			this.gira |= a >= 1 && this.sentido > 0 || a <= 0 && this.sentido < 0;
		}
		if (this.gira) {
			this.hueco += (1 - this.hueco) * Math.min(1, dt / GIRA * 1.6F);
			if (this.hueco > .8F) {
				this.gira = false;
				this.sentido = -this.sentido;
				this.hace = 0;
			}
		} else {
			this.hueco *= (float) Math.exp(-dt / VUELVE);
		}
		// El brazo nunca empuja igual del todo.
		this.pulso += (float) this.azar.nextGaussian() * .05F * (float) Math.sqrt(2 * dt / .22F) * .7F - this.pulso * dt / .22F;
		this.acento *= (float) Math.exp(-dt / .14F);
		float quiere = abiertas > 0 ? Math.clamp(this.aire, .12F, 1) * (1 + this.acento + this.pulso) : this.presion;
		// Al empezar, el brazo ya está empujando: el aire llega enseguida. Después cambia más despacio.
		this.presion += (quiere - this.presion) * Math.min(1, dt / (quiere > this.presion ? .012F + .06F * this.presion : .08F));
		return this.presion * (1 - .86F * this.hueco);
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		Arrays.fill(izq, 0, cuantas, 0);
		Arrays.fill(der, 0, cuantas, 0);
		for (int desde = 0; desde < cuantas; desde += TROZO) {
			int hasta = Math.min(cuantas, desde + TROZO);
			this.hacer(this.hechas + hasta - desde);
			this.hechas += hasta - desde;
			float dt = (hasta - desde) / (float) HZ, p = this.fuelle(dt), fuerte = (float) Math.pow(p / .62F, 1.35), suman = 0;
			this.antesClaro = this.claro;
			this.claro = Math.clamp((p - .24F) * 1.3F, 0, 1);
			// Con más aire, una lengüeta da la nota un pelo más baja.
			double afina = 1 - (this.presion - .62) * .0032;
			for (Voz v : this.voces) {
				v.queda -= dt;
				v.suelta |= v.queda <= 0;
				// Empieza a vibrar sola, cada vez más, hasta que no da más de sí. Con más aire, antes.
				if (v.suelta) {
					v.vibra *= (float) Math.exp(-dt / v.para);
				} else if (!v.tomas.isEmpty()) {
					v.vibra = Math.min(1, v.vibra + dt / ENTRA);
				} else {
					v.vibra += v.vibra * (1 - v.vibra) * dt / v.arranca * (.55F + .75F * p);
				}
				float a = v.antes, b = v.vibra * fuerte, c = this.antesClaro * v.vibra, d = (this.claro * v.vibra - c) / (hasta - desde), paso = (b - a) / (hasta - desde);
				suman += v.vibra;
				for (Lengueta l : v.suenan) {
					float[] clara = l.onda.clara, oscura = l.onda.oscura;
					double f = l.fase, vuela = l.paso * afina;
					float g = a * l.fuerza, gp = paso * l.fuerza, br = c;
					for (int i = desde; i < hasta; i++) {
						int q = (int) (f * VUELTA);
						float x = (float) (f * VUELTA - q);
						float o = oscura[q] + (oscura[q + 1] - oscura[q]) * x, s = (o + (clara[q] + (clara[q + 1] - clara[q]) * x - o) * br) * g;
						izq[i] += s * l.izq;
						der[i] += s * l.der;
						g += gp;
						br += d;
						f += vuela;
						f -= (int) f;
					}
					l.fase = f;
				}
				for (Toma t : v.tomas) {
					float g = a * t.fuerza, gp = paso * t.fuerza, br = .5F + this.antesClaro, bp = (this.claro - this.antesClaro) / (hasta - desde);
					if (v.suelta && t.acaba < 0) {
						t.acaba = 0;
						t.queda = a * t.fuerza * AL_SOLTAR;
					}
					for (int i = desde; i < hasta; i++) {
						float s = v.suelta && v.vibra < 2e-4F ? 0 : t.sigue(afina, br) * g;
						s += t.acaba < 0 ? 0 : t.suelta();
						izq[i] += s * t.izq;
						der[i] += s * t.der;
						g += gp;
						br += bp;
					}
				}
				v.antes = b;
			}
			this.lleva = this.voces.isEmpty() ? 0 : p;
			this.ruidos(izq, der, desde, hasta, p * Math.min(1, suman));
		}
		this.voces.removeIf(v -> v.suelta && v.vibra < 2e-4F && v.tomas.stream().allMatch(Toma::acabada));
		this.callada = this.voces.isEmpty() && this.cola.isEmpty() && this.esperan.isEmpty() && this.golpe < 1e-3F;
	}

	/** El aire que se escapa y los golpes de las teclas en la caja. */
	private void ruidos(float[] izq, float[] der, int desde, int hasta, float aire) {
		for (int i = desde; i < hasta; i++) {
			float r = this.azar.nextFloat() * 2 - 1;
			this.soplo += .22F * (r - this.soplo);
			this.soplo2 += .05F * (this.soplo - this.soplo2);
			this.golpe *= .9952F;
			// La madera: una resonancia grave que se apaga enseguida.
			float empuja = r * this.golpe * this.golpe * .05F;
			this.golpe1 += .11F * this.golpe2;
			this.golpe2 += .11F * (empuja - this.golpe1) - .022F * this.golpe2;
			float s = (this.soplo - this.soplo2) * aire * .0022F + this.golpe2 * .16F;
			izq[i] += s;
			der[i] += s;
		}
	}
}
