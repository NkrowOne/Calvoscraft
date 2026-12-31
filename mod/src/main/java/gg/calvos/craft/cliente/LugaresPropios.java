package gg.calvos.craft.cliente;

import gg.calvos.craft.red.LugaresPayload;
import java.util.List;

/** Los lugares del servidor que ha recibido el jugador. Aparte del mapa, para que se puedan recibir aunque falte Xaero. */
final class LugaresPropios {
	static volatile List<LugaresPayload.Lugar> lugares = List.of();

	private LugaresPropios() {
	}

	static void recibir(LugaresPayload p) {
		lugares = p == null ? List.of() : List.copyOf(p.lugares());
	}
}
