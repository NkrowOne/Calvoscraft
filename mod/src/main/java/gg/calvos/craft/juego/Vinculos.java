package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.cifras;
import static gg.calvos.craft.juego.Ventanas.con;
import static gg.calvos.craft.juego.Ventanas.discreto;
import static gg.calvos.craft.juego.Ventanas.enlace;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.juego.Ventanas.Cifra;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * La cuenta de Discord de cada jugador: {@code /discord}. Al vincularla recibe el rol Minecrafter, 600 monedas una sola vez y los avisos que elija
 * por mensaje privado de Ivy. El vínculo lo guarda Ivy, que es quien habla con Discord; aquí hay una copia que llega por {@link Central}.
 * El premio lo decide el juego: una vez por jugador y una vez por cuenta de Discord, aunque después se desvinculen.
 */
public final class Vinculos {
	static final int PREMIO = 600;
	static final String MOTIVO = "Vincular Discord";
	private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
	private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.of("es", "ES"));
	private static final long MINUTO = 60_000, HORA = 60 * MINUTO, UN_DIA = 24 * HORA;
	/** Una cuenta de Discord recién creada tiene que cumplir estos días para cobrar: así no se hacen a docenas. */
	private static final long RECIENTE = 7 * UN_DIA;
	/** El principio del tiempo para Discord, que va dentro de cada identificador. */
	private static final long DISCORD = 1_420_070_400_000L;

	/** Los que se pueden elegir. Son los mismos que en Ivy (src/calvoscraft/vinculos.js). */
	enum Aviso {
		BASE("Ataques a tu base", "Cuando entra un intruso, la piratean o necesita atención"),
		BUZON("Ventas, paquetes y monedas", "Lo que recibes mientras no juegas"),
		EVENTOS("Eventos a punto de empezar", "Torneo, asalto, caza y concurso");

		final String nombre, explica;

		Aviso(String nombre, String explica) {
			this.nombre = nombre;
			this.explica = explica;
		}

		String clave() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	/** Lo guarda Gson en la cuenta de cada jugador. */
	static final class Enlace {
		String id, nombre;
		/** Si tiene el rol, y si Discord no deja que Ivy le escriba. */
		boolean rol, cerrado;
		Set<String> avisos = new TreeSet<>();
	}

	/** Quién ha pedido un código y hasta cuándo vale: al terminar se le enseña en una ventana. */
	private static final Map<UUID, Long> ESPERAN = new HashMap<>();
	/** Los asaltos que ya tienen su mensaje en Discord: allí se cuenta también cómo acaban, aunque el dueño haya entrado. */
	private static final Set<String> CONTADOS = new HashSet<>();

	private Vinculos() {
	}

	private static Enlace de(UUID id) {
		return Parcelas.cuenta(id).discord;
	}

	private static boolean quiere(UUID id, Aviso cual) {
		Enlace e = de(id);
		return e != null && e.rol && !e.cerrado && e.avisos.contains(cual.clave());
	}

	/** Para los menús: con qué cuenta está vinculado, o null. */
	static String nombre(UUID id) {
		Enlace e = de(id);
		return e == null ? null : e.nombre;
	}

	/** Si todavía puede cobrar por vincularla. */
	static boolean premioPendiente(UUID id) {
		return Central.conectada() && de(id) == null && !Parcelas.cuenta(id).premioDiscord;
	}

	// ---- Lo que llega de Ivy ----

	/** Un vínculo que ha cambiado. Puede llegar repetido. */
	static void aplicar(JsonObject o) {
		UUID id = UUID.fromString(o.get("uuid").getAsString());
		String discord = o.get("discord").getAsString();
		Enlace antes = de(id);
		if (!o.get("activo").getAsBoolean()) {
			if (antes != null && antes.id.equals(discord)) {
				Parcelas.cambiar(id, c -> c.discord = null);
			}
			return;
		}
		Enlace e = new Enlace();
		e.id = discord;
		e.nombre = o.get("nombre").getAsString();
		e.rol = o.get("rol").getAsBoolean();
		e.cerrado = o.get("cerrado").getAsBoolean();
		for (Map.Entry<String, JsonElement> a : o.getAsJsonObject("avisos").entrySet()) {
			if (a.getValue().getAsBoolean()) {
				e.avisos.add(a.getKey());
			}
		}
		Parcelas.cambiar(id, c -> c.discord = e);
		if (antes == null || !antes.id.equals(discord)) {
			vinculada(id, e);
		}
	}

	/** Lo que se le dice a quien todavía no puede cobrar, o null. */
	private static String espera(UUID id, Enlace e) {
		return Parcelas.cuenta(id).premioDiscord || Parcelas.premiosDiscord().contains(e.id) || cumple(e) <= System.currentTimeMillis() ? null
			: "Tu cuenta de Discord es muy reciente: recibirás &e¤" + PREMIO + " &fel " + DIA.format(Instant.ofEpochMilli(cumple(e)).atZone(MADRID)) + ".";
	}

	private static void vinculada(UUID id, Enlace e) {
		boolean cobra = premiar(id, e);
		boolean espera = ESPERAN.getOrDefault(id, 0L) > System.currentTimeMillis();
		ESPERAN.remove(id);
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (j == null) {
			return;
		}
		String resto = cobra || Parcelas.cuenta(id).premioDiscord ? null
			: Parcelas.premiosDiscord().contains(e.id) ? "Esta cuenta de Discord ya recibió la recompensa con otro jugador." : espera(id, e);
		if (!espera || Combate.enCombate(j) || !Sesion.iniciada(j)) {
			j.sendSystemMessage(Texto.aviso("&aTu cuenta de Discord, &b" + e.nombre + "&a, ya está vinculada" + (cobra ? ". &fHas recibido &e¤" + PREMIO : resto != null ? ". &f" + resto : "")));
			return;
		}
		List<DialogBody> cuerpo = new ArrayList<>();
		cuerpo.add(cobra ? cifras(new Cifra("Has recibido", "¤" + PREMIO).con("tesoro"), new Cifra("Discord", e.nombre)) : cifras(new Cifra("Discord", e.nombre)));
		cuerpo.add(texto((resto != null ? "&f" + resto + "\n\n" : "") + "&fIvy te avisará por mensaje privado de lo que elijas."));
		Ventanas.abrir(
			j, "&lCuenta vinculada", true, DialogAction.CLOSE, cuerpo, List.of(),
			List.of(principal(boton("bell", "&a&lElegir avisos", null, 220, orden("/discord")))), boton("Cerrar", null, 100, null), 1
		);
	}

	/** Las monedas, si le tocan ahora. @return si las ha cobrado */
	private static boolean premiar(UUID id, Enlace e) {
		if (Parcelas.cuenta(id).premioDiscord || Parcelas.premiosDiscord().contains(e.id) || cumple(e) > System.currentTimeMillis()) {
			return false;
		}
		Parcelas.premiosDiscord().add(e.id);
		Parcelas.cambiar(id, c -> {
			c.premioDiscord = true;
			c.monedas += PREMIO;
			Parcelas.anotar(MOTIVO, PREMIO);
		});
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (j != null) {
			Mercado.asentar(j);
			j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.2F);
		} else {
			Parcelas.cambiar(id, c -> c.avisos.add("&fHas recibido &e¤" + PREMIO + " &fpor vincular tu cuenta de Discord"));
		}
		return true;
	}

	/** Cuándo tiene edad para cobrar. */
	private static long cumple(Enlace e) {
		try {
			return (Long.parseUnsignedLong(e.id) >>> 22) + DISCORD + RECIENTE;
		} catch (NumberFormatException x) {
			return 0;
		}
	}

	public static void tick(MinecraftServer s) {
		Central.tick(s);
		if (s.getTickCount() % 1200 == 0) {
			sinRiesgo(() -> pendientes(s));
		}
	}

	/** Los que ya pueden cobrar: su cuenta de Discord era muy reciente, o no estaban conectados. */
	private static void pendientes(MinecraftServer s) {
		ESPERAN.values().removeIf(hasta -> hasta <= System.currentTimeMillis());
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Enlace e = de(j.getUUID());
			if (e != null && Sesion.iniciada(j) && premiar(j.getUUID(), e)) {
				j.sendSystemMessage(Texto.aviso("&fHas recibido &e¤" + PREMIO + " &fpor vincular tu cuenta de Discord"));
			}
		}
	}

	/** Al unir la cuenta de Bedrock con la de Java, el Discord pasa a la que se va a usar y el premio cuenta para las dos. */
	static void unir(UUID bedrock, UUID java, String nombre) {
		boolean cobrado = Parcelas.cuenta(bedrock).premioDiscord || Parcelas.cuenta(java).premioDiscord;
		if (cobrado) {
			Parcelas.cambiar(bedrock, c -> c.premioDiscord = true);
			Parcelas.cambiar(java, c -> c.premioDiscord = true);
		}
		if (de(bedrock) != null && de(java) == null) {
			JsonObject d = new JsonObject();
			d.addProperty("de", bedrock.toString());
			d.addProperty("a", java.toString());
			d.addProperty("nombre", nombre);
			Central.avisar("vinculo:trasladar", "vinculo:trasladar:" + bedrock + ":" + System.currentTimeMillis(), d, System.currentTimeMillis() + 30 * UN_DIA);
		}
	}

	// ---- Las ventanas ----

	static void abrir(ServerPlayer j) {
		Enlace e = de(j.getUUID());
		if (e != null) {
			vinculado(j, e);
			return;
		}
		boolean cobra = premioPendiente(j.getUUID());
		List<DialogBody> cuerpo = new ArrayList<>();
		if (cobra) {
			cuerpo.add(cifras(new Cifra("Recompensa", "¤" + PREMIO).con("tesoro"), new Cifra("Rol en Discord", "Minecrafter")));
		}
		List<ActionButton> botones = new ArrayList<>();
		if (Central.conectada()) {
			cuerpo.add(texto("&fVincula tu cuenta con la del juego y entra en nuestro Discord" + (cobra ? "" : " con el rol &bMinecrafter&f") + ". Ivy te avisará por mensaje privado si atacan tu base."));
			botones.add(principal(con(boton("&a&lVincular mi cuenta de Discord", null, 220, orden("/discord vincular")), "imagen=discord")));
		} else {
			cuerpo.add(texto("&fHabla con los demás jugadores, resuelve tus dudas y recibe el rol &bMinecrafter&f."));
			botones.add(principal(entrar("Entrar en Discord")));
		}
		Ventanas.abrir(j, "&lDiscord", true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", null, 100, null), 1);
	}

	private static ActionButton entrar(String como) {
		return con(boton("&a&l" + como, null, 220, enlace(CalvosEnlaces.DISCORD)), "imagen=discord");
	}

	private static void vinculado(ServerPlayer j, Enlace e) {
		List<ActionButton> botones = new ArrayList<>();
		String falta = espera(j.getUUID(), e), t = (falta == null ? "" : "&f" + falta + "\n\n") + "&fElige de qué te avisa Ivy por mensaje privado:";
		if (!e.rol) {
			t = "&eYa no tienes el rol Minecrafter, así que no recibes avisos. &fPulsa «Recuperar el rol» para volver a tenerlo.";
			botones.add(principal(entrar("Recuperar el rol")));
		} else if (e.cerrado) {
			t = "&eDiscord no permite que Ivy te escriba. &fEn Discord, abre los ajustes de privacidad del servidor, activa los mensajes directos y pulsa «Probar de nuevo».";
			botones.add(principal(boton("&a&lProbar de nuevo", null, 220, orden("/discord probar"))));
		} else {
			for (Aviso a : Aviso.values()) {
				boolean puesto = e.avisos.contains(a.clave());
				botones.add(boton(puesto ? "lime_dye" : "gray_dye", (puesto ? "&a" : "&7") + a.nombre + ": " + (puesto ? "sí" : "no"), "&7" + a.explica, 220, orden("/discord avisos " + a.clave())));
			}
		}
		botones.add(discreto(boton("&cDesvincular", "&7Pide confirmación", 220, orden("/discord desvincular"))));
		Ventanas.abrir(
			j, "&lDiscord", true, DialogAction.CLOSE, List.of(cifras(new Cifra("Cuenta vinculada", e.nombre), new Cifra("Rol", e.rol ? "Minecrafter" : "Ninguno")), texto(t)), List.of(),
			botones, boton("Cerrar", null, 100, null), 1
		);
	}

	/** Pide el código a Ivy y lo enseña. */
	static void vincular(ServerPlayer j) {
		if (de(j.getUUID()) != null || !Central.conectada()) {
			abrir(j);
			return;
		}
		JsonObject c = new JsonObject();
		c.addProperty("uuid", j.getUUID().toString());
		c.addProperty("nombre", j.getGameProfile().name());
		c.addProperty("premio", premioPendiente(j.getUUID()) ? PREMIO : 0);
		String cara = cara(j);
		if (cara != null) {
			c.addProperty("textura", cara);
		}
		UUID id = j.getUUID();
		Consumer<Runnable> luego = Camino.luego(j);
		Central.llamar("vincular", c, (que, r) -> {
			ServerPlayer ahora = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			if (ahora == null) {
				return;
			}
			if (que == 200 && r.has("codigo")) {
				long hasta = r.get("caduca").getAsLong();
				ESPERAN.put(id, hasta);
				Central.vinculando(hasta);
				luego.accept(() -> codigo(ahora, r.get("codigo").getAsString()));
			} else if (que == 409) {
				// Ivy ya lo tiene vinculado y aquí todavía no ha llegado.
				Central.vinculando(System.currentTimeMillis() + MINUTO);
				ahora.sendSystemMessage(Texto.aviso("&fTu cuenta ya está vinculada. Espera unos segundos y vuelve a escribir &e/discord"));
			} else {
				ahora.sendSystemMessage(Texto.aviso("&cAhora no se puede vincular Discord. &fInténtalo de nuevo dentro de unos minutos"));
			}
		});
	}

	private static void codigo(ServerPlayer j, String c) {
		String suelto = c.substring(0, 3) + " " + c.substring(3), pagina = CalvosEnlaces.WEB + "/vincular";
		boolean toca = Formularios.usa(j);
		List<ActionButton> botones = new ArrayList<>();
		if (!toca) {
			botones.add(principal(boton("&a&lAbrir la página", "&7Se abre en tu navegador", 220, enlace(pagina + "/" + c))));
		}
		botones.add(boton("Cerrar", null, 120, null));
		Ventanas.abrir(
			j, "&lVincular Discord", true, DialogAction.CLOSE,
			List.of(
				cifras(new Cifra("Tu código", suelto), new Cifra("Caduca en", "15 minutos")),
				texto(
					(toca ? "&f1. En el navegador, entra en &b" + pagina.replace("https://", "") + "&f.\n2. Escribe tu código.\n3. Continúa con Discord." : "&f1. Abre la página y comprueba que aparece tu nombre.\n2. Continúa con Discord.")
						+ "\n\n&7No le des el código a nadie."
				)
			),
			List.of(), botones, null, 1
		);
	}

	/** La dirección de su skin, para que en la página vea su cara, o null. */
	private static String cara(ServerPlayer j) {
		var t = j.getGameProfile().properties().get("textures").stream().findFirst().orElse(null);
		if (t == null) {
			return null;
		}
		try {
			return JsonParser.parseString(new String(Base64.getDecoder().decode(t.value()), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString();
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** Si quiere ese aviso por Discord; null si no se le puede enviar ninguno. */
	static Boolean elegido(ServerPlayer j, Aviso cual) {
		Enlace e = de(j.getUUID());
		return e == null || !e.rol || e.cerrado ? null : e.avisos.contains(cual.clave());
	}

	static void cambiar(ServerPlayer j, Aviso cual) {
		elegir(j, cual);
		abrir(j);
	}

	/** Lo activa o lo quita, también en Ivy. */
	static void elegir(ServerPlayer j, Aviso cual) {
		Enlace e = de(j.getUUID());
		if (e != null) {
			Parcelas.cambiar(j.getUUID(), c -> {
				if (!e.avisos.remove(cual.clave())) {
					e.avisos.add(cual.clave());
				}
			});
			JsonObject avisos = new JsonObject();
			avisos.addProperty(cual.clave(), e.avisos.contains(cual.clave()));
			JsonObject d = de(j);
			d.add("avisos", avisos);
			Central.avisar("vinculo:avisos", "vinculo:avisos:" + UUID.randomUUID(), d, System.currentTimeMillis() + 30 * UN_DIA);
		}
	}

	private static JsonObject de(ServerPlayer j) {
		JsonObject d = new JsonObject();
		d.addProperty("uuid", j.getUUID().toString());
		return d;
	}

	static void probar(ServerPlayer j) {
		Enlace e = de(j.getUUID());
		if (e == null || !e.cerrado) {
			abrir(j);
			return;
		}
		long ahora = System.currentTimeMillis();
		Central.avisar("vinculo:probar", "vinculo:probar:" + j.getUUID() + ":" + ahora / 10_000, de(j), ahora + 5 * MINUTO);
		Central.vinculando(ahora + MINUTO);
		j.sendSystemMessage(Texto.aviso("&fIvy te ha enviado un mensaje por Discord. Si no lo recibes en un minuto, revisa los ajustes de privacidad"));
	}

	static void preguntarDesvincular(ServerPlayer j) {
		Enlace e = de(j.getUUID());
		if (e == null) {
			abrir(j);
			return;
		}
		Ventanas.abrir(
			j, "&l¿Seguro que quieres desvincular Discord?", true, DialogAction.CLOSE,
			List.of(texto("&fDejarás de recibir los avisos en &b" + e.nombre + "&f. Conservas el rol y tus monedas.")), List.of(),
			List.of(boton("&fNo, mantenerla", null, 220, orden("/discord")), boton("&cSí, desvincular", null, 220, orden("/discord desvincular confirmar"))), null, 1
		);
	}

	static void desvincular(ServerPlayer j) {
		if (de(j.getUUID()) != null) {
			Parcelas.cambiar(j.getUUID(), c -> c.discord = null);
			Central.avisar("vinculo:quitar", "vinculo:quitar:" + j.getUUID() + ":" + System.currentTimeMillis(), de(j), System.currentTimeMillis() + 30 * UN_DIA);
			j.sendSystemMessage(Texto.aviso("&aCuenta de Discord desvinculada"));
		}
	}

	// ---- Los avisos ----

	/**
	 * Lo que pasa en una base, para su dueño cuando no está jugando. Nunca lleva las coordenadas.
	 * @param asalto los de un mismo asalto salen en un solo mensaje, que se va actualizando; null si es otra cosa
	 * @param fase intruso, empieza, abierta, falla, termina, flechas, caducara o caducada: los textos están en Ivy (src/calvoscraft/avisos.js)
	 * @param id el mismo no se repite; en un asalto basta con el suyo
	 */
	private static void base(UUID dueno, String asalto, String fase, String id, long dura, JsonObject datos) {
		boolean contado = asalto != null && CONTADOS.contains(asalto);
		if (fase.equals("falla") || fase.equals("termina")) {
			CONTADOS.remove(asalto);
		}
		// A quien está jugando se lo dice el juego.
		if (!quiere(dueno, Aviso.BASE) || !contado && CalvosCraft.servidor().getPlayerList().getPlayer(dueno) != null) {
			return;
		}
		if (fase.equals("empieza") || fase.equals("abierta")) {
			CONTADOS.add(asalto);
		}
		datos.addProperty("dueno", dueno.toString());
		datos.addProperty("fase", fase);
		if (asalto != null) {
			datos.addProperty("asalto", asalto);
		}
		Central.avisar("base", "base:" + (id != null ? id : asalto) + ":" + fase, datos, System.currentTimeMillis() + dura);
	}

	/** Avisar es un extra: si falla, se anota y el juego sigue. */
	static void sinRiesgo(Runnable que) {
		try {
			que.run();
		} catch (RuntimeException e) {
			CalvosCraft.LOG.error("No se ha podido avisar por Discord", e);
		}
	}

	private static JsonObject pirata(UUID quien) {
		JsonObject d = new JsonObject();
		d.addProperty("pirata", Parcelas.nombre(quien));
		d.addProperty("pilas", Pirateo.BOTIN);
		return d;
	}

	/** Las torretas disparan a alguien. Los de la misma hora van en un solo mensaje. */
	static void intruso(UUID dueno, UUID quien) {
		sinRiesgo(() -> {
			JsonObject d = pirata(quien);
			long ahora = System.currentTimeMillis();
			d.addProperty("cuando", ahora);
			base(dueno, "intruso:" + dueno, "intruso", dueno + ":" + ahora, HORA, d);
		});
	}

	static void pirateo(UUID dueno, UUID quien, String asalto, String fase) {
		sinRiesgo(() -> base(dueno, asalto, fase, null, fase.equals("empieza") ? 2 * MINUTO : UN_DIA, pirata(quien)));
	}

	static void abierta(UUID dueno, UUID quien, String asalto, int segundos) {
		sinRiesgo(() -> {
			JsonObject d = pirata(quien);
			d.addProperty("hasta", System.currentTimeMillis() + segundos * 1000L);
			base(dueno, asalto, "abierta", null, segundos * 1000L, d);
		});
	}

	static void termina(UUID dueno, UUID quien, String asalto, List<net.minecraft.network.chat.Component> botin) {
		sinRiesgo(() -> {
			JsonObject d = pirata(quien);
			JsonArray l = new JsonArray();
			botin.forEach(b -> l.add(Formularios.enEspanol(b)));
			d.add("botin", l);
			base(dueno, asalto, "termina", null, UN_DIA, d);
		});
	}

	/** Ya lo lee todo aquí: lo que Ivy tuviera guardado para enviárselo por la mañana deja de hacer falta. */
	static void entra(ServerPlayer j) {
		sinRiesgo(() -> {
			if (de(j.getUUID()) != null) {
				long ahora = System.currentTimeMillis();
				Central.avisar("vinculo:entra", "vinculo:entra:" + j.getUUID() + ":" + ahora, de(j), ahora + 12 * HORA);
			}
		});
	}

	/** Sin flechas y sin el dueño delante. */
	static void sinFlechas(UUID dueno) {
		sinRiesgo(() -> base(dueno, null, "flechas", dueno + ":" + System.currentTimeMillis() / HORA, UN_DIA, new JsonObject()));
	}

	/** Va a perder la protección por no entrar. */
	static void caducara(UUID dueno, long visto, long cuando) {
		JsonObject d = new JsonObject();
		d.addProperty("hasta", cuando);
		sinRiesgo(() -> base(dueno, null, "caducara", dueno + ":" + visto, UN_DIA, d));
	}

	static void caducada(UUID dueno, long visto) {
		sinRiesgo(() -> base(dueno, null, "caducada", dueno + ":" + visto, 3 * UN_DIA, new JsonObject()));
	}

	/** Lo que se le deja en la campana mientras no está. */
	static void buzon(UUID id, String titulo, String detalle) {
		sinRiesgo(() -> {
			if (quiere(id, Aviso.BUZON)) {
				JsonObject d = new JsonObject();
				d.addProperty("dueno", id.toString());
				d.addProperty("titulo", Formularios.enEspanol(Texto.de(titulo)));
				d.addProperty("detalle", Formularios.enEspanol(Texto.de(detalle)));
				Central.avisar("buzon", "buzon:" + UUID.randomUUID(), d, System.currentTimeMillis() + 12 * HORA);
			}
		});
	}
}
