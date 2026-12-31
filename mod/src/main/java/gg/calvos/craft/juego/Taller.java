package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.texto;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gg.calvos.craft.CalvosCraft;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** El taller de Casilda: reparar, recuperar lo de {@link Armas} y {@link Feria}, canjear vales y la vitrina del día. Son ventanas; sus órdenes solo funcionan en la ciudad. */
public final class Taller {
	static final String TITULO = "Taller", ARMAS = "Mis armas", FERIA = "Instrumentos y complementos", VITRINA = "Vitrina del día";
	/** Lo que cuesta dejar como nuevo algo a punto de romperse; si está menos gastado, la parte que toque. */
	private static final Map<String, Integer> ARREGLO = Map.of("wooden", 20, "stone", 20, "leather", 20, "golden", 30, "copper", 30, "chainmail", 40, "iron", 40, "diamond", 150, "netherite", 300);
	private static final Map<Item, Integer> ARREGLO_ESPECIAL = Map.of(Items.ELYTRA, 300, Items.MACE, 250, Items.TRIDENT, 200, Items.BOW, 80, Items.CROSSBOW, 80, Items.SHIELD, 40);
	private static final int ARREGLO_COMUN = 40, MINIMO = 5;
	/** Cuándo puede recuperar otra vez cada objeto de feria quien ya lo ha hecho, y cada cuánto. */
	private static final Map<String, Integer> RECUPERADOS = new HashMap<>();
	private static final int ENTRE_RECUPERAR = 60 * 60 * 20;

	/** Lo que puede salir en la vitrina. */
	private record Pieza(String nombre, Item item, int precio, Map<ResourceKey<Enchantment>, Integer> encantos) {
	}

