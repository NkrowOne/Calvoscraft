package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.MesaRuleta.Fase;
import gg.calvos.craft.juego.MesaRuleta.Partida;
import gg.calvos.craft.red.RuletaClic;
import gg.calvos.craft.red.RuletaPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** La ventana de la ruleta del modpack (cliente/RuletaPropia.java): quién la tiene abierta, lo que ve y lo que pide. Los demás apuestan desde {@link MenuRuleta}. */
public final class VentanaRuleta {
	private static final Map<UUID, Partida> ABIERTAS = new HashMap<>();
	/** Lo último que ha dicho el crupier de cada mesa. */
	private static final Map<Partida, String> DICE = new HashMap<>();

	private VentanaRuleta() {
	}

	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(RuletaPayload.TYPE, RuletaPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RuletaClic.TYPE, RuletaClic.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RuletaClic.TYPE, (c, ctx) -> ctx.server().execute(() -> pulsar(ctx.player(), c)));
	}

	static void olvidar(UUID id) {
		ABIERTAS.remove(id);
	}

	/** @return si tiene el modpack y se le ha abierto */
	static boolean abrir(ServerPlayer j, Partida p) {
		if (!ServerPlayNetworking.canSend(j, RuletaPayload.TYPE)) {
			return false;
		}
		ABIERTAS.put(j.getUUID(), p);
		enviar(j, p, RuletaPayload.ABRE, p.fase() == Fase.LIBRE ? Vecinos.fraseTienda(j, puesto(p)) : DICE.getOrDefault(p, ""), "");
		return true;
	}

	private static String puesto(Partida p) {
		return MesasCasino.RULETA_DE + p.cual;
	}

	private static List<ServerPlayer> miran(Partida p) {
		return CalvosCraft.servidor().getPlayerList().getPlayers().stream().filter(j -> ABIERTAS.get(j.getUUID()) == p).toList();
	}

	/** Si alguien la tiene abierta y todavía no ha apostado. */
	static boolean atentos(Partida p) {
		return miran(p).stream().anyMatch(j -> p.de(j.getUUID()) == null);
	}

	/** Se lo cuenta a todos los de esa mesa. */
	static void contar(Partida p, String frase) {
		DICE.put(p, frase);
		contar(p);
	}

	static void contar(Partida p) {
		miran(p).forEach(j -> enviar(j, p, RuletaPayload.SIGUE, DICE.getOrDefault(p, ""), ""));
	}

	/** A quien se ha alejado de la mesa se le cierra. */
	static void repasar(Partida p) {
		for (ServerPlayer j : miran(p)) {
			if (!j.isAlive() || !p.cerca(j)) {
				olvidar(j.getUUID());
				enviar(j, p, RuletaPayload.CIERRA, "", "");
			}
		}
	}

	private static void enviar(ServerPlayer j, Partida p, int que, String frase, String aviso) {
		MesaRuleta.Apuesta mia = p.de(j.getUUID());
		int[] nada = new int[Tapete.CASILLAS], ultimas = MesaRuleta.ultima(j.getUUID());
		boolean sale = p.fase() == Fase.RESULTADO;
		ServerPlayNetworking.send(j, new RuletaPayload(que, p.fase().ordinal(), p.tics(), p.numero(), Parcelas.cuenta(j.getUUID()).monedas, Vecinos.nombre(Vecinos.quienAtiende(puesto(p))), frase, aviso, List.copyOf(p.salidos()), mia == null ? nada : mia.pone, ultimas == null ? nada : ultimas,
			p.apuestas().stream().map(a -> new RuletaPayload.Alguien(a.quien, a.nombre, a.total(), sale ? a.recibe : 0)).toList()));
	}

	private static void pulsar(ServerPlayer j, RuletaClic c) {
		Partida p = ABIERTAS.get(j.getUUID());
		if (p == null) {
			return;
		}
		if (c.pone() == null) {
			olvidar(j.getUUID());
			return;
		}
		String no = p.apostar(j, c.pone());
		if (no != null) {
			Suerte.negar(j);
		}
		enviar(j, p, no == null ? RuletaPayload.HECHO : RuletaPayload.SIGUE, DICE.getOrDefault(p, ""), no == null ? "" : no);
	}
}
