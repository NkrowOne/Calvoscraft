package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.texto;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Los cupones: se compran con dinero en la web (web/cupones.js) y se cambian por aspectos, instrumentos, juguetes y parcelas.
 * No se cambian por monedas, no se regalan ni se juegan, y lo que se consigue con ellos no se puede vender.
 *
 * <p>Aquí no llega nada del pago. El juego da un enlace firmado con el jugador y pregunta a la web por lo que Stripe ha confirmado; cada compra lleva su
 * identificador y se entrega una sola vez. Si se devuelve el dinero, se retiran sus cupones y, si ya estaban gastados, lo último que se consiguió con ellos.
 * Una parcela no se borra: se queda cerrada, con sus construcciones, hasta que se vuelva a pagar.
 *
 * <p>Sin {@code CUPONES_SECRETO} no existen. Mientras la web cobre de mentira, solo los ven los administradores.
 */
public final class Cupones {
	static final String TITULO = "Cupones", PARCELAS = "Parcelas con cupones", ICONO = "calvoscraft:premio_cupon";
	private static final String WEB = entorno("CUPONES_WEB", "https://minecraft.calvos.gg").replaceAll("/+$", ""), SECRETO = entorno("CUPONES_SECRETO", "");
	private static final int SECRETO_MINIMO = 32;
	/** Los que se venden juntos y sus céntimos, como en web/cupones.js: de ahí sale lo que se enseña en euros (ver {@link #minimo}). */
	private static final int[][] PAQUETES = {{1, 149}, {5, 699}, {11, 1199}, {24, 2199}, {80, 6199}, {130, 9999}};
	/** Lo que cuesta algo de tantas monedas, de más a menos. Por debajo de la última cantidad, solo con monedas. */
	private static final int[][] EQUIVALE = {{18_000, 8}, {10_000, 5}, {7_500, 4}, {4_000, 3}, {1_800, 2}, {1_000, 1}};
	/** Los que sirven para algo más que divertirse: con dinero darían ventaja. */
	private static final Set<String> SOLO_MONEDAS = Set.of("paraguas", "pistola", "cencerro", "silbato");
	/** Lo que se apunta al comprar una parcela, seguido de su número. */
	private static final String PARCELA = "parcela:";
	/** En milisegundos: lo que vale un enlace, un código, y cuánto tiempo se está pendiente de quien ha abierto la compra. */
	private static final long ENLACE = 30 * 60_000, CODIGO = 15 * 60_000, PENDIENTE = 20 * 60_000;
	/** Cada cuánto se pregunta, con alguien comprando y sin nadie, y cada cuánto se repasa con Stripe por si algo se ha perdido. */
	private static final long PRISA = 3_000, CALMA = 60_000, REPASO = 10 * 60_000;
	private static final long[] ESPERAS = {5_000, 15_000, 60_000, 300_000};
	/** Sin I, O, 0 ni 1, que se confunden. */
	private static final String LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
	private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("d/M/yyyy");
	private static final SecureRandom AZAR = new SecureRandom();

	/** Una compra confirmada. @see #saldo */
	static final class Compra {
		UUID jugador;
		String pago;
		int cupones;
		/** Lo que se pagó, en céntimos. */
		long importe;
		/** En segundos desde 1970. */
		long cuando;
		boolean real;
	}

	/** Lo que se ha devuelto de un pago, que puede saberse antes que la propia compra. */
	static final class Retirada {
		long devuelto, total;
		/** Reclamado al banco: mientras dure, no vale nada. */
		boolean reclamado;
		long cuando;
	}

	static final class Gasto {
		UUID jugador;
		String que;
		int cupones;
		long cuando;
		boolean real;
		/** Una parcela cerrada porque se devolvió su dinero: no cuenta como gastado hasta que se vuelva a pagar. */
		boolean impagado;
		/** Un objeto que después le ha tocado en la Calvomática: es suyo aunque se devuelva el dinero. */
		boolean ganado;
	}

	/** Lo guarda {@link Parcelas}, junto con las cuentas: así, una copia restaurada es coherente. */
	static final class Estado {
		/** Por el identificador de Stripe. */
		Map<String, Compra> compras = new TreeMap<>();
		/** Por el del pago. */
		Map<String, Retirada> retiradas = new TreeMap<>();
		List<Gasto> gastos = new ArrayList<>();
		/** Si la web cobra de verdad. Lo comprado de prueba deja de contar cuando cambia. */
		boolean real;
	}

	private record Codigo(UUID jugador, String enlace, long hasta) {
	}

	private static final Map<String, Codigo> CODIGOS = new ConcurrentHashMap<>();
	/** Quién ha abierto la compra y hasta cuándo se está pendiente. */
	private static final Map<UUID, Long> COMPRAN = new ConcurrentHashMap<>();
	private static ScheduledExecutorService reloj;
	private static HttpClient http;
	private static volatile long proxima, repaso, repasado, contacto;
	private static int fallos;

	private Cupones() {
	}

	private static String entorno(String cual, String si) {
		String v = System.getenv(cual);
		return v == null || v.isBlank() ? si : v.trim();
	}

	// --- Quién los ve ----------------------------------------------------------------------------------------------------

	static boolean hay() {
		return SECRETO.length() >= SECRETO_MINIMO;
	}

	/** Si están a la venta para todos. */
	static boolean publicos() {
		return hay() && Parcelas.cupones().real;
	}

