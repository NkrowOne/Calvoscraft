package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.SonidoSuerte;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * Las mesas de Veintiuna del Casino. Juegan hasta cinco a la vez contra el crupier: todos apuestan, se reparte, cada uno decide lo suyo al mismo tiempo y al final juega el crupier.
 * Las cartas del crupier se sacan al repartir, aunque se enseñen después: así, si alguien se marcha a mitad, su mano se resuelve como si se plantara.
 * Lo que se ve en la mesa está en {@link MesasCasino.Mesa}, y el menú, en {@link MenuVeintiuna} o, con el modpack, en {@link VentanaVeintiuna}. Lo que devuelve lo comprueba herramientas/pruebas/mesas.py.
 */
final class Veintiuna {
	static final int SE_PLANTA = 17, TOPE = 21;
	private static final int BARAJAS = 6;
	/** Veintiuna con dos cartas gana seis monedas por cada cinco apostadas. */
	private static final int SEIS = 6, CINCO = 5;
	private static final String JUEGO = "Veintiuna";
	/** En tics: para apostar desde que lo hace el primero, lo que se espera si ya no falta nadie, para decidir, entre carta y carta, y para ver el resultado. */
	private static final int ESPERA = 12 * 20, LISTOS = 16, DECIDE = 25 * 20, REPARTE = 8, DESCUBRE = 17, ENSENA = 5 * 20;
	private static final double LEJOS = 7;

	enum Fase { LIBRE, APUESTAS, REPARTO, TURNO, CRUPIER, RESULTADO }

	static final class Puesto {
		final UUID quien;
		/** Null cuando ya se le ha pagado. */
		Caja.Jugada jugada;
		int apuesta;
		final List<Integer> mano = new ArrayList<>();
		/** Las cartas que ya se ven. */
		int vistas;
		boolean hecho;
		/** Lo que recibe, contando su apuesta; -1 mientras no se sepa. */
		int recibe = -1;

		private Puesto(UUID quien, Caja.Jugada jugada, int apuesta) {
			this.quien = quien;
			this.jugada = jugada;
			this.apuesta = apuesta;
		}

		List<Integer> alaVista() {
			return this.mano.subList(0, this.vistas);
		}

		boolean natural() {
			return this.mano.size() == 2 && suma(this.mano) == TOPE;
		}
	}

	/** Por dónde ve la mesa cada uno: su menú o, con el modpack, su ventana. */
	interface Mirada {
		ServerPlayer quien();

		String frase();

		/** Ha cambiado algo. @param importa si tiene que hacer algo */
		void seguir(String frase, boolean importa);

		void reloj();

		/** Si se le espera. */
		boolean atento();
	}

	private static final List<Partida> PARTIDAS = new ArrayList<>();

	private Veintiuna() {
	}

	private static List<Partida> partidas() {
		if (PARTIDAS.size() != MesasCasino.mesas().size()) {
			PARTIDAS.clear();
			for (int i = 0; i < MesasCasino.mesas().size(); i++) {
				PARTIDAS.add(new Partida(i, MesasCasino.mesas().get(i)));
			}
		}
		return PARTIDAS;
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		for (Partida q : partidas()) {
			if (q.mesa.es(p.getX(), p.getY(), p.getZ())) {
				return j -> MenuVeintiuna.abrir(j, q);
			}
		}
		return null;
	}

	/** Al hablar con quien reparte en esa mesa. */
	static void abrir(ServerPlayer j, int mesa) {
		MenuVeintiuna.abrir(j, partidas().get(mesa));
	}

	static void tick(MinecraftServer s) {
		partidas().forEach(Partida::tick);
	}

	// --- Las reglas ---------------------------------------------------------------------------------------------------------------

	/** Lo que vale una mano: el as cuenta once si no se pasa. */
	static int suma(List<Integer> cartas) {
		int n = 0;
		boolean as = false;
		for (int c : cartas) {
			int v = c % 13 + 1;
			n += Math.min(10, v);
			as |= v == 1;
		}
		return as && n + 10 <= TOPE ? n + 10 : n;
	}

	/** Lo que se recibe con veintiuna de salida. */
	static int natural(int apuesta) {
		return apuesta + apuesta * SEIS / CINCO;
	}

