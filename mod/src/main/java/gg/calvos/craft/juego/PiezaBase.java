package gg.calvos.craft.juego;

import com.mojang.math.Axis;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.virtualentity.api.BlockWithElementHolder;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.FigurasBedrock;
import gg.calvos.craft.ciudad.Maqueta;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Vida;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Brightness;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** El atril con el escudo y la torreta: los bloques del mundo y cómo se elige su sitio. Lo que vale es lo que apunta {@link Bases}; los bloques solo lo enseñan. */
public final class PiezaBase extends Block implements PolymerBlock, BlockWithElementHolder {
	private static final EnumProperty<Cual> CUAL = EnumProperty.create("pieza", Cual.class);
	private static final EnumProperty<Direction> MIRA = BlockStateProperties.HORIZONTAL_FACING;
	private static final BooleanProperty ARRIBA = BooleanProperty.create("arriba");
	private static final int CADA = 2, RECORDAR = 30, CONSULTA = 20 * 20, BORDE_CADA = 10, REPETIR = 6;
	private static final int CALLADO = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** Dónde gira la ballesta, desde el suelo de la torreta. */
	static final double EJE = 14 / 16.0;
	private static final float APARATO = 0.55F;
	private static final DustParticleOptions LINEA = new DustParticleOptions(0x5AB4FF, 1.6F);
	/** El saludo del Centinela: a qué distancia empieza y termina, cuánto tarda en poder sonar otra vez, lo que dura y cada cuánto se repite, ya sin sonido. */
	private static final double CERCA = 6, LEJOS = 9;
	private static final int SILENCIO = 60 * 20, SALUDO = 28, VUELTA = 8 * 20, SEGUNDA_NOTA = 6;
	private static final float VOLUMEN = 1, VOLUMEN_ALARMA = 0.8F;
	/** La alarma: hasta dónde la oyen los de la base y en qué tics da sus toques. Las mismas cifras que en herramientas/generar_sonidos_base.py. */
	private static final int OYEN = 16;
	private static final List<Integer> TOQUES = List.of(0, 6, 12);
	private static final SoundEvent ALARMA = SoundEvent.createFixedRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "base.alarma"), OYEN);
	private static final DustParticleOptions ROJO = new DustParticleOptions(0xFF4A3D, 0.45F);
	private static PiezaBase bloque;

	/** Los nombres están escritos en el mundo: no cambiarlos. */
	enum Cual implements StringRepresentable {
		ATRIL("atril"), TORRETA("torreta");

		private final String clave;

		Cual(String clave) {
			this.clave = clave;
		}

		String el() {
			return this == ATRIL ? "el Centinela" : "la torreta";
		}

		String lo() {
			return this == ATRIL ? "lo" : "la";
		}

		@Override
		public String getSerializedName() {
			return this.clave;
		}
	}

	/** Quien tiene una en la mano fuera de la ciudad: la ve puesta donde está mirando. */
	private static final class Eligiendo {
		final Cual cual;
		final List<Entity> muestra = new ArrayList<>();

		Eligiendo(Cual cual) {
			this.cual = cual;
		}

		void quitar() {
			this.muestra.forEach(Entity::discard);
			this.muestra.clear();
		}
	}

	private static final Map<UUID, Eligiendo> ELIGIENDO = new HashMap<>();
	/** Quien ha pedido ver el borde de una base, y hasta cuándo. */
	private record Mirando(Bases.Base base, int hasta) {
	}

	private static final Map<UUID, Mirando> MIRANDO = new HashMap<>();
	/** Quien está junto a un Centinela: desde cuándo gira la luz, cuándo sonó por última vez y si ya se ha alejado. */
	private static final class Saludo {
		final Bases.Base base;
		int empieza, sono;
		boolean fuera;

		Saludo(Bases.Base base, int t) {
			this.base = base;
			this.empieza = this.sono = t;
		}
	}

	private static final Map<UUID, Saludo> SALUDOS = new HashMap<>();
	/** Cuándo ha colocado algo cada uno: el dedo que sigue puesto no debe abrir además su menú. */
	private static final Map<UUID, Integer> ULTIMO = new HashMap<>();
	/** Las ballestas que hay a la vista, para girarlas. */
	private static final Map<BlockPos, ItemDisplayElement> BALLESTAS = new HashMap<>();
	/** Y los atriles, para apagar su escudo cuando los piratean. */
	private static final Map<BlockPos, ItemDisplayElement> ATRILES = new HashMap<>();
	/** Las figuras de los de Bedrock, que no ven los modelos de Java. */
	private static final Map<BlockPos, FigurasBedrock.Ancla> EN_BEDROCK = new HashMap<>();

	private PiezaBase(Properties p) {
		super(p);
		this.registerDefaultState(this.defaultBlockState().setValue(MIRA, Direction.NORTH).setValue(ARRIBA, false).setValue(CUAL, Cual.ATRIL));
	}

	static void registrar() {
		ResourceKey<Block> clave = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "base"));
		bloque = Registry.register(BuiltInRegistries.BLOCK, clave, new PiezaBase(BlockBehaviour.Properties.of().setId(clave).noOcclusion().noLootTable().strength(-1, 3600000)));
	}

	// --- El bloque ----------------------------------------------------------------------------------------

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(MIRA, ARRIBA, CUAL);
	}

	@Override
	public BlockState getPolymerBlockState(BlockState estado, PacketContext quien) {
		return Blocks.BARRIER.defaultBlockState();
	}

	public static boolean es(BlockState b) {
		return b.is(bloque);
	}

	/** El bloque normal que ve quien juega en Java sin los gráficos. */
	public static String normal(BlockState b) {
		if (b.getValue(ARRIBA)) {
			return b.getValue(CUAL) == Cual.ATRIL ? "barrier" : "dispenser[facing=" + b.getValue(MIRA).getSerializedName() + "]";
		}
		return b.getValue(CUAL) == Cual.ATRIL ? "lectern[facing=" + b.getValue(MIRA).getSerializedName() + "]" : "polished_andesite";
	}

	private static ItemStack modelo(String cual, String nombre) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "base/" + cual));
		i.set(DataComponents.ITEM_NAME, Component.literal(nombre));
		return i;
	}

	/** Para enseñarlo en la armería. */
	static ItemStack objeto(String cual, String nombre) {
		return modelo("icono_" + cual, nombre);
	}

	private static BlockPos base(BlockPos p, BlockState b) {
		return b.getValue(ARRIBA) ? p.below() : p;
	}

	@Override
	public ElementHolder createElementHolder(ServerLevel nivel, BlockPos pos, BlockState estado) {
		if (estado.getValue(ARRIBA)) {
			return null;
		}
		if (Bases.pieza(pos) == null) {
			// Quedó en el mundo porque se retiró desde lejos o tras un corte.
			MinecraftServer s = nivel.getServer();
			BlockPos p = pos.immutable();
			s.schedule(new TickTask(s.getTickCount(), () -> {
				if (Bases.pieza(p) == null) {
					borrar(nivel, p);
				}
			}));
			return null;
		}
		boolean atril = estado.getValue(CUAL) == Cual.ATRIL;
		ElementHolder h = new ElementHolder();
		ItemDisplayElement e = new ItemDisplayElement(atril ? atril(pos) : modelo("torreta", "Torreta"));
		e.setOffset(new Vec3(0, -0.5, 0));
		e.setLeftRotation(Axis.YP.rotationDegrees(-estado.getValue(MIRA).toYRot()));
		h.addElement(e);
		if (atril) {
			ATRILES.put(pos.immutable(), e);
		} else {
			ItemDisplayElement ballesta = new ItemDisplayElement(modelo("ballesta", "Torreta"));
			ballesta.setOffset(new Vec3(0, EJE - 0.5, 0));
			ballesta.setLeftRotation(giro(estado.getValue(MIRA).toYRot(), 0));
			ballesta.setInterpolationDuration(6);
			h.addElement(ballesta);
			BALLESTAS.put(pos.immutable(), ballesta);
		}
		return h;
	}

	@Override
	public boolean tickElementHolder(ServerLevel nivel, BlockPos pos, BlockState estado) {
		return true;
	}

	private static boolean pirateado(BlockPos p) {
		return Bases.pieza(p) instanceof Bases.Base b && Pirateo.abierta(b);
	}

	private static ItemStack atril(BlockPos p) {
		return modelo(pirateado(p) ? "atril_roto" : "atril", "Centinela");
	}

	/** Al empezar o terminar un asalto: enciende o apaga el escudo. */
	static void repasar(ServerLevel nivel, Bases.Base b) {
		BlockPos p = b.sitio();
		ItemDisplayElement e = ATRILES.get(p);
		if (e != null) {
			e.setItem(atril(p));
		}
		FigurasBedrock.Ancla a = EN_BEDROCK.get(p);
		if (a != null) {
			a.con("cual", FigurasBedrock.obra("base/" + (pirateado(p) ? "atril_roto" : "atril")));
		}
		Vec3 v = escudo(b);
		if (pirateado(p)) {
			nivel.sendParticles(ParticleTypes.LARGE_SMOKE, v.x, v.y, v.z, 40, 0.3, 0.4, 0.3, 0.03);
			nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, v.x, v.y, v.z, 30, 0.3, 0.4, 0.3, 0.5);
			nivel.playSound(null, p, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1, 0.8F);
			nivel.playSound(null, p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7F, 0.8F);
		} else {
			nivel.sendParticles(ParticleTypes.WAX_ON, v.x, v.y, v.z, 14, 0.4, 0.5, 0.4, 0);
			nivel.playSound(null, p, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1, 1.1F);
		}
	}

	/** El centro del escudo. */
	private static Vec3 escudo(Bases.Base b) {
		return Vec3.atBottomCenterOf(b.sitio()).add(b.mira.getStepX() * 0.15, 1, b.mira.getStepZ() * 0.15);
	}

	/** Al acercarse a un Centinela activo: a su dueño y a sus amigos los recibe con dos notas y dos hilos de luz; a los demás, con una alarma. Solo lo nota quien lo tiene a la vista: detrás de una pared no lo delata. */
	private static void saludar(ServerPlayer j, int t) {
		Saludo a = SALUDOS.get(j.getUUID());
		Bases.Base b = j.level().dimension() == Level.OVERWORLD && !j.isSpectator() ? Bases.en(j.level(), j.getBlockX(), j.getBlockZ()) : null;
		if (a != null && a.base != b) {
			a.fuera = true;
			if (t - a.sono >= SILENCIO) {
				SALUDOS.remove(j.getUUID());
			}
		}
		if (b == null || !Sesion.iniciada(j)) {
			return;
		}
		Vec3 v = escudo(b);
		double lejos = j.position().distanceTo(v);
		if (a != null && a.base == b && lejos > LEJOS) {
			a.fuera = true;
		}
		if (lejos > LEJOS || Pirateo.abierta(b)) {
			return;
		}
		if (a == null || a.base != b || a.fuera) {
			if (t % BORDE_CADA != 0 || lejos > CERCA || !aLaVista(j, b, v)) {
				return;
			}
			if (a == null || a.base != b) {
				SALUDOS.put(j.getUUID(), a = new Saludo(b, t));
				a.sono = t - SILENCIO;
			}
			a.fuera = false;
			a.empieza = t;
			if (t - a.sono >= SILENCIO) {
				a.sono = t;
				if (Bases.visita(b, j)) {
					nota(j, v, 0.8F);
				} else {
					alarma(j, b, v);
				}
			}
		}
		int va = (t - a.empieza) % VUELTA;
		if (va == 0 && t != a.empieza && !aLaVista(j, b, v)) {
			a.fuera = true;
			return;
		}
		if (!Bases.visita(b, j)) {
			if (TOQUES.contains(va)) {
				onda(j, v);
			}
			return;
		}
		if (va == SEGUNDA_NOTA && a.sono == a.empieza && t - a.empieza == va) {
			nota(j, v, 1.2F);
		}
		if (va > SALUDO) {
			return;
		}
		double parte = va / (double) SALUDO, giro = parte * Math.PI * 3, radio = 0.72 - 0.2 * parte, alto = v.y - 0.75 + 1.5 * parte;
		for (int i = 0; i < 2; i++) {
			double g = giro + i * Math.PI;
			j.level().sendParticles(j, i == 0 ? ParticleTypes.WAX_ON : ParticleTypes.SCRAPE, false, false, v.x + Math.cos(g) * radio, alto, v.z + Math.sin(g) * radio, 1, 0, 0, 0, 0);
		}
		if (va == SALUDO) {
			j.level().sendParticles(j, ParticleTypes.WAX_OFF, false, false, v.x, v.y + 0.7, v.z, 4, 0.25, 0.1, 0.25, 0);
		}
	}

	/** La oyen quien se acerca y los de la base que están al lado. */
	private static void alarma(ServerPlayer intruso, Bases.Base b, Vec3 v) {
		for (ServerPlayer j : intruso.level().players()) {
			if (j == intruso || Bases.visita(b, j) && j.position().distanceTo(v) <= OYEN) {
				Holder<SoundEvent> s = PaqueteRecursos.tiene(j) || Bedrock.es(j) ? Holder.direct(ALARMA) : BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.BELL_BLOCK);
				j.connection.send(new ClientboundSoundPacket(s, SoundSource.BLOCKS, v.x, v.y, v.z, VOLUMEN_ALARMA, 1, 0));
			}
		}
	}

	/** Un aro rojo con llamas que se abren, uno por cada toque de la alarma. */
	private static void onda(ServerPlayer j, Vec3 v) {
		int puntos = 36;
		for (int i = 0; i < puntos; i++) {
			double g = 2 * Math.PI * i / puntos, x = Math.cos(g), z = Math.sin(g);
			j.level().sendParticles(j, ROJO, false, false, v.x + x * 0.8, v.y, v.z + z * 0.8, 1, 0, 0, 0, 0);
			if (i % 2 == 0) {
				// Con cantidad 0, el desplazamiento es la velocidad.
				j.level().sendParticles(j, ParticleTypes.SMALL_FLAME, false, false, v.x + x * 0.8, v.y, v.z + z * 0.8, 0, x, 0, z, 0.08);
			}
		}
	}

	/** Siempre con la misma semilla: las dos notas salen de la misma grabación. */
	private static void nota(ServerPlayer j, Vec3 v, float tono) {
		j.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.AMETHYST_BLOCK_RESONATE), SoundSource.BLOCKS, v.x, v.y, v.z, VOLUMEN, tono, 0));
	}

	private static boolean aLaVista(ServerPlayer j, Bases.Base b, Vec3 v) {
		BlockHitResult golpe = j.level().clip(new ClipContext(j.getEyePosition(), v, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, j));
		return golpe.getType() == HitResult.Type.MISS || golpe.getBlockPos().equals(b.sitio()) || golpe.getBlockPos().equals(b.sitio().above());
	}

	/** El aparato pirata, abierto en el suelo junto al Centinela y vuelto hacia quien lo usa, o null si no cabe. Lo que mide, como en herramientas/esculpir_pirata.py. */
	static Maqueta aparato(ServerLevel nivel, Bases.Base b) {
		BlockPos delante = b.sitio().relative(b.mira);
		for (BlockPos p : List.of(delante, delante.relative(b.mira.getClockWise()), delante.relative(b.mira.getCounterClockWise()), b.sitio().relative(b.mira.getClockWise()), b.sitio().relative(b.mira.getCounterClockWise()))) {
			if (nivel.getBlockState(p).getCollisionShape(nivel, p).isEmpty() && nivel.getFluidState(p).isEmpty() && nivel.getBlockState(p.below()).isFaceSturdy(nivel, p.below(), Direction.UP)) {
				nivel.playSound(null, p, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.7F, 1.5F);
				return new Maqueta(nivel, "base/aparato", "base/aparato", Vec3.atBottomCenterOf(p), b.mira.toYRot(), 0, Maqueta.forma(new Quaternionf(), APARATO), 0);
			}
		}
		return null;
	}

	/** Mientras lo piratean, chispas. */
	static void chispas(ServerLevel nivel, Bases.Base b) {
		Vec3 v = escudo(b);
		nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, v.x, v.y, v.z, 6, 0.25, 0.35, 0.25, 0.3);
		nivel.sendParticles(ParticleTypes.SMOKE, v.x, v.y, v.z, 2, 0.2, 0.3, 0.2, 0.01);
	}

	/** Pirateado, echa humo, y otra columna sale por encima del tejado para que se vea desde fuera de la casa. */
	static void humo(ServerLevel nivel, Bases.Base b) {
		Vec3 v = escudo(b);
		nivel.sendParticles(ParticleTypes.LARGE_SMOKE, v.x, v.y, v.z, 4, 0.2, 0.25, 0.2, 0.01);
		nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, v.x, v.y, v.z, 2, 0.25, 0.3, 0.25, 0.3);
		BlockPos p = b.sitio();
		double tejado = Math.max(p.getY() + 1.5, nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) + 0.2);
		for (int i = 0; i < 5; i++) {
			// Con cantidad 0, el desplazamiento es la velocidad: sube recto. A distintas alturas, para que la columna no salga a golpes.
			nivel.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true, v.x + nivel.getRandom().nextDouble() * 0.8 - 0.4, tejado + i * 0.2, v.z + nivel.getRandom().nextDouble() * 0.8 - 0.4, 0, 0, 0.09, 0, 1);
		}
	}

	private static Quaternionf giro(float rumbo, float cabeceo) {
		return new Quaternionf().rotateY((float) Math.toRadians(-rumbo)).rotateX((float) Math.toRadians(cabeceo));
	}

	/** Vuelve la ballesta hacia donde va a disparar. */
	static void apuntar(BlockPos torreta, float rumbo, float cabeceo) {
		ItemDisplayElement e = BALLESTAS.get(torreta);
		if (e != null) {
			e.setLeftRotation(giro(rumbo, cabeceo));
			e.startInterpolation();
		}
		FigurasBedrock.Ancla a = EN_BEDROCK.get(torreta.above());
		if (a != null) {
			a.con("giro", rumbo);
		}
	}

	private static void figura(ServerLevel nivel, BlockPos clave, Vec3 donde, String modelo, Direction mira) {
		FigurasBedrock.Ancla a = EN_BEDROCK.get(clave);
		if (a == null || a.isRemoved()) {
			EN_BEDROCK.put(clave, new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("base/" + modelo)).con("giro", mira.toYRot()).poner(donde.x, donde.y, donde.z));
		}
	}

	private static void sinFigura(BlockPos clave) {
		FigurasBedrock.Ancla a = EN_BEDROCK.remove(clave);
		if (a != null) {
			a.discard();
		}
	}

	/** Repone lo que falte de una base que tiene gente cerca. */
	private static void reponer(ServerLevel nivel, BlockPos p, Cual cual, Direction mira) {
		if (!nivel.isPositionEntityTicking(p)) {
			return;
		}
		if (!es(nivel.getBlockState(p))) {
			poner(nivel, p, cual, mira);
		}
		Vec3 suelo = Vec3.atBottomCenterOf(p);
		figura(nivel, p, suelo, pirateado(p) ? "atril_roto" : cual.clave, mira);
		if (cual == Cual.TORRETA) {
			figura(nivel, p.above(), suelo.add(0, EJE, 0), "ballesta", mira);
		}
	}

	private static void poner(ServerLevel nivel, BlockPos p, Cual cual, Direction mira) {
		BlockState b = bloque.defaultBlockState().setValue(CUAL, cual).setValue(MIRA, mira);
		nivel.setBlock(p, b, CALLADO);
		nivel.setBlock(p.above(), b.setValue(ARRIBA, true), CALLADO);
	}

	/** Si su zona no está cargada, desaparece cuando alguien se acerque. */
	static void borrar(ServerLevel nivel, BlockPos pos) {
		BALLESTAS.remove(pos);
		ATRILES.remove(pos);
		sinFigura(pos);
		sinFigura(pos.above());
		if (!nivel.isLoaded(pos)) {
			return;
		}
		for (BlockPos p : new BlockPos[] {pos, pos.above()}) {
			if (es(nivel.getBlockState(p))) {
				nivel.setBlock(p, Blocks.AIR.defaultBlockState(), CALLADO);
			}
		}
	}

	// --- Elegir el sitio ----------------------------------------------------------------------------------

	/** Copia que solo ve quien la está colocando. */
	private static final class Muestra extends Display.ItemDisplay {
		private final UUID de;

		Muestra(ServerLevel nivel, UUID de, String modelo) {
			super(EntityTypes.ITEM_DISPLAY, nivel);
			this.de = de;
			this.setItemStack(modelo(modelo, ""));
			this.setBrightnessOverride(new Brightness(15, 15));
			this.setGlowColorOverride(0x7FE09A);
			this.setGlowingTag(true);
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

	/** Desde los menús: se la pone en la mano, y con eso ya elige el sitio. */
	static void elegir(ServerPlayer j, Cual cual) {
		if (!Sesion.iniciada(j)) {
			return;
		}
		String falta = Bases.noAlcanza(j.getUUID(), cual), pega = falta != null ? falta : cual == Cual.ATRIL ? Bases.pega(j, j.blockPosition()) : Bases.pegaTorreta(j, j.blockPosition());
		if (falta != null) {
			var aviso = Texto.aviso(falta);
			j.sendSystemMessage(falta.contains("Armería") ? aviso.append(" ").append(Texto.boton("&e[Ir a la Armería]", "/armeria", "&7Una flecha te guía hasta allí")) : aviso);
		} else if (pega != null && !pega.equals(Bases.COMPROBANDO)) {
			j.sendSystemMessage(Texto.aviso(pega));
		} else if (!ObjetoBase.empunar(j, cual)) {
			ObjetoBase.hayHueco(j, cual);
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
		ObjetoBase.salir(id);
		MIRANDO.remove(id);
		SALUDOS.remove(id);
		ULTIMO.remove(id);
	}

	static void verBorde(ServerPlayer j, Bases.Base b) {
		MIRANDO.put(j.getUUID(), new Mirando(b, CalvosCraft.servidor().getTickCount() + CONSULTA));
	}

	private static BlockPos sitio(Level nivel, BlockHitResult mira) {
		BlockPos p = mira.getBlockPos();
		return nivel.getBlockState(p).canBeReplaced() ? p : p.relative(mira.getDirection());
	}

	private static String pega(ServerPlayer j, Cual cual, BlockPos p) {
		String pega = cual == Cual.ATRIL ? Bases.pega(j, p) : Bases.pegaTorreta(j, p);
		if (pega != null) {
			return pega;
		}
		Level nivel = j.level();
		return !nivel.isOutsideBuildHeight(p) && !nivel.isOutsideBuildHeight(p.above()) && nivel.getBlockState(p).canBeReplaced() && nivel.getBlockState(p.above()).canBeReplaced()
			&& nivel.getBlockState(p.below()).isFaceSturdy(nivel, p.below(), Direction.UP) && nivel.getEntitiesOfClass(LivingEntity.class, new AABB(p).expandTowards(0, 1, 0)).isEmpty()
			? null : "&fAquí no cabe. Necesita suelo firme y dos bloques libres de alto";
	}

	static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		ServerLevel nivel = s.overworld();
		if (t % 20 == 0) {
			for (Bases.Base b : Bases.todas()) {
				reponer(nivel, b.sitio(), Cual.ATRIL, b.mira);
				if (t % 40 == 0 && nivel.isPositionEntityTicking(b.sitio()) && !Pirateo.abierta(b)) {
					Vec3 v = escudo(b); // Un destello: solo se ve de cerca, para no delatar dónde está.
					nivel.sendParticles(ParticleTypes.WAX_OFF, v.x, v.y, v.z, 1, 0.3, 0.35, 0.3, 0);
				}
				b.torretas.forEach(x -> reponer(nivel, x.sitio(), Cual.TORRETA, x.mira));
			}
			EN_BEDROCK.values().removeIf(Entity::isRemoved);
		}
		if (t % BORDE_CADA == 0) {
			MIRANDO.entrySet().removeIf(e -> {
				ServerPlayer j = s.getPlayerList().getPlayer(e.getKey());
				if (j == null || j.level() != nivel || t > e.getValue().hasta) {
					return true;
				}
				borde(j, e.getValue().base.minX(), e.getValue().base.minZ());
				return false;
			});
		}
		if (t % CADA != 0) {
			return;
		}
		ELIGIENDO.keySet().stream().filter(id -> s.getPlayerList().getPlayer(id) == null).toList().forEach(PiezaBase::soltar);
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			saludar(j, t);
			Cual cual = j.level() == nivel && !Plano.enCiudad(j.getBlockX(), j.getBlockZ()) ? ObjetoBase.enMano(j) : null;
			Eligiendo e = ELIGIENDO.get(j.getUUID());
			if (e != null && e.cual != cual) {
				soltar(j.getUUID());
				e = null;
			}
			if (cual != null) {
				if (e == null) {
					ELIGIENDO.put(j.getUUID(), e = new Eligiendo(cual));
				}
				mostrar(j, e, t);
			}
		}
	}

	private static void mostrar(ServerPlayer j, Eligiendo e, int t) {
		HitResult mira = j.pick(j.blockInteractionRange(), 1, false);
		BlockPos p = mira instanceof BlockHitResult b && mira.getType() == HitResult.Type.BLOCK ? sitio(j.level(), b) : null;
		String pega = p == null ? "&fMira al suelo donde quieras colocar " + e.cual.el() : pega(j, e.cual, p);
		if (pega != null) {
			e.quitar();
		} else {
			if (e.muestra.stream().anyMatch(Entity::isRemoved)) {
				e.quitar();
			}
			if (e.muestra.isEmpty()) {
				UUID id = j.getUUID();
				for (String modelo : e.cual == Cual.ATRIL ? List.of("atril") : List.of("torreta", "ballesta")) {
					Entity una = Bedrock.es(j) ? new FigurasBedrock.Ancla(j.level(), "obra", x -> x.getUUID().equals(id)).con("cual", FigurasBedrock.obra("base/" + modelo)) : new Muestra(j.level(), id, modelo);
					una.setPos(Vec3.atBottomCenterOf(p));
					Vida.pasajera(j.level(), una);
					e.muestra.add(una);
				}
			}
			float rumbo = j.getDirection().getOpposite().toYRot();
			for (int i = 0; i < e.muestra.size(); i++) {
				Entity una = e.muestra.get(i);
				Vec3 donde = Vec3.atBottomCenterOf(p).add(0, i * EJE, 0);
				if (una instanceof FigurasBedrock.Ancla a) {
					a.mover(donde.x, donde.y, donde.z);
					a.con("giro", rumbo);
				} else {
					una.setPos(donde);
					una.setYRot(rumbo);
				}
			}
			if (e.cual == Cual.ATRIL && t % BORDE_CADA == 0) {
				borde(j, ((p.getX() >> 4) - 1) * 16, ((p.getZ() >> 4) - 1) * 16);
			}
		}
		if (t % RECORDAR == 0) {
			j.sendSystemMessage(Texto.de(pega != null ? pega : (Bedrock.es(j) ? "&aToca el suelo &fpara colocar" : "&aClic derecho &fpara colocar") + e.cual.lo()), true);
		}
	}

	/** Una valla de luz de 48 × 48 a la altura de quien la mira. Solo la ve él. */
	private static void borde(ServerPlayer j, int x, int z) {
		int lado = 48;
		for (int i = 0; i <= lado; i += 2) {
			for (double alto : new double[] {0.3, 1.5}) {
				punto(j, x + i, alto, z);
				punto(j, x + i, alto, z + lado);
				if (i > 0 && i < lado) {
					punto(j, x, alto, z + i);
					punto(j, x + lado, alto, z + i);
				}
			}
		}
	}

	private static void punto(ServerPlayer j, double x, double alto, double z) {
		j.level().sendParticles(j, LINEA, true, true, x, j.getY() + alto, z, 1, 0, 0, 0, 0);
	}

	// --- Los clics ----------------------------------------------------------------------------------------

	/** @return si el clic era para una de estas piezas */
	static boolean usar(ServerPlayer j, InteractionHand mano, BlockHitResult golpe) {
		int ahora = CalvosCraft.servidor().getTickCount();
		BlockPos p = golpe.getBlockPos();
		BlockState b = j.level().getBlockState(p);
		if (!es(b)) {
			if (!ObjetoBase.es(j.getItemInHand(mano)) || Prueba.es(j.getItemInHand(mano)) || Proteccion.atiende(j, p) || !j.isSecondaryUseActive() && seAbre(j.level(), p, b)) {
				return false;
			}
			Integer antes = ULTIMO.get(j.getUUID());
			Cual cual = ObjetoBase.enMano(j);
			if (mano == InteractionHand.MAIN_HAND && cual != null && (antes == null || ahora - antes >= REPETIR)) {
				colocar(j, cual, sitio(j.level(), golpe));
			}
			return true;
		}
		if (mano == InteractionHand.MAIN_HAND) {
			// Con el botón mantenido, el juego repite el clic cada cuatro tics: cuenta como uno solo.
			Integer antes = ULTIMO.put(j.getUUID(), ahora);
			if (antes == null || ahora - antes >= REPETIR) {
				tocar(j, base(p, b));
			}
		}
		return true;
	}

	/** Con una pieza en la mano se siguen abriendo las puertas y los cofres. */
	private static boolean seAbre(Level nivel, BlockPos p, BlockState b) {
		return b.getMenuProvider(nivel, p) != null || b.is(BlockTags.DOORS) || b.is(BlockTags.TRAPDOORS) || b.is(BlockTags.FENCE_GATES) || b.is(BlockTags.BUTTONS) || b.is(BlockTags.BEDS) || b.is(Blocks.LEVER);
	}

	private static void tocar(ServerPlayer j, BlockPos p) {
		Bases.Base b = Bases.en(j.level(), p.getX(), p.getZ());
		if (b == null || !Sesion.iniciada(j)) {
			return;
		}
		ItemStack enMano = j.getMainHandItem();
		if (enMano.is(ItemTags.ARROWS) && Bases.permite(b, j)) {
			MenuBase.cargar(j, b, enMano);
		} else if (b.dueno.equals(j.getUUID())) {
			if (Bases.pieza(p) instanceof Bases.Torreta t) {
				if (j.isShiftKeyDown()) {
					MenuBase.torreta(j, b, t);
				} else {
					Bases.cambiarModo(t);
					boolean apagada = t.modo == Bases.Modo.NADIE;
					j.level().playSound(null, p, apagada ? SoundEvents.CROSSBOW_LOADING_START.value() : SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.BLOCKS, 1, 1.2F);
					j.sendSystemMessage(Texto.de("&fTorreta: " + t.modo.dice().replaceFirst("^Dispara", "dispara") + " &7· &fAgáchate y haz clic para moverla o recogerla"), true);
				}
			} else {
				MenuBase.base(j, b);
			}
		} else if (Bases.permite(b, j)) {
			j.sendSystemMessage(Texto.de("&fBase de &6" + Parcelas.nombre(b.dueno) + " &7· &fHaz clic con flechas en la mano para cargar sus torretas"), true);
		} else if (Proteccion.libre(j)) {
			j.sendSystemMessage(Texto.aviso("&fBase de &6" + Parcelas.nombre(b.dueno) + "&f. ").append(Texto.boton("&c[Retirar la protección]", "/base anular", "&7Elimina el Centinela y las torretas de esta base. Su dueño los recupera en el inventario")));
		} else {
			Pirateo.menu(j, b);
		}
	}

	private static void colocar(ServerPlayer j, Cual cual, BlockPos p) {
		String pega = pega(j, cual, p);
		if (pega == null) {
			pega = Bases.noAlcanza(j.getUUID(), cual);
		}
		Direction mira = j.getDirection().getOpposite();
		if (pega != null || !Bases.colocar(j, cual, p, mira)) {
			String texto = pega != null ? pega : "&cNo se ha podido colocar " + cual.el();
			Proteccion.decir(j, texto, texto);
			return;
		}
		soltar(j.getUUID());
		ULTIMO.put(j.getUUID(), CalvosCraft.servidor().getTickCount());
		ServerLevel nivel = j.level();
		poner(nivel, p, cual, mira);
		nivel.playSound(null, p, cual == Cual.ATRIL ? SoundEvents.BEACON_ACTIVATE : SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1, 1.1F);
		nivel.sendParticles(ParticleTypes.WAX_ON, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 14, 0.5, 0.7, 0.5, 0);
		if (cual == Cual.ATRIL) {
			verBorde(j, Bases.en(nivel, p.getX(), p.getZ()));
			j.sendSystemMessage(Texto.aviso("&aBase protegida. &fSolo tú y quienes tengan tu permiso podéis construir, romper y abrir cofres hasta la línea azul. Haz clic en el Centinela para añadir torretas. ").append(Texto.boton("&a[Dar permiso]", Permisos.ABRIR, "&7Elige quién puede construir aquí y abrir tus cofres")));
		} else {
			boolean sinFlechas = Bases.de(j.getUUID()).flechas == 0;
			j.sendSystemMessage(Texto.aviso("&aTorreta colocada. " + (sinFlechas ? "&fHaz clic en ella con flechas en la mano para cargarla" : "&fUsará tus flechas guardadas") + ". Haz clic para cambiar a quién dispara"));
		}
	}
}
