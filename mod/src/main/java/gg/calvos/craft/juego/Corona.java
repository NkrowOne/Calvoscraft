package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

/** La corona del Rey Creeper, para ponérsela. No se vende: es de quien lo derrota por primera vez. */
final class Corona {
	static final String NOMBRE = "Corona del Rey Creeper";
	/** Su modelo y su foto. */
	static final String CLAVE = "obra/corona_creeper";

	private Corona() {
	}

	/** @return si la recibe ahora */
	static boolean premiar(ServerPlayer j) {
		if (!Marcador.coronar(j.getUUID())) {
			return false;
		}
		Baul.entregar(j, objeto(j));
		return true;
	}

	static ItemStack objeto(ServerPlayer j) {
		boolean dibujado = PaqueteRecursos.tiene(j) || Bedrock.es(j);
		ItemStack i = new ItemStack(dibujado ? Items.PAPER : Items.GOLDEN_HELMET);
		i.set(DataComponents.ITEM_NAME, Texto.de("&e" + NOMBRE));
		i.set(DataComponents.LORE, new ItemLore(List.of(Botonera.linea("&7Se la quitaste al Rey Creeper"), Botonera.linea("&7Úsala en la mano para ponértela"))));
		Recompensas.marcar(j, i);
		i.set(DataComponents.MAX_STACK_SIZE, 1);
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		if (dibujado) {
			i.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setSwappable(true).build());
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, CLAVE));
		} else {
			i.remove(DataComponents.MAX_DAMAGE);
			i.remove(DataComponents.DAMAGE);
			i.remove(DataComponents.ENCHANTABLE);
		}
		return i;
	}
}