	/** Si se le ofrecen: a todos cuando se cobra de verdad; en pruebas, a los administradores. */
	static boolean ve(ServerPlayer j) {
		return publicos() || hay() && Ordenes.admin(j);
	}

	// --- El saldo ----------------------------------------------------------------------------------------------------------

	private static int quedan(Estado e, Compra c) {
		Retirada r = e.retiradas.get(c.pago);
		return r == null ? c.cupones : r.reclamado ? 0 : c.cupones - (int) Math.round((double) c.cupones * Math.min(r.devuelto, r.total) / Math.max(1, r.total));
	}

	/** Lo comprado menos lo gastado: no se guarda aparte, así que nunca se descuadra. */
	static int saldo(UUID id) {
		Estado e = Parcelas.cupones();
		int n = 0;
		for (Compra c : e.compras.values()) {
			if (c.real == e.real && c.jugador.equals(id)) {
				n += quedan(e, c);
			}
		}
		for (Gasto g : e.gastos) {
			if (g.real == e.real && !g.impagado && g.jugador.equals(id)) {
				n -= g.cupones;
			}
		}
		return n;
	}

	/** Si ha comprado alguna vez. */
	static boolean compro(UUID id) {
		return Parcelas.cupones().compras.values().stream().anyMatch(c -> c.jugador.equals(id));
	}

	static String cupones(int n) {
		return n + (n == 1 ? " cupón" : " cupones");
	}

	/** Para un botón con dibujo: el cupón, el número y lo que son en euros. */
	static String precio(int n) {
		return Lamina.CUPON + "" + n + " (" + cifra(minimo(n)) + " €)";
	}

	/** Lo mismo para una descripción, que se escribe con la letra del juego. */
	static String enPalabras(String t) {
		return t.replaceAll(Lamina.CUPON + "1 \\((\\S+) €\\)", "1 cupón ($1 euros)").replaceAll(Lamina.CUPON + "(\\d+) \\((\\S+) €\\)", "$1 cupones ($2 euros)");
	}

	private static String cifra(long centimos) {
		return centimos / 100 + "," + (centimos % 100 < 10 ? "0" : "") + centimos % 100;
	}

	/** Los céntimos que cuesta reunir esos cupones, con los paquetes que mejor salgan. */
	private static int minimo(int n) {
		int[] cuesta = new int[n + 1];
		for (int k = 1; k <= n; k++) {
			cuesta[k] = Integer.MAX_VALUE;
			for (int[] p : PAQUETES) {
				cuesta[k] = Math.min(cuesta[k], p[1] + cuesta[Math.max(0, k - p[0])]);
			}
		}
		return cuesta[n];
	}

	/** Lo que valen esos cupones. */
	static String euros(int n) {
		return cifra(minimo(n)) + " euros";
	}

	// --- En qué se gastan ------------------------------------------------------------------------------------------------

	/** Los que vale algo que cuesta esas monedas, o 0 si solo se paga con ellas. */
	static int equivale(int monedas) {
		for (int[] e : EQUIVALE) {
			if (monedas >= e[0]) {
				return e[1];
			}
		}
		return 0;
	}

	/** Lo que cuesta un aspecto, un instrumento o un juguete, o 0 si no se vende por cupones. Nada de lo que se lleva a la espalda: Minecraft no deja vender capas. */
	static int cuesta(String clave) {
		Aspectos.Aspecto a = Aspectos.de(clave);
		if (a != null) {
			return a.cupones();
		}
		Feria.Objeto o = Feria.de(clave);
		return o == null || o.espalda() || SOLO_MONEDAS.contains(clave) ? 0 : equivale(Bazar.precio(clave));
	}

	private static boolean suyo(UUID id, String clave) {
		return Aspectos.de(clave) != null ? Parcelas.cuenta(id).aspectos.contains(clave) : Parcelas.cuenta(id).feria.contains(clave);
	}

	/** Si lo tiene solo por los cupones: entonces no sale de sus manos. */
	static boolean pagado(UUID id, String clave) {
		return Parcelas.cupones().gastos.stream().anyMatch(g -> g.jugador.equals(id) && g.que.equals(clave) && !g.ganado);
	}

	/**
	 * Le ha tocado en la Calvomática algo que tenía por los cupones. No da vales, porque pagar ayudaría a conseguir otros premios: desde ahora cuenta como ganado, y el
	 * siguiente repetido ya los da. Le va igual que a quien no lo ha comprado. @return si era así
	 */
	static boolean ganar(UUID id, String clave) {
		List<Gasto> l = Parcelas.cupones().gastos.stream().filter(g -> g.jugador.equals(id) && g.que.equals(clave) && !g.ganado).toList();
		l.forEach(g -> g.ganado = true);
		if (!l.isEmpty()) {
			Parcelas.guardar();
		}
		return !l.isEmpty();
	}

	static String faltan(int n) {
		return n == 1 ? "Te falta 1 cupón." : "Te faltan " + n + " cupones.";
	}

