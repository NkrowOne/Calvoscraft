package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Comprueba las contraseñas en otro hilo. El cálculo es lento a propósito, de 150 a 350 milésimas, y EasyAuth lo hacía en
 * el del juego: cada vez que alguien entraba, los demás notaban un tirón.
 *
 * <p>Primero se calcula aparte y después se ejecuta la orden de EasyAuth tal cual, que encuentra la respuesta ya hecha.
 */
public final class Contrasenas {
	private static final ExecutorService HILO = Executors.newFixedThreadPool(2, tarea -> Thread.ofPlatform().daemon().name("Contraseñas").unstarted(tarea));
	/** Una comprobación por jugador: las órdenes que envíe mientras tanto no se atienden. */
	private static final Set<UUID> EN_CURSO = ConcurrentHashMap.newKeySet();
	/** Solo tiene valor mientras se ejecuta la orden con la respuesta ya calculada, en el hilo del juego. */
	private static Respuesta respuesta;

	private Contrasenas() {
	}

	private record Respuesta(String clave, String cifrada, boolean correcta) {
	}

	/** @param orden la de EasyAuth para entrar, completa */
	public static int entrar(ServerPlayer j, String clave, IntSupplier orden) {
		String cifrada = j == null || Sesion.iniciada(j) ? null : Sesion.cifrada(j);
		if (cifrada == null || !cifrada.startsWith("$2")) {
			return orden.getAsInt();
		}
		UUID id = j.getUUID();
		if (!EN_CURSO.add(id)) {
			return 0;
		}
		MinecraftServer servidor = j.level().getServer();
		CompletableFuture.supplyAsync(() -> Sesion.coincide(clave, cifrada), HILO).whenCompleteAsync((correcta, fallo) -> {
			EN_CURSO.remove(id);
			if (servidor.getPlayerList().getPlayer(id) != j) {
				return; // Se ha ido mientras tanto.
			}
			if (fallo != null) {
				CalvosCraft.LOG.error("No se pudo comprobar una contraseña fuera del hilo del juego", fallo);
			} else {
				respuesta = new Respuesta(clave, cifrada, correcta);
			}
			try {
				orden.getAsInt();
			} catch (RuntimeException e) {
				CalvosCraft.LOG.error("No se pudo terminar una entrada", e);
			} finally {
				respuesta = null;
			}
		}, servidor);
		return 0;
	}

	static boolean comprobando(UUID id) {
		return EN_CURSO.contains(id);
	}

	/** La respuesta calculada para esta contraseña y esta cuenta, o {@code null} si no la hay. */
	public static Boolean sabida(char[] clave, String cifrada) {
		Respuesta r = respuesta;
		return r != null && r.cifrada().equals(cifrada) && Arrays.equals(r.clave().toCharArray(), clave) ? r.correcta() : null;
	}
}
