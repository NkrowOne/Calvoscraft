package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.MesaRuleta.Fase;
import java.util.ArrayList;
import java.util.List;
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

/** El tapete de la ruleta: se elige una ficha y se ponen las que se quieran. No se cobra nada hasta «Apostar». Las reglas están en {@link MesaRuleta}. */
final class MenuRuleta extends MenuMesa {
	private static final String FIGURA = "ruleta";
	private static final int DERECHO = 1;

	final MesaRuleta.Partida partida;
	/** Lo que está poniendo y aún no ha pagado. */
	private int[] pone = new int[MesaRuleta.CASILLAS];
	private boolean quita;
	/** En Bedrock, si está eligiendo un número. */
	private boolean numeros;

	private MenuRuleta(int id, Inventory inventario, ServerPlayer j, MesaRuleta.Partida partida) {
		super(id, inventario, j);
		this.partida = partida;
		String suya = Vecinos.fraseTienda(j, MesasCasino.RULETA_DE + partida.cual);
		this.frase = this.partida.fase() == Fase.GIRA ? "No va más. La bola está girando." : suya == null || suya.isEmpty() ? "Hagan sus apuestas." : suya;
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
		return MesaRuleta.suma(this.pone);
	}

	private void poner(int casilla) {
		if (this.quita) {
			this.pone[casilla] = 0;
			this.actualizar(this.frase);
			return;
		}
		int mas = Math.min(this.apuesta(), MesaRuleta.POR_CASILLA - this.pone[casilla]);
		if (mas <= 0) {
			this.actualizar("Como máximo, ¤" + MesaRuleta.POR_CASILLA + " en cada casilla.");
		} else if (this.total() + mas > MesaRuleta.POR_TIRADA) {
			this.actualizar("Como máximo, ¤" + MesaRuleta.POR_TIRADA + " en cada tirada.");
		} else {
			this.pone[casilla] += mas;
			this.actualizar(MesaRuleta.nombre(casilla) + ": recibes " + MesaRuleta.paga(casilla) + " veces lo que pongas.");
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
		this.pone = new int[MesaRuleta.CASILLAS];
		this.actualizar("Tapete limpio. No se te ha cobrado nada.");
	}

	/** Con el botón derecho se quitan las fichas de esa casilla. */
	@Override
	public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
		this.quita = raton == DERECHO && tipo == ContainerInput.PICKUP;
		super.clicked(hueco, raton, tipo, quien);
		this.quita = false;
	}

	// --- Lo que se toca -----------------------------------------------------------------------------------------------------------

	/** Verde, rojo o negro: el mismo orden que en el dibujo. */
	private static int color(int numero) {
		return numero == 0 ? 0 : MesaRuleta.ROJOS.contains(numero) ? 1 : 2;
	}

	private static Item objeto(int casilla) {
		return casilla < MesaRuleta.DOCENA
			? casilla == 0 ? Items.CONCRETE.pick(DyeColor.GREEN) : MesaRuleta.ROJOS.contains(casilla) ? Items.CONCRETE.pick(DyeColor.RED) : Items.CONCRETE.pick(DyeColor.BLACK)
			: casilla < MesaRuleta.PAR ? Items.PAPER : casilla == MesaRuleta.ROJO ? Items.DYE.pick(DyeColor.RED) : casilla == MesaRuleta.NEGRO ? Items.DYE.pick(DyeColor.BLACK) : Items.DYE.pick(DyeColor.WHITE);
	}

	private ItemStack icono(int casilla) {
		List<String> l = new ArrayList<>(List.of("&7Recibes " + MesaRuleta.paga(casilla) + " veces lo que pongas"));
		if (this.pone[casilla] > 0) {
			l.add("&fHas puesto &e¤" + this.pone[casilla]);
			l.add("&7Botón derecho: quitar");
		}
		ItemStack i = icono(objeto(casilla), "&f" + MesaRuleta.nombre(casilla), l.toArray(String[]::new));
		if (!this.dibujado && casilla > 0 && casilla < MesaRuleta.DOCENA) {
			i.setCount(casilla);
		}
		return i;
	}

