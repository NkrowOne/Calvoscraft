package gg.calvos.craft.juego;

import gg.calvos.craft.juego.CarreraCerdos.Fase;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** La taquilla de la carrera: se elige un cerdo y una ficha. Las reglas están en {@link CarreraCerdos}. */
final class MenuCarrera extends MenuMesa {
	private static final DyeColor[] CALLES = {DyeColor.RED, DyeColor.BLUE, DyeColor.YELLOW, DyeColor.LIME, DyeColor.ORANGE, DyeColor.PURPLE};

	private int elegido;

	private MenuCarrera(int id, Inventory inventario, ServerPlayer j) {
		super(id, inventario, j);
		CarreraCerdos.Apuesta mia = CarreraCerdos.de(j.getUUID());
		this.elegido = mia != null ? mia.cerdo : Math.floorMod(j.tickCount, CarreraCerdos.CERDOS.size());
		this.frase = corren() ? "Están corriendo. Sal al jardín a verlos." : "Elige un cerdo. Seis corren y uno gana.";
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, (id, inventario) -> new MenuCarrera(id, inventario, j));
	}

	private static boolean corren() {
		return CarreraCerdos.fase() == Fase.SALIDA || CarreraCerdos.fase() == Fase.CARRERA;
	}

	private boolean admite() {
		return !corren() && (CarreraCerdos.fase() == Fase.RESULTADO || CarreraCerdos.de(this.jugador.getUUID()) == null);
	}

	void reloj() {
		if (!this.tactil) {
			this.reloj(6, 8, CarreraCerdos.segundos());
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
			this.alPie(3, icono(Items.GOLD_NUGGET, "&e&lApostar ¤" + this.apuesta(), "&7Por " + CarreraCerdos.CERDOS.get(this.elegido)), j -> this.apostar());
		}
		this.alPie(0, icono(Items.ARROW, "&fCerrar"), j -> this.cerrar());
		this.reloj(6, 8, CarreraCerdos.segundos());
	}

	@Override
	protected void enLista() {
		int faltan = CarreraCerdos.segundos();
		CarreraCerdos.Apuesta mia = CarreraCerdos.de(this.jugador.getUUID());
		List<String> l = new ArrayList<>();
		if (!this.admite()) {
			if (mia != null) {
				l.add("&7Llevas &e¤" + mia.monedas + " &7por " + CarreraCerdos.CERDOS.get(mia.cerdo) + ". Si gana, recibes &e¤" + mia.monedas * CarreraCerdos.paga(mia.cerdo));
			}
		} else {
			l.addAll(List.of("&7Con ¤" + this.apuesta() + " por " + CarreraCerdos.CERDOS.get(this.elegido) + ": ¤" + this.apuesta() * CarreraCerdos.paga(this.elegido), ultimos()));
			this.boton(1, 1, 1, icono(Items.GOLD_NUGGET, "&fApostar ¤" + this.apuesta() + " por " + CarreraCerdos.CERDOS.get(this.elegido)), j -> this.apostar());
			this.boton(2, 1, 1, con(icono(Items.GOLD_INGOT, "&fFicha de ¤" + this.apuesta(), "&7Cambiar"), "ficha_" + this.apuesta()), j -> this.elegir((this.ficha() + 1) % FICHAS.length));
			for (int c = 0; c < CarreraCerdos.CERDOS.size(); c++) {
				int cual = c;
				this.boton(3 + c, 1, 1, con(this.ficha(c), "cerdo_" + (c + 1)), j -> this.elegirCerdo(cual));
			}
		}
		if (faltan > 0) {
			l.add("&7La carrera empieza en " + (faltan == 1 ? "1 segundo" : faltan + " segundos"));
		}
		String que = this.admite() ? "Recibes tu apuesta multiplicada por lo que paga tu cerdo" : corren() ? "La carrera ha empezado" : "Ya tienes un cerdo en esta carrera";
		this.getContainer().setItem(0, icono(Items.PAPER, "&f" + que, l.toArray(String[]::new)));
		this.boton(45, 1, 1, icono(Items.ARROW, "&fCerrar"), j -> this.dejar());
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
			boolean gana = CarreraCerdos.fase() == Fase.RESULTADO && CarreraCerdos.ganador() == c;
			t.append(LAMINA.escribir("mesas_paga" + f, 12, x + 32, "×" + CarreraCerdos.paga(c), gana ? VERDE : ORO));
			t.append(LAMINA.escribir("mesas_gana" + f, 5.8, x + 32.5, tanto(CarreraCerdos.gana(c)), SUAVE));
		}
		t.append(en("marco_cerdo", this.elegido / 3, 4 + 56 * (this.elegido % 3) + this.elegido % 3 / 2, 55));
		boolean admite = this.admite();
		t.append(admite ? pieza("fichas_arriba").append(en("elegida_arriba", 0, SITIOS[this.ficha()], 36)) : LAMINA.centrar("mesas_llevas", 7.4, 88, mia != null ? "Llevas ¤" + mia.monedas + " por " + CarreraCerdos.CERDOS.get(mia.cerdo) : "La próxima carrera empieza enseguida", CLARO));
		if (CarreraCerdos.segundos() > 0) {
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
		t.append(Pie.cerrar(true));
		return t.append(admite ? this.pieApostar("Apostar ¤" + this.apuesta()) : pie("gris", 3, corren() ? "En carrera" : "Apuesta hecha"));
	}
}
