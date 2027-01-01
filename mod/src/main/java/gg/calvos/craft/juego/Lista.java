package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.red.ListaPayload;
import gg.calvos.craft.red.ListaPayload.Lugar;
import io.netty.buffer.Unpooled;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Cuenta a quien lleva el modpack qué hace cada jugador, para la lista de la tecla Tab (cliente/ListaJugadores.java).
 * Los demás ven la de Solstice (tablist, en config.conf). En las dos, los amigos salen los primeros; en Bedrock el orden lo pone su propio juego.
 */
public final class Lista {
	private static final int CADA = 20;
	/** Lo último que recibió cada uno: solo se manda si cambia algo. */
	private static final Map<UUID, ListaPayload> ENVIADO = new HashMap<>();
	/** De quien ve la de Minecraft, los amigos que tiene delante. */
	private static final Map<UUID, Set<UUID>> DELANTE = new HashMap<>();

	private Lista() {
	}

	public static void olvidar(UUID id) {
		ENVIADO.remove(id);
		DELANTE.remove(id);
		DELANTE.values().forEach(l -> l.remove(id));
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0 || servidor.getPlayerCount() == 0) {
			return;
		}
		List<ListaPayload.Jugador> todos = servidor.getPlayerList().getPlayers().stream().map(Lista::ficha).toList();
		Set<UUID> ocultos = servidor.getPlayerList().getPlayers().stream().filter(Visible::oculto).map(ServerPlayer::getUUID).collect(Collectors.toSet());
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			boolean admin = Ordenes.admin(j);
			List<ListaPayload.Jugador> ve = todos.stream().filter(q -> admin || q.id().equals(j.getUUID()) || !ocultos.contains(q.id())).toList();
			Set<UUID> amigos = Sesion.iniciada(j) ? Amistades.amigos(j.getUUID()) : Set.of();
			if (ServerPlayNetworking.canSend(j, ListaPayload.TYPE)) {
				ListaPayload lista = new ListaPayload(servidor.getMaxPlayers(), ve.stream().map(q -> q.amigo(amigos.contains(q.id()))).toList());
				if (!lista.equals(ENVIADO.put(j.getUUID(), lista))) {
					ServerPlayNetworking.send(j, lista);
				}
			} else if (!Bedrock.es(j)) {
				ordenar(j, ve.stream().map(ListaPayload.Jugador::id).filter(amigos::contains).collect(Collectors.toSet()));
			}
		}
	}

	/** En la lista de Minecraft, delante va quien tiene el número más alto. Solo se cambia a quien le toca: el resto sigue en cero. */
	private static void ordenar(ServerPlayer j, Set<UUID> amigos) {
		Set<UUID> antes = DELANTE.computeIfAbsent(j.getUUID(), k -> new HashSet<>());
		Map<UUID, Integer> cambian = new HashMap<>();
		amigos.stream().filter(id -> !antes.contains(id)).forEach(id -> cambian.put(id, 1));
		antes.stream().filter(id -> !amigos.contains(id)).forEach(id -> cambian.put(id, 0));
		if (cambian.isEmpty()) {
			return;
		}
		DELANTE.put(j.getUUID(), new HashSet<>(amigos));
		RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), j.registryAccess());
		try {
			// El orden es distinto para cada uno, y el paquete solo se puede hacer con el del servidor: se escribe tal como viaja.
			b.writeEnumSet(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LIST_ORDER), ClientboundPlayerInfoUpdatePacket.Action.class);
			b.writeVarInt(cambian.size());
			cambian.forEach((id, orden) -> {
				b.writeUUID(id);
				b.writeVarInt(orden);
			});
			j.connection.send(ClientboundPlayerInfoUpdatePacket.STREAM_CODEC.decode(b));
		} finally {
			b.release();
		}
	}

	private static ListaPayload.Jugador ficha(ServerPlayer j) {
		Caprichos.Capricho titulo = Caprichos.escrito(j.getUUID());
		boolean ausente = FabricLoader.getInstance().isModLoaded("placeholder-api") && Rotulos.ausente(j);
		return new ListaPayload.Jugador(j.getUUID(), lugar(j), ausente, Ordenes.admin(j), Acceso.conLauncher(j), Bedrock.es(j), false, titulo == null ? "" : titulo.nombre(), titulo == null ? 0 : titulo.color());
	}

	/** Nunca las coordenadas: solo la clase de sitio. De quien observa o va invisible no se dice nada. */
	private static Lugar lugar(ServerPlayer j) {
		Level nivel = j.level();
		if (!Sesion.iniciada(j) || nivel.dimension() == CalvosCraft.LIMBO) {
			return Lugar.ENTRANDO;
		}
		if (Juegos.juega(j)) {
			return Lugar.JUEGOS;
		}
		if (j.isSpectator() || j.isInvisible()) {
			return Lugar.NINGUNO;
		}
		if (nivel.dimension() == Level.NETHER) {
			return Lugar.NETHER;
		}
		if (nivel.dimension() == Level.END) {
			return Lugar.END;
		}
		if (nivel.dimension() != Level.OVERWORLD) {
			return Lugar.NINGUNO;
		}
		int zona = Plano.zona(j.getBlockX(), j.getBlockZ());
		if (zona <= 0) {
			return zona == 0 ? Lugar.CIUDAD : Lugar.SALVAJE;
		}
		Parcelas.Titulo dueno = Parcelas.titulo(zona);
		return dueno == null ? Lugar.CIUDAD : dueno.dueno.equals(j.getUUID()) ? Lugar.PARCELA : Lugar.VISITA;
	}
}
