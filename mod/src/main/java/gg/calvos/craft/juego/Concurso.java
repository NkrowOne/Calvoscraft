package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Laureada;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.red.PeticionPayload;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;

/**
 * El concurso de construcción. El lunes sale un tema, durante la semana se construye y se presenta la parcela, y el domingo se visitan las obras y se vota.
 * La que gana lleva el cartel de «Obra de la semana» sobre su entrada hasta que gana otra (ver Laureada).
 */
public final class Concurso {
	/** Por puesto. Los que empatan se los reparten (ver {@link #reparto}). */
	static final int[] PREMIOS = {1000, 700, 500};
	/** Para quien presenta su obra y no llega al podio, y para quien vota. */
	static final int PARTICIPAR = 300, VOTAR = 100;
	/** Para quien ayuda a construir una obra presentada, con al menos {@link #OBRA} bloques: una vez por semana y solo si no presenta la suya. */
	static final int AYUDAR = 100;
	/** Los bloques nuevos que tiene que llevar esa semana una parcela para poder presentarla. */
	private static final int OBRA = 100;
	private static final String MOTIVO = "Concurso de construcción";
	private static final int MINIMO = 2;
	private static final LocalTime HORA = LocalTime.of(20, 0);
	static final int DURA = 90;
	/** Para probarlo sin esperar al domingo: minutos que faltan para votar desde que arranca el servidor. La votación dura entonces cinco. */
	private static final int PRUEBA = Integer.getInteger("calvoscraft.concurso", -1);
	private static final LocalDateTime ARRANQUE = LocalDateTime.now(Economia.ZONA);
	/** Hasta dónde se cuenta como estar visitando una obra, desde su entrada. */
	private static final int CERCA = 14;
	private static final int CADA = 10 * 20;
	/** Los avisos con tarjeta: su nombre y lo que duran a la vista. */
	static final String TARJETA = "concurso";
	private static final int A_LA_VISTA = 30 * 20;
	/** Horas antes de votar a las que se recuerda que falta presentar la obra, y minutos antes de cerrar a los que falta el voto. */
	private static final int RECUERDO = 8, ULTIMOS = PRUEBA < 0 ? 15 : 2;
	/** Lo que ya se le ha dicho esta semana a cada uno; el último, que ha preferido no saber más. */
	private static final int DICHO_PRESENTA = 1, DICHO_VOTA = 2, DICHO_ULTIMOS = 4, CALLADO = 8, INTERESA = 16;
	/** Uno por semana, en este orden. */
	private static final List<String> TEMAS = List.of(
		"Un faro", "Una cafetería", "Un barco", "Una casa en un árbol", "Un jardín con estanque", "Un castillo", "Una estación de tren", "Una cabaña en la nieve",
		"Un molino", "Una biblioteca", "Un puente", "Un invernadero", "Un restaurante", "Una nave espacial", "Un parque de atracciones", "Una casa moderna"
	);

	enum Fase {
		CONSTRUIR, VOTAR, CERRADO
	}

	/** Cómo quedó una obra. */
	static final class Puesto {
		UUID quien;
		int parcela;
		int votos;
		int puesto;
	}

	/** Se guarda con lo demás, en datos.json. */
	static final class Estado {
		/** El lunes de la semana del concurso. */
		long semana;
		/** La parcela que presenta cada uno, por orden de llegada. */
		Map<UUID, Integer> obras = new LinkedHashMap<>();
		/** A quién ha votado cada uno. */
		Map<UUID, UUID> votos = new HashMap<>();
		/** Los avisos que ha recibido cada uno: DICHO_PRESENTA y siguientes. */
		Map<UUID, Integer> avisos = new HashMap<>();
		/** Los bloques que se han puesto en cada parcela, hasta {@link #OBRA}, y desde qué semana se cuentan. */
		Map<Integer, Integer> bloques = new HashMap<>();
		long contados;
		/** Quiénes han puesto bloques en cada parcela esa semana, y cuántos en sitios distintos, hasta {@link #OBRA}. */
		Map<Integer, Map<UUID, Integer>> manos = new HashMap<>();
		boolean abierto;
		boolean cerrado;
		/** El resultado del último concurso y su tema. */
		List<Puesto> ultimo = new ArrayList<>();
		String temaUltimo;
	}

	private Concurso() {
	}

	private static Estado estado() {
		return Parcelas.concurso();
	}

