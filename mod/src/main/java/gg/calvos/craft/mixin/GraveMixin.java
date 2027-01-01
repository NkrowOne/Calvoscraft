package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.grave.PositionedItemStack;
import gg.calvos.craft.juego.MenuTumba;
import gg.calvos.craft.juego.MuertesSeguidas;
import gg.calvos.craft.juego.Personales;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La tumba se abre con nuestro menú, y admite lo de una muerte posterior. El menú del mod queda para las órdenes de administración, que hacen más cosas. */
@Mixin(value = Grave.class, remap = false)
abstract class GraveMixin implements MuertesSeguidas.Ampliable {
	@Shadow
	@Final
	@Mutable
	private NonNullList<PositionedItemStack> items;
	@Shadow
	@Final
	private Set<UUID> allowedUUIDs;
	@Shadow
	private int xp;

	@Shadow
	public abstract void updateDisplay();

	@Shadow
	private void addTaggedItem(PositionedItemStack cosa) {
	}

	@Inject(method = "openUi", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$menu(ServerPlayer j, boolean modificar, boolean traer, CallbackInfo c) {
		if (MenuTumba.abrir(j, (Grave) (Object) this, modificar, traer)) {
			c.cancel();
		}
	}

	/** Quien abre la de otro no se lleva lo que es personal. */
	@WrapOperation(method = "quickEquip", at = @At(value = "INVOKE", target = "Leu/pb4/graves/grave/PositionedItemStack;isEmpty()Z"))
	private boolean calvoscraft$deSuDueno(PositionedItemStack cosa, Operation<Boolean> original, ServerPlayer j) {
		return original.call(cosa) || Personales.seQueda(j, cosa.stack());
	}

	/** La lista con la que nace una tumba no puede crecer: se cambia por otra. */
	@Override
	public void calvoscraft$anadir(List<PositionedItemStack> cosas, int experiencia) {
		NonNullList<PositionedItemStack> todo = NonNullList.create();
		todo.addAll(this.items);
		todo.addAll(cosas);
		this.items = todo;
		cosas.forEach(this::addTaggedItem);
		this.xp += experiencia;
		this.updateDisplay();
	}

	@Override
	public boolean calvoscraft$compartida() {
		return !this.allowedUUIDs.isEmpty();
	}
}
