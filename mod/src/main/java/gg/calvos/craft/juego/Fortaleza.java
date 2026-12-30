package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.ReyCreeper;
import gg.calvos.craft.ciudad.ReyCreeper.Gesto;
import gg.calvos.craft.ciudad.Utileria;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.PrimedTnt;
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
 * El Rey Creeper: todos contra su ejército, en el patio de su fortaleza. Cinco oleadas de criaturas y, después, el rey, que sigue pidiendo refuerzos.
 * Todo crece con cada oleada y con los que juegan. Aquí se pierde salud de verdad; quien cae vuelve cuando los demás acaban la oleada.
 */
public final class Fortaleza extends Partida {
	private static final int DURA = 14 * 60 * 20, OLEADAS = 5;
	/** Lo que se espera a que acaben con una oleada antes de mandar la siguiente. */
	private static final int AGUANTA = 75 * 20;
	/** Lo que se deja a cada uno para salir al patio. */
	private static final int TARDA = 6 * 20;
	private static final int PAUSA = 5 * 20;
	/** Criaturas a la vez, como mucho. */
	private static final int A_LA_VEZ = 34;
	/** Salud del rey: una parte fija y otra por cada jugador. */
	private static final int AGUANTE = 60, POR_JUGADOR = 45;
	private static final double RADIO = 20, PATIO = 26.2, PORTON = -23.5;
	private static final double EXPLOSION = 6.5, CARTUCHO = 2.8;
	private static final double[] FASES = {0.66, 0.33};
	private static final int FLECHAS = 24;
	/** Lo que se tarda en empezar a recuperar salud después de un golpe, y cada cuánto se recupera un punto. */
	private static final int RESPIRO = 5 * 20, CURA = 30;
	/** Lo más que hace un solo golpe de la tropa, antes de la armadura: la explosión de un creeper mataría de una vez. */
	private static final float GOLPE_MAXIMO = 9;
	private static final String TROPA = "cc_tropa";
	private static final ParticleOptions ROJO = new DustParticleOptions(0xFF3B30, 1.6F);
	private static final String[] FRASES = {
		"%s ha caído con honor. Con poco, pero con honor.", "%s se ha llevado una paliza de la hostia.", "A %s le han dejado el culo como un bebedero de patos.",
		"%s dijo «yo voy delante». Y fue.", "%s descansa en la muralla. Y en trocitos.", "%s ha parado el golpe con los dientes."
	};
	private static final String[] AVISAN = {"&fZombis por las puertas", "&fHay arqueros: usa el escudo", "&fArañas: saltan desde lejos", "&fNo dejes que se te peguen", "&fLa guardia real"};
	private static final String[] PROVOCA = {
		"¿Venís a mi casa sin invitación? Soltad a los muertos.", "¿Y los arqueros? ¡Que alguien despierte a los putos arqueros!", "Bonito escudo. A ver si aguanta ocho patas.",
		"Mis primos no saben abrazar despacio.", "Se acabó la broma. ¡Guardia real, traedme sus cojones en una bandeja!"
	};

	private enum Clase {
		ZOMBI(EntityTypes.ZOMBIE, 16), MOMIA(EntityTypes.HUSK, 20), ESQUELETO(EntityTypes.SKELETON, 14), ARANA(EntityTypes.SPIDER, 13), CREEPER(EntityTypes.CREEPER, 14),
		GUARDIA(EntityTypes.ZOMBIE, 22), VERDUGO(EntityTypes.VINDICATOR, 20), CAPITAN(EntityTypes.VINDICATOR, 70);

		final EntityType<? extends Mob> tipo;
		final int salud;

		Clase(EntityType<? extends Mob> tipo, int salud) {
			this.tipo = tipo;
			this.salud = salud;
		}
	}

	/** Lo que trae cada oleada, repetido según lo a menudo que sale. */
	private static final List<List<Clase>> MEZCLA = List.of(
		List.of(Clase.ZOMBI),
		List.of(Clase.ZOMBI, Clase.ZOMBI, Clase.ZOMBI, Clase.ESQUELETO, Clase.ESQUELETO),
		List.of(Clase.ZOMBI, Clase.ZOMBI, Clase.ESQUELETO, Clase.ARANA, Clase.ARANA),
		List.of(Clase.MOMIA, Clase.MOMIA, Clase.ESQUELETO, Clase.ARANA, Clase.CREEPER, Clase.CREEPER),
		List.of(Clase.GUARDIA, Clase.GUARDIA, Clase.VERDUGO, Clase.ESQUELETO, Clase.CREEPER)
	);
	private static final List<Clase> REFUERZOS = List.of(Clase.ZOMBI, Clase.MOMIA, Clase.ESQUELETO, Clase.ARANA), ESCOLTA = List.of(Clase.GUARDIA, Clase.VERDUGO);

	private enum Etapa {
		PAUSA, OLEADA, SALIDA, REY
	}

	private enum Hace {
		ANDA, HINCHA, APUNTA, EMBISTE, MAREO, BRILLO, POSA, DINAMITA, GUARDIA
	}

