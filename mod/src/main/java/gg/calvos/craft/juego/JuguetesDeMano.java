package gg.calvos.craft.juego;

import com.mojang.datafixers.util.Pair;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.EntityAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Maqueta;
import gg.calvos.craft.ciudad.Suceso;
import gg.calvos.craft.ciudad.Sucesos;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Los juguetes pequeños de Gus que salen de la mano. La regla común está en {@link Suelto}; las tallas de Bedrock, en obras() de herramientas/generar_bedrock.py, tienen que ser las de aquí. */
final class JuguetesDeMano {
	private JuguetesDeMano() {
	}

	/** Si se le puede gastar una broma: ni en combate ni en una partida. */
	private static boolean bromas(ServerPlayer q) {
		return q.isAlive() && !q.isSpectator() && Sesion.iniciada(q) && !Juegos.juega(q) && !Combate.enCombate(q);
	}

	private static Quaternionf quieto() {
		return new Quaternionf();
	}

	// --- Avión de papel --------------------------------------------------------------------------------------------------

	/** Sale recto, da la vuelta y vuelve a la mano, inclinándose en las curvas. */
	static final class Avion extends Suelto {
		private static final float ESCALA = 0.6F;
		private static final int IDA = 22, CANSADO = 220;
		private Vec3 p;
		private float rumbo, cabeceo, ladeo;
		private boolean vuelve;

