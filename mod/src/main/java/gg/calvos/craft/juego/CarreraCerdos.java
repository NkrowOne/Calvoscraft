package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * La carrera de cerdos del jardín del Casino. Lo que paga cada cerdo cambia en cada carrera. Desde la primera apuesta hay unos segundos; al cerrarse se sortea el ganador y se calcula la carrera entera, con sus adelantamientos.
 * Lo que se ve está en {@link MesasCasino.Pista}, y las apuestas, en {@link MenuCarrera}. Lo que devuelve lo comprueba herramientas/pruebas/mesas.py.
 */
final class CarreraCerdos {
	static final List<String> CERDOS = List.of("Torrezno", "Pata Negra", "Doña Panceta", "Lomo Plateado", "Secreto Ibérico", "Butifarra");
	/** Lo que se recibe por cada moneda, contando la apuesta, y cuántas carreras de cada mil gana quien paga eso. */
	static final int[] PAGAN = {3, 4, 5, 7, 9, 14}, GANAN = {300, 225, 180, 130, 100, 65};
	private static final String JUEGO = "Carrera de cerdos";
	/** En tics: para apostar desde que lo hace el primero, y lo que se espera si ya no queda nadie eligiendo: menos si todos están ya en la pista. */
	private static final int ESPERA = 25 * 20, LISTOS = 12 * 20, EN_PISTA = 4 * 20;
	private static final int SALE = 40, CORRE = 240, SEPARA = 9, ENSENA = 6 * 20;
	private static final double LEJOS = 8;
	/** Cuántas veces cambia de ritmo cada cerdo, y cuánto corre pasada la meta. */
	private static final int TRAMOS = 9;
	private static final double DE_LARGO = 0.09;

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
	/** Por dónde va cada cerdo al acabar cada tramo, y en qué tic llega. */
	private static final double[][] PLAN = new double[CERDOS.size()][TRAMOS + 1];
	private static final int[] LLEGA = new int[CERDOS.size()];
	private static final double[] VA = new double[CERDOS.size()];
	private static MesasCasino.Pista anunciada;

	private CarreraCerdos() {
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		return MesasCasino.pista() != null && MesasCasino.pista().es(p.getX(), p.getY(), p.getZ()) ? MenuCarrera::abrir : null;
	}

	// --- Lo que se sabe ----------------------------------------------------------------------------------------------------------------

	static Fase fase() {
		return fase;
	}

	static int segundos() {
		return fase == Fase.APUESTAS ? (t + 19) / 20 : 0;
	}

	static int paga(int cerdo) {
		return PAGAN[cuotas.get(cerdo)];
	}

	/** Cuántas carreras de cada mil gana. */
	static int gana(int cerdo) {
		return GANAN[cuotas.get(cerdo)];
	}

	static int ganador() {
		return ganador;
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
		if (fase == Fase.RESULTADO) {
			recoger();
		}
		if (fase != Fase.LIBRE && fase != Fase.APUESTAS) {
			return "Ya están corriendo. Espera a la próxima carrera.";
		}
		if (de(j.getUUID()) != null) {
			return "Ya tienes un cerdo en esta carrera.";
		}
		Caja.Jugada jugada = Caja.abrir(j, JUEGO, monedas, monedas);
		if (jugada == null) {
			return "No puedes apostar ¤" + monedas + " ahora.";
		}
		Apuesta a = new Apuesta(j.getUUID(), cerdo, monedas, jugada);
		jugada.alIrse(() -> marcharse(a));
		APUESTAS.add(a);
		if (fase == Fase.LIBRE) {
			fase = Fase.APUESTAS;
			t = ESPERA;
		}
		Suerte.cuenta(-monedas, 0.8F, j.position().add(0, 2.4, 0));
		SonidoSuerte.sonar(j.position(), a.quien, "mesas.fichas", 0.8F, 1, SoundEvents.CHAIN_PLACE, 8, 0.35F);
		return null;
	}

