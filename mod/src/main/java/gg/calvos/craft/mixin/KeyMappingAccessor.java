package gg.calvos.craft.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
	/** La que vuelve con «Restablecer», en Opciones > Controles. */
	@Mutable
	@Final
	@Accessor("defaultKey")
	void calvoscraft$deSerie(InputConstants.Key tecla);
}
