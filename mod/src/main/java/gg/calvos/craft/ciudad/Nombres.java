package gg.calvos.craft.ciudad;

import eu.pb4.polymer.core.api.item.PolymerItem;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockAwareAttachment;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;

/**
 * El nombre de los bloques que se dibujan con figuras. Jade lee el del objeto que sostiene el modelo, que suele ser uno cualquiera:
 * una tumba salía como «Papel» y un banco, como «Llave de desafío».
 */
public final class Nombres {
	/** Si en el bloque hay más figuras, como las cosas de una tumba o de una vitrina, Jade se queda con la que lleva esta marca. */
	private static final String MARCA = "$jade:stack";

	/** La figura que sabe llamarse mejor que su bloque. */
	public interface Propio {
		Component calvoscraft$nombre();
	}

	private Nombres() {
	}

	/** La pieza con el nombre de su bloque. Si ya tiene uno o es un objeto de verdad, la misma. */
	public static ItemStack poner(ItemStack pieza, ElementHolder figura) {
		if (figura == null || !(figura.getAttachment() instanceof BlockAwareAttachment bloque) || pieza.getItem() instanceof PolymerItem
			|| !pieza.hasNonDefault(DataComponents.ITEM_MODEL) || pieza.hasNonDefault(DataComponents.ITEM_NAME) || pieza.has(DataComponents.CUSTOM_NAME)) {
			return pieza;
		}
		ItemStack i = pieza.copy();
		Block b = bloque.getBlockState().getBlock();
		i.set(DataComponents.ITEM_NAME, figura instanceof Propio p ? p.calvoscraft$nombre() : b.getName());
		CustomData.update(DataComponents.CUSTOM_DATA, i, datos -> {
			CompoundTag id = new CompoundTag();
			id.putString("id", BuiltInRegistries.BLOCK.getKey(b).toString());
			datos.put(MARCA, id);
		});
		return i;
	}
}
