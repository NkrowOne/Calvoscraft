package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * Las criaturas sueltan a veces su cabeza cuando las vence un jugador, para coleccionarlas y decorar.
 * En los Juegos del Calvo no cae ninguna: lo que se lleva allí no sale de la partida. Las crías de animales y lo creado en modo creativo en una parcela no sueltan nada.
 * Qué cae, con qué probabilidad y con qué nombre está en las tablas «cabezas», que escribe herramientas/generar_cabezas.py.
 */
public final class Cabezas {
	private Cabezas() {
	}

	public static void registrar() {
		ServerLivingEntityEvents.AFTER_DEATH.register((victima, fuente) -> {
			if (victima.level() instanceof ServerLevel nivel && nivel.dimension() != Juegos.MUNDO && victima.getKillCredit() instanceof ServerPlayer j) {
				soltar(nivel, victima, fuente, j);
			}
		});
	}

	private static void soltar(ServerLevel nivel, LivingEntity victima, DamageSource fuente, ServerPlayer j) {
		Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(victima.getType());
		if (!id.getNamespace().equals("minecraft") || victima.isBaby() && !(victima instanceof Enemy) || Obra.creada(victima) || !nivel.getGameRules().get(GameRules.MOB_DROPS)) {
			return;
		}
		LootTable tabla = nivel.getServer().reloadableRegistries().getLootTable(
			ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "cabezas/" + id.getPath()))
		);
		LootParams datos = new LootParams.Builder(nivel)
			.withParameter(LootContextParams.THIS_ENTITY, victima)
			.withParameter(LootContextParams.ORIGIN, victima.position())
			.withParameter(LootContextParams.DAMAGE_SOURCE, fuente)
			.withOptionalParameter(LootContextParams.ATTACKING_ENTITY, fuente.getEntity())
			.withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, fuente.getDirectEntity())
			.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, j)
			.create(LootContextParamSets.ENTITY);
		for (ItemStack cabeza : tabla.getRandomItems(datos)) {
			victima.spawnAtLocation(nivel, cabeza);
			j.sendSystemMessage(Texto.de("&6✦ Trofeo: &f").append(cabeza.getHoverName()), true);
			nivel.playSound(null, victima.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.6F);
		}
	}
}
