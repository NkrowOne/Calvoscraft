package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * El mapa pequeño de Bedrock (herramientas/generar_mapa_bedrock.py) se mueve solo, con las coordenadas que el juego ya conoce.
 * Lo único que no puede saber es si el jugador está en la ciudad o en las mismas coordenadas del Nether o de otro mundo: se lo dice esto.
 */
public final class MapaBedrock {
	/** Lo pone {@link gg.calvos.craft.red.ExtensionGeyser}: aquí no se puede nombrar a Geyser, que puede faltar. */
	public interface Avisador {
		void mapa(UUID jugador, boolean ve);
	}

	public static volatile Avisador avisador;
	/** Lo último que se ha dicho a cada uno. Quien vuelve a entrar es otro objeto: se le dice de nuevo. */
	private static final Map<ServerPlayer, Boolean> VEN = new WeakHashMap<>();

	private MapaBedrock() {
	}

	public static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			Avisador a = avisador;
			if (a == null || s.getTickCount() % 10 != 0) {
				return;
			}
			for (ServerPlayer j : s.getPlayerList().getPlayers()) {
				if (!Bedrock.es(j)) {
					continue;
				}
				boolean ve = j.level().dimension() == Level.OVERWORLD && Plano.enCiudad(j.getBlockX(), j.getBlockZ());
				if (!Boolean.valueOf(ve).equals(VEN.put(j, ve))) {
					a.mapa(j.getUUID(), ve);
				}
			}
		});
	}
}
