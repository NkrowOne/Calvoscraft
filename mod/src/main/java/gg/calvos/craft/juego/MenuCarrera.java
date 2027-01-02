package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** La taquilla de la carrera: se elige un cerdo y una ficha. Las reglas están en {@link CarreraCerdos}. Con el modpack, en su lugar se abre {@link VentanaCarrera}. */
final class MenuCarrera extends MenuMesa {
	private static final DyeColor[] CALLES = {DyeColor.RED, DyeColor.BLUE, DyeColor.YELLOW, DyeColor.LIME, DyeColor.ORANGE, DyeColor.PURPLE};

	private int elegido;

	private MenuCarrera(int id, Inventory inventario, ServerPlayer j) {
		super(id, inventario, j);
		CarreraCerdos.Apuesta mia = CarreraCerdos.de(j.getUUID());
		this.elegido = mia != null ? mia.cerdo : Math.floorMod(j.tickCount, CarreraCerdos.CERDOS.size());
		this.frase = CarreraCerdos.corren() ? "Están corriendo. Sal al jardín a verlos." : CarreraCerdos.cerradas() ? "Apuestas cerradas: están a punto de salir." : "Elige un cerdo. Seis corren y uno gana.";
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		if (!VentanaCarrera.abrir(j)) {
			abrir(j, (id, inventario) -> new MenuCarrera(id, inventario, j));
		}
	}

	private boolean admite() {
		return !CarreraCerdos.corren() && !CarreraCerdos.cerradas() && CarreraCerdos.de(this.jugador.getUUID()) == null;
	}

	void reloj() {
		if (!this.tactil) {
			this.reloj(6, 8, CarreraCerdos.paraApostar());
			this.broadcastChanges();
		}
	}

	private void elegirCerdo(int cual) {
		this.elegido = cual;
		this.actualizar(this.frase);
	}

	private void apostar() {
		String no = CarreraCerdos.apostar(this.jugador, this.elegido, this.apuesta());
		if (no != null) {
			Suerte.negar(this.jugador);
			this.actualizar(no);
			return;
		}
		this.dejar();
		this.irse(j -> this.decir("Has apostado &e¤" + this.apuesta() + "&f por " + CarreraCerdos.CERDOS.get(this.elegido) + ". Sal al jardín: lo señala una flecha."));
	}

	private static String tanto(int deMil) {
		return deMil / 10 + (deMil % 10 == 0 ? "" : "," + deMil % 10) + " %";
	}

	private ItemStack ficha(int c) {
		return icono(Items.CONCRETE.pick(CALLES[c]), (c == this.elegido ? "&a&l" : "&f") + (c + 1) + ". " + CarreraCerdos.CERDOS.get(c), "&7Paga ×" + CarreraCerdos.paga(c), "&7Probabilidad: " + tanto(CarreraCerdos.gana(c)), "&8" + String.join(" ", CarreraCerdos.LEMAS[c]));
	}

	@Override
	protected void casillas() {
		for (int c = 0; c < CarreraCerdos.CERDOS.size(); c++) {
			int cual = c, x = c % 3, y = c / 3;
			this.boton(9 + 18 * y + 3 * x, 3, 2, this.ficha(c), j -> this.elegirCerdo(cual), 5 + 56.5 * x, 35 + 36 * y, 53, 34);
		}
		if (this.admite()) {
			this.fichas(5, 1, 107.6, 16.6);
			this.alPie(3, icono(Items.GOLD_NUGGET, "&e&l" + Compras.rotulo("Apostar", this.apuesta()), "&7Por " + CarreraCerdos.CERDOS.get(this.elegido)), j -> this.apostar());
		}
		this.alPie(0, icono(Items.ARROW, "&fCerrar"), j -> this.cerrar());
		this.reloj(6, 8, CarreraCerdos.paraApostar());
	}

	/** En Bedrock es una taquilla: ver {@link #aspecto}. */
	@Override
	protected void enLista() {
	}