	/** Una de las cuatro puertas: sus barrotes suben y bajan fila a fila. */
	private final class Reja {
		private final Map<BlockPos, BlockState> barrotes = new HashMap<>();
		private final int abajo, filas;
		private int subidas;
		private boolean abierta;

		Reja(JsonArray l) {
			for (var e : l) {
				var q = e.getAsJsonArray();
				BlockPos p = new BlockPos(Fortaleza.this.cx + q.get(0).getAsInt(), Fortaleza.this.alto(q.get(1).getAsInt()), q.get(2).getAsInt());
				this.barrotes.put(p, Fortaleza.this.nivel.getBlockState(p));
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
					Fortaleza.this.nivel.setBlock(p, this.abierta ? Blocks.AIR.defaultBlockState() : b, Block.UPDATE_CLIENTS);
				}
			});
			BlockPos p = this.barrotes.keySet().iterator().next();
			Fortaleza.this.nivel.playSound(null, p, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 2, 0.6F);
			if (this.subidas == (this.abierta ? this.filas : 0)) {
				Fortaleza.this.nivel.playSound(null, p, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 2, 0.5F);
			}
		}
	}

	private final List<Reja> rejas = new ArrayList<>();
	private final List<Mob> tropa = new ArrayList<>();
	/** Los que protegen al rey mientras no se le puede hacer daño. */
	private final Set<Mob> escolta = new HashSet<>();
	private final Deque<Clase> cola = new ArrayDeque<>();
	private final Map<Jugador, Integer> bajas = new HashMap<>();
	private final Set<Jugador> caen = new HashSet<>();
	private final Set<Jugador> embestidos = new HashSet<>();
	private final List<Bomba> bombas = new ArrayList<>();
	private Etapa etapa = Etapa.PAUSA;
	/** Cuándo empezó la etapa. */
	private int entra;
	private int oleada, superadas, deLaOleada;
	private int refuerzo;
	/** Con cuántos se cuenta para la dificultad. */
	private int son = 1;
	/** Sin compañía hay una segunda oportunidad: nadie más puede acabar la oleada. */
	private boolean segunda;

	private ReyCreeper jefe;
	private double vida, total;
	private Hace hace = Hace.ANDA;
	/** Lo último que hizo, para no repetirse. */
	private Hace antes = Hace.ANDA;
	/** Cuándo empezó y cuánto dura lo que hace. */
	private int desde, dura = 60;
	private int fase;
	private Jugador objetivo;
	private double vx, vz;
	private float giro;

	Fortaleza(ServerLevel nivel) {
		super(Tipo.CREEPER, nivel);
	}

	@Override
	boolean juntos() {
		return true;
	}

	@Override
	boolean gana() {
		return this.total > 0 && this.vida <= 0;
	}

	@Override
	boolean sangra() {
		return true;
	}

	/** Hasta cinco. */
	int superadas() {
		return this.superadas;
	}

	// --- Lo que se lleva ----------------------------------------------------------------------------------

	private static ItemStack util(Item cual, String nombre, String que) {
		ItemStack i = new ItemStack(cual);
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		i.set(DataComponents.LORE, new ItemLore(List.of(Texto.de(que))));
		i.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		return i;
	}

	@Override
	ItemStack arma() {
		return util(Items.IRON_SWORD, "&fEspada", "&7Al Rey Creeper le duele el doble si está mareado");
	}

	@Override
	void equipar(Jugador p) {
		super.equipar(p);
		var mochila = p.j.getInventory();
		mochila.setItem(1, util(Items.BOW, "&fArco", "&7Las flechas se reponen solas"));
		mochila.setItem(8, new ItemStack(Items.ARROW, FLECHAS));
		p.j.setItemSlot(EquipmentSlot.OFFHAND, util(Items.SHIELD, "&fEscudo", "&7Para golpes y flechas, también los del rey"));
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

	@Override
	void preparar() {
		this.limpiar();
		for (var l : this.datos.getAsJsonArray("rejas")) {
			this.rejas.add(new Reja(l.getAsJsonArray()));
		}
		this.jefe = new ReyCreeper(this.nivel, this.cx, this.suelo + 1, -29);
	}

	/** Lo que quede de una partida cortada, y flechas por el suelo. */
	private void limpiar() {
		AABB patio = new AABB(this.cx - 48, this.suelo - 12, -48, this.cx + 48, this.suelo + 60, 48);
		this.nivel.getEntitiesOfClass(Entity.class, patio, e -> e instanceof AbstractArrow || e.entityTags().contains(TROPA)).forEach(Entity::discard);
	}

	private void decir(String que) {
		this.todos.forEach(p -> p.j.sendSystemMessage(Texto.de("&a&lRey Creeper&7: &f" + que)));
	}

	// --- Las oleadas --------------------------------------------------------------------------------------

	private void pasar(Etapa a) {
		this.etapa = a;
		this.entra = this.t;
	}

	@Override
	void tick() {
		if (this.t == 1) {
			this.son = Math.max(1, (int) this.jugaban());
			this.total = this.vida = AGUANTE + POR_JUGADOR * this.son;
			this.decir("Anda, si han venido a morirse a mi patio. Qué detalle.");
			this.pasar(Etapa.PAUSA);
		}
		int va = this.t - this.entra;
		switch (this.etapa) {
			case PAUSA -> {
				if (va >= PAUSA) {
					if (this.oleada < OLEADAS) {
						this.empezarOleada();
					} else {
						this.salir();
					}
				}
			}
			case OLEADA -> {
				if (va % 18 == 0) {
					this.soltar(1 + this.son / 7);
				}
				if (this.cola.isEmpty() && this.tropa.isEmpty() || va > AGUANTA) {
					this.acabarOleada();
				} else if (va > 20 * 20 && this.cola.isEmpty() && this.tropa.size() <= 3 && va % 20 == 0) {
					this.tropa.forEach(m -> m.setGlowingTag(true)); // Que no haya que buscar al último.
				}
			}
			case SALIDA -> this.entrar(va);
			case REY -> this.reinar(va);
		}
		this.mandar();
		this.cuidar();
		this.rejas.forEach(Reja::tick);
		this.bombas.removeIf(this::caer);
		this.jefe.tick();
	}

	private Clase una(List<Clase> de) {
		return de.get(this.azar.nextInt(de.size()));
	}

	private void empezarOleada() {
		this.oleada++;
		int w = this.oleada, n = 2 + w + (int) Math.round(this.son * (0.9 + 0.35 * w));
		List<Clase> l = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			l.add(i < MEZCLA.get(w - 1).size() ? MEZCLA.get(w - 1).get(i) : this.una(MEZCLA.get(w - 1)));
		}
		Collections.shuffle(l, new java.util.Random(this.azar.nextLong()));
		this.cola.addAll(l);
		if (w == OLEADAS) {
			for (int i = 0; i < 1 + this.son / 8; i++) {
				this.cola.addLast(Clase.CAPITAN);
			}
		}
		this.deLaOleada = this.cola.size() + this.tropa.size();
		// La primera, por los lados; desde la segunda, también por la espalda.
		this.rejas.get(1).abierta = this.rejas.get(3).abierta = true;
		this.rejas.get(2).abierta = w > 1;
		this.todos.forEach(p -> Juegos.titulo(p.j, "&e&lOleada " + w, AVISAN[w - 1], 5, 35, 10));
		this.suena(SoundEvents.RAID_HORN.value(), 1);
		this.decir(PROVOCA[w - 1]);
		this.pasar(Etapa.OLEADA);
	}

	private void acabarOleada() {
		this.superadas = this.oleada;
		boolean limpio = this.tropa.isEmpty();
		if (limpio) {
			for (int i = 1; i < 4; i++) {
				this.rejas.get(i).abierta = false;
			}
		}
		this.volver();
		this.vivos().forEach(p -> p.j.heal(8));
		this.avisar(this.oleada < OLEADAS ? "&a&l¡Oleada superada! &fRecuperas salud" : "&a&l¡Oleadas superadas! &fSe oyen pasos detrás del portón", PAUSA);
		this.suena(SoundEvents.PLAYER_LEVELUP, 1);
		this.pasar(Etapa.PAUSA);
	}

	/** Entran por las puertas abiertas, unos cuantos por cada una. */
	private void soltar(int porPuerta) {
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

	private static void poner(Mob m, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> que, double cuanto) {
		var a = m.getAttribute(que);
		if (a != null) {
			a.setBaseValue(cuanto);
		}
	}

	private Mob nacer(Clase que, int puerta) {
		Mob m = que.tipo.create(this.nivel, EntitySpawnReason.EVENT);
		double a = Math.toRadians(90 * (puerta - 1)), lado = (this.azar.nextDouble() - 0.5) * 3, r = 28 + this.azar.nextDouble() * 2;
		m.snapTo(this.cx + 0.5 + Math.cos(a) * r - Math.sin(a) * lado, this.suelo + 1, 0.5 + Math.sin(a) * r + Math.cos(a) * lado, 90 * (puerta - 1) + 90, 0);
		double crece = (1 + 0.08 * (this.oleada - 1)) * (1 + 0.015 * Math.max(0, this.son - 5));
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
	private void mandar() {
		this.tropa.removeIf(m -> {
			if (m.isAlive()) {
				return false;
			}
			this.escolta.remove(m);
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
			LivingEntity va = m.getTarget();
			if (va == null || this.t % 60 == 0 || l.stream().noneMatch(p -> p.j == va)) {
				l.stream().min(Comparator.comparingDouble(p -> p.j.distanceToSqr(m))).ifPresent(p -> m.setTarget(p.j));
			}
		}
	}

	private void cuidar() {
		for (Jugador p : this.vivos()) {
			if (this.t - p.golpeado > RESPIRO && this.t % CURA == 0) {
				p.j.heal(1);
			}
			if (this.t % 20 == 0 && p.j.getInventory().countItem(Items.ARROW) < FLECHAS) {
				p.j.getInventory().add(new ItemStack(Items.ARROW));
			}
		}
	}

	// --- El rey -------------------------------------------------------------------------------------------

	private void salir() {
		this.rejas.getFirst().abierta = true;
		this.todos.forEach(p -> Juegos.titulo(p.j, "&a&lRey Creeper", "&fSe abre el portón", 5, 45, 10));
		this.suena(SoundEvents.ENDER_DRAGON_GROWL, 0.7F);
		this.decir("Ya bajo yo. Si quieres algo bien hecho, revienta tú mismo a la gente.");
		this.pasar(Etapa.SALIDA);
	}

	private void entrar(int va) {
		if (va < 30) {
			return;
		}
		this.giro = 0;
		this.jefe.llevar(this.cx, Math.min(-13, this.jefe.z() + 0.2), 0);
		if (va % 9 == 0) {
			this.sonido(SoundEvents.RAVAGER_STEP, 2, 0.5F);
			this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()), this.pies(), 20, 1.4, 0.1, 0.1);
		}
		if (this.jefe.z() >= -13) {
			this.rejas.getFirst().abierta = false;
			this.sonido(SoundEvents.RAVAGER_ROAR, 2, 0.6F);
			for (Jugador p : this.vivos()) {
				if (this.hasta(p) < 8) {
					empujar(p, p.j.getX() - this.jefe.x(), p.j.getZ() - this.jefe.z(), 1, 0.4);
				}
			}
			for (int i = 1; i < 4; i++) {
				this.rejas.get(i).abierta = true;
			}
			this.refuerzo = this.t + 15 * 20;
			this.pasar(Etapa.REY);
			this.pasar(Hace.ANDA, 40);
		}
	}

	/** Los refuerzos no paran mientras el rey siga en pie. */
	private void reforzar() {
		if (this.t % 18 == 0) {
			this.soltar(1 + this.son / 7);
		}
		if (this.t < this.refuerzo || this.hace == Hace.GUARDIA) {
			return;
		}
		this.refuerzo = this.t + (this.furioso() ? 17 : 22) * 20;
		int caben = 3 + (int) (this.son * 1.2) - this.tropa.size() - this.cola.size(), n = Math.min(caben, 1 + this.fase + (int) Math.round(this.son * 0.45));
		for (int i = 0; i < n; i++) {
			this.cola.add(this.una(this.furioso() && i % 3 == 0 ? ESCOLTA : REFUERZOS));
		}
		if (n > 0) {
			this.sonido(SoundEvents.RAID_HORN.value(), 1, 1.3F);
		}
	}

	private void pasar(Hace a, int cuanto) {
		this.hace = a;
		this.desde = this.t;
		this.dura = cuanto;
		this.jefe.gesto(a == Hace.HINCHA ? Gesto.HINCHA : a == Hace.MAREO ? Gesto.MAREO : a == Hace.EMBISTE ? Gesto.EMBISTE : Gesto.NADA);
	}

	private boolean furioso() {
		return this.fase == FASES.length;
	}

	private void reinar(int total) {
		this.reforzar();
		this.flechazos();
		if (this.objetivo == null || !this.objetivo.vivo) {
			this.elegir();
		}
		if (this.objetivo == null) {
			return;
		}
		int va = this.t - this.desde;
		switch (this.hace) {
			case ANDA -> this.andar(va);
			case HINCHA -> this.hinchar(va);
			case APUNTA -> this.apuntar(va);
			case EMBISTE -> this.embestir(va);
			case MAREO -> {
				if (va % 8 == 0) {
					this.polvo(ParticleTypes.CRIT, this.cabeza().add(0, 1.4, 0), 10, 0.9, 0.2, 0.15);
				}
				if (va >= this.dura) {
					this.seguir();
				}
			}
			case BRILLO -> this.brillar(va);
			case POSA -> {
				if (va >= this.dura) {
					this.seguir();
				}
			}
			case DINAMITA -> this.lanzar(va);
			case GUARDIA -> this.guardarse(va);
		}
	}

	private Vec3 cabeza() {
		return new Vec3(this.jefe.x(), this.suelo + 5, this.jefe.z());
	}

	private Vec3 pies() {
		return new Vec3(this.jefe.x(), this.suelo + 1, this.jefe.z());
	}

	private double hasta(Jugador p) {
		return Math.hypot(p.j.getX() - this.jefe.x(), p.j.getZ() - this.jefe.z());
	}

	private void elegir() {
		List<Jugador> l = this.vivos();
		this.objetivo = l.isEmpty() ? null : l.get(this.azar.nextInt(l.size()));
	}

	/** Gira hacia ese punto, sin pasarse de esos grados. */
	private void mirar(double x, double z, float como) {
		float quiere = (float) Math.toDegrees(Math.atan2(-(x - this.jefe.x()), z - this.jefe.z()));
		this.giro = Mth.approachDegrees(this.giro, quiere, como);
	}

	private void llevar(double x, double z) {
		double r = Math.hypot(x - this.cx - 0.5, z - 0.5), k = r > RADIO ? RADIO / r : 1;
		this.jefe.llevar(this.cx + 0.5 + (x - this.cx - 0.5) * k, 0.5 + (z - 0.5) * k, this.giro);
		this.aplastar();
	}

	/** Por donde pasa no queda ni un trasto en pie. */
	private void aplastar() {
		int rotos = 0;
		for (BlockPos p : BlockPos.betweenClosed(Mth.floor(this.jefe.x() - 1.4), this.suelo + 1, Mth.floor(this.jefe.z() - 1.4), Mth.floor(this.jefe.x() + 1.4), this.suelo + 5, Mth.floor(this.jefe.z() + 1.4))) {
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
			this.sonido(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.8F, 0.7F);
		}
	}

	private void quieto() {
		this.jefe.llevar(this.jefe.x(), this.jefe.z(), this.giro);
	}

	private void andar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 9);
		double d = this.hasta(this.objetivo), v = d < 2.4 ? 0 : this.furioso() ? 0.2 : 0.15, a = Math.toRadians(this.giro);
		this.llevar(this.jefe.x() - Math.sin(a) * v, this.jefe.z() + Math.cos(a) * v);
		if (v > 0 && va % 8 == 0) {
			this.sonido(SoundEvents.IRON_GOLEM_STEP, 0.9F, 0.7F);
		}
		// A quien se le pega demasiado lo aparta con la barriga.
		if (va % 14 == 0) {
			for (Jugador p : this.vivos()) {
				if (this.hasta(p) < 1.8) {
					this.herir(p, this.jefe.x(), this.jefe.z(), 3, 0.5);
				}
			}
		}
		if (va >= this.dura) {
			this.atacar();
		}
	}

	private void seguir() {
		this.elegir();
		this.pasar(Hace.ANDA, (this.furioso() ? 28 : 45) + this.azar.nextInt(25));
	}

	private void atacar() {
		List<Hace> l = new ArrayList<>(List.of(Hace.HINCHA, Hace.APUNTA, Hace.BRILLO, Hace.DINAMITA));
		l.remove(this.antes);
		Hace h = l.get(this.azar.nextInt(l.size()));
		this.antes = h;
		switch (h) {
			case HINCHA -> {
				this.avisar("&c&l¡Va a explotar! &fAléjate de él", 50);
				this.sonido(SoundEvents.CREEPER_PRIMED, 2, 0.5F);
				this.pasar(h, 50);
			}
			case APUNTA -> {
				this.elegir();
				this.avisar("&6&l¡Va a embestir! &fApártate: si se estampa, se marea", 30);
				this.sonido(SoundEvents.RAVAGER_ROAR, 1.6F, 1.2F);
				this.pasar(h, 28);
			}
			case BRILLO -> {
				this.avisar("&e&l¡La corona se ilumina! &fNo la mires", 40);
				this.suena(SoundEvents.BEACON_POWER_SELECT, 1.4F);
				this.pasar(h, 38);
			}
			default -> {
				this.avisar("&d&l¡Dinamita! &fSal de los círculos rojos", 40);
				this.pasar(h, 20);
			}
		}
	}

	private void circulo(ParticleOptions que, double x, double z, double r, int puntos) {
		for (int i = 0; i < puntos; i++) {
			double a = Math.PI * 2 * i / puntos + this.t * 0.02;
			this.polvo(que, new Vec3(x + Math.cos(a) * r, this.suelo + 1.15, z + Math.sin(a) * r), 1, 0, 0, 0);
		}
	}

	private void hinchar(int va) {
		this.quieto();
		this.jefe.hincha((float) va / this.dura);
		if (va % 5 == 0) {
			this.circulo(ROJO, this.jefe.x(), this.jefe.z(), EXPLOSION, 36);
		}
		if (va < this.dura) {
			return;
		}
		this.jefe.hincha(0);
		this.reventar(this.pies(), EXPLOSION, 12, 1.1);
		this.polvo(ParticleTypes.EXPLOSION, this.pies().add(0, 1.5, 0), 14, 3, 1, 0);
		this.sonido(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.8F);
		this.pasar(Hace.POSA, 25);
	}

	private void apuntar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), va < this.dura - 8 ? 14 : 0);
		this.quieto();
		double a = Math.toRadians(this.giro);
		this.vx = -Math.sin(a);
		this.vz = Math.cos(a);
		if (va % 4 == 0) {
			for (int k = 2; k < 42; k += 2) {
				double x = this.jefe.x() + this.vx * k, z = this.jefe.z() + this.vz * k;
				if (Math.hypot(x - this.cx, z) < RADIO + 2.5) {
					this.polvo(ROJO, new Vec3(x, this.suelo + 1.2, z), 2, 0.15, 0.02, 0);
				}
			}
		}
		if (va >= this.dura) {
			this.embestidos.clear();
			this.pasar(Hace.EMBISTE, 60);
		}
	}

	private void embestir(int va) {
		double x = this.jefe.x() + this.vx * 0.85, z = this.jefe.z() + this.vz * 0.85;
		this.llevar(x, z);
		this.polvo(ParticleTypes.CLOUD, this.pies(), 3, 0.6, 0.1, 0.02);
		if (va % 4 == 0) {
			this.sonido(SoundEvents.RAVAGER_STEP, 1.4F, 0.9F);
		}
		for (Jugador p : this.vivos()) {
			if (this.hasta(p) < 2.3 && p.j.getY() < this.suelo + 5 && this.embestidos.add(p)) {
				this.herir(p, p.j.getX() - this.vx, p.j.getZ() - this.vz, 9, 1.3);
			}
		}
		if (Math.hypot(x - this.cx - 0.5, z - 0.5) >= RADIO || va >= this.dura) {
			this.sonido(SoundEvents.ANVIL_LAND, 1, 0.7F);
			this.polvo(ParticleTypes.EXPLOSION, this.cabeza(), 3, 0.8, 0.6, 0);
			this.avisar("&a&l¡Está mareado! &fAtácalo ahora: el doble de daño", 70);
			this.pasar(Hace.MAREO, this.furioso() ? 55 : 75);
		}
	}

	private void brillar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 5);
		this.quieto();
		this.polvo(ParticleTypes.END_ROD, this.cabeza().add(0, 1.6, 0), 3, 0.8, 0.3, 0.05);
		if (va < this.dura) {
			return;
		}
		this.polvo(ParticleTypes.FIREWORK, this.cabeza().add(0, 1.6, 0), 80, 0.4, 0.4, 0.4);
		this.suena(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.2F);
		int ciegos = 0;
		for (Jugador p : this.vivos()) {
			if (p.j.getLookAngle().dot(this.cabeza().subtract(p.j.getEyePosition()).normalize()) > 0.62) {
				p.j.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false));
				Juegos.titulo(p.j, "&f&l✦", "&eTe ha deslumbrado", 0, 25, 10);
				ciegos++;
			}
		}
		this.avisar(ciegos == 0 ? "&aNadie ha mirado. &fSe queda posando: aprovecha" : "&fSe queda posando: aprovecha", 45);
		this.pasar(Hace.POSA, 50);
	}

	private void lanzar(int va) {
		this.mirar(this.objetivo.j.getX(), this.objetivo.j.getZ(), 6);
		this.quieto();
		if (va < this.dura) {
			return;
		}
		List<Jugador> l = new ArrayList<>(this.vivos());
		Collections.shuffle(l);
		int n = Math.min(12, 3 + l.size() / 3 + (this.furioso() ? 2 : 0));
		for (int i = 0; i < n; i++) {
			// Uno a cada jugador; los que sobran, al azar.
			double a = this.azar.nextDouble() * Math.PI * 2, r = Math.sqrt(this.azar.nextDouble()) * (RADIO - 1);
			double x = i < l.size() ? l.get(i).j.getX() : this.cx + Math.cos(a) * r, z = i < l.size() ? l.get(i).j.getZ() : Math.sin(a) * r;
			this.bombas.add(new Bomba(this.nivel, this.cabeza(), new Vec3(x, this.suelo + 1, z), this.t + i * 2));
		}
		this.sonido(SoundEvents.TNT_PRIMED, 1.6F, 0.8F);
		this.pasar(Hace.ANDA, 55);
	}

	/** Un cartucho por el aire. En las dos ediciones se ve como dinamita encendida. */
	private static final class Bomba extends PrimedTnt {
		private static final int VUELO = 34;
		private final Vec3 de, a;
		private final int sale;

		Bomba(ServerLevel nivel, Vec3 de, Vec3 a, int sale) {
			super(EntityTypes.TNT, nivel);
			this.de = de;
			this.a = a;
			this.sale = sale;
			this.setFuse(VUELO + 10);
			this.setNoGravity(true);
			this.setPos(de);
			nivel.addFreshEntity(this);
		}

		@Override
		public void tick() {
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** @return si ya ha explotado */
	private boolean caer(Bomba b) {
		double k = Mth.clamp((double) (this.t - b.sale) / Bomba.VUELO, 0, 1);
		Vec3 p = b.de.lerp(b.a, k);
		b.setPos(p.x, p.y + 5 * 4 * k * (1 - k), p.z);
		b.needsSync = true;
		if (this.t % 5 == 0) {
			this.circulo(ROJO, b.a.x, b.a.z, CARTUCHO, 16);
		}
		if (k < 1) {
			return false;
		}
		this.reventar(b.a, CARTUCHO, 6, 0.6);
		this.polvo(ParticleTypes.EXPLOSION, b.a.add(0, 0.6, 0), 2, 0.6, 0.2, 0);
		this.nivel.playSound(null, b.a.x, b.a.y, b.a.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.8F, 1.4F);
		b.discard();
		return true;
	}

	// --- La guardia -----------------------------------------------------------------------------------------------

	private void siguienteFase() {
		this.fase++;
		this.decir(this.fase == 1 ? "¡Eso ha dolido, joder! ¡Guardias! ¿Para qué cojones os pago?" : "¡La corona no! ¡Todos aquí! ¡Que no quede ni uno vivo!");
		this.avisar("&e&l¡Llama a su guardia! &fAcabad con ella: él no recibe daño", 90);
		this.suena(SoundEvents.RAID_HORN.value(), 0.8F);
		this.jefe.hincha(0);
		int n = Math.min(24, 2 + (int) Math.round(this.son * 0.7));
		for (int i = 0; i < n; i++) {
			this.escolta.add(this.nacer(ESCOLTA.get(i % 2), 1 + i % 3));
		}
		if (this.furioso()) {
			this.escolta.add(this.nacer(Clase.CAPITAN, 2));
		}
		this.pasar(Hace.GUARDIA, 40 * 20);
	}

	/** Espera en el centro; mientras le quede guardia, no se le puede hacer daño. */
	private void guardarse(int va) {
		double dx = this.cx + 0.5 - this.jefe.x(), dz = 0.5 - this.jefe.z(), d = Math.hypot(dx, dz);
		if (d > 0.4) {
			this.mirar(this.cx + 0.5, 0.5, 20);
			this.llevar(this.jefe.x() + dx / d * Math.min(d, 0.35), this.jefe.z() + dz / d * Math.min(d, 0.35));
		} else {
			this.giro += 3;
			this.quieto();
		}
		if (va % 5 == 0) {
			for (int h = 0; h < 4; h++) {
				double a = this.t * 0.12 + h * Math.PI / 2;
				this.polvo(ParticleTypes.HAPPY_VILLAGER, new Vec3(this.jefe.x() + Math.cos(a) * 2.4, this.suelo + 1.4 + h * 1.2, this.jefe.z() + Math.sin(a) * 2.4), 2, 0.1, 0.1, 0);
			}
			this.circulo(ParticleTypes.ENCHANT, this.jefe.x(), this.jefe.z(), 2.6, 14);
		}
		if (this.escolta.isEmpty() || va >= this.dura) {
			this.escolta.clear();
			this.avisar("&a&l¡Sin guardia! &fEl rey vuelve a recibir daño", 60);
			this.sonido(SoundEvents.SHIELD_BREAK.value(), 1.6F, 0.7F);
			this.vivos().forEach(p -> p.j.heal(6));
			this.volver();
			this.seguir();
		}
	}

	/** Si los demás han aguantado, los que han caído vuelven. */
	private void volver() {
		int n = 0;
		for (Jugador p : this.todos) {
			if (p.juega && !p.vivo && Juegos.volver(p, this.salida(n, 8), "&f¡A por ellos!")) {
				p.golpeado = this.t;
				n++;
			}
		}
	}

	// --- Daño -----------------------------------------------------------------------------------------------------

	private void sonido(SoundEvent cual, float fuerza, float tono) {
		this.nivel.playSound(null, this.jefe.x(), this.suelo + 3, this.jefe.z(), cual, SoundSource.HOSTILE, fuerza, tono);
	}

	private void reventar(Vec3 donde, double radio, float dano, double fuerza) {
		for (Jugador p : this.vivos()) {
			double d = Math.hypot(p.j.getX() - donde.x, p.j.getZ() - donde.z);
			if (d < radio) {
				this.herir(p, donde.x, donde.z, d < radio * 0.6 ? dano : dano * 0.6F, fuerza);
			}
		}
	}

	/** @param x desde dónde viene el golpe */
	private void herir(Jugador p, double x, double z, float dano, double fuerza) {
		if (p.j.hurtServer(this.nivel, this.nivel.damageSources().mobAttack(this.jefe.autor()), dano * (1 + 0.12F * this.fase))) {
			empujar(p, p.j.getX() - x, p.j.getZ() - z, fuerza, 0.4);
		}
	}

	private Jugador suyo(Entity e) {
		return this.todos.stream().filter(p -> p.j == e).findFirst().orElse(null);
	}

	/** Solo se hacen daño los que juegan y la tropa, y los que miran no reciben ninguno. */
	@Override
	boolean permite(LivingEntity victima, DamageSource fuente) {
		Entity autor = fuente.getEntity();
		Jugador v = this.suyo(victima), a = this.suyo(autor);
		if (v != null) {
			boolean vale = v.vivo && !this.caen.contains(v) && autor != null && (this.jefe.es(autor) || autor.entityTags().contains(TROPA));
			if (vale) {
				v.golpeado = this.t;
			}
			return vale;
		}
		return a != null && a.vivo && victima.entityTags().contains(TROPA);
	}

	/** Aprieta más en cada oleada y con mucha gente; nadie muere de un solo golpe. */
	@Override
	float dano(LivingEntity victima, DamageSource fuente, float cuanto) {
		if (!(victima instanceof ServerPlayer) || this.jefe.es(fuente.getEntity())) {
			return cuanto;
		}
		float aprieta = 0.8F + 0.07F * this.oleada + 0.015F * Math.clamp(this.son - 4, 0, 20);
		return Math.min(cuanto * aprieta * (this.son == 1 ? 0.75F : 1), GOLPE_MAXIMO);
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

	@Override
	boolean tocar(Jugador a, Entity e) {
		if (e.entityTags().contains(TROPA)) {
			return true;
		}
		if (this.jefe.es(e) && this.t - a.golpea >= 8) {
			a.golpea = this.t;
			this.danar(a.j, this.hace == Hace.MAREO || this.hace == Hace.POSA ? 2 : 1);
		}
		return false;
	}

	/** Las flechas que van a dar en él: su cuerpo no es una criatura y rebotarían. */
	private void flechazos() {
		AABB caja = this.jefe.caja();
		for (AbstractArrow f : this.nivel.getEntitiesOfClass(AbstractArrow.class, caja.inflate(4), f -> this.suyo(f.getOwner()) != null)) {
			if (caja.contains(f.position()) || caja.clip(f.position(), f.position().add(f.getDeltaMovement())).isPresent()) {
				double v = f.getDeltaMovement().length();
				f.discard();
				if (v > 0.8) {
					this.danar((ServerPlayer) f.getOwner(), v > 2.4 ? 1.5 : 0.75);
				}
			}
		}
	}

	@Override
	void tomate(ServerPlayer j, Entity e) {
		if (this.jefe != null && this.jefe.es(e)) {
			this.danar(j, 0.5);
		}
	}

	private void danar(ServerPlayer j, double cuanto) {
		if (this.vida <= 0 || this.etapa != Etapa.REY) {
			return;
		}
		if (this.hace == Hace.GUARDIA) {
			Juegos.sonar(j, SoundEvents.SHIELD_BLOCK.value(), 0.7F, 1.2F);
			return;
		}
		this.vida -= cuanto;
		this.polvo(cuanto > 1 ? ParticleTypes.CRIT : ParticleTypes.DAMAGE_INDICATOR, this.pies().add(0, 2.4, 0), cuanto > 1 ? 10 : 2, 0.9, 0.8, 0.2);
		this.nivel.playSound(null, j.blockPosition(), SoundEvents.CREEPER_HURT, SoundSource.HOSTILE, 0.8F, cuanto > 1 ? 0.8F : 0.6F);
		if (this.vida <= 0) {
			this.vida = 0;
			return;
		}
		if (this.fase < FASES.length && this.vida <= this.total * FASES[this.fase]) {
			this.siguienteFase();
		}
	}

	// --- Reglas --------------------------------------------------------------------------------------------------------

	@Override
	void golpe(Jugador a, Jugador v) {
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
	String frase(Jugador p) {
		return this.elegir(p, FRASES, new String[0]);
	}

	@Override
	String linea(Jugador p) {
		return p.vivo || !p.juega ? super.linea(p) : this.etapa == Etapa.REY ? "&fVuelves si acaban con la próxima guardia del rey" : "&fVuelves en cuanto acaben con la oleada";
	}

	@Override
	String barra() {
		int n = this.cola.size() + this.tropa.size();
		return switch (this.etapa) {
			case OLEADA -> "&eOleada " + this.oleada + " de " + OLEADAS + " &7· &f" + (n == 1 ? "Queda 1 enemigo" : "Quedan " + n + " enemigos");
			case PAUSA -> this.oleada == 0 ? "&fEl Rey Creeper" : this.oleada < OLEADAS ? "&fViene la oleada " + (this.oleada + 1) : "&fEl portón se mueve";
			default -> "&aRey Creeper" + (this.hace == Hace.GUARDIA ? " &7· &eProtegido por " + this.escolta.size() + (this.escolta.size() == 1 ? " guardia" : " guardias") : "")
				+ (this.t > DURA - 60 * 20 ? " &7· &c" + Math.max(0, (DURA - this.t) / 20) + " s" : "");
		};
	}

	@Override
	float queda() {
		return switch (this.etapa) {
			case OLEADA -> (float) (this.cola.size() + this.tropa.size()) / Math.max(1, this.deLaOleada);
			case PAUSA -> 1;
			default -> this.total == 0 ? 1 : (float) (this.vida / this.total);
		};
	}

	@Override
	boolean acabada() {
		return this.t > 1 && (this.vida <= 0 || this.vivos().isEmpty() || this.t >= DURA);
	}

	/** El que más enemigos ha vencido, si no ha jugado sin compañía. */
	String mejor() {
		return this.son == 1 ? "" : this.bajas.entrySet().stream().max(Map.Entry.comparingByValue()).map(e -> "&fMás enemigos vencidos: &e" + e.getKey().nombre() + "&f, con &e" + e.getValue()).orElse("");
	}

	@Override
	void rematar() {
		this.bombas.forEach(Entity::discard);
		this.bombas.clear();
		this.cola.clear();
		this.jefe.hincha(0);
		if (this.gana()) {
			for (Mob m : this.tropa) {
				this.polvo(ParticleTypes.POOF, m.position().add(0, 1, 0), 14, 0.3, 0.6, 0.05);
				m.discard();
			}
			this.tropa.clear();
			this.decir("Vale, cabrones, la corona es vuestra. Pero el castillo tiene hipoteca.");
			this.jefe.gesto(Gesto.MUERE);
			this.polvo(ParticleTypes.EXPLOSION, this.pies().add(0, 2, 0), 12, 1.6, 1.6, 0);
			this.polvo(ParticleTypes.TOTEM_OF_UNDYING, this.cabeza(), 200, 1, 1.5, 0.7);
			this.sonido(SoundEvents.CREEPER_DEATH, 2, 0.5F);
		} else {
			this.tropa.forEach(m -> m.setTarget(null));
			this.decir("¿Ya está? Pues recoged a vuestros muertos, que esto no se limpia solo.");
			this.sonido(SoundEvents.PILLAGER_CELEBRATE, 1.6F, 0.7F);
		}
	}

	@Override
	void despues() {
		this.jefe.tick();
	}

	@Override
	void recoger() {
		if (this.jefe != null) {
			this.jefe.quitar();
			this.jefe = null;
			this.limpiar();
		}
		this.bombas.forEach(Entity::discard);
		this.bombas.clear();
		this.tropa.forEach(Entity::discard);
		this.tropa.clear();
	}
}