	private void casilla(int casilla, int fila, int columna, int ancho, double... caja) {
		this.zona(fila, 1, columna, ancho, this.icono(casilla), j -> this.poner(casilla), caja);
	}

	@Override
	protected void casillas() {
		for (int n = 1; n < MesaRuleta.DOCENA; n++) {
			int f = (n - 1) / 9, c = (n - 1) % 9;
			this.casilla(n, 1 + f, c, 1, 7.4 + 18 * c, 35.6 + 18 * f, 17.2, 16.6);
		}
		this.casilla(0, 5, 0, 1, 7.4, 107.6, 17.2, 16.6);
		for (int k = 0; k < 4; k++) {
			this.casilla(MesaRuleta.PAR + k, 5, 1 + 2 * k, 2, 25.4 + 36 * k, 107.6, 35.2, 16.6);
		}
		for (int k = 0; k < 3; k++) {
			this.casilla(MesaRuleta.DOCENA + k, 6, 3 * k, 3, 7.4 + 54 * k, 140, 53.2, 16.6);
		}
		this.fichas(7, 1, 158, 16.6);
		this.alPie(0, icono(Items.ARROW, "&fCerrar"), j -> this.cerrar());
		if (this.total() > 0) {
			this.alPie(1, icono(Items.BARRIER, "&fBorrar", "&7Retira tus fichas del tapete"), j -> this.borrar());
		} else if (MesaRuleta.ultima(this.jugador.getUUID()) != null) {
			this.alPie(1, icono(Items.CLOCK, "&fRepetir", "&7Pone las mismas fichas que la última vez"), j -> this.repetir());
		}
		if (this.partida.fase() != Fase.GIRA && this.total() > 0) {
			this.alPie(2, icono(Items.GOLD_NUGGET, "&e&lApostar ¤" + this.total()), j -> this.apostar());
		}
		this.reloj(8, 8, this.partida.segundos());
	}

	@Override
	protected void enLista() {
		StringBuilder s = new StringBuilder();
		for (int c = 0; c < MesaRuleta.CASILLAS; c++) {
			s.append(this.pone[c] > 0 ? (s.isEmpty() ? "" : ", ") + MesaRuleta.nombre(c).toLowerCase() + " ¤" + this.pone[c] : "");
		}
		if (this.numeros) {
			for (int n = 0; n < MesaRuleta.DOCENA; n++) {
				int cual = n;
				this.boton(1 + n, 1, 1, icono(objeto(n), "&fNúmero " + n), j -> {
					this.numeros = false;
					this.poner(cual);
				});
			}
			this.boton(45, 1, 1, icono(Items.ARROW, "&fVolver"), j -> {
				this.numeros = false;
				this.actualizar(this.frase);
			});
			return;
		}
		this.getContainer().setItem(0, icono(Items.PAPER, s.isEmpty() ? "&fTodavía no has puesto ninguna ficha" : "&fTus fichas: " + s, "&7Un número paga 36 veces; una docena, 3; rojo, negro, par o impar, 2"));
		if (this.total() > 0 && this.partida.fase() != Fase.GIRA) {
			this.boton(1, 1, 1, icono(Items.GOLD_NUGGET, "&fApostar ¤" + this.total()), j -> this.apostar());
			this.boton(2, 1, 1, icono(Items.BARRIER, "&fBorrar"), j -> this.borrar());
		} else if (this.total() == 0 && MesaRuleta.ultima(this.jugador.getUUID()) != null) {
			this.boton(1, 1, 1, icono(Items.CLOCK, "&fRepetir la última"), j -> this.repetir());
		}
		this.boton(3, 1, 1, con(icono(Items.GOLD_INGOT, "&fFicha de ¤" + this.apuesta(), "&7Cambiar"), "ficha_" + this.apuesta()), j -> this.elegir((this.ficha() + 1) % FICHAS.length));
		int sitio = 4;
		for (int c : new int[] {MesaRuleta.ROJO, MesaRuleta.NEGRO, MesaRuleta.PAR, MesaRuleta.IMPAR, MesaRuleta.DOCENA, MesaRuleta.DOCENA + 1, MesaRuleta.DOCENA + 2}) {
			this.boton(sitio++, 1, 1, icono(objeto(c), "&f" + MesaRuleta.nombre(c)), j -> this.poner(c));
		}
		this.boton(12, 1, 1, icono(Items.CONCRETE.pick(DyeColor.GREEN), "&fUn número"), j -> {
			this.numeros = true;
			this.actualizar("Elige un número.");
		});
		this.boton(45, 1, 1, icono(Items.ARROW, "&fCerrar"), j -> this.dejar());
	}