	/** Los gasta y lo entrega. @return lo que se le contesta */
	static String comprar(ServerPlayer j, String clave) {
		int cuesta = cuesta(clave), falta = cuesta - saldo(j.getUUID());
		if (!ve(j) || cuesta == 0) {
			return "Solo se compra con monedas.";
		}
		if (suyo(j.getUUID(), clave)) {
			return "Ya es tuyo.";
		}
		if (falta > 0) {
			return faltan(falta);
		}
		Estado e = Parcelas.cupones();
		Gasto g = apunte(j, clave, cuesta);
		boolean aspecto = Aspectos.de(clave) != null;
		// Las dos cosas en la misma escritura: o constan ambas o ninguna.
		Parcelas.cambiar(j.getUUID(), c -> {
			e.gastos.add(g);
			(aspecto ? c.aspectos : c.feria).add(clave);
		});
		if (aspecto) {
			sonar(j);
		} else {
			Bazar.entregar(j, clave);
		}
		CalvosCraft.LOG.info("Cupones: {} gasta {} en {}", j.getGameProfile().name(), cuesta, clave);
		return "Compra realizada.";
	}

	private static void sonar(ServerPlayer j) {
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.2F);
	}

	// --- Las parcelas ----------------------------------------------------------------------------------------------------

	/** Los precios se han fijado en euros: la mediana, un paquete de 61,99, y la grande, 95,97. 0, la que es gratis. */
	static int cuesta(Plano.Tamano t) {
		return switch (t) {
			case PEQUENA -> 0;
			case MEDIANA -> 80;
			case GRANDE -> 115;
		};
	}

	private static Plano.Parcela parcela(String que) {
		return que.startsWith(PARCELA) ? Plano.PARCELAS.get(Integer.parseInt(que.substring(PARCELA.length())) - 1) : null;
	}

	/** El apunte de esa parcela, si la consiguió con cupones y sigue siendo suya. */
	private static Gasto gasto(UUID id, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		return t == null || !t.conCupones || !t.dueno.equals(id) ? null
			: Parcelas.cupones().gastos.reversed().stream().filter(g -> g.jugador.equals(id) && g.que.equals(PARCELA + p.id())).findFirst().orElse(null);
	}

	/** Cuántas quedan de ese tamaño para él: ninguna, si ya tiene una. */
	private static long quedan(UUID id, Plano.Tamano t) {
		return Parcelas.tiene(id, t) ? 0 : Parcelas.libres(t);
	}

	/** Por qué no se la puede quedar, o null si puede. A diferencia de con monedas, no hace falta tener antes la anterior: nadie paga por algo que no puede usar. */
	private static String pega(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		if (cuesta(p.tamano()) == 0) {
			return "La parcela pequeña es gratis.";
		}
		if (t != null && t.impagada && t.dueno.equals(j.getUUID())) {
			return null;
		}
		return !Parcelas.libre(p) ? "Esta parcela no está libre." : Parcelas.tiene(j.getUUID(), p.tamano()) ? "Ya tienes una parcela " + p.tamano().nombre + "." : null;
	}

	/** Los botones para pagarla con cupones, en la ventana de una parcela. */
	static List<ActionButton> paraParcela(ServerPlayer j, Plano.Parcela p, int ancho) {
		if (!ve(j) || pega(j, p) != null) {
			return List.of();
		}
		int cuesta = cuesta(p.tamano()), falta = cuesta - saldo(j.getUUID());
		String texto = (Parcelas.titulo(p.id()) == null ? "Comprar por " : "Recuperar por ") + cupones(cuesta);
		return falta > 0 ? List.of(boton(ICONO, "&fConseguir cupones", "&7Cuesta " + cuesta + ", desde " + euros(cuesta) + ". " + faltan(falta), ancho, orden("/cupones")))
			: List.of(boton(ICONO, "&f" + texto, "&7Son " + euros(cuesta) + ". Tienes " + cupones(saldo(j.getUUID())), ancho, orden("/cupones parcela " + p.id())));
	}

	/** Las dos que se venden, cuántas quedan y cómo elegir una. */
	private static void parcelas(ServerPlayer j, Plano.Tamano elige) {
		if (!puede(j)) {
			return;
		}
		if (elige != null) {
			Ventanas.libres(j, elige, "/cupones parcelas");
			return;
		}
		List<ActionButton> l = new ArrayList<>();
		for (Plano.Tamano t : new Plano.Tamano[] {Plano.Tamano.MEDIANA, Plano.Tamano.GRANDE}) {
			long quedan = quedan(j.getUUID(), t);
			String que = Administracion.mayuscula(t.nombre) + ", " + Ventanas.medida(t) + " · " + cupones(cuesta(t));
			l.add(boton("grass_block", (quedan == 0 ? "&7" : "&f") + que, "&7" + (Parcelas.tiene(j.getUUID(), t) ? "Ya tienes una" : quedan == 0 ? "No queda ninguna libre" : (quedan == 1 ? "Queda 1 libre" : "Quedan " + quedan + " libres") + ". Desde " + euros(cuesta(t))), 220,
				quedan == 0 ? null : orden("/cupones parcelas " + t.name().toLowerCase(Locale.ROOT))));
		}
		l.add(boton(ICONO, "&fConseguir cupones", "&7Tienes " + saldo(j.getUUID()), 220, orden("/cupones")));
		Ventanas.abrir(j, "&6&l" + PARCELAS, true, DialogAction.CLOSE, List.of(texto("&fPuedes tener una de cada tamaño. También se compran con monedas: &e¤" + Texto.numero(Plano.Tamano.MEDIANA.precio) + " &fy &e¤" + Texto.numero(Plano.Tamano.GRANDE.precio) + "&f, en ese orden.\n&7Una parcela comprada con cupones no se puede vender.")),
			List.of(), l, boton("Volver", null, 120, orden("/cupones")), 1);
	}

	/** Se comprueba al preguntar y otra vez al pagar: mientras tanto puede habérsela quedado otro. */
	private static void parcela(ServerPlayer j, Plano.Parcela p, boolean seguro) {
		if (!puede(j)) {
			return;
		}
		int cuesta = cuesta(p.tamano()), tiene = saldo(j.getUUID());
		String pega = pega(j, p);
		if (pega != null || tiene < cuesta) {
			j.sendSystemMessage(Texto.aviso("&c" + (pega != null ? pega : faltan(cuesta - tiene))));
			return;
		}
		boolean cerrada = Parcelas.titulo(p.id()) != null;
		if (!seguro) {
			Ventanas.abrir(j, "&l¿" + (cerrada ? "Recuperar" : "Comprar") + " la parcela " + p.id() + "?", true, DialogAction.CLOSE,
				List.of(texto("&fEs " + p.tamano().nombre + ", de " + p.lado() + "×" + p.lado() + ". Cuesta &e" + cupones(cuesta) + " &f(" + euros(cuesta) + ") y te " + (tiene - cuesta == 1 ? "quedará " : "quedarán ") + cupones(tiene - cuesta) + "."
					+ "\n\nNo se puede vender. Si la dejas, se elimina su contenido y los cupones no se devuelven.")), List.of(),
				List.of(Ventanas.principal(boton(ICONO, "&f&l" + (cerrada ? "Recuperar" : "Comprar") + " por " + cupones(cuesta), null, 220, orden("/cupones parcela " + p.id() + " confirmar")))), boton("Cancelar", null, 120, null), 1);
			return;
		}
		Estado e = Parcelas.cupones();
		if (cerrada) {
			Gasto g = gasto(j.getUUID(), p);
			if (g == null || g.real != e.real) { // Se consiguió en las pruebas.
				e.gastos.add(apunte(j, PARCELA + p.id(), cuesta));
			} else {
				g.impagado = false;
			}
			Parcelas.titulo(p.id()).impagada = false;
			Parcelas.guardar();
			sonar(j);
			j.sendSystemMessage(Texto.aviso("&aHas recuperado la parcela " + p.id() + ". &fYa puedes volver a construir en ella."));
		} else {
			// Se guarda todo a la vez, al asignarla: o constan las dos cosas o ninguna.
			e.gastos.add(apunte(j, PARCELA + p.id(), cuesta));
			Comandos.dar(j, p, true);
			sonar(j);
			Comandos.ir(j, p);
		}
		CalvosCraft.LOG.info("Cupones: {} gasta {} en la parcela {}", j.getGameProfile().name(), cuesta, p.id());
	}

	private static Gasto apunte(ServerPlayer j, String que, int cupones) {
		Gasto g = new Gasto();
		g.jugador = j.getUUID();
		g.que = que;
		g.cupones = cupones;
		g.cuando = Instant.now().getEpochSecond();
		g.real = Parcelas.cupones().real;
		return g;
	}

	/** La cierra sin tocar lo construido: borrarlo no tendría vuelta atrás, y una reclamación al banco se puede ganar. */
	private static void cerrar(Gasto g, Plano.Parcela p) {
		if (gasto(g.jugador, p) == g) {
			g.impagado = true;
			Parcelas.titulo(p.id()).impagada = true;
			Parcelas.guardar();
		} else {
			Parcelas.cupones().gastos.remove(g); // Ya la había dejado.
		}
	}

	/** Si le vuelven los cupones con los que pagó una parcela cerrada, la recupera. @return las que ha recuperado */
	private static List<String> recuperar(UUID id) {
		List<String> l = new ArrayList<>();
		for (Gasto g : Parcelas.cupones().gastos) {
			Plano.Parcela p = parcela(g.que);
			if (g.impagado && g.jugador.equals(id) && g.real == Parcelas.cupones().real && gasto(id, p) == g && saldo(id) >= g.cupones) {
				g.impagado = false;
				Parcelas.titulo(p.id()).impagada = false;
				l.add(nombre(g.que));
			}
		}
		if (!l.isEmpty()) {
			Parcelas.guardar();
		}
		return l;
	}

	private static String nombre(String clave) {
		Plano.Parcela p = parcela(clave);
		if (p != null) {
			return "Parcela " + p.id() + ", " + p.tamano().nombre;
		}
		Aspectos.Aspecto a = Aspectos.de(clave);
		Feria.Objeto o = Feria.de(clave);
		return a != null ? a.nombre() : o != null ? o.nombre() : clave;
	}

	// --- Lo que llega de la web --------------------------------------------------------------------------------------------

	/** Al unir una cuenta de Bedrock con la de Java, que es con la que juega desde entonces: lo que ha pagado se va con quien lo pagó. */
	static void pasar(UUID de, UUID a) {
		Estado e = Parcelas.cupones();
		Set<String> suyos = new HashSet<>();
		e.compras.values().stream().filter(c -> c.jugador.equals(de)).forEach(c -> c.jugador = a);
		for (Gasto g : List.copyOf(e.gastos)) {
			Plano.Parcela p = parcela(g.que);
			if (!g.jugador.equals(de)) {
				continue;
			}
			if (p == null) {
				suyos.add(g.que);
			} else if (gasto(de, p) == g) {
				if (Parcelas.tiene(a, p.tamano())) {
					cerrar(g, p); // Ya tiene una de ese tamaño: esta se queda en la otra cuenta, sin pagar, y le vuelven los cupones.
					e.gastos.remove(g);
					continue;
				}
				Parcelas.titulo(p.id()).dueno = a;
				Entradas.escribir(Comandos.ciudad(), p, Parcelas.nombre(a));
			}
			g.jugador = a;
		}
		Parcelas.guardar();
		if (!suyos.isEmpty()) {
			Parcelas.cambiar(de, c -> {
				c.aspectos.removeAll(suyos);
				c.feria.removeAll(suyos);
			});
			Parcelas.cambiar(a, c -> suyos.forEach(k -> (Aspectos.de(k) != null ? c.aspectos : c.feria).add(k)));
		}
	}

	private static void quitar(Gasto g) {
		Plano.Parcela p = parcela(g.que);
		if (p != null) {
			cerrar(g, p);
			return;
		}
		Parcelas.cupones().gastos.remove(g);
		if (!g.ganado && !pagado(g.jugador, g.que)) {
			Parcelas.cambiar(g.jugador, c -> (Aspectos.de(g.que) != null ? c.aspectos : c.feria).remove(g.que));
		}
	}

	/** Si debe cupones porque se le ha devuelto el dinero, pierde lo último que consiguió con ellos, hasta que cuadre. @return lo que ha perdido */
	private static List<String> cuadrar(UUID id) {
		Estado e = Parcelas.cupones();
		List<String> perdido = new ArrayList<>();
		while (saldo(id) < 0) {
			Gasto g = e.gastos.reversed().stream().filter(x -> x.real == e.real && !x.impagado && x.jugador.equals(id)).findFirst().orElse(null);
			if (g == null) {
				break;
			}
			quitar(g);
			if (!g.ganado) {
				perdido.add(nombre(g.que) + (g.impagado ? " (cerrada)" : ""));
			}
		}
		return perdido;
	}

	/** En el hilo del juego. Los avisos vienen repetidos y en cualquier orden. */
	private static void recibir(JsonObject dice) {
		Estado e = Parcelas.cupones();
		boolean real = dice.get("real").getAsBoolean(), cambia = real != e.real;
		if (cambia) {
			CalvosCraft.LOG.info("Cupones: la web cobra {}", real ? "de verdad" : "de prueba");
			for (Gasto g : List.copyOf(e.gastos)) {
				if (!g.real && real) {
					quitar(g); // Era de las pruebas de los administradores.
				}
			}
			e.real = real;
			IvyChat.repasar();
		}
		Map<UUID, Integer> nuevos = new TreeMap<>();
		Set<String> tocados = new HashSet<>(), ganados = new HashSet<>();
		for (JsonElement x : dice.getAsJsonArray("avisos")) {
			JsonObject a = x.getAsJsonObject();
			String pago = a.get("pago").getAsString();
			long cuando = a.get("cuando").getAsLong();
			switch (a.get("tipo").getAsString()) {
				case "compra" -> {
					String id = a.get("id").getAsString();
					if (e.compras.containsKey(id)) {
						continue;
					}
					Compra c = new Compra();
					c.jugador = Cuentas.titular(UUID.fromString(a.get("jugador").getAsString()));
					c.pago = pago;
					c.cupones = a.get("cupones").getAsInt();
					c.importe = a.has("importe") ? a.get("importe").getAsLong() : 0;
					c.cuando = cuando;
					c.real = a.get("real").getAsBoolean();
					e.compras.put(id, c);
					if (c.real == e.real) {
						nuevos.merge(c.jugador, quedan(e, c), Integer::sum);
					}
					CalvosCraft.LOG.info("Cupones: compra {} de {}, {} cupones", id, c.jugador, c.cupones);
				}
				case "devolucion" -> {
					Retirada r = e.retiradas.computeIfAbsent(pago, k -> new Retirada());
					long devuelto = a.get("devuelto").getAsLong();
					if (devuelto > r.devuelto) { // Viene lo devuelto hasta entonces, así que solo crece.
						r.devuelto = devuelto;
						r.total = a.get("total").getAsLong();
						tocados.add(pago);
					}
				}
				case "reclamacion" -> {
					Retirada r = e.retiradas.computeIfAbsent(pago, k -> new Retirada());
					if (cuando > r.cuando) {
						r.cuando = cuando;
						r.reclamado = a.get("devuelto").getAsLong() > 0;
						(r.reclamado ? tocados : ganados).add(pago);
					}
				}
				default -> {
				}
			}
		}
		if (nuevos.isEmpty() && tocados.isEmpty() && ganados.isEmpty() && !cambia) {
			return;
		}
		Set<UUID> pierden = new HashSet<>(), ganan = new HashSet<>();
		e.compras.values().stream().filter(c -> c.real == e.real && !nuevos.containsKey(c.jugador)).forEach(c -> {
			if (tocados.contains(c.pago)) {
				pierden.add(c.jugador);
			} else if (ganados.contains(c.pago)) {
				ganan.add(c.jugador);
			}
		});
		Parcelas.guardar();
		pierden.forEach(id -> retirado(id, false));
		ganan.stream().filter(id -> !pierden.contains(id)).forEach(id -> retirado(id, true));
		nuevos.forEach((id, n) -> {
			cuadrar(id);
			if (n > 0) {
				recibido(id, n);
			}
		});
	}

	private static void recibido(UUID id, int n) {
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		int tiene = saldo(id);
		if (j == null) {
			Buzon.dejar(id, "coleccion", "Has recibido " + cupones(n), "Tienes " + tiene + ". Úsalos en las tiendas de la ciudad", "/cupones");
			return;
		}
		sonar(j);
		if (j.containerMenu instanceof MenuEscaparate m) {
			m.alRecibir("Has recibido " + cupones(n) + ".");
		}
		j.sendSystemMessage(Texto.aviso("&aCompra recibida: " + cupones(n) + ". &fTienes &e" + tiene + "&f. ").append(Texto.boton("&e[Usar mis cupones]", "/cupones", "&7Aspectos, instrumentos, juguetes y parcelas")));
	}

	/** @param vuelven si es al revés: el banco ha dado la razón a la venta y los cupones vuelven a valer */
	private static void retirado(UUID id, boolean vuelven) {
		List<String> perdido = cuadrar(id);
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		List<String> vuelve = recuperar(id);
		String quita = (perdido.isEmpty() ? "" : " Ya no tienes: " + String.join("; ", perdido) + ".") + (vuelve.isEmpty() ? "" : " Has recuperado: " + String.join("; ", vuelve) + ".");
		String titulo = vuelven ? "Pago confirmado" : "Pago devuelto";
		CalvosCraft.LOG.info("Cupones: {} de {}; le quedan {}{}", titulo.toLowerCase(Locale.ROOT), id, saldo(id), quita);
		if (j == null) {
			Buzon.dejar(id, "coleccion", titulo, "Tienes " + cupones(saldo(id)) + "." + quita, "/cupones");
			return;
		}
		if (j.containerMenu instanceof MenuEscaparate m) {
			m.alRecibir(titulo + ".");
		}
		j.sendSystemMessage(Texto.aviso((vuelven ? "&fTu pago está confirmado y sus cupones vuelven a valer. Tienes &e" : "&fSe ha devuelto un pago y se han retirado sus cupones. Tienes &e") + cupones(saldo(id)) + "&f." + quita));
	}

	// --- La conexión con la web ----------------------------------------------------------------------------------------------

	private static byte[] firmar(String que) {
		try {
			Mac m = Mac.getInstance("HmacSHA256");
			m.init(new SecretKeySpec(SECRETO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return m.doFinal(que.getBytes(StandardCharsets.UTF_8));
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Dice a la web quién compra, sin que nadie pueda cambiarlo. */
	private static String enlace(ServerPlayer j) {
		JsonObject d = new JsonObject();
		d.addProperty("id", j.getUUID().toString());
		d.addProperty("n", j.getGameProfile().name());
		d.addProperty("c", saldo(j.getUUID()));
		d.addProperty("v", (System.currentTimeMillis() + ENLACE) / 1000);
		// Cuántas parcelas quedan para él, o -1 si ya tiene una: así la web no ofrece lo que no puede conseguir.
		d.addProperty("m", Parcelas.tiene(j.getUUID(), Plano.Tamano.MEDIANA) ? -1 : Parcelas.libres(Plano.Tamano.MEDIANA));
		d.addProperty("g", Parcelas.tiene(j.getUUID(), Plano.Tamano.GRANDE) ? -1 : Parcelas.libres(Plano.Tamano.GRANDE));
		Base64.Encoder b = Base64.getUrlEncoder().withoutPadding();
		String datos = b.encodeToString(d.toString().getBytes(StandardCharsets.UTF_8));
		return datos + "." + b.encodeToString(firmar("enlace." + datos));
	}

	/** Para quien no puede abrir un enlace desde el juego: lo escribe en la web. */
	private static String codigo(ServerPlayer j) {
		long ahora = System.currentTimeMillis();
		CODIGOS.values().removeIf(c -> c.hasta <= ahora || c.jugador.equals(j.getUUID()));
		StringBuilder s = new StringBuilder();
		for (int n = 0; n < 8; n++) {
			s.append(LETRAS.charAt(AZAR.nextInt(LETRAS.length())));
		}
		CODIGOS.put(s.toString(), new Codigo(j.getUUID(), enlace(j), ahora + CODIGO));
		return s.toString();
	}

	private static void pendiente(ServerPlayer j) {
		COMPRAN.put(j.getUUID(), System.currentTimeMillis() + PENDIENTE);
		if (fallos == 0) {
			proxima = 0;
		}
	}

	public static void cargar(MinecraftServer s) {
		CODIGOS.clear();
		COMPRAN.clear();
		proxima = repaso = repasado = contacto = 0;
		fallos = 0;
		if (!hay()) {
			if (!SECRETO.isEmpty()) {
				CalvosCraft.LOG.warn("CUPONES_SECRETO debe tener {} letras o más: los cupones quedan cerrados", SECRETO_MINIMO);
			}
			return;
		}
		http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		reloj = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("calvoscraft-cupones").factory());
		reloj.scheduleWithFixedDelay(() -> preguntar(s), 5, 1, TimeUnit.SECONDS);
	}

	/** No hay nada que guardar: lo que no se haya recogido se vuelve a pedir al arrancar. */
	public static void cerrar() {
		if (reloj != null) {
			reloj.shutdownNow();
			reloj = null;
		}
	}

	private static void preguntar(MinecraftServer s) {
		long ahora = System.currentTimeMillis();
		if (ahora < proxima) {
			return;
		}
		COMPRAN.values().removeIf(t -> t <= ahora);
		CODIGOS.values().removeIf(c -> c.hasta <= ahora);
		boolean completo = ahora >= repaso;
		JsonObject pide = new JsonObject();
		pide.addProperty("completo", completo);
		pide.addProperty("desde", repasado == 0 ? 0 : (repasado - 60 * 60_000) / 1000);
		JsonArray codigos = new JsonArray();
		CODIGOS.forEach((c, q) -> {
			JsonObject o = new JsonObject();
			o.addProperty("codigo", c);
			o.addProperty("enlace", q.enlace);
			codigos.add(o);
		});
		pide.add("codigos", codigos);
		try {
			String cuerpo = pide.toString(), t = String.valueOf(ahora / 1000);
			HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(WEB + "/cupones/juego")).timeout(Duration.ofSeconds(completo ? 30 : 10))
				.header("Content-Type", "application/json").header("X-Calvos-Firma", "t=" + t + ",v1=" + HexFormat.of().formatHex(firmar("juego." + t + "." + cuerpo)))
				.POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) {
				throw new IOException("la web ha contestado " + r.statusCode());
			}
			JsonObject dice = JsonParser.parseString(r.body()).getAsJsonObject();
			if (completo) {
				boolean bien = dice.get("completo").getAsBoolean();
				repasado = bien ? ahora : repasado;
				repaso = ahora + (bien ? REPASO : CALMA);
			}
			contacto = ahora;
			fallos = 0;
			proxima = ahora + (COMPRAN.isEmpty() ? CALMA : PRISA);
			s.execute(() -> {
				try {
					recibir(dice);
				} catch (RuntimeException e) {
					CalvosCraft.LOG.error("Cupones: no se ha entendido lo que ha contestado la web", e);
				}
			});
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (IOException | RuntimeException e) {
			if (fallos == 0) {
				CalvosCraft.LOG.warn("Cupones: sin conexión con la web ({})", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
			}
			proxima = ahora + ESPERAS[Math.min(fallos++, ESPERAS.length - 1)];
		}
	}

	// --- Las ventanas ------------------------------------------------------------------------------------------------------

	static LiteralArgumentBuilder<CommandSourceStack> ordenes(LiteralArgumentBuilder<CommandSourceStack> raiz) {
		return raiz.executes(c -> Comandos.con(c, (j, x) -> abrir(j)))
			.then(literal("codigo").executes(c -> Comandos.con(c, (j, x) -> ensenarCodigo(j))))
			.then(literal("compras").executes(c -> Comandos.con(c, (j, x) -> compras(j))))
			.then(literal("parcelas").executes(c -> Comandos.con(c, (j, x) -> parcelas(j, null)))
				.then(literal("mediana").executes(c -> Comandos.con(c, (j, x) -> parcelas(j, Plano.Tamano.MEDIANA)))).then(literal("grande").executes(c -> Comandos.con(c, (j, x) -> parcelas(j, Plano.Tamano.GRANDE)))))
			.then(literal("parcela").then(Comandos.numero().executes(c -> Comandos.desdeCasa(c, (j, x) -> parcela(j, Comandos.cual(x), false)))
				.then(literal("confirmar").executes(c -> Comandos.desdeCasa(c, (j, x) -> parcela(j, Comandos.cual(x), true))))))
			.then(comprando("usar", Taller::preguntarCupones)).then(comprando("usado", Taller::hacerCupones))
			.then(literal("estado").requires(q -> Ordenes.admin(q)).executes(c -> Comandos.con(c, (j, x) -> estado(j))));
	}

	/** Se gastan donde se venden las cosas: en la ciudad. */
	private static LiteralArgumentBuilder<CommandSourceStack> comprando(String nombre, BiConsumer<ServerPlayer, String> hacer) {
		return literal(nombre).then(argument("cual", StringArgumentType.word()).executes(c -> Comandos.desdeCasa(c, (j, x) -> {
			if (puede(j) && !Obra.impideVender(j) && !Juegos.juega(j) && Proteccion.ciudad(j)) {
				hacer.accept(j, StringArgumentType.getString(x, "cual"));
			}
		})));
	}

	private static boolean puede(ServerPlayer j) {
		if (!Sesion.iniciada(j)) {
			return false;
		}
		if (!ve(j)) {
			j.sendSystemMessage(Texto.aviso("&cLos cupones todavía no están disponibles."));
			return false;
		}
		return true;
	}

	/** Lo que tiene, el botón para comprar más y dónde se usan. */
	static void abrir(ServerPlayer j) {
		if (!puede(j)) {
			return;
		}
		int tiene = saldo(j.getUUID());
		List<ActionButton> l = new ArrayList<>();
		if (Formularios.usa(j)) {
			l.add(Ventanas.principal(boton(ICONO, "&f&lComprar cupones", "&7Con un código, en la web", 220, orden("/cupones codigo"))));
		} else {
			pendiente(j);
			l.add(Ventanas.principal(boton(ICONO, "&f&lComprar cupones", "&7Se abre la web de CalvosCraft. Pagas con Stripe", 220, Ventanas.enlace(WEB + "/cupones?j=" + enlace(j)))));
		}
		l.add(boton("calvoscraft:arma/dragon_espada", "&fAspectos de espadas y picos", "&7Fausto, en la Armería", 220, orden("/arsenal")));
		l.add(boton("calvoscraft:arma/electrica", "&fInstrumentos", "&7Lola, en Musicalvos", 220, orden("/instrumentos")));
		l.add(boton("calvoscraft:arma/pompero", "&fJuguetes", "&7Gus, en el Bazar", 220, orden("/bazar")));
		l.add(boton("grass_block", "&fParcelas", "&7Una mediana o una grande", 220, orden("/cupones parcelas")));
		if (compro(j.getUUID())) {
			l.add(boton("writable_book", "&fMis compras", "&7Lo que has comprado y en qué lo has usado", 220, orden("/cupones compras")));
		}
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, List.of(texto("&fTienes &e" + cupones(tiene) + "&f. Cada uno cuesta " + euros(1) + "; en paquete, menos.\nCámbialos por aspectos, instrumentos, juguetes y parcelas." + (Parcelas.cupones().real ? "" : "\n&7Modo de prueba: solo lo ven los administradores y no se cobra nada."))),
			List.of(), l, boton("Cerrar", null, 120, null), 1);
	}

	private static void ensenarCodigo(ServerPlayer j) {
		if (!puede(j)) {
			return;
		}
		pendiente(j);
		String c = codigo(j);
		Ventanas.abrir(j, "&6&lComprar cupones", true, DialogAction.CLOSE, List.of(
			texto("&f1. Abre esta dirección en tu navegador:\n&e&l" + WEB.replaceFirst("^https?://", "") + "/cupones\n\n&f2. Escribe este código:\n&e&l" + c.substring(0, 4) + "-" + c.substring(4)),
			texto("&fTus cupones llegarán aquí en cuanto termines el pago.\n&7El código caduca en " + CODIGO / 60_000 + " minutos.")), List.of(), List.of(), boton("Volver", null, 120, orden("/cupones")), 1);
	}

	private static String dia(long segundos) {
		return Instant.ofEpochSecond(segundos).atZone(Economia.ZONA).format(DIA);
	}

	private static void compras(ServerPlayer j) {
		if (!puede(j)) {
			return;
		}
		record Linea(long cuando, String dice) {
		}
		Estado e = Parcelas.cupones();
		List<Linea> l = new ArrayList<>();
		for (Compra c : e.compras.values()) {
			if (c.real == e.real && c.jugador.equals(j.getUUID())) {
				int fuera = c.cupones - quedan(e, c);
				l.add(new Linea(c.cuando, "&a+" + cupones(c.cupones) + (c.importe > 0 ? " &7por " + cifra(c.importe) + " euros" : "") + (fuera == 0 ? "" : fuera == c.cupones ? " &c(devuelto)" : " &c(" + fuera + " devueltos)")));
			}
		}
		for (Gasto g : e.gastos) {
			if (g.real == e.real && g.jugador.equals(j.getUUID())) {
				l.add(new Linea(g.cuando, "&f−" + cupones(g.cupones) + " &7" + nombre(g.que) + (g.impagado ? " &c(devuelta)" : "")));
			}
		}
		l.sort((a, b) -> Long.compare(b.cuando, a.cuando));
		StringBuilder s = new StringBuilder("&fTienes &e" + cupones(saldo(j.getUUID())) + "&f.\n");
		if (l.isEmpty()) {
			s.append("\n&7Aún no has comprado cupones.");
		}
		l.stream().limit(12).forEach(x -> s.append("\n&7").append(dia(x.cuando)).append("  ").append(x.dice));
		if (!l.isEmpty()) {
			s.append("\n\n&7Los recibos te llegan por correo electrónico.");
		}
		Ventanas.abrir(j, "&6&lMis compras", true, DialogAction.CLOSE, List.of(texto(s.toString())), List.of(), List.of(), boton("Volver", null, 120, orden("/cupones")), 1);
	}

	/** Para administradores: si funciona y cuánto se ha vendido. */
	private static void estado(ServerPlayer j) {
		if (!hay()) {
			j.sendSystemMessage(Texto.aviso("&cFalta CUPONES_SECRETO en el servidor: los cupones están cerrados."));
			return;
		}
		Estado e = Parcelas.cupones();
		int compras = 0;
		long cobrado = 0, devuelto = 0;
		for (Compra c : e.compras.values()) {
			if (c.real == e.real) {
				compras++;
				cobrado += c.importe;
				Retirada r = e.retiradas.get(c.pago);
				devuelto += r == null ? 0 : r.reclamado ? c.importe : r.devuelto;
			}
		}
		long hace = (System.currentTimeMillis() - contacto) / 1000;
		j.sendSystemMessage(Texto.aviso("&fCupones en modo " + (e.real ? "&areal" : "&ede prueba") + "&f. " + (contacto == 0 ? "&cSin conexión con la web." : "Última respuesta de la web: hace " + hace + " s.")
			+ "\n&fCompras: &e" + compras + "&f, por &e" + cifra(cobrado) + " euros&f. Devuelto: &e" + cifra(devuelto) + " euros&f."));
	}
}
