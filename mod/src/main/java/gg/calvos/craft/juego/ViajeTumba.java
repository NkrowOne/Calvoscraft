package gg.calvos.craft.juego;

import eu.pb4.graves.grave.Grave;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * El viaje de pago hasta la tumba propia. Sale como los demás viajes: al momento desde la ciudad, tras cinco segundos sin moverse desde fuera
 * y nunca en combate. Solo se cobra al llegar: si no hay donde poner los pies, no cuesta nada.
 */
final class ViajeTumba {
	static final int PRECIO = 100;
	/** Hasta dónde se busca suelo alrededor de la tumba. */
	private static final int RADIO = 5, ALTO = 3;
	/** A qué distancia se aparece: ni pegado a la lápida ni tan lejos que haya que andar para abrirla. */
	private static final double PASOS = 3.5, OJOS = 1.62;

	private ViajeTumba() {
	}

	/** Por qué no puede salir ahora, o null. Sin punto final: se lee en la cabecera del menú. */
	static String impide(ServerPlayer j, Grave tumba) {
		if (tumba.isRemoved() || !tumba.isOwner(j)) {
			return "Esa tumba ya no existe";
		}
		if (Juegos.juega(j)) {
			return "Termina antes la partida";
		}
		if (Combate.enCombate(j)) {
			return "Estás en combate: no puedes viajar";
		}
		GlobalPos donde = tumba.getLocation().asGlobalPos();
		ServerLevel nivel = CalvosCraft.servidor().getLevel(donde.dimension());
		if (nivel == null) {
			return "No se puede viajar hasta esa tumba";
		}
		// Como los portales: nadie aparece dentro de la base de otro.
		if (Bases.ajeno(nivel, donde.pos(), j)) {
			return "No puedes viajar a una base ajena";
		}
		int tiene = Parcelas.cuenta(j.getUUID()).monedas;
		if (tiene < PRECIO) {
			int faltan = PRECIO - tiene;
			return "Te " + (faltan == 1 ? "falta 1 moneda" : "faltan " + faltan + " monedas") + " para viajar";
		}
		return null;
	}

	static void salir(ServerPlayer j, Grave tumba) {
		if (decir(j, impide(j, tumba))) {
			return;
		}
		Viajes.salir(j, () -> {
			if (decir(j, impide(j, tumba))) {
				return;
			}
			GlobalPos donde = tumba.getLocation().asGlobalPos();
			ServerLevel nivel = CalvosCraft.servidor().getLevel(donde.dimension());
			// Se carga en segundo plano: hacerlo aquí mismo detendría el servidor.
			Trozos.cargar(nivel, ChunkPos.containing(donde.pos()), 1, vale -> llegar(j, tumba, nivel, vale));
		});
	}

	private static void llegar(ServerPlayer j, Grave tumba, ServerLevel nivel, boolean cargado) {
		if (j.hasDisconnected() || !j.isAlive() || decir(j, impide(j, tumba))) {
			return;
		}
		// La tumba puede haber cambiado de sitio mientras tanto.
		GlobalPos donde = tumba.getLocation().asGlobalPos();
		BlockPos pies = cargado && donde.dimension() == nivel.dimension() ? suelo(nivel, donde.pos(), j) : null;
		if (pies == null) {
			decir(j, "No hay un lugar seguro junto a tu tumba. No se te ha cobrado nada: sigue la brújula");
			return;
		}
		if (!Parcelas.pagar(j.getUUID(), PRECIO, "Viajes a la tumba")) {
			return;
		}
		brillo(j);
		Vec3 hacia = Vec3.atCenterOf(donde.pos()).subtract(Vec3.atBottomCenterOf(pies).add(0, OJOS, 0));
		float giro = (float) (Math.toDegrees(Math.atan2(hacia.z, hacia.x)) - 90), caida = (float) -Math.toDegrees(Math.atan2(hacia.y, hacia.horizontalDistance()));
		j.teleportTo(nivel, pies.getX() + 0.5, pies.getY(), pies.getZ() + 0.5, Set.of(), giro, caida, true);
		j.resetFallDistance();
		brillo(j);
		j.sendSystemMessage(Texto.aviso("&fHas viajado hasta tu tumba por &e" + PRECIO + " monedas&f. Te quedan &e" + Parcelas.cuenta(j.getUUID()).monedas + "&f."));
	}

	/** @return si había algo que decir */
	private static boolean decir(ServerPlayer j, String frase) {
		if (frase != null) {
			j.sendSystemMessage(Texto.aviso("&c" + frase + "."));
		}
		return frase != null;
	}

