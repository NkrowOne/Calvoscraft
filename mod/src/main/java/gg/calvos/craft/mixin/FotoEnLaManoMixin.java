package gg.calvos.craft.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Las fotos del fotomatón en la mano de otro jugador. Not Enough Animations las dibuja como un mapa, con su borde de pergamino: aquí la foto lo ocupa entero.
 * Solo por la cara que mira quien la lleva; por detrás queda el papel, como en una foto de verdad.
 */
@Pseudo
@Mixin(targets = "dev.tr7zw.notenoughanimations.util.MapRenderer", remap = false)
abstract class FotoEnLaManoMixin {
	@Inject(method = "renderFirstPersonMap", at = @At("TAIL"), require = 0)
	private static void calvoscraft$foto(PoseStack p, SubmitNodeCollector dibujo, int luz, ItemStack i, boolean unaMano, boolean zurda, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		MapItemSavedData m = mc.level == null || !i.has(DataComponents.ITEM_NAME) ? null : MapItem.getSavedData(i, mc.level);
		if (m == null || !m.locked) {
			return;
		}
		MapRenderState foto = new MapRenderState();
		mc.getMapRenderer().extractRenderState(i.get(DataComponents.MAP_ID), m, foto);
		// El mapa mide 128 y su papel sobresale 7 por cada lado.
		float entero = 142 / 128F;
		p.pushPose();
		p.translate(64, 64, -0.3F);
		p.scale(entero, entero, 1);
		p.translate(-64, -64, 0);
		mc.getMapRenderer().render(foto, p, dibujo, true, luz);
		p.popPose();
	}
}
