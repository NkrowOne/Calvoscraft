package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AmigosPayload;
import gg.calvos.craft.red.AvisoMapaPayload;
import gg.calvos.craft.red.GentePayload;
import gg.calvos.craft.red.GentePayload.Persona;
import gg.calvos.craft.red.GentePayload.Trato;
import gg.calvos.craft.red.MisAmigosPayload;
import gg.calvos.craft.red.PermisosPayload;
import gg.calvos.craft.red.PeticionPayload;
import gg.calvos.craft.red.PideGentePayload;
import gg.calvos.craft.red.SitioPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Los amigos en el mapa: dónde están, su panel y los sitios que se envían entre ellos. Quién es amigo de quién lo lleva {@link Amistades}, y quién
 * construye con quién, {@link Permisos}. Las posiciones salen de aquí ya filtradas; el cliente no recibe las que no puede enseñar. Los sitios los
 * ve solo quien los recibe: no pasan por el chat de todos.
 */
public final class Amigos {
	private static final int CADA = 10;
	private static final AmigosPayload NADIE = new AmigosPayload(List.of());
	/** Lo último que recibió cada uno: solo se manda si cambia algo. */
	private static final Map<UUID, AmigosPayload> ENVIADO = new HashMap<>();
	private static final Map<UUID, GentePayload> GENTE = new HashMap<>();
	private static final Map<UUID, PermisosPayload> PERMISOS = new HashMap<>();
	/** Cuántos resultados de una búsqueda caben en el panel del mapa. */
	private static final int HALLADOS = 12;
	/** Lo que se atiende a cada uno en ese tiempo, en tics: de sobra para escribir un nombre, y poco para saturar el servidor. */
	private static final int RATO = 40, POR_RATO = 16;
	/** Desde qué tic se cuenta y cuántas van. */
	private static final Map<UUID, int[]> PEDIDAS = new HashMap<>();
	/** Entre dos envíos de un sitio, y lo que dura su tarjeta. */
	private static final int ENTRE_SITIOS = 3 * 20, TARJETA = 60 * 20;
	private static final Map<UUID, Integer> ENVIO = new HashMap<>();
	/** De quien los ha recibido: el último sitio de cada amigo, hasta que sale del servidor. */
	private static final Map<UUID, Map<UUID, SitioPayload>> SITIOS = new HashMap<>();
	private static final int NOMBRE = 32;

	private Amigos() {
	}

	public static void registrar() {
		Amistades.registrar();
		PayloadTypeRegistry.clientboundPlay().register(GentePayload.TYPE, GentePayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MisAmigosPayload.TYPE, MisAmigosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PermisosPayload.TYPE, PermisosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AvisoMapaPayload.TYPE, AvisoMapaPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SitioPayload.TYPE, SitioPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PideGentePayload.TYPE, PideGentePayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SitioPayload.TYPE, SitioPayload.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(PideGentePayload.TYPE, (p, ctx) -> ctx.server().execute(() -> atender(ctx.player(), p)));
		ServerPlayNetworking.registerGlobalReceiver(SitioPayload.TYPE, (p, ctx) -> ctx.server().execute(() -> enviar(ctx.player(), p)));
	}

	public static void cargar() {
		Amistades.repartir();
	}

	public static void salir(ServerPlayer j) {
		UUID id = j.getUUID();
		Amistades.sale(j);
		MenuAmigos.olvidar(id);
		ENVIADO.remove(id);
		GENTE.remove(id);
		PERMISOS.remove(id);
		SITIOS.remove(id);
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	/** Lleva el modpack con esta función: a los demás no hay que hablarles de un minimapa que no tienen. */
	static boolean conMapa(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, AmigosPayload.TYPE);
	}

	/** Dónde se ven los amigos: quien no lleva el modpack, en {@link Localizador}. */
	static String donde(ServerPlayer j) {
		return conMapa(j) ? "en el mapa" : "en la barra de localización";
	}

	/** Quien se oculta tampoco ve a los demás. */
	static void ocultar(ServerPlayer j, boolean oculto) {
		Parcelas.cambiar(j.getUUID(), c -> c.ocultoEnMapa = oculto);
	}

	static boolean oculto(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).ocultoEnMapa;
	}

