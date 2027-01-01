package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AvisoPayload;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * Las tarjetas de quien juega en Bedrock, y su «tecla»: agacharse y abrir el inventario.
 * Azul, lo que se contesta: se queda a la vista hasta que se contesta o caduca, y contestarla no obliga a nada en ese momento. Dorada, lo que solo informa: se retira sola.
 * Con el gesto se abre lo que haya pendiente o, si no hay nada, «Mi perfil». Repetido enseguida, el inventario de siempre.
 * La dibuja el paquete de Bedrock (herramientas/generar_avisos_bedrock.py, que lee de aquí los campos) con un texto que se manda por Geyser.
 */
public final class AvisosBedrock {
	/** Lo pone {@link gg.calvos.craft.red.ExtensionGeyser}: aquí no se puede nombrar a Geyser, que puede faltar. */
	public interface Avisador {
		/** @param texto lo que hay que mandar, según cuántas barras de jefe tenga arriba */
		void manda(UUID jugador, IntFunction<String> texto);
	}

	public static volatile Avisador avisador;

	private static final String PREFIJO = "calvos:";

	/** Los campos del texto, en orden, y los bytes que ocupa cada uno. Detrás del último va la imagen. */
	private enum Campo {
		TIPO(1), BARRAS(1), EFECTOS(1), PIE(1), DETALLE(1), BARRA(24), TANTAS(4), TIEMPO(8), PREMIO(24), APARTADO(48), TITULO(64), COMO(64), TEXTO(120);

		final int mide;

		Campo(int mide) {
			this.mide = mide;
		}
	}

	/** Las miniaturas de textures/gui/titulo que lleva el paquete de Bedrock, además de las de los juegos. Las demás, con la figura de su ventana. */
	private static final Set<String> FIGURAS = Set.of(
		"amigos", "calvomatica", "campana", "concurso", "descubre", "ivy", "juegos", "monedas", "musica", "paquetes", "perfil", "progresos", "regalo", "registro", "salvaje", "tumba", "vecinos", "viaje"
	);
	/** Cada cuánto se mira si algo ha cambiado, y cada cuánto se repite aunque no: el indicador de ataque usa el mismo canal y puede pisar un texto. */
	private static final int PASO = 5, REPITE = 20;
	/** Las veces que se dice que ya no hay nada, por lo mismo. */
	private static final int ADIOS = 3;
	/** Lo que tiene quien ha cerrado lo del gesto para repetirlo y abrir el inventario, y lo que se puede elegir con él lo último del chat. */
	private static final int OTRA_VEZ = 3 * 20, DEL_CHAT = 90 * 20;
	/** Los mensajes con botones que se recuerdan, y lo que cabe en dos líneas de la tarjeta. */
	private static final int MENSAJES = 3, LARGO = 68, RENGLON = 40;
	/** Por dónde empieza cada tarjeta: la que se contesta o está en marcha, la que solo informa, lo que ha salido bien, lo que se ha cancelado y la de una línea, que también informa. */
	static final char FINA = 'f', AZUL = 'a', ORO = 'o', VERDE = 'v', ROJA = 'r';
	static final String RESPONDER = "Agáchate y abre el inventario para responder.", VER = "Agáchate y abre el inventario para verlo.", GUIAR = "Agáchate y abre el inventario para que te guíe.";

	/**
	 * @param tipo {@link #AZUL}, {@link #ORO}, {@link #VERDE}, {@link #ROJA} o {@link #FINA}
	 * @param imagen sin «textures/»
	 * @param como cómo se contesta, o vacío
	 * @param dura los tics que está, y total, sobre cuántos se cuenta
	 * @param abre lo que hace el gesto; null si solo informa
	 */
	record Carta(char tipo, String imagen, String apartado, String titulo, String texto, String premio, String como, int dura, int total, Consumer<ServerPlayer> abre) {
		boolean oro() {
			return this.tipo == ORO || this.tipo == FINA;
		}

		/** Si se ve cuánto le queda: lo que se contesta y lo que está en marcha. */
		boolean cuenta() {
			return this.tipo == AZUL || this.abre != null;
		}
	}

	/** Lo que se puede elegir de un mensaje del chat. */
	public record Boton(String texto, String orden) {
	}

	private record Mensaje(Component texto, List<Boton> botones, int hasta) {
	}

	private static final class Puesta {
		Carta carta;
		/** Hasta cuándo está, si se contesta; si solo informa, cuánto le queda a la vista. */
		int hasta;
	}

	private static final class Suyo {
		final LinkedHashMap<String, Puesta> cartas = new LinkedHashMap<>();
		final List<Mensaje> mensajes = new ArrayList<>();
		String dicho = "";
		int cuando, adios, gesto;
	}

