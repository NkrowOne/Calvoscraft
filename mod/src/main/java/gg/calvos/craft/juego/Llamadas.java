package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.PeticionPayload;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Llamar por voz a un amigo: los dos hablan a cualquier distancia, en un grupo de Simple Voice Chat que solo existe mientras dura la llamada.
 * El grupo se hace al contestar, y no antes: quien está solo en uno deja de oírse a su alrededor.
 */
public final class Llamadas {
	/** Lo que contesta una llamada, dentro de /amigos. */
	public static final Set<String> PARTES = Set.of("contestar", "colgar");

	/** Lo que se necesita del chat de voz, sin depender de él: lo pone Telefonia, si está instalado. */
	interface Telefono {
		/** Si lo lleva instalado, aunque lo tenga desactivado. */
		boolean tiene(UUID quien);

		/** Si puede hablar y oír ahora. */
		boolean puede(UUID quien);

		/** El grupo en el que está, o null. */
		UUID grupo(UUID quien);

		/** @return el grupo nuevo, en el que ya está esa persona, o null si no se ha podido */
		UUID crear(String nombre, UUID quien);

		/** @param grupo null para sacarlo del suyo */
		void poner(UUID quien, UUID grupo);
	}

	/** Lo que suena y lo que se espera para llamar otra vez a la misma persona, en tics. */
	private static final int SUENA = 45 * 20, REPETIR = 60 * 20;
	private static Telefono telefono;
	/** Las que esperan respuesta, y cuándo se puede repetir cada una: «quien llama» «a quién». */
	private static final Map<String, Integer> SUENAN = new HashMap<>(), HECHAS = new HashMap<>();
	/** Los grupos que ha hecho una llamada. */
	private static final Set<UUID> GRUPOS = new HashSet<>();

	private Llamadas() {
	}