	private static LocalDateTime ahora() {
		return LocalDateTime.now(Economia.ZONA);
	}

	static LocalDateTime abre() {
		return PRUEBA < 0 ? LocalDate.ofEpochDay(estado().semana).plusDays(6).atTime(HORA) : ARRANQUE.plusMinutes(PRUEBA);
	}

	private static LocalDateTime cierra() {
		return abre().plusMinutes(PRUEBA < 0 ? DURA : 5);
	}

	/** La hora a la que se empieza a votar y a la que se termina. */
	static String desde() {
		return Asalto.RELOJ.format(abre());
	}

	static String hasta() {
		return Asalto.RELOJ.format(cierra());
	}

	/** Si hay obras suficientes para que esta semana se vote. */
	static boolean seVotara() {
		return fase() == Fase.CONSTRUIR && obras().size() >= MINIMO;
	}

	static Fase fase() {
		Estado e = estado();
		return e.cerrado ? Fase.CERRADO : e.abierto ? Fase.VOTAR : Fase.CONSTRUIR;
	}

	/** «Un faro», entre comillas. */
	static String tema() {
		return "«" + TEMAS.get((int) Math.floorMod(estado().semana / 7, TEMAS.size())) + "»";
	}

	/** Las obras presentadas que siguen siendo de quien las presentó. */
	static Map<UUID, Plano.Parcela> obras() {
		Map<UUID, Plano.Parcela> l = new LinkedHashMap<>();
		estado().obras.forEach((id, n) -> {
			if (esDe(n, id)) {
				parcela(n, p -> l.put(id, p));
			}
		});
		return l;
	}

	private static boolean esDe(int parcela, UUID id) {
		Parcelas.Titulo t = Parcelas.titulo(parcela);
		return t != null && t.dueno.equals(id);
	}

	private static void parcela(int n, java.util.function.Consumer<Plano.Parcela> hacer) {
		Plano.PARCELAS.stream().filter(p -> p.id() == n).findFirst().ifPresent(hacer);
	}

	/** De quién es la obra que ocupa esa parcela, o null si no se ha presentado. */
	static UUID autor(Plano.Parcela p) {
		return obras().entrySet().stream().filter(e -> e.getValue() == p).map(Map.Entry::getKey).findFirst().orElse(null);
	}

	static Plano.Parcela presentada(UUID id) {
		return obras().get(id);
	}

	static UUID voto(UUID id) {
		return estado().votos.get(id);
	}

	static List<Puesto> ultimo() {
		return estado().ultimo;
	}

	/** Con qué tema se ganó el último. */
	static String temaUltimo() {
		return estado().temaUltimo;
	}

	/** Las que llevan ahora el cartel. */
	public static List<Integer> laureadas() {
		return estado().ultimo.stream().filter(x -> x.puesto == 1 && esDe(x.parcela, x.quien)).map(x -> x.parcela).toList();
	}

	/** La obra junto a la que está, o null. */
	static Plano.Parcela visitando(ServerPlayer j) {
		if (j.level().dimension() != Level.OVERWORLD) {
			return null;
		}
		for (Plano.Parcela p : obras().values()) {
			if (junto(j, p)) {
				return p;
			}
		}
		return null;
	}

	/** Si está en ella o la ve desde la entrada. */
	static boolean junto(ServerPlayer j, Plano.Parcela p) {
		return j.level().dimension() == Level.OVERWORLD && (Plano.parcelaEn(j.getBlockX(), j.getBlockZ()) == p || j.blockPosition().closerThan(p.entrada(), CERCA));
	}

	/** Las obras en un orden distinto para cada uno, para que ninguna salga siempre la primera. */
	static List<Map.Entry<UUID, Plano.Parcela>> recorrido(UUID quien) {
		List<Map.Entry<UUID, Plano.Parcela>> l = new ArrayList<>(obras().entrySet());
		l.sort(java.util.Comparator.comparingInt(e -> (e.getKey().hashCode() ^ quien.hashCode() ^ (int) estado().semana) * 0x9E3779B9));
		return l;
	}

	/** La que se visita después de esa, sin pasar por la propia. */
	private static Plano.Parcela siguiente(UUID quien, Plano.Parcela p) {
		List<Plano.Parcela> l = recorrido(quien).stream().filter(e -> !e.getKey().equals(quien) || e.getValue() == p).map(Map.Entry::getValue).toList();
		return l.size() < 2 ? null : l.get((l.indexOf(p) + 1) % l.size());
	}