		Avion(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected String empezar() {
			this.p = this.mano();
			this.rumbo = this.j.getYRot();
			this.cabeceo = Math.clamp(this.j.getXRot() - 7, -50, 40);
			if (this.choca(this.j.getEyePosition(), this.p.add(this.j.getLookAngle())).getType() != HitResult.Type.MISS) {
				return "Aquí no tiene sitio para volar";
			}
			this.piezas.add(new Maqueta(this.nivel, "arma/avion", "arma/avion", this.p, this.rumbo, this.cabeceo, Maqueta.forma(quieto(), ESCALA), 2));
			this.nivel.playSound(null, this.j.blockPosition(), SoundEvents.EGG_THROW, SoundSource.PLAYERS, 0.5F, 1.5F);
			return null;
		}

		@Override
		protected boolean seguir() {
			this.vuelve |= this.t > IDA;
			float giro = 0;
			if (this.vuelve) {
				Vec3 falta = this.mano().subtract(this.p);
				if (falta.length() < 1.1 || this.t > CANSADO) {
					this.nivel.playSound(null, this.j.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.35F, 1.4F);
					return false;
				}
				// Gira cada vez más cerrado: así nunca se queda dando vueltas alrededor.
				float puede = 7 + (this.t - IDA) * 0.12F;
				giro = Math.clamp(Mth.wrapDegrees(rumbo(falta) - this.rumbo), -puede, puede);
				this.rumbo += giro;
				this.cabeceo += Math.clamp(cabeceo(falta) - this.cabeceo, -4, 4);
			} else {
				this.cabeceo += this.cabeceo < 2 ? 0.7F : 0; // Planea: poco a poco baja el morro.
			}
			this.ladeo += (Math.clamp(giro * 5, -50, 50) - this.ladeo) * 0.35F;
			Vec3 sigue = this.p.add(Vec3.directionFromRotation(this.cabeceo, this.rumbo).scale(this.vuelve ? 0.62 : 0.8));
			if (this.choca(this.p, sigue).getType() != HitResult.Type.MISS) {
				if (this.vuelve && this.t > IDA + 6) {
					this.nivel.sendParticles(ParticleTypes.POOF, this.p.x, this.p.y, this.p.z, 4, 0.1, 0.1, 0.1, 0.02);
					this.recoger("&e" + this.objeto.nombre() + " &7· &fha vuelto a tu inventario");
					return true;
				}
				// Rebota y vuelve antes de tiempo.
				this.vuelve = true;
				this.t = Math.max(this.t, IDA);
				this.rumbo = rumbo(this.mano().subtract(this.p));
				this.cabeceo = -8;
				this.nivel.playSound(null, BlockPos.containing(this.p), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.6F, 1.6F);
				sigue = this.p;
			}
			this.p = sigue;
			this.piezas.getFirst().ir(this.p, this.rumbo, this.cabeceo);
			this.piezas.getFirst().forma(Maqueta.forma(quieto().rotateZ(this.ladeo * Mth.DEG_TO_RAD), ESCALA), 2);
			return true;
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}

	// --- Cojín pedorro -----------------------------------------------------------------------------------------------------

	static final class Cojin extends Suelto {
		private static final float ESCALA = 0.5F;
		private Vec3 p;
		private boolean pisado;
		private int hasta;

		Cojin(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected String empezar() {
			Vec3 s = this.suelo(4);
			if (s == null) {
				return "Mira al suelo para dejarlo";
			}
			this.p = s.add(0, 0.15, 0);
			this.piezas.add(new Maqueta(this.nivel, "arma/cojin", "arma/cojin", this.p, this.j.getYRot() + 180, -90, hinchado(1), 0));
			this.nivel.playSound(null, BlockPos.containing(this.p), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.8F, 0.8F);
			return null;
		}

		/** Tumbado, lo alto es el fondo del modelo. */
		private static com.mojang.math.Transformation hinchado(float cuanto) {
			float ancho = ESCALA * (1 + (1 - cuanto) * 0.18F);
			return Maqueta.forma(0, 0, -0.14F * (1 - cuanto), quieto(), ancho, ancho, ESCALA * cuanto);
		}

		@Override
		protected boolean seguir() {
			AABB encima = new AABB(this.p.x - 0.36, this.p.y - 0.2, this.p.z - 0.36, this.p.x + 0.36, this.p.y + 0.35, this.p.z + 0.36);
			boolean pisan = !this.nivel.getEntitiesOfClass(LivingEntity.class, encima, e -> e.isAlive() && !e.isSpectator() && e.getY() > this.p.y - 0.3).isEmpty();
			if (pisan != this.pisado && (pisan || this.t >= this.hasta)) {
				this.pisado = pisan;
				this.piezas.getFirst().forma(hinchado(pisan ? 0.3F : 1), pisan ? 2 : 12);
				if (pisan && this.t >= this.hasta) {
					this.hasta = this.t + 20;
					Sucesos.pedo(this.j, this.p);
					sonar(this.nivel, this.p, "pedo_" + this.nivel.getRandom().nextInt(3), 1, 0.92F + this.nivel.getRandom().nextFloat() * 0.16F, SoundEvents.SLIME_BLOCK_BREAK, 0.6F);
					this.nivel.sendParticles(new DustParticleOptions(0xA9B85C, 1.3F), this.p.x, this.p.y + 0.15, this.p.z, 9, 0.25, 0.08, 0.25, 0);
				}
			}
			if (this.t % 20 == 0 && this.choca(this.p, this.p.add(0, -0.5, 0)).getType() == HitResult.Type.MISS) {
				this.recoger("&e" + this.objeto.nombre() + " &7· &fha vuelto a tu inventario"); // Han quitado el bloque.
			}
			return true;
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}

	// --- Balón de playa -----------------------------------------------------------------------------------------------------

	static final class Balon extends Suelto {
		private static final double R = 0.42;
		private static final float ESCALA = 0.7F;
		private Vec3 p, v;
		private Quaternionf vuelta = new Quaternionf();
		private Entity zona;
		private float rodado;
		private int espera, suena;

		Balon(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		private AABB caja(Vec3 c) {
			return new AABB(c.x - R, c.y - R, c.z - R, c.x + R, c.y + R, c.z + R);
		}

		@Override
		protected String empezar() {
			Vec3 ojos = this.j.getEyePosition(), mira = this.j.getLookAngle();
			this.p = ojos.add(mira.scale(1.2)).add(0, -0.2, 0);
			if (this.choca(ojos, this.p).getType() != HitResult.Type.MISS || !this.nivel.noCollision(this.caja(this.p))) {
				return "Aquí no cabe";
			}
			this.v = mira.scale(0.45).add(0, 0.18, 0);
			this.piezas.add(new Maqueta(this.nivel, "arma/balon", "arma/balon", this.p, 0, 0, Maqueta.forma(this.vuelta, ESCALA), 2));
			// Que nadie se esconda detrás de él en una pelea: para quien está en una, no hay nada que golpear.
			this.zona = Maqueta.zona(this.nivel, this.p.subtract(0, R, 0), 0.95F, 0.95F, ETIQUETA, JuguetesDeMano::bromas);
			this.bote(0.6F);
			return null;
		}

		private void bote(float fuerza) {
			if (this.t >= this.suena) {
				this.suena = this.t + 4;
				sonar(this.nivel, this.p, "balon", Math.clamp(fuerza, 0.15F, 1), 0.95F + this.nivel.getRandom().nextFloat() * 0.1F, SoundEvents.SLIME_BLOCK_FALL, 1.5F);
			}
		}

		@Override
		protected boolean seguir() {
			boolean agua = this.nivel.getFluidState(BlockPos.containing(this.p.x, this.p.y - R * 0.4, this.p.z)).is(FluidTags.WATER);
			this.v = this.v.add(0, agua ? 0.05 : -0.042, 0).scale(agua ? 0.9 : 0.985);
			for (ServerPlayer q : this.nivel.players()) {
				double x = this.p.x - q.getX(), z = this.p.z - q.getZ(), lejos = Math.hypot(x, z);
				if (lejos < R + 0.35 && this.p.y + R > q.getY() && this.p.y - R < q.getY() + q.getBbHeight() && bromas(q)) {
					double anda = Math.min(0.5, q.getKnownMovement().horizontalDistance());
					Vec3 sale = lejos < 0.05 ? delante(q.getYRot()) : new Vec3(x / lejos, 0, z / lejos);
					this.v = this.v.add(sale.scale(0.05 + anda * 0.9)).add(0, anda * 0.5, 0);
				}
			}
			if (this.v.length() > 1.2) {
				this.v = this.v.normalize().scale(1.2);
			}
			Vec3 anda = Entity.collideBoundingBox(CollisionContext.empty(), this.v, this.caja(this.p), this.nivel, List.of());
			boolean x = Math.abs(anda.x - this.v.x) > 1.0E-5, y = Math.abs(anda.y - this.v.y) > 1.0E-5, z = Math.abs(anda.z - this.v.z) > 1.0E-5;
			double golpe = Math.max(x ? Math.abs(this.v.x) : 0, Math.max(y ? Math.abs(this.v.y) : 0, z ? Math.abs(this.v.z) : 0));
			if (golpe > 0.16) {
				this.bote((float) golpe * 1.4F);
			}
			boolean suelo = y && this.v.y < 0;
			this.v = new Vec3(x ? -this.v.x * 0.7 : this.v.x, y ? Math.abs(this.v.y) < 0.13 ? 0 : -this.v.y * 0.74 : this.v.y, z ? -this.v.z * 0.7 : this.v.z);
			if (suelo) {
				this.v = this.v.multiply(0.965, 1, 0.965);
			}
			if (anda.lengthSqr() < 1.0E-6) {
				return true;
			}
			this.p = this.p.add(anda);
			double largo = anda.horizontalDistance();
			if (largo > 0.002) {
				// Rueda sobre el eje que queda de través.
				this.vuelta = new Quaternionf().rotationAxis((float) (largo / R), (float) (anda.z / largo), 0, (float) (-anda.x / largo)).mul(this.vuelta).normalize();
				this.rodado = Mth.wrapDegrees(this.rodado + (float) largo * 70);
			}
			this.piezas.getFirst().enBedrock(0, this.rodado).ir(this.p, 0, 0);
			this.piezas.getFirst().forma(Maqueta.forma(this.vuelta, ESCALA), 2);
			this.zona.setPos(this.p.subtract(0, R, 0));
			this.zona.needsSync |= this.t % 2 == 0;
			return true;
		}

		@Override
		protected void tocar(ServerPlayer quien, Entity cual, boolean golpe) {
			if (this.t < this.espera) {
				return;
			}
			this.espera = this.t + 4;
			Vec3 mira = quien.getLookAngle();
			this.v = new Vec3(mira.x * 0.72, Math.max(0.3, mira.y * 0.6 + 0.34), mira.z * 0.72);
			this.bote(1);
		}

		@Override
		protected List<Entity> zonas() {
			return List.of(this.zona);
		}

		@Override
		protected void alTerminar() {
			this.zona.discard();
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}

	// --- Caja sorpresa -------------------------------------------------------------------------------------------------------

	/** Dos segundos y medio de cajita de música, y después el guante. */
	static final class Caja extends Suelto {
		private static final int CAJITA = 50, ABIERTA = 50;
		private static final double LLEGA = 4;

		Caja(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected String empezar() {
			sonar(this.nivel, this.j.getEyePosition(), "cajita", 1, 1, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2F);
			return null;
		}

		@Override
		protected boolean seguir() {
			if (!this.enMano()) {
				this.cortar("cajita");
				return false;
			}
			if (this.t == CAJITA) {
				this.saltar();
			}
			return this.t < CAJITA + ABIERTA;
		}

		private void saltar() {
			Sucesos.pasa(this.j, Suceso.SUSTO);
			Vec3 ojos = this.j.getEyePosition(), mira = this.j.getLookAngle(), sale = this.mano().add(mira.scale(0.5));
			sonar(this.nivel, sale, "guante", 1, 1, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8F);
			this.nivel.sendParticles(ParticleTypes.CRIT, sale.x, sale.y, sale.z, 14, 0.15, 0.15, 0.15, 0.4);
			ServerPlayer toca = null;
			double cerca = LLEGA;
			for (ServerPlayer q : this.nivel.players()) {
				Vec3 falta = q.getEyePosition().add(0, -0.3, 0).subtract(ojos);
				if (q != this.j && falta.length() < cerca && falta.normalize().dot(mira) > 0.75 && bromas(q) && q.hasLineOfSight(this.j)) {
					toca = q;
					cerca = falta.length();
				}
			}
			if (toca != null) {
				// Solo se le mueve la vista: ni daño ni empujón.
				toca.connection.send(new ClientboundHurtAnimationPacket(toca.getId(), Mth.wrapDegrees(rumbo(toca.position().subtract(this.j.position())) - toca.getYRot() + 90)));
				Vec3 cara = toca.getEyePosition();
				this.nivel.sendParticles(ParticleTypes.CRIT, cara.x, cara.y, cara.z, 18, 0.2, 0.2, 0.2, 0.35);
				decir(toca, "&e" + this.j.getScoreboardName() + " &fte ha dado un guantazo de mentira");
				decir(this.j, "&f¡Guantazo a &e" + toca.getScoreboardName() + "&f!");
			}
		}

		@Override
		protected boolean clic() {
			return true;
		}

		@Override
		protected boolean otroEnMano() {
			return this.t >= CAJITA;
		}

		@Override
		protected Vec3 donde() {
			return this.j.position();
		}
	}

	// --- Tarta de nata ----------------------------------------------------------------------------------------------------------

	static final class Tarta extends Suelto {
		private static final float ESCALA = 0.6F;
		private static final int CADUCA = 60;
		private Vec3 p, v;

		Tarta(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected String empezar() {
			Vec3 mira = this.j.getLookAngle();
			this.p = this.j.getEyePosition().add(mira.scale(0.6)).add(0, -0.15, 0);
			this.v = mira.scale(0.95).add(0, 0.1, 0);
			this.piezas.add(new Maqueta(this.nivel, "arma/tarta_nata", "arma/tarta_nata", this.p, this.j.getYRot(), 0, this.volcada(), 2));
			this.nivel.playSound(null, this.j.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.7F, 0.7F);
			return null;
		}

		/** La nata, por delante. */
		private com.mojang.math.Transformation volcada() {
			return Maqueta.forma(quieto().rotateX((50 + this.t * 5) * Mth.DEG_TO_RAD), ESCALA);
		}

		@Override
		protected boolean seguir() {
			this.v = this.v.add(0, -0.045, 0);
			Vec3 sigue = this.p.add(this.v);
			HitResult pared = this.choca(this.p, sigue);
			Vec3 fin = pared.getType() == HitResult.Type.MISS ? sigue : pared.getLocation();
			for (ServerPlayer q : this.nivel.players()) {
				if (q != this.j && !q.isSpectator() && q.isAlive() && (q.getBoundingBox().inflate(0.3).contains(this.p) || q.getBoundingBox().inflate(0.3).clip(this.p, fin).isPresent())) {
					this.estampar(q.getEyePosition());
					if (bromas(q) && ponerNata(q)) {
						decir(q, "&e" + this.j.getScoreboardName() + " &fte ha estampado una tarta en la cara");
						decir(this.j, "&f¡En toda la cara de &e" + q.getScoreboardName() + "&f!");
					}
					return false;
				}
			}
			Vec3 cara = Sucesos.tartazo(this.j, this.p, fin);
			if (cara != null) {
				this.estampar(cara);
				return false;
			}
			if (pared.getType() != HitResult.Type.MISS || this.t > CADUCA) {
				this.estampar(fin);
				return false;
			}
			this.p = sigue;
			this.piezas.getFirst().ir(this.p, this.j.getYRot(), 0);
			this.piezas.getFirst().forma(this.volcada(), 2);
			return true;
		}

		private void estampar(Vec3 donde) {
			sonar(this.nivel, donde, "tartazo", 1, 0.95F + this.nivel.getRandom().nextFloat() * 0.1F, SoundEvents.SLIME_BLOCK_PLACE, 0.8F);
			this.nivel.sendParticles(ParticleTypes.ITEM_SNOWBALL, donde.x, donde.y, donde.z, 16, 0.2, 0.2, 0.2, 0.12);
			this.nivel.sendParticles(new DustParticleOptions(0xFFF8EA, 1.8F), donde.x, donde.y, donde.z, 14, 0.28, 0.28, 0.28, 0);
			this.nivel.sendParticles(new DustParticleOptions(0xE8273F, 1.2F), donde.x, donde.y, donde.z, 4, 0.2, 0.2, 0.2, 0);
		}

		@Override
		protected boolean clic() {
			return true;
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}

	/** Lo que dura la nata en la cara, y cada cuánto se le puede poner a la misma persona. */
	private static final int NATA = 100, RESPIRO = 600;
	private static final Map<UUID, Cara> CARAS = new HashMap<>();
	private static final Map<UUID, Integer> LIMPIOS = new HashMap<>();

	private static boolean ponerNata(ServerPlayer q) {
		int ahora = CalvosCraft.servidor().getTickCount();
		if (LIMPIOS.getOrDefault(q.getUUID(), 0) > ahora) {
			return false;
		}
		LIMPIOS.put(q.getUUID(), ahora + RESPIRO);
		CARAS.put(q.getUUID(), new Cara(q, ahora + NATA));
		enBedrock(q, Botonera.con(new ItemStack(Items.PAPER), "arma/nata"));
		return true;
	}

	/** Los de Bedrock la ven como si fuera un casco. */
	private static void enBedrock(ServerPlayer q, ItemStack casco) {
		for (ServerPlayer quien : PlayerLookup.tracking(q)) {
			if (Bedrock.es(quien)) {
				quien.connection.send(new ClientboundSetEquipmentPacket(q.getId(), List.of(Pair.of(EquipmentSlot.HEAD, casco))));
			}
		}
	}

	static void tickCaras() {
		if (CARAS.isEmpty()) {
			return;
		}
		int ahora = CalvosCraft.servidor().getTickCount();
		CARAS.values().removeIf(c -> {
			if (c.hasta > ahora && c.de.isAlive() && !c.de.isRemoved() && !c.de.isInvisible() && c.de.level() == c.mundo && !Juegos.juega(c.de)) {
				c.mirar();
				return false;
			}
			c.destroy();
			if (!c.de.isRemoved()) {
				enBedrock(c.de, c.de.getItemBySlot(EquipmentSlot.HEAD));
				Vec3 p = c.de.getEyePosition();
				c.de.level().sendParticles(ParticleTypes.ITEM_SNOWBALL, p.x, p.y, p.z, 8, 0.2, 0.2, 0.2, 0.05);
			}
			return true;
		});
		if (LIMPIOS.size() > 64) {
			LIMPIOS.values().removeIf(x -> x < ahora);
		}
	}

	/** La nata, pegada a la cabeza: mira a donde mira quien la lleva. Solo existe en las pantallas de los demás. */
	private static final class Cara extends ElementHolder {
		/** Un punto del dibujo de un jugador, en bloques, y a qué altura tiene el cuello, en puntos. */
		private static final float PUNTO = 0.9375F / 16, CUELLO = 24, ESCALA = 0.72F * 0.9375F;
		private final ServerPlayer de;
		private final net.minecraft.world.level.Level mundo;
		private final int hasta;
		private final ItemDisplayElement pieza;

		Cara(ServerPlayer de, int hasta) {
			this.de = de;
			this.mundo = de.level();
			this.hasta = hasta;
			ItemStack i = new ItemStack(Items.PAPER);
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "arma/nata"));
			this.pieza = new ItemDisplayElement(i);
			this.pieza.setItemDisplayContext(ItemDisplayContext.NONE);
			this.pieza.setScale(new Vector3f(ESCALA));
			this.pieza.setViewRange(0.6F);
			this.pieza.setTeleportDuration(1);
			this.pieza.setInterpolationDuration(1);
			this.pieza.ignorePositionUpdates();
			this.mirar();
			this.addPassengerElement(this.pieza);
			EntityAttachment.ofTicking(this, de);
			for (ServerPlayer quien : PlayerLookup.tracking(de)) {
				if (this.getWatchingPlayers().contains(quien.connection)) {
					quien.connection.send(new ClientboundSetPassengersPacket(de));
				}
			}
		}

		void mirar() {
			boolean baja = this.de.isCrouching();
			float sube = this.de.getXRot() * Mth.DEG_TO_RAD;
			this.pieza.setYaw(this.de.getYHeadRot());
			this.pieza.setLeftRotation(new Quaternionf().rotateX(sube));
			this.pieza.setTranslation(new Vector3f(0, 4 * PUNTO, 0).rotateX(sube).add(0, (CUELLO - (baja ? 4.2F : 0)) * PUNTO - this.de.getDimensions(baja ? Pose.CROUCHING : Pose.STANDING).height(), 0));
			this.pieza.startInterpolationIfDirty();
		}

		@Override
		public boolean startWatching(ServerGamePacketListenerImpl c) {
			return c.player != this.de && PaqueteRecursos.tiene(c.player) && !Bedrock.es(c.player) && super.startWatching(c);
		}
	}

	// --- Cometa ---------------------------------------------------------------------------------------------------------------------

	static final class Cometa extends Suelto {
		private static final float ESCALA = 0.9F;
		private static final double ALTA = 5, LEJOS_DE_LA_MANO = 6;
		private Vec3 p;
		private float rumbo;
		private int tapada;
		private Maqueta.Hilo hilo;

		Cometa(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected String empezar() {
			Vec3 ojos = this.j.getEyePosition();
			if (this.techo(ojos, ALTA + 2) < ALTA + 1.9) {
				return "Necesitas cielo abierto para volarla";
			}
			this.rumbo = this.j.getYRot();
			this.p = this.mano().add(delante(this.rumbo)).add(0, 0.5, 0);
			this.piezas.add(new Maqueta(this.nivel, "arma/cometa_tiburon", "arma/cometa_tiburon", this.p, this.rumbo + 180, 20, Maqueta.forma(quieto(), ESCALA), 3));
			this.hilo = new Maqueta.Hilo(this.nivel, this.p, this.j, ETIQUETA);
			this.nivel.playSound(null, this.j.blockPosition(), SoundEvents.ARMOR_EQUIP_ELYTRA.value(), SoundSource.PLAYERS, 0.8F, 1.3F);
			return null;
		}

		@Override
		protected boolean seguir() {
			this.rumbo += Mth.wrapDegrees(this.j.getYRot() - this.rumbo) * 0.05F;
			double lado = Math.sin(this.t * 0.06) * 1.3 + Math.sin(this.t * 0.023) * 0.8;
			Vec3 va = this.j.getEyePosition().add(delante(this.rumbo).scale(LEJOS_DE_LA_MANO)).add(delante(this.rumbo + 90).scale(lado)).add(0, ALTA + Math.sin(this.t * 0.09) * 0.5, 0);
			this.p = this.p.add(va.subtract(this.p).scale(Math.min(0.12, 0.02 + this.t * 0.002)));
			Vec3 falta = this.j.getEyePosition().subtract(this.p);
			// La cara, hacia quien la vuela; y se ladea con el viento.
			this.piezas.getFirst().ir(this.p, rumbo(falta), Math.clamp(cabeceo(falta) * 0.8F, 5, 55));
			this.piezas.getFirst().forma(Maqueta.forma(quieto().rotateZ((float) Math.cos(this.t * 0.06) * 0.28F), ESCALA), 3);
			this.hilo.ir(this.p);
			if (this.t % 47 == 0) {
				this.nivel.playSound(null, this.p.x, this.p.y, this.p.z, SoundEvents.ARMOR_EQUIP_ELYTRA.value(), SoundSource.PLAYERS, 0.5F, 1.5F);
			}
			if (this.t % 10 == 0) {
				this.tapada = this.choca(this.j.getEyePosition(), this.p).getType() == HitResult.Type.MISS ? 0 : this.tapada + 1;
				if (this.tapada > 4) {
					this.recoger("&e" + this.objeto.nombre() + " &7· &fha vuelto a tu inventario: necesita cielo abierto");
				}
			}
			return true;
		}

		@Override
		protected boolean lleva() {
			return this.enMano();
		}

		@Override
		protected void alTerminar() {
			this.hilo.quitar();
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}
}
