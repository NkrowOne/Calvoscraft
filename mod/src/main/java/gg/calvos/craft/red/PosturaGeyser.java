package gg.calvos.craft.red;

import gg.calvos.craft.juego.GestosBedrock;
import gg.calvos.craft.juego.PiezaBase;
import gg.calvos.craft.juego.PosturaBedrock;
import java.util.Optional;
import java.util.UUID;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.bedrock.camera.CameraPerspective;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.AnimateEntityPacket;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.SpawnParticleEffectPacket;
import org.geysermc.geyser.util.DimensionUtils;

/** Manda por Geyser las posturas de {@link PosturaBedrock}, los gestos de {@link GestosBedrock} y el borde de las bases. */
record PosturaGeyser(GeyserApi geyser) implements PosturaBedrock.Avisador {
	static void preparar(GeyserApi geyser) {
		PosturaBedrock.avisador = new PosturaGeyser(geyser);
		GestosBedrock.camara = (jugador, si) -> {
			if (geyser.connectionByUuid(jugador) instanceof GeyserSession s) {
				s.ensureInEventLoop(() -> {
					if (si) {
						s.camera().forceCameraPerspective(CameraPerspective.THIRD_PERSON_FRONT);
					} else {
						s.camera().clearCameraInstructions();
					}
				});
			}
		};
		PiezaBase.muros = (jugador, cual, x, y, z) -> {
			if (geyser.connectionByUuid(jugador) instanceof GeyserSession s) {
				SpawnParticleEffectPacket p = new SpawnParticleEffectPacket();
				p.setIdentifier(cual);
				p.setDimensionId(DimensionUtils.javaToBedrock(s));
				p.setPosition(Vector3f.from(x, y, z));
				p.setMolangVariablesJson(Optional.empty());
				s.sendUpstreamPacket(p);
			}
		};
	}

	@Override
	public void anima(UUID jugador, int quien, String animacion, float suelta) {
		if (this.geyser.connectionByUuid(jugador) instanceof GeyserSession s) {
			s.ensureInEventLoop(() -> {
				Entity e = s.getEntityCache().getEntityByJavaId(quien);
				if (e == null) {
					return;
				}
				AnimateEntityPacket p = new AnimateEntityPacket();
				p.setAnimation(animacion);
				p.setNextState("default");
				p.setBlendOutTime(suelta);
				p.setStopExpression("query.any_animation_finished");
				// Siempre el mismo para tocar y otro para los gestos: cada una quita a la anterior.
				p.setController(animacion.startsWith("animation.calvoscraft.gesto.") ? "calvoscraft_gesto" : "calvoscraft_tocar");
				p.getRuntimeEntityIds().add(e.geyserId());
				s.sendUpstreamPacket(p);
			});
		}
	}
}
