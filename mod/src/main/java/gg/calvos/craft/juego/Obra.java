package gg.calvos.craft.juego;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Terreno;
import gg.calvos.craft.ciudad.FigurasBedrock;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.util.Prediction;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Las parcelas son de modo creativo: quien puede construir en una crea y vuela dentro de ella, con lo que llevaba encima guardado en el baúl morado de la entrada.
 * Fuera se juega en supervivencia, así que nada de lo creado puede salir: ni en el inventario, ni en el suelo, ni a lomos de una mula.
 */
public final class Obra {
	/** Bloques que se puede asomar fuera, para trabajar en la fachada sin perder el modo. */
	private static final int MARGEN = 5;
	/** Lo que se puede estar más lejos todavía, con un aviso en pantalla. */
	private static final int GRACIA = 4 * 20;
	/** A más distancia de la parcela, o más alto sobre su suelo, el modo acaba en el acto y sin aviso. */
	private static final int LIMITE = 10, TECHO = 80;
	private static final int CADA = 4;
	/** Para bajar sin daño si se sale volando fuera de la ciudad: lo más que dura, porque se acaba al llegar al suelo. */
	private static final int CAIDA = 20 * 20;
	private static final int REPETIR = 60 * 20;
	/** Vehículos y soportes por parcela. Las criaturas van aparte, en {@link #criaturas}. */
	private static final int VEHICULOS = 60;
	/** Lo de más abajo no se toca: Vaciado no lo repone, y debajo está el vacío. */
	private static final int CIMIENTOS = 5;
	/** Cofres dentro de cofres que se revisan; nadie necesita más. */
	private static final int ANIDADO = 8;

	/** Lo que solo sirve para dar tirones a los demás o abrir atajos. */
	private static final Set<Item> VETADOS = Set.of(
		Items.TNT, Items.TNT_MINECART, Items.END_CRYSTAL, Items.END_PORTAL_FRAME, Items.WITHER_SPAWN_EGG, Items.ENDER_DRAGON_SPAWN_EGG, Items.WARDEN_SPAWN_EGG,
		Items.ELDER_GUARDIAN_SPAWN_EGG, Items.SPAWNER, Items.TRIAL_SPAWNER
	);
	private static final Set<Identifier> CUENTAN = Set.of(Stats.PLAY_TIME, Stats.TOTAL_WORLD_TIME, Stats.TIME_SINCE_DEATH, Stats.TIME_SINCE_REST);

