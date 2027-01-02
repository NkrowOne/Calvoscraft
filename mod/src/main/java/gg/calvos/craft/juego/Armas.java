package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Premios.Rareza;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Las armas exclusivas. Son armas completas, con el daño, la velocidad y el alcance de una normal de su tipo (de diamante, las que tienen material). La habilidad solo funciona con criaturas hostiles, así que no da ventaja ante otros jugadores.
 * Cada una lleva a su dueño, que no la pierde (ver {@link Propio}), y el número de ejemplar: solo vale el último que se le ha entregado. Se desgastan como las demás y solo se reparan en el taller; la que se vuelve a entregar conserva el desgaste.
 * Las primeras eran solo un aspecto que se ponía en un arma propia ({@link #poner}); las que lo llevan lo conservan. Los modelos salen de herramientas/generar_armas.py.
 */
public final class Armas {
	private static final String MARCA = "calvoscraft_arma", DUENO = "calvoscraft_arma_de", EJEMPLAR = "calvoscraft_arma_n";
	/** Cada cuánto se repasa lo que lleva cada uno en la mano, en ticks. */
	private static final int REPASO = 20;
	/** Victorias para las dos que se ganan luchando. */
	static final int REYES = 10, TEJEDORAS = 3;

	enum Tipo {
		ESPADA("Espada", Items.DIAMOND_SWORD, 7, i -> i.is(ItemTags.SWORDS)), HACHA("Hacha", Items.DIAMOND_AXE, 9, i -> i.is(ItemTags.AXES)),
		AZADA("Azada", Items.DIAMOND_HOE, 0, i -> i.is(ItemTags.HOES)), ARCO("Arco", Items.BOW, 0, i -> i.is(Items.BOW)), BALLESTA("Ballesta", Items.CROSSBOW, 0, i -> i.is(Items.CROSSBOW)),
		TRIDENTE("Tridente", Items.TRIDENT, 9, i -> i.is(Items.TRIDENT)), MAZA("Maza", Items.MACE, 6, i -> i.is(Items.MACE)),
		ESCUDO("Escudo", Items.SHIELD, 0, i -> i.is(Items.SHIELD)),
		// Estos, solo para los aspectos (ver Aspectos).
		LANZA("Lanza", Items.DIAMOND_SPEAR, 0, i -> i.is(ItemTags.SPEARS)),
		PICO("Pico", Items.DIAMOND_PICKAXE, 0, i -> i.is(ItemTags.PICKAXES));

		final String nombre;
		/** El arma que se entrega. */
		final Item base;
		/** El daño de un golpe, o 0 si no es de golpear. */
		private final int dano;
		final Predicate<ItemStack> es;

		Tipo(String nombre, Item base, int dano, Predicate<ItemStack> es) {
			this.nombre = nombre;
			this.base = base;
			this.dano = dano;
			this.es = es;
		}

		boolean diamante() {
			return this == ESPADA || this == HACHA || this == AZADA;
		}

		/** Para las tiendas: «Espada · 7 de daño». */
		String cifras() {
			return this.nombre + (this.dano > 0 ? " · " + this.dano + " de daño" : "");
		}
	}

	/** @param como cómo se consigue la que no sale en la cápsula, o null; @param precio en monedas, o 0 si depende de su rareza */
	record Arma(String clave, String nombre, Rareza rareza, Tipo tipo, String que, String como, int precio) {
		Arma(String clave, String nombre, Rareza rareza, Tipo tipo, String que, String como) {
			this(clave, nombre, rareza, tipo, que, como, 0);
		}

		boolean escudo() {
			return this.tipo == Tipo.ESCUDO;
		}

		String modelo() {
			return "calvoscraft:arma/" + this.clave;
		}

		/** Vales que cuesta elegirla: el doble que un adorno. Los escudos no salen en la cápsula ni se canjean. */
		int canje() {
			return this.escudo() ? 0 : this.rareza.canje() * 2;
		}
	}

	static final List<Arma> TODAS = List.of(
		new Arma("medianoche", "Medianoche", Rareza.CALVA, Tipo.ESPADA, "De noche, cada cuarto golpe lanza una media luna que atraviesa a las criaturas.", null),
		new Arma("brasa", "Brasa", Rareza.CALVA, Tipo.ESPADA, "Al encadenar tres golpes, la hoja se enciende y prende fuego a la criatura.", null),
		new Arma("escarcha", "Escarcha", Rareza.CALVA, Tipo.ESPADA, "Al tercer golpe seguido, congela a la criatura durante un segundo.", null),
		new Arma("calambre", "Calambre", Rareza.CALVA, Tipo.ESPADA, "El rayo salta de la criatura que golpeas a otras dos cercanas.", null),
		new Arma("verbena", "La Verbena", Rareza.MELENA, Tipo.HACHA, "La criatura que vences estalla en fuegos artificiales y daña a las de alrededor.", null),
		new Arma("espeton", "El Espetón", Rareza.MELENA, Tipo.TRIDENTE, "La carne y el pescado que consigues con él salen ya cocinados.", null),
		new Arma("enredadera", "Enredadera", Rareza.MELENA, Tipo.ARCO, "Las flechas sujetan a la criatura con raíces durante un segundo.", null),
		new Arma("campanazo", "Campanazo", Rareza.MELENA, Tipo.MAZA, "Suena como una campana y aturde un segundo a las criaturas cercanas.", null),
		new Arma("guadana", "Siega", Rareza.MELENA, Tipo.AZADA, "Cosecha de una vez los cultivos maduros de alrededor y los vuelve a plantar.", null),
		new Arma("ballesta", "Ballesta de Feria", Rareza.MELENA, Tipo.BALLESTA, "El proyectil estalla en confeti y empuja a las criaturas cercanas.", null),
		new Arma("motosierra", "La Escandalosa", Rareza.MELENA, Tipo.ESPADA, "Hace más daño con cada golpe seguido a la misma criatura.", null),
		new Arma("costillar", "Costillar", Rareza.MELENA, Tipo.ARCO, "La flecha atraviesa a la primera criatura y alcanza a la que está detrás.", null),
		new Arma("ancla", "Ancla del Naufragio", Rareza.MELENA, Tipo.MAZA, "Con cada golpe atrae hacia ti a las criaturas cercanas.", null),
		new Arma("sarten", "Sartén de la Abuela", Rareza.MECHON, Tipo.ESPADA, "Resuena con cada golpe y aturde a la criatura durante un instante.", null),
		new Arma("jamon", "Pata de Jamón", Rareza.MECHON, Tipo.ESPADA, "Cada criatura hostil que vences te quita algo de hambre.", null),
		new Arma("llave", "Llave del Quince", Rareza.MECHON, Tipo.ESPADA, "Recupera algo de durabilidad con cada criatura hostil que vences.", null),
		new Arma("rey", "Mecha Corta", Rareza.CALVA, Tipo.ESPADA, "Suelta chispas y empuja con más fuerza a las criaturas.", "Vence " + REYES + " veces al Rey Creeper."),
		new Arma("colmillo", "Colmillo de la Tejedora", Rareza.CALVA, Tipo.ESPADA, "Envenena durante cuatro segundos a las criaturas que no son inmunes al veneno.", "Vence a la Tejedora en " + TEJEDORAS + " noches de caza."),
		new Arma("petardazo", "El Petardazo", Rareza.CALVA, Tipo.MAZA, "Cada cuarto golpe estalla sin romper bloques y daña a las criaturas cercanas.", Botin.COMO)
	);

	private static Arma escudo(String clave, String nombre, int precio, String que) {
		return new Arma(clave, nombre, Rareza.MECHON, Tipo.ESCUDO, que, null, precio);
	}

	/** Los escudos de Fausto: paran y se gastan como uno corriente, sin habilidad. No salen en la cápsula. Los modelos, de herramientas/generar_aspectos.py. */
	static final List<Arma> ESCUDOS = List.of(
		escudo("rodela", "Rodela", 550, "Tablas azules y crema con el centro de hierro."),
		escudo("cometa", "Escudo de caballero", 550, "Cuartelado en rojo y crema, con una cruz dorada."),
		escudo("roble", "Escudo de roble", 600, "Tablas de roble reforzadas con hierro."),
		escudo("pavesina", "Escudo de torre", 600, "Alto, de acero, con remaches y dos rendijas."),
		escudo("broquel", "Broquel de bronce", 650, "Redondo, con una flor en relieve."),
		escudo("adarga", "Adarga", 650, "Cuero verde con ribete dorado y dos borlas."),
		escudo("creeper", "Escudo del creeper", 820, "Un creeper asoma la cabeza. No explota."),
		escudo("dragon", "Escudo del dragón", 1200, "Un dragón rojo asoma con las fauces encendidas."),
		escudo("lobo", "Escudo del lobo", 1000, "Un lobo de tormenta entre rayos grabados."),
		escudo("tiburon", "Escudo del tiburón", 1050, "Un tiburón lo atraviesa con la boca abierta."),
		escudo("pirata", "Escudo pirata", 930, "Una calavera con parche, tricornio y dos sables."),
		escudo("samurai", "Escudo del samurái", 920, "Casco de media luna y máscara lacada en rojo."),
		escudo("medusa", "Escudo de Medusa", 1200, "Melena de serpientes y mirada de pocos amigos."),
		escudo("kraken", "Escudo del kraken", 1150, "Los tentáculos rompen la madera."),
		escudo("faraon", "Escudo del faraón", 1100, "Máscara de oro, con cobra y ojos encendidos."),
		escudo("minotauro", "Escudo del minotauro", 1000, "Un toro furioso, con argolla y laberinto grabado."),
		escudo("warden", "Escudo del Warden", 1000, "Cabeza ciega y almas entre las costillas."),
		escudo("espartano", "Escudo espartano", 980, "Casco de bronce y penacho rojo.")
	);

	/** Lo que se cocina al vencer con El Espetón. */
	private static final Map<Item, Item> COCINA = Map.of(
		Items.BEEF, Items.COOKED_BEEF, Items.PORKCHOP, Items.COOKED_PORKCHOP, Items.CHICKEN, Items.COOKED_CHICKEN, Items.MUTTON, Items.COOKED_MUTTON, Items.RABBIT, Items.COOKED_RABBIT, Items.COD, Items.COOKED_COD, Items.SALMON, Items.COOKED_SALMON
	);
	/** El color de la anilla, según el material: quien la ve sabe qué arma es en realidad. */
	private static final Map<String, Integer> MATERIALES = Map.of(
		"wooden", 0xA8713E, "stone", 0x8E939C, "copper", 0xE08A5E, "iron", 0xEDF1F6, "golden", 0xFFD23F, "diamond", 0x4DEBE0, "netherite", 0x5B4256
	);
	private static final int[] CONFETI = {0xFF5478, 0xFFD646, 0x5AE2A0, 0x6EC4FF, 0xC48BFF};

	/** Lo que tarda una espada en recuperar la fuerza, y una maza, en ticks: con golpes a medias, estas habilidades no se repiten. */
	private static final int ESPADAZO = 12, MAZAZO = 33;
	/** Lo más que suma La Escandalosa, y la durabilidad que recupera la Llave del Quince. */
	private static final int MOTOR = 4, APRETON = 1;
	/** Cada cuántos golpes estalla El Petardazo, a cuántos bloques llega y el daño que hace. */
	private static final int PETARDO = 4, ONDA = 4, ESTALLIDO = 8;
	/** Cada cuánto desgaste se apunta el de un arma, en partes de su durabilidad. */
	private static final int APUNTE = 20;

	/** Los golpes seguidos de cada uno, a qué criatura (0 si da igual) y cuándo fue el último. */
	private record Golpes(int van, int a, int cuando) {
	}

	private static final Map<UUID, Golpes> GOLPES = new HashMap<>();
	/** Desde cuándo puede volver a actuar la habilidad de cada uno. */
	private static final Map<UUID, Integer> ESPERA = new HashMap<>();
	/** El daño de una habilidad no despierta otra. */
	private static boolean dentro;

	private Armas() {
	}

	public static void registrar() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
			if (!bloqueado && dano > 0) {
				usar(victima, fuente, dano, false);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victima, fuente) -> usar(victima, fuente, 0, true));
		PlayerBlockBreakEvents.AFTER.register((nivel, j, p, estado, b) -> {
			if (nivel instanceof ServerLevel n && j instanceof ServerPlayer quien && estado.getBlock() instanceof CropBlock c && c.isMaxAge(estado) && "guadana".equals(activa(quien, quien.getMainHandItem()))) {
				segar(n, quien, p, estado);
			}
		});
	}

	static Arma de(String clave) {
		return Stream.concat(TODAS.stream(), ESCUDOS.stream()).filter(a -> a.clave.equals(clave)).findFirst().orElse(null);
	}

	/** Cuántas tiene de esa lista. */
	static long cuantas(UUID id, List<Arma> de) {
		return de.stream().filter(a -> tiene(id, a)).count();
	}

	static boolean tiene(UUID id, Arma a) {
		return Parcelas.cuenta(id).armas.contains(a.clave);
	}

	// --- El arma -------------------------------------------------------------------------------------------------

	private static CompoundTag datos(ItemStack i) {
		CustomData d = i.get(DataComponents.CUSTOM_DATA);
		return d == null ? new CompoundTag() : d.copyTag();
	}

	/** De quién es, o null si no es un arma exclusiva completa. */
	public static UUID dueno(ItemStack i) {
		return datos(i).getString(DUENO).map(UUID::fromString).orElse(null);
	}

	/** Si es suya y no se le ha entregado otra después. */
	static boolean suya(UUID id, ItemStack i) {
		return !i.isEmpty() && id.equals(dueno(i)) && !anulada(i);
	}

	private static ItemStack crear(UUID de, Arma a, int ejemplar) {
		ItemStack i = new ItemStack(a.tipo.base);
		poner(i, a);
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> {
			t.putString(DUENO, de.toString());
			t.putInt(EJEMPLAR, ejemplar);
		});
		i.set(DataComponents.ITEM_NAME, Texto.de(a.rareza.color + a.nombre));
		i.set(DataComponents.LORE, new ItemLore(a.escudo() ? List.of(Texto.de("&7" + a.que)) : List.of(Texto.de("&7" + a.que), Texto.de(a.rareza.color + a.rareza.nivel))));
		return i;
	}

	/** Si después se le ha entregado otra a su dueño, esta ya no vale. */
	private static boolean anulada(ItemStack i) {
		UUID de = dueno(i);
		return de != null && datos(i).getIntOr(EJEMPLAR, 0) < Parcelas.cuenta(de).ejemplares.getOrDefault(puesto(i), 0);
	}

	/** La apunta como suya y se la entrega. */
	static void conseguir(ServerPlayer j, Arma a) {
		Parcelas.cambiar(j.getUUID(), c -> c.armas.add(a.clave));
		entregar(j, a);
	}

	/** Una nueva, tan gastada como estaba; la anterior deja de valer. */
	static void entregar(ServerPlayer j, Arma a) {
		Parcelas.cambiar(j.getUUID(), c -> c.ejemplares.merge(a.clave, 1, Integer::sum));
		ItemStack i = crear(j.getUUID(), a, Parcelas.cuenta(j.getUUID()).ejemplares.get(a.clave));
		i.setDamageValue(Parcelas.cuenta(j.getUUID()).desgaste.getOrDefault(a.clave, 0));
		Baul.entregar(j, i);
	}

	/** Antes de exponerla: apunta lo gastada que está, y solo vale esta. */
	static void renovar(ServerPlayer j, ItemStack i) {
		Parcelas.cambiar(j.getUUID(), c -> {
			c.desgaste.put(puesto(i), i.getDamageValue());
			int n = c.ejemplares.merge(puesto(i), 1, Integer::sum);
			CustomData.update(DataComponents.CUSTOM_DATA, i, t -> t.putInt(EJEMPLAR, n));
		});
	}

	/** Lo gastadas que están las que lleva, por si hay que volver a entregarle alguna. */
	private static void apuntarDesgaste(ServerPlayer j) {
		if (!lleva(j)) {
			return;
		}
		Map<String, Integer> van = Parcelas.cuenta(j.getUUID()).desgaste;
		for (ItemStack i : j.getInventory()) {
			if (!i.isDamageableItem() || !suya(j.getUUID(), i) || puesto(i) == null) {
				continue;
			}
			alzable(i);
			int dano = i.getDamageValue(), iba = van.getOrDefault(puesto(i), 0);
			if (dano != iba && (dano < iba || Propio.rota(i) || dano - iba >= i.getMaxDamage() / APUNTE)) {
				Parcelas.cambiar(j.getUUID(), c -> c.desgaste.put(puesto(i), dano));
			}
		}
	}

	/** Un escudo sin durabilidad no se puede levantar hasta que se repara. Así tampoco lo parece en la pantalla de quien lo lleva. */
	private static void alzable(ItemStack i) {
		if (!i.is(Items.SHIELD) || i.has(DataComponents.BLOCKS_ATTACKS) != Propio.rota(i)) {
			return;
		}
		if (Propio.rota(i)) {
			i.remove(DataComponents.BLOCKS_ATTACKS);
		} else {
			i.set(DataComponents.BLOCKS_ATTACKS, i.getItem().components().get(DataComponents.BLOCKS_ATTACKS));
		}
	}

	/** Un escudo en alto que se queda sin durabilidad deja de parar. Su juego lo sabe antes de bajarlo: si no, a quien no suelta el botón se le vería otra vez en alto. */
	static void bajar(ServerPlayer j, ItemStack i) {
		if (i != j.getUseItem()) {
			return;
		}
		if (i.is(Items.SHIELD)) {
			i.remove(DataComponents.BLOCKS_ATTACKS);
			j.containerMenu.broadcastChanges();
		}
		j.stopUsingItem();
	}

	/** Si lleva encima o tiene en el baúl la suya, pero sin durabilidad. */
	static boolean gastada(ServerPlayer j, Arma a) {
		return Propio.encima(j, i -> a.clave.equals(puesto(i)) && suya(j.getUUID(), i) && Propio.rota(i));
	}

	static boolean enBaul(ServerPlayer j, Arma a) {
		return Baul.hay(j, i -> a.clave.equals(puesto(i)) && suya(j.getUUID(), i));
	}

	/** Si la lleva encima o la tiene en el baúl. */
	static boolean laTiene(ServerPlayer j, Arma a) {
		return Propio.encima(j, i -> a.clave.equals(puesto(i)) && suya(j.getUUID(), i));
	}

	/** Las que ha ganado sin estar conectado y las de cuando solo se entregaba el aspecto. */
	private static void pendientes(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		// Quien compró el aspecto de un escudo recibe el escudo.
		List<String> eran = ESCUDOS.stream().map(Arma::clave).filter(c.aspectos::contains).toList();
		if (!eran.isEmpty()) {
			Parcelas.cambiar(j.getUUID(), x -> {
				x.armas.addAll(eran);
				x.aspectos.removeAll(eran);
			});
		}
		if (c.ejemplares.size() >= c.armas.size() || !lleva(j)) {
			return;
		}
		for (Arma a : Stream.concat(TODAS.stream(), ESCUDOS.stream()).toList()) {
			if (c.armas.contains(a.clave) && !c.ejemplares.containsKey(a.clave)) {
				entregar(j, a);
				j.sendSystemMessage(Texto.aviso(a.escudo() ? "&fHas recibido tu escudo: " + a.rareza.color + "&l" + a.nombre + "&f. Ahora es un objeto de verdad y no lo pierdes al morir." : "&fHas recibido tu arma " + a.rareza.color + "&l" + a.nombre + "&f, lista para usar."));
			}
		}
	}

	// --- El aspecto ---------------------------------------------------------------------------------------------

	/** La clave del aspecto que lleva puesto, o null. */
	static String puesto(ItemStack i) {
		return datos(i).getString(MARCA).orElse(null);
	}

	private static int material(ItemStack i) {
		String n = BuiltInRegistries.ITEM.getKey(i.getItem()).getPath();
		return MATERIALES.entrySet().stream().filter(e -> n.startsWith(e.getKey())).map(Map.Entry::getValue).findFirst().orElse(0xD8DCE4);
	}

	/** Del color de su material, si no lo está ya. */
	static void tenirAnilla(ItemStack i) {
		CustomModelData c = i.get(DataComponents.CUSTOM_MODEL_DATA);
		if (c == null || !Optional.of(material(i)).equals(c.colors().stream().findFirst())) {
			i.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(material(i))));
		}
	}

	/** Solo el aspecto, en un arma cualquiera. */
	static void poner(ItemStack i, Arma a) {
		quitar(i);
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> t.putString(MARCA, a.clave));
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(a.modelo()));
		i.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(material(i))));
		List<Component> l = new ArrayList<>();
		l.add(Texto.de(a.rareza.color + a.nombre));
		ItemLore antes = i.get(DataComponents.LORE);
		if (antes != null) {
			l.addAll(antes.lines());
		}
		i.set(DataComponents.LORE, new ItemLore(l));
	}

	/** Para enseñarla en un menú o al salir de la cápsula: no es un arma. */
	static ItemStack muestra(Arma a) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_NAME, Texto.de(a.rareza.color + a.nombre));
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(a.modelo()));
		i.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(MATERIALES.get("iron"))));
		if (a.escudo()) {
			i.set(DataComponents.LORE, new ItemLore(List.of(Texto.de("&7" + a.que))));
			return i;
		}
		i.set(DataComponents.LORE, new ItemLore(List.of(Texto.de("&7" + a.que), Texto.de("&f" + a.tipo.cifras() + (a.tipo.diamante() ? " · De diamante" : "")), Texto.de(a.rareza.color + a.rareza.nivel))));
		return i;
	}

	static void quitar(ItemStack i) {
		Arma a = de(puesto(i));
		if (a == null || dueno(i) != null) {
			return;
		}
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> t.remove(MARCA));
		// Al dejar el modelo de serie, el objeto vuelve a ser igual que uno nuevo.
		i.set(DataComponents.ITEM_MODEL, i.getItem().components().get(DataComponents.ITEM_MODEL));
		i.remove(DataComponents.CUSTOM_MODEL_DATA);
		ItemLore l = i.get(DataComponents.LORE);
		if (l != null) {
			List<Component> quedan = l.lines().stream().filter(x -> !x.getString().equals(a.nombre)).toList();
			i.set(DataComponents.LORE, new ItemLore(quedan));
		}
	}

	/** Su inventario de supervivencia: mientras construye o juega lleva otro, que se borra. */
	static boolean lleva(ServerPlayer j) {
		return j.isAlive() && !j.isSpectator() && Sesion.iniciada(j) && !Obra.activa(j) && !Juegos.juega(j);
	}

	/** La que cuenta para la habilidad: solo en manos de su dueño y con el arma que le toca. */
	private static String activa(ServerPlayer j, ItemStack i) {
		Arma a = i == null || dueno(i) != null && !j.getUUID().equals(dueno(i)) || anulada(i) || Propio.rota(i) ? null : de(puesto(i));
		return a != null && a.tipo.es.test(i) && tiene(j.getUUID(), a) && lleva(j) ? a.clave : null;
	}

	/** Los ejemplares que ya no valen, estén donde estén de su inventario. */
	private static void retirar(ServerPlayer j) {
		Inventory lleva = j.getInventory();
		for (int n = 0; n < lleva.getContainerSize(); n++) {
			ItemStack i = lleva.getItem(n);
			if (!i.isEmpty() && anulada(i)) {
				Arma a = de(puesto(i));
				lleva.setItem(n, ItemStack.EMPTY);
				j.sendSystemMessage(Texto.aviso("&fEste ejemplar de " + (a == null ? "&e" + i.getHoverName().getString() : a.rareza.color + a.nombre) + " &fha desaparecido: su dueño ha recuperado el " + (a != null && a.escudo() ? "escudo" : "arma") + "."));
			}
		}
	}

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % REPASO != 0) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			pendientes(j);
			apuntarDesgaste(j);
			retirar(j);
			Aspectos.repasar(j);
			for (EquipmentSlot m : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
				ItemStack i = j.getItemBySlot(m);
				Arma a = i.isEmpty() ? null : de(puesto(i));
				if (a == null) {
					continue;
				}
				if (dueno(i) == null && (!tiene(j.getUUID(), a) || !a.tipo.es.test(i))) {
					quitar(i);
					continue;
				}
				// Si la han mejorado en la mesa de herrería, el color de la anilla cambia.
				tenirAnilla(i);
			}
		}
	}

	public static void salir(UUID id) {
		GOLPES.remove(id);
		ESPERA.remove(id);
	}

	// --- Las que se ganan luchando ------------------------------------------------------------------------------

	/** Una victoria más ante el Rey Creeper o la Tejedora. */
	static void victoria(UUID id, String arma) {
		Arma a = de(arma);
		int hacen = arma.equals("rey") ? REYES : TEJEDORAS;
		Parcelas.cambiar(id, c -> c.victorias.merge(arma, 1, Integer::sum));
		if (Parcelas.cuenta(id).victorias.get(arma) < hacen || tiene(id, a)) {
			return;
		}
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		String texto = "&fHas conseguido el arma exclusiva " + a.rareza.color + "&l" + a.nombre + "&f. ";
		if (j == null) {
			Parcelas.cambiar(id, c -> {
				c.armas.add(arma);
				c.avisos.add(texto);
			});
		} else {
			conseguir(j, a);
			j.sendSystemMessage(Texto.aviso(texto));
		}
	}

	// --- Las habilidades ----------------------------------------------------------------------------------------

	private static void usar(LivingEntity v, DamageSource f, float dano, boolean muere) {
		if (dentro || !(v instanceof Enemy) || !(f.getEntity() instanceof ServerPlayer j) || !(v.level() instanceof ServerLevel nivel)) {
			// El Espetón cocina también lo de los animales, que no son hostiles.
			if (!dentro && muere && f.getEntity() instanceof ServerPlayer j && v.level() instanceof ServerLevel nivel && "espeton".equals(activa(j, f.getWeaponItem()))) {
				cocinar(nivel, v);
			}
			return;
		}
		String a = activa(j, f.getWeaponItem());
		if (a == null) {
			return;
		}
		dentro = true;
		try {
			if (muere) {
				vencer(a, nivel, j, v, f.getWeaponItem());
			} else {
				golpear(a, nivel, j, v, f, dano);
			}
		} finally {
			dentro = false;
		}
	}

	private static void vencer(String a, ServerLevel nivel, ServerPlayer j, LivingEntity v, ItemStack arma) {
		Vec3 p = centro(v);
		switch (a) {
			case "verbena" -> {
				confeti(nivel, p, 26, 1.2);
				nivel.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, 40, 0.1, 0.1, 0.1, 0.2);
				sonar(nivel, p, SoundEvents.FIREWORK_ROCKET_BLAST, 0.9F, 1.1F);
				cerca(nivel, v, 3).forEach(x -> x.hurtServer(nivel, nivel.damageSources().playerAttack(j), 4));
			}
			case "espeton" -> cocinar(nivel, v);
			case "jamon" -> {
				j.getFoodData().eat(1, 0.6F);
				sonar(nivel, j.position(), SoundEvents.GENERIC_EAT.value(), 0.5F, 1.1F);
			}
			case "llave" -> {
				// Con Irrompible se gasta menos, así que también recupera menos: el taller hace falta igual.
				int irrompible = EnchantmentHelper.getItemEnchantmentLevel(nivel.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), arma);
				if (arma.isDamaged() && nivel.getRandom().nextInt(irrompible + 1) == 0) {
					arma.setDamageValue(Math.max(0, arma.getDamageValue() - APRETON));
					sonar(nivel, j.position(), SoundEvents.SMITHING_TABLE_USE, 0.4F, 1.5F);
				}
			}
			default -> {
			}
		}
	}

	private static void golpear(String a, ServerLevel nivel, ServerPlayer j, LivingEntity v, DamageSource f, float dano) {
		Vec3 p = centro(v);
		switch (a) {
			case "medianoche" -> {
				if (nivel.isDarkOutside() && golpes(j, 200) % 4 == 0) {
					medialuna(nivel, j);
				}
			}
			case "brasa" -> {
				int n = golpes(j, 60);
				nivel.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, Math.min(12, 3 * n), 0.25, 0.3, 0.25, 0.03);
				if (n >= 3) {
					v.igniteForSeconds(4);
					sonar(nivel, p, SoundEvents.FIRECHARGE_USE, 0.35F, 1.3F);
				}
			}
			case "escarcha" -> {
				int n = golpes(j, 60);
				nivel.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 6, 0.25, 0.35, 0.25, 0.03);
				if (n % 3 == 0) {
					aturdir(v, 20);
					nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()), p.x, p.y, p.z, 24, 0.3, 0.5, 0.3, 0.05);
					sonar(nivel, p, SoundEvents.GLASS_BREAK, 0.6F, 1.5F);
				}
			}
			case "calambre" -> {
				if (lista(j, ESPADAZO)) {
					Vec3 desde = p;
					for (LivingEntity x : cerca(nivel, v, 4).stream().filter(v::hasLineOfSight).sorted(Comparator.comparingDouble(v::distanceToSqr)).limit(2).toList()) {
						Vec3 hasta = centro(x);
						estela(nivel, desde, hasta, ParticleTypes.ELECTRIC_SPARK);
						x.hurtServer(nivel, nivel.damageSources().playerAttack(j), 3);
						desde = hasta;
					}
					nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 8, 0.3, 0.4, 0.3, 0.2);
					sonar(nivel, p, SoundEvents.AMETHYST_BLOCK_HIT, 0.6F, 1.9F);
				}
			}
			case "motosierra" -> {
				int mas = lista(j, ESPADAZO) ? Math.min(MOTOR, golpes(j, 60, v.getId()) - 1) : 0;
				nivel.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 4 + mas * 2, 0.2, 0.3, 0.2, 0.02);
				if (mas > 0) {
					// Durante la pausa entre dos golpes, el juego solo cuenta lo que pasa del anterior, y sin empujar otra vez.
					v.hurtServer(nivel, nivel.damageSources().playerAttack(j), dano + mas);
					nivel.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 6 * mas, 0.25, 0.3, 0.25, 0.3);
				}
				sonar(nivel, p, SoundEvents.GRINDSTONE_USE, 0.35F, 1.2F + mas * 0.18F);
			}
			case "costillar" -> {
				if (f.getDirectEntity() instanceof AbstractArrow flecha) {
					atravesar(nivel, j, v, flecha.getDeltaMovement(), dano);
				}
			}
			case "ancla" -> {
				if (lista(j, MAZAZO)) {
					for (LivingEntity x : cerca(nivel, v, 5)) {
						if (x.distanceToSqr(j) > 6) {
							estela(nivel, centro(x), centro(j), ParticleTypes.BUBBLE_POP);
							// Empujarla desde el otro lado la acerca.
							empujar(x, x.position().scale(2).subtract(j.position()), 0.9);
						}
					}
					sonar(nivel, p, SoundEvents.CHAIN_PLACE, 1, 0.6F);
					nivel.sendParticles(ParticleTypes.SPLASH, p.x, p.y, p.z, 24, 0.5, 0.4, 0.5, 0.1);
				}
			}
			case "rey" -> {
				nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 14, 0.3, 0.4, 0.3, 0.25);
				sonar(nivel, p, SoundEvents.CREEPER_PRIMED, 0.35F, 1.7F);
				empujar(v, j.position(), 0.55);
			}
			case "colmillo" -> {
				v.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), j);
				nivel.sendParticles(new DustParticleOptions(0x7EE260, 1), p.x, p.y, p.z, 10, 0.3, 0.4, 0.3, 0);
			}
			case "campanazo" -> {
				sonar(nivel, p, SoundEvents.BELL_BLOCK, 1.2F, 0.9F);
				nivel.sendParticles(ParticleTypes.NOTE, p.x, p.y + 1, p.z, 5, 0.6, 0.3, 0.6, 1);
				aturdir(v, 20);
				cerca(nivel, v, 4).forEach(x -> aturdir(x, 20));
			}
			case "petardazo" -> {
				nivel.sendParticles(ParticleTypes.SMALL_FLAME, p.x, p.y, p.z, 8, 0.3, 0.3, 0.3, 0.03);
				// Con golpes a medias la mecha no avanza.
				if (lista(j, MAZAZO) && golpes(j, 200) % PETARDO == 0) {
					nivel.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y, p.z, 5, 1.2, 0.6, 1.2, 0);
					nivel.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 40, 0.6, 0.4, 0.6, 0.12);
					sonar(nivel, p, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.3F);
					cerca(nivel, v, ONDA).forEach(x -> {
						x.hurtServer(nivel, nivel.damageSources().playerAttack(j), ESTALLIDO);
						empujar(x, p, 0.7);
					});
					empujar(v, j.position(), 0.7);
				} else {
					sonar(nivel, p, SoundEvents.CREEPER_PRIMED, 0.3F, 1.6F);
				}
			}
			case "enredadera" -> {
				aturdir(v, 20);
				hojas(nivel, v);
				sonar(nivel, p, SoundEvents.AZALEA_LEAVES_PLACE, 0.9F, 0.8F);
			}
			case "sarten" -> {
				sonar(nivel, p, SoundEvents.ANVIL_LAND, 0.35F, 1.5F + nivel.getRandom().nextFloat() * 0.25F);
				nivel.sendParticles(ParticleTypes.CRIT, p.x, v.getY() + v.getBbHeight(), p.z, 8, 0.3, 0.1, 0.3, 0.1);
				aturdir(v, 12);
			}
			case "ballesta" -> {
				confeti(nivel, p, 36, 0.9);
				sonar(nivel, p, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.7F, 1.3F);
				cerca(nivel, v, 3).forEach(x -> empujar(x, p, 0.5));
			}
			default -> {
			}
		}
	}

	/** Cuántos golpes lleva seguidos, contando este. @param margen ticks que pueden pasar entre dos */
	private static int golpes(ServerPlayer j, int margen) {
		return golpes(j, margen, 0);
	}

	/** @param a la criatura que los recibe: con otra, la cuenta empieza de nuevo */
	private static int golpes(ServerPlayer j, int margen, int a) {
		int ahora = CalvosCraft.servidor().getTickCount();
		Golpes g = GOLPES.merge(j.getUUID(), new Golpes(1, a, ahora), (antes, uno) -> ahora - antes.cuando > margen || antes.a != a ? uno : new Golpes(antes.van + 1, a, ahora));
		return g.van;
	}

	/** Si ya ha pasado la espera de su habilidad; en ese caso, empieza otra. */
	private static boolean lista(ServerPlayer j, int espera) {
		int ahora = CalvosCraft.servidor().getTickCount();
		if (ESPERA.getOrDefault(j.getUUID(), 0) > ahora) {
			return false;
		}
		ESPERA.put(j.getUUID(), ahora + espera);
		return true;
	}

	/** Puntos de luz de un sitio a otro. */
	private static void estela(ServerLevel nivel, Vec3 a, Vec3 b, ParticleOptions que) {
		int n = Math.max(2, (int) (a.distanceTo(b) * 4));
		for (int i = 0; i <= n; i++) {
			Vec3 q = a.lerp(b, (double) i / n);
			nivel.sendParticles(que, q.x, q.y, q.z, 1, 0.04, 0.04, 0.04, 0);
		}
	}

	/** La primera criatura hostil que haya detrás, a diez bloques como mucho y sin un muro en medio, recibe el mismo daño. */
	private static void atravesar(ServerLevel nivel, ServerPlayer j, LivingEntity v, Vec3 rumbo, float dano) {
		if (rumbo.lengthSqr() < 0.01) {
			return;
		}
		Vec3 desde = centro(v), hasta = desde.add(rumbo.normalize().scale(10));
		nivel.getEntitiesOfClass(LivingEntity.class, new AABB(desde, hasta).inflate(1), x -> x != v && x instanceof Enemy && x.isAlive() && x.getBoundingBox().inflate(0.3).clip(desde, hasta).isPresent() && v.hasLineOfSight(x))
			.stream().min(Comparator.comparingDouble(v::distanceToSqr)).ifPresent(x -> {
				estela(nivel, desde, centro(x), ParticleTypes.CRIT);
				sonar(nivel, centro(x), SoundEvents.ARROW_HIT, 0.8F, 1.2F);
				x.hurtServer(nivel, nivel.damageSources().playerAttack(j), dano);
			});
	}

	private static Vec3 centro(LivingEntity v) {
		return v.position().add(0, v.getBbHeight() * 0.6, 0);
	}

	private static void sonar(ServerLevel nivel, Vec3 p, SoundEvent s, float volumen, float tono) {
		nivel.playSound(null, p.x, p.y, p.z, s, SoundSource.PLAYERS, volumen, tono);
	}

	/** Las demás criaturas hostiles de alrededor. */
	private static List<LivingEntity> cerca(ServerLevel nivel, LivingEntity v, double radio) {
		return nivel.getEntitiesOfClass(LivingEntity.class, v.getBoundingBox().inflate(radio), x -> x != v && x instanceof Enemy && x.isAlive());
	}

	private static void aturdir(LivingEntity v, int ticks) {
		v.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 6, false, false));
	}

	private static void empujar(LivingEntity v, Vec3 desde, double fuerza) {
		v.knockback(fuerza, desde.x - v.getX(), desde.z - v.getZ(), v.damageSources().generic(), 0);
	}

	static void confeti(ServerLevel nivel, Vec3 p, int cuanto, double abre) {
		for (int c : CONFETI) {
			nivel.sendParticles((ParticleOptions) new DustParticleOptions(c, 1.1F), p.x, p.y, p.z, cuanto / CONFETI.length, abre, abre * 0.7, abre, 0);
		}
	}

	private static void hojas(ServerLevel nivel, LivingEntity v) {
		for (int i = 0; i < 14; i++) {
			double a = i * 0.9, r = v.getBbWidth() * 0.7;
			nivel.sendParticles(new DustParticleOptions(i % 4 == 0 ? 0xFF9EC6 : 0x62B040, 1.1F), v.getX() + Math.cos(a) * r, v.getY() + v.getBbHeight() * i / 14, v.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
		}
	}

	/** Avanza seis bloques por delante, abierta en arco, y alcanza a cada criatura una vez. */
	private static void medialuna(ServerLevel nivel, ServerPlayer j) {
		Vec3 mira = Vec3.directionFromRotation(0, j.getYRot()), lado = new Vec3(-mira.z, 0, mira.x), ojos = j.position().add(0, 1.1, 0);
		sonar(nivel, ojos, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.5F, 1.8F);
		for (int k = 1; k <= 6; k++) {
			for (int i = -4; i <= 4; i++) {
				Vec3 q = ojos.add(mira.scale(k + 0.6 - i * i * 0.07)).add(lado.scale(i * 0.32));
				nivel.sendParticles(new DustParticleOptions(i % 2 == 0 ? 0x9E8CFF : 0xFFF6CE, 1), q.x, q.y, q.z, 1, 0, 0, 0, 0);
			}
		}
		Vec3 medio = ojos.add(mira.scale(3.4));
		for (LivingEntity x : nivel.getEntitiesOfClass(LivingEntity.class, j.getBoundingBox().inflate(7, 1.5, 7), e -> e instanceof Enemy && e.isAlive() && j.hasLineOfSight(e))) {
			Vec3 d = x.position().subtract(j.position());
			if (d.dot(mira) > 0 && d.dot(mira) < 7 && Math.abs(d.dot(lado)) < 1.8 && x.distanceToSqr(medio) < 30) {
				x.hurtServer(nivel, nivel.damageSources().playerAttack(j), 4);
			}
		}
	}

	private static void cocinar(ServerLevel nivel, LivingEntity v) {
		for (ItemEntity e : nivel.getEntitiesOfClass(ItemEntity.class, v.getBoundingBox().inflate(1.5), e -> e.tickCount == 0 && COCINA.containsKey(e.getItem().getItem()))) {
			e.setItem(new ItemStack(COCINA.get(e.getItem().getItem()), e.getItem().getCount()));
			nivel.sendParticles(ParticleTypes.SMOKE, e.getX(), e.getY() + 0.3, e.getZ(), 6, 0.1, 0.1, 0.1, 0.01);
			sonar(nivel, e.position(), SoundEvents.CAMPFIRE_CRACKLE, 1, 1.2F);
		}
	}

	/** Los maduros de alrededor, con permiso para romperlos, y todos plantados de nuevo con una de sus semillas. */
	private static void segar(ServerLevel nivel, ServerPlayer j, BlockPos centro, BlockState primero) {
		ItemStack azada = j.getMainHandItem();
		plantar(nivel, j, centro, primero);
		for (BlockPos p : BlockPos.betweenClosed(centro.offset(-1, 0, -1), centro.offset(1, 0, 1))) {
			BlockState b = nivel.getBlockState(p);
			if (azada.isEmpty() || p.equals(centro) || !(b.getBlock() instanceof CropBlock c) || !c.isMaxAge(b) || !Proteccion.puede(j, nivel, p.getX(), p.getZ()) || !nivel.mayInteract(j, p)) {
				continue;
			}
			BlockPos aqui = p.immutable();
			nivel.removeBlock(aqui, false);
			Block.dropResources(b, nivel, aqui, null, j, azada);
			nivel.levelEvent(2001, aqui, Block.getId(b));
			plantar(nivel, j, aqui, b);
			azada.hurtAndBreak(1, j, EquipmentSlot.MAINHAND);
		}
	}

	private static void plantar(ServerLevel nivel, ServerPlayer j, BlockPos p, BlockState maduro) {
		CropBlock c = (CropBlock) maduro.getBlock();
		Item semilla = c.asItem();
		if (!nivel.getBlockState(p).isAir() || !maduro.canSurvive(nivel, p)) {
			return;
		}
		// La semilla sale de lo que acaba de caer o, si no hay, de lo que lleva encima.
		ItemStack una = nivel.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(1), e -> e.getItem().is(semilla)).stream().findFirst().map(ItemEntity::getItem).orElse(null);
		if (una == null) {
			int hueco = j.getInventory().findSlotMatchingItem(new ItemStack(semilla));
			una = hueco < 0 ? null : j.getInventory().getItem(hueco);
		}
		if (una != null && !una.isEmpty()) {
			una.shrink(1);
			nivel.setBlock(p, c.getStateForAge(0), Block.UPDATE_ALL);
		}
	}
}
