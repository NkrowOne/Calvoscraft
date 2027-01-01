package gg.calvos.craft;

import gg.calvos.craft.mixin.ChunkMapAccessor;
import gg.calvos.craft.mixin.CriaturasGuardadasAccessor;
import gg.calvos.craft.mixin.PlayerListAccessor;
import gg.calvos.craft.mixin.ServerLevelAccessor;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongListIterator;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.Util;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.entity.Visibility;

/**
 * Cada cinco minutos el juego guarda en un solo tic a todos los jugadores, las zonas cambiadas y las criaturas: con gente
 * repartida, un tirón para todos. Aquí se guarda lo mismo, un poco en cada tic. Al apagar, con /save-all o sin nadie
 * dentro, se guarda entero, como siempre.
 */
public final class Autoguardado {
	/** Lo que puede ocupar en cada tic. */
	private static final long TURNO = 2_000_000;

	/** Una parte del guardado. */
	private interface Tarea {
		/** @return si queda algo por hacer */
		boolean paso();
	}

	private static final Deque<Tarea> TAREAS = new ArrayDeque<>();
	private static boolean repartiendo;

	/**
	 * Mientras se avisa de una parte de una zona cuya luz empieza a contar pero no ha cambiado (LuzIniciadaMixin): los jugadores
	 * la reciben igual, y la zona no se da por cambiada. Solo lo usa el hilo del juego.
	 */
	public static boolean luzIgual;

	/** Las zonas de un mundo, vistas desde el cálculo de la luz (LuzAvisadaMixin). */
	public interface LuzIniciada {
		void calvoscraft$luzIniciada(LightLayer capa, SectionPos parte);
	}

	private Autoguardado() {
	}

	static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(s -> seguir());
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> TAREAS.clear()); // Al apagar se guarda entero.
	}

	/** El autoguardado del juego. @param original guarda y avisa a los demás mods */
	public static void hacer(MinecraftServer s, Runnable original) {
		if (!TAREAS.isEmpty()) {
			acabar();
		}
		repartiendo = !s.getPlayerList().getPlayers().isEmpty();
		try {
			original.run();
		} finally {
			repartiendo = false;
		}
	}

	public static boolean repartiendo() {
		return repartiendo;
	}

	/** @param hace se llama cuando no queda nada del autoguardado en marcha, o en el acto si no lo hay */
	static void alTerminar(Runnable hace) {
		if (TAREAS.isEmpty()) {
			hace.run();
		} else {
			TAREAS.add(() -> {
				hace.run();
				return false;
			});
		}
	}

	public static void jugadores(PlayerList lista) {
		Iterator<UUID> quienes = List.copyOf(lista.getPlayers()).stream().map(ServerPlayer::getUUID).iterator();
		TAREAS.add(() -> {
			// Quien se ha ido ya se ha guardado al salir.
			ServerPlayer j = quienes.hasNext() ? lista.getPlayer(quienes.next()) : null;
			if (j != null) {
				((PlayerListAccessor) lista).calvoscraft$guardar(j);
			}
			return quienes.hasNext();
		});
	}

	public static void mundo(ServerLevel nivel, boolean sinGuardar) {
		if (sinGuardar) {
			return;
		}
		((ServerLevelAccessor) nivel).calvoscraft$guardarDatos(false);
		var zonas = (ChunkMapAccessor) nivel.getChunkSource().chunkMap;
		var criaturas = (CriaturasGuardadasAccessor) ((ServerLevelAccessor) nivel).calvoscraft$criaturas();
		TAREAS.add(cada(nivel, () -> new LongArrayList(zonas.calvoscraft$visibles().keySet()), donde -> {
			ChunkHolder zona = zonas.calvoscraft$visibles().get(donde);
			if (zona != null) {
				zonas.calvoscraft$guardar(zona, Util.getMillis());
			}
		}));
		TAREAS.add(cada(nivel, () -> new LongArrayList(criaturas.calvoscraft$porGuardar()), donde -> {
			if (criaturas.calvoscraft$visibles().get(donde) == Visibility.HIDDEN) {
				criaturas.calvoscraft$soltar(donde);
			} else {
				criaturas.calvoscraft$guardar(donde, e -> {
				});
			}
		}));
	}

	/** La lista se pide cuando llega su turno. Lo que se suelte entre tanto lo guarda el juego al soltarlo. */
	private static Tarea cada(ServerLevel nivel, Supplier<LongArrayList> cuales, LongConsumer hace) {
		return new Tarea() {
			private LongListIterator quedan;

			@Override
			public boolean paso() {
				if (nivel.noSave) {
					return false;
				}
				if (quedan == null) {
					quedan = cuales.get().iterator();
				}
				if (quedan.hasNext()) {
					hace.accept(quedan.nextLong());
				}
				return quedan.hasNext();
			}
		};
	}

	private static void seguir() {
		long hasta = System.nanoTime() + TURNO;
		while (!TAREAS.isEmpty() && System.nanoTime() - hasta < 0) {
			if (!TAREAS.getFirst().paso()) {
				TAREAS.removeFirst();
			}
		}
	}

	private static void acabar() {
		while (!TAREAS.isEmpty()) {
			if (!TAREAS.getFirst().paso()) {
				TAREAS.removeFirst();
			}
		}
	}
}
