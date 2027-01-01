package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.musica.Piano;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ShortBuffer;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.sounds.JOrbisAudioStream;

/**
 * Las notas grabadas de un instrumento: calvoscraft/timbres/CLAVE, con el número de cada nota y una letra, s si es suave y f si es fuerte.
 * Abiertas ocupan unos cuarenta megas: se abren cuando alguien toca y se olvidan al rato.
 */
final class NotasGrabadas implements Piano.Notas {
	/** Cuánto se guardan sin que nadie las use, en milésimas. */
	private static final int OLVIDA = 120_000;
	private static final Map<String, NotasGrabadas> TODAS = new ConcurrentHashMap<>();
	/** La última que se pide es la que hace falta ya. */
	private static final LinkedBlockingDeque<Runnable> COLA = new LinkedBlockingDeque<>() {
		@Override
		public boolean offer(Runnable r) {
			return super.offerFirst(r);
		}
	};
	private static final ExecutorService ABRE = new ThreadPoolExecutor(2, 2, 20, TimeUnit.SECONDS, COLA, r -> {
		Thread t = new Thread(r, "CalvosCraft: notas");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		return t;
	});

	static {
		((ThreadPoolExecutor) ABRE).allowCoreThreadTimeOut(true);
	}

	private final String clave;
	private final Map<Integer, short[]> abiertas = new ConcurrentHashMap<>();
	private final Map<Integer, Boolean> pedidas = new ConcurrentHashMap<>();
	private volatile long usada = System.currentTimeMillis();

	private NotasGrabadas(String clave) {
		this.clave = clave;
	}

	static NotasGrabadas de(String clave) {
		return TODAS.computeIfAbsent(clave, NotasGrabadas::new);
	}

	@Override
	public short[] de(int nota, boolean fuerte) {
		this.usada = System.currentTimeMillis();
		short[] x = this.abiertas.get(cual(nota, fuerte));
		if (x == null) {
			this.pedir(nota, fuerte);
		}
		return x;
	}

	private static int cual(int nota, boolean fuerte) {
		return 2 * nota + (fuerte ? 1 : 0);
	}

	private void pedir(int nota, boolean fuerte) {
		int cual = cual(nota, fuerte);
		if (this.pedidas.putIfAbsent(cual, true) == null) {
			ABRE.execute(() -> this.abrir(nota, fuerte));
		}
	}

	/** Las abre todas. @param fuertes y suaves, primero las que más se tocan */
	void preparar(List<Integer> fuertes, List<Integer> suaves) {
		this.usada = System.currentTimeMillis();
		// La última que se pide es la primera que se abre.
		for (int i = Math.max(fuertes.size(), suaves.size()) - 1; i >= 0; i--) {
			if (i < fuertes.size()) {
				this.pedir(fuertes.get(i), true);
			}
			if (i < suaves.size()) {
				this.pedir(suaves.get(i), false);
			}
		}
	}

	private void abrir(int nota, boolean fuerte) {
		String donde = "/calvoscraft/timbres/" + this.clave + "/" + nota + (fuerte ? "f" : "s") + ".ogg";
		try (InputStream in = NotasGrabadas.class.getResourceAsStream(donde); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
			ShortBuffer b = ogg.readAll().asShortBuffer();
			short[] x = new short[b.remaining()];
			b.get(x);
			this.abiertas.put(cual(nota, fuerte), x);
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se ha podido abrir {}", donde, e);
			this.abiertas.put(cual(nota, fuerte), new short[8]);
		}
	}

	/** Espera a que se abra una, como mucho esos milisegundos. Nunca en el hilo del juego ni en el del sonido. */
	void espera(int nota, int ms) {
		try {
			for (; this.de(nota, false) == null && ms > 0; ms -= 10) {
				Thread.sleep(10);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	/** Mientras se tiene en la mano, aunque no se toque. */
	void enUso() {
		this.usada = System.currentTimeMillis();
	}

	/** Olvida las que hace rato que nadie usa. */
	static void repasar() {
		long ahora = System.currentTimeMillis();
		TODAS.values().removeIf(n -> ahora - n.usada > OLVIDA);
	}
}
