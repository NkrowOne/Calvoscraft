package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Viajes con órdenes. Dentro de la ciudad son al momento; desde fuera hay que aguantar quieto y sin recibir golpes,
 * para que el mundo salvaje tenga riesgo de verdad.
 */
public final class Viajes {
	private static final int QUIETO = 5 * 20;
	/** Lo mismo que la tumba protege las cosas (universal-graves/config.json). */
	private static final int TUMBA = 8 * 60 * 20;
	private static final int INTENTOS_TUMBA = 16;

	private record Espera(Vec3 sitio, float vida, int cuando, Runnable salida) {
	}

	private record Muerte(GlobalPos sitio, int cuando) {
	}

	private static final Map<UUID, Espera> ESPERAS = new HashMap<>();
	private static final Map<UUID, Muerte> MUERTES = new HashMap<>();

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
			decir(j, "&fNo te muevas. Salida en &e5");
			ESPERAS.put(j.getUUID(), new Espera(j.position(), j.getHealth(), ahora() + QUIETO, salida));
		}
	}

	/** Para lo que solo se puede hacer desde la ciudad; si no se está, lo dice. */
	static boolean enCasa(ServerPlayer j) {
		if (Proteccion.ciudad(j) || Proteccion.libre(j)) {
			return true;
		}
		soloEnCasa(j);
		return false;
	}

	static void soloEnCasa(ServerPlayer j) {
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
			if (Combate.enCombate(j) || j.getHealth() < v.vida || j.position().distanceToSqr(v.sitio) > 0.6) {
				i.remove();
				decir(j, "&cViaje cancelado: te has movido");
				continue;
			}
			int faltan = v.cuando - ahora();
			if (faltan <= 0) {
				i.remove();
				v.salida.run();
				return; // La salida puede haber apuntado otra espera.
			}
			if (faltan % 20 == 0) {
				decir(j, "&fNo te muevas. Salida en &e" + faltan / 20);
				j.level().playSound(null, j.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.4F, 1.4F);
			}
		}
	}

	public static void olvidar(UUID id) {
		ESPERAS.remove(id);
	}

	/** Órdenes de otros mods que aquí funcionan a nuestra manera. @return si ya está atendida */
	public static boolean atender(ServerPlayer j, String orden) {
		switch (orden) {
			case "spawn" -> ciudad(j);
			case "back" -> tumba(j);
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

	static void morir(ServerPlayer j) {
		ESPERAS.remove(j.getUUID());
		if (!Proteccion.ciudad(j)) {
			MUERTES.put(j.getUUID(), new Muerte(GlobalPos.of(j.level().dimension(), j.blockPosition()), ahora()));
		}
	}

	private static Muerte reciente(ServerPlayer j) {
		Muerte m = MUERTES.get(j.getUUID());
		return m != null && ahora() - m.cuando < TUMBA ? m : null;
	}

	/** Recién reaparecido: cómo recuperar las cosas. */
	static void renacer(ServerPlayer j) {
		Muerte m = reciente(j);
		if (m != null && m.sitio.dimension() == Level.OVERWORLD) {
			j.sendSystemMessage(
				Texto.aviso("&fTu tumba guarda tus objetos &e8 minutos&f. ").append(Texto.boton("&e[Viajar hasta ella]", "/tumba", "&7Un viaje por cada muerte. Llegarás a unos pasos de la tumba"))
			);
		}
	}

	/** Si «/tumba» lleva ahora mismo a la que está ahí. */
	static boolean puedeTumba(ServerPlayer j, GlobalPos tumba) {
		Muerte m = reciente(j);
		return m != null && tumba.dimension() == Level.OVERWORLD && m.sitio.dimension() == Level.OVERWORLD && m.sitio.pos().closerThan(tumba.pos(), 24)
			&& (Proteccion.ciudad(j) || Proteccion.libre(j)) && !Combate.enCombate(j);
	}

	/** Un viaje por muerte, a unos pasos de la tumba. */
	static void tumba(ServerPlayer j) {
		Muerte m = reciente(j);
		if (m == null) {
			j.sendSystemMessage(Texto.aviso("&fNo tienes ninguna tumba reciente."));
		} else if (m.sitio.dimension() != Level.OVERWORLD) {
			j.sendSystemMessage(Texto.aviso("&fTu tumba está en otra dimensión: debes llegar por tu cuenta."));
		} else if (enCasa(j) && !Combate.enCombate(j)) {
			MUERTES.remove(j.getUUID());
			ChunkPos centro = ChunkPos.containing(m.sitio.pos());
			int[] vuelta = {j.getRandom().nextInt(8)};
			int[] vueltas = {0};
			Salvaje.llevar(
				j, INTENTOS_TUMBA,
				() -> {
					double a = Math.PI / 4 * vuelta[0]++;
					return new ChunkPos(centro.x() + (int) Math.round(Math.cos(a) * 2), centro.z() + (int) Math.round(Math.sin(a) * 2));
				},
				// Una vuelta entera buscando tierra firme; si se murió en el mar, vale con flotar.
				chunk -> Salvaje.suelo(chunk, Plano.MURALLA + 16, vueltas[0]++ >= INTENTOS_TUMBA / 2),
				sitio -> {
					BlockPos t = m.sitio.pos();
					j.sendSystemMessage(Texto.aviso("&fTu tumba está en &e" + t.getX() + ", " + t.getY() + ", " + t.getZ() + "&f. La brújula la señala."));
				},
				() -> {
					MUERTES.put(j.getUUID(), m);
					j.sendSystemMessage(Texto.aviso("&cNo hay suelo seguro cerca de tu tumba. Inténtalo de nuevo."));
				}
			);
		}
	}
}
