package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Compas;
import gg.calvos.craft.juego.Conjunta;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Acordeon;
import gg.calvos.craft.musica.Bocina;
import gg.calvos.craft.musica.Cancion;
import gg.calvos.craft.musica.ConCancion;
import gg.calvos.craft.musica.ConGuitarra;
import gg.calvos.craft.musica.Coro;
import gg.calvos.craft.musica.Electrica;
import gg.calvos.craft.musica.Gaita;
import gg.calvos.craft.musica.Guitarra;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Mezcla;
import gg.calvos.craft.musica.Percusion;
import gg.calvos.craft.musica.Piano;
import gg.calvos.craft.musica.Silbato;
import gg.calvos.craft.musica.Sintetizador;
import gg.calvos.craft.musica.Triangulo;
import gg.calvos.craft.musica.Vara;
import gg.calvos.craft.musica.Voz;
import gg.calvos.craft.red.GestosPayload;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.nio.ShortBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTLinearDistance;
import org.lwjgl.system.MemoryUtil;

/**
 * Hace sonar los instrumentos que se calculan al momento (musica/). Los sonidos de Minecraft se preparan con un segundo de antelación o van veinte veces por segundo,
 * y así no se puede tocar: aquí un hilo aparte entrega el sonido por trozos de pocas milésimas, con el mismo aparato, el mismo volumen y el mismo oído que el resto del juego.
 */
public final class Orquesta {
	/** Las muestras de cada trozo, 5,8 ms, y cuántos hay para cada músico. */
	private static final int TROZO = 256, TROZOS = 40;
	/** En cuántas muestras vuelve el sonido si se ha cortado, para que no se oiga un chasquido, y hasta dónde se puede ir por delante. */
	private static final int VUELVE = 160, LEJOS = 14 * TROZO;
	/** Lo que se retrasa lo que tocan los demás, en milésimas, para que el ritmo no dependa de la red. */
	private static final int MARGEN = 140;
	/** Como se sabe de antemano, lo de los demás se prepara con más muestras de adelanto que lo propio: así no se corta aunque el ordenador vaya justo. */
	private static final int DE_SOBRA = 10 * TROZO;
	private static final int OLVIDA = 5000, DESCANSA = 20000;
	/** Cada cuánto cuenta quien toca por dónde va su canción, y cuánto se espera a que lo cuente antes de dejarla, en milésimas. */
	static final int CUENTA = 1000;
	private static final int SE_PIERDE = 3500;
	/** Si lo que llega se aparta tanto de lo que toca, en milésimas, es que se cuenta con otro reloj. */
	private static final int OTRO_RELOJ = 3000;
	/** Lo que sigue sonando alguien que ya no está a la vista, en milésimas: quien muere tocando desaparece antes de acabar. */
	private static final int SIN_VERLO = 2600;
	private static final int YO = -1;
	/** Las bandas que solo se escuchan: cada una, este número menos el suyo. */
	private static final int BANDA = -10;
	/** Una banda no tiene instrumento propio. */
	private static final Instrumento NADA = new Instrumento() {
		@Override
		public void gesto(byte que, int n, float fuerza, float dobla) {
		}

		@Override
		public void genera(float[] izq, float[] der, int cuantas) {
			Arrays.fill(izq, 0, cuantas, 0);
			Arrays.fill(der, 0, cuantas, 0);
		}

		@Override
		public boolean callada() {
			return true;
		}
	};
	private static final float ALCANCE = 16, FUERA = .15F, DENTRO = .32F, CON_BASE = .1F;

	/** El juego rehace el aparato de sonido al cambiar de altavoces o de recursos: nadie debe usarlo mientras. */
	private static final Object CANDADO = new Object();
	private static final Map<Integer, Musico> MUSICOS = new ConcurrentHashMap<>();
	private static boolean abierta;
	/** Cuántas muestras van por delante de lo que se oye: las justas para que no se corte. */
	private static int colchon;
	private static Thread hilo;

	private record Pendiente(int cuando, Gesto gesto) {
	}

	/** Por dónde va lo que se está oyendo de una canción, en milésimas, y cuándo se miró. */
	private record Oida(float ms, long cuando) {
	}

