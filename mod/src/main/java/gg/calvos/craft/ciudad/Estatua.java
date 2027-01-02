package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Monumento;
import gg.calvos.craft.juego.Recompensas;
import gg.calvos.craft.juego.Texto;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Una de las obras de la ciudad, tal como se ve: un modelo por fase (herramientas/generar_monumento.py), la placa con los nombres y el cartel de lo que falta.
 * Debajo hay bloques propios para que no se atraviese: con los gráficos del servidor son invisibles y, sin ellos, forman una estatua sencilla.
 * El lugar de cada una está en obras.json. Van aparte del dibujo de la ciudad porque cambian según lo que aportan los jugadores (ver Monumento).
 */
public final class Estatua {
	private static final String ETIQUETA = "calvoscraft_monumento_";
	/** Lo que se amplía el modelo, y a qué altura queda su centro. Son medidas de herramientas/generar_monumento.py. */
	private static final float ESCALA = 4, CENTRO = 6, PLACA = 1.9F, LETRA = 0.9F;
	private static final int MITAD = 6, ALTO = 13, PEDESTAL = 3;
	private static final int FONDO = 0xD01E1A2C;
	/** Lo que cabe en el cartel de Bedrock. */
	private static final int TOPE = 999999;
	private static final Brightness TARDE = new Brightness(11, 15), PLENA = new Brightness(15, 15);
	private static final double TAMANO_PRIMERO = 1.7, TAMANO = 1.1;
	/** Dónde están los cuatro que siguen al primero: lo que se apartan del centro y lo que se adelantan. */
	private static final double[][] PEANAS = {{-7.5, 4.5}, {7.5, 4.5}, {-7.5, -1.5}, {7.5, -1.5}};

	private static final Map<Monumento, Estatua> TODAS = new EnumMap<>(Monumento.class);
	private static Block bloque;

	private final Monumento obra;
	private final int x, y, z;
	/** 1 si la estatua mira al sur y -1 si mira al norte, que es como está dibujada. */
	private final int frente;
	/** Donde se pone de pie quien más ha aportado: a qué altura, lo que se retrasa y lo que se aparta hacia la izquierda de quien mira la estatua. */
	private final double alto, atras, lado;
	/** La escultura en bloques, de abajo arriba desde la altura que se indica: una letra por bloque, por filas de z. */
	private final JsonArray bloques;
	private final int desde;
	private boolean puesta;
	private Adorno.Figura figura;
	private FigurasBedrock.Ancla enBedrock;
	private Display.TextDisplay placa, cartel;
	/** El cartel en Bedrock, con sus cifras: ver herramientas/bedrock_avance.py. */
	private FigurasBedrock.Ancla cifras;

	private Estatua(Monumento obra, JsonObject sitio) {
		this.obra = obra;
		this.x = sitio.get("x").getAsInt();
		this.y = sitio.get("y").getAsInt();
		this.z = sitio.get("z").getAsInt();
		this.frente = sitio.get("sur").getAsBoolean() ? 1 : -1;
		JsonObject primero = sitio.getAsJsonObject("primero");
		this.alto = primero.get("alto").getAsDouble();
		this.atras = primero.get("atras").getAsDouble();
		this.lado = primero.has("lado") ? primero.get("lado").getAsDouble() : 0;
		this.bloques = sitio.getAsJsonArray("bloques");
		this.desde = sitio.get("desde").getAsInt();
	}

