package gg.calvos.craft.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import gg.calvos.craft.cliente.Fijas;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dibuja, con cada grupo de objetos, las esculturas que ya están en la memoria de la gráfica (ver Fijas). */
@Mixin(RenderTypeFeatureRenderer.class)
abstract class RenderTypeFeatureRendererMixin {
	/** Uno por grupo, nulo si no lleva ninguna. */
	@Unique
	private final List<Fijas.Grupo> calvoscraft$fijas = new ArrayList<>();

	@Inject(method = "prepareGroup", at = @At("HEAD"))
	private void calvoscraft$empezar(FeatureFrameContext c, List<?> objetos, boolean ordenados, CallbackInfo ci) {
		if ((Object) this instanceof ItemFeatureRenderer) {
			Fijas.empezar(ordenados);
		}
	}

	@Inject(method = "prepareGroup", at = @At("TAIL"))
	private void calvoscraft$acabar(FeatureFrameContext c, List<?> objetos, boolean ordenados, CallbackInfo ci) {
		if ((Object) this instanceof ItemFeatureRenderer) {
			this.calvoscraft$fijas.add(Fijas.acabar());
		}
	}

	@Inject(method = "executeGroup", at = @At("TAIL"))
	private void calvoscraft$dibujar(FeatureFrameContext c, OitStage paso, RenderPass pasada, int cual, List<?> objetos, boolean ordenados, CallbackInfo ci) {
		if (paso == null && cual < this.calvoscraft$fijas.size() && this.calvoscraft$fijas.get(cual) != null) {
			this.calvoscraft$fijas.get(cual).dibujar(pasada);
		}
	}

	@Inject(method = "finishExecute", at = @At("TAIL"))
	private void calvoscraft$fin(FeatureFrameContext c, CallbackInfo ci) {
		this.calvoscraft$fijas.clear();
	}
}
