package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Plano;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/** Excava un sótano amplio y con luz bajo la parcela, con su escalera hasta el césped. */
final class Sotano {
	/** Bloques entre el límite de la parcela y las paredes del sótano: queda sitio para ampliarlo. */
	private static final int MARGEN = 5;
	private static final int TECHO = 5;
	private static final int ALTO = 4;

	private static final BlockState AIRE = Boceto.bloque("minecraft:air");
	private static final BlockState PARED = Boceto.bloque("minecraft:white_concrete");
	private static final BlockState SUELO = Boceto.bloque("minecraft:spruce_planks");
	private static final BlockState LUZ = Boceto.bloque("minecraft:sea_lantern");
	private static final BlockState ESCALERA = Boceto.bloque("minecraft:ladder[facing=north]");
	private static final BlockState TRAMPILLA = Boceto.bloque("minecraft:spruce_trapdoor[facing=north,half=bottom,open=false]");

	private Sotano() {
	}

	static void hacer(ServerPlayer j, ServerLevel nivel, Plano.Parcela p) {
		int x0 = p.minX() + MARGEN, x1 = p.maxX() - MARGEN, z0 = p.minZ() + MARGEN, z1 = p.maxZ() - MARGEN;
		int alto = p.y() - TECHO, bajo = alto - ALTO - 1;
		int ex = p.minX() + Plano.LADO_PARCELA / 2, ez = z1 - 1;
		if (!intacto(nivel, x0, bajo, z0, x1, alto, z1) || !intacto(nivel, ex, alto, ez, ex, p.y() + 2, ez + 1)) {
			j.sendSystemMessage(Texto.aviso("&cAhí abajo ya has tocado algo, así que no lo excavo. &7Puedes cavar tú: es todo tuyo."));
			return;
		}
		for (BlockPos b : BlockPos.betweenClosed(x0, bajo, z0, x1, alto, z1)) {
			boolean pared = b.getX() == x0 || b.getX() == x1 || b.getZ() == z0 || b.getZ() == z1;
			boolean techo = b.getY() == alto;
			boolean luz = techo && (b.getX() - x0) % 5 == 3 && (b.getZ() - z0) % 5 == 3;
			nivel.setBlockAndUpdate(b, luz ? LUZ : pared || techo ? PARED : b.getY() == bajo ? SUELO : AIRE);
		}
		for (int y = bajo + 1; y <= p.y(); y++) {
			nivel.setBlockAndUpdate(new BlockPos(ex, y, ez + 1), PARED);
			nivel.setBlockAndUpdate(new BlockPos(ex, y, ez), ESCALERA);
		}
		nivel.setBlockAndUpdate(new BlockPos(ex, p.y() + 1, ez), TRAMPILLA);
		j.sendSystemMessage(Texto.aviso("&aSótano listo. &fEntra por la trampilla del césped."));
	}

	/** Solo se excava donde nadie ha puesto ni quitado nada. */
	private static boolean intacto(ServerLevel nivel, int x0, int y0, int z0, int x1, int y1, int z1) {
		for (BlockPos b : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
			if (nivel.getBlockState(b) != Boceto.en(b.getX(), b.getY(), b.getZ())) {
				return false;
			}
		}
		return true;
	}
}
