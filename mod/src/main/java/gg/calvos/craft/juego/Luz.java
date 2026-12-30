package gg.calvos.craft.juego;

import gg.calvos.craft.red.LuzPropia;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * Una antorcha o un farol en cualquiera de las dos manos ilumina al caminar.
 * Con el modpack lo hace LambDynamicLights. A los demás (Bedrock y Java sin mods) se les enseña un bloque de luz invisible donde está quien la lleva.
 * Ese bloque solo existe en su pantalla: el mundo no cambia, así que ni se guarda, ni quita criaturas, ni recalcula la luz del servidor.
 */
public final class Luz {
	/** Cada cuántos ticks se mueve. */
	private static final int CADA = 2;
	/** Más lejos no se enseña la de otros. */
	private static final double LEJOS = 48;
	/** Lo que brilla sin ser un bloque que brille, igual que en LambDynamicLights. */
	private static final Map<Item, Integer> OTROS = Map.ofEntries(
		Map.entry(Items.LAVA_BUCKET, 15), Map.entry(Items.GLOW_BERRIES, 14), Map.entry(Items.GLOW_INK_SAC, 12), Map.entry(Items.BLAZE_ROD, 10), Map.entry(Items.BLAZE_POWDER, 10),
		Map.entry(Items.GLOWSTONE_DUST, 10), Map.entry(Items.PRISMARINE_CRYSTALS, 10), Map.entry(Items.FIRE_CHARGE, 10), Map.entry(Items.NETHER_STAR, 8), Map.entry(Items.SPECTRAL_ARROW, 8)
	);

	/** Lo que tiene puesto ahora mismo cada uno en su pantalla. */
	private record Puesta(ServerLevel nivel, Map<BlockPos, BlockState> luces) {
	}

	private static final Map<UUID, Puesta> PUESTAS = new HashMap<>();

	private Luz() {
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		Map<ServerPlayer, Map<BlockPos, BlockState>> tocan = new HashMap<>();
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			alumbrar(j, tocan);
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			enviar(j, tocan.getOrDefault(j, Map.of()));
		}
	}

	private static void alumbrar(ServerPlayer j, Map<ServerPlayer, Map<BlockPos, BlockState>> tocan) {
		if (j.isSpectator() || !j.isAlive()) {
			return;
		}
		boolean bajoAgua = j.isUnderWater();
		int brillo = Math.max(brillo(j.getMainHandItem(), bajoAgua), brillo(j.getOffhandItem(), bajoAgua));
		if (brillo == 0) {
			return;
		}
		ServerLevel nivel = (ServerLevel) j.level();
		BlockPos ojos = BlockPos.containing(j.getX(), j.getEyeY(), j.getZ());
		BlockPos donde = cabe(nivel, ojos) ? ojos : cabe(nivel, j.blockPosition()) ? j.blockPosition() : null;
		// De día o junto a una farola no se notaría.
		if (donde == null || nivel.getMaxLocalRawBrightness(donde) >= brillo) {
			return;
		}
		BlockState luz = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, brillo).setValue(LightBlock.WATERLOGGED, !nivel.getBlockState(donde).isAir());
		poner(j, donde, luz, tocan);
		// Solo quien lo tiene a la vista: si está escondido, su luz tampoco se ve.
		for (ServerPlayer otro : PlayerLookup.tracking(j)) {
			if (otro != j && otro.distanceToSqr(j) < LEJOS * LEJOS) {
				poner(otro, donde, luz, tocan);
			}
		}
	}

	private static void poner(ServerPlayer quien, BlockPos donde, BlockState luz, Map<ServerPlayer, Map<BlockPos, BlockState>> tocan) {
		if (!ServerPlayNetworking.canSend(quien, LuzPropia.TYPE) && Sesion.iniciada(quien)) {
			tocan.computeIfAbsent(quien, x -> new HashMap<>()).merge(donde, luz, (a, b) -> a.getValue(LightBlock.LEVEL) >= b.getValue(LightBlock.LEVEL) ? a : b);
		}
	}

	private static boolean cabe(ServerLevel nivel, BlockPos p) {
		BlockState b = nivel.getBlockState(p);
		return b.isAir() || b.is(Blocks.WATER) && b.getFluidState().is(Fluids.WATER);
	}

	/** Lo que se apaga en el agua, bajo el agua no alumbra. */
	private static int brillo(ItemStack i, boolean bajoAgua) {
		if (i.isEmpty() || bajoAgua && (i.is(Items.TORCH) || i.is(Items.SOUL_TORCH) || i.is(Items.COPPER_TORCH) || i.is(Items.REDSTONE_TORCH) || i.is(Items.CAMPFIRE) || i.is(Items.SOUL_CAMPFIRE) || i.is(Items.LAVA_BUCKET) || i.is(Items.FIRE_CHARGE))) {
			return 0;
		}
		return i.getItem() instanceof BlockItem b ? Math.max(b.getBlock().defaultBlockState().getLightEmission(), OTROS.getOrDefault(i.getItem(), 0)) : OTROS.getOrDefault(i.getItem(), 0);
	}

	/** Primero las nuevas y después se quitan las viejas: al revés, parpadearía a cada paso. */
	private static void enviar(ServerPlayer j, Map<BlockPos, BlockState> ahora) {
		Puesta antes = PUESTAS.get(j.getUUID());
		if (antes == null && ahora.isEmpty()) {
			return;
		}
		ServerLevel nivel = (ServerLevel) j.level();
		// Al cambiar de mundo, su pantalla empieza de cero.
		Map<BlockPos, BlockState> habia = antes == null || antes.nivel != nivel ? Map.of() : antes.luces;
		ahora.forEach((p, luz) -> {
			if (luz != habia.get(p)) {
				j.connection.send(new ClientboundBlockUpdatePacket(p, luz));
			}
		});
		for (BlockPos p : habia.keySet()) {
			if (!ahora.containsKey(p) && nivel.isLoaded(p)) {
				j.connection.send(new ClientboundBlockUpdatePacket(p, nivel.getBlockState(p)));
			}
		}
		if (ahora.isEmpty()) {
			PUESTAS.remove(j.getUUID());
		} else {
			PUESTAS.put(j.getUUID(), new Puesta(nivel, ahora));
		}
	}

	public static void salir(UUID quien) {
		PUESTAS.remove(quien);
	}

	/** Lo mismo que la tecla F. En Bedrock no la hay, y su inventario no deja llevar una antorcha a la otra mano. */
	static void cambiarDeMano(ServerPlayer j) {
		j.connection.handlePlayerAction(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
	}
}