	/** Si cada uno puede saber dónde está el otro: son amigos y ninguno se oculta. */
	static boolean seVen(ServerPlayer uno, ServerPlayer otro) {
		return !oculto(uno) && !oculto(otro) && visibles(uno).contains(otro.getUUID()) && visibles(otro).contains(uno.getUUID());
	}

	/** Sus amigos, sin aquellos de los que se esconde. */
	private static Set<UUID> visibles(ServerPlayer j) {
		Set<UUID> ids = new HashSet<>(Amistades.amigos(j.getUUID()));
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

	/** Deja de ver dónde está, o vuelve a verlo. @return lo que se le dice */
	static String esconderse(ServerPlayer j, UUID de) {
		if (!Amistades.son(j.getUUID(), de)) {
			return Amistades.texto(Amistades.Accion.QUITAR, Amistades.Resultado.NO_HAY, Parcelas.nombre(de));
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			if (!c.escondidos.remove(de)) {
				c.escondidos.add(de);
			}
		});
		return escondido(j, de) ? Parcelas.nombre(de) + " ya no ve dónde estás. Tampoco verás dónde está." : Parcelas.nombre(de) + " vuelve a ver dónde estás.";
	}

	static boolean escondido(ServerPlayer j, UUID de) {
		return Parcelas.cuenta(j.getUUID()).escondidos.contains(de);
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
		boolean amigo = alguien && Amistades.son(yo, id);
		switch (p.que()) {
			case VER, FICHAS -> {
			}
			case OCULTARME -> {
				ocultar(j, !oculto(j));
				decir(j, oculto(j) ? "Tus amigos ya no ven dónde estás. Tampoco verás dónde están." : "Tus amigos vuelven a ver dónde estás");
			}
			case ANADIR -> {
				if (alguien) {
					hacer(j, Amistades.recibidas(j.getUUID()).contains(id) ? Amistades.Accion.ACEPTAR : Amistades.Accion.PEDIR, id);
				}
			}
			case QUITAR -> {
				if (alguien) {
					hacer(j, amigo ? Amistades.Accion.QUITAR : Amistades.Accion.CANCELAR, id);
				}
			}
			case DESCARTAR -> {
				if (alguien) {
					hacer(j, Amistades.Accion.RECHAZAR, id);
				}
			}
			case ESCONDERME -> {
				if (amigo) {
					decir(j, esconderse(j, id));
				}
			}
			case PERMITIR -> {
				if (alguien) {
					decir(j, Parcelas.permite(yo, id) ? Permisos.retirar(j, id) : Permisos.dar(j, id));
				}
			}
		}
		GentePayload g = gente(j, p.busca().strip());
		if (!g.equals(GENTE.put(yo, g)) && ServerPlayNetworking.canSend(j, GentePayload.TYPE)) {
			ServerPlayNetworking.send(j, g);
		}
		PermisosPayload m = new PermisosPayload(Parcelas.permitidos(yo), Amistades.amigos(yo).stream().filter(a -> Parcelas.permite(a, yo)).collect(Collectors.toSet()));
		if (ServerPlayNetworking.canSend(j, PermisosPayload.TYPE) && !m.equals(PERMISOS.put(yo, m))) {
			ServerPlayNetworking.send(j, m);
		}
		if (p.que() == PideGentePayload.Que.FICHAS) {
			MenuAmigos.alDia(j);
		}
	}

	private static void hacer(ServerPlayer j, Amistades.Accion que, UUID quien) {
		decir(j, Amistades.texto(que, Amistades.hacer(que, j.getUUID(), quien), Parcelas.nombre(quien)));
	}

