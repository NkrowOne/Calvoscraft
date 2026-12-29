package gg.calvos.craft.juego;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Las parcelas son de modo creativo: quien puede construir en una y llega con el inventario vacío crea y vuela dentro de ella.
 * Fuera se juega en supervivencia, así que nada de lo creado puede salir: ni en el inventario, ni en el suelo, ni a lomos de una mula.
 */
public final class Obra {
	/** Bloques que se puede asomar fuera, para trabajar en la fachada sin perder el modo. */
	private static final int MARGEN = 4;
	private static final int CADA = 4;
	/** Para bajar con suavidad si se sale volando. */
	private static final int CAIDA = 20 * 20;
	private static final int REPETIR = 60 * 20;
	/** Animales, vehículos y soportes por parcela: sin tope, un puñado de huevos dejaría el servidor sin fuerzas. */
	private static final int CRIATURAS = 60;
	/** Lo de más abajo no se toca: Vaciado no lo repone, y debajo está el vacío. */
	private static final int CIMIENTOS = 5;

	/** Lo que solo sirve para dar tirones a los demás o abrir atajos. */
	private static final Set<Item> VETADOS = Set.of(
		Items.TNT, Items.TNT_MINECART, Items.END_CRYSTAL, Items.END_PORTAL_FRAME, Items.WITHER_SPAWN_EGG, Items.ENDER_DRAGON_SPAWN_EGG, Items.WARDEN_SPAWN_EGG,
		Items.ELDER_GUARDIAN_SPAWN_EGG, Items.SPAWNER, Items.TRIAL_SPAWNER
	);
	private static final Set<Identifier> CUENTAN = Set.of(Stats.PLAY_TIME, Stats.TOTAL_WORLD_TIME, Stats.TIME_SINCE_DEATH, Stats.TIME_SINCE_REST);

