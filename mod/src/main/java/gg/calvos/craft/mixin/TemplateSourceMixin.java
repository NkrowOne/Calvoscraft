package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.DataFixer;
import gg.calvos.craft.Plantillas;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.TemplateSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Las estructuras de los mods se ponen al día una sola vez (ver {@link Plantillas}). */
@Mixin(TemplateSource.class)
abstract class TemplateSourceMixin {
	@WrapOperation(
		method = "readStructure(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/util/datafix/DataFixTypes;updateToCurrentVersion(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/nbt/CompoundTag;I)Lnet/minecraft/nbt/CompoundTag;")
	)
	private CompoundTag calvoscraft$yaAlDia(DataFixTypes tipo, DataFixer arreglos, CompoundTag plano, int version, Operation<CompoundTag> original) {
		return Plantillas.leer(plano, version, () -> original.call(tipo, arreglos, plano, version));
	}
}
