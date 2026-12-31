package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import gg.calvos.craft.cliente.Directas;
import gg.calvos.craft.cliente.Figuras;
import gg.calvos.craft.cliente.Sombreadores;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Shadow
	public Camera camera;

	/** Con sombreadores, los letreros que flotan no dan sombra: son una lámina, y la suya les caía encima y parpadeaba al moverse. */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinSombra(Entity e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z, float parcial, CallbackInfoReturnable<Boolean> cir) {
		if (e instanceof Display.TextDisplay && Sombreadores.enSombras()) {
			cir.setReturnValue(false);
		}
	}

	/** Lo que ya se sabe de una figura en este tic no se vuelve a preguntar (ver Figuras). */
	@WrapMethod(method = "extractEntity")
	private <E extends Entity> EntityRenderState calvoscraft$estado(E e, float parcial, Operation<EntityRenderState> juego) {
		if (!(e instanceof Figuras.Figura f)) {
			return juego.call(e, parcial);
		}
		EntityRenderState estado = f.calvoscraft$estado(parcial, this.camera, Figuras.ahora());
		if (estado == null) {
			estado = juego.call(e, parcial);
			f.calvoscraft$guardar(estado, Figuras.ahora());
		}
		return estado;
	}

	/** Las que ya están en la gráfica no pasan otra vez por el juego (ver Directas). */
	@WrapMethod(method = "submit")
	private <S extends EntityRenderState> void calvoscraft$directa(S e, CameraRenderState camara, double x, double y, double z, PoseStack postura, SubmitNodeCollector destino, Operation<Void> juego) {
		if (!(e instanceof ItemDisplayEntityRenderState figura)) {
			juego.call(e, camara, x, y, z, postura, destino);
		} else if (!Directas.poner(figura, destino)) {
			try {
				juego.call(e, camara, x, y, z, postura, destino);
			} finally {
				Directas.fin();
			}
		}
	}
}
