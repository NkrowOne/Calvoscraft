package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/** Lo que cambia según el suelo que se pisa: de quién es, si se puede construir y qué bichos sobran. */
public final class Zonas {
	private static final int CADA = 10;
	private static final int LIMPIEZA = 100;
	/** Hasta dónde se alcanza a poner o quitar un bloque. */
	private static final int ALCANCE = 6;

	private static final Map<UUID, Integer> PISANDO = new HashMap<>();
	/** Último modo de juego contado al cliente de cada jugador, y en qué mundo estaba. */
	private static final Map<UUID, Modo> MODOS = new HashMap<>();

	private record Modo(boolean mirar, int cliente, Level mundo) {
	}

	private Zonas() {
	}

	public static void olvidar(UUID id) {
		PISANDO.remove(id);
		MODOS.remove(id);
	}

	public static void tick(MinecraftServer servidor) {
		int t = servidor.getTickCount();
		if (t % CADA == 0) {
			for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
				modo(j);
				if (Sesion.iniciada(j)) {
					suelo(j);
				}
			}
		}
		if (t % LIMPIEZA == 0 && servidor.getPlayerCount() > 0) {
			limpiar(servidor.overworld());
		}
	}

	/**
	 * Donde no se puede construir, el cliente se cree en modo aventura: no dibuja grietas ni bloques fantasma
	 * y no salen los consejos de principiante de Minecraft. El servidor lo sigue teniendo en supervivencia.
	 */
	private static void modo(ServerPlayer j) {
		boolean mirar = j.gameMode() == GameType.SURVIVAL && !construyeCerca(j);
		Modo antes = MODOS.get(j.getUUID());
		Modo ahora = new Modo(mirar, System.identityHashCode(j), j.level());
		if (ahora.equals(antes)) {
			return;
		}
		MODOS.put(j.getUUID(), ahora);
		GameType tipo = mirar ? GameType.ADVENTURE : j.gameMode();
		j.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.CHANGE_GAME_MODE, tipo.getId()));
		if (j.getAbilities().mayfly) {
			j.onUpdateAbilities(); // El aviso anterior le hace olvidar que puede volar.
		}
	}

	private static boolean construyeCerca(ServerPlayer j) {
		if (j.level().dimension() == CalvosCraft.LIMBO) {
			return false;
		}
		for (int x = -ALCANCE; x <= ALCANCE; x += ALCANCE / 2) {
			for (int z = -ALCANCE; z <= ALCANCE; z += ALCANCE / 2) {
				if (Proteccion.puede(j, j.level(), j.getBlockX() + x, j.getBlockZ() + z)) {
					return true;
				}
			}
		}
		return false;
	}

	private static void suelo(ServerPlayer j) {
		int zona = j.level().dimension() == Level.OVERWORLD ? Bases.zona(j.level(), j.getBlockX(), j.getBlockZ()) : -1;
		Integer antes = PISANDO.put(j.getUUID(), zona);
		if (zona < -1 && antes != null && antes != zona) {
			Bases.Base b = Bases.en(j);
			if (b != null && !Bases.permite(b, j)) {
				Torretas.aviso(j, b);
			}
		}
		if (zona <= 0 || antes == null || antes == zona || !Notificaciones.quiere(j, Notificaciones.Tipo.LUGARES)) {
			return;
		}
		Plano.Parcela p = Plano.PARCELAS.get(zona - 1);
		Parcelas.Titulo t = Parcelas.titulo(zona);
		if (t == null) {
			// Solo se ofrece la que de verdad se puede quedar ahora mismo.
			if (Parcelas.pega(j.getUUID(), p) == null) {
				j.sendSystemMessage(Texto.de("&aParcela " + p.tamano().nombre + " libre &7· &fAbre su baúl morado para reclamarla"), true);
			}
		} else if (!Parcelas.puede(zona, j.getUUID())) { // En las propias avisa Obra.
			j.sendSystemMessage(Texto.de("&fParcela de &6" + Parcelas.nombre(t.dueno) + (t.venta > 0 ? " &7· &fEn venta por &e¤" + Texto.numero(t.venta) : "")), true);
		}
	}

	/** Monstruos que se cuelan en la calle, y el Wither en cualquier parte de la ciudad. */
	private static void limpiar(ServerLevel nivel) {
		List<Entity> sobran = new ArrayList<>();
		for (Entity e : nivel.getAllEntities()) {
			if (e instanceof Enemy && Proteccion.ciudad(e) && (e instanceof WitherBoss || !e.hasCustomName() && Plano.zona(e.getBlockX(), e.getBlockZ()) == 0)) {
				sobran.add(e);
			}
		}
		sobran.forEach(Entity::discard);
	}
}
