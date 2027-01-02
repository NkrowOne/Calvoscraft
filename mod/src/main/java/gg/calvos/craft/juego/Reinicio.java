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
 * <p>Si se reinicia porque hay una versión nueva ({@link VersionNueva}), lo anuncia Ivy con el casco puesto; si no, el aviso de siempre.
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

	/** El panel de Ivy, con sus medidas en herramientas/generar_aviso_actualizacion.py. Es más alto que una barra: detrás va otra, que no se ve y le guarda el sitio. En ella va Ivy: así, cada gesto suyo es una sola letra. */
	private static final Lamina OBRA = new Lamina("aviso_actualizacion.json", "actualizacion");
	private static final String LLEGA = "¡Llega una actualización!";
	/** Por esto reconoce el modpack que se ha salido para actualizar (cliente/EsperaPropia). */
	public static final String MARCA = "calvoscraft:actualizacion";
	/** Lo que tarda como mucho en saberse si es una actualización: hasta entonces no se avisa, para no decir dos cosas distintas. */
	private static final long CONSULTA = TimeUnit.SECONDS.toNanos(4);
	private static boolean actualiza, preguntado;
	private static long consultando;
	private static ServerBossEvent obra, hueco;
	/** Lo que dura cada paso de sus gestos, en milisegundos, y la postura de cada uno: respira, parpadea, da dos golpes y descansa. Van en el orden de retrato_ivy_obras.py. */
	private static final long GESTO = 100;
	private static final String GESTOS = "0000000000001000000002223445622344560000000000010000000000";
	private static int paso;
	private static final Component CUADROS = cuadros();

	private Reinicio() {
	}

	public static void registrar() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			VersionNueva.arrancar(s);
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
			reloj.scheduleAtFixedRate(() -> {
				if (enCuenta && actualiza) {
					s.execute(Reinicio::gesto);
				}
			}, GESTO, GESTO, TimeUnit.MILLISECONDS);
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
				actualiza = preguntado = false;
				consultando = 0;
				obra = vacia();
				hueco = vacia();
				ivy(0);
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
		if (obliga && gente && !preguntado) {
			preguntado = true;
			consultando = System.nanoTime() + CONSULTA;
			VersionNueva.hay().thenAccept(si -> s.execute(() -> {
				consultando = 0;
				if (si && enCuenta && !despidiendo) {
					CalvosCraft.LOG.info("Hay una versión nueva: se avisa de una actualización");
					actualiza = true;
					dicho = visto = Integer.MAX_VALUE;
				}
				paso(s);
			}));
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
		for (ServerBossEvent b : barras()) {
			b.removeAllPlayers();
		}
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
		if (quedan == visto || consultando != 0 && System.nanoTime() - consultando < 0) {
			return;
		}
		visto = quedan;
		float queda = Math.min(1F, (float) quedan / total);
		if (actualiza) {
			obra.setName(obra(quedan, queda));
			sencilla.setColor(BossEvent.BossBarColor.YELLOW);
			sencilla.setName(Component.empty().append(cara()).append(Texto.de("&e" + LLEGA + " &fReinicio en &e" + reloj(quedan))));
		} else {
			barra.setName(panel(quedan));
			barra.setProgress(RANURA + LARGO * queda);
			sencilla.setName(Texto.de("&fEl servidor se va a reiniciar en &e" + tiempo(quedan)));
		}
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
		var linea = actualiza ? Chat.deObras(Texto.de(frase(quedan))) : Texto.destacado("reinicio", "&fEl servidor se va a reiniciar en &e" + tiempo(quedan) + "&f." + (quedan > 10 ? " Tu progreso está guardado." : ""));
		if (Notificaciones.silencio(j)) {
			j.sendSystemMessage(linea);
		} else {
			Avisos.importante(j, linea);
			if (actualiza) {
				Avisos.sonar(j, SoundEvents.SMITHING_TABLE_USE, 1, 0.9F);
			}
		}
	}

	/** Lo que dice Ivy en el chat. Siempre, lo que falta. */
	private static String frase(int quedan) {
		String en = " en &e" + tiempo(quedan) + "&f. ";
		if (dicho == Integer.MAX_VALUE) {
			return "&e&l" + LLEGA + " &fReinicio" + en + "Tu progreso está a salvo.";
		}
		return "&fLa actualización empieza" + en + (quedan > 90 ? "Deja el pico en buen sitio." : quedan > 40 ? "Ya tengo el mazo en la mano." : quedan > 15 ? "Voy a apagar las luces." : "¡Apartaos, que voy con el mazo!");
	}

	/** Si no cambia de postura, no se envía nada. */
	private static void gesto() {
		paso = (paso + 1) % GESTOS.length();
		if (GESTOS.charAt(paso) != GESTOS.charAt(paso == 0 ? GESTOS.length() - 1 : paso - 1)) {
			ivy(GESTOS.charAt(paso) - '0');
		}
	}

	private static void ivy(int postura) {
		var sitio = OBRA.datos.getAsJsonArray("ivy_sitio");
		hueco.setName(Component.empty().withStyle(Style::withoutShadow).append(OBRA.en(OBRA.datos.get("ivy").getAsString().substring(postura, postura + 1), sitio.get(0).getAsInt(), sitio.get(1).getAsInt(), 0xFFFFFF)).append(OBRA.pieza(Lamina.mover(ANCHO))));
	}

	private static Component cara() {
		return Component.translatableWithFallback("calvoscraft.cara.obras", "");
	}

	private static ServerBossEvent vacia() {
		return new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.PINK, BossEvent.BossBarOverlay.PROGRESS);
	}

	private static List<ServerBossEvent> barras() {
		return List.of(barra, sencilla, obra, hueco);
	}

	/** Los gráficos pueden terminar de cargarse a mitad de la cuenta. */
	private static void poner(ServerPlayer j) {
		boolean dibujada = PaqueteRecursos.tiene(j) && !Bedrock.es(j);
		List<ServerBossEvent> suyas = Notificaciones.silencio(j) ? List.of() : !dibujada ? List.of(sencilla) : actualiza ? List.of(obra, hueco) : List.of(barra);
		for (ServerBossEvent b : barras()) {
			if (!suyas.contains(b)) {
				b.removePlayer(j);
			}
		}
		suyas.forEach(b -> b.addPlayer(j));
	}

	private static Component panel(int quedan) {
		return Component.empty().withStyle(Style::withoutShadow)
			.append(PANEL.pieza(PANEL.datos.get("panel").getAsString()))
			.append(PANEL.en(PANEL.datos.get("reloj").getAsString(), 14, 14, 0xFFFFFF))
			.append(PANEL.escribir("reinicio_texto", 7.4, TEXTO, FRASE, 0xF4F7FF))
			.append(PANEL.escribir("reinicio_tiempo", 8, TEXTO + PANEL.ancho(FRASE, 7.4) + 4, reloj(quedan), quedan <= 10 ? 0xF77575 : 0xFFCC4D))
			.append(PANEL.pieza(Lamina.mover(ANCHO)));
	}

	/** Ivy, el titular, la barra, que se gasta, y el reloj. */
	private static Component obra(int quedan, float queda) {
		int x = OBRA.datos.get("texto").getAsInt(), desde = OBRA.datos.getAsJsonArray("barra").get(0).getAsInt(), largo = OBRA.datos.getAsJsonArray("barra").get(1).getAsInt();
		String tapas = OBRA.datos.get("tapas").getAsString();
		var t = Component.empty().withStyle(Style::withoutShadow).append(OBRA.pieza(OBRA.datos.get("panel").getAsString()));
		int tapado = Math.clamp(Math.round(largo * (1 - queda)), 0, largo), en = desde + largo;
		for (int i = tapas.length() - 1; tapado > 0; i--) {
			for (; tapado >= 1 << i; tapado -= 1 << i) {
				en -= 1 << i;
				t.append(OBRA.en(tapas.substring(i, i + 1), en, 1 << i, 0xFFFFFF));
			}
		}
		if (en < desde + largo && en - desde > 3) {
			t.append(OBRA.en(OBRA.datos.get("punta").getAsString(), en - 2, 2, 0xFFFFFF));
		}
		String frase = quedan > 90 ? "El servidor se reinicia. Tu progreso está guardado." : quedan > 30 ? "Busca un sitio tranquilo: volvemos enseguida." : quedan > 10 ? "Última llamada: nos vemos en la versión nueva." : "¡Casco puesto y a trabajar!";
		return t.append(OBRA.escribir("actualizacion_titulo", 9.6, x, LLEGA, 0xFFFFFF))
			.append(OBRA.escribir("actualizacion_frase", 6.6, x, frase, 0xC9DBF5))
			.append(OBRA.centrar("actualizacion_tiempo", 12, OBRA.datos.get("reloj").getAsDouble(), reloj(quedan), quedan <= 10 ? 0xF77575 : 0xFFCC4D))
			.append(OBRA.pieza(Lamina.mover(ANCHO)));
	}

	private static String reloj(int segundos) {
		return String.format("%d:%02d", segundos / 60, segundos % 60);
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
			j.connection.disconnect(actualiza ? adios(j) : Texto.de("&6CalvosCraft se está reiniciando.\n\n&fTu progreso está guardado. Vuelve en unos minutos."));
		}
	}

	/** Con el modpack se ve una pantalla propia; sin él, estas letras, con Ivy hecha de cuadros, que no necesita gráficos. En Bedrock, solo las letras. */
	private static Component adios(ServerPlayer j) {
		var t = Component.empty().withStyle(s -> s.withInsertion(MARCA));
		if (!Bedrock.es(j)) {
			t.append(CUADROS).append("\n\n");
		}
		return t.append(Texto.de("&6&lIvy está actualizando CalvosCraft\n\n&fTu progreso está guardado. Vuelve en unos minutos.\n&7Casco puesto, mazo en mano y ningún plano a la vista."));
	}

	private static Component cuadros() {
		var t = Component.empty();
		String[] filas = OBRA.datos.get("cuadros").getAsString().split(" ");
		for (int i = 0; i < filas.length; i++) {
			for (String color : filas[i].split(",")) {
				t.append(Component.literal("█").withColor(Integer.parseInt(color, 16)));
			}
			t.append(i == filas.length - 1 ? "" : "\n");
		}
		return t;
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
