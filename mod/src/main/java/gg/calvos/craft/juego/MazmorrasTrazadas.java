package gg.calvos.craft.juego;

import com.greymerk.roguelike.dungeon.Dungeon;
import com.greymerk.roguelike.dungeon.room.IRoom;
import com.greymerk.roguelike.editor.Coord;
import com.greymerk.roguelike.editor.IWorldEditor;
import com.greymerk.roguelike.editor.WorldEditor;
import com.greymerk.roguelike.editor.boundingbox.IBounded;
import com.greymerk.roguelike.state.RoguelikeState;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Pasa a PlantasMazmorra las mazmorras de Roguelike Dungeons. Aparte, porque solo puede cargarse si el mod está. */
public final class MazmorrasTrazadas {
	/** Las que el mod está construyendo (MazmorrasPendientesMixin). */
	public interface Pendientes {
		List<Dungeon> calvoscraft$todas();
	}

	private MazmorrasTrazadas() {
	}

	/** Recién trazada: ya tiene decididas sus salas, aunque se construyan más tarde. */
	public static void apunta(IWorldEditor editor, ServerLevel nivel, Dungeon m) {
		IntStream.Builder datos = IntStream.builder();
		int alta = Integer.MIN_VALUE, baja = Integer.MAX_VALUE;
		for (IRoom r : m) {
			IBounded caja = r.getBoundingBox().orElse(null);
			if (caja != null) {
				Coord a = caja.getStart(), b = caja.getEnd();
				IntStream.of(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()).forEach(datos);
				alta = Math.max(alta, r.getWorldPos().getY());
				baja = Math.min(baja, r.getWorldPos().getY());
			}
		}
		int[] salas = datos.build().toArray();
		if (salas.length > 0) {
			Coord torre = m.getPos();
			// Por encima de la primera planta solo hay una escalera.
			int primera = Math.clamp(editor.getInfo().getFirstFloorDepth(), baja, alta);
			PlantasMazmorra.apunta(nivel, PlantasMazmorra.Mazmorra.de(new BlockPos(torre.getX(), torre.getY(), torre.getZ()), primera, baja, salas));
		}
	}

	/** Al arrancar: las que se trazaron antes de que se apuntaran y siguen a medio construir. */
	public static void pendientes(ServerLevel nivel) {
		IWorldEditor editor = WorldEditor.of(nivel);
		for (Dungeon m : ((Pendientes) RoguelikeState.getServerState(nivel.dimension(), nivel.getServer())).calvoscraft$todas()) {
			if (m.hasLayout()) {
				apunta(editor, nivel, m);
			}
		}
	}
}
