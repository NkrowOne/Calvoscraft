package gg.calvos.craft.ciudad;

import gg.calvos.craft.juego.Caprichos;
import gg.calvos.craft.juego.Parcelas;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** El arco de la entrada y el baúl morado de cada parcela, para los de Bedrock. En Java son figuras de sus bloques: Entradas y BaulMorado. */
public final class ParcelasBedrock {
	private static final Map<Integer, Vida.Pieza> ARCOS = new HashMap<>(), BAULES = new HashMap<>();

	private ParcelasBedrock() {
	}

	static void preparar(ServerLevel nivel) {
		for (Plano.Parcela p : Plano.PARCELAS) {
			BlockPos u = p.umbral(), b = p.baul();
			// La misma altura que en Entradas: a la izquierda del umbral, con el centro del modelo dos bloques por encima del suelo.
			ARCOS.put(p.id(), Vida.poner(u.getX(), u.getY() + 2, u.getZ() + 0.5, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(modelo(p)))));
			BAULES.put(p.id(), Vida.poner(b.getX() + 0.5, b.getY(), b.getZ() + 0.5, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("baul"))));
		}
	}

	private static String modelo(Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		return Caprichos.modelo(t == null ? null : t.dueno);
	}

	/** Ha cambiado de dueño o de estilo. */
	public static void vestir(Plano.Parcela p) {
		poner(ARCOS.get(p.id()), "cual", FigurasBedrock.obra(modelo(p)));
	}

	public static void abrir(Plano.Parcela p, boolean abierto) {
		poner(BAULES.get(p.id()), "abierto", abierto ? 1 : 0);
	}

	private static void poner(Vida.Pieza pieza, String propiedad, float valor) {
		if (pieza != null && pieza.viva()) {
			((FigurasBedrock.Ancla) pieza.entidad).con(propiedad, valor);
		}
	}
}
