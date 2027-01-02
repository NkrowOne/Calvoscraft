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
 * Lo que se ve está en {@link MesasCasino.Plato}; las casillas y lo que pagan, en {@link Tapete}. Se apuesta desde {@link VentanaRuleta}, con el modpack, o desde {@link MenuRuleta}.
 */
final class MesaRuleta {
	private static final String JUEGO = "Ruleta";
	/** En tics: para apostar desde que lo hace el primero, lo que se espera si ya no queda nadie eligiendo, y lo que se ve el resultado. */
	private static final int ESPERA = 20 * 20, LISTOS = 15, ENSENA = 5 * 20;
	private static final double LEJOS = 8;
	private static final int RECIENTES = 8;
	/** Lo que se puede poner es un múltiplo de esto. */
	private static final int UNIDAD = 5;

	enum Fase { LIBRE, APUESTAS, GIRA, RESULTADO }

	static final class Apuesta {
		final UUID quien;
		final String nombre;
		/** Null cuando ya se le ha pagado. */
		private Caja.Jugada jugada;
		final int[] pone = new int[Tapete.CASILLAS];
		int recibe;

		private Apuesta(ServerPlayer j, Caja.Jugada jugada) {
			this.quien = j.getUUID();
			this.nombre = j.getGameProfile().name();
			this.jugada = jugada;
		}

		int total() {
			return Tapete.suma(this.pone);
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
				return j -> abrir(j, q);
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
		abrir(j, partidas().get(mesa));
	}

	private static void abrir(ServerPlayer j, Partida p) {
		if (!VentanaRuleta.abrir(j, p)) {
			MenuRuleta.abrir(j, p);
		}
	}

	static void tick(MinecraftServer s) {
		partidas().forEach(Partida::tick);
	}

	static void olvidar(UUID id) {
		ULTIMAS.remove(id);
		VentanaRuleta.olvidar(id);
	}

	/** El color con el que se escribe un número. */
	static String color(int n) {
		return n == 0 ? "&a" : Tapete.ROJOS.contains(n) ? "&c" : "&f";
	}

	private static String dicho(int n) {
		return color(n) + "&l" + n + (n == 0 ? "" : Tapete.ROJOS.contains(n) ? " rojo" : " negro");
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

		/** Los que quedan para apostar o, después, los que han pasado desde que empezó la fase. */
		int tics() {
			return this.t;
		}

		/** El que va a salir o acaba de salir, o -1. */
		int numero() {
			return this.fase == Fase.GIRA || this.fase == Fase.RESULTADO ? this.numero : -1;
		}

		List<Apuesta> apuestas() {
			return this.apuestas;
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
			int total = Tapete.suma(pone);
			Apuesta a = this.fase == Fase.RESULTADO ? null : this.de(j.getUUID());
			String no = this.impide(a, pone);
			if (no != null) {
				return no;
			}
			if (a != null) {
				if (!a.jugada.subir(j, total)) {
					return Suerte.faltan(j, total) + " para apostar ¤" + total + " más.";
				}
			} else {
				no = Suerte.impide(j, total);
				if (no != null) {
					return no + ".";
				}
				if (this.fase == Fase.RESULTADO) {
					this.recoger();
				}
				Caja.Jugada jugada = Caja.abrir(j, JUEGO, total, total);
				Apuesta nueva = a = new Apuesta(j, jugada);
				jugada.alIrse(() -> this.marcharse(nueva));
				this.apuestas.add(a);
			}
			for (int c = 0; c < Tapete.CASILLAS; c++) {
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
			VentanaRuleta.contar(this, "Hagan sus apuestas.");
			return null;
		}

		/** Por qué no se pueden poner esas fichas además de las que ya tenga en la mesa, o null. */
		private String impide(Apuesta a, int[] pone) {
			for (int c = 0; c < Tapete.CASILLAS; c++) {
				if (pone[c] < 0 || pone[c] > Tapete.POR_CASILLA || pone[c] % UNIDAD != 0) {
					return "Esa apuesta no vale.";
				}
				if (a != null && a.pone[c] + pone[c] > Tapete.POR_CASILLA) {
					return "Con lo que ya tienes, pasas de ¤" + Tapete.POR_CASILLA + " en una casilla.";
				}
			}
			int total = Tapete.suma(pone);
			return total == 0 ? "Pon antes alguna ficha en el tapete." : total > Tapete.POR_TIRADA ? "Como máximo, ¤" + Tapete.POR_TIRADA + " en cada tirada." : a != null && a.total() + total > Tapete.POR_TIRADA ? "Con lo que ya tienes, pasas de ¤" + Tapete.POR_TIRADA + " en esta tirada." : null;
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
					VentanaRuleta.contar(this);
				}
			} else {
				Casino.premio(a.quien, JUEGO, a.total(), a.recibe - a.total(), this.plato.encima(), Globo.GIRA);
			}
		}

