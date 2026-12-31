package gg.calvos.craft.mixin;

import com.greymerk.roguelike.dungeon.Dungeon;
import com.greymerk.roguelike.editor.IWorldEditor;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.MazmorrasTrazadas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El mod olvida dónde está cada mazmorra al terminar de construirla: se apuntan sus salas en cuanto las decide. */
@Pseudo
@Mixin(targets = "com.greymerk.roguelike.dungeon.Dungeon", remap = false)
abstract class MazmorraTrazadaMixin {
	@Inject(method = "generate(Lcom/greymerk/roguelike/editor/IWorldEditor;)V", at = @At("TAIL"))
	private void calvoscraft$apunta(IWorldEditor editor, CallbackInfo ci) {
		MazmorrasTrazadas.apunta(editor, CalvosCraft.servidor().getLevel(editor.getRegistryKey()), (Dungeon) (Object) this);
	}
}
