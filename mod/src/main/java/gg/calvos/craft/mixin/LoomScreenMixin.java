package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.model.object.banner.BannerFlagModel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LoomScreen.class)
abstract class LoomScreenMixin {
	/** La lista de dibujos, corrida hacia la derecha para que cada casilla lleve su nombre. */
	@ModifyExpressionValue(method = {"extractBackground", "mouseClicked"}, at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/inventory/LoomScreen;leftPos:I"))
	private int calvoscraft$lista(int x) {
		return x + Recipiente.correLista((Screen) (Object) this);
	}

	/** La muestra del estandarte, centrada en su recuadro. */
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;bannerPattern(Lnet/minecraft/client/model/object/banner/BannerFlagModel;Lnet/minecraft/world/item/DyeColor;Lnet/minecraft/world/level/block/entity/BannerPatternLayers;IIII)V"))
	private void calvoscraft$muestra(GuiGraphicsExtractor g, BannerFlagModel tela, DyeColor color, BannerPatternLayers dibujos, int x0, int y0, int x1, int y1, Operation<Void> original) {
		Screen yo = (Screen) (Object) this;
		int dx = Recipiente.lleva(yo) ? 5 - Recipiente.correLista(yo) : 0, dy = Recipiente.lleva(yo) ? 4 : 0;
		original.call(g, tela, color, dibujos, x0 + dx, y0 + dy, x1 + dx, y1 + dy);
	}
}
