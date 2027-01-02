package gg.calvos.craft.ciudad;

import com.mojang.datafixers.util.Pair;
import eu.pb4.polymer.core.api.entity.PolymerEntity;
import eu.pb4.polymer.core.api.entity.PolymerEntityUtils;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/**
 * La figura de quien manda a los demás: los jefes de las mazmorras y el capitán de la guardia. Es una {@link Criatura} con el cuerpo, la ropa y el arma que les dibuja Minecraft,
 * pero con codos, rodillas y movimientos propios. Quien pelea sigue siendo la criatura del juego, con todo lo que lleva puesto: a quien ve la figura se le manda sin dibujar.
 * Quien juega en Java sin nuestros modelos ve la de siempre.
 */
public final class Mandamas implements PolymerEntity {
	/** Dónde van, en lo que se manda de una criatura, las marcas de si arde, si se ve o si brilla, y estas dos últimas. */
	private static final int MARCAS = 0, INVISIBLE = 0x20, BRILLA = 0x40;
	/** Los tics que tarda en caer su golpe desde que lo empieza, y cuánto puede haberse apartado quien lo recibe. */
	private static final int GOLPE = 5;
	private static final double ALCANCE = 0.6;
	/** Cuánto se levanta su nombre, y desde dónde se lee el que no está siempre a la vista, en tramos de 64 bloques. */
	private static final float NOMBRE = 0.3F, DE_CERCA = 0.16F;
	/** El fondo que pone el juego a los nombres. */
	private static final int FONDO = 0x40000000;

	private static final Map<Entity, Mandamas> TODOS = new IdentityHashMap<>();

	private final ServerLevel nivel;
	private final Mob de;
	private final Criatura figura;
	/** Sus golpes, que van por turnos. */
	private final List<String> golpes;
	private Adorno.Letrero nombre;
	/** A quién va el golpe que ha empezado, los tics que le quedan para caer y si es ahora. */
	private Entity pega;
	private int falta;
	private boolean cae;
	private int turno;
	/** Los tics que aún tarda en acabar lo que hace parado, y los que lleva vencido. */
	private int parado, vencido;

	/** Antes de que entre en el mundo. @param cual su archivo en calvoscraft/esqueletos @param contorno si se ve a través de las paredes, como con el efecto de brillar @param golpes los gestos con los que ataca */
	public Mandamas(ServerLevel nivel, String cual, Mob de, boolean contorno, String... golpes) {
		this.nivel = nivel;
		this.de = de;
		this.golpes = List.of(golpes);
		PolymerEntityUtils.setPolymerEntity(de, this);
		this.figura = new Criatura(nivel, cual, de, Adorno::conGraficos).sinFarola();
		if (contorno) {
			this.figura.contorno();
		}
		TODOS.put(de, this);
	}

