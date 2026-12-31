package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Fiera.Especie;
import gg.calvos.craft.ciudad.Plano;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * La noche de caza: los miércoles a las nueve aparecen tres criaturas gigantes ({@link Presa}) fuera de la ciudad, cada una por un lado.
 * Quien participa cobra una vez, y quienes ayudan a vencer a cada una se llevan además monedas y un trofeo para su parcela (ver Miniaturas). Las criaturas no se guardan con el mundo: se apunta dónde está
 * cada una y se crea cuando hay alguien cerca, así que un reinicio a mitad de la noche no estropea nada.
 */
public final class Caza {
	/** Por participar, una vez cada noche, y por cada criatura que se ayuda a vencer. */
	static final int PARTICIPAR = 200, MONEDAS = 200;
	/** El daño que hay que haberle hecho a una que escapa para que cuente como participar. */
	private static final float PELEA = 40;
	private static final String MOTIVO = "Noche de caza";
	private static final LocalTime HORA = LocalTime.of(21, 0);
	static final int DURA = 45;
	private static final int AVISA = 10, BUSCA = 2;
	/** Para probarla sin esperar al miércoles: minutos que faltan desde que arranca el servidor. */
	private static final int PRUEBA = Integer.getInteger("calvoscraft.caza", -1);
	private static final LocalDateTime ARRANQUE = LocalDateTime.now(Economia.ZONA);
	private static final int SEGUNDO = 20, INTENTOS = 150;
	/** Distancia a la ciudad: ni persiguiendo a alguien llegan hasta las murallas. */
	private static final int CERCA = Carga.CERCA + 45, LEJOS = Carga.LEJOS + 20;
	/** Con alguien a menos de estos bloques, la criatura está en el mundo. */
	private static final int DESPIERTA = 72;
	/** Lo que las separa, como mínimo. */
	private static final int SEPARADAS = 250;
	/** Lo que tiene que haber despejado a su alrededor, dónde se pelea y hasta dónde se cuentan los árboles. */
	private static final int CLARO = 4, CAMPO = 16, BOSQUE = 22;

	/** Se guarda con lo demás, en datos.json. */
	static final class Estado {
		/** Cuándo empezó la última noche de caza, o la que está en marcha, en segundos. */
		long inicio;
		boolean acabada = true;
		/** Dónde está cada criatura, por su nombre, y las que ya han caído. */
		Map<String, Parcelas.Sitio> guaridas = new TreeMap<>();
		Set<String> vencidas = new HashSet<>();
		/** Quienes ya han cobrado por participar. */
		Set<UUID> participan = new HashSet<>();
	}

	/** Cómo va el combate con cada una mientras el servidor está en marcha. */
	static final class Ficha {
		float salud = 1;
		final Map<UUID, Float> danos = new HashMap<>();
		final Set<UUID> heridos = new HashSet<>();
		Presa presa;
	}

	private static final Map<Especie, Ficha> FICHAS = new EnumMap<>(Especie.class);
	/** Quienes han pedido el camino esta noche. */
	private static final Set<UUID> VAN = new HashSet<>();
	private static boolean avisada;
	/** Cuándo empieza la que ya se está preparando, o null, y si ya ha encontrado sitio para las criaturas. */
	private static LocalDateTime preparando;
	private static boolean lista;

	private Caza() {
	}

	private static Estado estado() {
		return Parcelas.caza();
	}

	private static LocalDateTime ahora() {
		return LocalDateTime.now(Economia.ZONA);
	}

	private static LocalDateTime inicio() {
		return LocalDateTime.ofInstant(Instant.ofEpochSecond(estado().inicio), Economia.ZONA);
	}

