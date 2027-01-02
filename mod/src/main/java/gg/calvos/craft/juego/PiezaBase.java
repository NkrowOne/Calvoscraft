package gg.calvos.craft.juego;

import com.mojang.math.Axis;
import com.mojang.math.Transformation;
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
import net.minecraft.util.Mth;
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
import org.joml.Vector3f;

/** El atril con el escudo y la torreta: los bloques del mundo y cómo se elige su sitio. Lo que vale es lo que apunta {@link Bases}; los bloques solo lo enseñan. */
public final class PiezaBase extends Block implements PolymerBlock, BlockWithElementHolder {
	private static final EnumProperty<Cual> CUAL = EnumProperty.create("pieza", Cual.class);
	private static final EnumProperty<Direction> MIRA = BlockStateProperties.HORIZONTAL_FACING;
	private static final BooleanProperty ARRIBA = BooleanProperty.create("arriba");
	private static final int CADA = 2, RECORDAR = 30, CONSULTA = 20 * 20, BORDE_CADA = 10, REPETIR = 6;
	private static final int CALLADO = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** Dónde gira la ballesta, desde el suelo de la torreta. */
	static final double EJE = 14 / 16.0;
	/** Dónde gira la cabeza del Centinela, desde el suelo. La misma altura que en herramientas/esculpir_centinela.py. */
	private static final double EJE_CABEZA = 17.5 / 16;
	/** La cabeza da un cuarto de vuelta en esos tics, sin parar; en Bedrock la gira el propio juego, al mismo ritmo (VIVAS, en generar_bedrock.py). A quien vigila lo sigue cada pocos tics. */
	private static final int CUARTO = 40, SIGUE = 4, LO_PIERDE = 20, LO_OBSERVA = 60;
	private static final float INCLINA = 14;
	private static final float APARATO = 0.55F;
	/** En Bedrock, los puntos del borde no se ven: cada lado es un dibujo del paquete (borde(), en generar_bedrock.py). Lo pone la extensión de Geyser. */
	public interface Muros {
		void poner(UUID jugador, String cual, double x, double y, double z);
	}

	public static volatile Muros muros;
	private static final DustParticleOptions LINEA = new DustParticleOptions(0x5AB4FF, 1.6F);
	/** A qué distancia recibe el Centinela a quien se acerca, desde cuál lo vigila y a partir de cuál lo da por ido, cuánto tarda en poder sonar otra vez y cuánto mira a los de la base, con el momento en que asiente. */
	private static final double CERCA = 6, LEJOS = 10;
	private static final int SILENCIO = 60 * 20, LO_SALUDA = 50, ASIENTE = 12, LEVANTA = 20;
	private static final float VOLUMEN_SALUDO = 0.7F, VOLUMEN_ALARMA = 0.75F, VOLUMEN_OBSERVA = 0.55F;
	/** Hasta dónde oyen la alarma los de la base. La misma cifra que en herramientas/generar_sonidos_base.py. */
	private static final int OYEN = 16;
	private static final SoundEvent ALARMA = sonido("base.alarma"), OBSERVA = sonido("base.observa"), SALUDO = sonido("base.saludo");
	/** Lo que tarda en repetirse el aviso a quien intenta construir en una base que no es suya. */
	private static final int OTRA_VEZ = 30;
	/** Cuánto sigue la exclamación después de sonar la alarma o el enfoque, y en qué tics late: con las notas altas de la alarma. El ojo parpadea cada tantos tics. */
	private static final int PITA = 56, PITA_OBSERVA = 30, PARPADEA = 64;
	private static final List<Integer> LATE = List.of(6, 23);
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
	/** Quien está junto a un Centinela: cuándo sonó por última vez y si ya se ha alejado. */
	private static final class Saludo {
		final Bases.Base base;
		int sono;
		boolean fuera = true;

		Saludo(Bases.Base base, int sono) {
			this.base = base;
			this.sono = sono;
		}
	}

	private static final Map<UUID, Saludo> SALUDOS = new HashMap<>();

	/** Cuándo ha intentado construir cada uno por última vez en una base que no es suya. */
	private static final Map<UUID, Integer> OBSERVADOS = new HashMap<>();

	/** Lo que el Centinela enseña sobre la cabeza, de una en una: vigila a un extraño, da la alarma, reconoce a alguien de la base o lo han pirateado. */
	private enum Senal {
		OJO("base/atril_ojo"), ALARMA("base/atril_aviso"), AMIGO("base/atril_amigo"), PIRATEADO("base/atril_pirateado");

