package gg.calvos.craft.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface LayerRenderStateAccessor {
	@Accessor("quads")
	ItemQuads calvoscraft$caras();

	@Accessor("tintLayers")
	IntList calvoscraft$tintes();

	/** Le pone a una postura lo que pide su modelo. */
	@Invoker("applyTransform")
	void calvoscraft$colocar(PoseStack.Pose p);
}
