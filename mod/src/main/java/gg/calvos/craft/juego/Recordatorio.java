package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AvisoPayload;
import gg.calvos.craft.red.RecordatorioPayload;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * A los diez segundos de entrar, lo que tiene pendiente y con qué tecla se abre «Mi perfil». Con el modpack, un tablón con notas al lado del minimapa (cliente/TarjetaMenu).
 * En Bedrock, una tarjeta dorada, y «Mi perfil» se abre con el gesto de {@link AvisosBedrock}. Sin el modpack no existe la tecla: una línea en el chat, con su botón.
 * No insiste: ver {@link #DESCANSA}. Se puede silenciar (ver Notificaciones).
 */
final class Recordatorio {
	private static final int TARDA = 10 * 20;
	/** Lo que está a la vista: algo más por cada asunto, para que dé tiempo a leerlo. */
	private static final int A_LA_VISTA = 5 * 20, POR_CADA_UNO = 20;
	/** Lo que espera a que termine un combate o una partida. Después ya no viene a cuento. */
	private static final int ESPERA = 2 * 60 * 20;
	/** Lo que tarda en repetir lo mismo a quien sale y vuelve a entrar. */
	private static final long DESCANSA = 30 * 60_000L;
	private static final String TARJETA = "recordatorio";
	/** Las que se dibujan. */
	private static final int CABEN = 3;
	/** Sin nada pendiente, una sola nota y una vez al día. */
	private static final List<RecordatorioPayload.Nota> NADA = List.of(new RecordatorioPayload.Nota("perfil", "Mira qué hay para hoy"));

	/** Lo que ya sabe, y cuándo lo supo. */
	private record Visto(long cuando, Set<String> que) {
	}

	private static final Map<UUID, Integer> CUANDO = new HashMap<>();
	private static final Set<UUID> A_LA_VISTA_DE = new HashSet<>();
	private static final Map<UUID, Visto> VISTOS = new HashMap<>();
	/** El último día que se le enseñó sin tener nada pendiente. */
	private static final Map<UUID, Long> SIN_NADA = new HashMap<>();

	private Recordatorio() {
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	static void entrar(ServerPlayer j) {
		if (Notificaciones.quiere(j, Notificaciones.Tipo.ENTRADA)) {
			CUANDO.put(j.getUUID(), ahora() + TARDA);
		}
	}

	/** Si va a salir: lo que ya cuenta no hace falta decirlo antes en el chat. */
	static boolean falta(ServerPlayer j) {
		return CUANDO.containsKey(j.getUUID());
	}

	/** Ha abierto el menú: ya sabe lo que hay. */
	static void visto(ServerPlayer j) {
		apuntar(j, Perfil.pendientes(j));
		dejar(j);
	}

	private static void apuntar(ServerPlayer j, List<Perfil.Pendiente> l) {
		VISTOS.put(j.getUUID(), new Visto(System.currentTimeMillis(), claves(l)));
		if (Serie.porAvisar(j)) {
			Serie.avisado(j.getUUID());
		}
	}

	/** Un paquete más cuenta como otro asunto. */
	private static Set<String> claves(List<Perfil.Pendiente> l) {
		return l.stream().map(Perfil.Pendiente::haz).collect(Collectors.toSet());
	}

	/** En esta entrada, no: ya se le ha enseñado otra cosa. */
	static void dejar(ServerPlayer j) {
		CUANDO.remove(j.getUUID());
		if (A_LA_VISTA_DE.remove(j.getUUID())) {
			if (ServerPlayNetworking.canSend(j, RecordatorioPayload.TYPE)) {
				ServerPlayNetworking.send(j, new RecordatorioPayload(List.of(), 0, 0));
			} else {
				AvisosBedrock.quitar(j, TARJETA);
			}
		}
	}

	static void salir(UUID id) {
		CUANDO.remove(id);
		A_LA_VISTA_DE.remove(id);
	}

	/** Cada segundo, con quien ya ha entrado. */
	static void tick(ServerPlayer j) {
		if (A_LA_VISTA_DE.contains(j.getUUID()) && ocupado(j)) {
			dejar(j);
		}
		Integer cuando = CUANDO.get(j.getUUID());
		if (cuando == null || ahora() < cuando) {
			return;
		}
		if (ahora() > cuando + ESPERA) {
			CUANDO.remove(j.getUUID());
		} else if (j.isAlive() && !j.isSpectator() && !ocupado(j) && j.containerMenu == j.inventoryMenu) {
			CUANDO.remove(j.getUUID());
			mostrar(j);
		}
	}

	/** PROVISIONAL: como al entrar, aunque ya lo haya visto (PruebasAvisos). */
	static void probar(ServerPlayer j) {
		VISTOS.remove(j.getUUID());
		SIN_NADA.remove(j.getUUID());
		mostrar(j);
	}

	private static boolean ocupado(ServerPlayer j) {
		return Juegos.juega(j) || Combate.enCombate(j);
	}

	private static void mostrar(ServerPlayer j) {
		UUID id = j.getUUID();
		List<Perfil.Pendiente> l = Perfil.pendientes(j);
		int n = l.size();
		Visto visto = VISTOS.get(id);
		long hoy = Economia.hoy();
		if (n == 0 ? hoy == SIN_NADA.getOrDefault(id, -1L) : visto != null && System.currentTimeMillis() - visto.cuando < DESCANSA && visto.que.containsAll(claves(l))) {
			return;
		}
		apuntar(j, l);
		SIN_NADA.put(id, hoy);
		if (AvisosBedrock.puede(j)) {
			A_LA_VISTA_DE.add(id);
			int dura = A_LA_VISTA + POR_CADA_UNO * Math.clamp(n + 2, 1, CABEN + 2);
			AvisosBedrock.poner(j, TARJETA, new AvisosBedrock.Carta(
				true, AvisosBedrock.figura(n == 0 ? "perfil" : l.getFirst().figura()), "Mi perfil", n == 0 ? "Mira qué hay para hoy" : "Tienes pendiente",
				n == 0 ? "Consulta tus misiones, viajes y amigos." : Administracion.mayuscula(frase(l)) + ".", "", "Agáchate y abre el inventario para verlo.", dura, dura, null
			));
			return;
		}
		if (ServerPlayNetworking.canSend(j, RecordatorioPayload.TYPE)) {
			A_LA_VISTA_DE.add(id);
			List<RecordatorioPayload.Nota> notas = n == 0 ? NADA : l.stream().limit(CABEN).map(q -> new RecordatorioPayload.Nota(q.figura(), q.haz())).toList();
			ServerPlayNetworking.send(j, new RecordatorioPayload(notas, Math.max(0, n - CABEN), A_LA_VISTA + POR_CADA_UNO * Math.clamp(n, 1, CABEN + 1)));
			return;
		}
		MutableComponent linea = Texto.destacado("consejo", n == 0 ? "&fConsulta tus misiones, viajes y amigos. " : "&f&lTienes pendiente:&f " + frase(l) + ". ");
		if (ServerPlayNetworking.canSend(j, AvisoPayload.TYPE)) { // Un modpack anterior: tiene la tecla, pero no la tarjeta.
			linea.append(Texto.de("Pulsa ")).append(Component.keybind("key.calvoscraft.perfil").withStyle(ChatFormatting.YELLOW)).append(Texto.de("."));
		} else {
			linea.append(Texto.boton("&a[Abrir mi perfil]", "/perfil", "&7/perfil"));
		}
		j.sendSystemMessage(linea);
	}

	/** «tu regalo de hoy, 2 paquetes y un aviso sin leer» */
	private static String frase(List<Perfil.Pendiente> l) {
		List<String> dichas = l.stream().map(Perfil.Pendiente::dicho).toList();
		return dichas.size() == 1 ? dichas.getFirst() : String.join(", ", dichas.subList(0, dichas.size() - 1)) + " y " + dichas.getLast();
	}
}
