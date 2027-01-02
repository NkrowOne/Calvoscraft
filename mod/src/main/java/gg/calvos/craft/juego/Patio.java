package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Mandamas;
import gg.calvos.craft.ciudad.Utileria;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que comparten las peleas del patio de la fortaleza: las cuatro puertas, la tropa que entra por ellas, el equipo prestado y las reglas del daño.
 * Los jefes y el orden de cada pelea están en {@link Fortaleza} (el Rey Creeper), en {@link Esbirros} (los tres jefes de su guardia) y en {@link Guardia} (sin jefes, cuando se quiera).
 */
abstract class Patio extends Partida {
	/** Lo que se deja a cada uno para salir al patio. */
	static final int TARDA = 6 * 20;
	/** A cuántos bloques del centro da la orden de atacar un capitán, y los tics que tarda. */
	private static final int ENTRA = 23, ORDENA = 2 * 20;
	static final int PAUSA = 5 * 20;
	/** Criaturas a la vez, como mucho. */
	static final int A_LA_VEZ = 34;
	static final int FLECHAS = 24;
	/** Lo que se tarda en empezar a recuperar salud después de un golpe, y cada cuánto se recupera un punto. */
	static final int RESPIRO = 5 * 20, CURA = 30;
	/** Lo más que hace un solo golpe de la tropa, antes de la armadura: la explosión de un creeper mataría de una vez. */
	static final float GOLPE_MAXIMO = 9;
	static final String TROPA = "cc_tropa";
	static final double RADIO = 20, PATIO = 26.2, PORTON = -23.5;
	static final ParticleOptions ROJO = new DustParticleOptions(0xFF3B30, 1.6F);

	enum Clase {
		ZOMBI(EntityTypes.ZOMBIE, 16), MOMIA(EntityTypes.HUSK, 20), ESQUELETO(EntityTypes.SKELETON, 14), ARANA(EntityTypes.SPIDER, 13), CREEPER(EntityTypes.CREEPER, 14),
		GUARDIA(EntityTypes.ZOMBIE, 22), VERDUGO(EntityTypes.VINDICATOR, 20), CAPITAN(EntityTypes.VINDICATOR, 70);

		final EntityType<? extends Mob> tipo;
		final int salud;

		Clase(EntityType<? extends Mob> tipo, int salud) {
			this.tipo = tipo;
			this.salud = salud;
		}
	}
	/** Una de las cuatro puertas: sus barrotes suben y bajan fila a fila. */
	final class Reja {
		private final Map<BlockPos, BlockState> barrotes = new HashMap<>();
		private final int abajo, filas;
		int subidas;
		boolean abierta;

		Reja(JsonArray l) {
			for (var e : l) {
				var q = e.getAsJsonArray();
				BlockPos p = new BlockPos(Patio.this.cx + q.get(0).getAsInt(), Patio.this.alto(q.get(1).getAsInt()), q.get(2).getAsInt());
				this.barrotes.put(p, Patio.this.nivel.getBlockState(p));
			}
			this.abajo = this.barrotes.keySet().stream().mapToInt(BlockPos::getY).min().orElse(0);
			this.filas = this.barrotes.keySet().stream().mapToInt(BlockPos::getY).max().orElse(0) - this.abajo + 1;
		}

