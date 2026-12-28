package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Constructor;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Los dos arcos de la plaza. */
public final class Portales {
	/** Jugadores que siguen dentro del arco: no se vuelve a disparar hasta que salgan. */
	private static final Set<UUID> DENTRO = new HashSet<>();

	private Portales() {
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % 5 != 0) {
			return;
		}
		ServerLevel nivel = servidor.overworld();
		boolean hayAlguien = false;
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (j.level().dimension() != Level.OVERWORLD || j.isSpectator() || !Sesion.iniciada(j)) {
				DENTRO.remove(j.getUUID());
				continue;
			}
			hayAlguien |= Math.abs(j.getX()) < 100 && Math.abs(j.getZ()) < 100;
			int lado = Constructor.portalEn(j.getX(), j.getY(), j.getZ());
			if (lado == 0) {
				DENTRO.remove(j.getUUID());
			} else if (DENTRO.add(j.getUUID())) {
				if (lado < 0) {
					Comandos.miParcela(j);
				} else {
					Salvaje.viajar(j);
				}
			}
		}
		if (hayAlguien) {
			for (int lado = -1; lado <= 1; lado += 2) {
				BlockPos c = Constructor.centroPortal(lado);
				nivel.sendParticles(lado < 0 ? ParticleTypes.WAX_ON : ParticleTypes.REVERSE_PORTAL, c.getX() + 0.5, c.getY() + 2.5, c.getZ(), 14, 0.1, 1.5, 1.4, 0.02);
			}
		}
	}

	public static void olvidar(UUID id) {
		DENTRO.remove(id);
	}
}
