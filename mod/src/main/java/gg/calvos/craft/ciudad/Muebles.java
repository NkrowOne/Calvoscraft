package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Entradas;
import gg.calvos.craft.juego.Miniaturas;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Los muebles de los mods, dichos con bloques normales de Minecraft, para quien no puede ver sus modelos:
 * los que entran desde Bedrock y los que no aceptan los gráficos del servidor. Los demás no notan nada.
 */
public final class Muebles {
	private static final Map<BlockState, BlockState> HECHAS = new IdentityHashMap<>();
	/** Los de la ciudad que Bedrock ve con su forma: el bloque que se les manda, que Geyser cambia por el suyo (custom_mappings/muebles.json, de herramientas/generar_muebles_bedrock.py). */
	private static final Map<BlockState, BlockState> CON_FORMA = new IdentityHashMap<>();

	private Muebles() {
	}

	public static void registrar() {
		ResourceKey<Block> clave = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "relleno"));
		Registry.register(BuiltInRegistries.BLOCK, clave, new Relleno(BlockBehaviour.Properties.of().setId(clave).noOcclusion().noLootTable().strength(-1, 3600000)));
		ServerLifecycleEvents.SERVER_STARTING.register(s -> {
			// Los mods de los muebles ya han registrado sus bloques.
			for (Map.Entry<String, JsonElement> e : Boceto.json("muebles_bedrock.json").entrySet()) {
				CON_FORMA.put(Boceto.bloque(e.getKey()), Boceto.bloque(e.getValue().getAsString()));
			}
			MuebleBedrock.cargar();
		});
		ListaMuebles.registrar();
	}

	/** Si a este jugador hay que darle bloques normales. */
	public static boolean sinModelos(PacketContext quien) {
		var perfil = quien.get(PacketContext.GAME_PROFILE);
		return perfil != null && (perfil.id().getMostSignificantBits() == 0 || !PolymerResourcePackUtils.hasMainPack(quien));
	}

	private static boolean bedrock(PacketContext quien) {
		var perfil = quien.get(PacketContext.GAME_PROFILE);
		return perfil != null && perfil.id().getMostSignificantBits() == 0;
	}

	/** Lo que ve en su lugar quien no tiene los modelos. En Bedrock, los que se dibujan con {@link FigurasBedrock} no se ven como bloques. */
	public static BlockState normal(BlockState mueble, PacketContext quien) {
		if (!bedrock(quien)) {
			return normal(mueble);
		}
		Identifier id = BuiltInRegistries.BLOCK.getKey(mueble.getBlock());
		return switch (id.getNamespace()) {
			case CalvosCraft.ID -> switch (id.getPath()) {
				case "entrada" -> Blocks.AIR.defaultBlockState();
				case "obra", "baul_morado", "relleno" -> Blocks.BARRIER.defaultBlockState();
				default -> normal(mueble);
			};
			case "tsa", "polydecorations" -> {
				BlockState conForma = CON_FORMA.get(cerrado(mueble));
				// De un farol de pared, la figura es solo el soporte.
				yield conForma != null ? conForma : conFigura(mueble) && !id.getPath().endsWith("lantern") ? MuebleBedrock.hueco(mueble) : normal(mueble);
			}
			default -> null;
		};
	}

	/** Si en Bedrock se dibuja con {@link MuebleBedrock}. */
	static boolean conFigura(BlockState mueble) {
		return MuebleBedrock.hay(mueble) && !CON_FORMA.containsKey(cerrado(mueble));
	}

	/** El mismo mueble como suele estar: seco y cerrado. */
	private static BlockState cerrado(BlockState mueble) {
		for (Property<?> p : mueble.getProperties()) {
			if (p instanceof BooleanProperty b && (p.getName().endsWith("open") || p == BlockStateProperties.WATERLOGGED)) {
				mueble = mueble.setValue(b, false);
			}
		}
		return mueble;
	}

	/** El mismo mueble fuera del agua. */
	static BlockState seco(BlockState mueble) {
		return mueble.trySetValue(BlockStateProperties.WATERLOGGED, false);
	}

	/** El bloque normal que más se parece, o null si no es un mueble. */
	public static BlockState normal(BlockState mueble) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(mueble.getBlock());
		return switch (id.getNamespace()) {
			case "tsa", "polydecorations", CalvosCraft.ID -> {
				synchronized (HECHAS) {
					yield HECHAS.computeIfAbsent(mueble, m -> Boceto.bloque("minecraft:" + (m.getBlock() instanceof Relleno ? parecido(m.getValue(Relleno.PIEZA).getSerializedName(), m.getValue(Relleno.MADERA).getSerializedName(), frente(m), m) : parecido(id.getPath(), m))));
				}
			}
			default -> null;
		};
	}

	private static String parecido(String nombre, BlockState m) {
		String n = nombre.replace("darkoak", "dark_oak").replace("paleoak", "pale_oak");
		String madera = "spruce";
		for (Madera w : Madera.values()) {
			if (n.contains(w.getSerializedName())) {
				madera = w.getSerializedName();
				break;
			}
		}
		return parecido(n, madera, frente(m), m);
	}

	private static String parecido(String n, String madera, Direction frente, BlockState m) {
		String f = frente.getSerializedName();
		if (n.contains("chair") || n.contains("bench")) {
			// El respaldo es la parte alta de la escalera.
			return madera + "_stairs[facing=" + frente.getOpposite().getSerializedName() + "]";
		}
		if (n.contains("cut_")) {
			return madera + "_pressure_plate";
		}
		if (n.contains("tool_rack")) {
			return madera + "_trapdoor[open=true,facing=" + f + "]";
		}
		if (n.contains("wall_shelf") || n.endsWith("_shelf") && m.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
			return madera + "_shelf[facing=" + f + "]";
		}
		if (n.contains("shelf")) {
			return "bookshelf";
		}
		if (n.contains("cabinet") || n.contains("dresser") || n.contains("desk") || n.contains("chest") || n.contains("mailbox")) {
			return "barrel[facing=" + f + "]";
		}
		if (n.equals("carpentry_table")) {
			return "crafting_table";
		}
		if (n.contains("table")) {
			return madera + "_slab[type=top]";
		}
		if (n.contains("stump")) {
			Direction.Axis eje = m.hasProperty(BlockStateProperties.FACING) ? m.getValue(BlockStateProperties.FACING).getAxis() : Direction.Axis.Y;
			return (n.startsWith("stripped") ? "stripped_" : "") + (madera.equals("bamboo") ? "bamboo_block" : madera + (madera.equals("crimson") || madera.equals("warped") ? "_stem" : "_log"))
				+ "[axis=" + eje.getSerializedName() + "]";
		}
		if (n.endsWith("sign_post")) {
			return n.contains("_wall_") ? n.replace("_sign_post", "") : n.equals("nether_brick_sign_post") ? "nether_brick_fence" : madera + "_fence";
		}
		if (n.contains("wall_") && n.endsWith("lantern")) {
			return n.replace("wall_", "") + "[hanging=true]";
		}
		if (n.endsWith("sleeping_bag")) {
			return n.replace("sleeping_bag", "carpet");
		}
		return switch (n) {
			case "pile_of_gold_ingots" -> "gold_block";
			case "pile_of_iron_ingots" -> "iron_block";
			case "scattered_gold_coins", "small_gold_coin_piles" -> "light_weighted_pressure_plate";
			case "document_stack" -> "pale_oak_pressure_plate";
			case "striped_towel" -> "light_blue_carpet";
			case "stone_brick_pile" -> "stone_brick_slab";
			case "entrada" -> Entradas.normal(m);
			case "obra" -> Estatua.normal(m);
			case "miniatura" -> Miniaturas.normal(m);
			case "senal" -> "barrier";
			case "baul_morado" -> "amethyst_block";
			case "globe", "dark_oak_globe" -> "conduit[waterlogged=false]";
			case "display_case" -> "glass";
			case "trashcan" -> "cauldron";
			case "basket" -> "composter";
			case "cardboard_box" -> "barrel[facing=up]";
			case "large_flower_pot" -> "composter[level=7]";
			case "long_flower_pot" -> "mud_brick_slab";
			case "brazier", "copper_brazier" -> "campfire[lit=" + encendido(m) + "]";
			case "soul_brazier" -> "soul_campfire[lit=" + encendido(m) + "]";
			case "copper_campfire" -> "campfire[lit=" + encendido(m) + ",facing=" + f + "]";
			case "ghost_light" -> "soul_torch";
			case "burning_ghost_light" -> "torch";
			case "copper_ghost_light" -> "copper_torch";
			case "wind_chime" -> "lantern[hanging=true]";
			case "rope" -> "iron_chain";
			default -> "spruce_planks";
		};
	}

	private static boolean encendido(BlockState m) {
		return m.getValue(BlockStateProperties.LIT);
	}

	/** Hacia dónde mira: los de Toms Server Additions giran en octavos de vuelta y los demás tienen lado. */
	private static Direction frente(BlockState m) {
		if (m.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
			return m.getValue(BlockStateProperties.HORIZONTAL_FACING);
		}
		for (Property<?> p : m.getProperties()) {
			if (p.getName().equals("rotation") && m.getValue(p) instanceof Integer r) {
				return Direction.from2DDataValue((r / 2 + 2) % 4);
			}
		}
		return Direction.NORTH;
	}

	/** Primero los nombres que contienen a otro. */
	private enum Madera implements StringRepresentable {
		DARK_OAK, PALE_OAK, OAK, SPRUCE, BIRCH, JUNGLE, ACACIA, CHERRY, MANGROVE, BAMBOO, CRIMSON, WARPED, POPLAR;

		@Override
		public String getSerializedName() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	/** El resto del hueco de un mueble de más de un bloque. Con gráficos es una barrera invisible: el modelo ya lo llena. */
	private static final class Relleno extends Block implements PolymerBlock {
		static final EnumProperty<Direction> MIRA = BlockStateProperties.HORIZONTAL_FACING;
		static final EnumProperty<Pieza> PIEZA = EnumProperty.create("pieza", Pieza.class);
		static final EnumProperty<Madera> MADERA = EnumProperty.create("madera", Madera.class);

		enum Pieza implements StringRepresentable {
			BENCH, CABINET, SHELF, TABLE;

			@Override
			public String getSerializedName() {
				return this.name().toLowerCase(Locale.ROOT);
			}
		}

		Relleno(Properties p) {
			super(p);
			this.registerDefaultState(this.defaultBlockState().setValue(MIRA, Direction.NORTH).setValue(PIEZA, Pieza.CABINET).setValue(MADERA, Madera.SPRUCE));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			b.add(MIRA, PIEZA, MADERA);
		}

		@Override
		public BlockState getPolymerBlockState(BlockState estado, PacketContext quien) {
			return Blocks.BARRIER.defaultBlockState();
		}
	}
}
