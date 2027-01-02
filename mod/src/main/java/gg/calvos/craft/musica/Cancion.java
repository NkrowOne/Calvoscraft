package gg.calvos.craft.musica;

/** Una canción para tocar con ella: la base suena sola y, encima, la parte grabada del jugador ({@link Cantada}, {@link Grabada}), solo mientras la toca. Ver {@link ConCancion}. */
public final class Cancion implements Instrumento {
	/** Lo que tarda en irse la base al dejarla, por muestra, y lo que puede ir descolocada antes de llevarla a su sitio. */
	private static final float SE_VA = .00006F, YA = .0012F;
	private static final int DESCOLOCADA = 4400, EMPALME = 1300;
	/** Lo que suenan la base y lo grabado: juntos, como el resto de la música del juego. */
	private static final float BASE = .53F, SUYA = .62F;
	/** Con teclas: lo que puede apartarse una de su hora, en milésimas, y lo que se abre antes del ataque, en muestras. */
	private static final int VALE = 260, PRE = 300;

	/** Lo que hay que tener abierto: estéreo, alternas. @param suya la parte del jugador o, si rasguea, la melodía; null si toca con su instrumento de siempre; @param ritmo la guitarra que acompaña, o null; @param partes si se toca entre varios, las de {@link Coro}, con una sola muestra para los dos oídos */
	public record Audio(short[] base, short[] suya, short[] ritmo, short[][] partes) {
	}

	/** De dónde sale el sonido, que se abre aparte: null mientras no está. */
	public interface Fuente {
		Audio audio();
	}

	/**
	 * Lo que lleva quien toca.
	 *
	 * @param grabada si sale de una grabación
	 * @param teclas si se toca con un teclado: la grabación se abre con cada tecla acertada ({@link #tecla}) y se oye hasta donde dura su nota
	 * @param notas en una grabada nota a nota o con teclas, de tres en tres, en milésimas: cuándo empieza cada una, cuánto dura y cuál es
	 * @param firmes de dos en dos: entre cuándo y cuándo se sostiene, desde su principio. Si lleva el ritmo, como una guitarra que rasguea, ninguna
	 * @param cruces cuándo se pasa a cada nota sin soltar la anterior, si se llega deslizándose y en la grabación van sueltas; las demás, -1
	 * @param parte si se toca entre varios, cuál de las de {@link Coro}; si no, -1
	 */
	public record Papel(boolean grabada, boolean teclas, int[] notas, int[] firmes, int[] cruces, int parte) {
		public Papel {
			teclas = grabada && teclas && firmes.length == 0;
		}
	}

	private final Fuente fuente;
	/** Si se toca entre varios, las demás partes; si no, null. */
	private final Coro coro;
	private volatile Papel papel;
	private Grabada suya;
	private Cantada canta;
	/** Con qué papel se ha abierto lo que se canta. */
	private Papel abierto;
	private volatile boolean anda;
	private volatile int pos;
	/** Adónde hay que llevarla, o -1. */
	private volatile int adonde = -1;
	private int iba, cruce;
	private float base;
	private volatile float seVa = SE_VA;
	/** Lo último que se ha pedido. */
	private volatile boolean suena;
	private volatile float altura, dobla, fuerza;
	/** Con teclas: entre dónde y dónde se oye la grabación, en muestras. */
	private volatile int abre, hasta;

	/** @param coro si se toca entre varios, las demás partes; si no, null */
	public Cancion(Fuente fuente, Papel papel, Coro coro) {
		this.fuente = fuente;
		this.papel = papel;
		this.coro = coro;
	}

	/** Quien toca pasa a otra parte, y la canción sigue. */
	public void cambiar(Papel papel) {
		this.suena = false;
		this.hasta = 0;
		this.papel = papel;
	}

	/** Si la parte del jugador sale de una grabación. */
	public boolean grabada() {
		return this.papel.grabada;
	}

	private static int muestras(int ms) {
		return (int) (ms * (long) HZ / 1000);
	}

	/** La pone en ese momento, o deja que siga si ya va por ahí. @param ms en milésimas */
	public void situar(int ms) {
		int p = muestras(ms);
		if (!this.anda || Math.abs(p - this.pos) > DESCOLOCADA) {
			this.adonde = p;
		}
		this.anda = true;
	}

	/** La deja: se va apagando. */
	public void dejar() {
		this.anda = false;
	}

	/** La deja en un momento, porque la misma sigue sonando en otro sitio. */
	public void cortar() {
		this.seVa = YA;
		this.anda = false;
	}

	public boolean anda() {
		return this.anda;
	}

	/** Por dónde va lo que se está preparando, en milésimas: aún no se oye. */
	public int va() {
		// Recién puesta en otro momento, todavía no ha llegado a él.
		int p = this.adonde;
		return (int) ((p < 0 ? this.pos : p) * 1000L / HZ);
	}

