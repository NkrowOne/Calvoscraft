package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalLongRef;
import gg.calvos.craft.juego.Mazmorras;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** El mod construía en un solo tick todas las salas a su alcance. Se reparten: lo que no cabe en este tick queda para el siguiente. */
@Pseudo
@Mixin(targets = "com.greymerk.roguelike.events.WorldTickGenerateRooms")
abstract class MazmorraRepartoMixin {
	/** Primero traza las mazmorras nuevas y después levanta sus salas, de abajo arriba. */
	@WrapOperation(method = "onStartTick", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;forEach(Ljava/util/function/Consumer;)V"))
	private void calvoscraft$pocoAPoco(
		Stream<Object> obras, Consumer<Object> construir, Operation<Void> todas, @Share("fin") LocalLongRef fin, @Share("quedan") LocalBooleanRef quedan
	) {
		if (fin.get() == 0) {
			fin.set(System.nanoTime() + Mazmorras.POR_TICK);
		}
		quedan.set(Mazmorras.repartir(obras, construir, fin.get()) || quedan.get());
	}

	/** El mod no vuelve a mirar hasta que se carga otra zona: si queda algo, tiene que seguir en el tick siguiente. */
	@WrapOperation(
		method = "onStartTick",
		at = @At(value = "FIELD", opcode = Opcodes.PUTSTATIC, target = "Lcom/greymerk/roguelike/state/RoguelikeState;flagForGenerationCheck:Z")
	)
	private void calvoscraft$seguir(boolean mirar, Operation<Void> poner, @Share("quedan") LocalBooleanRef quedan) {
		poner.call(mirar || quedan.get());
	}
}