	/** Lo que recibe por esa mano, contando su apuesta. */
	static int paga(List<Integer> mano, List<Integer> crupier, int apuesta) {
		int suya = suma(mano), otra = suma(crupier);
		boolean natural = mano.size() == 2 && suya == TOPE, delCrupier = crupier.size() == 2 && otra == TOPE;
		if (suya > TOPE) {
			return 0;
		}
		if (natural || delCrupier) {
			return natural && delCrupier ? apuesta : natural ? natural(apuesta) : 0;
		}
		return otra > TOPE || suya > otra ? 2 * apuesta : suya == otra ? apuesta : 0;
	}

	// --- Una mesa -----------------------------------------------------------------------------------------------------------------

	static final class Partida {
		final int cual;
		final MesasCasino.Mesa mesa;
		Fase fase = Fase.LIBRE;
		/** Los tics que lleva o que le quedan a la fase. */
		private int t;
		final Puesto[] puestos = new Puesto[MesasCasino.SITIOS];
		/** Todas las del crupier, también las que aún no se ven, y las que se ven. */
		private final List<Integer> crupier = new ArrayList<>();
		private int vistas;
		private boolean destapada;
		private final List<Integer> mazo = new ArrayList<>();

		private Partida(int cual, MesasCasino.Mesa mesa) {
			this.cual = cual;
			this.mesa = mesa;
		}

		String quien() {
			String quien = Vecinos.nombreDe(MesasCasino.VEINTIUNA_DE + this.cual);
			return quien == null ? "La casa" : quien;
		}

		Puesto de(UUID id) {
			for (Puesto p : this.puestos) {
				if (p != null && p.quien.equals(id)) {
					return p;
				}
			}
			return null;
		}

		int segundos() {
			return this.fase == Fase.APUESTAS || this.fase == Fase.TURNO ? (this.t + 19) / 20 : 0;
		}

		/** Las cartas del crupier como están en la mesa. */
		List<Integer> delCrupier() {
			List<Integer> l = new ArrayList<>(this.crupier.subList(0, this.vistas));
			if (l.size() > 1 && !this.destapada) {
				l.set(1, MesasCasino.TAPADA);
			}
			return l;
		}

		private List<Puesto> sentados() {
			List<Puesto> l = new ArrayList<>();
			for (Puesto p : this.puestos) {
				if (p != null) {
					l.add(p);
				}
			}
			return l;
		}

		/** Quien tiene delante esta mesa. */
		private List<Mirada> miran() {
			List<Mirada> l = new ArrayList<>(VentanaVeintiuna.de(this));
			MenuMesa.abiertos(MenuVeintiuna.class).stream().filter(m -> m.partida == this).forEach(l::add);
			return l;
		}

		private void avisar(String frase) {
			this.miran().forEach(m -> m.seguir(frase, false));
		}

		/** Los tics que quedan para apostar o para decidir. */
		int quedan() {
			return this.fase == Fase.APUESTAS || this.fase == Fase.TURNO ? Math.max(0, this.t) : 0;
		}

		/** Si puede apostar ahora. @param mio el suyo, o null */
		boolean admite(Puesto mio) {
			return this.fase == Fase.LIBRE || this.fase == Fase.APUESTAS && mio == null || this.repite(mio);
		}

		// --- Lo que hace cada jugador ------------------------------------------------------------------------------------------------

		boolean cerca(ServerPlayer j) {
			return this.mesa.centro().distanceTo(j.position()) < LEJOS;
		}

		/** Si juega solo, no hace falta esperar a que se recoja la mesa. */
		boolean repite(Puesto p) {
			return this.fase == Fase.RESULTADO && p != null && this.sentados().size() == 1;
		}

