package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import mezz.jei.library.plugins.jei.JeiInternalPlugin;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Los grupos internos del juego («#minecraft:washed_away_by_fluids») solo salen entre las recetas si el jugador tiene activadas las descripciones avanzadas. */
@Pseudo
@Mixin(value = JeiInternalPlugin.class, remap = false)
abstract class JeiInternalPluginMixin {
	@ModifyExpressionValue(method = {"registerCategories", "registerRecipes"}, at = @At(value = "INVOKE", target = "Lnet/mezzdev/config/api/value/IConfigValue;get()Ljava/lang/Object;"))
	private Object calvoscraft$grupos(Object suyo) {
		return Boolean.TRUE.equals(suyo) && Minecraft.getInstance().options.advancedItemTooltips;
	}
}
