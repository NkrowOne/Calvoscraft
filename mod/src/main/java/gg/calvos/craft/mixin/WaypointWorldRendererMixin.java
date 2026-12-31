package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import gg.calvos.craft.cliente.FondoRedondo;
import gg.calvos.craft.cliente.UltimaMuerte;
import net.minecraft.client.gui.Font;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.element.render.MinimapElementRenderer;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.render.AbstractWaypointRenderContext;

/** Las marcas de Xaero en el mundo, con el mismo fondo redondeado que los nombres de la ciudad. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.render.world.WaypointWorldRenderer", remap = false)
abstract class WaypointWorldRendererMixin {
	/** Hueco entre el icono, el nombre y la distancia, además del que ya deja Xaero. */
	private static final int HUECO = 2;

	/** Cómo va la marca que se está dibujando, y si es una tumba. */
	@Unique
	private UltimaMuerte.Aspecto calvoscraft$aspecto = UltimaMuerte.Aspecto.ENTERA;
	@Unique
	private int calvoscraft$fondo;
	@Unique
	private boolean calvoscraft$clara;
	@Unique
	private boolean calvoscraft$muerte;
	@Unique
	private String calvoscraft$nombre;

	/** De lejos, los sitios guardados y la última muerte van más pequeños y más tenues; las demás tumbas, siempre. */
	@Inject(method = "renderIconWithLabels", at = @At("HEAD"), require = 0)
	private void calvoscraft$marca(CallbackInfo ci, @Local(argsOnly = true) Waypoint marca, @Local(argsOnly = true) boolean mirada) {
		this.calvoscraft$muerte = marca.getPurpose() == WaypointPurpose.DEATH;
		this.calvoscraft$fondo = UltimaMuerte.fondo(marca);
		this.calvoscraft$clara = UltimaMuerte.clara(marca);
		this.calvoscraft$aspecto = UltimaMuerte.aspecto(marca, ((MinimapElementRenderer<?, ? extends AbstractWaypointRenderContext>) (Object) this).getContext().dimCoordinateScale, mirada);
		this.calvoscraft$nombre = marca.getLocalizedName();
	}

	/** La calavera ya va dibujada con su fondo. */
	@Inject(method = "renderTexturedIcon", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinCuadroNegro(CallbackInfo ci) {
		if (this.calvoscraft$muerte) {
			ci.cancel();
		}
	}

	@ModifyArg(
		method = "renderWaypointLabel",
		at = @At(value = "INVOKE", target = "Lxaero/lib/client/graphics/font/util/FontUtils;drawNormalText(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/lang/String;FFIZLxaero/lib/client/graphics/XaeroBufferProvider;)V"),
		index = 4, require = 0
	)
	private int calvoscraft$letra(int color) {
		return ARGB.color(Math.round(255 * this.calvoscraft$aspecto.opacidad()), color);
	}

	@Inject(method = "renderColorBackground", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$icono(PoseStack sitio, int marco, float r, float g, float b, float a, VertexConsumer pincel, CallbackInfo ci) {
		if (this.calvoscraft$muerte) {
			FondoRedondo.calavera(sitio.last().pose(), pincel, this.calvoscraft$fondo, this.calvoscraft$clara, this.calvoscraft$aspecto.tamano(), this.calvoscraft$aspecto.opacidad());
			ci.cancel();
			return;
		}
		FondoRedondo.icono(sitio.last().pose(), pincel, marco, r, g, b, a * this.calvoscraft$aspecto.opacidad());
		ci.cancel();
	}

	/** La inicial del sitio. */
	@ModifyArg(
		method = "renderIcon",
		at = @At(value = "INVOKE", target = "Lxaero/lib/client/graphics/font/util/FontUtils;drawNormalText(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/lang/String;FFIZLxaero/lib/client/graphics/XaeroBufferProvider;)V"),
		index = 4, require = 0
	)
	private int calvoscraft$inicial(int color) {
		return this.calvoscraft$letra(color);
	}

	/** La calavera ya se dibuja a su tamaño. */
	@Unique
	private float calvoscraft$tamano() {
		return this.calvoscraft$muerte ? 1 : this.calvoscraft$aspecto.tamano();
	}

	@Inject(
		method = "renderIconWithLabels",
		at = @At(value = "INVOKE", target = "Lxaero/hud/minimap/waypoint/render/world/WaypointWorldRenderer;renderIcon(Lxaero/common/minimap/waypoints/Waypoint;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/gui/Font;Lxaero/lib/client/graphics/XaeroBufferProvider;)V"),
		require = 0
	)
	private void calvoscraft$encoge(CallbackInfo ci, @Local(argsOnly = true) PoseStack sitio) {
		sitio.scale(this.calvoscraft$tamano(), this.calvoscraft$tamano(), 1);
	}

	/** Lo que sobresale ahora el icono por abajo. */
	@Inject(
		method = "renderIconWithLabels",
		at = @At(value = "INVOKE", target = "Lxaero/hud/minimap/waypoint/render/world/WaypointWorldRenderer;renderIcon(Lxaero/common/minimap/waypoints/Waypoint;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/gui/Font;Lxaero/lib/client/graphics/XaeroBufferProvider;)V", shift = At.Shift.AFTER),
		require = 0
	)
	private void calvoscraft$bajoElIcono(CallbackInfo ci, @Local(argsOnly = true) PoseStack sitio) {
		sitio.scale(1 / this.calvoscraft$tamano(), 1 / this.calvoscraft$tamano(), 1);
		sitio.translate(0, FondoRedondo.MARGEN_ICONO, 0);
	}

	@Redirect(
		method = "renderWaypointLabel",
		at = @At(value = "INVOKE", target = "Lxaero/hud/render/util/RenderBufferUtil;addColoredRect(Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/vertex/VertexConsumer;FFIIFFFF)V"),
		require = 0
	)
	private void calvoscraft$letrero(Matrix4f sitio, VertexConsumer pincel, float x, float y, int ancho, int alto, float r, float g, float b, float a) {
		FondoRedondo.letrero(sitio, pincel, x, y, ancho, alto, this.calvoscraft$aspecto.opacidad());
	}

	@Unique
	private int calvoscraft$escala(int escala) {
		return this.calvoscraft$aspecto.breve() ? 1 : escala;
	}

	@ModifyVariable(method = "renderWaypointLabel", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private int calvoscraft$menor(int escala) {
		return this.calvoscraft$escala(escala);
	}

	@Inject(method = "renderWaypointLabel", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$antes(String texto, PoseStack sitio, @Coerce Object ayuda, Font letra, int escala, float opacidad, CallbackInfo ci) {
		if (this.calvoscraft$aspecto.breve() && texto.equals(this.calvoscraft$nombre)) {
			ci.cancel();
			return;
		}
		sitio.translate(0, FondoRedondo.MARGEN * this.calvoscraft$escala(escala) + HUECO, 0);
	}

	@Inject(method = "renderWaypointLabel", at = @At("RETURN"), require = 0)
	private void calvoscraft$despues(String texto, PoseStack sitio, @Coerce Object ayuda, Font letra, int escala, float opacidad, CallbackInfo ci) {
		sitio.translate(0, FondoRedondo.MARGEN * this.calvoscraft$escala(escala), 0);
	}
}