		/** @return null si está hecho, o por qué no */
		String apostar(ServerPlayer j, int cuanto) {
			if (!this.cerca(j)) {
				return "Acércate a la mesa para apostar.";
			}
			Puesto antes = this.de(j.getUUID());
			if (this.repite(antes)) {
				this.recoger();
				antes = null;
			}
			if (antes != null || this.fase != Fase.LIBRE && this.fase != Fase.APUESTAS) {
				return antes != null && this.fase == Fase.APUESTAS ? "Ya has apostado. Enseguida reparto." : "Espera a que termine esta ronda.";
			}
			boolean[] ocupados = new boolean[this.puestos.length];
			for (int i = 0; i < ocupados.length; i++) {
				ocupados[i] = this.puestos[i] != null;
			}
			int sitio = this.mesa.cercano(j, ocupados);
			if (sitio < 0) {
				return "La mesa está completa. Prueba en otra.";
			}
			String no = Suerte.impide(j, cuanto);
			if (no != null) {
				return no + ".";
			}
			Caja.Jugada jugada = Caja.abrir(j, JUEGO, cuanto, cuanto);
			Puesto p = new Puesto(j.getUUID(), jugada, cuanto);
			jugada.alIrse(() -> this.marcharse(p));
			this.puestos[sitio] = p;
			this.mesa.poner(sitio, List.of(), "&e¤" + cuanto, 0);
			Suerte.cuenta(-cuanto, 0.8F, this.mesa.encima(sitio), this.mesa.rumbo());
			this.sonar(j.getUUID(), "fichas", 0.8F, 1, SoundEvents.CHAIN_PLACE);
			if (this.fase == Fase.LIBRE) {
				this.fase = Fase.APUESTAS;
				this.t = ESPERA;
			}
			this.esperar();
			VentanaVeintiuna.contar(this);
			return null;
		}

		/** Con la apuesta de todos los que están mirando la mesa, no hay por qué esperar más. */
		private void esperar() {
			if (this.miran().stream().allMatch(m -> this.de(m.quien().getUUID()) != null || !m.atento())) {
				this.t = Math.min(this.t, LISTOS);
			}
		}

		private Puesto decide(ServerPlayer j) {
			Puesto p = this.de(j.getUUID());
			return this.fase == Fase.TURNO && p != null && !p.hecho && p.jugada != null ? p : null;
		}

		void pedir(ServerPlayer j) {
			Puesto p = this.decide(j);
			if (p != null) {
				this.otra(p);
			}
		}

		void plantarse(ServerPlayer j) {
			Puesto p = this.decide(j);
			if (p != null) {
				p.hecho = true;
				this.pintar(p);
				this.avisarA(p.quien, "Te plantas con " + suma(p.mano) + ".");
			}
		}

		boolean dobla(ServerPlayer j) {
			Puesto p = this.decide(j);
			return p != null && p.mano.size() == 2;
		}

		void doblar(ServerPlayer j) {
			Puesto p = this.decide(j);
			if (p == null || p.mano.size() != 2) {
				return;
			}
			if (!p.jugada.subir(j, p.apuesta)) {
				Suerte.negar(j);
				this.avisarA(p.quien, Suerte.faltan(j, p.apuesta) + " para doblar. ¿Otra carta?");
			} else {
				p.apuesta *= 2;
				p.hecho = true;
				this.sonar(p.quien, "fichas", 0.8F, 1.1F, SoundEvents.CHAIN_PLACE);
				this.otra(p);
			}
		}

		private void otra(Puesto p) {
			p.mano.add(this.mazo.removeLast());
			p.vistas = p.mano.size();
			int n = suma(p.mano);
			p.hecho |= n >= TOPE;
			this.sonar(p.quien, "carta", 0.8F, 1, SoundEvents.BOOK_PAGE_TURN);
			this.pintar(p);
			this.avisarA(p.quien, n > TOPE ? "Te pasas: " + n + "." : n == TOPE ? "Veintiuna. Mejor, imposible." : p.hecho ? "Doblas y te quedas con " + n + "." : "Tienes " + n + ". ¿Otra carta?");
		}

		private void avisarA(UUID quien, String frase) {
			for (Mirada m : this.miran()) {
				boolean suya = m.quien().getUUID().equals(quien);
				m.seguir(suya ? frase : m.frase(), suya && this.decide(m.quien()) != null);
			}
		}

		/** Se ha ido del servidor: con las cartas repartidas, se planta con lo que tenga; si no, recupera su apuesta. La caja le paga justo después. */
		private void marcharse(Puesto p) {
			if (this.fase == Fase.APUESTAS) {
				for (int i = 0; i < this.puestos.length; i++) {
					if (this.puestos[i] == p) {
						this.puestos[i] = null;
						this.mesa.quitar(i);
					}
				}
				if (this.sentados().isEmpty()) {
					this.fase = Fase.LIBRE;
				}
				VentanaVeintiuna.contar(this);
				return;
			}
			p.hecho = true;
			p.recibe = paga(p.mano, this.crupier, p.apuesta);
			p.jugada.debe(p.recibe);
			Casino.premio(p.quien, JUEGO, p.recibe - p.apuesta, this.mesa.centro(), this.mesa.rumbo());
			p.jugada = null;
		}

