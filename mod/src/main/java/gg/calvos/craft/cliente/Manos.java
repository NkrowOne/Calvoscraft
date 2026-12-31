package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Timbre;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;

/**
 * Cómo se mueve quien toca. Al piano (juego/PianoDeCola), las manos van hasta la altura de cada nota y bajan al tocarla, y la cabeza las sigue.
 * Con un instrumento de soplo, las dos lo llevan a la boca, el cuerpo mira hacia donde suena y se levanta un poco con las notas agudas.
 */
public final class Manos {
	private static final RenderStateDataKey<float[]> CLAVE = RenderStateDataKey.create(() -> "calvoscraft:manos");
	private static final Identifier PIANO = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "arma/piano");
	/** En metros: lo que se aparta cada hombro del centro, lo que alcanza el brazo por delante y lo que ocupa cada semitono en el modelo; y la nota del medio. */
	private static final float HOMBRO = .293F, ALCANZA = .41F, SEMITONO = .0265F, MEDIO = 59.5F;
	/** La inclinación del brazo al tocar y lo que se levanta entre nota y nota. */
	private static final float ABAJO = -.78F, SUBE = .12F;
	private static final Map<Integer, Dedos> TOCAN = new ConcurrentHashMap<>();
	private static final RenderStateDataKey<float[]> BOCA = RenderStateDataKey.create(() -> "calvoscraft:boca");
	/** Los brazos al soplar, respecto a la cabeza: el del instrumento va como con el cuerno del juego, y el otro lo sujeta por debajo. */
	private static final float LLEVA = -1.4835F, CRUZA = .5236F, SUJETA = -1.72F, CRUZA_OTRO = .4F;
	private static final Map<Integer, Soplido> SOPLAN = new ConcurrentHashMap<>();

	/** Lo levantado que lleva el instrumento, de 0 a 1, y lo que se mueve con las notas. */
	private static final class Soplido {
		private float alza, aguda;
		private volatile float nota = 67;
		private volatile long toco;
		private long visto;

		/** @return cuánto está en la boca y cuánto se inclina, en radianes; o null si ya lo ha bajado */
		private float[] postura(boolean sopla, long ahora) {
			float dt = Math.clamp(ahora - this.visto, 0, 100) / 1000F;
			this.visto = ahora;
			this.alza = Math.clamp(this.alza + (sopla ? dt / .12F : -dt / .2F), 0, 1);
			this.aguda += ((this.nota - 67) / 12 - this.aguda) * (1 - (float) Math.exp(-dt / .15F));
			float golpe = (float) Math.exp(-(ahora - this.toco) / 110F);
			return this.alza <= 0 ? null : new float[] {this.alza * this.alza * (3 - 2 * this.alza), -.09F * this.aguda + .05F * golpe};
		}
	}

	private static final class Dedos {
		/** Dónde está cada mano y adónde va, hacia la derecha de quien toca, y cuándo dio la última nota. */
		private final float[] esta = {-.24F, .24F}, va = {-.24F, .24F};
		private final long[] toco = new long[2];
		private long visto;
		/** Hacia dónde vuelve la cabeza, de -1 a 1. */
		private float mira;

		private void nota(int n) {
			float x = (n - MEDIO) * SEMITONO;
			int mano = n < 53 ? 0 : n > 67 ? 1 : Math.abs(this.va[0] - x) < Math.abs(this.va[1] - x) ? 0 : 1;
			this.va[mano] = x;
			// Las manos no se cruzan.
			this.va[1 - mano] = mano == 0 ? Math.max(this.va[1], x + .13F) : Math.min(this.va[0], x - .13F);
			this.toco[mano] = Solista.ahora();
		}

		private float[] postura(long ahora) {
			float dt = Math.clamp(ahora - this.visto, 0, 100) / 1000F;
			this.visto = ahora;
			float[] p = new float[6];
			for (int m = 0; m < 2; m++) {
				this.esta[m] += (this.va[m] - this.esta[m]) * (1 - (float) Math.exp(-dt / .04F));
				float alta = Math.clamp((ahora - this.toco[m] - 110) / 380F, 0, 1);
				p[2 * m] = ABAJO - SUBE * alta * alta * (3 - 2 * alta);
				p[2 * m + 1] = (float) Math.asin(Math.clamp((this.esta[m] - (m == 0 ? -HOMBRO : HOMBRO)) / ALCANZA, -.95F, .95F));
			}
			// La cabeza sigue despacio a las manos y acompaña cada nota. En grados.
			this.mira += (Math.clamp((this.esta[0] + this.esta[1]) * 1.6F, -1, 1) - this.mira) * (1 - (float) Math.exp(-dt / .6F));
			p[4] = 20 * this.mira;
			p[5] = 17 + 5 * (float) Math.exp(-(ahora - Math.max(this.toco[0], this.toco[1])) / 170F);
			return p;
		}
	}

	private Manos() {
	}

	static void nota(int quien, int n, Timbre.Manera como) {
		if (TOCAN.size() + SOPLAN.size() > 90) {
			TOCAN.clear();
			SOPLAN.clear();
		}
		if (como == Timbre.Manera.TECLAS) {
			TOCAN.computeIfAbsent(quien, k -> new Dedos()).nota(n);
		} else {
			Soplido s = SOPLAN.computeIfAbsent(quien, k -> new Soplido());
			s.nota = n;
			s.toco = Solista.ahora();
		}
	}

	private static boolean sopla(ItemStack i) {
		Identifier m = i.get(DataComponents.ITEM_MODEL);
		Timbre t = m == null || !m.getNamespace().equals(CalvosCraft.ID) || !m.getPath().startsWith("arma/") ? null : Timbre.de(m.getPath().substring(5));
		return t != null && t.manera() == Timbre.Manera.SOPLO;
	}

	public static void preparar(Avatar quien, AvatarRenderState s) {
		boolean usa = quien.isUsingItem(), sentado = quien.getVehicle() instanceof ArmorStand && usa && PIANO.equals(quien.getUseItem().get(DataComponents.ITEM_MODEL));
		float[] manos = sentado ? TOCAN.computeIfAbsent(quien.getId(), k -> new Dedos()).postura(Solista.ahora()) : null;
		s.setData(CLAVE, manos);
		if (manos != null) {
			// Mira las teclas, mire donde mire la cámara.
			s.bodyRot = ((ArmorStand) quien.getVehicle()).yBodyRot;
			s.yRot = manos[4];
			s.xRot = manos[5];
		}
		boolean sopla = usa && !quien.isPassenger() && sopla(quien.getUseItem());
		Soplido como = sopla ? SOPLAN.computeIfAbsent(quien.getId(), k -> new Soplido()) : SOPLAN.get(quien.getId());
		float[] p = como == null ? null : como.postura(sopla, Solista.ahora());
		s.setData(BOCA, p);
		if (p != null) {
			// El cuerpo gira con la cabeza: si no, la boquilla se separaría de la boca.
			s.bodyRot += s.yRot * p[0];
			s.yRot *= 1 - p[0];
		}
	}

	public static void poner(PlayerModel m, AvatarRenderState s) {
		float[] p = s.getData(CLAVE);
		if (p != null) {
			m.leftArm.setRotation(p[0], p[1], 0);
			m.rightArm.setRotation(p[2], p[3], 0);
		}
		float[] b = s.getData(BOCA);
		if (b != null) {
			float k = b[0], q = s.mainArm == HumanoidArm.RIGHT ? 1 : -1;
			m.head.xRot += b[1] * k;
			float alto = Math.clamp(m.head.xRot, -1.2F, 1.2F), lado = m.head.yRot;
			ModelPart lleva = q > 0 ? m.rightArm : m.leftArm, otro = q > 0 ? m.leftArm : m.rightArm;
			lleva.setRotation(Mth.lerp(k, -.35F, alto + LLEVA), k * (lado - q * CRUZA), 0);
			otro.setRotation(Mth.lerp(k, otro.xRot, alto + SUJETA), Mth.lerp(k, otro.yRot, lado + q * CRUZA_OTRO), (1 - k) * otro.zRot);
		}
	}
}
