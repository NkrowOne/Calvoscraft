package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.ciudad.MaquinaGarra;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * La Garra: con un clic la pinza sale a pasear por encima de cinco montones de peluches y, con otro, baja al que tiene debajo. Cuanto más vale un peluche, más se escurre.
 * Lo que se ve está en {@link MaquinaGarra}. La gallina casi nunca se escurre y devuelve la apuesta; los demás montones devuelven lo mismo de media: lo comprueba herramientas/pruebas/casino_maquinas.py.
 */
public final class Garra {
	static final int PRECIO = 30;
	/** Lo que vale cada peluche y con qué probabilidad lo agarra, de izquierda a derecha. */
	static final int[] PAGA = {30, 75, 150, 400, 1500};
	static final double[] AGARRA = {0.8, 0.35, 0.175, 0.066, 0.0176};
	private static final String[] PELUCHES = {"Gallina", "Cerdo", "Creeper", "Enderman", "Dragón"};
	/** Desde qué premio se celebra como grande. */
	private static final int GRANDE = 400;
	/** Un doble clic al empezar no la hace bajar. Y si nadie la para, baja sola después de ese tiempo. */
	private static final int SEGUIDOS = 8, ESPERA = MaquinaGarra.CRUZA * 5;
	/** Lo que se queda a la vista el resultado. */
	private static final int QUEDA = 16;
	private static final int CADA_MOTOR = 20;

	private static final Map<MaquinaGarra, Partida> PARTIDAS = new HashMap<>();

	private Garra() {
	}

	private static final class Partida {
		final MaquinaGarra maquina;
		final UUID quien;
		final String nombre;
		final Caja.Jugada caja;
		int t;
		/** El montón al que baja, o -1 mientras pasea, y si lo agarra. */
		int columna = -1;
		boolean agarra;
		/** Cuándo termina de verse, o 0 si aún no se sabe el resultado. */
		int fin;

		Partida(MaquinaGarra maquina, ServerPlayer j, Caja.Jugada caja) {
			this.maquina = maquina;
			this.quien = j.getUUID();
			this.nombre = j.getGameProfile().name();
			this.caja = caja;
		}
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		for (MaquinaGarra m : MaquinaGarra.todas()) {
			if (m.es(p.getX(), p.getY(), p.getZ())) {
				return j -> {
					Partida q = PARTIDAS.get(m);
					if (q != null && q.quien.equals(j.getUUID())) { // Con la suya en marcha, toque donde toque, baja.
						if (q.columna < 0 && q.t >= SEGUIDOS) {
							bajar(q);
						}
					} else {
						Maquinas.tocar(j, "garra", m.tabla(j, p.getY()), () -> jugar(j, m), Garra::ventana);
					}
				};
			}
		}
		return null;
	}

	/** Desde el botón de la ventana: en la que tenga delante. */
	static void jugar(ServerPlayer j) {
		MaquinaGarra m = Maquinas.masCerca(j, MaquinaGarra.todas(), MaquinaGarra::delante);
		if (Maquinas.cerca(j, m == null ? null : m.delante(), "La Garra")) {
			jugar(j, m);
		}
	}

	// --- La partida ------------------------------------------------------------------------------------------------------

	private static void jugar(ServerPlayer j, MaquinaGarra m) {
		Partida otra = PARTIDAS.get(m);
		if (otra != null) {
			if (!otra.quien.equals(j.getUUID())) {
				Maquinas.ensenar(j, "&eAhora juega " + otra.nombre + ". Espera a que termine");
			}
			return;
		}
		Caja.Jugada caja = Caja.abrir(j, "La Garra", PRECIO, PRECIO);
		if (caja == null) {
			return;
		}
		Partida q = new Partida(m, j, caja);
		PARTIDAS.put(m, q);
		caja.alIrse(() -> irse(q));
		m.pasea();
		m.pagar(q.quien, 2);
		Maquinas.cifras(-PRECIO, 0.8F, m.junto(), m.rumbo(), 30);
	}

	private static void bajar(Partida q) {
		q.columna = q.maquina.debajo();
		q.agarra = Azar.SORTEO.nextDouble() < AGARRA[q.columna];
		q.caja.debe(q.agarra ? PAGA[q.columna] : 0);
		q.t = 0;
		q.maquina.baja(q.columna, q.agarra);
		SonidoSuerte.sonar(q.maquina.delante(), q.quien, "garra_baja", 0.7F, 1, SoundEvents.CHAIN_PLACE);
	}

