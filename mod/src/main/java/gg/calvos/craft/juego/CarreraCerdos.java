package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Globo;
import gg.calvos.craft.ciudad.MarcadorCarrera;
import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * La carrera de cerdos del jardín del Casino. Mientras haya alguien cerca, corren una detrás de otra, con apuestas o sin ellas. Lo que paga cada cerdo cambia en cada una.
 * Al acabar la cuenta atrás se sortea el ganador y se calcula la carrera entera, con sus adelantamientos. Para la siguiente se puede apostar desde que hay ganador.
 * Lo que se ve está en {@link MesasCasino.Pista}, {@link MarcadorCarrera} y {@link TiraCarrera}, y las apuestas, en {@link MenuCarrera}. Lo que devuelve lo comprueba herramientas/pruebas/mesas.py.
 */
final class CarreraCerdos {
	static final List<String> CERDOS = List.of("Torrezno", "Salchichón", "Doña Panceta", "Lomo Plateado", "Secreto Ibérico", "Butifarra");
	/** Lo que se cuenta de cada uno en la taquilla, en dos renglones. No dice nada de lo que corre: eso cambia en cada carrera. */
	static final String[][] LEMAS = {{"Crujiente por fuera", "y con muy mala leche."}, {"Curado al aire.", "Corre que se las pela."}, {"No corre sin pintarse", "antes los labios."}, {"El más cachas de la pocilga.", "Y lo sabe."}, {"Nadie sabe qué trama.", "Ni su madre."}, {"Lo da todo en la pista,", "menos la receta."}};
	/** Lo que se recibe por cada moneda, contando la apuesta, y cuántas carreras de cada mil gana quien paga eso. */
	static final int[] PAGAN = {3, 4, 5, 7, 9, 14}, GANAN = {300, 225, 180, 130, 100, 65};
	private static final String JUEGO = "Carrera de cerdos";
	/** En tics: lo que hay entre una carrera y otra, sin contar el podio, y lo que se espera si alguien ha apostado y ya no queda nadie eligiendo: menos si todos están ya en la pista. Lo último, sin apuestas: así quien elige no se encuentra de pronto con la salida. */
	private static final int ESPERA = 25 * 20, LISTOS = 12 * 20, EN_PISTA = 8 * 20, CIERRE = 5 * 20;
	private static final int SALE = 40, CORRE = 260, ENSENA = 13 * 20;
	private static final double LEJOS = 8;
	/** Cuántas veces cambia de ritmo cada cerdo, cada cuántos bloques se apunta por dónde va y entre cuántas carreras se elige la más reñida. */
	private static final int TRAMOS = 8, INTENTOS = 16;
	private static final double PASO = 0.25;
	/** Lo que tarda en levantarse el que se lleva una valla por delante. */
	private static final int LEVANTARSE = 16;
	/** Con el resultado puesto: cuándo sale hacia el podio cada uno de los tres primeros, cuándo bajan, lo que tardan en llegar corriendo hasta su pie y lo que dura el salto. */
	private static final int[] AL_PODIO = {78, 62, 48};
	private static final int DEL_PODIO = 214, PASEO = 30, SALTO = 14;
	/** Cuántos ganadores se recuerdan. */
	static final int RECIENTES = 6;
	private static final List<Integer> CERDOS_EN_ORDEN = IntStream.range(0, CERDOS.size()).boxed().toList();
	/** El color de cada calle: los de herramientas/cerdos.py. */
	private static final int[] COLORES = {0xD63434, 0x3868E0, 0xF4C630, 0x70C43C, 0xF08228, 0x964ACE};

	enum Fase { LIBRE, APUESTAS, SALIDA, CARRERA, RESULTADO }

	static final class Apuesta {
		final UUID quien;
		final int cerdo, monedas;
		/** Null cuando ya se le ha pagado. */
		private Caja.Jugada jugada;
		private int recibe;

		private Apuesta(UUID quien, int cerdo, int monedas, Caja.Jugada jugada) {
			this.quien = quien;
			this.cerdo = cerdo;
			this.monedas = monedas;
			this.jugada = jugada;
		}
	}

