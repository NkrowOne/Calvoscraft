package gg.calvos.craft.cliente;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Lo que un mod prepara la primera vez que hace falta, con un tirón en mitad de la partida. Aquí se hace al entrar, con la pantalla de carga delante. */
final class Adelantos {
	private Adelantos() {}

	static void registrar() {
		ClientPlayConnectionEvents.JOIN.register((conexion, enviar, mc) -> bloques());
	}

	/** Lithium apunta datos de todos los bloques del juego la primera vez que cambia uno cerca del jugador: 41 ms con un procesador muy rápido. */
	private static void bloques() {
		try {
			BlockState.class.getMethod("lithium$getAllFlags").invoke(Blocks.STONE.defaultBlockState());
		} catch (ReflectiveOperationException e) {
			// Sin Lithium o con otra versión no hay nada que adelantar.
		}
	}
}
