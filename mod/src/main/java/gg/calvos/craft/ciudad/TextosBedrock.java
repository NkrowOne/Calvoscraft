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
	private static final Map<Display.TextDisplay, Map<UUID, Boolean>> VISTOS = new WeakHashMap<>();

	private TextosBedrock() {
	}

	/** Si ese jugador es de Bedrock y hay algo entre él y el texto. */
	public static boolean tapado(Display.TextDisplay t, ServerPlayer j) {
		return Adorno.esBedrock(j) && !VISTOS.computeIfAbsent(t, k -> new ConcurrentHashMap<>()).computeIfAbsent(j.getUUID(), k -> aLaVista(j, centro(t)));
	}

	private static Vec3 centro(Display.TextDisplay t) {
		var forma = DisplayAccessor.calvoscraft$forma(t.getEntityData());
		return t.position().add(forma.translation().x(), forma.translation().y() + 0.125 * forma.scale().y(), forma.translation().z());
	}

	/** El cristal no tapa. */
	public static boolean aLaVista(ServerPlayer j, Vec3 donde) {
		Vec3 ojos = j.getEyePosition();
		if (ojos.distanceToSqr(donde) > LEJOS * LEJOS) {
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
		for (ServerPlayer j : nivel.players()) {
			if (!Adorno.esBedrock(j)) {
				continue;
			}
			boolean cambia = false;
			for (Display.TextDisplay d : nivel.getEntitiesOfClass(Display.TextDisplay.class, j.getBoundingBox().inflate(LEJOS + 8))) {
				boolean ve = aLaVista(j, centro(d));
				Boolean antes = VISTOS.computeIfAbsent(d, k -> new ConcurrentHashMap<>()).put(j.getUUID(), ve);
				cambia |= antes == null || antes != ve;
			}
			if (cambia) {
				// Vuelve a mirar qué entidades le tocan.
				nivel.getChunkSource().move(j);
			}
		}
	}
}
