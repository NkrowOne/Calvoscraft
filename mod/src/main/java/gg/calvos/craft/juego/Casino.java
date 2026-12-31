package gg.calvos.craft.juego;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

/**
 * Los juegos del Casino que no son la rueda ni las tragaperras (esos, en {@link Suerte}). Cada uno va en su clase y aquí solo se apuntan: qué hace un clic y qué hace en cada tic.
 * Dónde está cada cosa lo decide herramientas/ciudad/casino.py y se lee de «casino» en ciudad.json. El cobro y el pago, siempre por {@link Caja}.
 */
public final class Casino {
	/** Por dónde caen los juegos, para no mirar cada clic del servidor: las dos alas, la rotonda y la pista. */
	private static final int OESTE = -42, ESTE = 78, NORTE = 386, SUR = 415;

	/** Lo que hace un clic en ese bloque, o null si no es del juego. */
	private static final List<Function<BlockPos, Consumer<ServerPlayer>>> CLICS = List.of(Maquinas::en);
	private static final List<Consumer<MinecraftServer>> TICS = List.of(Maquinas::tick);

	private Casino() {
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		if (p.getX() < OESTE || p.getX() > ESTE || p.getZ() < NORTE || p.getZ() > SUR) {
			return null;
		}
		for (Function<BlockPos, Consumer<ServerPlayer>> f : CLICS) {
			Consumer<ServerPlayer> que = f.apply(p);
			if (que != null) {
				return que;
			}
		}
		return null;
	}

	static void tick(MinecraftServer s) {
		TICS.forEach(t -> t.accept(s));
	}

	/**
	 * Un premio en monedas, cuando ya se ha enseñado el resultado. Se puede llamar con todos: los que no llegan a {@link Ganadores#GRANDE} no hacen nada.
	 *
	 * @param ganado lo que gana, sin contar su apuesta
	 * @param donde encima de qué se celebra
	 */
	public static void premio(UUID quien, String juego, int ganado, Vec3 donde) {
		Ganadores.anotar(quien, juego, ganado);
	}

	/** Un premio que no son monedas. @param premio cómo se lee: «4 lingotes de netherita» @param valor lo que valdría en monedas, para compararlo con los demás */
	public static void premio(UUID quien, String juego, Item objeto, int cuantos, String premio, int valor, Vec3 donde) {
		Ganadores.anotar(quien, juego, objeto, cuantos, premio, valor);
	}
}
