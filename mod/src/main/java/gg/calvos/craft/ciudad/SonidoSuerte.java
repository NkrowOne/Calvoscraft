package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Los sonidos propios de las tragaperras (herramientas/generar_sonidos_suerte.py). Los oye entero quien juega y, más bajos, quien está al lado: así no se amontonan los de varias máquinas.
 * Quien no tiene los del servidor oye uno de Minecraft.
 */
public final class SonidoSuerte {
	/** Hasta dónde se oyen, en bloques: lo mismo que LEJOS en el generador. */
	private static final int OYEN = 10;
	private static final float DE_AL_LADO = 0.4F;

	private SonidoSuerte() {
	}

	private static Identifier clave(String cual) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, cual.indexOf('.') < 0 ? "suerte." + cual : cual);
	}

	/** @param quien el que juega en esa máquina @param siNo el de Minecraft para quien no tiene los propios, o null si no oye nada */
	public static void sonar(Vec3 p, UUID quien, String cual, float volumen, float tono, SoundEvent siNo) {
		sonar(p, quien, cual, volumen, tono, siNo, OYEN, DE_AL_LADO);
	}

	/** @param oyen hasta dónde, en bloques @param deAlLado lo que oye quien no juega, de 0 a 1 */
	public static void sonar(Vec3 p, UUID quien, String cual, float volumen, float tono, SoundEvent siNo, int oyen, float deAlLado) {
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		SoundEvent propio = SoundEvent.createFixedRangeEvent(clave(cual), oyen);
		long semilla = nivel.getGameTime(); // Nunca un número al azar del mundo: llega a los jugadores.
		for (ServerPlayer j : nivel.players()) {
			if (j.position().distanceToSqr(p) > oyen * oyen) {
				continue;
			}
			SoundEvent s = PaqueteRecursos.tiene(j) || Bedrock.es(j) ? propio : siNo;
			if (s != null) {
				j.connection.send(new ClientboundSoundPacket(Holder.direct(s), SoundSource.BLOCKS, p.x, p.y, p.z, j.getUUID().equals(quien) ? volumen : volumen * deAlLado, tono, semilla));
			}
		}
	}

	/** Corta para ese jugador los que sigan sonando: al volver a jugar, no se mezclan con los nuevos. */
	public static void callar(ServerPlayer j, String... cuales) {
		for (String c : cuales) {
			j.connection.send(new ClientboundStopSoundPacket(clave(c), SoundSource.BLOCKS));
		}
	}
}