		final String modelo;

		Senal(String modelo) {
			this.modelo = modelo;
		}
	}

	/** La señal de un Centinela: salta al salir y al cambiar, y se recoge al terminar. */
	private static final class Aviso {
		/** El tamaño, y la altura de su centro desde el suelo y desde su punta: crece y gira alrededor de él, así que se ve entera de cerca y desde arriba. */
		private static final float ESCALA = 0.85F, CENTRO = 2.4F, MEDIA = 6.2F / 16;
		/** Un poco echada hacia atrás: así le da la luz de arriba, que es la que aclara los objetos. */
		private static final Quaternionf POSTURA = new Quaternionf().rotateX((float) Math.toRadians(-15));
		final Maqueta figura;
		final Vec3 donde;
		Senal cual;
		int desde;
		/** El tic en el que se recoge. */
		int hasta = Integer.MAX_VALUE;

		Aviso(ServerLevel nivel, BlockPos p, Senal cual, float rumbo, int desde) {
			this.donde = Vec3.atBottomCenterOf(p).add(0, CENTRO, 0);
			this.cual = cual;
			this.figura = new Maqueta(nivel, cual.modelo, cual.modelo, this.donde, rumbo, 0, forma(0.01F, 0.01F), SIGUE).encendida().deCara().enBedrock(-MEDIA, 0);
			this.figura.ir(this.donde, rumbo, 0);
			this.desde = desde;
		}

		private static Transformation forma(float ancho, float alto) {
			Vector3f centro = new Vector3f(0, -MEDIA * alto, 0).rotate(POSTURA);
			return Maqueta.forma(centro.x, centro.y, centro.z, POSTURA, ancho, alto, ancho);
		}

		private void crece(float cuanto, int tics) {
			this.figura.forma(forma(ESCALA * cuanto, ESCALA * cuanto), tics);
		}

		void ensena(Senal otra, int t) {
			this.hasta = Integer.MAX_VALUE;
			if (otra != this.cual) {
				this.cual = otra;
				this.figura.modelo(otra.modelo, otra.modelo);
				this.crece(0.4F, 0);
				this.desde = t;
			}
		}

		/** @return si ha terminado */
		boolean tick(int t) {
			int va = t - this.desde;
			if (t >= this.hasta) {
				this.crece(0.01F, 3);
				if (t >= this.hasta + 3) {
					this.figura.quitar();
					return true;
				}
			} else if (va == 1) {
				this.crece(1.2F, 3);
			} else if (va == 4) {
				this.crece(1, 3);
			} else if (this.cual == Senal.ALARMA && LATE.contains(va)) {
				this.crece(1.15F, 2);
			} else if (this.cual == Senal.ALARMA && LATE.contains(va - 3)) {
				this.crece(1, 3);
			} else if (this.cual == Senal.OJO && va % PARPADEA == PARPADEA - 6) {
				this.figura.forma(forma(ESCALA, ESCALA * 0.12F), 2);
			} else if (this.cual == Senal.OJO && va % PARPADEA == PARPADEA - 3) {
				this.crece(1, 3);
			}
			return this.figura.perdida();
		}
	}

	/** La cabeza de un Centinela y la luz de su foco, en Java y en Bedrock. */
	private static final class Cabeza {
		ItemDisplayElement java, haz;
		FigurasBedrock.Ancla bedrock, hazBedrock;
		Aviso aviso;
		float rumbo, puesto, inclinado;
		int gira, hasta, saluda, pita;
		UUID mira;
		/** El foco, en rojo: ya ha dado la alarma por quien tiene delante. */
		boolean alerta;
		/** Quien tiene delante es de la base. */
		boolean amigo;

		void vestir(boolean rota) {
			if (this.java != null) {
				this.java.setItem(centinela(rota ? "atril_cabeza_rota" : this.alerta ? "atril_cabeza_alerta" : "atril_cabeza"));
				this.haz.setItem(rota ? ItemStack.EMPTY : centinela(this.alerta ? "atril_haz_alerta_cristal" : "atril_haz_cristal"));
			}
			if (this.bedrock != null) {
				this.bedrock.con("cual", FigurasBedrock.obra("base/" + (rota ? "atril_cabeza_rota" : this.alerta ? "atril_cabeza_alerta" : "atril_cabeza")));
				this.hazBedrock.con("cual", rota ? 0 : FigurasBedrock.obra("base/" + (this.alerta ? "atril_haz_alerta_cristal" : "atril_haz_cristal")));
			}
		}

