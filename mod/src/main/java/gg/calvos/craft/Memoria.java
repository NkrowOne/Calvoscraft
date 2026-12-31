package gg.calvos.craft;

import com.sun.management.HotSpotDiagnosticMXBean;
import java.lang.management.ManagementFactory;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

/**
 * Con gente dentro, Java se queda con la memoria que va soltando, para no tener que limpiarla a cada momento. Sin nadie, la
 * devuelve al sistema: al minuto hace una limpieza completa (ver las opciones de despliegue/arrancar.sh).
 */
public final class Memoria {
	private static final int CADA = 100;
	private static Boolean jugando;

	private Memoria() {
	}

	static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (s.isDedicatedServer() && s.getTickCount() % CADA == 0) {
				comprobar(s);
			}
		});
	}

	private static void comprobar(MinecraftServer s) {
		boolean hay = !s.getPlayerList().getPlayers().isEmpty();
		if (jugando != null && jugando == hay) {
			return;
		}
		jugando = hay;
		try {
			HotSpotDiagnosticMXBean java = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
			// Entre los dos cambios, el mínimo nunca puede superar al máximo.
			java.setVMOption("MinHeapFreeRatio", "15");
			java.setVMOption("MaxHeapFreeRatio", hay ? "70" : "30");
			java.setVMOption("MinHeapFreeRatio", hay ? "40" : "15");
		} catch (RuntimeException e) {
			CalvosCraft.LOG.warn("No se puede ajustar la memoria de Java: {}", e.toString());
		}
	}
}
