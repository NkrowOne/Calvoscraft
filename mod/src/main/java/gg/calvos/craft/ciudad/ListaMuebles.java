package gg.calvos.craft.ciudad;

import eu.pb4.polymer.core.api.item.PolymerItemUtils;
import eu.pb4.polymer.virtualentity.api.BlockWithElementHolder;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockBoundAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import gg.calvos.craft.Bedrock;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Para herramientas/generar_muebles_bedrock.py: escribe los muebles distintos que hay en la ciudad, con los modelos que los dibujan y cómo están puestos, y qué objeto recibe Bedrock por cada uno.
 * Solo se hace si se arranca con la variable de entorno CALVOS_MUEBLES, que dice en qué archivo, y cuando entra alguien de Bedrock. Nunca en el servidor de verdad: carga la ciudad entera.
 */
final class ListaMuebles {
	private ListaMuebles() {
	}

	static void registrar() {
		String archivo = System.getenv("CALVOS_MUEBLES");
		if (archivo == null) {
			return;
		}
		Path salida = Path.of(archivo);
		TreeSet<String> lista = new TreeSet<>();
		List<BlockPos> faltan = new ArrayList<>();
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			ServerPlayer j = s.getPlayerList().getPlayers().stream().filter(Bedrock::es).findFirst().orElse(null);
			if (j == null || Files.exists(salida)) {
				return;
			}
			ServerLevel nivel = s.overworld();
			if (lista.isEmpty()) {
				sinPoner(nivel, j, lista);
				buscar(nivel, faltan);
			}
			// Al cargar su chunk, algunos no reciben el modelo hasta unos instantes después.
			faltan.removeIf(p -> {
				nivel.getChunk(p);
				BlockBoundAttachment a = BlockBoundAttachment.get(nivel, p);
				return a != null && (lista.add(linea(nivel, p, nivel.getBlockState(p), a.holder().getElements())) || true);
			});
			if (faltan.isEmpty()) {
				try {
					Files.write(salida, lista);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			}
		});
	}

	/** Los objetos y todo lo que puede colocar un jugador: las mesas, que juntan sus patas con las de al lado, y con «suelto» delante, lo demás. */
	private static void sinPoner(ServerLevel nivel, ServerPlayer j, TreeSet<String> lista) {
		for (Item objeto : BuiltInRegistries.ITEM) {
			Identifier id = BuiltInRegistries.ITEM.getKey(objeto);
			if (List.of("tsa", "polydecorations", "casa").contains(id.getNamespace()) || Muebles.OTROS.contains(id.getNamespace())) {
				ItemStack i = PolymerItemUtils.getPolymerItemStack(new ItemStack(objeto), j.connection.getPacketContext(), nivel.registryAccess());
				lista.add(String.join("\t", "objeto", id.toString(), BuiltInRegistries.ITEM.getKey(i.getItem()).toString(), String.valueOf(i.get(DataComponents.ITEM_MODEL)), uso(objeto)));
			}
		}
		for (Block b : BuiltInRegistries.BLOCK) {
			Identifier id = BuiltInRegistries.BLOCK.getKey(b);
			boolean mesa = id.getNamespace().equals("polydecorations") && id.getPath().endsWith("_table") && !id.getPath().contains("carpentry");
			if (id.getNamespace().equals("polydecorations") || Muebles.OTROS.contains(id.getNamespace()) || id.getNamespace().equals("tsa") && b.defaultBlockState().getProperties().stream().noneMatch(p -> p.getName().equals("rotation"))) {
				for (BlockState e : b.getStateDefinition().getPossibleStates()) {
					if (Muebles.OTROS.contains(id.getNamespace())) {
						// De paso, comprueba que todos tienen uno para quien no acepta los gráficos.
						lista.add(String.join("\t", "disfraz", BlockStateParser.serialize(e), String.valueOf(Muebles.normal(e))));
					}
					BlockWithElementHolder con = BlockWithElementHolder.get(e);
					ElementHolder figura = con == null || e.getValueOrElse(BlockStateProperties.WATERLOGGED, false) ? null : con.createElementHolder(nivel, BlockPos.ZERO, e);
					if (figura != null) {
						lista.add((mesa ? "" : "suelto\t") + linea(nivel, BlockPos.ZERO, e, figura.getElements()));
					}
				}
			}
		}
	}

	/** Lo que hay que decirle a Bedrock para poder comerlo, beberlo, amontonarlo o gastarlo, como componentes de Java. */
	private static String uso(Item objeto) {
		JsonObject todo = new JsonObject();
		FoodProperties comida = objeto.components().get(DataComponents.FOOD);
		Consumable gasto = objeto.components().get(DataComponents.CONSUMABLE);
		if (comida != null) {
			JsonObject c = new JsonObject();
			c.addProperty("nutrition", comida.nutrition());
			c.addProperty("saturation", comida.saturation());
			c.addProperty("can_always_eat", comida.canAlwaysEat());
			todo.add("minecraft:food", c);
		}
		if (gasto != null) {
			JsonObject c = new JsonObject();
			c.addProperty("consume_seconds", gasto.consumeSeconds());
			c.addProperty("animation", gasto.animation().getSerializedName());
			todo.add("minecraft:consumable", c);
		}
		int cuantos = objeto.getDefaultMaxStackSize(), aguanta = objeto.components().getOrDefault(DataComponents.MAX_DAMAGE, 0);
		if (cuantos != 64) {
			todo.addProperty("minecraft:max_stack_size", cuantos);
		}
		if (aguanta > 0) {
			todo.addProperty("minecraft:max_damage", aguanta);
		}
		return todo.toString();
	}

	private static void buscar(ServerLevel nivel, List<BlockPos> sitios) {
		int radio = Boceto.radio(), norte = Boceto.llega(Plano.Lado.NORTE), sur = Boceto.llega(Plano.Lado.SUR);
		for (int cx = -radio >> 4; cx < radio >> 4; cx++) {
			for (int cz = -norte >> 4; cz < sur >> 4; cz++) {
				for (BlockPos p : BlockPos.betweenClosed(cx << 4, nivel.getMinY(), cz << 4, (cx << 4) + 15, nivel.getMaxY(), (cz << 4) + 15)) {
					String de = BuiltInRegistries.BLOCK.getKey(Boceto.en(p.getX(), p.getY(), p.getZ()).getBlock()).getNamespace();
					if (de.equals("tsa") || de.equals("polydecorations")) {
						sitios.add(p.immutable());
					}
				}
			}
		}
	}

	/** El mueble, lo alto que es al chocar con él o «-», y cada modelo. */
	private static String linea(ServerLevel nivel, BlockPos p, BlockState b, List<VirtualElement> piezas) {
		VoxelShape choca = b.getCollisionShape(nivel, p);
		StringBuilder t = new StringBuilder(BlockStateParser.serialize(b)).append('\t').append(choca.isEmpty() ? "-" : choca.bounds().maxY);
		for (VirtualElement e : piezas) {
			if (e instanceof ItemDisplayElement d) {
				t.append('\t').append(String.join("|", String.valueOf(d.getItem().get(DataComponents.ITEM_MODEL)), "", d.getOffset().toString(), d.getTranslation().toString(), d.getLeftRotation().toString(),
					d.getScale().toString(), d.getRightRotation().toString(), String.valueOf(d.getYaw()), String.valueOf(d.getPitch()), d.getItemDisplayContext().name()));
			}
		}
		return t.toString();
	}
}