	private static Fase fase = Fase.LIBRE;
	private static int t, ganador = -1;
	/** Qué cuota de {@link #PAGAN} lleva cada cerdo en la carrera que viene. */
	private static List<Integer> cuotas = List.of(0, 1, 2, 3, 4, 5);
	private static final List<Apuesta> APUESTAS = new ArrayList<>();
	/** Los últimos en ganar, el más reciente primero. */
	private static final Deque<Integer> GANADORES = new ArrayDeque<>();
	/** En qué tic pasa cada cerdo por cada {@link #PASO}, en cuál llega, dónde tropieza (0 si no lo hace) y lo que lleva recorrido. */
	private static double[][] plan = new double[CERDOS.size()][];
	private static double[] tropieza = new double[CERDOS.size()];
	private static final int[] LLEGA = new int[CERDOS.size()];
	private static final double[] VA = new double[CERDOS.size()];
	private static final boolean[] CAIDO = new boolean[CERDOS.size()];
	/** Lo que se está contando, hasta cuándo, y quién iba primero. */
	private static String cuenta = "";
	private static int hasta, primero;
	/** Quién está cerca: se mira una vez por segundo. */
	private static List<ServerPlayer> cerca = List.of();
	/** El orden que muestra el cartel. */
	private static List<Integer> marcado = CERDOS_EN_ORDEN;
	private static MesasCasino.Pista anunciada;
	/** Si alguien se juega algo en esta carrera. Si no, se oye más bajo: salen solas cada minuto. */
	private static boolean apostada;

	private CarreraCerdos() {
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		return MesasCasino.pista() != null && MesasCasino.pista().es(p.getX(), p.getY(), p.getZ()) ? MenuCarrera::abrir : null;
	}

	// --- Lo que se sabe ----------------------------------------------------------------------------------------------------------------

	static Fase fase() {
		return fase;
	}

	/** Los que faltan para que salgan, o 0 si ya corren. */
	static int segundos() {
		return fase == Fase.APUESTAS ? (t + 19) / 20 : fase == Fase.RESULTADO ? (ENSENA - t + ESPERA + 19) / 20 : 0;
	}

	/** Los que faltan para que se cierren las apuestas, o 0 si ya no se admiten. */
	static int paraApostar() {
		return Math.max(0, segundos() - CIERRE / 20);
	}

	/** Los últimos segundos antes de la salida: ya no se puede apostar, pero todavía no corren. */
	static boolean cerradas() {
		return fase == Fase.APUESTAS && t <= CIERRE;
	}

	static boolean corren() {
		return fase == Fase.SALIDA || fase == Fase.CARRERA;
	}

	/** Quien está mirando ahora. */
	static List<ServerPlayer> cerca() {
		return cerca;
	}

	static int paga(int cerdo) {
		return PAGAN[cuotas.get(cerdo)];
	}

	/** Cuántas carreras de cada mil gana. */
	static int gana(int cerdo) {
		return GANAN[cuotas.get(cerdo)];
	}


	/** Los últimos ganadores, el más reciente primero. */
	static List<Integer> ganadores() {
		return List.copyOf(GANADORES);
	}

	static Apuesta de(UUID id) {
		return APUESTAS.stream().filter(a -> a.quien.equals(id)).findFirst().orElse(null);
	}

	static boolean cerca(ServerPlayer j) {
		MesasCasino.Pista p = MesasCasino.pista();
		return p.enTaquilla().distanceTo(j.position()) < LEJOS || p.mira(j);
	}

	private static List<MenuCarrera> menus() {
		return MenuMesa.abiertos(MenuCarrera.class);
	}

	// --- Apostar -------------------------------------------------------------------------------------------------------------------------

	/** @return null si está hecho, o por qué no */
	static String apostar(ServerPlayer j, int cerdo, int monedas) {
		if (!cerca(j)) {
			return "Acércate a la taquilla o a la pista para apostar.";
		}
		if (corren()) {
			return "Ya están corriendo. Espera a la próxima carrera.";
		}
		if (cerradas()) {
			return "Apuestas cerradas: están a punto de salir. Espera a la próxima carrera.";
		}
		if (de(j.getUUID()) != null) {
			return "Ya tienes un cerdo en esta carrera.";
		}
		String no = Suerte.impide(j, monedas);
		if (no != null) {
			return no + ".";
		}
		Caja.Jugada jugada = Caja.abrir(j, JUEGO, monedas, monedas);
		Apuesta a = new Apuesta(j.getUUID(), cerdo, monedas, jugada);
		jugada.alIrse(() -> marcharse(a));
		APUESTAS.add(a);
		MesasCasino.pista().senalar(a.quien, cerdo);
		Suerte.cuenta(-monedas, 0.8F, j.position().add(0, 2.4, 0), Globo.GIRA);
		SonidoSuerte.sonar(j.position(), a.quien, "mesas.fichas", 0.8F, 1, SoundEvents.CHAIN_PLACE, 8, 0.35F);
		return null;
	}

