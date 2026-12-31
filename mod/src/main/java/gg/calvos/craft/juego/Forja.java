package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** Los trabajos del taller de Roque Yunque: qué se puede hacer con cada objeto, lo que cuesta y cómo queda. Lo enseña {@link MenuTaller}. */
final class Forja {
	/** Lo que cuesta dejar como nuevo algo a punto de romperse; si está menos gastado, la parte que toque. */
	private static final Map<String, Integer> ARREGLO = Map.of("wooden", 20, "stone", 20, "leather", 20, "golden", 30, "copper", 30, "chainmail", 40, "iron", 40, "diamond", 150, "netherite", 300);
	private static final Map<Item, Integer> ARREGLO_ESPECIAL = Map.of(Items.ELYTRA, 300, Items.MACE, 250, Items.TRIDENT, 200, Items.BOW, 80, Items.CROSSBOW, 80, Items.SHIELD, 40);
	private static final int ARREGLO_COMUN = 40, MINIMO = 5;
	/** Lo que cuesta el nivel más alto de un encantamiento, según lo raro que es (su coste de yunque en Minecraft), y cuánto menos cuestan los anteriores. */
	private static final Map<Integer, Integer> MEJORA = Map.of(1, 400, 2, 400, 4, 650, 8, 700);
	private static final int MEJORA_MINIMA = 40;
	private static final double CURVA = 1.6;
	static final int GRABADO = 100, LARGO = 24;
	/** Cuántas piezas de material lleva cada cosa. Se aprovecha la mitad, según lo gastada que esté: menos de lo que cuesta comprarla. */
	private static final Map<String, Integer> PIEZAS = Map.of("helmet", 5, "chestplate", 8, "leggings", 7, "boots", 4, "sword", 2, "pickaxe", 3, "axe", 3, "shovel", 1, "hoe", 2, "spear", 1);
	/** De qué se hace, en qué se convierte y en qué se da lo que no llega a una pieza. */
	private record Material(Item entero, Item menudo) {
	}

	private static final Map<String, Material> MATERIALES = Map.of(
		"iron", new Material(Items.IRON_INGOT, Items.IRON_NUGGET), "golden", new Material(Items.GOLD_INGOT, Items.GOLD_NUGGET), "copper", new Material(Items.COPPER_INGOT, Items.COPPER_NUGGET), "diamond", new Material(Items.DIAMOND, null), "leather",
		new Material(Items.LEATHER, null));
	private static final int MENUDAS = 9;
	/** Dónde lleva el jugador lo que se repara de una vez: la barra de objetos, la armadura y la otra mano. */
	private static final int[] PUESTO = {39, 38, 37, 36, Inventory.SLOT_OFFHAND, 0, 1, 2, 3, 4, 5, 6, 7, 8};

