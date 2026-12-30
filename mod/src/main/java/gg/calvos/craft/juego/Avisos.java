package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.PaqueteRecursos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * El tamaño de lo que sale encima de la barra de objetos. Minecraft no deja cambiarlo, así que se escribe con una fuente propia
 * (herramientas/generar_avisos.py). Todo lo que se manda ahí pasa por aquí: quien escribe un aviso no tiene que hacer nada.
 */
public final class Avisos {
	private static final FontDescription LETRA = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "aviso"));

	private Avisos() {
	}

	/** Quien no tiene los gráficos del servidor, como en Bedrock, lo ve con la letra de siempre. */
	public static Component ajustar(ServerPlayer j, Component mensaje) {
		return Bedrock.es(j) ? Bedrock.tactil(mensaje) : PaqueteRecursos.tiene(j) ? Component.empty().withStyle(s -> s.withFont(LETRA)).append(mensaje) : mensaje;
	}
}