	// --- Lo que hacen los jugadores ---------------------------------------------------------------------------

	/** Alguien ha puesto un bloque en esa parcela. @param quien null si no ha sido un jugador; @param nuevo si hoy no había puesto otro en el mismo sitio */
	static void puesto(Plano.Parcela p, UUID quien, boolean nuevo) {
		// Se guarda con el siguiente cambio de cualquiera: no merece escribir el archivo por cada bloque.
		if (fase() == Fase.CONSTRUIR && estado().bloques.getOrDefault(p.id(), 0) < OBRA && estado().bloques.merge(p.id(), 1, Integer::sum) == OBRA) {
			Parcelas.guardar();
		}
		// Mientras se vota también se apunta: quien da los últimos retoques tampoco puede votarla.
		if (quien != null && fase() != Fase.CERRADO) {
			Map<UUID, Integer> manos = estado().manos.computeIfAbsent(p.id(), k -> new HashMap<>());
			Integer antes = manos.get(quien);
			int n = Math.min(OBRA, (antes == null ? 0 : antes) + (nuevo ? 1 : 0));
			manos.put(quien, n);
			if (antes == null || antes < OBRA && n == OBRA) {
				Parcelas.guardar();
			}
		}
	}

	/** Si esa obra es suya o ha puesto bloques en ella esta semana. */
	static boolean construye(Plano.Parcela p, UUID id) {
		return esDe(p.id(), id) || estado().manos.getOrDefault(p.id(), Map.of()).containsKey(id);
	}

	/** Se va a vaciar: lo construido esta semana ya no cuenta. */
	static void vaciar(Plano.Parcela p) {
		if (estado().bloques.remove(p.id()) != null | estado().manos.remove(p.id()) != null) {
			Parcelas.guardar();
		}
	}

	/** Quienes cobran por ayudar y en qué obra lo han hecho. @param obras las primeras, si alguien ha ayudado en varias */
	private static Map<UUID, UUID> ayudantes(List<UUID> obras) {
		Map<UUID, UUID> l = new LinkedHashMap<>();
		for (UUID autor : obras) {
			estado().manos.getOrDefault(estado().obras.get(autor), Map.of()).forEach((id, n) -> {
				if (n >= OBRA && !obras.contains(id) && Economia.veterano(id)) {
					l.putIfAbsent(id, autor);
				}
			});
		}
		return l;
	}

	/** Si esa parcela no tiene obra nueva que enseñar. La semana en la que se empieza a contar no se le exige a nadie. */
	private static boolean vacia(Plano.Parcela p) {
		return estado().contados == estado().semana && estado().bloques.getOrDefault(p.id(), 0) < OBRA;
	}

	/** Lo que se lee en los anuncios. */
	static String premio() {
		return "de ¤" + PARTICIPAR + " a ¤" + PREMIOS[0];
	}

	static void presentar(ServerPlayer j, Plano.Parcela p) {
		if (fase() != Fase.CONSTRUIR) {
			j.sendSystemMessage(Texto.aviso("&fYa no se pueden presentar obras. El lunes habrá un tema nuevo."));
		} else if (!esDe(p.id(), j.getUUID()) || Parcelas.titulo(p.id()).porVaciar) {
			j.sendSystemMessage(Texto.aviso("&cSolo puedes presentar una parcela tuya."));
		} else if (!Economia.veterano(j)) {
			j.sendSystemMessage(Texto.aviso("&fPodrás presentar tu obra tras " + Economia.HORAS + " horas de juego."));
		} else if (vacia(p)) {
			j.sendSystemMessage(Texto.aviso("&cTodavía has construido poco en la parcela " + p.id() + " esta semana. Avanza con tu obra y preséntala después."));
		} else {
			estado().obras.put(j.getUUID(), p.id());
			Parcelas.guardar();
			Peticiones.quitar(j, TARJETA);
			j.sendSystemMessage(Texto.aviso("&aHas presentado tu parcela " + p.id() + ". &fGanas &e¤" + PARTICIPAR + " &fpor participar, y más si quedas entre los tres primeros. Puedes seguir construyendo. La votación empieza " + dia() + " a las &e" + desde() + "&f."));
			Juegos.sonar(j, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.2F);
		}
	}