	private static final Map<ResourceKey<Enchantment>, String> ENCANTOS = Map.ofEntries(
		Map.entry(Enchantments.SHARPNESS, "Filo"), Map.entry(Enchantments.SMITE, "Golpeo"), Map.entry(Enchantments.BANE_OF_ARTHROPODS, "Antiartrópodos"), Map.entry(Enchantments.KNOCKBACK, "Empuje"), Map.entry(Enchantments.FIRE_ASPECT, "Aspecto ígneo"),
		Map.entry(Enchantments.LOOTING, "Botín"), Map.entry(Enchantments.SWEEPING_EDGE, "Barrido"), Map.entry(Enchantments.LUNGE, "Estocada"), Map.entry(Enchantments.UNBREAKING, "Irrompibilidad"), Map.entry(Enchantments.EFFICIENCY, "Eficiencia"),
		Map.entry(Enchantments.FORTUNE, "Fortuna"), Map.entry(Enchantments.SILK_TOUCH, "Toque de seda"), Map.entry(Enchantments.POWER, "Poder"), Map.entry(Enchantments.PUNCH, "Retroceso"), Map.entry(Enchantments.FLAME, "Fuego"),
		Map.entry(Enchantments.INFINITY, "Infinidad"), Map.entry(Enchantments.QUICK_CHARGE, "Carga rápida"), Map.entry(Enchantments.MULTISHOT, "Multidisparo"), Map.entry(Enchantments.PIERCING, "Perforación"),
		Map.entry(Enchantments.LUCK_OF_THE_SEA, "Suerte marina"), Map.entry(Enchantments.LURE, "Atracción"), Map.entry(Enchantments.PROTECTION, "Protección"), Map.entry(Enchantments.FIRE_PROTECTION, "Prot. fuego"),
		Map.entry(Enchantments.BLAST_PROTECTION, "Prot. explosiones"), Map.entry(Enchantments.PROJECTILE_PROTECTION, "Prot. proyectiles"), Map.entry(Enchantments.THORNS, "Espinas"), Map.entry(Enchantments.RESPIRATION, "Respiración"),
		Map.entry(Enchantments.AQUA_AFFINITY, "Afinidad acuática"), Map.entry(Enchantments.FEATHER_FALLING, "Caída de pluma"), Map.entry(Enchantments.DEPTH_STRIDER, "Agilidad acuática"), Map.entry(Enchantments.LOYALTY, "Lealtad"),
		Map.entry(Enchantments.RIPTIDE, "Propulsión acuática"), Map.entry(Enchantments.CHANNELING, "Conductividad"), Map.entry(Enchantments.IMPALING, "Empalamiento"), Map.entry(Enchantments.DENSITY, "Densidad"), Map.entry(Enchantments.BREACH, "Fisura"));
	/** Qué hace cada uno, para la ficha del taller. */
	private static final Map<ResourceKey<Enchantment>, String> QUE_HACE = Map.ofEntries(
		Map.entry(Enchantments.SHARPNESS, "Golpea más fuerte."),
		Map.entry(Enchantments.SMITE, "Más daño a los muertos vivientes."),
		Map.entry(Enchantments.BANE_OF_ARTHROPODS, "Más daño a las arañas y a otros bichos."),
		Map.entry(Enchantments.KNOCKBACK, "Cada golpe empuja más lejos al enemigo."),
		Map.entry(Enchantments.FIRE_ASPECT, "Prende fuego a lo que golpeas."),
		Map.entry(Enchantments.LOOTING, "Las criaturas sueltan más objetos."),
		Map.entry(Enchantments.SWEEPING_EDGE, "El barrido hace más daño a los de alrededor."),
		Map.entry(Enchantments.LUNGE, "Al atacar con la lanza, te lanzas hacia delante."),
		Map.entry(Enchantments.UNBREAKING, "Se gasta más despacio."),
		Map.entry(Enchantments.EFFICIENCY, "Pica, tala o cava más deprisa."),
		Map.entry(Enchantments.FORTUNE, "Recoges más material de cada mineral."),
		Map.entry(Enchantments.SILK_TOUCH, "Recoges los bloques enteros, sin romperlos."),
		Map.entry(Enchantments.POWER, "Las flechas hacen más daño."),
		Map.entry(Enchantments.PUNCH, "Las flechas empujan al enemigo."),
		Map.entry(Enchantments.FLAME, "Las flechas prenden fuego."),
		Map.entry(Enchantments.INFINITY, "Disparas sin gastar flechas normales."),
		Map.entry(Enchantments.QUICK_CHARGE, "La ballesta se carga más deprisa."),
		Map.entry(Enchantments.MULTISHOT, "Dispara tres flechas a la vez."),
		Map.entry(Enchantments.PIERCING, "Las flechas atraviesan a varios enemigos."),
		Map.entry(Enchantments.LUCK_OF_THE_SEA, "Pescas más tesoros y menos basura."),
		Map.entry(Enchantments.LURE, "Los peces pican antes."),
		Map.entry(Enchantments.PROTECTION, "Recibes menos daño de casi cualquier golpe."),
		Map.entry(Enchantments.FIRE_PROTECTION, "Recibes menos daño del fuego y la lava."),
		Map.entry(Enchantments.BLAST_PROTECTION, "Recibes menos daño de las explosiones."),
		Map.entry(Enchantments.PROJECTILE_PROTECTION, "Recibes menos daño de las flechas."),
		Map.entry(Enchantments.THORNS, "Quien te golpea también recibe daño."),
		Map.entry(Enchantments.RESPIRATION, "Aguantas más tiempo bajo el agua."),
		Map.entry(Enchantments.AQUA_AFFINITY, "Picas bajo el agua tan rápido como fuera."),
		Map.entry(Enchantments.FEATHER_FALLING, "Las caídas te hacen menos daño."),
		Map.entry(Enchantments.DEPTH_STRIDER, "Te mueves más deprisa por el agua."),
		Map.entry(Enchantments.LOYALTY, "El tridente vuelve a ti al lanzarlo."),
		Map.entry(Enchantments.RIPTIDE, "Con lluvia o en el agua, el tridente te impulsa."),
		Map.entry(Enchantments.CHANNELING, "Con tormenta, el tridente atrae un rayo."),
		Map.entry(Enchantments.IMPALING, "Más daño a las criaturas del agua."),
		Map.entry(Enchantments.DENSITY, "La maza golpea más fuerte cuanto más caes."),
		Map.entry(Enchantments.BREACH, "La maza atraviesa mejor las armaduras."));
	/** Lo que se puede escribir en un nombre: nada que cambie de color ni imite nuestros dibujos. */
	private static final Pattern RARO = Pattern.compile("[^\\p{L}\\p{N}\\p{P}\\p{Zs}+=<>|~^]|&");