	/** Cómo estaba en supervivencia, para devolvérselo al salir. */
	record Estado(int nivel, float progreso, int total, float vida, int comida, float saciedad, List<MobEffectInstance> efectos, List<ItemStackWithSlot> objetos) {
		static final Codec<Estado> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("nivel").forGetter(Estado::nivel), Codec.FLOAT.fieldOf("progreso").forGetter(Estado::progreso), Codec.INT.fieldOf("total").forGetter(Estado::total),
			Codec.FLOAT.fieldOf("vida").forGetter(Estado::vida), Codec.INT.fieldOf("comida").forGetter(Estado::comida), Codec.FLOAT.fieldOf("saciedad").forGetter(Estado::saciedad),
			MobEffectInstance.CODEC.listOf().fieldOf("efectos").forGetter(Estado::efectos), Baul.tolerante(ItemStackWithSlot.CODEC).optionalFieldOf("objetos", List.of()).forGetter(Estado::objetos)
		).apply(i, Estado::new));

		/** El Centinela y las torretas no cuentan: siempre se llevan encima. */
		boolean vacio() {
			return this.objetos.stream().allMatch(i -> ObjetoBase.es(i.stack()));
		}

		static Estado de(ServerPlayer j) {
			Inventory lleva = j.getInventory();
			return new Estado(
				j.experienceLevel, j.experienceProgress, j.totalExperience, j.getHealth(), j.getFoodData().getFoodLevel(), j.getFoodData().getSaturationLevel(),
				j.getActiveEffects().stream().map(MobEffectInstance::new).toList(),
				IntStream.range(0, lleva.getContainerSize()).filter(i -> !lleva.getItem(i).isEmpty() && !Prueba.es(lleva.getItem(i)) && !Muestrario.es(lleva.getItem(i))).mapToObj(i -> new ItemStackWithSlot(i, lleva.getItem(i).copy())).toList()
			);
		}

		Estado con(List<ItemStackWithSlot> objetos) {
			return new Estado(this.nivel, this.progreso, this.total, this.vida, this.comida, this.saciedad, this.efectos, objetos);
		}

		void devolver(ServerPlayer j) {
			for (ItemStackWithSlot i : this.objetos) {
				if (i.isValidInContainer(j.getInventory().getContainerSize())) {
					j.getInventory().setItem(i.slot(), i.stack().copy());
				} else {
					j.getInventory().placeItemBackInInventory(i.stack().copy(), Prediction.SERVER_ONLY);
				}
			}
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

	/** Lo lleva quien está en modo creativo de parcela. Se guarda en su archivo, en el sitio del inventario: si el servidor se corta, al volver se deshace sin perder ni duplicar nada. */
	private static final AttachmentType<Estado> ESTADO = AttachmentRegistry.create(
		Identifier.fromNamespaceAndPath(CalvosCraft.ID, "obra"), b -> b.persistent(Estado.CODEC).copyOnDeath()
	);
	/** De qué parcela es una entidad creada en ella; {@link #DE_FUERA} si la ha soltado alguien en supervivencia. */
	private static final AttachmentType<Integer> HOGAR = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "hogar"), Codec.INT);
	private static final int DE_FUERA = 0;
	/** Lo lleva quien está bajando tras salir volando de la ciudad: los tics de caída lenta que ya tenía por su cuenta, o 0. Se guarda por si se va a media bajada. */
	private static final AttachmentType<Integer> BAJANDO = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "bajando"), Codec.INT);

	/** Mientras vuelve a aparecer la montura con la que alguien se desconectó: es suya, no de la parcela. */
	private static boolean montura;
	/** La criatura creada que está actuando o recibiendo un golpe ahora mismo: lo que suelte no aparece. */
	private static Entity actua;
	/** La criatura a la que le toca moverse ahora mismo, creada o no. */
	private static Entity turno;
	/** Mientras se golpea algo traído de fuera: lo que suelte es de quien lo trajo. */
	private static boolean propia;
	/** Mientras el juego decide si aparecen el vendedor ambulante, los fantasmas o las patrullas. */
	private static boolean visita;
	/** El último tic en el que cada jugador ha golpeado a una criatura creada. */
	private static final Map<UUID, Integer> GOLPES = new HashMap<>();
	/** Mientras una criatura se convierte en otra, como el renacuajo en rana: sigue siendo la misma, y no cuenta dos veces. */
	private static boolean cambia;

	private static final Map<UUID, Integer> AVISADOS = new HashMap<>();
	/** Cuántos tics lleva lejos de la parcela quien está creando. */
	private static final Map<UUID, Integer> LEJOS = new HashMap<>();
	/** Quien ha salido del modo a propósito: no vuelve a empezar solo mientras siga en la parcela. */
	private static final Set<UUID> EN_PAUSA = new HashSet<>();
	/** Quien ha salido del modo por subir demasiado: no vuelve a empezar solo hasta que llegue abajo. */
	private static final Set<UUID> CAYENDO = new HashSet<>();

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

	/** Lo de supervivencia de quien está creando. */
	static Estado guardado(ServerPlayer j) {
		return j.getAttached(ESTADO);
	}

	static void guardar(ServerPlayer j, Estado e) {
		j.setAttached(ESTADO, e);
	}

	/** Su inventario de supervivencia, por huecos: el que lleva encima o, mientras construye, el que tiene guardado. */
	static Map<Integer, ItemStack> lleva(ServerPlayer j) {
		List<ItemStackWithSlot> l = activa(j) ? j.getAttached(ESTADO).objetos : Estado.de(j).objetos;
		return l.stream().collect(Collectors.toMap(ItemStackWithSlot::slot, ItemStackWithSlot::stack, (a, b) -> a));
	}

	/** Para lo que mezclaría lo creado con lo de supervivencia. @return si no puede, y ya se lo ha dicho */
	public static boolean impide(ServerPlayer j) {
		if (!activa(j)) {
			return false;
		}
		j.sendSystemMessage(Texto.de("&fNo disponible en modo creativo. Sal antes de la parcela"), true);
		return true;
	}

	/** También revisa lo que lleve dentro. */
	public static boolean vetado(ItemStack i) {
		return !i.isEmpty() && (vetado(i, 0) || disfrazado(i));
	}

	/** Un huevo del que saldría otra cosa que la suya. */
	private static boolean trucado(ItemStack i) {
		return i.getItem() instanceof SpawnEggItem && SpawnEggItem.getType(i) != SpawnEggItem.getType(new ItemStack(i.getItem()));
	}

	private static boolean vetado(ItemStack i, int dentro) {
		if (VETADOS.contains(i.getItem()) || trucado(i) || dentro > ANIDADO) {
			return true;
		}
		var cofre = i.get(DataComponents.CONTAINER);
		var saco = i.get(DataComponents.BUNDLE_CONTENTS);
		return cofre != null && cofre.nonEmptyItemCopyStream().anyMatch(x -> vetado(x, dentro + 1))
			|| saco != null && saco.itemCopies().anyMatch(x -> vetado(x, dentro + 1));
	}

	/** La marca de origen solo la pone este mod. */
	private static boolean disfrazado(ItemStack i) {
		return !i.getComponentsPatch().isEmpty() && ItemStack.CODEC.encodeStart(CalvosCraft.servidor().registryAccess().createSerializationContext(NbtOps.INSTANCE), i)
			.result().map(t -> t.toString().contains(HOGAR.identifier().toString())).orElse(true);
	}

	/** Lo que llega a otros jugadores a cambio de monedas no se hace en modo creativo, tampoco en el de los administradores. @return si no puede, y ya se lo ha dicho */
	static boolean impideVender(ServerPlayer j) {
		if (impide(j)) {
			return true;
		}
		if (!j.isCreative()) {
			return false;
		}
		j.sendSystemMessage(Texto.de("&fNo disponible en modo creativo. Vuelve antes a &e/gamemode survival"), true);
		return true;
	}

	public static boolean cuenta(Stat<?> s) {
		return s.getValue() instanceof Identifier cual && CUENTAN.contains(cual);
	}

	static boolean cimientos(Level nivel, BlockPos p) {
		return p.getY() < nivel.getMinY() + CIMIENTOS;
	}

	// --- Entrar y salir -------------------------------------------------------------------------------

	static boolean suya(Player j, int zona) {
		return zona > 0 && Parcelas.puede(zona, j.getUUID()) && Parcelas.titulo(zona).creativa;
	}

	/** Una parcela suya a menos de {@link #MARGEN}, o null. */
	private static Plano.Parcela cerca(ServerPlayer j) {
		return cerca(j, MARGEN, zona -> suya(j, zona));
	}

	/** Cualquier parcela mide más que el margen, así que basta con mirar las esquinas y los lados. */
	private static Plano.Parcela cerca(ServerPlayer j, int margen, IntPredicate vale) {
		if (j.level().dimension() != Level.OVERWORLD) {
			return null;
		}
		for (int x = -margen; x <= margen; x += margen) {
			for (int z = -margen; z <= margen; z += margen) {
				int zona = Plano.zona(j.getBlockX() + x, j.getBlockZ() + z);
				if (zona > 0 && vale.test(zona)) {
					return Plano.PARCELAS.get(zona - 1);
				}
			}
		}
		return null;
	}

	private static boolean vacio(ServerPlayer j) {
		return !j.getInventory().contains(i -> !i.isEmpty() && !ObjetoBase.es(i)) && j.containerMenu == j.inventoryMenu && j.inventoryMenu.getCarried().isEmpty() && j.inventoryMenu.getCraftSlots().isEmpty();
	}

	public static void tick(MinecraftServer servidor) {
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (j.hasAttached(BAJANDO)) {
				bajar(j);
			}
			if (activa(j)) {
				seguir(j);
			} else if (servidor.getTickCount() % CADA == 0 && j.gameMode() == GameType.SURVIVAL && j.isAlive() && j.level().dimension() == Level.OVERWORLD && Sesion.iniciada(j) && !Construir.activo(j)) {
				llegar(j);
			}
		}
	}

	/** En cuanto alguien es llevado a otro sitio, sin esperar: en el mismo instante podrían llegar más órdenes suyas. */
	public static void revisar(ServerPlayer j) {
		if (activa(j) && cerca(j) == null) {
			salir(j);
		}
	}

	private static void seguir(ServerPlayer j) {
		if (!j.isAlive()) {
			return; // Lo suyo se le devuelve al reaparecer.
		}
		boolean cambiado = j.gameMode() != GameType.CREATIVE; // Un administrador con /gamemode.
		if (cambiado || !Sesion.iniciada(j) || !Proteccion.ciudad(j)) {
			salir(j);
			return;
		}
		Plano.Parcela p = cerca(j, LIMITE, zona -> suya(j, zona));
		if (p == null || j.getBlockY() - p.y() > TECHO) {
			CAYENDO.add(j.getUUID());
			salir(j);
			return;
		}
		if (cerca(j) != null) {
			if (LEJOS.remove(j.getUUID()) != null) {
				j.sendSystemMessage(Texto.de("&a&lModo creativo"), true);
			}
			return;
		}
		int lleva = LEJOS.merge(j.getUUID(), 1, Integer::sum) - 1;
		if (lleva >= GRACIA) {
			salir(j);
		} else if (lleva % 20 == 0) {
			// Una línea pequeña y un toque suave al empezar: ni tapa la vista ni interrumpe a quien construye.
			j.sendSystemMessage(Texto.de("&fVuelve a tu parcela · Supervivencia en &e" + (GRACIA - lleva) / 20 + " s"), true);
			if (lleva == 0) {
				j.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_HAT, SoundSource.PLAYERS, j.getX(), j.getY(), j.getZ(), 0.5F, 1.2F, 0));
			}
		}
	}

	private static void llegar(ServerPlayer j) {
		int zona = Plano.zona(j.getBlockX(), j.getBlockZ());
		if (zona <= 0 || !Parcelas.puede(zona, j.getUUID())) {
			EN_PAUSA.remove(j.getUUID());
			CAYENDO.remove(j.getUUID());
			return;
		}
		if (j.onGround() || j.isInWater() || j.isInLava() || j.isPassenger()) {
			CAYENDO.remove(j.getUUID());
		}
		if (EN_PAUSA.contains(j.getUUID()) || CAYENDO.contains(j.getUUID())) {
			return;
		}
		Parcelas.Titulo t = Parcelas.titulo(zona);
		if (!t.creativa) {
			if (t.dueno.equals(j.getUUID())) {
				Mudanza.hacer(j, Plano.PARCELAS.get(zona - 1));
				toca(j); // Un aviso cada vez: lo del baúl morado, más tarde.
			} else if (toca(j)) {
				j.sendSystemMessage(Texto.de("&fEsta parcela pasará a modo creativo cuando entre &6" + Parcelas.nombre(t.dueno)), true);
			}
		} else if (vacio(j)) {
			empezar(j, Plano.PARCELAS.get(zona - 1));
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
				Texto.aviso("&fEl baúl morado activa el &amodo creativo&f. ").append(Texto.boton("&a[Activar]", "/creativo", "&7Tu inventario queda guardado en el baúl y lo recuperas al salir"))
			);
		}
	}

	static void sinMuebles(ServerPlayer j) {
		pedirPara(j, "&fElige tus muebles en el modo creativo de tu parcela. En supervivencia, cómpralos en &e/mercado&f.");
	}

	/** Algo que solo se hace en modo creativo: si está en una parcela suya, con el botón para activarlo. */
	static void pedirPara(ServerPlayer j, String que) {
		MutableComponent linea = Texto.aviso(que);
		if (suya(j) != null) {
			linea.append(" ").append(Texto.boton("&a[Activar]", "/creativo", "&7Tu inventario queda guardado en el baúl y lo recuperas al salir"));
		}
		j.sendSystemMessage(linea);
	}

	/** La parcela en la que está, o a cuya entrada ha llegado, si puede construir en ella. */
	private static Plano.Parcela suya(ServerPlayer j) {
		return cerca(j, MARGEN, zona -> Parcelas.puede(zona, j.getUUID()));
	}

	/** El comando /creativo. */
	static void alternar(ServerPlayer j) {
		Plano.Parcela p = activa(j) ? cerca(j) : suya(j);
		if (p != null || activa(j)) {
			alternar(j, p);
		} else {
			j.sendSystemMessage(Texto.de("&fEl modo creativo se activa en tu parcela: &e/parcela"), true);
		}
	}

	/** Al abrir el baúl morado: guarda lo que se lleva encima y empieza, o lo devuelve y acaba. */
	static void alternar(ServerPlayer j, Plano.Parcela p) {
		if (activa(j)) {
			EN_PAUSA.add(j.getUUID());
			if (p != null) {
				BaulMorado.abrir(j.level(), p);
			}
			salir(j);
			return;
		}
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		if (t == null || !Parcelas.puede(p.id(), j.getUUID())) {
			Ventanas.parcela(j, p);
		} else if (!t.creativa && !t.dueno.equals(j.getUUID())) {
			j.sendSystemMessage(Texto.de("&fEsta parcela pasará a modo creativo cuando entre &6" + Parcelas.nombre(t.dueno)), true);
		} else if (j.gameMode() == GameType.SURVIVAL && j.isAlive()) {
			if (!t.creativa) {
				Mudanza.hacer(j, p);
			}
			empezar(j, p);
		}
	}

	/** La caída lenta es solo para llegar al suelo: si durase más, los saltos parecerían de poca gravedad. */
	private static void bajar(ServerPlayer j) {
		if (!Sesion.iniciada(j)) {
			// En la sala de espera pisa suelo, pero al identificarse vuelve al aire donde estaba.
			j.addEffect(caidaLenta());
		} else if (j.onGround() || j.isInWater() || j.isInLava() || j.isPassenger() || !j.hasEffect(MobEffects.SLOW_FALLING)) {
			posar(j);
		}
	}

	private static MobEffectInstance caidaLenta() {
		return new MobEffectInstance(MobEffects.SLOW_FALLING, CAIDA, 0, false, false);
	}

	/** Retira la caída lenta de la salida y deja lo que quede de la que ya tenía. */
	private static void posar(ServerPlayer j) {
		Integer propia = j.removeAttached(BAJANDO);
		MobEffectInstance lleva = j.getEffect(MobEffects.SLOW_FALLING);
		if (propia == null || lleva == null || lleva.isVisible()) {
			return; // Si se ve, viene de una poción tomada durante la bajada.
		}
		j.removeEffect(MobEffects.SLOW_FALLING);
		int queda = propia - (CAIDA - lleva.getDuration());
		if (queda > 0) {
			j.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, queda));
		}
	}

	private static void empezar(ServerPlayer j, Plano.Parcela p) {
		Construir.apagar(j);
		posar(j); // Antes de guardar su estado, o la caída lenta volvería con él al salir.
		j.closeContainer();
		j.inventoryMenu.removed(j); // Lo que tuviera a medio colocar vuelve al inventario.
		j.stopRiding();
		Estado antes = Estado.de(j);
		j.getInventory().clearContent();
		j.setAttached(ESTADO, antes);
		EN_PAUSA.remove(j.getUUID());
		j.removeAllEffects();
		j.setGameMode(GameType.CREATIVE);
		if (!j.onGround()) {
			j.getAbilities().flying = true;
			j.onUpdateAbilities();
		}
		j.level().playSound(null, j.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.4F, 1.6F);
		if (!antes.vacio()) {
			BaulMorado.abrir(j.level(), p);
		}
		j.sendSystemMessage(Texto.de("&a&lModo creativo &7· &f" + (antes.vacio() ? "Salta dos veces para volar" : "Tu inventario está guardado en el baúl")), true);
		Muestrario.empezar(j);
	}

	/** @return si tenía algo guardado */
	private static boolean terminar(ServerPlayer j) {
		boolean volaba = j.getAbilities().flying && j.isAlive();
		j.stopRiding(); // Las alforjas de lo creado también son creadas.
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
		if (volaba && !Proteccion.ciudad(j)) { // En la ciudad no hay daño por caída.
			MobEffectInstance propia = j.getEffect(MobEffects.SLOW_FALLING);
			if (propia == null || propia.endsWithin(CAIDA)) {
				j.setAttached(BAJANDO, propia == null ? 0 : propia.getDuration());
				j.addEffect(caidaLenta());
			}
		}
		return !antes.vacio();
	}

	/** Al cambiar de modo con /gamemode: si creaba en una parcela, recupera antes lo suyo, y el modo elegido se mantiene aunque siga en ella. */
	public static void elegir(ServerPlayer j) {
		if (activa(j) && j.isAlive()) {
			terminar(j);
			LEJOS.remove(j.getUUID());
		}
		EN_PAUSA.add(j.getUUID());
	}

	static void salir(ServerPlayer j) {
		boolean copias = Muestrario.lleva(j), devuelto = terminar(j);
		LEJOS.remove(j.getUUID());
		j.sendSystemMessage(Texto.de("&e&lSupervivencia &7· &f" + (devuelto ? "Has recuperado tu inventario" : "Has salido del modo creativo")), true);
		if (copias) {
			Muestrario.retiradas(j, devuelto);
		}
		if (Baul.hayPremios(j)) {
			j.sendSystemMessage(Baul.aviso(j, "Los objetos recibidos mientras construías están"));
		}
	}

	/** Quien muere mientras crea recupera lo suyo al reaparecer: un cuerpo muerto lo perdería. */
	public static void reaparecer(ServerPlayer j) {
		if (activa(j)) {
			salir(j);
		}
	}

	/** Al irse y al volver tras un corte: en el archivo del jugador siempre queda su estado de supervivencia. */
	public static void deshacer(ServerPlayer j) {
		if (activa(j) && j.isAlive()) {
			terminar(j);
		}
		AVISADOS.remove(j.getUUID());
		LEJOS.remove(j.getUUID());
		EN_PAUSA.remove(j.getUUID());
		CAYENDO.remove(j.getUUID());
		GOLPES.remove(j.getUUID());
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

	/** Quien vacía su inventario en el suelo de su parcela quiere recogerlo después: el modo creativo no empieza solo. */
	public static void soltar(ServerPlayer j, ItemEntity e) {
		soltar(e);
		int zona = zona(j);
		if (zona > 0 && Parcelas.puede(zona, j.getUUID())) {
			EN_PAUSA.add(j.getUUID());
		}
	}

	static void adoptar(Entity e, int zona) {
		e.setAttached(HOGAR, zona);
	}

	public static boolean creada(Entity e) {
		Integer hogar = e.getAttached(HOGAR);
		return hogar != null && hogar > 0;
	}

	/** Un animal o un vehículo de supervivencia. */
	public static boolean deFuera(Entity e) {
		return (e instanceof Mob || e instanceof VehicleEntity) && !creada(e);
	}

	/** Si está en una parcela pero lo ha traído alguien. Lo que suelte se puede recoger en supervivencia. */
	public static boolean suyoAqui(Entity e) {
		return deFuera(e) && conDueno(zona(e));
	}

	/** Si está dentro de la parcela en la que se creó. */
	public static boolean enCasa(Entity e) {
		return creada(e) && zona(e) == e.getAttached(HOGAR);
	}

	/** La montura de quien se conecta vuelve como estaba. */
	public static void conMontura(Runnable aparecer) {
		montura = true;
		try {
			aparecer.run();
		} finally {
			montura = false;
		}
	}

	/** Al aparecer algo en una parcela. Las piezas de la ciudad que ven los de Bedrock son, por dentro, cristales del End. @return si se le deja */
	public static boolean nace(ServerLevel nivel, Entity e) {
		if (e instanceof Player || e instanceof Display || e instanceof FigurasBedrock.Ancla || e instanceof LightningBolt || nivel.dimension() != Level.OVERWORLD || montura || creada(e)) {
			return true;
		}
		if (visita && e instanceof Mob && Plano.enCiudad(e.getBlockX(), e.getBlockZ())) {
			// Dentro de la muralla solo entra el vendedor ambulante con sus llamas, y no es de ninguna parcela.
			return e instanceof WanderingTrader || e instanceof TraderLlama;
		}
		if (propia && (e instanceof ItemEntity || e instanceof ExperienceOrb)) {
			e.setAttached(HOGAR, DE_FUERA);
			return true;
		}
		if (actua != null && (e instanceof ItemEntity || e instanceof ExperienceOrb || Plano.zona(e.getBlockX(), e.getBlockZ()) != actua.getAttached(HOGAR))) {
			return false; // Lo creado no suelta nada, ni llama a otros fuera de su parcela.
		}
		boolean suelto = e instanceof ItemEntity || e instanceof Projectile;
		if (suelto && e.hasAttached(HOGAR)) {
			return true;
		}
		int zona = Plano.zona(e.getBlockX(), e.getBlockZ());
		if (zona == 0 && (e instanceof ItemEntity || e instanceof ExperienceOrb)) {
			zona = pegada(e);
		}
		if (e instanceof Projectile lanzado && lanzado.getOwner() instanceof ServerPlayer autor) {
			if (activa(autor)) {
				if (!suya(autor, zona) && !(e instanceof FireworkRocketEntity)) {
					return false; // Asomado fuera de su parcela no lanza nada.
				}
			} else if (conDueno(zona)) {
				e.setAttached(HOGAR, DE_FUERA); // Una flecha o un tridente de supervivencia: podrá recogerlo.
				return true;
			}
		}
		if (Vaciado.enMarcha(zona)) {
			return false;
		}
		if (!conDueno(zona)) {
			return true;
		}
		if (e instanceof WitherBoss || e instanceof EnderDragon || e instanceof Warden || e instanceof ElderGuardian || e instanceof PrimedTnt || e instanceof MinecartTNT || e instanceof EndCrystal) {
			return false;
		}
		if (seQueda(e) && !cambia) {
			Plano.Parcela p = Plano.PARCELAS.get(zona - 1);
			AABB dentro = new AABB(p.minX(), nivel.getMinY(), p.minZ(), p.maxX() + 1, nivel.getMaxY() + 1, p.maxZ() + 1);
			boolean viva = e instanceof Mob;
			int tope = viva ? criaturas(p) : VEHICULOS;
			if (nivel.getEntitiesOfClass(Entity.class, dentro, x -> seQueda(x) && x instanceof Mob == viva && creada(x) && x.isAlive()).size() >= tope) {
				for (ServerPlayer j : nivel.getEntitiesOfClass(ServerPlayer.class, dentro, Obra::activa)) {
					j.sendSystemMessage(Texto.de("&fEsta parcela admite &e" + tope + (viva ? " criaturas&f. Elimina una para crear otra" : " vehículos y soportes")), true);
				}
				return false;
			}
		}
		adoptar(e, zona);
		return true;
	}

	/** Las criaturas que se pueden crear en una parcela: animales, monstruos, aldeanos y gólems. Las que ya hubiera de más se quedan. */
	private static int criaturas(Plano.Parcela p) {
		return switch (p.tamano()) {
			case PEQUENA -> 3;
			case MEDIANA -> 5;
			case GRANDE -> 7;
		};
	}

	/** Las criaturas creadas en una parcela no dejan nada en el suelo: ni botín, ni huevos, ni lana, ni experiencia. */
	public static boolean sueltaNada(Entity e) {
		return seQueda(e) && creada(e);
	}

	/** Mientras actúa o la tocan. */
	public static <T> T actuando(Entity e, Supplier<T> hace) {
		return e instanceof Mob && creada(e) ? con(e, false, hace) : hace.get();
	}

	/** Mientras recibe un golpe. */
	public static <T> T golpeado(Entity e, DamageSource fuente, Supplier<T> hace) {
		if (suyoAqui(e)) {
			return con(null, true, hace);
		}
		if (e instanceof Mob && creada(e) && fuente.getEntity() instanceof ServerPlayer j) {
			GOLPES.put(j.getUUID(), CalvosCraft.servidor().getTickCount());
		}
		return actuando(e, hace);
	}

	private static <T> T con(Entity quien, boolean suyo, Supplier<T> hace) {
		Entity antes = actua;
		boolean antesSuyo = propia;
		actua = quien;
		propia = suyo;
		try {
			return hace.get();
		} finally {
			actua = antes;
			propia = antesSuyo;
		}
	}

	/** Mientras se mueve. */
	public static void mover(Entity e, Runnable hace) {
		Entity antes = turno;
		turno = e instanceof Mob ? e : null; // Quien va montado actúa por su cuenta.
		try {
			con(e instanceof Mob && creada(e) ? e : null, false, () -> {
				hace.run();
				return null;
			});
		} finally {
			turno = antes;
		}
	}

	/** Mientras el juego reparte sus apariciones especiales. El gato buscaba sitio en un trozo a medio crear y detuvo el servidor 23 s. */
	public static void visitas(Runnable hace) {
		visita = true;
		boolean antes = Terreno.sinCrear;
		Terreno.sinCrear = true;
		try {
			hace.run();
		} finally {
			visita = false;
			Terreno.sinCrear = antes;
		}
	}

	/** Lo que un animal cambia a su paso, como la nieve que deja un gólem, solo vale dentro de la parcela en la que está. */
	public static boolean pisa(Level nivel, BlockPos p) {
		if (turno == null || nivel.dimension() != Level.OVERWORLD || !Plano.enCiudad(p.getX(), p.getZ())) {
			return false;
		}
		int zona = Plano.zona(p.getX(), p.getZ());
		return zona <= 0 || zona != zona(turno);
	}

	/** Vencer a una criatura creada no cuenta para encargos, misiones ni progresos. */
	public static boolean noCuenta(ServerPlayer j) {
		return activa(j) || actua != null || GOLPES.getOrDefault(j.getUUID(), -1) == CalvosCraft.servidor().getTickCount();
	}

	/** Si delante de una máquina hay un animal o un vehículo de fuera, no le pone ni le quita nada. */
	public static boolean hayDeFuera(ServerLevel nivel, BlockPos p) {
		return parcela(nivel, p) && !nivel.getEntitiesOfClass(Entity.class, new AABB(p), Obra::deFuera).isEmpty();
	}

	public static <T> T cambiando(Entity e, Supplier<T> hace) {
		boolean antes = cambia;
		cambia = creada(e);
		try {
			return hace.get();
		} finally {
			cambia = antes;
		}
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
		if (hogar == null || hogar <= 0 || e.isRemoved()) {
			return;
		}
		if (!conDueno(hogar)) {
			e.discard(); // Su parcela se ha dejado mientras estaba sin cargar.
			return;
		}
		if (zona(e) == hogar) {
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

	/** Pociones lanzadas desde una parcela, o por quien está creando, sobre quien juega en supervivencia. Y las de cualquiera sobre los animales de otro. */
	public static boolean efectoAjeno(Entity victima, Entity origen) {
		if (victima instanceof Mob) {
			Entity quien = origen instanceof TraceableEntity t ? t.getOwner() : origen;
			return quien instanceof Player j && !Proteccion.puedeGolpear(j, victima);
		}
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
