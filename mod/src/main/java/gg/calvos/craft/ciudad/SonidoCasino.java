package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * El ambiente de la sala y la fanfarria de los premios grandes (herramientas/generar_sonidos_casino.py). Los de cada juego los pone el suyo.
 * El ambiente va en «Ambiente», en los ajustes de sonido de Minecraft: cada jugador lo sube, lo baja o lo quita. Solo lo oye quien tiene los sonidos del servidor.
 */
public final class SonidoCasino {
	/** Las piezas del ambiente y lo que dura cada una hasta que entra la siguiente, en tics: lo mismo que en el generador. */
	private static final int PIEZAS = 3, DURA = 480;
	/** De fondo: por debajo del efecto más flojo de las máquinas y unos 10 dB por debajo de la sala más tranquila de la Sala de Fiestas. */
	private static final float AMBIENTE = 0.08F;
	/** La sala por dentro, con sus dos plantas, y lo que hay que alejarse para dejar de oírla: así no se corta y vuelve al pisar el umbral. */
	private static final int OESTE = -40, ESTE = 40, NORTE = 388, SUR = 412, SUELO = 74, TECHO = 98, MARGEN = 3;
	private static final int LEJOS = 40;

	/** Qué pieza oye cada uno y cuándo le toca la siguiente. */
	private record Oye(int pieza, int hasta) {
	}

	private static final Map<UUID, Oye> OYEN = new HashMap<>();

	private SonidoCasino() {
	}

	private static Identifier clave(String cual) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "sala." + cual);
	}

	private static boolean dentro(ServerPlayer j, int margen) {
		return j.level().dimension() == Level.OVERWORLD && j.getX() > OESTE - margen && j.getX() < ESTE + margen && j.getZ() > NORTE - margen && j.getZ() < SUR + margen && j.getY() > SUELO && j.getY() < TECHO;
	}

	public static void tick(MinecraftServer s) {
		int ahora = s.getTickCount();
		if (ahora % 10 != 0) {
			return;
		}
		OYEN.keySet().removeIf(id -> s.getPlayerList().getPlayer(id) == null);
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Oye o = OYEN.get(j.getUUID());
			if (!dentro(j, o == null ? 0 : MARGEN)) {
				if (o != null) {
					OYEN.remove(j.getUUID());
					j.connection.send(new ClientboundStopSoundPacket(clave("ambiente_" + o.pieza), SoundSource.AMBIENT));
				}
			} else if ((o == null || ahora >= o.hasta) && (PaqueteRecursos.tiene(j) || Bedrock.es(j))) {
				// Nunca la misma dos veces seguidas.
				int cual = o == null ? ThreadLocalRandom.current().nextInt(PIEZAS) : (o.pieza + 1 + ThreadLocalRandom.current().nextInt(PIEZAS - 1)) % PIEZAS;
				OYEN.put(j.getUUID(), new Oye(cual, ahora + DURA));
				Holder<SoundEvent> que = Holder.direct(SoundEvent.createFixedRangeEvent(clave("ambiente_" + cual), 100));
				// En Java va con el jugador; en Bedrock se queda donde estaba, pero se oye igual en toda la sala.
				Packet<?> p = Bedrock.es(j) ? new ClientboundSoundPacket(que, SoundSource.AMBIENT, j.getX(), j.getEyeY(), j.getZ(), AMBIENTE, 1, 0) : new ClientboundSoundEntityPacket(que, SoundSource.AMBIENT, j, AMBIENTE, 1, 0);
				j.connection.send(p);
				MusicaFiesta.sinLaDelJuego(j);
			} else if (o != null && ahora % 40 == 0) {
				MusicaFiesta.sinLaDelJuego(j);
			}
		}
	}

	/** La fanfarria de un premio grande. La oye entera quien gana; los demás, más baja y según lo lejos que estén. */
	static void premio(Vec3 donde, UUID quien, boolean mayor) {
		SoundEvent propio = SoundEvent.createFixedRangeEvent(clave(mayor ? "premio_mayor" : "gran_premio"), mayor ? LEJOS : LEJOS / 2);
		for (ServerPlayer j : CalvosCraft.servidor().overworld().players()) {
			boolean suyo = j.getUUID().equals(quien);
			if (!suyo && j.position().distanceToSqr(donde) > LEJOS * LEJOS) {
				continue;
			}
			SoundEvent s = PaqueteRecursos.tiene(j) || Bedrock.es(j) ? propio : SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
			j.connection.send(new ClientboundSoundPacket(Holder.direct(s), SoundSource.BLOCKS, donde.x, donde.y, donde.z, suyo ? 0.9F : 0.45F, 1, 0));
		}
	}
}
