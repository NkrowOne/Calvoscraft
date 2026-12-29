package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import gg.calvos.craft.cliente.FondoRedondo;
import net.minecraft.client.gui.Font;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las marcas de Xaero en el mundo, con el mismo fondo redondeado que los nombres de la ciudad. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.render.world.WaypointWorldRenderer", remap = false)
abstract class WaypointWorldRendererMixin {
	/** Hueco entre el icono, el nombre y la distancia, además del que ya deja Xaero. */
	private static final int HUECO = 2;

	@Inject(method = "renderColorBackground", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$icono(PoseStack sitio, int marco, float r, float g, float b, float a, VertexConsumer pincel, CallbackInfo ci) {
		FondoRedondo.icono(sitio.last().pose(), pincel, marco, r, g, b, a);
		ci.cancel();
	}

	/** Lo que sobresale ahora el icono por abajo. */
	@Inject(
		method = "renderIconWithLabels",
		at = @At(value = "INVOKE", target = "Lxaero/hud/minimap/waypoint/render/world/WaypointWorldRenderer;renderIcon(Lxaero/common/minimap/waypoints/Waypoint;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/gui/Font;Lxaero/lib/client/graphics/XaeroBufferProvider;)V", shift = At.Shift.AFTER),
		require = 0
	)
	private void calvoscraft$bajoElIcono(CallbackInfo ci, @Local(argsOnly = true) PoseStack sitio) {
		sitio.translate(0, FondoRedondo.MARGEN_ICONO, 0);
	}

	@Redirect(
		method = "renderWaypointLabel",
		at = @At(value = "INVOKE", target = "Lxaero/hud/render/util/RenderBufferUtil;addColoredRect(Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/vertex/VertexConsumer;FFIIFFFF)V"),
		require = 0
	)
	private void calvoscraft$letrero(Matrix4f sitio, VertexConsumer pincel, float x, float y, int ancho, int alto, float r, float g, float b, float a) {
		FondoRedondo.letrero(sitio, pincel, x, y, ancho, alto);
	}

	@Inject(method = "renderWaypointLabel", at = @At("HEAD"), require = 0)
	private void calvoscraft$antes(String texto, PoseStack sitio, @Coerce Object ayuda, Font letra, int escala, float opacidad, CallbackInfo ci) {
		sitio.translate(0, FondoRedondo.MARGEN * escala + HUECO, 0);
	}

	@Inject(method = "renderWaypointLabel", at = @At("RETURN"), require = 0)
	private void calvoscraft$despues(String texto, PoseStack sitio, @Coerce Object ayuda, Font letra, int escala, float opacidad, CallbackInfo ci) {
		sitio.translate(0, FondoRedondo.MARGEN * escala, 0);
	}
}
