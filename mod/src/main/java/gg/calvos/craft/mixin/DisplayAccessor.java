package gg.calvos.craft.mixin;

import com.mojang.math.Transformation;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface DisplayAccessor {
	@Invoker("createTransformation")
	static Transformation calvoscraft$forma(SynchedEntityData datos) {
		throw new AssertionError();
	}
}