	static void tick() {
		MaquinaGarra.todas().forEach(MaquinaGarra::tick);
		for (Partida q : List.copyOf(PARTIDAS.values())) {
			q.t++;
			if (q.fin > 0) {
				if (q.t >= q.fin) {
					PARTIDAS.remove(q.maquina);
					q.maquina.para();
					q.maquina.descansa();
				}
			} else if (q.columna < 0) {
				pasear(q);
			} else {
				pescar(q);
			}
		}
	}

	private static void pasear(Partida q) {
		MaquinaGarra m = q.maquina;
		int c = m.debajo();
		m.apunta(PAGA[c]);
		if (q.t % CADA_MOTOR == 1) {
			SonidoSuerte.sonar(m.delante(), q.quien, "garra_motor", 0.4F, 1, SoundEvents.NOTE_BLOCK_HAT.value());
		}
		ServerPlayer j = Maquinas.jugador(q.quien);
		if (j != null && q.t % 2 == 0) {
			Maquinas.ensenar(j, "&f" + PELUCHES[c] + "  &e¤" + Texto.numero(PAGA[c]) + "  &fHaz clic para bajar");
		}
		if (q.t >= ESPERA) {
			bajar(q);
		}
	}

	private static void pescar(Partida q) {
		MaquinaGarra m = q.maquina;
		ServerPlayer j = Maquinas.jugador(q.quien);
		if (q.t == MaquinaGarra.cierra()) {
			SonidoSuerte.sonar(m.delante(), q.quien, "garra_agarra", 0.8F, 1, SoundEvents.IRON_TRAPDOOR_CLOSE);
		} else if (!q.agarra && q.t == MaquinaGarra.escurre()) {
			SonidoSuerte.sonar(m.delante(), q.quien, "garra_falla", 0.8F, 1, SoundEvents.WOOL_FALL);
			m.dice("¡Se escurre!", false, 0);
			if (j != null) {
				Maquinas.ensenar(j, "&fSe ha escurrido: &7" + PELUCHES[q.columna]);
			}
		} else if (!q.agarra && q.t == MaquinaGarra.vuelve()) {
			q.caja.pagar();
			q.fin = q.t + 1;
		} else if (q.agarra && q.t == MaquinaGarra.cae()) {
			ganar(q, j);
		}
	}

	private static void ganar(Partida q, ServerPlayer j) {
		MaquinaGarra m = q.maquina;
		int gana = PAGA[q.columna];
		boolean mayor = q.columna == PAGA.length - 1, grande = gana >= GRANDE;
		Vec3 p = m.boca();
		q.caja.pagar();
		q.fin = q.t + (mayor ? 80 : grande ? 40 : QUEDA);
		m.dice("¡Tuyo!", true, gana);
		m.chispas(p, mayor ? 90 : grande ? 40 : 14);
		SonidoSuerte.sonar(m.delante(), q.quien, mayor ? "garra_dragon" : "garra_premio", grande ? 1 : 0.85F, 1, mayor ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : grande ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BELL.value());
		Maquinas.cifras(gana, grande ? 1.3F : 1, p, m.rumbo(), grande ? 50 : 30);
		m.dar(q.quien, Maquinas.caen(gana, PRECIO));
		if (j != null) {
			Maquinas.ensenar(j, "&aHas pescado: &f" + PELUCHES[q.columna] + (gana > PRECIO ? "&a. Ganas &e¤" : "&a. Recuperas tus &e¤") + Texto.numero(gana));
		}
		Casino.premio(q.quien, "La Garra", gana, m.encima(), m.rumbo());
	}

	/** Se va del servidor a mitad, o el servidor se apaga: la caja le entrega el premio si ya había agarrado o, si la pinza aún paseaba, su apuesta. */
	private static void irse(Partida q) {
		q.fin = q.t + 1;
	}

	// --- La ventana ------------------------------------------------------------------------------------------------------

	static void ventana(ServerPlayer j) {
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (int c = PAGA.length - 1; c >= 0; c--) {
			filas.add(List.of(Texto.de("&f" + PELUCHES[c]), Texto.de("&e¤" + Texto.numero(PAGA[c])), Texto.de("&f" + Megaloot.porcentaje(AGARRA[c]))));
		}
		List<DialogBody> cuerpo = List.of(
			texto("&fDetén la pinza encima del peluche que quieras. Los que más valen se escurren más."),
			Ventanas.vista("garra", "", Ventanas.tabla("Peluche:230,Premio:230,Lo agarra", filas)),
			Ventanas.cartel("clasica", "garra_4_3d", "Premio mayor", PAGA[PAGA.length - 1], Maquinas.monedas(j), new Ventanas.Cifra("Peluches distintos", String.valueOf(PAGA.length)).marca("titulo=Peluches"))
		);
		Maquinas.ventana(j, "La Garra", "garra", cuerpo, PRECIO, "/casino garra");
	}
}