	// --- El dibujo ------------------------------------------------------------------------------------------------------------------

	@Override
	protected Component titulo(String frase) {
		if (!this.dibujado) {
			return Texto.de("&0&lRuleta");
		}
		MutableComponent t = this.cabecera(FIGURA, "Ruleta", frase).append(pieza("ruleta")).append(en("elegida", 0, SITIOS[this.ficha()], 36));
		if (this.partida.segundos() > 0) {
			t.append(pieza("reloj_ruleta"));
		}
		for (int c = 0; c < MesaRuleta.CASILLAS; c++) {
			if (this.pone[c] > 0) {
				int fila = c == 0 || c >= MesaRuleta.PAR ? 4 : c < MesaRuleta.DOCENA ? (c - 1) / 9 : 5;
				int x = c == 0 ? 15 : c < MesaRuleta.DOCENA ? 15 + 18 * ((c - 1) % 9) : c < MesaRuleta.PAR ? 48 + 54 * (c - MesaRuleta.DOCENA) : 50 + 36 * (c - MesaRuleta.PAR);
				if (c < MesaRuleta.DOCENA) {
					// El número, pequeño y arriba, para que no lo tape la ficha.
					int borde = x - 8;
					t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("tapada").get(fila).getAsJsonArray().get(color(c)).getAsString(), borde, 18, 0xFFFFFF)).append(LAMINA.centrar("mesas_numero" + fila, 6.4, borde + 5.5, String.valueOf(c), CLARO));
				}
				if (c >= MesaRuleta.DOCENA) {
					// Y en las anchas, el nombre se aparta.
					boolean docena = c < MesaRuleta.PAR;
					double borde = docena ? 7.4 + 54 * (c - MesaRuleta.DOCENA) : 25.4 + 36 * (c - MesaRuleta.PAR);
					t.append(en(docena ? "tapada_docena" : "tapada_sencilla", docena ? 0 : c - MesaRuleta.PAR, (int) borde, docena ? 54 : 36));
					t.append(LAMINA.centrar(docena ? "mesas_docena" : "mesas_sencilla", docena ? 6.6 : 6.8, borde + (docena ? 20.6 : 12.6), MesaRuleta.nombre(c), CLARO));
				}
				t.append(en("ficha", fila, x, 11)).append(LAMINA.centrar("mesas_ficha" + fila, 5.4, x + 5.5, String.valueOf(this.pone[c]), TINTA));
			}
		}
		int total = this.total();
		MesaRuleta.Apuesta mia = this.partida.de(this.jugador.getUUID());
		t.append(LAMINA.centrar("mesas_banda", 8.4, 88, total > 0 ? "Vas a apostar ¤" + total : mia != null && this.partida.fase() != Fase.RESULTADO ? "Ya tienes ¤" + mia.total() + " en la mesa" : "Pon tus fichas en el tapete", CLARO));
		int n = 0;
		for (int salido : this.partida.salidos()) {
			t.append(en("salido", color(salido), 8 + 18 * n, 16)).append(LAMINA.centrar("mesas_salidos", 7.4, 16 + 18 * n, String.valueOf(salido), CLARO));
			n++;
		}
		if (n == 0) {
			t.append(LAMINA.centrar("mesas_salidos", 7.4, 88, "Aquí verás los últimos números", SUAVE));
		}
		t.append(pie("otro", 0, "Cerrar"));
		t.append(total > 0 ? pie("otro", 1, "Borrar") : pie(MesaRuleta.ultima(this.jugador.getUUID()) != null ? "otro" : "gris", 1, "Repetir"));
		return t.append(total > 0 && this.partida.fase() != Fase.GIRA ? pie("oro", 2, "Apostar") : pie("gris", 2, this.partida.fase() == Fase.GIRA ? "No va más" : "Apostar"));
	}
}
