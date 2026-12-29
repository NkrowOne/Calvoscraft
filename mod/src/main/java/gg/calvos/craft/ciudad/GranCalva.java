package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Monumento;
import gg.calvos.craft.juego.Recompensas;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La obra de la ciudad, tal como se ve: un modelo por fase (herramientas/generar_monumento.py), la placa con los nombres y el cartel de lo que falta.
 * Debajo hay bloques propios para que no se atraviese: con los gráficos del servidor son invisibles y, sin ellos, forman una estatua sencilla.
 * El lugar está en monumento.json. Va aparte del dibujo de la ciudad porque cambia según lo que aportan los jugadores (ver Monumento).
 */
public final class GranCalva {
	public static final String ETIQUETA = "calvoscraft_monumento";
	private static final JsonObject SITIO = Boceto.json("monumento.json");
	private static final int X = SITIO.get("x").getAsInt(), Y = SITIO.get("y").getAsInt(), Z = SITIO.get("z").getAsInt();
	/** 1 si la estatua mira al sur, hacia el paseo del Gran Cerezo, y -1 si mira al norte, que es como está dibujada. */
	private static final int FRENTE = SITIO.get("sur").getAsBoolean() ? 1 : -1;
	/** Lo que se amplía el modelo, y a qué altura queda su centro. Son medidas de herramientas/generar_monumento.py. */
	private static final float ESCALA = 4, CENTRO = 6, PLACA = 1.9F, LETRA = 0.9F;
	private static final int MITAD = 6, ALTO = 13;
	/** La escultura en bloques, de abajo arriba desde el pedestal: una letra por bloque, por filas de z. */
	private static final JsonArray BLOQUES = SITIO.getAsJsonArray("bloques");
	private static final int FONDO = 0xD01E1A2C;
	private static final Brightness TARDE = new Brightness(11, 15), PLENA = new Brightness(15, 15);

	/** Lo alto que está la calva, donde se pone de pie quien más ha aportado, y las peanas de los cuatro siguientes: lo que se apartan del centro y lo que se adelantan. */
	private static final double CALVA = 11.75, TAMANO_PRIMERO = 1.7, TAMANO = 1.1;
	private static final double[][] PEANAS = {{-7.5, 4.5}, {7.5, 4.5}, {-7.5, -1.5}, {7.5, -1.5}};

	private static Block bloque;
	private static Adorno.Figura figura;
	private static Display.TextDisplay placa, cartel;

	private GranCalva() {
	}

