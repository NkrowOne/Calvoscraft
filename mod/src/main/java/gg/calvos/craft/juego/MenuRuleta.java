package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.MesaRuleta.Fase;
import gg.calvos.craft.red.RotuloPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** El tapete de la ruleta: se elige una ficha y se ponen las que se quieran. No se cobra nada hasta «Apostar». Las reglas están en {@link MesaRuleta} y las casillas, en {@link Tapete}. Con el modpack, en su lugar se abre {@link VentanaRuleta}. */
final class MenuRuleta extends MenuMesa {
	private static final String FIGURA = "ruleta";
	private static final int DERECHO = 1;
	/** Las apuestas que se leen en una línea de Bedrock. */
	private static final int CABEN = 5;
	private static final String VARIOS = "Toca el primer número y el último.";

	final MesaRuleta.Partida partida;
	/** Lo que está poniendo y aún no ha pagado. */
	private int[] pone = new int[Tapete.CASILLAS];
	private boolean quita;
	/** En Bedrock, si está eligiendo de dónde quitar una ficha. */
	private boolean quitando;
	/** Si apuesta a varios números a la vez y el primero que ha tocado, o -1. */
	private boolean varios;
	private int primero = -1;

	private MenuRuleta(int id, Inventory inventario, ServerPlayer j, MesaRuleta.Partida partida) {
		super(id, inventario, j);
		this.partida = partida;
		int ya = Tapete.suma(this.puesto());
		this.frase = this.partida.fase() == Fase.GIRA ? "No va más. La bola está girando." : ya > 0 ? "Ya tienes ¤" + ya + " en la mesa. Puedes añadir más." : MesaRuleta.ultima(j.getUUID()) == null ? "Elige una ficha y toca dónde ponerla." : Vecinos.fraseTienda(j, MesasCasino.RULETA_DE + partida.cual);
		this.colocar();
	}

	static void abrir(ServerPlayer j, MesaRuleta.Partida partida) {
		abrir(j, (id, inventario) -> new MenuRuleta(id, inventario, j, partida));
	}

	void reloj() {
		if (!this.tactil) {
			this.reloj(8, 8, this.partida.segundos());
			this.broadcastChanges();
		}
	}

	private int total() {
		return Tapete.suma(this.pone);
	}

	/** Lo que ya ha pagado y sigue en la mesa. */
	private int[] puesto() {
		MesaRuleta.Apuesta mia = this.partida.fase() == Fase.RESULTADO ? null : this.partida.de(this.jugador.getUUID());
		return mia == null ? new int[Tapete.CASILLAS] : mia.pone;
	}

	private void tocar(int casilla) {
		if (this.quita) {
			int cual = this.pone[casilla] > 0 ? casilla : this.encima(casilla);
			if (cual >= 0) {
				this.pone[cual] = 0;
				this.actualizar(Tapete.nombre(cual) + ": retirada.");
			}
		} else if (!this.varios || casilla >= Tapete.DOCENA) {
			this.poner(casilla);
		} else if (this.primero < 0) {
			this.primero = casilla;
			this.actualizar("Desde el " + casilla + ". Toca el último.");
		} else {
			int cual = Tapete.entre(this.primero, casilla);
			String no = this.primero == casilla ? VARIOS : "El " + this.primero + " y el " + casilla + " no forman ninguna apuesta.";
			this.primero = -1;
			if (cual < 0) {
				this.actualizar(no);
			} else {
				this.poner(cual);
			}
		}
	}

	/** De las apuestas a varios números que no tienen su propio botón, la más pequeña de las que incluyen ese, o -1. */
	private int encima(int numero) {
		int cual = -1;
		for (int c = this.tactil ? Tapete.ENTRE : Tapete.BAJOS; c < Tapete.CASILLAS && numero < Tapete.DOCENA; c++) {
			if (this.pone[c] > 0 && Tapete.numeros(c).contains(numero) && (cual < 0 || Tapete.numeros(c).size() <= Tapete.numeros(cual).size())) {
				cual = c;
			}
		}
		return cual;
	}

	private void varios() {
		this.varios = !this.varios;
		this.primero = -1;
		this.quitando = false;
		this.actualizar(this.varios ? VARIOS : "Cada número, por separado.");
	}

	private void poner(int casilla) {
		int mas = Math.min(this.apuesta(), Tapete.POR_CASILLA - this.pone[casilla]);
		if (mas <= 0) {
			this.actualizar("Como máximo, ¤" + Tapete.POR_CASILLA + " en cada casilla.");
		} else if (this.total() + mas > Tapete.POR_TIRADA) {
			this.actualizar("Como máximo, ¤" + Tapete.POR_TIRADA + " en cada tirada.");
		} else {
			this.pone[casilla] += mas;
			this.actualizar(Tapete.nombre(casilla) + ": " + premio(casilla) + ".");
		}
	}

