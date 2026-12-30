package gg.calvos.craft.cliente;

import gg.calvos.craft.red.TumbasPayload;
import java.util.List;
import net.minecraft.core.GlobalPos;

/** Las tumbas del jugador, tal como llegan del servidor. Aparte de UltimaMuerte, que solo existe con el minimapa instalado. */
final class TumbasPropias {
	/** De la más reciente a la más antigua. */
	static List<TumbasPayload.Tumba> sitios = List.of();

	private TumbasPropias() {
	}

	/** Si esa ya puede abrirla cualquiera. */
	static boolean abierta(GlobalPos sitio) {
		return sitios.stream().anyMatch(t -> t.abierta() && t.sitio().dimension() == sitio.dimension() && t.sitio().pos().closerThan(sitio.pos(), 2));
	}

	static void recibir(List<TumbasPayload.Tumba> nuevas) {
		sitios = List.copyOf(nuevas);
	}
}
