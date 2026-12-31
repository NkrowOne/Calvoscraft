package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.PaqueteRecursos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * El tamaño de lo que sale encima de la barra de objetos. Minecraft no deja cambiarlo, así que se escribe con una fuente propia
 * (herramientas/generar_avisos.py). Todo lo que se manda ahí pasa por aquí: quien escribe un aviso no tiene que hacer nada.
 */
public final class Avisos {
	private static final FontDescription LETRA = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "aviso"));

	private Avisos() {
	}

	/** Lo que nadie debe pasar por alto: en el chat y con una campanada que se oye en cualquier sitio. */
	public static void importante(ServerPlayer j, Component mensaje) {
		j.sendSystemMessage(mensaje);
		sonar(j, SoundEvents.BELL_BLOCK, 1, 1.1F);
	}

	static void sonar(ServerPlayer j, SoundEvent cual, float fuerza, float tono) {
		j.connection.send(new ClientboundSoundPacket(Holder.direct(cual), SoundSource.MASTER, j.getX(), j.getEyeY(), j.getZ(), fuerza, tono, j.getRandom().nextLong()));
	}

	/** Quien no tiene los gráficos del servidor, como en Bedrock, lo ve con la letra de siempre. */
	public static Component ajustar(ServerPlayer j, Component mensaje) {
		return Bedrock.es(j) ? Bedrock.tactil(mensaje) : PaqueteRecursos.tiene(j) ? Component.empty().withStyle(s -> s.withFont(LETRA)).append(sinNegrita(mensaje)) : mensaje;
	}

	/** Esa letra ya es gruesa: Minecraft hace la negrita dibujándola dos veces y la emborrona. */
	private static MutableComponent sinNegrita(Component c) {
		MutableComponent m = c.plainCopy().setStyle(c.getStyle().withBold(null));
		c.getSiblings().forEach(h -> m.append(sinNegrita(h)));
		return m;
	}
}
