package gg.calvos.craft.juego;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Los últimos bloques que han puesto los jugadores. Volver a romperlos no cuenta para los encargos: con uno solo se completarían todos. */
public final class Rehechos {
	private static final int CUANTOS = 40_000;
	private static final Set<GlobalPos> PUESTOS = new LinkedHashSet<>();

	private Rehechos() {
	}

	public static void registrar() {
		PlayerBlockBreakEvents.AFTER.register((nivel, j, pos, estado, be) -> {
			// En creativo, o sin la herramienta adecuada, la estadística no sube y no hay nada que descontar.
			if (j instanceof ServerPlayer sp && PUESTOS.remove(GlobalPos.of(nivel.dimension(), pos.immutable())) && !sp.hasInfiniteMaterials() && sp.hasCorrectToolForDrops(estado)) {
				Encargos.rehecho(sp, estado.getBlock());
			}
		});
	}

	public static void puesto(ServerLevel nivel, BlockPos pos) {
		if (Encargos.pica(nivel.getBlockState(pos).getBlock()) && PUESTOS.add(GlobalPos.of(nivel.dimension(), pos.immutable())) && PUESTOS.size() > CUANTOS) {
			Iterator<GlobalPos> viejo = PUESTOS.iterator();
			viejo.next();
			viejo.remove();
		}
	}
}
