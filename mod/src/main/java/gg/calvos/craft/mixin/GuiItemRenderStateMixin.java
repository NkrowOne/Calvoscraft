package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.ObjetoTenido;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiItemRenderState.class)
abstract class GuiItemRenderStateMixin implements ObjetoTenido {
	@Unique
	private final int calvoscraft$tinte = ObjetoTenido.Ahora.tinte;

	@Override
	public int calvoscraft$tinte() {
		return calvoscraft$tinte;
	}
}