	static void con(Telefono t) {
		telefono = t;
		GRUPOS.clear();
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static ServerPlayer conectado(UUID id) {
		return CalvosCraft.servidor().getPlayerList().getPlayer(id);
	}

	private static boolean puede(ServerPlayer j) {
		return telefono != null && telefono.puede(j.getUUID());
	}

	private static String sinVoz(ServerPlayer j) {
		return telefono != null && telefono.tiene(j.getUUID()) ? "Tienes el chat de voz desactivado. Pulsa V para activarlo." : "El chat de voz viene con CalvosCraft Launcher, en la versión de Java.";
	}

	/** Si tiene sentido ofrecérselo. */
	static boolean posible(ServerPlayer j, UUID quien) {
		ServerPlayer otro = conectado(quien);
		// A quien juega en Java sin mods también: así descubre que existe.
		return otro != null && puede(otro) && (puede(j) ? !juntos(j, otro) : !Bedrock.es(j) && Necesita.falta(j, Necesita.Experiencia.VOZ));
	}

	private static boolean juntos(ServerPlayer j, ServerPlayer otro) {
		UUID grupo = telefono.grupo(j.getUUID());
		return grupo != null && grupo.equals(telefono.grupo(otro.getUUID()));
	}

	/** @return lo que se le dice a quien llama, o null si ya se le ha enseñado una ventana */
	static String llamar(ServerPlayer j, UUID quien) {
		UUID id = Cuentas.titular(quien);
		String nombre = Parcelas.nombre(id), yo = j.getGameProfile().name();
		if (!Amistades.son(j.getUUID(), id)) {
			return "Solo puedes llamar a tus amigos. Envíale antes una solicitud a " + nombre + ".";
		}
		ServerPlayer otro = Amistades.enLinea(j.getUUID(), id) ? conectado(id) : null;
		if (otro == null) {
			return nombre + " no está en línea.";
		}
		if (!puede(j)) {
			return Necesita.avisar(j, Necesita.Experiencia.VOZ) ? null : sinVoz(j);
		}
		if (!puede(otro)) {
			return nombre + " no tiene ahora el chat de voz.";
		}
		if (juntos(j, otro)) {
			return "Ya estás en el mismo grupo de voz que " + nombre + ".";
		}
		String cual = j.getUUID() + " " + id;
		HECHAS.values().removeIf(hasta -> hasta <= ahora());
		if (HECHAS.putIfAbsent(cual, ahora() + REPETIR) != null) {
			return "Ya has llamado a " + nombre + ". Podrás repetir la llamada dentro de un minuto.";
		}
		if (!Nombres.ignora(otro, j)) {
			SUENAN.put(cual, ahora() + SUENA);
			boolean tarjeta = Peticiones.mostrar(otro, new PeticionPayload(
				tarjeta(j.getUUID()), "", j.getUUID(), "Llamada de voz", yo, "Quiere hablar contigo por voz." + (telefono.grupo(id) == null ? "" : " Si contestas, saldrás de tu grupo actual."), "Contestar", "Ahora no", SUENA, SUENA
			), "amigos contestar " + j.getUUID(), "amigos colgar " + j.getUUID());
			if (!tarjeta) {
				otro.sendSystemMessage(Texto.aviso("&a" + yo + " te llama por voz. ").append(Texto.boton("&a[Contestar]", "/amigos contestar " + j.getUUID(), "&7Hablaréis a cualquier distancia"))
					.append(" ").append(Texto.boton("&c[Ahora no]", "/amigos colgar " + j.getUUID(), "&7Rechazar la llamada")));
			}
		}
		return "Llamando a " + nombre + ". Hablaréis en cuanto conteste.";
	}

	private static String tarjeta(UUID de) {
		return "voz:" + de;
	}

	/** @return lo que se le dice a quien contesta, o null si ya se le ha dicho */
	static String contestar(ServerPlayer j, UUID de) {
		Integer hasta = SUENAN.remove(de + " " + j.getUUID());
		String nombre = Parcelas.nombre(de);
		Peticiones.quitar(j, tarjeta(de));
		ServerPlayer otro = conectado(de);
		if (hasta == null || hasta <= ahora() || otro == null || !Amistades.son(j.getUUID(), de)) {
			return "La llamada de " + nombre + " ya ha terminado.";
		}
		if (!puede(j) || !puede(otro)) {
			return "No se ha podido hacer la llamada: " + (puede(j) ? nombre + " no tiene ahora el chat de voz." : "tienes el chat de voz desactivado. Pulsa V para activarlo.");
		}
		UUID grupo = telefono.grupo(de);
		if (grupo == null) {
			grupo = telefono.crear(nombre, de);
			if (grupo == null) {
				return "No se ha podido hacer la llamada. Prueba otra vez.";
			}
			GRUPOS.add(grupo);
		}
		telefono.poner(j.getUUID(), grupo);
		HECHAS.remove(de + " " + j.getUUID());
		hablan(otro, j.getGameProfile().name());
		hablan(j, nombre);
		return null;
	}

	private static void hablan(ServerPlayer j, String con) {
		j.sendSystemMessage(Texto.aviso("&aHablas por voz con " + con + ". &fMantén pulsada la &eX&f. ").append(Texto.boton("&c[Colgar]", "/voicechat leave", "&7Salir de la llamada")));
	}

	static String colgar(ServerPlayer j, UUID de) {
		Peticiones.quitar(j, tarjeta(de));
		if (SUENAN.remove(de + " " + j.getUUID()) == null) {
			return "La llamada de " + Parcelas.nombre(de) + " ya ha terminado.";
		}
		ServerPlayer otro = conectado(de);
		if (otro != null) {
			otro.sendSystemMessage(Texto.aviso("&e" + j.getGameProfile().name() + " no puede hablar ahora."));
		}
		return "Has rechazado la llamada de " + Parcelas.nombre(de) + ".";
	}

	/** Cuando solo queda uno, la llamada termina: si no, nadie de su alrededor lo oiría. */
	static void tick(MinecraftServer servidor) {
		if (telefono == null || GRUPOS.isEmpty() || servidor.getTickCount() % 20 != 0) {
			return;
		}
		GRUPOS.removeIf(grupo -> {
			List<ServerPlayer> hablan = servidor.getPlayerList().getPlayers().stream().filter(j -> grupo.equals(telefono.grupo(j.getUUID()))).toList();
			if (hablan.size() > 1) {
				return false;
			}
			hablan.forEach(j -> {
				telefono.poner(j.getUUID(), null);
				j.sendSystemMessage(Texto.aviso("&fLa llamada ha terminado."));
			});
			return true;
		});
	}
}
