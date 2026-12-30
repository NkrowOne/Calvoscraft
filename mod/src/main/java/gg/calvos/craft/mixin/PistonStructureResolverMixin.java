package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Bases;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PistonStructureResolver.class)
abstract class PistonStructureResolverMixin {
	@Shadow
	@Final
	private Level level;
	@Shadow
	@Final
	private BlockPos pistonPos;
	@Shadow
	@Final
	private Direction pushDirection;
	@Shadow
	@Final
	private boolean extending;
	@Shadow
	@Final
	private List<BlockPos> toPush;
	@Shadow
	@Final
	private List<BlockPos> toDestroy;

	/** Un pistón solo mueve bloques dentro de su propia zona, y tampoco saca el brazo a la calle. */
	@ModifyReturnValue(method = "resolve", at = @At("RETURN"))
	private boolean calvoscraft$sinCruzar(boolean puede) {
		if (!puede || this.level.dimension() != Level.OVERWORLD) {
			return puede;
		}
		int zona = Bases.zona(this.level, this.pistonPos.getX(), this.pistonPos.getZ());
		BlockPos brazo = this.pistonPos.relative(this.pushDirection);
		if (this.extending && Bases.zona(this.level, brazo.getX(), brazo.getZ()) != zona) {
			return false;
		}
		for (BlockPos p : this.toPush) {
			BlockPos d = p.relative(this.pushDirection);
			if (Bases.zona(this.level, p.getX(), p.getZ()) != zona || Bases.zona(this.level, d.getX(), d.getZ()) != zona) {
				return false;
			}
		}
		for (BlockPos p : this.toDestroy) {
			if (Bases.zona(this.level, p.getX(), p.getZ()) != zona) {
				return false;
			}
		}
		return true;
	}
}