	/** La primera que no ha empezado todavía, o la de hoy si aún se llega. */
	static LocalDateTime siguiente() {
		LocalDateTime t = PRUEBA >= 0 ? ARRANQUE.plusMinutes(PRUEBA) : ahora().toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY)).atTime(HORA);
		return !ahora().isBefore(t.plusMinutes(DURA)) || !inicio().isBefore(t) ? t.plusDays(7) : t;
	}

	static String hasta() {
		return Asalto.RELOJ.format(inicio().plusMinutes(DURA));
	}

	static boolean enMarcha() {
		return !estado().acabada;
	}

	/** Está en marcha o a punto de empezar: los juegos esperan para no juntar los avisos. */
	static boolean cerca() {
		return cerca(5);
	}

	static boolean cerca(int minutos) {
		return enMarcha() || !ahora().plusMinutes(minutos).isBefore(siguiente());
	}

	private static List<Especie> quedan() {
		Estado e = estado();
		List<Especie> l = new ArrayList<>();
		for (Especie x : Especie.values()) {
			if (e.guaridas.containsKey(x.clave) && !e.vencidas.contains(x.clave)) {
				l.add(x);
			}
		}
		return l;
	}

	private static BlockPos guarida(Especie x) {
		Parcelas.Sitio s = estado().guaridas.get(x.clave);
		return new BlockPos(s.x(), s.y(), s.z());
	}

	/** Si ese punto cae cerca de una de ellas: el globo de carga aterriza en otro sitio. */
	static boolean cerca(BlockPos p) {
		return enMarcha() && quedan().stream().anyMatch(x -> guarida(x).distSqr(p) < 90 * 90);
	}

	// --- Cuándo ---------------------------------------------------------------------------------------------------

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % SEGUNDO != 0) {
			return;
		}
		if (enMarcha()) {
			if (!ahora().isBefore(inicio().plusMinutes(DURA))) {
				acabar(s);
				return;
			}
			quedan().forEach(x -> despertar(s.overworld(), x));
			return;
		}
		LocalDateTime t = siguiente(), ya = ahora();
		if (preparando != null) {
			if (lista && !ya.isBefore(preparando)) {
				empezar(s);
			}
		} else if (!ya.isBefore(t.minusMinutes(BUSCA))) {
			preparar(s, t);
		} else if (!avisada && !ya.isBefore(t.minusMinutes(AVISA))) {
			avisada = true;
			decir(s, "&f&lNoche de caza&f: a las &e" + Asalto.RELOJ.format(t) + " &faparecerán tres criaturas gigantes fuera de la ciudad. " + premio(), null, null, j -> Notificaciones.quiere(j, Notificaciones.Tipo.EVENTOS));
		}
	}

	private static void preparar(MinecraftServer s, LocalDateTime t) {
		preparando = t;
		lista = false;
		estado().guaridas.clear();
		estado().vencidas.clear();
		estado().participan.clear();
		buscar(s.overworld(), 0, INTENTOS, null);
	}

	private static Ficha ficha(Especie x) {
		return FICHAS.computeIfAbsent(x, k -> new Ficha());
	}

	/** Las pone en el mundo cuando se acerca alguien. */
	private static void despertar(ServerLevel nivel, Especie x) {
		Ficha f = ficha(x);
		if (f.presa != null && !f.presa.isRemoved()) {
			return;
		}
		f.presa = null;
		BlockPos p = guarida(x);
		if (nivel.isPositionEntityTicking(p) && nivel.hasNearbyAlivePlayer(p.getX(), p.getY(), p.getZ(), DESPIERTA)) {
			f.presa = new Presa(nivel, x, p, f);
		}
	}

	private static void empezar(MinecraftServer s) {
		Estado e = estado();
		e.inicio = preparando.atZone(Economia.ZONA).toEpochSecond();
		preparando = null;
		avisada = false;
		FICHAS.clear();
		VAN.clear();
		if (e.guaridas.isEmpty()) {
			CalvosCraft.LOG.warn("Noche de caza: no hay sitio para ninguna criatura");
			Parcelas.guardar();
			return;
		}
		e.acabada = false;
		Parcelas.guardar();
		List<Especie> l = quedan();
		CalvosCraft.LOG.info("Noche de caza: {}", e.guaridas);
		decir(s, "&f&lNoche de caza&f: " + juntar(l.stream().map(x -> "&6" + x.en("") + "&f").toList()) + (l.size() > 1 ? " han" : " ha") + " aparecido fuera de la ciudad. Tienes hasta las &e" + hasta() + "&f. " + premio() + " ", "Para llegar", "&a[Ver el camino]", j -> true);
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j) && !Juegos.juega(j) && Notificaciones.quiere(j, Notificaciones.Tipo.EVENTOS)) {
				Juegos.sonar(j, SoundEvents.RAID_HORN.value(), 24, 0.8F);
			}
		}
		Discord.ivy("🏹 Noche de caza: tres criaturas gigantes han aparecido fuera de la ciudad. Hay tiempo hasta las " + hasta() + ", y hasta " + total() + " monedas para cada participante. Dentro del juego, escribe `/caza` para encontrarlas.");
	}

	private static void acabar(MinecraftServer s) {
		Estado e = estado();
		List<Especie> l = quedan();
		boolean reciente = ahora().isBefore(inicio().plusMinutes(DURA * 2)); // Si no, el servidor estaba apagado cuando terminó.
		e.acabada = true;
		Parcelas.guardar();
		Set<UUID> pelean = new HashSet<>();
		FICHAS.values().forEach(f -> f.danos.forEach((id, n) -> {
			if (n >= PELEA && !e.participan.contains(id)) {
				pelean.add(id);
			}
		}));
		participar(pelean);
		pelean.forEach(id -> contar(s, id, "&fHas participado en la noche de caza. &e+¤" + PARTICIPAR));
		FICHAS.values().stream().map(f -> f.presa).filter(p -> p != null && !p.isRemoved() && p.isAlive()).forEach(Presa::marcharse);
		FICHAS.clear();
		CalvosCraft.LOG.info("Noche de caza: termina, {} sin vencer", l.size());
		if (reciente) {
			decir(s, l.isEmpty() ? "&f&lNoche de caza&f: todas las criaturas han caído. Volverán el &emiércoles&f." : "&f&lNoche de caza&f: " + juntar(l.stream().map(x -> "&6" + x.en("") + "&f").toList()) + (l.size() > 1 ? " han escapado" : " ha escapado") + ". Volverán el &emiércoles&f.", null, null, Caza::va);
		}
	}

	/** Lo más que se puede ganar en una noche. */
	static int total() {
		return PARTICIPAR + MONEDAS * Especie.values().length;
	}

	/** Lo que se lee en los anuncios. */
	static String premio() {
		return "&fGana &e¤" + PARTICIPAR + " &fpor participar y &e¤" + MONEDAS + " &fmás por cada una que ayudes a vencer.";
	}

	/** Apunta y paga a quienes participan por primera vez esta noche. */
	private static void participar(Set<UUID> quienes) {
		estado().participan.addAll(quienes);
		Parcelas.repartir(quienes.stream().collect(Collectors.toMap(id -> id, id -> PARTICIPAR)), MOTIVO);
	}

	/** Se lo dice ahora o, si no está, cuando vuelva. */
	private static void contar(MinecraftServer s, UUID id, String texto) {
		ServerPlayer j = s.getPlayerList().getPlayer(id);
		if (j == null || !Sesion.iniciada(j)) {
			Parcelas.cambiar(id, c -> c.avisos.add(texto));
		} else {
			j.sendSystemMessage(Texto.aviso(texto));
		}
	}

	/** Si le interesa cómo va: ha pedido el camino o ha peleado. A los demás les basta con saber que ha empezado. */
	private static boolean va(ServerPlayer j) {
		return (VAN.contains(j.getUUID()) || estado().participan.contains(j.getUUID())) && Notificaciones.quiere(j, Notificaciones.Tipo.EVENTOS);
	}

	private static void decir(MinecraftServer s, String texto, String para, String boton, Predicate<ServerPlayer> quienes) {
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j) && !Bienvenida.ocupada(j) && quienes.test(j)) {
				var linea = Texto.destacado("evento", texto);
				j.sendSystemMessage(para == null || Juegos.juega(j) ? linea : Bedrock.es(j) ? linea.append(Texto.de(para + ": &e/caza")) : linea.append(Texto.boton(boton, "/caza", "&fTe indica por dónde ir")));
			}
		}
	}

	/** «a, b y c» */
	private static String juntar(List<String> l) {
		return l.size() < 2 ? String.join("", l) : String.join(", ", l.subList(0, l.size() - 1)) + " y " + l.getLast();
	}

	// --- Dónde ----------------------------------------------------------------------------------------------------

	/** Un sitio para una criatura y cuánto le conviene, de 0 a 1. */
	private record Claro(BlockPos sitio, double nota) {
	}

	/** Un sitio para cada una, en un tercio distinto de los alrededores. Las zonas se generan en segundo plano. @param mejor el mejor de los vistos, o null */
	private static void buscar(ServerLevel nivel, int cual, int intentos, Claro mejor) {
		if (cual == Especie.values().length) {
			lista = true;
			return;
		}
		Especie x = Especie.values()[cual];
		// Cuantas más zonas se han mirado, con menos se conforma.
		if (mejor != null && mejor.nota >= 0.7 + 0.25 * intentos / INTENTOS || intentos == 0) {
			if (mejor == null) {
				CalvosCraft.LOG.info("Noche de caza: no hay sitio para {}", x.nombre);
			} else {
				BlockPos p = mejor.sitio;
				CalvosCraft.LOG.info("Noche de caza: {} en {}, tras {} zonas; nota {}", x.nombre, p.toShortString(), INTENTOS - intentos, Math.round(mejor.nota * 100));
				estado().guaridas.put(x.clave, new Parcelas.Sitio(p.getX(), p.getY(), p.getZ()));
			}
			buscar(nivel, cual + 1, INTENTOS, null);
			return;
		}
		ChunkPos c = azar(nivel, intentos < INTENTOS / 2 ? nivel.getRandom().nextInt(3) : cual); // En su tercio puede haber solo mar.
		Trozos.cargar(nivel, c, 2, vale -> {
			Claro este = vale ? claro(nivel, c, x) : null;
			buscar(nivel, cual, intentos - 1, este == null || mejor != null && mejor.nota >= este.nota ? mejor : este);
		});
	}

	private static ChunkPos azar(ServerLevel nivel, int tercio) {
		double giro = preparando.toLocalDate().toEpochDay() * 0.7;
		while (true) {
			double angulo = giro + (tercio + nivel.getRandom().nextDouble() * 0.8) * Math.PI * 2 / 3, lejos = CERCA + nivel.getRandom().nextDouble() * 1.5 * (LEJOS - CERCA);
			int x = (int) (Math.sin(angulo) * lejos), z = (int) (-Math.cos(angulo) * lejos), radio = Plano.radio(x, z);
			if (radio >= CERCA && radio <= LEJOS && nivel.getWorldBorder().isWithinBounds(x, z)) {
				return ChunkPos.containing(new BlockPos(x, 0, z));
			}
		}
	}

	/** El mejor claro de esa zona: seco, sin construcciones y con terreno llano para pelear; para el jabalí, con árboles contra los que chocar. */
	private static Claro claro(ServerLevel nivel, ChunkPos c, Especie especie) {
		if (Bases.cerca(c)) {
			return null;
		}
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				var chunk = nivel.getChunk(c.x() + x, c.z() + z);
				if (chunk.getInhabitedTime() > Carga.HABITADO || chunk.getBlockEntitiesPos().stream().anyMatch(p -> p.getY() > nivel.getSeaLevel() - 8)) {
					return null;
				}
			}
		}
		Vec3 globo = Carga.donde();
		Claro mejor = null;
		for (int i = 0; i < 64; i++) { // Sin salirse, contando los árboles, de los cinco por cinco trozos cargados.
			int x = c.getMinBlockX() + (i % 8) * 4 - 6, z = c.getMinBlockZ() + (i / 8) * 4 - 6;
			BlockPos p = new BlockPos(x, nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
			if (p.getY() < nivel.getSeaLevel() || globo != null && globo.distanceToSqr(Vec3.atCenterOf(p)) < 90 * 90 || !llano(nivel, p)
				|| estado().guaridas.keySet().stream().anyMatch(k -> guarida(Especie.valueOf(k.toUpperCase(Locale.ROOT))).closerThan(p, SEPARADAS))) {
				continue;
			}
			int arboles = 0, n = 0, bien = 0, campo = 0;
			for (int a = -BOSQUE; a <= BOSQUE; a += 2) {
				for (int b = -BOSQUE; b <= BOSQUE; b += 2) {
					int alto = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, x + a, z + b), suelo = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + a, z + b);
					arboles += alto > suelo ? 1 : 0;
					n++;
					if (a * a + b * b <= CAMPO * CAMPO) {
						campo++;
						bien += Math.abs(suelo - p.getY()) <= 4 && nivel.getFluidState(new BlockPos(x + a, suelo - 1, z + b)).isEmpty() ? 1 : 0;
					}
				}
			}
			double bosque = arboles / (double) n, justo = especie == Especie.JABALI ? 0.35 : 0.2;
			double nota = bien / (double) campo - Math.max(0, bosque - justo) - (especie == Especie.JABALI && bosque < 0.04 ? 0.2 : 0);
			if (nota > (mejor == null ? 0.35 : mejor.nota)) {
				mejor = new Claro(p, nota);
			}
		}
		return mejor;
	}

	private static boolean llano(ServerLevel nivel, BlockPos p) {
		for (int x = -CLARO; x <= CLARO; x += 2) {
			for (int z = -CLARO; z <= CLARO; z += 2) {
				BlockPos b = nivel.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, p.offset(x, 0, z));
				BlockState suelo = nivel.getBlockState(b.below());
				if (Math.abs(b.getY() - p.getY()) > 2 || !suelo.getFluidState().isEmpty() || !suelo.isFaceSturdy(nivel, b.below(), Direction.UP)) {
					return false;
				}
			}
		}
		return true;
	}

	// --- Premios --------------------------------------------------------------------------------------------------

	static void vencida(Presa presa, Set<UUID> cazadores) {
		MinecraftServer s = CalvosCraft.servidor();
		Estado e = estado();
		Especie x = presa.especie;
		if (!enMarcha() || !e.vencidas.add(x.clave)) {
			return;
		}
		FICHAS.remove(x);
		Set<UUID> nuevos = cazadores.stream().filter(id -> !Parcelas.cuenta(id).trofeos.contains(x.clave)).collect(Collectors.toSet());
		cazadores.forEach(id -> Parcelas.cambiar(id, c -> c.trofeos.add(x.clave)));
		if (x == Especie.ARANA) {
			cazadores.forEach(id -> Armas.victoria(id, "colmillo"));
		}
		Parcelas.repartir(cazadores.stream().collect(Collectors.toMap(id -> id, id -> MONEDAS)), MOTIVO);
		Set<UUID> primeros = cazadores.stream().filter(id -> !e.participan.contains(id)).collect(Collectors.toSet());
		participar(primeros);
		List<Especie> l = quedan();
		CalvosCraft.LOG.info("Noche de caza: cae {} ante {}; quedan {}", x.nombre, cazadores.stream().map(Parcelas::nombre).toList(), l.size());
		if (!cazadores.isEmpty()) {
			List<String> quienes = cazadores.stream().map(id -> "&6" + Parcelas.nombre(id) + "&f").sorted().toList();
			String juntos = quienes.size() > 4 ? String.join(", ", quienes.subList(0, 3)) + " y &6" + (quienes.size() - 3) + " más&f" : juntar(quienes);
			decir(s, "&f&lNoche de caza&f: " + juntos + (quienes.size() > 1 ? " han" : " ha") + " vencido " + x.en("a") + ". " + (l.isEmpty() ? "" : l.size() == 1 ? "Queda &e1 criatura&f: &e¤" + MONEDAS + " &fpara quien ayude a vencerla. " : "Quedan &e" + l.size() + " criaturas&f, a &e¤" + MONEDAS + " &fcada una. "), l.isEmpty() ? null : "Para llegar", "&a[Ver el camino]", Caza::va);
		}
		for (UUID id : cazadores) {
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			boolean nuevo = nuevos.contains(id);
			int cobra = MONEDAS + (primeros.contains(id) ? PARTICIPAR : 0);
			String texto = "&aHas ayudado a vencer " + x.en("a") + ". &e+¤" + cobra + (nuevo ? " &fy &dun trofeo para tu parcela&f. " : "&f.");
			if (j == null || !Sesion.iniciada(j)) {
				Parcelas.cambiar(id, c -> c.avisos.add(texto.strip() + (nuevo ? " Lo tienes en «Mi colección»." : "")));
				continue;
			}
			Juegos.titulo(j, "&6&l¡Victoria!", "&e+¤" + cobra + (nuevo ? " &fy &dun trofeo" : ""), 5, 70, 15);
			Juegos.sonar(j, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1);
			var linea = Texto.aviso(texto);
			j.sendSystemMessage(!nuevo ? linea : Bedrock.es(j) ? linea.append(Texto.de("Lo tienes en &e/perfil coleccion")) : linea.append(Texto.boton("&a[Ver el trofeo]", "/perfil trofeos", "&fAbre «Mi colección»")));
		}
		if (l.isEmpty()) {
			acabar(s);
		}
	}

	// --- Lo que hacen los jugadores -------------------------------------------------------------------------------

	/** La criatura en pie más cercana a ese jugador, y dónde está. */
	record Rastro(Especie especie, Vec3 sitio) {
	}

	static Rastro rastro(ServerPlayer j) {
		Rastro mejor = null;
		if (enMarcha()) {
			for (Especie x : quedan()) {
				Ficha f = FICHAS.get(x);
				Vec3 v = f != null && f.presa != null && !f.presa.isRemoved() ? f.presa.position() : Vec3.atBottomCenterOf(guarida(x));
				if (mejor == null || v.distanceToSqr(j.position()) < mejor.sitio.distanceToSqr(j.position())) {
					mejor = new Rastro(x, v);
				}
			}
		}
		return mejor;
	}

	private static String cuando() {
		LocalDateTime t = siguiente();
		long dias = ChronoUnit.DAYS.between(LocalDate.now(Economia.ZONA), t.toLocalDate());
		return (dias == 0 ? "hoy" : dias == 1 ? "mañana" : "el miércoles") + " a las &e" + Asalto.RELOJ.format(t) + "&f";
	}

	/** Para la ventana de los juegos. */
	static String fecha() {
		LocalDateTime t = siguiente();
		long dias = ChronoUnit.DAYS.between(LocalDate.now(Economia.ZONA), t.toLocalDate());
		return enMarcha() ? "Ahora" : (dias == 0 ? "Hoy" : dias == 1 ? "Mañana" : "Miércoles") + ", " + Asalto.RELOJ.format(t);
	}

	/** {@code /caza} */
	private static void guiar(ServerPlayer j) {
		Rastro r = rastro(j);
		if (r == null) {
			j.sendSystemMessage(Texto.aviso("&fLa próxima noche de caza es " + cuando() + ". Tres criaturas gigantes aparecerán fuera de la ciudad."));
		} else if (j.level().dimension() != Level.OVERWORLD) {
			j.sendSystemMessage(Texto.aviso("&fLas criaturas están en el mundo de la ciudad. Vuelve allí para encontrarlas."));
		} else {
			VAN.add(j.getUUID());
			Seguimiento.buscar(j, Seguimiento.CAZA);
			j.sendSystemMessage(Texto.aviso("&fSigue la flecha para encontrar " + r.especie.en("a") + "&f. Es mejor ir en grupo."));
		}
	}

	static void comandos(CommandDispatcher<CommandSourceStack> d) {
		d.register(
			literal("caza")
				.executes(c -> Comandos.con(c, (j, x) -> guiar(j)))
				.then(literal("empezar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> Comandos.con(c, (j, x) -> adelantar(j))))
				.then(literal("terminar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> Comandos.con(c, (j, x) -> {
					if (enMarcha()) {
						acabar(j.level().getServer());
					} else {
						j.sendSystemMessage(Texto.aviso("&cAhora no hay ninguna noche de caza en marcha."));
					}
				})))
		);
	}

	/** Un administrador la empieza en ese momento. La del miércoles se celebra igualmente. */
	private static void adelantar(ServerPlayer j) {
		if (enMarcha() || preparando != null) {
			j.sendSystemMessage(Texto.aviso("&cYa hay una noche de caza en marcha."));
			return;
		}
		j.sendSystemMessage(Texto.aviso("&fBuscando sitio para las criaturas. Aparecerán en unos segundos."));
		preparar(j.level().getServer(), ahora());
	}
}
