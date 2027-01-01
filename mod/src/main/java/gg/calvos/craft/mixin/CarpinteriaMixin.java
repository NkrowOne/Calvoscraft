package gg.calvos.craft.mixin;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.VentanasDeMods;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** La mesa de carpintería, con el aspecto de los demás menús. */
@Pseudo
@Mixin(targets = "de.tomalbrc.decorations.carpentry.CarpentryGui", remap = false)
abstract class CarpinteriaMixin {
	@Unique
	private ServerPlayer calvoscraft$quien;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void calvoscraft$apunta(MenuType<?> tipo, ServerPlayer j, boolean inventario, CallbackInfo ci) {
		this.calvoscraft$quien = j;
	}

	@Inject(method = "updateTitle", at = @At("HEAD"))
	private void calvoscraft$caben(int columna, int fila, List<?> muebles, CallbackInfo ci) {
		if (muebles.size() > 16) {
			CalvosCraft.LOG.warn("La mesa de carpintería ofrece {} muebles y la ventana del modpack solo enseña 16: cliente/Estacion.java", muebles.size());
		}
	}

	/** La primera vez va sin jugador: de quien no tiene los gráficos se encarga entonces ServerPlayerMixin. */
	@Inject(method = "buildGuiTitleComponent", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$nuestra(int columna, int fila, float barra, CallbackInfoReturnable<Component> cir) {
		Component t = VentanasDeMods.carpinteria(columna, fila, barra);
		cir.setReturnValue(this.calvoscraft$quien == null ? t : VentanasDeMods.para(this.calvoscraft$quien, t));
	}
}