	/** Se ha ido del servidor. Antes de la salida, recupera su apuesta; después, recibe lo que le toque. La caja le paga justo después. */
	private static void marcharse(Apuesta a) {
		a.jugada = null;
		if (fase == Fase.APUESTAS) {
			APUESTAS.remove(a);
			if (APUESTAS.isEmpty()) {
				fase = Fase.LIBRE;
				anunciar();
			}
		} else {
			Casino.premio(a.quien, JUEGO, a.recibe - a.monedas, MesasCasino.pista().enMeta());
		}
	}

	// --- La carrera -----------------------------------------------------------------------------------------------------------------------

	private static void anunciar() {
		int[] pagan = IntStream.range(0, CERDOS.size()).map(CarreraCerdos::paga).toArray();
		String frase = switch (fase) {
			case LIBRE -> "&fApuesta por tu cerdo";
			case APUESTAS -> "&fSalen en &e" + segundos() + " s";
			case SALIDA, CARRERA -> "&eEn carrera";
			case RESULTADO -> "&fGana &e" + CERDOS.get(ganador);
		};
		MesasCasino.pista().anunciar(pagan, frase, fase == Fase.LIBRE || fase == Fase.APUESTAS ? 0 : fase == Fase.RESULTADO ? 2 : 1);
	}

	/** Reparte las cuotas entre los cerdos y los devuelve a sus cajones. */
	private static void recoger() {
		APUESTAS.clear();
		fase = Fase.LIBRE;
		List<Integer> nuevas = new ArrayList<>(IntStream.range(0, PAGAN.length).boxed().toList());
		Collections.shuffle(nuevas, Azar.SORTEO);
		cuotas = List.copyOf(nuevas);
		for (int i = 0; i < VA.length; i++) {
			VA[i] = 0;
			MesasCasino.pista().mover(i, 0, 0);
		}
		anunciar();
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
		// El orden de llegada de los demás, y a cada uno, su carrera: tramos con ritmos distintos que terminan justo en ese tic.
		List<Integer> orden = new ArrayList<>(IntStream.range(0, CERDOS.size()).filter(i -> i != ganador).boxed().toList());
		Collections.shuffle(orden, Azar.SORTEO);
		orden.addFirst(ganador);
		int llega = CORRE;
		for (int c : orden) {
			LLEGA[c] = llega;
			llega += 3 + Azar.SORTEO.nextInt(SEPARA);
			double suma = 0;
			for (int k = 1; k <= TRAMOS; k++) {
				suma += 0.45 + Azar.SORTEO.nextDouble() * 1.3;
				PLAN[c][k] = suma;
			}
			for (int k = 1; k <= TRAMOS; k++) {
				PLAN[c][k] /= suma;
			}
		}
	}

	/** Por dónde va ese cerdo en ese tic: de 0 a 1, y un poco más después de la meta. */
	private static double va(int c, int tic) {
		if (tic >= LLEGA[c]) {
			return 1 + DE_LARGO * (1 - Math.exp(-(tic - LLEGA[c]) / 22.0));
		}
		double u = tic / (double) LLEGA[c] * TRAMOS;
		int k = (int) u;
		double f = u - k;
		return PLAN[c][k] + (PLAN[c][k + 1] - PLAN[c][k]) * f;
	}

	private static List<Integer> clasificacion() {
		return IntStream.range(0, CERDOS.size()).boxed().sorted((a, b) -> LLEGA[a] <= t && LLEGA[b] <= t ? LLEGA[a] - LLEGA[b] : Double.compare(VA[b], VA[a])).toList();
	}

