package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Obra;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.GameModeCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El modo que elige un administrador manda sobre el creativo de las parcelas. */
@Mixin(GameModeCommand.class)
abstract class GameModeCommandMixin {
	@Inject(method = "setGameMode(Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/GameType;)Z", at = @At("HEAD"))
	private static void calvoscraft$elegir(CommandSourceStack quien, ServerPlayer j, GameType modo, CallbackInfoReturnable<Boolean> cir) {
		Obra.elegir(j);
	}
}
