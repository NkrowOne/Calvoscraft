package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;

/** Lo que se ve en los estantes de los puestos y en el tablón de anuncios de la plaza. Dónde está cada cosa lo dicen puestos.py e interiores.py; nadie puede cogerla (Proteccion). */
final class Estantes {
	private record Estante(BlockPos pos, List<ItemStack> objetos) {
	}

	private static final List<Estante> TODOS = new ArrayList<>();

	private Estantes() {
	}

	static void preparar() {
		TODOS.clear();
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("estantes")) {
			JsonObject o = e.getAsJsonObject();
			List<ItemStack> objetos = new ArrayList<>();
			JsonArray lista = o.getAsJsonArray("objetos");
			for (JsonElement q : lista) {
				objetos.add(objeto(q.getAsString()));
			}
			TODOS.add(new Estante(new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()), objetos));
		}
	}

	/** «goat_horn», del juego, o «goat_horn@arma/trompeta», el mismo con uno de nuestros dibujos. */
	private static ItemStack objeto(String cual) {
		if (cual.isEmpty()) {
			return ItemStack.EMPTY;
		}
		String[] partes = cual.split("@");
		ItemStack i = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(partes[0])));
		if (partes.length > 1 && Estantes.class.getResource("/assets/calvoscraft/items/" + partes[1] + ".json") != null) {
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("calvoscraft", partes[1]));
		}
		return i;
	}

	/** El dibujo de la ciudad solo lleva bloques: lo que va dentro se pone en cuanto se carga la zona. */
	static void tick(ServerLevel nivel) {
		for (Estante e : TODOS) {
			if (!nivel.isPositionEntityTicking(e.pos) || !(nivel.getBlockEntity(e.pos) instanceof ShelfBlockEntity balda)) {
				continue;
			}
			boolean cambia = false;
			for (int i = 0; i < e.objetos.size(); i++) {
				if (!ItemStack.matches(balda.getItem(i), e.objetos.get(i))) {
					balda.swapItemNoUpdate(i, e.objetos.get(i).copy());
					cambia = true;
				}
			}
			if (cambia) {
				balda.setChanged();
			}
		}
	}
}
