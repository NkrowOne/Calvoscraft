package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.Consumables;

/**
 * El puesto de Casilda: equipo de combate, kits y pociones por monedas; y la comida, que vende Vito ({@link Comida}). Los precios y las existencias los lleva {@link Existencias}; el dibujo sale de herramientas/generar_menu_armeria.py.
 * Solo vende. Nada de lo que hay aquí se puede vender a Candela ni a los aldeanos, ni convertir en algo que compren: si se añade algo, hay que comprobarlo.
 */
public final class Armeria {
	static final String CLAVE = "armeria";
	/** Desde este precio hay que hacer clic dos veces. */
	private static final int CARO = Compras.CARO;
	private static final Lamina LAMINA = new Lamina("menu_armeria.json", "armeria");
	private static final int ORO = 0xFFD66E, CLARO = 0xF4F7FF;

	private enum Pestana {
		BASICO("Básico", Items.STONE_SWORD, "Equipo sencillo y defensa de tu base"), KITS("Kits", Items.IRON_CHESTPLATE, "Equipo completo en una sola compra"),
		ARMAS("Armas", Items.DIAMOND_SWORD, "Armas, armaduras y munición"), POCIONES("Pociones", Items.BREWING_STAND, "Para beber y para lanzar"),
		MIAS("Mis armas", Items.NAME_TAG, "Recupera las que hayas perdido y registra otras");

		final String nombre, nota;
		final Item icono;

		Pestana(String nombre, Item icono, String nota) {
			this.nombre = nombre;
			this.icono = icono;
			this.nota = nota;
		}
	}

	/** @param nombre solo si no vale el del objeto; @param cosas lo que se entrega, y lo primero es lo que se enseña */
	private record Articulo(Existencias.Ficha ficha, String nombre, List<Supplier<ItemStack>> cosas) {
		boolean kit() {
			return this.cosas.size() > 1;
		}
	}

	private record Fila(Item icono, String nombre, List<Articulo> articulos) {
		Fila(String nombre, List<Articulo> articulos) {
			this(Items.AIR, nombre, articulos);
		}
	}

	private static final Map<Pestana, List<Fila>> GENERO = new HashMap<>();
	private static final List<Existencias.Ficha> FICHAS = new ArrayList<>();
	/** Lo que lleva cada kit, en las dos líneas de la ficha. Sus cantidades se leen al pasar por encima y, en Bedrock, en la lista. */
	private static final Map<String, String> RESUMEN = Map.of(
		"conjunto", "Armadura de cuero, espada de piedra y 4 panes", "kit_guerrero", "Armadura y espada de hierro, escudo y 8 filetes",
		"kit_arquero", "Armadura de malla, arco, 64 flechas, espada y 8 pollos", "kit_campeon", "Armadura y espada de diamante, escudo, filetes y manzanas"
	);

	static {
		GENERO.put(Pestana.BASICO, List.of(
			new Fila(Items.STONE_PICKAXE, "Herramientas y armas", List.of(
				basico("antorchas", 22, Items.TORCH, 8), basico("pico", 22, Items.STONE_PICKAXE, 1), basico("pala", 20, Items.STONE_SHOVEL, 1), basico("azada", 20, Items.STONE_HOE, 1),
				basico("espada", 24, Items.STONE_SWORD, 1), basico("hacha", 24, Items.STONE_AXE, 1), basico("arco", 32, Items.BOW, 1), basico("flechas", 24, Items.ARROW, 8)
			)),
			new Fila(Items.LEATHER_CHESTPLATE, "Protección", List.of(
				basico("escudo", 36, Items.SHIELD, 1), basico("casco", 24, Items.LEATHER_HELMET, 1), basico("peto", 34, Items.LEATHER_CHESTPLATE, 1), basico("grebas", 30, Items.LEATHER_LEGGINGS, 1), basico("botas", 22, Items.LEATHER_BOOTS, 1),
				articulo("conjunto", 90, 0, null, "Kit básico", cosa(Items.LEATHER_CHESTPLATE), cosa(Items.LEATHER_HELMET), cosa(Items.LEATHER_LEGGINGS), cosa(Items.LEATHER_BOOTS), cosa(Items.STONE_SWORD), cosa(Items.BREAD, 4))
			)),
			new Fila(Items.CROSSBOW, "Defensa de tu base", List.of())
		));
		GENERO.put(Pestana.KITS, List.of(
			new Fila(Items.IRON_SWORD, "Kit de guerrero", List.of(articulo("kit_guerrero", 500, 8, "hierro", "Kit de guerrero",
				cosa(Items.IRON_CHESTPLATE), cosa(Items.IRON_SWORD), cosa(Items.SHIELD), cosa(Items.IRON_HELMET), cosa(Items.COOKED_BEEF, 8), cosa(Items.IRON_LEGGINGS), cosa(Items.IRON_BOOTS)))),
			new Fila(Items.BOW, "Kit de arquero", List.of(articulo("kit_arquero", 450, 6, "hierro", "Kit de arquero",
				cosa(Items.CHAINMAIL_CHESTPLATE), cosa(Items.BOW), cosa(Items.ARROW, 64), cosa(Items.IRON_SWORD), cosa(Items.COOKED_CHICKEN, 8), cosa(Items.CHAINMAIL_HELMET), cosa(Items.CHAINMAIL_LEGGINGS), cosa(Items.CHAINMAIL_BOOTS)))),
			new Fila(Items.DIAMOND_SWORD, "Kit de campeón", List.of(articulo("kit_campeon", 3300, 2, "diamante", "Kit de campeón",
				cosa(Items.DIAMOND_CHESTPLATE), cosa(Items.DIAMOND_SWORD), cosa(Items.SHIELD), cosa(Items.GOLDEN_APPLE, 2), cosa(Items.COOKED_BEEF, 16), cosa(Items.DIAMOND_HELMET), cosa(Items.DIAMOND_LEGGINGS), cosa(Items.DIAMOND_BOOTS))))
		));
		GENERO.put(Pestana.ARMAS, List.of(
			new Fila(Items.IRON_SWORD, "Armas", List.of(
				uno("espada_hierro", 70, 10, "hierro", Items.IRON_SWORD, 1), uno("hacha_hierro", 70, 10, "hierro", Items.IRON_AXE, 1), uno("lanza_hierro", 70, 8, "hierro", Items.IRON_SPEAR, 1), uno("ballesta", 90, 8, "hierro", Items.CROSSBOW, 1),
				uno("espada_diamante", 450, 3, "diamante", Items.DIAMOND_SWORD, 1), uno("hacha_diamante", 570, 3, "diamante", Items.DIAMOND_AXE, 1), uno("lanza_diamante", 390, 3, "diamante", Items.DIAMOND_SPEAR, 1), uno("tridente", 1350, 1, null, Items.TRIDENT, 1)
			)),
			new Fila(Items.IRON_CHESTPLATE, "Armaduras", List.of(
				uno("casco_hierro", 90, 8, "hierro", Items.IRON_HELMET, 1), uno("peto_hierro", 145, 8, "hierro", Items.IRON_CHESTPLATE, 1), uno("grebas_hierro", 130, 8, "hierro", Items.IRON_LEGGINGS, 1), uno("botas_hierro", 75, 8, "hierro", Items.IRON_BOOTS, 1),
				uno("casco_diamante", 630, 3, "diamante", Items.DIAMOND_HELMET, 1), uno("peto_diamante", 975, 2, "diamante", Items.DIAMOND_CHESTPLATE, 1), uno("grebas_diamante", 840, 2, "diamante", Items.DIAMOND_LEGGINGS, 1), uno("botas_diamante", 510, 3, "diamante", Items.DIAMOND_BOOTS, 1)
			)),
			new Fila(Items.SPECTRAL_ARROW, "Munición y recursos", List.of(
				uno("flechas_64", 70, 12, null, Items.ARROW, 64), uno("flechas_luz", 60, 8, "oro", Items.SPECTRAL_ARROW, 16), uno("viento", 90, 6, null, Items.WIND_CHARGE, 8), uno("telaranas", 60, 6, null, Items.COBWEB, 4),
				uno("mechero", 45, 6, "hierro", Items.FLINT_AND_STEEL, 1), uno("experiencia", 135, 6, null, Items.EXPERIENCE_BOTTLE, 8), uno("totem", 1350, 1, "oro", Items.TOTEM_OF_UNDYING, 1)
			))
		));
		GENERO.put(Pestana.MIAS, List.of()); // Lo que hay en ella depende de cada uno.
		GENERO.put(Pestana.POCIONES, List.of(
			new Fila(Items.POTION, "Para el combate", List.of(
				pocion("curacion", 90, 8, Items.POTION, Potions.STRONG_HEALING), pocion("regeneracion", 100, 6, Items.POTION, Potions.REGENERATION), pocion("fuerza", 105, 6, Items.POTION, Potions.STRENGTH),
				pocion("velocidad", 70, 8, Items.POTION, Potions.SWIFTNESS), pocion("fuego", 75, 8, Items.POTION, Potions.LONG_FIRE_RESISTANCE)
			)),
			new Fila(Items.SPYGLASS, "Para explorar", List.of(
				pocion("nocturna", 60, 8, Items.POTION, Potions.LONG_NIGHT_VISION), pocion("agua", 60, 8, Items.POTION, Potions.LONG_WATER_BREATHING), pocion("caida", 80, 6, Items.POTION, Potions.LONG_SLOW_FALLING),
				pocion("salto", 65, 6, Items.POTION, Potions.LEAPING), pocion("invisible", 120, 4, Items.POTION, Potions.INVISIBILITY)
			)),
			new Fila(Items.SPLASH_POTION, "Para lanzar", List.of(
				pocion("curacion_lanzar", 115, 6, Items.SPLASH_POTION, Potions.STRONG_HEALING), pocion("regeneracion_lanzar", 120, 4, Items.SPLASH_POTION, Potions.REGENERATION), pocion("lentitud_lanzar", 90, 6, Items.SPLASH_POTION, Potions.SLOWNESS),
				pocion("debilidad_lanzar", 90, 6, Items.SPLASH_POTION, Potions.WEAKNESS), pocion("veneno_lanzar", 110, 6, Items.SPLASH_POTION, Potions.POISON), pocion("dano_lanzar", 115, 6, Items.SPLASH_POTION, Potions.STRONG_HARMING)
			))
		));
	}