	static void tick(MinecraftServer s) {
		MesasCasino.Pista pista = MesasCasino.pista();
		if (pista == null) {
			return;
		}
		if (pista != anunciada) {
			anunciada = pista;
			recoger();
		}
		switch (fase) {
			case LIBRE -> {
			}
			case APUESTAS -> {
				if (t % 20 == 0) {
					anunciar();
					menus().forEach(MenuCarrera::reloj);
					decir("&fSalen en &e" + (t == 20 ? "1 segundo" : t / 20 + " segundos") + (t > 5 * 20 ? "&f. Se ve desde el jardín." : ""));
					if (menus().stream().allMatch(m -> de(m.jugador.getUUID()) != null || !m.atento())) {
						t = Math.min(t, APUESTAS.stream().map(a -> CalvosCraft.servidor().getPlayerList().getPlayer(a.quien)).allMatch(j -> j == null || pista.mira(j)) ? EN_PISTA : LISTOS);
					}
				}
				if (--t <= 0) {
					sortear();
					fase = Fase.SALIDA;
					t = 0;
					anunciar();
					menus().forEach(m -> m.seguir("Se acabaron las apuestas. Sal al jardín a verlos.", false));
					decir("&e&l¡Preparados!");
					sonar(pista.enSalida(), "trompeta", 1, SoundEvents.NOTE_BLOCK_BIT.value());
				}
			}
			case SALIDA -> {
				if (++t >= SALE) {
					fase = Fase.CARRERA;
					t = 0;
					sonar(pista.enSalida(), "salida", 1, SoundEvents.FIREWORK_ROCKET_LAUNCH);
				}
			}
			case CARRERA -> correr(pista);
			case RESULTADO -> {
				avanzar(pista, CORRE + ++t);
				if (t >= ENSENA) {
					recoger();
				}
			}
		}
	}

	private static void avanzar(MesasCasino.Pista pista, int tic) {
		for (int c = 0; c < VA.length; c++) {
			double antes = VA[c];
			VA[c] = va(c, tic);
			// Al galope da un salto por cada zancada, más alto cuanto más corre; el azar de cada uno solo cambia el compás.
			double salta = Math.min(0.32, (VA[c] - antes) * 55) * Math.abs(Math.sin((tic + 5 * c) * 0.55));
			pista.mover(c, VA[c], VA[c] - antes < 0.0002 ? 0 : salta);
		}
	}

	private static void correr(MesasCasino.Pista pista) {
		avanzar(pista, ++t);
		Vec3 cabeza = pista.donde(clasificacion().getFirst());
		if (t % 16 == 1) {
			sonar(cabeza, "galope", 0.8F, SoundEvents.PIG_STEP.value());
		}
		if (t % 50 == 25) {
			Suerte.sonar(cabeza, Suerte.de("pig"), 0.8F, 1.15F);
		}
		if (t % 10 == 0) {
			List<Integer> van = clasificacion();
			for (Apuesta a : APUESTAS) {
				ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(a.quien);
				if (j != null && cerca(j)) {
					j.sendSystemMessage(Texto.de("&f" + CERDOS.get(a.cerdo) + " va &e" + (van.indexOf(a.cerdo) + 1) + ".º"), true);
				}
			}
		}
		if (t >= CORRE) {
			resolver(pista);
		}
	}

	private static void decir(String texto) {
		for (Apuesta a : APUESTAS) {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(a.quien);
			if (j != null && cerca(j)) {
				j.sendSystemMessage(Texto.de(texto), true);
			}
		}
	}

	private static void resolver(MesasCasino.Pista pista) {
		fase = Fase.RESULTADO;
		t = 0;
		anunciar();
		Vec3 donde = pista.donde(ganador);
		Suerte.cartel(CalvosCraft.servidor().overworld(), "&e&l" + CERDOS.get(ganador) + "\n&f×" + paga(ganador), 1.2F, donde.add(0, 1.9, 0));
		CalvosCraft.servidor().overworld().sendParticles(ParticleTypes.WAX_ON, donde.x, donde.y + 1, donde.z, 24, 0.7, 0.5, 0.7, 1);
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
					Suerte.cuenta(a.recibe, 1.1F, j.position().add(0, 2.5, 0));
				}
				SonidoSuerte.sonar(j.position(), a.quien, "mesas." + (a.recibe > 0 ? "gana" : "pierde"), 0.9F, 1, a.recibe > 0 ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_BASS.value(), 8, 0);
			}
			Casino.premio(a.quien, JUEGO, a.recibe - a.monedas, donde);
		}
		menus().forEach(m -> m.seguir("Gana " + CERDOS.get(ganador) + ". ¿Y en la próxima?", false));
	}

	private static int puesto(int cerdo) {
		return (int) IntStream.range(0, LLEGA.length).filter(i -> LLEGA[i] < LLEGA[cerdo]).count() + 1;
	}

	private static void sonar(Vec3 p, String cual, float volumen, SoundEvent siNo) {
		SonidoSuerte.sonar(p, null, "mesas." + cual, volumen, 1, siNo, 28, 1);
	}
}