	/** Alguien que toca: su voz, dónde está y por dónde suena. */
	static final class Musico {
		private final Timbre timbre;
		private final Instrumento solo;
		private final Mezcla mezcla;
		/** Si hay canciones para su instrumento, quien las toca; si no, null. */
		private final ConCancion cantor;
		private int tema = Tema.NINGUNO;
		private Coro coro;
		private volatile long contada;
		private volatile Oida oida;
		/** Quién es, o YO. */
		private final int quien;
		private final Queue<Pendiente> cola = new ConcurrentLinkedQueue<>();
		/** Cuánto hay que sumar al reloj de quien toca para saber cuándo suena aquí. */
		private volatile long base;
		private volatile boolean conBase;
		private volatile long ultima = ahora();
		/** Desde cuándo no está a la vista, o -1. */
		private long perdido = -1;
		private volatile float x, y, z, ganancia;
		private volatile float alcance = ALCANCE, volumen = 1;
		private int nota = -1;
		/** Si lo suyo ya suena dentro de una banda: entonces solo mueve las manos. */
		private volatile boolean mudo;
		/** Si su última nota sigue hasta que se diga otra cosa. */
		private boolean mantiene;
		private int fuente;
		private final int[] libres = new int[TROZOS];
		private int cuantos;
		private boolean alimenta;
		/** Cuántas muestras faltan para que vuelva del todo. */
		private int vuelve;

		/** @param timbre null, si es una banda entera */
		private Musico(int quien, Timbre timbre) {
			this.quien = quien;
			this.timbre = timbre;
			this.solo = timbre == null ? NADA : nueva(timbre);
			this.cantor = timbre == null ? new ConCancion(this.solo, 1) : Tema.de(timbre.clave()).isEmpty() ? null : new ConCancion(this.solo, conBase(timbre.clave()));
			this.mezcla = new Mezcla(this.cantor == null ? this.solo : this.cantor);
		}

		/** Lo que suena con una canción, respecto a cuando toca solo: el violín es el que menos se oye. */
		private static float conBase(String clave) {
			return switch (clave) {
				case "violin" -> 1;
				case "acordeon" -> 1.05F;
				default -> .7F;
			};
		}

		Instrumento voz() {
			return this.mezcla.voz;
		}

		/** Lo que hace uno mismo, sin esperar a nadie. */
		void gesto(byte que, int n, float fuerza, float dobla) {
			this.gesto(que, n, fuerza, dobla, 0);
		}

		/** @param tarda lo que falta para que suene, en milésimas */
		void gesto(byte que, int n, float fuerza, float dobla, float tarda) {
			this.ultima = ahora();
			this.voz().gesto(que, n, fuerza, dobla, tarda);
			if (Minecraft.getInstance().player != null) {
				this.mano(Minecraft.getInstance().player.getId(), que, n, fuerza, dobla);
			}
		}

		void tema(int n, int ms) {
			this.tema(n, ms, null);
		}

		/** Por dónde va su canción: si no la estaba oyendo, empieza por ahí. @param n cuál, o NINGUNO para dejarla; @param coro si se toca entre varios, las demás partes; si no, null */
		void tema(int n, int ms, Coro coro) {
			Tema t = Tema.de(n);
			if (this.cantor == null || t != null && !TemaAbierto.hay(t)) {
				return;
			}
			this.contada = this.ultima = ahora();
			Cancion va = this.cantor.cancion();
			if (t == null) {
				this.cantor.deja();
			} else if (va != null && (this.tema == n || coro != null && this.coro == coro)) {
				// En una que se toca entre varios, cambiar de parte no la corta.
				if (this.tema != n) {
					va.cambiar(this.papel(t));
				}
				va.situar(ms);
			} else {
				Cancion nueva = new Cancion(TemaAbierto.de(t), this.papel(t), coro);
				nueva.situar(ms);
				this.coro = coro;
				this.oida = null;
				this.cantor.pon(nueva);
				if (this.solo instanceof Acordeon) {
					// Con una banda detrás, todas las filas.
					this.solo.gesto(Instrumento.PEDAL, Acordeon.LLENO, 0, 0);
				}
			}
			this.tema = n;
		}

