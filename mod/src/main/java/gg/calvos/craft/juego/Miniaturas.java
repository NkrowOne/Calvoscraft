package gg.calvos.craft.juego;

import com.mojang.math.Axis;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.virtualentity.api.BlockWithElementHolder;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Fiera.Especie;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Trofeos;
import gg.calvos.craft.ciudad.Vida;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.StructureBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.StructureMode;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/**
 * La miniatura de cada obra, para los tres que más han aportado, los trofeos de la noche de caza y el Trono del rey (ver {@link Botin}): cada uno los coloca donde quiera de sus parcelas. No son objetos: están en su colección, así que no se pueden perder, vender ni copiar.
 * La cuenta del jugador dice dónde está cada uno; los dos bloques del mundo solo lo enseñan. Si falta cualquiera de las dos cosas, vuelve a estar guardado.
 */
public final class Miniaturas extends Block implements PolymerBlock, BlockWithElementHolder {
	private static final EnumProperty<Figura> OBRA = EnumProperty.create("obra", Figura.class);
	private static final EnumProperty<Direction> MIRA = BlockStateProperties.HORIZONTAL_FACING;
	private static final BooleanProperty ARRIBA = BooleanProperty.create("arriba");
	private static final Brightness LUZ = new Brightness(11, 15);
	private static final int CADA = 2, RECORDAR = 30, PLAZO = 120 * 20;
	private static final int CALLADO = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private static Miniaturas bloque;

	/** Lo que se puede colocar. Los nombres están escritos en el mundo: no cambiarlos. */
	enum Figura implements StringRepresentable {
		CALVA(Monumento.CALVA), KRAKEN(Monumento.KRAKEN), DRAGON(Monumento.DRAGON), GOLEM(Monumento.GOLEM),
		ARANA(Especie.ARANA, "cobweb"), JABALI(Especie.JABALI, "piglin_head"), TORTUGA(Especie.TORTUGA, "turtle_egg"), TRONO();

		/** Una de las dos cosas, y la otra es null. El trono no es ninguna de las dos. */
		final Monumento obra;
		final Especie presa;
		/** Dónde se apunta su sitio en la cuenta, y su puesto en «Mi colección». */
		final String clave;
		private final String modelo, normal;
		/** Lo que se reduce el modelo. */
		private final float escala;

		Figura(Monumento obra) {
			this.obra = obra;
			this.presa = null;
			this.clave = obra.clave;
			this.modelo = Recompensas.modelo(obra, "miniatura");
			this.normal = obra.bloque;
			this.escala = 0.66F;
		}

		Figura(Especie presa, String normal) {
			this.obra = null;
			this.presa = presa;
			this.clave = this.modelo = "trofeo/" + presa.clave;
			this.normal = normal;
			this.escala = Trofeos.ESCALA;
		}

		/** El Trono del rey. */
		Figura() {
			this.obra = null;
			this.presa = null;
			this.clave = this.modelo = "asalto/trono";
			this.normal = "creeper_head";
			this.escala = Trono.ESCALA;
		}

		/** A qué altura del suelo queda el centro del modelo: ocupa 24 píxeles por debajo, y un bloque son 16. */
		float centro() {
			return 24 / 16F * this.escala;
		}

		/** «La miniatura», «El trofeo» o «El trono». */
		String la() {
			return this.obra != null ? "La miniatura" : this.presa != null ? "El trofeo" : "El trono";
		}

		/** Para concordar con {@link #la}. */
		String a() {
			return this.obra != null ? "a" : "o";
		}

		String guardada() {
			return this.obra != null ? "&fLa miniatura está guardada en &eMis premios" : "&f" + this.la() + " está guardado en &eMi colección";
		}

		static Figura de(Monumento m) {
			return valueOf(m.name());
		}

		static Figura de(Especie x) {
			return valueOf(x.name());
		}

		@Override
		public String getSerializedName() {
			return this.obra != null ? this.obra.clave : this.presa != null ? this.presa.clave : "trono";
		}
	}

	/** Quien está eligiendo el sitio: ve la miniatura donde está mirando. */
	private static final class Eligiendo {
		final Figura obra;
		final int hasta;
		Muestra muestra;

		Eligiendo(Figura obra, int hasta) {
			this.obra = obra;
			this.hasta = hasta;
		}

