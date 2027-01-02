package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.ciudad.MaquinaCohete;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * El Cohete: con un clic despega y, mientras sube, crece lo que se gana. Con otro clic se cobra; si explota antes, no se gana nada. Lo que se ve está en {@link MaquinaCohete}.
 * Al despegar paga la mitad de la apuesta, así que quien cobra antes de x1 pierde parte. Hasta dónde va a llegar se sortea al pagar. Desde x1 devuelve de media lo mismo, se cobre cuando se cobre: lo comprueba herramientas/pruebas/casino_maquinas.py.
 */
public final class Cohete {
	static final int PRECIO = 25;
	/** Una de cada tantas partidas explota antes de x1, y nunca por debajo de {@link #SEGURO}: explotar nada más despegar parecería un fallo. */
	static final int TEMPRANO = 7;
	static final double SEGURO = 0.6;
	/** Lo que devuelve desde x1: llega a x10, por ejemplo, 0,857 de cada diez veces. */
	static final double DEVUELVE = 1 - 1.0 / TEMPRANO;
	/** Los tics en los que un doble clic al despegar no cobra. */
	private static final int SEGUIDOS = 7;
	/** Las alturas de la ventana. */
	private static final double[] ALTURAS = {MaquinaCohete.EMPIEZA, 1, 1.5, 2, 5, 10, 25, MaquinaCohete.LUNA};
	/** Si se aleja más que esto, en bloques, cobra solo. */
	private static final double LEJOS = 14;
	private static final int CADA_PULSO = 6;

	private static final Map<MaquinaCohete, Vuelo> VUELOS = new HashMap<>();

	private Cohete() {
	}

	private static final class Vuelo {
		final MaquinaCohete maquina;
		final UUID quien;
		final String nombre;
		final Caja.Jugada caja;
		final double explota;
		int t;

		Vuelo(MaquinaCohete maquina, ServerPlayer j, Caja.Jugada caja, double explota) {
			this.maquina = maquina;
			this.quien = j.getUUID();
			this.nombre = j.getGameProfile().name();
			this.caja = caja;
			this.explota = explota;
		}

		double veces() {
			return Cohete.veces(this.t);
		}
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		for (MaquinaCohete m : MaquinaCohete.todas()) {
			if (m.es(p.getX(), p.getY(), p.getZ())) {
				return j -> {
					Vuelo v = VUELOS.get(m);
					if (v != null && v.quien.equals(j.getUUID())) { // Con el suyo en marcha, toque donde toque, cobra.
						tocar(v);
					} else {
						Maquinas.tocar(j, "cohete", m.tabla(j, p.getY()), () -> jugar(j, m), Cohete::ventana);
					}
				};
			}
		}
		return null;
	}

	/** Desde el botón de la ventana: en la que tenga delante. */
	static void jugar(ServerPlayer j) {
		MaquinaCohete m = Maquinas.masCerca(j, MaquinaCohete.todas(), MaquinaCohete::delante);
		if (Maquinas.cerca(j, m == null ? null : m.delante(), "El Cohete")) {
			jugar(j, m);
		}
	}

	// --- Las cuentas -----------------------------------------------------------------------------------------------------

	/** Cuántas veces la apuesta se ganan al cobrar en ese tic. */
	static double veces(int tic) {
		return MaquinaCohete.EMPIEZA * Math.pow(MaquinaCohete.LUNA / MaquinaCohete.EMPIEZA, (double) tic / MaquinaCohete.SUBE);
	}

	/** La probabilidad de llegar a ese premio: desde x1, {@link #DEVUELVE} partido por él; antes, las explosiones se reparten por igual. */
	static double probable(double veces) {
		return veces >= 1 ? DEVUELVE / veces : 1 - (1 - DEVUELVE) * Math.max(0, veces - SEGURO) / (1 - SEGURO);
	}

	/** Hasta dónde llega: el premio que se alcanza con esa probabilidad, al revés que {@link #probable}. @param azar de 0 a 1 */
	static double llega(double azar) {
		return azar < DEVUELVE ? DEVUELVE / azar : SEGURO + (1 - SEGURO) * (1 - azar) / (1 - DEVUELVE);
	}

	static int gana(double veces) {
		return (int) Math.round(PRECIO * veces);
	}

	/** Lo que se gana al llegar a la Luna. */
	static int mayor() {
		return gana(MaquinaCohete.LUNA);
	}

	/** «x3,42», «x12,5», «x100». */
	static String dice(double veces) {
		return "x" + (veces >= 99.95 ? String.valueOf(MaquinaCohete.LUNA) : String.format(Locale.ROOT, veces < 10 ? "%.2f" : "%.1f", veces).replace('.', ','));
	}

	// --- La partida ------------------------------------------------------------------------------------------------------

	private static void jugar(ServerPlayer j, MaquinaCohete m) {
		Vuelo otro = VUELOS.get(m);
		if (otro != null) {
			Maquinas.ensenar(j, "&eAhora juega " + otro.nombre + ". Espera a que termine");
			return;
		}
		if (!m.listo()) { // Un clic de más al explotar no paga otro.
			return;
		}
		Caja.Jugada caja = Caja.abrir(j, "El Cohete", PRECIO, PRECIO);
		if (caja == null) {
			return;
		}
		Vuelo v = new Vuelo(m, j, caja, llega(Azar.SORTEO.nextDouble()));
		VUELOS.put(m, v);
		caja.alIrse(() -> irse(v));
		m.despega();
		m.pagar(v.quien, 1);
		Maquinas.cifras(-PRECIO, 0.8F, m.junto(), m.rumbo(), 30);
		SonidoSuerte.sonar(m.delante(), v.quien, "cohete_sale", 0.9F, 1, SoundEvents.FIREWORK_ROCKET_LAUNCH);
	}

