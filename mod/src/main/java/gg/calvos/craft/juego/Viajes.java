package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.EnCubos;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Viajes con órdenes. Dentro de la ciudad son al momento; desde fuera hay que aguantar quieto y sin recibir golpes,
 * para que el mundo salvaje tenga riesgo de verdad.
 */
public final class Viajes {
	private static final int QUIETO = 5 * 20;
	/** Lo que sigue a la vista la tarjeta de quien espera: al llegar el otro, y al cancelarse. */
	private static final int LLEGADA = 3 * 20, CANCELACION = 7 * 20;
	static final String PARTIDA = "ha entrado en una partida", DESTINO = "ha elegido otro destino";
	/** Lo que hace quien ya no quiere ir: no se le ofrece repetirlo. */
	private static final Set<String> ADREDE = Set.of(PARTIDA, DESTINO);
	/** Cada cuánto se repite en el chat que algo es solo desde la ciudad; entre medias, sobre la barra de objetos. */
	private static final int REPETIR = 15 * 20;

	/** @param con con quién se reúne, si es una petición aceptada; si no, null */
	private record Espera(Vec3 sitio, float vida, int cuando, Runnable salida, Acuerdo con, EnCubos cubos) {
	}

	/** Una petición de teletransporte aceptada. Según cuál sea, viaja quien la pidió o quien la aceptó. */
	private record Acuerdo(UUID pide, UUID acepta) {
		UUID otro(UUID viajero) {
			return viajero.equals(this.pide) ? this.acepta : viajero.equals(this.acepta) ? this.pide : null;
		}
	}

	private static final Map<UUID, Espera> ESPERAS = new HashMap<>();
	private static final Map<UUID, Integer> AVISADOS = new HashMap<>();
	/** La que se está aceptando en este momento: el viaje que empieza ahora es el suyo. */
	private static Acuerdo acuerdo;

