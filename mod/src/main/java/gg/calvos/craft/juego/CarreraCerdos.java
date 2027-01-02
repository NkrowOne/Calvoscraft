package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Globo;
import gg.calvos.craft.ciudad.GuionCerdo;
import gg.calvos.craft.ciudad.MarcadorCarrera;
import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.SonidoSuerte;
import gg.calvos.craft.red.CarreraPayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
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
 * Al acabar la cuenta atrás se sortea el ganador y se escribe todo lo que va a pasar hasta que vuelven del podio, en un {@link GuionCerdo} por cerdo. Para la siguiente se puede apostar desde que hay ganador.
 * Lo que se ve está en {@link MesasCasino.Pista}, {@link MarcadorCarrera} y {@link TiraCarrera}, y las apuestas, en {@link MenuCarrera} o, con el modpack, en {@link VentanaCarrera}. Lo que devuelve lo comprueba herramientas/pruebas/mesas.py.
 */
final class CarreraCerdos {
	static final List<String> CERDOS = List.of("Torrezno", "Salchichón", "Doña Panceta", "Lomo Plateado", "Secreto Ibérico", "Butifarra");
	/** Lo que se cuenta de cada uno en la taquilla, en dos renglones. No dice nada de lo que corre: eso cambia en cada carrera. */
	static final String[][] LEMAS = {{"Crujiente por fuera", "y con muy mala leche."}, {"Curado al aire.", "Corre que se las pela."}, {"No corre sin pintarse", "antes los labios."}, {"El más cachas de la pocilga.", "Y lo sabe."}, {"Nadie sabe qué trama.", "Ni su madre."}, {"Lo da todo en la pista,", "menos la receta."}};
	/** Lo que se recibe por cada moneda, contando la apuesta, y cuántas carreras de cada mil gana quien paga eso. */
	static final int[] PAGAN = {3, 4, 5, 7, 9, 14}, GANAN = {300, 225, 180, 130, 100, 65};
	private static final String JUEGO = "Carrera de cerdos";
	/** En tics: lo que hay entre una carrera y otra, sin contar el podio, y lo que se espera si alguien ha apostado y ya no queda nadie eligiendo: menos si todos están ya en la pista. Lo último, sin apuestas: así quien elige no se encuentra de pronto con la salida. */
	private static final int ESPERA = 25 * 20, LISTOS = 12 * 20, EN_PISTA = 8 * 20, CIERRE = CarreraPayload.CIERRE;
	private static final int SALE = 40, CORRE = 260, ENSENA = 17 * 20;
	/** Hasta dónde se cuenta a quien está junto a la taquilla y a qué distancia se fijan en alguien los cerdos que esperan. */
	private static final double LEJOS = 8, MIRAN = 7;
	/** Cuántas veces cambia de ritmo cada cerdo, cada cuántos bloques se apunta por dónde va y entre cuántas carreras se elige la más reñida. */
	private static final int TRAMOS = 8, INTENTOS = 16;
	private static final double PASO = 0.25;
	/** Lo que tarda en levantarse el que se lleva una valla por delante. */
	private static final int LEVANTARSE = 16;
	/** Lo que dura escarbar antes de salir. */
	private static final int PREPARA = 28;
	/** Lo que tardan en darse la vuelta en su cajón, en parar después de la meta y en saltar al podio. */
	private static final int SE_GIRA = 15, FRENA = 24, SALTO = 16;
	/** Lo que dura celebrarlo, lo que pasa entre uno y otro al subir al podio y al bajar, y lo que está arriba el ganador. */
	private static final int CELEBRA = 48, SUBEN_CADA = 12, BAJAN_CADA = 6, ARRIBA = 2 * CELEBRA;
	/** Con el resultado puesto: cuándo se levantan los que se han sentado al perder y cuándo han llegado ya todos. */
	private static final int SE_LEVANTAN = 200, LLEGAN = 48;
	/** Cuántos ganadores se recuerdan. */
	static final int RECIENTES = 6;
	private static final List<Integer> CERDOS_EN_ORDEN = IntStream.range(0, CERDOS.size()).boxed().toList();
	/** El color de cada calle: los de herramientas/cerdos.py. */
	static final int[] COLORES = {0xD63434, 0x3868E0, 0xF4C630, 0x70C43C, 0xF08228, 0x964ACE};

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

