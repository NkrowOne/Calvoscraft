package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import gg.calvos.craft.cliente.ObjetoTenido;
import java.util.Set;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Los objetos de las casillas, sin dientes de sierra. El juego los dibuja con los puntos justos y sin suavizar; aquí, con el doble a lo ancho y a lo alto,
 * y cada punto de la pantalla es la media de cuatro. Los dibujos de 16 puntos quedan igual: sus cuatro puntos son del mismo color.
 */
@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
	/** Lo más que puede medir la hoja con todos los objetos a la vista, para dibujarlos al doble: 32 MB de la gráfica. Con más objetos, como siempre. */
	@Unique
	private static final int HOJA = 2048;

	@Shadow
	private GuiItemAtlas itemAtlas;

	/** Lo que mide cada objeto en la hoja actual. */
	@Unique
	private int calvoscraft$lado;

	@ModifyVariable(method = "prepareItemAtlas", at = @At("HEAD"), argsOnly = true)
	private int calvoscraft$alDoble(int lado, @Local(argsOnly = true) Set<Object> objetos) {
		int nuevo = GuiItemAtlas.computeTextureSizeFor(lado * 2, objetos.size()) <= HOJA ? lado * 2 : lado;
		if (nuevo != calvoscraft$lado) {
			// Si en la hoja de antes ya no caben, se tira aquí: la nueva puede medir lo mismo, y el juego creería que no hay otra mayor.
			if (itemAtlas != null && itemAtlas.tryPrepareFor(objetos)) {
				return lado;
			}
			if (itemAtlas != null) {
				itemAtlas.close();
				itemAtlas = null;
			}
			calvoscraft$lado = nuevo;
		}
		return nuevo;
	}

	@ModifyExpressionValue(method = "submitBlitFromItemAtlas", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/SamplerCache;getRepeat(Lcom/mojang/renderpearl/api/textures/FilterMode;)Lcom/mojang/renderpearl/api/textures/GpuSampler;"))
	private GpuSampler calvoscraft$media(GpuSampler suyo, GuiItemRenderState objeto) {
		Matrix3x2f sitio = objeto.pose();
		// Los que un menú enseña ampliados se quedan con sus puntos.
		return sitio.m00 == 1 && sitio.m11 == 1 ? RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR) : suyo;
	}

	@ModifyExpressionValue(method = "submitBlitFromItemAtlas", at = @At(value = "CONSTANT", args = "intValue=-1"))
	private int calvoscraft$tinte(int blanco, GuiItemRenderState objeto) {
		return ((ObjetoTenido) (Object) objeto).calvoscraft$tinte();
	}
}
