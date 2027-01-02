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

/** El tapete de la ruleta: se elige una ficha y se ponen las que se quieran. No se cobra nada hasta «Apostar». Las reglas están en {@link MesaRuleta}. */
final class MenuRuleta extends MenuMesa {
	private static final String FIGURA = "ruleta";
	private static final int DERECHO = 1;

	final MesaRuleta.Partida partida;
	/** Lo que está poniendo y aún no ha pagado. */
	private int[] pone = new int[MesaRuleta.CASILLAS];
	private boolean quita;
	/** En Bedrock, si está eligiendo de dónde quitar una ficha. */
	private boolean quitando;

	private MenuRuleta(int id, Inventory inventario, ServerPlayer j, MesaRuleta.Partida partida) {
		super(id, inventario, j);
		this.partida = partida;
		int ya = MesaRuleta.suma(this.puesto());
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
		return MesaRuleta.suma(this.pone);
	}

	/** Lo que ya ha pagado y sigue en la mesa. */
	private int[] puesto() {
		MesaRuleta.Apuesta mia = this.partida.fase() == Fase.RESULTADO ? null : this.partida.de(this.jugador.getUUID());
		return mia == null ? new int[MesaRuleta.CASILLAS] : mia.pone;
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
			this.actualizar(MesaRuleta.nombre(casilla) + ": " + MesaRuleta.premio(casilla) + ".");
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
		List<String> l = new ArrayList<>(List.of("&7R" + MesaRuleta.premio(casilla).substring(1)));
		if (this.puesto()[casilla] > 0) {
			l.add("&fYa en la mesa: &e¤" + this.puesto()[casilla]);
		}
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

	/** En qué fila del tapete está: de 0 a 3, los números; las docenas y, debajo del todo, el cero y las sencillas. */
	private static int fila(int casilla) {
		return casilla > 0 && casilla < MesaRuleta.DOCENA ? (casilla - 1) % 12 / 3 : casilla >= MesaRuleta.DOCENA && casilla < MesaRuleta.PAR ? 4 : 5;
	}

	/** Lo que mide su dibujo: cada docena es un bloque de tres números por fila, con su botón debajo. Las mismas cifras que en herramientas/generar_menu_mesas.py. */
	private static double[] sitio(int casilla) {
		return switch (fila(casilla)) {
			case 4 -> new double[] {9 + 54 * (casilla - MesaRuleta.DOCENA), 109, 50.2, 20.8};
			case 5 -> casilla == 0 ? new double[] {9, 133, 16.2, 20.8} : new double[] {26 + 35.5 * (casilla - MesaRuleta.PAR), 133, 34.7, 20.8};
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
		for (int c = 0; c < MesaRuleta.CASILLAS; c++) {
			double[] sitio = sitio(c);
			if (c > 0 && c < MesaRuleta.DOCENA) {
				this.casilla(c, 1 + fila(c), 3 * ((c - 1) / 12) + (c - 1) % 3, 1, sitio);
			} else if (c >= MesaRuleta.DOCENA && c < MesaRuleta.PAR) {
				this.casilla(c, 5, 3 * (c - MesaRuleta.DOCENA), 3, sitio);
			} else {
				this.casilla(c, 6, c == 0 ? 0 : 1 + 2 * (c - MesaRuleta.PAR), c == 0 ? 1 : 2, sitio);
			}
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

	/** «Rojo ¤20, número 7 ¤10», o vacío. */
	private static String puestas(int[] pone) {
		StringBuilder s = new StringBuilder();
		for (int c = 0; c < MesaRuleta.CASILLAS; c++) {
			s.append(pone[c] > 0 ? (s.isEmpty() ? "" : ", ") + MesaRuleta.nombre(c).toLowerCase() + " ¤" + pone[c] : "");
		}
		return s.toString();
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
			s.append("\n&fYa en la mesa: ").append(puestas(mia.pone));
		}
		if (!this.partida.salidos().isEmpty()) {
			s.append("\n&7Últimos números: ").append(this.partida.salidos().stream().map(n -> MesaRuleta.color(n) + n).collect(Collectors.joining("&7, ")));
		}
		return s.toString();
	}

	private void quitar(int casilla) {
		int menos = Math.min(this.apuesta(), this.pone[casilla]);
		this.pone[casilla] -= menos;
		this.quitando = this.total() > 0;
		this.actualizar(MesaRuleta.nombre(casilla) + ": quitas ¤" + menos + ".");
	}

	/** En Bedrock, el mismo tapete. Los puestos son los de herramientas/ventanas_bedrock.py: las casillas, las fichas y tres botones. */
	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		Aspecto a = Aspecto.ruleta(this.jugador, FIGURA, "Ruleta", this.cuenta());
		for (int c = 0; c < MesaRuleta.CASILLAS; c++) {
			int cual = c;
			a.casilla(false, this.pone[c] > 0 ? String.valueOf(this.pone[c]) : "", null, () -> {
				if (!this.quitando) {
					this.poner(cual);
				} else if (this.pone[cual] > 0) {
					this.quitar(cual);
				} else {
					this.actualizar("Ahí no hay ninguna ficha tuya.");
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
				this.actualizar(this.quitando ? "Toca la casilla de la que quieras quitar fichas." : "Hagan sus apuestas.");
			}));
		} else {
			boolean hay = MesaRuleta.ultima(this.jugador.getUUID()) != null;
			a.toque(new Aspecto.Toque(hay ? Aspecto.Papel.AZUL : Aspecto.Papel.GRIS, "Repetir", hay ? this::repetir : () -> this.actualizar("Todavía no has apostado."))).toque(new Aspecto.Toque(Aspecto.Papel.AZUL, "Salir", this::dejar));
		}
		return a.toque(new Aspecto.Toque(total > 0 && !gira ? Aspecto.Papel.ORO : Aspecto.Papel.GRIS, gira ? "No va más" : total > 0 ? "Apostar ¤" + total : "Apostar", gira ? () -> this.actualizar("No va más. La bola está girando.") : this::apostar));
	}

	@Override
	protected void enLista() {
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
		int[] puesto = this.puesto();
		for (int c = 0; c < MesaRuleta.CASILLAS; c++) {
			int hay = puesto[c] + this.pone[c];
			if (hay > 0) {
				// El nombre se aparta para que no lo tape la ficha: en los números, a la esquina; en los botones, arriba.
				int fila = fila(c), x = (int) sitio(c)[0];
				double medio = sitio(c)[0] + sitio(c)[2] / 2;
				boolean numero = fila < 4;
				if (numero) {
					t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("tapada").get(fila).getAsJsonArray().get(MesaRuleta.ROJOS.contains(c) ? 0 : 1).getAsString(), x, 17, 0xFFFFFF)).append(LAMINA.centrar("mesas_numero" + fila, 6.4, x + 5.8, String.valueOf(c), CLARO));
				} else {
					int cual = fila == 4 || c == 0 ? 0 : 1 + c - MesaRuleta.PAR;
					t.append(en(fila == 4 ? "tapada_docena" : "tapada_sencilla", cual, x, (int) Math.ceil(sitio(c)[0] % 1 + sitio(c)[2])));
					t.append(LAMINA.centrar(fila == 4 ? "mesas_docena" : "mesas_sencilla", 7, medio, c == 0 ? "0" : MesaRuleta.nombre(c), CLARO));
				}
				int ficha = numero ? x + 6 : (int) Math.round(medio - 5.5);
				t.append(en(this.pone[c] > 0 ? "ficha" : "ficha_mesa", fila, ficha, 11)).append(LAMINA.centrar("mesas_ficha" + fila, 5.4, ficha + 5.5, String.valueOf(hay), TINTA));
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
		return t.append(total > 0 && this.partida.fase() != Fase.GIRA ? pie("oro", 2, "Apostar ¤" + total) : pie("gris", 2, this.partida.fase() == Fase.GIRA ? "No va más" : "Apostar"));
	}
}