	private static void tocar(Vuelo v) {
		if (v.t > SEGUIDOS) {
			cobrar(v);
		}
	}

	static void tick() {
		for (Vuelo v : List.copyOf(VUELOS.values())) {
			v.t++;
			ServerPlayer j = Maquinas.jugador(v.quien);
			double veces = v.veces();
			if (veces >= v.explota) {
				explotar(v, j);
			} else if (v.t >= MaquinaCohete.SUBE) {
				cobrar(v);
			} else if (j == null || j.level().dimension() != Level.OVERWORLD || j.position().distanceTo(v.maquina.delante()) > LEJOS) {
				cobrar(v);
			} else {
				subir(v, j, veces);
			}
		}
		MaquinaCohete.todas().forEach(MaquinaCohete::tick);
	}

	private static void subir(Vuelo v, ServerPlayer j, double veces) {
		v.maquina.sube(dice(veces), gana(veces), veces >= 1);
		if (v.t % CADA_PULSO == 0) { // Un pulso cada vez más agudo.
			SonidoSuerte.sonar(v.maquina.delante(), v.quien, "cohete_sube", 0.45F, Maquinas.nota(-9 + 21F * v.t / MaquinaCohete.SUBE), SoundEvents.NOTE_BLOCK_HAT.value());
		}
		if (j != null && v.t % 2 == 0) {
			Maquinas.ensenar(j, (veces < 1 ? "&f" : "&a") + "&l" + dice(veces) + "&r  &e¤" + Texto.numero(gana(veces)) + (v.t > SEGUIDOS ? "  &fHaz clic para cobrar" : ""));
		}
	}

	private static void explotar(Vuelo v, ServerPlayer j) {
		VUELOS.remove(v.maquina);
		v.caja.debe(0);
		v.caja.pagar();
		v.maquina.explota(dice(v.explota));
		SonidoSuerte.sonar(v.maquina.delante(), v.quien, "cohete_explota", 0.9F, 1, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST);
		if (j != null) {
			Maquinas.ensenar(j, "&fEl cohete ha explotado en &c" + dice(v.explota));
		}
	}

	private static void cobrar(Vuelo v) {
		MaquinaCohete m = v.maquina;
		VUELOS.remove(m);
		double veces = v.veces();
		int gana = gana(veces);
		boolean luna = v.t >= MaquinaCohete.SUBE, grande = veces >= 8, pierde = gana < PRECIO;
		Vec3 p = m.cohete();
		v.caja.debe(gana);
		v.caja.pagar();
		m.cobra(dice(veces), gana, luna ? 90 : grande ? 45 : pierde ? 0 : 18, luna ? 80 : grande ? 40 : MaquinaCohete.VUELVE);
		SonidoSuerte.sonar(m.delante(), v.quien, luna ? "cohete_luna" : "cohete_cobra", grande ? 1 : pierde ? 0.5F : 0.85F, 1, luna ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : grande ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BELL.value());
		Maquinas.cifras(gana, grande ? 1.3F : 1, p, m.rumbo(), grande ? 50 : 30);
		m.dar(v.quien, pierde ? 1 : Maquinas.caen(gana, PRECIO));
		ServerPlayer j = Maquinas.jugador(v.quien);
		if (j != null) {
			Maquinas.ensenar(j, luna ? "&6&l¡Has llegado a la Luna! &aGanas &e¤" + Texto.numero(gana) : (pierde ? "&f" : "&a") + "Cobras en " + dice(veces) + ": &e¤" + Texto.numero(gana));
		}
		Casino.premio(v.quien, "El Cohete", gana, m.encima(), m.rumbo());
	}

	/** Se va del servidor a mitad del vuelo, o el servidor se apaga: cobra lo que llevaba. */
	private static void irse(Vuelo v) {
		VUELOS.remove(v.maquina);
		double veces = v.veces();
		v.caja.debe(gana(veces));
		v.maquina.cobra(dice(veces), v.caja.debe(), 10, MaquinaCohete.VUELVE);
	}

	// --- La ventana ------------------------------------------------------------------------------------------------------

	static void ventana(ServerPlayer j) {
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (double a : ALTURAS) {
			filas.add(List.of(
				Texto.de("&f" + (a == Math.rint(a) ? "x" + (int) a : "x" + String.valueOf(a).replace('.', ','))), Texto.de("&e¤" + Texto.numero(gana(a))),
				Texto.de("&f" + Megaloot.porcentaje(probable(a)))
			));
		}
		List<DialogBody> cuerpo = List.of(
			texto("&fEmpieza en la mitad de lo que pagas y crece al subir. Haz clic otra vez para cobrar antes de que explote."),
			Ventanas.vista("cohete", "devuelve=" + DEVUELVE + ";precio=" + PRECIO, Ventanas.tabla("Si cobras en:230,Ganas:230,Llega", filas)),
			Ventanas.cartel("clasica", "cohete_0_3d", "Premio mayor", mayor(), Maquinas.monedas(j), new Ventanas.Cifra("Empiezas a ganar en", "x1").marca("titulo=Ganas desde"))
		);
		Maquinas.ventana(j, "El Cohete", "cohete", cuerpo, PRECIO, "/casino cohete");
	}
}