	/** Sobre el mapa abierto, donde no se lee el chat. */
	static void decir(ServerPlayer j, String texto) {
		if (ServerPlayNetworking.canSend(j, AvisoMapaPayload.TYPE)) {
			String t = Texto.de(texto).getString();
			ServerPlayNetworking.send(j, new AvisoMapaPayload(t.endsWith(".") && !t.contains(". ") ? t.substring(0, t.length() - 1) : t)); // Una sola frase, sin punto.
		}
	}

	private static GentePayload gente(ServerPlayer j, String busca) {
		UUID yo = j.getUUID();
		Set<UUID> suyos = Amistades.amigos(yo), enviadas = Amistades.enviadas(yo), recibidas = Amistades.recibidas(yo);
		List<Persona> l = new ArrayList<>();
		for (UUID id : Stream.of(recibidas, suyos, enviadas).flatMap(Set::stream).distinct().toList()) {
			if (Parcelas.perfil(id).isPresent()) {
				l.add(persona(j, id, trato(id, suyos, enviadas, recibidas), escondido(j, id), Amistades.enLinea(yo, id)));
			}
		}
		List<Persona> hallados = busca.isEmpty() ? List.of()
			: Buscador.buscar(j, busca).stream().limit(HALLADOS).map(h -> new Persona(h.id(), h.nombre(), trato(h.id(), suyos, enviadas, recibidas), h.enLinea(), h.bedrock(), false, null)).toList();
		return new GentePayload(oculto(j), l, busca, hallados);
	}

	static Trato trato(UUID id, Set<UUID> suyos, Set<UUID> enviadas, Set<UUID> recibidas) {
		return suyos.contains(id) ? Trato.MUTUO : recibidas.contains(id) ? Trato.TE_ANADIO : enviadas.contains(id) ? Trato.ESPERA : Trato.NADA;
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
		List<ServerPlayer> para = Amistades.amigos(j.getUUID()).stream().filter(id -> (p.quien() == null || p.quien().equals(id)) && Amistades.enLinea(j.getUUID(), id))
			.map(Amistades::conectado).toList();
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

	// ---- En Bedrock, lo que en Java se hace desde el mapa ----

	/** Envía el sitio en el que está. @param quien null para todos sus amigos en línea */
	static String enviarDonde(ServerPlayer j, UUID quien) {
		return atendible(j) ? repartir(j, new SitioPayload(quien, "", "", j.level().dimension(), j.getBlockX(), j.getBlockY(), j.getBlockZ(), false)) : "Espera unos segundos antes de enviar otro sitio";
	}

	/** Si ahora puede saber dónde está ese amigo y va por el mismo mundo. */
	static boolean alcanzable(ServerPlayer j, UUID id) {
		ServerPlayer q = Amistades.enLinea(j.getUUID(), id) ? Amistades.conectado(id) : null;
		return q != null && q.level() == j.level() && seVen(j, q) && localizable(q, j);
	}

	/** Una flecha hacia donde está ahora ese amigo. @return lo que se le dice */
	static String seguir(ServerPlayer j, UUID id) {
		if (!alcanzable(j, id)) {
			return "Ahora no se puede saber dónde está " + Parcelas.nombre(id);
		}
		ServerPlayer q = Amistades.conectado(id);
		Seguimiento.amigo(j, id, q);
		return "Sigue la flecha hasta " + Parcelas.nombre(id);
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
			Necesita.avisar(j, Necesita.Experiencia.MAPA);
		} else if (j.level().dimension() != s.mundo()) {
			j.sendSystemMessage(Texto.aviso("&eEse sitio está " + donde(s.mundo()) + ". &fCuando llegues, abre el mapa con la tecla &eM&f: lo tienes en «Te han enviado»."));
		} else {
			ServerPlayNetworking.send(j, new SitioPayload(s.quien(), s.de(), s.nombre(), s.mundo(), s.x(), s.y(), s.z(), true));
		}
	}
}