	/** Cómo estaba en supervivencia, para devolvérselo al salir. */
	private record Estado(int nivel, float progreso, int total, float vida, int comida, float saciedad, List<MobEffectInstance> efectos) {
		static final Codec<Estado> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("nivel").forGetter(Estado::nivel), Codec.FLOAT.fieldOf("progreso").forGetter(Estado::progreso), Codec.INT.fieldOf("total").forGetter(Estado::total),
			Codec.FLOAT.fieldOf("vida").forGetter(Estado::vida), Codec.INT.fieldOf("comida").forGetter(Estado::comida), Codec.FLOAT.fieldOf("saciedad").forGetter(Estado::saciedad),
			MobEffectInstance.CODEC.listOf().fieldOf("efectos").forGetter(Estado::efectos)
		).apply(i, Estado::new));

		static Estado de(ServerPlayer j) {
			return new Estado(
				j.experienceLevel, j.experienceProgress, j.totalExperience, j.getHealth(), j.getFoodData().getFoodLevel(), j.getFoodData().getSaturationLevel(),
				j.getActiveEffects().stream().map(MobEffectInstance::new).toList()
			);
		}

		void devolver(ServerPlayer j) {
			j.removeAllEffects();
			this.efectos.forEach(j::addEffect);
			j.setExperienceLevels(-1); // Para que el cliente se entere aunque el nivel sea el mismo.
			j.setExperienceLevels(this.nivel);
			j.experienceProgress = this.progreso;
			j.totalExperience = this.total;
			j.setHealth(this.vida);
			j.getFoodData().setFoodLevel(this.comida);
			j.getFoodData().setSaturation(this.saciedad);
		}
	}

	/** Lo lleva quien está en modo creativo de parcela. Se guarda en su archivo, con el inventario: si el servidor se corta, al volver se deshace. */
	private static final AttachmentType<Estado> ESTADO = AttachmentRegistry.create(
		Identifier.fromNamespaceAndPath(CalvosCraft.ID, "obra"), b -> b.persistent(Estado.CODEC).copyOnDeath()
	);
	/** De qué parcela es una entidad creada en ella; {@link #DE_FUERA} si la ha soltado alguien en supervivencia. */
	private static final AttachmentType<Integer> HOGAR = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "hogar"), Codec.INT);
	private static final int DE_FUERA = 0;

	private static final Map<UUID, Integer> AVISADOS = new HashMap<>();

	private Obra() {
	}

	public static void registrar() {
		ServerLivingEntityEvents.ALLOW_DEATH.register((quien, fuente, dano) -> {
			if (!(quien instanceof ServerPlayer j) || !activa(j)) {
				return true;
			}
			j.setHealth(j.getMaxHealth());
			Plano.Parcela p = cerca(j);
			Bienvenida.alSpawn(j);
			if (p != null) {
				Comandos.ir(j, p);
			}
			return false;
		});
	}

	public static boolean activa(Entity j) {
		return j.hasAttached(ESTADO);
	}

	/** Para lo que mezclaría lo creado con lo de supervivencia. @return si no puede, y ya se lo ha dicho */
	public static boolean impide(ServerPlayer j) {
		if (!activa(j)) {
			return false;
		}
		j.sendSystemMessage(Texto.de("&fNo disponible en modo creativo. Sal antes de la parcela"), true);
		return true;
	}

	public static boolean vetado(ItemStack i) {
		return VETADOS.contains(i.getItem());
	}

	public static boolean cuenta(Stat<?> s) {
		return s.getValue() instanceof Identifier cual && CUENTAN.contains(cual);
	}

	static boolean cimientos(Level nivel, BlockPos p) {
		return p.getY() < nivel.getMinY() + CIMIENTOS;
	}

	// --- Entrar y salir -------------------------------------------------------------------------------

	private static boolean suya(ServerPlayer j, int zona) {
		return zona > 0 && Parcelas.puede(zona, j.getUUID()) && Parcelas.titulo(zona).creativa;
	}

	/** Una parcela suya a menos de {@link #MARGEN}, o null. Cualquiera mide más que el margen, así que basta con mirar las esquinas y los lados. */
	private static Plano.Parcela cerca(ServerPlayer j) {
		if (j.level().dimension() != Level.OVERWORLD) {
			return null;
		}
		for (int x = -MARGEN; x <= MARGEN; x += MARGEN) {
			for (int z = -MARGEN; z <= MARGEN; z += MARGEN) {
				int zona = Plano.zona(j.getBlockX() + x, j.getBlockZ() + z);
				if (suya(j, zona)) {
					return Plano.PARCELAS.get(zona - 1);
				}
			}
		}
		return null;
	}

	private static boolean vacio(ServerPlayer j) {
		return j.getInventory().isEmpty() && j.containerMenu == j.inventoryMenu && j.inventoryMenu.getCarried().isEmpty() && j.inventoryMenu.getCraftSlots().isEmpty();
	}

	public static void tick(MinecraftServer servidor) {
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (activa(j)) {
				revisar(j);
			} else if (servidor.getTickCount() % CADA == 0 && j.gameMode() == GameType.SURVIVAL && j.isAlive() && j.level().dimension() == Level.OVERWORLD && Sesion.iniciada(j)) {
				llegar(j);
			}
		}
	}

	/** Se llama también en cuanto alguien es llevado a otro sitio: en el mismo instante podrían llegar más órdenes suyas. */
	public static void revisar(ServerPlayer j) {
		boolean cambiado = j.gameMode() != GameType.CREATIVE; // Un administrador con /gamemode.
		if (activa(j) && (cambiado || !j.isAlive() || cerca(j) == null || !Sesion.iniciada(j))) {
			terminar(j);
			avisarSalida(j);
		}
	}

	private static void llegar(ServerPlayer j) {
		int zona = Plano.zona(j.getBlockX(), j.getBlockZ());
		if (zona <= 0 || !Parcelas.puede(zona, j.getUUID())) {
			return;
		}
		Parcelas.Titulo t = Parcelas.titulo(zona);
		if (!t.creativa) {
			if (t.dueno.equals(j.getUUID())) {
				Mudanza.hacer(j, Plano.PARCELAS.get(zona - 1));
				toca(j); // Un aviso cada vez: lo de vaciar el inventario, más tarde.
			} else if (toca(j)) {
				j.sendSystemMessage(Texto.de("&fEsta parcela pasará a modo creativo cuando entre &6" + Parcelas.nombre(t.dueno)), true);
			}
		} else if (vacio(j)) {
			empezar(j);
		} else {
			pedir(j);
		}
	}

	/** Si hace más de un minuto del último aviso. */
	private static boolean toca(ServerPlayer j) {
		int ahora = CalvosCraft.servidor().getTickCount();
		Integer antes = AVISADOS.get(j.getUUID());
		if (antes != null && ahora - antes <= REPETIR) {
			return false;
		}
		AVISADOS.put(j.getUUID(), ahora);
		return true;
	}

	/** Cómo se activa, con su botón. */
	private static void pedir(ServerPlayer j) {
		if (toca(j)) {
			j.sendSystemMessage(
				Texto.aviso("&fPara construir en &amodo creativo&f, vacía antes tu inventario. ").append(Texto.boton("&e[Guardarlo en mi baúl]", "/baul guardar", "&7Podrás recuperarlo al salir de la parcela"))
			);
		}
	}

	private static void empezar(ServerPlayer j) {
		j.setAttached(ESTADO, Estado.de(j));
		j.stopRiding();
		j.removeAllEffects();
		j.setGameMode(GameType.CREATIVE);
		if (!j.onGround()) {
			j.getAbilities().flying = true;
			j.onUpdateAbilities();
		}
		j.level().playSound(null, j.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.4F, 1.6F);
		j.sendSystemMessage(Texto.de("&a&lModo creativo &7· &fSalta dos veces para volar"), true);
	}

	private static void terminar(ServerPlayer j) {
		boolean volaba = j.getAbilities().flying && j.isAlive();
		j.closeContainer();
		j.inventoryMenu.getCraftSlots().clearContent();
		j.inventoryMenu.setCarried(ItemStack.EMPTY);
		j.getInventory().clearContent();
		Estado antes = j.removeAttached(ESTADO);
		antes.devolver(j);
		if (j.gameMode() == GameType.CREATIVE) {
			j.setGameMode(GameType.SURVIVAL);
		}
		j.inventoryMenu.sendAllDataToRemote();
		if (volaba) {
			j.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, CAIDA, 0, false, false));
		}
	}

	private static void avisarSalida(ServerPlayer j) {
		if (Baul.vacio(j) || !Proteccion.ciudad(j)) {
			j.sendSystemMessage(Texto.de("&fHas salido de la parcela: vuelves a &esupervivencia"), true);
		} else {
			j.sendSystemMessage(Texto.aviso("&fVuelves a &esupervivencia&f. ").append(Texto.boton("&e[Abrir mi baúl]", "/baul", "&7Recupera tus objetos")));
		}
	}

	/** Al irse y al volver tras un corte: en el archivo del jugador siempre queda su estado de supervivencia. */
	public static void deshacer(ServerPlayer j) {
		if (activa(j)) {
			terminar(j);
		}
		AVISADOS.remove(j.getUUID());
	}

	// --- Que nada salga -------------------------------------------------------------------------------

	private static int zona(Entity e) {
		return e.level().dimension() == Level.OVERWORLD ? Plano.zona(e.getBlockX(), e.getBlockZ()) : -1;
	}

	private static boolean conDueno(int zona) {
		return zona > 0 && Parcelas.titulo(zona) != null;
	}

	/** Lo que suelta alguien en supervivencia sigue siendo suyo aunque caiga en una parcela. */
	public static void soltar(ItemEntity e) {
		e.setAttached(HOGAR, DE_FUERA);
	}

	static void adoptar(Entity e, int zona) {
		e.setAttached(HOGAR, zona);
	}

	public static boolean creada(Entity e) {
		Integer hogar = e.getAttached(HOGAR);
		return hogar != null && hogar > 0;
	}

	/** Al aparecer algo en una parcela. @return si se le deja */
	public static boolean nace(ServerLevel nivel, Entity e) {
		if (e instanceof Player || e instanceof Display || e instanceof LightningBolt || nivel.dimension() != Level.OVERWORLD || e.hasAttached(HOGAR)) {
			return true;
		}
		int zona = Plano.zona(e.getBlockX(), e.getBlockZ());
		if (zona == 0 && (e instanceof ItemEntity || e instanceof ExperienceOrb)) {
			zona = pegada(e);
		}
		if (!conDueno(zona)) {
			return true;
		}
		if (e instanceof WitherBoss || e instanceof EnderDragon || e instanceof PrimedTnt) {
			return false;
		}
		if (seQueda(e)) {
			Plano.Parcela p = Plano.PARCELAS.get(zona - 1);
			AABB dentro = new AABB(p.minX(), nivel.getMinY(), p.minZ(), p.maxX() + 1, nivel.getMaxY() + 1, p.maxZ() + 1);
			if (nivel.getEntitiesOfClass(Entity.class, dentro, Obra::seQueda).size() >= CRIATURAS) {
				for (ServerPlayer j : nivel.getEntitiesOfClass(ServerPlayer.class, dentro, Obra::activa)) {
					j.sendSystemMessage(Texto.de("&cLa parcela ha alcanzado el límite de " + CRIATURAS + " animales y vehículos"), true);
				}
				return false;
			}
		}
		adoptar(e, zona);
		return true;
	}

	private static boolean seQueda(Entity e) {
		return e instanceof Mob || e instanceof VehicleEntity || e instanceof ArmorStand;
	}

	/** La parcela que toca a este punto de la calle: una máquina en el borde puede escupir hacia fuera. */
	private static int pegada(Entity e) {
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				int zona = Plano.zona(e.getBlockX() + x, e.getBlockZ() + z);
				if (conDueno(zona)) {
					return zona;
				}
			}
		}
		return 0;
	}

	/** Lo creado en una parcela no pasa de su borde: lo suelto desaparece y lo que tiene vida o ruedas vuelve dentro. */
	public static void vigilar(Entity e) {
		Integer hogar = e.getAttached(HOGAR);
		if (hogar == null || hogar <= 0 || e.isRemoved() || zona(e) == hogar) {
			return;
		}
		if (e instanceof FireworkRocketEntity) {
			return;
		}
		if (e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof Projectile || e instanceof AreaEffectCloud || e instanceof FallingBlockEntity || e.level().dimension() != Level.OVERWORLD) {
			e.discard();
			return;
		}
		if (!seQueda(e)) {
			return;
		}
		Plano.Parcela p = Plano.PARCELAS.get(hogar - 1);
		e.ejectPassengers();
		e.stopRiding();
		double x = Mth.clamp(e.getX(), p.minX() + 1, p.maxX()), z = Mth.clamp(e.getZ(), p.minZ() + 1, p.maxZ()), y = e.getY();
		if (e.distanceToSqr(x, y, z) > 9) {
			x = p.minX() + p.lado() / 2.0;
			z = p.minZ() + p.lado() / 2.0;
			y = e.level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
		}
		e.teleportTo(x, y, z);
		e.setDeltaMovement(0, 0, 0);
	}

	/** Si este jugador puede quedarse con algo del suelo: lo creado, solo quien está creando; lo demás, solo quien no. */
	public static boolean recoge(Player j, Entity e) {
		return !(j instanceof ServerPlayer) || Proteccion.libre(j) || creada(e) == activa(j);
	}

	/** Un animal traído de fuera no se lleva lo creado, ni al revés. */
	public static boolean iguales(Entity a, Entity b) {
		return creada(a) == creada(b);
	}

	/** Dentro de una parcela, un dispensador solo viste a lo creado en ella. */
	public static boolean ajeno(Entity e) {
		return conDueno(zona(e)) && !creada(e) && !activa(e);
	}

	/** Pociones lanzadas desde una parcela, o por quien está creando, sobre quien juega en supervivencia. */
	public static boolean efectoAjeno(Entity victima, Entity origen) {
		if (origen == null || origen == victima || !(victima instanceof ServerPlayer j) || activa(j) || !Proteccion.ciudad(j)) {
			return false;
		}
		Entity autor = origen instanceof TraceableEntity t ? t.getOwner() : null;
		return creada(origen) || activa(origen) || autor != null && (creada(autor) || activa(autor));
	}

	public static boolean parcela(Level nivel, BlockPos p) {
		return nivel.dimension() == Level.OVERWORLD && Plano.zona(p.getX(), p.getZ()) > 0;
	}
}
