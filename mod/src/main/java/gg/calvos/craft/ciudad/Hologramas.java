package gg.calvos.craft.ciudad;

import gg.calvos.craft.juego.Texto;
import com.mojang.math.Transformation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import org.joml.Vector3f;

/** Textos flotantes de la plaza. */
final class Hologramas {
	private record Holo(double x, double y, double z, float tamano, String texto) {
	}

	private static final int Y = Plano.SUELO + 1;
	private static final List<Holo> TODOS = List.of(
		new Holo(-7.5, Y + 1.4, 1.5, 1.4F, "&6&lCÓMO EMPEZAR\n&f1. Escribe &e/parcela&f: te damos un terreno\n&fde 32×32 gratis y protegido en la ciudad.\n&f2. Construye ahí lo que quieras.\n&f3. Sal al mundo salvaje a por materiales."),
		new Holo(11.5, Y + 1.4, 1.5, 1.4F, "&c&lFUERA DE LA CIUDAD\n&fHay &cPvP&f y nada está protegido:\n&fte pueden robar, romper y matar.\n&7Dentro de la muralla estás a salvo.\n&fMenú y ayuda: &e/ayuda"),
		new Holo(-45.5, Y + 9.8, 0.5, 3.5F, "&e&lTU PARCELA\n&fCruza para ir a tu terreno"),
		new Holo(46.5, Y + 9.8, 0.5, 3.5F, "&d&lMUNDO SALVAJE\n&fCruza para aparecer en un sitio al azar"),
		new Holo(0.5, Y + 4.2, 20.0, 2.0F, "&b&lCALVOS INC.\n&7«Sin pelo, pero con parcela»"),
		new Holo(0.5, Y + 4.0, -50.0, 3.0F, "&9&lDISCORD\n&fdiscord.gg/Calvos\n&7Scrims, torneos, memes y voz. Escribe &e/discord"),
		new Holo(5.5, Y + 2.3, -0.5, 1.1F, "&d&lIvy\n&fHaz clic: curarte, regalo y parcela")
	);

	private Hologramas() {
	}

	static void colocar(WorldGenLevel nivel, ChunkPos chunk) {
		for (Holo h : TODOS) {
			if (!chunk.contains(BlockPos.containing(h.x, h.y, h.z))) {
				continue;
			}
			Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel.getLevel());
			Component texto = Texto.de(h.texto);
			t.setText(texto);
			t.setLineWidth(400);
			t.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
			t.setViewRange(3);
			t.setTransformation(new Transformation(null, null, new Vector3f(h.tamano), null));
			t.setBackgroundColor(0xB0050B1A);
			t.setPos(h.x, h.y, h.z);
			t.addTag("calvoscraft_holo");
			nivel.addFreshEntity(t);
		}
		if (chunk.contains(BlockPos.containing(5.5, Y, -0.5))) {
			nivel.addFreshEntity(Ivy.crear(nivel.getLevel(), 5.5, Y, -0.5));
		}
	}
}