		// --- La ronda ---------------------------------------------------------------------------------------------------------------------

		private void repartir() {
			this.mazo.clear();
			for (int i = 0; i < 52 * BARAJAS; i++) {
				this.mazo.add(i % 52);
			}
			for (int i = this.mazo.size() - 1; i > 0; i--) {
				java.util.Collections.swap(this.mazo, i, Azar.SORTEO.nextInt(i + 1));
			}
			this.crupier.clear();
			this.vistas = 0;
			this.destapada = false;
			for (int vuelta = 0; vuelta < 2; vuelta++) {
				this.sentados().forEach(p -> p.mano.add(this.mazo.removeLast()));
				this.crupier.add(this.mazo.removeLast());
			}
			while (suma(this.crupier) < SE_PLANTA) {
				this.crupier.add(this.mazo.removeLast());
			}
			this.fase = Fase.REPARTO;
			this.t = 0;
			this.avisar("No va más. Reparto.");
			this.sonar(null, "baraja", 0.7F, 1, SoundEvents.BOOK_PAGE_TURN);
		}

		private void pintar(Puesto p) {
			for (int i = 0; i < this.puestos.length; i++) {
				if (this.puestos[i] == p) {
					List<Integer> l = p.alaVista();
					int n = suma(l);
					boolean natural = l.size() == 2 && n == TOPE;
					String pie = l.isEmpty() ? "" : natural ? "&6&l21" : n > TOPE ? "&c&l" + n : (p.hecho ? "&a&l" : "&f&l") + n;
					this.mesa.poner(i, l, pie + "  &e¤" + p.apuesta, l.isEmpty() ? 0 : Math.min(n, TOPE + 1));
				}
			}
		}

		private void pintarCrupier() {
			List<Integer> l = this.delCrupier();
			boolean tapada = l.contains(MesasCasino.TAPADA);
			int n = suma(tapada ? l.subList(0, 1) : l);
			this.mesa.poner(MesasCasino.SITIOS, l, n > TOPE ? "&c&l" + n : "&f&l" + n, Math.min(n, TOPE + 1));
		}

		private void tick() {
			int n = this.t;
			if (CalvosCraft.servidor().getTickCount() % 10 == this.cual % 10) {
				VentanaVeintiuna.repasar(this);
			}
			switch (this.fase) {
				case LIBRE -> {
				}
				case APUESTAS -> {
					if (--this.t <= 0) {
						this.repartir();
					} else if (n % 20 == 0) {
						this.miran().forEach(Mirada::reloj);
					}
				}
				case REPARTO -> this.tickReparto(n);
				case TURNO -> {
					if (--this.t <= 0 || this.sentados().stream().allMatch(p -> p.hecho)) {
						this.sentados().forEach(p -> p.hecho = true);
						this.fase = Fase.CRUPIER;
						this.t = 0;
					} else if (n % 20 == 0) {
						this.miran().forEach(Mirada::reloj);
						if (n <= 100) {
							this.sentados().stream().filter(p -> !p.hecho).forEach(p -> this.sonar(p.quien, "reloj", 0.4F, 1, SoundEvents.NOTE_BLOCK_HAT.value()));
						}
					}
				}
				case CRUPIER -> this.tickCrupier(n);
				case RESULTADO -> {
					if (++this.t >= ENSENA) {
						this.recoger();
						this.avisar("¿Otra ronda? Elige tu apuesta.");
					}
				}
			}
		}

