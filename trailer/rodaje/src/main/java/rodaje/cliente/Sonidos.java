package rodaje.cliente;

import java.io.PrintWriter;
import java.util.Locale;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;

/** Apunta cada sonido del juego con su segundo y su sitio, para mezclarlo después a la perfección. */
public final class Sonidos {
	static PrintWriter hoja;

	private Sonidos() {
	}

	public static void apuntar(SoundInstance s, SoundManager m) {
		PrintWriter h = hoja;
		if (h == null) {
			return;
		}
		try {
			if (s.getOrResolve(m) == null || s.getSound() == null) {
				return;
			}
			Sound q = s.getSound();
			float v = s.getVolume();
			h.printf(Locale.ROOT, "{\"t\":%.4f,\"s\":\"%s\",\"id\":\"%s\",\"x\":%.3f,\"y\":%.3f,\"z\":%.3f,\"v\":%.4f,\"p\":%.4f,\"rel\":%b,\"att\":%.2f,\"src\":\"%s\",\"loop\":%b}%n",
				Director.video(), q.getPath(), s.getIdentifier(), s.getX(), s.getY(), s.getZ(), v, s.getPitch(), s.isRelative(),
				s.getAttenuation() == SoundInstance.Attenuation.NONE ? 0 : q.getAttenuationDistance(v), s.getSource().getName(), s.isLooping());
		} catch (RuntimeException e) {
			Director.LOG.warn("No se pudo apuntar {}", s.getIdentifier(), e);
		}
	}
}
