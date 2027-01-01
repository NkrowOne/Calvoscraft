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
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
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

/** La orden /taller, que lleva hasta Roque ({@link MenuTaller}), y las ventanas de lo que se gana: recuperar lo de {@link Armas} y {@link Feria}, los aspectos y el canje de vales. Sus órdenes solo funcionan en la ciudad. */
public final class Taller {
	static final String TITULO = "Taller", ARMAS = "Mis armas", ESCUDOS = "Escudos", FERIA = "Instrumentos y complementos", VITRINA = "Vitrina del día";
	/** Cuándo puede recuperar otra vez cada objeto de feria quien ya lo ha hecho, y cada cuánto. */
	private static final Map<String, Integer> RECUPERADOS = new HashMap<>();
	/** El precio que ha visto al confirmar. */
	private static final Map<UUID, Integer> VISTOS = new HashMap<>();
	private static final int ENTRE_RECUPERAR = 60 * 60 * 20;

	private Taller() {
	}

	// --- Las órdenes --------------------------------------------------------------------------------------------

	public static void registrar() {
		CommandRegistrationCallback.EVENT.register((d, acceso, entorno) -> d.register(
			literal("taller").executes(c -> con(c, j -> Mostrador.guiar(j, MenuTaller.CLAVE)))
				.then(literal("bazar").executes(c -> con(c, Bazar::abrir)))
				.then(orden("comprar", Taller::preguntarCompra))
				.then(orden("comprado", (j, k) -> {
					String dice = Bazar.comprar(j, k, VISTOS.getOrDefault(j.getUUID(), Bazar.precio(k)));
					ficha(j, k, (Bazar.suyo(j.getUUID(), k) ? "&a" : "&c") + dice);
				}))
				.then(literal("reparar").executes(c -> con(c, j -> Mostrador.guiar(j, MenuTaller.CLAVE))))
				.then(literal("grabar").then(argument("color", StringArgumentType.word()).then(argument("nombre", StringArgumentType.greedyString()).executes(c -> con(c, j -> MenuTaller.grabar(j, StringArgumentType.getString(c, "color"), StringArgumentType.getString(c, "nombre")))))))
				.then(literal("borrar").executes(c -> con(c, j -> MenuTaller.grabar(j, null, ""))))
				.then(literal("quitar").executes(c -> con(c, Taller::quitar)))
				.then(literal("armas").executes(c -> con(c, Taller::armas)))
				.then(literal("escudos").executes(c -> con(c, Taller::escudos)))
				.then(literal("feria").executes(c -> con(c, Taller::feria)))
				.then(literal("complementos").executes(c -> con(c, Taller::complementos)))
				.then(literal("vitrina").executes(c -> con(c, j -> {
					if (Mostrador.aMano(j, MenuTaller.CLAVE)) {
						MenuTaller.vitrina(j);
					} else {
						Mostrador.guiar(j, MenuTaller.CLAVE);
					}
				})))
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
				.then(literal("materiales").executes(c -> con(c, Taller::materiales)))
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
			j.sendSystemMessage(Texto.aviso("&cEl taller está en la ciudad. ").append(Texto.boton("&e[Ir a la ciudad]", "/ciudad", "&7Espera cinco segundos sin moverte")));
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

	// --- Recuperar un arma ------------------------------------------------------------------------------------------

	/** Le entrega otra, si aun así le falta: un tridente que cae al vacío, por ejemplo. La anterior deja de valer. @return lo que se le contesta */
	static String recuperar(ServerPlayer j, Armas.Arma a) {
		if (!Armas.tiene(j.getUUID(), a)) {
			return a.escudo() ? "Todavía no has comprado este escudo." : "Todavía no has conseguido esta arma.";
		}
		if (Armas.laTiene(j, a)) {
			return "Está en tu inventario o en tu baúl.";
		}
		Armas.entregar(j, a);
		Mercado.asentar(j);
		sonar(j, SoundEvents.ITEM_PICKUP, 1);
		return a.escudo() ? "Escudo recuperado." : "Arma recuperada.";
	}

	// --- Las armas ------------------------------------------------------------------------------------------------

	private static void armas(ServerPlayer j) {
		List<ActionButton> l = new ArrayList<>();
		for (Armas.Arma a : Armas.TODAS) {
			boolean suya = Armas.tiene(j.getUUID(), a);
			l.add(boton(a.modelo(), (suya ? a.rareza().color : "&7") + a.nombre(), (suya ? "&aConseguida" : "&7Sin conseguir") + " &7· " + a.tipo().nombre, 160, orden("/taller ver " + a.clave())));
		}
		mostrar(j, ARMAS, List.of(texto("&fTienes &e" + Armas.cuantas(j.getUUID(), Armas.TODAS) + " de " + Armas.TODAS.size() + "&f. No las pierdes al morir. Se gastan con el uso: si una necesita mantenimiento, acude al Taller.")), l, "/arsenal", 3);
	}

	/** Los de Fausto, en ventanas. Con los gráficos, en su escaparate. */
	static void escudos(ServerPlayer j) {
		if (MenuEscaparate.cabe(j)) {
			Arsenal.abrir(j, Armas.ESCUDOS.getFirst().clave(), "Elige el que más te guste.");
			return;
		}
		mostrar(j, ESCUDOS, List.of(texto("&fTienes &e" + Armas.cuantas(j.getUUID(), Armas.ESCUDOS) + " de " + Armas.ESCUDOS.size() + "&f. No los pierdes al morir. Se gastan con el uso: si uno necesita mantenimiento, acude al Taller.")), Armas.ESCUDOS.stream().map(a -> {
			boolean suyo = Armas.tiene(j.getUUID(), a);
			return boton(a.modelo(), (suyo ? "&a" : "&f") + a.nombre(), suyo ? "&aTuyo" : (a.precio() > cuenta(j).monedas ? "&c¤" : "&e¤") + Texto.numero(a.precio()), 160, orden("/taller ver " + a.clave()));
		}).toList(), "/arsenal", 3);
	}

	private static String consigue(ServerPlayer j, Armas.Arma a) {
		if (a.escudo()) {
			return "&7No lo pierdes al morir.";
		}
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
			if (a.escudo()) {
				l.add(compra(j, a.clave()));
			} else if (a.como() == null) {
				l.add(compra(j, a.clave()));
				l.add(canje(j, a.clave(), a.canje()));
				l.add(boton("calvoscraft:premio_tirada", "&fCápsula de armas", "&7En la Calvomática", 220, orden("/calvomatica armas")));
			}
		} else if (Armas.gastada(j, a)) {
			como = "&cEstá " + (a.escudo() ? "inutilizado" : "inutilizada") + ". Acude al Taller.";
			l.add(Ventanas.principal(boton("anvil", "&fMantenimiento en el Taller", "&7Una flecha te guía hasta el Taller", 220, orden("/taller"))));
		} else if (Armas.laTiene(j, a)) {
			como = "&aEstá en tu inventario o en tu baúl.";
		} else {
			como = a.escudo() ? "&7Recibirás otro sin encantamientos e igual de gastado. El anterior dejará de servir." : "&7Recibirás otra sin encantamientos e igual de gastada. La anterior dejará de servir.";
			l.add(Ventanas.principal(boton("chest", a.escudo() ? "&fRecuperarlo" : "&fRecuperarla", "&7Es gratis", 220, orden("/taller recuperar " + a.clave()))));
		}
		mostrar(j, TITULO + " · " + a.nombre(), cuerpo(aviso, Ventanas.ficha(Armas.muestra(a), a.escudo() ? "&f&l" + a.nombre() + "\n&7Escudo" : a.rareza().color + "&l" + a.nombre() + "\n" + a.rareza().color + a.rareza().nivel + "\n&f" + a.tipo().cifras() + (a.tipo().diamante() ? " · De diamante" : "")), texto("&f" + a.que() + (a.escudo() ? "\n" : "\n&7La habilidad solo afecta a las criaturas.\n") + como)), l, a.escudo() ? "/taller escudos" : "/taller armas", 1);
	}

	/** Cuánto le falta para ganar un arma que no se vende. */
	static String progreso(ServerPlayer j, Armas.Arma a) {
		int hacen = a.clave().equals("rey") ? Armas.REYES : Armas.TEJEDORAS;
		return "Llevas " + Math.min(hacen, cuenta(j).victorias.getOrDefault(a.clave(), 0)) + " de " + hacen;
	}

	private static void quitar(ServerPlayer j) {
		Armas.quitar(j.getMainHandItem());
		sonar(j, SoundEvents.GRINDSTONE_USE, 1.1F);
		aspectos(j);
	}

	// --- Los aspectos, en ventanas ---------------------------------------------------------------------------------

	/** El mostrador de Fausto. @param tipo los aspectos de esas armas, o null */
	static void arsenal(ServerPlayer j, Armas.Tipo tipo) {
		if (tipo != null) {
			aspectos(j, tipo);
			return;
		}
		Ventanas.tienda(j, Arsenal.CLAVE, Arsenal.TITULO, "Para cambiar el aspecto de un arma, sostenla en la mano al hablar con Fausto.", List.of(
			boton("calvoscraft:arma/medianoche", "&fArmas especiales", "&7Tienes " + Armas.cuantas(j.getUUID(), Armas.TODAS) + " de " + Armas.TODAS.size(), 220, orden("/taller armas")),
			boton("calvoscraft:arma/dragon", "&fEscudos", "&7Tienes " + Armas.cuantas(j.getUUID(), Armas.ESCUDOS) + " de " + Armas.ESCUDOS.size(), 220, orden("/taller escudos")),
			boton("calvoscraft:arma/katana", "&fAspectos", "&7Tienes " + cuentaAspectos(j, false), 220, orden("/taller aspectos")),
			boton("calvoscraft:arma/dragon_espada", "&fAspectos por material", "&7Espadas y picos. Tienes " + cuentaAspectos(j, true), 220, orden("/taller materiales"))), 1);
	}

	/** Cuántos tiene de los de cada clase. */
	private static String cuentaAspectos(ServerPlayer j, boolean porMaterial) {
		List<Aspectos.Aspecto> l = Aspectos.TODOS.stream().filter(a -> a.material() != null == porMaterial).toList();
		return l.stream().filter(a -> Aspectos.tiene(j, a)).count() + " de " + l.size();
	}

	/** Una espada y un pico para cada material. */
	private static void materiales(ServerPlayer j) {
		if (MenuEscaparate.cabe(j)) {
			Arsenal.abrir(j, Aspectos.TODOS.getLast().clave(), "Elige el que más te guste.");
			return;
		}
		mostrar(j, Aspectos.TITULO, List.of(texto("&fUna espada y un pico para cada material. Cómpralos una vez y ponlos gratis en las espadas y los picos de ese material.")), Aspectos.TODOS.stream().filter(a -> a.material() != null).sorted(Comparator.comparing(Aspectos.Aspecto::material)).map(a -> botonAspecto(j, a)).toList(), "/arsenal", 2);
	}

	private static ActionButton botonAspecto(ServerPlayer j, Aspectos.Aspecto a) {
		return boton(a.modelo(), (Aspectos.tiene(j, a) ? "&a" : "&f") + a.nombre(), "&7" + a.para() + " · " + (Aspectos.tiene(j, a) ? "Tuyo" : "¤" + Texto.numero(a.precio())), 160, orden("/taller aspecto " + a.clave()));
	}

	static void aspectos(ServerPlayer j) {
		if (MenuEscaparate.cabe(j)) {
			Arsenal.abrir(j, Aspectos.TODOS.getFirst().clave(), "Elige el que más te guste.");
		} else {
			aspectos(j, null);
		}
	}

	private static void aspectos(ServerPlayer j, Armas.Tipo tipo) {
		List<ActionButton> l = Aspectos.TODOS.stream().filter(a -> tipo == null ? a.material() == null : a.tipo() == tipo && (a.material() == null || Aspectos.puede(j, a))).map(a -> botonAspecto(j, a)).toList();
		mostrar(j, Aspectos.TITULO, List.of(texto("&fOtro diseño para tus armas. Cómpralo una vez y ponlo gratis en las armas que quieras.")), l, "/arsenal", 3);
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
		mostrar(j, TITULO + " · " + a.nombre(), cuerpo(aviso, Ventanas.ficha(Aspectos.muestra(a), "&f&l" + a.nombre() + "\n&7" + a.para()), texto("&f" + a.que() + " Solo cambia el aspecto." + solo)), l, a.material() == null ? "/taller aspectos" : "/taller materiales", 1);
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
		mostrar(j, FERIA, List.of(texto("&fTienes &e" + cuenta(j).feria.size() + " de " + Feria.TODOS.size() + "&f. No los pierdes al morir.")), l, "/taller bazar", 3);
	}

	static void objeto(ServerPlayer j, Feria.Objeto o, String aviso) {
		if (o == null) {
			return;
		}
		List<ActionButton> l = new ArrayList<>();
		String como = "";
		if (!Feria.tiene(j.getUUID(), o)) {
			como = "&7" + (o.como() != null ? o.como() : o.enCapsula() ? "Se compra aquí o sale en la cápsula de feria de la Calvomática." : "Se compra aquí.");
			if (o.como() == null) {
				l.add(compra(j, o.clave()));
			}
			if (o.enCapsula()) {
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
		// Vuelve a la tienda en la que está o, si lo mira desde otro sitio, a la lista de los que tiene.
		boolean suena = o.clase() == Feria.Clase.INSTRUMENTO && Prueba.dentro(j), juguete = o.clase() == Feria.Clase.JUGUETE && Mostrador.aMano(j, Bazar.CLAVE), lleva = o.espalda() && Mostrador.aMano(j, Sastreria.CLAVE);
		mostrar(j, (suena ? Instrumentos.TITULO : juguete ? "Bazar" : lleva ? "Sastrería" : TITULO) + " · " + o.nombre(), cuerpo(aviso, Ventanas.ficha(Feria.objeto(o), o.rareza().color + "&l" + o.nombre() + "\n" + o.rareza().color + o.rareza().nivel), texto("&f" + o.que() + (o.espalda() || o.clave().equals("disfraz_dino") ? Espalda.aviso(j) : "")), texto(como)), l, suena ? "/" + Instrumentos.CLAVE : juguete ? "/taller bazar" : lleva ? "/taller complementos" : "/taller feria", 1);
	}

	static boolean loTiene(ServerPlayer j, Feria.Objeto o) {
		return Propio.encima(j, Feria.es(o));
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
		Compras.sonar(j, true);
		return "Canje realizado.";
	}

	/** Con monedas, en las ventanas de quien no ve el escaparate. */
	private static ActionButton compra(ServerPlayer j, String clave) {
		int precio = Bazar.precioPara(j.getUUID(), clave), tiene = cuenta(j).monedas;
		return tiene < precio ? boton("gold_ingot", "&7Comprar por ¤" + Texto.numero(precio), "&7Tienes ¤" + Texto.numero(tiene), 220, null)
			: Ventanas.principal(boton("gold_ingot", "&fComprar por ¤" + Texto.numero(precio), "&7Tienes ¤" + Texto.numero(tiene), 220, orden("/taller comprar " + clave)));
	}

	private static void preguntarCompra(ServerPlayer j, String clave) {
		int precio = Bazar.precioPara(j.getUUID(), clave);
		VISTOS.put(j.getUUID(), precio);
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
		List<ActionButton> l = new ArrayList<>(Ventanas.grupo("Juguetes", articulos(j, Bazar.genero(false))));
		l.addAll(Ventanas.grupo("Rarezas", articulos(j, Bazar.genero(true))));
		Ventanas.tienda(j, Bazar.CLAVE, "Bazar", null, l, 3);
	}

	/** Los complementos de la abuela Pura, en ventanas. */
	static void complementos(ServerPlayer j) {
		Ventanas.tienda(j, Sastreria.CLAVE, "Sastrería", null, articulos(j, Feria.TODOS.stream().filter(Feria.Objeto::espalda).toList()), 2);
	}

	/** Los botones de esos objetos en su tienda, cada uno con su precio. */
	static List<ActionButton> articulos(ServerPlayer j, List<Feria.Objeto> cuales) {
		return cuales.stream().map(o -> {
			boolean suyo = Feria.tiene(j.getUUID(), o);
			int precio = Bazar.precioPara(j.getUUID(), o.clave());
			return boton(o.modelo(), (suyo ? "&a" : "&f") + o.nombre(), suyo ? "&aTuyo" : precio > 0 ? (precio > cuenta(j).monedas ? "&c¤" : "&e¤") + Texto.numero(precio) : "&7" + o.como(), 160, orden("/taller objeto " + o.clave()));
		}).toList();
	}

	/** Lo que cuesta en vales, o 0 si no se canjea o ya es suyo. */
	private static int cuesta(ServerPlayer j, String clave) {
		Armas.Arma a = Armas.de(clave);
		Feria.Objeto o = Feria.de(clave);
		return a != null ? a.como() != null || a.escudo() || Armas.tiene(j.getUUID(), a) ? 0 : a.canje() : !o.enCapsula() || Feria.tiene(j.getUUID(), o) ? 0 : o.rareza().canje();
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
}
