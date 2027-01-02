package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.juego.Veintiuna.Fase;
import gg.calvos.craft.juego.Veintiuna.Partida;
import gg.calvos.craft.juego.Veintiuna.Puesto;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/** La mesa de Veintiuna vista por un jugador: las cartas del crupier, las suyas y lo que puede hacer. Las reglas están en {@link Veintiuna}. Con el modpack, en su lugar se abre {@link VentanaVeintiuna}. */
final class MenuVeintiuna extends MenuMesa implements Veintiuna.Mirada {
	/** Dónde van las cartas en el tapete: entre qué dos líneas, lo que mide una y lo que avanza cada una, que es menos cuando no caben. */
	private static final int CENTRO = 88, DESDE = 40, HASTA = 130, NAIPE = 26, PASO = 17;

	final Partida partida;

	private MenuVeintiuna(int id, Inventory inventario, ServerPlayer j, Partida partida) {
		super(id, inventario, j);
		this.partida = partida;
		this.frase = saludo(partida);
		this.colocar();
	}

	static String saludo(Partida partida) {
		return partida.fase == Fase.LIBRE || partida.fase == Fase.APUESTAS ? "Haz tu apuesta y reparto." : "Ronda en juego. Mira y aprende.";
	}

	static void abrir(ServerPlayer j, Partida partida) {
		if (!VentanaVeintiuna.abrir(j, partida)) {
			abrir(j, (id, inventario) -> new MenuVeintiuna(id, inventario, j, partida));
		}
	}

	@Override
	public ServerPlayer quien() {
		return this.jugador;
	}

	@Override
	public String frase() {
		return this.frase;
	}

	private Puesto mio() {
		return this.partida.de(this.jugador.getUUID());
	}

	private boolean decido() {
		Puesto p = this.mio();
		return this.partida.fase == Fase.TURNO && p != null && !p.hecho;
	}

	private boolean admite() {
		return this.partida.admite(this.mio());
	}

	@Override
	public void reloj() {
		if (!this.tactil) {
			this.reloj(1, 8, this.partida.segundos());
			this.broadcastChanges();
		}
	}

	private void apostar() {
		String no = this.partida.apostar(this.jugador, this.apuesta());
		if (no == null && this.tactil) {
			this.decir("Has apostado &e¤" + this.apuesta() + "&f. Mira la mesa.");
		}
		if (no != null) {
			Suerte.negar(this.jugador);
		}
		this.seguir(no == null ? "Hecho. Suerte." : no, no != null);
	}

	// --- Lo que se toca -----------------------------------------------------------------------------------------------------------

	@Override
	protected void casillas() {
		if (!this.dibujado) {
			this.sinDibujo();
		}
		if (this.decido()) {
			this.alPie(0, icono(Items.SHIELD, "&fPlantarse"), j -> this.partida.plantarse(j));
			this.alPie(1, icono(Items.PAPER, "&e&lPedir otra carta"), j -> this.partida.pedir(j));
			if (this.partida.dobla(this.jugador)) {
				this.alPie(2, icono(Items.GOLD_INGOT, "&fDoblar la apuesta", "&7Pagas otros ¤" + this.mio().apuesta + " y recibes una sola carta"), j -> this.partida.doblar(j));
			}
		} else {
			this.alPie(0, icono(Items.ARROW, "&fCerrar"), j -> this.cerrar());
			if (this.admite()) {
				this.fichas(6, 3, 141.4, 49);
				this.alPie(3, icono(Items.GOLD_NUGGET, "&e&l" + Compras.rotulo("Apostar", this.apuesta())), j -> this.apostar());
			}
		}
		this.reloj(1, 8, this.partida.segundos());
	}

	/** Sin los gráficos del servidor, las cartas se leen en dos papeles. */
	private void sinDibujo() {
		List<Integer> suyas = this.partida.delCrupier();
		if (!suyas.isEmpty()) {
			this.getContainer().setItem(13, icono(Items.PAPER, "&f" + this.partida.quien() + ": " + cartas(suyas)));
		}
		Puesto p = this.mio();
		if (p != null && p.vistas > 0) {
			this.getContainer().setItem(31, icono(Items.MAP, "&fTu mano: " + cartas(p.alaVista()) + " &7(" + Veintiuna.suma(p.alaVista()) + ")", "&7Apuesta: ¤" + p.apuesta));
		} else {
			this.getContainer().setItem(31, icono(Items.BOOK, "&eAcércate a 21 sin pasarte", REGLAS));
		}
	}

	private static final String[] REGLAS = {"&7Si ganas, recibes el doble de tu apuesta", "&7Veintiuna con dos cartas paga 6 a 5", "&7Si empatas, recuperas la apuesta", "&7La casa se planta con 17"};

	private static String cartas(List<Integer> l) {
		return l.stream().map(MesasCasino::nombre).collect(Collectors.joining(" "));
	}