		void tick() {
			if (this.subidas == (this.abierta ? this.filas : 0)) {
				return;
			}
			int y = this.abajo + (this.abierta ? this.subidas++ : --this.subidas);
			this.barrotes.forEach((p, b) -> {
				if (p.getY() == y) {
					Patio.this.nivel.setBlock(p, this.abierta ? Blocks.AIR.defaultBlockState() : b, Block.UPDATE_CLIENTS);
				}
			});
			BlockPos p = this.barrotes.keySet().iterator().next();
			Patio.this.nivel.playSound(null, p, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 2, 0.6F);
			if (this.subidas == (this.abierta ? this.filas : 0)) {
				Patio.this.nivel.playSound(null, p, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 2, 0.5F);
			}
		}
	}
	final List<Reja> rejas = new ArrayList<>();
	final List<Mob> tropa = new ArrayList<>();
	/** Los capitanes que aún no han entrado en el patio: al entrar dan la orden de atacar. */
	private final Map<Mob, Mandamas> mandan = new IdentityHashMap<>();
	final Deque<Clase> cola = new ArrayDeque<>();
	final Map<Jugador, Integer> bajas = new HashMap<>();
	final Set<Jugador> caen = new HashSet<>();
	/** Con cuántos se cuenta para la dificultad. */
	int son = 1;
	/** Sin compañía hay una segunda oportunidad: nadie más puede acabar la oleada. */
	boolean segunda;

	@Override
	boolean juntos() {
		return true;
	}

	@Override
	boolean sangra() {
		return true;
	}

	static ItemStack util(Item cual, String nombre, String que) {
		ItemStack i = new ItemStack(cual);
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		i.set(DataComponents.LORE, new ItemLore(List.of(Texto.de(que))));
		i.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		return i;
	}

	@Override
	void equipar(Jugador p) {
		super.equipar(p);
		var mochila = p.j.getInventory();
		mochila.setItem(1, util(Items.BOW, "&fArco", "&7Las flechas se reponen solas"));
		mochila.setItem(8, new ItemStack(Items.ARROW, FLECHAS));
		p.j.setItemSlot(EquipmentSlot.OFFHAND, util(Items.SHIELD, "&fEscudo", "&7Para golpes y flechas, también los de los jefes"));
		p.j.setItemSlot(EquipmentSlot.CHEST, util(Items.IRON_CHESTPLATE, "&fPeto", "&7De la armería de la fortaleza"));
		p.j.setItemSlot(EquipmentSlot.LEGS, util(Items.IRON_LEGGINGS, "&fGrebas", "&7De la armería de la fortaleza"));
		p.j.setHealth(p.j.getMaxHealth());
	}

	/** De espaldas a la puerta del sur y mirando al portón. */
	@Override
	Vec3 salida(int i, int n) {
		double a = Math.toRadians(90 + (n == 1 ? 0 : -65 + 130.0 * i / (n - 1))), r = i % 2 == 0 ? 11 : 8;
		return new Vec3(this.cx + 0.5 + Math.cos(a) * r, this.suelo + 1, 0.5 + Math.sin(a) * r);
	}