		private void tickReparto(int n) {
			this.t++;
			if (n % REPARTE != REPARTE - 1) {
				return;
			}
			List<Puesto> l = this.sentados();
			int paso = n / REPARTE, cuantos = l.size() + 1, vuelta = paso / cuantos, quien = paso % cuantos;
			if (vuelta < 2) {
				if (quien < l.size()) {
					l.get(quien).vistas = vuelta + 1;
					this.pintar(l.get(quien));
				} else {
					this.vistas = vuelta + 1;
					this.pintarCrupier();
				}
				this.sonar(null, "carta", 0.7F, 1 + 0.06F * (paso % 3 - 1), SoundEvents.BOOK_PAGE_TURN);
				this.miran().forEach(m -> m.seguir(m.frase(), false));
				return;
			}
			l.forEach(p -> p.hecho |= p.natural());
			// Con veintiuna de salida, el crupier la enseña ya: nadie apuesta más contra ella.
			boolean suya = this.crupier.size() == 2 && suma(this.crupier) == TOPE;
			this.fase = suya ? Fase.CRUPIER : Fase.TURNO;
			this.t = suya ? 0 : DECIDE;
			if (!suya) {
				for (Mirada m : this.miran()) {
					Puesto p = this.de(m.quien().getUUID());
					m.seguir(p == null ? "Ronda en juego. Mira y aprende." : p.hecho ? "Veintiuna de salida. Qué suerte tienes." : "Tienes " + suma(p.mano) + ". ¿Otra carta?", p != null && !p.hecho);
				}
			}
		}

		private void tickCrupier(int n) {
			this.t++;
			if (n % DESCUBRE != 0) {
				return;
			}
			if (!this.destapada) {
				this.destapada = true;
				this.vistas = 2;
			} else if (this.vistas < this.crupier.size() && this.sentados().stream().anyMatch(p -> suma(p.mano) <= TOPE && !p.natural())) {
				this.vistas++;
			} else {
				this.resolver();
				return;
			}
			this.pintarCrupier();
			this.sonar(null, "carta", 0.8F, 0.94F, SoundEvents.BOOK_PAGE_TURN);
			int suma = suma(this.delCrupier());
			this.avisar(suma > TOPE ? "Me paso con " + suma + "." : "Tengo " + suma + ".");
		}

		private void resolver() {
			this.fase = Fase.RESULTADO;
			this.t = 0;
			for (int i = 0; i < this.puestos.length; i++) {
				Puesto p = this.puestos[i];
				if (p == null || p.jugada == null) {
					continue; // Se marchó y ya se le pagó.
				}
				p.recibe = paga(p.mano, this.crupier, p.apuesta);
				p.jugada.debe(p.recibe);
				p.jugada.pagar();
				p.jugada = null;
				int gana = p.recibe - p.apuesta;
				Vec3 donde = this.mesa.encima(i);
				if (p.recibe > 0) {
					Suerte.cuenta(p.recibe, gana > 0 ? 1.1F : 0.9F, donde, this.mesa.rumbo());
				}
				this.sonar(p.quien, gana > 0 ? p.natural() ? "natural" : "gana" : gana == 0 ? "empate" : "pierde", 0.9F, 1, gana > 0 ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_BASS.value());
				Casino.premio(p.quien, JUEGO, gana, donde, this.mesa.rumbo());
				ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(p.quien);
				if (j != null && MenuMesa.de(j, MenuVeintiuna.class) == null && !VentanaVeintiuna.abierta(j.getUUID())) {
					j.sendSystemMessage(Texto.de(gana > 0 ? "&aGanas &e¤" + gana + " &aen la Veintiuna" : gana == 0 ? "&fEmpate: recuperas tus &e¤" + p.apuesta : "&7Gana " + this.quien()), true);
				}
			}
			for (Mirada m : this.miran()) {
				Puesto p = this.de(m.quien().getUUID());
				m.seguir(p == null ? "Ronda terminada. Enseguida empieza otra." : p.recibe > p.apuesta ? p.natural() ? "Veintiuna. Aquí tienes, y no te acostumbres." : "Tuya es. Disfrútala, que dura poco." : p.recibe == p.apuesta ? "Empate. Nadie se ha hecho daño." : "La casa gana. A mí no me mires así.", p != null);
			}
		}

		private void recoger() {
			for (int i = 0; i < this.puestos.length; i++) {
				this.puestos[i] = null;
				this.mesa.quitar(i);
			}
			this.mesa.quitar(MesasCasino.SITIOS);
			this.crupier.clear();
			this.vistas = 0;
			this.fase = Fase.LIBRE;
		}

		private void sonar(UUID quien, String cual, float volumen, float tono, SoundEvent siNo) {
			// Lo que es de toda la mesa lo oye entero quien esté jugando en ella.
			SonidoSuerte.sonar(this.mesa.centro(), quien, "mesas." + cual, volumen, tono, siNo, 10, quien == null ? 1 : 0.35F);
		}
	}
}
