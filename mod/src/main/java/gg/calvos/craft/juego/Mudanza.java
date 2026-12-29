package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * Las parcelas anteriores al modo creativo guardaban cosas de supervivencia en sus cofres. La primera vez que entra su dueño se le da una copia en el baúl.
 * Copiar no duplica nada: lo que se queda en la parcela ya no puede salir de ella.
 */
final class Mudanza {
	private Mudanza() {
	}

	static void hacer(ServerPlayer j, Plano.Parcela p) {
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		List<ItemStack> cosas = new ArrayList<>();
		for (int cx = p.minX() >> 4; cx <= p.maxX() >> 4; cx++) {
			for (int cz = p.minZ() >> 4; cz <= p.maxZ() >> 4; cz++) {
				for (BlockEntity b : List.copyOf(nivel.getChunk(cx, cz).getBlockEntities().values())) {
					if (Plano.zona(b.getBlockPos().getX(), b.getBlockPos().getZ()) == p.id()) {
						copiar(nivel, b, cosas);
					}
				}
			}
		}
		AABB zona = new AABB(p.minX(), nivel.getMinY(), p.minZ(), p.maxX() + 1, nivel.getMaxY() + 1, p.maxZ() + 1);
		for (Entity e : nivel.getEntitiesOfClass(Entity.class, zona)) {
			if (e instanceof Container c) {
				copiar(c, cosas);
			} else if (e instanceof ItemFrame marco) {
				apuntar(marco.getItem(), cosas);
			} else if (e instanceof ArmorStand soporte) {
				for (EquipmentSlot s : EquipmentSlot.values()) {
					apuntar(soporte.getItemBySlot(s), cosas);
				}
			} else {
				continue;
			}
			Obra.adoptar(e, p.id());
		}
		Baul.recibir(j, cosas);
		Mercado.asentar(j);
		Parcelas.titulo(p.id()).creativa = true;
		Parcelas.guardar();
		var aviso = Texto.aviso("&fTu parcela es ahora de &amodo creativo&f.");
		j.sendSystemMessage(cosas.isEmpty() ? aviso
			: aviso.append(Texto.de(" Lo que guardabas en sus cofres está también en tu baúl. ")).append(Texto.boton("&e[Abrir mi baúl]", "/baul", "&7Desde cualquier punto de la ciudad")));
	}

	private static void apuntar(ItemStack i, List<ItemStack> cosas) {
		if (!i.isEmpty()) {
			cosas.add(i.copy());
		}
	}

	private static void copiar(Container c, List<ItemStack> cosas) {
		for (int i = 0; i < c.getContainerSize(); i++) {
			apuntar(c.getItem(i), cosas);
		}
	}

	private static void copiar(ServerLevel nivel, BlockEntity b, List<ItemStack> cosas) {
		if (b instanceof Container c) {
			copiar(c, cosas);
			return;
		}
		// Los muebles con cajones de otros mods.
		var cajones = ItemStorage.SIDED.find(nivel, b.getBlockPos(), b.getBlockState(), b, null);
		if (cajones != null) {
			for (StorageView<ItemVariant> v : cajones) {
				for (long queda = v.isResourceBlank() ? 0 : v.getAmount(); queda > 0; ) {
					ItemStack i = v.getResource().toStack((int) Math.min(queda, v.getResource().toStack().getMaxStackSize()));
					queda -= i.getCount();
					cosas.add(i);
				}
			}
		}
	}
}
