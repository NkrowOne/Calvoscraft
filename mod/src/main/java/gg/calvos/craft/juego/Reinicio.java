package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;

/**
 * Cierra el juego avisando antes: mensaje en el chat, sonido y cuenta atrás. Sin nadie dentro, se cierra en el momento.
 * Lo usan la parada del contenedor (despliegue/arrancar.sh), el reinicio diario y la orden /reiniciar.
 *
 * <p>La cuenta la lleva un reloj propio: sin jugadores, el juego se queda en pausa y no pasan ticks.
 */
public final class Reinicio {
	/** Cuándo se reinicia solo cada día. */
	private static final LocalTime HORA = LocalTime.parse(System.getProperty("calvoscraft.reinicio", "06:00"));
	private static final int DIARIO = 300;
	/** Segundos que faltan en cada mensaje del chat. */
	private static final int[] MENSAJES = {300, 60, 30, 10};
	/** Lo que se espera a que se despida a todos antes de cerrar. */
	private static final long DESPEDIDA = TimeUnit.SECONDS.toNanos(3);

	private static ScheduledExecutorService reloj;
	private static boolean enCuenta;
	/** Lo pide el alojamiento: no se puede cancelar. */
	private static boolean obligado;
	private static boolean despidiendo;
	private static long fin;
	private static int total;
	private static int dicho;
	private static int visto;
	private static ServerBossEvent barra;

	private Reinicio() {
	}

	public static void registrar() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			reloj = Executors.newSingleThreadScheduledExecutor(r -> Thread.ofPlatform().name("Reinicio").daemon().unstarted(r));
			LocalDateTime ahora = LocalDateTime.now(), aviso = ahora.with(HORA).minusSeconds(DIARIO);
			// Recién arrancado no hace falta: se deja para el día siguiente.
			while (aviso.isBefore(ahora.plusMinutes(Integer.getInteger("calvoscraft.reinicioMargen", 60)))) {
				aviso = aviso.plusDays(1);
			}
			reloj.schedule(() -> s.execute(() -> pedir(s, DIARIO, false)), Duration.between(ahora, aviso).toSeconds(), TimeUnit.SECONDS);
			reloj.scheduleAtFixedRate(() -> {
				if (enCuenta) {
					s.execute(() -> paso(s));
				}
			}, 250, 250, TimeUnit.MILLISECONDS);
		});
		// Quien entra a mitad de la cuenta también tiene que saberlo.
		ServerPlayerEvents.JOIN.register(j -> {
			if (enCuenta && !despidiendo) {
				barra.addPlayer(j);
				avisar(j, quedan());
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> reloj.shutdownNow());
	}

	/** Si ya se está desconectando a todos: nadie debe perder nada por irse ahora. */
	static boolean despidiendo() {
		return despidiendo;
	}

	/** @return los segundos que faltan. Si ya había una cuenta, vale la que acabe antes. */
	static int pedir(MinecraftServer s, int segundos, boolean obliga) {
		long nuevo = System.nanoTime() + TimeUnit.SECONDS.toNanos(segundos);
		boolean gente = !s.getPlayerList().getPlayers().isEmpty();
		obligado |= obliga;
		if (!enCuenta || nuevo - fin < 0) {
			fin = nuevo;
			total = Math.max(1, segundos);
			dicho = visto = Integer.MAX_VALUE;
			if (!enCuenta) {
				barra = new ServerBossEvent(UUID.randomUUID(), Texto.de("&fEl servidor se reinicia"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
			}
			enCuenta = true;
			if (gente) {
				CalvosCraft.LOG.info("El servidor se reinicia en {} s. Jugadores avisados: {}", segundos, s.getPlayerList().getPlayerCount());
				if (obliga) {
					// Si el alojamiento corta antes de lo previsto, lo hecho hasta aquí ya está en el disco.
					s.saveEverything(true, false, false);
				}
			}
		}
		paso(s);
		return quedan();
	}

	/** @return falso si no hay nada que cancelar o no se puede. */
	static boolean cancelar(MinecraftServer s) {
		if (!enCuenta || obligado || despidiendo) {
			return false;
		}
		enCuenta = false;
		barra.removeAllPlayers();
		s.getPlayerList().getPlayers().forEach(j -> j.sendSystemMessage(Texto.destacado("reinicio", "&aReinicio cancelado. &fPuedes seguir jugando.")));
		return true;
	}

	private static int quedan() {
		return (int) Math.max(0, Math.ceilDiv(fin - System.nanoTime(), TimeUnit.SECONDS.toNanos(1)));
	}

	private static void paso(MinecraftServer s) {
		if (!enCuenta || !s.isRunning()) {
			return;
		}
		List<ServerPlayer> todos = List.copyOf(s.getPlayerList().getPlayers());
		if (despidiendo) {
			// Se espera a que salgan de verdad: al salir se guarda lo de cada uno.
			if (todos.isEmpty() || System.nanoTime() - fin > DESPEDIDA) {
				enCuenta = false;
				s.halt(false);
			}
			return;
		}
		int quedan = quedan();
		if (todos.isEmpty() || quedan == 0) {
			despedir(todos);
			return;
		}
		if (quedan == visto) {
			return;
		}
		visto = quedan;
		barra.setName(Texto.de("&fEl servidor se reinicia en &e" + tiempo(quedan)));
		barra.setProgress(Math.min(1F, (float) quedan / total));
		boolean toca = dicho == Integer.MAX_VALUE;
		for (int m : MENSAJES) {
			toca |= quedan <= m && dicho > m;
		}
		for (ServerPlayer j : todos) {
			barra.addPlayer(j);
			if (toca) {
				avisar(j, quedan);
			} else if (quedan <= 5) {
				Avisos.sonar(j, SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, 1);
			}
		}
		if (toca) {
			dicho = quedan;
		}
	}

	private static void avisar(ServerPlayer j, int quedan) {
		Avisos.importante(j, Texto.destacado("reinicio", "&fEl servidor se reinicia en &e" + tiempo(quedan) + "&f." + (quedan > 10 ? " Todo queda guardado." : "")));
		if (quedan > 10 && quedan <= 60) {
			Juegos.titulo(j, "&6&lReinicio", "&fen " + tiempo(quedan), 5, 50, 10);
		}
	}

	static String tiempo(int segundos) {
		int m = segundos / 60, s = segundos % 60;
		String minutos = m == 1 ? "1 minuto" : m + " minutos", resto = s == 1 ? "1 segundo" : s + " segundos";
		return m == 0 ? resto : s == 0 ? minutos : m + " min y " + s + " s";
	}

	private static void despedir(List<ServerPlayer> todos) {
		despidiendo = true;
		fin = System.nanoTime();
		recoger();
		for (ServerPlayer j : todos) {
			j.connection.disconnect(Texto.de("&6CalvosCraft se está reiniciando.\n\n&fTodo queda guardado. Vuelve en un par de minutos."));
		}
	}

	/** Devuelve a cada uno lo que tiene a medias. Al cerrar, el juego guarda los inventarios sin cerrar antes las ventanas: lo que se lleva en el ratón o en la mesa de trabajo se perdería. */
	public static void recoger() {
		Juegos.terminar();
		for (ServerPlayer j : List.copyOf(CalvosCraft.servidor().getPlayerList().getPlayers())) {
			if (j.isAlive()) {
				j.closeContainer();
				j.inventoryMenu.removed(j);
			}
			Misiones.salir(j);
		}
	}
}
