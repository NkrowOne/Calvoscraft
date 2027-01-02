package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Globo;
import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * La ruleta del Casino, con un solo cero. Todos apuestan a la misma bola: desde la primera apuesta hay unos segundos, y al cerrarse se sortea el número y la bola para donde ha salido.
 * Lo que se ve está en {@link MesasCasino.Plato}, y el tapete en el que se apuesta, en {@link MenuRuleta}. Lo que devuelve lo comprueba herramientas/pruebas/mesas.py.
 */
final class MesaRuleta {
	/** Los números del plato, en el sentido de las agujas del reloj. */
	static final List<Integer> ORDEN = List.of(0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26);
	static final Set<Integer> ROJOS = Set.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);
	/** Las casillas: del 0 al 36, los números; después, las tres docenas y las cuatro sencillas. */
	static final int DOCENA = 37, PAR = 40, ROJO = 41, NEGRO = 42, IMPAR = 43, CASILLAS = 44;
	/** Lo más que se puede poner en una casilla y en una tirada. */
	static final int POR_CASILLA = 100, POR_TIRADA = 500;
	private static final int PAGA_NUMERO = 36, PAGA_DOCENA = 3, PAGA_SENCILLA = 2;
	private static final String JUEGO = "Ruleta";
	/** En tics: para apostar desde que lo hace el primero, lo que se espera si ya no queda nadie eligiendo, y lo que se ve el resultado. */
	private static final int ESPERA = 20 * 20, LISTOS = 15, ENSENA = 5 * 20;
	private static final double LEJOS = 8;
	private static final int RECIENTES = 8;

	enum Fase { LIBRE, APUESTAS, GIRA, RESULTADO }

	static final class Apuesta {
		final UUID quien;
		/** Null cuando ya se le ha pagado. */
		private Caja.Jugada jugada;
		final int[] pone = new int[CASILLAS];
		int recibe;

		private Apuesta(UUID quien, Caja.Jugada jugada) {
			this.quien = quien;
			this.jugada = jugada;
		}

		int total() {
			return suma(this.pone);
		}
	}

	/** Lo que puso cada uno la última vez, para repetirlo. */
	private static final Map<UUID, int[]> ULTIMAS = new HashMap<>();
	private static final List<Partida> PARTIDAS = new ArrayList<>();

	private MesaRuleta() {
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		for (Partida q : partidas()) {
			if (q.plato.es(p.getX(), p.getY(), p.getZ())) {
				return j -> MenuRuleta.abrir(j, q);
			}
		}
		return null;
	}

	private static List<Partida> partidas() {
		if (PARTIDAS.size() != MesasCasino.platos().size()) {
			PARTIDAS.clear();
			for (int i = 0; i < MesasCasino.platos().size(); i++) {
				PARTIDAS.add(new Partida(i, MesasCasino.platos().get(i)));
			}
		}
		return PARTIDAS;
	}

	/** Al hablar con quien lleva esa mesa. */
	static void abrir(ServerPlayer j, int mesa) {
		MenuRuleta.abrir(j, partidas().get(mesa));
	}

	static void tick(MinecraftServer s) {
		partidas().forEach(Partida::tick);
	}

	static void olvidar(UUID id) {
		ULTIMAS.remove(id);
	}

	// --- Las reglas ---------------------------------------------------------------------------------------------------------------

	static int suma(int[] pone) {
		int n = 0;
		for (int v : pone) {
			n += v;
		}
		return n;
	}

	static boolean acierta(int casilla, int n) {
		return casilla < DOCENA ? casilla == n : n > 0 && switch (casilla) {
			case PAR -> n % 2 == 0;
			case IMPAR -> n % 2 == 1;
			case ROJO -> ROJOS.contains(n);
			case NEGRO -> !ROJOS.contains(n);
			default -> (n - 1) / 12 == casilla - DOCENA;
		};
	}

	/** Lo que se recibe por cada moneda puesta ahí, contando la apuesta. */
	static int paga(int casilla) {
		return casilla < DOCENA ? PAGA_NUMERO : casilla < PAR ? PAGA_DOCENA : PAGA_SENCILLA;
	}

	/** Lo mismo, para leerlo. */
	static String premio(int casilla) {
		int veces = paga(casilla);
		return "recibes " + (veces == PAGA_DOCENA ? "el triple de lo que pongas" : veces == PAGA_SENCILLA ? "el doble de lo que pongas" : veces + " veces lo que pongas");
	}

	/** Lo que recibe por todo lo que ha puesto si sale ese número. */
	static int paga(int[] pone, int n) {
		int recibe = 0;
		for (int c = 0; c < CASILLAS; c++) {
			recibe += acierta(c, n) ? pone[c] * paga(c) : 0;
		}
		return recibe;
	}

	static String nombre(int casilla) {
		return casilla < DOCENA ? "Número " + casilla : casilla < PAR ? "Del " + (12 * (casilla - DOCENA) + 1) + " al " + 12 * (casilla - DOCENA + 1) : List.of("Par", "Rojo", "Negro", "Impar").get(casilla - PAR);
	}

	/** El color con el que se escribe un número. */
	static String color(int n) {
		return n == 0 ? "&a" : ROJOS.contains(n) ? "&c" : "&f";
	}

	private static String dicho(int n) {
		return color(n) + "&l" + n + (n == 0 ? "" : ROJOS.contains(n) ? " rojo" : " negro");
	}

	static int[] ultima(UUID id) {
		return ULTIMAS.get(id);
	}

	// --- Una mesa ---------------------------------------------------------------------------------------------------------------------

	static final class Partida {
		final int cual;
		private final MesasCasino.Plato plato;
		private Fase fase = Fase.LIBRE;
		private int t, numero = -1;
		private final List<Apuesta> apuestas = new ArrayList<>();
		/** Los últimos que han salido, el más reciente delante. */
		private final Deque<Integer> salidos = new ArrayDeque<>();

		private Partida(int cual, MesasCasino.Plato plato) {
			this.cual = cual;
			this.plato = plato;
		}

		Fase fase() {
			return this.fase;
		}

		int segundos() {
			return this.fase == Fase.APUESTAS ? (this.t + 19) / 20 : 0;
		}

		Deque<Integer> salidos() {
			return this.salidos;
		}

		Apuesta de(UUID id) {
			return this.apuestas.stream().filter(a -> a.quien.equals(id)).findFirst().orElse(null);
		}

		boolean cerca(ServerPlayer j) {
			return this.plato.centro().distanceTo(j.position()) < LEJOS;
		}

		private List<MenuRuleta> menus() {
			return MenuMesa.abiertos(MenuRuleta.class).stream().filter(m -> m.partida == this).toList();
		}

		// --- La tirada --------------------------------------------------------------------------------------------------------------------

		/** Cobra esas fichas y las pone en la mesa. @return null si está hecho, o por qué no */
		String apostar(ServerPlayer j, int[] pone) {
			if (!this.cerca(j)) {
				return "Acércate a la mesa para apostar.";
			}
			if (this.fase == Fase.GIRA) {
				return "No va más. Espera a que pare la bola.";
			}
			if (this.fase == Fase.RESULTADO) {
				this.recoger();
			}
			int total = suma(pone);
			Apuesta a = this.de(j.getUUID());
			if (a != null) {
				for (int c = 0; c < CASILLAS; c++) {
					if (a.pone[c] + pone[c] > POR_CASILLA) {
						return "Con lo que ya tienes, pasas de ¤" + POR_CASILLA + " en una casilla.";
					}
				}
				if (a.total() + total > POR_TIRADA) {
					return "Con lo que ya tienes, pasas de ¤" + POR_TIRADA + " en esta tirada.";
				}
				if (!a.jugada.subir(j, total)) {
					return Suerte.faltan(j, total) + " para apostar ¤" + total + " más.";
				}
			} else {
				String no = Suerte.impide(j, total);
				if (no != null) {
					return no + ".";
				}
				Caja.Jugada jugada = Caja.abrir(j, JUEGO, total, total);
				Apuesta nueva = a = new Apuesta(j.getUUID(), jugada);
				jugada.alIrse(() -> this.marcharse(nueva));
				this.apuestas.add(a);
			}
			for (int c = 0; c < CASILLAS; c++) {
				a.pone[c] += pone[c];
			}
			ULTIMAS.put(a.quien, a.pone.clone());
			if (this.fase == Fase.LIBRE) {
				this.fase = Fase.APUESTAS;
				this.t = ESPERA;
			}
			this.pintar();
			Suerte.cuenta(-total, 0.8F, this.plato.centro().add(0, 0.7, 0), Globo.GIRA);
			this.sonar(a.quien, "fichas", 0.8F, SoundEvents.CHAIN_PLACE);
			return null;
		}

		/** Se ha ido del servidor. Antes de girar, recupera lo puesto; después, recibe lo que le toque. La caja le paga justo después. */
		private void marcharse(Apuesta a) {
			a.jugada = null;
			if (this.fase == Fase.APUESTAS) {
				this.apuestas.remove(a);
				if (this.apuestas.isEmpty()) {
					this.recoger();
				} else {
					this.pintar();
				}
			} else {
				Casino.premio(a.quien, JUEGO, a.recibe - a.total(), this.plato.encima(), Globo.GIRA);
			}
		}

		/** Las fichas del tapete: cada casilla, con la ficha que más se acerca a todo lo que hay en ella. */
		private void pintar() {
			int[] que = new int[70];
			boolean[] casillas = new boolean[CASILLAS];
			for (int c = 0; c < CASILLAS; c++) {
				int n = 0;
				for (Apuesta a : this.apuestas) {
					n += a.pone[c];
				}
				int ficha = 0;
				while (n > 0 && ficha < MenuMesa.FICHAS.length && n >= MenuMesa.FICHAS[ficha]) {
					ficha++;
				}
				casillas[c] = n > 0;
				// La mesa: el cero, a la izquierda; doce columnas de tres números, que suben; debajo, las docenas y las sencillas.
				int fila = c == 0 ? 1 : c < DOCENA ? 2 - (c - 1) % 3 : c < PAR ? 3 : 4;
				int columna = c == 0 ? 0 : c < DOCENA ? 1 + (c - 1) / 3 : c < PAR ? 2 + 4 * (c - DOCENA) : 2 + 3 * (c - PAR);
				que[14 * fila + columna] = ficha;
			}
			this.plato.fichas(que, casillas);
		}

		private void tick() {
			if (this.fase == Fase.LIBRE) {
				return;
			}
			switch (this.fase) {
				case APUESTAS -> {
					if (this.menus().stream().noneMatch(MenuMesa::atento)) {
						this.t = Math.min(this.t, LISTOS);
					}
					if (--this.t <= 0) {
						this.girar();
					} else if (this.t % 20 == 0) {
						this.menus().forEach(MenuRuleta::reloj);
						this.decir("&fLa bola sale en &e" + (this.t / 20 == 1 ? "1 segundo" : this.t / 20 + " segundos"));
					}
				}
				case GIRA -> {
					this.plato.tick();
					if (++this.t == MesasCasino.Plato.CAE) {
						this.sonar(null, "cae", 0.9F, SoundEvents.NOTE_BLOCK_HAT.value());
					}
					if (this.t == MesasCasino.Plato.GIRO) {
						this.resolver();
					}
				}
				default -> {
					if (++this.t >= ENSENA) {
						this.recoger();
					}
				}
			}
		}

		private void girar() {
			this.numero = Azar.SORTEO.nextInt(ORDEN.size());
			this.fase = Fase.GIRA;
			this.t = 0;
			for (Apuesta a : this.apuestas) {
				a.recibe = paga(a.pone, this.numero);
				a.jugada.debe(a.recibe);
			}
			this.plato.girar(ORDEN.indexOf(this.numero));
			this.sonar(null, "bola", 0.9F, SoundEvents.MINECART_RIDING);
			this.decir("&fNo va más");
			this.menus().forEach(m -> m.seguir("No va más. La bola está girando.", false));
		}

		/** En la barra de quienes han apostado y siguen cerca. */
		private void decir(String texto) {
			for (Apuesta a : this.apuestas) {
				ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(a.quien);
				if (j != null && this.cerca(j)) {
					j.sendSystemMessage(Texto.de(texto), true);
				}
			}
		}

		private void resolver() {
			this.fase = Fase.RESULTADO;
			this.t = 0;
			this.salidos.addFirst(this.numero);
			if (this.salidos.size() > RECIENTES) {
				this.salidos.removeLast();
			}
			Vec3 encima = this.plato.encima();
			Suerte.cartel(CalvosCraft.servidor().overworld(), dicho(this.numero), 1.5F, encima, Globo.GIRA);
			for (Apuesta a : this.apuestas) {
				if (a.jugada == null) {
					continue; // Se marchó y ya se le pagó.
				}
				a.jugada.pagar();
				a.jugada = null;
				int gana = a.recibe - a.total();
				ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(a.quien);
				if (j != null) {
					j.sendSystemMessage(Texto.de("&fSale el " + dicho(this.numero) + "&f: " + (a.recibe == 0 ? "&7esta vez, nada" : "recibes &e¤" + a.recibe)), true);
					if (a.recibe > 0) {
						Suerte.cuenta(a.recibe, gana > 0 ? 1.1F : 0.9F, this.cerca(j) ? j.position().add(0, 2.5, 0) : this.plato.centro().add(0, 0.9, 0), Globo.GIRA);
					}
				}
				this.sonar(a.quien, gana >= 10 * a.total() ? "pleno" : gana > 0 ? "gana" : a.recibe > 0 ? "empate" : "pierde", 0.9F, gana > 0 ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_BASS.value());
				Casino.premio(a.quien, JUEGO, gana, encima, Globo.GIRA);
			}
			this.menus().forEach(m -> m.seguir("Sale el " + this.numero + ". " + (this.numero == 0 && this.apuestas.stream().allMatch(a -> a.recibe == 0) ? "Hoy cobro yo." : "Hagan sus apuestas."), false));
		}

		private void recoger() {
			this.apuestas.clear();
			this.fase = Fase.LIBRE;
			this.plato.recoger();
		}

		private void sonar(UUID quien, String cual, float volumen, SoundEvent siNo) {
			SonidoSuerte.sonar(this.plato.centro(), quien, "mesas." + cual, volumen, 1, siNo, 12, quien == null ? 1 : 0.35F);
		}
	}
}