	/** «Domingo, 20:00» */
	static String cuando() {
		return (dia().equals("hoy") ? "Hoy, " : "Domingo, ") + desde();
	}

	/** Si hay alguna obra a la que pueda dar su voto. */
	static boolean puedeVotar(ServerPlayer j) {
		return Economia.veterano(j) && obras().values().stream().anyMatch(p -> !construye(p, j.getUUID()));
	}

	private static String dia() {
		return abre().toLocalDate().equals(ahora().toLocalDate()) ? "hoy" : "el domingo";
	}

	static void retirar(ServerPlayer j, boolean seguro) {
		if (!seguro && fase() == Fase.CONSTRUIR && estado().obras.containsKey(j.getUUID())) {
			Administracion.confirmar(j, "¿Seguro que quieres retirar tu obra?", "&fDejarás de participar en el concurso de esta semana. Podrás presentarla otra vez antes del domingo.", "No, seguir participando", "&cSí, retirarla", "/concurso retirar confirmar", "/concurso");
			return;
		}
		if (fase() == Fase.CONSTRUIR && estado().obras.remove(j.getUUID()) != null) {
			Parcelas.guardar();
			j.sendSystemMessage(Texto.aviso("&fHas retirado tu obra del concurso."));
		} else {
			MenuConcurso.abrir(j);
		}
	}

	static void visitar(ServerPlayer j, Plano.Parcela p) {
		UUID autor = autor(p);
		if (autor == null) {
			Comandos.visitar(j, p);
			return;
		}
		Comandos.ir(j, p);
		boolean suya = autor.equals(j.getUUID());
		MutableComponent linea = Texto.aviso(suya ? "&fEsta es tu obra." : "&fObra de &e" + Parcelas.nombre(autor) + "&f. Tema: &6" + tema() + "&f.");
		if (fase() == Fase.VOTAR) {
			if (Bedrock.es(j)) {
				linea.append(Texto.de(construye(p, j.getUUID()) ? "" : " &fPara votarla: &e/concurso"));
			} else {
				Plano.Parcela otra = siguiente(j.getUUID(), p);
				if (!construye(p, j.getUUID())) {
					linea.append(" ").append(Texto.boton("&a[Votar esta obra]", "/concurso votar " + p.id(), "&fSolo puedes votar una. Puedes cambiar tu voto"));
				}
				if (otra != null) {
					linea.append(" ").append(Texto.boton("&e[Ver otra]", "/concurso visitar " + otra.id(), "&fVe a la siguiente obra"));
				}
			}
		}
		j.sendSystemMessage(linea);
	}

	static void votar(ServerPlayer j, Plano.Parcela p) {
		UUID yo = j.getUUID(), autor = autor(p);
		String pega = fase() == Fase.CONSTRUIR ? "&fLa votación empieza " + dia() + " a las &e" + desde() + "&f."
			: fase() == Fase.CERRADO ? "&fLa votación ha terminado."
			: autor == null ? "&cEsa parcela no participa en el concurso."
			: construye(p, yo) ? "&cNo puedes votar una obra en la que has construido esta semana."
			: visitando(j) != p ? "&fVisita la obra antes de votarla."
			: !Economia.veterano(j) ? "&fPodrás votar tras " + Economia.HORAS + " horas de juego."
			: null;
		if (pega != null) {
			j.sendSystemMessage(Texto.aviso(pega));
			return;
		}
		estado().votos.put(yo, autor);
		Parcelas.guardar();
		Peticiones.quitar(j, TARJETA);
		j.sendSystemMessage(Texto.aviso("&aHas votado la obra de " + Parcelas.nombre(autor) + ". &fRecibirás &e¤" + VOTAR + " &fcuando termine la votación. Puedes cambiar tu voto hasta las &e" + hasta() + "&f."));
		Juegos.sonar(j, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7F, 1.2F);
	}

	// --- El paso de los días -----------------------------------------------------------------------------------

