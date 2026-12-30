package gg.calvos.craft.juego;

import com.mojang.authlib.GameProfile;
import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

/** PvP de fuera de la muralla: nadie huye con un comando y cada víctima deja su calva como trofeo. */
public final class Combate {
	private static final int TICKS = 15 * 20;
	private static final Set<String> HUIDAS = Set.of(
		"spawn", "ciudad", "parcela", "p", "salvaje", "home", "tpa", "tpahere", "tpaccept", "warp", "calvomatica", "noria"
	);
	private record Pelea(int hasta, ServerPlayer rival) {
	}

	private static final Map<UUID, Pelea> PELEAS = new HashMap<>();

	private Combate() {
	}

	public static void registrar() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
			if (victima instanceof ServerPlayer v && fuente.getEntity() instanceof ServerPlayer a && a != v) {
				marcar(v, a);
				marcar(a, v);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victima, fuente) -> {
			if (!(victima instanceof ServerPlayer v)) {
				return;
			}
			PELEAS.remove(v.getUUID());
			Viajes.olvidar(v.getUUID());
			if (fuente.getEntity() instanceof ServerPlayer a && a != v) {
				trofeo(a, v);
			}
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((antes, ahora, vivo) -> {
			if (!vivo) {
				MuertesSeguidas.renacer(ahora);
			}
		});
	}

	private static void marcar(ServerPlayer j, ServerPlayer rival) {
		int ahora = CalvosCraft.servidor().getTickCount();
		Pelea antes = PELEAS.put(j.getUUID(), new Pelea(ahora + TICKS, rival));
		if (antes == null || antes.hasta < ahora) {
			j.sendSystemMessage(Texto.de("&c⚔ En combate: no puedes viajar ni desconectarte"), true);
		}
	}

	/** Desconectarse en plena pelea es perderla. Al apagar el servidor no cuenta. */
	public static void desconectar(ServerPlayer j) {
		Pelea p = PELEAS.get(j.getUUID());
		if (p != null && enCombate(j) && j.isAlive() && CalvosCraft.servidor().isRunning() && !Reinicio.despidiendo() && !Proteccion.ciudad(j)) {
			j.setHealth(0);
			j.die(j.damageSources().playerAttack(p.rival));
		}
		PELEAS.remove(j.getUUID());
	}

	public static boolean enCombate(ServerPlayer j) {
		Pelea p = PELEAS.get(j.getUUID());
		return p != null && p.hasta > CalvosCraft.servidor().getTickCount();
	}

	public static boolean prohibido(ServerPlayer j, String orden) {
		return HUIDAS.contains(orden) && enCombate(j);
	}

	private static void trofeo(ServerPlayer asesino, ServerPlayer victima) {
		String nombre = victima.getGameProfile().name();
		ItemStack calva = new ItemStack(Items.PLAYER_HEAD);
		GameProfile perfil = victima.getGameProfile();
		calva.set(DataComponents.PROFILE, ResolvableProfile.createResolved(perfil));
		calva.set(DataComponents.ITEM_NAME, Texto.de("&6Calva de " + nombre));
		calva.set(DataComponents.LORE, new ItemLore(List.of(Texto.de("&7Obtenida por &f" + asesino.getGameProfile().name()), Texto.de("&7Trofeo de CalvosCraft"))));
		victima.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(victima.level(), victima.getX(), victima.getY() + 0.5, victima.getZ(), calva));
		int total = Parcelas.sumarCalva(asesino.getUUID());
		asesino.sendSystemMessage(Texto.aviso("&eHas derrotado a &f" + nombre + "&e. Trofeos: &6" + total));
		SeBusca.cobrar(asesino, victima);
	}
}
