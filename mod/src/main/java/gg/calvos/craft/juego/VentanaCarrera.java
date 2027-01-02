package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.red.CarreraClic;
import gg.calvos.craft.red.CarreraPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** La ventana de la carrera de cerdos del modpack (cliente/CarreraPropia.java): quién la tiene abierta, lo que ve y lo que pide. Los demás apuestan desde {@link MenuCarrera}. */
public final class VentanaCarrera {
	private static final Map<UUID, VentanaCarrera> ABIERTAS = new HashMap<>();

	private final ServerPlayer jugador;
	private String frase;

	private VentanaCarrera(ServerPlayer jugador) {
		this.jugador = jugador;
		this.frase = CarreraCerdos.de(jugador.getUUID()) != null ? "Ya tienes un cerdo en esta carrera. Suerte." : saludo();
	}

	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(CarreraPayload.TYPE, CarreraPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CarreraClic.TYPE, CarreraClic.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(CarreraClic.TYPE, (c, ctx) -> ctx.server().execute(() -> {
			VentanaCarrera v = ABIERTAS.get(ctx.player().getUUID());
			if (v != null && v.jugador == ctx.player()) {
				v.pulsar(c);
			}
		}));
	}

	static void olvidar(UUID id) {
		ABIERTAS.remove(id);
	}

	/** @return si tiene el modpack y se le ha abierto */
	static boolean abrir(ServerPlayer j) {
		if (!ServerPlayNetworking.canSend(j, CarreraPayload.TYPE)) {
			return false;
		}
		VentanaCarrera v = new VentanaCarrera(j);
		ABIERTAS.put(j.getUUID(), v);
		v.enviar(CarreraPayload.ABRE, "", CarreraCerdos.de(j.getUUID()));
		return true;
	}

	private static List<VentanaCarrera> todas() {
		return new ArrayList<>(ABIERTAS.values());
	}

	/** Si alguien la tiene abierta y aún no ha apostado: se le espera hasta el final de la cuenta atrás. */
	static boolean eligiendo() {
		return ABIERTAS.keySet().stream().anyMatch(id -> CarreraCerdos.de(id) == null);
	}

	/** Cómo van, o lo que queda para que salgan. */
	static void contar() {
		todas().forEach(v -> v.enviar(CarreraPayload.SIGUE, "", CarreraCerdos.de(v.jugador.getUUID())));
	}

	static void decir(String frase) {
		todas().forEach(v -> {
			v.frase = frase;
			v.enviar(CarreraPayload.SIGUE, "", CarreraCerdos.de(v.jugador.getUUID()));
		});
	}

	/** Lo que se cuenta de la carrera: sale con la próxima vez que se diga por dónde van. */
	static void narrar(String frase) {
		ABIERTAS.values().forEach(v -> v.frase = frase);
	}

	/** Ya hay ganador. @param apuestas las de la carrera que acaba de terminar */
	static void acabar(String frase, List<CarreraCerdos.Apuesta> apuestas) {
		for (VentanaCarrera v : todas()) {
			v.frase = frase;
			v.enviar(CarreraPayload.ACABA, "", apuestas.stream().filter(a -> a.quien.equals(v.jugador.getUUID())).findFirst().orElse(null));
		}
	}

	/** A quien se ha alejado se le cierra. */
	static void repasar() {
		for (VentanaCarrera v : todas()) {
			if (!v.jugador.isAlive() || v.jugador.hasDisconnected() || !CarreraCerdos.cerca(v.jugador)) {
				olvidar(v.jugador.getUUID());
				v.enviar(CarreraPayload.CIERRA, "", null);
			}
		}
	}

	static String saludo() {
		return CarreraCerdos.corren() ? "Están corriendo." : CarreraCerdos.cerradas() ? "Apuestas cerradas: están a punto de salir." : "Elige un cerdo. Seis corren y uno gana.";
	}

	private void enviar(int que, String aviso, CarreraCerdos.Apuesta mia) {
		if (!ServerPlayNetworking.canSend(this.jugador, CarreraPayload.TYPE)) {
			return;
		}
		boolean acaba = que == CarreraPayload.ACABA, igual = que == CarreraPayload.SIGUE && CarreraCerdos.fase() == CarreraCerdos.Fase.CARRERA;
		ServerPlayNetworking.send(this.jugador, new CarreraPayload(que, CarreraCerdos.fase().ordinal(), CarreraCerdos.faltan(), Parcelas.cuenta(this.jugador.getUUID()).monedas, this.frase, aviso,
			igual ? List.of() : cerdos(), CarreraCerdos.milesimas(), CarreraCerdos.clasificacion(), CarreraCerdos.ganadores(), igual ? List.of() : pista(),
			mia == null ? List.of() : List.of(mia.cerdo, mia.monedas, acaba ? mia.recibe() : -1),
			CarreraCerdos.apuestas().stream().map(a -> new CarreraPayload.Alguien(a.quien, Parcelas.nombre(a.quien), a.cerdo, a.monedas)).toList()));
	}

	private static List<CarreraPayload.Cerdo> cerdos() {
		return IntStream.range(0, CarreraCerdos.CERDOS.size()).mapToObj(c -> new CarreraPayload.Cerdo(CarreraCerdos.CERDOS.get(c), String.join(" ", CarreraCerdos.LEMAS[c]), CarreraCerdos.COLORES[c], CarreraCerdos.paga(c), CarreraCerdos.gana(c))).toList();
	}

	/** Lo que hay en el camino, en el orden que dice {@link CarreraPayload#pista}. */
	private static List<Integer> pista() {
		MesasCasino.Pista p = MesasCasino.pista();
		double meta = p.hastaMeta();
		List<Integer> l = new ArrayList<>();
		double[] charcos = p.charcos();
		l.add((int) Math.round(500 * p.hastaCasa() / meta));
		Arrays.stream(charcos).forEach(s -> l.add((int) Math.round(1000 * s / meta)));
		Arrays.stream(p.saltos()).forEach(s -> l.add((int) Math.round(1000 * s / meta)));
		return l;
	}

	private void pulsar(CarreraClic c) {
		if (c.que() == CarreraClic.CIERRA) {
			olvidar(this.jugador.getUUID());
		} else if (c.que() == CarreraClic.APUESTA && c.cerdo() >= 0 && c.cerdo() < CarreraCerdos.CERDOS.size() && IntStream.of(MenuMesa.FICHAS).anyMatch(f -> f == c.cuanto())) {
			String no = CarreraCerdos.apostar(this.jugador, c.cerdo(), c.cuanto());
			if (no != null) {
				Suerte.negar(this.jugador);
				this.enviar(CarreraPayload.SIGUE, no, CarreraCerdos.de(this.jugador.getUUID()));
				return;
			}
			this.frase = "Apuesta hecha. Mira la carrera desde aquí o sal al jardín: una flecha señala a " + CarreraCerdos.CERDOS.get(c.cerdo()) + ".";
			contar();
		}
	}
}
