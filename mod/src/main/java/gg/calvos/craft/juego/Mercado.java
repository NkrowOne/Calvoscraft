package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Guardado;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.mixin.PlayerListAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * El puesto de Candela en la plaza. Tres pestañas: lo que vende ella, lo que compra ella y lo que ponen a la venta los jugadores.
 * Nada de lo que vende da ventaja en las peleas (eso está en {@link Armeria}), y nada se puede comprar y revenderle más caro. El dibujo sale de herramientas/generar_menu_mercado.py.
 */
public final class Mercado {
	/** Lo que Candela paga a cada jugador en un día: sin tope, una granja automática dejaría sin sentido el regalo y los encargos. */
	static final int TOPE = 1000;
	/** Desde este precio hay que hacer clic dos veces. */
	private static final int CARO = Compras.CARO;
	/** Lo que baja el precio de los muebles en oferta, en tanto por ciento. */
	private static final int REBAJA = 25;
	/** Los de la primera fila, que cambian de madera cada día. */
	private static final List<String> DE_MADERA = List.of("silla_cojin", "mesa", "mesita", "vitrina", "comoda", "estanteria", "banco", "mesa_campo");
	/** Los mismos, por su identificador, con «*» en lugar de la madera, y lo que cuestan. */
	private static final List<String> MADERA = List.of("*_chair_with_cushion 90", "*_table 90", "*_sidetable 120", "*_cabinet 135", "*_dresser 135", "*_shelf 90", "*_park_bench 120", "wooden_*_picnic_table 135");
	/** Lo que vende y no es para construir. Lo demás se coge gratis en la parcela, en el modo creativo, y se dice antes de comprarlo. */
	private static final Set<String> PARA_LLEVAR = Set.of("mercado_cofre_ender", "mercado_cabeza", "mercado_cohetes", "mercado_etiqueta", "mercado_montura", "mercado_shulker");
	private static final String TENDERA = "candela";
	private static final int ORO = 0xFFD66E, VERDE = 0x9BE88C;
	private static final Lamina LAMINA = new Lamina("menu_mercado.json", "mercado");

	private enum Pestana {
		COMPRAR("Comprar"), VENDER("Vender"), JUGADORES("Jugadores");

		final String nombre;

		Pestana(String nombre) {
			this.nombre = nombre;
		}
	}

	/** Algo que vende Candela; {@code entregar} dice cómo se da. Su precio de cada día lo lleva {@link Existencias}. */
	private record Articulo(Existencias.Ficha ficha, String nota, Function<ServerPlayer, ItemStack> muestra, Consumer<ServerPlayer> entregar) {
	}

	/** Algo que pide Candela: un lote al día por jugador. */
	private record Pedido(Item item, int lote, int paga) {
		String clave() {
			return BuiltInRegistries.ITEM.getKey(this.item).getPath();
		}
	}

	/** Cada día toca una madera distinta. */
	private static final List<String> MADERAS = List.of("oak", "cherry", "spruce", "paleoak", "bamboo", "darkoak", "mangrove", "birch", "warped", "acacia", "crimson", "jungle");
	private static final List<String> NOMBRES_MADERA = List.of(
		"roble", "cerezo", "abeto", "roble pálido", "bambú", "roble oscuro", "mangle", "abedul", "madera distorsionada", "acacia", "madera carmesí", "jungla"
	);

	/**
	 * Lo que puede pedir. Cada día salen de aquí entre 14 y 16 cosas, y de cada una se queda un lote por jugador: para acercarse a {@link #TOPE} hay que hacerlas casi todas.
	 * Lo que da una granja automática paga poco; las de combate solo las suelta la criatura que mata un jugador.
	 * Nada puede costar menos en otra tienda del juego, y ningún objeto puede estar en dos listas.
	 */
	private static final List<Pedido> CULTIVOS = List.of(
		new Pedido(Items.WHEAT, 64, 15), new Pedido(Items.PUMPKIN, 64, 15), new Pedido(Items.CARROT, 64, 15), new Pedido(Items.SUGAR_CANE, 64, 15), new Pedido(Items.BEETROOT, 64, 15),
		new Pedido(Items.MELON, 64, 15), new Pedido(Items.POTATO, 64, 15), new Pedido(Items.NETHER_WART, 64, 15), new Pedido(Items.COCOA_BEANS, 64, 15), new Pedido(Items.SWEET_BERRIES, 64, 15),
		new Pedido(Items.GLOW_BERRIES, 64, 15)
	);
	/** Lo que tiene cualquiera el primer día: no sale siempre. */
	private static final List<Pedido> SENCILLOS = List.of(
		new Pedido(Items.HAY_BLOCK, 8, 20), new Pedido(Items.LEATHER, 8, 25), new Pedido(Items.COAL, 32, 25), new Pedido(Items.WOOL.pick(DyeColor.WHITE), 16, 20), new Pedido(Items.CLAY_BALL, 64, 25),
		new Pedido(Items.BONE, 16, 20), new Pedido(Items.OAK_LOG, 64, 15), new Pedido(Items.INK_SAC, 8, 25), new Pedido(Items.FLINT, 16, 20), new Pedido(Items.HONEY_BOTTLE, 4, 25), new Pedido(Items.FEATHER, 16, 20)
	);
	private static final List<Pedido> COCINA = List.of(
		new Pedido(Items.CAKE, 2, 40), new Pedido(Items.PUMPKIN_PIE, 16, 35), new Pedido(Items.BEETROOT_SOUP, 4, 35), new Pedido(Items.COOKIE, 64, 35), new Pedido(Items.BREAD, 32, 25),
		new Pedido(Items.RABBIT_STEW, 2, 45), new Pedido(Items.BAKED_POTATO, 48, 30)
	);
	private static final List<Pedido> COMBATE = List.of(
		new Pedido(Items.PHANTOM_MEMBRANE, 4, 85), new Pedido(Items.BLAZE_ROD, 6, 75), new Pedido(Items.RABBIT_FOOT, 1, 80), new Pedido(Items.BREEZE_ROD, 4, 85),
		new Pedido(Items.GHAST_TEAR, 2, 110), new Pedido(Items.WITHER_SKELETON_SKULL, 1, 220), new Pedido(Items.SPIDER_EYE, 12, 60), new Pedido(Items.NETHER_STAR, 1, 600)
	);
	private static final List<Pedido> PESCA_Y_MINA = List.of(
		new Pedido(Items.PUFFERFISH, 2, 50), new Pedido(Items.DIAMOND, 2, 75), new Pedido(Items.SALMON, 16, 55), new Pedido(Items.ANCIENT_DEBRIS, 1, 105), new Pedido(Items.TROPICAL_FISH, 4, 75),
		new Pedido(Items.OBSIDIAN, 12, 35), new Pedido(Items.GLOW_INK_SAC, 6, 55)
	);
	private static final List<Pedido> EXPLORACION = List.of(
		new Pedido(Items.TRIAL_KEY, 2, 85), new Pedido(Items.SPONGE, 4, 155), new Pedido(Items.NAUTILUS_SHELL, 2, 125), new Pedido(Items.CHORUS_FRUIT, 32, 70), new Pedido(Items.ECHO_SHARD, 2, 155),
		new Pedido(Items.COBWEB, 8, 45), new Pedido(Items.HEART_OF_THE_SEA, 1, 130), new Pedido(Items.SHULKER_SHELL, 2, 135), new Pedido(Items.OMINOUS_TRIAL_KEY, 1, 130), new Pedido(Items.DRAGON_BREATH, 3, 65),
		new Pedido(Items.ENCHANTED_GOLDEN_APPLE, 1, 300)
	);

