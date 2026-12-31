package gg.calvos.craft;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.ChunkPos;

/**
 * Cuando el servidor no llega a los veinte tics por segundo, el juego entero va a cámara lenta para todos. Antes de que
 * ocurra se ahorra trabajo donde menos se nota: las criaturas que están a más de 48 bloques de cualquier jugador se mueven,
 * y las nuevas se buscan sitio, uno de cada dos tics; si no basta, uno de cada cuatro. Se recupera en cuanto sobra tiempo.
 *
 * <p>Lo que está cerca de alguien, lo que tiene un objetivo, los jefes, los cultivos y las máquinas van siempre a su ritmo.
 */
public final class Alivio {
	private static final int CADA = 100;
	private static final long APURADO = 42_000_000;
	private static final long HOLGADO = 28_000_000;
	/** Comprobaciones seguidas, cada cinco segundos, antes de ahorrar más y de recuperar. */
	private static final int PARA_AHORRAR = 3;
	private static final int PARA_RECUPERAR = 12;
	/** Chunks alrededor de cada jugador en los que las criaturas van siempre a su ritmo. */
	private static final int CERCA = 3;
	/** 0 lo desactiva. */
	private static final int MAXIMO = Integer.getInteger("calvoscraft.alivio", 2);
	private static int nivel;
	private static int apuros;
	private static int holguras;
	private static final Map<ServerLevel, LongSet> CON_JUGADORES = new IdentityHashMap<>();

	private Alivio() {
	}

	static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (!s.isDedicatedServer()) {
				return;
			}
			if (s.getTickCount() % CADA == 0) {
				comprobar(s);
			}
			if (nivel > 0 && s.getTickCount() % 20 == 0) {
				s.getAllLevels().forEach(Alivio::apuntar);
			}
		});
	}

	private static void comprobar(MinecraftServer s) {
		long tic = s.getAverageTickTimeNanos();
		if (s.getPlayerList().getPlayers().isEmpty()) {
			if (nivel > 0) {
				poner(s, 0, tic);
			}
			return;
		}
		apuros = tic > APURADO ? apuros + 1 : 0;
		holguras = tic < HOLGADO ? holguras + 1 : 0;
		if (apuros >= PARA_AHORRAR && nivel < MAXIMO) {
			poner(s, nivel + 1, tic);
		} else if (holguras >= PARA_RECUPERAR && nivel > 0) {
			poner(s, nivel - 1, tic);
		}
	}

	private static void poner(MinecraftServer s, int nuevo, long tic) {
		nivel = nuevo;
		apuros = 0;
		holguras = 0;
		CON_JUGADORES.clear();
		if (nivel > 0) {
			s.getAllLevels().forEach(Alivio::apuntar);
		}
		CalvosCraft.LOG.info("Criaturas lejanas: {} ({} ms por tic, {} jugadores)",
			nivel == 0 ? "a su ritmo" : "uno de cada " + (1 << nivel) + " tics", tic / 1_000_000, s.getPlayerList().getPlayers().size());
	}

	private static void apuntar(ServerLevel mundo) {
		LongSet chunks = new LongOpenHashSet();
		for (ServerPlayer j : mundo.players()) {
			ChunkPos aqui = j.chunkPosition();
			for (int x = -CERCA; x <= CERCA; x++) {
				for (int z = -CERCA; z <= CERCA; z++) {
					chunks.add(ChunkPos.pack(aqui.x() + x, aqui.z() + z));
				}
			}
		}
		CON_JUGADORES.put(mundo, chunks);
	}

	private static boolean leToca(long tic) {
		return (tic & (1L << nivel) - 1) == 0;
	}

	/** Si en este tic se buscan sitios para criaturas nuevas. Los animales lo hacen cada 400 tics y no se saltan ninguno. */
	public static boolean aparecen(ServerLevel mundo) {
		return leToca(mundo.getGameTime());
	}

	/** Si esta criatura se queda quieta en este tic. */
	public static boolean descansa(ServerLevel mundo, Entity e) {
		if (nivel == 0 || leToca(mundo.getGameTime() + e.getId()) || !(e instanceof Mob m) || m.getTarget() != null
			|| m instanceof EnderDragon || m instanceof WitherBoss || m instanceof Raider r && r.hasActiveRaid()) {
			return false;
		}
		LongSet cerca = CON_JUGADORES.get(mundo);
		return cerca != null && !cerca.contains(e.chunkPosition().pack());
	}
}