		/** Las fichas del tapete: cada casilla, con la ficha que más se acerca a todo lo que hay en ella. */
		private void pintar() {
			int[] que = new int[Tapete.CASILLAS];
			for (int c = 0; c < que.length; c++) {
				int n = 0;
				for (Apuesta a : this.apuestas) {
					n += a.pone[c];
				}
				while (n > 0 && que[c] < MenuMesa.FICHAS.length && n >= MenuMesa.FICHAS[que[c]]) {
					que[c]++;
				}
			}
			this.plato.fichas(que);
		}

		private void tick() {
			if (CalvosCraft.servidor().getTickCount() % 20 == 0) {
				VentanaRuleta.repasar(this);
			}
			if (this.fase == Fase.LIBRE) {
				return;
			}
			switch (this.fase) {
				case APUESTAS -> {
					if (this.t > LISTOS && this.menus().stream().noneMatch(MenuMesa::atento) && !VentanaRuleta.atentos(this)) {
						this.t = LISTOS;
						VentanaRuleta.contar(this);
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
			this.numero = Azar.SORTEO.nextInt(Tapete.ORDEN.size());
			this.fase = Fase.GIRA;
			this.t = 0;
			for (Apuesta a : this.apuestas) {
				a.recibe = Tapete.paga(a.pone, this.numero);
				a.jugada.debe(a.recibe);
			}
			this.plato.girar(Tapete.ORDEN.indexOf(this.numero));
			this.sonar(null, "bola", 0.9F, SoundEvents.MINECART_RIDING);
			this.decir("&fNo va más");
			this.menus().forEach(m -> m.seguir("No va más. La bola está girando.", false));
			VentanaRuleta.contar(this, "No va más.");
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
				Casino.premio(a.quien, JUEGO, a.total(), gana, encima, Globo.GIRA);
			}
			boolean nadie = this.numero == 0 && this.apuestas.stream().allMatch(a -> a.recibe == 0);
			this.menus().forEach(m -> m.seguir("Sale el " + this.numero + ". " + (nadie ? "Hoy cobro yo." : "Hagan sus apuestas."), false));
			VentanaRuleta.contar(this, nadie ? "¡Cero! Hoy cobro yo." : this.numero == 0 ? "¡Cero!" : "¡" + this.numero + (Tapete.ROJOS.contains(this.numero) ? " rojo!" : " negro!"));
		}

		private void recoger() {
			this.apuestas.clear();
			this.fase = Fase.LIBRE;
			this.t = 0;
			this.plato.recoger();
			VentanaRuleta.contar(this, "Hagan sus apuestas.");
		}

		private void sonar(UUID quien, String cual, float volumen, SoundEvent siNo) {
			SonidoSuerte.sonar(this.plato.centro(), quien, "mesas." + cual, volumen, 1, siNo, 12, quien == null ? 1 : 0.35F);
		}
	}
}
