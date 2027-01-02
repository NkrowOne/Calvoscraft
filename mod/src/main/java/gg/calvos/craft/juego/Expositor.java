package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.math.Axis;
import com.mojang.math.Transformation;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.virtualentity.api.BlockWithElementHolder;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.InteractionElement;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.TextDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.FigurasBedrock;
import gg.calvos.craft.ciudad.Globo;
import gg.calvos.craft.ciudad.ObraBedrock;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.TumbaBedrock;
import gg.calvos.craft.ciudad.Vida;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Brightness;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que cada uno expone en sus parcelas: sus armas, sus instrumentos, sus juguetes, sus gorros y sus mochilas vacías.
 * Mientras está expuesto, el objeto lo guarda la cuenta de su dueño y el mundo solo lo enseña: nadie puede llevárselo. Cuenta como si lo llevara encima (ver {@link Propio#encima}), así que las tiendas dicen dónde está en vez de dar otro.
 * También están aquí las copias de adorno que se colocan en modo creativo ({@link Muestrario}): van en la misma cuenta con claves que empiezan por «m», y al retirarlas desaparecen.
 * Si falta el bloque o la parcela deja de ser suya, vuelve a su baúl en cuanto está conectado.
 */
public final class Expositor extends Block implements PolymerBlock, BlockWithElementHolder {
	private static final EnumProperty<Soporte> SOPORTE = EnumProperty.create("soporte", Soporte.class);
	private static final EnumProperty<Direction> MIRA = BlockStateProperties.HORIZONTAL_FACING;
	private static final BooleanProperty ARRIBA = BooleanProperty.create("arriba");
	private static final Brightness LUZ = new Brightness(15, 15);
	private static final int CADA = 2, REBOTE = 5, RECORDAR = 30, PLAZO = 120 * 20, REPASO = 100, SENAL = 15 * 20;
	private static final int CALLADO = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** Los que caben en cada parcela. Cada uno son varias figuras que el juego dibuja siempre. */
	static final int CABEN = 20;
	/** Y las copias de adorno, que llevan menos figuras. */
	private static final int COPIAS = 40;
	private static final String COPIA = "m";
	static final String TITULO = "Exponer objetos";
	private static final int GRABADO = 0x24170B;
	/** Lo que mide la letra de las chapas comparada con la del juego. */
	private static final float LETRA = 0.84F;

	private static Expositor bloque;

	/** Sobre qué se expone. Los nombres están escritos en el mundo: no cambiarlos. Las medidas, en píxeles, son las de herramientas/esculpir_expositor.py. */
	enum Soporte implements StringRepresentable {
		PEANA("Peana", "Sobre una peana de piedra", "en una peana"), VITRINA("Vitrina", "En una urna de cristal iluminada", "en una vitrina"),
		PARED("Marco de pared", "Enmarcado, con su propia luz", "en la pared"), SUELO("Sin soporte", "En el suelo y a mayor tamaño", "en el suelo");

		final String nombre, nota, donde;

		Soporte(String nombre, String nota, String donde) {
			this.nombre = nombre;
			this.nota = nota;
			this.donde = donde;
		}

		static Soporte de(String clave) {
			for (Soporte s : values()) {
				if (s.getSerializedName().equals(clave)) {
					return s;
				}
			}
			return PEANA;
		}

		/** Se apoya en el suelo y ocupa dos bloques de alto. De los marcos, solo los de lo alargado (ver Pose.alta). */
		boolean dePie() {
			return this != PARED;
		}

		@Override
		public String getSerializedName() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	/** Un objeto expuesto, en la cuenta de su dueño. Sin sitio, está esperando a que se le devuelva. */
	static final class Expuesto {
		JsonElement objeto;
		Parcelas.Sitio sitio;
		String soporte;
		private transient ItemStack visto;

		/** Vacío si es de un mod que ya no está. */
		ItemStack visto() {
			if (this.visto == null) {
				this.visto = this.objeto == null ? ItemStack.EMPTY : ItemStack.CODEC.parse(Puestos.formato(), this.objeto).result().orElse(ItemStack.EMPTY);
			}
			return this.visto;
		}

		BlockPos pos() {
			return this.sitio == null ? null : new BlockPos(this.sitio.x(), this.sitio.y(), this.sitio.z());
		}

		int parcela() {
			return this.sitio == null ? 0 : Plano.zona(this.sitio.x(), this.sitio.z());
		}

		Soporte soporte() {
			return Soporte.de(this.soporte);
		}

		/** «en tu parcela 12, en una vitrina». */
		String donde() {
			return this.sitio == null ? "de camino a tu baúl" : "en tu parcela " + this.parcela() + ", " + this.soporte().donde;
		}
	}

	/** De quién es lo que hay en un sitio. */
	private record Suyo(UUID dueno, String clave, Expuesto que) {
	}

	/** Quien está eligiendo el sitio: lo ve donde está mirando. */
	private static final class Eligiendo {
		final UUID de;
		final String clave;
		final Soporte soporte;
		final ItemStack objeto;
		final int hasta;
		final List<Entity> muestras = new ArrayList<>();
		private BlockPos en;
		private Direction mira;

		Eligiendo(UUID de, String clave, Soporte soporte, ItemStack objeto, int hasta) {
			this.de = de;
			this.clave = clave;
			this.soporte = soporte;
			this.objeto = objeto;
			this.hasta = hasta;
		}

		/** Si ocupa dos bloques de alto. */
		boolean doble() {
			return Expositor.doble(this.soporte, this.objeto);
		}

		void quitar() {
			this.muestras.forEach(Entity::discard);
			this.muestras.clear();
			this.en = null;
		}
	}

	/** Si ocupa dos bloques de alto. */
	private static boolean doble(Soporte s, ItemStack objeto) {
		return s.dePie() || Pose.de(objeto, s).alta;
	}

	private record Senal(List<Entity> muestras, int hasta) {
	}

	private static final Map<UUID, Eligiendo> ELIGIENDO = new HashMap<>();
	/** Los que brillan un momento para quien ha ido a verlos. */
	private static final Map<UUID, Senal> SENALES = new HashMap<>();
	/** A quién se le ha explicado ya cómo se cambian y se retiran las copias, y cuándo ha golpeado una cada uno: el mismo clic llega por dos caminos. */
	private static final Set<UUID> CONTADO = new HashSet<>();
	private static final Map<UUID, Integer> GOLPES = new HashMap<>();

	private Expositor(Properties p) {
		super(p);
		this.registerDefaultState(this.defaultBlockState().setValue(MIRA, Direction.NORTH).setValue(ARRIBA, false).setValue(SOPORTE, Soporte.PEANA));
	}

	public static void registrar() {
		ResourceKey<Block> clave = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "expositor"));
		bloque = Registry.register(BuiltInRegistries.BLOCK, clave, new Expositor(BlockBehaviour.Properties.of().setId(clave).noOcclusion().noLootTable().strength(-1, 3600000)));
	}

	// --- El bloque ----------------------------------------------------------------------------------------

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(MIRA, ARRIBA, SOPORTE);
	}

	/** El de la pared no estorba: se pasa por delante. */
	@Override
	protected VoxelShape getCollisionShape(BlockState b, BlockGetter nivel, BlockPos p, CollisionContext quien) {
		return b.getValue(SOPORTE).dePie() ? Shapes.block() : Shapes.empty();
	}

	@Override
	protected VoxelShape getShape(BlockState b, BlockGetter nivel, BlockPos p, CollisionContext quien) {
		if (b.getValue(SOPORTE).dePie()) {
			return Shapes.block();
		}
		return switch (b.getValue(MIRA)) {
			case NORTH -> Block.box(0, 0, 13, 16, 16, 16);
			case SOUTH -> Block.box(0, 0, 0, 16, 16, 3);
			case WEST -> Block.box(13, 0, 0, 16, 16, 16);
			default -> Block.box(0, 0, 0, 3, 16, 16);
		};
	}

	@Override
	public BlockState getPolymerBlockState(BlockState b, PacketContext quien) {
		return (b.getValue(SOPORTE).dePie() ? Blocks.BARRIER : Blocks.AIR).defaultBlockState();
	}

	public static boolean es(BlockState b) {
		return b.is(bloque);
	}

	/** El bloque normal que ve quien juega en Java sin los gráficos: el objeto se le enseña encima, como si estuviera suelto. En Bedrock se dibujan el soporte y el objeto (ver ObraBedrock). */
	public static String normal(BlockState b) {
		return switch (b.getValue(SOPORTE)) {
			case PEANA -> b.getValue(ARRIBA) ? "barrier" : "smooth_sandstone";
			case VITRINA -> b.getValue(ARRIBA) ? "glass" : "smooth_sandstone";
			case PARED -> "dark_oak_trapdoor[half=bottom,open=true,facing=" + b.getValue(MIRA).getSerializedName() + "]";
			case SUELO -> "barrier";
		};
	}

	/** Lo que se ve de un expositor. Al contrario que los demás muebles, también lo recibe quien no tiene los gráficos (ver ElementHolderMixin). */
	public static final class Vista extends ElementHolder {
		private Vista(ItemStack objeto, Soporte s, Direction mira, String nombre, boolean alPulsar) {
			Predicate<ServerPlayer> dibujado = j -> PaqueteRecursos.tiene(j) && !Bedrock.es(j);
			Pose p = Pose.de(objeto, s);
			// Desde el centro del bloque: el suelo o, en la pared, el centro del marco.
			double alto = s.dePie() ? -0.5 : p.alta ? 0.5 : 0;
			for (String modelo : piezas(s, p)) {
				ItemDisplayElement e = new ItemDisplayElement(modelo(modelo));
				e.setLeftRotation(new Quaternionf().rotationY((float) Math.toRadians(giro(mira))));
				e.setBrightness(LUZ);
				e.setOffset(new Vec3(0, s.dePie() ? 0.5 : alto, 0));
				e.setVisibilityPredicate(dibujado);
				this.addElement(e);
			}
			if (p.pie != null) {
				ItemDisplayElement e = new ItemDisplayElement(modelo("pie"));
				e.setTranslation(rumbo(mira).transform(new Vector3f(p.pie)));
				e.setBrightness(LUZ);
				e.setOffset(new Vec3(0, alto, 0));
				e.setVisibilityPredicate(dibujado);
				this.addElement(e);
			}
			ItemDisplayElement e = new ItemDisplayElement(objeto);
			e.setTransformation(p.en(mira));
			e.setItemDisplayContext(p.contexto);
			e.setBrightness(LUZ);
			e.setOffset(new Vec3(0, alto, 0));
			if (s.dePie()) {
				e.setShadowRadius(s == Soporte.PEANA ? 0.5F : s == Soporte.VITRINA ? 0.65F : 0.8F);
				e.setShadowStrength(0.9F);
			}
			e.setVisibilityPredicate(dibujado);
			this.addElement(e);
			for (String modelo : piezas(s, p)) {
				this.addElement(ObraBedrock.de("expositor/" + modelo, mira, new Vec3(0, s.dePie() ? 0.5 : alto, 0)));
			}
			if (p.pie != null) {
				this.addElement(ObraBedrock.de("expositor/pie", mira, new Vec3(rumbo(mira).transform(new Vector3f(p.pie))).add(0, alto, 0)));
			}
			String dibujo = dibujo(objeto);
			VirtualElement deBedrock = dibujo == null ? null : ObraBedrock.objeto(dibujo, mira, new Vec3(rumbo(mira).transform(new Vector3f(p.lugar))).add(0, alto, 0), p.invertido(), p.escala);
			this.addElement(deBedrock != null ? deBedrock : suelto(objeto, s, mira, alto, Bedrock::es));
			this.addElement(suelto(corriente(objeto), s, mira, alto, j -> !Bedrock.es(j) && !PaqueteRecursos.tiene(j)));
			if (s != Soporte.SUELO) {
				this.addElement(placa(nombre, s, p.alta, mira, alto, dibujado));
			}
			if (alPulsar) {
				// El bloque de la pared no se ve ni se toca: recoge los clics una zona delante de ella.
				InteractionElement zona = new InteractionElement(new VirtualElement.InteractionHandler() {
					@Override
					public void interact(ServerPlayer j, InteractionHand mano, Vec3 donde, boolean agachado) {
						if (mano == InteractionHand.MAIN_HAND && Sesion.iniciada(j) && !ELIGIENDO.containsKey(j.getUUID())) {
							tocar(j, BlockPos.containing(Vista.this.getPos()));
						}
					}

					@Override
					public void attack(ServerPlayer j) {
						if (Sesion.iniciada(j) && !cancelar(j)) {
							golpear(j, BlockPos.containing(Vista.this.getPos()));
						}
					}
				});
				zona.setSize(0.9F, p.alta ? 1.96F : 0.96F);
				zona.setResponse(true);
				zona.setOffset(new Vec3(mira.getStepX() * -0.75, -0.48, mira.getStepZ() * -0.75));
				zona.setVisibilityPredicate(dibujado);
				this.addElement(zona);
			}
		}

		private static VirtualElement suelto(ItemStack i, Soporte s, Direction mira, double centro, Predicate<ServerPlayer> quienes) {
			double alto = s == Soporte.PARED ? centro - 0.2 : s == Soporte.SUELO ? -0.5 : 0.52, fuera = s == Soporte.PARED ? -0.12 : 0;
			TumbaBedrock.Objeto o = new TumbaBedrock.Objeto(i, quienes);
			o.setOffset(new Vec3(mira.getStepX() * fuera, alto, mira.getStepZ() * fuera));
			return o;
		}

		/** El nombre, grabado en la chapa. Los sitios, los de esculpir_expositor.py. */
		private static VirtualElement placa(String nombre, Soporte s, boolean alta, Direction mira, double centro, Predicate<ServerPlayer> quienes) {
			float ancho = s == Soporte.PEANA ? 8.3F : s == Soporte.VITRINA ? 9.8F : 8.6F, escala = Math.min(0.4F, ancho / 16 / (Math.max(1, Globo.medir(nombre)) * LETRA * 0.025F));
			double alto = (s == Soporte.PEANA ? 12.6 : s == Soporte.VITRINA ? 4.75 : alta ? -12.5 : -5) / 16 - 0.125 * escala, fuera = (s == Soporte.PEANA ? 5.14 : s == Soporte.VITRINA ? 7.14 : -6.64) / 16;
			TextDisplayElement t = new TextDisplayElement(Component.literal(nombre).withStyle(Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "chat_nombre"))).withColor(GRABADO)));
			t.setLineWidth(1000);
			t.setBackground(0);
			t.setBrightness(LUZ);
			t.setViewRange(0.25F);
			t.setScale(new Vector3f(escala));
			t.setYaw(mira.toYRot());
			t.setOffset(new Vec3(mira.getStepX() * fuera, centro + alto, mira.getStepZ() * fuera));
			t.setVisibilityPredicate(quienes);
			return t;
		}
	}

	/** El modelo de lo que es nuestro, o null si es un objeto de Minecraft. */
	private static String dibujo(ItemStack i) {
		Identifier modelo = Mochila.es(i) ? Identifier.fromNamespaceAndPath(CalvosCraft.ID, Mochila.aspecto(i).modelo()) : i.get(DataComponents.ITEM_MODEL);
		return modelo != null && modelo.getNamespace().equals(CalvosCraft.ID) ? modelo.getPath() : null;
	}

	private static List<String> piezas(Soporte s, Pose p) {
		return switch (s) {
			case PARED -> List.of(p.alta ? "pared_alta" : "pared");
			case VITRINA -> List.of("vitrina", "vitrina_cristal");
			case SUELO -> List.of();
			default -> List.of(s.getSerializedName());
		};
	}

	private static ItemStack modelo(String cual) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "expositor/" + cual));
		return i;
	}

	/** Sin nuestros gráficos, el objeto del juego que más se le parece. */
	private static ItemStack corriente(ItemStack i) {
		Feria.Objeto o = Feria.de(i);
		Item base = Muestrario.es(i) ? Muestrario.corriente(i) : !i.is(Items.PAPER) ? i.getItem() : o == null ? Mochila.es(i) ? Items.BUNDLE : Items.LEATHER_HELMET : o.clase() == Feria.Clase.INSTRUMENTO ? Items.NOTE_BLOCK : Items.FIREWORK_ROCKET;
		return new ItemStack(base);
	}

	/** El juego da media vuelta a los modelos flotantes: sin girar, mira al sur. */
	private static float giro(Direction mira) {
		return -mira.toYRot();
	}

	private static Quaternionf rumbo(Direction mira) {
		return new Quaternionf().rotationY((float) Math.toRadians(giro(mira)));
	}

	@Override
	public ElementHolder createElementHolder(ServerLevel nivel, BlockPos pos, BlockState b) {
		if (b.getValue(ARRIBA)) {
			return null;
		}
		Suyo s = en(pos);
		if (s == null) {
			// Quedó en el mundo tras un corte, pero su dueño ya lo tiene en otro sitio.
			MinecraftServer servidor = nivel.getServer();
			servidor.schedule(new TickTask(servidor.getTickCount(), () -> {
				if (en(pos) == null) {
					borrar(nivel, pos);
				}
			}));
			return null;
		}
		return new Vista(s.que.visto(), b.getValue(SOPORTE), b.getValue(MIRA), Formularios.sinColor(Formularios.texto(s.dueno, s.que.visto().getHoverName())), !b.getValue(SOPORTE).dePie());
	}

	// --- Cómo se coloca cada objeto -----------------------------------------------------------------------

	/** Dónde va cada objeto en cada soporte. Lo calcula esculpir_expositor.py de la forma de cada escultura y lo deja en calvoscraft/expositor.json. @param pie dónde va lo que lo sujeta, o null @param alta si en la pared ocupa dos bloques */
	private record Pose(Vector3f lugar, Quaternionf vuelta, float escala, ItemDisplayContext contexto, Vector3f pie, boolean alta) {
		private static final JsonObject TODAS;

		static {
			try (var r = new InputStreamReader(Objects.requireNonNull(Expositor.class.getResourceAsStream("/calvoscraft/expositor.json")), StandardCharsets.UTF_8)) {
				TODAS = JsonParser.parseReader(r).getAsJsonObject();
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}

		static Pose de(ItemStack i, Soporte s) {
			String modelo = dibujo(i);
			boolean nuestro = modelo != null;
			// Las espadas, con la punta hacia abajo. Un objeto de Minecraft es un dibujo plano, en diagonal.
			String cual = !nuestro ? "plano" : TODAS.has(modelo) ? modelo : "otro", punta = cual + "|punta";
			JsonObject o = TODAS.getAsJsonObject((i.is(ItemTags.SWORDS) || Muestrario.espada(i)) && TODAS.has(punta) ? punta : cual);
			JsonArray a = o.getAsJsonArray(s.getSerializedName());
			JsonArray pie = o.getAsJsonArray(s.getSerializedName() + "_pie");
			Quaternionf vuelta = new Quaternionf().rotationZ((float) Math.toRadians(a.get(3).getAsFloat() + (nuestro ? 0 : 45)));
			return new Pose(punto(a), vuelta, a.get(4).getAsFloat(), nuestro ? ItemDisplayContext.NONE : ItemDisplayContext.FIXED, pie == null ? null : punto(pie), s == Soporte.PARED && o.get("alta").getAsBoolean());
		}

		private static Vector3f punto(JsonArray a) {
			return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()).div(16);
		}

		/** Lo nuestro va derecho o boca abajo. */
		boolean invertido() {
			return Math.abs(this.vuelta.z) > 0.5F;
		}

		Transformation en(Direction mira) {
			Quaternionf rumbo = rumbo(mira);
			return new Transformation(rumbo.transform(new Vector3f(this.lugar)), new Quaternionf(rumbo).mul(this.vuelta), new Vector3f(this.escala), new Quaternionf());
		}
	}

	// --- Qué se puede exponer -----------------------------------------------------------------------------

	/** Lo que lo distingue de los demás de su dueño, o null si no se puede exponer: solo lo que tiene dueño y, de las mochilas, las vacías. */
	private static String clave(UUID id, ItemStack i) {
		if (i.isEmpty() || Prueba.es(i)) {
			return null;
		}
		if (id.equals(Personales.dueno(i))) {
			return Personales.anulada(i) || Mochila.es(i) && i.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().findAny().isPresent() ? null : "p" + Personales.numero(i);
		}
		if (Armas.suya(id, i)) {
			return "a" + Armas.puesto(i);
		}
		if (Feria.suyo(id, i)) {
			return "f" + Feria.de(i).clave();
		}
		return id.equals(Recompensas.dueno(i)) ? "g" + Integer.toHexString(i.getHoverName().getString().hashCode()) : null;
	}

	/** Lo que lleva en su inventario de supervivencia o tiene en el baúl y puede exponer. */
	private static Map<String, ItemStack> tiene(ServerPlayer j) {
		UUID id = j.getUUID();
		Map<String, ItemStack> van = new LinkedHashMap<>();
		Predicate<ItemStack> mira = i -> {
			String c = clave(id, i);
			if (c != null && !Parcelas.cuenta(id).expuestos.containsKey(c)) {
				van.putIfAbsent(c, i);
			}
			return false;
		};
		Obra.lleva(j).values().forEach(mira::test);
		Baul.hay(j, mira);
		return van;
	}

	/** Lo saca de donde lo tenga. */
	private static ItemStack sacar(ServerPlayer j, String clave) {
		Predicate<ItemStack> es = i -> clave.equals(clave(j.getUUID(), i));
		if (Obra.activa(j)) {
			Obra.Estado e = Obra.guardado(j);
			ItemStackWithSlot cual = e.objetos().stream().filter(x -> es.test(x.stack())).findFirst().orElse(null);
			if (cual != null) {
				List<ItemStackWithSlot> quedan = new ArrayList<>(e.objetos());
				quedan.remove(cual);
				if (cual.stack().getCount() > 1) {
					quedan.add(new ItemStackWithSlot(cual.slot(), cual.stack().copyWithCount(cual.stack().getCount() - 1)));
				}
				Obra.guardar(j, e.con(List.copyOf(quedan)));
				return cual.stack().copyWithCount(1);
			}
		} else {
			Inventory lleva = j.getInventory();
			for (int n = 0; n < lleva.getContainerSize(); n++) {
				if (es.test(lleva.getItem(n))) {
					return lleva.removeItem(n, 1);
				}
			}
		}
		return Baul.sacar(j, es);
	}

	// --- Dónde está cada uno ------------------------------------------------------------------------------

	private static ServerLevel ciudad() {
		return CalvosCraft.servidor().overworld();
	}

	private static Suyo en(BlockPos p) {
		Parcelas.Sitio s = new Parcelas.Sitio(p.getX(), p.getY(), p.getZ());
		for (UUID id : Parcelas.cuentas()) {
			for (var e : Parcelas.cuenta(id).expuestos.entrySet()) {
				if (s.equals(e.getValue().sitio)) {
					return new Suyo(id, e.getKey(), e.getValue());
				}
			}
		}
		return null;
	}

	private static BlockPos base(BlockPos p, BlockState b) {
		return b.getValue(ARRIBA) ? p.below() : p;
	}

	private static long en(int parcela, UUID id) {
		return en(parcela, id, false) + en(parcela, id, true);
	}

	private static long en(int parcela, UUID id, boolean copias) {
		return Parcelas.cuenta(id).expuestos.entrySet().stream().filter(e -> copia(e.getKey()) == copias && e.getValue().parcela() == parcela).count();
	}

	private static boolean copia(String clave) {
		return clave.startsWith(COPIA);
	}

	/** El suyo que cumple eso, o null. */
	static Expuesto cual(UUID id, Predicate<ItemStack> es) {
		return Parcelas.cuenta(id).expuestos.values().stream().filter(e -> !Muestrario.es(e.visto()) && es.test(e.visto())).findFirst().orElse(null);
	}

	/** Lo que se contesta al pedir otro de algo que ya tiene. */
	static String dondeEsta(Expuesto e) {
		return e == null ? "Está en tu inventario o en tu baúl." : "Está " + e.donde() + ".";
	}

	static Expuesto cual(ServerPlayer j, Armas.Arma a) {
		return Parcelas.cuenta(j.getUUID()).expuestos.get("a" + a.clave());
	}

	static Expuesto cual(ServerPlayer j, Feria.Objeto o) {
		return Parcelas.cuenta(j.getUUID()).expuestos.get("f" + o.clave());
	}

	/** Las armas y los escudos que tiene expuestos. */
	static List<Expuesto> armas(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).expuestos.entrySet().stream().filter(e -> esArma(e.getKey(), e.getValue().visto()) && e.getValue().sitio != null).map(Map.Entry::getValue).toList();
	}

	static Stream<Expuesto> mochilas(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).expuestos.values().stream().filter(e -> e.sitio != null && Mochila.es(e.visto()));
	}

	private static boolean esArma(String clave, ItemStack i) {
		return clave.startsWith("a") || clave.startsWith("p") && !i.isEmpty() && !Mochila.es(i);
	}

	/** El de ese número (ver Personales). */
	static Expuesto cual(ServerPlayer j, int numero) {
		return Parcelas.cuenta(j.getUUID()).expuestos.get("p" + numero);
	}

	private static void borrar(ServerLevel nivel, BlockPos pos) {
		for (BlockPos p : new BlockPos[] {pos, pos.above()}) {
			BlockState b = nivel.getBlockState(p);
			if (es(b) && base(p, b).equals(pos)) {
				nivel.setBlock(p, Blocks.AIR.defaultBlockState(), CALLADO);
			}
		}
	}

	/** Al vaciar una parcela, lo expuesto vuelve a su dueño, que ya puede ser otro que el de la parcela. */
	static void vaciar(Plano.Parcela p) {
		for (UUID id : Parcelas.cuentas()) {
			if (en(p.id(), id) > 0) {
				Parcelas.cuenta(id).expuestos.values().stream().filter(e -> e.parcela() == p.id()).toList().forEach(e -> retirar(id, e));
			}
		}
	}

	private static void retirar(UUID id, Expuesto e) {
		BlockPos pos = e.pos();
		Parcelas.cambiar(id, c -> {
			e.sitio = null;
			c.expuestos.entrySet().removeIf(x -> x.getValue() == e && copia(x.getKey()));
		});
		borrar(ciudad(), pos);
	}

	/** Lo que ya no está en su sitio, y lo que espera a que su dueño se conecte. */
	private static void repasar(MinecraftServer s) {
		for (UUID id : Parcelas.cuentas()) {
			Map<String, Expuesto> suyos = Parcelas.cuenta(id).expuestos;
			if (suyos.isEmpty()) {
				continue;
			}
			for (Expuesto e : List.copyOf(suyos.values())) {
				if (e.sitio == null) {
					continue;
				}
				Parcelas.Titulo t = Parcelas.titulo(e.parcela());
				if (t == null || !t.dueno.equals(id) || ciudad().isLoaded(e.pos()) && !es(ciudad().getBlockState(e.pos()))) {
					retirar(id, e);
				}
			}
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			if (j != null && Sesion.iniciada(j) && j.isAlive() && !Juegos.juega(j)) {
				List<String> vuelven = suyos.entrySet().stream().filter(e -> e.getValue().sitio == null && !e.getValue().visto().isEmpty()).map(Map.Entry::getKey).toList();
				if (!vuelven.isEmpty()) {
					devolver(j, vuelven);
				}
			}
		}
	}

	private static void devolver(ServerPlayer j, List<String> claves) {
		List<ItemStack> van = claves.stream().map(c -> Parcelas.cuenta(j.getUUID()).expuestos.get(c).visto().copy()).toList();
		String que = van.size() == 1 ? "Ya no tienes &e" + Toldo.nombre(j, van.getFirst()) + "&f en exposición: está" : "Ya no tienes en exposición &e" + van.size() + " objetos&f: están";
		Parcelas.cambiar(j.getUUID(), c -> claves.forEach(c.expuestos::remove));
		Baul.recibir(j, van);
		Mercado.asentar(j);
		j.sendSystemMessage(Baul.aviso(j, que));
	}


	// --- Elegir el sitio ----------------------------------------------------------------------------------

	/** Copia que solo ve quien la está colocando o buscando. */
	private static final class Muestra extends Display.ItemDisplay {
		private final UUID de;

		Muestra(ServerLevel nivel, UUID de, ItemStack que, Vec3 donde, Transformation como, ItemDisplayContext contexto) {
			super(EntityTypes.ITEM_DISPLAY, nivel);
			this.de = de;
			this.setItemStack(que);
			this.setItemTransform(contexto);
			this.setBrightnessOverride(new Brightness(15, 15));
			this.setGlowColorOverride(0x7FE09A);
			this.setGlowingTag(true);
			this.setTransformation(como);
			this.setPos(donde);
			Vida.pasajera(nivel, this);
		}

		static List<Entity> todas(ServerPlayer j, BlockPos p, ItemStack objeto, Soporte s, Direction mira) {
			List<Entity> l = new ArrayList<>();
			Pose q = Pose.de(objeto, s);
			Vec3 sitio = s.dePie() ? Vec3.atBottomCenterOf(p) : Vec3.atCenterOf(p).add(0, q.alta ? 0.5 : 0, 0);
			if (Bedrock.es(j)) {
				// El centro de cada modelo está a medio bloque de la base de su figura.
				for (String m : piezas(s, q)) {
					l.add(figura(j, "obra", FigurasBedrock.obra("expositor/" + m), mira, sitio.add(0, s.dePie() ? 0.5 : -0.5, 0)));
				}
				String dibujo = dibujo(objeto);
				if (dibujo != null && FigurasBedrock.expuesto(dibujo) >= 0) {
					l.add(figura(j, "expuesto", FigurasBedrock.expuesto(dibujo), mira, sitio.add(new Vec3(rumbo(mira).transform(new Vector3f(q.lugar)))).add(0, -0.5, 0)).con("vuelta", q.invertido() ? 180 : 0).con("escala", q.escala));
				}
				return l;
			}
			for (String m : piezas(s, q)) {
				if (!m.endsWith("_cristal")) {
					l.add(new Muestra(j.level(), j.getUUID(), modelo(m), sitio.add(0, s.dePie() ? 1 : 0, 0), new Transformation(null, rumbo(mira), null, null), ItemDisplayContext.NONE));
				}
			}
			l.add(new Muestra(j.level(), j.getUUID(), objeto.copy(), sitio, q.en(mira), q.contexto));
			return l;
		}

		private static FigurasBedrock.Ancla figura(ServerPlayer j, String tipo, int cual, Direction mira, Vec3 donde) {
			UUID id = j.getUUID();
			return new FigurasBedrock.Ancla(j.level(), tipo, x -> x.getUUID().equals(id)).con("cual", cual).con("giro", mira.toYRot()).poner(donde.x, donde.y, donde.z);
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return j.getUUID().equals(this.de) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** El que está expuesto sigue en su sitio hasta que elige otro. */
	private static void colocar(ServerPlayer j, String clave, Soporte s) {
		Expuesto e = Parcelas.cuenta(j.getUUID()).expuestos.get(clave);
		ItemStack i = e != null ? e.visto() : tiene(j).get(clave);
		if (i == null || i.isEmpty() || !puede(j)) {
			abrir(j);
			return;
		}
		Miniaturas.salir(j.getUUID());
		salir(j.getUUID());
		ELIGIENDO.put(j.getUUID(), new Eligiendo(j.getUUID(), clave, s, i.copy(), CalvosCraft.servidor().getTickCount() + PLAZO));
		if (!enLaSuya(j, j.blockPosition())) {
			Comandos.miParcela(j);
		}
	}

	public static void salir(UUID id) {
		Eligiendo e = ELIGIENDO.remove(id);
		if (e != null) {
			e.quitar();
		}
		Senal s = SENALES.remove(id);
		if (s != null) {
			s.muestras.forEach(Entity::discard);
		}
	}

	private static boolean enLaSuya(ServerPlayer j, BlockPos p) {
		if (j.level().dimension() != Level.OVERWORLD) {
			return false;
		}
		int zona = Plano.zona(p.getX(), p.getZ());
		Parcelas.Titulo t = zona > 0 ? Parcelas.titulo(zona) : null;
		return t != null && t.dueno.equals(j.getUUID()) && !Vaciado.enMarcha(zona);
	}

	/** El de abajo, si ocupa dos. Un marco alto baja un bloque cuando por encima no cabe. */
	private static BlockPos sitio(Level nivel, Eligiendo e, BlockHitResult mira) {
		BlockPos p = mira.getBlockPos();
		if (!nivel.getBlockState(p).canBeReplaced()) {
			p = p.relative(mira.getDirection());
		}
		return e.soporte == Soporte.PARED && e.doble() && !hueco(nivel, e, p.above(), mira) && hueco(nivel, e, p.below(), mira) ? p.below() : p;
	}

	/** Si está vacío, o si lo que hay es el mismo que se está moviendo. */
	private static boolean libre(Level nivel, Eligiendo e, BlockPos p) {
		BlockState b = nivel.getBlockState(p);
		Suyo s = es(b) ? en(base(p, b)) : null;
		return s == null ? b.canBeReplaced() : s.clave.equals(e.clave) && s.dueno.equals(e.de);
	}

	/** Si en ese bloque cabe un marco, o medio. De otro soporte no se cuelga nada. */
	private static boolean hueco(Level nivel, Eligiendo e, BlockPos p, BlockHitResult mira) {
		BlockPos pared = p.relative(mira.getDirection().getOpposite());
		BlockState b = nivel.getBlockState(pared);
		return libre(nivel, e, p) && !es(b) && b.isFaceSturdy(nivel, pared, mira.getDirection());
	}

	private static Direction hacia(ServerPlayer j, Soporte s, BlockHitResult mira) {
		return s == Soporte.PARED ? mira.getDirection() : j.getDirection().getOpposite();
	}

	/** Por qué no se puede colocar ahí, o null. */
	private static String pega(ServerPlayer j, Eligiendo e, BlockHitResult mira) {
		BlockPos p = sitio(j.level(), e, mira);
		if (!enLaSuya(j, p)) {
			return "&fSolo se puede colocar dentro de tu parcela";
		}
		if (e.soporte == Soporte.PARED && (mira.getDirection().getAxis().isVertical() || !hueco(j.level(), e, p, mira))) {
			return "&fMira a la pared donde quieras colgarlo";
		}
		boolean libre = !Obra.cimientos(j.level(), p) && !j.level().isOutsideBuildHeight(p.above()) && libre(j.level(), e, p);
		if (!e.doble()) {
			return libre ? null : "&fAquí no cabe. Necesita un bloque libre";
		}
		boolean arriba = e.soporte == Soporte.PARED ? hueco(j.level(), e, p.above(), mira) : libre(j.level(), e, p.above()) && j.level().getEntitiesOfClass(LivingEntity.class, new AABB(p).expandTowards(0, 1, 0)).isEmpty();
		return libre && arriba ? null : e.soporte == Soporte.PARED ? "&fAquí no cabe. Necesita dos bloques de pared, uno encima del otro" : "&fAquí no cabe. Necesita dos bloques libres de alto";
	}

	public static void tick(MinecraftServer servidor) {
		int t = servidor.getTickCount();
		if (t % REPASO == 0) {
			repasar(servidor);
		}
		if (t % CADA != 0) {
			return;
		}
		SENALES.values().removeIf(s -> {
			if (t > s.hasta) {
				s.muestras.forEach(Entity::discard);
			}
			return t > s.hasta;
		});
		for (Iterator<Map.Entry<UUID, Eligiendo>> it = ELIGIENDO.entrySet().iterator(); it.hasNext();) {
			var e = it.next();
			ServerPlayer j = servidor.getPlayerList().getPlayer(e.getKey());
			if (j == null || !j.isAlive() || !Proteccion.ciudad(j) || t > e.getValue().hasta) {
				e.getValue().quitar();
				it.remove();
				if (j != null) {
					j.sendSystemMessage(Texto.de("&fNo se ha colocado nada"), true);
				}
				continue;
			}
			String dice = mostrar(j, e.getValue());
			if (t % RECORDAR == 0) {
				j.sendSystemMessage(Texto.de(dice), true);
			}
		}
	}

	/** Lo enseña donde está mirando. @return lo que hay que decirle */
	private static String mostrar(ServerPlayer j, Eligiendo e) {
		HitResult m = j.pick(j.blockInteractionRange(), 1, false);
		if (!(m instanceof BlockHitResult mira) || m.getType() != HitResult.Type.BLOCK) {
			e.quitar();
			return !enLaSuya(j, j.blockPosition()) ? "&fEntra en tu parcela para colocarlo" : e.soporte == Soporte.PARED ? "&fMira a la pared donde quieras colgarlo" : "&fMira al suelo donde quieras colocarlo";
		}
		String pega = pega(j, e, mira);
		if (pega != null) {
			e.quitar();
			return pega;
		}
		BlockPos p = sitio(j.level(), e, mira);
		Direction hacia = hacia(j, e.soporte, mira);
		if (!p.equals(e.en) || hacia != e.mira) {
			e.quitar();
			e.muestras.addAll(Muestra.todas(j, p, e.objeto, e.soporte, hacia));
			e.en = p;
			e.mira = hacia;
		}
		return "&aClic derecho &fpara colocarlo · &aClic izquierdo &fpara cancelar";
	}

	/** @return si el clic era para uno */
	static boolean usar(ServerPlayer j, InteractionHand mano, BlockHitResult golpe) {
		if (ELIGIENDO.containsKey(j.getUUID())) {
			if (mano == InteractionHand.MAIN_HAND) {
				poner(j, golpe);
			}
			return true;
		}
		BlockState b = j.level().getBlockState(golpe.getBlockPos());
		if (!es(b) || j.isShiftKeyDown() && !j.getItemInHand(mano).isEmpty()) {
			return false;
		}
		if (mano == InteractionHand.MAIN_HAND) {
			tocar(j, golpe.getBlockPos());
		}
		return true;
	}

	/** Su dueño abre su ventana; los demás leen qué es y de quién. */
	static void tocar(ServerPlayer j, BlockPos p) {
		BlockState b = j.level().getBlockState(p);
		Suyo s = es(b) ? en(base(p, b)) : null;
		if (s == null) {
			return;
		}
		if (s.dueno.equals(j.getUUID())) {
			ver(j, s.clave);
		} else {
			j.sendSystemMessage(Texto.de("&e" + Toldo.nombre(j, s.que.visto()) + "&f, de &6" + Parcelas.nombre(s.dueno)), true);
		}
	}

	private static void poner(ServerPlayer j, BlockHitResult mira) {
		Eligiendo e = ELIGIENDO.get(j.getUUID());
		String pega = pega(j, e, mira);
		BlockPos p = sitio(j.level(), e, mira);
		int zona = Plano.zona(p.getX(), p.getZ());
		Expuesto antes = Parcelas.cuenta(j.getUUID()).expuestos.get(e.clave);
		if (pega == null && (antes == null || antes.parcela() != zona)) {
			pega = llena(j, zona, copia(e.clave));
		}
		if (pega != null) {
			j.sendSystemMessage(Texto.de(pega), true);
			return;
		}
		Direction hacia = hacia(j, e.soporte, mira);
		salir(j.getUUID());
		if (antes == null) {
			ItemStack i = puede(j) ? sacar(j, e.clave) : ItemStack.EMPTY;
			if (i.isEmpty()) {
				j.sendSystemMessage(Texto.de("&fYa no lo tienes en tu inventario ni en tu baúl"), true);
				return;
			}
			renovar(j, i);
			antes = new Expuesto();
			antes.objeto = ItemStack.CODEC.encodeStart(Puestos.formato(), i).getOrThrow();
		} else if (antes.sitio != null) {
			borrar(j.level(), antes.pos());
		}
		colocado(j, e.clave, antes, e.soporte, p, hacia);
		if (!copia(e.clave)) {
			Mercado.asentar(j);
			j.sendSystemMessage(Texto.aviso("&e" + Toldo.nombre(j, antes.visto()) + "&f está " + antes.donde() + ". Haz clic derecho en su soporte para moverlo o recogerlo."));
		}
	}

	/** Por qué no caben más en esa parcela, o null. */
	private static String llena(ServerPlayer j, int zona, boolean copias) {
		int caben = copias ? COPIAS : CABEN;
		return en(zona, j.getUUID(), copias) < caben ? null : copias ? "&fYa tienes " + caben + " copias de adorno en esta parcela" : "&fYa tienes " + caben + " objetos expuestos en esta parcela";
	}

	private static void colocado(ServerPlayer j, String clave, Expuesto este, Soporte s, BlockPos p, Direction hacia) {
		ServerLevel nivel = j.level();
		Parcelas.cambiar(j.getUUID(), c -> {
			este.sitio = new Parcelas.Sitio(p.getX(), p.getY(), p.getZ());
			este.soporte = s.getSerializedName();
			c.expuestos.put(clave, este);
		});
		BlockState b = bloque.defaultBlockState().setValue(SOPORTE, s).setValue(MIRA, hacia);
		nivel.setBlock(p, b, CALLADO);
		if (doble(s, este.visto())) {
			nivel.setBlock(p.above(), b.setValue(ARRIBA, true), CALLADO);
		}
		nivel.playSound(null, p, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1, 0.8F);
		nivel.sendParticles(ParticleTypes.WAX_ON, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 14, 0.5, 0.7, 0.5, 0);
	}

	/** Una copia de adorno, de un clic: en el suelo o en la pared, según dónde se pulse. */
	static void ponerCopia(ServerPlayer j, ItemStack i, BlockHitResult mira) {
		Soporte s = mira.getDirection().getAxis().isHorizontal() && !j.level().getBlockState(mira.getBlockPos()).canBeReplaced() ? Soporte.PARED : Soporte.SUELO;
		String clave = COPIA + java.util.stream.IntStream.iterate(1, n -> n + 1).filter(n -> !Parcelas.cuenta(j.getUUID()).expuestos.containsKey(COPIA + n)).findFirst().getAsInt();
		Eligiendo aqui = new Eligiendo(j.getUUID(), clave, s, i, 0);
		BlockPos p = sitio(j.level(), aqui, mira);
		int zona = Plano.zona(p.getX(), p.getZ());
		if (!enLaSuya(j, p)) {
			Parcelas.Titulo t = zona > 0 ? Parcelas.titulo(zona) : null;
			j.sendSystemMessage(Texto.de(t != null && !t.dueno.equals(j.getUUID()) ? "&fAquí solo puede colocar copias &6" + Parcelas.nombre(t.dueno) : "&fSolo se puede colocar dentro de tu parcela"), true);
			return;
		}
		String pega = pega(j, aqui, mira);
		if (pega == null) {
			pega = llena(j, zona, true);
		}
		if (pega != null) {
			j.sendSystemMessage(Texto.de(pega), true);
			return;
		}
		Expuesto e = new Expuesto();
		e.objeto = ItemStack.CODEC.encodeStart(Puestos.formato(), i.copyWithCount(1)).getOrThrow();
		colocado(j, clave, e, s, p, hacia(j, s, mira));
		if (CONTADO.add(j.getUUID())) {
			j.sendSystemMessage(Texto.info("&fHas colocado &e" + Toldo.nombre(j, i) + (Bedrock.es(j) ? "&f. Tócala para cambiar su soporte o su sitio, o para retirarla." : "&f. Haz &eclic derecho&f en la copia para cambiar su soporte o su sitio, o &eclic izquierdo&f para retirarla.")));
		}
	}

	/** La copia que pudiera quedar de antes deja de valer, como al recuperarlo en la tienda. */
	private static void renovar(ServerPlayer j, ItemStack i) {
		if (Personales.es(i)) {
			Personales.renovar(j, i);
		} else if (Armas.dueno(i) != null) {
			Armas.renovar(j, i);
		}
	}

	/** Clic izquierdo mientras elige el sitio. @return si lo estaba eligiendo */
	static boolean cancelar(ServerPlayer j) {
		if (!ELIGIENDO.containsKey(j.getUUID())) {
			return false;
		}
		salir(j.getUUID());
		j.sendSystemMessage(Texto.de("&fNo se ha colocado nada"), true);
		return true;
	}

	/** Un clic izquierdo, a lo que sea. Bedrock avisa por su cuenta (ver Proteccion). */
	public static void golpe(ServerPlayer j) {
		if (!Sesion.iniciada(j) || cancelar(j) || Miniaturas.cancelar(j) || Bedrock.es(j) || !(j.pick(j.blockInteractionRange(), 1, false) instanceof BlockHitResult mira)) {
			return;
		}
		if (es(j.level().getBlockState(mira.getBlockPos()))) {
			golpear(j, mira.getBlockPos());
		}
	}

	/** Clic izquierdo en uno: en modo creativo, su dueño retira la copia como si rompiera un bloque. */
	static void golpear(ServerPlayer j, BlockPos p) {
		int ahora = CalvosCraft.servidor().getTickCount();
		Integer antes = GOLPES.put(j.getUUID(), ahora);
		if (antes != null && ahora - antes < REBOTE) {
			return;
		}
		BlockState b = j.level().getBlockState(p);
		Suyo s = es(b) ? en(base(p, b)) : null;
		if (s != null && copia(s.clave) && Obra.activa(j) && s.dueno.equals(j.getUUID())) {
			recoger(j, s.clave);
		} else {
			tocar(j, p);
		}
	}

	// --- Recogerlo ----------------------------------------------------------------------------------------

	/** Lo lleva de vuelta a su dueño, esté donde esté. @return lo que se le contesta */
	static String recoger(ServerPlayer j, String clave) {
		Expuesto e = Parcelas.cuenta(j.getUUID()).expuestos.get(clave);
		if (e == null || e.visto().isEmpty() || Juegos.juega(j)) {
			return "Ahora no se puede recoger.";
		}
		BlockPos pos = e.pos();
		ItemStack i = e.visto().copy();
		String nombre = Toldo.nombre(j, i);
		Parcelas.cambiar(j.getUUID(), c -> c.expuestos.remove(clave));
		if (pos != null) {
			borrar(ciudad(), pos);
			ciudad().playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 0.9F);
		}
		if (copia(clave)) {
			j.sendSystemMessage(Texto.de("&fCopia retirada: &e" + nombre), true);
			return "Copia retirada.";
		}
		boolean aMano = !Obra.activa(j) && j.isAlive() && j.getInventory().getFreeSlot() >= 0;
		if (aMano) {
			j.getInventory().add(i);
		} else {
			Baul.recibir(j, List.of(i));
		}
		Mercado.asentar(j);
		String donde = aMano ? "en tu inventario" : "en tu baúl";
		j.sendSystemMessage(Texto.aviso("&e" + nombre + "&f está " + donde + "."));
		return "Está " + donde + ".";
	}

	static String recoger(ServerPlayer j, Expuesto e) {
		return Parcelas.cuenta(j.getUUID()).expuestos.entrySet().stream().filter(x -> x.getValue() == e).map(Map.Entry::getKey).findFirst().map(c -> recoger(j, c)).orElse("Ya lo has recogido.");
	}

	/** Lo lleva a la parcela y se lo señala. */
	private static void ir(ServerPlayer j, String clave) {
		Expuesto e = Parcelas.cuenta(j.getUUID()).expuestos.get(clave);
		if (e == null || e.sitio == null) {
			abrir(j);
			return;
		}
		salir(j.getUUID());
		Comandos.ir(j, Plano.PARCELAS.get(e.parcela() - 1));
		BlockState b = ciudad().getBlockState(e.pos());
		// En Bedrock las entidades no tienen borde de color: sería el mismo dibujo encima.
		if (es(b) && j.level() == ciudad() && !Bedrock.es(j)) {
			SENALES.put(j.getUUID(), new Senal(Muestra.todas(j, e.pos(), e.visto(), b.getValue(SOPORTE), b.getValue(MIRA)), CalvosCraft.servidor().getTickCount() + SENAL));
		}
	}

	// --- Las ventanas -------------------------------------------------------------------------------------

	private static boolean puede(ServerPlayer j) {
		if (!Parcelas.de(j.getUUID()).isEmpty() && !Juegos.juega(j)) {
			return true;
		}
		j.sendSystemMessage(Texto.aviso("&fPara exponer tus objetos necesitas una parcela. ").append(Texto.boton("&e[Ver parcelas libres]", "/parcela libres", "&7La primera es gratis")));
		return false;
	}

	private static String icono(ServerPlayer j, ItemStack i) {
		if (Mochila.es(i) && Formularios.usa(j)) {
			return Mochila.enBedrock(i).toString(); // Allí, cada color tiene su propio dibujo.
		}
		Identifier m = i.get(DataComponents.ITEM_MODEL);
		return m == null ? "chest" : m.getNamespace().equals("minecraft") ? m.getPath() : m.toString();
	}

	private static ActionButton boton(ServerPlayer j, ItemStack i, String nombre, String nota, String orden) {
		return Ventanas.boton(icono(j, i), "&f" + nombre, "&7" + nota, 220, Ventanas.orden(orden));
	}

	static void abrir(ServerPlayer j) {
		if (!Sesion.iniciada(j) || !puede(j)) {
			return;
		}
		Map<String, Expuesto> suyos = Parcelas.cuenta(j.getUUID()).expuestos;
		Map<String, ItemStack> tiene = tiene(j);
		List<ActionButton> botones = new ArrayList<>(), armas = new ArrayList<>(), otros = new ArrayList<>(), instrumentos = new ArrayList<>(), ya = new ArrayList<>(), copias = new ArrayList<>();
		suyos.forEach((c, e) -> {
			if (e.sitio != null && !e.visto().isEmpty()) {
				(copia(c) ? copias : ya).add(boton(j, e.visto(), Toldo.nombre(j, e.visto()), "Parcela " + e.parcela() + " · " + e.soporte().nombre, "/exponer ver " + c));
			}
		});
		tiene.forEach((c, i) -> {
			Feria.Objeto o = Feria.de(i);
			boolean instrumento = o != null && o.clase() == Feria.Clase.INSTRUMENTO, arma = esArma(c, i);
			(arma ? armas : instrumento ? instrumentos : otros).add(boton(j, i, Toldo.nombre(j, i), "Elige su soporte", "/exponer objeto " + c));
		});
		botones.addAll(Ventanas.grupo("En exposición", ya));
		botones.addAll(Ventanas.grupo("Armas y escudos", armas));
		botones.addAll(Ventanas.grupo("Instrumentos", instrumentos));
		botones.addAll(Ventanas.grupo("Otros objetos", otros));
		botones.addAll(Ventanas.grupo("Copias de adorno", copias));
		String que = tiene.isEmpty() && ya.isEmpty() ? "&fNo tienes objetos personales que exponer. Consíguelos en la Armería, en Musicalvos o en el Bazar, o registra tus armas en la Armería."
			: "&fElige un objeto y colócalo en tu parcela. Nadie más puede cogerlo y lo recoges cuando quieras.";
		if (botones.isEmpty()) {
			botones.add(Ventanas.boton("calvoscraft:arma/katana", "&fIr a la Armería", "&7Una flecha te guía hasta allí", 220, Ventanas.orden("/armeria")));
			botones.add(Ventanas.boton("calvoscraft:arma/trompeta", "&fIr a Musicalvos", "&7Una flecha te guía hasta allí", 220, Ventanas.orden("/instrumentos")));
		}
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, List.of(Ventanas.texto(que)), List.of(), botones, Ventanas.boton("Cerrar", null, 120, null), 2);
	}

	/** Uno que tiene, desde otra ventana. */
	static void exponer(ServerPlayer j, String clave) {
		if (puede(j)) {
			soportes(j, clave);
		}
	}

	/** Elegir el soporte, del que se va a colocar o del que se mueve. */
	private static void soportes(ServerPlayer j, String clave) {
		Expuesto e = Parcelas.cuenta(j.getUUID()).expuestos.get(clave);
		ItemStack i = e != null ? e.visto() : tiene(j).get(clave);
		if (i == null || i.isEmpty()) {
			abrir(j);
			return;
		}
		List<ActionButton> l = new ArrayList<>();
		for (Soporte s : Soporte.values()) {
			l.add(Ventanas.boton(s == Soporte.SUELO ? icono(j, i) : "calvoscraft:expositor/" + s.getSerializedName(), "&f" + s.nombre, "&7" + s.nota, 220, Ventanas.orden("/exponer poner " + clave + " " + s.getSerializedName())));
		}
		Ventanas.abrir(j, "&6&l" + (e == null ? "Elige un soporte" : "Cambiar de sitio"), true, DialogAction.CLOSE, List.of(Ventanas.ficha(i, "&f&l" + Toldo.nombre(j, i) + "\n&7Después, mira al lugar donde quieras colocarlo.")), List.of(), l,
			Ventanas.boton("Volver", null, 120, Ventanas.orden(e == null ? "/exponer" : "/exponer ver " + clave)), 1);
	}

	/** La de uno que ya está expuesto. */
	private static void ver(ServerPlayer j, String clave) {
		Expuesto e = Parcelas.cuenta(j.getUUID()).expuestos.get(clave);
		if (e == null || e.sitio == null) {
			abrir(j);
			return;
		}
		List<ActionButton> l = new ArrayList<>();
		if (Plano.zona(j.getBlockX(), j.getBlockZ()) != e.parcela() || j.level() != ciudad()) {
			l.add(Ventanas.principal(Ventanas.boton("ender_eye", "&fIr a verlo", "&7Brillará durante unos segundos", 220, Ventanas.orden("/exponer ir " + clave))));
		}
		l.add(Ventanas.boton("calvoscraft:expositor/peana", "&fCambiar el sitio o el soporte", "&7Sigue aquí hasta que elijas otro lugar", 220, Ventanas.orden("/exponer objeto " + clave)));
		l.add(Ventanas.boton(copia(clave) ? "barrier" : "chest", copia(clave) ? "&fRetirar la copia" : "&fRecogerlo", copia(clave) ? "&7Puedes volver a sacarla en el modo creativo" : "&7Vuelve a tu inventario o a tu baúl", 220, Ventanas.orden("/exponer recoger " + clave)));
		Ventanas.abrir(j, copia(clave) ? "&6&lCopia de adorno" : "&6&lEn exposición", true, DialogAction.CLOSE, List.of(Ventanas.ficha(e.visto(), "&f&l" + Toldo.nombre(j, e.visto()) + "\n&7Está " + e.donde() + ".")), List.of(), l,
			Ventanas.boton("Volver", null, 120, Ventanas.orden("/exponer")), 1);
	}

	private static String clave(CommandContext<CommandSourceStack> c) {
		return StringArgumentType.getString(c, "cual");
	}

	private static LiteralArgumentBuilder<CommandSourceStack> parte(String nombre, java.util.function.BiConsumer<ServerPlayer, String> hace) {
		return Commands.literal(nombre).then(Commands.argument("cual", StringArgumentType.word()).executes(c -> Comandos.desdeCasa(c, (j, x) -> hace.accept(j, clave(x)))));
	}

	static LiteralArgumentBuilder<CommandSourceStack> ordenes() {
		return Commands.literal("exponer").executes(c -> Comandos.desdeCasa(c, (j, x) -> abrir(j)))
			.then(parte("objeto", Expositor::soportes)).then(parte("ver", Expositor::ver)).then(parte("ir", Expositor::ir)).then(parte("recoger", Expositor::recoger))
			.then(Commands.literal("poner").then(Commands.argument("cual", StringArgumentType.word()).then(Commands.argument("soporte", StringArgumentType.word())
				.executes(c -> Comandos.desdeCasa(c, (j, x) -> colocar(j, clave(x), Soporte.de(StringArgumentType.getString(x, "soporte"))))))));
	}
}