	public static void registrar() {
		ResourceKey<Block> clave = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "obra"));
		bloque = Registry.register(BuiltInRegistries.BLOCK, clave, new Macizo(BlockBehaviour.Properties.of().setId(clave).noOcclusion().noLootTable().strength(-1, 3600000)));
	}

	static void preparar(ServerLevel nivel) {
		Vida.poner(X, Y + CENTRO, Z, () -> {
			colocar(nivel, Monumento.fase());
			figura = new Adorno.Figura(nivel, modelo(), Adorno::conGraficos);
			figura.setTransformation(Adorno.forma(0, 0, 0, new Quaternionf().rotateY(FRENTE < 0 ? (float) Math.PI : 0), ESCALA));
			figura.setBrightnessOverride(TARDE);
			figura.setViewRange(3);
			return figura;
		});
		Vida.poner(X, Y + PLACA, Z + 2.52 * FRENTE, () -> {
			placa = letras(nivel, nombres(), 1, false);
			centrar();
			return placa;
		});
		Vida.poner(X, Y + 2.9, Z + 6.4 * FRENTE, () -> cartel = letras(nivel, avance(), 1.05F, true));
		Vida.poner(X, Y, Z, () -> new Adorno.Zona(nivel, 7, 3.4F, ETIQUETA));
		primeros(nivel);
	}

	// --- Los cinco primeros --------------------------------------------------------------------------------

	/** Cuando la obra está terminada: el primero, de pie sobre la calva, y los demás en sus peanas. */
	private static void primeros(ServerLevel nivel) {
		List<Recompensas.Primero> l = Recompensas.primeros();
		for (int i = 0; i < l.size(); i++) {
			Recompensas.Primero quien = l.get(i);
			if (i == 0) {
				figura(nivel, quien, 1, X, Y + CALVA, Z, TAMANO_PRIMERO);
				continue;
			}
			double x = X + PEANAS[i - 1][0], z = Z + PEANAS[i - 1][1] * FRENTE;
			Vida.poner(x, Y + 0.5, z, () -> {
				Adorno.Figura peana = new Adorno.Figura(nivel, "obra/pedestal", Adorno::conGraficos);
				peana.setBrightnessOverride(TARDE);
				return peana;
			});
			figura(nivel, quien, i + 1, x, Y + 1.02, z, TAMANO);
		}
	}

	private static void figura(ServerLevel nivel, Recompensas.Primero quien, int puesto, double x, double y, double z, double tamano) {
		ItemStack laurel = new ItemStack(Items.PAPER);
		laurel.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "obra/laurel"));
		for (boolean graficos : new boolean[] {true, false}) {
			Vida.poner(x, y, z, () -> {
				Adorno.Muneco m = new Adorno.Muneco(nivel, null, ETIQUETA, quien.aspecto(), j -> Adorno.conGraficos(j) == graficos);
				m.getAttribute(Attributes.SCALE).setBaseValue(tamano);
				m.setItemSlot(EquipmentSlot.HEAD, graficos ? laurel : new ItemStack(Items.GOLDEN_HELMET));
				m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SHOVEL));
				m.mirar(FRENTE < 0 ? 180 : 0);
				return m;
			});
		}
		Vida.poner(x, y + 2.3 * tamano, z, () -> {
			Display.TextDisplay t = letras(nivel, Texto.de(" &6&l" + puesto + ".º &f" + quien.nombre() + " "), puesto == 1 ? 2.2F : 0.9F, true);
			t.setBackgroundColor(FONDO);
			return t;
		});
	}

	private static String modelo() {
		return "monumento/fase" + Monumento.fase();
	}

	private static Display.TextDisplay letras(ServerLevel nivel, Component texto, float tamano, boolean gira) {
		Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel);
		t.setText(texto);
		t.setLineWidth(1000);
		t.setBackgroundColor(gira ? fondo() : 0);
		t.setFlags(Display.TextDisplay.FLAG_SHADOW);
		t.setBrightnessOverride(PLENA);
		t.setTransformation(new Transformation(null, null, new Vector3f(tamano), null));
		t.setViewRange(gira ? 0.9F : 0.5F);
		if (gira) {
			t.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		} else {
			t.setYRot(FRENTE < 0 ? 180 : 0);
		}
		return t;
	}

	/** La placa del pedestal, que existe desde la segunda fase: quienes más han aportado. */
	private static Component nombres() {
		if (Monumento.fase() < 2) {
			return Component.empty();
		}
		List<String> l = new ArrayList<>(Monumento.mecenas(5));
		String todos = l.isEmpty() ? "&fAquí aparecerán los nombres\n&fde quienes más aporten" : "&f" + String.join("\n&f", l);
		return Texto.de("&6&lLA GRAN CALVA\n" + todos);
	}

	/** Los nombres, en el centro de la placa aunque sean pocos: el texto crece hacia arriba desde su sitio. */
	private static void centrar() {
		float alto = 0.25F * LETRA * (1 + Math.max(2, Monumento.mecenas(5).size()));
		placa.setTransformation(new Transformation(new Vector3f(0, -alto / 2, 0), null, new Vector3f(LETRA), null));
	}

	/** El cartel desaparece al terminar la obra: para entonces ya está todo en la placa. */
	private static int fondo() {
		return Monumento.terminada() ? 0 : FONDO;
	}

	private static Component avance() {
		return Monumento.terminada() ? Component.empty() : Texto.de(" &6&lLa Gran Calva \n" + (" &fFase " + (Monumento.fase() + 1) + " de " + Monumento.FASES + " · &e" + Monumento.lleva() + " de " + Monumento.meta() + " monedas \n &7Clic derecho en la obra para aportar "));
	}

	/** Pone al día lo que se ve. @param estreno si acaba de completarse una fase */
	public static void actualizar(ServerLevel nivel, boolean estreno) {
		if (viva(placa)) {
			placa.setText(nombres());
			centrar();
		}
		if (viva(cartel)) {
			cartel.setText(avance());
			cartel.setBackgroundColor(fondo());
		}
		if (!estreno || !viva(figura)) {
			return;
		}
		colocar(nivel, Monumento.fase());
		figura.modelo(modelo());
		primeros(nivel);
		for (int i = 0; i < 6; i++) {
			double a = i * Math.TAU / 6;
			nivel.sendParticles(ParticleTypes.FIREWORK, X + 5 * Math.cos(a), Y + 5 + i, Z + 5 * Math.sin(a), 60, 0.2, 0.2, 0.2, 0.2);
		}
		nivel.sendParticles(ParticleTypes.POOF, X, Y + 5, Z, 120, 2.6, 3.4, 2.6, 0.04);
		nivel.playSound(null, BlockPos.containing(X, Y + 4, Z), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.BLOCKS, 2, 1);
		nivel.playSound(null, BlockPos.containing(X, Y + 4, Z), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1, 0.9F);
	}

	private static boolean viva(Entity e) {
		return e != null && !e.isRemoved();
	}

	// --- Los bloques -------------------------------------------------------------------------------------

	/** Solo ocupa aire, hierba y luces, y quita las plantas que asomarían por el suelo de la obra: si el dibujo de la ciudad puso otra cosa ahí, se respeta. */
	private static void colocar(ServerLevel nivel, int fase) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int y = 0; y < ALTO; y++) {
			for (int x = -MITAD; x < MITAD; x++) {
				for (int z = -MITAD; z < MITAD; z++) {
					Material m = material(fase, x, y, z);
					BlockState hay = nivel.getBlockState(p.set(X + x, Y + y, Z + z));
					BlockState toca = m == null ? Blocks.AIR.defaultBlockState() : bloque.defaultBlockState().setValue(Macizo.MATERIAL, m);
					if (hay != toca && (hay.is(bloque) || m != null && hay.canBeReplaced() || y < 2 && planta(hay))) {
						nivel.setBlock(p, toca, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					}
				}
			}
		}
		asentar(nivel);
	}

	/** Lo que se pisa de las peanas de los cuatro que siguen al primero. */
	private static void asentar(ServerLevel nivel) {
		int cuantas = Recompensas.primeros().size() - 1;
		for (int i = 0; i < cuantas; i++) {
			BlockPos p = BlockPos.containing(X + PEANAS[i][0], Y, Z + PEANAS[i][1] * FRENTE);
			BlockState hay = nivel.getBlockState(p);
			if (hay.canBeReplaced() || planta(hay)) {
				nivel.setBlock(p, bloque.defaultBlockState().setValue(Macizo.MATERIAL, Material.MARMOL), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	private static boolean planta(BlockState b) {
		return b.getBlock() instanceof VegetationBlock;
	}

	private static Material material(int fase, int x, int y, int z) {
		// Distancia al centro por cada lado: 1, 2, 3…
		int a = x < 0 ? -x : x + 1, b = z < 0 ? -z : z + 1;
		if (y < 3) {
			boolean dentro = a <= (y == 0 ? 3 : 2) && b <= (y == 0 ? 3 : 2);
			return !dentro || fase == 0 || fase == 1 && y == 2 ? null : fase == 1 ? Material.PIEDRA : Material.MARMOL;
		}
		// La escultura: en la tercera fase llega a la cintura y hasta la última es de yeso.
		if (fase < 3 || y - 3 >= BLOQUES.size() || fase == 3 && y > 6) {
			return null;
		}
		char letra = BLOQUES.get(y - 3).getAsJsonArray().get((FRENTE < 0 ? z : -1 - z) + MITAD).getAsString().charAt((FRENTE < 0 ? x : -1 - x) + MITAD);
		return letra == '.' ? null : fase < Monumento.FASES ? Material.YESO : Material.de(letra);
	}

	/** El bloque normal que ve en su lugar quien no tiene los gráficos. */
	static String normal(BlockState b) {
		return b.getValue(Macizo.MATERIAL).normal;
	}

	private enum Material implements StringRepresentable {
		PIEDRA("stone_bricks"), MARMOL("quartz_block"), YESO("white_concrete"), ORO("gold_block"), LUZ("light_blue_concrete");

		final String normal;

		Material(String normal) {
			this.normal = normal;
		}

		/** La letra con la que está en monumento.json: la primera de su nombre. */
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
