package gg.calvos.craft.juego;

import com.mojang.serialization.Codec;
import gg.calvos.craft.CalvosCraft;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Lo que han puesto los jugadores: volver a romperlo no cuenta para los encargos, que con un solo bloque se completarían todos. Se guarda en cada chunk, con él. */
public final class Rehechos {
	private static final Codec<LongOpenHashSet> SITIOS = Codec.LONG_STREAM.xmap(s -> new LongOpenHashSet(s.toArray()), LongOpenHashSet::longStream);
	/** Hasta el 31-12-2026, Construido guardaba lo suyo con este mismo nombre y se pisaban: esos trozos de mundo también se leen, sin quién puso cada bloque. */
	private static final Codec<LongOpenHashSet> SITIOS_DE_ANTES = Codec.withAlternative(SITIOS, Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG.listOf()), m -> {
		LongOpenHashSet todos = new LongOpenHashSet();
		m.values().forEach(todos::addAll);
		return todos;
	});
	private static final AttachmentType<LongOpenHashSet> PUESTOS = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "puestos"), SITIOS_DE_ANTES);
	/** Dónde se ha plantado un árbol. Cada sitio cuenta una vez, hasta que se rompe lo que haya crecido. */
	private static final AttachmentType<LongOpenHashSet> PLANTADOS = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "plantados"), SITIOS);

	private Rehechos() {
	}

	public static void registrar() {
		PlayerBlockBreakEvents.AFTER.register((nivel, j, pos, estado, be) -> {
			if (nivel instanceof ServerLevel n && j instanceof ServerPlayer sp) {
				roto(n, sp, pos, estado);
			}
		});
	}

	public static void roto(ServerLevel nivel, ServerPlayer j, BlockPos pos, BlockState estado) {
		boolean puesto = quitar(nivel, PUESTOS, pos), plantado = quitar(nivel, PLANTADOS, pos);
		// En creativo, o sin la herramienta adecuada, la estadística no sube y no hay nada que descontar.
		if (j.hasInfiniteMaterials() || !j.hasCorrectToolForDrops(estado)) {
			return;
		}
		if (estado.getBlock() instanceof CropBlock planta) {
			if (!planta.isMaxAge(estado)) {
				Encargos.rehecho(j, planta);
			}
		} else if (Encargos.brote(estado.getBlock())) {
			if (plantado) {
				Encargos.arrancado(j, estado.getBlock());
			}
		} else if (puesto) {
			Encargos.rehecho(j, estado.getBlock());
		}
	}

	public static void puesto(ServerLevel nivel, BlockPos pos, Player j) {
		BlockState estado = nivel.getBlockState(pos);
		if (!(j instanceof ServerPlayer sp) || j.hasInfiniteMaterials() || estado.getBlock() instanceof CropBlock) {
			return;
		}
		if (Encargos.brote(estado.getBlock())) {
			if (!poner(nivel, PLANTADOS, pos)) {
				Encargos.rehecho(sp, estado.getBlock());
			}
		} else if (Encargos.pica(estado.getBlock())) {
			poner(nivel, PUESTOS, pos);
		}
	}

	/** Los que empuja o recoge un pistón siguen siendo los mismos en su sitio nuevo. */
	public static void movidos(ServerLevel nivel, List<BlockPos> cuales, Direction hacia) {
		List<BlockPos> van = new ArrayList<>();
		for (BlockPos p : cuales) {
			if (quitar(nivel, PUESTOS, p)) {
				van.add(p.relative(hacia));
			}
		}
		van.forEach(p -> poner(nivel, PUESTOS, p));
	}

	// Siempre un conjunto nuevo: el anterior puede estar guardándose.

	private static boolean poner(ServerLevel nivel, AttachmentType<LongOpenHashSet> cuales, BlockPos pos) {
		var chunk = nivel.getChunkAt(pos);
		LongOpenHashSet antes = chunk.getAttached(cuales);
		LongOpenHashSet ahora = antes == null ? new LongOpenHashSet() : new LongOpenHashSet(antes);
		if (!ahora.add(pos.asLong())) {
			return false;
		}
		chunk.setAttached(cuales, ahora);
		return true;
	}

	private static boolean quitar(ServerLevel nivel, AttachmentType<LongOpenHashSet> cuales, BlockPos pos) {
		var chunk = nivel.getChunkAt(pos);
		LongOpenHashSet antes = chunk.getAttached(cuales);
		if (antes == null || !antes.contains(pos.asLong())) {
			return false;
		}
		LongOpenHashSet ahora = new LongOpenHashSet(antes);
		ahora.remove(pos.asLong());
		if (ahora.isEmpty()) {
			chunk.removeAttached(cuales);
		} else {
			chunk.setAttached(cuales, ahora);
		}
		return true;
	}
}
