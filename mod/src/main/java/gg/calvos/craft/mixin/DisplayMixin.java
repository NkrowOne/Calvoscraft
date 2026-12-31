package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Directas;
import gg.calvos.craft.cliente.Figuras;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Solo en el juego, no en el servidor: cada figura recuerda su caja, desde dónde se ve y su último dibujo (ver Figuras). */
@Mixin(Display.class)
abstract class DisplayMixin extends Entity implements Figuras.Figura {
	@Shadow
	private AABB cullingBoundingBox;
	@Shadow
	private boolean noCulling;
	/** Si lo de abajo sigue valiendo. */
	@Unique
	private boolean calvoscraft$medida;
	/** Nula si no se puede recortar. */
	@Unique
	private AABB calvoscraft$caja;
	@Unique
	private double calvoscraft$alcance;
	@Unique
	private DisplayEntityRenderState calvoscraft$estado;
	@Unique
	private int calvoscraft$tic;

	private DisplayMixin(EntityType<?> tipo, Level nivel) {
		super(tipo, nivel);
	}

	@Shadow
	public abstract float getViewRange();

	@Shadow
	public abstract float calculateInterpolationProgress(float parcial);

	/** Ha cambiado algún dato o se ha movido. */
	@Inject(method = {"onSyncedDataUpdated", "updateCulling"}, at = @At("TAIL"))
	private void calvoscraft$olvidar(CallbackInfo ci) {
		this.calvoscraft$estado = null;
		if (this.calvoscraft$medida) {
			this.calvoscraft$medida = false;
			Figuras.cambia();
		}
	}

	/** Si se está moviendo, o si alguien va montado en ella, que decida el juego. */
	@Unique
	private boolean calvoscraft$quieta() {
		return this.xOld == this.getX() && this.yOld == this.getY() && this.zOld == this.getZ() && this.getPassengers().isEmpty();
	}

	/** Las mismas cuentas que EntityRenderer.shouldRender, con lo que no cambia ya hecho. */
	@Unique
	private void calvoscraft$medir() {
		if (!this.calvoscraft$medida) {
			this.calvoscraft$medida = true;
			this.calvoscraft$caja = this.noCulling || this.cullingBoundingBox.hasNaN() ? null : this.cullingBoundingBox.inflate(0.5);
			this.calvoscraft$alcance = this.getViewRange() * 64.0;
		}
	}

	@Override
	public boolean calvoscraft$lejos(double x, double y, double z, double margen) {
		this.calvoscraft$medir();
		return !(this.position().distanceToSqr(x, y, z) < Mth.square(this.calvoscraft$alcance * getViewScale() + margen)) && this.calvoscraft$quieta();
	}

	@Override
	public AABB calvoscraft$caja() {
		this.calvoscraft$medir();
		return this.calvoscraft$quieta() ? this.calvoscraft$caja : null;
	}

	@Override
	public EntityRenderState calvoscraft$estado(float parcial, Camera camara, int tic) {
		DisplayEntityRenderState e = this.calvoscraft$estado;
		if (e == null || this.calvoscraft$tic != tic || camara == null) {
			return null;
		}
		Vec3 aqui = this.position();
		e.x = Mth.lerp(parcial, this.xOld, aqui.x);
		e.y = Mth.lerp(parcial, this.yOld, aqui.y);
		e.z = Mth.lerp(parcial, this.zOld, aqui.z);
		e.ageInTicks = this.tickCount + parcial;
		e.distanceToCameraSq = camara.position().distanceToSqr(aqui);
		e.interpolationProgress = this.calculateInterpolationProgress(parcial);
		e.entityYRot = this.getYRot(parcial);
		e.entityXRot = this.getXRot(parcial);
		e.cameraXRot = camara.xRot();
		e.cameraYRot = camara.yRot();
		return e;
	}

	@Override
	public void calvoscraft$guardar(EntityRenderState estado, int tic) {
		// La mancha redonda del suelo depende de la distancia, y quien va montado se mueve con otro.
		boolean vale = estado instanceof DisplayEntityRenderState && estado.shadowRadius == 0 && estado.shadowPieces.isEmpty() && estado.leashStates == null && estado.passengerOffset == null && !this.isPassenger();
		if (vale) {
			Directas.heredar(this.calvoscraft$estado, estado);
		}
		this.calvoscraft$estado = vale ? (DisplayEntityRenderState) estado : null;
		this.calvoscraft$tic = tic;
	}
}
