package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.juego.Mazmorras;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.greymerk.roguelike.events.ChunkDungeonGenerate")
abstract class MazmorraMixin {
	@ModifyExpressionValue(
		method = "onChunkGenerate",
		at = @At(value = "INVOKE", target = "Lcom/greymerk/roguelike/dungeon/DungeonPlacement;validChunkPos(Lcom/greymerk/roguelike/editor/IWorldEditor;Lnet/minecraft/world/level/ChunkPos;)Z")
	)
	private boolean calvoscraft$lejosDeLaCiudad(boolean vale, @Local(argsOnly = true) LevelChunk chunk) {
		return vale && Mazmorras.cabe(chunk.getPos());
	}
}
