package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.musica.Cancion;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ShortBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.Identifier;

/** El sonido de una canción ({@link Tema}), que llega con los gráficos del servidor. Abierta, cada parte ocupa unos quince megas: se abre al elegirla o al oírsela a alguien, y se olvida al rato. */
final class TemaAbierto implements Cancion.Fuente {
	/** Cuánto se guarda sin que nadie lo use, en milésimas. */
	private static final int OLVIDA = 120_000;
	private static final Map<Tema, TemaAbierto> TODOS = new ConcurrentHashMap<>();

	private volatile Cancion.Audio audio;
	private volatile long usado = System.currentTimeMillis();

	private TemaAbierto(Tema t) {
		Thread.ofPlatform().daemon().name("CalvosCraft: canción").priority(Thread.NORM_PRIORITY - 1).start(() -> {
			try {
				this.audio = new Cancion.Audio(abrir(donde(t, "")), t.grabada() ? abrir(donde(t, "_suya")) : null, t.golpes() && esta(donde(t, "_suya")) ? abrir(donde(t, "_suya")) : !t.acordes() && esta(donde(t, "_ritmo")) ? abrir(donde(t, "_ritmo")) : null);
			} catch (IOException | RuntimeException e) {
				CalvosCraft.LOG.warn("No se ha podido abrir la canción {}", t.clave(), e);
			}
		});
	}

	private static Identifier donde(Tema t, String parte) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "temas/" + t.clave() + parte + ".ogg");
	}

	/** Si ha llegado: sin la clave de los sonidos, al construir el servidor no entra. */
	static boolean hay(Tema t) {
		return esta(donde(t, ""));
	}

	private static boolean esta(Identifier donde) {
		return Minecraft.getInstance().getResourceManager().getResource(donde).isPresent();
	}

	static TemaAbierto de(Tema t) {
		return TODOS.computeIfAbsent(t, TemaAbierto::new);
	}

	private static short[] abrir(Identifier donde) throws IOException {
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(donde); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
			boolean uno = ogg.getFormat().getChannels() == 1;
			ShortBuffer b = ogg.readAll().asShortBuffer();
			short[] x = new short[b.remaining() * (uno ? 2 : 1)];
			if (!uno) {
				b.get(x);
			}
			for (int i = 0; uno && i < x.length; i += 2) {
				x[i] = x[i + 1] = b.get();
			}
			return x;
		}
	}

	@Override
	public Cancion.Audio audio() {
		this.usado = System.currentTimeMillis();
		return this.audio;
	}

	/** Olvida las que hace rato que nadie usa. */
	static void repasar() {
		long ahora = System.currentTimeMillis();
		TODOS.values().removeIf(t -> ahora - t.usado > OLVIDA);
	}
}