	private static final int EXPUESTAS = 3;
	private static final List<Pieza> PIEZAS = List.of(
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

	private static final Map<ResourceKey<Enchantment>, String> ENCANTOS = Map.ofEntries(
		Map.entry(Enchantments.SHARPNESS, "Filo"), Map.entry(Enchantments.UNBREAKING, "Irrompibilidad"), Map.entry(Enchantments.LOOTING, "Botín"), Map.entry(Enchantments.EFFICIENCY, "Eficiencia"),
		Map.entry(Enchantments.FORTUNE, "Fortuna"), Map.entry(Enchantments.SILK_TOUCH, "Toque de seda"), Map.entry(Enchantments.POWER, "Poder"), Map.entry(Enchantments.QUICK_CHARGE, "Carga rápida"),
		Map.entry(Enchantments.PIERCING, "Perforación"), Map.entry(Enchantments.LUCK_OF_THE_SEA, "Suerte marina"), Map.entry(Enchantments.LURE, "Atracción"), Map.entry(Enchantments.RESPIRATION, "Respiración"),
		Map.entry(Enchantments.AQUA_AFFINITY, "Afinidad acuática"), Map.entry(Enchantments.PROTECTION, "Protección"), Map.entry(Enchantments.FEATHER_FALLING, "Caída de pluma"), Map.entry(Enchantments.DEPTH_STRIDER, "Agilidad acuática"));

	private Taller() {
	}

	// --- Las órdenes --------------------------------------------------------------------------------------------

	public static void registrar() {
		CommandRegistrationCallback.EVENT.register((d, acceso, entorno) -> d.register(
			literal("taller").executes(c -> con(c, Taller::abrir))
				.then(literal("bazar").executes(c -> con(c, Bazar::abrir)))
				.then(orden("comprar", Taller::preguntarCompra))
				.then(orden("comprado", (j, k) -> {
					String dice = Bazar.comprar(j, k);
					ficha(j, k, (Bazar.suyo(j.getUUID(), k) ? "&a" : "&c") + dice);
				}))
				.then(literal("reparar").executes(c -> con(c, Taller::reparar)))
				.then(literal("quitar").executes(c -> con(c, Taller::quitar)))
				.then(literal("armas").executes(c -> con(c, Taller::armas)))
				.then(literal("feria").executes(c -> con(c, Taller::feria)))
				.then(literal("vitrina").executes(c -> con(c, Taller::vitrina)).then(argument("pieza", IntegerArgumentType.integer(1, EXPUESTAS)).executes(c -> con(c, j -> comprar(j, IntegerArgumentType.getInteger(c, "pieza"))))))
				.then(orden("ver", Taller::ensenar))
				.then(orden("objeto", Taller::ensenar))
				.then(orden("recuperar", (j, k) -> {
					if (Armas.de(k) != null) {
						arma(j, Armas.de(k), "&f" + recuperar(j, Armas.de(k)));
					} else {
						recuperar(j, Feria.de(k));
					}
				}))
				.then(orden("espalda", (j, k) -> espalda(j, Feria.de(k))))
				.then(literal("aspectos").executes(c -> con(c, Taller::aspectos)))
				.then(literal("aspecto").then(argument("cual", StringArgumentType.word()).executes(c -> con(c, j -> aspecto(j, cual(c), null)))
					.then(literal("comprar").executes(c -> con(c, j -> preguntarAspecto(j, cual(c)))))
					.then(literal("comprado").executes(c -> con(c, j -> hacerAspecto(j, cual(c), Aspectos::comprar))))
					.then(literal("cambiar").executes(c -> con(c, j -> hacerAspecto(j, cual(c), Aspectos::cambiar))))))
				.then(orden("canjear", Taller::preguntar))
				.then(orden("canjeado", Taller::canjear))
		));
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> orden(String nombre, BiConsumer<ServerPlayer, String> hacer) {
		return literal(nombre).then(argument("cual", StringArgumentType.word()).executes(c -> con(c, j -> {
			String k = StringArgumentType.getString(c, "cual");
			if (Armas.de(k) != null || Feria.de(k) != null) {
				hacer.accept(j, k);
			}
		})));
	}

	private static String cual(CommandContext<CommandSourceStack> c) {
		return StringArgumentType.getString(c, "cual");
	}

	private static int con(CommandContext<CommandSourceStack> c, Consumer<ServerPlayer> hacer) throws CommandSyntaxException {
		ServerPlayer j = c.getSource().getPlayerOrException();
		if (!Sesion.iniciada(j) || Obra.impideVender(j) || Juegos.juega(j)) {
			return 0;
		}
		if (!Proteccion.ciudad(j)) {
			j.sendSystemMessage(Texto.aviso("&cEl taller de Casilda está en la ciudad. ").append(Texto.boton("&e[Ir a la ciudad]", "/ciudad", "&7Espera cinco segundos sin moverte")));
			return 0;
		}
		hacer.accept(j);
		return 1;
	}

	// --- Piezas de las ventanas -----------------------------------------------------------------------------------

	private static Parcelas.Cuenta cuenta(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID());
	}

	static String vales(int n) {
		return n + (n == 1 ? " vale" : " vales");
	}

	private static void mostrar(ServerPlayer j, String titulo, List<DialogBody> cuerpo, List<ActionButton> botones, String vuelve, int columnas) {
		Ventanas.abrir(j, "&6&l" + titulo, true, DialogAction.CLOSE, cuerpo, List.of(), botones, vuelve == null ? boton("Cerrar", null, 120, null) : boton("Volver", null, 120, orden(vuelve)), columnas);
	}

	private static net.minecraft.server.dialog.action.Action orden(String comando) {
		return Ventanas.orden(comando);
	}

	private static void sonar(ServerPlayer j, SoundEvent s, float tono) {
		j.level().playSound(null, j.blockPosition(), s, SoundSource.PLAYERS, 0.6F, tono);
	}

	/** Con lo que ha pasado, encima de la misma ventana. */
	private static List<DialogBody> cuerpo(String aviso, DialogBody... resto) {
		List<DialogBody> l = new ArrayList<>();
		if (aviso != null) {
			l.add(texto(aviso));
		}
		l.addAll(List.of(resto));
		return l;
	}

	// --- La principal y las reparaciones --------------------------------------------------------------------------

	static void abrir(ServerPlayer j) {
		abrir(j, null);
	}

	private static void abrir(ServerPlayer j, String aviso) {
		ItemStack i = j.getMainHandItem();
		int cuesta = arreglo(i);
		Parcelas.Cuenta c = cuenta(j);
		List<DialogBody> cuerpo = cuerpo(aviso);
		if (i.isDamageableItem()) {
			cuerpo.add(Ventanas.barra(i.getMaxDamage() - i.getDamageValue(), i.getMaxDamage(), "&fDurabilidad del objeto que tienes en la mano: &e" + Texto.numero(i.getMaxDamage() - i.getDamageValue()) + " de " + Texto.numero(i.getMaxDamage()) + "&f."));
		} else {
			cuerpo.add(texto("&fSostén en la mano el arma, la herramienta o la pieza de armadura que quieras reparar."));
		}
		List<ActionButton> l = new ArrayList<>();
		if (cuesta > 0) {
			l.add(Ventanas.principal(boton("anvil", c.arreglos > 0 ? "&fReparar gratis" : "&fReparar por ¤" + cuesta, c.arreglos > 0 ? "&7Te quedan " + c.arreglos : "&7Quedará como nueva", 160, orden("/taller reparar"))));
		}
		if (Armas.de(Armas.puesto(i)) != null && Armas.dueno(i) == null) {
			l.add(boton("grindstone", "&fQuitar el aspecto", "&7Es gratis", 160, orden("/taller quitar")));
		}
		l.add(boton("calvoscraft:arma/cometa", "&fAspectos", "&7Otro diseño para tu escudo y tus armas", 160, orden("/taller aspectos")));
		l.add(boton("calvoscraft:arma/medianoche", "&fArmas exclusivas", "&7Tienes " + c.armas.size() + " de " + Armas.TODAS.size(), 160, orden("/arsenal")));
		l.add(boton("calvoscraft:arma/trompeta", "&fInstrumentos y complementos", "&7Tienes " + c.feria.size() + " de " + Feria.TODOS.size(), 160, orden(MenuEscaparate.cabe(j) ? "/taller objeto trompeta" : "/taller feria")));
		l.add(boton("diamond_sword", "&fVitrina del día", "&7Piezas encantadas que cambian cada día", 160, orden("/taller vitrina")));
		l.add(boton("iron_sword", "&fArmería", "&7Armas, armaduras y kits", 160, orden("/armeria")));
		mostrar(j, TITULO, cuerpo, l, null, 2);
	}

	/** Lo que cuesta repararlo ahora, o 0 si no hace falta o no se puede. */
	private static int arreglo(ItemStack i) {
		if (!i.isDamageableItem() || !i.isDamaged()) {
			return 0;
		}
		return Math.max(MINIMO, (int) Math.ceil(entero(i.getItem()) * (double) i.getDamageValue() / i.getMaxDamage()));
	}

	/** Lo que cuesta repararlo a punto de romperse. */
	private static int entero(Item i) {
		String n = BuiltInRegistries.ITEM.getKey(i).getPath();
		return ARREGLO_ESPECIAL.getOrDefault(i, ARREGLO.entrySet().stream().filter(e -> n.startsWith(e.getKey())).map(Map.Entry::getValue).findFirst().orElse(ARREGLO_COMUN));
	}

	/** Le entrega otra, si aun así le falta: un tridente que cae al vacío, por ejemplo. La anterior deja de valer. @return lo que se le contesta */
	static String recuperar(ServerPlayer j, Armas.Arma a) {
		if (!Armas.tiene(j.getUUID(), a) || Armas.laTiene(j, a)) {
			return "Está en tu inventario o en tu baúl.";
		}
		Armas.entregar(j, a);
		Mercado.asentar(j);
		sonar(j, SoundEvents.ITEM_PICKUP, 1);
		return "Arma recuperada.";
	}

	private static void reparar(ServerPlayer j) {
		ItemStack i = j.getMainHandItem();
		int cuesta = arreglo(i);
		if (cuesta == 0) {
			abrir(j);
			return;
		}
		boolean gratis = cuenta(j).arreglos > 0;
		if (gratis) {
			Parcelas.cambiar(j.getUUID(), c -> c.arreglos--);
		} else if (!Parcelas.pagar(j.getUUID(), cuesta, "Reparaciones del taller")) {
			abrir(j, "&cTe faltan ¤" + (cuesta - cuenta(j).monedas) + " para la reparación.");
			return;
		}
		i.setDamageValue(0);
		Mercado.asentar(j);
		sonar(j, SoundEvents.ANVIL_USE, 1.1F);
		abrir(j, "&aReparación terminada." + (gratis ? "" : " &fHas pagado &e¤" + cuesta + "&f."));
	}

	// --- Las armas ------------------------------------------------------------------------------------------------

	private static void armas(ServerPlayer j) {
		List<ActionButton> l = new ArrayList<>();
		for (Armas.Arma a : Armas.TODAS) {
			boolean suya = Armas.tiene(j.getUUID(), a);
			l.add(boton(a.modelo(), (suya ? a.rareza().color : "&7") + a.nombre(), (suya ? "&aConseguida" : "&7Sin conseguir") + " &7· " + a.tipo().nombre, 160, orden("/taller ver " + a.clave())));
		}
		mostrar(j, ARMAS, List.of(texto("&fTienes &e" + cuenta(j).armas.size() + " de " + Armas.TODAS.size() + "&f. Se entregan listas para usar y no las pierdes al morir.")), l, "/arsenal", 3);
	}

	private static String consigue(ServerPlayer j, Armas.Arma a) {
		if (a.como() == null) {
			return "&7Se compra aquí o sale en la cápsula de armas de la Calvomática.";
		}
		return "&7" + a.como() + " " + progreso(j, a) + ".";
	}

	private static void arma(ServerPlayer j, Armas.Arma a, String aviso) {
		if (a == null) {
			return;
		}
		boolean suya = Armas.tiene(j.getUUID(), a);
		List<ActionButton> l = new ArrayList<>();
		String como;
		if (!suya) {
			como = consigue(j, a);
			if (a.como() == null) {
				l.add(compra(j, a.clave()));
				l.add(canje(j, a.clave(), a.canje()));
				l.add(boton("calvoscraft:premio_tirada", "&fCápsula de armas", "&7En la Calvomática", 220, orden("/calvomatica armas")));
			}
		} else if (Armas.laTiene(j, a)) {
			como = "&aEstá en tu inventario o en tu baúl.";
		} else {
			como = "&7Recibirás otra sin encantamientos. La anterior dejará de servir.";
			l.add(Ventanas.principal(boton("chest", "&fRecuperarla", "&7Es gratis", 220, orden("/taller recuperar " + a.clave()))));
		}
		mostrar(j, TITULO + " · " + a.nombre(), cuerpo(aviso, Ventanas.ficha(Armas.muestra(a), a.rareza().color + "&l" + a.nombre() + "\n" + a.rareza().color + a.rareza().nivel + "\n&f" + a.tipo().cifras() + (a.tipo().diamante() ? " · De diamante" : "")), texto("&f" + a.que() + "\n&7La habilidad solo afecta a las criaturas.\n" + como)), l, "/taller armas", 1);
	}

	/** Cuánto le falta para ganar un arma que no se vende. */
	static String progreso(ServerPlayer j, Armas.Arma a) {
		int hacen = a.clave().equals("rey") ? Armas.REYES : Armas.TEJEDORAS;
		return "Llevas " + Math.min(hacen, cuenta(j).victorias.getOrDefault(a.clave(), 0)) + " de " + hacen;
	}

	private static void quitar(ServerPlayer j) {
		Armas.quitar(j.getMainHandItem());
		sonar(j, SoundEvents.GRINDSTONE_USE, 1.1F);
		abrir(j);
	}

	// --- Los aspectos, en ventanas ---------------------------------------------------------------------------------

	/** El mostrador de Fausto. @param tipo los aspectos de esas armas, o null */
	static void arsenal(ServerPlayer j, Armas.Tipo tipo) {
		if (tipo != null) {
			aspectos(j, tipo);
			return;
		}
		mostrar(j, Arsenal.TITULO, List.of(texto("&fPara cambiar el aspecto de un arma, sostenla en la mano al hablar con Fausto. Tienes &e¤" + Texto.numero(cuenta(j).monedas) + "&f.")), List.of(
			boton("calvoscraft:arma/medianoche", "&fArmas especiales", "&7Tienes " + cuenta(j).armas.size() + " de " + Armas.TODAS.size(), 220, orden("/taller armas")),
			boton("calvoscraft:arma/cometa", "&fAspectos", "&7Tienes " + cuenta(j).aspectos.size() + " de " + Aspectos.TODOS.size(), 220, orden("/taller aspectos"))), null, 1);
	}

	static void aspectos(ServerPlayer j) {
		if (MenuEscaparate.cabe(j)) {
			Arsenal.abrir(j, Aspectos.TODOS.getFirst().clave(), "Elige el que más te guste.");
		} else {
			aspectos(j, null);
		}
	}

	private static void aspectos(ServerPlayer j, Armas.Tipo tipo) {
		List<ActionButton> l = new ArrayList<>();
		for (Aspectos.Aspecto a : Aspectos.TODOS) {
			if (tipo != null && a.tipo() != tipo) {
				continue;
			}
			l.add(boton(a.modelo(), (Aspectos.tiene(j, a) ? "&a" : "&f") + a.nombre(), "&7" + a.tipo().nombre + " · " + (Aspectos.tiene(j, a) ? "Tuyo" : "¤" + Texto.numero(a.precio())), 160, orden("/taller aspecto " + a.clave())));
		}
		mostrar(j, Aspectos.TITULO, List.of(texto("&fOtro diseño para tu escudo y tus armas. Cómpralo una vez y ponlo gratis en las armas que quieras.")), l, "/arsenal", 3);
	}

	private static void aspecto(ServerPlayer j, String clave, String aviso) {
		Aspectos.Aspecto a = Aspectos.de(clave);
		if (a == null) {
			return;
		}
		List<ActionButton> l = new ArrayList<>();
		int tiene = cuenta(j).monedas;
		if (Aspectos.tiene(j, a)) {
			boolean puede = Aspectos.puede(j, a);
			l.add(boton("anvil", (puede ? "&f" : "&7") + Aspectos.queHace(j, a), null, 220, puede ? orden("/taller aspecto " + clave + " cambiar") : null));
		} else {
			l.add(boton("gold_ingot", (tiene < a.precio() ? "&7" : "&f") + "Comprar por ¤" + Texto.numero(a.precio()), "&7Tienes ¤" + Texto.numero(tiene), 220, tiene < a.precio() ? null : orden("/taller aspecto " + clave + " comprar")));
		}
		String solo = Formularios.usa(j) && !a.enBedrock() ? "\n&7En Minecraft Bedrock verás el de siempre. Los jugadores de Java sí verán este." : "";
		mostrar(j, TITULO + " · " + a.nombre(), cuerpo(aviso, Ventanas.ficha(Aspectos.muestra(a), "&f&l" + a.nombre() + "\n&7" + a.tipo().nombre), texto("&f" + a.que() + " Solo cambia el aspecto." + solo)), l, "/taller aspectos", 1);
	}

	private static void preguntarAspecto(ServerPlayer j, String clave) {
		Aspectos.Aspecto a = Aspectos.de(clave);
		if (a == null || Aspectos.tiene(j, a) || cuenta(j).monedas < a.precio()) {
			aspecto(j, clave, null);
			return;
		}
		mostrar(j, "¿Confirmas la compra?", List.of(texto("&fVas a comprar &e" + a.nombre() + " &fpor &e¤" + Texto.numero(a.precio()) + "&f. Te quedarán ¤" + Texto.numero(cuenta(j).monedas - a.precio()) + ".")),
			List.of(Ventanas.principal(boton("gold_ingot", "&fComprar", null, 220, orden("/taller aspecto " + clave + " comprado")))), "/taller aspecto " + clave, 1);
	}

	private static void hacerAspecto(ServerPlayer j, String clave, java.util.function.BiFunction<ServerPlayer, Aspectos.Aspecto, String> hacer) {
		Aspectos.Aspecto a = Aspectos.de(clave);
		if (a != null) {
			aspecto(j, clave, "&f" + hacer.apply(j, a));
		}
	}

	// --- Lo de la feria --------------------------------------------------------------------------------------------

	private static void feria(ServerPlayer j) {
		List<ActionButton> l = new ArrayList<>();
		for (Feria.Clase k : Feria.Clase.values()) {
			String tema = switch (k) {
				case INSTRUMENTO -> "Instrumentos";
				case JUGUETE -> "Objetos";
				case ESPALDA -> "Para la espalda";
			};
			l.addAll(Ventanas.grupo(tema, Feria.TODOS.stream().filter(o -> o.clase() == k).map(o -> {
				boolean suyo = Feria.tiene(j.getUUID(), o);
				return boton(o.modelo(), (suyo ? o.rareza().color : "&7") + o.nombre(), suyo ? "&aConseguido" : "&7Sin conseguir", 160, orden("/taller objeto " + o.clave()));
			}).toList()));
		}
		mostrar(j, FERIA, List.of(texto("&fTienes &e" + cuenta(j).feria.size() + " de " + Feria.TODOS.size() + "&f. No los pierdes al morir.")), l, "/taller", 3);
	}

	static void objeto(ServerPlayer j, Feria.Objeto o, String aviso) {
		if (o == null) {
			return;
		}
		List<ActionButton> l = new ArrayList<>();
		String como = "";
		if (!Feria.tiene(j.getUUID(), o)) {
			como = "&7" + (o.como() == null ? "Se compra aquí o sale en la cápsula de feria de la Calvomática." : o.como());
			if (o.como() == null) {
				l.add(compra(j, o.clave()));
				l.add(canje(j, o.clave(), o.rareza().canje()));
				l.add(boton("calvoscraft:premio_tirada", "&fCápsula de feria", "&7En la Calvomática", 220, orden("/calvomatica feria")));
			}
		} else {
			if (o.clase() != Feria.Clase.ESPALDA) {
				boolean lo = loTiene(j, o);
				como = lo ? "&7Está en tu inventario o en tu baúl." : "&7No está ni en tu inventario ni en tu baúl.";
				if (!lo) {
					l.add(Ventanas.principal(boton("chest", "&fRecuperarlo", "&7Es gratis", 220, orden("/taller recuperar " + o.clave()))));
				}
			}
			if (o.espalda()) {
				boolean puesto = o.clave().equals(cuenta(j).espalda);
				como += (como.isEmpty() ? "" : "\n") + (puesto ? "&aLo llevas a la espalda." : "&7Lo verán los demás jugadores.");
				l.add(boton("leather_chestplate", puesto ? "&fQuitármelo de la espalda" : "&fLlevarlo a la espalda", null, 220, orden("/taller espalda " + o.clave())));
			}
		}
		if (o.clase() == Feria.Clase.INSTRUMENTO) {
			l.addAll(Instrumentos.botones(j, o));
		}
		boolean enSuTienda = o.clase() == Feria.Clase.INSTRUMENTO && Prueba.dentro(j);
		mostrar(j, (enSuTienda ? Instrumentos.TITULO : TITULO) + " · " + o.nombre(), cuerpo(aviso, Ventanas.ficha(Feria.objeto(o), o.rareza().color + "&l" + o.nombre() + "\n" + o.rareza().color + o.rareza().nivel), texto("&f" + o.que()), texto(como)), l, enSuTienda ? "/" + Instrumentos.CLAVE : "/taller feria", 1);
	}

	static boolean loTiene(ServerPlayer j, Feria.Objeto o) {
		Predicate<ItemStack> es = Feria.es(o);
		return Obra.lleva(j).values().stream().anyMatch(es) || Baul.hay(j, es);
	}

	private static void recuperar(ServerPlayer j, Feria.Objeto o) {
		if (o == null || o.clase() == Feria.Clase.ESPALDA || !Feria.tiene(j.getUUID(), o) || loTiene(j, o)) {
			objeto(j, o, null);
			return;
		}
		objeto(j, o, "&f" + devolver(j, o));
	}

	/** Le da otra vez uno que ha perdido. */
	static String devolver(ServerPlayer j, Feria.Objeto o) {
		if (!Feria.tiene(j.getUUID(), o) || loTiene(j, o)) {
			return "Está en tu inventario o en tu baúl.";
		}
		String cual = j.getUUID() + o.clave();
		int ahora = CalvosCraft.servidor().getTickCount(), falta = RECUPERADOS.getOrDefault(cual, ahora) - ahora;
		if (falta > 0) {
			int minutos = Math.ceilDiv(falta, 1200);
			return "Lo has recuperado hace poco. Podrás volver a hacerlo en " + minutos + (minutos == 1 ? " minuto." : " minutos.");
		}
		RECUPERADOS.values().removeIf(t -> t <= ahora);
		RECUPERADOS.put(cual, ahora + ENTRE_RECUPERAR);
		Baul.entregar(j, Feria.objeto(o));
		Mercado.asentar(j);
		sonar(j, SoundEvents.ITEM_PICKUP, 1);
		return "Recuperado.";
	}

	private static void espalda(ServerPlayer j, Feria.Objeto o) {
		aLaEspalda(j, o);
		objeto(j, o, null);
	}

	/** Se lo pone, o se lo quita si ya lo llevaba. */
	static void aLaEspalda(ServerPlayer j, Feria.Objeto o) {
		if (o != null && o.espalda() && Feria.tiene(j.getUUID(), o)) {
			Parcelas.cambiar(j.getUUID(), c -> c.espalda = o.clave().equals(c.espalda) ? null : o.clave());
			sonar(j, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1);
		}
	}

	// --- Los vales --------------------------------------------------------------------------------------------------

	private static ActionButton canje(ServerPlayer j, String clave, int cuesta) {
		int tiene = cuenta(j).vales;
		return tiene < cuesta ? boton("paper", "&7Canjear por " + vales(cuesta), "&7Tienes " + vales(tiene) + ". Los dan los premios repetidos de la Calvomática.", 220, null)
			: Ventanas.principal(boton("paper", "&fCanjear por " + vales(cuesta), "&7Tienes " + vales(tiene), 220, orden("/taller canjear " + clave)));
	}

	/** Lo que cuesta en vales, lo tenga o no. */
	static int enVales(String clave) {
		Armas.Arma a = Armas.de(clave);
		return a != null ? a.canje() : Feria.de(clave).rareza().canje();
	}

	/** Cobra los vales y lo entrega. @return lo que se le contesta */
	static String conVales(ServerPlayer j, String clave) {
		int cuesta = cuesta(j, clave);
		if (cuesta == 0 || cuenta(j).vales < cuesta) {
			return cuesta == 0 ? "Ya es tuyo." : "Te faltan " + vales(cuesta - cuenta(j).vales) + ".";
		}
		Parcelas.cambiar(j.getUUID(), c -> c.vales -= cuesta);
		Bazar.entregar(j, clave);
		return "Canje realizado.";
	}

	/** Con monedas, en las ventanas de quien no ve el escaparate. */
	private static ActionButton compra(ServerPlayer j, String clave) {
		int precio = Bazar.precio(clave), tiene = cuenta(j).monedas;
		return tiene < precio ? boton("gold_ingot", "&7Comprar por ¤" + Texto.numero(precio), "&7Tienes ¤" + Texto.numero(tiene), 220, null)
			: Ventanas.principal(boton("gold_ingot", "&fComprar por ¤" + Texto.numero(precio), "&7Tienes ¤" + Texto.numero(tiene), 220, orden("/taller comprar " + clave)));
	}

	private static void preguntarCompra(ServerPlayer j, String clave) {
		int precio = Bazar.precio(clave);
		if (precio == 0 || Bazar.suyo(j.getUUID(), clave) || cuenta(j).monedas < precio) {
			ficha(j, clave, null);
			return;
		}
		Armas.Arma a = Armas.de(clave);
		mostrar(j, "¿Confirmas la compra?", List.of(texto("&fVas a comprar &e" + (a != null ? a.nombre() : Feria.de(clave).nombre()) + " &fpor &e¤" + Texto.numero(precio) + "&f. Te quedarán ¤" + Texto.numero(cuenta(j).monedas - precio) + ".")),
			List.of(Ventanas.principal(boton("gold_ingot", "&fComprar", null, 220, orden("/taller comprado " + clave)))), (a != null ? "/taller ver " : "/taller objeto ") + clave, 1);
	}

	/** Un artículo del bazar o de la sastrería: en grande, si se puede. */
	private static void ensenar(ServerPlayer j, String clave) {
		if (MenuEscaparate.cabe(j)) {
			Bazar.abrir(j, clave, "Aquí lo tienes.");
		} else {
			ficha(j, clave, null);
		}
	}

	/** El bazar de Gus, en ventanas. */
	static void bazar(ServerPlayer j) {
		mostrar(j, "Bazar", List.of(texto("&fJuguetes, objetos raros y complementos. Tienes &e¤" + Texto.numero(cuenta(j).monedas) + " &fy &e" + vales(cuenta(j).vales) + "&f.")), List.of(
			boton("calvoscraft:arma/lampara", "&fObjetos y complementos", "&7Tienes " + cuenta(j).feria.size() + " de " + Feria.TODOS.size(), 220, orden("/taller feria"))), null, 1);
	}

	/** Lo que cuesta en vales, o 0 si no se canjea o ya es suyo. */
	private static int cuesta(ServerPlayer j, String clave) {
		Armas.Arma a = Armas.de(clave);
		Feria.Objeto o = Feria.de(clave);
		return a != null ? a.como() != null || Armas.tiene(j.getUUID(), a) ? 0 : a.canje() : o.como() != null || Feria.tiene(j.getUUID(), o) ? 0 : o.rareza().canje();
	}

	private static void ficha(ServerPlayer j, String clave, String aviso) {
		if (Armas.de(clave) != null) {
			arma(j, Armas.de(clave), aviso);
		} else {
			objeto(j, Feria.de(clave), aviso);
		}
	}

	private static void preguntar(ServerPlayer j, String clave) {
		int cuesta = cuesta(j, clave);
		if (cuesta == 0 || cuenta(j).vales < cuesta) {
			ficha(j, clave, null);
			return;
		}
		Armas.Arma a = Armas.de(clave);
		mostrar(j, "¿Canjear tus vales?", List.of(texto("&f¿Canjear &e" + vales(cuesta) + " &fpor &e" + (a != null ? a.nombre() : Feria.de(clave).nombre()) + "&f? Te quedarán " + (cuenta(j).vales - cuesta) + ".")),
			List.of(Ventanas.principal(boton("paper", "&fCanjear", null, 220, orden("/taller canjeado " + clave)))), (a != null ? "/taller ver " : "/taller objeto ") + clave, 1);
	}

	private static void canjear(ServerPlayer j, String clave) {
		int cuesta = cuesta(j, clave);
		if (cuesta == 0 || cuenta(j).vales < cuesta) {
			ficha(j, clave, null);
			return;
		}
		ficha(j, clave, "&a" + conVales(j, clave));
	}

	// --- La vitrina ---------------------------------------------------------------------------------------------------

	private static long hoy() {
		return LocalDate.now(Economia.ZONA).toEpochDay();
	}

	/** Las mismas para todos y distintas de un día para otro. */
	private static List<Pieza> expuestas() {
		List<Pieza> l = new ArrayList<>(PIEZAS);
		// Se barajan por tandas: ninguna se repite hasta que han salido casi todas.
		int tandas = PIEZAS.size() / EXPUESTAS;
		long dia = hoy();
		java.util.Collections.shuffle(l, new Random(dia / tandas * 7919L));
		int desde = (int) (dia % tandas) * EXPUESTAS;
		return l.subList(desde, desde + EXPUESTAS);
	}

	private static ItemStack hacer(Pieza p) {
		ItemStack i = new ItemStack(p.item);
		HolderLookup.RegistryLookup<Enchantment> todos = CalvosCraft.servidor().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		p.encantos.forEach((k, n) -> i.enchant(todos.getOrThrow(k), n));
		return i;
	}

	private static String encantos(Pieza p) {
		return String.join(", ", p.encantos.entrySet().stream().map(e -> ENCANTOS.get(e.getKey()) + (e.getValue() == 1 ? "" : " " + "I".repeat(e.getValue()))).sorted().toList());
	}

	private static void vitrina(ServerPlayer j) {
		vitrina(j, null);
	}

	private static void vitrina(ServerPlayer j, String aviso) {
		boolean ya = cuenta(j).vitrina == hoy();
		List<ActionButton> l = new ArrayList<>();
		int n = 0;
		for (Pieza p : expuestas()) {
			n++;
			l.add(boton(BuiltInRegistries.ITEM.getKey(p.item).getPath(), (ya ? "&7" : "&f") + p.nombre, "&7" + encantos(p) + "\n&e¤" + Texto.numero(p.precio), 220, ya ? null : orden("/taller vitrina " + n)));
		}
		mostrar(j, VITRINA, cuerpo(aviso, texto(ya ? "&fYa has comprado la pieza de hoy. Mañana habrá otras tres." : "&fPuedes comprar una al día. Mañana habrá otras tres. Tienes &e¤" + Texto.numero(cuenta(j).monedas) + "&f.")), l, "/taller", 1);
	}

	private static void comprar(ServerPlayer j, int cual) {
		UUID id = j.getUUID();
		Pieza p = expuestas().get(cual - 1);
		if (cuenta(j).vitrina == hoy()) {
			vitrina(j);
			return;
		}
		if (j.getInventory().getFreeSlot() < 0) {
			vitrina(j, "&cTu inventario está lleno. Deja un hueco libre.");
			return;
		}
		if (!Parcelas.pagar(id, p.precio, "Vitrina del taller")) {
			vitrina(j, "&cTe faltan ¤" + Texto.numero(p.precio - cuenta(j).monedas) + ".");
			return;
		}
		Parcelas.cambiar(id, c -> c.vitrina = hoy());
		j.getInventory().add(hacer(p));
		Mercado.asentar(j);
		sonar(j, SoundEvents.ARMOR_EQUIP_DIAMOND.value(), 1);
		vitrina(j, "&aCompra realizada: &e" + p.nombre + "&a.");
	}
}
