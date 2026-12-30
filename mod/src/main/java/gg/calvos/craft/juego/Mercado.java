package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.mixin.PlayerListAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;

/**
 * El puesto de Candela en la plaza. Tres pestañas: lo que vende ella, lo que compra ella y lo que ponen a la venta los jugadores.
 * Nada de lo que vende da ventaja en las peleas, y nada se puede comprar y revenderle más caro. El dibujo sale de herramientas/generar_menu_mercado.py.
 */
public final class Mercado {
	/** Lo que Candela paga a cada jugador en un día: sin tope, una granja automática dejaría sin sentido el regalo y los encargos. */
	static final int TOPE = 300;
	/** Desde este precio hay que hacer clic dos veces. */
	private static final int CARO = 200;
	private static final double[] HUECOS = {0, 1, -1};
	private static final double CERCA = 8;
	private static final String TENDERA = "candela";
	private static final Lamina LAMINA = new Lamina("menu_mercado.json", "mercado");

	private enum Pestana {
		COMPRAR("Comprar"), VENDER("Vender"), JUGADORES("Jugadores");

		final String nombre;

		Pestana(String nombre) {
			this.nombre = nombre;
		}
	}

	/** Algo que vende Candela; {@code entregar} dice cómo se da. */
	private record Articulo(int precio, String nota, Function<ServerPlayer, ItemStack> muestra, Consumer<ServerPlayer> entregar) {
	}

	/** Algo que compra Candela, siempre de lote en lote. */
	private record Pedido(Item item, int lote, int paga) {
	}

	/** Cada día toca una madera distinta. */
	private static final List<String> MADERAS = List.of("oak", "cherry", "spruce", "paleoak", "bamboo", "darkoak", "mangrove", "birch", "warped", "acacia", "crimson", "jungle");
	private static final List<String> NOMBRES_MADERA = List.of(
		"roble", "cerezo", "abeto", "roble pálido", "bambú", "roble oscuro", "mangle", "abedul", "madera distorsionada", "acacia", "madera carmesí", "jungla"
	);

	private static final List<Pedido> PEDIDOS = List.of(
		new Pedido(Items.WHEAT, 32, 24), new Pedido(Items.CARROT, 32, 24), new Pedido(Items.POTATO, 32, 24), new Pedido(Items.PUMPKIN, 16, 24),
		new Pedido(Items.MELON, 16, 24), new Pedido(Items.SUGAR_CANE, 32, 20), new Pedido(Items.COCOA_BEANS, 32, 24), new Pedido(Items.EGG, 16, 24),
		new Pedido(Items.COD, 8, 30), new Pedido(Items.SALMON, 8, 36), new Pedido(Items.BEEF, 16, 30), new Pedido(Items.LEATHER, 8, 30),
		new Pedido(Items.HONEY_BOTTLE, 4, 24), new Pedido(Items.STRING, 16, 24), new Pedido(Items.BONE, 16, 24), new Pedido(Items.ENDER_PEARL, 4, 40),
		new Pedido(Items.COAL, 32, 24), new Pedido(Items.COPPER_INGOT, 32, 30), new Pedido(Items.IRON_INGOT, 16, 50), new Pedido(Items.GOLD_INGOT, 8, 40),
		new Pedido(Items.REDSTONE, 32, 24), new Pedido(Items.LAPIS_LAZULI, 32, 30), new Pedido(Items.EMERALD, 4, 30), new Pedido(Items.DIAMOND, 1, 60)
	);