	/** Se ha ido del servidor. Antes de la salida, recupera su apuesta; después, recibe lo que le toque. La caja le paga justo después. */
	private static void marcharse(Apuesta a) {
		a.jugada = null;
		if (!corren()) {
			APUESTAS.remove(a);
			MesasCasino.pista().quitar(a.quien);
		} else {
			Casino.premio(a.quien, JUEGO, a.recibe - a.monedas, MesasCasino.pista().enMeta(), Globo.GIRA);
		}
	}

	// --- La carrera -----------------------------------------------------------------------------------------------------------------------

	/** El tablero de la taquilla y el rótulo del cartel, con lo que falta. */
	private static void anunciar() {
		String faltan = "&fSalen en &e" + segundos() + " s";
		boolean ganado = fase == Fase.RESULTADO;
		MesasCasino.pista().anunciar(pagan(), corren() ? "&eEn carrera" : fase == Fase.LIBRE ? "&fApuesta por tu cerdo" : cerradas() ? "&eApuestas cerradas" : faltan, corren() ? 1 : 0);
		marcar(corren() || ganado ? marcado : CERDOS_EN_ORDEN, switch (fase) {
			case LIBRE -> "&fPróxima carrera";
			case APUESTAS -> cerradas() ? "&eApuestas cerradas: &f" + segundos() + " s" : faltan;
			case SALIDA -> "&e¡Preparados!";
			case CARRERA -> "&fVa primero &e" + CERDOS.get(marcado.getFirst());
			case RESULTADO -> t < AL_PODIO[0] + PASEO + 60 ? "&f¡Gana &e" + CERDOS.get(ganador) + "&f!" : faltan;
		});
	}

	private static int[] pagan() {
		return IntStream.range(0, CERDOS.size()).map(CarreraCerdos::paga).toArray();
	}

	private static void marcar(List<Integer> orden, String arriba) {
		MarcadorCarrera.poner(fase == Fase.CARRERA ? 1 : fase == Fase.RESULTADO ? 2 : 0, arriba, orden, pagan());
	}

	/** Lo que cambia en el cartel y en la parte superior de la pantalla mientras corren, o al volver a los cajones. */
	private static void mostrar() {
		double meta = MesasCasino.pista().hastaMeta();
		MarcadorCarrera.avanzar(Arrays.stream(VA).map(s -> s / meta).toArray(), fase == Fase.CARRERA);
		TiraCarrera.poner(fase, marcado, Arrays.stream(VA).map(s -> Math.clamp(s / meta, 0, 1)).toArray(), segundos(), cerradas());
	}

	/** Reparte las cuotas entre los cerdos. */
	private static void repartir() {
		List<Integer> nuevas = new ArrayList<>(IntStream.range(0, PAGAN.length).boxed().toList());
		Collections.shuffle(nuevas, Azar.SORTEO);
		cuotas = List.copyOf(nuevas);
	}

	/** Cada cerdo, en su cajón, y empieza la cuenta atrás si hay quien la vea. */
	private static void recoger() {
		fase = cerca.isEmpty() && APUESTAS.isEmpty() ? Fase.LIBRE : Fase.APUESTAS;
		t = ESPERA;
		marcado = CERDOS_EN_ORDEN;
		MesasCasino.Pista pista = MesasCasino.pista();
		for (int i = 0; i < VA.length; i++) {
			VA[i] = -MesasCasino.Pista.MEDIA;
			pista.manchar(i, false);
			pista.mover(i, VA[i], 0, 0);
		}
		pista.sentar();
		pista.sinNumeros();
		anunciar();
		mostrar();
	}

