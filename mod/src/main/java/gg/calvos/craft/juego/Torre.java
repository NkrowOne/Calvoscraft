package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.ciudad.MaquinaTorre;
import gg.calvos.craft.ciudad.MaquinaTorre.Cofre;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayList;
import java.util.Arrays;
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
import net.minecraft.world.level.Level;

/**
 * La Torre: en cada planta hay tres cofres, dos con una esmeralda y uno con un creeper. Con cada esmeralda se sube y crece el premio; se cobra cuando se quiera, y un creeper lo termina todo.
 * Lo que se ve está en {@link MaquinaTorre}. Dónde están los creepers se sortea al pagar. Lo que devuelve lo comprueba herramientas/pruebas/casino_maquinas.py.
 */
public final class Torre {
	static final int PRECIO = 50;
	/** Lo que se cobra después de cada planta. La primera devuelve la mitad de la apuesta: se gana desde la segunda. */
	static final int[] PAGA = {25, 65, 110, 180, 300, 480, 750, 1150};
	/** Desde qué premio se celebra como grande. */
	private static final int GRANDE = 300;
	/** Sin tocar nada durante ese tiempo, o si se aleja más de esos bloques, cobra solo. */
	private static final int ESPERA = 20 * 45;
	private static final double LEJOS = 14;
	/** Entre un clic y otro: con el botón apretado, el juego manda uno cada pocos tics. */
	private static final int SEGUIDOS = 7;
	/** Lo que se queda a la vista el resultado. */
	private static final int QUEDA = 34;

	private static final Map<MaquinaTorre, Partida> PARTIDAS = new HashMap<>();

	private Torre() {
	}

	private static final class Partida {
		final MaquinaTorre maquina;
		final UUID quien;
		final String nombre;
		final Caja.Jugada caja;
		/** En qué cofre está el creeper de cada planta. */
		final int[] creeper = new int[MaquinaTorre.PLANTAS];
		int planta;
		/** Los tics que han pasado desde el último clic. */
		int quieto;
		boolean acabada;

		Partida(MaquinaTorre maquina, ServerPlayer j, Caja.Jugada caja) {
			this.maquina = maquina;
			this.quien = j.getUUID();
			this.nombre = j.getGameProfile().name();
			this.caja = caja;
			Arrays.setAll(this.creeper, f -> Azar.SORTEO.nextInt(MaquinaTorre.COFRES));
		}

		int lleva() {
			return this.planta == 0 ? 0 : PAGA[this.planta - 1];
		}
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		for (MaquinaTorre m : MaquinaTorre.todas()) {
			if (m.es(p.getX(), p.getY(), p.getZ())) {
				return j -> {
					Partida q = PARTIDAS.get(m);
					if (q != null && q.quien.equals(j.getUUID())) {
						tocar(j, q);
					} else {
						Maquinas.tocar(j, "torre", m.tabla(j, p.getY()), () -> jugar(j, m), Torre::ventana);
					}
				};
			}
		}
		return null;
	}

	/** Desde el botón de la ventana: en la que tenga delante. */
	static void jugar(ServerPlayer j) {
		MaquinaTorre m = Maquinas.masCerca(j, MaquinaTorre.todas(), MaquinaTorre::delante);
		if (Maquinas.cerca(j, m == null ? null : m.delante(), "La Torre")) {
			jugar(j, m);
		}
	}

	// --- La partida ------------------------------------------------------------------------------------------------------

	private static void jugar(ServerPlayer j, MaquinaTorre m) {
		Partida otra = PARTIDAS.get(m);
		if (otra != null) {
			if (!otra.quien.equals(j.getUUID())) {
				Maquinas.ensenar(j, "&eAhora juega " + otra.nombre + ". Espera a que termine");
			}
			return;
		}
		Caja.Jugada caja = Caja.abrir(j, "La Torre", PRECIO, PRECIO);
		if (caja == null) {
			return;
		}
		Partida q = new Partida(m, j, caja);
		PARTIDAS.put(m, q);
		caja.alIrse(() -> irse(q));
		m.empieza();
		m.pagar(q.quien, 2);
		Maquinas.cifras(-PRECIO, 0.8F, m.junto(), m.rumbo(), 30);
		SonidoSuerte.sonar(m.delante(), q.quien, "torre_abre", 0.7F, 0.8F, SoundEvents.IRON_DOOR_OPEN);
		Maquinas.ensenar(j, "&fElige un cofre de la planta iluminada");
	}

	private static void tocar(ServerPlayer j, Partida q) {
		if (q.acabada || q.quieto < SEGUIDOS) {
			q.quieto = q.acabada ? q.quieto : 0;
			return;
		}
		q.quieto = 0;
		MaquinaTorre.Toque toque = q.maquina.toca(j);
		if (toque != null && toque.cobra()) {
			if (q.planta == 0) {
				Maquinas.ensenar(j, "&eAbre antes un cofre de la planta iluminada");
			} else {
				cobrar(q);
			}
		} else if (toque == null || toque.planta() != q.planta) {
			Maquinas.ensenar(j, "&eElige un cofre de la planta iluminada" + (q.planta == 0 ? "" : " o pulsa el botón para cobrar &f¤" + q.lleva()));
		} else {
			abrir(j, q, toque.cofre());
		}
	}