		void quitar() {
			if (this.muestra != null) {
				this.muestra.discard();
				this.muestra = null;
			}
		}
	}

	private static final Map<UUID, Eligiendo> ELIGIENDO = new HashMap<>();

	private Miniaturas(Properties p) {
		super(p);
		this.registerDefaultState(this.defaultBlockState().setValue(MIRA, Direction.NORTH).setValue(ARRIBA, false).setValue(OBRA, Figura.CALVA));
	}

	public static void registrar() {
		ResourceKey<Block> clave = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "miniatura"));
		bloque = Registry.register(BuiltInRegistries.BLOCK, clave, new Miniaturas(BlockBehaviour.Properties.of().setId(clave).noOcclusion().noLootTable().strength(-1, 3600000).isSuffocating((b, n, p) -> !sentable(b))));
	}

	// --- El bloque ----------------------------------------------------------------------------------------

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(MIRA, ARRIBA, OBRA);
	}

	/** La mitad de arriba del trono: donde queda la cabeza de quien se sienta, así que ahí no hay nada sólido. */
	private static boolean sentable(BlockState b) {
		return b.getValue(OBRA) == Figura.TRONO && b.getValue(ARRIBA);
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState b, BlockGetter nivel, BlockPos p, CollisionContext quien) {
		return sentable(b) ? Shapes.empty() : super.getCollisionShape(b, nivel, p, quien);
	}

	@Override
	public BlockState getPolymerBlockState(BlockState estado, PacketContext quien) {
		return sentable(estado) ? Blocks.STRUCTURE_VOID.defaultBlockState() : Blocks.BARRIER.defaultBlockState();
	}

	public static boolean es(BlockState b) {
		return b.is(bloque);
	}

	/** El bloque normal que ve quien juega en Java sin los gráficos. */
	public static String normal(BlockState b) {
		if (b.getValue(OBRA) == Figura.TRONO) {
			// El respaldo es la parte alta de la escalera.
			return b.getValue(ARRIBA) ? "air" : "purpur_stairs[facing=" + b.getValue(MIRA).getOpposite().getSerializedName() + "]";
		}
		return b.getValue(ARRIBA) ? b.getValue(OBRA).normal : "chiseled_quartz_block";
	}

	/** Para Bedrock, un bloque que nadie puede conseguir y que Geyser cambia por la miniatura (ver herramientas/generar_recompensas.py), o null si no es de Bedrock. */
	public static BlockState disfraz(BlockState b, PacketContext quien) {
		if (!Bedrock.es(quien)) {
			return null;
		}
		if (sentable(b)) {
			return Blocks.AIR.defaultBlockState();
		}
		if (b.getValue(ARRIBA)) {
			return Blocks.BARRIER.defaultBlockState();
		}
		Direction mira = b.getValue(MIRA);
		return switch (b.getValue(OBRA)) {
			case CALVA -> ensamblaje(mira, Direction.UP);
			case KRAKEN -> ensamblaje(Direction.UP, mira);
			case DRAGON -> ensamblaje(Direction.DOWN, mira);
			case GOLEM -> Blocks.STRUCTURE_BLOCK.defaultBlockState().setValue(StructureBlock.MODE, switch (mira) {
				case EAST -> StructureMode.LOAD;
				case SOUTH -> StructureMode.CORNER;
				case WEST -> StructureMode.DATA;
				default -> StructureMode.SAVE;
			});
			default -> Blocks.BARRIER.defaultBlockState(); // Los trofeos y el trono se ven aparte: ver Trofeos.
		};
	}

	private static BlockState ensamblaje(Direction frente, Direction arriba) {
		return Blocks.JIGSAW.defaultBlockState().setValue(JigsawBlock.ORIENTATION, FrontAndTop.fromFrontAndTop(frente, arriba));
	}

	private static ItemStack modelo(Figura m) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, m.modelo));
		i.set(DataComponents.ITEM_NAME, Component.literal(m.obra != null ? "Miniatura " + m.obra.de() : m.presa != null ? "Trofeo " + m.presa.en("de") : "Trono del rey"));
		return i;
	}

	/** El juego da media vuelta a los modelos flotantes: sin girar, mira al sur. */
	private static float giro(Direction mira) {
		return -mira.toYRot();
	}

	@Override
	public ElementHolder createElementHolder(ServerLevel nivel, BlockPos pos, BlockState estado) {
		Figura m = estado.getValue(OBRA);
		if (estado.getValue(ARRIBA)) {
			return null;
		}
		if (de(m, pos) == null) {
			// Quedó en el mundo tras un corte, pero su dueño ya la tiene guardada o en otro sitio.
			MinecraftServer s = nivel.getServer();
			s.schedule(new TickTask(s.getTickCount(), () -> {
				if (de(m, pos) == null) {
					borrar(nivel, pos);
				}
			}));
			return null;
		}
		if (m.obra == null) {
			// Como con la que sobra: aquí todavía se está cargando la zona.
			MinecraftServer s = nivel.getServer();
			s.schedule(new TickTask(s.getTickCount(), () -> enBedrock(nivel, m, pos.immutable(), estado.getValue(MIRA))));
		}
		ItemDisplayElement e = new ItemDisplayElement(modelo(m));
		e.setOffset(new Vec3(0, m.centro() - 0.5, 0));
		e.setScale(new Vector3f(m.escala));
		e.setLeftRotation(Axis.YP.rotationDegrees(giro(estado.getValue(MIRA))));
		e.setBrightness(LUZ);
		ElementHolder h = new ElementHolder();
		h.addElement(e);
		return h;
	}

	private static void enBedrock(ServerLevel nivel, Figura m, BlockPos p, Direction mira) {
		if (m.obra == null) {
			Trofeos.poner(nivel, p, Vec3.atBottomCenterOf(p).add(0, m.centro(), 0), m.modelo, mira);
		}
	}

	// --- Dónde está la de cada uno ------------------------------------------------------------------------

	private static ServerLevel ciudad() {
		return CalvosCraft.servidor().overworld();
	}

	/** De quién es la de esa obra que está en ese sitio, o null. */
	private static UUID de(Figura m, BlockPos pos) {
		return Parcelas.conMiniatura(m.clave, new Parcelas.Sitio(pos.getX(), pos.getY(), pos.getZ()));
	}

	/** Dónde tiene puesta la suya de esa obra, o null si está guardada. */
	static BlockPos puesta(UUID id, Figura m) {
		Parcelas.Sitio s = Parcelas.cuenta(id).miniaturas.get(m.clave);
		BlockPos pos = s == null ? null : new BlockPos(s.x(), s.y(), s.z());
		return pos != null && esDe(ciudad().getBlockState(pos), m) ? pos : null;
	}

	private static boolean esDe(BlockState b, Figura m) {
		return es(b) && b.getValue(OBRA) == m;
	}

	private static void borrar(ServerLevel nivel, BlockPos pos) {
		Trofeos.quitar(pos);
		Trono.levantar(pos);
		for (BlockPos p : new BlockPos[] {pos, pos.above()}) {
			if (es(nivel.getBlockState(p))) {
				nivel.setBlock(p, Blocks.AIR.defaultBlockState(), CALLADO);
			}
		}
	}

	private static void guardar(UUID id, Figura m) {
		BlockPos pos = puesta(id, m);
		Parcelas.cambiar(id, c -> c.miniaturas.remove(m.clave));
		if (pos != null) {
			borrar(ciudad(), pos);
			ciudad().playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 0.9F);
		}
	}

	// --- Elegir el sitio ----------------------------------------------------------------------------------

	/** Copia que solo ve quien la está colocando. */
	private static final class Muestra extends Display.ItemDisplay {
		private final UUID de;

		Muestra(ServerLevel nivel, UUID de, Figura obra) {
			super(EntityTypes.ITEM_DISPLAY, nivel);
			this.de = de;
			this.setItemStack(modelo(obra));
			this.setBrightnessOverride(new Brightness(15, 15));
			this.setGlowColorOverride(0x7FE09A);
			this.setGlowingTag(true);
			this.setTransformation(new com.mojang.math.Transformation(new Vector3f(0, obra.centro(), 0), null, new Vector3f(obra.escala), null));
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

	/** Recoge la que tuviera puesta y le deja elegir otro sitio. */
	static void colocar(ServerPlayer j, Figura m) {
		guardar(j.getUUID(), m);
		soltar(j.getUUID());
		ELIGIENDO.put(j.getUUID(), new Eligiendo(m, CalvosCraft.servidor().getTickCount() + PLAZO));
		if (!enLaSuya(j, j.blockPosition())) {
			Comandos.miParcela(j);
		}
	}

	private static void soltar(UUID id) {
		Eligiendo e = ELIGIENDO.remove(id);
		if (e != null) {
			e.quitar();
		}
	}

	public static void salir(UUID id) {
		soltar(id);
	}

	private static boolean enLaSuya(ServerPlayer j, BlockPos p) {
		if (j.level().dimension() != Level.OVERWORLD) {
			return false;
		}
		int zona = Plano.zona(p.getX(), p.getZ());
		Parcelas.Titulo t = zona > 0 ? Parcelas.titulo(zona) : null;
		return t != null && t.dueno.equals(j.getUUID()) && !Vaciado.enMarcha(zona);
	}

	private static BlockPos sitio(Level nivel, BlockHitResult mira) {
		BlockPos p = mira.getBlockPos();
		return nivel.getBlockState(p).canBeReplaced() ? p : p.relative(mira.getDirection());
	}

	private static boolean cabe(ServerPlayer j, BlockPos p) {
		return enLaSuya(j, p) && !Obra.cimientos(j.level(), p) && !j.level().isOutsideBuildHeight(p.above())
			&& j.level().getBlockState(p).canBeReplaced() && j.level().getBlockState(p.above()).canBeReplaced()
			&& j.level().getEntitiesOfClass(LivingEntity.class, new AABB(p).expandTowards(0, 1, 0)).isEmpty();
	}

	public static void tick(MinecraftServer servidor) {
		Trono.tick();
		int t = servidor.getTickCount();
		if (t % CADA != 0 || ELIGIENDO.isEmpty()) {
			return;
		}
		for (Iterator<Map.Entry<UUID, Eligiendo>> it = ELIGIENDO.entrySet().iterator(); it.hasNext();) {
			var e = it.next();
			ServerPlayer j = servidor.getPlayerList().getPlayer(e.getKey());
			if (j == null || !j.isAlive() || !Proteccion.ciudad(j) || t > e.getValue().hasta) {
				e.getValue().quitar();
				it.remove();
				if (j != null) {
					j.sendSystemMessage(Texto.de(e.getValue().obra.guardada()), true);
				}
				continue;
			}
			String pega = mostrar(j, e.getValue());
			if (t % RECORDAR == 0) {
				j.sendSystemMessage(Texto.de(pega), true);
			}
		}
	}

	/** Enseña la miniatura donde está mirando. @return lo que hay que decirle */
	private static String mostrar(ServerPlayer j, Eligiendo e) {
		HitResult mira = j.pick(j.blockInteractionRange(), 1, false);
		BlockPos p = mira instanceof BlockHitResult b && mira.getType() == HitResult.Type.BLOCK ? sitio(j.level(), b) : null;
		if (p == null || !cabe(j, p)) {
			e.quitar();
			return p != null && enLaSuya(j, p) ? "&fAquí no cabe. Necesita dos bloques libres de alto"
				: enLaSuya(j, j.blockPosition()) ? "&fMira al suelo donde quieras colocar " + e.obra.la().toLowerCase() : "&fEntra en tu parcela para colocar " + e.obra.la().toLowerCase();
		}
		if (e.muestra == null || e.muestra.isRemoved()) {
			e.muestra = new Muestra(j.level(), j.getUUID(), e.obra);
			e.muestra.setPos(Vec3.atBottomCenterOf(p));
			Vida.pasajera(j.level(), e.muestra);
		}
		e.muestra.setPos(Vec3.atBottomCenterOf(p));
		e.muestra.setYRot(j.getDirection().getOpposite().toYRot());
		return "&aClic derecho &fpara colocarl" + e.obra.a() + " · &aClic izquierdo &fpara guardarl" + e.obra.a();
	}

	/** @return si el clic era para ella */
	static boolean usar(ServerPlayer j, InteractionHand mano, BlockHitResult golpe) {
		if (ELIGIENDO.containsKey(j.getUUID())) {
			if (mano == InteractionHand.MAIN_HAND) {
				poner(j, sitio(j.level(), golpe));
			}
			return true;
		}
		BlockState b = j.level().getBlockState(golpe.getBlockPos());
		if (!es(b) || j.isShiftKeyDown() && !j.getItemInHand(mano).isEmpty()) {
			return false;
		}
		Figura m = b.getValue(OBRA);
		UUID dueno = de(m, base(golpe.getBlockPos(), b));
		if (mano == InteractionHand.MAIN_HAND && dueno != null) {
			boolean suya = dueno.equals(j.getUUID());
			if (m == Figura.TRONO) {
				if (suya && j.isShiftKeyDown()) {
					MenuColeccion.trofeos(j, m.clave);
				} else {
					Trono.sentar(j, base(golpe.getBlockPos(), b), b.getValue(MIRA));
				}
			} else if (m.presa != null) {
				if (suya) {
					MenuColeccion.trofeos(j, m.clave);
				} else {
					j.sendSystemMessage(Texto.de("&6" + Parcelas.nombre(dueno) + " &fayudó a vencer &e" + m.presa.en("a")), true);
				}
			} else if (suya) {
				MenuColeccion.obra(j, m.obra, m.clave + "/miniatura", false);
			} else {
				j.sendSystemMessage(Texto.de("&6" + Parcelas.nombre(dueno) + " &faportó &e¤" + Parcelas.aportado(dueno, m.obra) + " &f" + m.obra.a()), true);
			}
		}
		return true;
	}

	private static BlockPos base(BlockPos p, BlockState b) {
		return b.getValue(ARRIBA) ? p.below() : p;
	}

	private static void poner(ServerPlayer j, BlockPos p) {
		if (!cabe(j, p)) {
			j.sendSystemMessage(Texto.de(enLaSuya(j, p) ? "&fAquí no cabe. Necesita dos bloques libres de alto" : "&fSolo se puede colocar dentro de tu parcela"), true);
			return;
		}
		ServerLevel nivel = j.level();
		Figura m = ELIGIENDO.get(j.getUUID()).obra;
		soltar(j.getUUID());
		Parcelas.cambiar(j.getUUID(), c -> c.miniaturas.put(m.clave, new Parcelas.Sitio(p.getX(), p.getY(), p.getZ())));
		BlockState b = bloque.defaultBlockState().setValue(OBRA, m).setValue(MIRA, j.getDirection().getOpposite());
		nivel.setBlock(p, b, CALLADO);
		nivel.setBlock(p.above(), b.setValue(ARRIBA, true), CALLADO);
		nivel.playSound(null, p, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 1, 0.8F);
		nivel.sendParticles(ParticleTypes.WAX_ON, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 14, 0.5, 0.7, 0.5, 0);
		j.sendSystemMessage(Texto.de(m == Figura.TRONO ? "&aTrono colocado. &fHaz clic derecho para sentarte. Para moverlo, agáchate y haz clic derecho" : m.obra != null ? "&aMiniatura colocada. &fHaz clic derecho en ella para moverla o guardarla" : "&aTrofeo colocado. &fHaz clic derecho en él para moverlo o guardarlo"), true);
	}

	/** Clic izquierdo mientras elige el sitio. @return si lo estaba eligiendo */
	static boolean cancelar(ServerPlayer j) {
		Eligiendo e = ELIGIENDO.get(j.getUUID());
		if (e == null) {
			return false;
		}
		soltar(j.getUUID());
		j.sendSystemMessage(Texto.de(e.obra.guardada()), true);
		return true;
	}

	/** Al romperla, en vez de perderse, vuelve a los premios de su dueño. @return si era una */
	static boolean romper(ServerPlayer j, BlockPos p, BlockState b) {
		if (!es(b)) {
			return false;
		}
		BlockPos base = base(p, b);
		Figura m = b.getValue(OBRA);
		UUID dueno = de(m, base);
		if (dueno == null) {
			borrar(j.level(), base);
			return true;
		}
		guardar(dueno, m);
		j.sendSystemMessage(Texto.de(dueno.equals(j.getUUID()) ? m.guardada() : "&f" + m.la() + " ha vuelto a la colección de &6" + Parcelas.nombre(dueno)), true);
		return true;
	}
}