	/** La comida, que vende Vito en Pizza Calva: sigue las mismas reglas de precio y existencias que lo de la armería. */
	private static final List<Fila> COMIDA = List.of(
		new Fila("Platos", conPlatos(List.of(
			pizza("pizza", 95, "Pizza margarita"), pizza("pizza_picante", 95, "Pizza picante"),
			uno("filete", 90, 12, "ternera", Items.COOKED_BEEF, 16), uno("chuletas", 90, 12, "ternera", Items.COOKED_PORKCHOP, 16), uno("cordero", 70, 12, null, Items.COOKED_MUTTON, 16), uno("pollo", 70, 12, null, Items.COOKED_CHICKEN, 16),
			uno("salmon", 70, 12, "pescado", Items.COOKED_SALMON, 16), uno("conejo", 60, 12, null, Items.COOKED_RABBIT, 16)
		), plato("hamburguesa", 75, 10, "ternera", "hamburger", 8), plato("pasta", 85, 10, "ternera", "pasta_with_meatballs", 8))),
		new Fila("Pan y fruta", List.of(
			basico("pan", 22, Items.BREAD, 4), basico("manzanas", 22, Items.APPLE, 4), uno("zanahorias_oro", 135, 8, "oro", Items.GOLDEN_CARROT, 16), uno("manzanas_oro", 180, 6, "oro", Items.GOLDEN_APPLE, 2)
		)),
		new Fila("Dulces", conPlatos(List.of(
			uno("galletas", 40, 12, "trigo", Items.COOKIE, 16), uno("tarta_calabaza", 70, 10, "trigo", Items.PUMPKIN_PIE, 8), uno("tarta", 60, 8, "trigo", Items.CAKE, 1)
		), plato("galletas_miel", 45, 12, "trigo", "honey_cookie", 16)))
	);

	/** Un plato de la carta. @param precio el de ahora; @param pega por qué no se puede comprar, o null */
	record Plato(String id, int fila, ItemStack muestra, int precio, String pega, IntFunction<String> comprar) {
		/** La pega, en lo que cabe en un botón. */
		String corta() {
			return Armeria.corta(this.pega);
		}
	}

	private static String corta(String pega) {
		return pega.startsWith("Agotado") ? "Agotado" : "Disponible mañana";
	}

	static List<Plato> comida(ServerPlayer j) {
		List<Plato> l = new ArrayList<>();
		for (int f = 0; f < COMIDA.size(); f++) {
			for (Articulo a : COMIDA.get(f).articulos) {
				int precio = Existencias.precio(a.ficha);
				l.add(new Plato(a.ficha.id(), f, a.cosas.getFirst().get(), precio, pega(j, a), visto -> comprar(j, a, visto)));
			}
		}
		return l;
	}

	static String rotulo(int fila) {
		return COMIDA.get(fila).nombre;
	}

	private Armeria() {
	}

	private static Supplier<ItemStack> cosa(Item item) {
		return cosa(item, 1);
	}

	private static Supplier<ItemStack> cosa(Item item, int cuantos) {
		return () -> new ItemStack(item, cuantos);
	}