	public static void tick(MinecraftServer servidor) {
		int t = servidor.getTickCount();
		if (t % 20 != 0) {
			return;
		}
		Estado e = estado();
		if (e.semana != Economia.semana()) {
			if (e.abierto && !e.cerrado) {
				cerrar(servidor); // El servidor estaba apagado a la hora de terminar.
			}
			e.semana = Economia.semana();
			e.obras.clear();
			e.votos.clear();
			e.avisos.clear();
			e.bloques.clear();
			e.manos.clear();
			e.contados = e.semana;
			e.abierto = false;
			e.cerrado = false;
			Parcelas.guardar();
		}
		if (!e.cerrado && !e.abierto && !ahora().isBefore(abre())) {
			abrir(servidor);
		}
		if (e.abierto && !e.cerrado && !ahora().isBefore(cierra())) {
			cerrar(servidor);
		}
		if (t % CADA == 0) {
			Laureada.revisar(servidor.overworld());
			servidor.getPlayerList().getPlayers().stream().filter(j -> Sesion.iniciada(j) && !Bienvenida.ocupada(j) && !Juegos.juega(j)).forEach(Concurso::avisar);
		}
	}

	/** @return si no se le había dicho todavía */
	private static boolean decir(UUID id, int cual) {
		int sabe = estado().avisos.getOrDefault(id, 0);
		if ((sabe & cual) != 0) {
			return false;
		}
		estado().avisos.put(id, sabe | cual);
		Parcelas.guardar();
		return true;
	}

	private static boolean dicho(UUID id, int cual) {
		return (estado().avisos.getOrDefault(id, 0) & cual) != 0;
	}

	/** Ha contestado que ahora no: esta semana no se le recuerda nada. */
	static void callar(ServerPlayer j) {
		decir(j.getUUID(), CALLADO);
	}

	/** Ha abierto la ventana del concurso esta semana: solo a él se le recuerda lo que le falta. */
	static void interesa(ServerPlayer j) {
		decir(j.getUUID(), INTERESA);
	}

