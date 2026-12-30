package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;

/** Lo que se ve en los estantes de los puestos y en el tablón de anuncios de la plaza. Dónde está cada cosa lo dice puestos.py; nadie puede cogerla (Proteccion). */
final class Estantes {
	private record Estante(BlockPos pos, List<Item> objetos) {
	}

	private static final List<Estante> TODOS = new ArrayList<>();

	private Estantes() {
	}

	static void preparar() {
		TODOS.clear();
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("estantes")) {
			JsonObject o = e.getAsJsonObject();
			List<Item> objetos = new ArrayList<>();
			JsonArray lista = o.getAsJsonArray("objetos");
			for (JsonElement q : lista) {
				objetos.add(q.getAsString().isEmpty() ? Items.AIR : BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(q.getAsString())));
			}
			TODOS.add(new Estante(new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()), objetos));
		}
	}

	/** El dibujo de la ciudad solo lleva bloques: lo que va dentro se pone en cuanto se carga la zona. */
	static void tick(ServerLevel nivel) {
		for (Estante e : TODOS) {
			if (!nivel.isPositionEntityTicking(e.pos) || !(nivel.getBlockEntity(e.pos) instanceof ShelfBlockEntity balda)) {
				continue;
			}
			boolean cambia = false;
			for (int i = 0; i < e.objetos.size(); i++) {
				if (!balda.getItem(i).is(e.objetos.get(i))) {
					balda.swapItemNoUpdate(i, new ItemStack(e.objetos.get(i)));
					cambia = true;
				}
			}
			if (cambia) {
				balda.setChanged();
			}
		}
	}
}
