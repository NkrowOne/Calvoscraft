package medidor;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/**
 * Mod solo para pruebas, nunca para el servidor real. Anota en tics.csv cada tic (hora, trabajo y periodo, en milésimas) y,
 * en lentos.txt, qué estaba haciendo el hilo del juego en los que pasan de -Dmedidor.umbral (80). Lo resumen tics.py y parones.py.
 *
 * <p>Se compila con javac y las clases del juego y de Fabric en el classpath, y se empaqueta con fabric.mod.json.
 */
public final class Medidor implements DedicatedServerModInitializer {
	private static final double UMBRAL = Double.parseDouble(System.getProperty("medidor.umbral", "80"));
	private static final ArrayDeque<Muestra> ULTIMAS = new ArrayDeque<>();
	private static volatile long inicio;
	private static volatile long fin;
	private static volatile Thread hilo;
	private static int tic;
	private static PrintWriter tics;
	private static PrintWriter lentos;

	private record Muestra(long cuando, StackTraceElement[] pila) {
	}

	@Override
	public void onInitializeServer() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			hilo = Thread.currentThread();
			try {
				tics = new PrintWriter(new BufferedWriter(new FileWriter("tics.csv"), 4096), false);
				lentos = new PrintWriter(new FileWriter("lentos.txt"));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			Thread.ofPlatform().daemon().name("medidor").priority(Thread.MAX_PRIORITY).start(Medidor::mirar);
		});
		ServerTickEvents.START_SERVER_TICK.register(s -> {
			long ahora = System.nanoTime();
			if (inicio != 0 && tics != null) {
				apuntar(inicio, fin, ahora);
			}
			inicio = ahora;
			tic++;
		});
		ServerTickEvents.END_SERVER_TICK.register(s -> fin = System.nanoTime());
	}

	private static void apuntar(long desde, long hasta, long siguiente) {
		double trabajo = (hasta - desde) / 1e6;
		double periodo = (siguiente - desde) / 1e6;
		tics.printf(Locale.ROOT, "%d,%.2f,%.2f%n", System.currentTimeMillis(), trabajo, periodo);
		if (periodo <= UMBRAL) {
			return;
		}
		List<Muestra> muestras;
		synchronized (ULTIMAS) {
			muestras = ULTIMAS.stream().filter(m -> m.cuando >= desde && m.cuando <= siguiente).toList();
		}
		Map<String, Integer> pilas = new LinkedHashMap<>();
		for (Muestra m : muestras) {
			StringBuilder pila = new StringBuilder();
			for (int i = 0; i < Math.min(45, m.pila.length); i++) {
				StackTraceElement e = m.pila[i];
				pila.append("\n    ").append(e.getClassName()).append('.').append(e.getMethodName()).append(':').append(e.getLineNumber());
			}
			pilas.merge(pila.toString(), 1, Integer::sum);
		}
		lentos.printf(Locale.ROOT, "=== %tT.%<tL tic %d trabajo %.1f periodo %.1f%n%d muestras%n", new Date(), tic, trabajo, periodo, muestras.size());
		new ArrayList<>(pilas.entrySet()).stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(4)
			.forEach(e -> lentos.println("  " + e.getValue() + "/" + muestras.size() + e.getKey()));
		lentos.flush();
	}

	/** Mira el hilo del juego cada 5 ms, solo cuando el tic ya va largo. */
	private static void mirar() {
		while (true) {
			LockSupport.parkNanos(5_000_000);
			long ahora = System.nanoTime();
			if (fin < inicio && ahora - inicio > 25_000_000 || fin >= inicio && ahora - inicio > 55_000_000) {
				Muestra m = new Muestra(ahora, hilo.getStackTrace());
				synchronized (ULTIMAS) {
					ULTIMAS.add(m);
					while (ULTIMAS.size() > 4000) {
						ULTIMAS.poll();
					}
				}
			}
		}
	}
}
