package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Viajes con órdenes. Dentro de la ciudad son al momento; desde fuera hay que aguantar quieto y sin recibir golpes,
 * para que el mundo salvaje tenga riesgo de verdad.
 */
public final class Viajes {
	private static final int QUIETO = 5 * 20;
	/** Cada cuánto se repite en el chat que algo es solo desde la ciudad; entre medias, sobre la barra de objetos. */
	private static final int REPETIR = 15 * 20;

	private record Espera(Vec3 sitio, float vida, int cuando, Runnable salida) {
	}

	private static final Map<UUID, Espera> ESPERAS = new HashMap<>();
	private static final Map<UUID, Integer> AVISADOS = new HashMap<>();

	private Viajes() {
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static void decir(ServerPlayer j, String texto) {
		j.sendSystemMessage(Texto.de(texto), true);
	}

	/** Hace el viaje ya, o tras la espera si se está fuera de la ciudad. */
	public static void salir(ServerPlayer j, Runnable salida) {
		if (Combate.enCombate(j)) {
			decir(j, "&cEstás en combate: no puedes viajar");
		} else if (Proteccion.ciudad(j) || Proteccion.libre(j) || j.isSpectator()) {
			salida.run();
		} else {
			decir(j, "&fNo te muevas: viajas en &e5");
			ESPERAS.put(j.getUUID(), new Espera(j.position(), j.getHealth(), ahora() + QUIETO, salida));
		}
	}

	/** Si está quieto a la espera de salir. */
	static boolean sale(ServerPlayer j) {
		return ESPERAS.containsKey(j.getUUID());
	}

	/** Para lo que solo se puede hacer desde la ciudad; si no se está, lo dice. */
	static boolean enCasa(ServerPlayer j) {
		if (estaEnCasa(j)) {
			return true;
		}
		soloEnCasa(j);
		return false;
	}

	static boolean estaEnCasa(ServerPlayer j) {
		return Proteccion.ciudad(j) || Proteccion.libre(j);
	}

	static void soloEnCasa(ServerPlayer j) {
		Integer antes = AVISADOS.get(j.getUUID());
		if (antes != null && ahora() - antes < REPETIR) {
			decir(j, "&fDisponible solo desde la ciudad: &e/ciudad");
			return;
		}
		AVISADOS.put(j.getUUID(), ahora());
		j.sendSystemMessage(Texto.aviso("&fDisponible solo desde la ciudad. ").append(Texto.boton("&e[Volver a la ciudad]", "/ciudad", "&7Espera cinco segundos sin moverte")));
	}

	public static void tick(MinecraftServer servidor) {
		Iterator<Map.Entry<UUID, Espera>> i = ESPERAS.entrySet().iterator();
		while (i.hasNext()) {
			Map.Entry<UUID, Espera> e = i.next();
			Espera v = e.getValue();
			ServerPlayer j = servidor.getPlayerList().getPlayer(e.getKey());
			if (j == null || !j.isAlive()) {
				i.remove();
				continue;
			}
			String impide = Combate.enCombate(j) ? "estás en combate" : j.getHealth() < v.vida ? "has recibido daño" : j.position().distanceToSqr(v.sitio) > 0.6 ? "te has movido" : null;
			if (impide != null) {
				i.remove();
				decir(j, "&cViaje cancelado: " + impide);
				continue;
			}
			int faltan = v.cuando - ahora();
			if (faltan <= 0) {
				i.remove();
				v.salida.run();
				return; // La salida puede haber apuntado otra espera.
			}
			if (faltan % 20 == 0) {
				decir(j, "&fNo te muevas: viajas en &e" + faltan / 20);
				j.level().playSound(null, j.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.4F, 1.4F);
			}
		}
	}

	public static void olvidar(UUID id) {
		ESPERAS.remove(id);
		AVISADOS.remove(id);
	}

	/** Órdenes de otros mods que aquí funcionan a nuestra manera. @return si ya está atendida */
	public static boolean atender(ServerPlayer j, String orden) {
		switch (orden) {
			case "spawn" -> ciudad(j);
			case "back" -> MuertesSeguidas.ver(j);
			case "sethome" -> {
				Plano.Parcela p = j.level().dimension() == Level.OVERWORLD ? Plano.parcelaEn(j.getBlockX(), j.getBlockZ()) : null;
				if (p != null ? Parcelas.puede(p.id(), j.getUUID()) : Proteccion.puede(j, j.level(), j.getBlockX(), j.getBlockZ())) {
					return false;
				}
				j.sendSystemMessage(Texto.aviso("&cNo puedes guardar tu casa aquí. &fHazlo en tu parcela o fuera de la ciudad."));
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void ciudad(ServerPlayer j) {
		salir(j, () -> Bienvenida.alSpawn(j));
	}
}
