package gg.calvos.craft.juego;

import gg.calvos.craft.juego.Coleccion.Apartado;
import gg.calvos.craft.juego.Coleccion.Estado;
import gg.calvos.craft.red.VestidorClic;
import gg.calvos.craft.red.VestidorPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** El aura y el título, elegidos desde el inventario del modpack (cliente/PanelVestidor.java). Cuáles tiene cada uno y qué pasa al elegirlos lo dice {@link Coleccion}, igual que en «Mi colección». */
public final class Vestidor {
	/** Cada cuánto se mira si algo ha cambiado. */
	private static final int CADA = 20;
	/** De qué dependía lo último que se le ha contado a cada uno con el modpack. */
	private static final Map<UUID, Integer> ENVIADO = new HashMap<>();

	private Vestidor() {
	}

	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(VestidorPayload.TYPE, VestidorPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(VestidorClic.TYPE, VestidorClic.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(VestidorClic.TYPE, (c, ctx) -> ctx.server().execute(() -> pulsar(ctx.player(), c)));
	}

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % CADA != 0) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(j, VestidorPayload.TYPE) && Sesion.iniciada(j) && !Objects.equals(ENVIADO.get(j.getUUID()), firma(j.getUUID()))) {
				enviar(j, "");
			}
		}
	}

	public static void salir(UUID id) {
		ENVIADO.remove(id);
	}

	/** Lo que se gana o se elige: mientras no cambie, no hay nada nuevo que contar. El rango y el título de quien gana la semana no están en la cuenta. */
	private static int firma(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return Objects.hash(c.aura, c.auras, c.titulo, c.titulos, Rango.titulo(id), Rango.falta(id), id.equals(Marcador.campeon()));
	}

	private static void enviar(ServerPlayer j, String dice) {
		ENVIADO.put(j.getUUID(), firma(j.getUUID()));
		ServerPlayNetworking.send(j, new VestidorPayload(dice, lista(j, Apartado.AURAS), lista(j, Apartado.TITULOS)));
	}

	private static Stream<Coleccion.Pieza> piezas(ServerPlayer j, Apartado a) {
		return a.grupos(j).stream().flatMap(g -> g.piezas().stream());
	}

	private static List<VestidorPayload.Pieza> lista(ServerPlayer j, Apartado a) {
		return piezas(j, a).map(p -> new VestidorPayload.Pieza(
			p.clave(), p.nombre(), p.color(), p.clave().equals(VestidorPayload.RANGO) ? Rango.falta(j.getUUID()) : p.que(), p.pie(), p.estado() == Estado.EN_USO ? 2 : p.suya() ? 1 : 0
		)).toList();
	}

	/** Se decide con lo que tiene ahora, no con lo que se veía al pulsar. Lo que aún no es suyo se consigue en «Mi colección», con su precio a la vista. */
	private static void pulsar(ServerPlayer j, VestidorClic c) {
		if (!Sesion.iniciada(j) || !ServerPlayNetworking.canSend(j, VestidorPayload.TYPE)) {
			return;
		}
		Apartado a = c.que() == VestidorClic.AURA ? Apartado.AURAS : c.que() == VestidorClic.TITULO ? Apartado.TITULOS : null;
		String dice = a == null ? null : piezas(j, a).filter(p -> p.clave().equals(c.clave()) && p.suya() && p.accion().directa()).findFirst().map(p -> p.accion().hacer().apply(j)).orElse(null);
		enviar(j, dice == null ? "" : dice);
	}
}
