package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Ciudad;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Los dos aros de la plaza. */
public final class Portales {
	/** Jugadores que siguen dentro del arco: no se vuelve a disparar hasta que salgan. */
	private static final Set<UUID> DENTRO = new HashSet<>();

	private Portales() {
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % 4 != 0) {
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
			int lado = Ciudad.portalEn(j.getX(), j.getY(), j.getZ());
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
				Vec3 c = Ciudad.centroPortal(lado);
				nivel.sendParticles(lado < 0 ? ParticleTypes.WAX_ON : ParticleTypes.HAPPY_VILLAGER, c.x, c.y + 4, c.z, 5, 1.6, 1.8, 0.4, 0.02);
			}
		}
	}

	public static void olvidar(UUID id) {
		DENTRO.remove(id);
	}
}
