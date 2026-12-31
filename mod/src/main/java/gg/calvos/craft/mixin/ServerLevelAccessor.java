package gg.calvos.craft.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ServerLevel.class)
public interface ServerLevelAccessor {
	@Accessor("entityManager")
	PersistentEntitySectionManager<Entity> calvoscraft$criaturas();

	@Invoker("saveLevelData")
	void calvoscraft$guardarDatos(boolean esperar);
}