	/** Lo que puede salir en la vitrina. */
	record Pieza(String nombre, Item item, int precio, Map<ResourceKey<Enchantment>, Integer> encantos) {
		ItemStack hacer() {
			ItemStack i = new ItemStack(this.item);
			this.encantos.forEach((k, n) -> i.enchant(todos().getOrThrow(k), n));
			return i;
		}

		List<String> conEncantos() {
			return this.encantos.entrySet().stream().map(e -> nivel(ENCANTOS.get(e.getKey()), e.getValue(), e.getValue() == 1)).sorted().toList();
		}

		List<Encanto> explicados() {
			return this.encantos.entrySet().stream().map(e -> new Encanto(nivel(ENCANTOS.get(e.getKey()), e.getValue(), e.getValue() == 1), QUE_HACE.get(e.getKey()))).sorted(java.util.Comparator.comparing(Encanto::nombre)).toList();
		}
	}

	/** Un encantamiento con su nivel y lo que hace. */
	record Encanto(String nombre, String que) {
	}

	static final int EXPUESTAS = 3;
	private static final List<Pieza> VITRINA = List.of(
		new Pieza("Espada de diamante templada", Items.DIAMOND_SWORD, 700, Map.of(Enchantments.SHARPNESS, 3, Enchantments.UNBREAKING, 2)),
		new Pieza("Espada de diamante del cazador", Items.DIAMOND_SWORD, 850, Map.of(Enchantments.LOOTING, 2, Enchantments.SHARPNESS, 2)),
		new Pieza("Hacha de diamante de leñador", Items.DIAMOND_AXE, 800, Map.of(Enchantments.EFFICIENCY, 3, Enchantments.UNBREAKING, 2)),
		new Pieza("Pico de diamante del minero", Items.DIAMOND_PICKAXE, 900, Map.of(Enchantments.EFFICIENCY, 3, Enchantments.FORTUNE, 2)),
		new Pieza("Pico de diamante del cantero", Items.DIAMOND_PICKAXE, 850, Map.of(Enchantments.EFFICIENCY, 3, Enchantments.SILK_TOUCH, 1)),
		new Pieza("Pala de diamante del jardinero", Items.DIAMOND_SHOVEL, 450, Map.of(Enchantments.EFFICIENCY, 3, Enchantments.SILK_TOUCH, 1)),
		new Pieza("Arco del vigía", Items.BOW, 500, Map.of(Enchantments.POWER, 3, Enchantments.UNBREAKING, 2)),
		new Pieza("Ballesta de asalto", Items.CROSSBOW, 500, Map.of(Enchantments.QUICK_CHARGE, 2, Enchantments.PIERCING, 2)),
		new Pieza("Caña del pescador paciente", Items.FISHING_ROD, 400, Map.of(Enchantments.LUCK_OF_THE_SEA, 2, Enchantments.LURE, 2)),
		new Pieza("Casco de diamante del buzo", Items.DIAMOND_HELMET, 900, Map.of(Enchantments.RESPIRATION, 3, Enchantments.AQUA_AFFINITY, 1)),
		new Pieza("Peto de diamante reforzado", Items.DIAMOND_CHESTPLATE, 1300, Map.of(Enchantments.PROTECTION, 3, Enchantments.UNBREAKING, 2)),
		new Pieza("Grebas de diamante reforzadas", Items.DIAMOND_LEGGINGS, 1150, Map.of(Enchantments.PROTECTION, 3, Enchantments.UNBREAKING, 2)),
		new Pieza("Botas de diamante del explorador", Items.DIAMOND_BOOTS, 850, Map.of(Enchantments.FEATHER_FALLING, 3, Enchantments.DEPTH_STRIDER, 2))
	);