	@SafeVarargs
	private static Articulo articulo(String id, int precio, int tope, String material, String nombre, Supplier<ItemStack>... cosas) {
		Existencias.Ficha f = new Existencias.Ficha(id, precio, tope, material);
		FICHAS.add(f);
		return new Articulo(f, nombre, List.of(cosas));
	}

	private static Articulo basico(String id, int precio, Item item, int cuantos) {
		return articulo(id, precio, 0, null, null, cosa(item, cuantos));
	}

	private static Articulo uno(String id, int precio, int tope, String material, Item item, int cuantos) {
		return articulo(id, precio, tope, material, null, cosa(item, cuantos));
	}

	private static Articulo pocion(String id, int precio, int tope, Item frasco, Holder<Potion> cual) {
		return articulo(id, precio, tope, null, null, () -> PotionContents.createItemStack(frasco, cual));
	}

	/** Es un papel que se come, como el resto de los objetos con dibujo propio: así Bedrock también lo ve. */
	private static Articulo pizza(String id, int precio, String nombre) {
		return articulo(id, precio, 10, "trigo", null, () -> {
			ItemStack i = new ItemStack(Items.PAPER, 8);
			i.set(DataComponents.ITEM_NAME, Component.literal(nombre));
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("calvoscraft", "arma/" + id));
			i.set(DataComponents.MAX_STACK_SIZE, 16);
			i.set(DataComponents.FOOD, new FoodProperties(10, 14, false));
			i.set(DataComponents.CONSUMABLE, Consumables.DEFAULT_FOOD);
			return i;
		});
	}

	/** Un plato del mod de cocina (Farmer's Delight), o null si no está instalado. */
	private static Articulo plato(String id, int precio, int tope, String material, String cual, int cuantos) {
		Identifier clave = Identifier.fromNamespaceAndPath("farmersdelight", cual);
		return BuiltInRegistries.ITEM.containsKey(clave) ? uno(id, precio, tope, material, BuiltInRegistries.ITEM.getValue(clave), cuantos) : null;
	}

	private static List<Articulo> conPlatos(List<Articulo> l, Articulo... platos) {
		return Stream.concat(l.stream(), Arrays.stream(platos).filter(Objects::nonNull)).toList();
	}

	private static final Map<String, Integer> PRECIOS = FICHAS.stream().collect(Collectors.toMap(Existencias.Ficha::id, Existencias.Ficha::precio));

	/** Lo que cuesta aquí un arma como esa, o 0 si no es un arma o es de madera o de piedra. La de netherita, el doble que la de diamante; la maza, como el tridente. */
	static int vale(ItemStack i) {
		String clave = Personales.clave(i), tipo = i.is(ItemTags.SWORDS) ? "espada" : i.is(ItemTags.AXES) ? "hacha" : i.is(ItemTags.SPEARS) ? "lanza" : null;
		if (tipo == null) {
			return i.is(Items.TRIDENT) || i.is(Items.MACE) ? PRECIOS.get("tridente") : i.is(Items.CROSSBOW) ? PRECIOS.get("ballesta") : i.is(Items.BOW) ? PRECIOS.get("arco") : 0;
		}
		boolean netherita = clave.startsWith("netherite_");
		return clave.startsWith("wooden_") || clave.startsWith("stone_") ? 0 : PRECIOS.get(tipo + (netherita || clave.startsWith("diamond_") ? "_diamante" : "_hierro")) * (netherita ? 2 : 1);
	}

	/** Si le falta alguna de sus armas. */
	private static boolean perdida(ServerPlayer j) {
		return !Personales.armas(j).isEmpty() || !Personales.especiales(j).isEmpty();
	}

	/** Candela acaba de comprar ese lote: su género llega aquí. */
	static void llega(Item item) {
		String material = item == Items.DIAMOND ? "diamante" : item == Items.SALMON ? "pescado" : item == Items.WHEAT ? "trigo" : null;
		if (material != null) {
			// Con un lote de dos diamantes no sale una espada entera.
			Existencias.llega(FICHAS, material, item == Items.DIAMOND ? 0.5 : 1);
		}
	}

	// ---- Comprar ----

	private static int huecos(ServerPlayer j) {
		return (int) j.getInventory().getNonEquipmentItems().stream().filter(ItemStack::isEmpty).count();
	}

	private static String horas(int n) {
		return n == 1 ? "1 hora" : n + " horas";
	}

	/** @param visto el precio que tenía delante al hacer clic */
	private static String comprar(ServerPlayer j, Articulo a, int visto) {
		UUID id = j.getUUID();
		Existencias.Ficha f = a.ficha;
		String pega = pega(j, a);
		if (pega != null) {
			return pega;
		}
		int precio = Existencias.precio(f);
		if (precio > visto) {
			return "Ahora cuesta ¤" + precio + ".";
		}
		if (precio > Parcelas.cuenta(id).monedas) {
			return Compras.faltan(j, precio);
		}
		int sitio = a.cosas.size();
		if (huecos(j) < sitio) {
			return sitio == 1 ? Compras.lleno(j) : "Necesitas " + sitio + " huecos libres.";
		}
		if (!Parcelas.pagar(id, precio, COMIDA.stream().anyMatch(q -> q.articulos.contains(a)) ? "Comida" : "Compras en la armería")) {
			return Compras.faltan(j, precio);
		}
		a.cosas.forEach(c -> j.getInventory().add(Personales.comprada(j, c.get())));
		Existencias.vendido(id, f);
		Mercado.asentar(j);
		return Compras.hecha(j, precio);
	}

	/** Por qué no se puede llevar uno ahora, sin mirar sus monedas; o null. */
	private static String pega(ServerPlayer j, Articulo a) {
		if (a.ficha.basica()) {
			return null;
		}
		if (Existencias.quedan(a.ficha) < 1) {
			return "Agotado. Vuelve en " + horas(Existencias.espera(a.ficha)) + ".";
		}
		return Existencias.leQuedan(j.getUUID(), a.ficha) < 1 ? "Hoy ya no puedes comprar más." : null;
	}

	// ---- El menú ----

	public static void abrir(ServerPlayer j) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		String suya = Vecinos.fraseTienda(j, CLAVE), frase = perdida(j) ? "¿Has perdido un arma? Mira." : suya.isEmpty() ? "¿Qué te preparo?" : suya;
		Botonera.mostrar(j, frase, (id, inventario) -> new Puesto(id, inventario, j, frase));
	}

	private static final class Puesto extends Botonera {
		/** De qué a qué casilla va cada pestaña. */
		private static final int[] DESDE = {0, 2, 3, 5, 7}, ANCHO = {2, 1, 2, 2, 2};
		/** Lo mismo en el dibujo: dónde empieza cada pestaña y cuánto mide. */
		private static final double[] PESTANA_X = {5, 36.5, 59.5, 91, 129.5}, PESTANA_ANCHO = {29.5, 21, 29.5, 36.5, 42};
		private Pestana pestana = Pestana.BASICO;
		/** Lo caro que ya lleva un clic, y a qué precio. */
		private Articulo armado;
		private int acordado;
		/** Lo mismo, con lo que es para la base: su casilla. */
		private int pieza;
		/** En Bedrock, lo caro que ya se ha tocado una vez, con su precio. */
		private String confirma;

		/** Lo que se ve en la ficha de abajo. @param detalle qué es; @param queda cuántos quedan, o vacío; @param pega por qué no se puede comprar, o null; @param verbo lo que hace el botón */
		private record Vista(String clave, ItemStack ver, String nombre, String detalle, int precio, String queda, String pega, String verbo, Runnable comprar) {
			/** En el botón. */
			String corta() {
				return !this.verbo.equals(COMPRAR) ? this.pega : Armeria.corta(this.pega);
			}

			String boton() {
				return this.verbo.equals(RECOGER) ? RECOGER : this.precio == 0 ? this.verbo.equals(COMPRAR) ? "Llevármelo" : this.verbo + " gratis" : Compras.rotulo(this.verbo, this.precio);
			}
		}

		private static final String COMPRAR = "Comprar", RECOGER = "Recoger de la parcela";
		/** Cuántas se ven en cada estante de sus armas, y el precio de las que ya tiene. */
		private static final int CABEN = 8, TUYA = -1;
		/** La que sale si no tiene ninguna. */
		private static final String NINGUNA = "ninguna";

		/** Los estantes de sus armas, y lo que se lee en el que no tiene ninguna. */
		private static final List<String> SUYAS = List.of("Para recuperar", "A tu nombre", "Para registrar"), VACIAS = List.of("No te falta ninguna", "Las que compres aquí serán solo tuyas", "No llevas armas sin registrar");

		/** El estante y la columna de cada una de sus armas. */
		private final Map<String, int[]> huecos = new LinkedHashMap<>();
		/** Las de la pestaña abierta, por su clave, y cuál se está viendo. */
		private final Map<String, Vista> vistas = new LinkedHashMap<>();
		private String elegida;
		/** Lo que hace otro clic en cada una: comprarla, pidiendo antes que se confirme si es cara. */
		private final Map<String, Runnable> directos = new LinkedHashMap<>();
		private final String saludo;

		Puesto(int id, Inventory inventario, ServerPlayer j, String saludo) {
			super(id, inventario, j);
			this.saludo = saludo;
			if (perdida(j)) {
				this.pestana = Pestana.MIAS;
			}
			this.colocar();
		}

		@Override
		protected void decir(String frase) {
			this.jugador.sendSystemMessage(Chat.vecino("casilda", frase));
		}

		private int saldo() {
			return Parcelas.cuenta(this.jugador.getUUID()).monedas;
		}

		@Override
		protected int tono() {
			return Toldo.color(CLAVE);
		}

		@Override
		protected void soltar() {
			this.armado = null;
			this.confirma = null;
			this.pieza = 0;
		}

		@Override
		protected String alVolver() {
			return switch (this.pestana) {
				case BASICO -> "¿Qué necesitas?";
				case KITS -> "Listo para llevar.";
				case ARMAS -> "Elige con calma.";
				case POCIONES -> "No las agites demasiado.";
				case MIAS -> perdida(this.jugador) ? "¿Te falta alguna?" : "Aquí las tienes apuntadas.";
			};
		}

		private void pasar(Pestana p) {
			this.pestana = p;
			this.elegida = null;
			this.soltar();
			this.contestar(this.alVolver());
		}

		private void pedir(Articulo a, int visto) {
			this.pieza = 0;
			boolean puede = pega(this.jugador, a) == null && this.saldo() >= visto;
			if (visto >= CARO && puede && !this.entero() && (a != this.armado || visto != this.acordado)) {
				this.armado = a;
				this.acordado = visto;
				this.contestar(Compras.quedaran(this.jugador, visto));
				return;
			}
			this.armado = null;
			this.contestar(comprar(this.jugador, a, visto));
		}

		private String llamado(ItemStack i) {
			return Toldo.nombre(this.jugador, i);
		}

		private void apuntar(Articulo a, int precio, String seccion) {
			ItemStack i = a.cosas.getFirst().get();
			int hay = a.ficha.basica() ? 0 : Existencias.quedan(a.ficha);
			this.vistas.put(a.ficha.id(), new Vista(a.ficha.id(), i, a.nombre != null ? a.nombre : this.llamado(i), a.kit() ? RESUMEN.get(a.ficha.id()) : i.getCount() > 1 ? seccion + ". Lote de " + i.getCount() + " unidades" : Personales.precio(i) > 0 ? "A tu nombre. Si la pierdes, recupérala en «Mis armas»" : seccion,
				precio, hay == 0 ? "" : hay == 1 ? "Queda 1" : "Quedan " + hay, pega(this.jugador, a), COMPRAR, () -> {
					this.armado = null;
					this.contestar(comprar(this.jugador, a, precio));
				}));
		}

		/** Con la ficha a la vista, el primer clic la enseña y el segundo compra. Sin los gráficos, se compra al tocarlo. */
		private Consumer<ServerPlayer> alPulsar(String clave, Runnable directo) {
			this.directos.put(clave, directo);
			return x -> {
				if (!this.entero() || clave.equals(this.elegida)) {
					directo.run();
				} else {
					this.elegida = clave;
					this.contestar("¿Te lo llevas?");
				}
			};
		}

		private Vista vista() {
			return this.vistas.getOrDefault(this.elegida, this.vistas.values().iterator().next());
		}

		// --- Dibujo

		@Override
		protected Component titulo(String frase) {
			if (!PaqueteRecursos.tiene(this.jugador)) {
				return Compras.titulo(this.jugador, "Armería");
			}
			var t = Toldo.cabecera(this.jugador, CLAVE, "Armería", frase, false).append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("pestanas").get(this.pestana.ordinal()).getAsString()));
			Toldo.estantes(t, CLAVE, true);
			if (this.pestana == Pestana.KITS) {
				t.append(LAMINA.pieza(LAMINA.datos.get("kits").getAsString()));
			}
			if (this.pestana == Pestana.BASICO) {
				FotosPuesto.estante(t, "defensa", 2, 3);
			}
			List<Fila> filas = GENERO.get(this.pestana);
			for (int n = 0; n < filas.size(); n++) {
				List<Articulo> l = filas.get(n).articulos;
				if (this.pestana == Pestana.KITS) {
					this.etiqueta(t, n, l.getFirst());
					continue;
				}
				for (int c = 0; c < l.size(); c++) {
					int precio = Existencias.precio(l.get(c).ficha);
					boolean hay = pega(this.jugador, l.get(c)) == null;
					if (hay) {
						Toldo.precio(t, n, c + 1, precio, this.saldo() >= precio);
					} else {
						Toldo.agotado(t, n, c + 1);
					}
				}
			}
			if (this.pestana == Pestana.BASICO) {
				int[] precios = {Bases.precio(this.jugador.getUUID(), PiezaBase.Cual.ATRIL), Bases.PRECIO_TORRETA, Pirateo.PRECIO};
				for (int n = 0; n < precios.length; n++) {
					if (precios[n] == 0) {
						Toldo.gratis(t, 2, 1 + n);
					} else {
						Toldo.precio(t, 2, 1 + n, precios[n], this.saldo() >= precios[n]);
					}
				}
			}
			if (this.pestana == Pestana.MIAS) {
				for (int n = 0; n < VACIAS.size(); n++) {
					int fila = n;
					if (this.huecos.values().stream().noneMatch(h -> h[0] == fila)) {
						t.append(LAMINA.escribir("armeria_vacio" + n, 7, 32, VACIAS.get(n), Toldo.SUAVE));
					}
				}
				this.huecos.forEach((clave, h) -> {
					Vista v = this.vistas.get(clave);
					if (v.precio == TUYA) {
						Toldo.hecho(t, h[0], h[1]);
					} else if (v.pega != null) {
						t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("tumbas").get(h[0]).getAsString(), 7 + 18 * h[1], 18, 0xFFFFFF));
					} else if (v.verbo.equals(RECOGER)) {
						t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("expuestas").get(h[0]).getAsString(), 7 + 18 * h[1], 18, 0xFFFFFF));
					} else if (v.precio == 0) {
						Toldo.gratis(t, h[0], h[1]);
					} else {
						Toldo.precio(t, h[0], h[1], v.precio, this.saldo() >= v.precio);
					}
				});
			}
			Vista v = this.vista();
			int falta = v.precio - this.saldo();
			int[] donde = this.huecos.get(v.clave);
			if (donde != null) {
				Toldo.elegido(t, donde[0], donde[1]);
			}
			Toldo.ficha(t, CLAVE, v.nombre, v.detalle, v.precio == TUYA || v.verbo.equals(RECOGER) ? "" : v.precio == 0 ? "Gratis" : "¤" + Texto.numero(v.precio), v.queda);
			String pega = v.pega != null ? v.corta() : falta > 0 ? "Te faltan ¤" + Texto.numero(falta) : null;
			return t.append(this.pieSalir()).append(Pie.principal(this.entero(), pega != null ? Pie.DEJAR : Pie.ACEPTAR, pega != null ? pega : v.boton()));
		}

		/** El precio de un kit, a la derecha de su fila. */
		private void etiqueta(net.minecraft.network.chat.MutableComponent t, int n, Articulo a) {
			int precio = Existencias.precio(a.ficha);
			boolean hay = pega(this.jugador, a) == null;
			String texto = Existencias.quedan(a.ficha) < 1 ? "Agotado" : hay ? Texto.numero(precio) : "Mañana más";
			t.append(LAMINA.centrar((hay ? "armeria_precio" : "armeria_aviso") + n, hay ? 9 : 7, hay ? 151 : 143.5, texto, !hay ? CLARO : this.saldo() < precio ? Toldo.GRIS : ORO));
			if (hay) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("monedas").get(n).getAsString()));
			}
		}

		@Override
		protected void rellenar() {
			for (Pestana p : Pestana.values()) {
				int k = p.ordinal();
				this.boton(DESDE[k], ANCHO[k], 1, icono(p.icono, (p == this.pestana ? "&a&l" : "&f") + p.nombre, "&7" + p.nota), x -> this.pasar(p), PESTANA_X[k], Toldo.PESTANAS, PESTANA_ANCHO[k], Toldo.ALTO);
			}
			this.vistas.clear();
			this.huecos.clear();
			this.directos.clear();
			if (this.pestana == Pestana.MIAS) {
				this.mias();
			}
			List<Fila> filas = GENERO.get(this.pestana);
			for (int f = 0; f < filas.size(); f++) {
				Fila fila = filas.get(f);
				int hueco = Toldo.PRIMERO + Toldo.PASO * f;
				if (this.pestana == Pestana.KITS) {
					this.kit(hueco, fila);
					continue;
				}
				this.rotuloFila(hueco, fila.icono, "&f" + fila.nombre);
				for (int c = 0; c < fila.articulos.size(); c++) {
					Articulo a = fila.articulos.get(c);
					int precio = Existencias.precio(a.ficha);
					ItemStack i = a.kit() ? icono(a.cosas.getFirst().get().getItem(), "&f" + a.nombre) : a.cosas.getFirst().get();
					if (a.kit()) {
						i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true); // Para distinguirlo del peto suelto.
					}
					this.apuntar(a, precio, fila.nombre);
					this.huecos.put(a.ficha.id(), new int[] {f, 1 + c});
					this.escaparate(hueco + 1 + c, i, this.notas(a, precio), this.alPulsar(a.ficha.id(), () -> this.pedir(a, precio)));
				}
			}
			if (this.pestana == Pestana.ARMAS) {
				this.escaparate(Toldo.PRIMERO + Toldo.PASO * 2 + 8, icono(Items.ANVIL, "&fTaller"), List.of(linea("&7Repara y mejora tu equipo"), linea("&7Una flecha te guía hasta el Taller")), x -> this.irse(q -> Mostrador.guiar(q, MenuTaller.CLAVE)));
			}
			if (this.pestana == Pestana.BASICO) {
				this.escaparate(Toldo.PRIMERO + Toldo.PASO + 7, icono(Items.ANVIL, "&fTaller"), List.of(linea("&7Repara y mejora tu equipo"), linea("&7Una flecha te guía hasta el Taller")), x -> this.irse(q -> Mostrador.guiar(q, MenuTaller.CLAVE)));
				this.escaparate(Toldo.PRIMERO + Toldo.PASO + 8, con(icono(Items.SHIELD, "&fEscudos de Fausto"), "arma/dragon"), List.of(linea("&7Dieciocho diseños, desde &e¤550")), x -> this.irse(Taller::escudos));
				int atril = Bases.precio(this.jugador.getUUID(), PiezaBase.Cual.ATRIL);
				this.paraLaBase(Toldo.PRIMERO + Toldo.PASO * 2 + 1, PiezaBase.objeto("atril", "Centinela"), atril, "Protege tu base del mundo salvaje", v -> Bases.comprar(this.jugador, PiezaBase.Cual.ATRIL, v));
				this.paraLaBase(Toldo.PRIMERO + Toldo.PASO * 2 + 2, PiezaBase.objeto("torreta", "Torreta"), Bases.PRECIO_TORRETA, "Defiende tu base protegida", v -> Bases.comprar(this.jugador, PiezaBase.Cual.TORRETA, v));
				this.paraLaBase(Toldo.PRIMERO + Toldo.PASO * 2 + 3, PiezaBase.objeto("pirata", "Aparato pirata"), Pirateo.PRECIO, "Abre durante 3 minutos la base de un jugador conectado", v -> Pirateo.comprar(this.jugador));
			}
			if (this.entero()) {
				Vista v = this.vista();
				this.poner(Toldo.PEANA, Vitrina.poner(v.ver));
				this.boton(PIE, 3, 1, this.iconoSalir(), x -> this.salir());
				this.boton(PIE + 3, 6, 1, icono(Items.EMERALD, "&f&l" + v.nombre), x -> v.comprar.run());
			}
		}

		// --- Con el modpack, en su ventana (cliente/TiendaPropia.java)

		@Override
		protected boolean enVentana() {
			return true;
		}

		@Override
		protected void mirando(String clave) {
			if (!clave.equals(this.elegida)) {
				this.soltar();
			}
			this.elegida = clave;
		}

		@Override
		protected VentanaDeMenu ventana(String frase) {
			this.rellenar(); // Lo mismo que en el cofre: de ahí salen las vistas.
			List<Fila> filas = GENERO.get(this.pestana);
			boolean suyas = this.pestana == Pestana.MIAS;
			VentanaDeMenu v = VentanaDeMenu.tienda(this.jugador, CLAVE, "Armería", this.tono(), Vecinos.quienAtiende(CLAVE), frase, frase.equals(this.saludo) || frase.equals(this.alVolver()))
				.pestanas(Arrays.stream(Pestana.values()).map(p -> p.nombre).toList(), this.pestana.ordinal(), k -> this.pasar(Pestana.values()[k]))
				.dato("secciones", String.join("/", suyas ? SUYAS : filas.stream().map(f -> f.nombre).toList())).hace("elige", () -> this.contestar(this.alVolver()));
			if (this.elegida != null) {
				v.dato("elegido", this.elegida);
			}
			if (suyas) {
				v.dato("vacias", String.join("/", VACIAS)).dato("vacio", "Ninguna registrada").dato("vacio2", "Trae un arma y regístrala: nadie más podrá cogerla.");
			}
			if (this.pestana == Pestana.BASICO) {
				v.dato("otros", "OTRO Ir al Taller/OTRO Escudos de Fausto").hace("otros", () -> this.irse(q -> Mostrador.guiar(q, MenuTaller.CLAVE)), () -> this.irse(Taller::escudos));
			} else if (this.pestana == Pestana.ARMAS) {
				v.dato("otros", "OTRO Ir al Taller").hace("otros", () -> this.irse(q -> Mostrador.guiar(q, MenuTaller.CLAVE)));
			}
			this.vistas.forEach((clave, x) -> {
				int[] donde = this.huecos.get(clave);
				if (donde == null) {
					return;
				}
				Articulo a = filas.stream().flatMap(f -> f.articulos.stream()).filter(q -> q.ficha.id().equals(clave)).findFirst().orElse(null);
				boolean tuya = x.precio == TUYA, recoger = x.verbo.equals(RECOGER);
				String rotulo = tuya ? "HECHO Tuya" : x.pega != null ? "GRIS " + (!x.verbo.equals(COMPRAR) ? "En tu tumba" : x.pega.startsWith("Agotado") ? "Agotado" : "Mañana") : recoger ? "VERDE Expuesta" : x.precio == 0 ? "VERDE Gratis" : null;
				String boton = x.pega != null ? "GRIS " + x.corta() : x.precio > this.saldo() ? "GRIS " + Compras.leFaltan(this.jugador, x.precio) : this.espera(x, donde) ? "VERDE " + this.confirma("¤" + Texto.numero(x.precio)) : "ORO " + x.boton();
				v.cosa(clave, suyas ? this.llamado(x.ver) : x.nombre, this.explica(x, a, filas), x.ver, VentanaDeMenu.marcas("sec", donde[0], "tipo", !x.queda.isEmpty() ? x.queda : tuya ? "Registrada" : x.ver.getCount() > 1 ? "Lote de " + x.ver.getCount() : "", "cuesta", rotulo == null ? x.precio : null, "rotulo", rotulo, "a0", boton), List.of(this.directos.get(clave)));
				if (a != null && a.kit()) {
					// La armadura, de la cabeza a los pies, y luego lo demás.
					List<ItemStack> lleva = a.cosas.stream().map(Supplier::get).sorted(Comparator.comparingInt(i -> i.has(DataComponents.EQUIPPABLE) && !i.has(DataComponents.BLOCKS_ATTACKS) ? -i.get(DataComponents.EQUIPPABLE).slot().getIndex() : 1)).toList();
					for (int n = 0; n < lleva.size(); n++) {
						ItemStack i = lleva.get(n);
						v.cosa(clave + "/" + n, this.llamado(i), null, i, VentanaDeMenu.marca("de", clave), List.of());
					}
				}
			});
			return v;
		}

		/** Si su botón espera el segundo clic. @param donde su estante y su columna */
		private boolean espera(Vista v, int[] donde) {
			return this.acordado == v.precio && (this.armado != null && this.armado.ficha.id().equals(v.clave) || this.pieza != 0 && this.pieza == Toldo.PRIMERO + Toldo.PASO * donde[0] + donde[1]);
		}

		/** Qué es y, como al pasar por encima en el inventario, lo que hace. */
		private String explica(Vista v, Articulo a, List<Fila> filas) {
			List<String> l = new ArrayList<>();
			if (filas.stream().noneMatch(f -> v.detalle.startsWith(f.nombre))) { // El estante ya lo dice.
				l.add(v.detalle);
			}
			if (a == null || !a.kit()) {
				l.add(FichaTactil.hace(this.jugador, v.ver));
			}
			if (v.precio == 0 && v.verbo.equals(COMPRAR)) {
				l.add("El primero es gratis");
			}
			if (v.pega != null && !v.pega.equals(v.corta())) {
				l.add(v.pega);
			} else if (v.pega == null && !v.queda.isEmpty() && a != null) {
				l.add("Máximo hoy: " + Math.min(Existencias.leQuedan(this.jugador.getUUID(), a.ficha), Existencias.quedan(a.ficha)));
			}
			return l.stream().filter(t -> !t.isEmpty()).map(t -> t.endsWith(".") ? t : t + ".").collect(Collectors.joining(" "));
		}

		@Override
		protected Aspecto aspecto(String frase) {
			if (!this.tactil) {
				return null;
			}
			Aspecto a = Aspecto.tienda(this.jugador, CLAVE, "Armería", frase);
			for (Pestana p : Pestana.values()) {
				a.pestana(p.nombre, p == this.pestana, () -> this.pasar(p));
			}
			for (Vista v : this.vistas.values()) {
				String cual = v.clave + " " + v.precio;
				this.enFicha(v).colocar(a, v.clave.equals(this.elegida), cual.equals(this.confirma), () -> {
					this.elegida = v.clave;
					this.confirma = cual;
					this.contestar(Compras.quedaran(this.jugador, v.precio));
				});
			}
			if (this.pestana == Pestana.BASICO || this.pestana == Pestana.ARMAS) {
				a.directo("ui/calvos/figura-taller", "Taller", () -> this.irse(q -> Mostrador.guiar(q, MenuTaller.CLAVE)));
			}
			return this.pestana == Pestana.BASICO ? a.directo("ui/calvos/icono_escudo", "Escudos de Fausto", () -> this.irse(Taller::escudos)) : a;
		}

		/** En Bedrock, lo que se lee de un artículo: qué es, qué lleva, cuánto cuesta y si queda. */
		private FichaTactil enFicha(Vista v) {
			Articulo a = GENERO.get(this.pestana).stream().flatMap(f -> f.articulos.stream()).filter(q -> q.ficha.id().equals(v.clave)).findFirst().orElse(null);
			List<Component> l = new ArrayList<>();
			if (a != null && a.kit()) {
				// Seguido: uno por línea no cabe en el panel, y lo último, que es si está agotado, no se vería.
				l.add(linea("&7Contiene: &f" + a.cosas.stream().map(Supplier::get).map(i -> {
					String n = this.llamado(i);
					return n.substring(0, 1).toLowerCase(Locale.ROOT) + n.substring(1) + (i.getCount() > 1 ? " ×" + i.getCount() : "");
				}).collect(Collectors.joining(", ")) + "."));
			} else {
				l.add(linea("&7" + v.detalle));
				l.addAll(FichaTactil.detalles(this.jugador, v.ver));
			}
			if (v.precio == 0 && v.verbo.equals(COMPRAR)) {
				l.add(linea("&aEl primero es gratis."));
			}
			if (v.pega != null && !v.verbo.equals(COMPRAR)) {
				l.add(linea((v.precio == TUYA ? "&a" : "&c") + v.pega + "."));
			} else if (v.pega != null) {
				l.add(linea("&c" + v.pega));
			} else if (!v.queda.isEmpty()) {
				int hoy = Math.min(Existencias.leQuedan(this.jugador.getUUID(), a.ficha), Existencias.quedan(a.ficha));
				l.add(linea("&7" + v.queda + ". Hoy puedes comprar " + hoy + "."));
			}
			Component sitio = v.pega != null ? null : FichaTactil.sitio(this.jugador, a == null ? 1 : a.cosas.size());
			if (sitio != null) {
				l.add(sitio);
			}
			String boton = v.pega != null ? null : v.precio == 0 || !v.verbo.equals(COMPRAR) && this.saldo() >= v.precio ? v.boton() : FichaTactil.comprar(this.jugador, v.precio);
			return new FichaTactil(v.ver, v.nombre, l, boton, v.precio, v.pega != null ? v.pega.startsWith("Agotado") ? "Agotado" : v.clave.equals(NINGUNA) ? "" : v.precio == TUYA ? "Tuya" : !v.verbo.equals(COMPRAR) ? "Aún no" : null : v.verbo.equals(RECOGER) ? "Expuesta" : v.precio == 0 ? "Gratis" : null, () -> {
				this.elegida = v.clave;
				this.confirma = null;
				v.comprar.run();
			});
		}

		/** Fuera del catálogo: cada uno puede tener unos pocos, y no se revenden (ver Bases). */
		private void paraLaBase(int hueco, ItemStack cual, int precio, String nota, IntFunction<String> comprar) {
			String cuesta = precio == 0 ? "&aEl primero es gratis" : this.pieza == hueco && this.acordado == precio ? "&a" + this.confirma("¤" + Texto.numero(precio)) : (this.saldo() >= precio ? "&e" : "&c") + "¤" + Texto.numero(precio);
			String clave = "base/" + hueco;
			this.suelto(clave, cual, this.llamado(cual), precio, nota, null, COMPRAR, comprar);
			this.huecos.put(clave, new int[] {(hueco - Toldo.PRIMERO) / Toldo.PASO, (hueco - Toldo.PRIMERO) % Toldo.PASO});
			this.escaparate(hueco, cual, List.of(linea(cuesta), linea("&7" + nota)), this.alPulsar(clave, () -> {
				if (precio >= CARO && this.saldo() >= precio && !this.entero() && (this.pieza != hueco || this.acordado != precio)) {
					this.armado = null;
					this.pieza = hueco;
					this.acordado = precio;
					this.contestar(Compras.quedaran(this.jugador, precio));
					return;
				}
				this.pieza = 0;
				this.contestar(comprar.apply(precio));
				Mercado.asentar(this.jugador);
			}));
		}

		/** Algo fuera del catálogo, para la ficha. */
		private void suelto(String clave, ItemStack cual, String nombre, int precio, String nota, String pega, String verbo, IntFunction<String> hacer) {
			this.vistas.put(clave, new Vista(clave, cual, nombre, nota, precio, "", pega, verbo, () -> {
				this.pieza = 0;
				this.elegida = clave;
				this.contestar(hacer.apply(precio));
				Mercado.asentar(this.jugador);
			}));
		}

		/** Las armas a su nombre: las que le faltan, las que tiene y las que puede registrar, cada clase en su estante. */
		private void mias() {
			this.rotuloFila(Toldo.PRIMERO, Items.RECOVERY_COMPASS, "&f" + SUYAS.getFirst());
			for (Armas.Arma a : Personales.especiales(this.jugador)) {
				this.propia(0, a.clave(), Armas.muestra(a), a.nombre(), 0, a.escudo() ? "Escudo especial. Es tuyo: recupéralo cuando quieras" : "Arma especial. Es tuya: recupérala cuando quieras", null, "Recuperar", v -> Taller.recuperar(this.jugador, a));
			}
			for (Personales.Perdida q : Personales.armas(this.jugador)) {
				String espera = q.activa() ? q.espera() : "";
				this.propia(0, "" + q.numero(), q.objeto(), this.llamado(q.objeto()), q.precio(), q.activa() ? "Esta arma aún está activa en tu tumba: recógela allí"
					: q.tumba() != null ? "Sigue en tu tumba. Si la recuperas aquí, la de allí desaparece" : "No la llevas encima ni está en tu baúl. Vuelve tal y como estaba",
					q.activa() ? espera.isEmpty() ? "Está en tu tumba" : "Disponible en " + espera : null, "Recuperar", v -> Personales.recuperar(this.jugador, q.numero(), v));
			}
			this.rotuloFila(Toldo.PRIMERO + Toldo.PASO, Items.CHEST, "&f" + SUYAS.get(1));
			for (Expositor.Expuesto e : Expositor.armas(this.jugador)) {
				Armas.Arma a = Armas.de(Armas.puesto(e.visto()));
				this.propia(1, a != null ? a.clave() : "" + Personales.numero(e.visto()), e.visto(), this.llamado(e.visto()), 0, "Está " + e.donde(), null, RECOGER, v -> Expositor.recoger(this.jugador, e));
			}
			Personales.suyas(this.jugador).entrySet().stream().filter(s -> Expositor.cual(this.jugador, s.getKey()) == null).forEach(s -> this.propia(1, "" + s.getKey(), s.getValue(), this.llamado(s.getValue()), TUYA, "Es solo tuya. Si la pierdes, recupérala aquí por ¤" + Texto.numero(Personales.precio(s.getValue())), "Ya la tienes", "Recuperar",
				v -> "Ya la tienes: mira en tu inventario o en tu baúl."));
			this.rotuloFila(Toldo.PRIMERO + Toldo.PASO * 2, Items.NAME_TAG, "&f" + SUYAS.getLast());
			Personales.registrables(this.jugador).forEach((n, i) -> this.propia(2, "sin " + n, i, this.entero() ? this.llamado(i) : "Registrar " + Personales.llamada(this.jugador, i), Personales.precio(i),
				"Nadie más podrá llevarla y, si la pierdes, la recuperarás aquí", null, "Registrar", v -> Personales.registrar(this.jugador, i, v)));
			if (this.vistas.isEmpty()) {
				this.suelto(NINGUNA, new ItemStack(Items.NAME_TAG), "Ninguna registrada", TUYA, "Trae un arma y regístrala: nadie más podrá cogerla", "No llevas armas", "Registrar", v -> "Compra un arma o trae la que quieras registrar.");
			}
		}

		/** @param numero el de la que ya tiene dueño: la sigue al cambiar de estante; @param precio o {@link #TUYA} si ya la tiene */
		private void propia(int fila, String numero, ItemStack cual, String nombre, int precio, String nota, String pega, String verbo, IntFunction<String> hacer) {
			int columna = 1 + (int) this.huecos.values().stream().filter(h -> h[0] == fila).count();
			if (columna > CABEN) {
				return;
			}
			String clave = "mia/" + numero;
			this.huecos.put(clave, new int[] {fila, columna});
			Vista v = new Vista(clave, cual, nombre, nota, precio, "", pega, verbo, () -> this.unaVez(() -> {
				this.pieza = 0;
				String frase = hacer.apply(precio);
				this.elegida = Personales.es(cual) ? "mia/" + Personales.numero(cual) : clave;
				this.contestar(frase);
				Mercado.asentar(this.jugador);
			}));
			this.vistas.put(clave, v);
			int hueco = Toldo.PRIMERO + Toldo.PASO * fila + columna;
			ItemStack i = cual.copy();
			if (fila == 2) {
				i.set(DataComponents.CUSTOM_NAME, Texto.de("&f" + nombre).withStyle(s -> s.withItalic(false)));
			}
			boolean armada = this.pieza == hueco && this.acordado == precio;
			String cuesta = precio == TUYA ? "&a" + pega : pega != null ? "&c" + pega : armada ? "&a" + this.confirma("¤" + Texto.numero(precio)) : (this.saldo() >= precio ? "&e" : "&c") + v.boton();
			this.escaparate(hueco, i, List.of(linea(cuesta), linea("&7" + nota)), this.alPulsar(clave, () -> {
				if (pega == null && precio >= CARO && this.saldo() >= precio && !this.entero() && !armada) {
					this.armado = null;
					this.pieza = hueco;
					this.acordado = precio;
					this.contestar(Compras.quedaran(this.jugador, precio));
				} else {
					v.comprar.run();
				}
			}));
		}

		/** Cada kit ocupa una fila entera, y toda ella es el botón. */
		private void kit(int hueco, Fila fila) {
			Articulo a = fila.articulos.getFirst();
			int precio = Existencias.precio(a.ficha);
			List<Component> notas = this.notas(a, precio);
			this.apuntar(a, precio, "");
			this.huecos.put(a.ficha.id(), new int[] {(hueco - Toldo.PRIMERO) / Toldo.PASO, 0});
			Consumer<ServerPlayer> pulsa = this.alPulsar(a.ficha.id(), () -> this.pedir(a, precio));
			ItemStack rotulo = icono(fila.icono, "&f&l" + a.nombre);
			double[] sitio = {5, 33.6 + (hueco - Toldo.PRIMERO) * 2, 166, 29};
			if (!this.dibujado) {
				this.escaparate(hueco + 1, rotulo, notas, pulsa);
			} else {
				// También responde al precio, que cae en la fila de debajo; bajo el último estante ya no hay casillas.
				for (int c = 0; c < 18 && hueco + c < HUECOS; c++) {
					ItemStack i = c == 0 ? rotulo.copy() : con(rotulo.copy(), "nada");
					this.escaparate(hueco + c, marcar(i, hueco, sitio), notas, pulsa);
				}
			}
			for (int c = 0; c < 5; c++) {
				ItemStack cosa = a.cosas.get(c).get();
				ItemStack i = icono(cosa.getItem(), "&f&l" + a.nombre);
				i.setCount(cosa.getCount());
				this.escaparate(hueco + (this.dibujado ? 1 : 3) + c, this.dibujado ? marcar(i, hueco, sitio) : i, notas, pulsa);
			}
		}

		private List<Component> notas(Articulo a, int precio) {
			List<Component> l = Armeria.notas(this.jugador, a, precio);
			if (a == this.armado && precio == this.acordado) {
				// En el sitio de su precio, que es lo que se está mirando.
				l.set(0, linea("&a" + this.confirma("¤" + Texto.numero(precio))));
			}
			return l;
		}
	}

	private static List<Component> notas(ServerPlayer j, Articulo a, int precio) {
		Existencias.Ficha f = a.ficha;
		List<Component> l = new ArrayList<>();
		int quedan = f.basica() ? 1 : Existencias.quedan(f);
		String cuesta = (Parcelas.cuenta(j.getUUID()).monedas >= precio ? "&e" : "&c") + "¤" + Texto.numero(precio);
		if (quedan < 1) {
			l.add(Botonera.linea("&cAgotado &7· vuelve en " + horas(Existencias.espera(f))));
		} else {
			l.add(Botonera.linea(cuesta));
		}
		if (a.kit()) {
			for (Supplier<ItemStack> s : a.cosas) {
				ItemStack i = s.get();
				// El nombre lo traduce cada cliente a su idioma.
				l.add(Botonera.linea("&7· ").copy().append(i.getHoverName().copy().withStyle(ChatFormatting.GRAY)).append(Botonera.linea(i.getCount() > 1 ? "&7 ×" + i.getCount() : "")));
			}
		}
		if (!f.basica() && quedan > 0 && Existencias.leQuedan(j.getUUID(), f) < 1) {
			l.add(Botonera.linea("&cHoy ya no puedes comprar más"));
		}
		return l;
	}
}