		void girar(float cabeceo, int tics) {
			if (Math.abs(Mth.wrapDegrees(this.rumbo - this.puesto)) < 0.5F && Math.abs(cabeceo - this.inclinado) < 0.5F) {
				return; // Sin cambios, el cliente repetiría el último giro desde el principio.
			}
			this.puesto = this.rumbo;
			this.inclinado = cabeceo;
			if (this.java != null) {
				for (ItemDisplayElement e : List.of(this.java, this.haz)) {
					e.setInterpolationDuration(tics);
					e.setLeftRotation(giro(this.rumbo, cabeceo));
					e.startInterpolation();
				}
			}
			if (this.bedrock != null) {
				this.bedrock.con("giro", Mth.wrapDegrees(this.rumbo));
				this.hazBedrock.con("giro", Mth.wrapDegrees(this.rumbo));
			}
			if (this.aviso != null) {
				this.aviso.figura.ir(this.aviso.donde, this.rumbo, 0); // En Bedrock no se vuelve sola hacia quien la mira.
			}
		}

		/** Por encima de la cabeza, si no hay techo: a través de él delataría dónde está. */
		void senalar(ServerLevel nivel, BlockPos p, int t) {
			Senal toca = pirateado(p) ? Senal.PIRATEADO : this.mira == null ? null : this.amigo ? Senal.AMIGO : t < this.pita ? Senal.ALARMA : Senal.OJO;
			if (toca != null && !nivel.getBlockState(p.above(2)).isAir()) {
				toca = null;
			}
			if (toca != null && this.aviso == null) {
				this.aviso = new Aviso(nivel, p, toca, this.rumbo, t);
			} else if (toca != null) {
				this.aviso.ensena(toca, t);
			} else if (this.aviso != null && this.aviso.hasta > t) {
				this.aviso.hasta = Math.min(this.aviso.hasta, t);
			}
			if (this.aviso != null && this.aviso.tick(t)) {
				this.aviso = null;
			}
		}

		/** Da la alarma durante esos tics. */
		void alertar(int t, int tics) {
			this.pita = t + tics;
			if (this.aviso != null && this.aviso.cual == Senal.ALARMA) {
				this.aviso.desde = t;
			}
			if (!this.alerta) {
				this.alerta = true;
				this.vestir(false);
			}
		}

		void quitar() {
			if (this.aviso != null) {
				this.aviso.figura.quitar();
				this.aviso = null;
			}
			this.sinBedrock();
		}

		void sinBedrock() {
			if (this.bedrock != null) {
				this.bedrock.discard();
				this.hazBedrock.discard();
			}
		}
	}

