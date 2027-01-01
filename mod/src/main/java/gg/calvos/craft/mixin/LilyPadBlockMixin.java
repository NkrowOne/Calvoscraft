package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.BarcaDeCarrera;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LilyPadBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La barca de la contrarreloj pasa por encima de los nenúfares del río sin arrancarlos. */
@Mixin(LilyPadBlock.class)
abstract class LilyPadBlockMixin extends VegetationBlock {
	private LilyPadBlockMixin(Properties p) {
		super(p);
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState estado, BlockGetter nivel, BlockPos pos, CollisionContext quien) {
		return quien instanceof EntityCollisionContext e && e.getEntity() instanceof BarcaDeCarrera ? Shapes.empty() : super.getCollisionShape(estado, nivel, pos, quien);
	}

	@Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinArrancar(BlockState estado, Level nivel, BlockPos pos, Entity quien, InsideBlockEffectApplier efectos, boolean dentro, CallbackInfo ci) {
		if (quien instanceof BarcaDeCarrera) {
			ci.cancel();
		}
	}
}
