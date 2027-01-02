package gg.calvos.craft.juego;

import gg.calvos.craft.juego.Veintiuna.Fase;
import gg.calvos.craft.juego.Veintiuna.Partida;
import gg.calvos.craft.juego.Veintiuna.Puesto;
import gg.calvos.craft.red.VeintiunaClic;
import gg.calvos.craft.red.VeintiunaPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** La ventana de la Veintiuna del modpack (cliente/VeintiunaPropia.java): quién la tiene abierta, lo que ve y lo que pide. Los demás juegan desde {@link MenuVeintiuna}. */
public final class VentanaVeintiuna implements Veintiuna.Mirada {
	private static final Map<UUID, VentanaVeintiuna> ABIERTAS = new HashMap<>();

	private final ServerPlayer jugador;
	private final Partida partida;
	private String frase;

	private VentanaVeintiuna(ServerPlayer jugador, Partida partida) {
		this.jugador = jugador;
		this.partida = partida;
		this.frase = MenuVeintiuna.saludo(partida);
	}

	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(VeintiunaPayload.TYPE, VeintiunaPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(VeintiunaClic.TYPE, VeintiunaClic.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(VeintiunaClic.TYPE, (c, ctx) -> ctx.server().execute(() -> {
			VentanaVeintiuna v = ABIERTAS.get(ctx.player().getUUID());
			if (v != null && v.jugador == ctx.player()) {
				v.pulsar(c);
			}
		}));
	}

	static void olvidar(UUID id) {
		ABIERTAS.remove(id);
	}

	static boolean abierta(UUID id) {
		return ABIERTAS.containsKey(id);
	}

	/** @return si tiene el modpack y se le ha abierto */
	static boolean abrir(ServerPlayer j, Partida p) {
		if (!ServerPlayNetworking.canSend(j, VeintiunaPayload.TYPE)) {
			return false;
		}
		VentanaVeintiuna v = new VentanaVeintiuna(j, p);
		ABIERTAS.put(j.getUUID(), v);
		v.enviar(VeintiunaPayload.ABRE, "");
		return true;
	}

	/** Las que hay abiertas en esa mesa. */
	static List<VentanaVeintiuna> de(Partida p) {
		return new ArrayList<>(ABIERTAS.values()).stream().filter(v -> v.partida == p).toList();
	}

	/** Algo ha cambiado en la mesa, aunque el crupier no diga nada. */
	static void contar(Partida p) {
		de(p).forEach(v -> v.enviar(VeintiunaPayload.SIGUE, ""));
	}

	/** A quien se ha alejado de la mesa se le cierra. */
	static void repasar(Partida p) {
		for (VentanaVeintiuna v : de(p)) {
			if (!v.jugador.isAlive() || v.jugador.hasDisconnected() || !p.cerca(v.jugador)) {
				olvidar(v.jugador.getUUID());
				v.enviar(VeintiunaPayload.CIERRA, "");
			}
		}
	}

	@Override
	public ServerPlayer quien() {
		return this.jugador;
	}

	@Override
	public String frase() {
		return this.frase;
	}

	@Override
	public boolean atento() {
		return true;
	}

	/** El tiempo lo lleva la propia ventana. */
	@Override
	public void reloj() {
	}

	@Override
	public void seguir(String frase, boolean importa) {
		this.frase = frase;
		this.enviar(VeintiunaPayload.SIGUE, "");
	}

	private void enviar(int que, String aviso) {
		Partida p = this.partida;
		if (!ServerPlayNetworking.canSend(this.jugador, VeintiunaPayload.TYPE)) {
			return;
		}
		Puesto mio = p.de(this.jugador.getUUID());
		int puede = (p.admite(mio) ? VeintiunaPayload.APOSTAR : 0) + (p.fase == Fase.TURNO && mio != null && !mio.hecho ? VeintiunaPayload.DECIDIR : 0) + (p.dobla(this.jugador) ? VeintiunaPayload.DOBLAR : 0);
		ServerPlayNetworking.send(this.jugador, new VeintiunaPayload(que, p.fase.ordinal(), p.quedan(), puede, Parcelas.cuenta(this.jugador.getUUID()).monedas, p.quien(), this.frase, aviso, p.delCrupier(),
			IntStream.range(0, p.puestos.length).filter(k -> p.puestos[k] != null).mapToObj(k -> {
				Puesto q = p.puestos[k];
				return new VeintiunaPayload.Puesto(k, q.quien, Parcelas.nombre(q.quien), q.apuesta, q.hecho, q.recibe, List.copyOf(q.alaVista()));
			}).toList()));
	}

	private void pulsar(VeintiunaClic c) {
		switch (c.que()) {
			case VeintiunaClic.CIERRA -> olvidar(this.jugador.getUUID());
			case VeintiunaClic.APUESTA -> {
				if (IntStream.of(MenuMesa.FICHAS).noneMatch(f -> f == c.cuanto())) {
					return;
				}
				String no = this.partida.apostar(this.jugador, c.cuanto());
				if (no != null) {
					Suerte.negar(this.jugador);
					this.enviar(VeintiunaPayload.SIGUE, no);
				} else {
					this.seguir("Hecho. Suerte.", false);
				}
			}
			case VeintiunaClic.PIDE -> this.partida.pedir(this.jugador);
			case VeintiunaClic.PLANTA -> this.partida.plantarse(this.jugador);
			case VeintiunaClic.DOBLA -> this.partida.doblar(this.jugador);
			default -> {
			}
		}
	}
}
