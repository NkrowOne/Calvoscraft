package gg.calvos.craft.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.core.IPictureInPictureRenderer;
import xaero.hud.minimap.render.MinimapPipRenderState;
import xaero.hud.minimap.render.MinimapPipRenderer;

/** El minimapa se volvía a dibujar entero en cada fotograma. Ahora, 125 veces por segundo como mucho y, con el jugador quieto, 20: mientras tanto se enseña el que ya hay. */
@Pseudo
@Mixin(value = MinimapPipRenderer.class, remap = false)
abstract class XaeroRitmoMixin<T extends MinimapPipRenderState> extends PictureInPictureRenderer<T> {
	@Unique
	private static final long QUIETO = 50_000_000, ANDANDO = 8_000_000;
	@Unique
	private long calvoscraft$cuando;
	@Unique
	private double calvoscraft$x, calvoscraft$y, calvoscraft$z;
	@Unique
	private float calvoscraft$giro;
	@Unique
	private int calvoscraft$tamano;

	@Inject(method = "prepare(Lxaero/hud/minimap/render/MinimapPipRenderState;Lnet/minecraft/client/renderer/state/gui/GuiRenderState;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;I)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$elQueYaHay(T estado, GuiRenderState gui, FeatureRenderDispatcher dibujo, int escala, CallbackInfo ci) {
		if (estado.prepared) {
			return;
		}
		Camera c = Minecraft.getInstance().gameRenderer.mainCamera();
		int tamano = ((estado.x1() - estado.x0()) * escala) << 16 | (estado.y1() - estado.y0()) * escala;
		boolean quieto = c.position().x == this.calvoscraft$x && c.position().y == this.calvoscraft$y && c.position().z == this.calvoscraft$z && c.yRot() == this.calvoscraft$giro;
		long ahora = System.nanoTime();
		if (tamano == this.calvoscraft$tamano && ahora - this.calvoscraft$cuando < (quieto ? QUIETO : ANDANDO) && ((IPictureInPictureRenderer) this).xaero_mm_getTexture() != null) {
			estado.prepared = true;
			this.blitTexture(estado, gui);
			ci.cancel();
			return;
		}
		this.calvoscraft$tamano = tamano;
		this.calvoscraft$cuando = ahora;
		this.calvoscraft$x = c.position().x;
		this.calvoscraft$y = c.position().y;
		this.calvoscraft$z = c.position().z;
		this.calvoscraft$giro = c.yRot();
	}
}
