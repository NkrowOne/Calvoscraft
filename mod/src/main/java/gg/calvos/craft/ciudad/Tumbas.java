package gg.calvos.craft.ciudad;

import java.util.List;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Las tumbas, para quien entra desde Bedrock. El mod las hace con un bloque invisible y figuras que allí no se dibujan.
 * Se mandan como un bloque que nadie puede conseguir y Geyser lo cambia por nuestra lápida: el dibujo y las
 * equivalencias salen de herramientas/generar_tumba.py, que usa los mismos bloques y en el mismo orden.
 */
public final class Tumbas {
	private static final List<Block> BLOQUES = List.of(Blocks.REPEATING_COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK, Blocks.COMMAND_BLOCK);
	private static final List<Direction> LADOS = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN);
	private static final int VUELTAS = 16;

	private Tumbas() {
	}

	public static boolean es(BlockState estado) {
		return estado.hasProperty(BlockStateProperties.ROTATION_16) && BuiltInRegistries.BLOCK.getKey(estado.getBlock()).getNamespace().equals("universal_graves");
	}

	/** El bloque que Geyser convierte en lápida, o null si no es de Bedrock: en Java la lápida es una figura del propio mod de tumbas. */
	public static BlockState disfraz(BlockState tumba, PacketContext quien) {
		var perfil = quien.get(PacketContext.GAME_PROFILE);
		if (perfil == null || perfil.id().getMostSignificantBits() != 0) {
			return null;
		}
		return numero(tumba.getValue(BlockStateProperties.ROTATION_16) + (protegida(tumba) ? 0 : VUELTAS));
	}

	private static BlockState numero(int n) {
		int porBloque = LADOS.size() * 2;
		return BLOQUES.get(n / porBloque).defaultBlockState()
			.setValue(CommandBlock.CONDITIONAL, n % porBloque < LADOS.size())
			.setValue(CommandBlock.FACING, LADOS.get(n % LADOS.size()));
	}

	/** Mientras solo la puede abrir su dueño. */
	private static boolean protegida(BlockState tumba) {
		for (Property<?> p : tumba.getProperties()) {
			if (p.getName().equals("is_locked")) {
				return tumba.getValue(p) == Boolean.TRUE;
			}
		}
		return true;
	}
}