	private static void brillo(ServerPlayer j) {
		j.level().sendParticles(ParticleTypes.END_ROD, j.getX(), j.getY() + 1, j.getZ(), 24, 0.35, 0.7, 0.35, 0.06);
		j.level().playSound(null, j.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1);
	}

	/** Donde aparecer: en seco si se puede y, si no, a flote; a unos pasos de la tumba y viéndola, o lo más cerca posible. */
	private static BlockPos suelo(ServerLevel nivel, BlockPos tumba, ServerPlayer j) {
		List<BlockPos> cerca = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(tumba.offset(-RADIO, -ALTO, -RADIO), tumba.offset(RADIO, ALTO, RADIO))) {
			if (!p.equals(tumba) && nivel.isInWorldBounds(p) && nivel.getWorldBorder().isWithinBounds(p) && !Bases.ajeno(nivel, p, j)) {
				cerca.add(p.immutable());
			}
		}
		for (boolean agua : new boolean[] {false, true}) {
			BlockPos mejor = cerca.stream().filter(p -> cabe(nivel, p, agua)).min(Comparator.comparingDouble(p -> {
				double lejos = Math.sqrt(p.distSqr(tumba));
				double nota = seVe(nivel, p, tumba, j) ? Math.abs(lejos - PASOS) : 100 + lejos;
				// Encima de la lápida, solo si no hay otro sitio.
				return nota + Math.abs(p.getY() - tumba.getY()) + 4 * caidas(nivel, p) + (p.below().equals(tumba) ? 60 : 0);
			})).orElse(null);
			if (mejor != null) {
				return mejor;
			}
		}
		return null;
	}

	private static boolean seVe(ServerLevel nivel, BlockPos pies, BlockPos tumba, ServerPlayer j) {
		BlockHitResult r = nivel.clip(new ClipContext(Vec3.atBottomCenterOf(pies).add(0, OJOS, 0), Vec3.atCenterOf(tumba), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j));
		return r.getType() == HitResult.Type.MISS || r.getBlockPos().equals(tumba);
	}

	/** De los ocho bloques de alrededor, por cuántos se cae uno desde alto o a la lava: un empujón no debe acabar mal. */
	private static int caidas(ServerLevel nivel, BlockPos pies) {
		int n = 0;
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				BlockPos p = pies.offset(x, 0, z);
				if (nivel.getBlockState(p).getCollisionShape(nivel, p).isEmpty() && !frena(nivel, p)) {
					n++;
				}
			}
		}
		return n;
	}

	private static boolean frena(ServerLevel nivel, BlockPos p) {
		for (int y = 0; y <= 3; y++) {
			BlockPos q = p.below(y);
			if (!nivel.getFluidState(q).isEmpty()) {
				return nivel.getFluidState(q).is(FluidTags.WATER);
			}
			if (!nivel.getBlockState(q).getCollisionShape(nivel, q).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private static boolean cabe(ServerLevel nivel, BlockPos pies, boolean agua) {
		BlockPos debajo = pies.below(), cabeza = pies.above();
		if (!hueco(nivel, pies, agua) || !hueco(nivel, cabeza, false)) {
			return false;
		}
		BlockState suelo = nivel.getBlockState(debajo);
		if (agua) {
			return nivel.getFluidState(pies).is(FluidTags.WATER);
		}
		return suelo.getFluidState().isEmpty() && suelo.isFaceSturdy(nivel, debajo, Direction.UP) && !suelo.is(Blocks.MAGMA_BLOCK) && !suelo.is(Blocks.CAMPFIRE) && !suelo.is(Blocks.SOUL_CAMPFIRE);
	}

	/** Sin nada que estorbe ni que haga daño. @param agua si vale que haya agua */
	private static boolean hueco(ServerLevel nivel, BlockPos p, boolean agua) {
		BlockState b = nivel.getBlockState(p);
		if (!b.getCollisionShape(nivel, p).isEmpty() || b.is(Blocks.FIRE) || b.is(Blocks.SOUL_FIRE) || b.is(Blocks.SWEET_BERRY_BUSH) || b.is(Blocks.POWDER_SNOW) || b.is(Blocks.WITHER_ROSE) || b.is(Blocks.NETHER_PORTAL) || b.is(Blocks.END_PORTAL)) {
			return false;
		}
		return nivel.getFluidState(p).isEmpty() || agua && nivel.getFluidState(p).is(FluidTags.WATER);
	}
}
