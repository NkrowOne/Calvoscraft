package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.orden;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.PlanoMazmorras.Mazmorra;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

/**
 * El rumor del día: una pista hasta un lugar del mundo que a ese jugador le falta (ver {@link Explora}), con una flecha en la línea de arriba.
 * No paga nada: el lugar ya tiene su premio. Dura hasta que llega, lo deja o pide otro al día siguiente.
 */
public final class Rumores {
	private static final int SEGUNDO = 20;
	/** A cuántos bloques está lo que se cuenta, como poco y como mucho; en el Nether se anda más despacio. */
	private static final int CERCA = 150, LEJOS = 1600, LEJOS_NETHER = 700;
	/** Cada cuánto puede preguntar quien se ha quedado sin respuesta, en milisegundos. */
	private static final long PAUSA = 20_000;
	/** Desde cuántos bloques se mira si ya ha llegado, y a cuántos está encima de algo enterrado o al pie de una torre. */
	private static final int ATENTO = 200, ENCIMA = 10;
	/** Segundos que tiene que quedarse en el sitio: para entonces Explora ya lo ha contado, si le toca. */
	private static final int LLEGA = 3;
	/** Segundos que se le dan al mod para levantar la torre de una mazmorra que aún no existía, y a cuántos bloques ya debería verse. */
	private static final int LEVANTA = 20, A_LA_VISTA = 50;
	/** Lo que se tarda en dejar de poner la flecha al volver, en días: después, solo si la pide. */
	private static final int RECIENTE = 1;

	/** Lo que se guarda en la cuenta de quien lo sigue. */
	static final class Rumor {
		String clave, mundo;
		/** El trozo del mundo donde empieza, y su centro. */
		int cx, cz, x, y, z;
		boolean enterrada;
	}

	/** Quién lo ha visto y cómo: %1$s es el lugar, %2$s el rumbo y %3$s los bloques. */
	private static final List<String> FRASES = List.of(
		"Dicen que hay %1$s al %2$s, a unos %3$s bloques. Quien lo cuenta volvió sin una bota.",
		"Toño jura que hay %1$s al %2$s, a unos %3$s bloques. Lo dijo sin que nadie le preguntara.",
		"Fermín buscaba peces y encontró %1$s al %2$s, a unos %3$s bloques. Peces, ninguno.",
		"Lucía apuntó mal el telescopio y vio %1$s al %2$s, a unos %3$s bloques. Las estrellas tendrán que esperar.",
		"Berto ha dibujado un mapa en una servilleta: %1$s al %2$s, a unos %3$s bloques. La mancha es de tomate.",
		"A Chema le han devuelto una carta dirigida a %1$s, al %2$s, a unos %3$s bloques. Destinatario ausente.",
		"Don Anselmo dice que hay %1$s al %2$s, a unos %3$s bloques, y que lo levantaron sin licencia de obras.",
		"Se perdió una vaca y apareció junto a %1$s, al %2$s, a unos %3$s bloques. La vaca no quiere hablar del tema."
	);

	/** Quién espera que le contesten, y desde cuándo puede volver a preguntar quien se quedó sin respuesta. */
	private static final Set<UUID> PREGUNTAN = new HashSet<>();
	private static final Map<UUID, Long> PAUSAS = new HashMap<>();
	/** A quién se le ha puesto ya la flecha desde que entró, y a quién le ha ofrecido hoy un vecino el suyo. */
	private static final Set<UUID> SENALADOS = new HashSet<>();
	private static final Map<UUID, Long> OFRECIDOS = new HashMap<>();
	/** Segundos que lleva cada uno en el sitio, y a quién se le ha dicho que está debajo. */
	private static final Map<UUID, Integer> LLEGAN = new HashMap<>();
	private static final Set<UUID> ENCIMAS = new HashSet<>();

	private Rumores() {
	}

	public static void registrar() {
		ServerPlayConnectionEvents.DISCONNECT.register((red, s) -> s.execute(() -> {
			UUID id = red.player.getUUID();
			SENALADOS.remove(id);
			PAUSAS.remove(id);
			LLEGAN.remove(id);
			ENCIMAS.remove(id);
		}));
	}