	/** Un atardecer encapotado solo aquí: el cielo y la niebla son los del bioma. */
	@Override
	void rodeada(int x, int ancho) {
		var bioma = this.nivel.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "fortaleza")));
		if (this.nivel.getBiome(new BlockPos(x + ancho / 2, this.suelo, 0)).is(bioma)) {
			return;
		}
		for (int z = -128; z < 128; z += 32) {
			for (int y = 64; y < 192; y += 32) {
				FillBiomeCommand.fill(this.nivel, new BlockPos(x, y, z), new BlockPos(x + ancho - 1, y + 31, z + 31), bioma).ifRight(e -> CalvosCraft.LOG.warn("Bioma de la fortaleza: {}", e.getMessage()));
			}
		}
	}

	/** Lo que quede de una partida cortada, y flechas por el suelo. */
	void limpiar() {
		AABB patio = new AABB(this.cx - 48, this.suelo - 12, -48, this.cx + 48, this.suelo + 60, 48);
		this.nivel.getEntitiesOfClass(Entity.class, patio, e -> e instanceof AbstractArrow || e.entityTags().contains(TROPA)).forEach(Entity::discard);
	}

	Clase una(List<Clase> de) {
		return de.get(this.azar.nextInt(de.size()));
	}

	/** Entran por las puertas abiertas, unos cuantos por cada una. */
	void soltar(int porPuerta) {
		for (int i = 1; i < 4; i++) {
			Reja puerta = this.rejas.get(i);
			if (!puerta.abierta || puerta.subidas < 3) {
				continue;
			}
			for (int k = 0; k < porPuerta && !this.cola.isEmpty() && this.tropa.size() < A_LA_VEZ; k++) {
				this.nacer(this.cola.pollFirst(), i);
			}
		}
	}

	static void poner(Mob m, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> que, double cuanto) {
		var a = m.getAttribute(que);
		if (a != null) {
			a.setBaseValue(cuanto);
		}
	}

	Mob nacer(Clase que, int puerta) {
		Mob m = que.tipo.create(this.nivel, EntitySpawnReason.EVENT);
		double a = Math.toRadians(90 * (puerta - 1)), lado = (this.azar.nextDouble() - 0.5) * 3, r = 28 + this.azar.nextDouble() * 2;
		m.snapTo(this.cx + 0.5 + Math.cos(a) * r - Math.sin(a) * lado, this.suelo + 1, 0.5 + Math.sin(a) * r + Math.cos(a) * lado, 90 * (puerta - 1) + 90, 0);
		double crece = (1 + 0.08 * (this.dureza() - 1)) * (1 + 0.015 * Math.max(0, this.son - 5));
		poner(m, Attributes.MAX_HEALTH, Math.round((que.salud + (que == Clase.CAPITAN ? 9 * Math.min(12, this.son) : 0)) * crece));
		poner(m, Attributes.FOLLOW_RANGE, 64);
		switch (que) {
			case ESQUELETO -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
			case GUARDIA -> {
				m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
				m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
				m.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
			}
			case VERDUGO -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
			case CAPITAN -> {
				m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_AXE));
				poner(m, Attributes.SCALE, 1.6);
				poner(m, Attributes.KNOCKBACK_RESISTANCE, 0.8);
				poner(m, Attributes.MOVEMENT_SPEED, 0.3);
				m.setCustomName(Component.literal("Capitán de la guardia"));
				this.mandan.put(m, new Mandamas(this.nivel, "capitan", m, false, "ataca", "ataca2"));
			}
			default -> {
			}
		}
		m.setHealth(m.getMaxHealth());
		m.addTag(TROPA);
		m.setPersistenceRequired();
		m.setCanPickUpLoot(false);
		this.nivel.addFreshEntity(m);
		this.tropa.add(m);
		return m;
	}

	/** Las cuenta al caer, las devuelve al patio si se pierden y les dice a quién atacar: solo a quien sigue en pie. */
	void mandar() {
		this.tropa.removeIf(m -> {
			if (m.isAlive()) {
				return false;
			}
			this.menos(m);
			if (m.getKillCredit() instanceof ServerPlayer j) {
				this.todos.stream().filter(p -> p.j == j).findFirst().ifPresent(p -> this.bajas.merge(p, 1, Integer::sum));
			}
			return true;
		});
		if (this.t % 5 != 0) {
			return;
		}
		List<Jugador> l = this.vivos();
		for (Mob m : this.tropa) {
			if (m.getY() < this.suelo - 2 || Math.hypot(m.getX() - this.cx, m.getZ()) > 33) {
				m.teleportTo(this.cx + 0.5, this.suelo + 1, -8);
			} else if (m.tickCount > TARDA && Math.hypot(m.getX() - this.cx, m.getZ()) > 25) {
				// Un esqueleto que dispara desde el pasillo no sale nunca, y ahí no se le alcanza.
				boolean lado = Math.abs(m.getX() - this.cx) > Math.abs(m.getZ());
				m.teleportTo(lado ? this.cx + 0.5 + Math.signum(m.getX() - this.cx) * 22 : m.getX(), this.suelo + 1, lado ? m.getZ() : 0.5 + Math.signum(m.getZ()) * 22);
			}
			if (this.mandan.containsKey(m) && Math.hypot(m.getX() - this.cx, m.getZ()) < ENTRA) {
				this.mandan.remove(m).haz("presenta", ORDENA);
			}
			LivingEntity va = m.getTarget();
			if (va == null || this.t % 60 == 0 || l.stream().noneMatch(p -> p.j == va)) {
				l.stream().min(Comparator.comparingDouble(p -> p.j.distanceToSqr(m))).ifPresent(p -> m.setTarget(p.j));
			}
		}
	}

	void cuidar() {
		for (Jugador p : this.vivos()) {
			if (this.t - p.golpeado > RESPIRO && this.t % CURA == 0) {
				p.j.heal(1);
			}
			if (this.t % 20 == 0 && p.j.getInventory().countItem(Items.ARROW) < FLECHAS) {
				p.j.getInventory().add(new ItemStack(Items.ARROW));
			}
		}
	}

	void circulo(ParticleOptions que, double x, double z, double r, int puntos) {
		for (int i = 0; i < puntos; i++) {
			double a = Math.PI * 2 * i / puntos + this.t * 0.02;
			this.polvo(que, new Vec3(x + Math.cos(a) * r, this.suelo + 1.15, z + Math.sin(a) * r), 1, 0, 0, 0);
		}
	}

	/** Si los demás han aguantado, los que han caído vuelven. */
	void volver() {
		int n = 0;
		for (Jugador p : this.todos) {
			if (p.juega && !p.vivo && Juegos.volver(p, this.salida(n, 8), "&f¡A por ellos!")) {
				p.golpeado = this.t;
				n++;
			}
		}
	}

	Jugador suyo(Entity e) {
		return this.todos.stream().filter(p -> p.j == e).findFirst().orElse(null);
	}

	/** Del patio no se sale: ni por las puertas, ni trepando, ni cayendo. */
	@Override
	boolean caido(ServerPlayer j) {
		double r = this.lejos(j);
		if (j.getY() < this.suelo - 1 || r > PATIO || j.getZ() < PORTON && Math.abs(j.getX() - this.cx) < 4) {
			double k = r < 1 ? 0 : 21 / r;
			j.teleportTo(this.cx + 0.5 + (j.getX() - this.cx - 0.5) * k, this.suelo + 1, 0.5 + (j.getZ() - 0.5) * k);
		}
		return this.caen.removeIf(p -> p.j == j);
	}

	@Override
	void cae(Jugador p) {
		if (this.son == 1 && !this.segunda) {
			this.segunda = true;
			p.golpeado = this.t;
			Juegos.titulo(p.j, "&e&l¡En pie!", "&fNo hay otra oportunidad", 0, 40, 10);
			Juegos.sonar(p.j, SoundEvents.TOTEM_USE, 0.8F, 1);
			this.polvo(ParticleTypes.TOTEM_OF_UNDYING, p.j.position().add(0, 1, 0), 60, 0.5, 0.8, 0.4);
			for (Mob m : this.tropa) {
				if (m.distanceTo(p.j) < 6) {
					m.push((m.getX() - p.j.getX()) * 0.4, 0.4, (m.getZ() - p.j.getZ()) * 0.4);
				}
			}
			return;
		}
		this.caen.add(p);
	}

	/** Aprieta más en cada oleada y con mucha gente; nadie muere de un solo golpe. */
	@Override
	float dano(LivingEntity victima, DamageSource fuente, float cuanto) {
		if (!(victima instanceof ServerPlayer) || this.esJefe(fuente.getEntity())) {
			return cuanto;
		}
		float aprieta = 0.8F + 0.07F * this.dureza() + 0.015F * Math.clamp(this.son - 4, 0, 20);
		return Math.min(cuanto * aprieta * (this.son == 1 ? 0.75F : 1), GOLPE_MAXIMO);
	}

	/** Solo se hacen daño los que juegan y la tropa, y los que miran no reciben ninguno. */
	@Override
	boolean permite(LivingEntity victima, DamageSource fuente) {
		Entity autor = fuente.getEntity();
		Jugador v = this.suyo(victima), a = this.suyo(autor);
		if (v != null) {
			boolean vale = v.vivo && !this.caen.contains(v) && autor != null && (this.esJefe(autor) || autor.entityTags().contains(TROPA));
			if (vale) {
				v.golpeado = this.t;
			}
			return vale;
		}
		return a != null && a.vivo && victima.entityTags().contains(TROPA);
	}

	/** El que más enemigos ha vencido, si no ha jugado sin compañía. */
	String mejor() {
		return this.son == 1 ? "" : this.bajas.entrySet().stream().max(Map.Entry.comparingByValue()).map(e -> "&fMás enemigos vencidos: &e" + e.getKey().nombre() + "&f, con &e" + e.getValue()).orElse("");
	}

	/** Las flechas que van a dar en un jefe: su cuerpo no es una criatura y rebotarían. */
	void flechazos(AABB caja) {
		for (AbstractArrow f : this.nivel.getEntitiesOfClass(AbstractArrow.class, caja.inflate(4), f -> this.suyo(f.getOwner()) != null)) {
			if (caja.contains(f.position()) || caja.clip(f.position(), f.position().add(f.getDeltaMovement())).isPresent()) {
				double v = f.getDeltaMovement().length();
				f.discard();
				if (v > 0.8) {
					this.flecha((ServerPlayer) f.getOwner(), caja, v > 2.4 ? 1.5 : 0.75);
				}
			}
		}
	}

	/** Por donde pasa un jefe no queda ni un trasto en pie. */
	void aplastar(double x, double z) {
		int rotos = 0;
		for (BlockPos p : BlockPos.betweenClosed(Mth.floor(x - 1.4), this.suelo + 1, Mth.floor(z - 1.4), Mth.floor(x + 1.4), this.suelo + 5, Mth.floor(z + 1.4))) {
			BlockState b = this.nivel.getBlockState(p);
			if (!b.isAir() && Math.hypot(p.getX() - this.cx, p.getZ()) < 23) {
				if (Utileria.romper(this.nivel, p)) {
					rotos += 8;
					continue;
				}
				this.nivel.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				if (rotos++ < 8) {
					this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, b), Vec3.atCenterOf(p), 8, 0.4, 0.4, 0.1);
				}
			}
		}
		if (rotos > 0) {
			this.sonido(x, z, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.8F, 0.7F);
		}
	}

	Patio(Tipo tipo, ServerLevel nivel) {
		super(tipo, nivel);
	}

	// --- Lo que pone cada pelea ------------------------------------------------------------------------------

	/** Del uno en adelante: lo que ha avanzado la pelea. Con ella crece la tropa. */
	abstract int dureza();

	abstract boolean esJefe(Entity e);

	/** Una flecha ha dado en un jefe. */
	abstract void flecha(ServerPlayer j, AABB caja, double cuanto);

	/** Uno de la tropa ha caído. */
	void menos(Mob m) {
	}

	/** Lo que llevan superado, para el premio si no llegan al final, y lo que se paga por cada parte. */
	abstract int superadas();

	abstract int porParte();

	/** Cómo ha acabado, en una frase, y lo que lleva superado cada uno en otra. */
	abstract String balance(boolean gana, int n);

	// --- Herramientas ------------------------------------------------------------------------------------------

	void ponerRejas() {
		for (var l : this.datos.getAsJsonArray("rejas")) {
			this.rejas.add(new Reja(l.getAsJsonArray()));
		}
	}

	void sonido(double x, double z, SoundEvent cual, float fuerza, float tono) {
		this.nivel.playSound(null, x, this.suelo + 3, z, cual, SoundSource.HOSTILE, fuerza, tono);
	}

	/** @param x desde dónde viene el golpe; @return si le ha dado */
	boolean herir(Jugador p, LivingEntity autor, double x, double z, float dano, double fuerza) {
		if (!p.j.hurtServer(this.nivel, this.nivel.damageSources().mobAttack(autor), dano)) {
			return false;
		}
		empujar(p, p.j.getX() - x, p.j.getZ() - z, fuerza, 0.4);
		return true;
	}
}
