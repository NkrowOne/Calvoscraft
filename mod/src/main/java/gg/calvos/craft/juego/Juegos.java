package gg.calvos.craft.juego;

import gg.calvos.craft.red.RotuloPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.ParticipantesPayload;
import gg.calvos.craft.red.PeticionPayload;
import gg.calvos.craft.ciudad.Noria;
import gg.calvos.craft.ciudad.Utileria;
import gg.calvos.craft.juego.Partida.Jugador;
import gg.calvos.craft.juego.Partida.Tipo;
import gg.calvos.craft.mixin.ChunkMapAccessor;
import gg.calvos.craft.mixin.TrackedEntityAccessor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.Vec3;

/**
 * Los Juegos del Calvo: partidas cortas para todos los que estén en la ciudad, en un mundo aparte. El servidor decide cuándo toca una y a qué se juega sale de los votos ({@link Votacion}): nadie la empieza por su cuenta.
 * Nadie muere ni se juega nada: lo que se lleva encima se guarda al entrar y se devuelve al salir, pase lo que pase. Las reglas de cada juego están en {@link Partida}.
 */
public final class Juegos {
	public static final ResourceKey<Level> MUNDO = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "juegos"));

	/** Lo que se espera a los que se apuntan, y lo que queda en cuanto están todos. */
	private static final int ESPERA = 60 * 20;
	private static final int CORTA = 8 * 20;
	/** Cuántos caben en una guardia. */
	static final int CUPO = 4;
	/** Lo que se espera en ella a quien quiera unirse, los minutos libres que necesita por delante y lo que pasa entre dos invitaciones a la misma persona. */
	private static final int ESPERA_GUARDIA = 40 * 20, RATO = 12, REINVITA = 60 * 60 * 20;
	/** La del segundo y el tercer juego del torneo, en los que ya están todos. */
	private static final int SEGUIDO = 20 * 20;
	/** La tarjeta de la convocatoria. */
	static final String INVITACION = "juegos";
	/** La de un amigo, con quién invita detrás. */
	private static final String DE_AMIGO = "partida:";
	/** La tarjeta de quien ya se ha apuntado: sigue a la vista hasta que empieza, con los que se van sumando. */
	static final String APUNTADO = "apuntado";
	private static final int CUENTA = 5 * 20;
	private static final int FINAL = 7 * 20;
	/** Un minuto del ritmo de los juegos, en vigésimas de segundo. Para las pruebas, con -Dcalvoscraft.juegos es un segundo. */
	private static final int MINUTO = System.getProperty("calvoscraft.juegos") == null ? 60 * 20 : 20;
	/** Lo que pasa de un juego a la votación del siguiente, y lo más que se separan cuando nadie vota; lo que tarda la primera al arrancar el servidor, y lo que se espera desde que hay con quién jugar. */
	private static final int RITMO = 30 * MINUTO, RITMO_MAXIMO = 4 * RITMO, PRIMERA = 20 * MINUTO, COMPANIA = 5 * MINUTO;
	/** Con menos conectados que estos, una votación sin votos no retrasa la siguiente: ya no se avisa a quien no ha hecho caso, y a los demás no hay por qué hacerlos esperar. */
	private static final int POCOS = 5;
	/** Lo que se separan un juego y un globo de carga, y lo que espera el globo, o quien quiere jugar por el récord, si está a punto de votarse. */
	private static final int HUECO = 15 * MINUTO, CERCA = 5 * MINUTO;
	/** Lo que tardan en volver a proponerse Los esbirros. */
	private static final int DESCANSO_JEFES = 180 * MINUTO;
	/** Lo que pasa sin avisos de otra partida quien ha recibido uno, y quien ha dicho que no o no ha hecho caso a su tarjeta; si lo repite, se va doblando. El asalto y el torneo avisan siempre. */
	private static final int CALMA = 20 * MINUTO, CALMA_NO = 60 * MINUTO;
	/** Lo que queda para empezar cuando ya se sabe a qué se juega, y las partidas que se pueden encadenar votando al terminar. */
	private static final int TRAS_SORTEO = 15 * 20, SEGUIDAS = 2;
	/** Lo que se espera a quien viene de fuera de la ciudad. */
	private static final int CAMINO = 8 * 20;
	/** Entre una partida y la siguiente. */
	private static final int DESCANSO = 5 * 20;
	/** Lo que se coloca del escenario en cada tic, en bloques de ancho. */
	private static final int LONCHA = 8;
	/** Lo que tarda en poder repetirse un golpe. */
	private static final int GOLPE = 9;
	/** Las personas con las que una partida cuenta como jugada en grupo en las misiones semanales. */
	private static final int GRUPO = 2;
	/** Entre dos, las rondas que hay que ganar. */
	static final int RONDAS = 2;
	private static final int PAGA_JEFE = 180, PAGA_POR_CADA = 10, PAGA_JEFE_TOPE = 280, PAGA_JEFE_SOLO = 100;
	/** La primera victoria de cada día contra los esbirros, en grupo. No cuenta para el máximo diario. */
	static final int PAGA_ESBIRROS = 300;
	private static final int PAGA_GANAR = 200, PAGA_SEGUNDO = 140, PAGA_JUGAR = 90;
	private static final int PUNTOS_GANAR = 3, PUNTOS_SEGUNDO = 2, PUNTOS_JUGAR = 1;
	/** Lo que se puede hacer sin salir de la partida. */
	private static final Set<String> PERMITIDOS = Set.of(
		"juegos", "ivy", "mensaje", "responder", "ignorar", "msg", "tell", "w", "r", "reply", "ignore", "discord", "voicechat", "audioplayer"
	);

	/** Lo que distingue a cada juego en los títulos de Bedrock, por el nombre de su orden. */
	private static final Map<String, String> MARCAS = Map.of("calva", "1", "menu", "2", "patata", "3", "creeper", "4", "dice", "5", "brocha", "6", "esbirros", "7", "guardia", "8", "contrarreloj", "9");

	private enum Fase {
		NADA, VOTO, ESPERA, CUENTA, JUEGO, FINAL
	}

	/** Lo que llevaba encima antes de entrar. Se guarda en su archivo: si el servidor se corta, al volver lo recupera. */
	private static final AttachmentType<Obra.Estado> ANTES = AttachmentRegistry.create(
		Identifier.fromNamespaceAndPath(CalvosCraft.ID, "juegos"), b -> b.persistent(Obra.Estado.CODEC).copyOnDeath()
	);

	private static final long ARRANQUE = System.nanoTime();
	private static Fase fase = Fase.NADA;
	/** Tics desde que empezó la fase. */
	private static int t;
	private static int espera;
	private static Partida partida;
	/** Si la partida es el asalto del Rey Creeper. */
	private static boolean asalto;
	/** Si la partida es una de las tres del torneo. */
	private static boolean torneo;
	private static boolean colocado;
	/** Cuántas lonchas del escenario hay puestas. */
	private static int lonchas;
	private static final Set<UUID> APUNTADOS = new LinkedHashSet<>();
	/** Las invitaciones de amigos a esta votación y a su partida: «quien invita» «a quién». */
	private static final Set<String> INVITADOS = new HashSet<>();
	/** A quién invitará cada uno en cuanto vote o se apunte. */
	private static final Map<UUID, Set<UUID>> ELEGIDOS = new HashMap<>();
	/** Los últimos que se han enseñado en las tarjetas; nada, si no se ha enseñado ninguno en esta partida. */
	private static List<UUID> caras;
	/** Los que están ahora en el mundo de los juegos, con su partida. */
	private static final Map<UUID, Jugador> DENTRO = new HashMap<>();
	/** A los eliminados y a los que miran, cuándo pueden volver a lanzar. */
	private static final Map<UUID, Integer> LANZA = new HashMap<>();
	private static ServerBossEvent barra;
	/** La votación en marcha o la que ha dado esta partida; null en el torneo, en el asalto y en lo que empieza un administrador. */
	private static Votacion votacion;
	/** Hasta qué tic de la espera se ve el sorteo. */
	private static int revela;
	/** Si es una partida de una sola persona, por el récord. */
	private static boolean solo;
	/** Las partidas que llevan encadenadas los mismos jugadores. */
	private static int seguidas;
	private static int acabo = -DESCANSO;
	/** Cuándo terminó el último juego o la última votación sin gente, y cuándo el último juego: de lo primero depende la votación siguiente; de lo segundo, el globo de carga. */
	private static int ultimo = -RITMO_MAXIMO, jugado = -HUECO;
	/** Antes de ese momento no se vota, y desde cuándo hay dos personas o más. */
	private static int noAntes = PRIMERA, acompanados = -1;
	/** Las votaciones seguidas en las que no ha habido con quién jugar. */
	private static int desiertas;
	/** Hasta cuándo no se avisa a cada uno, y hasta cuándo se espera a los que están de camino. */
	private static final Map<UUID, Integer> CALLADOS = new HashMap<>(), VIENEN = new HashMap<>();
	/** Las veces seguidas que cada uno ha dejado pasar la votación sin contestar. */
	private static final Map<UUID, Integer> CALLAN = new HashMap<>();
	/** Hasta cuándo no se vuelve a invitar a cada uno a una guardia. */
	private static final Map<UUID, Integer> CONVOCADOS = new HashMap<>();

	private Juegos() {
	}

	/** Las vigésimas de segundo que han pasado de verdad. No son los tics del servidor: sin nadie conectado se paran, y quien entra después esperaría lo que faltaba el día anterior. */
	static int ahora() {
		return (int) ((System.nanoTime() - ARRANQUE) / 50_000_000);
	}

	public static boolean juega(Entity j) {
		return j.hasAttached(ANTES);
	}

	/** Si está en la partida solo para verla, porque lo han eliminado o porque ha llegado tarde. No cuenta para nada de lo que pasa en el escenario: ni empuja, ni para golpes o flechas, ni recoge nada, ni lo persiguen. */
	public static boolean mira(Entity e) {
		return e instanceof ServerPlayer j && DENTRO.get(j.getUUID()) instanceof Jugador p && p.j == j && !p.vivo;
	}

	/** Quien juega no recibe a quien mira: si su juego no sabe que está ahí, no puede chocar con él ni darle un golpe destinado a otro. */
	public static boolean oculto(Entity e, ServerPlayer para) {
		return mira(e) && DENTRO.get(para.getUUID()) instanceof Jugador p && p.vivo;
	}

	/** Ha pasado de jugar a mirar, o al revés: se envía o se retira ahora mismo, sin esperar a que cambie de cubo. */
	private static void mostrar(Jugador p) {
		var seguidas = ((ChunkMapAccessor) partida.nivel.getChunkSource().chunkMap).calvoscraft$seguidas();
		for (Jugador otro : DENTRO.values()) {
			if (otro == p || otro.j.level() != partida.nivel || p.j.level() != partida.nivel) {
				continue;
			}
			if (seguidas.get(p.j.getId()) instanceof TrackedEntityAccessor s) {
				s.calvoscraft$mirar(otro.j);
			}
			if (seguidas.get(otro.j.getId()) instanceof TrackedEntityAccessor s) {
				s.calvoscraft$mirar(p.j);
			}
		}
	}

	/** Lo que llevaba encima antes de entrar. */
	static Obra.Estado guardado(ServerPlayer j) {
		return j.getAttached(ANTES);
	}

	static void guardar(ServerPlayer j, Obra.Estado e) {
		j.setAttached(ANTES, e);
	}


	// --- Avisos ---------------------------------------------------------------------------------------

	static void sonar(ServerPlayer j, SoundEvent cual, float fuerza, float tono) {
		j.connection.send(new ClientboundSoundPacket(net.minecraft.core.Holder.direct(cual), SoundSource.PLAYERS, j.getX(), j.getY(), j.getZ(), fuerza, tono, Azar.SORTEO.nextLong()));
	}

	/** En grande. Con el modpack, en el rótulo de la parte baja, con el logo del juego (cliente/Rotulos); sin él, el título de Minecraft. */
	static void titulo(ServerPlayer j, String titulo, String debajo, int entra, int dura, int sale) {
		if (ServerPlayNetworking.canSend(j, RotuloPayload.TYPE)) {
			ServerPlayNetworking.send(j, new RotuloPayload(partida == null ? "juegos" : "juego_" + partida.tipo.clave(), partida == null ? "Los Juegos del Calvo" : partida.tipo.nombre, titulo, debajo, entra, dura, sale));
			return;
		}
		grande(j, partida == null ? "" : marca(partida.tipo.clave()), titulo, debajo, entra, dura, sale);
	}

	/** En Bedrock, el rótulo lo dibuja nuestro paquete, que sabe el juego por una marca que no se ve (herramientas/generar_rotulo_bedrock.py). */
	static String marca(String clave) {
		return MARCAS.containsKey(clave) ? "§" + MARCAS.get(clave) + "§r" : "";
	}

	/** El título de Minecraft. @param marca la del juego: solo la reciben los de Bedrock */
	static void grande(ServerPlayer j, String marca, String titulo, String debajo, int entra, int dura, int sale) {
		marca = Bedrock.es(j) ? marca : "";
		j.connection.send(new ClientboundSetTitlesAnimationPacket(entra, dura, sale));
		j.connection.send(new ClientboundSetSubtitleTextPacket(Texto.de(debajo)));
		// Sin nada más que la marca, Bedrock no enseña ni el título ni lo de debajo: basta un espacio.
		j.connection.send(new ClientboundSetTitleTextPacket(Component.literal(marca).append(titulo.isEmpty() && !marca.isEmpty() ? Component.literal(" ") : Texto.de(titulo))));
	}

	private static void encima(ServerPlayer j, String texto) {
		j.sendSystemMessage(Texto.de(texto), true);
	}

	private static void decir(String texto) {
		DENTRO.values().forEach(p -> p.j.sendSystemMessage(Texto.de(texto)));
	}

	/** El cliente mueve a su propio jugador: hay que decírselo a él. */
	static void mover(ServerPlayer j, Vec3 a) {
		j.connection.send(new ClientboundSetEntityMotionPacket(j.getId(), a));
	}

	// --- Convocar y apuntarse -------------------------------------------------------------------------

	static List<ServerPlayer> conectados() {
		return CalvosCraft.servidor().getPlayerList().getPlayers().stream().filter(j -> Sesion.iniciada(j) && !j.isSpectator()).toList();
	}

	static Partida actual() {
		return partida;
	}

	static boolean enEspera() {
		return fase == Fase.ESPERA;
	}

	/** Si hay una partida, acaba de terminar o se va a votar enseguida: el globo de carga espera para no juntar los avisos. */
	static boolean ocupados() {
		return fase != Fase.NADA && !solo && !deGuardia() || ahora() - jugado < HUECO || !Marcador.apagado() && (Asalto.cerca() || Torneo.cerca() || acompanados >= 0 && falta() < CERCA);
	}

	/** Acaba de aterrizar un globo de carga: la votación siguiente deja un rato para ir a por él. */
	static void aplazar() {
		noAntes = Math.max(noAntes, ahora() + HUECO);
	}

	// --- Cuándo toca ----------------------------------------------------------------------------------

	/** Del final de un juego a la votación del siguiente. */
	private static int ritmo() {
		return conectados().size() < POCOS ? RITMO : Math.min(RITMO_MAXIMO, RITMO << desiertas);
	}

	/** Los tics que faltan para la siguiente votación, si hay al menos dos personas. */
	private static int falta() {
		return Math.max(Math.max(noAntes, ultimo + ritmo()), acompanados + COMPANIA) - ahora();
	}

	/** Lo que se lee en el menú: «En unos 25 min». */
	static String cuando() {
		if (Asalto.cerca()) {
			return "Después del asalto";
		}
		if (Torneo.cerca()) {
			return "Después del torneo";
		}
		if (Caza.enMarcha()) {
			return "Después de la noche de caza";
		}
		if (acompanados < 0) {
			return "Con 2 jugadores o más";
		}
		int m = Math.max(0, falta()) / MINUTO;
		return m < 5 ? "En menos de 5 min" : "En unos " + (m + 4) / 5 * 5 + " min";
	}

	/** Una vez por segundo, sin nada en marcha. No coincide con los avisos de los eventos que tienen su hora. */
	private static void llamar() {
		if (!Marcador.apagado() && acompanados >= 0 && falta() <= 0 && ahora() - acabo >= DESCANSO && !Asalto.cerca() && !Torneo.cerca() && !Caza.cerca()) {
			seguidas = 0;
			preguntar(null);
		}
	}

	// --- Votar ----------------------------------------------------------------------------------------

	/** Empieza una votación. @param jugaron los que acaban de jugar, si es para jugar otra; null, para todos */
	private static void preguntar(Set<UUID> jugaron) {
		votacion = new Votacion(jugaron == null ? conectados().size() : jugaron.size(), jugaron);
		fase = Fase.VOTO;
		t = 0;
		espera = votacion.dura();
		APUNTADOS.clear();
		INVITADOS.clear();
	}

	/** La votación que está abierta, o null. */
	static Votacion votacion() {
		return fase == Fase.VOTO ? votacion : null;
	}

	/** Votar es apuntarse. Desde fuera de la ciudad, el voto se cuenta al llegar. */
	static void votar(ServerPlayer j, int cual) {
		if (fase != Fase.VOTO || cual < 0 || cual >= votacion.opciones.size()) {
			participar(j); // Ha llegado tarde: si ya hay partida, se apunta o entra a mirar.
		} else if (!Viajes.estaEnCasa(j)) {
			viajar(j, () -> votar(j, cual));
		} else if (puede(j)) {
			Integer antes = votacion.voto(j);
			APUNTADOS.add(j.getUUID());
			CALLADOS.remove(j.getUUID());
			CALLAN.remove(j.getUUID());
			votacion.votar(j, cual, espera - t);
			if (antes == null || antes != cual) {
				sonar(j, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F, 1);
			}
			if (!Votacion.conTarjeta(j) && !AvisosBedrock.puede(j)) {
				votado(j);
			}
			traer(j);
		}
	}

	/** Lo que se contesta en la tarjeta: «votacion:1», o que no. */
	static void contestar(ServerPlayer j, String id, boolean acepta) {
		if (!acepta) {
			if (APUNTADOS.contains(j.getUUID())) {
				dejar(j);
			} else if (fase == Fase.VOTO) {
				votacion.dejar(j);
				CALLADOS.put(j.getUUID(), ahora() + CALMA_NO);
			}
			return;
		}
		String cual = id.substring(Votacion.TARJETA.length()).replaceFirst("^:", "");
		if (cual.matches("[0-9]")) {
			votar(j, Integer.parseInt(cual));
		}
	}

	private static void votado(ServerPlayer j) {
		Integer cual = votacion.voto(j);
		if (cual != null) {
			encima(j, "&a&lTu voto: &f" + votacion.opciones.get(cual).nombre + " &7· &fSorteo en &e" + Math.max(1, (espera - t) / 20) + " s");
		}
	}

	private static void votando(MinecraftServer servidor) {
		if (t % 20 != 0) {
			return;
		}
		APUNTADOS.removeIf(id -> servidor.getPlayerList().getPlayer(id) == null);
		votacion.quedan(APUNTADOS);
		caminantes(servidor);
		int faltan = votacion.acortar(espera - t);
		boolean antes = faltan < espera - t;
		espera = t + faltan;
		List<ServerPlayer> hay = conectados();
		if (faltan <= 0 && VIENEN.isEmpty()) {
			sortear(hay);
			return;
		}
		for (ServerPlayer j : hay) {
			boolean calla = !votacion.otra() && ahora() < CALLADOS.getOrDefault(j.getUUID(), 0) || !Notificaciones.quiere(j, Notificaciones.Tipo.JUEGOS);
			if (votacion.ensenar(j, faltan, antes, calla) && !votacion.otra()) {
				CALLADOS.put(j.getUUID(), ahora() + CALMA);
			}
			if (!Votacion.conTarjeta(j) && !AvisosBedrock.puede(j)) {
				votado(j);
			}
		}
	}

	/** Quien venía de fuera y se ha movido, o tarda demasiado, ya no viene. */
	private static void caminantes(MinecraftServer servidor) {
		VIENEN.entrySet().removeIf(e -> {
			ServerPlayer j = servidor.getPlayerList().getPlayer(e.getKey());
			if (j != null && Viajes.sale(j) && ahora() <= e.getValue()) {
				return false;
			}
			if (j != null) {
				Peticiones.repetir(j, INVITACION);
			}
			return true;
		});
	}

	/** Se acaba de votar. Si hay con quién jugar, sale un voto; si no, se queda para otro rato. */
	private static void sortear(List<ServerPlayer> hay) {
		ELEGIDOS.clear();
		hay.forEach(j -> Peticiones.quitarTodas(j, DE_AMIGO));
		if (!votacion.otra()) { // A quien no hace caso, cada vez se le pregunta menos.
			for (UUID id : votacion.callan()) {
				CALLADOS.put(id, ahora() + (CALMA_NO << Math.min(2, CALLAN.merge(id, 1, Integer::sum) - 1)));
			}
		}
		Tipo cual = votacion.bastan() ? votacion.sortear() : null;
		boolean todos = hay.stream().allMatch(j -> APUNTADOS.contains(j.getUUID())); // Si ya están todos, no hay a quién esperar.
		if (cual == null || !preparar(cual, votacion.giro() + (todos ? CORTA : TRAS_SORTEO))) {
			votacion.cerrar(hay, Set.of(), 0);
			for (ServerPlayer j : hay) {
				if (APUNTADOS.contains(j.getUUID())) {
					j.sendSystemMessage(Texto.aviso(votacion.otra() ? "&fNo habéis votado bastantes para jugar otra." : "&fNo ha votado nadie más: esta vez no hay partida."));
				}
			}
			desiertas = votacion.otra() ? desiertas : Math.min(2, desiertas + 1);
			acabar();
			return;
		}
		revela = votacion.giro();
		votacion.cerrar(hay, APUNTADOS, espera);
	}

	/** El sorteo ha terminado: a quien juega sin tarjetas se le dice en grande, y a quien tiene silenciados los juegos, una línea en el chat. */
	private static void revelar() {
		int faltan = Math.max(1, (espera - t) / 20);
		for (ServerPlayer j : conectados()) {
			if (APUNTADOS.contains(j.getUUID())) {
				if (!Votacion.conTarjeta(j)) {
					titulo(j, "&6&l" + partida.tipo.nombre, "&fEmpieza en &e" + faltan + " s", 5, 50, 10);
					sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5F, 1.4F);
				}
			} else if (!votacion.otra() && !juega(j) && !Notificaciones.quiere(j, Notificaciones.Tipo.JUEGOS)) {
				var linea = Texto.destacado("evento", "&f&lJuegos del Calvo&f: " + partida.tipo.nombre + " empieza en " + faltan + " segundos. ");
				j.sendSystemMessage(linea.append(Texto.boton("&a[Participar]", "/juegos participar", "&f" + partida.tipo.reglas() + "\n&7Tu inventario queda guardado y vuelves a donde estabas")));
			}
		}
	}

	// --- Apuntarse ------------------------------------------------------------------------------------

	static boolean apuntado(ServerPlayer j) {
		return APUNTADOS.contains(j.getUUID());
	}

	/** Lo que encabeza las tarjetas de la convocatoria: de qué es y cuántos van. */
	private static String cabecera() {
		int n = APUNTADOS.size();
		if (deGuardia()) {
			return "Juegos del Calvo · " + n + " de " + CUPO;
		}
		return (asalto ? "Asalto del Rey Creeper" : torneo ? "Torneo de los viernes" : "Juegos del Calvo") + (n == 0 ? "" : n == 1 ? " · 1 apuntado" : " · " + n + " apuntados");
	}

	/** Lo que se gana, para los anuncios: lo más que puede dar y, si es una cita, lo que da por participar. Vacío si hoy ya no puede ganar más. */
	private static String premio(ServerPlayer j, Tipo cual) {
		if (asalto) {
			return Marcador.asaltado(j.getUUID()) ? "" : "Gana hasta ¤" + Asalto.GANAR + ". Por participar, ¤" + Asalto.PARTICIPAR + ". ";
		}
		if (torneo) {
			return "Gana hasta ¤" + Torneo.total(0) + ". Por participar, ¤" + Torneo.participar() + ". ";
		}
		int n = hasta(j, cual);
		return n == 0 ? "" : "Gana hasta ¤" + n + ". ";
	}

	static int hasta(ServerPlayer j, Tipo cual) {
		if (cual == Tipo.ESBIRROS && Parcelas.cuenta(j.getUUID()).diaEsbirros != Economia.hoy()) {
			return PAGA_ESBIRROS;
		}
		return Marcador.cabe(j.getUUID(), cual == Tipo.GUARDIA ? Guardia.premio(true) : cual == Tipo.ESBIRROS ? PAGA_JEFE_TOPE : PAGA_GANAR);
	}

	/** Los nombres de los apuntados, para leerlos de corrido. */
	private static String lista() {
		List<String> l = APUNTADOS.stream().map(id -> CalvosCraft.servidor().getPlayerList().getPlayer(id)).filter(java.util.Objects::nonNull).map(j -> j.getGameProfile().name()).toList();
		if (l.size() < 2) {
			return "Aún no se ha apuntado nadie más.";
		}
		List<String> ven = l.size() > 6 ? l.subList(0, 5) : l.subList(0, l.size() - 1);
		return "Sois " + l.size() + ": " + String.join(", ", ven) + (l.size() > 6 ? " y " + (l.size() - 5) + " más." : " y " + l.getLast() + ".");
	}

	/** Los apuntados o, si ya se está jugando, los que juegan. */
	static List<String> participantes() {
		return fase == Fase.ESPERA ? APUNTADOS.stream().map(id -> CalvosCraft.servidor().getPlayerList().getPlayer(id)).filter(java.util.Objects::nonNull).map(j -> j.getGameProfile().name()).toList()
			: partida == null ? List.of() : partida.todos.stream().filter(p -> p.juega).map(Partida.Jugador::nombre).toList();
	}

	static boolean acabada() {
		return fase == Fase.FINAL;
	}

	/** Los segundos que faltan para que empiece la que se está convocando. */
	static int faltan() {
		return Math.max(1, (espera - t) / 20);
	}

	/** Las caras de los apuntados, a todos los que llevan el modpack, si han cambiado. */
	private static void caras() {
		if (List.copyOf(APUNTADOS).equals(caras)) {
			return;
		}
		caras = List.copyOf(APUNTADOS);
		var que = new ParticipantesPayload(minimo(), APUNTADOS.stream().map(id -> CalvosCraft.servidor().getPlayerList().getPlayer(id)).filter(java.util.Objects::nonNull).map(j -> new ParticipantesPayload.Quien(j.getUUID(), j.getGameProfile().name())).toList());
		for (ServerPlayer j : conectados()) {
			if (ServerPlayNetworking.canSend(j, ParticipantesPayload.TYPE)) {
				ServerPlayNetworking.send(j, que);
			}
		}
	}

	/** Al dejar la lista o decir que no: cómo volver. */
	private static void comoVolver(ServerPlayer j, String antes) {
		if (Bedrock.es(j)) {
			j.sendSystemMessage(Texto.aviso(antes + "Puedes unirte a cualquier partida en curso. ").append(Texto.boton("&a[Ver los juegos]", "/juegos", "")));
			return;
		}
		var linea = Texto.aviso(antes + "Con ");
		linea.append(Texto.boton("&e/juegos", "/juegos", "&fAbrir los Juegos del Calvo"));
		j.sendSystemMessage(linea.append(Texto.de(" &fpuedes unirte a cualquier partida en curso.")));
	}

	/** Cambia quién está apuntado: lo ven al momento los que esperan y los que aún no han contestado. */
	private static void alDia() {
		caras();
		for (UUID id : APUNTADOS) {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			if (j != null) {
				ficha(j);
			}
		}
		Peticiones.titular(INVITACION, cabecera());
	}

	/** A quien ya está apuntado y ve las tarjetas, la suya al día. A los demás, cuántos van. @return si la tiene */
	private static boolean ficha(ServerPlayer j) {
		if (!Peticiones.conTarjetas(j)) {
			return false;
		}
		int quedan = Math.max(1, espera - t);
		boolean adelanta = puedeAdelantar(j);
		return Peticiones.mostrar(j, new PeticionPayload(APUNTADO, "juego_" + partida.tipo.clave(), null, cabecera(), partida.tipo.nombre, solo ? "Juegas por el récord. " + aBatir(j, partida.tipo) : "Estás en la lista. " + (quienFalta().isEmpty() ? "" : quienFalta() + ". ") + lista(), adelanta ? "Empezar ya" : "Ver los juegos", "Salir de la lista", quedan, deGuardia() ? ESPERA_GUARDIA : votacion == null ? ESPERA : TRAS_SORTEO), adelanta ? "/juegos guardia" : "/juegos", "/juegos salir");
	}

	/** Deja lista la partida: mientras se espera, se coloca el escenario. @return si se puede jugar */
	private static boolean preparar(Tipo cual, int dura) {
		ServerLevel nivel = CalvosCraft.servidor().getLevel(MUNDO);
		if (nivel == null) {
			CalvosCraft.LOG.error("Falta la dimensión calvoscraft:juegos");
			return false;
		}
		partida = cual.nueva(nivel);
		fase = Fase.ESPERA;
		t = 0;
		revela = 0;
		espera = dura;
		colocado = false;
		lonchas = 0;
		caras = null;
		return true;
	}

	/** Sin votar: el torneo, el asalto, lo que empieza un administrador y las partidas por el récord. */
	private static void convocar(Tipo cual, ServerPlayer quien) {
		if (!preparar(cual, solo ? CORTA : torneo && !Torneo.primera() ? SEGUIDO : ESPERA)) {
			return;
		}
		APUNTADOS.clear();
		INVITADOS.clear();
		if (torneo && !Torneo.primera()) {
			APUNTADOS.addAll(Torneo.siguen());
			return; // El resto ya sabe que hay torneo: puede entrar desde /juegos.
		}
		if (quien != null) {
			APUNTADOS.add(quien.getUUID());
		}
		caras();
		if (solo) {
			return; // Es de una sola persona: a los demás no se les avisa.
		}
		for (ServerPlayer j : conectados()) {
			boolean cita = asalto || torneo;
			if (j == quien || !cita && ahora() < CALLADOS.getOrDefault(j.getUUID(), 0)) {
				continue;
			}
			CALLADOS.put(j.getUUID(), ahora() + CALMA);
			boolean quiere = Notificaciones.quiere(j, cita ? Notificaciones.Tipo.EVENTOS : Notificaciones.Tipo.JUEGOS); // Si no, solo la línea del chat.
			if (cita && quiere) {
				sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.4F, 1.4F);
			}
			boolean fuera = !Viajes.estaEnCasa(j);
			if (quiere && Peticiones.mostrar(j, new PeticionPayload(INVITACION, "juego_" + cual.clave(), null, cabecera(), cual.nombre, premio(j, cual) + (fuera ? cual.breve() + ". Se juega en la ciudad: viajas al aceptar." : cual.reglas()), fuera ? "Ir a jugar" : "Participar", "Ahora no", ESPERA, ESPERA), "/juegos participar", "", fuera)) {
				continue;
			}
			var linea = Texto.destacado("evento", asalto ? "&f&lAsalto del Rey Creeper &fen 1 minuto. " + Asalto.premio() + " " : torneo ? "&f&lTorneo &fen 1 minuto. Primer juego: " + cual.nombre + ". " + Torneo.premio() + " " : "&f&lJuegos del Calvo&f: " + cual.nombre + " en 1 minuto. " + (hasta(j, cual) == 0 ? "" : "Gana hasta &e¤" + hasta(j, cual) + "&f. "));
			j.sendSystemMessage(linea.append(Texto.boton("&a[Participar]", "/juegos participar", "&f" + cual.reglas() + "\n&7Tu inventario queda guardado y vuelves a donde estabas")));
		}
	}

	/**
	 * Por el récord se juega sin compañía y cuando se quiera, a los juegos que lo admiten. Solo hay una partida a la vez, así que no se empieza una si está a punto de votarse o de llegar una cita.
	 * @return por qué no se puede ahora, o null si se puede
	 */
	static String ocupado() {
		return Marcador.apagado() ? "Los juegos están desactivados por ahora" : fase == Fase.VOTO ? "Hay una votación en marcha" : fase != Fase.NADA ? "Hay una partida en marcha"
			: Torneo.cerca() || Torneo.enMarcha() || Asalto.cerca() ? "Está a punto de empezar un evento" : acompanados >= 0 && falta() < CERCA ? "Está a punto de empezar una votación" : null;
	}

	/** Lo que hay que superar: su mejor marca y el récord. */
	private static String aBatir(ServerPlayer j, Tipo cual) {
		int mia = Marcador.propia(cual.clave(), j.getUUID());
		Marcador.Marca m = Marcador.marca(cual.clave());
		return m == null ? "Aún no lo ha conseguido nadie." : m.quien.equals(j.getUUID()) ? "Es tuyo: " + cual.medida(m.valor) + "." : "Lo tiene " + Parcelas.nombre(m.quien) + ": " + cual.medida(m.valor) + "." + (mia == 0 ? "" : " Tu mejor marca: " + cual.medida(mia) + ".");
	}

	static void jugarSolo(ServerPlayer j, Tipo cual) {
		if (!cual.conMarca()) {
			MenuJuegos.abrir(j);
		} else if (ocupado() instanceof String por) {
			encima(j, "&f" + por + ". Inténtalo después");
		} else if (ahora() - acabo < DESCANSO) {
			encima(j, "&fEl escenario se está limpiando. Disponible en &e" + (DESCANSO - ahora() + acabo + 19) / 20 + " s");
		} else if (puede(j)) {
			solo = true;
			convocar(cual, j);
			alDia();
			nota(j);
		}
	}

	/** Lo empieza un administrador, sin votación. */
	private static void empezar(ServerPlayer j, Tipo cual) {
		if (fase != Fase.NADA || Torneo.enMarcha() || ahora() - acabo < DESCANSO) {
			encima(j, "&fHay una partida en marcha o acaba de terminar");
		} else if (cual == Tipo.GUARDIA) {
			if (puede(j)) {
				convocarGuardia(j);
			}
		} else if (!cual.convocable()) {
			encima(j, "&f" + cual.nombre + " solo sale en el asalto: &esábado a las 22:00");
		} else if (puede(j)) {
			convocar(cual, j);
			alDia();
			nota(j);
		}
	}

	// --- La guardia -----------------------------------------------------------------------------------

	/** Si lo que hay en marcha es una guardia. */
	static boolean deGuardia() {
		return partida != null && partida.tipo == Tipo.GUARDIA;
	}

	/** Por qué no se puede empezar ahora una guardia, o null si se puede. Dura más que una partida por el récord: tiene que haber terminado cuando llegue la votación o el evento. */
	static String sinRato() {
		if (ocupado() instanceof String por) {
			return por;
		}
		return Caza.enMarcha() ? "La noche de caza está en marcha" : Caza.cerca(RATO) ? "Falta poco para la noche de caza" : Asalto.cerca(RATO) ? "Falta poco para el asalto" : Torneo.cerca(RATO) ? "Falta poco para el torneo"
			: acompanados >= 0 && falta() < RATO * MINUTO ? "Falta poco para la próxima votación" : null;
	}

	/** La orden /juegos guardia: la empieza o, si ya hay una esperando, se une. Si la repite el primero de la lista, no se espera a nadie más. */
	static void guardia(ServerPlayer j) {
		if (juega(j) || fase == Fase.ESPERA && deGuardia() && !APUNTADOS.contains(j.getUUID())) {
			participar(j);
		} else if (puedeAdelantar(j)) {
			espera = t + CORTA;
			Peticiones.acortar(INVITACION, CORTA);
			alDia();
			nota(j);
		} else if (apuntado(j) && deGuardia()) {
			nota(j);
		} else if (sinRato() instanceof String por) {
			encima(j, "&f" + por + ". Inténtalo después");
		} else if (!Viajes.estaEnCasa(j)) {
			viajar(j, () -> guardia(j));
		} else if (ahora() - acabo < DESCANSO) {
			encima(j, "&fEl escenario se está limpiando. Disponible en &e" + (DESCANSO - ahora() + acabo + 19) / 20 + " s");
		} else if (puede(j)) {
			convocarGuardia(j);
		}
	}

	/** Si es el primero de la lista de una guardia y aún se espera a más gente. */
	static boolean puedeAdelantar(ServerPlayer j) {
		return deGuardia() && fase == Fase.ESPERA && espera - t > CORTA && !APUNTADOS.isEmpty() && APUNTADOS.iterator().next().equals(j.getUUID());
	}

	/** Si ya no cabe nadie más. Quien viene de camino tiene su sitio guardado. */
	static boolean completa(ServerPlayer j) {
		return deGuardia() && !APUNTADOS.contains(j.getUUID()) && !VIENEN.containsKey(j.getUUID()) && APUNTADOS.size() + VIENEN.size() >= CUPO;
	}

	/** No se avisa a todo el servidor: solo a los amigos de quien la empieza, sin sonido y como mucho una vez cada hora. Los demás la ven en /juegos y se pueden unir. */
	private static void convocarGuardia(ServerPlayer quien) {
		if (!preparar(Tipo.GUARDIA, ESPERA_GUARDIA)) {
			return;
		}
		APUNTADOS.clear();
		APUNTADOS.add(quien.getUUID());
		String nombre = quien.getGameProfile().name();
		for (ServerPlayer j : conectados()) {
			if (j == quien || !Amistades.son(quien.getUUID(), j.getUUID()) || !Notificaciones.quiere(j, Notificaciones.Tipo.JUEGOS) || ahora() < Math.max(CALLADOS.getOrDefault(j.getUUID(), 0), CONVOCADOS.getOrDefault(j.getUUID(), 0))) {
				continue;
			}
			CONVOCADOS.put(j.getUUID(), ahora() + REINVITA);
			boolean fuera = !Viajes.estaEnCasa(j);
			String que = "Te invita " + nombre + ". " + (fuera ? "Se juega en la ciudad: viajas al aceptar." : Tipo.GUARDIA.breve() + " durante cinco oleadas.");
			if (Peticiones.mostrar(j, new PeticionPayload(INVITACION, "juego_guardia", null, cabecera(), Tipo.GUARDIA.nombre, premio(j, Tipo.GUARDIA) + que, fuera ? "Ir a jugar" : "Participar", "Ahora no", ESPERA_GUARDIA, ESPERA_GUARDIA), "/juegos participar", "", fuera)) {
				continue;
			}
			var linea = Texto.aviso("&e" + nombre + " &fte invita a La guardia de la fortaleza. Empieza en " + ESPERA_GUARDIA / 20 + " segundos. ");
			j.sendSystemMessage(Bedrock.es(j) ? linea.append(Texto.de("Para jugar: &e/juegos"))
				: linea.append(Texto.boton("&a[Participar]", "/juegos participar", "&f" + Tipo.GUARDIA.reglas() + "\n&7Tu inventario queda guardado y vuelves a donde estabas")));
		}
		alDia();
		nota(quien);
	}

	private static String numero(int n) {
		return n == 2 ? "dos" : "tres";
	}

	/** Cuántos tienen que apuntarse para que empiece. */
	private static int minimo() {
		return torneo ? Torneo.hacenFalta() : partida.tipo.minimo();
	}

	/** «Faltan 2 jugadores», o nada si ya son bastantes. Entre dos se entiende sin decirlo. */
	private static String quienFalta() {
		int n = minimo() - APUNTADOS.size();
		return minimo() < 3 || n <= 0 ? "" : n == 1 ? "Falta 1 jugador" : "Faltan " + n + " jugadores";
	}

	/** Si está en condiciones de entrar; si no, se lo dice. */
	private static boolean puede(ServerPlayer j) {
		if (!Viajes.enCasa(j)) {
			return false;
		}
		if (Combate.enCombate(j)) {
			encima(j, "&cEstás en combate: no puedes jugar todavía");
			return false;
		}
		if (j.gameMode() != GameType.SURVIVAL && !Obra.activa(j)) {
			encima(j, "&fPara participar, vuelve antes a &e/gamemode survival");
			return false;
		}
		return j.isAlive();
	}

	/** Ha contestado que no: que no se le insista. */
	static void callar(ServerPlayer j) {
		if (!deGuardia()) { // Quien no quiere una guardia puede querer la próxima votación.
			CALLADOS.put(j.getUUID(), ahora() + CALMA_NO);
		}
		if (fase == Fase.ESPERA) {
			comoVolver(j, "&f");
		}
	}

	/** Desde fuera de la ciudad: va y, al llegar, queda apuntado. La partida lo espera. */
	static void viajar(ServerPlayer j) {
		viajar(j, () -> participar(j));
	}

	private static void viajar(ServerPlayer j, Runnable alLlegar) {
		VIENEN.put(j.getUUID(), ahora() + CAMINO);
		Viajes.salir(j, () -> {
			Bienvenida.alSpawn(j);
			VIENEN.remove(j.getUUID());
			alLlegar.run();
		});
	}

	/** Si la partida es de una sola persona, por el récord: los demás solo pueden mirarla. */
	static boolean porElRecord() {
		return solo;
	}

	/** Si se está convocando una partida y aún no se ha apuntado. */
	static boolean espera(ServerPlayer j) {
		return fase == Fase.ESPERA && !solo && !APUNTADOS.contains(j.getUUID()) && !completa(j);
	}

	private static void nota(ServerPlayer j) {
		if (Peticiones.conTarjetas(j)) {
			return; // Lo confirma su tarjeta.
		}
		int s = Math.max(1, (espera - t) / 20);
		encima(j, "&a&lTe has apuntado &7· &fEmpieza en &e" + s + " s");
	}

	/** Se apunta a la que se está convocando; si ya ha empezado, entra a mirar. */
	static void participar(ServerPlayer j) {
		if (Contrarreloj.corre(j)) {
			encima(j, "&fTermina antes la contrarreloj, o sal de ella con &e/contrarreloj salir");
		} else if (juega(j)) {
			encima(j, "&fYa estás en la partida");
		} else if (fase == Fase.NADA || fase == Fase.VOTO || fase == Fase.FINAL) {
			MenuJuegos.abrir(j);
		} else if (fase == Fase.ESPERA && solo && !APUNTADOS.contains(j.getUUID())) {
			encima(j, "&fPodrás ver la partida en &e" + faltan() + " s");
		} else if (fase == Fase.ESPERA && completa(j)) {
			encima(j, "&fLa guardia está completa. Podrás verla en &e" + faltan() + " s");
		} else if (fase == Fase.ESPERA && !APUNTADOS.contains(j.getUUID()) && !Viajes.estaEnCasa(j)) {
			viajar(j);
		} else if (!puede(j)) {
			return;
		} else if (fase == Fase.ESPERA) {
			Peticiones.quitar(j, INVITACION);
			CALLADOS.remove(j.getUUID());
			if (APUNTADOS.add(j.getUUID())) {
				for (UUID id : APUNTADOS) {
					ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
					if (otro != null && otro != j && !Peticiones.conTarjetas(otro)) {
						encima(otro, "&e" + j.getGameProfile().name() + " &fse apunta. Ya sois &e" + APUNTADOS.size());
					}
				}
			}
			alDia();
			sonar(j, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1);
			nota(j);
			traer(j);
		} else {
			entrar(j, false, 0, 1);
			titulo(j, "", "&fVuela para ver mejor" + (conTomates(j) ? ". &eLanza tomates" : ""), 5, 50, 15);
		}
	}

	// --- Invitar a un amigo ---------------------------------------------------------------------------

	/** Si se está votando o esperando a que empiece la partida. */
	private static boolean abierta() {
		return fase == Fase.VOTO || fase == Fase.ESPERA;
	}

	/** Si participa y aún puede invitar a esa persona. */
	static boolean invitable(ServerPlayer j, UUID id) {
		return abierta() && apuntado(j) && !APUNTADOS.contains(id) && !INVITADOS.contains(j.getUUID() + " " + id);
	}

	/** @return lo que se le dice, o null si antes tiene que votar o apuntarse: se le abre el menú */
	static String invitar(ServerPlayer j, UUID quien) {
		UUID id = Cuentas.titular(quien);
		String nombre = Parcelas.nombre(id);
		if (!Amistades.son(j.getUUID(), id)) {
			return "Solo puedes invitar a tus amigos. Envíale antes una solicitud a " + nombre + ".";
		}
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (otro == null || !Amistades.enLinea(j.getUUID(), id)) {
			return nombre + " no está en línea.";
		}
		if (Marcador.apagado()) {
			return "Los Juegos del Calvo están desactivados.";
		}
		if (abierta() && APUNTADOS.contains(id)) {
			return nombre + " ya participa.";
		}
		if (!abierta() || !apuntado(j)) { // Se guarda: la recibe en cuanto vote o se apunte quien invita.
			ELEGIDOS.computeIfAbsent(j.getUUID(), k -> new LinkedHashSet<>()).add(id);
			if (abierta()) {
				MenuJuegos.abrir(j, (fase == Fase.VOTO ? "Vota un juego y " : "Participa y ") + nombre + " recibirá tu invitación.");
				return null;
			}
			CALLADOS.remove(j.getUUID()); // Quiere jugar: que no se le pase la votación.
			String cuando = cuando();
			return "Cuando votes el próximo juego, " + nombre + " recibirá tu invitación." + (fase == Fase.NADA ? " Próxima votación: " + cuando.substring(0, 1).toLowerCase(java.util.Locale.ROOT) + cuando.substring(1) + "." : "");
		}
		if (!INVITADOS.add(j.getUUID() + " " + id)) {
			return "Ya has invitado a " + nombre + ".";
		}
		if (!Nombres.ignora(otro, j)) {
			CALLADOS.put(id, ahora() + CALMA);
			boolean tarjeta = convidar(j, otro); // Con una basta. Si solo le llega la línea del chat, la que tenga se queda.
			if (tarjeta && fase == Fase.VOTO) {
				votacion.apartar(otro);
			} else if (tarjeta) {
				Peticiones.quitar(otro, INVITACION);
			}
		}
		return "Has invitado a " + nombre + (fase == Fase.VOTO ? " a votar el próximo juego." : " a «" + partida.tipo.nombre + "».");
	}

	/** @return si le ha salido la tarjeta */
	private static boolean convidar(ServerPlayer j, ServerPlayer otro) {
		String yo = j.getGameProfile().name();
		boolean vota = fase == Fase.VOTO;
		int quedan = Math.max(20, espera - t);
		String a = vota ? "votar el próximo juego" : "jugar a «" + partida.tipo.nombre + "»", orden = vota ? "/juegos" : "/juegos participar";
		String detalle = "Te invita a " + a + ". " + (vota ? "" : premio(otro, partida.tipo)) + (Viajes.estaEnCasa(otro) ? "" : "Se juega en la ciudad.");
		boolean tarjeta = Peticiones.mostrar(otro, new PeticionPayload(DE_AMIGO + j.getUUID(), "", j.getUUID(), "Juegos del Calvo", yo, detalle.strip(), vota ? "Votar" : "Participar", "Ahora no", quedan, Math.max(quedan, ESPERA)), orden, "");
		if (!tarjeta) {
			var linea = Texto.destacado("evento", "&f&l" + yo + "&f te invita a " + a + ". ");
			otro.sendSystemMessage(Bedrock.es(otro) ? linea.append(Texto.de("Para jugar: &e/juegos")) : linea.append(Texto.boton(vota ? "&a[Votar]" : "&a[Participar]", orden, "&f" + (vota ? "Ver los tres juegos" : partida.tipo.reglas()))));
		}
		return tarjeta;
	}

	/** Acaba de votar o de apuntarse: ya no espera ninguna invitación, y salen las que había guardado. */
	private static void traer(ServerPlayer j) {
		Peticiones.quitarTodas(j, DE_AMIGO);
		Set<UUID> suyos = ELEGIDOS.remove(j.getUUID());
		if (suyos != null) {
			suyos.stream().map(id -> invitar(j, id)).filter(java.util.Objects::nonNull).forEach(dice -> j.sendSystemMessage(Texto.aviso("&f" + dice)));
		}
	}

	/** El comando /juegos salir. */
	static void dejar(ServerPlayer j) {
		boolean seguia = Torneo.siguen().contains(j.getUUID());
		Torneo.dejar(j.getUUID());
		if (juega(j)) {
			Jugador p = DENTRO.get(j.getUUID());
			if (p != null && p.vivo && fase == Fase.JUEGO) {
				decir("&e" + p.nombre() + " &fse retira de la partida.");
			}
			sacar(j, true);
		} else if (APUNTADOS.remove(j.getUUID())) {
			Peticiones.quitar(j, APUNTADO);
			if (votacion != null) {
				votacion.dejar(j);
			}
			if (fase == Fase.ESPERA) {
				alDia();
			}
			comoVolver(j, torneo ? "&fHas dejado el torneo. " : partida == null ? "&fHas retirado tu voto. " : "&fYa no participas en «" + partida.tipo.nombre + "». ");
		} else if (seguia) {
			encima(j, "&fHas dejado el torneo");
		} else {
			encima(j, "&fNo estás en ninguna partida");
		}
	}

	// --- Entrar y salir -------------------------------------------------------------------------------

	/** Guarda lo que lleva encima y lo deja sin nada, para una partida o una contrarreloj. Hay que llamar después a {@link #devolver}. */
	static void apartar(ServerPlayer j) {
		if (Obra.activa(j)) {
			Obra.salir(j);
			encima(j, "&fEstabas en modo creativo · Volverás en supervivencia, con tu inventario"); // En lugar de «Has recuperado tu inventario».
		}
		Construir.apagar(j);
		Viajes.olvidar(j, "ha entrado en una partida");
		Noria.salir(j);
		j.stopRiding();
		j.closeContainer();
		j.inventoryMenu.removed(j); // Lo que tuviera a medio colocar vuelve al inventario.
		Obra.Estado antes = Obra.Estado.de(j);
		j.getInventory().clearContent();
		j.setAttached(ANTES, antes);
		j.removeAllEffects();
		j.setHealth(j.getMaxHealth());
	}

	private static void entrar(ServerPlayer j, boolean compite, int i, int n) {
		Contrarreloj.dejar(j, true);
		apartar(j);
		Jugador p = new Jugador(j, j.position(), j.getYRot(), compite);
		saciar(j);
		DENTRO.put(j.getUUID(), p);
		partida.todos.add(p);
		if (compite) {
			llevar(p, partida.salida(i, n));
			partida.equipar(p);
		} else {
			mirar(p);
		}
		j.getInventory().setSelectedSlot(0);
		j.connection.send(new ClientboundSetHeldSlotPacket(0));
		if (barra != null) {
			barra.addPlayer(j);
		}
	}

	/** Donde se sangra, lo justo para correr: con más, se recuperaría salud sin parar. */
	private static void saciar(ServerPlayer j) {
		j.getFoodData().setFoodLevel(partida.sangra() ? 17 : 20);
		j.getFoodData().setSaturation(partida.sangra() ? 0 : 5);
	}

	/** Mirando al centro del escenario. */
	static void llevar(Jugador p, Vec3 a) {
		double dx = partida.cx + 0.5 - a.x, dz = 0.5 - a.z, alto = partida.suelo + 1 - a.y;
		float giro = (float) Math.toDegrees(Math.atan2(-dx, dz)), cabeza = Mth.clamp((float) -Math.toDegrees(Math.atan2(alto, Math.hypot(dx, dz))) + 6, -30, 40);
		p.j.teleportTo(partida.nivel, a.x, a.y, a.z, Set.of(), giro, cabeza, true);
		p.j.resetFallDistance();
	}

	/** A mirar: volando sobre el escenario y con tomates. */
	private static void mirar(Jugador p) {
		p.j.getInventory().clearContent();
		Deshacer.olvidarPartida(p.j);
		p.j.removeAllEffects();
		tomates(p.j);
		asomar(p);
		mostrar(p);
	}

	/** Se vuela porque desde un sitio fijo siempre hay algo delante: el peto de la muralla, el borde de la sartén o el propio suelo. */
	private static void asomar(Jugador p) {
		llevar(p, partida.mirador());
		p.j.getAbilities().mayfly = true;
		p.j.getAbilities().flying = true;
		p.j.onUpdateAbilities();
	}

	/** Deja de volar, salvo que su modo de juego lo permita. */
	static void posar(ServerPlayer j) {
		j.gameMode.getGameModeForPlayer().updatePlayerAbilities(j.getAbilities());
		if (!j.getAbilities().mayfly) {
			j.getAbilities().flying = false;
		}
		j.onUpdateAbilities();
	}

	/** Que quien mira no se meta entre los que juegan ni se vaya lejos. */
	private static void sujetar(Jugador p) {
		double falta = partida.minima(p.j) - p.j.getY();
		if (falta > 4 || partida.lejos(p.j) > 40 || p.j.getY() > partida.suelo + 40) {
			asomar(p);
		} else if (falta > 0) {
			Vec3 v = p.j.getDeltaMovement();
			p.j.setDeltaMovement(v.x, 0.4, v.z);
			p.j.connection.send(new ClientboundSetEntityMotionPacket(p.j));
		}
	}

	/** Quien juega por el récord no compite con quien mira. En la guardia, los que caen sí los tienen, para ayudar a los suyos. */
	private static boolean conTomates(ServerPlayer j) {
		return !solo && (!deGuardia() || DENTRO.get(j.getUUID()) instanceof Jugador p && p.juega);
	}

	private static void tomates(ServerPlayer j) {
		if (!conTomates(j)) {
			return;
		}
		// En Bedrock solo se lanza lo que ya se lanza de por sí.
		ItemStack i = Partida.objeto(Bedrock.es(j) ? Items.SNOWBALL : Items.BEETROOT, "&cTomate", "&7Lánzalo a los que siguen jugando");
		i.setCount(16);
		j.getInventory().setItem(0, i);
	}

	/** Le devuelve lo suyo. No lo mueve de sitio. */
	static void devolver(ServerPlayer j) {
		Obra.Estado antes = j.removeAttached(ANTES);
		j.closeContainer();
		j.inventoryMenu.getCraftSlots().clearContent();
		j.inventoryMenu.setCarried(ItemStack.EMPTY);
		j.getInventory().clearContent();
		Deshacer.olvidarPartida(j);
		antes.devolver(j);
		posar(j);
		j.inventoryMenu.sendAllDataToRemote();
	}

	private static Jugador olvidar(ServerPlayer j) {
		LANZA.remove(j.getUUID());
		Jugador p = DENTRO.remove(j.getUUID());
		if (p != null && partida != null) {
			if (p.vivo && p.juega && fase == Fase.JUEGO) {
				p.puesto = partida.vivos().size();
			}
			p.vivo = false;
		}
		if (barra != null) {
			barra.removePlayer(j);
		}
		return p;
	}

	private static void sacar(ServerPlayer j, boolean volver) {
		Jugador p = olvidar(j);
		devolver(j);
		if (volver && p != null) {
			j.teleportTo(CalvosCraft.servidor().overworld(), p.vuelta.x, p.vuelta.y, p.vuelta.z, Set.of(), p.giro, 0, true);
			j.resetFallDistance();
		} else if (volver) {
			Bienvenida.alSpawn(j);
		}
	}

	/** Al desconectarse. */
	public static void desconectar(ServerPlayer j) {
		APUNTADOS.remove(j.getUUID());
		Torneo.dejar(j.getUUID());
		Contrarreloj.desconectar(j);
		if (juega(j) && j.isAlive()) {
			sacar(j, false); // Sigue en el mundo de los juegos: al volver, se le lleva a la plaza.
		}
	}

	/** Al entrar, si el servidor se cortó a media partida. */
	public static void recuperar(ServerPlayer j) {
		if (juega(j) && j.isAlive()) {
			devolver(j);
		}
	}

	/** Si otra cosa se lo lleva a otro mundo a media partida, recupera lo suyo en ese instante. */
	public static void revisar(ServerPlayer j) {
		if (juega(j) && j.level().dimension() != (Contrarreloj.corre(j) ? Level.OVERWORLD : MUNDO)) {
			Contrarreloj.dejar(j, false);
		}
		if (juega(j) && !Contrarreloj.corre(j) && j.level().dimension() != MUNDO) {
			sacar(j, false);
		}
	}

	/** Antes de una orden de un jugador. @return si no se puede usar ahora, y ya se le ha dicho */
	public static boolean impide(ServerPlayer j, String orden) {
		boolean corre = Contrarreloj.corre(j);
		if (!juega(j) || (corre ? orden.equals("contrarreloj") || !orden.equals("juegos") && PERMITIDOS.contains(orden) : PERMITIDOS.contains(orden)) || Administracion.puede(j)) {
			return false;
		}
		if (corre) {
			j.sendSystemMessage(Texto.aviso("&cEstás en una contrarreloj. ").append(Texto.boton("&e[Abandonar]", "/contrarreloj salir", "&7Recuperas tu inventario y vuelves a donde estabas")));
			return true;
		}
		j.sendSystemMessage(Texto.aviso("&cEstás en una partida. ").append(Texto.boton("&e[Salir de la partida]", "/juegos salir", "&7Recuperas tu inventario y vuelves a donde estabas")));
		return true;
	}

	// --- Durante la partida ---------------------------------------------------------------------------

	/** Cae uno o varios a la vez: quedan en el mismo puesto. */
	static void eliminar(List<Jugador> caen) {
		if (otraRonda(caen)) {
			return;
		}
		int puesto = partida.vivos().size();
		caen.forEach(p -> {
			p.vivo = false;
			p.puesto = puesto;
		});
		int quedan = partida.vivos().size();
		for (Jugador p : caen) {
			decir("&c✖ &f" + partida.frase(p));
			partida.polvo(ParticleTypes.CLOUD, p.j.position(), 12, 0.3, 0.6, 0.05);
			mirar(p);
			if (partida.jugaban() > 1) {
				titulo(p.j, "&c&lEliminado", quedan > 1 ? "&fQuedan " + quedan + ". Tienes tomates: úsalos" : "", 0, 40, 10);
			}
			sonar(p.j, SoundEvents.PLAYER_BURP, 0.8F, 0.7F);
		}
		if (quedan > 1) {
			partida.vivos().forEach(p -> sonar(p.j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5F, 0.7F));
		}
	}

	/** Entre dos, los juegos de tirar o dejar fuera al otro van al mejor de tres: con una sola caída durarían segundos. Si caen a la vez, esa ronda no cuenta. @return si la partida sigue */
	private static boolean otraRonda(List<Jugador> caen) {
		if (!partida.alMejorDeTres()) {
			return false;
		}
		if (caen.size() == 1 && ++caen.getFirst().perdidas == RONDAS) {
			return false;
		}
		List<Jugador> l = partida.vivos();
		for (Jugador p : caen) {
			decir("&c✖ &f" + partida.frase(p));
			partida.polvo(ParticleTypes.CLOUD, p.j.position(), 12, 0.3, 0.6, 0.05);
			partida.repetir(p);
		}
		for (Jugador p : l) {
			boolean pierde = caen.contains(p);
			titulo(p.j, "&e&l" + partida.marcador(p), caen.size() > 1 ? "&fHabéis caído a la vez: esta ronda no cuenta" : l.stream().allMatch(o -> o.perdidas == RONDAS - 1) ? "&fLa siguiente ronda decide" : pierde ? "&fHas perdido la ronda" : "&fHas ganado la ronda", 0, 40, 10);
			sonar(p.j, pierde ? SoundEvents.PLAYER_BURP : SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, pierde ? 0.7F : 1);
		}
		return true;
	}

	/** Si no ha salido de la partida. Quien sale y vuelve a mirar es otro {@link Jugador}. */
	static boolean sigue(Jugador p) {
		return DENTRO.get(Partida.id(p)) == p;
	}

	/** Uno que estaba mirando vuelve a jugar. @return si sigue aquí */
	static boolean volver(Jugador p, Vec3 donde, String debajo) {
		if (!sigue(p)) {
			return false;
		}
		p.vivo = true;
		p.j.getInventory().clearContent();
		Deshacer.olvidarPartida(p.j);
		partida.equipar(p);
		p.j.getInventory().setSelectedSlot(0);
		p.j.connection.send(new ClientboundSetHeldSlotPacket(0));
		posar(p.j);
		llevar(p, donde);
		mostrar(p);
		titulo(p.j, "&a&l¡Vuelves!", debajo, 0, 30, 10);
		sonar(p.j, SoundEvents.PLAYER_LEVELUP, 0.8F, 1.4F);
		return true;
	}

	private static void golpear(ServerPlayer a, ServerPlayer v) {
		Jugador uno = DENTRO.get(a.getUUID()), otro = DENTRO.get(v.getUUID());
		if (fase != Fase.JUEGO || partida.juntos() || uno == null || otro == null || !uno.vivo || !otro.vivo || partida.t - uno.golpea < GOLPE || partida.t - otro.golpeado < GOLPE) {
			return;
		}
		uno.golpea = partida.t;
		otro.golpeado = partida.t;
		otro.autor = uno;
		partida.golpe(uno, otro);
		float desde = (float) Math.toDegrees(Math.atan2(a.getZ() - v.getZ(), a.getX() - v.getX())) - v.getYRot();
		DENTRO.values().forEach(p -> p.j.connection.send(new ClientboundHurtAnimationPacket(v.getId(), desde)));
	}

	private static InteractionResult lanzar(ServerPlayer j, ItemStack que) {
		if (!que.is(Items.BEETROOT) && !que.is(Items.SNOWBALL)) {
			return InteractionResult.PASS;
		}
		if (ahora() >= LANZA.getOrDefault(j.getUUID(), 0)) {
			LANZA.put(j.getUUID(), ahora() + 10);
			Snowball bola = new Snowball(j.level(), j, new ItemStack(que.getItem()));
			bola.shootFromRotation(j, j.getXRot(), j.getYRot(), 0, 1.7F, 1);
			j.level().addFreshEntity(bola);
			j.level().playSound(null, j.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.5F, 0.6F);
		}
		j.inventoryMenu.sendAllDataToRemote(); // Su juego puede haber gastado uno.
		return InteractionResult.SUCCESS;
	}

	/** Lo que lanza quien sigue en juego. @return si es eso */
	private static boolean diana(Snowball bola, Jugador v, Vec3 donde) {
		Jugador a = bola.getOwner() == null ? null : DENTRO.get(bola.getOwner().getUUID());
		if (fase != Fase.JUEGO || a == null || !a.vivo) {
			return false;
		}
		partida.diana(a, v != null && v.vivo ? v : null, donde, bola.getDeltaMovement());
		return true;
	}

	/** Una bola que da en un bloque. */
	public static void salpicar(Snowball bola, Vec3 donde) {
		if (bola.level().dimension() == MUNDO) {
			diana(bola, null, donde);
		}
	}

	/** Un tomate que da a alguien: lo mancha, pero no lo mueve. @return si es de los juegos */
	public static boolean tomatazo(Entity bola, Entity victima) {
		if (bola.level().dimension() != MUNDO) {
			return false;
		}
		Jugador p = DENTRO.get(victima.getUUID());
		if (diana((Snowball) bola, p, bola.position())) {
			return true;
		}
		if (p == null && fase == Fase.JUEGO && ((Snowball) bola).getOwner() instanceof ServerPlayer j) {
			partida.polvo(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CONCRETE.red().defaultBlockState()), bola.position(), 14, 0.25, 0.25, 0.05);
			if (DENTRO.get(j.getUUID()) instanceof Jugador a && a.juega) { // Ayuda a los suyos quien ha caído, no quien solo ha venido a ver.
				partida.tomate(j, victima);
			}
		}
		if (p != null) {
			partida.polvo(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CONCRETE.red().defaultBlockState()), victima.position().add(0, 1.4, 0), 14, 0.25, 0.25, 0.05);
			victima.level().playSound(null, victima.blockPosition(), SoundEvents.SLIME_SQUISH_SMALL, SoundSource.PLAYERS, 1, 1.2F);
		}
		return true;
	}

	// --- El reloj -------------------------------------------------------------------------------------

	public static void tick(MinecraftServer servidor) {
		Utileria.tick(servidor.getLevel(MUNDO));
		Marcador.tick(servidor);
		if (servidor.getTickCount() % 20 == 0) {
			perdidos(servidor);
			acompanados = conectados().size() < 2 ? -1 : acompanados < 0 ? ahora() : acompanados;
			boolean libre = fase == Fase.NADA && ahora() - acabo >= DESCANSO;
			if (Asalto.tick(conectados(), libre && !Torneo.enMarcha())) {
				asalto = true;
				convocar(Tipo.CREEPER, null);
			} else if (Torneo.tick(conectados(), libre) instanceof Tipo cual) {
				torneo = true;
				convocar(cual, null);
			}
		}
		if (fase == Fase.NADA) {
			if (servidor.getTickCount() % 20 == 0) {
				llamar();
			}
			return;
		}
		t++;
		if (fase == Fase.VOTO) {
			votando(servidor);
			return;
		}
		cargar();
		switch (fase) {
			case ESPERA -> esperar(servidor);
			case CUENTA -> contar();
			case JUEGO -> jugar();
			default -> {
				if (t == 1 || t % 25 == 0) {
					celebrar();
				}
				partida.despues();
				if (t >= FINAL) {
					cerrar();
				}
			}
		}
	}

	/** Quien aparece en el mundo de los juegos sin estar jugando va a la plaza; los administradores pueden visitarlo en creativo. */
	private static void perdidos(MinecraftServer servidor) {
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (juega(j)) {
				if (!DENTRO.containsKey(j.getUUID()) && !Contrarreloj.corre(j) && j.isAlive()) {
					sacar(j, true);
				}
			} else if (j.level().dimension() == MUNDO && Sesion.iniciada(j) && !j.isSpectator() && !Proteccion.libre(j)) {
				Bienvenida.alSpawn(j);
			}
		}
	}

	/** Los chunks del escenario, mientras haga falta. */
	private static void cargar() {
		if (t % 100 == 1) {
			partida.nivel.getChunkSource().addTicketWithRadius(TicketType.PORTAL, new ChunkPos(partida.cx >> 4, 0), partida.chunks() + 1);
		}
	}

	private static boolean cargado() {
		int n = partida.chunks();
		for (int x = -n; x <= n; x++) {
			for (int z = -n; z <= n; z++) {
				if (partida.nivel.getChunkSource().getChunkNow((partida.cx >> 4) + x, z) == null) {
					return false;
				}
			}
		}
		return true;
	}

	/** Se pone entero antes de cada partida, así que da igual cómo quedara la anterior. Una loncha cada tic: de golpe, el servidor daría un tirón. */
	private static void colocar() {
		if (partida.rodear()) {
			return;
		}
		var que = CalvosCraft.servidor().getStructureTemplateManager().get(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "juegos/" + partida.tipo.escenario)).orElseThrow();
		BlockPos esquina = partida.esquina();
		int x = esquina.getX() + lonchas++ * LONCHA, fin = esquina.getX() + que.getSize().getX();
		var caja = new BoundingBox(x, esquina.getY(), esquina.getZ(), Math.min(fin, x + LONCHA) - 1, esquina.getY() + que.getSize().getY(), esquina.getZ() + que.getSize().getZ());
		que.placeInWorld(partida.nivel, esquina, esquina, new StructurePlaceSettings().setKnownShape(true).setBoundingBox(caja), partida.nivel.getRandom(), Block.UPDATE_CLIENTS);
		colocado = x + LONCHA >= fin;
		if (colocado) {
			Utileria.reponer(partida.cx);
		}
	}

	private static void esperar(MinecraftServer servidor) {
		if (!colocado && cargado()) {
			colocar();
		}
		if (t < revela) { // El sorteo. Con el modpack lo dibuja la tarjeta; sin él, los nombres pasan sobre la barra de objetos.
			String pasa = votacion.pasa(t);
			if (pasa != null) {
				APUNTADOS.stream().map(id -> servidor.getPlayerList().getPlayer(id)).filter(j -> j != null && !Votacion.conTarjeta(j)).forEach(j -> {
					encima(j, "&7Sorteo: &f" + pasa);
					sonar(j, SoundEvents.NOTE_BLOCK_HAT.value(), 0.25F, 1.4F);
				});
			}
			return;
		}
		if (revela > 0) {
			revela = 0;
			revelar();
			alDia();
		}
		if (t % 20 != 0) {
			return;
		}
		APUNTADOS.removeIf(id -> servidor.getPlayerList().getPlayer(id) == null);
		int faltan = espera - t, minimo = minimo();
		caras();
		boolean completa = deGuardia() && APUNTADOS.size() >= CUPO;
		if (completa) {
			conectados().forEach(j -> Peticiones.quitar(j, INVITACION));
		}
		if (APUNTADOS.size() >= minimo && faltan > CORTA && (completa || conectados().stream().allMatch(j -> APUNTADOS.contains(j.getUUID())))) {
			espera = t + CORTA;
			Peticiones.acortar(INVITACION, CORTA);
			faltan = CORTA;
		}
		Peticiones.titular(INVITACION, cabecera());
		for (UUID id : APUNTADOS) {
			ServerPlayer j = servidor.getPlayerList().getPlayer(id);
			if (ficha(j)) {
				if (faltan > 0 && faltan <= 60) {
					sonar(j, SoundEvents.NOTE_BLOCK_HAT.value(), 0.6F, 1.2F);
				}
				continue; // Ya lo lee en su tarjeta.
			}
			encima(j, "&6" + (torneo ? Torneo.cual() + " &7· &f" : "") + partida.tipo.nombre + " &7· " + (torneo ? "" : "&fEmpieza en ") + "&e" + Math.max(0, faltan / 20) + " s &7· &f" + (!quienFalta().isEmpty() ? quienFalta() : solo ? "Por el récord" : APUNTADOS.size() == 1 ? "Nadie más por ahora" : APUNTADOS.size() + " apuntados"));
			if (faltan > 0 && faltan <= 60) {
				sonar(j, SoundEvents.NOTE_BLOCK_HAT.value(), 0.6F, 1.2F);
			}
		}
		caminantes(servidor);
		if (deGuardia() && APUNTADOS.isEmpty() && VIENEN.isEmpty()) {
			acabar(); // La ha dejado quien la empezó: que no se quede esperando.
			return;
		}
		if (faltan > 0 || !colocado || !VIENEN.isEmpty()) {
			return;
		}
		List<ServerPlayer> van = APUNTADOS.stream().map(id -> servidor.getPlayerList().getPlayer(id)).filter(Juegos::puede).collect(Collectors.toCollection(ArrayList::new));
		APUNTADOS.clear();
		if (torneo && van.size() < minimo) {
			acabar();
			Torneo.sinGente(van);
			return;
		}
		if (van.size() < minimo) {
			van.forEach(j -> j.sendSystemMessage(Texto.aviso(minimo > 2 ? "&f«" + partida.tipo.nombre + "» necesita " + numero(minimo) + " jugadores y " + (van.size() == 1 ? "solo te has apuntado tú" : "solo os habéis apuntado " + numero(van.size())) + "." : "&fNo se ha apuntado nadie más a «" + partida.tipo.nombre + "».")));
			desiertas = votacion == null || votacion.otra() ? desiertas : Math.min(2, desiertas + 1);
			acabar();
			return;
		}
		if (votacion != null) {
			desiertas = 0;
			Votacion.anotar(partida.tipo, DESCANSO_JEFES);
		}
		empezar(van);
	}

	private static void pasar(Fase a) {
		if (fase == Fase.ESPERA) {
			conectados().forEach(j -> {
				Peticiones.quitar(j, INVITACION);
				Peticiones.quitar(j, APUNTADO);
				Peticiones.quitarTodas(j, DE_AMIGO);
			});
			ELEGIDOS.clear();
		}
		fase = a;
		t = 0;
	}

	private static void empezar(List<ServerPlayer> van) {
		van.forEach(Recorrido::callar);
		barra = new ServerBossEvent(UUID.randomUUID(), Texto.de("&f" + partida.tipo.nombre), partida.tipo.color, BossEvent.BossBarOverlay.PROGRESS);
		java.util.Collections.shuffle(van);
		for (int i = 0; i < van.size(); i++) {
			entrar(van.get(i), true, i, van.size());
			boolean rotulo = ServerPlayNetworking.canSend(van.get(i), RotuloPayload.TYPE) || Bedrock.es(van.get(i)); // El nombre ya va en su pestaña. Sin él, en grande no cabe en una ventana pequeña.
			titulo(van.get(i), rotulo ? "&6&l¡Prepárate!" : "", rotulo ? "&f" + partida.tipo.breve() : "&6&l" + partida.tipo.nombre, 5, CUENTA - 65, 5);
			van.get(i).sendSystemMessage(Texto.aviso("&6" + (torneo ? Torneo.cual() + "&f. &6" : "") + partida.tipo.nombre + "&f: " + partida.tipo.reglas() + (van.size() == 2 && partida.tipo.rondas() ? " Sois dos: gana quien se lleve dos rondas." : "")));
		}
		partida.preparar();
		pasar(Fase.CUENTA);
	}

	private static void contar() {
		int faltan = CUENTA - t;
		List<Jugador> l = partida.todos.stream().filter(p -> p.vivo).toList();
		for (int i = 0; i < l.size(); i++) {
			Jugador p = l.get(i);
			if (partida.caido(p.j) || p.j.getY() < partida.suelo - 6) {
				llevar(p, partida.salida(i, l.size())); // Todavía no cuenta.
			}
			if (faltan > 0 && faltan <= 60 && faltan % 20 == 0) {
				titulo(p.j, "&e&l" + faltan / 20, "&f" + partida.tipo.breve(), 0, 22, 0);
				sonar(p.j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.7F, 1);
			}
		}
		if (faltan <= 0) {
			for (Jugador p : l) {
				titulo(p.j, "&a&l¡Ya!", "", 0, 12, 6);
				sonar(p.j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 2);
			}
			pasar(Fase.JUEGO);
		}
	}

	private static void jugar() {
		partida.t++;
		partida.tick();
		List<Jugador> caen = partida.vivos().stream().filter(p -> partida.caido(p.j)).toList();
		if (!caen.isEmpty()) {
			eliminar(caen);
		}
		cuidar();
		if (partida.acabada()) {
			acabarPartida();
			return;
		}
		if (t % 5 == 0) {
			barra.setProgress(Mth.clamp(partida.queda(), 0, 1));
			barra.setName(Texto.de(partida.barra()));
			for (Jugador p : partida.todos) {
				String linea = sigue(p) ? partida.linea(p) : "";
				if (!linea.isEmpty()) {
					encima(p.j, linea);
				}
			}
		}
	}

	/** Que nadie pase hambre ni se quede sin lo que necesita, y que quien mira se quede en su sitio. */
	private static void cuidar() {
		for (Jugador p : List.copyOf(DENTRO.values())) {
			if (!p.vivo) {
				sujetar(p);
			}
			if (t % 20 == 0) {
				saciar(p.j);
				if (p.vivo) {
					p.observar();
				}
				if (!p.vivo || !partida.sangra()) {
					p.j.setHealth(p.j.getMaxHealth());
				}
				if (!p.vivo && p.j.getInventory().countItem(Items.BEETROOT) + p.j.getInventory().countItem(Items.SNOWBALL) == 0) {
					tomates(p.j);
				}
			}
		}
	}

	private static void acabarPartida() {
		if (DENTRO.isEmpty()) {
			cerrar();
			return;
		}
		partida.rematar();
		boolean enGrupo = partida instanceof Guardia g ? g.enGrupo() : partida.jugaban() >= GRUPO;
		for (Jugador p : partida instanceof Guardia g ? g.cuentan() : partida.todos) {
			if (p.juega && sigue(p) && p.participa()) {
				Semana.sumar(p.j, "juegos", 1);
				Recorrido.hecho(p.j, Recorrido.Sello.PARTIDA);
				if (enGrupo) {
					Semana.sumar(p.j, "grupo", 1);
				}
			}
		}
		if (partida.equipos()) {
			repartirEquipos();
			pasar(Fase.FINAL);
			return;
		}
		if (partida instanceof Guardia g) {
			quietos();
			g.premiar(List.copyOf(DENTRO.values()), FINAL - 20);
			pasar(Fase.FINAL);
			return;
		}
		if (partida.juntos()) {
			repartirJuntos();
			pasar(Fase.FINAL);
			return;
		}
		List<Jugador> ganan = partida.ganan();
		long n = partida.jugaban();
		if (n == 1) {
			int s = partida.marca();
			Jugador p = partida.todos.stream().filter(x -> x.juega).findFirst().orElseThrow();
			if (sigue(p)) {
				var antes = Marcador.marca(partida.tipo.clave());
				int mia = Marcador.propia(partida.tipo.clave(), Partida.id(p));
				boolean mejor = s > 0 && Marcador.marcar(partida.tipo.clave(), Partida.id(p), s), supera = s > mia && mia > 0;
				titulo(p.j, mejor ? "&6&l¡Récord!" : supera ? "&a&l¡Tu mejor marca!" : "&f&l" + partida.tipo.medida(s), (mejor || supera ? "&e" + partida.tipo.medida(s) : mia == 0 ? "" : "&fTu mejor marca: &e" + mia)
					+ (mejor || antes == null ? "" : (supera || mia > 0 ? " &7· " : "") + "&fRécord: &e" + antes.valor), 0, FINAL - 20, 10);
				if (!mejor && antes != null) {
					p.j.sendSystemMessage(Texto.aviso("&f" + partida.tipo.nombre + ": &e" + partida.tipo.medida(s) + "&f. " + aBatir(p.j, partida.tipo).replace("Lo tiene", "El récord lo tiene").replace("Es tuyo", "El récord es tuyo")));
				}
				sonar(p.j, mejor || supera ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 0.8F, 1);
			}
			pasar(Fase.FINAL);
			return;
		}
		Map<UUID, Integer> puntos = new HashMap<>(), monedas = new HashMap<>();
		for (Jugador p : partida.todos) {
			// Quien se va a media partida o se queda quieto no cobra ni puntúa: así no compensa entrar y salir.
			if (!p.juega || !sigue(p) || !p.participa()) {
				continue;
			}
			boolean gana = ganan.contains(p), segundo = !gana && p.puesto == 2 && n > 2;
			if (gana) {
				Semana.sumar(p.j, "gana_" + partida.tipo.name().toLowerCase(), 1);
			}
			puntos.put(Partida.id(p), gana ? PUNTOS_GANAR : segundo ? PUNTOS_SEGUNDO : PUNTOS_JUGAR);
			int paga = gana ? ganan.size() > 1 ? PAGA_SEGUNDO : PAGA_GANAR : segundo ? PAGA_SEGUNDO : PAGA_JUGAR;
			monedas.put(Partida.id(p), n == 2 ? paga / 2 : paga);
		}
		if (torneo) {
			Map<UUID, Integer> puestos = new HashMap<>();
			puntos.keySet().forEach(id -> puestos.put(id, ganan.contains(DENTRO.get(id)) ? 1 : Math.max(2, DENTRO.get(id).puesto)));
			Torneo.puntuar(puestos);
		}
		Map<UUID, Integer> cobran = pagar(puntos, monedas, ganan.stream().map(Partida::id).toList());
		String quienes = ganan.isEmpty() ? "nadie" : ganan.stream().map(p -> "&e" + p.nombre()).collect(Collectors.joining("&f, "));
		var orden = Marcador.clasificacion();
		for (Jugador p : DENTRO.values()) {
			boolean gana = ganan.contains(p);
			int cobra = cobran.getOrDefault(Partida.id(p), 0);
			String paga = !p.juega ? "" : cobra > 0 ? "&e+¤" + cobra : "";
			// Los nombres van debajo, en pequeño: en grande no caben en una ventana pequeña.
			String quien = gana || ganan.isEmpty() ? "" : ganan.size() > 2 ? "&e" + ganan.size() + " jugadores" : quienes;
			titulo(
				p.j, gana ? ganan.size() > 1 ? "&6&l¡Empate!" : "&6&l¡Has ganado!" : ganan.isEmpty() ? "&f&lNo gana nadie" : ganan.size() > 1 ? "&f&lGanan" : "&f&lGana",
				quien.isEmpty() ? paga : quien + (cobra > 0 && ganan.size() == 1 ? " &7· " + paga : ""), 0, FINAL - 20, 10
			);
			sonar(p.j, gana ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 0.8F, 1);
			if (torneo && p.juega) {
				p.j.sendSystemMessage(Texto.aviso((ganan.isEmpty() ? "&fNo gana nadie" : (ganan.size() > 1 ? "&fGanan " : "&fGana ") + quienes) + "&f." + (paga.isEmpty() ? "" : " " + paga + "&f.")));
				Torneo.clasificacion(p.j);
				continue;
			}
			for (int i = 0; p.juega && i < orden.size(); i++) {
				if (orden.get(i).getKey().equals(Partida.id(p))) {
					int suyos = orden.get(i).getValue();
					p.j.sendSystemMessage(Texto.aviso((ganan.size() > 1 ? "&fGanan " : "&fGana ") + quienes + "&f. " + (paga.isEmpty() ? "" : paga + "&f. ") + "Vas &e" + (i + 1) + ".º &festa semana, con &e" + suyos + (suyos == 1 ? " punto" : " puntos") + "&f."));
				}
			}
		}
		pasar(Fase.FINAL);
	}

	/** En el torneo paga lo mismo cada juego. A quien no ha jugado de verdad se le dice por qué no cobra. */
	private static Map<UUID, Integer> pagar(Map<UUID, Integer> puntos, Map<UUID, Integer> monedas, List<UUID> ganan) {
		quietos();
		List<UUID> vencen = ganan.stream().filter(puntos::containsKey).toList();
		if (!torneo) {
			return Marcador.repartir(puntos, monedas, vencen);
		}
		Marcador.repartir(puntos, Map.of(), vencen);
		return Torneo.pagar(monedas.keySet());
	}

	private static void quietos() {
		for (Jugador p : partida.todos) {
			if (p.juega && !p.participa() && sigue(p)) {
				p.j.sendSystemMessage(Texto.aviso("&fEsta vez no recibes premio: apenas has participado en la partida."));
			}
		}
	}

	/** Por equipos cobra lo mismo todo el que gana; con dos jugadores, la mitad. */
	private static void repartirEquipos() {
		List<Jugador> ganan = partida.ganan();
		List<Jugador> l = partida.todos.stream().filter(p -> p.juega && sigue(p)).toList();
		boolean empate = ganan.size() == l.size() && l.size() > 1;
		int parte = partida.jugaban() == 2 ? 2 : 1;
		Map<UUID, Integer> puntos = new HashMap<>(), monedas = new HashMap<>();
		for (Jugador p : l) {
			if (!p.participa()) {
				continue;
			}
			boolean gana = ganan.contains(p);
			if (gana && !empate && partida.jugaban() > 1) {
				Semana.sumar(p.j, "gana_" + partida.tipo.name().toLowerCase(), 1);
			}
			puntos.put(Partida.id(p), empate ? PUNTOS_SEGUNDO : gana ? PUNTOS_GANAR : PUNTOS_JUGAR);
			monedas.put(Partida.id(p), (empate ? PAGA_SEGUNDO : gana ? PAGA_GANAR : PAGA_JUGAR) / parte);
		}
		if (torneo) {
			Torneo.puntuarEquipos(puntos.keySet(), ganan.stream().map(Partida::id).toList(), empate);
		}
		Map<UUID, Integer> cobran = pagar(puntos, monedas, empate ? List.of() : ganan.stream().map(Partida::id).toList());
		for (Jugador p : DENTRO.values()) {
			boolean gana = !empate && ganan.contains(p);
			int cobra = cobran.getOrDefault(Partida.id(p), 0);
			titulo(p.j, gana ? ganan.size() > 1 ? "&6&l¡Ganáis!" : "&6&l¡Has ganado!" : partida.resultado(), partida.tanteo() + (cobra > 0 ? " &7· &e+¤" + cobra : ""), 0, FINAL - 20, 10);
			sonar(p.j, gana ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 0.8F, 1);
			if (p.juega) {
				p.j.sendSystemMessage(Texto.aviso(partida.resultado().replace("&l", "") + "&f, " + partida.tanteo() + "&f. " + (cobra > 0 ? "&e+¤" + cobra + "&f." : "")));
				if (torneo) {
					Torneo.clasificacion(p.j);
				}
			}
		}
	}

	/** Contra los jefes cobran todos lo mismo, también los que han caído: más cuantos más vayan y, si se pierde, según lo que hayan superado. El asalto tiene su premio. */
	private static void repartirJuntos() {
		Patio patio = (Patio) partida;
		boolean gana = partida.gana();
		int n = (int) partida.jugaban();
		int paga = !gana ? (PAGA_JUGAR + patio.porParte() * patio.superadas()) / (n == 1 ? 2 : 1) : n == 1 ? PAGA_JEFE_SOLO : Math.min(PAGA_JEFE_TOPE, PAGA_JEFE + PAGA_POR_CADA * n);
		List<UUID> l = partida.todos.stream().filter(p -> p.juega && sigue(p)).map(Partida::id).toList();
		Map<UUID, Integer> puntos = new HashMap<>(), monedas = new HashMap<>();
		// Los puntos de la semana son para quien juega con otros: si no, bastaría con repetir sin compañía.
		List<UUID> participan = l.stream().filter(id -> DENTRO.get(id).participa()).toList();
		quietos();
		Map<UUID, Integer> cobran = asalto ? Asalto.repartir(participan, gana) : gana && n >= GRUPO && partida.tipo == Tipo.ESBIRROS ? primeraVictoria(participan) : new HashMap<>();
		boolean tirada = asalto && gana;
		participan.stream().filter(id -> !cobran.containsKey(id)).forEach(id -> monedas.put(id, paga));
		if (partida.jugaban() > 1) {
			participan.forEach(id -> puntos.put(id, gana ? PUNTOS_SEGUNDO : PUNTOS_JUGAR));
		}
		Set<UUID> premiados = Set.copyOf(cobran.keySet());
		cobran.putAll(Marcador.repartir(puntos, monedas, List.of()));
		for (Jugador p : DENTRO.values()) {
			int cobra = cobran.getOrDefault(Partida.id(p), 0);
			String que = !p.juega || cobra == 0 ? "" : "&e+¤" + cobra + (tirada && premiados.contains(Partida.id(p)) ? " &fy &duna tirada gratis" : "");
			titulo(p.j, gana ? "&6&l¡Victoria!" : n == 1 ? "&c&lHas caído" : "&c&lHabéis caído", que, 0, FINAL - 20, 10);
			sonar(p.j, gana ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_BURP, 0.8F, gana ? 1 : 0.6F);
			if (p.juega) {
				p.j.sendSystemMessage(Texto.aviso(patio.balance(gana, n) + (que.isEmpty() ? "" : que + "&f.")));
				String mejor = patio.mejor();
				if (!mejor.isEmpty()) {
					p.j.sendSystemMessage(Texto.aviso(mejor + "&f."));
				}
				if (!p.participa()) {
					continue;
				}
				if (gana && n >= GRUPO && partida.tipo == Tipo.ESBIRROS) {
					Semana.sumar(p.j, "rey", 1);
				}
				if (gana) {
					Armas.victoria(p.j.getUUID(), "rey");
				}
				if (gana && asalto) {
					Semana.sumar(p.j, "asalto", 1);
				}
				if (gana && partida.tipo == Tipo.CREEPER && Corona.premiar(p.j)) {
					p.j.sendSystemMessage(Texto.aviso("&fTe llevas la &e" + Corona.NOMBRE + "&f. Está en tu baúl y la puedes llevar puesta."));
				}
			}
		}
	}

	/** Paga a quienes no habían vencido hoy a los esbirros. @return lo que cobra cada uno */
	private static Map<UUID, Integer> primeraVictoria(List<UUID> quienes) {
		Map<UUID, Integer> cobran = new HashMap<>();
		quienes.stream().filter(id -> Parcelas.cuenta(id).diaEsbirros != Economia.hoy()).forEach(id -> cobran.put(id, PAGA_ESBIRROS));
		cobran.keySet().forEach(id -> Parcelas.cambiar(id, c -> c.diaEsbirros = Economia.hoy()));
		Parcelas.repartir(cobran, "Juegos del Calvo");
		return cobran;
	}

	private static void celebrar() {
		if (partida.juntos() && !partida.gana()) {
			return;
		}
		for (Jugador p : partida.ganan()) {
			partida.polvo(ParticleTypes.TOTEM_OF_UNDYING, p.j.position().add(0, 1, 0), 30, 0.5, 0.8, 0.35);
			partida.polvo(ParticleTypes.FIREWORK, p.j.position().add(0, 2.4, 0), 20, 0.3, 0.3, 0.12);
		}
		if (t > 1) {
			return;
		}
		partida.vivos().forEach(p -> p.j.removeAllEffects());
		partida.vivos().forEach(p -> p.j.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY));
	}

	/** Todos a donde estaban. Tras un juego votado se puede votar otro, solo entre quienes han jugado. */
	private static void cerrar() {
		Set<UUID> jugaron = DENTRO.values().stream().filter(p -> p.juega).map(Partida::id).collect(Collectors.toSet());
		boolean otra = votacion != null && seguidas < SEGUIDAS && jugaron.size() >= 2 && !Marcador.apagado() && !Asalto.cerca() && !Torneo.cerca() && !Caza.cerca();
		for (Jugador p : List.copyOf(DENTRO.values())) {
			sacar(p.j, true);
			if (!torneo) {
				p.j.sendSystemMessage(Texto.aviso("&fHas recuperado tu inventario."));
			}
		}
		boolean sigue = torneo;
		acabar();
		if (sigue) {
			Torneo.pasar();
		} else if (otra) {
			seguidas++;
			preguntar(jugaron);
		}
	}

	private static void acabar() {
		if (barra != null) {
			barra.removeAllPlayers();
			barra = null;
		}
		if (partida != null) {
			partida.recoger();
		}
		acabo = ahora();
		if (!solo && !deGuardia() && (votacion == null || !votacion.otra() || partida != null)) {
			ultimo = acabo;
			jugado = partida == null || fase == Fase.ESPERA ? jugado : acabo;
		}
		partida = null;
		votacion = null;
		revela = 0;
		asalto = false;
		torneo = false;
		solo = false;
		DENTRO.clear();
		LANZA.clear();
		APUNTADOS.clear();
		VIENEN.clear();
		pasar(Fase.NADA);
	}

	/** Al apagar el servidor o cuando lo manda un administrador. */
	public static void terminar() {
		Torneo.cancelar();
		if (fase == Fase.VOTO) {
			votacion.cerrar(conectados(), Set.of(), 0);
		}
		if (fase != Fase.NADA) {
			for (Jugador p : List.copyOf(DENTRO.values())) {
				sacar(p.j, true);
			}
			acabar();
		}
	}

	// --- Reglas del mundo -----------------------------------------------------------------------------

	/** Antes que las de la ciudad: aquí un golpe solo empuja. */
	public static void registrar() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> Partida.utileria(s.getLevel(MUNDO)));
		AttackEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> {
			if (nivel.isClientSide() || nivel.dimension() != MUNDO || Proteccion.libre(j)) {
				return InteractionResult.PASS;
			}
			if (j instanceof ServerPlayer a && e instanceof ServerPlayer v) {
				golpear(a, v);
			} else if (j instanceof ServerPlayer a && fase == Fase.JUEGO && DENTRO.get(a.getUUID()) instanceof Jugador p && p.vivo) {
				if (partida.tocar(p, e)) {
					return InteractionResult.PASS;
				}
			}
			return InteractionResult.FAIL;
		});
		UseItemCallback.EVENT.register((j, nivel, mano) -> {
			Jugador p = nivel.isClientSide() || nivel.dimension() != MUNDO ? null : DENTRO.get(j.getUUID());
			if (p == null) {
				return InteractionResult.PASS;
			}
			if (p.vivo && fase == Fase.JUEGO) {
				return partida.usar(p, j.getItemInHand(mano)) ? InteractionResult.SUCCESS : InteractionResult.PASS;
			}
			return p.vivo ? InteractionResult.FAIL : lanzar(p.j, j.getItemInHand(mano));
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((quien, fuente, dano) -> {
			if (!(quien instanceof ServerPlayer j) || !juega(j)) {
				return true;
			}
			j.setHealth(j.getMaxHealth());
			j.clearFire();
			Jugador p = DENTRO.get(j.getUUID());
			if (p != null && p.vivo && fase == Fase.JUEGO && partida.sangra()) {
				partida.cae(p);
			} else if (p != null && partida != null) {
				if (p.vivo) {
					llevar(p, partida.encima(partida.cx + 0.5, 0.5));
				} else {
					asomar(p);
				}
			}
			return false;
		});
	}

	/** El daño en este mundo: ninguno, salvo en el juego en el que se combate. */
	public static boolean permiteDano(LivingEntity victima, DamageSource fuente) {
		return fase == Fase.JUEGO && partida.sangra() && partida.permite(victima, fuente);
	}

	public static float dano(LivingEntity victima, DamageSource fuente, float cuanto) {
		return fase == Fase.JUEGO && partida.sangra() ? partida.dano(victima, fuente, cuanto) : cuanto;
	}

	// --- Órdenes --------------------------------------------------------------------------------------

	static void comandos(CommandDispatcher<CommandSourceStack> d) {
		d.register(
			literal("juegos")
				.executes(c -> Comandos.con(c, (j, x) -> MenuJuegos.abrir(j)))
				.then(literal("participar").executes(c -> Comandos.con(c, (j, x) -> participar(j))))
				.then(literal("guardia").executes(c -> Comandos.con(c, (j, x) -> guardia(j))))
				.then(literal("salir").executes(c -> Comandos.con(c, (j, x) -> dejar(j))))
				.then(MenuJuegos.invitar())
				.then(literal("clasificacion").executes(c -> Comandos.con(c, (j, x) -> MenuJuegos.clasificacion(j))))
				.then(literal("eventos").executes(c -> Comandos.con(c, (j, x) -> MenuJuegos.eventos(j))))
				.then(literal("titulo").executes(c -> Comandos.con(c, (j, x) -> encima(j, Marcador.titulo(j.getUUID()) ? "&fLlevas puesto el título &dMáquina" : "&fEl título &dMáquina &fes de quien gana la semana"))))
				.then(literal("votar").then(juego(Tipo::seVota).executes(c -> Comandos.con(c, (j, x) -> votar(j, votacion() == null ? -1 : votacion.opciones.indexOf(cual(x)))))))
				.then(literal("reglas").then(juego(Tipo::convocable).executes(c -> Comandos.con(c, (j, x) -> MenuJuegos.reglas(j, cual(x))))))
				.then(literal("solo").then(juego(Tipo::conMarca).executes(c -> Comandos.con(c, (j, x) -> jugarSolo(j, cual(x))))))
				.then(literal("convocar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).then(juego(Tipo::convocable).executes(c -> Comandos.con(c, (j, x) -> empezar(j, cual(x))))))
				.then(literal("votacion").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> abrirVotacion(c.getSource())))
				.then(literal("activar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> apagar(c.getSource(), false)))
				.then(literal("desactivar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> apagar(c.getSource(), true)))
				.then(literal("terminar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> {
					terminar();
					c.getSource().sendSystemMessage(Texto.aviso("&aPartida terminada. &fTodos han recuperado su inventario."));
					return 1;
				}))
		);
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> juego(Predicate<Tipo> cuales) {
		return argument("juego", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Tipo.values()).filter(cuales).map(Tipo::clave), b));
	}

	/** El juego escrito; si no existe, el primero de la lista. */
	private static Tipo cual(CommandContext<CommandSourceStack> c) {
		String clave = StringArgumentType.getString(c, "juego");
		return Arrays.stream(Tipo.values()).filter(k -> k.convocable() && k.clave().equals(clave)).findFirst().orElse(Tipo.CALVA);
	}

	/** Un administrador no espera a que toque. */
	private static int abrirVotacion(CommandSourceStack quien) {
		if (fase != Fase.NADA || Torneo.enMarcha() || Marcador.apagado()) {
			quien.sendSystemMessage(Texto.aviso("&fHay una partida en marcha o los juegos están desactivados."));
			return 0;
		}
		seguidas = 0;
		CALLADOS.clear();
		preguntar(null);
		quien.sendSystemMessage(Texto.aviso("&aVotación abierta."));
		return 1;
	}

	private static int apagar(CommandSourceStack quien, boolean apagado) {
		Marcador.apagar(apagado);
		if (apagado) {
			terminar();
		}
		quien.sendSystemMessage(Texto.aviso(apagado ? "&aJuegos del Calvo desactivados. &fPara volver a activarlos: &e/juegos activar" : "&aJuegos del Calvo activados."));
		return 1;
	}
}
