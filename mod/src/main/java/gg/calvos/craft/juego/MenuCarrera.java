package gg.calvos.craft.juego;

import gg.calvos.craft.juego.CarreraCerdos.Fase;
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
			this.actualizar(no);
			return;
		}
		this.dejar();
		this.irse(j -> this.decir("Has apostado &e¤" + this.apuesta() + "&f por " + CarreraCerdos.CERDOS.get(this.elegido) + ". Sal al jardín."));
	}

	private static String tanto(int deMil) {
		return deMil / 10 + (deMil % 10 == 0 ? "" : "," + deMil % 10) + " %";
	}

	private ItemStack ficha(int c) {
		return icono(Items.CONCRETE.pick(CALLES[c]), (c == this.elegido ? "&a&l" : "&f") + (c + 1) + ". " + CarreraCerdos.CERDOS.get(c), "&7Paga ×" + CarreraCerdos.paga(c), "&7Probabilidad: " + tanto(CarreraCerdos.gana(c)));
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
		if (!this.admite()) {
			this.getContainer().setItem(0, icono(Items.PAPER, "&f" + (corren() ? "La carrera ha empezado" : "Ya tienes un cerdo en esta carrera")));
		} else {
			this.getContainer().setItem(0, icono(Items.PAPER, "&fRecibes tu apuesta multiplicada por lo que paga tu cerdo", "&7Con ¤" + this.apuesta() + " por " + CarreraCerdos.CERDOS.get(this.elegido) + ": ¤" + this.apuesta() * CarreraCerdos.paga(this.elegido)));
			this.boton(1, 1, 1, icono(Items.GOLD_NUGGET, "&fApostar ¤" + this.apuesta() + " por " + CarreraCerdos.CERDOS.get(this.elegido)), j -> this.apostar());
			this.boton(2, 1, 1, con(icono(Items.GOLD_INGOT, "&fFicha de ¤" + this.apuesta(), "&7Cambiar"), "ficha_" + this.apuesta()), j -> this.elegir((this.ficha() + 1) % FICHAS.length));
			for (int c = 0; c < CarreraCerdos.CERDOS.size(); c++) {
				int cual = c;
				this.boton(3 + c, 1, 1, con(this.ficha(c), "cerdo_" + (c + 1)), j -> this.elegirCerdo(cual));
			}
		}
		this.boton(45, 1, 1, icono(Items.ARROW, "&fCerrar"), j -> this.dejar());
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
			t.append(LAMINA.escribir("mesas_paga" + f, 11, x + 29, "×" + CarreraCerdos.paga(c), gana ? VERDE : ORO));
			t.append(LAMINA.escribir("mesas_gana" + f, 5.8, x + 29, tanto(CarreraCerdos.gana(c)), SUAVE));
		}
		t.append(en("marco_cerdo", this.elegido / 3, 4 + 56 * (this.elegido % 3) + this.elegido % 3 / 2, 55));
		boolean admite = this.admite();
		t.append(admite ? pieza("fichas_arriba").append(en("elegida_arriba", 0, SITIOS[this.ficha()], 36)) : LAMINA.centrar("mesas_llevas", 7.4, 88, mia != null ? "Llevas ¤" + mia.monedas + " por " + CarreraCerdos.CERDOS.get(mia.cerdo) : "La próxima carrera empieza enseguida", CLARO));
		if (CarreraCerdos.segundos() > 0) {
			t.append(pieza("reloj_carrera"));
		}
		t.append(LAMINA.centrar("mesas_banda", 8.4, 88, CarreraCerdos.CERDOS.get(this.elegido), CLARO));
		// La ficha del elegido: su retrato y lo que puede dar.
		int paga = CarreraCerdos.paga(this.elegido);
		t.append(en("retrato", this.elegido, 9, 48));
		t.append(LAMINA.escribir("mesas_detalle0", 7.4, 66, "Paga ×" + paga, CLARO));
		t.append(LAMINA.escribir("mesas_detalle1", 7, 66, "Probabilidad: " + tanto(CarreraCerdos.gana(this.elegido)), SUAVE));
		t.append(LAMINA.escribir("mesas_detalle2", 7, 66, "Si gana, recibes", SUAVE)).append(LAMINA.escribir("mesas_detalle3", 11, 66, "¤" + (mia != null && !admite ? mia.monedas * CarreraCerdos.paga(mia.cerdo) : this.apuesta() * paga), ORO));
		t.append(pie("otro", 0, "Cerrar"));
		return t.append(admite ? pie("oro", 3, "Apostar ¤" + this.apuesta()) : pie("gris", 3, corren() ? "En carrera" : "Apuesta hecha"));
	}
}
