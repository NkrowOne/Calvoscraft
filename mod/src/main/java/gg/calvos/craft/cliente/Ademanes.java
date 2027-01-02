package gg.calvos.craft.cliente;

import gg.calvos.craft.ciudad.Ademan;
import gg.calvos.craft.red.AciertoPayload;
import gg.calvos.craft.red.AdemanPayload;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Avatar;

/** Los gestos de los vecinos, dibujados en cada imagen: el servidor solo dice quién empieza cuál (ciudad/Reaccion). Sin el modpack se ven más sencillos. */
public final class Ademanes {
	private record Hace(Ademan cual, long desde) {
	}

	private record Ahora(Ademan cual, float t) {
	}

	private static final RenderStateDataKey<Ahora> CLAVE = RenderStateDataKey.create(() -> "calvoscraft:ademan");
	private static final Map<Integer, Hace> HACEN = new HashMap<>();
	/** En el modelo, la altura de la cadera y la de los hombros desde el cuello, en píxeles hacia abajo. */
	private static final float CADERA = 12, HOMBROS = 2;

	private Ademanes() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(AdemanPayload.TYPE, AdemanPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AciertoPayload.TYPE, AciertoPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(AdemanPayload.TYPE, (a, contexto) -> {
			Ademan cual = Ademan.de(a.cual());
			long ahora = Util.getMillis();
			HACEN.values().removeIf(h -> ahora - h.desde > h.cual.dura() * 1000);
			if (cual != null) {
				HACEN.put(a.quien(), new Hace(cual, ahora));
			}
		});
		CalvosCraftCliente.alSalir(HACEN::clear);
	}

	/** Cómo ha salido una nota de una canción, para los vecinos que la oyen (ciudad/Oido). */
	static void acierto(int vale) {
		if (ClientPlayNetworking.canSend(AciertoPayload.TYPE)) {
			ClientPlayNetworking.send(new AciertoPayload((byte) vale));
		}
	}

	public static void preparar(Avatar quien, AvatarRenderState s) {
		Hace h = HACEN.isEmpty() ? null : HACEN.get(quien.getId());
		float t = h == null ? 0 : (Util.getMillis() - h.desde) / 1000F;
		if (h == null || t >= h.cual.dura()) {
			s.setData(CLAVE, null);
			return;
		}
		s.setData(CLAVE, new Ahora(h.cual, t));
		s.y += h.cual.sube(t);
		float lado = h.cual.lado(t), mira = s.bodyRot * Mth.DEG_TO_RAD;
		s.x -= lado * Mth.cos(mira);
		s.z -= lado * Mth.sin(mira);
		s.bodyRot += h.cual.giro(t);
	}

	public static void poner(PlayerModel m, AvatarRenderState s) {
		Ahora a = s.getData(CLAVE);
		if (a == null) {
			return;
		}
		float t = a.t, k = a.cual.peso(t);
		brazo(m.rightArm, a.cual.derecho(t), k);
		brazo(m.leftArm, a.cual.izquierdo(t), k);
		float[] c = a.cual.cabeza(t), p = a.cual.piernas(t);
		m.head.xRot += c[0] * Mth.DEG_TO_RAD;
		m.head.yRot += c[1] * Mth.DEG_TO_RAD;
		m.head.zRot += c[2] * Mth.DEG_TO_RAD;
		m.rightLeg.zRot += p[0] * Mth.DEG_TO_RAD;
		m.leftLeg.zRot -= p[0] * Mth.DEG_TO_RAD;
		m.rightLeg.xRot -= p[1] * Mth.DEG_TO_RAD;
		m.leftLeg.xRot += p[1] * Mth.DEG_TO_RAD;
		float inclina = a.cual.inclina(t) * Mth.DEG_TO_RAD;
		if (inclina != 0) {
			// De cintura para arriba gira sobre la cadera: el modelo tiene el eje de cada pieza en el cuello y en los hombros.
			m.body.xRot += inclina;
			mover(m.body, CADERA, inclina);
			mover(m.head, CADERA, inclina);
			mover(m.rightArm, CADERA - HOMBROS, inclina);
			mover(m.leftArm, CADERA - HOMBROS, inclina);
		}
	}

	private static void mover(ModelPart q, float alto, float inclina) {
		q.y += alto * (1 - Mth.cos(inclina));
		q.z -= alto * Mth.sin(inclina);
	}

	private static void brazo(ModelPart b, float[] va, float k) {
		if (va != null) {
			b.setRotation(b.xRot * (1 - k) + va[0] * Mth.DEG_TO_RAD, b.yRot * (1 - k) + va[1] * Mth.DEG_TO_RAD, b.zRot * (1 - k) + va[2] * Mth.DEG_TO_RAD);
		}
	}
}
