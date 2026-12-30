package gg.calvos.craft.cliente;

import java.util.List;
import net.minecraft.core.GlobalPos;

/** Las tumbas del jugador, tal como llegan del servidor. Aparte de UltimaMuerte, que solo existe con el minimapa instalado. */
final class TumbasPropias {
	/** De la más reciente a la más antigua. */
	static List<GlobalPos> sitios = List.of();

	private TumbasPropias() {
	}

	static void recibir(List<GlobalPos> nuevas) {
		sitios = List.copyOf(nuevas);
	}
}