	/** Un encantamiento que se puede subir. @param ahora el nivel que tiene @param precio el del siguiente, o 0 si ya está al máximo */
	record Mejora(Holder<Enchantment> cual, String nombre, int ahora, int maximo, int precio) {
		String siguiente() {
			return nivel(this.nombre, Math.min(this.maximo, this.ahora + 1), this.maximo == 1);
		}

		String actual() {
			return nivel(this.nombre, this.ahora, this.maximo == 1);
		}

		String que() {
			return this.cual.unwrapKey().map(QUE_HACE::get).orElse("");
		}
	}

	private Forja() {
	}

	private static HolderLookup.RegistryLookup<Enchantment> todos() {
		return CalvosCraft.servidor().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
	}

	private static String nivel(String nombre, int n, boolean unico) {
		return unico ? nombre : nombre + " " + List.of("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X").get(Math.clamp(n, 1, 10) - 1);
	}

	/** Las armas, las herramientas y las armaduras. */
	static boolean vale(ItemStack i) {
		return !i.isEmpty() && i.isDamageableItem() && i.getCount() == 1;
	}

	/** Las que no se rompen: al gastarse quedan inutilizadas hasta que pasan por aquí. */
	static boolean mantiene(ItemStack i) {
		return Armas.dueno(i) != null;
	}

	/** Suena en el taller y salta alguna chispa del yunque. */
	static void sonar(ServerPlayer j, SoundEvent s, float tono, boolean chispas) {
		j.level().playSound(null, j.blockPosition(), s, SoundSource.PLAYERS, 0.6F, tono);
		JsonObject m = Boceto.DATOS.getAsJsonObject(MenuTaller.CLAVE);
		if (chispas && m != null) {
			double giro = Math.toRadians(m.get("giro").getAsDouble());
			j.level().sendParticles(ParticleTypes.LAVA, m.get("x").getAsDouble() - Math.sin(giro) * 0.6, m.get("y").getAsDouble() + 1.2, m.get("z").getAsDouble() + Math.cos(giro) * 0.6, 6, 0.2, 0.05, 0.2, 0);
		}
	}

	/** @return lo que se contesta si no puede pagarlo, o null si ya está pagado */
	private static String cobrar(ServerPlayer j, int cuesta, String motivo) {
		return Parcelas.pagar(j.getUUID(), cuesta, motivo) ? null : "Te faltan ¤" + Texto.numero(cuesta - Parcelas.cuenta(j.getUUID()).monedas) + ".";
	}

	// --- Reparar ------------------------------------------------------------------------------------------------------

	/** Lo que cuesta repararlo ahora, o 0 si no hace falta o no se puede. */
	static int arreglo(ItemStack i) {
		return !i.isDamageableItem() || !i.isDamaged() ? 0 : Math.max(MINIMO, (int) Math.ceil(entero(i.getItem()) * (double) i.getDamageValue() / i.getMaxDamage()));
	}

	/** Lo que cuesta repararlo a punto de romperse. */
	static int entero(Item i) {
		String n = BuiltInRegistries.ITEM.getKey(i).getPath();
		return ARREGLO_ESPECIAL.getOrDefault(i, ARREGLO.entrySet().stream().filter(e -> n.startsWith(e.getKey())).map(Map.Entry::getValue).findFirst().orElse(ARREGLO_COMUN));
	}

	static String reparar(ServerPlayer j, ItemStack i) {
		int cuesta = arreglo(i);
		if (cuesta == 0) {
			return "Está como nuevo.";
		}
		if (Parcelas.cuenta(j.getUUID()).arreglos > 0) {
			Parcelas.cambiar(j.getUUID(), c -> c.arreglos--);
		} else {
			String no = cobrar(j, cuesta, "Reparaciones del taller");
			if (no != null) {
				return no;
			}
		}
		boolean suya = mantiene(i);
		i.setDamageValue(0);
		Mercado.asentar(j);
		sonar(j, SoundEvents.ANVIL_USE, 1.1F, true);
		return suya ? "Mantenimiento hecho. A dar guerra." : "Reparado. Procura que te dure.";
	}

