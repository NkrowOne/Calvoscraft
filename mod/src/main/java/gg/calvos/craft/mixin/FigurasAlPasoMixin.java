package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.AlPaso;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** El repaso de todas las figuras y criaturas del mundo no se hace con cada paso de cada jugador: ver {@link AlPaso}. */
@Mixin(ChunkMap.class)
abstract class FigurasAlPasoMixin {
	@Shadow @Final private ServerLevel level;

	@WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;values()Lit/unimi/dsi/fastutil/objects/ObjectCollection;"))
	private ObjectCollection<Object> calvoscraft$alPaso(Int2ObjectMap<Object> todas, Operation<ObjectCollection<Object>> original, @Local(argsOnly = true) ServerPlayer j) {
		return AlPaso.toca(j, this.level) ? original.call(todas) : ObjectLists.emptyList();
	}
}
