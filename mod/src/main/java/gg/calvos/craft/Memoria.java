package gg.calvos.craft;

import com.sun.management.HotSpotDiagnosticMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

/**
 * Cuándo limpia Java la memoria y cuánta se queda, según haya gente o no (las opciones, en despliegue/arrancar.sh).
 *
 * <p>Con gente, Java decidía por su cuenta cuándo repasar la memoria ocupada, y con lo justa que va se pasaba el día
 * repasándola: un repaso cada pocos segundos que no encontraba nada que soltar. Ahora no empieza él: se le pide aquí cuando
 * lo ocupado ha crecido de verdad desde el último repaso, o cuando lleva diez minutos sin hacer ninguno.
 *
 * <p>Sin nadie, al minuto hace una limpieza completa y devuelve la memoria al sistema. Una basta: las siguientes, que hacía
 * cada minuto sin que nada hubiera cambiado, se espacian. Antes se sueltan los planos de las estructuras, que ya no hacen falta.
 */
public final class Memoria {
	private static final long MB = 1 << 20;
	private static final long CADA_MS = 2000;
	/** Lo que tiene que crecer lo ocupado desde el último repaso para pedir otro: una octava parte y un poco más. */
	private static final long MARGEN = 48 * MB;
	private static final long ENTRE_REPASOS_NS = 20_000_000_000L;
	private static final long SIN_REPASO_NS = 600_000_000_000L;
	private static final String SIN_NADIE_MS = "600000";
	/** Sin nadie, lo que se espera antes de soltar los planos de las estructuras: antes de la limpieza completa. */
	private static final long PLANOS_NS = 20_000_000_000L;
	private static volatile int jugadores;

	private Memoria() {
	}

	static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (s.getTickCount() % 20 == 0) {
				jugadores = s.getPlayerCount();
			}
		});
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			if (s.isDedicatedServer()) {
				Thread.ofPlatform().daemon().name("Memoria").start(() -> vigilar(s));
			}
		});
	}

	/** En su propio hilo: sin nadie el servidor deja de dar tics, y pedir un repaso es esperar a que termine. */
	private static void vigilar(MinecraftServer s) {
		try {
			HotSpotDiagnosticMXBean java = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
			MemoryPoolMXBean ocupado = ManagementFactory.getMemoryPoolMXBeans().stream().filter(p -> p.getName().equals("G1 Old Gen")).findAny().orElse(null);
			GarbageCollectorMXBean repasos = limpieza("G1 Concurrent GC");
			GarbageCollectorMXBean ligeras = limpieza("G1 Young Generation");
			GarbageCollectorMXBean completas = limpieza("G1 Old Generation");
			if (ocupado == null || repasos == null || ligeras == null || completas == null) {
				return; // Otra forma de limpiar la memoria: se deja como venga.
			}
			// Solo si el servidor se ha arrancado para ello: sin esas opciones, pedir un repaso detendría el juego medio segundo.
			boolean aSuHora = opcion(java, "ExplicitGCInvokesConcurrent").equals("true") && opcion(java, "G1UseAdaptiveIHOP").equals("false");
			String conGenteMs = opcion(java, "G1PeriodicGCInterval");
			Boolean jugando = null;
			boolean espaciada = false;
			boolean conPlanos = false;
			long alVaciarse = 0;
			long base = Long.MAX_VALUE;
			long ultimo = System.nanoTime();
			long vistos = repasos.getCollectionCount();
			long crecidoEn = -1;
			while (s.isRunning()) {
				Thread.sleep(CADA_MS);
				boolean hay = jugadores > 0;
				if (jugando == null || jugando != hay) {
					jugando = hay;
					// Entre los dos cambios, el mínimo nunca puede superar al máximo.
					java.setVMOption("MinHeapFreeRatio", "15");
					java.setVMOption("MaxHeapFreeRatio", !hay ? "30" : aSuHora ? "45" : "70");
					java.setVMOption("MinHeapFreeRatio", !hay ? "15" : aSuHora ? "35" : "40");
					if (hay && espaciada) {
						java.setVMOption("G1PeriodicGCInterval", conGenteMs);
						espaciada = false;
					}
					alVaciarse = completas.getCollectionCount();
					conPlanos = true;
					base = Long.MAX_VALUE;
					ultimo = System.nanoTime();
					crecidoEn = -1;
				}
				if (!hay) {
					if (conPlanos && System.nanoTime() - ultimo > PLANOS_NS) {
						Plantillas.soltarTodas(s);
						conPlanos = false;
					}
					if (!espaciada && !conGenteMs.equals("0") && completas.getCollectionCount() != alVaciarse) {
						java.setVMOption("G1PeriodicGCInterval", SIN_NADIE_MS);
						espaciada = true;
					}
					continue;
				}
				if (!aSuHora) {
					continue;
				}
				long ahora = System.nanoTime();
				long hay2 = ocupado.getUsage().getUsed();
				if (repasos.getCollectionCount() != vistos) { // Lo ha empezado Java, que sigue pudiendo si se llena.
					vistos = repasos.getCollectionCount();
					base = hay2;
					ultimo = ahora;
					crecidoEn = -1;
					continue;
				}
				base = Math.min(base, hay2);
				boolean toca = ahora - ultimo > SIN_REPASO_NS;
				if (!toca && ahora - ultimo > ENTRE_REPASOS_NS && hay2 > base + base / 8 + MARGEN) {
					// Un objeto enorme recién creado también cuenta como ocupado: que siga ahí tras otra limpieza ligera.
					long limpiezas = ligeras.getCollectionCount();
					if (crecidoEn < 0) {
						crecidoEn = limpiezas;
					}
					toca = limpiezas != crecidoEn;
				} else if (!toca) {
					crecidoEn = -1;
				}
				if (toca) {
					System.gc();
					vistos = repasos.getCollectionCount();
					base = ocupado.getUsage().getUsed();
					ultimo = System.nanoTime();
					crecidoEn = -1;
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException e) {
			CalvosCraft.LOG.warn("No se puede ajustar la memoria de Java: {}", e.toString());
		}
	}

	private static GarbageCollectorMXBean limpieza(String nombre) {
		return ManagementFactory.getGarbageCollectorMXBeans().stream().filter(g -> g.getName().equals(nombre)).findAny().orElse(null);
	}

	private static String opcion(HotSpotDiagnosticMXBean java, String nombre) {
		return java.getVMOption(nombre).getValue();
	}
}
