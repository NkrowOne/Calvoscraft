package gg.calvos.craft.juego;

import com.mojang.authlib.GameProfile;
import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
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
		"spawn", "ciudad", "parcela", "p", "salvaje", "home", "tpa", "tpahere", "tpaccept", "back", "warp", "rtp", "calvomatica", "noria"
	);
	private static final Map<UUID, Integer> HASTA = new HashMap<>();

	private Combate() {
	}

	public static void registrar() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
			if (victima instanceof ServerPlayer v && fuente.getEntity() instanceof ServerPlayer a && a != v) {
				marcar(v);
				marcar(a);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victima, fuente) -> {
			if (!(victima instanceof ServerPlayer v)) {
				return;
			}
			HASTA.remove(v.getUUID());
			if (fuente.getEntity() instanceof ServerPlayer a && a != v) {
				trofeo(a, v);
			}
		});
	}

	private static void marcar(ServerPlayer j) {
		int ahora = CalvosCraft.servidor().getTickCount();
		Integer antes = HASTA.put(j.getUUID(), ahora + TICKS);
		if (antes == null || antes < ahora) {
			j.sendSystemMessage(Texto.de("&c⚔ En combate: 15 segundos sin teletransportes"), true);
		}
	}

	public static boolean enCombate(ServerPlayer j) {
		return HASTA.getOrDefault(j.getUUID(), 0) > CalvosCraft.servidor().getTickCount();
	}

	public static boolean prohibido(ServerPlayer j, String comando) {
		String limpio = comando.startsWith("/") ? comando.substring(1) : comando;
		String raiz = limpio.split(" ", 2)[0];
		raiz = raiz.substring(raiz.indexOf(':') + 1);
		return HUIDAS.contains(raiz) && enCombate(j);
	}

	private static void trofeo(ServerPlayer asesino, ServerPlayer victima) {
		String nombre = victima.getGameProfile().name();
		ItemStack calva = new ItemStack(Items.PLAYER_HEAD);
		GameProfile perfil = victima.getGameProfile();
		calva.set(DataComponents.PROFILE, ResolvableProfile.createResolved(perfil));
		calva.set(DataComponents.ITEM_NAME, Texto.de("&6Calva de " + nombre));
		calva.set(DataComponents.LORE, new ItemLore(List.of(Texto.de("&7Pulida por &f" + asesino.getGameProfile().name()), Texto.de("&8Trofeo de CalvosCraft"))));
		victima.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(victima.level(), victima.getX(), victima.getY() + 0.5, victima.getZ(), calva));
		int total = Parcelas.sumarCalva(asesino.getUUID());
		asesino.sendSystemMessage(Texto.aviso("&eHas dejado sin pelo a &f" + nombre + "&e. Calvas: &6" + total));
	}
}