	private static void abrir(ServerPlayer j, Partida q, int cofre) {
		MaquinaTorre m = q.maquina;
		int f = q.planta;
		boolean creeper = q.creeper[f] == cofre;
		m.abre(f, cofre, creeper ? Cofre.CREEPER : Cofre.ESMERALDA, true);
		m.salta(f, cofre, creeper);
		if (creeper) {
			ensenar(q, f, cofre);
			q.caja.debe(0);
			q.caja.pagar();
			acabar(q);
			m.acaba("¡Creeper!", false, 0);
			SonidoSuerte.sonar(m.delante(), q.quien, "torre_no", 0.9F, 1, SoundEvents.GENERIC_EXPLODE.value());
			Maquinas.ensenar(j, "&cUn creeper. &fHabías llegado a la planta " + (f + 1));
			return;
		}
		q.planta++;
		if (q.planta == MaquinaTorre.PLANTAS) {
			cobrar(q);
			return;
		}
		// Lo que lleva ya es suyo si se corta el servidor.
		q.caja.debe(q.lleva());
		m.sube(q.planta, q.lleva());
		SonidoSuerte.sonar(m.delante(), q.quien, "torre_si", 0.8F, Maquinas.nota(2 * f - 5), SoundEvents.NOTE_BLOCK_BELL.value());
		Maquinas.ensenar(j, "&aEsmeralda. &fCobra &e¤" + q.lleva() + " &fo sube a por &e¤" + Texto.numero(PAGA[q.planta]));
	}

	/** Lo que había en los demás cofres de esa planta. */
	private static void ensenar(Partida q, int planta, int menos) {
		for (int c = 0; c < MaquinaTorre.COFRES; c++) {
			if (c != menos) {
				q.maquina.abre(planta, c, q.creeper[planta] == c ? Cofre.CREEPER : Cofre.ESMERALDA, false);
			}
		}
	}

	private static void cobrar(Partida q) {
		MaquinaTorre m = q.maquina;
		int gana = q.lleva();
		boolean cima = q.planta == MaquinaTorre.PLANTAS, grande = gana >= GRANDE;
		q.caja.debe(gana);
		q.caja.pagar();
		if (!cima) {
			ensenar(q, q.planta, -1);
		}
		acabar(q);
		m.acaba(cima ? "¡Cima!" : "Cobras", true, gana);
		m.chispas(m.cofre(q.planta - 1, 1), cima ? 90 : grande ? 40 : 14);
		SonidoSuerte.sonar(m.delante(), q.quien, cima ? "torre_cima" : grande ? "caida_grande" : "caida_gana", grande ? 1 : 0.85F, 1, cima ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : grande ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BELL.value());
		Maquinas.cifras(gana, grande ? 1.3F : 1, m.letrero(), m.rumbo(), grande ? 50 : 30);
		m.dar(q.quien, Maquinas.caen(gana, PRECIO));
		ServerPlayer j = Maquinas.jugador(q.quien);
		if (j != null) {
			Maquinas.ensenar(j, (cima ? "&6&l¡Has llegado a la cima! &aGanas &e¤" : (gana < PRECIO ? "&f" : "&a") + "Cobras &e¤") + Texto.numero(gana));
		}
		Casino.premio(q.quien, "La Torre", gana, m.encima(), m.rumbo());
	}

	private static void acabar(Partida q) {
		q.acabada = true;
		q.quieto = 0;
	}

	static void tick() {
		for (Partida q : List.copyOf(PARTIDAS.values())) {
			q.quieto++;
			if (q.acabada) {
				if (q.quieto >= QUEDA) {
					PARTIDAS.remove(q.maquina);
					q.maquina.cerrar();
					q.maquina.descansa();
				}
				continue;
			}
			ServerPlayer j = Maquinas.jugador(q.quien);
			if (q.quieto > ESPERA || j == null || j.level().dimension() != Level.OVERWORLD || j.position().distanceTo(q.maquina.delante()) > LEJOS) {
				if (q.planta > 0) {
					cobrar(q);
				} else {
					devolver(q);
				}
			}
		}
		MaquinaTorre.todas().forEach(MaquinaTorre::tick);
	}

	/** No ha abierto ningún cofre: recupera la apuesta. */
	private static void devolver(Partida q) {
		q.caja.pagar();
		acabar(q);
		q.maquina.acaba("Devuelta", true, PRECIO);
	}

	/** Se va del servidor a mitad, o el servidor se apaga: la caja le entrega lo que lleva o, si no ha abierto ninguno, su apuesta. */
	private static void irse(Partida q) {
		acabar(q);
		q.maquina.acaba("Cobra", true, q.caja.debe());
	}

	// --- La ventana ------------------------------------------------------------------------------------------------------

	/** Con qué probabilidad se llega a esa planta. */
	static double llega(int planta) {
		return Math.pow((MaquinaTorre.COFRES - 1.0) / MaquinaTorre.COFRES, planta + 1);
	}

	static void ventana(ServerPlayer j) {
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (int f = MaquinaTorre.PLANTAS - 1; f >= 0; f--) {
			filas.add(List.of(Texto.de("&f" + (f + 1)), Texto.de("&e¤" + Texto.numero(PAGA[f])), Texto.de("&f" + Megaloot.porcentaje(llega(f)))));
		}
		List<DialogBody> cuerpo = List.of(
			texto("&fEn cada planta hay dos esmeraldas y un creeper. Cobra antes de encontrarlo."),
			Ventanas.vista("torre", "", Ventanas.tabla("Planta:230,Premio:230,Llegas", filas)),
			Ventanas.cartel("clasica", "torre_0_3d", "Premio mayor", PAGA[PAGA.length - 1], Maquinas.monedas(j), new Ventanas.Cifra("Esmeraldas en cada planta", "2 de 3").marca("titulo=Esmeraldas").nota("En cada planta"))
		);
		Maquinas.ventana(j, "La Torre", "torre", cuerpo, PRECIO, "/casino torre");
	}
}