	private static void sortear() {
		int n = Azar.SORTEO.nextInt(1000), cuota = 0;
		while (n >= GANAN[cuota]) {
			n -= GANAN[cuota++];
		}
		ganador = cuotas.indexOf(cuota);
		for (Apuesta a : APUESTAS) {
			a.recibe = a.cerdo == ganador ? a.monedas * paga(ganador) : 0;
			a.jugada.debe(a.recibe);
		}
		// El orden de llegada de los demás. Ya está todo decidido: lo que sigue es solo cómo se ve.
		List<Integer> orden = new ArrayList<>(IntStream.range(0, CERDOS.size()).filter(i -> i != ganador).boxed().toList());
		Collections.shuffle(orden, Azar.SORTEO);
		orden.addFirst(ganador);
		int llega = CORRE;
		for (int c : orden) {
			LLEGA[c] = llega;
			llega += 2 + Azar.SORTEO.nextInt(c == ganador ? 4 : 8);
		}
		// Se trazan varias carreras con ese mismo final y se corre la más emocionante.
		double mejor = -1;
		for (int i = 0; i < INTENTOS; i++) {
			double[] cae = new double[CERDOS.size()];
			for (int veces = Azar.SORTEO.nextInt(100) < 65 ? Azar.SORTEO.nextInt(100) < 35 ? 2 : 1 : 0; veces > 0; veces--) {
				double[] vallas = MesasCasino.pista().saltos();
				cae[Azar.SORTEO.nextInt(cae.length)] = vallas[Azar.SORTEO.nextInt(vallas.length - 1)] + MesasCasino.Pista.VUELA;
			}
			double[][] p = new double[CERDOS.size()][];
			for (int c = 0; c < p.length; c++) {
				p[c] = trazar(LLEGA[c], cae[c]);
			}
			double e = emocion(p);
			if (e > mejor) {
				mejor = e;
				plan = p;
				tropieza = cae;
			}
		}
	}

	/** En qué tic pasa por cada punto un cerdo que llega en ese: con un ritmo que va cambiando, más despacio en el barro y en la vuelta, y parado un momento donde tropieza. */
	private static double[] trazar(int llega, double cae) {
		MesasCasino.Pista pista = MesasCasino.pista();
		double[] ritmo = new double[TRAMOS + 1];
		for (int k = 0; k <= TRAMOS; k++) {
			ritmo[k] = 0.68 + Azar.SORTEO.nextDouble() * 0.7;
		}
		int pasos = (int) Math.ceil(pista.hastaMeta() / PASO);
		double[] tic = new double[pasos + 1];
		for (int k = 1; k <= pasos; k++) {
			double s = (k - 0.5) * PASO, u = (double) (k - 1) / pasos * TRAMOS, f = u - (int) u;
			double frena = pista.enBarro(s) ? 0.55 : pista.enVuelta(s) ? 0.62 : s < 2 ? 0.4 + 0.3 * s : 1;
			tic[k] = tic[k - 1] + 1 / (frena * (ritmo[(int) u] + (ritmo[(int) u + 1] - ritmo[(int) u]) * f * f * (3 - 2 * f)));
		}
		int parado = cae > 0 ? LEVANTARSE : 0;
		double escala = (llega - parado) / tic[pasos];
		for (int k = 1; k <= pasos; k++) {
			tic[k] = tic[k] * escala + (k * PASO > cae ? parado : 0);
		}
		return tic;
	}

	/** Lo reñida que es una carrera: cuántas veces cambia el primero, cuántos llegan a serlo y si el que gana lo consigue al final. */
	private static double emocion(double[][] p) {
		int antes = -1, cambios = 0, primeros = 0;
		for (int tic = 40; tic < CORRE; tic += 6) {
			int va = 0;
			for (int c = 1; c < p.length; c++) {
				va = recorrido(p[c], tic) > recorrido(p[va], tic) ? c : va;
			}
			cambios += antes >= 0 && va != antes ? 1 : 0;
			primeros |= 1 << va;
			antes = va;
			if (tic >= CORRE - 48 && tic < CORRE - 42 && va != ganador) {
				cambios += 2;
			}
		}
		return Math.min(cambios, 8) + 0.7 * Integer.bitCount(primeros);
	}

	/** Lo que lleva recorrido en ese tic quien sigue ese plan. */
	private static double recorrido(double[] tic, double t) {
		int k = Arrays.binarySearch(tic, t);
		if (k >= 0) {
			return k * PASO;
		}
		k = -k - 1;
		return k > tic.length - 1 ? (tic.length - 1) * PASO : (k - 1 + (t - tic[k - 1]) / (tic[k] - tic[k - 1])) * PASO;
	}

	/** Lo que lleva recorrido ese cerdo; pasada la meta, va frenando hasta volver a su sitio. */
	private static double va(int c, int tic) {
		if (tic <= LLEGA[c]) {
			return recorrido(plan[c], tic);
		}
		double meta = (plan[c].length - 1) * PASO;
		return meta + (MesasCasino.pista().hastaCasa() - meta) * (1 - Math.exp(-(tic - LLEGA[c]) / 20.0));
	}

	/** De primero a último, ahora mismo. */
	static List<Integer> clasificacion() {
		int tic = fase == Fase.RESULTADO ? CORRE + t : t;
		return IntStream.range(0, CERDOS.size()).boxed().sorted((a, b) -> LLEGA[a] <= tic && LLEGA[b] <= tic ? LLEGA[a] - LLEGA[b] : Double.compare(VA[b], VA[a])).toList();
	}