	private static final Map<UUID, Suyo> SUYOS = new HashMap<>();
	/** Los logros que salen en una tarjeta: el aviso que da Geyser sobra. */
	private static final Set<String> LOGROS = ConcurrentHashMap.newKeySet();

	private AvisosBedrock() {
	}

	static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(AvisosBedrock::tic);
		ServerPlayConnectionEvents.DISCONNECT.register((conexion, servidor) -> servidor.execute(() -> { // Llega por el hilo de la red.
			String id = conexion.getPlayer().getUUID().toString();
			SUYOS.remove(conexion.getPlayer().getUUID());
			LOGROS.removeIf(l -> l.startsWith(id));
		}));
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	/** Si se le puede avisar así: juega en Bedrock y ya ha entrado del todo. */
	public static boolean puede(ServerPlayer j) {
		return avisador != null && Formularios.usa(j) && j.level().dimension() != CalvosCraft.LIMBO && Sesion.iniciada(j);
	}

	// --- Las tarjetas ---------------------------------------------------------------------------------

	/** La que ya estaba se cambia en su sitio; una nueva se pone delante. */
	static void poner(ServerPlayer j, String id, Carta c) {
		Suyo s = SUYOS.computeIfAbsent(j.getUUID(), k -> new Suyo());
		Puesta p = s.cartas.get(id);
		if (p == null) {
			s.cartas.put(id, p = new Puesta());
			s.gesto = c.oro() ? s.gesto : 0; // Lo que acaba de llegar se contesta a la primera.
		}
		p.carta = c;
		p.hasta = c.oro() ? c.dura : ahora() + c.dura;
	}

	static void quitar(ServerPlayer j, String id) {
		Suyo s = SUYOS.get(j.getUUID());
		if (s != null) {
			s.cartas.remove(id);
		}
	}

	/** Lo mismo que la tarjeta dorada de Java. */
	static boolean avisar(ServerPlayer j, AvisoPayload que) {
		quitar(j, que.id());
		if (que.fina()) { // En un solo campo: el relleno de uno de ancho fijo separaría el nombre de lo que le sigue.
			poner(j, que.id(), new Carta(FINA, figura(que.figura()), "", que.titulo() + " " + que.detalle(), "", "", "", que.quedan(), que.quedan(), null));
			return true;
		}
		poner(j, que.id(), new Carta(ORO, figura(que.figura()), que.apartado(), que.titulo(), que.detalle(), que.premio(), "", que.quedan(), que.quedan(), null));
		return true;
	}

	/** Un progreso de Minecraft, con su dibujo. */
	static boolean logro(ServerPlayer j, AdvancementHolder logro, DisplayInfo ficha, int monedas) {
		String imagen = Formularios.imagen(ficha.icon().create());
		LOGROS.add(j.getUUID() + " " + logro.id());
		poner(j, AvisoPayload.LOGRO + logro.id(), new Carta(ORO, imagen == null ? figura("progresos") : imagen, switch (ficha.type()) {
			case TASK -> "Progreso conseguido";
			case GOAL -> "Objetivo conseguido";
			case CHALLENGE -> "Desafío superado";
		}, Formularios.sinColor(Formularios.texto(j, ficha.title())), "", "+¤" + monedas, "", 5 * 20, 5 * 20, null));
		return true;
	}

	/** Lo pregunta Geyser, una vez, al ir a enseñar su aviso. */
	public static boolean conTarjeta(UUID jugador, String logro) {
		return LOGROS.remove(jugador + " " + logro);
	}

	static String figura(String cual) {
		return cual.isEmpty() ? "ui/calvos/aviso_perfil" : FIGURAS.contains(cual) ? "ui/calvos/aviso_" + cual : Aspecto.figura(cual);
	}

	private static void tic(MinecraftServer servidor) {
		Avisador a = avisador;
		if (a == null || servidor.getTickCount() % PASO != 0) {
			return;
		}
		int ahora = ahora();
		SUYOS.forEach((id, s) -> {
			ServerPlayer j = servidor.getPlayerList().getPlayer(id);
			if (j == null) {
				return;
			}
			boolean ocupado = Formularios.ocupado(j);
			s.gesto = s.gesto == 0 ? 0 : ocupado ? ahora : ahora - s.gesto > OTRA_VEZ ? 0 : s.gesto;
			s.mensajes.removeIf(m -> ahora >= m.hasta);
			s.cartas.values().removeIf(p -> p.carta.oro() ? p.hasta <= 0 : ahora >= p.hasta + (p.carta.abre == null ? REPITE : 0)); // Lo que está en marcha cambia justo al acabar: si se fuera antes, parpadearía.
			Puesta p = s.cartas.isEmpty() ? null : s.cartas.lastEntry().getValue();
			if (p == null) {
				if (s.adios > 0 && ahora - s.cuando >= (s.dicho.isEmpty() ? REPITE : 0)) {
					s.adios--;
					s.dicho = "";
					s.cuando = ahora;
					a.manda(id, barras -> PREFIJO + "_");
				}
				return;
			}
			if (p.carta.oro() && !ocupado) {
				p.hasta -= PASO; // La dorada solo gasta su tiempo mientras se ve.
			}
			String resto = resto(j, p, s.cartas.size() - 1, ahora);
			if (!resto.equals(s.dicho) || ahora - s.cuando >= REPITE) {
				s.dicho = resto;
				s.cuando = ahora;
				s.adios = ADIOS;
				String tipo = PREFIJO + p.carta.tipo;
				a.manda(id, barras -> tipo + (char) ('a' + Math.clamp(barras, 0, 3)) + resto);
			}
		});
	}

