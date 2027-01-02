package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.ciudad.MaquinaCaida;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * La Caída: una bola baja entre los clavos, a un lado o al otro con la misma probabilidad, y paga la casilla en la que entra. Pueden jugar varios a la vez. Lo que se ve está en {@link MaquinaCaida}.
 * El camino se sortea al pagar. Lo que devuelve lo comprueba herramientas/pruebas/casino_maquinas.py.
 */
public final class Caida {
	static final int PRECIO = 20;
	/** Cuántas veces la apuesta paga cada casilla, de izquierda a derecha. */
	static final double[] PAGA = {25, 8, 3, 1.5, 1, 0.5, 0.5, 0.5, 1, 1.5, 3, 8, 25};
	/** Las bolas que caben en el tablero. */
	private static final int CABEN = 12;

	private static final Map<MaquinaCaida.Bola, Caja.Jugada> BOLAS = new LinkedHashMap<>();

	private Caida() {
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		for (MaquinaCaida m : MaquinaCaida.todas()) {
			if (m.es(p.getX(), p.getY(), p.getZ())) {
				return j -> Maquinas.tocar(j, "caida", m.tabla(j, p.getY()), () -> tirar(j, m), Caida::ventana);
			}
		}
		return null;
	}

	/** Desde el botón de la ventana: en la que tenga delante. */
	static void jugar(ServerPlayer j) {
		MaquinaCaida m = Maquinas.masCerca(j, MaquinaCaida.todas(), MaquinaCaida::delante);
		if (Maquinas.cerca(j, m == null ? null : m.delante(), "La Caída")) {
			tirar(j, m);
		}
	}

	/** «25», «0,5». */
	private static String veces(double paga) {
		return paga == Math.rint(paga) ? String.valueOf((int) paga) : String.valueOf(paga).replace('.', ',');
	}

	static int gana(int casilla) {
		return (int) Math.round(PAGA[casilla] * PRECIO);
	}

	private static void tirar(ServerPlayer j, MaquinaCaida m) {
		if (m.cuantas() >= CABEN) {
			Maquinas.ensenar(j, "&eHay muchas bolas en el tablero. Espera un momento");
			return;
		}
		int camino = Azar.SORTEO.nextInt(1 << MaquinaCaida.FILAS);
		Caja.Jugada caja = Caja.abrir(j, "La Caída", PRECIO, gana(Integer.bitCount(camino)));
		if (caja == null) {
			return;
		}
		BOLAS.put(m.soltar(j.getUUID(), camino), caja.sorpresa());
		m.pagar(j.getUUID(), 1);
		Maquinas.cifras(-PRECIO, 0.8F, m.junto(), m.rumbo(), 30);
		SonidoSuerte.sonar(m.delante(), j.getUUID(), "caida_suelta", 0.8F, 1, SoundEvents.DISPENSER_LAUNCH);
	}

	static void tick() {
		BOLAS.entrySet().removeIf(e -> {
			MaquinaCaida.Bola b = e.getKey();
			int clavo = b.clavo();
			if (clavo >= 0) {
				SonidoSuerte.sonar(b.maquina().delante(), b.quien, "caida_toca", 0.5F, Maquinas.nota(12 - clavo), SoundEvents.NOTE_BLOCK_HAT.value());
			}
			if (b.tic() == MaquinaCaida.llega()) {
				llegar(b.maquina(), b, e.getValue());
			}
			return b.tick();
		});
	}

	private static void llegar(MaquinaCaida m, MaquinaCaida.Bola b, Caja.Jugada caja) {
		int gana = gana(b.cual());
		boolean grande = gana >= PRECIO * 8;
		Vec3 p = b.casilla();
		caja.pagar();
		SonidoSuerte.sonar(m.delante(), b.quien, gana < PRECIO ? "caida_poco" : gana == PRECIO ? "recupera" : grande ? "caida_grande" : "caida_gana", gana < PRECIO ? 0.6F : grande ? 1 : 0.85F, 1,
			gana < PRECIO ? SoundEvents.NOTE_BLOCK_BASS.value() : grande ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.NOTE_BLOCK_BELL.value());
		Maquinas.cifras(gana, grande ? 1.3F : 0.9F, p, m.rumbo(), grande ? 50 : 30);
		m.dar(b.quien, gana < PRECIO ? 1 : Maquinas.caen(gana, PRECIO));
		if (gana > PRECIO) {
			m.chispas(p, grande ? 40 : 10);
		}
		ServerPlayer j = Maquinas.jugador(b.quien);
		if (j != null) {
			Maquinas.ensenar(j, gana < PRECIO ? "&fRecuperas &e¤" + gana : gana == PRECIO ? "&fRecuperas tus &e¤" + gana : "&aHas ganado &e¤" + Texto.numero(gana));
		}
		Casino.premio(b.quien, "La Caída", gana, m.encima(), m.rumbo());
		if (caja.conSorpresa()) {
			Suerte.ensenarSorpresa(b.quien, m.centro(), m.rumbo());
		}
	}

	// --- La ventana ------------------------------------------------------------------------------------------------------

	static void ventana(ServerPlayer j) {
		List<List<MutableComponent>> filas = new ArrayList<>();
		int todos = 1 << MaquinaCaida.FILAS;
		for (int i = 0; i <= MaquinaCaida.FILAS / 2; i++) {
			if (i > 0 && PAGA[i] == PAGA[i - 1]) { // Las que pagan lo mismo, juntas.
				continue;
			}
			double igual = PAGA[i];
			long caminos = IntStream.range(0, todos).filter(c -> PAGA[Integer.bitCount(c)] == igual).count();
			filas.add(List.of(
				Texto.de("&fx" + veces(igual)), Texto.de("&e¤" + Texto.numero(gana(i))),
				Texto.de("&f" + Megaloot.porcentaje((double) caminos / todos))
			));
		}
		List<DialogBody> cuerpo = List.of(
			texto("&fLa bola baja entre los clavos hasta una casilla. Las de los extremos dan los premios más altos."),
			Ventanas.vista("caida", "casillas=" + Arrays.stream(PAGA).mapToObj(Caida::veces).collect(Collectors.joining("/")) + ";precio=" + PRECIO, Ventanas.tabla("Casilla:230,Premio:230,Probabilidad", filas)),
			Ventanas.cartel("clasica", "caida_0_3d", "Premio mayor", gana(0), Maquinas.monedas(j), new Ventanas.Cifra("Probabilidad de ir a cada lado en un clavo", "50 %").marca("titulo=En cada clavo").nota("A cada lado"))
		);
		Maquinas.ventana(j, "La Caída", "caida", cuerpo, PRECIO, "/casino caida");
	}
}