	/** Los muebles de «Casa» que hay en los 16 colores, y cómo se llama cada uno en su identificador. */
	private static final List<DyeColor> TINTES = List.of(
		DyeColor.WHITE, DyeColor.LIGHT_GRAY, DyeColor.GRAY, DyeColor.BLACK, DyeColor.BROWN, DyeColor.RED, DyeColor.ORANGE, DyeColor.YELLOW,
		DyeColor.LIME, DyeColor.GREEN, DyeColor.CYAN, DyeColor.LIGHT_BLUE, DyeColor.BLUE, DyeColor.PURPLE, DyeColor.MAGENTA, DyeColor.PINK
	);
	private static final List<String> COLORES = List.of(
		"blanco", "gris claro", "gris", "negro", "marrón", "rojo", "naranja", "amarillo", "verde lima", "verde", "cian", "azul claro", "azul", "morado", "magenta", "rosa"
	);
	private static final List<String> CASA_COLORES = COLORES.stream().map(c -> c.replace(' ', '_').replace("ó", "o")).toList();
	/** Lo que hay en cada página de «Comprar»: la de siempre, salón y cocina, y baño, jardín y decoración. */
	private static final int PAGINAS = 3;
	/** Con «*», del color elegido. */
	private static final String[][] CASA = {
		{
			"sofa_* 135", "sillon_* 120", "silla_* 90", "taburete_* 60", "lampara_* 90", "aplique_* 75", "cortina_* 75", "television 375",
			"encimera_* 90", "cajonera_* 135", "fregadero_* 135", "placa_* 135", "armario_* 135", "horno 225", "campana_extractora 135", "microondas 150",
			"nevera_blanco 270", "nevera_negro 270", "nevera_acero 270", "freidora 135", "tarro_miel 60", "tarro_mermelada 60", "chimenea 375", "acuario 450"
		},
		{
			"inodoro_blanco 135", "inodoro_negro 135", "banera 270", "ducha 135", "jabon 45", "papel_higienico 45", "espejo_roble 105", "espejo_roble_oscuro 105",
			"bonsai 180", "arbol_topiario 180", "poto 100", "cactus_maceta 100", "yuca 100", "jardinera 120", "cajon_bambu 120", "farol_jardin 90",
			"consola 225", "portatil 225", "reloj_pie 270", "fuente_zen 225", "geoda_amatista 180", "geoda_diamante 225", "geoda_esmeralda 225", "geoda_redstone 180"
		}
	};

	private static List<Articulo> deHoy;
	private static long diaDeHoy;

	private Mercado() {
	}

	// ---- Lo que hay ----

	private static void meter(ServerPlayer j, ItemStack i) {
		j.getInventory().add(i);
	}

	/** Para qué sirve cada uno de ellos. */
	private static final Map<String, String> PARA_QUE = Map.of(
		"mercado_cofre_ender", "Lo que guardes en uno lo encontrarás en todos los demás.", "mercado_cabeza", "Una cabeza decorativa con tu aspecto.",
		"mercado_cohetes", "Te impulsan al planear con los élitros.", "mercado_etiqueta", "Escribe un nombre en un yunque y haz clic en una criatura para ponérselo.",
		"mercado_montura", "Para montar a caballo fuera de la ciudad.", "mercado_shulker", "Conserva lo que lleva dentro aunque la recojas."
	);

	/** @param clave con la que se recuerda su precio: la misma en todos los colores y maderas */
	private static Existencias.Ficha ficha(String clave, int precio) {
		return new Existencias.Ficha("mercado_" + clave, precio, 0, null);
	}

	private static void objeto(List<Articulo> l, String clave, Item item, int cuantos, int precio) {
		l.add(new Articulo(ficha(clave, precio), null, j -> new ItemStack(item, cuantos), j -> meter(j, new ItemStack(item, cuantos))));
	}

