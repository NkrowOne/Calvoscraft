package gg.calvos.craft.juego;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Para que un jugador no se mueva del sitio mientras usa las teclas de moverse para otra cosa: su juego cree que lo rodean barreras. En el mundo no hay ninguna. */
final class Jaula {
	private Jaula() {
	}

	/** Pone o quita las casillas que tocan los lados y el techo de ese hueco. */
	static void poner(ServerPlayer j, AABB hueco, boolean cerrada) {
		int x0 = Mth.floor(hueco.minX), x1 = Mth.floor(hueco.maxX - 1e-4), y0 = Mth.floor(hueco.minY), y1 = Mth.floor(hueco.maxY - 1e-4), z0 = Mth.floor(hueco.minZ), z1 = Mth.floor(hueco.maxZ - 1e-4);
		for (BlockPos p : BlockPos.betweenClosed(x0 - 1, y0, z0 - 1, x1 + 1, y1 + 1, z1 + 1)) {
			int fuera = (p.getX() < x0 || p.getX() > x1 ? 1 : 0) + (p.getZ() < z0 || p.getZ() > z1 ? 1 : 0) + (p.getY() > y1 ? 1 : 0);
			if (fuera == 1) {
				BlockPos q = p.immutable();
				boolean hay = cerrada && j.level().getBlockState(q).getCollisionShape(j.level(), q).isEmpty();
				j.connection.send(hay ? new ClientboundBlockUpdatePacket(q, Blocks.BARRIER.defaultBlockState()) : new ClientboundBlockUpdatePacket(j.level(), q));
			}
		}
	}
}
