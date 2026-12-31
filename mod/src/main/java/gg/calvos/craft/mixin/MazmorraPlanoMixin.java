package gg.calvos.craft.mixin;

import com.greymerk.roguelike.dungeon.Dungeon;
import com.greymerk.roguelike.dungeon.room.IRoom;
import com.greymerk.roguelike.editor.Coord;
import com.greymerk.roguelike.editor.boundingbox.IBounded;
import gg.calvos.craft.juego.PlanoMazmorras;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El mod olvida cada mazmorra en cuanto termina de construirla: se apunta al trazarla y, al abrir el mundo, las que se quedaron a medias. */
@Pseudo
@Mixin(targets = "com.greymerk.roguelike.state.RoguelikeState")
abstract class MazmorraPlanoMixin {
	@Inject(method = "<init>(Ljava/util/List;)V", at = @At("RETURN"))
	private void calvoscraft$aMedias(List<Dungeon> todas, CallbackInfo ci) {
		todas.forEach(MazmorraPlanoMixin::calvoscraft$apuntar);
	}

	@Inject(method = "addDungeon", at = @At("RETURN"))
	private void calvoscraft$trazada(Dungeon mazmorra, CallbackInfo ci) {
		calvoscraft$apuntar(mazmorra);
	}

	@Unique
	private static void calvoscraft$apuntar(Dungeon mazmorra) {
		if (!mazmorra.hasLayout()) {
			return; // Solo tiene el sitio: se trazará cuando se acerque alguien.
		}
		int fondo = Integer.MAX_VALUE;
		for (IRoom sala : mazmorra) {
			fondo = Math.min(fondo, sala.getWorldPos().getY());
		}
		Coord torre = mazmorra.getPos();
		IntArrayList salas = new IntArrayList(), ultima = new IntArrayList();
		for (IRoom sala : mazmorra) {
			IBounded caja = sala.getBoundingBox().orElse(null);
			if (caja != null) {
				Coord a = caja.getStart(), b = caja.getEnd();
				(sala.getWorldPos().getY() == fondo ? ultima : salas).addAll(IntArrayList.of(
					Math.min(a.getX(), b.getX()) - torre.getX(), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()) - torre.getZ(),
					Math.max(a.getX(), b.getX()) - torre.getX(), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()) - torre.getZ()
				));
			}
		}
		PlanoMazmorras.apuntar(torre.getBlockPos(), fondo, salas.toIntArray(), ultima.toIntArray());
	}
}
