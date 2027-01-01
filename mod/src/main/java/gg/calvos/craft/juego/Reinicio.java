package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Guardado;
import gg.calvos.craft.PaqueteRecursos;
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
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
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
	private static final int[] MENSAJES = {300, 180, 120, 60, 30, 10};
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
	/** El panel azul marino de arriba. Sus medidas, en herramientas/generar_aviso_reinicio.py. */
	private static final Lamina PANEL = new Lamina("aviso_reinicio.json", "reinicio");
	private static final int ANCHO = 200, TEXTO = 31;
	private static final String FRASE = "El servidor se va a reiniciar en";
	/** La barra se ve por la ranura del panel, que no llega a sus extremos. */
	private static final float RANURA = 14 / 182F, LARGO = 167 / 182F;
	private static ServerBossEvent barra;
	/** Para quien no tiene los gráficos del servidor, como en Bedrock. */
	private static ServerBossEvent sencilla;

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
				poner(j);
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
				barra = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
				sencilla = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
			}
			enCuenta = true;
			if (gente) {
				CalvosCraft.LOG.info("El servidor se reinicia en {} s. Jugadores avisados: {}", segundos, s.getPlayerList().getPlayerCount());
				if (obliga) {
					// Si el alojamiento corta antes de lo previsto, lo hecho hasta aquí ya está en el disco.
					s.saveEverything(true, false, false);
					Guardado.asegurar();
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
		sencilla.removeAllPlayers();
		s.getPlayerList().getPlayers().forEach(j -> j.sendSystemMessage(Texto.aviso("&aReinicio cancelado. &fPuedes seguir jugando.")));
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
		float queda = Math.min(1F, (float) quedan / total);
		barra.setName(panel(quedan));
		barra.setProgress(RANURA + LARGO * queda);
		sencilla.setName(Texto.de("&fEl servidor se va a reiniciar en &e" + tiempo(quedan)));
		sencilla.setProgress(queda);
		boolean toca = dicho == Integer.MAX_VALUE;
		for (int m : MENSAJES) {
			// Si la cuenta empieza en 62 s, no se repite a los 60.
			toca |= quedan <= m && dicho > m + 7;
		}
		for (ServerPlayer j : todos) {
			poner(j);
			if (toca) {
				avisar(j, quedan);
			} else if (quedan <= 5 && !Notificaciones.silencio(j)) {
				Avisos.sonar(j, SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, 1);
			}
		}
		if (toca) {
			dicho = quedan;
		}
	}

	/** No se puede silenciar. En la hora de silencio, solo la línea del chat. */
	private static void avisar(ServerPlayer j, int quedan) {
		var linea = Texto.destacado("reinicio", "&fEl servidor se va a reiniciar en &e" + tiempo(quedan) + "&f." + (quedan > 10 ? " Tu progreso está guardado." : ""));
		if (Notificaciones.silencio(j)) {
			j.sendSystemMessage(linea);
		} else {
			Avisos.importante(j, linea);
		}
	}

	/** Los gráficos pueden terminar de cargarse a mitad de la cuenta. */
	private static void poner(ServerPlayer j) {
		if (Notificaciones.silencio(j)) {
			barra.removePlayer(j);
			sencilla.removePlayer(j);
			return;
		}
		boolean dibujada = PaqueteRecursos.tiene(j) && !Bedrock.es(j);
		(dibujada ? sencilla : barra).removePlayer(j);
		(dibujada ? barra : sencilla).addPlayer(j);
	}

	private static Component panel(int quedan) {
		String reloj = String.format("%d:%02d", quedan / 60, quedan % 60);
		return Component.empty().withStyle(Style::withoutShadow)
			.append(PANEL.pieza(PANEL.datos.get("panel").getAsString()))
			.append(PANEL.en(PANEL.datos.get("reloj").getAsString(), 14, 14, 0xFFFFFF))
			.append(PANEL.escribir("reinicio_texto", 7.4, TEXTO, FRASE, 0xF4F7FF))
			.append(PANEL.escribir("reinicio_tiempo", 8, TEXTO + PANEL.ancho(FRASE, 7.4) + 4, reloj, quedan <= 10 ? 0xF77575 : 0xFFCC4D))
			.append(PANEL.pieza(Lamina.mover(ANCHO)));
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
			j.connection.disconnect(Texto.de("&6CalvosCraft se está reiniciando.\n\n&fTu progreso está guardado. Vuelve en unos minutos."));
		}
	}

	/** Devuelve a cada uno lo que tiene a medias. Al cerrar, el juego guarda los inventarios sin cerrar antes las ventanas: lo que se lleva en el ratón o en la mesa de trabajo se perdería. */
	public static void recoger() {
		Juegos.terminar();
		Contrarreloj.cerrar();
		for (ServerPlayer j : List.copyOf(CalvosCraft.servidor().getPlayerList().getPlayers())) {
			if (j.isAlive()) {
				j.closeContainer();
				j.inventoryMenu.removed(j);
			}
			Misiones.salir(j);
		}
	}
}
