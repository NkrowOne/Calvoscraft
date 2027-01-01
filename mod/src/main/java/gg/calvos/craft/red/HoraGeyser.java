package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Juegos;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.java.level.JavaSetTimeTranslator;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundSetTimePacket;

/**
 * La hora de los mundos con el sol quieto. En Java lo fija su tipo de dimensión (sun_angle); Bedrock no lo lee, y Geyser le da la
 * hora del End, que avanza: los escenarios de los juegos salían de noche.
 */
final class HoraGeyser extends JavaSetTimeTranslator {
	/** La hora a la que el sol de Bedrock está donde dice sun_angle: 32 grados después del mediodía en los juegos, y 88 en la bienvenida. */
	private static final Map<ResourceKey<Level>, Long> HORAS = Map.of(Juegos.MUNDO, 8133L, CalvosCraft.LIMBO, 11867L);

	static void preparar() {
		Registries.JAVA_PACKET_TRANSLATORS.register(ClientboundSetTimePacket.class, new HoraGeyser());
	}

	@Override
	public void translate(GeyserSession s, ClientboundSetTimePacket p) {
		MinecraftServer servidor = CalvosCraft.servidor();
		ServerPlayer j = servidor == null ? null : servidor.getPlayerList().getPlayer(s.javaUuid());
		Long hora = j == null ? null : HORAS.get(j.level().dimension());
		if (hora == null) {
			super.translate(s, p);
			return;
		}
		s.setGameTicks(p.getGameTime());
		s.setClockRate(0);
		s.setTimeTicks(hora, 0);
	}
}
