package gg.calvos.craft.ciudad;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Los trofeos de la noche de caza y los tronos que hay en las parcelas, para los de Bedrock: el bloque de Miniaturas, que los enseña en Java, para ellos es invisible. */
public final class Trofeos {
	/** Lo que se reduce el modelo. */
	public static final float ESCALA = 0.5F;
	private static final Map<BlockPos, Vida.Pieza> PIEZAS = new HashMap<>();

	private Trofeos() {
	}

	/** @param centro el del modelo; @param modelo el de la lista de obras de herramientas/generar_bedrock.py */
	public static void poner(ServerLevel nivel, BlockPos p, Vec3 centro, String modelo, Direction mira) {
		quitar(p);
		PIEZAS.put(p, Vida.poner(centro.x, centro.y, centro.z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(modelo)).con("giro", mira.toYRot())));
	}

	public static void quitar(BlockPos p) {
		Vida.Pieza antes = PIEZAS.remove(p);
		if (antes != null) {
			Vida.quitar(antes);
		}
	}
}
