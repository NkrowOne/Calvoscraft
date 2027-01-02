package gg.calvos.craft.ciudad;

import gg.calvos.craft.mixin.DisplayAccessor;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * En Bedrock los textos flotantes se dibujan por encima de las paredes. Los que no cambian son piezas sólidas ({@link FigurasBedrock});
 * de los demás, a cada jugador de Bedrock solo se le mandan los que tiene a la vista.
 */
public final class TextosBedrock {
	private static final int CADA = 4;
	private static final double LEJOS = 48;
	/** Si algo tapa justo el final, es la pared en la que está escrito. */
	private static final double PEGADO = 0.75;
	/** Sale en cuanto se ve, pero se quita solo si lleva este rato tapado: si no, parpadea al pasar por detrás de un farol o de una rama. */
	private static final int AGUANTA = 24;
	/** Hasta qué tic se le sigue mandando a cada uno. */
	private static final Map<Display.TextDisplay, Map<UUID, Integer>> VISTOS = new WeakHashMap<>();

	private TextosBedrock() {
	}

	/** Si ese jugador es de Bedrock y hay algo entre él y el texto. */
	public static boolean tapado(Display.TextDisplay t, ServerPlayer j) {
		return Adorno.esBedrock(j) && VISTOS.computeIfAbsent(t, k -> new ConcurrentHashMap<>()).computeIfAbsent(j.getUUID(), k -> hasta(j, centro(t), 0)) == 0;
	}

	/** El tic hasta el que se ve, o 0 si no se ve. @param antes el que ya tenía */
	public static int hasta(ServerPlayer j, Vec3 donde, int antes) {
		int ahora = j.level().getServer().getTickCount();
		return aLaVista(j, donde) ? ahora + AGUANTA : antes > ahora && j.getEyePosition().distanceToSqr(donde) <= LEJOS * LEJOS ? antes : 0;
	}

	private static Vec3 centro(Display.TextDisplay t) {
		var forma = DisplayAccessor.calvoscraft$forma(t.getEntityData());
		return t.position().add(forma.translation().x(), forma.translation().y() + 0.125 * forma.scale().y(), forma.translation().z());
	}

	/** El cristal no tapa. */
	private static boolean aLaVista(ServerPlayer j, Vec3 donde) {
		Vec3 ojos = j.getEyePosition();
		if (ojos.distanceToSqr(donde) > LEJOS * LEJOS || Senales.tapa(ojos, donde)) {
			return false;
		}
		BlockHitResult r = j.level().clip(new ClipContext(ojos, donde, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, j));
		return r.getType() == HitResult.Type.MISS || r.getLocation().distanceToSqr(donde) < PEGADO * PEGADO;
	}

	static void tick(ServerLevel nivel, int t) {
		if (t % CADA != 0) {
			return;
		}
		if (t % 1200 == 0) {
			VISTOS.values().forEach(m -> m.keySet().removeIf(id -> nivel.getServer().getPlayerList().getPlayer(id) == null));
		}
		CartelBedrock.revisar(nivel);
		for (ServerPlayer j : nivel.players()) {
			if (!Adorno.esBedrock(j)) {
				continue;
			}
			boolean cambia = false;
			for (Display.TextDisplay d : nivel.getEntitiesOfClass(Display.TextDisplay.class, j.getBoundingBox().inflate(LEJOS + 8))) {
				Map<UUID, Integer> l = VISTOS.computeIfAbsent(d, k -> new ConcurrentHashMap<>());
				Integer antes = l.get(j.getUUID());
				int hasta = hasta(j, centro(d), antes == null ? 0 : antes);
				l.put(j.getUUID(), hasta);
				cambia |= antes == null || antes > 0 != hasta > 0;
			}
			if (cambia) {
				// Vuelve a mirar qué entidades le tocan.
				nivel.getChunkSource().move(j);
			}
		}
	}
}