		int recibe() {
			return this.recibe;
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
	/** Lo que hace cada uno desde la salida, y cuándo saltan al podio los tres primeros y cuándo bajan, con el resultado puesto. */
	private static final GuionCerdo[] GUION = new GuionCerdo[CERDOS.size()];
	private static final int[] SUBEN = new int[3];
	private static int bajan;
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

	/** Los tics que faltan para que salgan, o 0 si ya corren. */
	static int faltan() {
		return fase == Fase.APUESTAS ? t : fase == Fase.RESULTADO ? ENSENA - t + ESPERA : 0;
	}

	/** Lo mismo, en segundos. */
	static int segundos() {
		return (faltan() + 19) / 20;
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

	static List<Apuesta> apuestas() {
		return List.copyOf(APUESTAS);
	}

	/** Por dónde va cada uno, en milésimas de lo que hay hasta la meta. */
	static List<Integer> milesimas() {
		double meta = MesasCasino.pista().hastaMeta();
		return Arrays.stream(VA).mapToObj(s -> (int) Math.round(1000 * Math.max(0, s) / meta)).toList();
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
			VentanaCarrera.contar();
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
			case RESULTADO -> t < bajan ? "&f¡Gana &e" + CERDOS.get(ganador) + "&f!" : faltan;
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
		Arrays.fill(VA, 0);
		for (int i = 0; i < VA.length; i++) {
			pista.manchar(i, false);
			pista.mover(i, -MesasCasino.Pista.MEDIA);
			pista.hacer(i, null, 1);
		}
		pista.sentar();
		pista.sinNumeros();
		anunciar();
		mostrar();
		VentanaCarrera.contar();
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
		escribir(MesasCasino.pista());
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

	/** En qué tic de la carrera pasa ese cerdo por ahí. Donde tropieza, al llegar. */
	private static double cuando(int c, double s) {
		int k = Math.min((int) (s / PASO), plan[c].length - 2);
		boolean cae = tropieza[c] > 0 && k * PASO <= tropieza[c] && (k + 1) * PASO > tropieza[c];
		return plan[c][k] + (s / PASO - k) * (plan[c][k + 1] - plan[c][k] - (cae ? LEVANTARSE : 0));
	}

	/** Lo que lleva recorrido ese cerdo en ese tic de la carrera; pasada la meta, frena hasta parar en su cajón. */
	private static double va(int c, int tic) {
		if (tic <= LLEGA[c]) {
			return recorrido(plan[c], tic);
		}
		double meta = MesasCasino.pista().hastaMeta(), queda = Math.max(0, 1 - (double) (tic - LLEGA[c]) / FRENA);
		return meta + (MesasCasino.pista().hastaCasa() - meta) * (1 - queda * queda);
	}

	/** Los cerdos en el orden en el que llegan. */
	private static List<Integer> llegada() {
		return IntStream.range(0, LLEGA.length).boxed().sorted(Comparator.comparingInt(c -> LLEGA[c])).toList();
	}

	/** Escribe lo que hace cada uno hasta que vuelve a su cajón. Al podio sube primero el tercero y, al final, el ganador; los que se quedan sin podio se sientan. */
	private static void escribir(MesasCasino.Pista pista) {
		int meta = SALE + CORRE, fin = meta + ENSENA;
		for (int i = 0; i < GUION.length; i++) {
			int c = i;
			GuionCerdo g = GUION[c] = new GuionCerdo(pista, c, fin);
			g.hasta(c + 1).gira(0.5, SE_GIRA); // cada uno a su aire
			g.hace(g.va(), SALE + GuionCerdo.RETRASO, "prepara", (float) PREPARA / (SALE - g.va()));
			g.hasta(SALE).carrera(s -> cuando(c, s), tic -> va(c, (int) tic), LLEGA[c] + FRENA, tropieza[c], LEVANTARSE);
		}
		List<Integer> orden = llegada();
		int sube = 0, vuelta = 0;
		for (int k = 2; k >= 0; k--) {
			GuionCerdo g = GUION[orden.get(k)];
			int tarda = g.alPodio(k), espera = k == 0 ? CELEBRA : 0;
			sube = Math.max(sube + SUBEN_CADA, g.va() + SE_GIRA + espera + tarda);
			int sale = sube - tarda;
			if (k == 0) { // Mientras suben los otros, lo celebra de cara a la grada.
				int media = SE_GIRA / 2, libre = sale - media - g.va() - media;
				g.gira(0.25, media).hace(g.va(), g.va() + libre, "celebra", (float) CELEBRA * Math.max(1, Math.round((float) libre / CELEBRA)) / libre);
				g.hasta(sale - media).gira(0.5, media);
			} else {
				g.sigue(g.va(), sale - SE_GIRA, orden.getFirst()).hasta(sale - SE_GIRA).gira(0.5, SE_GIRA);
			}
			int arriba = g.sube(k, sube, SALTO);
			SUBEN[k] = sube - meta;
			g.hace(arriba, k == 0 ? fin : arriba + CELEBRA, "celebra", 1);
			vuelta = Math.max(vuelta, SALTO + g.aCasa(k));
		}
		bajan = Math.min(SUBEN[0] + SALTO + ARRIBA, ENSENA - vuelta - 2 * BAJAN_CADA - 2);
		for (int k = 0; k < orden.size(); k++) {
			GuionCerdo g = GUION[orden.get(k)];
			if (k > 2) {
				g.gira(0.5, SE_GIRA).hace(g.va(), meta + SE_LEVANTAN + 12 * k, "pierde", 1);
				g.sigue(meta + SE_LEVANTAN + 12 * k, fin, orden.getFirst()).hasta(fin - 2 * SE_GIRA + 4 * (k - 3)).gira(1, SE_GIRA);
			} else { // Baja primero el que tiene el paso más corto.
				int baja = meta + bajan + BAJAN_CADA * (k == 1 ? 0 : k == 0 ? 1 : 2);
				g.sigue(k == 0 ? fin : g.va() + CELEBRA, baja, orden.getFirst()).hace(baja, fin, null, 1).hasta(baja).baja(k, SALTO);
			}
		}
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
			VentanaCarrera.repasar();
			pista.vestir();
		}
		if (!cerca.isEmpty() && (fase == Fase.LIBRE || fase == Fase.APUESTAS)) {
			esperar(pista, reloj);
		}
		avanzar(pista);
		pista.tick();
		pista.apuntar(s, reloj);
	}

	private static void avanzar(MesasCasino.Pista pista) {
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
						VentanaCarrera.decir(VentanaCarrera.saludo());
						decir("&e&lApuestas cerradas");
						Suerte.sonar(pista.enTaquilla(), SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, 0.9F);
					}
					menus().forEach(MenuCarrera::reloj);
					VentanaCarrera.contar();
					if (t > CIERRE && !APUESTAS.isEmpty() && !VentanaCarrera.eligiendo() && menus().stream().allMatch(m -> de(m.jugador.getUUID()) != null || !m.atento())) {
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
					VentanaCarrera.decir("¡Preparados!");
					decir("&e&l¡Preparados!");
					sonar(pista.enSalida(), "trompeta", 1, SoundEvents.NOTE_BLOCK_BIT.value());
				}
			}
			case SALIDA -> {
				actuar(pista, ++t);
				if (t >= SALE) {
					fase = Fase.CARRERA;
					t = hasta = 0;
					primero = -1;
					Arrays.fill(CAMINO, true);
					pista.numerar(marcado = clasificacion());
					anunciar();
					VentanaCarrera.contar();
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
					VentanaCarrera.contar();
				}
				if (t % 20 == 0 || t % MarcadorCarrera.PASO == 0 && t < LLEGAN) {
					numerar(pista);
				}
				if (t >= ENSENA) {
					recoger();
				}
			}
		}
	}

	/** Mientras no hay carrera, miran a quien tengan cerca y, de vez en cuando, uno brinca, escarba o gruñe. */
	private static void esperar(MesasCasino.Pista pista, int reloj) {
		if (reloj % 10 == 0) {
			for (int c = 0; c < VA.length; c++) {
				Vec3 p = pista.donde(c);
				pista.mirar(c, cerca.stream().filter(j -> !j.isSpectator() && !j.isInvisible() && j.position().closerThan(p, MIRAN)).min(Comparator.comparingDouble(j -> j.distanceToSqr(p))).orElse(null));
			}
		}
		int turno = reloj / 70, k = reloj % 70, c = Math.floorMod(turno * 5 + reloj / 420, VA.length);
		if (k == 0 && turno % 3 < 2) {
			pista.una(c, turno % 3 == 0 ? "brinca" : "prepara");
		} else if (k == 2 && turno % 2 == 0) {
			Suerte.sonar(pista.donde(c), Suerte.de("pig"), 0.45F, 0.85F + 0.08F * c);
		}
	}

	private static final ParticleOptions TIERRA = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState()), BARRO = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState());

	private static void polvo(Vec3 p, ParticleOptions que, int cuantas, double ancho) {
		CalvosCraft.servidor().overworld().sendParticles(que, p.x, p.y + 0.15, p.z, cuantas, ancho, 0.08, ancho, 0.05);
	}

	/** Cada cerdo hace lo que pone en su guion. Lo que levanta del suelo y cómo suena va con sus pisadas. @param tic desde que se cierran las apuestas */
	private static void actuar(MesasCasino.Pista pista, int tic) {
		for (int c = 0; c < VA.length; c++) {
			GuionCerdo g = GUION[c];
			VA[c] = tic <= SALE ? 0 : va(c, tic - SALE);
			g.poner(tic);
			Vec3 p = pista.donde(c);
			if (g.toca(tic, "barro", "chapotea") || g.toca(tic, "barro", "chapotea2")) {
				polvo(p, BARRO, 9, 0.3);
				Suerte.sonar(p, SoundEvents.MUD_STEP, 0.7F, 0.8F + 0.1F * (c % 3));
				if (VA[c] > 14) { // Ya lo ha pisado un rato.
					pista.manchar(c, true);
				}
			} else if (g.toca(tic, "tropieza", "golpe")) {
				polvo(p, ParticleTypes.CRIT, 12, 0.35);
				polvo(p, TIERRA, 14, 0.4);
				Suerte.sonar(p, SoundEvents.WOOD_BREAK, 0.9F, 0.8F);
				Suerte.sonar(p, Suerte.de("pig"), 1, 1.5F);
				contar(una(TROPIEZA, c, c), 34);
			} else if (g.toca(tic, "prepara", "escarba") || g.toca(tic, "prepara", "escarba2") || g.toca(tic, "salta", "aterriza") && pista.pisa(c)) {
				polvo(p, TIERRA, 5, 0.3);
			} else if (g.corre(tic) && !pista.enBarro(VA[c]) && (tic + 2 * c) % 12 == 0) {
				polvo(p, TIERRA, 2, 0.2);
			}
		}
	}

	private static void correr(MesasCasino.Pista pista) {
		actuar(pista, SALE + ++t);
		List<Integer> van = clasificacion();
		if (t % 16 == 1) {
			sonar(pista.donde(van.getFirst()), "galope", 0.8F, SoundEvents.PIG_STEP.value());
		}
		pista.animar(t, (double) t / CORRE);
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
		if (fase == Fase.CARRERA || t < LLEGAN) {
			VentanaCarrera.contar();
		}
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
		VentanaCarrera.narrar(frase.replaceAll("&[0-9a-fl]", ""));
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

	/** Los demás terminan de llegar; después, los tres primeros suben al podio, el tercero antes, y vuelven a su cajón. */
	private static void celebrar(MesasCasino.Pista pista, int tic) {
		int ahora = SALE + CORRE + tic;
		actuar(pista, ahora);
		if (tic < bajan) {
			pista.animar(tic, 1 - 0.6 * tic / bajan);
		} else if (tic == bajan) {
			pista.sentar();
			pista.sinNumeros();
		}
		List<Integer> orden = llegada();
		for (int k = 0; k < orden.size(); k++) {
			int c = orden.get(k);
			GuionCerdo g = GUION[c];
			Vec3 p = pista.donde(c);
			if (g.toca(ahora, "pierde", "suspira")) {
				Suerte.sonar(p, Suerte.de("pig"), 0.7F, 0.6F + 0.05F * k);
			} else if (k == 0 && g.toca(ahora, "celebra", "de_manos")) {
				Suerte.sonar(p, Suerte.de("pig"), 0.8F, 1.35F);
			} else if (k < 3 && tic == SUBEN[k]) {
				Suerte.sonar(p, SoundEvents.SLIME_JUMP, 0.6F, 1.2F - 0.15F * k);
			} else if (k < 3 && tic > SUBEN[k] && tic < bajan && g.toca(ahora, "salta", "aterriza")) {
				Suerte.sonar(p, Suerte.de("pig"), 0.9F, 1.3F - 0.2F * k);
				confeti(p.add(0, 1.2, 0), c, k == 0 ? 40 : 14);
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
		List<Apuesta> estas = List.copyOf(APUESTAS);
		APUESTAS.clear();
		repartir();
		String frase = "Gana " + CERDOS.get(ganador) + ". ¿Y en la próxima?";
		VentanaCarrera.acabar(frase, estas);
		numerar(pista);
		anunciar();
		menus().forEach(m -> m.seguir(frase, false));
	}

	private static int puesto(int cerdo) {
		return (int) IntStream.range(0, LLEGA.length).filter(i -> LLEGA[i] < LLEGA[cerdo]).count() + 1;
	}

	private static void sonar(Vec3 p, String cual, float volumen, SoundEvent siNo) {
		SonidoSuerte.sonar(p, null, "mesas." + cual, volumen * (apostada ? 1 : 0.6F), 1, siNo, 28, 1);
	}
}
