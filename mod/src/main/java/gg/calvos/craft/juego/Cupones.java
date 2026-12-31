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
 * Los cupones: se compran con dinero en la web (web/cupones.js) y en las tiendas se cambian por aspectos, instrumentos y juguetes. Uno cuesta un euro.
 * No se cambian por monedas, no se regalan ni se juegan, y lo que se consigue con ellos no se puede vender.
 *
 * <p>Aquí no llega nada del pago. El juego da un enlace firmado con el jugador y pregunta a la web por lo que Stripe ha confirmado; cada compra lleva su
 * identificador y se entrega una sola vez. Si se devuelve el dinero, se retiran sus cupones y, si ya estaban gastados, lo último que se consiguió con ellos.
 *
 * <p>Sin {@code CUPONES_SECRETO} no existen. Mientras la web cobre de mentira, solo los ven los administradores.
 */
public final class Cupones {
	static final String TITULO = "Cupones", ICONO = "calvoscraft:premio_cupon";
	private static final String WEB = entorno("CUPONES_WEB", "https://minecraft.calvos.gg").replaceAll("/+$", ""), SECRETO = entorno("CUPONES_SECRETO", "");
	private static final int SECRETO_MINIMO = 32;
	/** Lo que cuesta uno suelto, en céntimos: el de web/cupones.js. En paquete salen a menos, así que lo que se enseña en euros es siempre el máximo. */
	private static final int SUELTO = 99;
	/** Lo que cuesta algo de tantas monedas, de más a menos. Por debajo de la última cantidad, solo con monedas. */
	private static final int[][] EQUIVALE = {{18_000, 8}, {10_000, 5}, {7_500, 4}, {4_000, 3}, {1_800, 2}, {1_000, 1}};
	/** Los que sirven para algo más que divertirse: con dinero darían ventaja. */
	private static final Set<String> SOLO_MONEDAS = Set.of("paraguas", "pistola", "cencerro", "silbato");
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
			if (g.real == e.real && g.jugador.equals(id)) {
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
		return Lamina.CUPON + "" + n + " (" + cifra(n * SUELTO) + " €)";
	}

	/** Lo mismo para una descripción, que se escribe con la letra del juego. */
	static String enPalabras(String t) {
		return t.replaceAll(Lamina.CUPON + "1 \\((\\S+) €\\)", "1 cupón ($1 euros)").replaceAll(Lamina.CUPON + "(\\d+) \\((\\S+) €\\)", "$1 cupones ($2 euros)");
	}

	private static String cifra(long centimos) {
		return centimos / 100 + "," + (centimos % 100 < 10 ? "0" : "") + centimos % 100;
	}