	private void apostar() {
		int total = this.total();
		if (total == 0) {
			this.actualizar("Pon antes alguna ficha en el tapete.");
			return;
		}
		String no = this.partida.apostar(this.jugador, this.pone);
		if (no != null) {
			Suerte.negar(this.jugador);
			this.actualizar(no);
			return;
		}
		this.dejar();
		this.cerrar();
		this.decir("Has apostado &e¤" + total + "&f. Mira la bola.");
	}

	private void repetir() {
		this.pone = MesaRuleta.ultima(this.jugador.getUUID()).clone();
		this.actualizar("Las mismas de antes. Confirma con «Apostar».");
	}

	private void borrar() {
		this.quitando = false;
		this.primero = -1;
		this.pone = new int[Tapete.CASILLAS];
		this.actualizar("Tapete limpio. No se te ha cobrado nada.");
	}

	/** Con el botón derecho se quitan las fichas de esa casilla. */
	@Override
	public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
		this.quita = raton == DERECHO && tipo == ContainerInput.PICKUP;
		super.clicked(hueco, raton, tipo, quien);
		this.quita = false;
	}

	private static String premio(int casilla) {
		int veces = Tapete.paga(casilla);
		return "recibes " + (veces == 3 ? "el triple de lo que pongas" : veces == 2 ? "el doble de lo que pongas" : veces + " veces lo que pongas");
	}

	// --- Lo que se toca -----------------------------------------------------------------------------------------------------------

	/** Verde, rojo o negro: el mismo orden que en el dibujo. */
	private static int color(int numero) {
		return numero == 0 ? 0 : Tapete.ROJOS.contains(numero) ? 1 : 2;
	}

	private static Item objeto(int casilla) {
		return casilla < Tapete.DOCENA
			? casilla == 0 ? Items.CONCRETE.pick(DyeColor.GREEN) : Tapete.ROJOS.contains(casilla) ? Items.CONCRETE.pick(DyeColor.RED) : Items.CONCRETE.pick(DyeColor.BLACK)
			: casilla < Tapete.PAR ? Items.PAPER : casilla == Tapete.ROJO ? Items.DYE.pick(DyeColor.RED) : casilla == Tapete.NEGRO ? Items.DYE.pick(DyeColor.BLACK) : Items.DYE.pick(DyeColor.WHITE);
	}

	private ItemStack icono(int casilla) {
		List<String> l = new ArrayList<>(List.of("&7R" + premio(casilla).substring(1)));
		if (this.puesto()[casilla] > 0) {
			l.add("&fYa en la mesa: &e¤" + this.puesto()[casilla]);
		}
		if (this.pone[casilla] > 0) {
			l.add("&fHas puesto &e¤" + this.pone[casilla]);
		}
		boolean quita = this.pone[casilla] > 0;
		int[] puesto = this.puesto();
		for (int c = Tapete.BAJOS; c < Tapete.CASILLAS && casilla < Tapete.DOCENA; c++) {
			if (puesto[c] + this.pone[c] > 0 && Tapete.numeros(c).contains(casilla)) {
				l.add("&f" + Tapete.nombre(c) + ": &e¤" + (puesto[c] + this.pone[c]));
				quita |= this.pone[c] > 0;
			}
		}
		if (quita) {
			l.add("&7Botón derecho: quitar");
		}
		ItemStack i = icono(objeto(casilla), "&f" + Tapete.nombre(casilla), l.toArray(String[]::new));
		if (!this.dibujado && casilla > 0 && casilla < Tapete.DOCENA) {
			i.setCount(casilla);
		}
		return i;
	}

	private void casilla(int casilla, int fila, int columna, int ancho, double... caja) {
		this.zona(fila, 1, columna, ancho, this.icono(casilla), j -> this.tocar(casilla), caja);
	}

	/** En qué fila del tapete está: de 0 a 3, los números; las docenas y, debajo del todo, el cero y las sencillas. */
	private static int fila(int casilla) {
		return casilla > 0 && casilla < Tapete.DOCENA ? (casilla - 1) % 12 / 3 : casilla >= Tapete.DOCENA && casilla < Tapete.PAR ? 4 : 5;
	}

	/** Lo que mide su dibujo: cada docena es un bloque de tres números por fila, con su botón debajo. Las mismas cifras que en herramientas/generar_menu_mesas.py. */
	private static double[] sitio(int casilla) {
		return switch (fila(casilla)) {
			case 4 -> new double[] {9 + 54 * (casilla - Tapete.DOCENA), 109, 50.2, 20.8};
			case 5 -> casilla == 0 ? new double[] {9, 133, 16.2, 20.8} : new double[] {26 + 35.5 * (casilla - Tapete.PAR), 133, 34.7, 20.8};
			default -> new double[] {9 + 54 * ((casilla - 1) / 12) + 17 * ((casilla - 1) % 3), 36 + 18 * fila(casilla), 16.2, 17.2};
		};
	}

	/** Ahí está la docena del medio. Sin el modpack, la explicación taparía el tapete al abrirse. */
	@Override
	protected boolean explicaTodo() {
		return ServerPlayNetworking.canSend(this.jugador, RotuloPayload.TYPE);
	}

	@Override
	protected void casillas() {
		for (int c = 0; c < Tapete.BAJOS; c++) {
			double[] sitio = sitio(c);
			if (c > 0 && c < Tapete.DOCENA) {
				this.casilla(c, 1 + fila(c), 3 * ((c - 1) / 12) + (c - 1) % 3, 1, sitio);
			} else if (c >= Tapete.DOCENA && c < Tapete.PAR) {
				this.casilla(c, 5, 3 * (c - Tapete.DOCENA), 3, sitio);
			} else {
				this.casilla(c, 6, c == 0 ? 0 : 1 + 2 * (c - Tapete.PAR), c == 0 ? 1 : 2, sitio);
			}
		}
		for (int k = 0; k < FICHAS.length; k++) {
			int cual = k;
			this.zona(7, 1, k, 1, this.iconoFicha(k), j -> this.elegir(cual), 7.4 + 18 * k, 158, 17.2, 16.6);
		}
		this.zona(7, 1, 4, 5, icono(Items.MAP, (this.varios ? "&a&l" : "&f") + "Varios números", "&7Toca el primero y el último:", "&f1 y 2&7: los dos, 18 veces lo que pongas", "&f1 y 3&7: los tres, 12 veces", "&f1 y 5&7: la esquina 1, 2, 4 y 5, 9 veces", "&f1 y 6&7: los seis, 6 veces", "&f1 y 34&7: la fila 1, 4, 7… 34, el triple", "&f1 y 18&7: la mitad, el doble"), j -> this.varios(), 80, 158, 88.4, 16.6);
		this.alPie(0, icono(Items.ARROW, "&fCerrar"), j -> this.cerrar());
		if (this.total() > 0) {
			this.alPie(1, icono(Items.BARRIER, "&fBorrar", "&7Retira tus fichas del tapete"), j -> this.borrar());
		} else if (MesaRuleta.ultima(this.jugador.getUUID()) != null) {
			this.alPie(1, icono(Items.CLOCK, "&fRepetir", "&7Pone las mismas fichas que la última vez"), j -> this.repetir());
		}
		if (this.partida.fase() != Fase.GIRA && this.total() > 0) {
			this.alPie(2, icono(Items.GOLD_NUGGET, "&e&l" + Compras.rotulo("Apostar", this.total())), j -> this.apostar());
		}
		this.reloj(8, 8, this.partida.segundos());
	}

	/** «7 ¤10 · rojo ¤20 · 16-20 ¤10 y 2 más», o vacío: las apuestas a varios números, por el primero y el último. @param desde la primera casilla que cuenta */
	private static String puestas(int[] pone, int desde) {
		List<String> l = new ArrayList<>();
		for (int c = desde; c < Tapete.CASILLAS; c++) {
			List<Integer> n = Tapete.numeros(c);
			if (pone[c] > 0) {
				l.add((c < Tapete.DOCENA ? String.valueOf(c) : c < Tapete.ENTRE ? Tapete.nombre(c).toLowerCase() : n.getFirst() + "-" + n.getLast()) + " ¤" + pone[c]);
			}
		}
		return String.join(" · ", l.subList(0, Math.min(CABEN, l.size()))) + (l.size() > CABEN ? " y " + (l.size() - CABEN) + " más" : "");
	}

	/** Lo que se lee debajo del tapete: lo que acaba de pasar, los segundos que quedan y los últimos números. */
	private String cuenta() {
		StringBuilder s = new StringBuilder("&f" + this.frase);
		int quedan = this.partida.segundos();
		if (this.partida.fase() != Fase.GIRA && quedan > 0) {
			s.append(" &eLa bola sale en ").append(quedan == 1 ? "1 segundo." : quedan + " segundos.");
		}
		MesaRuleta.Apuesta mia = this.partida.de(this.jugador.getUUID());
		if (mia != null && this.partida.fase() != Fase.RESULTADO) {
			s.append("\n&fYa en la mesa: ").append(puestas(mia.pone, 0));
		}
		String varios = puestas(this.pone, Tapete.ENTRE);
		if (!varios.isEmpty()) {
			s.append("\n&fA varios números: ").append(varios);
		}
		if (!this.partida.salidos().isEmpty()) {
			s.append("\n&7Últimos números: ").append(this.partida.salidos().stream().map(n -> MesaRuleta.color(n) + n).collect(Collectors.joining("&7, ")));
		}
		return s.toString();
	}

	private void quitar(int tocada) {
		int casilla = this.pone[tocada] > 0 ? tocada : this.encima(tocada);
		if (casilla < 0) {
			this.actualizar("Ahí no hay ninguna ficha tuya.");
			return;
		}
		int menos = Math.min(this.apuesta(), this.pone[casilla]);
		this.pone[casilla] -= menos;
		this.quitando = this.total() > 0;
		this.actualizar(Tapete.nombre(casilla) + ": quitas ¤" + menos + ".");
	}

	/** En Bedrock, el mismo tapete. Los puestos son los de herramientas/ventanas_bedrock.py: las casillas, las fichas y tres botones. */
	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		Aspecto a = Aspecto.ruleta(this.jugador, FIGURA, "Ruleta", this.cuenta());
		for (int c = 0; c < Tapete.ENTRE; c++) {
			int cual = c;
			a.casilla(this.lineas(c), this.pone[c] > 0 ? String.valueOf(this.pone[c]) : "", () -> {
				if (this.quitando) {
					this.quitar(cual);
				} else {
					this.tocar(cual);
				}
			});
		}
		for (int k = 0; k < FICHAS.length; k++) {
			int cual = k;
			a.casilla(k == this.ficha(), "", "ui/calvos/ficha_" + FICHAS[k], () -> this.elegir(cual));
		}
		int total = this.total();
		boolean gira = this.partida.fase() == Fase.GIRA;
		if (total > 0) {
			a.toque(new Aspecto.Toque(Aspecto.Papel.ROJO, "Borrar", this::borrar)).toque(new Aspecto.Toque(this.quitando ? Aspecto.Papel.VERDE : Aspecto.Papel.AZUL, "Quitar", () -> {
				this.quitando = !this.quitando;
				this.varios = false;
				this.primero = -1;
				this.actualizar(this.quitando ? "Toca la casilla de la que quieras quitar fichas." : "Hagan sus apuestas.");
			}));
		} else {
			boolean hay = MesaRuleta.ultima(this.jugador.getUUID()) != null;
			a.toque(new Aspecto.Toque(hay ? Aspecto.Papel.AZUL : Aspecto.Papel.GRIS, "Repetir", hay ? this::repetir : () -> this.actualizar("Todavía no has apostado."))).toque(new Aspecto.Toque(Aspecto.Papel.AZUL, "Salir", this::dejar));
		}
		a.toque(new Aspecto.Toque(this.varios ? Aspecto.Papel.VERDE : Aspecto.Papel.AZUL, "Varios", this::varios));
		return a.toque(new Aspecto.Toque(total > 0 && !gira ? Aspecto.Papel.ORO : Aspecto.Papel.GRIS, gira ? "No va más" : total > 0 ? Compras.rotulo("Apostar", total) : "Apostar", gira ? () -> this.actualizar("No va más. La bola está girando.") : this::apostar));
	}

	/** Las fichas que Bedrock dibuja en las líneas de ese número: 1, a su izquierda; 2, debajo, y 4, en la esquina de las dos. */
	private int lineas(int numero) {
		if (numero < 1 || numero >= Tapete.DOCENA) {
			return 0;
		}
		int x = Tapete.x(numero), y = Tapete.y(numero), hay = 0;
		for (int k = 0; k < 3; k++) {
			int c = Tapete.en(k == 1 ? x : x - 1, k == 0 ? y : y + 1);
			hay |= this.pone[c] > 0 ? 1 << k : 0;
		}
		return hay;
	}

	@Override
	protected void enLista() {
	}

	// --- El dibujo ------------------------------------------------------------------------------------------------------------------

	/** La primera de las alturas de las líneas que separan los números, en la lista de alturas de herramientas/generar_menu_mesas.py. */
	private static final int LINEAS = 6;

	private void ficha(MutableComponent t, int casilla, int hay, int altura, int x) {
		t.append(en(this.pone[casilla] > 0 ? "ficha" : "ficha_mesa", altura, x, 11)).append(LAMINA.centrar("mesas_ficha" + altura, 5.4, x + 5.5, String.valueOf(hay), TINTA));
	}

	@Override
	protected Component titulo(String frase) {
		if (!this.dibujado) {
			return Texto.de("&0&lRuleta");
		}
		MutableComponent t = this.cabecera(FIGURA, "Ruleta", frase).append(pieza("ruleta")).append(en("elegida", 0, 7 + 18 * this.ficha(), 19));
		if (this.varios) {
			t.append(pieza("varios"));
			if (this.primero > 0) {
				t.append(en("primero", fila(this.primero), (int) sitio(this.primero)[0] - 1, 18));
			}
		}
		t.append(LAMINA.centrar("mesas_varios", 7.4, 124.2, !this.varios ? "Varios números" : this.primero < 0 ? "Toca el primero" : "Del " + this.primero + " al…", this.varios ? TINTA : CLARO));
		if (this.partida.segundos() > 0) {
			t.append(pieza("reloj_ruleta"));
		}
		int[] puesto = this.puesto();
		for (int c = 0; c < Tapete.BAJOS; c++) {
			int hay = puesto[c] + this.pone[c];
			if (hay > 0) {
				// El nombre se aparta para que no lo tape la ficha: en los números, a la esquina; en los botones, arriba.
				int fila = fila(c), x = (int) sitio(c)[0];
				double medio = sitio(c)[0] + sitio(c)[2] / 2;
				boolean numero = fila < 4;
				if (numero) {
					t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("tapada").get(fila).getAsJsonArray().get(Tapete.ROJOS.contains(c) ? 0 : 1).getAsString(), x, 17, 0xFFFFFF)).append(LAMINA.centrar("mesas_numero" + fila, 6.4, x + 5.8, String.valueOf(c), CLARO));
				} else {
					int cual = fila == 4 || c == 0 ? 0 : 1 + c - Tapete.PAR;
					t.append(en(fila == 4 ? "tapada_docena" : "tapada_sencilla", cual, x, (int) Math.ceil(sitio(c)[0] % 1 + sitio(c)[2])));
					t.append(LAMINA.centrar(fila == 4 ? "mesas_docena" : "mesas_sencilla", 7, medio, c == 0 ? "0" : Tapete.nombre(c), CLARO));
				}
				int ficha = numero ? x + 3 : (int) Math.round(medio - 5.5);
				this.ficha(t, c, hay, fila, ficha);
			}
		}
		for (int c = Tapete.BAJOS; c < Tapete.CASILLAS; c++) {
			if (puesto[c] + this.pone[c] > 0) {
				// El mismo tapete, puesto de pie: cada docena, en su bloque. Las fichas van en la línea que separa sus números; las de una fila entera, al final de ella.
				int x = Math.max(0, Tapete.x(c)), y = Tapete.y(c), bloque = Math.min(2, x / 8), abajo = x - 8 * bloque;
				int fila = abajo % 2 == 1 ? abajo / 2 : LINEAS + abajo / 2;
				int ficha = 54 * bloque + (y % 2 == 0 ? 3 + 17 * (3 - y / 2) : 12 + 17 * (2 - y / 2));
				if (c < Tapete.FILA) {
					fila = 4;
					ficha = c == Tapete.BAJOS ? 56 : 110;
				}
				this.ficha(t, c, puesto[c] + this.pone[c], fila, ficha);
			}
		}
		int total = this.total();
		int n = 0;
		for (int salido : this.partida.salidos()) {
			t.append(en("salido", color(salido), 8 + 18 * n, 16)).append(LAMINA.centrar("mesas_salidos", 7.4, 16 + 18 * n, String.valueOf(salido), CLARO));
			n++;
		}
		if (n == 0) {
			t.append(LAMINA.centrar("mesas_salidos", 7.4, 88, "Aquí verás los últimos números", SUAVE));
		}
		t.append(Pie.cerrar(true, this.tono()));
		t.append(total > 0 ? pie("otro", 1, "Borrar") : pie(MesaRuleta.ultima(this.jugador.getUUID()) != null ? "otro" : "gris", 1, "Repetir"));
		return t.append(total > 0 && this.partida.fase() != Fase.GIRA ? pie("oro", 2, Compras.rotulo("Apostar", total)) : pie("gris", 2, this.partida.fase() == Fase.GIRA ? "No va más" : "Apostar"));
	}
}
