package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AvisoPayload;
import gg.calvos.craft.red.RecordatorioPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * A los diez segundos de entrar, lo que tiene pendiente y con qué tecla se abre «Mi perfil». Con el modpack, una tarjeta arriba a la izquierda (cliente/TarjetaMenu).
 * Sin él y en Bedrock no existe la tecla: una línea en el chat, con la orden. El aviso con forma de logro diría «Objetivo conseguido».
 */
final class Recordatorio {
	private static final int TARDA = 10 * 20, A_LA_VISTA = 8 * 20;
	/** Lo que espera a que termine un combate o una partida. Después ya no viene a cuento. */
	private static final int ESPERA = 2 * 60 * 20;
	/** Las cosas que se nombran; las demás se cuentan. */
	private static final int CABEN = 3;
	private static final Map<UUID, Integer> CUANDO = new HashMap<>();
	private static final Set<UUID> A_LA_VISTA_DE = new HashSet<>();

	private Recordatorio() {
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	static void entrar(ServerPlayer j) {
		CUANDO.put(j.getUUID(), ahora() + TARDA);
	}

	/** En esta entrada, no: ya se le ha enseñado otra cosa, o ha abierto el menú sin que nadie se lo recuerde. */
	static void dejar(ServerPlayer j) {
		CUANDO.remove(j.getUUID());
		if (A_LA_VISTA_DE.remove(j.getUUID())) {
			ServerPlayNetworking.send(j, new RecordatorioPayload("", "", "", 0));
		}
	}

	static void salir(UUID id) {
		CUANDO.remove(id);
		A_LA_VISTA_DE.remove(id);
	}

	/** Cada segundo, con quien ya ha entrado. */
	static void tick(ServerPlayer j) {
		Integer cuando = CUANDO.get(j.getUUID());
		if (cuando == null || ahora() < cuando) {
			return;
		}
		if (ahora() > cuando + ESPERA) {
			CUANDO.remove(j.getUUID());
		} else if (j.isAlive() && !j.isSpectator() && !Juegos.juega(j) && !Combate.enCombate(j) && j.containerMenu == j.inventoryMenu) {
			CUANDO.remove(j.getUUID());
			mostrar(j);
		}
	}

	private static void mostrar(ServerPlayer j) {
		Map<String, Integer> l = Perfil.pendientes(j);
		int n = l.values().stream().mapToInt(i -> i).sum();
		String titulo = n == 0 ? "Tu menú" : n == 1 ? "Una cosa pendiente" : n + " cosas pendientes";
		String detalle = n == 0 ? "Misiones, viajes, amigos y tu casa." : frase(l) + ".";
		if (ServerPlayNetworking.canSend(j, RecordatorioPayload.TYPE)) {
			A_LA_VISTA_DE.add(j.getUUID());
			ServerPlayNetworking.send(j, new RecordatorioPayload("perfil", titulo, detalle, A_LA_VISTA));
			return;
		}
		MutableComponent linea = Texto.destacado("consejo", "&f&l" + titulo + "&f" + (n == 0 ? ". " : ": ") + (n == 0 ? detalle : minuscula(detalle)) + " ");
		if (Bedrock.es(j)) {
			linea.append(Texto.de("Escribe &e/perfil&f."));
		} else if (ServerPlayNetworking.canSend(j, AvisoPayload.TYPE)) { // Un modpack anterior: tiene la tecla, pero no la tarjeta.
			linea.append(Texto.de("Pulsa ")).append(Component.keybind("key.calvoscraft.perfil").withStyle(ChatFormatting.YELLOW)).append(Texto.de("."));
		} else {
			linea.append(Texto.boton("&a[Abrir]", "/perfil", "&7/perfil"));
		}
		j.sendSystemMessage(linea);
	}

	/** «Tu regalo de hoy, 2 paquetes y un aviso» */
	private static String frase(Map<String, Integer> l) {
		List<String> dichas = new ArrayList<>(l.keySet());
		if (dichas.size() > CABEN) {
			dichas = new ArrayList<>(dichas.subList(0, CABEN - 1));
			dichas.add(l.values().stream().skip(CABEN - 1).mapToInt(i -> i).sum() + " cosas más");
		}
		String s = dichas.size() == 1 ? dichas.getFirst() : String.join(", ", dichas.subList(0, dichas.size() - 1)) + " y " + dichas.getLast();
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static String minuscula(String s) {
		return Character.toLowerCase(s.charAt(0)) + s.substring(1);
	}
}