	/** Lo que valen esos cupones, comprados sueltos. */
	static String euros(int n) {
		return cifra(n * SUELTO) + " euros";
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

	/** Lo que cuesta un aspecto, un instrumento o un juguete, o 0 si no se vende por cupones. */
	static int cuesta(String clave) {
		Aspectos.Aspecto a = Aspectos.de(clave);
		if (a != null) {
			return a.cupones();
		}
		Feria.Objeto o = Feria.de(clave);
		return o == null || o.clase() == Feria.Clase.ESPALDA || SOLO_MONEDAS.contains(clave) ? 0 : equivale(Bazar.precio(clave));
	}

	private static boolean suyo(UUID id, String clave) {
		return Aspectos.de(clave) != null ? Parcelas.cuenta(id).aspectos.contains(clave) : Parcelas.cuenta(id).feria.contains(clave);
	}

	/** Si lo consiguió con cupones: entonces no sale de sus manos. */
	static boolean pagado(UUID id, String clave) {
		return Parcelas.cupones().gastos.stream().anyMatch(g -> g.jugador.equals(id) && g.que.equals(clave));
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
		Gasto g = new Gasto();
		g.jugador = j.getUUID();
		g.que = clave;
		g.cupones = cuesta;
		g.cuando = Instant.now().getEpochSecond();
		g.real = e.real;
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

	private static String nombre(String clave) {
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
		e.gastos.stream().filter(g -> g.jugador.equals(de)).forEach(g -> {
			g.jugador = a;
			suyos.add(g.que);
		});
		if (!suyos.isEmpty()) {
			Parcelas.cambiar(de, c -> {
				c.aspectos.removeAll(suyos);
				c.feria.removeAll(suyos);
			});
			Parcelas.cambiar(a, c -> suyos.forEach(k -> (Aspectos.de(k) != null ? c.aspectos : c.feria).add(k)));
		}
	}

	private static void quitar(Gasto g) {
		Parcelas.cupones().gastos.remove(g);
		if (!pagado(g.jugador, g.que)) {
			Parcelas.cambiar(g.jugador, c -> (Aspectos.de(g.que) != null ? c.aspectos : c.feria).remove(g.que));
		}
	}

	/** Si debe cupones porque se le ha devuelto el dinero, pierde lo último que consiguió con ellos, hasta que cuadre. @return lo que ha perdido */
	private static List<String> cuadrar(UUID id) {
		Estado e = Parcelas.cupones();
		List<String> perdido = new ArrayList<>();
		while (saldo(id) < 0) {
			Gasto g = e.gastos.reversed().stream().filter(x -> x.real == e.real && x.jugador.equals(id)).findFirst().orElse(null);
			if (g == null) {
				break;
			}
			quitar(g);
			perdido.add(nombre(g.que));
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
		Set<String> tocados = new HashSet<>();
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
						tocados.add(pago);
					}
				}
				default -> {
				}
			}
		}
		if (nuevos.isEmpty() && tocados.isEmpty() && !cambia) {
			return;
		}
		Set<UUID> pierden = new HashSet<>();
		e.compras.values().stream().filter(c -> tocados.contains(c.pago) && c.real == e.real && !nuevos.containsKey(c.jugador)).forEach(c -> pierden.add(c.jugador));
		Parcelas.guardar();
		pierden.forEach(Cupones::retirado);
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
		j.sendSystemMessage(Texto.aviso("&aCompra recibida: " + cupones(n) + ". &fTienes &e" + tiene + "&f. ").append(Texto.boton("&e[Usar mis cupones]", "/cupones", "&7Aspectos, instrumentos y juguetes")));
	}

	private static void retirado(UUID id) {
		List<String> perdido = cuadrar(id);
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		String quita = perdido.isEmpty() ? "" : " Ya no tienes: " + String.join(", ", perdido) + ".";
		CalvosCraft.LOG.info("Cupones: devolución a {}; le quedan {}{}", id, saldo(id), quita);
		if (j == null) {
			Buzon.dejar(id, "coleccion", "Pago devuelto", "Tienes " + cupones(saldo(id)) + "." + quita, "/cupones");
			return;
		}
		if (j.containerMenu instanceof MenuEscaparate m) {
			m.alRecibir("Pago devuelto.");
		}
		j.sendSystemMessage(Texto.aviso("&fSe ha devuelto un pago y se han retirado sus cupones. Tienes &e" + cupones(saldo(id)) + "&f." + quita));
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
		l.add(boton("calvoscraft:arma/guitarra", "&fInstrumentos", "&7Lola, en Musicalvos", 220, orden("/instrumentos")));
		l.add(boton("calvoscraft:arma/pompero", "&fJuguetes", "&7Gus, en el Bazar", 220, orden("/bazar")));
		if (compro(j.getUUID())) {
			l.add(boton("writable_book", "&fMis compras", "&7Lo que has comprado y en qué lo has usado", 220, orden("/cupones compras")));
		}
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, List.of(texto("&fTienes &e" + cupones(tiene) + "&f. Cada cupón cuesta " + euros(1) + "; en paquete, menos.\nCámbialos por aspectos, instrumentos y juguetes." + (Parcelas.cupones().real ? "" : "\n&7Modo de prueba: solo lo ven los administradores y no se cobra nada."))),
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
				l.add(new Linea(g.cuando, "&f−" + cupones(g.cupones) + " &7" + nombre(g.que)));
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