	/** Desde los efectos. */
	private static String resto(ServerPlayer j, Puesta p, int tantas, int ahora) {
		Carta c = p.carta;
		int quedan = c.cuenta() ? Math.max(0, p.hasta - ahora) : c.total, segundos = (quedan + 19) / 20;
		return (j.getActiveEffects().stream().anyMatch(MobEffectInstance::showIcon) ? "s" : "n") + (c.como.isEmpty() ? "n" : "s") + (c.texto.isEmpty() ? "n" : "s")
			+ String.format(Locale.ROOT, "textures/ui/calvos/b/t%02d", Math.clamp(segundos * 1000L / Math.max(1, c.total), 0, 50)) // A la vez que los segundos: un solo envío cada uno.
			+ campo(Campo.TANTAS, tantas == 0 ? "" : "+" + Math.min(99, tantas), true)
			+ campo(Campo.TIEMPO, !c.cuenta() ? "" : segundos > 90 ? (segundos + 59) / 60 + " min" : segundos + " s", true)
			+ campo(Campo.PREMIO, letras(j, c.premio), true) + campo(Campo.APARTADO, letras(j, c.apartado), false) + campo(Campo.TITULO, letras(j, c.titulo), false)
			+ campo(Campo.COMO, c.como, false) + campo(Campo.TEXTO, letras(j, resumen(c.texto)), false) + "textures/" + c.imagen;
	}

	/** Sin colores, que los pone la tarjeta, y con la letra de la moneda en blanco para que no se tiña. */
	private static String letras(ServerPlayer j, String texto) {
		return texto.isEmpty() ? "" : Formularios.sinColor(Formularios.texto(j, Texto.de(texto))).replaceAll("([\uE000-\uF8FF])([ \u00A0]?)", "§f$1§r$2");
	}

	/** Las primeras frases que caben enteras; si no cabe ni una, hasta donde llegue. Lo demás se lee al abrirla. */
	private static String resumen(String texto) {
		if (texto.length() <= LARGO) {
			return texto;
		}
		int fin = -1;
		for (int i = texto.indexOf(". "); i >= 0 && i < LARGO; i = texto.indexOf(". ", i + 1)) {
			fin = i + 1;
		}
		return fin > 0 ? texto.substring(0, fin) : texto.substring(0, texto.lastIndexOf(' ', LARGO - 1)) + "…";
	}

	/** Justo los bytes del campo. Lo que sobra se rellena con un código que no se ve ni ocupa sitio, y uno o dos espacios. */
	private static String campo(Campo c, String texto, boolean detras) {
		return campo(c.mide, texto, detras);
	}

	static String campo(int cuanto, String texto, boolean detras) {
		int mide = bytes(texto);
		if (mide > cuanto) {
			StringBuilder s = new StringBuilder();
			for (int i = 0, n = 3; i < texto.length(); i += Character.charCount(texto.codePointAt(i))) {
				String letra = Character.toString(texto.codePointAt(i));
				if ((n += bytes(letra)) > cuanto) {
					break;
				}
				s.append(letra);
			}
			texto = s.toString().replaceFirst("§$", "") + "…";
			mide = bytes(texto);
		}
		String relleno = "§r".repeat((cuanto - mide) / 3) + " ".repeat((cuanto - mide) % 3);
		return detras ? relleno + texto : texto + relleno;
	}

	private static int bytes(String t) {
		return t.getBytes(StandardCharsets.UTF_8).length;
	}

	// --- Lo que se elige del chat -----------------------------------------------------------------------