	static void tick(MinecraftServer s) {
		MesasCasino.Pista pista = MesasCasino.pista();
		if (pista == null) {
			return;
		}
		if (pista != anunciada) {
			if (anunciada != null) {
				anunciada.quitar(-1);
			}
			anunciada = pista;
			MarcadorCarrera.nombrar(CERDOS);
			APUESTAS.clear();
			repartir();
			recoger();
		}
		int reloj = s.getTickCount();
		if (reloj % 20 == 0) {
			cerca = s.getPlayerList().getPlayers().stream().filter(CarreraCerdos::cerca).toList();
			TiraCarrera.ver(cerca);
			pista.vestir();
		}
		pista.apuntar(s, reloj);
		if (!cerca.isEmpty() && (fase == Fase.LIBRE || fase == Fase.APUESTAS)) {
			esperar(pista, reloj);
		}
		switch (fase) {
			case LIBRE -> {
				if (!cerca.isEmpty() || !APUESTAS.isEmpty()) {
					recoger();
				}
			}
			case APUESTAS -> {
				if (cerca.isEmpty() && APUESTAS.isEmpty()) {
					fase = Fase.LIBRE;
					anunciar();
					return;
				}
				if (t % 20 == 0) {
					anunciar();
					mostrar();
					if (t == CIERRE) {
						menus().forEach(m -> m.seguir("Apuestas cerradas. Sal al jardín: salen en " + segundos() + " segundos.", false));
						decir("&e&lApuestas cerradas");
						Suerte.sonar(pista.enTaquilla(), SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, 0.9F);
					}
					menus().forEach(MenuCarrera::reloj);
					if (t > CIERRE && !APUESTAS.isEmpty() && menus().stream().allMatch(m -> de(m.jugador.getUUID()) != null || !m.atento())) {
						t = Math.min(t, APUESTAS.stream().map(a -> CalvosCraft.servidor().getPlayerList().getPlayer(a.quien)).allMatch(j -> j == null || pista.mira(j)) ? EN_PISTA : LISTOS);
					}
				}
				if (--t <= 0) {
					sortear();
					fase = Fase.SALIDA;
					apostada = !APUESTAS.isEmpty();
					t = 0;
					anunciar();
					mostrar();
					menus().forEach(m -> m.seguir("¡Ya salen! Sal al jardín a verlos.", false));
					decir("&e&l¡Preparados!");
					sonar(pista.enSalida(), "trompeta", 1, SoundEvents.NOTE_BLOCK_BIT.value());
				}
			}
			case SALIDA -> {
				t++;
				for (int c = 0; c < VA.length; c++) { // Se dan la vuelta y se colocan, cada uno a su aire.
					VA[c] = -MesasCasino.Pista.MEDIA * (1 - Math.clamp((t - 2.0 * c) / (SALE - 14), 0, 1));
					pista.mover(c, VA[c], 0, 0);
				}
				if (t >= SALE) {
					fase = Fase.CARRERA;
					t = hasta = 0;
					primero = -1;
					Arrays.fill(CAIDO, false);
					Arrays.fill(CAMINO, true);
					pista.numerar(marcado = clasificacion());
					anunciar();
					sonar(pista.enSalida(), "salida", 1, SoundEvents.FIREWORK_ROCKET_LAUNCH);
					sonar(pista.enGrada(), "publico", 1, null);
				}
			}
			case CARRERA -> correr(pista);
			case RESULTADO -> {
				celebrar(pista, ++t);
				if (t % 20 == 0) {
					anunciar();
					menus().forEach(MenuCarrera::reloj);
				}
				if (t % 20 == 0 || t % MarcadorCarrera.PASO == 0 && t < AL_PODIO[2]) {
					numerar(pista);
				}
				if (t >= ENSENA) {
					recoger();
				}
			}
		}
	}

	/** Mientras no hay carrera, de vez en cuando uno mira a los lados, da un saltito o gruñe. */
	private static void esperar(MesasCasino.Pista pista, int reloj) {
		int k = reloj % 70, c = Math.floorMod(reloj / 70 * 5 + reloj / 420, VA.length);
		if (k > 24) {
			return;
		}
		boolean salta = reloj / 70 % 3 == 0;
		pista.mover(c, VA[c], salta && k < 20 ? 0.3 * Math.abs(Math.sin(k * Math.PI / 10)) : 0, salta || k == 24 ? 0 : (float) (38 * Math.sin(k * Math.PI / 12)));
		if (k == 2 && reloj / 70 % 2 == 0) {
			Suerte.sonar(pista.donde(c), Suerte.de("pig"), 0.45F, 0.85F + 0.08F * c);
		}
	}

