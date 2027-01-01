package gg.calvos.craft.cliente;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Los objetos propios del servidor. Minecraft no los conoce, así que al cliente le llegan disfrazados de otro: una mochila es un papel con otro nombre y otro dibujo.
 * Para las recetas no valen como el objeto del que se disfrazan.
 */
public final class Disfraces {
	/** Donde Polymer apunta qué objeto es en realidad. */
	private static final String MARCA = "$polymer:stack";
	private static final CompoundTag ALGUNO = marca(new CompoundTag());

	private Disfraces() {
	}

	private static CompoundTag marca(CompoundTag que) {
		CompoundTag t = new CompoundTag();
		t.put(MARCA, que);
		return t;
	}

	public static boolean es(ItemStack s) {
		CustomData datos = s.get(DataComponents.CUSTOM_DATA);
		if (datos == null || !datos.matchedBy(ALGUNO)) {
			return false;
		}
		// Los de Minecraft también la llevan si el servidor les ha añadido algo: esos sí son lo que parecen.
		CompoundTag visto = new CompoundTag();
		visto.putString("id", BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
		return !datos.matchedBy(marca(visto));
	}
}