	/** Un mensaje que en Java lleva botones: allí no se pueden tocar, así que se eligen con el gesto. */
	public static void delChat(ServerPlayer j, Component texto, List<Boton> botones) {
		CalvosCraft.servidor().execute(() -> {
			List<Mensaje> l = SUYOS.computeIfAbsent(j.getUUID(), k -> new Suyo()).mensajes;
			l.removeIf(m -> m.botones.equals(botones));
			l.addFirst(new Mensaje(texto, botones, ahora() + DEL_CHAT));
			if (l.size() > MENSAJES) {
				l.removeLast();
			}
		});
	}

	/** Para reconocer el mensaje en la lista: sin lo que lleva delante, y hasta donde cabe en una línea. */
	private static String principio(ServerPlayer j, Component texto) {
		String t = Formularios.sinColor(Formularios.texto(j, texto)).replaceFirst("^[\uE000-\uF8FF\\s\u00A0]+|^CC » ", "").strip();
		return t.length() <= RENGLON ? t : t.substring(0, t.lastIndexOf(' ', RENGLON) > 0 ? t.lastIndexOf(' ', RENGLON) : RENGLON) + "…";
	}

	private static void abrir(ServerPlayer j, Mensaje m) {
		List<Formularios.Boton> l = new ArrayList<>();
		for (Boton b : m.botones) {
			l.add(new Formularios.Boton("§f" + b.texto, null, () -> {
				Suyo s = SUYOS.get(j.getUUID());
				if (s != null) {
					s.mensajes.remove(m);
				}
				ordenar(j, b.orden);
			}));
		}
		l.add(perfil(j));
		Formularios.lista(j, Component.literal("Mensaje del chat"), Formularios.texto(j, m.texto), l, () -> true, () -> {
		});
	}

	/** Como si lo hubiera escrito: con los mismos permisos y las mismas respuestas. */
	static void ordenar(ServerPlayer j, String orden) {
		j.connection.handleChatCommand(new ServerboundChatCommandPacket(orden.replaceFirst("^/", "")));
	}

	// --- El gesto ---------------------------------------------------------------------------------------

	static Formularios.Boton perfil(ServerPlayer j) {
		return new Formularios.Boton("§fMi perfil", figura("perfil"), () -> ordenar(j, "perfil"));
	}

	/** Se ha agachado y ha abierto el inventario. Llega por el hilo de Geyser. @param inventario lo que habría pasado sin esto */
	public static void gesto(UUID id, Runnable inventario) {
		CalvosCraft.servidor().execute(() -> {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			if (j == null || !abrir(j)) {
				inventario.run();
			}
		});
	}

	/** @return false si le toca el inventario de siempre: lo acaba de pedir otra vez, está luchando o no puede abrir menús */
	private static boolean abrir(ServerPlayer j) {
		if (!puede(j) || !j.isAlive() || Formularios.ocupado(j) || Combate.enCombate(j)) {
			return false;
		}
		Suyo s = SUYOS.computeIfAbsent(j.getUUID(), k -> new Suyo());
		int ahora = ahora();
		if (s.gesto != 0 && ahora - s.gesto <= OTRA_VEZ) {
			s.gesto = 0;
			return false;
		}
		s.gesto = ahora;
		List<Puesta> pendientes = new ArrayList<>(s.cartas.values().stream().filter(p -> p.carta.abre != null && ahora < p.hasta).toList().reversed());
		List<Mensaje> mensajes = s.mensajes.stream().filter(m -> ahora < m.hasta).toList();
		if (pendientes.size() + mensajes.size() > 1) {
			lista(j, pendientes, mensajes);
		} else if (!pendientes.isEmpty()) {
			pendientes.getFirst().carta.abre.accept(j);
		} else if (!mensajes.isEmpty()) {
			abrir(j, mensajes.getFirst());
		} else if (Juegos.juega(j)) {
			MenuJuegos.abrir(j);
		} else {
			ordenar(j, "perfil");
		}
		return true;
	}

	private static void lista(ServerPlayer j, List<Puesta> pendientes, List<Mensaje> mensajes) {
		List<Formularios.Boton> l = new ArrayList<>();
		for (Puesta p : pendientes) {
			Carta c = p.carta;
			l.add(new Formularios.Boton("§f" + Formularios.sinColor(Formularios.texto(j, Texto.de(c.titulo))) + "\n§r" + Formularios.sinColor(Formularios.texto(j, Texto.de(c.apartado))), c.imagen, () -> c.abre.accept(j)));
		}
		for (Mensaje m : mensajes) {
			l.add(new Formularios.Boton("§f" + String.join(", ", m.botones.stream().map(Boton::texto).toList()) + "\n§r" + principio(j, m.texto), figura("campana"), () -> abrir(j, m)));
		}
		l.add(perfil(j));
		Formularios.lista(j, Component.literal("Pendiente"), "§fElige qué quieres contestar.", l, () -> true, () -> {
		});
	}
}
