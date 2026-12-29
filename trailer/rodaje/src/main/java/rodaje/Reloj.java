package rodaje;

import net.minecraft.util.Util;

/** Reloj del juego que se puede parar y mover a mano: así cada fotograma dura lo que tiene que durar, tarde lo que tarde en dibujarse. */
public final class Reloj {
	private static volatile boolean manual;
	private static volatile long ahora;
	private static volatile long desfase;

	private Reloj() {
	}

	public static void instalar() {
		Util.setTimeSource(Reloj::nanos);
	}

	public static long nanos() {
		return manual ? ahora : System.nanoTime() + desfase;
	}

	public static synchronized void parar() {
		if (!manual) {
			ahora = System.nanoTime() + desfase;
			manual = true;
		}
	}

	public static void avanzar(long ns) {
		ahora += ns;
	}

	public static synchronized void soltar() {
		if (manual) {
			desfase = ahora - System.nanoTime();
			manual = false;
		}
	}

	public static boolean manual() {
		return manual;
	}
}