	private static Rumor de(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).rumor;
	}

	private static boolean puede(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).diaRumor != Economia.hoy();
	}

	// --- Pedirlo --------------------------------------------------------------------------------------------------

	private static void decir(ServerPlayer j, String que) {
		j.sendSystemMessage(Texto.aviso(que));
	}

	/** {@code /rumor}: el que está siguiendo o, si no tiene ninguno, el de hoy. */
	private static void abrir(ServerPlayer j) {
		Rumor r = de(j);
		if (r == null) {
			pedir(j, null);
			return;
		}
		List<ActionButton> l = new ArrayList<>(List.of(
			Ventanas.principal(Ventanas.boton("compass", "&fSeguir la flecha", null, 220, orden("/rumor seguir"))),
			Ventanas.boton("barrier", "&fDejarlo", puede(j) ? null : "&7Mañana podrás pedir otro", 220, orden("/rumor dejar"))
		));
		if (puede(j)) {
			l.add(1, Ventanas.boton("writable_book", "&fPedir otro", "&7Cambia este por el de hoy", 220, orden("/rumor otro")));
		}
		Ventanas.abrir(j, "&lRumor del día", true, DialogAction.CLOSE, List.of(Ventanas.texto("&f" + contar(j, r))), List.of(), l, Ventanas.boton("Cerrar", null, 100, null), 1);
	}

	/** @param solo la única clase que vale, para probarlo; null para la que le convenga */
	private static void pedir(ServerPlayer j, String solo) {
		UUID id = j.getUUID();
		ServerLevel nivel = Proteccion.ciudad(j) ? CalvosCraft.servidor().overworld() : j.level();
		if (!puede(j)) {
			decir(j, "&fYa has oído el rumor de hoy. Mañana habrá otro.");
		} else if (Juegos.juega(j) || nivel.dimension() == Juegos.MUNDO) {
			decir(j, "&cTermina antes la partida.");
		} else if (PAUSAS.getOrDefault(id, 0L) > System.currentTimeMillis()) {
			decir(j, "&fNadie tiene nada nuevo que contar todavía. Vuelve a preguntar dentro de un momento.");
		} else if (PREGUNTAN.add(id)) {
			j.sendSystemMessage(Texto.de("&7Preguntando por ahí..."), true);
			Set<String> conoce = Set.copyOf(Parcelas.cuenta(id).mundo);
			buscar(j, nivel, c -> solo == null ? !conoce.contains(c) : c.equals(solo), l -> {
				if (solo != null || !l.isEmpty()) {
					Collections.shuffle(l);
					elegir(j, nivel, l);
					return;
				}
				// Por aquí no le falta ninguna: a la clase que menos ha visitado, y las mazmorras por delante.
				buscar(j, nivel, c -> true, otras -> {
					otras.sort(Comparator.comparingLong(h -> h.clave().equals(Explora.MAZMORRA) ? -1 : visitas(j, h.clave())));
					elegir(j, nivel, otras);
				});
			});
		}
	}

	private static long visitas(ServerPlayer j, String clave) {
		return Parcelas.cuenta(j.getUUID()).sitios.stream().filter(s -> s.contains(":" + clave + ":")).count();
	}

	private static void buscar(ServerPlayer j, ServerLevel nivel, Predicate<String> interesa, Consumer<List<Rastreo.Hallazgo>> sigue) {
		Consumer<Runnable> luego = Camino.luego(j);
		Rastreo.buscar(nivel, j.blockPosition(), CERCA, nivel.dimension() == Level.NETHER ? LEJOS_NETHER : LEJOS, interesa, Parcelas.cuenta(j.getUUID()).sitios, l -> luego.accept(() -> sigue.accept(new ArrayList<>(l))));
	}

	/** El primero que valga. De una mazmorra que puede estar o no, antes se mira si tiene su torre. */
	private static void elegir(ServerPlayer j, ServerLevel nivel, List<Rastreo.Hallazgo> l) {
		if (l.isEmpty() || j.hasDisconnected()) {
			PREGUNTAN.remove(j.getUUID());
			if (!j.hasDisconnected()) {
				PAUSAS.put(j.getUUID(), System.currentTimeMillis() + PAUSA);
				decir(j, "&fNadie sabe de ningún lugar nuevo por aquí cerca. Pregunta otra vez cuando te hayas alejado: el rumor de hoy sigue siendo tuyo.");
			}
			return;
		}
		Rastreo.Hallazgo h = l.removeFirst();
		if (h.segura()) {
			dar(j, nivel, h);
		} else {
			Consumer<Runnable> luego = Camino.luego(j);
			PlanoMazmorras.buscar(nivel, h.trozo()).thenAccept(m -> luego.accept(() -> {
				if (m == null) {
					elegir(j, nivel, l);
				} else {
					dar(j, nivel, h);
				}
			}));
		}
	}

	private static void dar(ServerPlayer j, ServerLevel nivel, Rastreo.Hallazgo h) {
		UUID id = j.getUUID();
		PREGUNTAN.remove(id);
		if (j.hasDisconnected()) {
			return;
		}
		Rumor r = new Rumor();
		r.clave = h.clave();
		r.mundo = nivel.dimension().identifier().toString();
		r.cx = h.trozo().x();
		r.cz = h.trozo().z();
		r.x = h.sitio().getX();
		r.y = h.sitio().getY();
		r.z = h.sitio().getZ();
		r.enterrada = h.enterrada();
		Parcelas.cambiar(id, c -> {
			c.diaRumor = Economia.hoy();
			c.rumor = r;
		});
		LLEGAN.remove(id);
		ENCIMAS.remove(id);
		seguir(j, r);
		Misiones.sonar(j, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.8F, 1);
		decir(j, "&f" + contar(j, r) + " Sigue la flecha y, si dejas de verla, escribe &e/rumor&f.");
		CalvosCraft.LOG.info("Rumor para {}: {} en {} {} {}", j.getGameProfile().name(), r.clave, r.x, r.y, r.z);
	}

	private static ResourceKey<Level> mundo(Rumor r) {
		return ResourceKey.create(Registries.DIMENSION, Identifier.parse(r.mundo));
	}

	/** Lo que se cuenta, desde donde está ahora. */
	private static String contar(ServerPlayer j, Rumor r) {
		String nombre = Explora.nombre(r.clave), hondo = r.enterrada ? " Está bajo tierra, hacia la altura " + r.y + "." : "";
		if (j.level().dimension() != mundo(r)) {
			return "Hay " + nombre + " en " + (mundo(r) == Level.NETHER ? "el Nether" : mundo(r) == Level.END ? "el End" : "el mundo de la ciudad") + ". Vuelve allí para seguir la flecha." + hondo;
		}
		Vec3 p = new Vec3(r.x, r.y, r.z);
		long lejos = Math.max(1, Math.round(Math.hypot(p.x - j.getX(), p.z - j.getZ()) / 50)) * 50;
		return FRASES.get(Math.floorMod(r.cx * 31 + r.cz, FRASES.size())).formatted("&e" + nombre + "&f", "&e" + Cabecillas.rumbo(j.position(), p) + "&f", "&e" + Texto.numero((int) lejos) + "&f") + hondo;
	}

	private static void seguir(ServerPlayer j, Rumor r) {
		SENALADOS.add(j.getUUID());
		Seguimiento.dejar(j); // Si ya señalaba el mismo sitio, pedirlo otra vez lo quitaría.
		senalar(j, r);
	}

	private static void senalar(ServerPlayer j, Rumor r) {
		Seguimiento.sitio(j, "Rumor &8· &e" + Explora.rotulo(r.clave), mundo(r), new BlockPos(r.x, r.y, r.z));
	}

	// --- Hasta que llega --------------------------------------------------------------------------------------------

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % SEGUNDO != 0) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Rumor r = de(j);
			if (r == null || !Sesion.iniciada(j) || Bienvenida.ocupada(j) || !j.isAlive() || Juegos.juega(j) || j.level().dimension() != mundo(r) || Proteccion.ciudad(j)) {
				continue;
			}
			if (SENALADOS.add(j.getUUID()) && Economia.hoy() - Parcelas.cuenta(j.getUUID()).diaRumor <= RECIENTE && !Seguimiento.ocupada(j)) {
				senalar(j, r);
			}
			double lejos = Math.hypot(r.x - j.getX(), r.z - j.getZ());
			if (lejos < ATENTO) {
				vigilar(j, r, lejos);
			}
		}
	}

	private static void vigilar(ServerPlayer j, Rumor r, double lejos) {
		ServerLevel nivel = j.level();
		UUID id = j.getUUID();
		ChunkPos trozo = new ChunkPos(r.cx, r.cz);
		LevelChunk chunk = nivel.getChunkSource().getChunkNow(r.cx, r.cz);
		if (chunk == null) {
			return;
		}
		if (r.clave.equals(Explora.MAZMORRA)) {
			Mazmorra m = PlanoMazmorras.comprobar(nivel, trozo);
			if (m != null && lejos < ENCIMA) {
				acabar(j);
				decir(j, "&fEsta es la torre de la mazmorra. Baja hasta la última planta: ahí te espera su jefe.");
			} else if (m == null && lejos < A_LA_VISTA && LLEGAN.merge(id, 1, Integer::sum) > LEVANTA) {
				falso(j);
			}
			return;
		}
		List<StructureStart> hay = Explora.en(nivel, chunk, r.clave);
		if (hay.isEmpty()) {
			falso(j);
		} else if (hay.stream().noneMatch(e -> Explora.dentro(e, j.blockPosition()))) {
			LLEGAN.remove(id);
			if (r.enterrada && lejos < ENCIMA && ENCIMAS.add(id)) {
				j.sendSystemMessage(Texto.de("&fEstá debajo de ti, hacia la altura &e" + r.y), true);
			}
		} else if (LLEGAN.merge(id, 1, Integer::sum) >= LLEGA) {
			acabar(j);
			if (!Parcelas.cuenta(id).sitios.contains(Explora.sitio(nivel, r.clave, trozo))) {
				j.sendSystemMessage(Texto.de("&aEl rumor era cierto: has llegado a " + Explora.nombre(r.clave)), true);
			}
		}
	}

	private static void acabar(ServerPlayer j) {
		LLEGAN.remove(j.getUUID());
		ENCIMAS.remove(j.getUUID());
		Rumor r = de(j);
		Parcelas.cambiar(j.getUUID(), c -> c.rumor = null);
		if (r != null && Seguimiento.senala(j, new BlockPos(r.x, r.y, r.z))) {
			Seguimiento.dejar(j);
		}
	}

	/** Ese terreno se generó de otra manera y allí no hay nada: puede pedir otro hoy mismo. */
	private static void falso(ServerPlayer j) {
		acabar(j);
		Parcelas.cambiar(j.getUUID(), c -> c.diaRumor = 0);
		decir(j, "&fAquí no hay nada: el rumor era falso. Escribe &e/rumor &fy te contarán otro.");
	}

	// --- Quién lo cuenta ----------------------------------------------------------------------------------------------

	/** Cómo lleva el de hoy, en pocas palabras. */
	static String resumen(ServerPlayer j) {
		Rumor r = de(j);
		return r != null ? Explora.rotulo(r.clave) + " · Sigue la flecha" : puede(j) ? "Pide una pista" : "Mañana habrá otro";
	}

	/** El de la ventana de {@link Explora}. */
	static ActionButton boton(ServerPlayer j) {
		return de(j) != null ? Ventanas.boton("compass", "&b&lRumor del día", "&7" + resumen(j), 150, orden("/rumor"))
			: puede(j) ? Ventanas.boton("writable_book", "&b&lRumor del día", "&7Una pista de un lugar que te falta", 150, orden("/rumor"))
			: Ventanas.boton("book", "&7Rumor del día", "&7" + resumen(j), 150, null);
	}

	/** Al hacer clic en un vecino sin nada más que tratar con él: cada día hay uno que se ha enterado de algo, y lo ofrece una vez. @return si lo ha ofrecido */
	static boolean hablar(ServerPlayer j, String quien) {
		List<String> l = Misiones.vecinos().stream().filter(v -> !Vecinos.atiende(v)).toList();
		if (de(j) != null || !puede(j) || !quien.equals(l.get(Math.floorMod(Economia.hoy(), l.size()))) || Long.valueOf(Economia.hoy()).equals(OFRECIDOS.put(j.getUUID(), Economia.hoy()))) {
			return false;
		}
		Ventanas.abrir(
			j, "&6&l" + Misiones.corto(quien) + " ha oído un rumor", true, DialogAction.CLOSE,
			List.of(Ventanas.texto("&f«Me he enterado de una cosa de fuera de la ciudad y no puedo guardármela más. ¿Te la cuento?»")), List.of(),
			List.of(Ventanas.principal(Ventanas.boton("writable_book", "&fCuéntame", "&7Una pista de un lugar que te falta", 220, orden("/rumor")))), Ventanas.boton("Ahora no", null, 120, null), 1
		);
		return true;
	}

	static void comandos(CommandDispatcher<CommandSourceStack> d) {
		d.register(
			Commands.literal("rumor")
				.executes(c -> Comandos.con(c, (j, x) -> abrir(j)))
				.then(Commands.literal("seguir").executes(c -> Comandos.con(c, (j, x) -> {
					if (de(j) == null) {
						abrir(j);
					} else {
						seguir(j, de(j));
						decir(j, "&f" + contar(j, de(j)));
					}
				})))
				.then(Commands.literal("dejar").executes(c -> Comandos.con(c, (j, x) -> {
					boolean habia = de(j) != null;
					if (habia) {
						acabar(j);
					}
					decir(j, !habia ? "&fNo estás siguiendo ningún rumor." : puede(j) ? "&fRumor olvidado. Escribe &e/rumor &fy te contarán el de hoy." : "&fRumor olvidado. Mañana habrá otro.");
				})))
				.then(Commands.literal("otro").executes(c -> Comandos.con(c, (j, x) -> pedir(j, null))))
				// Para probarlos sin esperar.
				.then(Commands.literal("nuevo").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
					.executes(c -> Comandos.con(c, (j, x) -> probar(j, null)))
					.then(Commands.argument("clase", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> probar(j, StringArgumentType.getString(x, "clase"))))))
				.then(Commands.literal("mazmorra").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> Comandos.con(c, (j, x) -> cercana(j))))
				.then(Commands.literal("jefe").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> Comandos.con(c, (j, x) -> {
					if (!JefeMazmorra.llamar(j)) {
						decir(j, "&cNo estás en la última planta de una mazmorra.");
					}
				})))
		);
	}

	private static void probar(ServerPlayer j, String clase) {
		PAUSAS.remove(j.getUUID());
		OFRECIDOS.remove(j.getUUID());
		Parcelas.cambiar(j.getUUID(), c -> {
			c.diaRumor = 0;
			c.rumor = null;
		});
		pedir(j, clase);
	}

	private static void cercana(ServerPlayer j) {
		PlanoMazmorras.todas().stream().min(Comparator.comparingDouble(m -> m.lejos(j.getBlockX(), j.getBlockZ()))).ifPresentOrElse(m -> {
			BlockPos sala = m.sala();
			decir(j, "&fTorre en &e" + m.x + " " + m.y + " " + m.z + "&f. Última planta: " + (sala == null ? "a la altura &e" + m.fondo + "&f, sin salas apuntadas" : "&e" + sala.toShortString().replace(",", "")) + "&f.");
		}, () -> decir(j, "&cNo hay ninguna mazmorra apuntada."));
	}
}
