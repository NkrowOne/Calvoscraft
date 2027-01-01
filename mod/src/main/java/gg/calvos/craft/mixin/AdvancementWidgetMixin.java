package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Progresos;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Lo que cliente/Progresos.java necesita de cada progreso para dibujarlo. */
@Mixin(AdvancementWidget.class)
abstract class AdvancementWidgetMixin implements Progresos.Logro {
	@Shadow
	private AdvancementWidget parent;
	@Shadow
	private AdvancementProgress progress;
	@Shadow
	@Final
	private ItemStack icon;

	@Override
	public AdvancementWidget calvoscraft$padre() {
		return this.parent;
	}

	@Override
	public AdvancementProgress calvoscraft$llevado() {
		return this.progress;
	}

	@Override
	public ItemStack calvoscraft$icono() {
		return this.icon;
	}
}