	/** Si en ese momento ya no suena nada: la grabación ha acabado. @param ms en milésimas */
	public static boolean acabada(Fuente fuente, float ms) {
		Audio a = fuente.audio();
		return a != null && ms * HZ / 1000 >= a.base.length / 2F;
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		if (que == NOTA || que == DESLIZA) {
			this.altura = n + dobla;
			this.dobla = dobla;
			this.fuerza = fuerza;
			this.suena = true;
		} else if (que == CALLA) {
			this.suena = false;
			this.hasta = 0;
		}
	}

	/** Si la grabación se abre tecla a tecla. */
	boolean conTeclas() {
		return this.papel.teclas;
	}

	/** Se ha pulsado una tecla. @return si era la de una nota de ahora, en cualquier octava: entonces suena la grabación, y no su instrumento */
	boolean tecla(int n, float fuerza) {
		int ahora = this.va(), cual = -1, menos = Integer.MAX_VALUE;
		int[] notas = this.papel.notas;
		for (int i = 0; i < notas.length; i += 3) {
			int lejos = Math.abs(notas[i] - ahora);
			if ((notas[i + 2] - n) % 12 == 0 && lejos < Math.min(menos, VALE)) {
				cual = i;
				menos = lejos;
			}
		}
		if (cual < 0) {
			return false;
		}
		int desde = muestras(notas[cual]) - PRE, hasta = muestras(notas[cual] + notas[cual + 1]);
		this.fuerza = fuerza;
		// Si se adelanta un poco, la nota espera a su hora: lo de antes no se oye.
		this.abre = this.pos < this.hasta ? Math.min(this.abre, desde) : desde;
		this.hasta = Math.max(this.hasta, hasta);
		this.dobla = 0;
		return true;
	}

	private static float de(Audio a, int i, int oido) {
		return de(a.base, i, oido) + (a.ritmo == null ? 0 : de(a.ritmo, i, oido));
	}

	private static Cantada abrir(short[] suya, Papel papel) {
		Cantada.Nota[] l = new Cantada.Nota[papel.firmes.length / 2];
		for (int i = 0; i < l.length; i++) {
			int ini = muestras(papel.notas[3 * i]);
			l[i] = new Cantada.Nota(ini, ini + muestras(papel.notas[3 * i + 1]), papel.notas[3 * i + 2], ini + muestras(papel.firmes[2 * i]), ini + muestras(papel.firmes[2 * i + 1]), papel.cruces[i] < 0 ? -1 : muestras(papel.cruces[i]));
		}
		return new Cantada(suya, papel.parte < 0 ? 2 : 1, l);
	}

	private static float de(short[] x, int i, int oido) {
		i = 2 * i + oido;
		return i < 0 || i >= x.length ? 0 : x[i] * (BASE / 32768);
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		Audio a = this.fuente.audio();
		for (int i = 0; i < cuantas; i++) {
			izq[i] = der[i] = 0;
		}
		int p = this.pos;
		if (this.adonde >= 0) {
			this.iba = p;
			this.cruce = this.base > .01F ? EMPALME : 0;
			p = this.adonde;
			this.adonde = -1;
		}
		boolean anda = this.anda;
		Papel papel = this.papel;
		boolean abre = papel.teclas ? p + cuantas > this.abre && p < this.hasta : this.suena;
		if (a != null) {
			short[] suya = papel.parte < 0 ? a.suya : a.partes[papel.parte];
			if (papel.firmes.length > 0 && suya != null && this.abierto != papel) {
				this.abierto = papel;
				this.canta = abrir(suya, papel);
			}
			if (this.canta != null) {
				if (this.suena && this.abierto == papel) {
					this.canta.toca(this.altura, this.fuerza, p);
				} else {
					this.canta.calla();
				}
				this.canta.genera(izq, der, cuantas, p, SUYA);
			} else if (a.suya != null && papel.grabada) {
				if (this.suya == null) {
					this.suya = new Grabada(a.suya);
				}
				if (abre) {
					this.suya.toca(this.dobla, this.fuerza);
				} else {
					this.suya.calla();
				}
				this.suya.genera(izq, der, cuantas, p, SUYA);
			}
			if (anda || this.base > 1e-4F) {
				for (int i = 0; i < cuantas; i++) {
					this.base += ((anda ? 1 : 0) - this.base) * (anda ? .004F : this.seVa);
					float k = this.cruce > 0 ? this.cruce-- / (float) EMPALME : 0;
					izq[i] += this.base * (de(a, p + i, 0) * (1 - k) + (k > 0 ? de(a, this.iba + i, 0) * k : 0));
					der[i] += this.base * (de(a, p + i, 1) * (1 - k) + (k > 0 ? de(a, this.iba + i, 1) * k : 0));
				}
				this.iba += cuantas;
				if (this.coro != null && a.partes != null) {
					this.coro.genera(a.partes, izq, der, cuantas, p, abre, BASE * this.base);
				}
			}
		}
		if (anda || this.base > 1e-4F) {
			p += cuantas;
		}
		this.pos = p;
		if (anda && a != null && p > a.base.length / 2) {
			this.anda = false;
		}
	}

	@Override
	public boolean callada() {
		return !this.anda && !this.suena && this.base < 1e-4F && (this.suya == null || this.suya.callada()) && (this.canta == null || this.canta.callada());
	}
}