	/** Las fichas, arriba; los seis cerdos, con lo que pagan, y a un lado, el elegido, con su botón de apostar. */
	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		int faltan = CarreraCerdos.segundos();
		CarreraCerdos.Apuesta mia = CarreraCerdos.de(this.jugador.getUUID());
		boolean admite = this.admite();
		Aspecto a = Aspecto.taquilla(this.jugador, "carrera", "Carrera de cerdos", mia != null && !CarreraCerdos.corren() ? "Ya tienes un cerdo en esta carrera." : frase);
		for (int k = 0; admite && k < FICHAS.length; k++) {
			int cual = k;
			a.pestana("¤" + FICHAS[k], k == this.ficha(), () -> this.elegir(cual));
		}
		for (int c = 0; c < CarreraCerdos.CERDOS.size(); c++) {
			int cual = c, paga = CarreraCerdos.paga(c);
			boolean suyo = mia != null && mia.cerdo == c;
			List<Component> que = new ArrayList<>(List.of(linea("&7" + String.join(" ", CarreraCerdos.LEMAS[c])), linea("&fGana el " + tanto(CarreraCerdos.gana(c)) + " de las veces")));
			if (admite || suyo) {
				que.add(linea("&f" + (suyo ? "Llevas ¤" + mia.monedas + ". " : "") + "Si gana, recibes &e¤" + (suyo ? mia.monedas : this.apuesta()) * paga));
			}
			if (faltan > 0) {
				que.add(linea("&7La carrera empieza en " + (faltan == 1 ? "1 segundo" : faltan + " segundos")));
			}
			que.add(linea(ultimos()));
			a.articulo(suyo ? 't' : 'a', suyo ? "Tuyo" : "×" + paga, (c + 1) + ". " + CarreraCerdos.CERDOS.get(c), "ui/calvos/cerdo_" + (c + 1), que, !admite ? List.of() : List.of(new Aspecto.Toque(Aspecto.Papel.ORO, Compras.rotulo("Apostar", this.apuesta()), () -> {
				this.elegido = cual;
				this.apostar();
			})), c == this.elegido);
		}
		return a;
	}

	private static String ultimos() {
		List<Integer> g = CarreraCerdos.ganadores();
		return g.isEmpty() ? "&7Todavía no ha ganado nadie" : "&7Últimos ganadores: " + String.join(", ", g.stream().limit(3).map(CarreraCerdos.CERDOS::get).toList());
	}

	// --- El dibujo ------------------------------------------------------------------------------------------------------------------

	@Override
	protected Component titulo(String frase) {
		if (!this.dibujado) {
			return Texto.de("&0&lCarrera de cerdos");
		}
		MutableComponent t = this.cabecera("carrera", "Carreras", frase).append(pieza("carrera"));
		CarreraCerdos.Apuesta mia = CarreraCerdos.de(this.jugador.getUUID());
		for (int c = 0; c < CarreraCerdos.CERDOS.size(); c++) {
			int x = 56 * (c % 3) + c % 3 / 2, f = c / 3;
			t.append(LAMINA.escribir("mesas_paga" + f, 12, x + 32, "×" + CarreraCerdos.paga(c), ORO));
			t.append(LAMINA.escribir("mesas_gana" + f, 5.8, x + 32.5, tanto(CarreraCerdos.gana(c)), SUAVE));
		}
		t.append(en("marco_cerdo", this.elegido / 3 * 2 + this.elegido % 3 % 2, 4 + 56 * (this.elegido % 3) + this.elegido % 3 / 2, 56));
		boolean admite = this.admite();
		t.append(admite ? pieza("fichas_arriba").append(en("elegida_arriba", 0, SITIOS[this.ficha()], 36)) : LAMINA.centrar("mesas_llevas", 7.4, 88, mia != null ? "Llevas ¤" + mia.monedas + " por " + CarreraCerdos.CERDOS.get(mia.cerdo) : CarreraCerdos.cerradas() ? "Apuestas cerradas: ya van a salir" : "La próxima carrera empieza enseguida", CLARO));
		if (CarreraCerdos.paraApostar() > 0) {
			t.append(pieza("reloj_carrera"));
		}
		t.append(LAMINA.centrar("mesas_banda", 8.4, 88, CarreraCerdos.CERDOS.get(this.elegido), CLARO));
		// La ficha del elegido: su retrato, cómo es, lo que puede dar y quién ha ganado las últimas carreras.
		t.append(en("retrato", this.elegido, 6, 56));
		for (int k = 0; k < 2; k++) {
			t.append(LAMINA.escribir("mesas_detalle" + k, 6.4, 65, CarreraCerdos.LEMAS[this.elegido][k], SUAVE));
		}
		boolean hecha = mia != null && !admite;
		String si = hecha ? "Si gana el tuyo, recibes" : "Si gana, recibes";
		t.append(LAMINA.escribir("mesas_detalle2", 6.8, 65, si, CLARO)).append(LAMINA.escribir("mesas_detalle3", 11, 65 + LAMINA.ancho(si, 6.8) + 4, "¤" + (hecha ? mia.monedas * CarreraCerdos.paga(mia.cerdo) : this.apuesta() * CarreraCerdos.paga(this.elegido)), ORO));
		List<Integer> ganadores = CarreraCerdos.ganadores();
		t.append(LAMINA.escribir("mesas_detalle4", 5.6, 65, ganadores.isEmpty() ? "Todavía no ha" : "Últimos", SUAVE)).append(LAMINA.escribir("mesas_detalle5", 5.6, 65, ganadores.isEmpty() ? "ganado nadie." : "ganadores", SUAVE));
		for (int k = 0; k < ganadores.size(); k++) {
			t.append(en("ganador", ganadores.get(k), 94 + 13 * k, 13));
		}
		t.append(Pie.cerrar(true, this.tono()));
		return t.append(admite ? this.pieApostar(Compras.rotulo("Apostar", this.apuesta())) : pie("gris", 3, CarreraCerdos.corren() ? "En carrera" : mia != null ? "Apuesta hecha" : "Cerradas"));
	}
}
