package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import de.tomalbrc.filament.api.FilamentLoader;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Entradas;
import gg.calvos.craft.juego.Expositor;
import gg.calvos.craft.juego.Miniaturas;
import gg.calvos.craft.juego.PiezaBase;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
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
	private static final Map<BlockState, BlockState> HECHAS_OTROS = new ConcurrentHashMap<>();
	/** Los de la ciudad que Bedrock ve con su forma: el bloque que se les manda, que Geyser cambia por el suyo (muebles_geyser.json, de herramientas/generar_muebles_bedrock.py, que registra BloquesGeyser). */
	private static final Map<BlockState, BlockState> CON_FORMA = new IdentityHashMap<>();

	/** Los otros mods que añaden bloques y dibujan su figura como los de los muebles: cocina, bebidas y ajedrez. */
	static final Set<String> OTROS = Set.of("farmersdelight", "brewery", "polychess");
	private static final Map<String, String> COLORES = Map.ofEntries(Map.entry("blanco", "white"), Map.entry("gris_claro", "light_gray"), Map.entry("gris", "gray"), Map.entry("negro", "black"), Map.entry("marron", "brown"),
		Map.entry("rojo", "red"), Map.entry("naranja", "orange"), Map.entry("amarillo", "yellow"), Map.entry("verde_lima", "lime"), Map.entry("verde", "green"), Map.entry("cian", "cyan"), Map.entry("azul_claro", "light_blue"),
		Map.entry("azul", "blue"), Map.entry("morado", "purple"), Map.entry("magenta", "magenta"), Map.entry("rosa", "pink"));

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
		if (FabricLoader.getInstance().isModLoaded("filament")) {
			DeCasa.registrar();
		}
	}

	/** Los nuestros, de herramientas/generar_casa.py: los monta el mismo mod que los de TSA Decorations. */
	private static final class DeCasa {
		static void registrar() {
			FilamentLoader.loadDecorations(CalvosCraft.ID);
		}
	}

	/** Si a este jugador hay que darle bloques normales. */
	public static boolean sinModelos(PacketContext quien) {
		return quien.get(PacketContext.GAME_PROFILE) != null && (Bedrock.es(quien) || !PolymerResourcePackUtils.hasMainPack(quien));
	}

	/** Lo que ve en su lugar quien no tiene los modelos. En Bedrock, los que se dibujan con {@link FigurasBedrock} no se ven como bloques. */
	public static BlockState normal(BlockState mueble, PacketContext quien) {
		if (!Bedrock.es(quien)) {
			return normal(mueble);
		}
		Identifier id = BuiltInRegistries.BLOCK.getKey(mueble.getBlock());
		return switch (id.getNamespace()) {
			case CalvosCraft.ID -> switch (id.getPath()) {
				case "entrada" -> Blocks.AIR.defaultBlockState();
				case "obra", "baul_morado", "relleno", "base" -> Blocks.BARRIER.defaultBlockState();
				// El marco de la pared se toca, pero no estorba.
				case "expositor" -> mueble.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? MuebleBedrock.hueco(mueble) : Blocks.BARRIER.defaultBlockState();
				default -> normal(mueble);
			};
			case "tsa", "polydecorations", "casa" -> {
				BlockState conForma = CON_FORMA.get(cerrado(mueble));
				// De un farol de pared, la figura es solo el soporte.
				yield conForma != null ? conForma : conFigura(mueble) && !id.getPath().endsWith("lantern") ? MuebleBedrock.hueco(mueble) : normal(mueble);
			}
			case "farmersdelight", "polychess" -> {
				BlockState conForma = CON_FORMA.get(cerrado(mueble));
				yield conForma != null ? conForma : conFigura(mueble) ? MuebleBedrock.hueco(mueble) : normal(mueble);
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
			case "tsa", "polydecorations", "casa", CalvosCraft.ID -> {
				synchronized (HECHAS) {
					yield HECHAS.computeIfAbsent(mueble, m -> Boceto.bloque("minecraft:" + (m.getBlock() instanceof Relleno ? parecido(m.getValue(Relleno.PIEZA).getSerializedName(), m.getValue(Relleno.MADERA).getSerializedName(), frente(m), m)
						: id.getNamespace().equals("casa") ? deCasa(id.getPath(), frente(m).getSerializedName()) : parecido(id.getPath(), m))));
				}
			}
			case "farmersdelight", "polychess" -> id.getPath().endsWith("_sign") ? null : HECHAS_OTROS.computeIfAbsent(mueble, m -> Boceto.bloque("minecraft:" + deCocina(id.getPath(), m)));
			default -> null;
		};
	}

	/** La cocina y el ajedrez. Las cosechas se ven crecer. */
	private static String deCocina(String n, BlockState m) {
		String f = frente(m).getSerializedName();
		if (n.startsWith("chess_")) {
			return n.endsWith("white") ? "quartz_block" : "polished_blackstone";
		}
		if (n.endsWith("_cabinet") || n.endsWith("_crate") || n.endsWith("_basket") || n.equals("rice_bag")) {
			return "barrel[facing=" + (m.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? f : "up") + "]";
		}
		if (n.endsWith("_mushroom_colony")) {
			return n.replace("_colony", "");
		}
		if (n.startsWith("wild_")) {
			return n.equals("wild_rice") ? "short_grass" : "fern";
		}
		int edad = 0;
		for (Property<?> p : m.getProperties()) {
			if (p.getName().endsWith("age") && m.getValue(p) instanceof Integer e) {
				edad = Math.max(edad, e);
			}
		}
		return switch (n) {
			case "stove" -> "furnace[lit=" + encendido(m) + ",facing=" + f + "]";
			case "cooking_pot" -> "cauldron";
			case "skillet" -> "heavy_weighted_pressure_plate";
			case "cutting_board" -> "oak_pressure_plate";
			case "tatami", "straw_bale", "rice_bale" -> "hay_block";
			case "full_tatami_mat", "half_tatami_mat", "canvas_rug" -> "yellow_carpet";
			case "straw_bed" -> "hay_block";
			case "rope" -> "iron_chain";
			case "rope_fence" -> "oak_fence";
			case "rope_fence_gate" -> "oak_fence_gate[facing=" + f + ",open=" + m.getValue(BlockStateProperties.OPEN) + "]";
			case "safety_net" -> "white_carpet";
			case "rich_soil" -> "podzol";
			case "rich_soil_farmland" -> "farmland[moisture=" + m.getValue(BlockStateProperties.MOISTURE) + "]";
			case "organic_compost" -> "coarse_dirt";
			case "sandy_shrub" -> "dead_bush";
			case "cabbages", "onions" -> "carrots[age=" + Math.min(7, edad) + "]";
			case "tomatoes", "budding_tomatoes", "tomatoes_on_rope" -> "beetroots[age=" + Math.min(3, edad) + "]";
			case "rice", "rice_panicles" -> "wheat[age=" + Math.min(7, edad * 2) + "]";
			default -> n.contains("pie") || n.contains("cake") || n.endsWith("_block") ? "cake" : "spruce_planks";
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
			case "expositor" -> Expositor.normal(m);
			case "base" -> PiezaBase.normal(m);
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

	private static String deCasa(String n, String f) {
		int corte = n.indexOf('_');
		String color = corte < 0 ? null : COLORES.get(n.substring(corte + 1));
		return switch (corte < 0 ? n : n.substring(0, corte)) {
			case "sofa", "sillon" -> color + "_wool";
			case "silla" -> "spruce_stairs[facing=" + Direction.byName(f).getOpposite().getSerializedName() + "]";
			case "taburete" -> "spruce_slab";
			case "lampara", "farol", "aplique" -> "lantern";
			case "cortina" -> color + "_stained_glass";
			case "encimera", "television", "microondas" -> n.startsWith("television") ? "black_concrete" : "smooth_quartz";
			case "cajonera", "armario", "nevera", "cajon" -> "barrel[facing=" + f + "]";
			case "horno", "placa" -> "furnace[facing=" + f + "]";
			case "fregadero", "inodoro", "banera", "freidora", "campana" -> "cauldron";
			case "fuente" -> "water_cauldron[level=3]";
			case "tarro" -> "honey_block";
			case "espejo" -> "glass";
			case "ducha" -> "iron_chain";
			case "bonsai", "arbol", "poto", "yuca", "jardinera" -> "flowering_azalea";
			case "cactus" -> "potted_cactus";
			case "geoda" -> n.endsWith("amatista") ? "amethyst_block" : n.endsWith("diamante") ? "diamond_block" : n.endsWith("esmeralda") ? "emerald_block" : "redstone_block";
			default -> "stone_pressure_plate";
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
