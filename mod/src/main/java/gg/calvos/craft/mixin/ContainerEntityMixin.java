package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Obra;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** Una barca o una vagoneta traída de fuera no se carga con tolvas de lo creado en la parcela. */
@Mixin({AbstractChestBoat.class, AbstractMinecartContainer.class})
abstract class ContainerEntityMixin {
	public boolean canPlaceItem(int hueco, ItemStack objeto) {
		return !Obra.ajeno((Entity) (Object) this);
	}
}
