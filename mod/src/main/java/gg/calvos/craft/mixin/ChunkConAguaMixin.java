package gg.calvos.craft.mixin;

import gg.calvos.craft.Acuaticas;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Cada chunk recuerda a qué alturas tiene agua cerca (ver {@link Acuaticas}). */
@Mixin(LevelChunk.class)
abstract class ChunkConAguaMixin implements Acuaticas.Agua {
	@Unique
	private long calvoscraft$agua;
	@Unique
	private long calvoscraft$hasta = -1;

	@Override
	public long calvoscraft$agua() {
		return calvoscraft$agua;
	}

	@Override
	public long calvoscraft$hasta() {
		return calvoscraft$hasta;
	}

	@Override
	public void calvoscraft$agua(long agua, long hasta) {
		calvoscraft$agua = agua;
		calvoscraft$hasta = hasta;
	}
}
