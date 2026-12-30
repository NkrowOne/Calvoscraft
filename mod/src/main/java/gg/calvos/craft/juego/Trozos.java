package gg.calvos.craft.juego;

import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Carga zonas del mundo en segundo plano, sin detener el servidor. */
final class Trozos {
	private Trozos() {
	}

	/**
	 * Sigue siempre en una tarea aparte: al apagarse, el juego cancela lo que falta por cargar mientras recorre su lista,
	 * y cargar otra zona en ese momento dejaría el apagado a medias, sin guardar. @param sigue recibe si se ha cargado
	 */
	static void cargar(ServerLevel nivel, ChunkPos centro, int radio, Consumer<Boolean> sigue) {
		MinecraftServer s = nivel.getServer();
		nivel.getChunkSource().addTicketAndLoadWithRadius(TicketType.PORTAL, centro, radio).whenComplete((r, error) -> s.schedule(new TickTask(s.getTickCount(), () -> {
			if (s.isRunning()) {
				sigue.accept(error == null && !(r instanceof ChunkResult<?> c && !c.isSuccess()));
			}
		})));
	}
}
