package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Deshacer;
import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.ClearInventoryCommands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lo que quita /clear se guarda, para poder devolverlo. */
@Mixin(ClearInventoryCommands.class)
abstract class ClearInventoryCommandsMixin {
	private static final String VACIAR = "clearInventory(Lnet/minecraft/commands/CommandSourceStack;Ljava/util/Collection;Ljava/util/function/Predicate;I)I";

	@WrapOperation(
		method = VACIAR, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;clearOrCountMatchingItems(Ljava/util/function/Predicate;ZILnet/minecraft/world/Container;)I")
	)
	private static int calvoscraft$guardar(
		Inventory de, Predicate<ItemStack> cuales, boolean contar, int tope, Container mesa, Operation<Integer> original, CommandSourceStack quien
	) {
		return contar || !(de.player instanceof ServerPlayer j) ? original.call(de, cuales, contar, tope, mesa)
			: Deshacer.vaciar(quien, j, cuales, sin -> original.call(de, sin, false, tope, mesa));
	}

	@Inject(method = VACIAR, at = @At("RETURN"))
	private static void calvoscraft$ofrecer(CommandSourceStack quien, Collection<ServerPlayer> de, Predicate<ItemStack> cuales, int tope, CallbackInfoReturnable<Integer> cir) {
		Deshacer.ofrecer(quien);
	}
}
