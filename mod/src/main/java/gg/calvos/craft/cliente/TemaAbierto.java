package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Conjunta;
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
				Conjunta c = Conjunta.de(t);
				if (c != null) {
					short[][] partes = new short[Conjunta.Parte.values().length][];
					for (Conjunta.Parte p : Conjunta.Parte.values()) {
						partes[p.ordinal()] = c.grabada(p) ? abrir(donde(t, "_" + p.pista()), false) : null;
					}
					this.audio = new Cancion.Audio(abrir(donde(t, "_base"), true), null, null, partes);
					return;
				}
				// La melodía de quien da los golpes, o la guitarra que acompaña, suenan solas.
				String sola = t.golpes() ? "_suya" : t.acordes() ? "" : "_ritmo";
				this.audio = new Cancion.Audio(abrir(donde(t, ""), true), t.grabada() ? abrir(donde(t, "_suya"), true) : null, !sola.isEmpty() && esta(donde(t, sola)) ? abrir(donde(t, sola), true) : null, null);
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
		return esta(donde(t, Conjunta.de(t) == null ? "" : "_base"));
	}

	private static boolean esta(Identifier donde) {
		return Minecraft.getInstance().getResourceManager().getResource(donde).isPresent();
	}

	/** En una que se toca entre varios, todas sus partes son la misma. */
	static TemaAbierto de(Tema t) {
		Conjunta c = Conjunta.de(t);
		return TODOS.computeIfAbsent(c == null ? t : c.todo(), TemaAbierto::new);
	}

	/** @param dos si se quiere una muestra para cada oído, alternas; si no, una sola */
	private static short[] abrir(Identifier donde, boolean dos) throws IOException {
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(donde); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
			boolean uno = ogg.getFormat().getChannels() == 1;
			ShortBuffer b = ogg.readAll().asShortBuffer();
			if (!dos && uno) {
				short[] x = new short[b.remaining()];
				b.get(x);
				return x;
			}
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