	/** Cómo los dice Candela, en el mismo orden. */
	private static final String[] NOMBRES_PEDIDO = {
		"trigo", "zanahorias", "patatas", "calabazas", "melones", "caña de azúcar", "cacao", "huevos",
		"bacalao", "salmón", "ternera", "cuero", "miel", "hilo", "huesos", "perlas de ender",
		"carbón", "cobre", "hierro", "oro", "redstone", "lapislázuli", "esmeraldas", "diamantes"
	};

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
			"sofa_* 90", "sillon_* 80", "silla_* 60", "taburete_* 40", "lampara_* 60", "aplique_* 50", "cortina_* 50", "television 250",
			"encimera_* 60", "cajonera_* 90", "fregadero_* 90", "placa_* 90", "armario_* 90", "horno 150", "campana_extractora 90", "microondas 100",
			"nevera_blanco 180", "nevera_negro 180", "nevera_acero 180", "freidora 90", "tarro_miel 40", "tarro_mermelada 40", "chimenea 250", "acuario 300"
		},
		{
			"inodoro_blanco 90", "inodoro_negro 90", "banera 180", "ducha 90", "jabon 30", "papel_higienico 30", "espejo_roble 70", "espejo_roble_oscuro 70",
			"bonsai 90", "arbol_topiario 90", "poto 50", "cactus_maceta 50", "yuca 50", "jardinera 60", "cajon_bambu 60", "farol_jardin 60",
			"consola 150", "portatil 150", "reloj_pie 180", "fuente_zen 150", "geoda_amatista 120", "geoda_diamante 150", "geoda_esmeralda 150", "geoda_redstone 120"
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

	private static void objeto(List<Articulo> l, Item item, int cuantos, int precio) {
		l.add(new Articulo(precio, null, j -> new ItemStack(item, cuantos), j -> meter(j, new ItemStack(item, cuantos))));
	}

	/** De otro mod: si algún día se quita, el hueco queda vacío y ya está. */
	private static void mueble(List<Articulo> l, String id, int precio) {
		Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).orElse(null);
		if (item == null) {
			l.add(null);
		} else {
			objeto(l, item, 1, precio);
		}
	}

	private static int madera() {
		return (int) Math.floorMod(Economia.hoy(), MADERAS.size());
	}

	/** Tres filas de ocho, como la primera página. */
	private static List<Articulo> casa(int pagina, int color) {
		List<Articulo> l = new ArrayList<>();
		for (String dato : CASA[pagina - 1]) {
			String[] d = dato.split(" ");
			mueble(l, "casa:" + d[0].replace("*", CASA_COLORES.get(color)), Integer.parseInt(d[1]));
		}
		return l;
	}

	/** Tres filas de ocho: los muebles del día, obra y jardín, y caprichos. */
	private static List<Articulo> articulos() {
		if (deHoy == null || diaDeHoy != Economia.hoy()) {
			List<Articulo> l = new ArrayList<>();
			String m = MADERAS.get(madera());
			mueble(l, "tsa:" + m + "_chair_with_cushion", 60);
			mueble(l, "tsa:" + m + "_table", 60);
			mueble(l, "tsa:" + m + "_sidetable", 80);
			mueble(l, "tsa:" + m + "_cabinet", 90);
			mueble(l, "tsa:" + m + "_dresser", 90);
			mueble(l, "tsa:" + m + "_shelf", 60);
			mueble(l, "tsa:" + m + "_park_bench", 80);
			mueble(l, "tsa:wooden_" + m + "_picnic_table", 90);
			objeto(l, Items.CONCRETE.pick(DyeColor.WHITE), 64, 80);
			objeto(l, Items.QUARTZ_BLOCK, 32, 120);
			objeto(l, Items.GLASS, 64, 60);
			objeto(l, Items.SEA_LANTERN, 16, 100);
			objeto(l, Items.LANTERN, 16, 70);
			objeto(l, Items.GRASS_BLOCK, 64, 60);
			objeto(l, Items.MOSS_BLOCK, 64, 60);
			objeto(l, Items.FLOWERING_AZALEA, 8, 50);
			objeto(l, Items.ENDER_CHEST, 1, 350);
			l.add(new Articulo(150, "Cabeza decorativa con tu aspecto", Mercado::cabeza, j -> meter(j, cabeza(j))));
			mueble(l, "polydecorations:globe", 120);
			mueble(l, "polydecorations:brazier", 90);
			objeto(l, Items.FIREWORK_ROCKET, 16, 60);
			objeto(l, Items.NAME_TAG, 1, 90);
			objeto(l, Items.SADDLE, 1, 200);
			objeto(l, Items.SHULKER_BOX, 1, 1200);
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

	/** Cada día paga el doble por una cosa. */
	private static Pedido estrella() {
		return PEDIDOS.get((int) Math.floorMod(Economia.hoy() * 7, PEDIDOS.size()));
	}

	private static int paga(Pedido p) {
		return p == estrella() ? p.paga * 2 : p.paga;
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
		((PlayerListAccessor) CalvosCraft.servidor().getPlayerList()).calvoscraft$archivo().save(j);
	}

	static boolean lleno(ServerPlayer j) {
		return j.getInventory().getFreeSlot() < 0;
	}

	private static String comprar(ServerPlayer j, Articulo a) {
		int falta = a.precio - Parcelas.cuenta(j.getUUID()).monedas;
		if (falta > 0) {
			return "Te faltan " + falta + " monedas.";
		}
		if (lleno(j)) {
			return "Tu inventario está lleno.";
		}
		Parcelas.pagar(j.getUUID(), a.precio, "Compras en el mercado");
		a.entregar.accept(j);
		asentar(j);
		sonar(j, SoundEvents.VILLAGER_YES, 1.2F);
		return "Compra realizada: -" + a.precio + " monedas.";
	}

	private static String vender(ServerPlayer j, Pedido p) {
		UUID id = j.getUUID();
		int llevas = vendidoHoy(id);
		if (llevas >= TOPE) {
			return "Candela ya no compra más hoy.";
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
		int paga = paga(p);
		Parcelas.cambiar(id, c -> {
			c.monedas += paga;
			Parcelas.anotar("Ventas a Candela", paga);
			c.vendido = llevas + paga;
			c.diaVenta = Economia.hoy();
		});
		Semana.sumar(j, "ventas", paga);
		asentar(j);
		sonar(j, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F);
		return "Venta realizada: +" + paga + " monedas.";
	}

	// ---- Cómo se llega ----

	public static void salir(UUID id) {
		Puestos.olvidar(id);
	}

	/** Clic en Candela. */
	public static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j);
		abrir(j, Pestana.COMPRAR, frase.isEmpty() ? "¿En qué puedo ayudarte?" : frase);
	}

	static void abrirPuestos(ServerPlayer j, String frase) {
		abrir(j, Pestana.JUGADORES, frase);
	}

	private static void abrir(ServerPlayer j, Pestana p, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Seguimiento.paso(j, Seguimiento.MERCADO);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Puesto(id, inventario, j, p), titulo(j, p, 0, frase)), frase);
	}

	/** Al puesto; si ya se está delante, se abre. */
	static void ir(ServerPlayer j) {
		if (Combate.enCombate(j)) {
			return;
		}
		JsonObject m = Boceto.DATOS.getAsJsonObject("mercado");
		if (m == null) {
			abrir(j);
			return;
		}
		JsonObject l = m.getAsJsonObject("llegada");
		double x = l.get("x").getAsDouble(), y = l.get("y").getAsDouble(), z = l.get("z").getAsDouble();
		if (j.level().dimension() == Level.OVERWORLD && j.distanceToSqr(x, y, z) < CERCA * CERCA) {
			abrir(j);
			return;
		}
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		// Cada uno a un hueco libre del mostrador: dos en el mismo punto se ven por dentro.
		double giro = Math.toRadians(l.get("giro").getAsDouble()), lx = Math.cos(giro), lz = Math.sin(giro), lado = 0;
		for (double d : HUECOS) {
			double ox = x + d * lx, oz = z + d * lz;
			lado = d;
			if (nivel.players().stream().noneMatch(o -> o != j && o.distanceToSqr(ox, y, oz) < 0.7)) {
				break;
			}
		}
		double sx = x + lado * lx, sz = z + lado * lz;
		double tx = m.get("x").getAsDouble() - sx, tz = m.get("z").getAsDouble() - sz;
		j.teleportTo(nivel, sx, y, sz, Set.of(), (float) Math.toDegrees(Math.atan2(-tx, tz)), 0, true);
	}

	/** Si ese bloque es del puesto: vale como si se hiciera clic en Candela. */
	static boolean es(BlockPos p) {
		JsonObject m = Boceto.DATOS.getAsJsonObject("mercado");
		if (m == null) {
			return false;
		}
		int dx = p.getX() - Mth.floor(m.get("x").getAsDouble()), dy = p.getY() - m.get("y").getAsInt(), dz = p.getZ() - Mth.floor(m.get("z").getAsDouble());
		return dx >= -2 && dx <= 1 && dy >= 0 && dy <= 4 && Math.abs(dz) <= 3;
	}

	// ---- El menú ----

	private static Component titulo(ServerPlayer j, Pestana p, int pagina, String frase) {
		UUID id = j.getUUID();
		String monedas = String.valueOf(Parcelas.cuenta(id).monedas);
		if (!PaqueteRecursos.tiene(j)) {
			return Texto.de("&2&lMercado &8· &0" + monedas + " monedas");
		}
		int paginas = paginas(id, p);
		var t = Component.empty()
			.append(LAMINA.pieza(LAMINA.datos.get("fondo").getAsString()))
			.append(LAMINA.pieza((p == Pestana.COMPRAR && pagina > 0 ? LAMINA.datos.getAsJsonArray("casa").get(pagina - 1) : LAMINA.datos.getAsJsonArray("pestanas").get(p.ordinal())).getAsString()))
			.append(LAMINA.centrar("mercado_monedas", 8, 156, monedas, 0xFFFFFF))
			.append(LAMINA.escribir("mercado_frase", 7.4, 45, frase, 0xD8F3DF))
			.append(LAMINA.centrar("mercado_pie", 6.6, 88, pie(j, p, pagina, paginas), 0xC3CFEA));
		if (paginas > 1) {
			t.append(LAMINA.pieza(LAMINA.datos.get("flechas").getAsString()));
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

	private static String pie(ServerPlayer j, Pestana p, int pagina, int paginas) {
		return switch (p) {
			case COMPRAR -> "Página " + (pagina + 1) + " de " + paginas;
			case VENDER -> vendidoHoy(j.getUUID()) >= TOPE ? "Candela ya no compra más hoy" : "Ventas de hoy: " + vendidoHoy(j.getUUID()) + " de " + TOPE + " monedas";
			case JUGADORES -> paginas > 1 ? "Página " + (pagina + 1) + " de " + paginas : Economia.veterano(j) && Formularios.usa(j) ? "Pon a la venta lo que quieras" : Economia.veterano(j) ? "Haz clic en un objeto para venderlo" : "Disponible tras " + Economia.HORAS + " horas de juego";
		};
	}

	private static final class Puesto extends Botonera {
		/** Dónde empiezan las tres filas de cosas. */
		private static final int PRIMERO = 18;
		private Pestana pestana;
		private int pagina;
		/** El color de los muebles, y si se está eligiendo. */
		private int color = (int) Math.floorMod(Economia.hoy() * 5, TINTES.size());
		private boolean eligiendo;
		/** Lo caro que ya lleva un clic. */
		private Object armado;

		Puesto(int id, Inventory inventario, ServerPlayer j, Pestana p) {
			super(id, inventario, j);
			this.pestana = p;
			this.colocar();
		}

		@Override
		protected Component titulo(String frase) {
			return Mercado.titulo(this.jugador, this.pestana, this.pagina, frase);
		}

		@Override
		protected void decir(String frase) {
			this.jugador.sendSystemMessage(Chat.vecino("candela", frase));
		}

		private void pasar(Pestana p, int pagina) {
			this.pestana = p;
			this.pagina = pagina;
			this.armado = null;
			this.eligiendo = false;
			this.contestar(switch (p) {
				case COMPRAR -> pagina == 1 ? "Salón y cocina en " + COLORES.get(this.color) + "." : pagina == 2 ? "Baño, jardín y decoración." : "¿En qué puedo ayudarte?";
				case VENDER -> vendidoHoy(this.jugador.getUUID()) >= TOPE ? "Candela ya no compra más hoy." : "Precio doble hoy: " + NOMBRES_PEDIDO[PEDIDOS.indexOf(estrella())] + ".";
				case JUGADORES -> Puestos.hay(this.jugador.getUUID()) ? "Artículos de otros jugadores." : "No hay artículos a la venta.";
			});
		}

		/** Lo caro pide un segundo clic. */
		private void cobrar(Object cual, int precio, Function<ServerPlayer, String> compra) {
			if (precio >= CARO && !cual.equals(this.armado) && Parcelas.cuenta(this.jugador.getUUID()).monedas >= precio) {
				this.armado = cual;
				this.contestar("Confirma con otro clic: " + precio + ".");
				return;
			}
			this.armado = null;
			this.contestar(compra.apply(this.jugador));
		}

		@Override
		protected void rellenar() {
			for (Pestana p : Pestana.values()) {
				Item icono = switch (p) {
					case COMPRAR -> Items.EMERALD;
					case VENDER -> Items.GOLD_INGOT;
					case JUGADORES -> Items.PLAYER_HEAD;
				};
				String nota = switch (p) {
					case COMPRAR -> "&7Muebles, materiales y artículos especiales";
					case VENDER -> "&7Cosechas, minerales y otros recursos";
					case JUGADORES -> "&7Artículos de otros jugadores";
				};
				if (this.tactil && p == this.pestana) {
					continue; // La pestaña en la que ya está no hace falta tocarla.
				}
				this.boton(9 + 3 * p.ordinal(), 3, 1, icono(icono, (p == this.pestana ? "&a&l" : "&f") + p.nombre, nota), x -> this.pasar(p, 0));
			}
			switch (this.pestana) {
				case COMPRAR -> this.escaparate();
				case VENDER -> this.pedidos();
				case JUGADORES -> this.puestos();
			}
			Misiones.Estado suya = Misiones.estado(this.jugador, TENDERA);
			if (this.pestana != Pestana.JUGADORES && suya != Misiones.Estado.NADA) {
				boolean nueva = suya == Misiones.Estado.DISPONIBLE;
				ItemStack libro = icono(nueva ? Items.WRITABLE_BOOK : Items.WRITTEN_BOOK, nueva ? "&6&lCandela necesita ayuda" : "&6&lTu misión con Candela", "&7Haz clic para " + (nueva ? "saber qué pide" : "ver cómo va"));
				libro.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, nueva);
				// En «Comprar», las dos últimas casillas son la flecha.
				int hueco = this.pestana == Pestana.COMPRAR ? 51 : 53;
				this.getContainer().setItem(hueco, libro);
				this.acciones.put(hueco, x -> this.irse(q -> MenuMisiones.abrir(q, TENDERA)));
			}
			if (!this.dibujado) {
				this.getContainer().setItem(49, icono(Items.PAPER, "&f" + pie(this.jugador, this.pestana, this.pagina, paginas(this.jugador.getUUID(), this.pestana))));
			}
			int paginas = paginas(this.jugador.getUUID(), this.pestana);
			if (paginas > 1) {
				this.boton(45, 2, 1, icono(Items.ARROW, "&fAnterior"), x -> this.pasar(this.pestana, Math.floorMod(this.pagina - 1, paginas)));
				this.boton(52, 2, 1, icono(Items.ARROW, "&fSiguiente"), x -> this.pasar(this.pestana, Math.floorMod(this.pagina + 1, paginas)));
			}
		}

		private void poner(int hueco, ItemStack muestra, List<String> notas, Consumer<ServerPlayer> accion) {
			ItemStack i = muestra.copy();
			List<Component> l = new ArrayList<>(i.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
			notas.forEach(n -> l.add(linea(n)));
			i.set(DataComponents.LORE, new ItemLore(l));
			this.getContainer().setItem(hueco, i);
			this.acciones.put(hueco, accion);
		}

		/** El rótulo de cada fila: con el dibujo ya se ve, y pasando por encima se lee. */
		private void fila(int f, Item icono, String nombre) {
			if (this.tactil) {
				return; // Bedrock no admite rótulos entre botones.
			}
			ItemStack i = icono(icono, nombre);
			this.getContainer().setItem(PRIMERO + 9 * f, this.dibujado ? con(i, "nada") : i);
		}

		/** Las 16 pinturas, en vez de los muebles. */
		private void paleta() {
			for (int n = 0; n < TINTES.size(); n++) {
				int c = n;
				ItemStack i = icono(Items.DYE.pick(TINTES.get(n)), (n == this.color ? "&a&l" : "&f") + Character.toUpperCase(COLORES.get(n).charAt(0)) + COLORES.get(n).substring(1), "&7Ver los muebles en este color");
				this.getContainer().setItem(PRIMERO + n / 8 * 9 + 1 + n % 8, i);
				this.acciones.put(PRIMERO + n / 8 * 9 + 1 + n % 8, x -> {
					this.color = c;
					this.pasar(Pestana.COMPRAR, 1);
				});
			}
		}

		/** El bote de pintura del principio de la fila: se ve el color puesto y se cambia con un clic. */
		private void bote(int f) {
			int hueco = PRIMERO + 9 * f;
			this.getContainer().setItem(hueco, icono(Items.DYE.pick(TINTES.get(this.color)), "&fColor: &e" + COLORES.get(this.color), this.tactil ? "&7Elegir otro color" : "&7Haz clic para elegir otro color"));
			this.acciones.put(hueco, x -> {
				this.eligiendo = !this.eligiendo;
				this.contestar(this.eligiendo ? "Elige un color." : "Salón y cocina en " + COLORES.get(this.color) + ".");
			});
		}

		private void escaparate() {
			if (this.pagina == 1) {
				this.bote(0);
				if (!this.tactil) {
					this.bote(1);
				}
				if (this.eligiendo) {
					this.paleta();
					return;
				}
				this.fila(2, Items.BARREL, "&fNeveras y piezas especiales");
			} else if (this.pagina == 2) {
				this.fila(0, Items.WATER_BUCKET, "&fBaño");
				this.fila(1, Items.OAK_SAPLING, "&fPlantas y jardín");
				this.fila(2, Items.CLOCK, "&fDecoración");
			} else {
				this.fila(0, Items.OAK_STAIRS, "&fMuebles de " + NOMBRES_MADERA.get(madera()));
				this.fila(1, Items.BRICKS, "&fConstrucción y jardín");
				this.fila(2, Items.FIREWORK_STAR, "&fArtículos especiales");
			}
			List<Articulo> l = this.pagina == 0 ? articulos() : casa(this.pagina, this.color);
			int tengo = Parcelas.cuenta(this.jugador.getUUID()).monedas;
			for (int n = 0; n < l.size(); n++) {
				Articulo a = l.get(n);
				if (a == null) {
					continue;
				}
				String cual = this.pagina + " " + n + " " + this.color;
				List<String> notas = new ArrayList<>();
				if (a.nota != null) {
					notas.add("&7" + a.nota);
				}
				notas.add((tengo >= a.precio ? "&e" : "&c") + a.precio + " monedas");
				this.poner(PRIMERO + n / 8 * 9 + 1 + n % 8, a.muestra.apply(this.jugador), notas, x -> this.cobrar(cual, a.precio, j -> comprar(j, a)));
			}
		}

		private void pedidos() {
			this.fila(0, Items.WHEAT, "&fCultivos");
			this.fila(1, Items.FISHING_ROD, "&fGranja, pesca y aventura");
			this.fila(2, Items.IRON_PICKAXE, "&fMinerales");
			for (int n = 0; n < PEDIDOS.size(); n++) {
				Pedido p = PEDIDOS.get(n);
				int tiene = cuantos(this.jugador, p.item);
				ItemStack i = new ItemStack(p.item, p.lote);
				i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, tiene >= p.lote);
				List<String> notas = new ArrayList<>();
				notas.add((this.tactil ? "&e" : "&fLote de " + p.lote + ": &e") + paga(p) + " monedas");
				if (p == estrella()) {
					notas.add("&6&lPrecio doble hoy");
				}
				notas.add("&7Tienes " + tiene);
				this.poner(PRIMERO + n / 8 * 9 + 1 + n % 8, i, notas, x -> this.contestar(vender(x, p)));
			}
		}

		private void puestos() {
			UUID yo = this.jugador.getUUID();
			int paginas = Puestos.paginas(yo);
			this.pagina = Math.min(this.pagina, paginas - 1);
			int hueco = PRIMERO;
			if (this.tactil) {
				this.boton(17, 1, 1, icono(Items.CHEST, "&a&lVender un objeto mío", "&7Elígelo de tu inventario"), x -> this.mios());
			}
			for (Puestos.Venta v : Puestos.pagina(yo, this.pagina)) {
				boolean mio = v.dueno.equals(yo);
				List<String> notas = mio && this.tactil ? List.of((Puestos.caducada(v) ? "&cPlazo terminado" : "&aTuyo, a " + v.precio) + " &7· Toca para retirarlo") : mio
					? List.of("&e" + v.precio + " monedas", Puestos.caducada(v) ? "&cPlazo terminado. &7Haz clic para recuperarlo" : "&aArtículo tuyo. &7Haz clic para retirarlo")
					: List.of("&e" + v.precio + " monedas", "&7Vendedor: &f" + Parcelas.nombre(v.dueno));
				this.poner(hueco++, Puestos.objeto(v), notas, mio ? x -> this.contestar(Puestos.retirar(x, v)) : x -> this.cobrar(v, v.precio, j -> Puestos.comprar(j, v)));
			}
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
					l.add(Formularios.boton(this.jugador, i, null, () -> Puestos.pedirPrecio(this.jugador, hueco)));
				}
			}
			if (l.isEmpty()) {
				this.contestar("No llevas nada en el inventario.");
				return;
			}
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
				Pedido p = PEDIDOS.stream().filter(q -> i.is(q.item)).findFirst().orElse(null);
				return p == null ? x -> this.contestar("Ese objeto no se puede vender aquí.") : x -> this.contestar(vender(x, p));
			}
			String pega = Puestos.pega(this.jugador);
			return pega != null ? x -> this.contestar(pega) : x -> this.irse(q -> Puestos.pedirPrecio(q, s.getContainerSlot()));
		}
	}
}
