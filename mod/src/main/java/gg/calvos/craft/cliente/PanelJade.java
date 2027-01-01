package gg.calvos.craft.cliente;

import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;

/**
 * Lo que no debe salir en el panel superior de Jade, porque lo llamaría por lo que es por dentro: los vecinos, «Maniquí» y con una fila de
 * corazones, cuando ya llevan su nombre encima; y las luces fantasmales, «Vacío estructural». Solo se carga si está Jade.
 */
public final class PanelJade implements IWailaPlugin {
	@Override
	public void registerClient(IWailaClientRegistration jade) {
		jade.addRayTraceCallback((donde, que, original) ->
			que instanceof EntityAccessor e && e.getEntity() instanceof Mannequin
				|| que instanceof BlockAccessor b && b.getBlock() == Blocks.STRUCTURE_VOID && !b.isServersideContent() ? null : que);
		// Junto al minimapa puede haber una tarjeta: el panel sale debajo si no caben los dos.
		jade.addBeforeRenderCallback((panel, donde, g, que) -> {
			float abajo = JuntoAlMapa.debajo(donde.rect.getX());
			if (abajo > donde.rect.getY()) {
				donde.rect.setY(abajo);
			}
			return false;
		});
	}
}