	private static List<ItemStack> gastado(ServerPlayer j) {
		return IntStream.of(PUESTO).mapToObj(j.getInventory()::getItem).filter(i -> arreglo(i) > 0).toList();
	}

	/** Lo que cuesta reparar lo que lleva puesto y en la barra de objetos. */
	static int equipo(ServerPlayer j) {
		return gastado(j).stream().mapToInt(Forja::arreglo).sum();
	}

	static String repararEquipo(ServerPlayer j) {
		List<ItemStack> l = gastado(j);
		if (l.isEmpty()) {
			return "Tu equipo está como nuevo.";
		}
		String no = cobrar(j, equipo(j), "Reparaciones del taller");
		if (no != null) {
			return no;
		}
		l.forEach(i -> i.setDamageValue(0));
		Mercado.asentar(j);
		sonar(j, SoundEvents.ANVIL_USE, 0.9F, true);
		return l.size() == 1 ? "Un objeto reparado." : l.size() + " objetos reparados.";
	}

	// --- Mejorar ------------------------------------------------------------------------------------------------------

	/** Los encantamientos de la mesa que admite, sin los que chocan con los que ya tiene. */
	static List<Mejora> mejoras(ItemStack i) {
		ItemEnchantments tiene = i.getEnchantments();
		List<Mejora> l = new ArrayList<>();
		todos().getOrThrow(EnchantmentTags.IN_ENCHANTING_TABLE).forEach(e -> {
			Enchantment v = e.value();
			int ahora = tiene.getLevel(e);
			if (!v.isSupportedItem(i) || ahora == 0 && tiene.keySet().stream().anyMatch(o -> !Enchantment.areCompatible(e, o))) {
				return;
			}
			int sube = ahora + 1, maximo = v.getMaxLevel();
			int precio = sube > maximo ? 0 : Math.max(MEJORA_MINIMA, (int) Math.round(MEJORA.getOrDefault(v.getAnvilCost(), 700) * Math.pow(sube / (double) maximo, CURVA) / 10) * 10);
			l.add(new Mejora(e, e.unwrapKey().map(ENCANTOS::get).orElseGet(() -> v.description().getString()), ahora, maximo, precio));
		});
		// Primero los que ya tiene.
		l.sort(java.util.Comparator.comparing((Mejora m) -> m.ahora == 0).thenComparing(Mejora::nombre));
		return l;
	}

	static String mejorar(ServerPlayer j, ItemStack i, Mejora m) {
		if (mejoras(i).stream().noneMatch(m::equals) || m.precio == 0) {
			return "Ese encantamiento ya está al máximo.";
		}
		String no = cobrar(j, m.precio, "Mejoras del taller");
		if (no != null) {
			return no;
		}
		i.enchant(m.cual, m.ahora + 1);
		Mercado.asentar(j);
		sonar(j, SoundEvents.ENCHANTMENT_TABLE_USE, 1, true);
		return "Mejorado: " + m.siguiente() + ".";
	}

	// --- Grabar -------------------------------------------------------------------------------------------------------

	/** @param color en hexadecimal; null para quitar el nombre */
	static String grabar(ServerPlayer j, ItemStack i, String nombre, Integer color) {
		if (color == null) {
			i.remove(DataComponents.CUSTOM_NAME);
			Mercado.asentar(j);
			sonar(j, SoundEvents.GRINDSTONE_USE, 1.2F, false);
			return "Nombre borrado.";
		}
		String limpio = RARO.matcher(nombre).replaceAll("").strip().replaceAll("\\s+", " ");
		if (limpio.isEmpty() || limpio.codePointCount(0, limpio.length()) > LARGO) {
			return limpio.isEmpty() ? "Escribe el nombre que quieras grabar." : "El nombre admite " + LARGO + " letras.";
		}
		String no = cobrar(j, GRABADO, "Grabados del taller");
		if (no != null) {
			return no;
		}
		i.set(DataComponents.CUSTOM_NAME, Component.literal(limpio).withStyle(s -> s.withItalic(false).withColor(color)));
		Mercado.asentar(j);
		sonar(j, SoundEvents.SMITHING_TABLE_USE, 1.2F, true);
		return "Grabado. Ya sabes de quién es.";
	}

