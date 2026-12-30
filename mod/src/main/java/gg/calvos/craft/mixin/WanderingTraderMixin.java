package gg.calvos.craft.mixin;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.UseItemGoal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El vendedor ambulante está siempre a la vista: ni bebe la poción de invisibilidad ni la lleva encima. */
@Mixin(WanderingTrader.class)
abstract class WanderingTraderMixin extends AbstractVillager {
	private WanderingTraderMixin(EntityType<? extends AbstractVillager> tipo, Level nivel) {
		super(tipo, nivel);
	}

	@Inject(method = "registerGoals", at = @At("RETURN"))
	private void calvoscraft$sinPocion(CallbackInfo ci) {
		this.goalSelector.removeAllGoals(g -> g instanceof UseItemGoal);
	}

	/** Uno que ya la hubiera bebido, o que se guardó con ella en la mano. */
	@Inject(method = "aiStep", at = @At("HEAD"))
	private void calvoscraft$visible(CallbackInfo ci) {
		if (this.level().isClientSide()) {
			return;
		}
		if (!this.getMainHandItem().isEmpty()) {
			this.stopUsingItem();
			this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}
		if (this.isInvisible()) {
			this.removeEffect(MobEffects.INVISIBILITY);
			this.setInvisible(false);
		}
	}
}
