package gg.calvos.craft.musica;

/** Una canción para tocar con ella: la base suena sola y, encima, la parte grabada del jugador ({@link Cantada}, {@link Grabada}), solo mientras la toca. Ver {@link ConCancion}. */
public final class Cancion implements Instrumento {
	/** Lo que tarda en irse la base al dejarla, por muestra, y lo que puede ir descolocada antes de llevarla a su sitio. */
	private static final float SE_VA = .00006F, YA = .0012F;
	private static final int DESCOLOCADA = 4400, EMPALME = 1300;
	/** Cuánto antes de una nota hay que empezar para que se oiga entero su ataque, en muestras. */
	private static final int PICO = 220;
	/** Lo que suenan la base y lo grabado: juntos, como el resto de la música del juego. */
	private static final float BASE = .53F, SUYA = .62F;

	/** Lo que hay que tener abierto: estéreo, alternas. @param suya la parte del jugador o, si rasguea, la melodía; null si toca con su instrumento de siempre; @param ritmo la guitarra que acompaña, o null; @param partes si se toca entre varios, las de {@link Coro}, con una sola muestra para los dos oídos */
	public record Audio(short[] base, short[] suya, short[] ritmo, short[][] partes) {
	}

	/** De dónde sale el sonido, que se abre aparte: null mientras no está. */
	public interface Fuente {
		Audio audio();
	}

	/** De dónde a dónde, en muestras, y a qué velocidad. */
	private record Golpe(int desde, int hasta, float prisa) {
	}

	private final Fuente fuente;
	private final boolean grabada;
	/** Si se toca entre varios, las demás partes; si no, null. */
	private final Coro coro;
	/** Si canta nota a nota, las suyas, y entre cuándo y cuándo se sostiene cada una; si lleva el ritmo, ninguna. */
	private final int[] notas, firmes;
	private Grabada suya;
	private Cantada canta;
	private volatile boolean anda;
	private volatile int pos;
	/** Adónde hay que llevarla, o -1. */
	private volatile int adonde = -1;
	/** Si la lleva quien toca, golpe a golpe, lo que la estira; y el último golpe que aún no se ha atendido. */
	private Elastica elastica;
	private volatile Golpe golpe;
	private int iba, cruce;
	private float base;
	private volatile float seVa = SE_VA;
	/** Lo último que se ha pedido. */
	private volatile boolean suena;
	private volatile float altura, dobla, fuerza;

	/**
	 * @param grabada si la parte del jugador sale de una grabación
	 * @param notas en una grabada nota a nota, de tres en tres, en milésimas: cuándo empieza cada una, cuánto dura y cuál es
	 * @param firmes de dos en dos: entre cuándo y cuándo se sostiene, desde su principio. Si lleva el ritmo, como una guitarra que rasguea, ninguna
	 * @param coro si se toca entre varios, las demás partes; si no, null
	 */
	public Cancion(Fuente fuente, boolean grabada, int[] notas, int[] firmes, Coro coro) {
		this.fuente = fuente;
		this.grabada = grabada;
		this.coro = coro;
		this.notas = notas;
		this.firmes = firmes;
	}

	/** Si la parte del jugador sale de una grabación. */
	public boolean grabada() {
		return this.grabada;
	}

	private static int muestras(int ms) {
		return (int) (ms * (long) HZ / 1000);
	}

	/** La pone en ese momento, o deja que siga si ya va por ahí. @param ms en milésimas */
	public void situar(int ms) {
		int p = muestras(ms);
		if (this.golpe != null || this.elastica != null) {
			// Va al paso de quien toca.
			return;
		}
		if (!this.anda || Math.abs(p - this.pos) > DESCOLOCADA) {
			this.adonde = p;
		}
		this.anda = true;
	}

	/** Un golpe de quien toca la lleva a ese momento; desde ahí va a esa velocidad y, si llega hasta donde empieza la nota siguiente, espera. @param desde y hasta, en milésimas; @param prisa 1, como está grabada */
	public void lleva(int desde, int hasta, float prisa) {
		this.golpe = new Golpe(Math.max(0, muestras(desde) - PICO), muestras(hasta), prisa);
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
		return (int) (this.pos * 1000L / HZ);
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
		}
	}

	private static float de(Audio a, int i, int oido) {
		return de(a.base, i, oido) + (a.ritmo == null ? 0 : de(a.ritmo, i, oido));
	}

	private Cantada abrir(short[] suya) {
		Cantada.Nota[] l = new Cantada.Nota[this.firmes.length / 2];
		for (int i = 0; i < l.length; i++) {
			int ini = muestras(this.notas[3 * i]);
			l[i] = new Cantada.Nota(ini, ini + muestras(this.notas[3 * i + 1]), this.notas[3 * i + 2], ini + muestras(this.firmes[2 * i]), ini + muestras(this.firmes[2 * i + 1]));
		}
		return new Cantada(suya, l);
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
		if (a != null && (this.golpe != null || this.elastica != null)) {
			this.estirada(a, izq, der, cuantas);
			return;
		}
		int p = this.pos;
		if (this.adonde >= 0) {
			this.iba = p;
			this.cruce = this.base > .01F ? EMPALME : 0;
			p = this.adonde;
			this.adonde = -1;
		}
		boolean anda = this.anda;
		if (a != null) {
			if (a.suya != null && this.firmes.length > 0) {
				if (this.canta == null) {
					this.canta = this.abrir(a.suya);
				}
				if (this.suena) {
					this.canta.toca(this.altura, this.fuerza, p);
				} else {
					this.canta.calla();
				}
				this.canta.genera(izq, der, cuantas, p, SUYA);
			} else if (a.suya != null && this.grabada) {
				if (this.suya == null) {
					this.suya = new Grabada(a.suya);
				}
				if (this.suena) {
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
					this.coro.genera(a.partes, izq, der, cuantas, p, this.suena, BASE * this.base);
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

	/** Al paso de quien toca. */
	private void estirada(Audio a, float[] izq, float[] der, int cuantas) {
		if (this.elastica == null) {
			this.elastica = new Elastica(a.base, a.ritmo, a.suya);
			if (this.base > .01F) {
				// Ya sonaba, a su paso: que no se corte.
				this.elastica.lleva(this.pos, this.pos + HZ, 1);
			}
			this.base = 1;
		}
		Golpe g = this.golpe;
		if (g != null) {
			this.golpe = null;
			this.elastica.lleva(g.desde, g.hasta, g.prisa);
		}
		this.elastica.genera(izq, der, cuantas, BASE * this.base, SUYA * this.base, this.suena);
		if (!this.anda) {
			this.base *= (float) Math.pow(1 - SE_VA, cuantas);
		}
		this.pos = this.elastica.pos();
	}

	@Override
	public boolean callada() {
		return !this.anda && !this.suena && this.base < 1e-4F && (this.suya == null || this.suya.callada()) && (this.canta == null || this.canta.callada());
	}
}