	public static void registrar() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
			Mandamas m = TODOS.get(victima);
			if (m != null && dano > 0) {
				m.figura.encajar();
			}
		});
	}

	// --- Lo que se manda de la criatura del juego ------------------------------------------------------------------------

	@Override
	public EntityType<?> getPolymerEntityType(PacketContext a) {
		return this.de.getType();
	}

	/** En Bedrock se ve la figura, que recibe los golpes por ella. */
	@Override
	public boolean sendPacketsTo(ServerPlayer j) {
		return !Adorno.esBedrock(j);
	}

	@Override
	public void modifyRawTrackedData(List<SynchedEntityData.DataValue<?>> datos, ServerPlayer j, boolean primera) {
		if (!Adorno.conGraficos(j)) {
			return;
		}
		int i = 0;
		while (i < datos.size() && datos.get(i).id() != MARCAS) {
			i++;
		}
		if (i < datos.size()) {
			datos.set(i, marcas((byte) datos.get(i).value()));
		} else if (primera) {
			datos.add(marcas(0));
		}
	}

	private static SynchedEntityData.DataValue<Byte> marcas(int las) {
		return new SynchedEntityData.DataValue<>(MARCAS, EntityDataSerializers.BYTE, (byte) (las & ~BRILLA | INVISIBLE));
	}

	@Override
	public List<Pair<EquipmentSlot, ItemStack>> getPolymerVisibleEquipment(List<Pair<EquipmentSlot, ItemStack>> lleva, ServerPlayer j) {
		return Adorno.conGraficos(j) ? lleva.stream().map(p -> Pair.of(p.getFirst(), ItemStack.EMPTY)).toList() : lleva;
	}

	/** El humo de al desaparecer sale cuando se va la figura, que tarda más en caer. */
	@Override
	public void onEntityPacketSent(Consumer<Packet<?>> manda, Packet<?> que) {
		if (!(que instanceof ClientboundEntityEventPacket e && e.getEventId() == EntityEvent.POOF)) {
			manda.accept(que);
		}
	}

	// --- Lo que hace -----------------------------------------------------------------------------------------------------

	/** Lo hace una vez, parado en el sitio y sin atacar mientras tanto. @param tics los que se queda quieto: puede acabar el gesto ya andando */
	public void haz(String gesto, int tics) {
		this.pega = null;
		this.parado = tics;
		this.de.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, tics, 9, false, false));
		this.figura.una(gesto, 1);
	}

	/** Va a golpear: empieza el gesto, y el golpe cae cuando lo marca. @return si no es todavía */
	public static boolean amaga(Mob de, Entity a) {
		Mandamas m = TODOS.isEmpty() ? null : TODOS.get(de);
		if (m == null || m.cae) {
			return false;
		}
		if (m.pega == null && m.parado <= 0) {
			m.pega = a;
			m.falta = GOLPE;
			String gesto = m.golpes.get(m.turno++ % m.golpes.size());
			m.figura.una(gesto, m.figura.esqueleto().marca(gesto, "golpe") * 20 / GOLPE);
		}
		return true;
	}

	private void golpear() {
		Entity a = this.pega;
		this.pega = null;
		if (a.isAlive() && a.level() == this.nivel && this.de.getBoundingBox().inflate(ALCANCE).inflate(0.8, 0, 0.8).intersects(a.getBoundingBox()) && this.de.hasLineOfSight(a)) {
			this.cae = true;
			this.de.doHurtTarget(this.nivel, a);
			this.cae = false;
		}
	}

	/** Una vez por tic, después de que se muevan las criaturas. */
	public static void tick() {
		if (!TODOS.isEmpty()) {
			// Al golpear, una armadura con espinas puede vencerlo.
			List.copyOf(TODOS.values()).stream().filter(m -> !m.sigue()).forEach(Mandamas::quitar);
		}
	}

	private boolean sigue() {
		if (!this.de.isDeadOrDying()) {
			if (this.de.isRemoved()) { // Se ha ido, sin que nadie lo venza.
				return false;
			}
			this.parado--;
			if (this.pega != null && --this.falta <= 0) {
				this.golpear();
			}
			this.figura.mirar(this.de.getTarget());
			this.nombrar();
		} else if (this.vencido++ == 0) {
			this.figura.mirar(null);
			this.figura.gesto("muere", 1);
			if (this.nombre != null) {
				this.nombre.discard();
			}
		} else if (this.vencido > this.figura.esqueleto().dura("muere") * 20) {
			this.nivel.sendParticles(ParticleTypes.POOF, this.figura.x(), this.figura.y() + 0.3, this.figura.z(), 20, 0.5, 0.2, 0.5, 0.02);
			return false;
		}
		this.figura.llevar(this.de.getX(), this.de.getY(), this.de.getZ(), this.de.yBodyRot);
		this.figura.tick();
		return true;
	}

	/** A una criatura que no se dibuja, el juego tampoco le pone el nombre. En Bedrock, la figura lleva también sus etiquetas: por ellas se sabe si se la puede atacar. */
	private void nombrar() {
		if (this.nombre != null || this.de.getCustomName() == null) {
			return;
		}
		this.de.entityTags().forEach(this.figura.deBedrock()::addTag);
		boolean siempre = this.de.isCustomNameVisible();
		this.nombre = new Adorno.Letrero(this.nivel, this.de.getCustomName(), 1000, FONDO, Adorno::conGraficos);
		this.nombre.setTransformation(Adorno.forma(0, this.figura.esqueleto().alto + NOMBRE, 0, new Quaternionf(), 1));
		this.nombre.setViewRange(siempre ? 1 : DE_CERCA);
		this.nombre.setWidth(2);
		this.nombre.setHeight(this.figura.esqueleto().alto + 1);
		this.nombre.setPos(this.de.position());
		Vida.pasajera(this.nivel, this.nombre);
		this.figura.montar(this.nombre);
		this.figura.deBedrock().setCustomName(this.de.getCustomName());
		this.figura.deBedrock().setCustomNameVisible(siempre);
	}

	private void quitar() {
		TODOS.remove(this.de);
		this.figura.quitar();
		if (this.nombre != null) {
			this.nombre.discard();
		}
	}

	/** Al parar el servidor. */
	public static void retirar() {
		List.copyOf(TODOS.values()).forEach(Mandamas::quitar);
	}
}