	/** En Bedrock va en su propia mesa: ver {@link #aspecto}. */
	@Override
	protected void enLista() {
	}

	/** Con una mano en juego, la mesa le avisa cuando le toque, aunque la haya cerrado. */
	@Override
	protected void alCerrar() {
		if (this.mio() == null || this.mio().recibe >= 0 || this.decido()) {
			this.dejar();
		}
	}

	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		Puesto p = this.mio();
		List<Integer> suyas = this.partida.delCrupier(), mias = p == null || p.vistas == 0 ? List.of() : p.alaVista();
		boolean tapada = suyas.contains(MesasCasino.TAPADA);
		Aspecto a = Aspecto.naipes(this.jugador, "veintiuna", "Veintiuna", String.join("\n", this.cuenta(frase)));
		a.manos(
			new Aspecto.Mano(this.partida.quien(), Veintiuna.suma(tapada ? suyas.subList(0, 1) : suyas), suyas), new Aspecto.Mano("Tú", Veintiuna.suma(mias), mias),
			"Acércate a 21 sin pasarte.\n" + Arrays.stream(REGLAS).map(r -> r.substring(2) + ".").collect(Collectors.joining("\n"))
		);
		boolean admite = this.admite();
		for (int k = 0; k < FICHAS.length; k++) {
			int cual = k;
			if (admite) {
				a.casilla(k == this.ficha(), "", "ui/calvos/ficha_" + FICHAS[k], () -> this.elegir(cual));
			} else {
				a.hueco(1);
			}
		}
		if (this.decido()) {
			a.toque(new Aspecto.Toque(Aspecto.Papel.ORO, "Pedir otra carta", () -> this.partida.pedir(this.jugador))).toque(new Aspecto.Toque(Aspecto.Papel.AZUL, "Plantarse", () -> this.partida.plantarse(this.jugador)));
			if (this.partida.dobla(this.jugador)) {
				a.toque(new Aspecto.Toque(Aspecto.Papel.VERDE, Compras.rotulo("Doblar", p.apuesta), () -> this.partida.doblar(this.jugador)));
			}
		} else if (admite) {
			a.toque(new Aspecto.Toque(Aspecto.Papel.ORO, Compras.rotulo(p == null ? "Apostar" : "Repetir", this.apuesta()), this::apostar));
		}
		return a;
	}

	/** Lo que se lee al lado de la mesa: la frase, cómo va la apuesta y, si hay más gente, cómo van los demás. */
	private List<String> cuenta(String frase) {
		Puesto p = this.mio();
		List<String> l = new ArrayList<>(List.of(frase, ""));
		if (p != null && p.recibe >= 0) {
			int gana = p.recibe - p.apuesta;
			l.add(gana > 0 ? "&aGanas ¤" + gana : gana == 0 ? "&eEmpate: recuperas ¤" + p.apuesta : "&cPierdes ¤" + p.apuesta);
		} else if (p != null) {
			l.add("Tu apuesta: &e¤" + p.apuesta);
			l.add("&7Si ganas, recibes ¤" + 2 * p.apuesta);
			if (this.partida.dobla(this.jugador)) {
				l.add("&7Si doblas, recibes una sola carta más");
			}
		} else if (!this.admite()) {
			l.add("&7Espera a la próxima ronda.");
		}
		if (this.decido()) {
			l.addAll(List.of("", "Tienes " + this.partida.segundos() + " segundos. Después, te plantas."));
		}
		for (Puesto q : this.partida.puestos) {
			if (q != null && q != p && l.size() < 11) {
				int suma = Veintiuna.suma(q.alaVista());
				l.add("&7" + Parcelas.nombre(q.quien) + ": &f" + (q.vistas == 0 ? "¤" + q.apuesta : suma > Veintiuna.TOPE ? "se pasa" : suma));
			}
		}
		return l;
	}

	// --- El dibujo ------------------------------------------------------------------------------------------------------------------

	private static int fila(MutableComponent t, String lista, List<Integer> cartas) {
		int paso = Math.min(PASO, (HASTA - DESDE - NAIPE) / Math.max(1, cartas.size() - 1));
		int x = (DESDE + HASTA - NAIPE - paso * (cartas.size() - 1)) / 2;
		for (int c : cartas) {
			t.append(en(lista, c, x, NAIPE));
			x += paso;
		}
		return x - paso + NAIPE;
	}

	/** El total de una mano, en un círculo al lado de la última carta. */
	private static void total(MutableComponent t, String cual, String letra, int x, int n) {
		t.append(en("total_" + cual, n > Veintiuna.TOPE ? 1 : n == Veintiuna.TOPE ? 2 : 0, x + 3, 17)).append(LAMINA.centrar(letra, 9, x + 11.5, String.valueOf(n), n == Veintiuna.TOPE ? TINTA : CLARO));
	}

	@Override
	protected Component titulo(String frase) {
		if (!this.dibujado) {
			return Texto.de("&0&lVeintiuna");
		}
		MutableComponent t = this.cabecera("veintiuna", "Veintiuna", frase).append(pieza("tapete"));
		List<Integer> suyas = this.partida.delCrupier();
		Puesto p = this.mio();
		boolean manos = !suyas.isEmpty() || p != null && p.vistas > 0;
		t.append(LAMINA.escribir("mesas_crupier", 7, 11, this.partida.quien(), ORO));
		if (manos) {
			if (!suyas.isEmpty()) {
				int fin = fila(t, "naipes", suyas);
				total(t, "a", "mesas_total_a", fin, Veintiuna.suma(suyas.contains(MesasCasino.TAPADA) ? suyas.subList(0, 1) : suyas));
			}
			if (p != null && p.vistas > 0) {
				t.append(LAMINA.escribir("mesas_tu", 7, 11, "Tú", ORO));
				int fin = fila(t, "naipes_tuyos", p.alaVista());
				total(t, "b", "mesas_total_b", fin, Veintiuna.suma(p.alaVista()));
			}
		} else {
			t.append(pieza("reglas_veintiuna"));
		}
		if (this.partida.segundos() > 0) {
			t.append(pieza("reloj_veintiuna"));
		}
		// La banda: cómo va la apuesta.
		String banda = p == null ? this.admite() ? "Elige tu apuesta" : "Ronda en juego" : p.recibe < 0 ? "Tu apuesta: ¤" + p.apuesta : p.recibe > p.apuesta ? "Ganas ¤" + (p.recibe - p.apuesta) : p.recibe == p.apuesta ? "Empate: recuperas ¤" + p.apuesta : "Pierdes ¤" + p.apuesta;
		t.append(LAMINA.centrar("mesas_banda", 8.4, CENTRO, banda, p == null || p.recibe < 0 ? CLARO : p.recibe > p.apuesta ? VERDE : p.recibe == p.apuesta ? CLARO : ROJO));
		if (this.admite()) {
			t.append(pieza("fichas_medio")).append(en("elegida_medio", 0, SITIOS[this.ficha()], 36));
		} else {
			this.companeros(t);
		}
		if (this.decido()) {
			t.append(pie("otro", 0, "Plantarse")).append(pie("oro", 1, "Pedir"));
			t.append(this.partida.dobla(this.jugador) ? pie("otro", 2, "Doblar") : pie("gris", 2, "Doblar"));
		} else {
			t.append(Pie.cerrar(true, this.tono()));
			t.append(this.admite() ? this.pieApostar(Compras.rotulo(this.mio() == null ? "Apostar" : "Repetir", this.apuesta())) : pie("gris", 3, p == null ? "Espera a la próxima ronda" : p.hecho ? "Esperando a los demás" : "Repartiendo"));
		}
		return t;
	}

	/** Los demás de la mesa: su nombre, lo que suman y lo que han apostado. */
	private void companeros(MutableComponent t) {
		int n = 0;
		for (Puesto p : this.partida.puestos) {
			if (p != null && p != this.mio() && n < 4) {
				int s = Veintiuna.suma(p.alaVista());
				t.append(pieza("renglon", n)).append(LAMINA.escribir("mesas_lista" + n, 7, 11, Parcelas.nombre(p.quien), CLARO));
				t.append(LAMINA.escribir("mesas_lista" + n, 7, 104, p.vistas == 0 ? "" : s > Veintiuna.TOPE ? "Se pasa" : String.valueOf(s), s > Veintiuna.TOPE ? ROJO : p.hecho ? VERDE : SUAVE));
				t.append(LAMINA.escribir("mesas_lista" + n, 7, 140, "¤" + p.apuesta, CLARO));
				n++;
			}
		}
		Puesto mia = this.mio();
		if (n > 0) {
			return;
		}
		if (mia == null) {
			t.append(LAMINA.centrar("mesas_lista1", 7, CENTRO, "Mesa libre", SUAVE));
			return;
		}
		// Si no hay nadie más, lo que puede recibir.
		this.recibe(t, 0, "Si ganas", 2 * mia.apuesta);
		this.recibe(t, 1, "Si empatas", mia.apuesta);
		if (mia.mano.size() < 3 && !mia.hecho || mia.vistas < 2) {
			this.recibe(t, 2, "Veintiuna con dos cartas", Veintiuna.natural(mia.apuesta));
			this.recibe(t, 3, "Si doblas y ganas", 4 * mia.apuesta);
		}
	}

	private void recibe(MutableComponent t, int n, String cuando, int cuanto) {
		t.append(pieza("renglon", n)).append(LAMINA.escribir("mesas_lista" + n, 7, 11, cuando, SUAVE)).append(LAMINA.escribir("mesas_lista" + n, 7, 136, "¤" + cuanto, CLARO));
	}
}
