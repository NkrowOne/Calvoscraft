package rodaje.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface PantallaAcceso {
	@Invoker("setTransformation")
	void rodaje$forma(Transformation t);

	@Invoker("setTransformationInterpolationDuration")
	void rodaje$duracion(int ticks);

	@Invoker("setTransformationInterpolationDelay")
	void rodaje$retraso(int ticks);

	@Invoker("setViewRange")
	void rodaje$alcance(float r);
}
