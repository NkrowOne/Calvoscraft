package gg.calvos.craft;

import gg.calvos.craft.mixin.ChunkMapAccessor;
import gg.calvos.craft.mixin.DistanceManagerAccessor;
import gg.calvos.craft.mixin.ServerChunkCacheAccessor;
import gg.calvos.craft.mixin.ThrottlingChunkTaskDispatcherAccessor;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * El juego carga alrededor de todos los jugadores la distancia máxima del servidor (`view-distance`), aunque su juego pida menos.
 * Aquí el juego solo carga {@link #CERCA} trozos alrededor de cada uno, como siempre, y lo que hay más allá se carga aparte, solo para
 * quien lo pide: «Alta calidad» pide 16.
 *
 * <p>Lo lejano no quita sitio a lo cercano. Lo que ya está guardado se lee de lo más próximo a lo más distante, unos pocos trozos a la
 * vez. Crear terreno cuesta mucho más, porque un trozo suelto obliga a empezar los de alrededor: solo se crea cuando nadie está
 * esperando el suyo. Cargado no quiere decir en marcha: las criaturas y los cultivos siguen hasta `simulation-distance`.
 */
public final class Lejania {
	/** Lo que se carga alrededor de cualquiera, y lo máximo que recibe quien juega en Bedrock. */
	public static final int CERCA = 10;
	/** Trozos lejanos que se leen del disco a la vez, que se crean a la vez y de los que se pregunta si están guardados. */
	private static final int LEYENDO = 8;
	private static final int CREANDO = 2;
	private static final int MIRANDO = 32;
	/** Tics seguidos sin que a nadie le falte terreno cercano antes de crear el lejano. */
	private static final int CALMA = 40;
	/** Cada cuántos tics se mira si alguien se ha movido de trozo o ha cambiado su distancia. */
	private static final int CADA = 4;
	private static final byte GUARDADO = 1;
	private static final byte NUEVO = 2;
	/** Solo carga: ni pone en marcha el trozo ni se guarda con el mundo. */
	private static final Ticket PASE = new Ticket(new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING), ChunkLevel.byStatus(FullChunkStatus.BLOCK_TICKING));
	private static final Map<ServerLevel, Lejania> MUNDOS = new HashMap<>();

	private record Vista(ChunkPos centro, int distancia) {
	}

	private final ServerLevel nivel;
	private final TicketStorage pases;
	private Map<UUID, Vista> vistas = Map.of();
	private final LongSet puestos = new LongOpenHashSet();
	private final LongSet leyendo = new LongOpenHashSet();
	private final LongSet creando = new LongOpenHashSet();
	private final LongSet mirando = new LongOpenHashSet();
	/** Lo que se sabe de cada trozo que falta: si está guardado entero o hay que crearlo. */
	private final Long2ByteMap sabido = new Long2ByteOpenHashMap();
	/** Lo que falta por pedir, con lo más cercano al principio. */
	private final LongArrayList cola = new LongArrayList();
	private int calma;

	private Lejania(ServerLevel nivel) {
		this.nivel = nivel;
		this.pases = ((ServerChunkCacheAccessor) nivel.getChunkSource()).calvoscraft$pases();
	}

	static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (!s.isDedicatedServer() || s.getPlayerList().getViewDistance() <= CERCA) {
				return;
			}
			for (ServerLevel nivel : s.getAllLevels()) {
				MUNDOS.computeIfAbsent(nivel, Lejania::new).tic(s.getTickCount() % CADA == 0);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> MUNDOS.clear());
	}

	private void tic(boolean mirar) {
		if (mirar) {
			Map<UUID, Vista> ahora = this.mirar();
			if (!ahora.equals(this.vistas)) {
				this.vistas = ahora;
				this.repartir();
			}
		}
		var turnos = ((DistanceManagerAccessor) this.nivel.getChunkSource().chunkMap.getDistanceManager()).calvoscraft$turnos();
		this.calma = ((ThrottlingChunkTaskDispatcherAccessor) turnos).calvoscraft$enCurso().isEmpty() ? this.calma + 1 : 0;
		if (this.cola.isEmpty()) {
			return;
		}
		this.leyendo.removeIf(z -> !this.puestos.contains(z) || this.listo(z));
		this.creando.removeIf(z -> !this.puestos.contains(z) || this.listo(z));
		this.cola.removeIf((long zona) -> {
			byte que = this.sabido.get(zona);
			if (que == 0) {
				this.preguntar(zona);
				return false;
			}
			boolean crear = que == NUEVO || this.junto(zona);
			LongSet turno = crear ? this.creando : this.leyendo;
			if (turno.size() >= (crear ? CREANDO : LEYENDO) || crear && this.calma < CALMA) {
				return false;
			}
			turno.add(zona);
			this.poner(zona);
			return true;
		});
	}

	/** Para terminar un trozo hacen falta los ocho de alrededor. @return si se sabe que alguno está sin crear */
	private boolean junto(long zona) {
		int x = ChunkPos.getX(zona), z = ChunkPos.getZ(zona);
		for (int i = -1; i <= 1; i++) {
			for (int k = -1; k <= 1; k++) {
				if (this.sabido.get(ChunkPos.pack(x + i, z + k)) == NUEVO) {
					return true;
				}
			}
		}
		return false;
	}

	/** Mira en el disco, sin esperar, si el trozo está guardado entero. */
	private void preguntar(long zona) {
		if (this.mirando.size() >= MIRANDO || !this.mirando.add(zona)) {
			return;
		}
		CollectFields lee = new CollectFields(new FieldSelector(StringTag.TYPE, "Status"));
		this.nivel.getChunkSource().chunkMap.chunkScanner().scanChunk(ChunkPos.unpack(zona), lee).whenComplete((nada, error) -> {
			boolean entero = error == null && lee.getResult() instanceof CompoundTag t && SerializableChunkData.getChunkStatusFromTag(t) == ChunkStatus.FULL;
			this.nivel.getServer().execute(() -> {
				this.mirando.remove(zona);
				this.sabido.put(zona, entero ? GUARDADO : NUEVO);
			});
		});
	}

	private Map<UUID, Vista> mirar() {
		Map<UUID, Vista> r = new HashMap<>();
		boolean espectadores = this.nivel.getGameRules().get(GameRules.SPECTATORS_GENERATE_CHUNKS);
		for (ServerPlayer j : this.nivel.players()) {
			int distancia = ((ChunkMapAccessor) this.nivel.getChunkSource().chunkMap).calvoscraft$distancia(j);
			if (distancia > CERCA && (espectadores || !j.isSpectator())) {
				r.put(j.getUUID(), new Vista(j.chunkPosition(), distancia));
			}
		}
		return r;
	}

	private void repartir() {
		// Cada trozo a la vista de alguien, con el turno que le toca: primero por distancia y, a igual distancia, seguidos los de un
		// mismo jugador y un mismo lado, que comparten lo que hay que crear alrededor.
		Long2DoubleOpenHashMap quiere = new Long2DoubleOpenHashMap();
		int n = 0;
		for (Vista v : this.vistas.values()) {
			double jugador = n++;
			ChunkTrackingView.of(v.centro, v.distancia).forEach(c -> {
				int x = c.x() - v.centro.x(), z = c.z() - v.centro.z();
				double giro = (Math.atan2(z, x) + Math.PI) / (2 * Math.PI + 1);
				quiere.mergeDouble(c.pack(), Math.max(Math.abs(x), Math.abs(z)) + (jugador + giro) / this.vistas.size(), Math::min);
			});
		}
		for (LongIterator i = this.puestos.iterator(); i.hasNext();) {
			long zona = i.nextLong();
			if (!quiere.containsKey(zona)) {
				this.pases.removeTicket(zona, PASE);
				i.remove();
			}
		}
		this.sabido.keySet().removeIf((long z) -> !quiere.containsKey(z));
		this.cola.clear();
		quiere.long2DoubleEntrySet().fastForEach(e -> {
			long zona = e.getLongKey();
			if (this.puestos.contains(zona)) {
				return;
			}
			if (this.listo(zona)) {
				// Ya está: se conserva, para no soltarlo y volver a leerlo cuando el jugador se aleje.
				this.poner(zona);
			} else if (e.getDoubleValue() >= CERCA + 1) {
				this.cola.add(zona);
			}
		});
		this.cola.sort((a, b) -> Double.compare(quiere.get(a), quiere.get(b)));
	}

	private void poner(long zona) {
		this.pases.addTicket(zona, PASE);
		this.puestos.add(zona);
		this.sabido.remove(zona);
	}

	/**
	 * Listo para enviarse, con los ocho de alrededor. No basta con que esté terminado: dar un pase a los que solo se han creado por
	 * ser vecinos de otro obliga a crear los suyos, y así sin fin.
	 */
	private boolean listo(long zona) {
		ChunkHolder trozo = ((ChunkMapAccessor) this.nivel.getChunkSource().chunkMap).calvoscraft$visibles().get(zona);
		return trozo != null && trozo.getTickingChunk() != null;
	}
}
