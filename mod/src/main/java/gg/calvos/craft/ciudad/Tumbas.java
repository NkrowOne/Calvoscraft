package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.grave.GraveManager;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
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
	/** Las llamas, en 1/16 de bloque desde el centro del suelo y con la tumba mirando al norte: VELAS, en herramientas/generar_tumba.py. */
	private static final double[][] LLAMAS = {{4, 5.7, -2.2}, {2.4, 4.5, -0.4}, {2.1, 4, -3.9}};
	/** Más lejos no se distinguen. */
	private static final double A_LA_VISTA = 28;
	private static final int CADA = 5;

	private Tumbas() {
	}

	public static boolean es(BlockState estado) {
		return estado.hasProperty(BlockStateProperties.ROTATION_16) && BuiltInRegistries.BLOCK.getKey(estado.getBlock()).getNamespace().equals("universal_graves");
	}

	/** El bloque que Geyser convierte en lápida, o null si no es de Bedrock: en Java la lápida es una figura del propio mod de tumbas. */
	public static BlockState disfraz(BlockState tumba, PacketContext quien) {
		if (!Bedrock.es(quien)) {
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

	/** Mientras está protegida, las velas tiemblan y sube alguna chispa. Solo para quien está cerca; en Bedrock se ve igual. */
	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0 || GraveManager.INSTANCE == null) {
			return;
		}
		for (Grave t : GraveManager.INSTANCE.getAll()) {
			ServerLevel nivel = servidor.getLevel(t.getLocation().asGlobalPos().dimension());
			BlockPos p = t.getLocation().blockPos();
			if (nivel == null || nivel.players().stream().noneMatch(j -> p.closerToCenterThan(j.position(), A_LA_VISTA))) {
				continue;
			}
			BlockState b = nivel.getBlockState(p);
			if (es(b) && protegida(b)) {
				encender(nivel, p, Math.toRadians(180 + b.getValue(BlockStateProperties.ROTATION_16) * 360.0 / VUELTAS));
			}
		}
	}

	private static void encender(ServerLevel nivel, BlockPos p, double giro) {
		RandomSource azar = nivel.getRandom();
		double x = p.getX() + 0.5, z = p.getZ() + 0.5, cos = Math.cos(giro), sen = Math.sin(giro);
		double[] vela = LLAMAS[azar.nextInt(LLAMAS.length)];
		nivel.sendParticles(ParticleTypes.SMALL_FLAME, x + (vela[0] * cos - vela[2] * sen) / 16, p.getY() + vela[1] / 16, z + (vela[0] * sen + vela[2] * cos) / 16, 1, 0.006, 0.01, 0.006, 0);
		if (azar.nextInt(4) == 0) {
			nivel.sendParticles(ParticleTypes.FIREFLY, x, p.getY() + 0.7, z, 1, 0.45, 0.3, 0.45, 0);
		}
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