	// --- Desguazar ----------------------------------------------------------------------------------------------------

	/** Lo que se aprovecha, o nada. Las armas especiales no: se recuperarían sin haberlas perdido. */
	static List<ItemStack> desguace(ItemStack i) {
		String[] n = BuiltInRegistries.ITEM.getKey(i.getItem()).getPath().split("_");
		if (!vale(i) || n.length != 2 || !MATERIALES.containsKey(n[0]) || !PIEZAS.containsKey(n[1]) || Armas.dueno(i) != null || Paqueteria.personal(i)) {
			return List.of();
		}
		Material m = MATERIALES.get(n[0]);
		double piezas = PIEZAS.get(n[1]) / 2.0 * (i.getMaxDamage() - i.getDamageValue()) / i.getMaxDamage();
		int menudas = m.menudo == null ? 0 : (int) (piezas * MENUDAS) % MENUDAS;
		List<ItemStack> l = new ArrayList<>();
		if ((int) piezas > 0) {
			l.add(new ItemStack(m.entero, (int) piezas));
		}
		if (menudas > 0) {
			l.add(new ItemStack(m.menudo, menudas));
		}
		return l;
	}

	/** «3 diamantes», «4 lingotes de hierro y 2 pepitas de hierro». */
	static String escribir(List<ItemStack> cosas) {
		return String.join(" y ", cosas.stream().map(c -> {
			boolean una = c.getCount() == 1;
			String que = c.is(Items.DIAMOND) ? una ? "diamante" : "diamantes" : c.is(Items.LEATHER) ? una ? "cuero" : "cueros" : (c.is(Items.IRON_NUGGET) || c.is(Items.GOLD_NUGGET) || c.is(Items.COPPER_NUGGET) ? una ? "pepita" : "pepitas" : una ? "lingote" : "lingotes")
				+ (c.is(Items.IRON_INGOT) || c.is(Items.IRON_NUGGET) ? " de hierro" : c.is(Items.GOLD_INGOT) || c.is(Items.GOLD_NUGGET) ? " de oro" : " de cobre");
			return c.getCount() + " " + que;
		}).toList());
	}

	/** @param hueco dónde lo lleva */
	static String desguazar(ServerPlayer j, int hueco) {
		List<ItemStack> l = desguace(j.getInventory().getItem(hueco));
		if (l.isEmpty()) {
			return "De eso no puedo aprovechar nada.";
		}
		String dice = escribir(l);
		j.getInventory().setItem(hueco, ItemStack.EMPTY);
		l.forEach(i -> Baul.entregar(j, i));
		Mercado.asentar(j);
		sonar(j, SoundEvents.GRINDSTONE_USE, 0.8F, true);
		return "Aquí tienes: " + dice + ".";
	}

	// --- La vitrina ---------------------------------------------------------------------------------------------------

	static long hoy() {
		return LocalDate.now(Economia.ZONA).toEpochDay();
	}

	/** Las mismas para todos y distintas de un día para otro. */
	static List<Pieza> expuestas() {
		List<Pieza> l = new ArrayList<>(VITRINA);
		// Se barajan por tandas: ninguna se repite hasta que han salido casi todas.
		int tandas = VITRINA.size() / EXPUESTAS;
		long dia = hoy();
		Collections.shuffle(l, new Random(dia / tandas * 7919L));
		int desde = (int) (dia % tandas) * EXPUESTAS;
		return l.subList(desde, desde + EXPUESTAS);
	}

	static boolean vendida(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).vitrina == hoy();
	}

	static String comprar(ServerPlayer j, Pieza p) {
		if (vendida(j)) {
			return "Una al día. Mañana tendré otras tres.";
		}
		if (!expuestas().contains(p)) {
			return "He cambiado la vitrina. Echa otro vistazo.";
		}
		if (j.getInventory().getFreeSlot() < 0) {
			return "Deja un hueco libre en tu inventario.";
		}
		String no = cobrar(j, p.precio, "Vitrina del taller");
		if (no != null) {
			return no;
		}
		Parcelas.cambiar(j.getUUID(), c -> c.vitrina = hoy());
		j.getInventory().add(p.hacer());
		Mercado.asentar(j);
		sonar(j, SoundEvents.ARMOR_EQUIP_DIAMOND.value(), 1, false);
		return "Tuya es. Trátala con cariño.";
	}
}