		/** Lo que lleva en esa canción. */
		private Cancion.Papel papel(Tema t) {
			Conjunta c = Conjunta.de(t);
			return new Cancion.Papel(t.grabada(), this.timbre != null && this.timbre.manera() == Timbre.Manera.TECLAS, t.sonadas(false), t.firmes().length == 0 ? t.firmes() : t.sonadas(true), t.cruces(), c == null ? -1 : c.parte(t).ordinal());
		}

		/** La canción se corta ya: sigue sonando en otro sitio. */
		void corta() {
			if (this.cantor != null) {
				this.cantor.corta();
			}
			this.tema = Tema.NINGUNO;
		}

		/** Por dónde va lo que se está preparando de su canción, en milésimas, o -1 si no hay ninguna. */
		int prepara() {
			Cancion va = this.cantor == null ? null : this.cantor.cancion();
			return va == null ? -1 : va.va();
		}

		/** Por dónde va lo que se oye, en milésimas, o -1 si no se sabe. */
		float oye() {
			Oida o = this.oida;
			float hace = o == null ? 0 : (System.nanoTime() - o.cuando) / 1e6F;
			return o == null || hace > 250 ? -1 : o.ms + hace;
		}

		/** Una nota nueva mueve las manos; al soplar, la misma que sigue no cuenta. */
		private void mano(int de, byte que, int nota, float fuerza, float dobla) {
			if (Agarre.de(this.timbre) != null) {
				Agarre.oye(de, this.timbre, que, nota, fuerza);
				return;
			}
			if (que >= Instrumento.CUERDA) {
				if (que < Instrumento.TAPA) {
					Manos.cuerda(de, que - Instrumento.CUERDA, nota);
				}
				return;
			}
			if (que == Instrumento.SONIDO || que == Instrumento.PALANCA) {
				Manos.palanca(de, dobla);
				return;
			}
			int n = que == Instrumento.NOTA || que == Instrumento.DESLIZA ? nota : -1;
			boolean teclas = this.timbre.manera() == Timbre.Manera.TECLAS && !this.timbre.electronico();
			if (n >= 0 && !teclas) {
				Manos.sopla(de, fuerza);
			}
			if (n >= 0 && (teclas || n != this.nota)) {
				Manos.nota(de, n, teclas);
			} else if (n < 0 && !teclas) {
				Manos.calla(de);
			}
			this.nota = n;
		}

		private void hacer(Gesto g) {
			if (g.que() == Instrumento.TEMA) {
				this.tema(g.n(), Tema.momento(g.fuerza(), g.dobla()));
				return;
			}
			if (!this.mudo) {
				this.voz().gesto(g.que(), g.n(), g.fuerza() / 127F, g.dobla() / 100F);
			}
			this.mano(this.quien, g.que(), g.n(), g.fuerza() / 127F, g.dobla() / 100F);
			if (g.que() == Instrumento.NOTA || g.que() == Instrumento.DESLIZA || g.que() == Instrumento.CALLA) {
				this.mantiene = g.que() != Instrumento.CALLA && this.timbre.manera() == Timbre.Manera.SOPLO;
			}
		}

		/** Los gestos de los demás, cada uno a su hora: la de cuando se va a oír lo que se prepara. */
		private void atender(long ahora) {
			Pendiente p;
			while ((p = this.cola.peek()) != null && this.base + p.cuando <= ahora) {
				this.cola.poll();
				this.hacer(p.gesto);
				this.ultima = ahora;
			}
			if (this.quien == YO) {
				return;
			}
			// Ya no se sabe nada de quien tocaba: ni la canción ni la nota se quedan sonando solas.
			if (this.cantor != null && this.cantor.cancion() != null && ahora - this.contada > SE_PIERDE) {
				this.cantor.deja();
			}
			if (this.mantiene && ahora - this.ultima > SE_PIERDE) {
				this.hacer(new Gesto(0, Instrumento.CALLA, (byte) 0, (byte) 0, (byte) 0));
			}
		}

		private boolean acabado(long ahora) {
			return this.mezcla.callada() && this.cola.isEmpty() && ahora - this.ultima > OLVIDA;
		}

