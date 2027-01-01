package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Ciudad;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Los dos portales de la plaza. */
public final class Portales {
	/** Jugadores que siguen dentro del arco: no se vuelve a disparar hasta que salgan. */
	private static final Set<UUID> DENTRO = new HashSet<>();

	private static final ColorParticleOption HOJA = ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF6DA03C);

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
			ambiente(nivel, servidor.getTickCount() / 4);
		}
	}

	/** Un poco de polvo dorado en el hueco, y lo que cae de arriba: hojas en uno y pétalos en el otro. De noche, luciérnagas entre los robles. */
	private static void ambiente(ServerLevel nivel, int vez) {
		for (int lado = -1; lado <= 1; lado += 2) {
			Vec3 c = Ciudad.centroPortal(lado);
			boolean salvaje = lado > 0;
			nivel.sendParticles(ParticleTypes.WAX_ON, c.x, c.y + 2.2, c.z + 1.4, 1, 1.2, 1.1, 0.2, 0.02);
			if (vez % 5 == 0) {
				nivel.sendParticles(salvaje ? HOJA : ParticleTypes.CHERRY_LEAVES, c.x, c.y + 5, c.z + 2.8, 1, 2.2, 0.3, 0.4, 0);
			}
			if (salvaje && vez % 10 == 0 && nivel.isDarkOutside()) {
				nivel.sendParticles(ParticleTypes.FIREFLY, c.x, c.y + 1.5, c.z + 3, 2, 3, 0.7, 0.8, 0);
			}
		}
	}

	public static void olvidar(UUID id) {
		DENTRO.remove(id);
	}
}