	/** De otro mod: si algún día se quita, el hueco queda vacío y ya está. */
	private static void mueble(List<Articulo> l, String clave, String id, int precio) {
		Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).orElse(null);
		if (item == null) {
			l.add(null);
		} else {
			objeto(l, clave, item, 1, precio);
		}
	}

	/** Los de otros mods que se venden algún día, en todas sus maderas y colores: su dibujo grande se prepara al arrancar. */
	static List<String> muebles() {
		Stream<String> madera = MADERA.stream().flatMap(d -> MADERAS.stream().map(m -> "tsa:" + d.split(" ")[0].replace("*", m)));
		Stream<String> casa = Stream.of(CASA).flatMap(Stream::of).map(d -> "casa:" + d.split(" ")[0]).flatMap(d -> d.contains("*") ? CASA_COLORES.stream().map(c -> d.replace("*", c)) : Stream.of(d));
		return Stream.of(madera, casa, Stream.of("polydecorations:globe", "polydecorations:brazier")).flatMap(x -> x).toList();
	}

	/** Los dos muebles rebajados de hoy: uno de la primera página y otro de las demás. */
	private static boolean enOferta(Articulo a) {
		Random azar = new Random(Economia.hoy() * 6361L);
		String uno = DE_MADERA.get(azar.nextInt(DE_MADERA.size()));
		String[] resto = CASA[azar.nextInt(CASA.length)];
		return a.ficha.id().equals("mercado_" + uno) || a.ficha.id().equals("mercado_" + clave(resto[azar.nextInt(resto.length)].split(" ")[0]));
	}

	private static String clave(String dato) {
		return dato.replace("_*", "");
	}

	/** Lo que cuesta ahora, con la oferta del día. */
	private static int precio(Articulo a) {
		int normal = Existencias.mercado(a.ficha);
		return enOferta(a) ? normal * (100 - REBAJA) / 100 : normal;
	}

	private static int madera() {
		return (int) Math.floorMod(Economia.hoy(), MADERAS.size());
	}

	/** Tres filas de ocho, como la primera página. */
	private static List<Articulo> casa(int pagina, int color) {
		List<Articulo> l = new ArrayList<>();
		for (String dato : CASA[pagina - 1]) {
			String[] d = dato.split(" ");
			mueble(l, clave(d[0]), "casa:" + d[0].replace("*", CASA_COLORES.get(color)), Integer.parseInt(d[1]));
		}
		return l;
	}

	/** Tres filas de ocho: los muebles del día, obra y jardín, y caprichos. */
	private static List<Articulo> articulos() {
		if (deHoy == null || diaDeHoy != Economia.hoy()) {
			List<Articulo> l = new ArrayList<>();
			String m = MADERAS.get(madera());
			for (int n = 0; n < MADERA.size(); n++) {
				String[] d = MADERA.get(n).split(" ");
				mueble(l, DE_MADERA.get(n), "tsa:" + d[0].replace("*", m), Integer.parseInt(d[1]));
			}
			// Ni cristal ni bloque de cuarzo corrientes: con ellos se hacen paneles, botellas y cuarzo, que los aldeanos pagan con esmeraldas.
			objeto(l, "hormigon", Items.CONCRETE.pick(DyeColor.WHITE), 64, 120);
			objeto(l, "cuarzo", Items.SMOOTH_QUARTZ, 32, 180);
			objeto(l, "cristal", Items.STAINED_GLASS.pick(DyeColor.LIGHT_BLUE), 64, 90);
			objeto(l, "linterna_marina", Items.SEA_LANTERN, 16, 150);
			objeto(l, "farolillo", Items.LANTERN, 16, 105);
			objeto(l, "hierba", Items.GRASS_BLOCK, 64, 120);
			objeto(l, "musgo", Items.MOSS_BLOCK, 64, 120);
			objeto(l, "azalea", Items.FLOWERING_AZALEA, 8, 100);
			objeto(l, "cofre_ender", Items.ENDER_CHEST, 1, 525);
			l.add(new Articulo(ficha("cabeza", 225), "Cabeza decorativa con tu aspecto", Mercado::cabeza, j -> meter(j, cabeza(j))));
			mueble(l, "globo", "polydecorations:globe", 180);
			mueble(l, "brasero", "polydecorations:brazier", 135);
			objeto(l, "cohetes", Items.FIREWORK_ROCKET, 16, 90);
			objeto(l, "etiqueta", Items.NAME_TAG, 1, 135);
			objeto(l, "montura", Items.SADDLE, 1, 300);
			objeto(l, "shulker", Items.SHULKER_BOX, 1, 1800);
			deHoy = l;
			diaDeHoy = Economia.hoy();
		}
		return deHoy;
	}

	private static ItemStack cabeza(ServerPlayer j) {
		ItemStack i = new ItemStack(Items.PLAYER_HEAD);
		i.set(DataComponents.PROFILE, ResolvableProfile.createResolved(j.getGameProfile()));
		return i;
	}

	/** Los de cada fila del menú: huerto y cocina, combate y mina, y exploración. */
	private static List<List<Pedido>> pedidosDeHoy() {
		return List.of(
			Stream.of(toca(SENCILLOS, 2).limit(Math.floorMod(Economia.hoy(), 3)), toca(CULTIVOS, 2), toca(COCINA, 2)).flatMap(x -> x).toList(),
			Stream.concat(toca(COMBATE, 3), toca(PESCA_Y_MINA, 3)).toList(),
			toca(EXPLORACION, 4).toList()
		);
	}

	/** Se recorre la lista en orden, así que lo de hoy no se repite mañana. Si el tamaño y la cantidad no tienen divisores comunes, también cambia lo que sale junto. */
	private static Stream<Pedido> toca(List<Pedido> l, int cuantos) {
		return IntStream.range(0, cuantos).mapToObj(n -> l.get((int) Math.floorMod(Economia.hoy() * cuantos + n, l.size())));
	}

	private static boolean entregado(UUID id, Pedido p) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.diaVenta == Economia.hoy() && c.entregados.contains(p.clave());
	}

	private static int vendidoHoy(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.diaVenta == Economia.hoy() ? c.vendido : 0;
	}

	/** Solo lo que está tal cual: nada con nombre, encantado o a medio gastar. */
	private static int cuantos(ServerPlayer j, Item item) {
		ItemStack limpio = new ItemStack(item);
		return j.getInventory().getNonEquipmentItems().stream().filter(i -> ItemStack.isSameItemSameComponents(i, limpio)).mapToInt(ItemStack::getCount).sum();
	}

	// ---- Lo que se hace ----

	private static void sonar(ServerPlayer j, SoundEvent s, float tono) {
		j.level().playSound(null, j.blockPosition(), s, SoundSource.PLAYERS, 0.6F, tono);
	}

	/** Las monedas se guardan al momento y el inventario, cada varios minutos: sin esto, un corte de luz duplicaría lo vendido. */
	static void asentar(ServerPlayer j) {
		j.getInventory().setChanged();
		Guardado.asegurar();
		((PlayerListAccessor) CalvosCraft.servidor().getPlayerList()).calvoscraft$archivo().save(j);
	}

	static boolean lleno(ServerPlayer j) {
		return j.getInventory().getFreeSlot() < 0;
	}

	/** @param visto el precio que tenía delante al hacer clic */
	private static String comprar(ServerPlayer j, Articulo a, int visto) {
		int precio = precio(a);
		if (precio > visto) {
			return "Ahora cuesta ¤" + precio + ".";
		}
		if (precio > Parcelas.cuenta(j.getUUID()).monedas) {
			return Compras.faltan(j, precio);
		}
		if (lleno(j)) {
			return Compras.lleno(j);
		}
		if (!Parcelas.pagar(j.getUUID(), precio, "Compras en el mercado")) {
			return Compras.faltan(j, precio);
		}
		a.entregar.accept(j);
		Existencias.vendido(j.getUUID(), a.ficha);
		asentar(j);
		return Compras.hecha(j, precio);
	}

	private static String vender(ServerPlayer j, Pedido p) {
		UUID id = j.getUUID();
		int llevas = vendidoHoy(id);
		if (llevas >= TOPE) {
			return "Candela ya no compra más hoy.";
		}
		if (entregado(id, p)) {
			return "Ese pedido ya está entregado.";
		}
		if (llevas + p.paga > TOPE) {
			return "Hoy solo me quedan ¤" + (TOPE - llevas) + ".";
		}
		int tiene = cuantos(j, p.item);
		if (tiene < p.lote) {
			return tiene == 0 ? "No tienes ese objeto." : "Faltan " + (p.lote - tiene) + " para completar el lote.";
		}
		ItemStack limpio = new ItemStack(p.item);
		int quedan = p.lote;
		for (ItemStack i : j.getInventory().getNonEquipmentItems()) {
			if (quedan > 0 && ItemStack.isSameItemSameComponents(i, limpio)) {
				int n = Math.min(quedan, i.getCount());
				i.shrink(n);
				quedan -= n;
			}
		}
		Parcelas.cambiar(id, c -> {
			c.monedas += p.paga;
			Parcelas.anotar("Ventas a Candela", p.paga);
			if (c.diaVenta != Economia.hoy()) {
				c.entregados.clear();
			}
			c.entregados.add(p.clave());
			c.vendido = llevas + p.paga;
			c.diaVenta = Economia.hoy();
		});
		Semana.sumar(j, "ventas", p.paga);
		Recorrido.hecho(j, Recorrido.Sello.MERCADO);
		asentar(j);
		Armeria.llega(p.item);
		sonar(j, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F);
		return "Pedido entregado: +¤" + p.paga + ".";
	}

	// ---- Cómo se llega ----

	public static void salir(UUID id) {
		Puestos.olvidar(id);
	}

	/** Clic en Candela. */
	public static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j, "mercado");
		abrir(j, Pestana.COMPRAR, frase.isEmpty() ? "¿En qué puedo ayudarte?" : frase);
	}

	static void abrirPuestos(ServerPlayer j, String frase) {
		abrir(j, Pestana.JUGADORES, frase);
	}

	private static void abrir(ServerPlayer j, Pestana p, String frase) {
		abrir(j, p, 0, frase);
	}

	private static void abrir(ServerPlayer j, Pestana p, int pagina, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, "mercado");
		Botonera.mostrar(j, frase, (id, inventario) -> new Puesto(id, inventario, j, p, pagina, p == Pestana.COMPRAR ? frase : ""));
	}

	// ---- El menú ----

	/** @param inventario si debajo se ve el del jugador */
	private static MutableComponent titulo(ServerPlayer j, Pestana p, int pagina, String frase, boolean inventario) {
		if (!PaqueteRecursos.tiene(j)) {
			return Compras.titulo(j, "Mercado").copy();
		}
		int paginas = paginas(j.getUUID(), p);
		var t = Toldo.cabecera(j, "mercado", "Mercado", frase, inventario).append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("pestanas").get(p.ordinal()).getAsString()));
		if (p == Pestana.VENDER) {
			int hoy = vendidoHoy(j.getUUID());
			t.append(LAMINA.pieza(LAMINA.datos.get("tope").getAsString())).append(LAMINA.centrar("mercado_tope", 6.2, 154.6, hoy + "/" + TOPE, hoy >= TOPE ? Toldo.GRIS : ORO));
		} else if (paginas > 1) {
			t.append(LAMINA.pieza(LAMINA.datos.get("paginas").getAsString())).append(LAMINA.centrar("mercado_pagina", 6, 150.3, (pagina + 1) + "/" + paginas, 0xFFFFFF));
		}
		Toldo.estantes(t, "mercado", p != Pestana.JUGADORES);
		if (p == Pestana.JUGADORES && !Puestos.hay(j.getUUID())) {
			FotosPuesto.sinVentas(t, Economia.veterano(j) ? "Haz clic en un objeto tuyo y sé el primero en vender." : "Podrás vender aquí tras " + Economia.HORAS + " horas de juego.");
		}
		return t;
	}

	private static int paginas(UUID id, Pestana p) {
		return switch (p) {
			case COMPRAR -> PAGINAS;
			case VENDER -> 1;
			case JUGADORES -> Puestos.paginas(id);
		};
	}

	private static String paginado(ServerPlayer j, Pestana p, int pagina, int paginas) {
		return switch (p) {
			case COMPRAR -> "Página " + (pagina + 1) + " de " + paginas;
			case VENDER -> vendidoHoy(j.getUUID()) >= TOPE ? "Candela ya no compra más hoy" : "Ventas de hoy: " + vendidoHoy(j.getUUID()) + " de ¤" + TOPE;
			case JUGADORES -> paginas > 1 ? "Página " + (pagina + 1) + " de " + paginas : Economia.veterano(j) ? "Haz clic en un objeto para venderlo" : "Disponible tras " + Economia.HORAS + " horas de juego";
		};
	}

	private static final class Puesto extends Botonera {
		/** Dónde empieza el primer estante, y cuánto hay hasta el siguiente. */
		private static final int PRIMERO = Toldo.PRIMERO, PASO = Toldo.PASO;
		/** De qué a qué casilla va cada pestaña, y lo que mide su dibujo. */
		private static final int[] DESDE = {0, 2, 4}, ANCHO = {2, 2, 3};
		private static final double[] PESTANA_X = {5, 44.5, 79.5}, PESTANA_ANCHO = {38, 33.5, 48.5};
		private Pestana pestana;
		private int pagina;
		/** El color de los muebles, y si se está eligiendo. */
		private int color = (int) Math.floorMod(Economia.hoy() * 5, TINTES.size());
		private boolean eligiendo;
		/** Lo caro que ya lleva un clic. */
		private Object armado;
		/** En la ventana del modpack, si se está eligiendo qué vender. */
		private boolean vendiendo;
		/** Lo que dice Candela al abrirlo, o vacío si se abre para contestar a algo. */
		private final String saludo;
		private static final String QUE_VENDES = "¿Qué quieres poner a la venta?";

		/** Lo que se ve en la ficha de abajo, como en la armería. */
		private record Vista(ItemStack ver, String nombre, String detalle, int precio, Runnable comprar) {
		}

		/** En Bedrock y en la ventana del modpack, las pestañas de lo que vende Candela: las tres páginas del cofre. */
		private static final String[] SECCIONES = {"Del día", "Hogar", "Decoración"};
		/** Las de la página abierta, y cuál se está viendo. */
		private final Map<String, Vista> vistas = new LinkedHashMap<>();
		private String elegida;
		/** En Bedrock, la ficha de cada cosa de la página. */
		private final Map<String, FichaTactil> fichas = new LinkedHashMap<>();

		Puesto(int id, Inventory inventario, ServerPlayer j, Pestana p, int pagina, String saludo) {
			super(id, inventario, j);
			this.pestana = p;
			this.pagina = pagina;
			this.saludo = saludo;
			this.colocar();
		}

		/** Para vender se hace clic en lo propio. Al comprar no hace falta, y su sitio es para la ficha. */
		@Override
		protected boolean inventario() {
			return this.pestana != Pestana.COMPRAR;
		}

		@Override
		protected Component titulo(String frase) {
			MutableComponent t = Mercado.titulo(this.jugador, this.pestana, this.pagina, frase, !this.entero());
			if (this.dibujado) {
				this.precios(t);
				if (this.entero()) {
					this.ficha(t);
				}
				if (this.mision() != Misiones.Estado.NADA) {
					t.append(LAMINA.pieza(LAMINA.datos.get("mision").getAsString()));
				}
			}
			return t;
		}

		/** Lo que se está viendo o, mientras se elige un color, el que hay puesto. */
		private void ficha(MutableComponent t) {
			t.append(this.pieSalir());
			if (this.eligiendo) {
				String color = COLORES.get(this.color);
				Toldo.ficha(t, "mercado", Character.toUpperCase(color.charAt(0)) + color.substring(1), "El color de los muebles de salón y cocina.", "", "");
				t.append(Pie.principal(true, Pie.ACEPTAR, "Ver los muebles"));
				return;
			}
			Vista v = this.vista();
			boolean llega = Parcelas.cuenta(this.jugador.getUUID()).monedas >= v.precio;
			Toldo.ficha(t, "mercado", v.nombre, v.detalle, "¤" + Texto.numero(v.precio), "");
			t.append(Pie.principal(true, llega ? Pie.ACEPTAR : Pie.DEJAR, llega ? Compras.rotulo("Comprar", v.precio) : Compras.leFaltan(this.jugador, v.precio)));
		}

		private Vista vista() {
			return this.vistas.getOrDefault(this.elegida, this.vistas.values().iterator().next());
		}

		private Misiones.Estado mision() {
			return this.pestana == Pestana.JUGADORES ? Misiones.Estado.NADA : Misiones.estado(this.jugador, TENDERA);
		}

		private List<Articulo> genero() {
			return this.eligiendo ? List.of() : this.pagina == 0 ? articulos() : casa(this.pagina, this.color);
		}

		/** Las etiquetas de los estantes. */
		private void precios(MutableComponent t) {
			UUID yo = this.jugador.getUUID();
			int tengo = Parcelas.cuenta(yo).monedas;
			switch (this.pestana) {
				case COMPRAR -> {
					List<Articulo> l = this.genero();
					Vista esta = this.entero() && !this.eligiendo ? this.vista() : null;
					for (int n = 0; n < l.size(); n++) {
						if (l.get(n) != null) {
							int precio = precio(l.get(n));
							Toldo.precio(t, n / 8, 1 + n % 8, precio, tengo < precio ? Toldo.GRIS : enOferta(l.get(n)) ? VERDE : ORO);
							if (esta != null && this.vistas.get(l.get(n).ficha.id()) == esta) {
								Toldo.elegido(t, n / 8, 1 + n % 8);
							}
						}
					}
					if (this.eligiendo) {
						Toldo.elegido(t, this.color / 8, 1 + this.color % 8);
					}
				}
				case VENDER -> {
					List<List<Pedido>> filas = pedidosDeHoy();
					for (int f = 0; f < filas.size(); f++) {
						for (int n = 0; n < filas.get(f).size(); n++) {
							Pedido p = filas.get(f).get(n);
							if (entregado(yo, p)) {
								Toldo.hecho(t, f, 1 + n);
							} else {
								Toldo.precio(t, f, 1 + n, p.paga, vendidoHoy(yo) < TOPE && cuantos(this.jugador, p.item) >= p.lote ? ORO : MenuMisiones.SUAVE);
							}
						}
					}
				}
				case JUGADORES -> {
					int n = this.pagina == 0 ? 1 : 0;
					List<Puestos.Venta> l = Puestos.pagina(yo, this.pagina);
					int espera = l.indexOf(this.armado) < 0 ? -1 : n + l.indexOf(this.armado);
					for (Puestos.Venta v : l) {
						if (espera < 0 || n / 9 != espera / 9 || !Toldo.tapa(espera % 9, n % 9)) {
							Toldo.precio(t, n / 9, n % 9, v.precio, v.dueno.equals(yo) || tengo >= v.precio);
						}
						n++;
					}
					if (espera >= 0) {
						Toldo.confirma(t, espera / 9, espera % 9, this.confirma("¤" + Texto.numero(((Puestos.Venta) this.armado).precio)));
					}
				}
			}
		}

		@Override
		protected void decir(String frase) {
			this.jugador.sendSystemMessage(Chat.vecino("candela", frase));
		}

		@Override
		protected int tono() {
			return Toldo.color("mercado");
		}

		@Override
		protected void soltar() {
			this.armado = null;
			this.eligiendo = false;
		}

		@Override
		protected String alVolver() {
			if (this.vendiendo) {
				return QUE_VENDES;
			}
			return switch (this.pestana) {
				case COMPRAR -> this.pagina == 1 ? "Salón y cocina en " + COLORES.get(this.color) + "." : this.pagina == 2 ? "Baño, jardín y decoración." : "Hoy tienes dos muebles en oferta.";
				case VENDER -> vendidoHoy(this.jugador.getUUID()) >= TOPE ? "Candela ya no compra más hoy." : "Estos son los objetos que busco hoy.";
				case JUGADORES -> this.tactil || this.propia ? Puestos.hay(this.jugador.getUUID()) ? "Artículos de otros jugadores." : "No hay artículos a la venta." : Economia.veterano(this.jugador) ? "Haz clic en un objeto tuyo para venderlo." : "Podrás vender tras " + Economia.HORAS + " horas de juego.";
			};
		}

		private void pasar(Pestana p, int pagina) {
			this.pestana = p;
			this.pagina = pagina;
			this.elegida = null;
			this.vendiendo = false;
			this.soltar();
			this.contestar(this.alVolver());
		}

		/** Lo caro pide un segundo clic; con la ficha a la vista, elegirlo ya ha sido el primero. */
		private void cobrar(Object cual, int precio, Function<ServerPlayer, String> compra) {
			if (precio >= CARO && !this.entero() && !cual.equals(this.armado) && Parcelas.cuenta(this.jugador.getUUID()).monedas >= precio) {
				this.armado = cual;
				this.contestar(Compras.quedaran(this.jugador, precio));
				return;
			}
			this.armado = null;
			this.contestar(compra.apply(this.jugador));
		}

		/** Lo de otro jugador. Si algo lo impide, se dice antes de pedirle que confirme. */
		private void comprarle(Puestos.Venta v) {
			String impide = Puestos.impide(this.jugador, v);
			if (impide != null) {
				this.armado = null;
				this.contestar(impide);
				return;
			}
			this.cobrar(v, v.precio, j -> Puestos.comprar(j, v));
		}

		@Override
		protected void rellenar() {
			this.fichas.clear();
			if (this.tactil) {
				switch (this.pestana) {
					case COMPRAR -> this.fichar();
					case VENDER -> this.pedidos();
					case JUGADORES -> this.puestos();
				}
				return;
			}
			this.enEstantes();
		}

		/** En Bedrock las páginas de la tienda son pestañas: no hay que pasarlas una a una. */
		@Override
		protected Aspecto aspecto(String frase) {
			if (!this.tactil) {
				return null;
			}
			Aspecto a = Aspecto.tienda(this.jugador, "mercado", "Mercado", frase);
			for (int k = 0; k < SECCIONES.length; k++) {
				int cual = k;
				a.pestana(SECCIONES[k], this.pestana == Pestana.COMPRAR && this.pagina == k, () -> this.pasar(Pestana.COMPRAR, cual));
			}
			a.pestana("Vender", this.pestana == Pestana.VENDER, () -> this.pasar(Pestana.VENDER, 0)).pestana("Jugadores", this.pestana == Pestana.JUGADORES, () -> this.pasar(Pestana.JUGADORES, 0));
			if (this.mision() != Misiones.Estado.NADA) {
				a.pestana(this.mision() == Misiones.Estado.DISPONIBLE ? "¡Misión!" : "Misión", false, () -> this.irse(q -> MenuMisiones.abrir(q, TENDERA)));
			}
			if (this.eligiendo) {
				for (int n = 0; n < TINTES.size(); n++) {
					int cual = n;
					a.directo(Formularios.imagen(this.jugador, new ItemStack(Items.DYE.pick(TINTES.get(n)))), Character.toUpperCase(COLORES.get(n).charAt(0)) + COLORES.get(n).substring(1), () -> {
						this.color = cual;
						this.pasar(Pestana.COMPRAR, 1);
					});
				}
				return a;
			}
			if (this.pestana == Pestana.COMPRAR && this.pagina == 1) {
				a.directo(Formularios.imagen(this.jugador, new ItemStack(Items.DYE.pick(TINTES.get(this.color)))), "Cambiar el color", () -> {
					this.eligiendo = true;
					this.contestar("Elige un color.");
				});
			}
			if (this.pestana == Pestana.JUGADORES) {
				a.entrada("Puestos de los jugadores", "ui/calvos/figura-mercado", List.of(linea("&7Aquí se vende lo que ponen otros jugadores. También puedes vender tus objetos o pedir los que buscas.")), List.of(new Aspecto.Toque(Aspecto.Papel.VERDE, "Vender un objeto", this::mios)));
				int buscan = SeCompra.abiertos(this.jugador.getUUID()).size();
				a.directo("blocks/chest_front", "Vender un objeto", this::mios).directo("items/book_writable", buscan == 0 ? "Se compra" : "Se compra (" + buscan + ")", () -> this.irse(SeCompra::abrir));
			}
			this.fichas.forEach((clave, f) -> {
				String cual = clave + " " + f.precio();
				f.colocar(a, clave.equals(this.elegida), cual.equals(this.armado), () -> {
					this.elegida = clave;
					this.armado = cual;
					this.contestar(this.pestana == Pestana.VENDER ? "Candela te dará ¤" + Texto.numero(f.precio()) + "." : Compras.quedaran(this.jugador, f.precio()));
				});
			});
			int paginas = Puestos.paginas(this.jugador.getUUID());
			if (this.pestana == Pestana.JUGADORES && paginas > 1) {
				a.directo("items/book_normal", "Página " + (Math.floorMod(this.pagina + 1, paginas) + 1) + " de " + paginas, () -> this.pasar(Pestana.JUGADORES, Math.floorMod(this.pagina + 1, paginas)));
			}
			return a;
		}

		private void enEstantes() {
			for (Pestana p : Pestana.values()) {
				Item icono = switch (p) {
					case COMPRAR -> Items.EMERALD;
					case VENDER -> Items.GOLD_INGOT;
					case JUGADORES -> Items.PLAYER_HEAD;
				};
				String nota = switch (p) {
					case COMPRAR -> "&7Muebles, plantas y materiales";
					case VENDER -> "&7Lo que busca Candela hoy";
					case JUGADORES -> "&7Artículos de otros jugadores";
				};
				this.boton(DESDE[p.ordinal()], ANCHO[p.ordinal()], 1, icono(icono, (p == this.pestana ? "&a&l" : "&f") + p.nombre, nota), x -> this.pasar(p, 0), PESTANA_X[p.ordinal()], Toldo.PESTANAS, PESTANA_ANCHO[p.ordinal()], Toldo.ALTO);
			}
			switch (this.pestana) {
				case COMPRAR -> this.escaparate();
				case VENDER -> this.pedidos();
				case JUGADORES -> this.puestos();
			}
			Misiones.Estado suya = this.mision();
			if (suya != Misiones.Estado.NADA) {
				boolean nueva = suya == Misiones.Estado.DISPONIBLE;
				ItemStack libro = icono(nueva ? Items.WRITABLE_BOOK : Items.WRITTEN_BOOK, nueva ? "&6&lCandela necesita ayuda" : "&6&lTu misión con Candela", "&7Haz clic para " + (nueva ? "saber qué pide" : "ver cómo va"));
				libro.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, nueva);
				this.boton(PRIMERO + 9, 1, 1, libro, x -> this.irse(q -> MenuMisiones.abrir(q, TENDERA)), 6.2, 52.6, 18.6, 9.8);
			}
			if (!this.dibujado) {
				String[] gratis = this.pestana == Pestana.COMPRAR ? new String[] {"&7Muebles y materiales para tu casa del mundo libre.", "&7En tu parcela son gratis: /muebles"} : new String[0];
				this.getContainer().setItem(22, icono(Items.PAPER, "&f" + paginado(this.jugador, this.pestana, this.pagina, paginas(this.jugador.getUUID(), this.pestana)), gratis));
			}
			int paginas = paginas(this.jugador.getUUID(), this.pestana);
			if (paginas > 1) {
				this.boton(7, 1, 1, icono(Items.ARROW, "&fAnterior"), x -> this.pasar(this.pestana, Math.floorMod(this.pagina - 1, paginas)), 130, 20.7, 14.5, 11.4);
				this.boton(8, 1, 1, icono(Items.ARROW, "&fSiguiente"), x -> this.pasar(this.pestana, Math.floorMod(this.pagina + 1, paginas)), 156, 20.7, 14.5, 11.4);
			}
		}

		/** Las 16 pinturas, en vez de los muebles. */
		private void paleta() {
			for (int n = 0; n < TINTES.size(); n++) {
				int c = n;
				ItemStack i = icono(Items.DYE.pick(TINTES.get(n)), (n == this.color ? "&a&l" : "&f") + Character.toUpperCase(COLORES.get(n).charAt(0)) + COLORES.get(n).substring(1), "&7Ver los muebles en este color");
				this.getContainer().setItem(PRIMERO + n / 8 * PASO + 1 + n % 8, i);
				this.acciones.put(PRIMERO + n / 8 * PASO + 1 + n % 8, x -> {
					this.color = c;
					this.pasar(Pestana.COMPRAR, 1);
				});
			}
		}

		/** El bote de pintura del principio de la fila: se ve el color puesto y se cambia con un clic. */
		private void bote(int f) {
			int hueco = PRIMERO + PASO * f;
			this.getContainer().setItem(hueco, icono(Items.DYE.pick(TINTES.get(this.color)), "&fColor: &e" + COLORES.get(this.color), "&7Haz clic para elegir otro color"));
			this.acciones.put(hueco, x -> {
				this.eligiendo = !this.eligiendo;
				this.contestar(this.eligiendo ? "Elige un color." : "Salón y cocina en " + COLORES.get(this.color) + ".");
			});
		}

		/** Lo que hay en cada estante. */
		private String seccion(int f) {
			return switch (this.pagina) {
				case 1 -> f == 2 ? "Neveras y piezas especiales" : "Muebles en " + COLORES.get(this.color);
				case 2 -> f == 0 ? "Baño" : f == 1 ? "Plantas y jardín" : "Decoración";
				default -> f == 0 ? "Muebles de " + NOMBRES_MADERA.get(madera()) : f == 1 ? "Construcción y jardín" : "Artículos especiales";
			};
		}

		/** Lo que se lee en la ficha: caben dos líneas. */
		private String detalle(Articulo a, int f, int lote) {
			if (PARA_LLEVAR.contains(a.ficha.id())) {
				return (a.nota != null ? a.nota : this.seccion(f)) + (lote > 1 ? ". Lote de " + lote + " unidades" : "");
			}
			return lote > 1 ? "Lote de " + lote + " unidades para el mundo libre. En tu parcela son gratis"
				: (enOferta(a) ? "Oferta del día: " + REBAJA + " % menos." : "Para tu casa del mundo libre.") + " En tu parcela son gratis: /muebles";
		}

		private void escaparate() {
			this.vistas.clear();
			if (this.entero()) {
				this.boton(PIE, 3, 1, this.iconoSalir(), x -> this.salir());
			}
			if (this.pagina == 1) {
				this.bote(0);
				this.bote(1);
				if (this.eligiendo) {
					this.paleta();
					if (this.entero()) {
						this.poner(Toldo.PEANA, this.callado(Vitrina.poner(icono(Items.DYE.pick(TINTES.get(this.color)), ""))));
						this.boton(PIE + 3, 6, 1, icono(Items.EMERALD, "&fVer los muebles"), x -> this.pasar(Pestana.COMPRAR, 1));
					}
					return;
				}
				this.rotuloFila(PRIMERO + 2 * PASO, Items.BARREL, "&f" + this.seccion(2));
			} else {
				List<Item> son = this.pagina == 2 ? List.of(Items.WATER_BUCKET, Items.OAK_SAPLING, Items.CLOCK) : List.of(Items.OAK_STAIRS, Items.BRICKS, Items.FIREWORK_STAR);
				for (int f = 0; f < son.size(); f++) {
					this.rotuloFila(PRIMERO + f * PASO, son.get(f), "&f" + this.seccion(f));
				}
			}
			List<Articulo> l = this.genero();
			int tengo = Parcelas.cuenta(this.jugador.getUUID()).monedas;
			for (int n = 0; n < l.size(); n++) {
				Articulo a = l.get(n);
				if (a == null) {
					continue;
				}
				int precio = precio(a);
				String cual = this.pagina + " " + n + " " + this.color + " " + precio;
				List<String> notas = new ArrayList<>();
				if (a.nota != null) {
					notas.add("&7" + a.nota);
				}
				notas.add(cual.equals(this.armado) ? "&a" + this.confirma("¤" + Texto.numero(precio)) : (tengo >= precio ? "&e" : "&c") + "¤" + precio);
				ItemStack i = a.muestra.apply(this.jugador);
				if (enOferta(a)) {
					notas.add("&aOferta del día: " + REBAJA + " % menos");
					i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
				}
				Runnable compra = () -> this.cobrar(cual, precio, j -> comprar(j, a, precio));
				String clave = a.ficha.id();
				this.vistas.put(clave, new Vista(i, Toldo.nombre(this.jugador, i), this.detalle(a, n / 8, i.getCount()), precio, compra));
				this.muestra(PRIMERO + n / 8 * PASO + 1 + n % 8, i, notas, x -> {
					if (!this.entero() || clave.equals(this.elegida)) {
						compra.run();
					} else {
						this.elegida = clave;
						this.contestar("¿Te lo llevas?");
					}
				});
			}
			if (this.entero()) {
				Vista v = this.vista();
				this.poner(Toldo.PEANA, Vitrina.poner(v.ver));
				this.boton(PIE + 3, 6, 1, icono(Items.EMERALD, "&f&l" + v.nombre), x -> v.comprar.run());
			}
		}

		/** Lo mismo que {@link #escaparate}, en Bedrock. */
		private void fichar() {
			List<Articulo> l = this.genero();
			for (int n = 0; n < l.size(); n++) {
				Articulo a = l.get(n);
				if (a == null) {
					continue;
				}
				int precio = precio(a);
				ItemStack i = a.muestra.apply(this.jugador);
				List<Component> que = new ArrayList<>();
				que.add(linea("&7" + (a.nota != null ? a.nota : this.seccion(n / 8)) + (i.getCount() > 1 ? ". Lote de " + i.getCount() + " unidades" : "")));
				que.addAll(FichaTactil.detalles(this.jugador, i));
				if (enOferta(a)) {
					que.add(linea("&aOferta del día: " + REBAJA + " % menos."));
				}
				this.apuntar(a.ficha.id(), i, que, precio, j -> comprar(j, a, precio));
			}
		}

		private void pedidos() {
			this.rotuloFila(PRIMERO, Items.WHEAT, "&fHuerto y cocina");
			this.rotuloFila(PRIMERO + PASO, Items.IRON_SWORD, "&fCombate, pesca y mina");
			this.rotuloFila(PRIMERO + 2 * PASO, Items.COMPASS, "&fExploración");
			List<List<Pedido>> filas = pedidosDeHoy();
			for (int f = 0; f < filas.size(); f++) {
				for (int n = 0; n < filas.get(f).size(); n++) {
					Pedido p = filas.get(f).get(n);
					int tiene = cuantos(this.jugador, p.item);
					boolean hecho = entregado(this.jugador.getUUID(), p);
					if (this.tactil) {
						this.apuntar(p, tiene, hecho);
						continue;
					}
					ItemStack i = new ItemStack(hecho ? Items.DYE.pick(DyeColor.LIME) : p.item);
					i.set(DataComponents.MAX_STACK_SIZE, 64);
					i.setCount(hecho ? 1 : p.lote);
					i.set(DataComponents.ITEM_NAME, new ItemStack(p.item).getItemName());
					i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, !hecho && tiene >= p.lote);
					this.muestra(PRIMERO + PASO * f + 1 + n, i, hecho ? List.of("&aEntregado") : List.of("&fLote de " + p.lote + ": &e¤" + p.paga, "&7Tienes " + tiene), x -> this.contestar(vender(x, p)));
				}
			}
		}

		private void puestos() {
			UUID yo = this.jugador.getUUID();
			int paginas = Puestos.paginas(yo);
			this.pagina = Math.min(this.pagina, paginas - 1);
			if (this.tactil) {
				Puestos.pagina(yo, this.pagina).forEach(v -> this.apuntar(v, v.dueno.equals(yo)));
				return;
			}
			int n = 0;
			if (this.pagina == 0) {
				int buscan = SeCompra.abiertos(yo).size();
				ItemStack i = icono(Items.WRITABLE_BOOK, "&e&lSe compra", buscan == 0 ? "&7Pide lo que necesites y paga con monedas" : buscan == 1 ? "&fUn jugador busca un objeto" : "&fHay " + buscan + " pedidos de otros jugadores");
				i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, buscan > 0);
				this.escaparate(PRIMERO, i, List.of(), x -> this.irse(SeCompra::abrir));
				n = 1;
			}
			for (Puestos.Venta v : Puestos.pagina(yo, this.pagina)) {
				boolean mio = v.dueno.equals(yo);
				List<String> notas = mio
					? List.of("&e¤" + v.precio, Puestos.caducada(v) ? "&cPlazo terminado. &7Haz clic para recuperarlo" : "&aArtículo tuyo. &7Haz clic para retirarlo")
					: List.of(v.equals(this.armado) ? "&a" + this.confirma("¤" + Texto.numero(v.precio)) : "&e¤" + v.precio, "&7Vendedor: &f" + Parcelas.nombre(v.dueno));
				Consumer<ServerPlayer> pulsa = mio ? x -> this.contestar(Puestos.retirar(x, v)) : x -> this.comprarle(v);
				if (this.dibujado && v.equals(this.armado) && n / 9 < 2) {
					// El botón que pide el segundo clic también se puede pulsar. Bajo el tercer estante ya no hay casillas.
					int x = Toldo.confirma(n % 9), primera = (x - 7) / 18;
					this.boton(PRIMERO + n / 9 * PASO + 9 + primera, (x + Toldo.CONFIRMA - 8) / 18 - primera + 1, 1, icono(Items.EMERALD, notas.getFirst()), pulsa, x + 0.4, n / 9 * 36 + 52.4, Toldo.CONFIRMA - 0.8, 10.2);
				}
				this.muestra(PRIMERO + n / 9 * PASO + n++ % 9, Puestos.objeto(v), notas, pulsa);
			}
		}

		// --- Con el modpack, en su ventana (cliente/TiendaPropia.java)

		@Override
		protected boolean enVentana() {
			return true;
		}

		/** Allí se cambia de artículo sin preguntar: con cada clic llega el que tenía delante. */
		@Override
		protected void mirando(String clave) {
			if (!clave.equals(this.elegida)) {
				this.armado = null;
			}
			this.elegida = clave;
		}

		@Override
		protected VentanaDeMenu ventana(String frase) {
			VentanaDeMenu v = VentanaDeMenu.tienda(this.jugador, "mercado", "Mercado", this.tono(), TENDERA, frase, frase.equals(this.saludo) || frase.equals(this.alVolver()))
				.pestanas(Stream.concat(Stream.of(SECCIONES), Stream.of(Pestana.VENDER.nombre, Pestana.JUGADORES.nombre)).toList(), this.pestana == Pestana.COMPRAR ? this.pagina : SECCIONES.length + this.pestana.ordinal() - 1,
					k -> this.pasar(k < SECCIONES.length ? Pestana.COMPRAR : Pestana.values()[k - SECCIONES.length + 1], k < SECCIONES.length ? k : 0))
				.hace("elige", () -> this.contestar(this.alVolver()));
			if (this.elegida != null) {
				v.dato("elegido", this.elegida);
			}
			Misiones.Estado suya = Misiones.estado(this.jugador, TENDERA);
			if (suya != Misiones.Estado.NADA) {
				v.dato("mision", suya == Misiones.Estado.DISPONIBLE ? "Pide ayuda" : "Tu misión").hace("mision", () -> this.irse(q -> MenuMisiones.abrir(q, TENDERA)));
			}
			switch (this.pestana) {
				case COMPRAR -> this.enVenta(v);
				case VENDER -> this.seBusca(v);
				case JUGADORES -> {
					if (this.vendiendo) {
						this.loMio(v);
					} else {
						this.deOtros(v);
					}
				}
			}
			return v;
		}

		/** El botón de algo que se paga: dice también cuánto falta y, si es caro, pide él mismo el segundo clic. */
		private String pagar(Object cual, int precio) {
			return Parcelas.cuenta(this.jugador.getUUID()).monedas < precio ? "GRIS " + Compras.leFaltan(this.jugador, precio) : cual.equals(this.armado) ? "VERDE " + this.confirma("¤" + Texto.numero(precio)) : "ORO " + Compras.rotulo("Comprar", precio);
		}

		private void enVenta(VentanaDeMenu v) {
			v.dato("secciones", String.join("/", switch (this.pagina) {
				case 0 -> List.of("Muebles de " + NOMBRES_MADERA.get(madera()) + ": mañana, de otra madera", "Construcción y jardín", "Artículos especiales");
				case 1 -> List.of("Salón", "Cocina", "Neveras y piezas especiales");
				default -> List.of("Baño", "Plantas y jardín", "Decoración");
			}));
			if (this.pagina == 1) {
				v.dato("tinte", this.color).dato("lee", "").dato("tintes", String.join("/", TINTES.stream().map(c -> String.valueOf(c.getTextureDiffuseColor() & 0xFFFFFF)).toList())).dato("colores", String.join("/", COLORES))
					.hace("tinte", VentanaDeMenu.cada(TINTES.size(), k -> {
						this.color = k;
						this.armado = null;
						this.contestar("Salón y cocina en " + COLORES.get(k) + ".");
					}));
			}
			List<Articulo> l = this.genero();
			for (int n = 0; n < l.size(); n++) {
				Articulo a = l.get(n);
				if (a == null) {
					continue;
				}
				int precio = precio(a);
				boolean oferta = enOferta(a);
				ItemStack i = a.muestra.apply(this.jugador);
				String cual = a.ficha.id() + " " + this.color + " " + precio;
				v.cosa(a.ficha.id(), Toldo.nombre(this.jugador, i), this.sirve(a, i.getCount()), i, VentanaDeMenu.marcas("sec", n / 8, "tipo", i.getCount() > 1 ? "Lote de " + i.getCount() : CLASES[this.pagina][n / 8], "cuesta", precio, "antes", oferta ? Existencias.mercado(a.ficha) : null, "oferta", oferta ? "−" + REBAJA + " %" : null, "a0", this.pagar(cual, precio)), List.of(() -> this.cobrar(cual, precio, j -> comprar(j, a, precio))));
			}
		}

		/** Qué es lo de cada estante, junto a su nombre. */
		private static final String[][] CLASES = {{"Mueble", "Construcción", "Especial"}, {"Salón", "Cocina", "Cocina"}, {"Baño", "Jardín", "Decoración"}};

		private String sirve(Articulo a, int lote) {
			String especial = PARA_QUE.get(a.ficha.id());
			return especial != null ? especial : lote > 1 ? "Para construir en el mundo libre. En tu parcela son gratis." : "Para tu casa del mundo libre. En tu parcela, los muebles son gratis: escribe /muebles.";
		}

		/** Lo que compra Candela. */
		private void seBusca(VentanaDeMenu v) {
			UUID yo = this.jugador.getUUID();
			int hoy = vendidoHoy(yo);
			v.dato("secciones", "Huerto y cocina/Combate, pesca y mina/Exploración").dato("hoy", hoy).dato("tope", TOPE);
			List<List<Pedido>> filas = pedidosDeHoy();
			String listo = null;
			for (int f = 0; f < filas.size(); f++) {
				for (Pedido p : filas.get(f)) {
					int tiene = Math.min(p.lote, cuantos(this.jugador, p.item));
					boolean hecho = entregado(yo, p), lleno = hoy >= TOPE, puede = !hecho && !lleno && tiene >= p.lote;
					listo = listo == null && puede ? p.clave() : listo;
					v.cosa(p.clave(), Toldo.nombre(this.jugador, new ItemStack(p.item)), hecho ? "Ya has entregado este pedido. Mañana habrá otros." : lleno ? "Candela ya no compra más hoy. Vuelve mañana." : "Candela compra un lote al día de cada objeto.", new ItemStack(p.item, p.lote), VentanaDeMenu.marcas("sec", f,
						"tipo", p.lote > 1 ? "Lote de " + p.lote : "Una unidad", "rotulo", hecho ? "HECHO Vendido" : (puede ? "ORO +¤" : "GRIS +¤") + p.paga, "lleva", hecho ? null : tiene + " de " + p.lote, "lleno", hecho ? null : tiene * 100 / p.lote,
						"a0", hecho ? "GRIS Vendido" : lleno ? "GRIS Vuelve mañana" : puede ? "ORO " + Compras.cobro("Vender " + p.lote, p.paga) : p.lote - tiene == 1 ? "GRIS Te falta 1" : "GRIS Te faltan " + (p.lote - tiene)), List.of(() -> this.contestar(vender(this.jugador, p))));
				}
			}
			this.delante(v, listo);
		}

		/** Lo que se ve al abrir una pestaña, si aún no se ha elegido nada: lo primero con lo que se puede hacer algo. */
		private void delante(VentanaDeMenu v, String clave) {
			if (this.elegida == null && clave != null) {
				v.dato("elegido", clave);
			}
		}

		/** Lo que venden los jugadores. */
		private void deOtros(VentanaDeMenu v) {
			UUID yo = this.jugador.getUUID();
			String pega = Puestos.pega(this.jugador);
			int paginas = Puestos.paginas(yo), buscan = SeCompra.abiertos(yo).size();
			this.pagina = Math.min(this.pagina, paginas - 1);
			v.dato("describe", "").dato("vacio", "Aún no hay nada a la venta").dato("vacio2", Economia.veterano(this.jugador) ? "Sé el primero en vender un objeto." : "Podrás vender aquí tras " + Economia.HORAS + " horas de juego.")
				.dato("otros", (pega != null ? "GRIS" : Puestos.hay(yo) ? "OTRO" : "ORO") + " Vender un objeto/OTRO " + (buscan == 0 ? "Se compra" : "Se compra (" + buscan + ")")).hace("otros", () -> {
					if (pega != null) {
						this.contestar(pega);
						return;
					}
					this.elegida = null;
					this.armado = null;
					this.vendiendo = true;
					this.contestar(QUE_VENDES);
				}, () -> this.irse(SeCompra::abrir));
			if (paginas > 1) {
				v.dato("hoja", this.pagina + 1).dato("hojas", paginas).hace("hoja", () -> this.pasar(Pestana.JUGADORES, Math.floorMod(this.pagina - 1, paginas)), () -> this.pasar(Pestana.JUGADORES, Math.floorMod(this.pagina + 1, paginas)));
			}
			for (Puestos.Venta x : Puestos.pagina(yo, this.pagina)) {
				ItemStack i = Puestos.objeto(x);
				boolean mio = x.dueno.equals(yo), caducada = Puestos.caducada(x);
				String impide = mio ? null : Puestos.impide(this.jugador, x), hace = FichaTactil.hace(this.jugador, i);
				boolean llega = Parcelas.cuenta(yo).monedas >= x.precio;
				v.cosa("venta/" + Integer.toHexString(System.identityHashCode(x)), Toldo.nombre(this.jugador, i), mio ? caducada ? "El plazo de venta ha terminado: ya no lo ve nadie más." : "Está a la venta por ¤" + Texto.numero(x.precio) + ". Cobrarás ¤" + Texto.numero(x.precio - x.precio * Puestos.COMISION / 100) + "."
					: (impide != null && llega ? impide + " " : "") + "Lo vende " + Parcelas.nombre(x.dueno) + "." + (hace.isEmpty() ? "" : " " + hace), i, VentanaDeMenu.marcas("tipo", mio ? "Tuyo" : i.getCount() > 1 ? "Lote de " + i.getCount() : "", "cuesta", mio ? null : x.precio, "rotulo", !mio ? null : caducada ? "GRIS Terminado" : "VERDE ¤" + Texto.numero(x.precio),
					"a0", mio ? "OTRO Retirar de la venta" : impide != null && llega ? "GRIS No disponible" : this.pagar(x, x.precio)), List.of(mio ? () -> this.contestar(Puestos.retirar(this.jugador, x)) : () -> this.comprarle(x)));
			}
		}

		/** Lo que lleva encima, para elegir qué vender. */
		private void loMio(VentanaDeMenu v) {
			v.dato("casillas", "").dato("describe", "").dato("vacio", "Tu inventario está vacío").dato("vacio2", "Lleva encima lo que quieras vender.").dato("otros", "OTRO Volver a los puestos").hace("otros", () -> this.pasar(Pestana.JUGADORES, 0));
			String primero = null;
			for (int n = 0; n < Inventory.INVENTORY_SIZE; n++) {
				ItemStack i = this.jugador.getInventory().getItem(n);
				int hueco = n;
				if (!i.isEmpty()) {
					String impide = Puestos.noSeVende(i);
					primero = primero == null && impide == null ? "hueco/" + n : primero;
					v.cosa("hueco/" + n, Toldo.nombre(this.jugador, i), impide != null ? impide : "Estará " + Puestos.DIAS + " días a la venta. Cobrarás el " + (100 - Puestos.COMISION) + " % del precio que elijas.", i, VentanaDeMenu.marcas("hueco", n, "tipo", i.getCount() > 1 ? i.getCount() + " unidades" : "Una unidad", "no", impide != null ? "" : null,
						"a0", impide != null ? "GRIS No se puede vender" : "ORO Elegir el precio"), List.of(impide != null ? () -> this.contestar(impide) : () -> this.irse(q -> Puestos.pedirPrecio(q, hueco))));
				}
			}
			this.delante(v, primero);
		}

		// --- Las fichas de Bedrock

		/** Algo que se compra. @param que lo que se explica en la ficha; el precio ya va en su botón */
		private void apuntar(String clave, ItemStack i, List<Component> que, int precio, Function<ServerPlayer, String> compra) {
			List<Component> l = new ArrayList<>(que);
			Component sitio = FichaTactil.sitio(this.jugador, 1);
			if (sitio != null) {
				l.add(sitio);
			}
			this.fichas.put(clave, new FichaTactil(i, Toldo.nombre(this.jugador, i), l, FichaTactil.comprar(this.jugador, precio), precio, null, () -> this.hacer(clave, compra)));
		}

		private void hacer(String clave, Function<ServerPlayer, String> que) {
			this.elegida = clave;
			this.armado = null;
			this.contestar(que.apply(this.jugador));
		}

		/** Un pedido de Candela: cuántos quiere, cuánto paga y cuántos le faltan. */
		private void apuntar(Pedido p, int tiene, boolean hecho) {
			int hoy = vendidoHoy(this.jugador.getUUID());
			List<Component> l = new ArrayList<>();
			l.add(linea("&7Candela compra un lote de " + p.lote + " al día."));
			l.add(linea("&fPaga: &e¤" + Texto.numero(p.paga)));
			l.add(linea(hecho ? "&aEste pedido ya está entregado." : tiene >= p.lote ? "&aTienes " + tiene + "." : "&fTienes " + tiene + " &7y te faltan " + (p.lote - tiene) + "."));
			l.add(linea(hoy >= TOPE ? "&cCandela ya no compra más hoy." : "&7Ventas de hoy: ¤" + hoy + " de ¤" + TOPE));
			String boton = hecho || tiene < p.lote || hoy >= TOPE ? null : Compras.cobro("Vender " + p.lote, p.paga);
			ItemStack i = new ItemStack(p.item);
			this.fichas.put(p.clave(), new FichaTactil(i, Toldo.nombre(this.jugador, i), l, boton, p.paga, hecho ? "Hecho" : null, () -> this.hacer(p.clave(), j -> vender(j, p))));
		}

		/** Lo que vende un jugador; si es de quien mira, solo puede retirarlo. */
		private void apuntar(Puestos.Venta v, boolean mio) {
			String clave = v.dueno + " " + v.dia + " " + v.precio + " " + System.identityHashCode(v);
			ItemStack i = Puestos.objeto(v);
			List<Component> l = new ArrayList<>();
			if (i.getCount() > 1) {
				l.add(linea("&7Lote de " + i.getCount() + " unidades"));
			}
			l.addAll(FichaTactil.detalles(this.jugador, i));
			if (!mio) {
				l.add(linea("&fVendedor: &b" + Parcelas.nombre(v.dueno)));
				this.apuntar(clave, i, l, v.precio, j -> Puestos.comprar(j, v));
				return;
			}
			l.add(linea("&fPrecio: &e¤" + Texto.numero(v.precio) + "&f. Cobrarás &e¤" + Texto.numero(v.precio - v.precio * Puestos.COMISION / 100) + "&f."));
			l.add(linea(Puestos.caducada(v) ? "&cEl plazo de venta ha terminado: ya no lo ve nadie más." : "&aEstá a la venta."));
			this.fichas.put(clave, new FichaTactil(i, Toldo.nombre(this.jugador, i), l, "Retirar de la venta", 0, "Tuyo", () -> this.hacer(clave, j -> Puestos.retirar(j, v))));
		}

		/** En Bedrock no se ve el inventario debajo del menú: se elige de una lista. */
		private void mios() {
			String pega = Puestos.pega(this.jugador);
			if (pega != null) {
				this.contestar(pega);
				return;
			}
			List<Formularios.Boton> l = new ArrayList<>();
			for (int n = 0; n < Inventory.INVENTORY_SIZE; n++) {
				ItemStack i = this.jugador.getInventory().getItem(n);
				int hueco = n;
				if (!i.isEmpty()) {
					// Lo que hace cada uno ya lo sabe quien lo lleva: en la tarjeta, su nombre y cuántos hay.
					l.add(new Formularios.Boton("§f" + Toldo.nombre(this.jugador, i) + (i.getCount() > 1 ? " §r×" + i.getCount() : ""), Formularios.imagen(this.jugador, i), () -> Puestos.pedirPrecio(this.jugador, hueco)));
				}
			}
			if (l.isEmpty()) {
				this.contestar("Tu inventario está vacío.");
				return;
			}
			l.add(new Formularios.Boton("Volver", null, () -> this.pasar(Pestana.JUGADORES, this.pagina)));
			Formularios.lista(this.jugador, Texto.de("Vender un objeto"), "§f¿Qué quieres poner a la venta?\n", l, () -> this.stillValid(this.jugador), () -> this.pasar(Pestana.JUGADORES, this.pagina));
		}

		/** Clic en lo propio: en «Vender» se lo queda Candela; en «Jugadores» se le pone precio. */
		@Override
		protected Consumer<ServerPlayer> propio(int hueco) {
			Slot s = this.getSlot(hueco);
			ItemStack i = s.getItem();
			if (i.isEmpty() || this.pestana == Pestana.COMPRAR) {
				return null;
			}
			if (this.pestana == Pestana.VENDER) {
				Pedido p = pedidosDeHoy().stream().flatMap(List::stream).filter(q -> i.is(q.item)).findFirst().orElse(null);
				return p == null ? x -> this.contestar("Hoy no compro ese objeto.") : x -> this.contestar(vender(x, p));
			}
			String pega = Puestos.pega(this.jugador);
			return pega != null ? x -> this.contestar(pega) : x -> this.irse(q -> Puestos.pedirPrecio(q, s.getContainerSlot()));
		}
	}
}
