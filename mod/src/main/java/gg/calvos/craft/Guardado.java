package gg.calvos.craft;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/**
 * Los datos propios se escriben en otro hilo: esperar al disco en el del juego se nota como un tirón.
 *
 * <p>Lo que cambia varias veces en el mismo tic se escribe una sola, al terminar el tic. Si el disco va más despacio que
 * los cambios, se escribe solo lo último. Cuando algo no debe quedar a medias entre dos archivos (las monedas y el
 * inventario, por ejemplo), {@link #asegurar} espera a que lo pendiente esté en el disco.
 */
public final class Guardado {
	private static final ExecutorService HILO = Executors.newSingleThreadExecutor(tarea -> Thread.ofPlatform().daemon().name("Guardado").unstarted(tarea));
	private static final Map<Path, Supplier<String>> CAMBIADO = new LinkedHashMap<>();
	private static final Map<Path, String> LISTO = new LinkedHashMap<>();
	private static boolean cerrando;

	private Guardado() {
	}

	static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(s -> enviar());
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
			asegurar();
			cerrando = true;
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> asegurar());
	}

	/** @param texto lo que hay que escribir; se pide al terminar este tic, en el hilo del juego */
	public static void apuntar(Path archivo, Supplier<String> texto) {
		synchronized (CAMBIADO) {
			CAMBIADO.put(archivo, texto);
		}
		if (cerrando) {
			asegurar(); // Ya no hay más tics.
		}
	}

	private static void enviar() {
		synchronized (CAMBIADO) {
			if (CAMBIADO.isEmpty()) {
				return;
			}
			Map<Path, String> textos = new LinkedHashMap<>();
			CAMBIADO.forEach((archivo, texto) -> textos.put(archivo, texto.get()));
			CAMBIADO.clear();
			synchronized (LISTO) {
				LISTO.putAll(textos);
			}
		}
		HILO.execute(Guardado::escribir);
	}

	private static void escribir() {
		Map<Path, String> textos;
		synchronized (LISTO) {
			textos = new LinkedHashMap<>(LISTO);
			LISTO.clear();
		}
		textos.forEach((archivo, texto) -> {
			try {
				Archivos.escribir(archivo, texto);
			} catch (IOException | RuntimeException e) {
				CalvosCraft.LOG.error("No se ha podido guardar {}", archivo.getFileName(), e);
			}
		});
	}

	/** Vuelve cuando lo apuntado hasta ahora está en el disco. */
	public static void asegurar() {
		enviar();
		try {
			HILO.submit(() -> {
			}).get();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (ExecutionException e) {
			throw new IllegalStateException(e);
		}
	}
}
