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
import gg.calvos.craft.Precio;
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
import java.util.stream.Stream;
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
				.then(literal("bazar").executes(c -> con(c, j -> Mostrador.guiar(j, Bazar.CLAVE))))
				.then(orden("comprar", enTienda(Taller::preguntarCompra)))
				.then(orden("comprado", enTienda((j, k) -> {
					String dice = Bazar.comprar(j, k, VISTOS.getOrDefault(j.getUUID(), Bazar.precio(k)));
					ficha(j, k, (Bazar.suyo(j.getUUID(), k) ? "&a" : "&c") + dice);
				})))
				.then(literal("reparar").executes(c -> con(c, j -> Mostrador.guiar(j, MenuTaller.CLAVE))))
				.then(literal("grabar").then(argument("color", StringArgumentType.word()).then(argument("nombre", StringArgumentType.greedyString()).executes(c -> con(c, j -> MenuTaller.grabar(j, StringArgumentType.getString(c, "color"), StringArgumentType.getString(c, "nombre")))))))
				.then(literal("borrar").executes(c -> con(c, j -> MenuTaller.grabar(j, null, ""))))
				.then(literal("quitar").executes(c -> con(c, en(MenuTaller.CLAVE, Taller::quitar))))
				.then(literal("armas").executes(c -> con(c, Taller::armas)))
				.then(literal("escudos").executes(c -> con(c, en(Arsenal.CLAVE, Taller::escudos))))
				.then(literal("feria").executes(c -> con(c, Taller::feria)))
				.then(literal("complementos").executes(c -> con(c, en(Sastreria.CLAVE, Taller::complementos))))
				.then(literal("vitrina").executes(c -> con(c, en(MenuTaller.CLAVE, MenuTaller::vitrina))))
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
				.then(literal("aspectos").executes(c -> con(c, en(Arsenal.CLAVE, Taller::aspectos))))
				.then(literal("materiales").then(argument("arma", StringArgumentType.word()).executes(c -> con(c, en(Arsenal.CLAVE, j -> aspectos(j, Aspectos.hueco(arma(c))))))))
				.then(literal("aspecto").then(argument("cual", StringArgumentType.word()).then(argument("arma", StringArgumentType.word()).executes(c -> con(c, en(Arsenal.CLAVE, j -> aspecto(j, arma(c), cual(c), null))))
					.then(literal("comprar").executes(c -> con(c, en(Arsenal.CLAVE, j -> preguntarAspecto(j, arma(c), cual(c))))))
					.then(literal("comprado").executes(c -> con(c, en(Arsenal.CLAVE, j -> hacerAspecto(j, arma(c), cual(c), true)))))
					.then(literal("cambiar").executes(c -> con(c, en(Arsenal.CLAVE, j -> hacerAspecto(j, arma(c), cual(c), false))))))))
				.then(orden("canjear", enTienda(Taller::preguntar)))
				.then(orden("canjeado", enTienda(Taller::canjear)))
		));
	}

	/** Solo junto a ese puesto; desde otro sitio, le señala el camino. */
	private static Consumer<ServerPlayer> en(String puesto, Consumer<ServerPlayer> hacer) {
		return j -> {
			if (Mostrador.atiende(j, puesto)) {
				hacer.accept(j);
			}
		};
	}

	/** Lo mismo, en el puesto que lo vende. */
	private static BiConsumer<ServerPlayer, String> enTienda(BiConsumer<ServerPlayer, String> hacer) {
		return (j, k) -> {
			if (Mostrador.atiende(j, Bazar.puesto(k))) {
				hacer.accept(j, k);
			}
		};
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
			return Expositor.dondeEsta(Expositor.cual(j, a));
		}
		Armas.entregar(j, a);
		Mercado.asentar(j);
		sonar(j, SoundEvents.ITEM_PICKUP, 1);
		return a.escudo() ? "Escudo recuperado." : "Arma recuperada.";
	}

	// --- Las armas ------------------------------------------------------------------------------------------------

	private static void armas(ServerPlayer j) {
		if (enColeccion(j, Arsenal.CLAVE, Armas.TODAS.stream().filter(a -> Armas.tiene(j.getUUID(), a)).findFirst().orElse(Armas.TODAS.getFirst()).clave())) {
			return;
		}
		List<ActionButton> l = new ArrayList<>();
		for (Armas.Arma a : Armas.TODAS) {
			boolean suya = Armas.tiene(j.getUUID(), a);
			l.add(boton(a.modelo(), (suya ? a.rareza().color : "&7") + a.nombre(), (suya ? "&aConseguida" : "&7Sin conseguir") + " &7· " + a.tipo().nombre, 160, orden("/taller ver " + a.clave())));
		}
		mostrar(j, ARMAS, List.of(texto("&fTienes &e" + Armas.cuantas(j.getUUID(), Armas.TODAS) + " de " + Armas.TODAS.size() + "&f. No las pierdes al morir. Se gastan con el uso: si una necesita mantenimiento, acude al Taller.")), l, Mostrador.aMano(j, Arsenal.CLAVE) ? "/arsenal" : null, 3);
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
		return "&7" + a.como() + (Botin.es(a.clave()) ? "" : " " + progreso(j, a) + ".");
	}

	static void arma(ServerPlayer j, Armas.Arma a, String aviso) {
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
		} else if (Expositor.cual(j, a) != null) {
			como = "&aEstá " + Expositor.cual(j, a).donde() + ".";
			l.add(Ventanas.principal(boton("calvoscraft:expositor/vitrina", a.escudo() ? "&fVerlo o recogerlo" : "&fVerla o recogerla", "&7En tu exposición", 220, orden("/exponer ver a" + a.clave()))));
		} else if (Armas.gastada(j, a)) {
			como = "&cEstá " + (a.escudo() ? "inutilizado" : "inutilizada") + ". Acude al Taller.";
			l.add(Ventanas.principal(boton("anvil", "&fMantenimiento en el Taller", "&7Una flecha te guía hasta el Taller", 220, orden("/taller"))));
		} else if (Armas.laTiene(j, a)) {
			como = "&aEstá en tu inventario o en tu baúl.";
		} else {
			como = a.escudo() ? "&7Recibirás otro sin encantamientos e igual de gastado. El anterior dejará de servir." : "&7Recibirás otra sin encantamientos e igual de gastada. La anterior dejará de servir.";
			l.add(Ventanas.principal(boton("chest", a.escudo() ? "&fRecuperarlo" : "&fRecuperarla", "&7Es gratis", 220, orden("/taller recuperar " + a.clave()))));
		}
		mostrar(j, a.nombre(), cuerpo(aviso, Ventanas.ficha(Armas.muestra(a), a.escudo() ? "&f&l" + a.nombre() + "\n&7Escudo" : a.rareza().color + "&l" + a.nombre() + "\n" + a.rareza().color + a.rareza().nivel + "\n&f" + a.tipo().cifras() + (a.tipo().diamante() ? " · De diamante" : "")), texto("&f" + a.que() + (a.escudo() ? "\n" : "\n&7La habilidad solo afecta a las criaturas.\n") + como)), l, a.escudo() ? "/taller escudos" : "/taller armas", 1);
	}

	/** Cuánto le falta para ganar un arma que no se vende. */
	static String progreso(ServerPlayer j, Armas.Arma a) {
		if (Botin.es(a.clave())) {
			return "Asalto del sábado";
		}
		int hacen = a.clave().equals("rey") ? Armas.REYES : Armas.TEJEDORAS;
		return "Llevas " + Math.min(hacen, cuenta(j).victorias.getOrDefault(a.clave(), 0)) + " de " + hacen;
	}

	private static void quitar(ServerPlayer j) {
		Armas.quitar(j.getMainHandItem());
		sonar(j, SoundEvents.GRINDSTONE_USE, 1.1F);
		MenuTaller.abrir(j);
	}

	// --- Los aspectos, en ventanas ---------------------------------------------------------------------------------

	/** El mostrador de Fausto. */
	static void arsenal(ServerPlayer j) {
		long tiene = Aspectos.TODOS.stream().filter(a -> Aspectos.tiene(j, a)).count();
		Ventanas.tienda(j, Arsenal.CLAVE, Arsenal.TITULO, "Las armas y los escudos llegan a tu inventario. Los aspectos cambian cómo se ven las armas que ya tienes.", List.of(
			boton("calvoscraft:arma/medianoche", "&fArmas especiales", "&7Armas de verdad. Tienes " + Armas.cuantas(j.getUUID(), Armas.TODAS) + " de " + Armas.TODAS.size(), 220, orden("/taller armas")),
			boton("calvoscraft:arma/dragon", "&fEscudos", "&7Escudos de verdad. Tienes " + Armas.cuantas(j.getUUID(), Armas.ESCUDOS) + " de " + Armas.ESCUDOS.size(), 220, orden("/taller escudos")),
			boton("calvoscraft:arma/katana", "&fAspectos para tus armas", "&7No son armas. Tienes " + tiene + " de " + Aspectos.TODOS.size(), 220, orden("/taller aspectos"))), 1);
	}

	/** Las armas que admiten aspecto. */
	static void aspectos(ServerPlayer j) {
		if (MenuEscaparate.cabe(j)) {
			Arsenal.aspectos(j);
			return;
		}
		mostrar(j, Aspectos.TITULO, List.of(texto("&fUn aspecto no es un arma: cambia cómo se ven las que ya tienes. Cada arma lleva uno solo.")), Aspectos.HUECOS.stream().map(h -> {
			Aspectos.Aspecto a = Aspectos.elegido(j, h);
			return boton(a != null ? a.modelo() : BuiltInRegistries.ITEM.getKey(h.arma()).getPath(), (a == null ? "&f" : "&a") + h.nombre(), "&7" + (a == null ? "Sin aspecto" : a.nombre()), 160, orden("/taller materiales " + h.clave()));
		}).toList(), "/arsenal", 2);
	}

	/** Los aspectos de esa arma. */
	static void aspectos(ServerPlayer j, Aspectos.Hueco h) {
		if (h == null) {
			aspectos(j);
			return;
		}
		Aspectos.Aspecto puesto = Aspectos.elegido(j, h);
		mostrar(j, Aspectos.TITULO, List.of(texto("&fPara tus " + h.todas() + ". " + (puesto == null ? "No llevan ninguno." : "Llevan &e" + puesto.nombre() + "&f."))), h.aspectos().stream().map(a -> boton(a.modelo(), (Aspectos.tiene(j, a) ? "&a" : "&f") + a.nombre(), "&7" + (a.exclusivo() ? "Exclusivo · " : "") + (a == puesto ? "Puesto" : Aspectos.tiene(j, a) ? "Tuyo" : "¤" + Texto.numero(a.precio())), 160, orden("/taller aspecto " + a.clave() + " " + h.clave()))).toList(), "/taller aspectos", 2);
	}

	private static String arma(CommandContext<CommandSourceStack> c) {
		return StringArgumentType.getString(c, "arma");
	}

	private static boolean vale(Aspectos.Hueco h, Aspectos.Aspecto a) {
		return h != null && a != null && h.aspectos().contains(a);
	}

	private static void aspecto(ServerPlayer j, String arma, String clave, String aviso) {
		Aspectos.Hueco h = Aspectos.hueco(arma);
		Aspectos.Aspecto a = Aspectos.de(clave);
		if (!vale(h, a)) {
			return;
		}
		String orden = "/taller aspecto " + clave + " " + arma;
		List<ActionButton> l = new ArrayList<>();
		int tiene = cuenta(j).monedas;
		boolean suyo = Aspectos.tiene(j, a);
		if (suyo) {
			l.add(boton("anvil", "&f" + Aspectos.queHace(j, h, a), null, 220, orden(orden + " cambiar")));
		} else {
			l.add(boton("gold_ingot", (tiene < a.precio() ? "&7" : "&f") + Compras.rotulo("Comprar aspecto", a.precio()), "&7Tienes ¤" + Texto.numero(tiene), 220, tiene < a.precio() ? null : orden(orden + " comprar")));
		}
		mostrar(j, Aspectos.TITULO + " · " + a.nombre(), cuerpo(aviso, Ventanas.ficha(Aspectos.muestra(a), "&f&l" + a.nombre() + "\n&7Aspecto"), texto("&f" + (suyo ? "" : Aspectos.aclara(h) + " ") + a.que())), l, "/taller materiales " + arma, 1);
	}

	private static void preguntarAspecto(ServerPlayer j, String arma, String clave) {
		Aspectos.Hueco h = Aspectos.hueco(arma);
		Aspectos.Aspecto a = Aspectos.de(clave);
		if (!vale(h, a) || Aspectos.tiene(j, a) || cuenta(j).monedas < a.precio()) {
			aspecto(j, arma, clave, null);
			return;
		}
		String orden = "/taller aspecto " + clave + " " + arma;
		mostrar(j, "¿Confirmas la compra?", List.of(texto("&fVas a comprar el aspecto &e" + a.nombre() + " &fpor &e¤" + Texto.numero(a.precio()) + "&f. " + Aspectos.aclara(h) + " Te quedarán ¤" + Texto.numero(cuenta(j).monedas - a.precio()) + ".")),
			List.of(Ventanas.principal(boton("gold_ingot", "&fComprar", null, 220, orden(orden + " comprado")))), orden, 1);
	}

	private static void hacerAspecto(ServerPlayer j, String arma, String clave, boolean comprar) {
		Aspectos.Hueco h = Aspectos.hueco(arma);
		Aspectos.Aspecto a = Aspectos.de(clave);
		if (vale(h, a)) {
			aspecto(j, arma, clave, "&f" + (comprar ? Aspectos.comprar(j, h, a) : Aspectos.cambiar(j, h, a)));
		}
	}

	// --- Lo de la feria --------------------------------------------------------------------------------------------

	private static void feria(ServerPlayer j) {
		if (enColeccion(j, Bazar.CLAVE, null)) {
			return;
		}
		List<ActionButton> l = new ArrayList<>();
		for (Feria.Clase k : Feria.Clase.values()) {
			l.addAll(Ventanas.grupo(k.varios, Feria.TODOS.stream().filter(o -> o.clase() == k).map(o -> {
				boolean suyo = Feria.tiene(j.getUUID(), o);
				return boton(o.modelo(), (suyo ? o.rareza().color : "&7") + o.nombre(), suyo ? "&aConseguido" : "&7Sin conseguir", 160, orden("/taller objeto " + o.clave()));
			}).toList()));
		}
		mostrar(j, FERIA, List.of(texto("&fTienes &e" + cuenta(j).feria.size() + " de " + Feria.TODOS.size() + "&f. No los pierdes al morir.")), l, Mostrador.aMano(j, Bazar.CLAVE) ? "/taller bazar" : null, 3);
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
				if (Expositor.cual(j, o) != null) {
					l.add(Ventanas.principal(boton("calvoscraft:expositor/vitrina", "&fVerlo o recogerlo", "&7En tu exposición", 220, orden("/exponer ver f" + o.clave()))));
				}
				como = lo ? "&7" + Expositor.dondeEsta(Expositor.cual(j, o)) : "&7No está ni en tu inventario ni en tu baúl.";
				if (!lo) {
					l.add(Ventanas.principal(boton("chest", "&fRecuperarlo", "&7Es gratis", 220, orden("/taller recuperar " + o.clave()))));
				}
			}
			if (o.espalda()) {
				boolean puesto = o.clave().equals(cuenta(j).espalda);
				como += (como.isEmpty() ? "" : "\n") + (puesto ? "&aLo llevas a la espalda." : "&7Lo verán los demás jugadores.");
				l.add(boton("leather_chestplate", puesto ? "&fQuitar de la espalda" : "&fLlevar a la espalda", null, 220, orden("/taller espalda " + o.clave())));
			}
		}
		if (o.clase() == Feria.Clase.INSTRUMENTO) {
			l.addAll(Instrumentos.botones(j, o));
		}
		// Vuelve a la tienda en la que está o, si lo mira desde otro sitio, a la lista de los que tiene.
		boolean suena = o.clase() == Feria.Clase.INSTRUMENTO && Prueba.dentro(j), juguete = o.clase() == Feria.Clase.JUGUETE && Mostrador.aMano(j, Bazar.CLAVE), lleva = o.espalda() && Mostrador.aMano(j, Sastreria.CLAVE);
		mostrar(j, (suena ? Instrumentos.TITULO + " · " : juguete ? "Bazar · " : lleva ? "Sastrería · " : "") + o.nombre(), cuerpo(aviso, Ventanas.ficha(Feria.objeto(o), o.rareza().color + "&l" + o.nombre() + "\n" + o.rareza().color + o.rareza().nivel), texto("&f" + o.que() + (o.espalda() || o.clave().equals("disfraz_dino") ? Espalda.aviso(j) : "")), texto(como)), l, suena ? "/" + Instrumentos.CLAVE : juguete ? "/taller bazar" : lleva ? "/taller complementos" : "/taller feria", 1);
	}

	/** La figura de la ficha de uno de estos objetos, cuyo título es su nombre, o null si no es ninguno. */
	static String figura(String titulo) {
		return Stream.concat(Armas.TODAS.stream(), Armas.ESCUDOS.stream()).anyMatch(a -> a.nombre().equals(titulo)) ? "arsenal" : Feria.TODOS.stream().anyMatch(o -> o.nombre().equals(titulo)) ? "objetos" : null;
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
			return Expositor.dondeEsta(Expositor.cual(j, o));
		}
		String cual = j.getUUID() + o.clave();
		int ahora = CalvosCraft.servidor().getTickCount(), falta = RECUPERADOS.getOrDefault(cual, ahora) - ahora;
		if (falta > 0) {
			int minutos = Math.ceilDiv(falta, 1200);
			return "Lo has recuperado hace poco. Podrás volver a hacerlo en " + minutos + (minutos == 1 ? " minuto." : " minutos.");
		}
		RECUPERADOS.values().removeIf(t -> t <= ahora);
		RECUPERADOS.put(cual, ahora + ENTRE_RECUPERAR);
		Baul.entregar(j, Feria.objeto(o, j));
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

	/** @param antes si lo llevaba puesto */
	static String espalda(ServerPlayer j, Feria.Objeto o, boolean antes) {
		return antes ? "Te has quitado de la espalda «" + o.nombre() + "»." : "Llevas a la espalda «" + o.nombre() + (Espalda.conCapa(j) ? "», en lugar de tu capa." : "». También lo ven los demás.");
	}

	// --- Los vales --------------------------------------------------------------------------------------------------

	private static ActionButton canje(ServerPlayer j, String clave, int cuesta) {
		int tiene = cuenta(j).vales;
		return tiene < cuesta ? boton("paper", "&7" + Precio.boton("Canjear", vales(cuesta)), "&7Tienes " + vales(tiene) + ". Los dan los premios repetidos de la Calvomática.", 220, null)
			: Ventanas.principal(boton("paper", "&f" + Precio.boton("Canjear", vales(cuesta)), "&7Tienes " + vales(tiene), 220, orden("/taller canjear " + clave)));
	}

	/** Lo que cuesta en vales, lo tenga o no. */
	static int enVales(String clave) {
		Armas.Arma a = Armas.de(clave);
		return a != null ? a.canje() : Feria.de(clave).rareza().canje();
	}

	/** Cobra los vales y lo entrega, sin sonar. @return qué es y dónde está, o null si ya no puede */
	static String porVales(ServerPlayer j, String clave) {
		int cuesta = cuesta(j, clave);
		if (cuesta == 0 || cuenta(j).vales < cuesta) {
			return null;
		}
		Parcelas.cambiar(j.getUUID(), c -> c.vales -= cuesta);
		Bazar.entregar(j, clave);
		Armas.Arma a = Armas.de(clave);
		Feria.Objeto o = Feria.de(clave);
		boolean baul = Coleccion.donde(j, a != null ? i -> clave.equals(Armas.puesto(i)) : Feria.es(o)) == Coleccion.Sitio.BAUL;
		return "Has conseguido «" + (a != null ? a.nombre() : o.nombre()) + "». " + (o != null && o.clase() == Feria.Clase.ESPALDA ? "Ya lo llevas a la espalda." : baul ? "Está en tu baúl." : "Está en tu inventario.");
	}

	/** Lo mismo, en su tienda. @return lo que se le contesta */
	static String conVales(ServerPlayer j, String clave) {
		int cuesta = cuesta(j, clave);
		if (cuesta == 0 || cuenta(j).vales < cuesta) {
			return cuesta == 0 ? "Ya es tuyo." : "Te faltan " + vales(cuesta - cuenta(j).vales) + ".";
		}
		if (Instrumentos.vende(clave) && Trompeta.aMedias(j)) {
			return "Termina antes el encargo de Lola.";
		}
		String dice = porVales(j, clave);
		Compras.sonar(j, true);
		return dice;
	}

	/** Con monedas, en las ventanas de quien no ve el escaparate. */
	private static ActionButton compra(ServerPlayer j, String clave) {
		int precio = Bazar.precioPara(j.getUUID(), clave), tiene = cuenta(j).monedas;
		return tiene < precio ? boton("gold_ingot", "&7" + Compras.rotulo("Comprar", precio), "&7Tienes ¤" + Texto.numero(tiene), 220, null)
			: Ventanas.principal(boton("gold_ingot", "&f" + Compras.rotulo("Comprar", precio), "&7Tienes ¤" + Texto.numero(tiene), 220, orden("/taller comprar " + clave)));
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

	/** Lejos de su puesto, lo que tiene se ve en «Mi colección». @param clave cuál, o null para verlos todos. @return si lo ha abierto: con un cofre, en Java, no están allí */
	private static boolean enColeccion(ServerPlayer j, String puesto, String clave) {
		if (Mostrador.aMano(j, puesto) || !Coleccion.Apartado.de(j).contains(Coleccion.Apartado.OBJETOS)) {
			return false;
		}
		if (clave == null) {
			MenuColeccion.abrir(j, Coleccion.Apartado.OBJETOS);
		} else {
			MenuColeccion.pieza(j, Coleccion.Apartado.OBJETOS, "arma." + clave);
		}
		return true;
	}

	/** Un artículo de una tienda: en grande, si se puede. Lo que ya es suyo se ve desde cualquier sitio, para recuperarlo o ponérselo. */
	private static void ensenar(ServerPlayer j, String clave) {
		if (Bazar.suyo(j.getUUID(), clave) && !Mostrador.aMano(j, Bazar.puesto(clave))) {
			if (!enColeccion(j, Bazar.puesto(clave), clave)) {
				ficha(j, clave, null);
			}
		} else if (!Mostrador.atiende(j, Bazar.puesto(clave))) {
			return;
		} else if (MenuEscaparate.cabe(j)) {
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