	/**
	 * Lo que toca hacer ahora, una vez cada cosa: el tema, a quien tiene parcela, y votar, a todos.
	 * Los recordatorios, presentar la obra el último día y los últimos minutos para votar, solo a quien le falta y ha mostrado interés.
	 */
	private static void avisar(ServerPlayer j) {
		UUID id = j.getUUID();
		boolean quiere = Notificaciones.quiere(j, Notificaciones.Tipo.EVENTOS), recordar = quiere && dicho(id, INTERESA) && !dicho(id, CALLADO);
		if (fase() == Fase.VOTAR) {
			boolean puede = puedeVotar(j), ultimos = !ahora().isBefore(cierra().minusMinutes(ULTIMOS));
			if (!dicho(id, DICHO_VOTA)) {
				if (ultimos) {
					decir(id, DICHO_ULTIMOS);
				}
				decir(id, DICHO_VOTA);
				boolean tarjeta = decir(
					j, puede ? "Vota tu obra favorita" : "Visita las obras",
					"Hasta las " + hasta() + (puede ? " · Gana ¤" + VOTAR + " por votar" : "") + ". " + (puede ? "Visita las obras del concurso de construcción y vota junto a la que más te guste." : "Son las obras del concurso de construcción. Tema: " + tema() + "."), "Ver las obras", "/concurso",
					"&f&lConcurso de construcción&f: " + (puede ? "visita las obras y vota tu favorita hasta las &e" : "visita las obras hasta las &e") + hasta() + "&f. " + (puede ? "Gana &e¤" + VOTAR + " &fpor votar. " : ""), "Para verlas"
				);
				if (!tarjeta && quiere) {
					Juegos.sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.4F, 1.2F);
				}
			} else if (ultimos && recordar && puede && voto(id) == null && decir(id, DICHO_ULTIMOS)) {
				decir(
					j, "Últimos " + ULTIMOS + " minutos para votar", "Vota antes de las " + hasta() + " y gana ¤" + VOTAR + ". Visita las obras del concurso de construcción y elige tu favorita.", "Ver las obras", "/concurso",
					"&f&lConcurso de construcción&f: todavía no has votado y termina a las &e" + hasta() + "&f. Gana &e¤" + VOTAR + " &fpor votar. ", "Para votar"
				);
			}
		} else if (fase() == Fase.CONSTRUIR && !Bienvenida.reciente(j) && !Parcelas.de(id).isEmpty()) {
			boolean pronto = !ahora().isBefore(abre().minusHours(RECUERDO));
			if (Parcelas.cuenta(id).concurso != estado().semana) {
				Parcelas.cambiar(id, c -> c.concurso = estado().semana);
				if (presentada(id) != null) {
					return;
				}
				if (pronto) {
					decir(id, DICHO_PRESENTA);
				}
				String plazo = (dia().equals("hoy") ? "de hoy" : "del domingo") + " a las ";
				decir(
					j, tema(), "Participa y gana " + premio() + ". Es el tema del concurso de construcción: constrúyelo en tu parcela y preséntala antes " + plazo + desde() + ".", "Participar", "/concurso",
					"&f&lConcurso de construcción&f. Tema de esta semana: &6" + tema() + "&f. Constrúyelo en tu parcela y preséntala antes " + plazo + "&e" + desde() + "&f. Participa y gana &e" + premio() + "&f. ", "Para participar"
				);
			} else if (pronto && recordar && presentada(id) == null && Economia.veterano(j) && decir(id, DICHO_PRESENTA)) {
				decir(
					j, "Presenta tu obra", "Hasta las " + desde() + " · Gana " + premio() + ". Si has construido " + tema() + " en tu parcela, preséntala y todos podrán votarla.", "Presentarla", "/concurso",
					"&f&lConcurso de construcción&f: si has construido &6" + tema() + "&f, presenta tu parcela antes de las &e" + desde() + "&f y gana &e" + premio() + "&f. ", "Para presentarla"
				);
			}
		}
	}

	/**
	 * Con el modpack, una tarjeta pequeña; si no, una línea en el chat.
	 * @param detalle su primera frase es lo que se lee en la tarjeta sin ampliarla
	 * @return si ha salido la tarjeta
	 */
	private static boolean decir(ServerPlayer j, String titulo, String detalle, String acepta, String orden, String chat, String para) {
		if (Peticiones.mostrar(j, new PeticionPayload(TARJETA, "concurso", null, "Concurso de construcción", titulo, detalle, acepta, "Ahora no", A_LA_VISTA, A_LA_VISTA), orden, "")) {
			return true;
		}
		MutableComponent linea = Texto.destacado("evento", chat);
		j.sendSystemMessage(Bedrock.es(j) ? linea.append(Texto.de(para + ": &e/concurso")) : linea.append(Texto.boton("&a[" + acepta + "]", orden, "&f" + acepta)));
		return false;
	}

	/** Se lo dice ahora o, si no está, cuando vuelva. */
	private static void contar(MinecraftServer servidor, UUID id, String texto) {
		ServerPlayer j = servidor.getPlayerList().getPlayer(id);
		if (j != null) {
			j.sendSystemMessage(Texto.aviso(texto));
		} else {
			Parcelas.cambiar(id, c -> c.avisos.add(texto));
			Buzon.dejar(id, "concurso", "Concurso de construcción", texto, "/concurso");
		}
	}

	private static void abrir(MinecraftServer servidor) {
		Estado e = estado();
		Map<UUID, Plano.Parcela> obras = obras();
		if (obras.size() < MINIMO) {
			e.cerrado = true;
			obras.keySet().forEach(id -> contar(servidor, id, "&fEsta semana no hay votación en el concurso de construcción: hacen falta al menos &e" + MINIMO + " obras&f. Por participar, &e+¤" + PARTICIPAR));
			Parcelas.repartir(obras.keySet().stream().collect(Collectors.toMap(id -> id, id -> PARTICIPAR)), MOTIVO);
			pagarAyuda(servidor, List.copyOf(obras.keySet()), List.of());
		} else {
			e.abierto = true;
			servidor.getPlayerList().getPlayers().forEach(j -> Peticiones.quitar(j, TARJETA));
			Discord.ivy("🏗️ Concurso de construcción: ya se puede votar en el servidor, hasta las " + hasta() + ". Quien vota gana " + VOTAR + " monedas. Tema: " + tema());
			CalvosCraft.LOG.info("Concurso de construcción: empieza la votación con {} obras", obras.size());
		}
		Parcelas.guardar();
	}

	/** Lo que cobra cada uno de los que empatan en un puesto: lo de todos los que ocupan, a partes iguales. */
	private static int reparto(int puesto, int empatan) {
		return IntStream.range(puesto - 1, puesto - 1 + empatan).map(i -> i < PREMIOS.length ? PREMIOS[i] : PARTICIPAR).sum() / empatan;
	}

	private static void cerrar(MinecraftServer servidor) {
		Estado e = estado();
		e.cerrado = true;
		Map<UUID, Plano.Parcela> obras = obras();
		Map<UUID, Integer> votos = new HashMap<>();
		e.votos.values().stream().filter(obras::containsKey).forEach(id -> votos.merge(id, 1, Integer::sum));
		List<Puesto> l = new ArrayList<>();
		obras.forEach((id, p) -> {
			int n = votos.getOrDefault(id, 0);
			if (n > 0) {
				Puesto x = new Puesto();
				x.quien = id;
				x.parcela = p.id();
				x.votos = n;
				x.puesto = 1 + (int) votos.values().stream().filter(v -> v > n).count();
				l.add(x);
			}
		});
		l.sort(java.util.Comparator.comparingInt(x -> x.puesto));
		if (!l.isEmpty()) { // Sin votos no gana nadie: el cartel se queda donde estaba.
			e.ultimo = l;
			e.temaUltimo = tema();
		}
		Map<UUID, Integer> cobran = new HashMap<>();
		obras.keySet().forEach(id -> cobran.put(id, PARTICIPAR));
		l.forEach(x -> cobran.put(x.quien, reparto(x.puesto, (int) l.stream().filter(y -> y.puesto == x.puesto).count())));
		Parcelas.repartir(cobran, MOTIVO);
		Parcelas.repartir(e.votos.keySet().stream().collect(Collectors.toMap(id -> id, id -> VOTAR)), MOTIVO);
		List<Puesto> ganan = l.stream().filter(x -> x.puesto == 1).toList();
		// Primero las mejores: quien ha ayudado en varias cobra una vez, por la que ha quedado más arriba.
		Set<UUID> ayudan = pagarAyuda(servidor, Stream.concat(l.stream().map(x -> x.quien), obras.keySet().stream()).distinct().toList(), ganan.stream().map(x -> x.quien).toList());
		e.votos.keySet().stream().filter(id -> !ayudan.contains(id)).forEach(id -> contar(servidor, id, "&fGracias por votar en el concurso de construcción. &e+¤" + VOTAR));
		if (!ganan.isEmpty()) {
			int gana = cobran.get(ganan.getFirst().quien);
			String quienes = juntar(ganan.stream().map(x -> Parcelas.nombre(x.quien)).toList());
			for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
				Peticiones.quitar(j, TARJETA);
				if (Sesion.iniciada(j) && ganan.stream().noneMatch(x -> x.quien.equals(j.getUUID()))) { // Quien gana ya lo lee en grande.
					decir(
						j, (ganan.size() > 1 ? "Ganan " : "Gana ") + quienes, "Obra de la semana: " + tema() + ". Ha ganado el concurso de construcción y ¤" + gana + ". Visítala en la parcela " + ganan.getFirst().parcela + ".", "Visitar la obra",
						"/concurso visitar " + ganan.getFirst().parcela, "&f&l" + quienes + (ganan.size() > 1 ? " &fganan" : " &fgana") + " el concurso de construcción con el tema &6" + tema() + "&f: &e¤" + gana + (ganan.size() > 1 ? " &fpara cada uno" : "") + "&f. ", "Para ver su obra"
					);
				}
			}
			Discord.ivy("🏆 **" + quienes + "** " + (ganan.size() > 1 ? "ganan" : "gana") + " el concurso de construcción. Tema: " + tema());
		}
		for (Puesto x : l) {
			contar(servidor, x.quien, "&6" + x.puesto + ".º puesto &fen el concurso de construcción, con &e" + votos(x.votos) + "&f. &e+¤" + cobran.get(x.quien)
				+ (x.puesto == 1 ? "&f. Tu parcela lleva el cartel de &6Obra de la semana&f." : "&f."));
			ServerPlayer j = servidor.getPlayerList().getPlayer(x.quien);
			if (j != null && x.puesto == 1 && !Juegos.juega(j)) {
				Juegos.titulo(j, "&6&l¡Has ganado!", "&fTu parcela es la obra de la semana", 5, 70, 15);
				Juegos.sonar(j, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1);
			}
		}
		obras.keySet().stream().filter(id -> !votos.containsKey(id)).forEach(id -> contar(servidor, id, "&fEl concurso de construcción ha terminado. Por participar, &e+¤" + PARTICIPAR + "&f. El lunes habrá un tema nuevo."));
		CalvosCraft.LOG.info("Concurso de construcción: {} obras y {} votos; ganan {}", obras.size(), e.votos.size(), ganan.stream().map(x -> x.parcela).toList());
		Laureada.revisar(servidor.overworld());
	}

	/** Paga a quienes han ayudado en esas obras y se lo dice, con lo del voto en la misma línea si también han votado. */
	private static Set<UUID> pagarAyuda(MinecraftServer servidor, List<UUID> obras, List<UUID> ganan) {
		Map<UUID, UUID> ayudan = ayudantes(obras);
		Parcelas.repartir(ayudan.keySet().stream().collect(Collectors.toMap(id -> id, id -> AYUDAR)), MOTIVO);
		ayudan.forEach((id, autor) -> {
			boolean voto = estado().votos.containsKey(id);
			contar(servidor, id, (ganan.contains(autor) ? "&6¡Ha ganado la obra de " + Parcelas.nombre(autor) + "! &fGracias por ayudar" : "&fGracias por ayudar en la obra de &e" + Parcelas.nombre(autor) + "&f")
				+ (voto ? " y por votar" : "") + " en el concurso de construcción. &e+¤" + (voto ? AYUDAR + VOTAR : AYUDAR));
		});
		return ayudan.keySet();
	}

	static String votos(int n) {
		return n + (n == 1 ? " voto" : " votos");
	}

	/** «Ana, Luis y Eva» */
	private static String juntar(List<String> l) {
		return l.size() < 2 ? String.join("", l) : String.join(", ", l.subList(0, l.size() - 1)) + " y " + l.getLast();
	}

	// --- Órdenes -------------------------------------------------------------------------------------------------

	private static RequiredArgumentBuilder<CommandSourceStack, Integer> numero(BiConsumer<ServerPlayer, Plano.Parcela> hacer) {
		return Commands.argument("numero", IntegerArgumentType.integer(1)).executes(c -> Comandos.con(c, (j, x) -> cual(x, p -> hacer.accept(j, p), j)));
	}

	private static void cual(CommandContext<CommandSourceStack> c, java.util.function.Consumer<Plano.Parcela> hacer, ServerPlayer j) {
		int n = IntegerArgumentType.getInteger(c, "numero");
		if (Plano.PARCELAS.stream().noneMatch(p -> p.id() == n)) {
			j.sendSystemMessage(Texto.aviso("&cNo existe la parcela " + n + ". ").append(Texto.boton("&e[Ver el concurso]", "/concurso", "&7Las obras que participan")));
		} else {
			parcela(n, hacer);
		}
	}

	static void comandos(CommandDispatcher<CommandSourceStack> d) {
		d.register(
			literal("concurso")
				.executes(c -> Comandos.con(c, (j, x) -> MenuConcurso.abrir(j)))
				.then(literal("ultimo").executes(c -> Comandos.con(c, (j, x) -> MenuConcurso.ultimo(j))))
				.then(literal("presentar").then(numero(Concurso::presentar)))
				.then(literal("retirar").executes(c -> Comandos.con(c, (j, x) -> retirar(j, false))).then(literal("confirmar").executes(c -> Comandos.con(c, (j, x) -> retirar(j, true)))))
				.then(literal("visitar").then(Commands.argument("numero", IntegerArgumentType.integer(1)).executes(c -> Comandos.desdeCasa(c, (j, x) -> cual(x, p -> visitar(j, p), j)))))
				.then(literal("votar").then(numero(Concurso::votar)))
				.then(literal("descartar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).then(numero(Concurso::descartar)))
		);
	}

	/** Si estaba presentada, deja de participar: ya no hay obra que votar. */
	static void restaurada(Plano.Parcela p) {
		UUID autor = autor(p);
		if (autor != null) {
			estado().obras.remove(autor);
			estado().votos.values().removeIf(autor::equals);
			Parcelas.guardar();
		}
	}

	/** Un administrador saca del concurso una obra que no debe estar. */
	private static void descartar(ServerPlayer j, Plano.Parcela p) {
		UUID autor = autor(p);
		if (autor == null) {
			j.sendSystemMessage(Texto.aviso("&cEsa parcela no participa en el concurso. ").append(Texto.boton("&e[Ver el concurso]", "/concurso", "&7Las obras que participan")));
			return;
		}
		estado().obras.remove(autor);
		estado().votos.values().removeIf(autor::equals);
		Parcelas.guardar();
		contar(CalvosCraft.servidor(), autor, "&fUn administrador ha retirado tu obra del concurso de construcción.");
		j.sendSystemMessage(Texto.aviso("&aLa obra de " + Parcelas.nombre(autor) + " ya no participa en el concurso."));
	}
}
