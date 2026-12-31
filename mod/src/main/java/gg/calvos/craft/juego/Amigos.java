package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AmigosPayload;
import gg.calvos.craft.red.AvisoMapaPayload;
import gg.calvos.craft.red.GentePayload;
import gg.calvos.craft.red.GentePayload.Persona;
import gg.calvos.craft.red.GentePayload.Trato;
import gg.calvos.craft.red.PeticionPayload;
import gg.calvos.craft.red.PideGentePayload;
import gg.calvos.craft.red.SitioPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Los amigos: añadirlos y quitarlos, dónde están, y los sitios del mapa que se envían entre ellos. En los mapas de Xaero de quien lleva el
 * modpack solo se ven quienes se han añadido el uno al otro: añadir a alguien no basta para saber dónde está. Las posiciones salen de aquí
 * ya filtradas; el cliente no recibe las que no puede enseñar. Los sitios los ve solo quien los recibe: no pasan por el chat de todos.
 */
public final class Amigos {
	private static final int CADA = 10;
	private static final AmigosPayload NADIE = new AmigosPayload(List.of());
	/** Lo último que recibió cada uno: solo se manda si cambia algo. */
	private static final Map<UUID, AmigosPayload> ENVIADO = new HashMap<>();
	private static final Map<UUID, GentePayload> GENTE = new HashMap<>();
	/** Cuántos resultados de una búsqueda caben en el panel del mapa. */
	private static final int HALLADOS = 12;
	/** Lo que se atiende a cada uno en ese tiempo, en tics: de sobra para escribir un nombre, y poco para saturar el servidor. */
	private static final int RATO = 40, POR_RATO = 16;
	/** Desde qué tic se cuenta y cuántas van. */
	private static final Map<UUID, int[]> PEDIDAS = new HashMap<>();
	/** Quitar y volver a añadir a alguien no le repite el aviso hasta pasado este tiempo. */
	private static final int REPETIR = 5 * 60 * 20;
	private static final Map<String, Integer> AVISADOS = new HashMap<>();
	/** Entre dos envíos de un sitio, y lo que dura su tarjeta. */
	private static final int ENTRE_SITIOS = 3 * 20, TARJETA = 60 * 20;
	private static final Map<UUID, Integer> ENVIO = new HashMap<>();
	/** De quien los ha recibido: el último sitio de cada amigo, hasta que sale del servidor. */
	private static final Map<UUID, Map<UUID, SitioPayload>> SITIOS = new HashMap<>();
	private static final int NOMBRE = 32;
	/** Quién ha añadido a cada uno. Se rehace como mucho cada dos segundos, y solo si alguien tiene el mapa abierto. */
	private static Map<UUID, Set<UUID>> anadidos = Map.of();
	private static int anadidosHasta;

	private Amigos() {
	}

	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(GentePayload.TYPE, GentePayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AvisoMapaPayload.TYPE, AvisoMapaPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SitioPayload.TYPE, SitioPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PideGentePayload.TYPE, PideGentePayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SitioPayload.TYPE, SitioPayload.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(PideGentePayload.TYPE, (p, ctx) -> ctx.server().execute(() -> atender(ctx.player(), p)));
		ServerPlayNetworking.registerGlobalReceiver(SitioPayload.TYPE, (p, ctx) -> ctx.server().execute(() -> enviar(ctx.player(), p)));
	}

	public static void olvidar(UUID id) {
		ENVIADO.remove(id);
		GENTE.remove(id);
		SITIOS.remove(id);
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	public static boolean mutuos(UUID uno, UUID otro) {
		return Parcelas.esAmigo(uno, otro) && Parcelas.esAmigo(otro, uno);
	}

	/** Lleva el modpack con esta función: a los demás no hay que hablarles de un minimapa que no tienen. */
	static boolean conMapa(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, AmigosPayload.TYPE);
	}

	/** Quien se oculta tampoco ve a los demás. */
	static void ocultar(ServerPlayer j, boolean oculto) {
		Parcelas.cambiar(j.getUUID(), c -> c.ocultoEnMapa = oculto);
	}

