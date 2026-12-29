package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;

/** Volar sobre las parcelas en las que se puede construir, a cambio de monedas. Solo gasta el tiempo que se está en el aire. */
public final class Vuelo {
	private static final int CADA = 4;
	private static final int GUARDAR = 60;
	/** Para bajar con suavidad si se acaba el tiempo o se sale de la parcela. */
	private static final int CAIDA = 20 * 20;

	/** A quién se le ha dado permiso, y los tics de vuelo que aún no se le han descontado. */
	private static final Map<UUID, Integer> VOLANDO = new HashMap<>();

	private Vuelo() {
	}

	static void sumar(ServerPlayer j, int segundos) {
		Parcelas.cambiar(j.getUUID(), c -> c.vuelo += segundos);
	}

	/** Lo que queda, para enseñarlo; vacío si no hay. */
	static String queda(UUID id) {
		int s = Parcelas.cuenta(id).vuelo;
		return s <= 0 ? "" : s < 60 ? s + " s" : (s + 59) / 60 + " min";
	}

	private static boolean puede(ServerPlayer j) {
		if (j.gameMode() != GameType.SURVIVAL || !j.isAlive() || !Sesion.iniciada(j) || j.level().dimension() != Level.OVERWORLD || Parcelas.cuenta(j.getUUID()).vuelo <= 0) {
			return false;
		}
		int zona = Plano.zona(j.getBlockX(), j.getBlockZ());
		return zona > 0 && Parcelas.puede(zona, j.getUUID());
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			UUID id = j.getUUID();
			boolean puede = puede(j);
			if (puede && !VOLANDO.containsKey(id)) {
				VOLANDO.put(id, 0);
				j.getAbilities().mayfly = true;
				j.onUpdateAbilities();
			} else if (!puede && VOLANDO.containsKey(id)) {
				quitar(j);
			} else if (puede && j.getAbilities().flying) {
				gastar(j, id);
			}
		}
	}

	private static void gastar(ServerPlayer j, UUID id) {
		int tics = VOLANDO.merge(id, CADA, Integer::sum);
		if (tics < 20) {
			return;
		}
		VOLANDO.put(id, tics - 20);
		int queda = Parcelas.gastarVuelo(id);
		if (queda % GUARDAR == 0) {
			Parcelas.guardar();
		}
		if (queda <= 10 || queda == 60 || queda % 600 == 0) {
			j.sendSystemMessage(Texto.de(queda > 0 ? "&bTe quedan " + queda(id) + " de vuelo" : "&fSe ha acabado el tiempo de vuelo"), true);
		}
	}

	private static void quitar(ServerPlayer j) {
		VOLANDO.remove(j.getUUID());
		if (j.gameMode() != GameType.SURVIVAL) {
			return; // En creativo o de espectador mandan sus propias reglas.
		}
		if (j.getAbilities().flying && j.isAlive()) {
			j.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, CAIDA, 0, false, false));
		}
		j.getAbilities().mayfly = false;
		j.getAbilities().flying = false;
		j.onUpdateAbilities();
	}

	public static void salir(ServerPlayer j) {
		if (VOLANDO.containsKey(j.getUUID())) {
			quitar(j);
			Parcelas.guardar();
		}
	}
}
