package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Directas;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** El dibujo de una figura recuerda en qué sitio de la gráfica está (ver Directas). */
@Mixin(ItemDisplayEntityRenderState.class)
abstract class ItemDisplayEntityRenderStateMixin implements Directas.Dibujo {
	@Unique
	private Directas.Sitio calvoscraft$sitio;

	@Override
	public Directas.Sitio calvoscraft$sitio() {
		return this.calvoscraft$sitio;
	}

	@Override
	public void calvoscraft$sitio(Directas.Sitio s) {
		this.calvoscraft$sitio = s;
	}
}