	public static void registrar() {
		ResourceKey<Block> clave = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "obra"));
		bloque = Registry.register(BuiltInRegistries.BLOCK, clave, new Macizo(BlockBehaviour.Properties.of().setId(clave).noOcclusion().noLootTable().strength(-1, 3600000)));
		JsonObject sitios = Boceto.json("obras.json");
		for (Monumento m : Monumento.values()) {
			TODAS.put(m, new Estatua(m, sitios.getAsJsonObject(m.clave)));
		}
	}

	public static Estatua de(Monumento m) {
		return TODAS.get(m);
	}

	/** Donde se lee su placa. */
	public Vec3 delante() {
		return new Vec3(this.x, this.y, this.z + 5 * this.frente);
	}

	/** De qué obra es la zona o la figura que se ha tocado, o null si no es de ninguna. */
	public static Monumento de(Entity e) {
		return TODAS.keySet().stream().filter(m -> e.entityTags().contains(ETIQUETA + m.clave)).findFirst().orElse(null);
	}

	/** Al arrancar. De las que aún no se han anunciado no se ve nada. */
	static void prepararTodas(ServerLevel nivel) {
		TODAS.values().forEach(e -> {
			e.puesta = false;
			if (e.obra.anunciada()) {
				e.preparar(nivel);
			}
		});
	}

	public void preparar(ServerLevel nivel) {
		if (this.puesta) {
			return;
		}
		this.puesta = true;
		Vida.poner(this.x, this.y + CENTRO, this.z, () -> {
			this.colocar(nivel);
			this.figura = new Adorno.Figura(nivel, this.modelo(), Adorno::conGraficos);
			this.figura.setTransformation(Adorno.forma(0, 0, 0, new Quaternionf().rotateY(this.frente < 0 ? (float) Math.PI : 0), ESCALA));
			this.figura.setBrightnessOverride(TARDE);
			this.figura.setViewRange(3);
			return this.figura;
		});
		Vida.poner(this.x, this.y + CENTRO, this.z, () -> this.enBedrock = new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(this.modelo())).con("giro", this.frente < 0 ? 180 : 0));
		Vida.poner(this.x, this.y + PLACA, this.z + 2.52 * this.frente, () -> {
			this.placa = this.letras(nivel, this.nombres(), 1, false);
			this.centrar();
			return this.placa;
		});
		Vida.poner(this.x, this.y + 2.9, this.z + 6.4 * this.frente, () -> this.cartel = this.letras(nivel, this.avance(), 1.05F, true, j -> !Adorno.esBedrock(j)));
		Vida.poner(this.x, this.y + 2.9, this.z + 6.4 * this.frente, () -> {
			this.cifras = new FigurasBedrock.Ancla(nivel, "avance");
			this.cifrar();
			return this.cifras;
		});
		Vida.poner(this.x, this.y, this.z, () -> new Adorno.Zona(nivel, 7, 3.4F, ETIQUETA + this.obra.clave, j -> true));
		this.primeros(nivel);
	}

	// --- Los cinco primeros --------------------------------------------------------------------------------

	/** Cuando la obra está terminada: el primero, de pie sobre la estatua, y los demás en sus peanas. */
	private void primeros(ServerLevel nivel) {
		List<Recompensas.Primero> l = Recompensas.primeros(this.obra);
		for (int i = 0; i < l.size(); i++) {
			Recompensas.Primero quien = l.get(i);
			if (i == 0) {
				this.figura(nivel, quien, 1, this.x - this.lado * this.frente, this.y + this.alto, this.z - this.atras * this.frente, TAMANO_PRIMERO);
				continue;
			}
			double px = this.x + PEANAS[i - 1][0], pz = this.z + PEANAS[i - 1][1] * this.frente;
			Vida.poner(px, this.y + 0.5, pz, () -> {
				Adorno.Figura peana = new Adorno.Figura(nivel, Recompensas.modelo(this.obra, "pedestal"), Adorno::conGraficos);
				peana.setBrightnessOverride(TARDE);
				return peana;
			});
			Vida.poner(px, this.y + 0.5, pz, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(Recompensas.modelo(this.obra, "pedestal"))));
			this.figura(nivel, quien, i + 1, px, this.y + 1.02, pz, TAMANO);
		}
	}

	private void figura(ServerLevel nivel, Recompensas.Primero quien, int puesto, double x, double y, double z, double tamano) {
		ItemStack corona = new ItemStack(Items.PAPER);
		corona.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, Recompensas.corona(this.obra)));
		for (boolean graficos : new boolean[] {true, false}) {
			Vida.poner(x, y, z, () -> {
				Adorno.Muneco m = new Adorno.Muneco(nivel, null, ETIQUETA + this.obra.clave, quien.aspecto(), j -> Adorno.sencillo(j) != graficos);
				m.getAttribute(Attributes.SCALE).setBaseValue(tamano);
				m.setItemSlot(EquipmentSlot.HEAD, graficos ? corona : new ItemStack(Items.GOLDEN_HELMET));
				m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(this.obra.enMano));
				m.mirar(this.frente < 0 ? 180 : 0);
				return m;
			});
		}
		Vida.poner(x, y + 2.3 * tamano, z, () -> {
			Display.TextDisplay t = this.letras(nivel, Texto.de(" &6&l" + puesto + ".º &f" + quien.nombre() + " "), puesto == 1 ? 2.2F : 0.9F, true);
			t.setBackgroundColor(FONDO);
			return t;
		});
	}

	/** Hasta la segunda fase, el solar y el pedestal, que son iguales en todas. */
	private String modelo() {
		int fase = this.obra.fase();
		return "monumento/" + (fase < PEDESTAL ? "fase" : this.obra.clave) + fase;
	}

	private Display.TextDisplay letras(ServerLevel nivel, Component texto, float tamano, boolean gira) {
		return this.letras(nivel, texto, tamano, gira, j -> true);
	}

	private Display.TextDisplay letras(ServerLevel nivel, Component texto, float tamano, boolean gira, Predicate<ServerPlayer> ve) {
		Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel) {
			@Override
			public boolean broadcastToPlayer(ServerPlayer j) {
				return ve.test(j) && super.broadcastToPlayer(j);
			}
		};
		t.setText(texto);
		t.setLineWidth(1000);
		t.setBackgroundColor(gira ? this.fondo() : 0);
		t.setFlags(Display.TextDisplay.FLAG_SHADOW);
		t.setBrightnessOverride(PLENA);
		t.setTransformation(new Transformation(null, null, new Vector3f(tamano), null));
		t.setViewRange(gira ? 0.9F : 0.5F);
		if (gira) {
			t.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		} else {
			t.setYRot(this.frente < 0 ? 180 : 0);
		}
		return t;
	}

	/** La placa del pedestal, que existe desde la segunda fase: quienes más han aportado. */
	private Component nombres() {
		if (this.obra.fase() < 2) {
			return Component.empty();
		}
		List<String> l = this.obra.mecenas(5);
		String todos = l.isEmpty() ? "&fAquí aparecerán los nombres\n&fde quienes más aporten" : "&f" + String.join("\n&f", l);
		return Texto.de("&6&l" + this.obra.titular().toUpperCase(Locale.ROOT) + "\n" + todos);
	}

	/** Los nombres, en el centro de la placa aunque sean pocos: el texto crece hacia arriba desde su sitio. */
	private void centrar() {
		float mide = 0.25F * LETRA * (1 + Math.max(2, this.obra.mecenas(5).size()));
		this.placa.setTransformation(new Transformation(new Vector3f(0, -mide / 2, 0), null, new Vector3f(LETRA), null));
	}

	/** El cartel desaparece al terminar la obra: para entonces ya está todo en la placa. */
	private int fondo() {
		return this.obra.terminada() ? 0 : FONDO;
	}

	private Component avance() {
		Monumento m = this.obra;
		if (m.terminada()) {
			return Component.empty();
		}
		return Texto.de(" &6&l" + m.titular() + " \n" + (!m.empezada() ? " &fLa obra empieza el &e" + m.fecha() + " \n &7Clic derecho para saber más "
			: " &fFase " + (m.fase() + 1) + " de " + Monumento.FASES + " · &e" + Texto.numero(m.lleva()) + " de " + Texto.numero(m.meta()) + " \n &7Clic derecho en la obra para aportar "));
	}

	/** Lo mismo que {@link #avance}, para Bedrock. Antes de empezar, el día y el mes en que empieza. */
	private void cifrar() {
		Monumento m = this.obra;
		LocalDate dia = m.terminada() || m.empezada() ? null : m.dia();
		this.cifras.con("obra", m.ordinal()).con("fase", m.fase()).con("mes", dia == null ? 0 : dia.getMonthValue())
			.con("lleva", dia == null ? Math.min(TOPE, m.lleva()) : dia.getDayOfMonth()).con("meta", Math.min(TOPE, m.meta()));
	}

	/** Pone al día lo que se ve. @param estreno si acaba de completarse una fase */
	public void actualizar(ServerLevel nivel, boolean estreno) {
		this.preparar(nivel);
		if (viva(this.placa)) {
			this.placa.setText(this.nombres());
			this.centrar();
		}
		if (viva(this.cartel)) {
			this.cartel.setText(this.avance());
			this.cartel.setBackgroundColor(this.fondo());
		}
		if (viva(this.cifras)) {
			this.cifrar();
		}
		if (viva(this.enBedrock)) {
			this.enBedrock.con("cual", FigurasBedrock.obra(this.modelo()));
		}
		if (!estreno || !viva(this.figura)) {
			return;
		}
		this.colocar(nivel);
		this.figura.modelo(this.modelo());
		this.primeros(nivel);
		for (int i = 0; i < 6; i++) {
			double a = i * Math.TAU / 6;
			nivel.sendParticles(ParticleTypes.FIREWORK, this.x + 5 * Math.cos(a), this.y + 5 + i, this.z + 5 * Math.sin(a), 60, 0.2, 0.2, 0.2, 0.2);
		}
		nivel.sendParticles(ParticleTypes.POOF, this.x, this.y + 5, this.z, 120, 2.6, 3.4, 2.6, 0.04);
		nivel.playSound(null, BlockPos.containing(this.x, this.y + 4, this.z), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.BLOCKS, 2, 1);
		nivel.playSound(null, BlockPos.containing(this.x, this.y + 4, this.z), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1, 0.9F);
	}

	private static boolean viva(Entity e) {
		return e != null && !e.isRemoved();
	}

	// --- Los bloques -------------------------------------------------------------------------------------

	/** Solo ocupa aire, hierba y luces, y quita las plantas que asomarían por el suelo de la obra: si el dibujo de la ciudad puso otra cosa ahí, se respeta. */
	private void colocar(ServerLevel nivel) {
		int fase = this.obra.fase();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dy = 0; dy < ALTO; dy++) {
			for (int dx = -MITAD; dx < MITAD; dx++) {
				for (int dz = -MITAD; dz < MITAD; dz++) {
					Material m = this.material(fase, dx, dy, dz);
					BlockState hay = nivel.getBlockState(p.set(this.x + dx, this.y + dy, this.z + dz));
					BlockState toca = m == null ? Blocks.AIR.defaultBlockState() : bloque.defaultBlockState().setValue(Macizo.MATERIAL, m);
					if (hay != toca && (hay.is(bloque) || m != null && hay.canBeReplaced() || dy < 2 && planta(hay))) {
						nivel.setBlock(p, toca, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					}
				}
			}
		}
		this.asentar(nivel);
	}

	/** Lo que se pisa de las peanas de los cuatro que siguen al primero. */
	private void asentar(ServerLevel nivel) {
		int cuantas = Recompensas.primeros(this.obra).size() - 1;
		for (int i = 0; i < cuantas; i++) {
			BlockPos p = BlockPos.containing(this.x + PEANAS[i][0], this.y, this.z + PEANAS[i][1] * this.frente);
			asentar(nivel, p);
			if (nivel.getBlockState(p.above()).is(bloque)) { // La de antes, si la obra ha bajado un bloque.
				nivel.setBlock(p.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	/** El bloque que no se ve y hace que una peana se pueda pisar. */
	static void asentar(ServerLevel nivel, BlockPos p) {
		BlockState hay = nivel.getBlockState(p);
		if (hay.canBeReplaced() || planta(hay)) {
			nivel.setBlock(p, bloque.defaultBlockState().setValue(Macizo.MATERIAL, Material.MARMOL), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	/** Quita el bloque que dejó {@link #asentar}, si sigue ahí. */
	static void retirar(ServerLevel nivel, BlockPos p) {
		if (nivel.getBlockState(p).is(bloque)) {
			nivel.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	private static boolean planta(BlockState b) {
		return b.getBlock() instanceof VegetationBlock;
	}

	private Material material(int fase, int x, int y, int z) {
		// Distancia al centro por cada lado: 1, 2, 3…
		int a = x < 0 ? -x : x + 1, b = z < 0 ? -z : z + 1;
		if (y < PEDESTAL && Math.max(a, b) <= (y == 0 ? 3 : 2)) {
			return fase == 0 || fase == 1 && y == 2 ? null : fase == 1 ? Material.PIEDRA : Material.MARMOL;
		}
		// La escultura: en la tercera fase llega a la mitad y hasta la última es de yeso.
		int n = y - this.desde;
		if (fase < 3 || n < 0 || n >= this.bloques.size() || fase == 3 && y > 6) {
			return null;
		}
		char letra = this.bloques.get(n).getAsJsonArray().get((this.frente < 0 ? z : -1 - z) + MITAD).getAsString().charAt((this.frente < 0 ? x : -1 - x) + MITAD);
		return letra == '.' ? null : fase < Monumento.FASES ? Material.YESO : Material.de(letra);
	}

	/** Si es uno de los bloques que hacen macizo un modelo. */
	static boolean maciza(BlockState b) {
		return b.is(bloque);
	}

	/** El bloque normal que ve en su lugar quien no tiene los gráficos. */
	static String normal(BlockState b) {
		return b.getValue(Macizo.MATERIAL).normal;
	}

	private enum Material implements StringRepresentable {
		PIEDRA("stone_bricks"), MARMOL("quartz_block"), YESO("white_concrete"), ORO("gold_block"), LUZ("light_blue_concrete"),
		ROJO("red_concrete"), GRANATE("red_nether_bricks"), CREMA("white_terracotta"), TABLAS("spruce_planks"), VERDE("dark_prismarine"), HIERRO("andesite"), BROTE("moss_block"),
		NEGRO("black_concrete"), NARANJA("orange_concrete"), AMARILLO("yellow_concrete"),
		// Los de Esculpidas, que se ponen desde el dibujo de la ciudad.
		AZUL("blue_concrete"), CRISTAL("light_blue_stained_glass");

		final String normal;

		Material(String normal) {
			this.normal = normal;
		}

		/** La letra con la que está en obras.json: la primera de su nombre. Si dos empiezan igual, vale el de antes. */
		static Material de(char letra) {
			for (Material m : values()) {
				if (Character.toLowerCase(m.name().charAt(0)) == letra) {
					return m;
				}
			}
			return ORO;
		}

		@Override
		public String getSerializedName() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	private static final class Macizo extends Block implements PolymerBlock {
		static final EnumProperty<Material> MATERIAL = EnumProperty.create("material", Material.class);

		Macizo(Properties p) {
			super(p);
			this.registerDefaultState(this.defaultBlockState().setValue(MATERIAL, Material.PIEDRA));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			b.add(MATERIAL);
		}

		@Override
		public BlockState getPolymerBlockState(BlockState estado, PacketContext quien) {
			return Blocks.BARRIER.defaultBlockState();
		}
	}
}