		private void abrir() {
			this.fuente = AL10.alGenSources();
			if (AL10.alGetError() != AL10.AL_NO_ERROR) {
				this.fuente = 0;
				return;
			}
			AL10.alGenBuffers(this.libres);
			this.cuantos = TROZOS;
			if (this.quien == YO) {
				AL10.alSourcei(this.fuente, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
				AL10.alSourcei(this.fuente, AL10.AL_DISTANCE_MODEL, AL10.AL_NONE);
			} else {
				AL10.alSourcei(this.fuente, AL10.AL_DISTANCE_MODEL, EXTLinearDistance.AL_LINEAR_DISTANCE);
				AL10.alSourcef(this.fuente, AL10.AL_ROLLOFF_FACTOR, 1);
				AL10.alSourcef(this.fuente, AL10.AL_REFERENCE_DISTANCE, 0);
			}
		}

		/** Deja libre su fuente. */
		private void cerrar() {
			if (this.fuente == 0) {
				return;
			}
			AL10.alSourceStop(this.fuente);
			while (AL10.alGetSourcei(this.fuente, AL10.AL_BUFFERS_QUEUED) > 0 && this.cuantos < TROZOS) {
				this.libres[this.cuantos++] = AL10.alSourceUnqueueBuffers(this.fuente);
			}
			AL10.alDeleteSources(this.fuente);
			AL10.alDeleteBuffers(this.libres);
			AL10.alGetError();
			this.fuente = 0;
			this.alimenta = false;
		}

		private void sonar(float[] muestras, ShortBuffer trozo, long ahora) {
			if (this.fuente == 0) {
				if (this.mezcla.callada()) {
					return;
				}
				this.abrir();
				if (this.fuente == 0) {
					return;
				}
			}
			AL10.alSourcef(this.fuente, AL10.AL_GAIN, this.ganancia);
			if (this.quien != YO) {
				AL10.alSource3f(this.fuente, AL10.AL_POSITION, this.x, this.y, this.z);
				AL10.alSourcef(this.fuente, AL10.AL_MAX_DISTANCE, this.alcance);
			}
			for (int hechos = AL10.alGetSourcei(this.fuente, AL10.AL_BUFFERS_PROCESSED); hechos > 0 && this.cuantos < TROZOS; hechos--) {
				this.libres[this.cuantos++] = AL10.alSourceUnqueueBuffers(this.fuente);
			}
			int van = AL10.alGetSourcei(this.fuente, AL10.AL_BUFFERS_QUEUED);
			boolean parada = AL10.alGetSourcei(this.fuente, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING;
			if (parada && this.alimenta) {
				// Se ha quedado sin nada que tocar: hay que ir más por delante.
				colchon = Math.max(colchon, Math.min(colchon + TROZO, LEJOS));
				this.vuelve = VUELVE;
			}
			int canales = this.quien == YO ? 2 : 1, adelanto = this.quien == YO ? colchon : Math.max(colchon, DE_SOBRA);
			this.alimenta = !this.mezcla.callada();
			while (this.alimenta && van * TROZO < adelanto && this.cuantos > 0) {
				if (van > 0) {
					this.atender(ahora + van * TROZO * 1000L / Instrumento.HZ);
				}
				this.mezcla.genera(muestras, TROZO, canales);
				trozo.clear();
				for (int i = 0; i < TROZO * canales; i++) {
					trozo.put((short) (muestras[i] * (this.vuelve > 0 ? 32000 - 32000 * this.vuelve / VUELVE : 32000)));
					if (this.vuelve > 0 && i % canales == canales - 1) {
						this.vuelve--;
					}
				}
				int cual = this.libres[--this.cuantos];
				AL10.alBufferData(cual, canales == 2 ? AL10.AL_FORMAT_STEREO16 : AL10.AL_FORMAT_MONO16, trozo.flip(), Instrumento.HZ);
				AL10.alSourceQueueBuffers(this.fuente, cual);
				van++;
			}
			if (parada && van > 0) {
				AL10.alSourcePlay(this.fuente);
			}
			int va = this.quien == YO ? this.prepara() : -1;
			if (va >= 0) {
				this.oida = new Oida(va - (van * TROZO - AL10.alGetSourcei(this.fuente, AL11.AL_SAMPLE_OFFSET)) * 1000F / Instrumento.HZ, System.nanoTime());
			}
			if (AL10.alGetError() != AL10.AL_NO_ERROR) {
				this.cerrar();
			}
		}
	}

	private Orquesta() {
	}

	private static long ahora() {
		return System.nanoTime() / 1_000_000;
	}

	static Instrumento nueva(Timbre t) {
		return switch (t.manera()) {
			case TECLAS -> t.electronico() ? new Sintetizador() : new Piano(NotasGrabadas.de(t.clave()));
			case CUERDAS -> t.clave().equals("electrica") ? new Electrica(NotasGrabadas.de(t.clave())) : new Guitarra(NotasGrabadas.de(t.clave()));
			case SOPLO -> switch (t.clave()) {
				case "bocina" -> new Bocina(NotasGrabadas.de(t.clave()));
				case "gaita" -> new Gaita(NotasGrabadas.de(t.clave()), System.nanoTime());
				case "acordeon" -> new Acordeon(NotasGrabadas.de(t.clave()));
				case "trompeta" -> new Vara(NotasGrabadas.de(t.clave()), System.nanoTime());
				default -> new Voz(t.clave(), NotasGrabadas.de(t.clave()), System.nanoTime());
			};
			case GOLPES -> {
				Instrumento golpes = switch (t.clave()) {
					case "triangulo" -> new Triangulo();
					case "silbato" -> new Silbato();
					default -> new Percusion(t.clave(), NotasGrabadas.de(t.clave()));
				};
				yield Compas.conGuitarra(t.clave()) ? new ConGuitarra(golpes, new Guitarra(NotasGrabadas.de("guitarra"))) : golpes;
			}
		};
	}

	// ---- El aparato de sonido (mixin/LibraryMixin) ----

	public static void abrir() {
		synchronized (CANDADO) {
			int hz = ALC10.alcGetInteger(ALC10.alcGetContextsDevice(ALC10.alcGetCurrentContext()), ALC10.ALC_REFRESH);
			// Cada vez que el aparato pide sonido se lleva un buen trozo: hay que tenerlo entero, y algo más.
			colchon = hz > 0 ? Math.clamp(Instrumento.HZ / hz + TROZO * 3 / 2, 3 * TROZO, 16 * TROZO) : 6 * TROZO;
			abierta = true;
		}
	}

	public static void cerrar() {
		synchronized (CANDADO) {
			MUSICOS.values().forEach(Musico::cerrar);
			abierta = false;
		}
	}

	private static void despertar() {
		synchronized (CANDADO) {
			if (hilo == null) {
				hilo = new Thread(Orquesta::bucle, "CalvosCraft: instrumentos");
				hilo.setDaemon(true);
				hilo.setPriority(Thread.MAX_PRIORITY);
				hilo.start();
			}
		}
	}

	private static void bucle() {
		ShortBuffer trozo = MemoryUtil.memAllocShort(2 * TROZO);
		float[] muestras = new float[2 * TROZO];
		long activa = ahora();
		while (true) {
			synchronized (CANDADO) {
				long ahora = ahora();
				for (Musico m : MUSICOS.values()) {
					if (m.acabado(ahora)) {
						m.cerrar();
						MUSICOS.remove(m.quien, m);
						continue;
					}
					activa = ahora;
					m.atender(ahora);
					if (abierta) {
						m.sonar(muestras, trozo, ahora);
					}
				}
				if (ahora - activa > DESCANSA) {
					hilo = null;
					break;
				}
			}
			try {
				Thread.sleep(2);
			} catch (InterruptedException e) {
				synchronized (CANDADO) {
					hilo = null;
				}
				break;
			}
		}
		MemoryUtil.memFree(trozo);
	}

	// ---- Los músicos ----

	private static Musico musico(int quien, Timbre t) {
		Musico m = MUSICOS.get(quien);
		if (m == null || m.timbre != t) {
			if (m != null) {
				synchronized (CANDADO) {
					m.cerrar();
				}
			}
			m = new Musico(quien, t);
			MUSICOS.put(quien, m);
			colocar(Minecraft.getInstance(), m);
			despertar();
		}
		return m;
	}

	/** El de uno mismo. */
	static Musico yo(Timbre t) {
		return musico(YO, t);
	}

	/** Una banda que se escucha desde fuera: suena entera y por un solo sitio. @param ms por dónde va; @param alcance hasta dónde se oye */
	static void escucha(int banda, Tema t, int ms, Coro coro, Vec3 donde, float alcance) {
		Musico m = musico(BANDA - banda, null);
		m.x = (float) donde.x;
		m.y = (float) donde.y;
		m.z = (float) donde.z;
		m.alcance = alcance;
		m.ganancia = Mth.clamp(Minecraft.getInstance().options.getFinalSoundSourceVolume(SoundSource.RECORDS), 0, 1);
		m.tema(t.numero(), ms, coro);
	}

	/** Ya no se escucha desde fuera. @param ya si sigue sonando en otro sitio */
	static void deja(int banda, boolean ya) {
		Musico m = MUSICOS.get(BANDA - banda);
		if (m != null && m.prepara() >= 0) {
			if (ya) {
				m.corta();
			} else {
				m.tema(Tema.NINGUNO, 0);
			}
		}
	}

	/** Lo que toca esa persona ya suena dentro de una banda, o ha dejado de estarlo. */
	static void enBanda(int quien, boolean si) {
		Musico m = MUSICOS.get(quien);
		if (m != null && m.mudo != si) {
			m.voz().gesto(Instrumento.CALLA, 0, 0, 0);
			m.mudo = si;
		}
	}

	/** El acordeón que está tocando alguien, para dibujar su fuelle, o null. */
	static Acordeon acordeon(Entity quien) {
		Musico m = quien == Minecraft.getInstance().player ? MUSICOS.get(YO) : null;
		m = m == null || m.voz().callada() && MUSICOS.containsKey(quien.getId()) ? MUSICOS.get(quien.getId()) : m;
		return m != null && m.solo instanceof Acordeon a ? a : null;
	}

	/** Abre las grabaciones que usa. */
	static void abrir(Timbre t) {
		if (t.manera() == Timbre.Manera.TECLAS && !t.electronico()) {
			NotasGrabadas.de(t.clave()).preparar(Piano.tomas(), Piano.tomas());
		} else if (t.clave().equals("guitarra") || Compas.conGuitarra(t.clave())) {
			NotasGrabadas.de("guitarra").preparar(Guitarra.tomas(true), Guitarra.tomas(false));
		} else if (t.clave().equals("electrica")) {
			NotasGrabadas.de(t.clave()).preparar(Electrica.tomas(true), Electrica.tomas(false));
		}
		if (Percusion.es(t.clave())) {
			NotasGrabadas.de(t.clave()).preparar(List.of(), Percusion.tomas(t.clave()));
		} else if (Vara.es(t.clave())) {
			NotasGrabadas.de(t.clave()).preparar(Vara.tomas(), Vara.tomas());
		} else if (Voz.es(t.clave())) {
			NotasGrabadas.de(t.clave()).preparar(Voz.tomas(t.clave(), true), Voz.tomas(t.clave(), false));
		} else if (t.clave().equals("bocina")) {
			NotasGrabadas.de(t.clave()).preparar(List.of(), List.of(0, 1));
		} else if (t.clave().equals("acordeon")) {
			NotasGrabadas.de(t.clave()).preparar(Acordeon.tomas(), Acordeon.tomas());
		} else if (t.clave().equals("gaita")) {
			NotasGrabadas.de(t.clave()).preparar(Gaita.tomas(false), Gaita.tomas(true));
		}
	}

	/** Al coger un instrumento se prepara todo, para que la primera nota no llegue tarde. @param primera si no se había cogido antes */
	static void preparar(Timbre t, boolean primera) {
		abrir(t);
		if (!primera) {
			return;
		}
		Thread.ofPlatform().daemon().name("CalvosCraft: afinar").start(() -> {
			Mezcla m = new Mezcla(nueva(t));
			float[] nada = new float[2 * TROZO];
			boolean cuerdas = t.manera() == Timbre.Manera.CUERDAS, golpes = t.manera() == Timbre.Manera.GOLPES;
			if (Vara.es(t.clave())) {
				NotasGrabadas.de(t.clave()).espera(Vara.tomas().getFirst(), 3000);
			} else if (Voz.es(t.clave())) {
				NotasGrabadas.de(t.clave()).espera(Voz.tomas(t.clave(), false).getFirst(), 3000);
			} else if (t.clave().equals("gaita")) {
				NotasGrabadas.de(t.clave()).espera(Gaita.tomas(true).getLast(), 3000);
			} else if (t.clave().equals("electrica")) {
				NotasGrabadas.de(t.clave()).espera(Electrica.tomas(false).getLast(), 3000);
			}
			for (int i = 0; i < 400; i++) {
				if (golpes) {
					m.voz.gesto(i % 40 < 34 ? Instrumento.NOTA : Instrumento.CALLA, i / 5 % 5, .6F, 0);
					m.genera(nada, TROZO, 2);
					continue;
				}
				// En la eléctrica, también la cuerda de los solos.
				boolean rasga = cuerdas && (i < 200 || t.escalas().isEmpty());
				byte suena = (byte) (rasga ? Instrumento.CUERDA + i % 6 : Instrumento.NOTA);
				m.voz.gesto(i % 40 < 34 ? suena : Instrumento.CALLA, (rasga ? Guitarra.AIRE[i % 6] : cuerdas ? 64 : t.grave()) + i / 20 % 12, .6F, rasga ? 0 : i % 40 * .05F);
				m.genera(nada, TROZO, 2);
			}
		});
	}

	/** Lo que toca alguien cercano, o la melodía que el servidor toca por uno mismo. */
	static void recibir(GestosPayload p) {
		Timbre t = Timbre.de(p.instrumento());
		if (t == null) {
			return;
		}
		Musico m = musico(p.quien(), t);
		m.volumen = p.volumen();
		long ahora = ahora();
		int primero = p.gestos().stream().mapToInt(g -> p.reloj() - g.hace()).min().orElse(p.reloj());
		if (!m.conBase || m.cola.isEmpty() && m.mezcla.callada()) {
			m.base = ahora + MARGEN - primero;
			m.conBase = true;
		} else if (Math.abs(m.base + primero - ahora) > OTRO_RELOJ) {
			// Lo lleva ahora el servidor, o su juego: lo que quedaba por sonar iba con el otro.
			boolean quedaba = !m.cola.isEmpty();
			m.cola.clear();
			m.base = ahora + MARGEN - primero;
			if (quedaba) {
				m.cola.add(new Pendiente(primero, new Gesto(0, Instrumento.CALLA, (byte) 0, (byte) 0, (byte) 0)));
			}
		} else if (m.base + primero < ahora) {
			// Ha llegado tarde: lo que queda se retrasa un poco, en vez de atropellarse.
			m.base = ahora + 10 - primero;
		}
		p.gestos().forEach(g -> m.cola.add(new Pendiente(p.reloj() - g.hace(), g)));
	}

	private static void colocar(Minecraft mc, Musico m) {
		if (m.quien <= BANDA) {
			// La coloca quien la lleva (Banda).
			return;
		}
		Entity e = m.quien == YO ? mc.player : mc.level == null ? null : mc.level.getEntity(m.quien);
		if (e == null) {
			m.perdido = m.perdido < 0 ? ahora() : m.perdido;
			if (mc.level == null || ahora() - m.perdido > SIN_VERLO) {
				m.cola.clear();
				m.voz().gesto(Instrumento.CALLA, 0, 0, 0);
			}
			return;
		}
		m.perdido = -1;
		m.x = (float) e.getX();
		m.y = (float) e.getEyeY();
		m.z = (float) e.getZ();
		m.alcance = ALCANCE * Math.max(1, m.volumen);
		m.ganancia = Math.min(1, m.volumen) * Mth.clamp(mc.options.getFinalSoundSourceVolume(SoundSource.RECORDS), 0, 1);
		// Las canciones ya llevan la suya.
		m.mezcla.sala(m.prepara() >= 0 ? Tema.de(m.tema).grabada() ? 0 : CON_BASE : e.level().canSeeSky(e.blockPosition().above()) ? FUERA : DENTRO);
	}

	static void tic(Minecraft mc) {
		MUSICOS.values().forEach(m -> colocar(mc, m));
		if (mc.player != null && mc.player.tickCount % 200 == 0) {
			NotasGrabadas.repasar();
			TemaAbierto.repasar();
		}
	}
}
