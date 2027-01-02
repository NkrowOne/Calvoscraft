package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * En Bedrock, quien toca un instrumento levanta los brazos y lo sujeta, a la vista de los demás y a la suya si se mira desde fuera. Java lo hace solo al saber que alguien usa lo que lleva en la mano; Bedrock solo lo hace con los objetos suyos.
 * Las posturas están en el paquete de recursos: herramientas/tocar_bedrock.py.
 */
public final class PosturaBedrock {
	/** Lo pone la extensión de Geyser al arrancar; sin Geyser se queda vacío. */
	public static volatile Avisador avisador;
	/** Los que tienen postura, con los nombres del paquete. El piano no: se toca delante de él. */
	private static final Set<String> POSTURAS = Set.of("trompeta", "bocina", "saxofon", "gaita", "violin", "silbato", "guitarra", "electrica", "keytar", "acordeon",
		"tambor", "maracas", "pandereta", "triangulo", "castanuelas", "cencerro");
	/** Lo que dura cada una y cada cuánto se repite a quien ya la ve, en tics; y desde cuántos bloques se ve. */
	private static final int DURA = 80, REPITE = 50, CERCA = 48;
	/** Lo que esperan los brazos antes de bajar: entre nota y nota siguen arriba. */
	private static final int ESPERA = 16;

	public interface Avisador {
		/** @param quien el número de quien se mueve; @param suelta lo que tarda en volver a su sitio, en segundos */
		void anima(UUID jugador, int quien, String animacion, float suelta);
	}

	private static final class Puesta {
		final String clave;
		final int quien;
		/** Cuándo se le ha mandado a cada uno. */
		final Map<UUID, Integer> ven = new HashMap<>();
		/** Cuándo baja los brazos, o 0 mientras toca. */
		int baja;

		Puesta(String clave, int quien) {
			this.clave = clave;
			this.quien = quien;
		}
	}

	private static final Map<UUID, Puesta> PUESTAS = new HashMap<>();

	private PosturaBedrock() {
	}

	/** En cada tic, mientras toca. */
	static void toca(ServerPlayer j, String clave) {
		if (avisador == null || !POSTURAS.contains(clave)) {
			return;
		}
		Puesta p = PUESTAS.get(j.getUUID());
		if (p == null || !p.clave.equals(clave) || p.quien != j.getId()) {
			p = new Puesta(clave, j.getId());
			PUESTAS.put(j.getUUID(), p);
		}
		p.baja = 0;
		int ahora = CalvosCraft.servidor().getTickCount();
		for (ServerPlayer q : j.level().players()) {
			if (!Bedrock.es(q) || q.distanceToSqr(j) > CERCA * CERCA) {
				continue;
			}
			int hace = ahora - p.ven.getOrDefault(q.getUUID(), ahora - DURA);
			if (hace >= REPITE) {
				avisador.anima(q.getUUID(), j.getId(), "animation.calvoscraft.tocar." + clave + (hace >= DURA ? ".alza" : ".sigue"), .25F);
				p.ven.put(q.getUUID(), ahora);
			}
		}
	}

	/** Al dejar de tocar, o al salir. */
	static void baja(ServerPlayer j) {
		Puesta p = PUESTAS.get(j.getUUID());
		if (p != null && p.baja == 0) {
			p.baja = CalvosCraft.servidor().getTickCount() + ESPERA;
		}
	}

	static void tick(int ahora) {
		PUESTAS.values().removeIf(p -> {
			if (p.baja == 0 || ahora < p.baja) {
				return false;
			}
			p.ven.keySet().forEach(q -> avisador.anima(q, p.quien, "animation.calvoscraft.tocar.baja", .25F));
			return true;
		});
	}
}