	private static void avanzar(MesasCasino.Pista pista, int tic) {
		for (int c = 0; c < VA.length; c++) {
			double antes = VA[c], corre;
			VA[c] = va(c, tic);
			corre = VA[c] - antes;
			// Al galope bota con cada zancada, más cuanto más corre.
			boolean parado = CAIDO[c] && corre < 0.03;
			pista.mover(c, VA[c], corre < 0.03 ? 0 : Math.min(0.16, corre * 0.7) * Math.abs(Math.sin((tic + 5 * c) * 0.6)), parado && tic < LLEGA[c] ? (float) (32 * Math.sin(tic * 1.1)) : 0);
		}
	}

	private static void polvo(Vec3 p, ParticleOptions que, int cuantas, double ancho) {
		CalvosCraft.servidor().overworld().sendParticles(que, p.x, p.y + 0.15, p.z, cuantas, ancho, 0.08, ancho, 0.05);
	}

	private static final ParticleOptions TIERRA = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState()), BARRO = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState());

	private static void correr(MesasCasino.Pista pista) {
		avanzar(pista, ++t);
		List<Integer> van = clasificacion();
		Vec3 cabeza = pista.donde(van.getFirst());
		if (t % 16 == 1) {
			sonar(cabeza, "galope", 0.8F, SoundEvents.PIG_STEP.value());
		}
		pista.animar(t, (double) t / CORRE);
		for (int c = 0; c < VA.length; c++) {
			Vec3 p = pista.donde(c);
			if (pista.enBarro(VA[c])) {
				if ((t + c) % 4 == 0) {
					polvo(p, BARRO, 5, 0.3);
				}
				if ((t + c) % 9 == 0) {
					Suerte.sonar(p, SoundEvents.MUD_STEP, 0.7F, 0.8F + 0.1F * (c % 3));
				}
				if (VA[c] > 14) { // Ya lo ha pisado un rato.
					pista.manchar(c, true);
				}
			} else if ((t + 2 * c) % 12 == 0) {
				polvo(p, TIERRA, 2, 0.2);
			}
			if (tropieza[c] > 0 && !CAIDO[c] && VA[c] >= tropieza[c] - PASO) {
				CAIDO[c] = true;
				polvo(p, ParticleTypes.CRIT, 12, 0.35);
				polvo(p, TIERRA, 14, 0.4);
				Suerte.sonar(p, SoundEvents.WOOD_BREAK, 0.9F, 0.8F);
				Suerte.sonar(p, Suerte.de("pig"), 1, 1.5F);
				contar(una(TROPIEZA, c, c), 34);
			}
		}
		narrar(pista, van);
		if (t % MarcadorCarrera.PASO == 0) {
			numerar(pista);
			retransmitir(van);
		}
		if (t >= CORRE) {
			resolver(pista);
		}
	}

	/** El puesto de cada uno: sobre él, en el cartel y arriba en la pantalla. */
	private static void numerar(MesasCasino.Pista pista) {
		List<Integer> van = clasificacion();
		if (!van.equals(marcado)) {
			marcado = van;
			anunciar();
			pista.numerar(van);
		}
		mostrar();
	}

	// --- Lo que se cuenta ---------------------------------------------------------------------------------------------------------------------

	/** Las frases de quien retransmite la carrera: %1$s es el cerdo del que habla y %2$s, el otro. */
	private static final String[] SALEN = {"¡Y salen! %1$s se pone en cabeza.", "¡Salen los seis! %1$s ha desayunado fuerte.", "¡Ya corren! %1$s sale como si oliera a barbacoa."},
		PASA = {"%1$s adelanta a %2$s.", "%1$s pasa a %2$s sin pedir permiso.", "%1$s le enseña el culo a %2$s.", "¡%1$s se pone en cabeza!", "%1$s deja a %2$s con un palmo de morro.", "%2$s se confía y %1$s se lo come."},
		TROPIEZA = {"¡Menuda leche se ha dado %1$s!", "¡%1$s se come la valla!", "%1$s saluda al suelo con el morro.", "%1$s besa la pista. Aquí no ha pasado nada."},
		REBOZO = {"%1$s entra en el barro como en su casa.", "%1$s se reboza bien a gusto.", "Barro va, barro viene. %1$s manda."},
		GIRA = {"%1$s ya da la vuelta. ¡Mitad de carrera!", "%1$s rodea la bandera. ¡Queda la mitad!"},
		RECTA = {"¡Recta final! %1$s y %2$s, morro con morro.", "¡Última valla! %1$s aprieta el culo y %2$s también.", "¡A la meta! %1$s, con %2$s pegado al rabo."};

	private static String una(String[] frases, int c, int otro) {
		return "&f" + frases[Math.floorMod(LLEGA[c] * 7 + t, frases.length)].formatted("&e" + CERDOS.get(c) + "&f", "&e" + CERDOS.get(otro) + "&f");
	}

	private static void contar(String frase, int tics) {
		cuenta = frase;
		hasta = t + tics;
	}

	private static void narrar(MesasCasino.Pista pista, List<Integer> van) {
		int va = van.getFirst(), otro = van.get(1);
		double s = VA[va], media = pista.hastaCasa() / 2, ultima = pista.saltos()[pista.saltos().length - 1];
		if (t == 14) {
			contar(una(SALEN, va, otro), 34);
			primero = va;
		} else if (t > 14 && s > media && CAMINO[0]) {
			CAMINO[0] = false;
			contar(una(GIRA, va, otro), 34);
		} else if (t > 14 && s > ultima && CAMINO[1]) {
			CAMINO[1] = false;
			contar(una(RECTA, va, otro), 40);
		} else if (t > hasta && t % 3 == 0 && t > 40) {
			if (va != primero) {
				contar(una(PASA, va, primero), 30);
			} else if (pista.enBarro(s) && CAMINO[2]) {
				CAMINO[2] = false;
				contar(una(REBOZO, va, otro), 30);
			}
			primero = va;
		}
	}

	/** Lo que falta por contar en esta carrera: la vuelta, la recta final y el charco. */
	private static final boolean[] CAMINO = {true, true, true};

	/** La frase del momento y, para quien ha apostado, en qué puesto va el suyo. */
	private static void retransmitir(List<Integer> van) {
		for (ServerPlayer j : cerca) {
			Apuesta a = de(j.getUUID());
			String suyo = a == null ? "" : "&a" + CERDOS.get(a.cerdo) + ", " + (van.indexOf(a.cerdo) + 1) + ".º";
			if (t <= hasta || a != null) {
				j.sendSystemMessage(Texto.de(t > hasta ? "&fTu cerdo: " + suyo : cuenta + (a == null ? "" : "   &8|   " + suyo)), true);
			}
		}
	}

	// --- El final ----------------------------------------------------------------------------------------------------------------------------

	/** Los demás terminan de llegar; después, los tres primeros van al podio, el tercero antes, y vuelven a su sitio. */
	private static void celebrar(MesasCasino.Pista pista, int tic) {
		avanzar(pista, CORRE + tic);
		if (tic < DEL_PODIO) {
			pista.animar(tic, 1 - 0.6 * tic / DEL_PODIO);
		} else if (tic == DEL_PODIO) {
			pista.sentar();
			pista.sinNumeros();
		}
		List<Integer> orden = IntStream.range(0, LLEGA.length).boxed().sorted((a, b) -> LLEGA[a] - LLEGA[b]).toList();
		for (int k = 0; k < 3; k++) {
			int c = orden.get(k), sube = AL_PODIO[k] + PASEO, baja = DEL_PODIO + SALTO;
			if (tic < AL_PODIO[k] || tic > baja + PASEO) {
				continue;
			}
			Vec3 arriba = pista.podio(k), pie = pista.paseo(c, k, 1);
			if (tic < sube || tic > baja) { // Corriendo por la pista.
				double u = tic < sube ? (double) (tic - AL_PODIO[k]) / PASEO : 1 - (double) (tic - baja) / PASEO;
				Vec3 casa = pista.paseo(c, k, 0), p = pista.paseo(c, k, u);
				float va = (float) Math.toDegrees(Math.atan2(casa.x - pie.x, pie.z - casa.z));
				pista.llevar(c, p.add(0, 0.14 * Math.abs(Math.sin((tic + 5 * c) * 0.6)), 0), tic < sube ? va : va + 180, 0);
				if ((tic + 3 * k) % 8 == 0) {
					polvo(p, TIERRA, 2, 0.2);
				}
				continue;
			}
			double u = tic < DEL_PODIO ? Math.min(1, (tic - sube) / (double) SALTO) : 1 - (tic - DEL_PODIO) / (double) SALTO;
			double bota = u < 1 ? 1.6 * 4 * u * (1 - u) : (k == 0 ? 0.4 : 0.16) * Math.abs(Math.sin((tic + 6 * k) * (k == 0 ? 0.34 : 0.26)));
			// Arriba mira a la grada; el ganador, además, da una vuelta sobre sí mismo.
			float mira = (float) ((tic < DEL_PODIO ? 180 * (1 - u) : 0) + (k == 0 && tic < DEL_PODIO ? 360 * Math.clamp((tic - sube - SALTO - 8) / 24.0, 0, 1) : 0));
			pista.llevar(c, pie.lerp(arriba, u).add(0, bota, 0), mira, 0);
			if (tic == sube || tic == DEL_PODIO) {
				Suerte.sonar(pie, SoundEvents.SLIME_JUMP, 0.6F, 1.2F - 0.15F * k);
			} else if (tic == sube + SALTO) {
				Suerte.sonar(arriba, Suerte.de("pig"), 0.9F, 1.3F - 0.2F * k);
				confeti(arriba.add(0, 1.2, 0), c, k == 0 ? 40 : 14);
				pista.rotular(c, Texto.de((k == 0 ? "&e&l" : "&f") + CERDOS.get(c)), 2);
				if (k == 0) {
					sonar(pista.enGrada(), "aplauso", 1, SoundEvents.PLAYER_LEVELUP);
				}
			}
		}
	}

	private static void confeti(Vec3 p, int cerdo, int cuantos) {
		for (int color : new int[] {COLORES[cerdo], 0xFFFFFF, 0xFFD66E}) {
			CalvosCraft.servidor().overworld().sendParticles(new DustParticleOptions(color, 1.3F), p.x, p.y + 0.6, p.z, cuantos, 0.9, 0.6, 0.9, 0.1);
		}
	}

	private static void decir(String texto) {
		cerca.forEach(j -> j.sendSystemMessage(Texto.de(texto), true));
	}

	private static void resolver(MesasCasino.Pista pista) {
		fase = Fase.RESULTADO;
		t = 0;
		GANADORES.addFirst(ganador);
		if (GANADORES.size() > RECIENTES) {
			GANADORES.removeLast();
		}
		Vec3 donde = pista.donde(ganador);
		pista.quitar(-1);
		confeti(donde.add(0, 1, 0), ganador, 30);
		sonar(pista.enMeta(), "aplauso", 1, SoundEvents.PLAYER_LEVELUP);
		for (Apuesta a : APUESTAS) {
			if (a.jugada == null) {
				continue; // Se marchó y ya se le pagó.
			}
			a.jugada.pagar();
			a.jugada = null;
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(a.quien);
			if (j != null) {
				String que = a.recibe > 0 ? "&fGana &e" + CERDOS.get(ganador) + "&f: recibes &e¤" + a.recibe : "&fGana &e" + CERDOS.get(ganador) + "&f. " + CERDOS.get(a.cerdo) + " llega " + puesto(a.cerdo) + ".º";
				if (cerca(j)) {
					j.sendSystemMessage(Texto.de(que), true);
				} else {
					j.sendSystemMessage(Texto.aviso(que + (a.recibe > 0 ? "&f." : "")));
				}
				if (a.recibe > 0) {
					Suerte.cuenta(a.recibe, 1.1F, j.position().add(0, 2.5, 0), Globo.GIRA);
				}
				SonidoSuerte.sonar(j.position(), a.quien, "mesas." + (a.recibe > 0 ? "gana" : "pierde"), 0.9F, 1, a.recibe > 0 ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_BASS.value(), 8, 0);
			}
			Casino.premio(a.quien, JUEGO, a.recibe - a.monedas, donde, Globo.GIRA);
		}
		for (ServerPlayer j : cerca) {
			if (de(j.getUUID()) == null) {
				j.sendSystemMessage(Texto.de("&f¡Gana &e" + CERDOS.get(ganador) + "&f!"), true);
			}
		}
		// Ya se puede apostar en la siguiente.
		APUESTAS.clear();
		repartir();
		numerar(pista);
		anunciar();
		menus().forEach(m -> m.seguir("Gana " + CERDOS.get(ganador) + ". ¿Y en la próxima?", false));
	}

	private static int puesto(int cerdo) {
		return (int) IntStream.range(0, LLEGA.length).filter(i -> LLEGA[i] < LLEGA[cerdo]).count() + 1;
	}

	private static void sonar(Vec3 p, String cual, float volumen, SoundEvent siNo) {
		SonidoSuerte.sonar(p, null, "mesas." + cual, volumen * (apostada ? 1 : 0.6F), 1, siNo, 28, 1);
	}
}
