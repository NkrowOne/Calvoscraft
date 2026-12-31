package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Directas;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Cada encargo de dibujo recuerda de qué figura sale (ver Directas). */
@Mixin(ItemFeatureRenderer.Submit.class)
abstract class ItemSubmitMixin implements Directas.Pieza {
	@Unique
	private final Directas.Sitio calvoscraft$de = Directas.encargo();

	@Override
	public Directas.Sitio calvoscraft$de() {
		return this.calvoscraft$de;
	}
}
