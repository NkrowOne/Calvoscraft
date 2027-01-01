package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.fabricmc.loader.api.FabricLoader;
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
 * La música de fondo de la sala y la fanfarria de los premios grandes (herramientas/generar_sonidos_casino.py). Los sonidos de cada juego los pone el suyo.
 * Los temas están cifrados, porque el repositorio es público (herramientas/sonidos_aparte.py). Si faltan, la sala se queda sin música.
 * El ambiente va en «Ambiente», en los ajustes de sonido de Minecraft: cada jugador lo sube, lo baja o lo quita. Solo lo oye quien tiene los sonidos del servidor.
 */
public final class SonidoCasino {
	/** Lo que dura cada tema hasta que entra el siguiente, en tics. El final de uno se funde con el principio del otro. */
	private static final int[] DURA = {1980, 1870, 1980, 1880, 1980, 1970};
	/** De fondo: por debajo del efecto más flojo de las máquinas y unos 10 dB por debajo de la sala más tranquila de la Sala de Fiestas. */
	private static final float AMBIENTE = 0.12F;
	/** La sala por dentro, con sus dos plantas, y lo que hay que alejarse para dejar de oírla: así no se corta y vuelve al pisar el umbral. */
	private static final int OESTE = -40, ESTE = 40, NORTE = 388, SUR = 412, SUELO = 74, TECHO = 98, MARGEN = 3;
	private static final int LEJOS = 40;

	/** Lo que lleva oído cada uno. Se conserva al salir de la sala: cuando vuelve, no empieza otra vez por el mismo tema. */
	private static final class Oyente {
		private final List<Integer> quedan = new ArrayList<>();
		private int tema = -1, hasta;
		private boolean dentro;

		/** Los oye todos, cada vez en un orden, antes de repetir ninguno; y nunca el mismo dos veces seguidas. */
		private void siguiente(int ahora) {
			if (this.quedan.isEmpty()) {
				this.quedan.addAll(TEMAS);
				Collections.shuffle(this.quedan);
				if (this.quedan.getLast() == this.tema) {
					Collections.swap(this.quedan, 0, this.quedan.size() - 1);
				}
			}
			this.tema = this.quedan.removeLast();
			this.hasta = ahora + DURA[this.tema];
			this.dentro = true;
		}
	}

	/** Los temas que están en el juego. */
	private static final List<Integer> TEMAS = IntStream.range(0, DURA.length).filter(SonidoCasino::esta).boxed().toList();
	private static final Map<UUID, Oyente> OYEN = new HashMap<>();

	private SonidoCasino() {
	}

	private static Identifier clave(String cual) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "sala." + cual);
	}

	private static boolean esta(int tema) {
		return FabricLoader.getInstance().getModContainer(CalvosCraft.ID).orElseThrow().findPath("assets/calvoscraft/sounds/sala/ambiente_" + tema + ".ogg").isPresent();
	}

	private static boolean dentro(ServerPlayer j, int margen) {
		return j.level().dimension() == Level.OVERWORLD && j.getX() > OESTE - margen && j.getX() < ESTE + margen && j.getZ() > NORTE - margen && j.getZ() < SUR + margen && j.getY() > SUELO && j.getY() < TECHO;
	}

	public static void tick(MinecraftServer s) {
		int ahora = s.getTickCount();
		if (ahora % 10 != 0 || TEMAS.isEmpty()) {
			return;
		}
		OYEN.keySet().removeIf(id -> s.getPlayerList().getPlayer(id) == null);
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Oyente o = OYEN.get(j.getUUID());
			boolean oye = o != null && o.dentro;
			if (!dentro(j, oye ? MARGEN : 0)) {
				if (oye) {
					o.dentro = false;
					j.connection.send(new ClientboundStopSoundPacket(clave("ambiente_" + o.tema), SoundSource.AMBIENT));
				}
			} else if ((!oye || ahora >= o.hasta) && (PaqueteRecursos.tiene(j) || Bedrock.es(j))) {
				o = OYEN.computeIfAbsent(j.getUUID(), id -> new Oyente());
				o.siguiente(ahora);
				Holder<SoundEvent> que = Holder.direct(SoundEvent.createFixedRangeEvent(clave("ambiente_" + o.tema), 100));
				// En Java va con el jugador; en Bedrock se queda donde estaba, pero se oye igual en toda la sala.
				Packet<?> p = Bedrock.es(j) ? new ClientboundSoundPacket(que, SoundSource.AMBIENT, j.getX(), j.getEyeY(), j.getZ(), AMBIENTE, 1, 0) : new ClientboundSoundEntityPacket(que, SoundSource.AMBIENT, j, AMBIENTE, 1, 0);
				j.connection.send(p);
				MusicaFiesta.sinLaDelJuego(j);
			} else if (oye && ahora % 40 == 0) {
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
