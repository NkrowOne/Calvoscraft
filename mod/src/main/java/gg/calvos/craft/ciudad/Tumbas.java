package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.grave.GraveManager;
import eu.pb4.graves.other.GraveUtils;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Avisos;
import gg.calvos.craft.juego.Sesion;
import gg.calvos.craft.juego.Texto;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.Heightmap;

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
	/** Las tumbas que se han cambiado de sitio y cuyo dueño aún no lo sabe: su identificador y el número de cada una. */
	private static final String APARTADAS = "tumbas-apartadas.txt";
	/** Lo que se espera desde que entra, para que el aviso no se pierda entre la bienvenida. */
	private static final int LLEGADO = 20 * 20;
	private static Map<UUID, Set<Long>> pendientes;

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

	/**
	 * Lleva la tumba de ese sitio al suelo de otra columna, o de una de las de alrededor, con todo lo que guarda. Su dueño la abre allí igual.
	 * @return si la tumba ya no está en su sitio
	 */
	static boolean apartar(ServerLevel nivel, BlockPos sitio, int x, int z, int cerca) {
		Grave tumba = GraveManager.INSTANCE == null ? null : GraveManager.INSTANCE.getByLocation(nivel, sitio);
		if (tumba == null || tumba.isRemoved()) {
			return false;
		}
		for (int lejos = 0; lejos <= cerca; lejos++) {
			for (int dx = -lejos; dx <= lejos; dx++) {
				for (int dz = -lejos; dz <= lejos; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != lejos) {
						continue;
					}
					nivel.getChunk(SectionPos.blockToSectionCoord(x + dx), SectionPos.blockToSectionCoord(z + dz)); // Sin cargar no se sabe a qué altura está el suelo.
					BlockPos nuevo = new BlockPos(x + dx, nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz), z + dz);
					if (!seco(nivel, nuevo) || !tumba.moveTo(nivel.getServer(), tumba.getLocation().withPos(nuevo))) {
						continue;
					}
					String de = tumba.getProfile() == null ? "alguien" : tumba.getProfile().name();
					CalvosCraft.LOG.info("La tumba de {} estaba donde crece la ciudad: pasa de {} a {}", de, sitio.toShortString(), nuevo.toShortString());
					if (tumba.getProfile() != null) {
						// La obra se decide al arrancar, sin nadie dentro: su dueño se entera cuando vuelve.
						pendientes(nivel.getServer()).computeIfAbsent(tumba.getProfile().id(), u -> new TreeSet<>()).add(tumba.getId());
						guardar(nivel.getServer());
					}
					return true;
				}
			}
		}
		return false;
	}

	private static Map<UUID, Set<Long>> pendientes(MinecraftServer s) {
		if (pendientes == null) {
			pendientes = new HashMap<>();
			Path f = Obras.carpeta(s).resolve(APARTADAS);
			try {
				for (String linea : Files.exists(f) ? Files.readAllLines(f) : List.<String>of()) {
					String[] v = linea.split(" ");
					pendientes.computeIfAbsent(UUID.fromString(v[0]), u -> new TreeSet<>()).add(Long.parseLong(v[1]));
				}
			} catch (IOException | RuntimeException e) {
				CalvosCraft.LOG.warn("No se ha podido leer {}: sus dueños no recibirán el aviso de que su tumba ha cambiado de sitio", f, e);
			}
		}
		return pendientes;
	}

	private static void guardar(MinecraftServer s) {
		Path f = Obras.carpeta(s).resolve(APARTADAS);
		try {
			if (pendientes.isEmpty()) {
				Files.deleteIfExists(f);
				return;
			}
			Files.createDirectories(f.getParent());
			Files.write(f, pendientes.entrySet().stream().flatMap(e -> e.getValue().stream().map(n -> e.getKey() + " " + n)).toList());
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se ha podido guardar {}", f, e);
		}
	}

	/** A quien ya ha entrado del todo se le dice dónde está ahora su tumba, una sola vez. */
	private static void avisar(MinecraftServer s) {
		if (pendientes(s).isEmpty()) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (!pendientes.containsKey(j.getUUID()) || j.tickCount < LLEGADO || !Sesion.iniciada(j) || j.level().dimension() == CalvosCraft.LIMBO) {
				continue;
			}
			Set<Long> suyas = pendientes.remove(j.getUUID());
			guardar(s);
			for (Grave t : List.copyOf(GraveManager.INSTANCE.getByUuid(j.getUUID()))) {
				if (suyas.contains(t.getId()) && !t.isRemoved()) {
					BlockPos p = t.getLocation().blockPos();
					Avisos.importante(j, Texto.aviso("&fLa ciudad ha crecido hasta donde estaba tu tumba. Ahora está en &e" + p.getX() + ", " + p.getY() + ", " + p.getZ() + "&f, con todo lo que guardaba."));
				}
			}
		}
	}

	/** Un sitio libre sobre suelo firme: ni agua, ni lava, ni la copa de un árbol, ni lo que haya construido alguien. */
	private static boolean seco(ServerLevel nivel, BlockPos p) {
		BlockState suelo = nivel.getBlockState(p.below());
		return p.getY() > nivel.getMinY() + 1 && p.getY() < nivel.getMaxY() - 1 && nivel.getFluidState(p).isEmpty() && suelo.getFluidState().isEmpty()
			&& suelo.isSolid() && !suelo.is(BlockTags.LOGS) && !Ampliacion.dePersona(suelo) && GraveUtils.canReplaceState(nivel.getBlockState(p), false);
	}

	/** Mientras está protegida, las velas tiemblan y sube alguna chispa. Solo para quien está cerca; en Bedrock se ve igual. */
	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0 || GraveManager.INSTANCE == null) {
			return;
		}
		avisar(servidor);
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