	private static final Map<BlockPos, Cabeza> CABEZAS = new HashMap<>();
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
			Cabeza c = CABEZAS.computeIfAbsent(pos.immutable(), k -> new Cabeza());
			c.java = new ItemDisplayElement();
			c.haz = new ItemDisplayElement();
			c.haz.setBrightness(new Brightness(15, 15));
			c.gira = 0;
			c.rumbo = c.puesto = estado.getValue(MIRA).toYRot();
			c.inclinado = 0;
			for (ItemDisplayElement una : List.of(c.java, c.haz)) {
				una.setOffset(new Vec3(0, EJE_CABEZA - 0.5, 0));
				una.setLeftRotation(giro(c.rumbo, 0));
				h.addElement(una);
			}
			c.vestir(pirateado(pos));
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
		return centinela(pirateado(p) ? "atril_roto" : "atril");
	}

	private static ItemStack centinela(String parte) {
		return modelo(parte, "Centinela");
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
		Cabeza c = CABEZAS.get(p);
		if (c != null) {
			c.mira = null;
			c.alerta = false;
			c.gira = 0;
			c.rumbo = b.mira.toYRot();
			c.vestir(pirateado(p));
			c.girar(0, SIGUE);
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

	/** La cabeza da vueltas mientras no haya nadie a quien vigilar; si lo hay, lo sigue con la mirada. */
	private static void vigilar(ServerLevel nivel, BlockPos p, Cabeza c, int t) {
		if (pirateado(p)) {
			return;
		}
		ServerPlayer j = c.mira != null && t < c.hasta ? nivel.getServer().getPlayerList().getPlayer(c.mira) : null;
		boolean sigue = j != null && j.level() == nivel && j.isAlive();
		if (!sigue && c.mira != null) {
			c.mira = null;
			c.gira = 0;
			if (c.alerta) {
				c.alerta = false;
				c.vestir(false);
			}
		}
		if (sigue) {
			if (t % SIGUE == 0) {
				Vec3 d = j.getEyePosition().subtract(Vec3.atBottomCenterOf(p).add(0, EJE_CABEZA + 5.3 / 16, 0));
				c.rumbo = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
				boolean asiente = c.amigo && t - c.saluda >= ASIENTE && t - c.saluda < LEVANTA;
				c.girar(asiente ? INCLINA : Mth.clamp((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), -INCLINA, INCLINA / 2), SIGUE);
			}
		} else if (t >= c.gira) {
			c.gira = t + CUARTO;
			c.rumbo = Mth.wrapDegrees(c.rumbo + 90);
			if (c.java != null) {
				c.girar(0, CUARTO);
			}
		}
	}

	/** El Centinela se vuelve hacia él durante esos tics. Un extraño va antes que alguien de la base, y, de dos extraños, el que está más cerca. */
	private static void fijar(ServerPlayer j, Bases.Base b, int t, int tics, boolean amigo) {
		Cabeza c = CABEZAS.get(b.sitio());
		if (c == null || Pirateo.abierta(b)) {
			return;
		}
		if (c.mira != null && t < c.hasta && !c.mira.equals(j.getUUID()) && !c.amigo) {
			ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(c.mira);
			if (amigo || otro != null && otro.level() == j.level() && otro.position().distanceToSqr(escudo(b)) < j.position().distanceToSqr(escudo(b))) {
				return;
			}
		}
		c.hasta = Math.max(j.getUUID().equals(c.mira) ? c.hasta : 0, t + tics);
		c.mira = j.getUUID();
		c.amigo = amigo;
		c.saluda = t;
	}

	private static void alertar(Bases.Base b, int t, int tics) {
		Cabeza c = CABEZAS.get(b.sitio());
		if (c != null && !Pirateo.abierta(b)) {
			c.alertar(t, tics);
		}
	}

	/** Ha intentado construir en una base que no es suya: el Centinela se vuelve hacia él, se oye cómo lo enfoca y sale la exclamación. Suena en el hueco, no en el Centinela, para no decirle dónde está. */
	static void observar(ServerPlayer j, Bases.Base b, BlockPos p) {
		int t = CalvosCraft.servidor().getTickCount();
		Integer antes = OBSERVADOS.get(j.getUUID());
		if (Pirateo.abierta(b) || antes != null && t - antes < OTRA_VEZ) {
			return;
		}
		OBSERVADOS.put(j.getUUID(), t);
		// Le llega el bloque que ha tocado: suena en el hueco donde quería poner el suyo.
		Vec3 hueco = Vec3.atBottomCenterOf(j.pick(j.blockInteractionRange(), 1, false) instanceof BlockHitResult m && m.getType() == HitResult.Type.BLOCK ? sitio(j.level(), m) : p);
		fijar(j, b, t, LO_OBSERVA, false);
		alertar(b, t, PITA_OBSERVA);
		suena(j, OBSERVA, SoundEvents.SPYGLASS_USE, hueco, VOLUMEN_OBSERVA);
	}

	/** Al acercarse a un Centinela activo: a su dueño y a sus amigos los mira, asiente y se oye un arpa; a los demás los vigila desde LEJOS, con un ojo encima, y a CERCA da la alarma. Solo lo nota quien lo tiene a la vista: detrás de una pared no lo delata. */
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
		if (lejos > LEJOS || t % BORDE_CADA != 0 || Pirateo.abierta(b) || !aLaVista(j, b, v)) {
			return;
		}
		boolean amigo = Bases.visita(b, j);
		if (!amigo) {
			fijar(j, b, t, LO_PIERDE, false);
		}
		if (a == null || a.base != b || a.fuera) {
			if (lejos > CERCA) {
				return;
			}
			if (a == null || a.base != b) {
				SALUDOS.put(j.getUUID(), a = new Saludo(b, t - SILENCIO));
			}
			a.fuera = false;
			if (amigo) {
				fijar(j, b, t, LO_SALUDA, true);
			}
			if (t - a.sono >= SILENCIO) {
				a.sono = t;
				if (amigo) {
					suena(j, SALUDO, SoundEvents.AMETHYST_BLOCK_RESONATE, v, VOLUMEN_SALUDO);
				} else {
					alarma(j, b, v);
					alertar(b, t, PITA);
				}
			}
		}
	}

	/** La oyen quien se acerca y los de la base que están al lado. */
	private static void alarma(ServerPlayer intruso, Bases.Base b, Vec3 v) {
		for (ServerPlayer j : intruso.level().players()) {
			if (j == intruso || Bases.visita(b, j) && j.position().distanceTo(v) <= OYEN) {
				suena(j, ALARMA, SoundEvents.BELL_BLOCK, v, VOLUMEN_ALARMA);
			}
		}
	}

	private static SoundEvent sonido(String clave) {
		return SoundEvent.createFixedRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, clave), OYEN);
	}

	/** Solo lo oye él. @param normal el de Minecraft, para quien juega en Java sin los gráficos */
	private static void suena(ServerPlayer j, SoundEvent cual, SoundEvent normal, Vec3 v, float volumen) {
		Holder<SoundEvent> s = PaqueteRecursos.tiene(j) || Bedrock.es(j) ? Holder.direct(cual) : BuiltInRegistries.SOUND_EVENT.wrapAsHolder(normal);
		j.connection.send(new ClientboundSoundPacket(s, SoundSource.BLOCKS, v.x, v.y, v.z, volumen, 1, 0));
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
		if (cual == Cual.ATRIL) {
			Cabeza c = CABEZAS.computeIfAbsent(p.immutable(), k -> new Cabeza());
			if (c.bedrock == null || c.bedrock.isRemoved() || c.hazBedrock.isRemoved()) {
				c.sinBedrock();
				c.bedrock = new FigurasBedrock.Ancla(nivel, "obra").con("giro", mira.toYRot());
				c.hazBedrock = new FigurasBedrock.Ancla(nivel, "obra").con("giro", mira.toYRot());
				c.vestir(pirateado(p));
				c.bedrock.poner(suelo.x, suelo.y + EJE_CABEZA, suelo.z);
				c.hazBedrock.poner(suelo.x, suelo.y + EJE_CABEZA, suelo.z);
			}
		}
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
		Cabeza c = CABEZAS.remove(pos);
		if (c != null) {
			c.quitar();
		}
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
		OBSERVADOS.remove(id);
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
		CABEZAS.forEach((p, c) -> {
			if (nivel.isPositionEntityTicking(p)) {
				c.senalar(nivel, p, t);
			}
		});
		if (t % CADA != 0) {
			return;
		}
		CABEZAS.forEach((p, c) -> {
			if (nivel.isPositionEntityTicking(p)) {
				vigilar(nivel, p, c, t);
			}
		});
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
				for (String modelo : e.cual == Cual.ATRIL ? List.of("atril", "atril_cabeza") : List.of("torreta", "ballesta")) {
					Entity una = Bedrock.es(j) ? new FigurasBedrock.Ancla(j.level(), "obra", x -> x.getUUID().equals(id)).con("cual", FigurasBedrock.obra("base/" + modelo)) : new Muestra(j.level(), id, modelo);
					una.setPos(Vec3.atBottomCenterOf(p));
					Vida.pasajera(j.level(), una);
					e.muestra.add(una);
				}
			}
			float rumbo = j.getDirection().getOpposite().toYRot();
			for (int i = 0; i < e.muestra.size(); i++) {
				Entity una = e.muestra.get(i);
				Vec3 donde = Vec3.atBottomCenterOf(p).add(0, i * (e.cual == Cual.ATRIL ? EJE_CABEZA : EJE), 0);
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
		if (Bedrock.es(j) && muros != null) {
			double medio = lado / 2.0, alto = j.getY() + 1.6;
			muros.poner(j.getUUID(), "calvoscraft:borde_x", x + medio, alto, z);
			muros.poner(j.getUUID(), "calvoscraft:borde_x", x + medio, alto, z + lado);
			muros.poner(j.getUUID(), "calvoscraft:borde_z", x, alto, z + medio);
			muros.poner(j.getUUID(), "calvoscraft:borde_z", x + lado, alto, z + medio);
			return;
		}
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