	static boolean oculto(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).ocultoEnMapa;
	}

	/** Si cada uno puede saber dónde está el otro: se han añadido los dos y ninguno se oculta. */
	static boolean seVen(ServerPlayer uno, ServerPlayer otro) {
		return !oculto(uno) && !oculto(otro) && visibles(uno).contains(otro.getUUID()) && visibles(otro).contains(uno.getUUID());
	}

	/** A quién ha añadido, sin aquellos de los que se esconde. */
	private static Set<UUID> visibles(ServerPlayer j) {
		Set<UUID> ids = Parcelas.idsDeAmigos(j.getUUID());
		ids.removeAll(Parcelas.cuenta(j.getUUID()).escondidos);
		return ids;
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0 || servidor.getPlayerCount() == 0) {
			return;
		}
		List<ServerPlayer> todos = servidor.getPlayerList().getPlayers();
		Map<UUID, Set<UUID>> visibles = todos.stream().filter(j -> Sesion.iniciada(j) && !oculto(j)).collect(Collectors.toMap(ServerPlayer::getUUID, Amigos::visibles));
		for (ServerPlayer j : todos) {
			if (!conMapa(j)) {
				continue;
			}
			List<AmigosPayload.Amigo> ve = new ArrayList<>();
			for (UUID id : visibles.getOrDefault(j.getUUID(), Set.of())) {
				ServerPlayer amigo = servidor.getPlayerList().getPlayer(id);
				if (amigo != null && amigo != j && visibles.getOrDefault(id, Set.of()).contains(j.getUUID()) && localizable(amigo, j)) {
					ve.add(new AmigosPayload.Amigo(id, amigo.level().dimension(), amigo.getBlockX(), amigo.getBlockY(), amigo.getBlockZ()));
				}
			}
			AmigosPayload p = ve.isEmpty() ? NADIE : new AmigosPayload(ve);
			AmigosPayload antes = ENVIADO.put(j.getUUID(), p);
			if (!p.equals(antes == null ? NADIE : antes)) {
				ServerPlayNetworking.send(j, p);
			}
		}
	}

	/** Ni en un combate, ni en una partida, ni a quien no se deja ver: administradores ocultos, espectadores y pociones de invisibilidad. */
	static boolean localizable(ServerPlayer amigo, ServerPlayer para) {
		return amigo.isAlive() && !amigo.isSpectator() && !amigo.isInvisible() && amigo.broadcastToPlayer(para)
			&& amigo.level().dimension() != CalvosCraft.LIMBO && !Juegos.juega(amigo) && !Combate.enCombate(amigo);
	}

	// ---- Añadir y quitar ----

	/** @return lo que se le dice a quien añade: por el chat o, desde el mapa, sobre él */
	static String anadir(ServerPlayer j, UUID id) {
		String nombre = Parcelas.nombre(id), yo = j.getGameProfile().name();
		if (id.equals(j.getUUID())) {
			return "&eTú ya tienes permiso para construir.";
		}
		boolean nuevo = !Parcelas.esAmigo(j.getUUID(), id);
		Parcelas.cambiar(j.getUUID(), c -> c.descartados.remove(id));
		Parcelas.ponerAmigo(j.getUUID(), id);
		anadidosHasta = 0;
		boolean mutuo = mutuos(j.getUUID(), id);
		if (nuevo && avisable(j.getUUID() + " " + id)) {
			avisar(j, id, yo, mutuo);
		}
		Peticiones.quitar(j, "amigo:" + id);
		String mapa = !conMapa(j) ? "" : mutuo ? " &fSi está en línea, lo verás en el mapa." : " &fCuando también te añada, os veréis en el mapa.";
		return conSitio(j.getUUID()) ? "&a" + nombre + " ya puede construir contigo." + mapa : "&aHas añadido a " + nombre + "." + (mapa.isEmpty() ? " &fPodrá construir en tu parcela cuando la tengas." : mapa);
	}

	/** Si tiene dónde construir con alguien. */
	static boolean conSitio(UUID id) {
		return !Parcelas.de(id).isEmpty() || Bases.tiene(id);
	}

	private static boolean avisable(String cual) {
		int t = ahora();
		AVISADOS.values().removeIf(hasta -> hasta <= t);
		return AVISADOS.putIfAbsent(cual, t + REPETIR) == null;
	}

	/** A quien acaban de añadir. Si no ha añadido al otro, se lo propone una tarjeta: es lo que falta para que se vean en el mapa. */
	private static void avisar(ServerPlayer j, UUID id, String yo, boolean mutuo) {
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		String puede = conSitio(j.getUUID()) ? "Puedes construir en sus parcelas y en sus bases" : "Cuando os hayáis añadido los dos, podréis construir juntos";
		if (otro == null) {
			Buzon.dejar(id, "amigos", yo + " te ha añadido", puede, "/perfil amigos");
			return;
		}
		if (mutuo) {
			Notificaciones.decir(otro, Notificaciones.Tipo.AMIGOS, Texto.aviso("&a" + yo + " también te ha añadido. &fYa podéis construir juntos" + (conMapa(otro) ? " y veros en el mapa." : ".")));
			decir(otro, yo + " también te ha añadido. Ya os veis en el mapa."); // Con el mapa abierto no se lee el chat.
			return;
		}
		boolean tarjeta = Peticiones.mostrar(otro, new PeticionPayload(
			"amigo:" + j.getUUID(), "", j.getUUID(), "Amigos", yo, "Te ha añadido. Acepta para que también pueda construir contigo" + (conMapa(otro) ? " y os veáis en el mapa." : "."),
			"Añadir", "Ahora no", TARJETA / 2, TARJETA / 2
		), "amigos añadir " + yo, "");
		if (!tarjeta) {
			otro.sendSystemMessage(Texto.aviso("&a" + yo + " te ha añadido. &f" + puede + ". ").append(Texto.boton("&e[Añadir]", "/amigos añadir " + yo, "&7También podrá construir contigo")));
		}
	}

	static String quitar(ServerPlayer j, UUID id) {
		boolean estaba = Parcelas.quitarAmigo(j.getUUID(), id);
		if (estaba) {
			Parcelas.cambiar(j.getUUID(), c -> {
				c.escondidos.remove(id);
				c.descartados.add(id); // Lo ha quitado: no se le propone añadirlo otra vez.
			});
		}
		anadidosHasta = 0;
		return estaba ? "&e" + Parcelas.nombre(id) + " ya no puede construir contigo." : "&c" + Parcelas.nombre(id) + " no estaba en tu lista.";
	}

	// ---- El panel del mapa ----

	/** @return false si pide demasiado seguido */
	private static boolean atendible(ServerPlayer j) {
		if (!Sesion.iniciada(j) || j.level().dimension() == CalvosCraft.LIMBO) {
			return false;
		}
		int t = ahora();
		int[] van = PEDIDAS.computeIfAbsent(j.getUUID(), k -> new int[] {t, 0});
		if (t - van[0] >= RATO) {
			van[0] = t;
			van[1] = 0;
		}
		return ++van[1] <= POR_RATO;
	}

	private static void atender(ServerPlayer j, PideGentePayload p) {
		if (!atendible(j)) {
			return;
		}
		UUID id = p.quien(), yo = j.getUUID();
		boolean alguien = id != null && !id.equals(yo) && Parcelas.perfil(id).isPresent();
		switch (p.que()) {
			case VER -> {
			}
			case OCULTARME -> {
				ocultar(j, !oculto(j));
				decir(j, oculto(j) ? "Tus amigos ya no ven dónde estás. Tampoco verás dónde están." : "Tus amigos vuelven a ver dónde estás");
			}
			case ANADIR -> {
				if (alguien) {
					decir(j, anadir(j, id));
				}
			}
			case QUITAR -> {
				if (alguien) {
					decir(j, quitar(j, id));
				}
			}
			case DESCARTAR -> {
				if (alguien && Parcelas.esAmigo(id, yo)) {
					Parcelas.cambiar(yo, c -> c.descartados.add(id));
				}
			}
			case ESCONDERME -> {
				if (alguien && Parcelas.esAmigo(yo, id)) {
					decir(j, esconder(yo, id));
				}
			}
		}
		GentePayload g = gente(j, p.busca().strip());
		if (!g.equals(GENTE.put(yo, g)) && ServerPlayNetworking.canSend(j, GentePayload.TYPE)) {
			ServerPlayNetworking.send(j, g);
		}
	}

	/** Se esconde de ese amigo o deja de hacerlo. @return lo que se le dice */
	private static String esconder(UUID yo, UUID id) {
		Parcelas.cambiar(yo, c -> {
			if (!c.escondidos.remove(id)) {
				c.escondidos.add(id);
			}
		});
		return Parcelas.nombre(id) + (Parcelas.cuenta(yo).escondidos.contains(id) ? " ya no ve dónde estás. Tampoco verás dónde está." : " vuelve a ver dónde estás");
	}

	private static void decir(ServerPlayer j, String texto) {
		if (ServerPlayNetworking.canSend(j, AvisoMapaPayload.TYPE)) {
			String t = Texto.de(texto).getString();
			ServerPlayNetworking.send(j, new AvisoMapaPayload(t.endsWith(".") && !t.contains(". ") ? t.substring(0, t.length() - 1) : t)); // Una sola frase, sin punto.
		}
	}

	private static GentePayload gente(ServerPlayer j, String busca) {
		UUID yo = j.getUUID();
		if (ahora() >= anadidosHasta) {
			anadidos = Parcelas.quienesAnadieron();
			anadidosHasta = ahora() + RATO;
		}
		Set<UUID> suyos = Parcelas.idsDeAmigos(yo), deEl = anadidos.getOrDefault(yo, Set.of());
		Parcelas.Cuenta c = Parcelas.cuenta(yo);
		List<Persona> l = new ArrayList<>();
		for (UUID id : suyos) {
			l.add(persona(j, id, trato(id, suyos, deEl), c.escondidos.contains(id), enLinea(j, id)));
		}
		for (UUID id : deEl) {
			if (!suyos.contains(id) && !c.descartados.contains(id)) {
				l.add(persona(j, id, Trato.TE_ANADIO, false, enLinea(j, id)));
			}
		}
		l.removeIf(p -> Parcelas.perfil(p.id()).isEmpty());
		List<Persona> hallados = busca.isEmpty() ? List.of()
			: Buscador.buscar(j, busca).stream().limit(HALLADOS).map(h -> new Persona(h.id(), h.nombre(), trato(h.id(), suyos, deEl), h.enLinea(), h.bedrock(), false, null)).toList();
		return new GentePayload(oculto(j), l, busca, hallados);
	}

	private static Trato trato(UUID id, Set<UUID> suyos, Set<UUID> deEl) {
		return suyos.contains(id) ? deEl.contains(id) ? Trato.MUTUO : Trato.ESPERA : deEl.contains(id) ? Trato.TE_ANADIO : Trato.NADA;
	}

	/** Un administrador oculto consta como desconectado. */
	private static boolean enLinea(ServerPlayer j, UUID id) {
		ServerPlayer q = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		return q != null && Sesion.iniciada(q) && q.broadcastToPlayer(j);
	}

	private static Persona persona(ServerPlayer j, UUID id, Trato trato, boolean escondido, boolean enLinea) {
		var suyas = Parcelas.de(id);
		return new Persona(id, Parcelas.nombre(id), trato, enLinea, id.getMostSignificantBits() == 0, escondido, suyas.isEmpty() ? null : suyas.getLast().umbral());
	}

	// ---- Enviar un sitio ----

	private static void enviar(ServerPlayer j, SitioPayload p) {
		if (atendible(j)) {
			decir(j, repartir(j, p));
		}
	}

	/** @return lo que se le contesta */
	private static String repartir(ServerPlayer j, SitioPayload p) {
		ServerLevel mundo = CalvosCraft.servidor().getLevel(p.mundo());
		if (mundo == null || p.mundo() == CalvosCraft.LIMBO || !mundo.getWorldBorder().isWithinBounds(p.x(), p.z())) {
			return "Ese sitio no se puede enviar";
		}
		if (ENVIO.getOrDefault(j.getUUID(), 0) > ahora()) {
			return "Espera unos segundos antes de enviar otro sitio";
		}
		List<ServerPlayer> para = Parcelas.idsDeAmigos(j.getUUID()).stream().filter(id -> (p.quien() == null || p.quien().equals(id)) && mutuos(j.getUUID(), id) && enLinea(j, id))
			.map(id -> CalvosCraft.servidor().getPlayerList().getPlayer(id)).toList();
		if (para.isEmpty()) {
			return p.quien() == null ? "Ahora no hay ningún amigo en línea" : Parcelas.nombre(p.quien()) + " ya no está en línea";
		}
		ENVIO.put(j.getUUID(), ahora() + ENTRE_SITIOS);
		SitioPayload sitio = new SitioPayload(j.getUUID(), j.getGameProfile().name(), limpio(p.nombre()), p.mundo(), p.x(), p.y(), p.z(), false);
		for (ServerPlayer a : para) {
			if (!Nombres.ignora(a, j)) {
				entregar(a, sitio);
			}
		}
		return para.size() == 1 ? "Sitio enviado a " + para.getFirst().getGameProfile().name() : "Sitio enviado a " + para.size() + " amigos";
	}

	// ---- La ficha de un amigo en Bedrock: lo que en Java se hace desde el mapa ----

	/** Envía el sitio en el que está. @param quien null para todos sus amigos en línea */
	static String enviarDonde(ServerPlayer j, UUID quien) {
		return atendible(j) ? repartir(j, new SitioPayload(quien, "", "", j.level().dimension(), j.getBlockX(), j.getBlockY(), j.getBlockZ(), false)) : "Espera unos segundos antes de enviar otro sitio";
	}

	/** @param frase lo que acaba de pasar, o vacío */
	static void ficha(ServerPlayer j, UUID id, String frase) {
		String nombre = Parcelas.nombre(id);
		if (!Parcelas.esAmigo(j.getUUID(), id)) {
			Ventanas.amigo(j);
			return;
		}
		ServerPlayer q = enLinea(j, id) ? CalvosCraft.servidor().getPlayerList().getPlayer(id) : null;
		boolean mutuo = mutuos(j.getUUID(), id), escondido = Parcelas.cuenta(j.getUUID()).escondidos.contains(id), seVe = q != null && seVen(j, q) && localizable(q, j);
		List<String> l = new ArrayList<>();
		if (!frase.isEmpty()) {
			l.add("§e" + frase + (frase.endsWith(".") ? "" : ".") + "\n");
		}
		l.add("§f" + (q == null ? "Sin conexión" : Perfil.donde(j, q)) + ".");
		if (!mutuo) {
			l.add("§7Aún no te ha añadido. Cuando lo haga, podréis ver dónde está cada uno.");
		} else if (oculto(j)) {
			l.add("§7Has elegido que tus amigos no te vean, así que tampoco ves dónde están.");
		} else if (escondido) {
			l.add("§7No ve dónde estás. Tampoco ves dónde está.");
		} else if (q != null && !seVe) {
			l.add("§7Ahora no se puede saber dónde está.");
		}
		List<Formularios.Boton> botones = new ArrayList<>();
		if (seVe && q.level() == j.level()) {
			botones.add(new Formularios.Boton("§fGuíame\n§rUna flecha señala dónde está ahora", Formularios.imagen("compass"), () -> {
				if (q.level() == j.level() && seVen(j, q) && localizable(q, j)) {
					Seguimiento.sitio(j, nombre, q.level().dimension(), q.blockPosition());
				} else {
					ficha(j, id, "Ahora no se puede saber dónde está");
				}
			}));
		}
		if (q != null) {
			botones.add(new Formularios.Boton("§fIr con " + nombre + "\n§rRecibirá tu petición", Formularios.imagen("ender_pearl"), () -> CalvosCraft.servidor().getCommands().performPrefixedCommand(j.createCommandSourceStack(), "ir " + nombre)));
			if (mutuo) {
				botones.add(new Formularios.Boton("§fEnviarle mi ubicación\n§rPodrá seguir una flecha hasta aquí", Formularios.imagen("filled_map"), () -> ficha(j, id, enviarDonde(j, id))));
			}
		}
		if (mutuo) {
			botones.add(new Formularios.Boton(escondido ? "§fDejar que vea dónde estoy" : "§fOcultarle dónde estoy", Formularios.imagen("ender_eye"), () -> ficha(j, id, esconder(j.getUUID(), id))));
		}
		botones.add(new Formularios.Boton("§cQuitar de mis amigos", "ui/cancel", () -> CalvosCraft.servidor().getCommands().performPrefixedCommand(j.createCommandSourceStack(), "amigos quitar " + nombre + " 0")));
		botones.add(new Formularios.Boton("§fVolver", null, () -> Perfil.abrir(j, "amigos")));
		Formularios.lista(j, Texto.de(nombre), String.join("\n", l) + "\n", botones, () -> true, () -> {
		});
	}

	/** El nombre lo escribe un jugador: sin colores, dibujos ni saltos de línea. */
	private static String limpio(String nombre) {
		String n = nombre.replaceAll("[&§\\p{Cntrl}\\p{Co}\\p{Cs}]", "").replaceAll("\\s+", " ").strip();
		return n.length() > NOMBRE ? n.substring(0, NOMBRE).strip() : n;
	}

	private static void entregar(ServerPlayer a, SitioPayload s) {
		SITIOS.computeIfAbsent(a.getUUID(), k -> new HashMap<>()).put(s.quien(), s);
		String cual = s.nombre().isEmpty() ? "un sitio del mapa" : "«" + s.nombre() + "»";
		String lejos = a.level().dimension() != s.mundo() ? donde(s.mundo()) : "a " + Texto.numero((int) Math.round(Math.hypot(s.x() + 0.5 - a.getX(), s.z() + 0.5 - a.getZ()))) + " bloques de ti";
		boolean tarjeta = Peticiones.mostrar(
			a, new PeticionPayload("sitio:" + s.quien(), "", s.quien(), "Sitio del mapa", s.de(), "Te envía " + cual + ", " + lejos + ".", "Guíame", "Ahora no", TARJETA, TARJETA), "amigos sitio " + s.de(), ""
		);
		if (ServerPlayNetworking.canSend(a, SitioPayload.TYPE)) {
			ServerPlayNetworking.send(a, s); // Se queda en su mapa, aunque no conteste a la tarjeta.
		}
		if (!tarjeta) {
			a.sendSystemMessage(Texto.aviso("&f" + s.de() + " te envía &e" + cual + " &f(X " + s.x() + (s.y() == SitioPayload.SIN_ALTURA ? "" : " Y " + s.y()) + " Z " + s.z() + ", " + lejos + "). ")
				.append(Texto.boton("&a[Guíame]", "/amigos sitio " + s.de(), "&7Una flecha te guía hasta allí")));
		}
	}

	private static String donde(ResourceKey<Level> mundo) {
		return mundo == Level.OVERWORLD ? "en el mundo superior" : mundo == Level.NETHER ? "en el Nether" : mundo == Level.END ? "en el End" : "en otro mundo";
	}

	/** Lo guía hasta el último sitio que le ha enviado ese amigo: en el mapa de quien lo lleva o, si no, con la flecha de la parte superior. */
	static void guiar(ServerPlayer j, UUID de) {
		SitioPayload s = SITIOS.getOrDefault(j.getUUID(), Map.of()).get(de);
		if (s == null) {
			j.sendSystemMessage(Texto.aviso("&c" + Parcelas.nombre(de) + " no te ha enviado ningún sitio."));
		} else if (!ServerPlayNetworking.canSend(j, SitioPayload.TYPE)) {
			Seguimiento.sitio(j, s.nombre().isEmpty() ? "Sitio de " + s.de() : s.nombre(), s.mundo(), new BlockPos(s.x(), 0, s.z()));
		} else if (j.level().dimension() != s.mundo()) {
			j.sendSystemMessage(Texto.aviso("&eEse sitio está " + donde(s.mundo()) + ". &fCuando llegues, abre el mapa con la tecla &eM&f: lo tienes en «Te han enviado»."));
		} else {
			ServerPlayNetworking.send(j, new SitioPayload(s.quien(), s.de(), s.nombre(), s.mundo(), s.x(), s.y(), s.z(), true));
		}
	}
}
