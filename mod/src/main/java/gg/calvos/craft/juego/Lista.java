package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.red.ListaPayload;
import gg.calvos.craft.red.ListaPayload.Lugar;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Cuenta a quien lleva el modpack qué hace cada jugador, para la lista de la tecla Tab (cliente/ListaJugadores.java).
 * Los demás ven la de Solstice (tablist, en config.conf).
 */
public final class Lista {
	private static final int CADA = 20;
	/** Lo último que recibió cada uno: solo se manda si cambia algo. */
	private static final Map<UUID, ListaPayload> ENVIADO = new HashMap<>();

	private Lista() {
	}

	public static void olvidar(UUID id) {
		ENVIADO.remove(id);
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0 || servidor.getPlayerCount() == 0) {
			return;
		}
		ListaPayload lista = new ListaPayload(servidor.getMaxPlayers(), servidor.getPlayerList().getPlayers().stream().map(Lista::ficha).toList());
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(j, ListaPayload.TYPE) && !lista.equals(ENVIADO.put(j.getUUID(), lista))) {
				ServerPlayNetworking.send(j, lista);
			}
		}
	}

	private static ListaPayload.Jugador ficha(ServerPlayer j) {
		Caprichos.Capricho titulo = Caprichos.Clase.TITULO.puesto(j.getUUID());
		boolean ausente = FabricLoader.getInstance().isModLoaded("placeholder-api") && Rotulos.ausente(j);
		return new ListaPayload.Jugador(j.getUUID(), lugar(j), ausente, Ordenes.admin(j.createCommandSourceStack()), Acceso.conLauncher(j), titulo == null ? "" : titulo.nombre(), titulo == null ? 0 : titulo.color());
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
