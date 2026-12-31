package gg.calvos.craft.mixin;

import com.greymerk.roguelike.dungeon.Dungeon;
import gg.calvos.craft.juego.MazmorrasTrazadas;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/** Deja ver las mazmorras que el mod aún no ha terminado, estén cargadas o no. */
@Pseudo
@Mixin(targets = "com.greymerk.roguelike.state.RoguelikeState", remap = false)
abstract class MazmorrasPendientesMixin implements MazmorrasTrazadas.Pendientes {
	@Shadow
	private List<Dungeon> dungeons;

	@Override
	public List<Dungeon> calvoscraft$todas() {
		return this.dungeons;
	}
}