	private Viajes() {
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static void decir(ServerPlayer j, String texto) {
		j.sendSystemMessage(Texto.de(texto), true);
	}

	/** Hace el viaje ya, o tras la espera si se está fuera de la ciudad. */
	public static void salir(ServerPlayer j, Runnable salida) {
		Acuerdo con = acuerdo != null && acuerdo.otro(j.getUUID()) != null ? acuerdo : null;
		if (Combate.enCombate(j)) {
			decir(j, "&cEstás en combate: no puedes viajar");
			cancelado(j, con, "está en combate");
		} else if (Proteccion.ciudad(j) || Proteccion.libre(j) || j.isSpectator()) {
			viajar(j, salida);
		} else {
			decir(j, "&fNo te muevas: viajas en &e5");
			Espera antes = ESPERAS.remove(j.getUUID());
			if (antes != null) {
				antes.cubos.cancela();
			}
			Espera nueva = new Espera(j.position(), j.getHealth(), ahora() + QUIETO, salida, con, EnCubos.espera(j, QUIETO));
			ESPERAS.put(j.getUUID(), nueva);
			if (antes != null && (con == null || !con.equals(antes.con))) {
				cancelado(j, antes.con, DESTINO);
			}
			contar(j, nueva, QUIETO / 20);
		}
	}

	private static void viajar(ServerPlayer j, Runnable salida) {
		ServerLevel nivel = (ServerLevel) j.level();
		Vec3 desde = j.position();
		salida.run();
		// Algunos destinos se preparan en segundo plano: esos lo animan al llegar (Salvaje, ViajeTumba).
		if (j.level() != nivel || j.position().distanceToSqr(desde) > 1) {
			EnCubos.viaja(j, nivel, desde);
		}
	}

	/** Si alguien está a punto de llegar o acaba de hacerlo: el terreno que necesita va antes que cualquier otro. */
	static boolean enCurso() {
		return !ESPERAS.isEmpty() || EnCubos.llegando();
	}

	// --- La otra persona ------------------------------------------------------------------------------

	/** Se acepta una petición de teletransporte: lo que tarde o impida el viaje se le cuenta también a quien no viaja. */
	static void acordar(ServerPlayer pide, ServerPlayer acepta) {
		acuerdo = new Acuerdo(pide.getUUID(), acepta.getUUID());
	}

	public static void acordado() {
		acuerdo = null;
	}

	private static ServerPlayer espera(ServerPlayer viajero, Acuerdo con) {
		return con == null ? null : CalvosCraft.servidor().getPlayerList().getPlayer(con.otro(viajero.getUUID()));
	}

	/** A quien espera: una tarjeta con la cuenta o, si no puede verla, lo mismo sobre la barra de objetos. Ahí solo cabe uno: el que llega antes y, si también está a punto de viajar, su propia cuenta. */
	private static void contar(ServerPlayer j, Espera v, int segundos) {
		ServerPlayer otro = espera(j, v.con);
		if (otro == null || !Notificaciones.quiere(otro, Notificaciones.Tipo.AMIGOS)) {
			return;
		}
		if (Peticiones.sigueViaje(otro)) {
			Peticiones.viajando(otro, j, Peticiones.VA, "Teletransporte", "Viene a tu posición. No puede moverse durante la espera.", segundos * 20, QUIETO);
			return;
		}
		boolean primero = ESPERAS.entrySet().stream().noneMatch(e -> e.getValue().con != null && e.getValue().cuando < v.cuando && otro.getUUID().equals(e.getValue().con.otro(e.getKey())));
		if (primero && !sale(otro)) {
			decir(otro, "&e" + j.getGameProfile().name() + "&f no puede moverse: llega en &e" + segundos);
		}
	}

	private static void llega(ServerPlayer j, Acuerdo con) {
		ServerPlayer otro = espera(j, con);
		if (otro == null || !Notificaciones.quiere(otro, Notificaciones.Tipo.AMIGOS)) {
			return;
		}
		if (Peticiones.sigueViaje(otro)) {
			Peticiones.viajando(otro, j, Peticiones.LLEGA, "Viaje completado", "Ha llegado a tu posición.", LLEGADA, LLEGADA);
		} else if (!sale(otro)) {
			decir(otro, "&a" + j.getGameProfile().name() + " ha llegado");
		}
	}

	/** El viaje no se hace. Se le dice a quien espera, y quien envió la petición puede repetirla. @param porque en minúscula: «se ha movido» */
	private static void cancelado(ServerPlayer j, Acuerdo con, String porque) {
		ServerPlayer otro = espera(j, con);
		if (otro == null) {
			return;
		}
		String nombre = j.getGameProfile().name(), frase = Character.toUpperCase(porque.charAt(0)) + porque.substring(1) + ".";
		boolean sigue = !j.hasDisconnected(), pideOtro = con.pide.equals(otro.getUUID());
		if (sigue) {
			Peticiones.puedeRepetir(pideOtro ? otro : j);
		}
		boolean carta = sigue && pideOtro && Peticiones.ofrecer(otro, j, frase + " ¿Quieres enviarle otra petición?", "/traer " + nombre);
		if (Notificaciones.quiere(otro, Notificaciones.Tipo.AMIGOS)) {
			if (!Peticiones.sigueViaje(otro)) {
				decir(otro, "&cViaje de " + nombre + " cancelado: " + porque);
			} else if (!carta) {
				Peticiones.viajando(otro, j, Peticiones.CANCELADO, "Viaje cancelado", frase + (sigue ? " Puede enviarte otra petición." : ""), CANCELACION, CANCELACION);
			}
			Misiones.sonar(otro, SoundEvents.NOTE_BLOCK_BASS.value(), 0.5F, 0.8F);
		} else {
			otro.sendSystemMessage(Texto.aviso("&cViaje de " + nombre + " cancelado: " + porque));
		}
		if (!sigue || carta) {
			return;
		}
		if (pideOtro) {
			repetir(otro, nombre, "/traer ", "&7Para que viaje hasta tu posición");
		} else if (!ADREDE.contains(porque) && !Peticiones.ofrecer(j, otro, "¿Quieres enviarle otra petición?", "/ir " + otro.getGameProfile().name())) {
			repetir(j, otro.getGameProfile().name(), "/ir ", "&7Para viajar hasta su posición");
		}
	}

	/** El botón del chat para quien no tiene tarjetas. */
	private static void repetir(ServerPlayer j, String a, String orden, String ayuda) {
		j.sendSystemMessage(Texto.aviso("&fPuedes enviar otra petición a &e" + a + "&f. ").append(Texto.boton("&e[Enviar otra petición]", orden + a, ayuda)));
	}

	/** Si está quieto a la espera de salir. */
	static boolean sale(ServerPlayer j) {
		return ESPERAS.containsKey(j.getUUID());
	}

	/** Para lo que solo se puede hacer desde la ciudad; si no se está, lo dice. */
	static boolean enCasa(ServerPlayer j) {
		if (estaEnCasa(j)) {
			return true;
		}
		soloEnCasa(j);
		return false;
	}

	static boolean estaEnCasa(ServerPlayer j) {
		return Proteccion.ciudad(j) || Proteccion.libre(j);
	}

	static void soloEnCasa(ServerPlayer j) {
		Integer antes = AVISADOS.get(j.getUUID());
		if (antes != null && ahora() - antes < REPETIR) {
			decir(j, "&fDisponible solo desde la ciudad: &e/ciudad");
			return;
		}
		AVISADOS.put(j.getUUID(), ahora());
		j.sendSystemMessage(Texto.aviso("&fDisponible solo desde la ciudad. ").append(Texto.boton("&e[Volver a la ciudad]", "/ciudad", "&7Espera cinco segundos sin moverte")));
	}

	public static void tick(MinecraftServer servidor) {
		Iterator<Map.Entry<UUID, Espera>> i = ESPERAS.entrySet().iterator();
		while (i.hasNext()) {
			Map.Entry<UUID, Espera> e = i.next();
			Espera v = e.getValue();
			ServerPlayer j = servidor.getPlayerList().getPlayer(e.getKey());
			if (j == null || !j.isAlive()) {
				i.remove();
				v.cubos.cancela();
				continue;
			}
			String[] impide = Combate.enCombate(j) ? new String[] {"estás en combate", "está en combate"}
				: j.getHealth() < v.vida ? new String[] {"has recibido daño", "ha recibido daño"}
				: j.position().distanceToSqr(v.sitio) > 0.6 ? new String[] {"te has movido", "se ha movido"} : null;
			if (impide != null) {
				i.remove();
				v.cubos.cancela();
				decir(j, "&cViaje cancelado: " + impide[0]);
				cancelado(j, v.con, impide[1]);
				continue;
			}
			int faltan = v.cuando - ahora();
			if (faltan <= 0) {
				i.remove();
				viajar(j, v.salida);
				llega(j, v.con);
				return; // La salida puede haber apuntado otra espera.
			}
			if (faltan == EnCubos.SUBE) {
				v.cubos.sale();
			}
			if (faltan % 20 == 0) {
				decir(j, "&fNo te muevas: viajas en &e" + faltan / 20);
				EnCubos.sonar(j, SoundEvents.NOTE_BLOCK_HAT.value(), 0.4F, 1.4F);
				contar(j, v, faltan / 20);
			}
		}
	}

	/** Ya no viaja. @param porque lo que se le dice a quien lo espera: «se ha desconectado» */
	public static void olvidar(ServerPlayer j, String porque) {
		Espera v = ESPERAS.remove(j.getUUID());
		AVISADOS.remove(j.getUUID());
		if (v != null) {
			v.cubos.cancela();
			cancelado(j, v.con, porque);
		}
	}

	/** Órdenes de otros mods que aquí funcionan a nuestra manera. @return si ya está atendida */
	public static boolean atender(ServerPlayer j, String orden) {
		switch (orden) {
			case "spawn" -> ciudad(j);
			case "back" -> MuertesSeguidas.ver(j);
			case "sethome" -> {
				Plano.Parcela p = j.level().dimension() == Level.OVERWORLD ? Plano.parcelaEn(j.getBlockX(), j.getBlockZ()) : null;
				if (p != null ? Parcelas.puede(p.id(), j.getUUID()) : Proteccion.puede(j, j.level(), j.getBlockX(), j.getBlockZ())) {
					return false;
				}
				j.sendSystemMessage(Texto.aviso("&cNo puedes guardar tu casa aquí. &fHazlo en tu parcela o fuera de la ciudad."));
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void ciudad(ServerPlayer j) {
		salir(j, () -> Bienvenida.alSpawn(j));
		if (sale(j)) {
			// Sin nadie dentro, la ciudad no está en memoria: se lee durante la espera para que se vea al llegar.
			Trozos.adelantar(CalvosCraft.servidor().overworld(), ChunkPos.containing(Plano.SPAWN));
		}
	}
}
