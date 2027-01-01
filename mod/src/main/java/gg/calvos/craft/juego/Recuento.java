package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Administracion.libres;
import static gg.calvos.craft.juego.Administracion.orden;
import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.cifras;
import static gg.calvos.craft.juego.Ventanas.texto;

import com.google.gson.Gson;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Guardado;
import gg.calvos.craft.Marca;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.juego.Ventanas.Cifra;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Si la gente vuelve: {@code /admin recuento}. En world/calvoscraft/recuento.json se guarda, de cada cuenta, solo su identificador, qué días ha entrado y
 * con qué juega. El día de su primera entrada ya lo tiene {@link Parcelas.Cuenta#alta}, y los sellos de su pasaporte, {@link Parcelas.Cuenta#sellos}.
 */
public final class Recuento {
	/**
	 * Al día siguiente (D1): entró el día después del primero. A la semana (D7): entró algún día entre 7 y 13 días después del primero, los dos
	 * incluidos. Son días de calendario en Madrid. Solo se cuenta a quien ya ha tenido ese plazo entero: quien llegó ayer aún puede volver hoy.
	 */
	private static final int D1 = 1, D7 = 7, D7_HASTA = 13;
	/** Los días que se recuerdan de cada cuenta: los que caben en un número. */
	private static final int DIAS = Long.SIZE;
	private static final int SEMANA = 7, MES = 30;
	/** Las que salen en las tablas, con la de hoy. Tienen que caber en {@link #DIAS}. */
	private static final int SEMANAS = 8;
	/** Las horas de cada franja. */
	private static final int FRANJA = 3;
	private static final int MINUTO = 1200;
	private static final String FIGURA = "amigos";
	private static final Locale ESPANOL = Locale.of("es", "ES");
	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM", ESPANOL), CORTA = DateTimeFormatter.ofPattern("d MMM", ESPANOL), DIA = DateTimeFormatter.ofPattern("EEEE d", ESPANOL);
	private static final Gson GSON = new Gson();

	private enum Juego {
		MODPACK, SIN_MODPACK, BEDROCK;

		static Juego de(ServerPlayer j) {
			return switch (Modpack.de(j)) {
				case AL_DIA, VIEJO -> MODPACK;
				case NO -> SIN_MODPACK;
				case NO_PUEDE -> BEDROCK;
			};
		}
	}

	private static final class Ficha {
		/** El último día que entró. En {@link #dias} hay un bit por día, y el primero es ese; los demás van hacia atrás. */
		long ultimo;
		long dias;
		/** Con qué jugó la última vez. */
		Juego juego;

		boolean entro(long dia) {
			long hace = this.ultimo - dia;
			return hace >= 0 && hace < DIAS && (this.dias >>> hace & 1) == 1;
		}

		boolean entro(long desde, long hasta) {
			return LongStream.rangeClosed(desde, hasta).anyMatch(this::entro);
		}

		void marcar(long dia) {
			long pasan = dia - this.ultimo;
			if (pasan > 0) {
				this.dias = pasan < DIAS ? this.dias << pasan : 0;
				this.ultimo = dia;
			}
			if (this.ultimo - dia < DIAS) {
				this.dias |= 1L << this.ultimo - dia;
			}
		}

		void sumar(Ficha otra) {
			if (otra.ultimo >= this.ultimo) {
				this.juego = otra.juego;
			}
			LongStream.range(0, DIAS).map(hace -> otra.ultimo - hace).filter(otra::entro).forEach(this::marcar);
		}
	}

	private static final class Datos {
		/** El día en que empezó el recuento: de antes no se sabe quién volvió. */
		long desde;
		Map<UUID, Ficha> jugadores = new HashMap<>();
		/** De cada día, cuántos ha habido conectados a la vez, como mucho, en cada franja. */
		TreeMap<Long, int[]> conectados = new TreeMap<>();
	}

	/** Alguien que juega, con una cuenta o con dos unidas. */
	private static final class Persona {
		/** El día de su primera entrada, o 0 si no se sabe. */
		long primero;
		final Ficha ficha = new Ficha();
	}

	/** Quienes entraron por primera vez la misma semana. Los «de» son cuántos han tenido ya el plazo entero para volver. */
	private static final class Grupo {
		int nuevos, conParcela, dia, deDia, semana, deSemana;
		/** Cuántos tienen cada sello del pasaporte y, al final, cuántos los tienen todos. */
		final int[] sellos = new int[Recorrido.TODOS + 1];

		void sumar(Grupo otro) {
			this.nuevos += otro.nuevos;
			Arrays.setAll(this.sellos, i -> this.sellos[i] + otro.sellos[i]);
		}
	}

	private static Datos datos = new Datos();
	private static Path archivo;
	/** Los que ya están apuntados desde que entraron: seguir conectado pasada la medianoche no es volver a entrar. */
	private static final Set<UUID> DENTRO = new HashSet<>();

	private Recuento() {
	}

	/** Antes que lo demás que se hace cuando alguien sale: aún hay que saber si había iniciado sesión. */
	public static void registrar() {
		ServerPlayerEvents.LEAVE.register(j -> {
			// Quien se va antes de que pase un minuto también ha entrado.
			if (!DENTRO.remove(j.getUUID()) && (Bienvenida.reciente(j) || !Bienvenida.ocupada(j))) {
				apuntar(j, true);
			}
		});
	}

	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/recuento.json");
		datos = new Datos();
		if (Files.exists(archivo)) {
			// Son solo cuentas: si el archivo está mal, se empieza de cero.
			try (Reader r = Files.newBufferedReader(archivo)) {
				Datos leidos = GSON.fromJson(r, Datos.class);
				if (leidos != null && leidos.jugadores != null && leidos.conectados != null) {
					datos = leidos;
				}
			} catch (IOException | RuntimeException e) {
				CalvosCraft.LOG.warn("No se puede leer el recuento de jugadores; se empieza de cero", e);
			}
		}
		long hoy = Economia.hoy();
		if (datos.desde == 0) {
			datos.desde = hoy;
			guardar();
		}
		// Lo que ya no sale en ninguna ventana.
		datos.jugadores.values().removeIf(f -> f.ultimo <= hoy - DIAS);
		datos.conectados.headMap(hoy - DIAS, true).clear();
	}

	private static void guardar() {
		Guardado.apuntar(archivo, () -> GSON.toJson(datos));
	}

	/** Una vez por minuto. Casi nunca cambia nada, y entonces no se escribe. */
	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % MINUTO != 0) {
			return;
		}
		int hay = 0;
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j)) {
				hay++;
				apuntar(j, DENTRO.add(j.getUUID()));
			}
		}
		if (hay == 0) {
			return;
		}
		int[] hoy = datos.conectados.computeIfAbsent(Economia.hoy(), k -> new int[24 / FRANJA]);
		int franja = LocalTime.now(Economia.ZONA).getHour() / FRANJA;
		if (hay > hoy[franja]) {
			hoy[franja] = hay;
			guardar();
		}
	}

	/** @param entra si acaba de entrar. Con qué juega se mira siempre: al entrar, el modpack puede no haberse anunciado aún */
	private static void apuntar(ServerPlayer j, boolean entra) {
		Ficha f = datos.jugadores.computeIfAbsent(j.getUUID(), k -> new Ficha());
		Juego juego = Juego.de(j);
		boolean nuevo = entra && !f.entro(Economia.hoy());
		if (nuevo) {
			f.marcar(Economia.hoy());
		}
		if (nuevo || juego != f.juego) {
			f.juego = juego;
			guardar();
		}
	}

	// ---- Las cuentas ----

	private static long dia(long momento) {
		return LocalDate.ofInstant(Instant.ofEpochMilli(momento), Economia.ZONA).toEpochDay();
	}

	/** Cada persona una sola vez: lo de una cuenta de Bedrock unida se suma a la de Java con la que juega. */
	private static Map<UUID, Persona> personas() {
		Map<UUID, Persona> todas = new HashMap<>();
		for (UUID id : Parcelas.cuentas()) {
			long alta = Parcelas.cuenta(id).alta;
			if (alta > 0) {
				Persona p = todas.computeIfAbsent(Cuentas.titular(id), k -> new Persona());
				p.primero = p.primero == 0 ? dia(alta) : Math.min(p.primero, dia(alta));
			}
		}
		datos.jugadores.forEach((id, f) -> todas.computeIfAbsent(Cuentas.titular(id), k -> new Persona()).ficha.sumar(f));
		return todas;
	}

	/** Quiénes han entrado en los últimos días, con el de hoy. */
	private static List<Persona> recientes(Collection<Persona> todos, int dias) {
		long hoy = Economia.hoy();
		return todos.stream().filter(p -> p.ficha.entro(hoy - dias + 1, hoy)).toList();
	}

	/** Cuántos entran al día. El de hoy no cuenta: aún no ha terminado. */
	private static String media(Collection<Persona> todos, int dias) {
		long hoy = Economia.hoy(), desde = Math.max(datos.desde, hoy - dias);
		if (desde >= hoy) {
			return "Sin datos";
		}
		return Administracion.decimal(LongStream.range(desde, hoy).map(d -> todos.stream().filter(p -> p.ficha.entro(d)).count()).sum() / (double) (hoy - desde));
	}

	/** Lo de cada franja en los últimos siete días. */
	private static Map<Long, int[]> conectados() {
		return datos.conectados.tailMap(Economia.hoy() - SEMANA, false);
	}

	private static int maximo() {
		return conectados().values().stream().flatMapToInt(Arrays::stream).max().orElse(0);
	}

	/** Los nuevos de cada semana, desde esta hacia atrás. Los de antes del recuento no tienen historia, así que no están. */
	private static List<Grupo> grupos() {
		long hoy = Economia.hoy(), lunes = Economia.semana();
		int cuantos = Math.clamp(Math.ceilDiv(lunes - datos.desde, SEMANA) + 1, 1, SEMANAS);
		List<Grupo> l = Stream.generate(Grupo::new).limit(cuantos).toList();
		personas().forEach((id, p) -> {
			long hace = Math.max(0, Math.ceilDiv(lunes - p.primero, SEMANA));
			if (p.primero < datos.desde || hace >= cuantos) {
				return;
			}
			Grupo g = l.get((int) hace);
			g.nuevos++;
			for (Recorrido.Sello s : Recorrido.Sello.values()) {
				g.sellos[s.ordinal()] += Recorrido.tiene(id, s) ? 1 : 0;
			}
			g.sellos[Recorrido.TODOS] += Recorrido.completo(id) ? 1 : 0;
			// También quien la consiguió y la ha dejado.
			if (Recorrido.tiene(id, Recorrido.Sello.PARCELA) || !Parcelas.de(id).isEmpty()) {
				g.conParcela++;
			}
			if (p.primero + D1 < hoy) {
				g.deDia++;
				g.dia += p.ficha.entro(p.primero + D1) ? 1 : 0;
			}
			if (p.primero + D7_HASTA < hoy) {
				g.deSemana++;
				g.semana += p.ficha.entro(p.primero + D7, p.primero + D7_HASTA) ? 1 : 0;
			}
		});
		return l;
	}

	// ---- Las ventanas ----

	private static void ventana(ServerPlayer j, String titulo, List<DialogBody> cuerpo, List<ActionButton> botones, String volver) {
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&l" + titulo), "v=1;figura=" + FIGURA), true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Volver", null, 100, orden(volver)), 2
		);
	}

	/** Donde no se ven los nombres de las columnas, en Bedrock y sin nuestros gráficos, cada dato lleva el suyo delante. */
	private static DialogBody tabla(ServerPlayer j, String columnas, List<List<String>> filas) {
		if (!Formularios.usa(j) && (Modpack.de(j) != Modpack.Estado.NO || VentanaDibujada.usa(j))) {
			return Ventanas.tabla(columnas, filas.stream().map(f -> f.stream().map(Texto::de).toList()).toList());
		}
		String[] nombres = columnas.replaceAll(":\\d+", "").split(",");
		return texto(filas.stream().map(f -> "&e" + f.getFirst() + "\n" + IntStream.range(1, f.size()).filter(i -> !f.get(i).isEmpty())
			.mapToObj(i -> "&7" + nombres[i] + ": &f" + f.get(i)).collect(Collectors.joining("&7 · "))).collect(Collectors.joining("\n\n")));
	}

	private static String fecha(long dia, DateTimeFormatter como) {
		return LocalDate.ofEpochDay(dia).format(como);
	}

	/** «14 al 20 dic» o «30 nov al 6 dic». */
	private static String semana(int hace) {
		LocalDate lunes = LocalDate.ofEpochDay(Economia.semana() - (long) SEMANA * hace), domingo = lunes.plusDays(SEMANA - 1);
		return hace == 0 ? "Esta semana" : (lunes.getMonth() == domingo.getMonth() ? lunes.getDayOfMonth() : lunes.format(CORTA)) + " al " + domingo.format(CORTA);
	}

	private static String porcentaje(int n, int de) {
		return " (" + Math.round(100F * n / de) + " %)";
	}

	private static String vuelven(int n, int de) {
		return de == 0 ? "&7Aún no se sabe" : n + " de " + de + porcentaje(n, de);
	}

	private static DialogBody desde(String frase) {
		return texto("&7El recuento empezó el " + fecha(datos.desde, FECHA) + ". " + frase);
	}

	static void abrir(ServerPlayer j) {
		Collection<Persona> todos = personas().values();
		List<Persona> mes = recientes(todos, MES);
		List<DialogBody> cuerpo = new ArrayList<>(List.of(
			texto("&fPersonas distintas que han entrado."),
			cifras(new Cifra("Hoy", "" + recientes(todos, 1).size()), new Cifra("Últimos 7 días", "" + recientes(todos, SEMANA).size()), new Cifra("Últimos 30 días", "" + mes.size())),
			cifras(new Cifra("Media por día, 7 días", media(todos, SEMANA)), new Cifra("Media por día, 30 días", media(todos, MES)), new Cifra("Máximo a la vez, 7 días", "" + maximo())),
			texto("&7Con qué han jugado en los últimos 30 días:"),
			cifras(con(mes, "Java con modpack", Juego.MODPACK), con(mes, "Java sin modpack", Juego.SIN_MODPACK), con(mes, "Bedrock", Juego.BEDROCK)),
			texto("&7Parcelas que quedan:"),
			cifras(libres(Plano.Tamano.PEQUENA), libres(Plano.Tamano.MEDIANA), libres(Plano.Tamano.GRANDE))
		));
		if (Economia.hoy() - datos.desde < MES) {
			cuerpo.add(desde("De antes no hay datos."));
		}
		ventana(
			j, "Recuento de jugadores", cuerpo, List.of(
				boton("recovery_compass", "Cuántos vuelven", "&7Los nuevos de cada semana", 150, orden("/admin recuento vuelven")),
				boton("leather_boots", "Primeros pasos", "&7Qué hacen los nuevos", 150, orden("/admin recuento pasos")),
				boton("clock", "A qué horas", "&7Cuándo hay más gente", 150, orden("/admin recuento horas"))
			), "/admin"
		);
	}

	private static Cifra con(List<Persona> l, String que, Juego juego) {
		return new Cifra(que, "" + l.stream().filter(p -> p.ficha.juego == juego).count());
	}

	static void vuelven(ServerPlayer j) {
		List<List<String>> filas = new ArrayList<>();
		for (Grupo g : grupos()) {
			filas.add(g.nuevos == 0 ? List.of(semana(filas.size()), "0", "", "", "") : List.of(
				semana(filas.size()), "" + g.nuevos, g.conParcela + porcentaje(g.conParcela, g.nuevos), vuelven(g.dia, g.deDia), vuelven(g.semana, g.deSemana)
			));
		}
		ventana(
			j, "Cuántos vuelven", List.of(
				texto("&fLos jugadores nuevos de cada semana."),
				tabla(j, "Semana:110,Nuevos:70,Con parcela:110,Al día siguiente:140,A la semana", filas),
				texto("&7A la semana: entre 7 y 13 días después. Solo cuentan quienes ya han tenido ese plazo entero."),
				desde("Quienes ya habían entrado antes no salen aquí.")
			), List.of(), "/admin recuento"
		);
	}

	/** Qué hacen los que llegan: los sellos de su pasaporte. */
	static void pasos(ServerPlayer j) {
		List<Grupo> grupos = grupos();
		Grupo nada = new Grupo(), todos = new Grupo();
		grupos.forEach(todos::sumar);
		List<Grupo> columnas = List.of(grupos.getFirst(), grupos.size() > 1 ? grupos.get(1) : nada, todos);
		List<List<String>> filas = new ArrayList<>();
		filas.add(fila("Jugadores nuevos", columnas, g -> "" + g.nuevos));
		for (Recorrido.Sello s : Recorrido.Sello.values()) {
			filas.add(fila(s.nombre, columnas, g -> sello(g, s.ordinal())));
		}
		filas.add(fila("Los doce sellos", columnas, g -> sello(g, Recorrido.TODOS)));
		ventana(
			j, "Primeros pasos", List.of(
				texto("&fCuántos jugadores nuevos tienen cada sello del pasaporte, según cuándo llegaron."),
				todos.nuevos == 0 ? texto("&7Todavía no ha llegado nadie nuevo.") : tabla(j, "Sello:150,Esta semana:110,La anterior:110,Las últimas ocho", filas),
				desde("Quienes ya habían entrado antes no salen aquí.")
			), List.of(), "/admin recuento"
		);
	}

	private static List<String> fila(String nombre, List<Grupo> columnas, Function<Grupo, String> que) {
		return Stream.concat(Stream.of(nombre), columnas.stream().map(que)).toList();
	}

	private static String sello(Grupo g, int cual) {
		return g.nuevos == 0 ? "" : g.sellos[cual] + porcentaje(g.sellos[cual], g.nuevos);
	}

	static void horas(ServerPlayer j) {
		int mayor = maximo();
		List<List<String>> filas = new ArrayList<>();
		for (int f = 0; f < 24 / FRANJA; f++) {
			int franja = f;
			Map.Entry<Long, int[]> mejor = conectados().entrySet().stream().max(Comparator.comparingInt(e -> e.getValue()[franja])).orElse(null);
			int n = mejor == null ? 0 : mejor.getValue()[f];
			filas.add(List.of("De %02d:00 a %02d:00".formatted(f * FRANJA, (f + 1) * FRANJA), (n > 0 && n == mayor ? "&a" : "") + n, n == 0 ? "" : fecha(mejor.getKey(), DIA)));
		}
		ventana(
			j, "A qué horas hay más gente", List.of(
				texto("&fCuántos ha habido conectados a la vez, como mucho, en los últimos 7 días."), tabla(j, "Hora:200,Máximo:120,Qué día", filas)
			), List.of(), "/admin recuento"
		);
	}
}
