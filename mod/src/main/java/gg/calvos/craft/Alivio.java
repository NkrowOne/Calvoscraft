package gg.calvos.craft;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;

/**
 * Cuando el servidor no llega a los veinte tics por segundo, el juego entero va a cámara lenta para todos. Antes de que
 * ocurra, se acorta un poco la distancia a la que se mueven las criaturas y crecen los cultivos, que es lo que más cuesta
 * con muchos jugadores repartidos, y se recupera en cuanto sobra tiempo. Lo que se ve a lo lejos no cambia.
 */
public final class Alivio {
	/** Lo mínimo, en chunks: 64 bloques alrededor de cada jugador. */
	private static final int MINIMO = Integer.getInteger("calvoscraft.simulacionMinima", 4);
	private static final int CADA = 100;
	private static final long APURADO = 42_000_000;
	private static final long HOLGADO = 28_000_000;
	/** Comprobaciones seguidas, cada cinco segundos, antes de acortar y de recuperar. */
	private static final int PARA_ACORTAR = 3;
	private static final int PARA_RECUPERAR = 12;
	private static int apuros;
	private static int holguras;

	private Alivio() {
	}

	static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (s instanceof DedicatedServer d && s.getTickCount() % CADA == 0) {
				comprobar(d);
			}
		});
	}

	private static void comprobar(DedicatedServer s) {
		int normal = s.simulationDistance();
		int ahora = s.getPlayerList().getSimulationDistance();
		long tic = s.getAverageTickTimeNanos();
		if (s.getPlayerList().getPlayers().isEmpty()) {
			if (ahora < normal) {
				cambiar(s, normal, tic);
			}
			return;
		}
		apuros = tic > APURADO ? apuros + 1 : 0;
		holguras = tic < HOLGADO ? holguras + 1 : 0;
		if (apuros >= PARA_ACORTAR && ahora > MINIMO) {
			cambiar(s, ahora - 1, tic);
		} else if (holguras >= PARA_RECUPERAR && ahora < normal) {
			cambiar(s, ahora + 1, tic);
		}
	}

	private static void cambiar(MinecraftServer s, int distancia, long tic) {
		apuros = 0;
		holguras = 0;
		s.getPlayerList().setSimulationDistance(distancia);
		CalvosCraft.LOG.info("Distancia de simulación: {} chunks ({} ms por tic, {} jugadores)", distancia, tic / 1_000_000, s.getPlayerList().getPlayers().size());
	}
}
