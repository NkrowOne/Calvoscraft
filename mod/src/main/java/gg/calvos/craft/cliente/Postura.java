package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Timbre;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Cómo se sujetan el saxofón, el violín, la gaita, las guitarras y el teclado electrónico mientras se tocan. No van en la mano, sino con el cuerpo: se mueven con la música, y los dos brazos llegan hasta ellos.
 * Las guitarras y el teclado llevan correa: sin tocarlos siguen colgados delante, y quien los lleva apoya las manos.
 * Las medidas son píxeles de la figura desde el cuello: x hacia su izquierda, y hacia abajo y z hacia atrás. Van con las de herramientas/generar_armas.py (SOPLADOS).
 */
public enum Postura {
	SAXOFON(p(0, -2, -4.5F), p(-2.8F, 7.7F, -7.4F), p(-1.6F, 2, -7.6F), .08F, 0, 0, "saxofon_1"),
	VIOLIN(p(3.2F, .3F, -1.6F), p(0, 0, 0), p(9.4F, 0, -9.7F), .12F, -25.8F, .16F, "violin_1", "violin_2"),
	GAITA(p(0, -1.8F, -4.3F), p(-.8F, 10.7F, -8.1F), p(1.1F, 7.7F, -7.5F), .06F, 0, 0, "gaita_1"),
	GUITARRA(p(-1, 4, -3), p(-1.87F, 7.69F, -7.24F), p(7.42F, 3.56F, -9.8F), .2F, -17, .03F, p(.808F, -.438F, -.394F), p(.343F, .893F, -.29F), "guitarra_1"),
	ELECTRICA(p(-1, 4, -3), p(-2.35F, 8.05F, -6.92F), p(6.77F, 2.3F, -9.78F), .2F, -17, .03F, p(.749F, -.53F, -.398F), p(.503F, .846F, -.18F), "electrica_1"),
	TECLADO(p(-1, 4, -3), p(-4.2F, 9.86F, -6.4F), p(5.36F, 5.31F, -8.27F), .32F, -6, .03F, p(.874F, -.292F, -.389F), p(-.874F, .292F, .389F), "keytar_1");

	/** En el teclado, los píxeles que recorre la mano derecha desde la tecla del medio hasta las de los extremos. */
	static final float TECLAS = 4.2F;

	/** Con correa y la otra mano ocupada, el mástil va más derecho, para no dar en lo que lleva en ella: lo que sube visto de frente, en radianes; por dónde gira, y lo más que se adelanta entonces ese brazo al andar. */
	private static final float DERECHO = .9F, ADELANTA = -.42F;
	private static final Vector3fc CAJA = p(-3.4F, 9.3F, -4.1F);
	/** El arco está dibujado con la mano a estos píxeles de las cuerdas. */
	private static final float MEDIA = 6.5F;
	/** De la barbilla a la voluta; por dónde roza el arco, y hacia dónde queda la mano que lo lleva. */
	private static final Vector3fc VOLUTA = p(.586F, -.07F, -.807F), ROCE = p(5.52F, -1.11F, -5.84F), PASADA = p(-.68F, .499F, -.537F);
	/** Lo mismo en primera persona, en bloques desde donde el juego pone la mano; la pasada, por cada píxel de la figura. */
	private static final Vector3fc VOLUTA_MIA = p(-.418F, .159F, -.895F), ROCE_MIO = p(-.634F, .149F, -.039F), PASADA_MIA = p(.064F, -.007F, -.031F);
	/** Dónde dibuja el juego lo que se lleva a la boca con la mano derecha: así vale el mismo modelo para quien no tiene el modpack. */
	private static final Quaternionf MANO = new Quaternionf().rotationY(-Mth.PI / 6).rotateX(Mth.DEG_TO_RAD * -175).rotateY(Mth.PI);
	/** Lo mismo al cargar una ballesta, con el brazo cruzado: así van las guitarras. */
	private static final Quaternionf CRUZADA = new Quaternionf().rotationY(-.8F).rotateX(-.97079635F - Mth.HALF_PI).rotateY(Mth.PI);

	/** Alrededor de qué se mueve, y las dos manos. */
	private final Vector3fc eje, derecha, izquierda;
	/** Cómo queda la cabeza: lo que baja, en radianes; lo que se vuelve, en grados, y lo que se inclina hacia un lado, en radianes. */
	private final float baja, vuelve, ladeada;
	/** En una guitarra, hacia dónde va el mástil y hacia dónde se pasa de una cuerda a la siguiente, o, en el teclado, a las teclas agudas. En los demás, null. */
	private final Vector3fc mastil, rasga;
	private final ItemStack[] piezas;

	/**
	 * Un momento de la música, para quien lo dibuja.
	 *
	 * @param alza de 0, abajo, a 1, tocando
	 * @param lleva de 0 a 1, lo que han llegado los brazos hasta él; con correa, también cuando no se toca
	 * @param libre si la mano izquierda no lleva otra cosa
	 * @param inclina hacia abajo, y ladea, hacia un lado; en radianes
	 * @param arco a cuántos píxeles de las cuerdas va la mano, y cuerda, lo que gira para llegar a cada una; en una guitarra, los píxeles que se aparta del medio
	 * @param sube cuánto se acerca la mano izquierda por el mástil
	 * @param bota lo que baja con cada paso, en píxeles
	 */
	record Toque(Postura postura, float alza, float lleva, boolean libre, float inclina, float ladea, float arco, float cuerda, float sube, float bota, ItemStackRenderState[] fuera, ItemStackRenderState[] mio) {
	}

	Postura(Vector3fc eje, Vector3fc derecha, Vector3fc izquierda, float baja, float vuelve, float ladeada, String... modelos) {
		this(eje, derecha, izquierda, baja, vuelve, ladeada, null, null, modelos);
	}

	Postura(Vector3fc eje, Vector3fc derecha, Vector3fc izquierda, float baja, float vuelve, float ladeada, Vector3fc mastil, Vector3fc rasga, String... modelos) {
		this.eje = eje;
		this.derecha = derecha;
		this.izquierda = izquierda;
		this.baja = baja;
		this.vuelve = vuelve;
		this.ladeada = ladeada;
		this.mastil = mastil;
		this.rasga = rasga;
		this.piezas = new ItemStack[modelos.length];
		for (int i = 0; i < modelos.length; i++) {
			this.piezas[i] = new ItemStack(Items.STICK);
			this.piezas[i].set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "arma/" + modelos[i]));
		}
	}

	private static Vector3f p(float x, float y, float z) {
		return new Vector3f(x, y, z);
	}

	/** @return null si va en la mano, como la trompeta */
	static Postura de(Timbre t) {
		return switch (t.clave()) {
			case "saxofon" -> SAXOFON;
			case "violin" -> VIOLIN;
			case "gaita" -> GAITA;
			case "guitarra" -> GUITARRA;
			case "electrica" -> ELECTRICA;
			case "keytar" -> TECLADO;
			default -> null;
		};
	}

	/** @return si lleva correa */
	boolean cuelga() {
		return this.mastil != null;
	}

	void preparar(ItemStackRenderState[] piezas, ItemDisplayContext como, Avatar quien) {
		for (int i = 0; i < this.piezas.length; i++) {
			Minecraft.getInstance().getItemModelResolver().updateForLiving(piezas[i], this.piezas[i], como, quien);
		}
	}

	/** El cuerpo acompaña a la cabeza para que el instrumento no se separe de ella, y sigue mirando al mismo sitio. */
	void cuerpo(AvatarRenderState s, float k) {
		s.bodyRot += (s.yRot - this.vuelve) * k;
		s.yRot += (this.vuelve - s.yRot) * k;
		s.xRot *= 1 - .7F * k;
	}

	void brazos(PlayerModel m, Toque t) {
		float k = t.alza;
		m.head.xRot += k * (this.baja + .6F * t.inclina);
		m.head.zRot += k * (this.ladeada + .7F * t.ladea);
		Vector3f dcha = new Vector3f(this.derecha), izda = new Vector3f(this.izquierda);
		if (this == VIOLIN) {
			dcha.set(PASADA).mul(t.arco).rotateAxis(t.cuerda, VOLUTA.x(), VOLUTA.y(), VOLUTA.z()).add(ROCE);
			izda.fma(-t.sube, VOLUTA);
		} else if (this.mastil != null) {
			dcha.fma(t.cuerda, this.rasga);
			izda.fma(-t.sube, this.mastil);
		}
		this.apunta(m.rightArm, m.body, dcha, t);
		if (t.libre || t.alza > 0) {
			this.apunta(m.leftArm, m.body, izda, t);
		} else {
			m.leftArm.xRot = Math.max(m.leftArm.xRot, ADELANTA);
		}
	}

	private void apunta(ModelPart brazo, ModelPart cuerpo, Vector3f mano, Toque t) {
		this.sitio(t).transformPosition(mano);
		mano.rotate(new Quaternionf().rotationZYX(cuerpo.zRot, cuerpo.yRot, cuerpo.xRot)).add(cuerpo.x - brazo.x, cuerpo.y - brazo.y, cuerpo.z - brazo.z).normalize();
		brazo.setRotation(Mth.lerp(t.lleva, brazo.xRot, -(float) Math.acos(mano.y)), Mth.rotLerpRad(t.lleva, brazo.yRot, (float) Math.atan2(-mano.x, -mano.z)), (1 - t.lleva) * brazo.zRot);
	}

	/** Dónde queda el instrumento respecto al cuerpo, en píxeles. */
	private Matrix4f sitio(Toque t) {
		Quaternionf gira = new Quaternionf().rotationZYX(t.ladea, 0, t.inclina + (this == VIOLIN ? .5F * (1 - t.alza) : 0));
		Matrix4f m = new Matrix4f().translation(0, 5 * (1 - t.lleva) + t.bota, 0).rotateAround(gira, this.eje.x(), this.eje.y(), this.eje.z());
		if (this.cuelga() && !t.libre) {
			float sube = DERECHO - (float) Math.atan2(-this.mastil.y(), this.mastil.x());
			m.rotateAround(new Quaternionf().rotationZ(-sube * (1 - t.alza)), CAJA.x(), CAJA.y(), CAJA.z());
		}
		return m;
	}

	/** Como lo ven los demás. @return si ya no hay que dibujar lo que lleva en la mano */
	public static boolean pintar(AvatarRenderState s, EntityModel<?> modelo, HumanoidArm brazo, PoseStack pose, SubmitNodeCollector salida, int luz) {
		if (modelo instanceof PlayerModel m && Agarre.pintar(s, m, brazo == HumanoidArm.RIGHT, pose, salida, luz)) {
			return true;
		}
		Toque t = s.getData(Manos.TOQUE);
		if (t == null || t.postura == null || !(modelo instanceof PlayerModel m) || brazo == HumanoidArm.LEFT && !t.libre && t.alza <= 0) {
			return false;
		}
		if (brazo == HumanoidArm.RIGHT) {
			Postura p = t.postura;
			pose.pushPose();
			m.root().translateAndRotate(pose);
			m.body.translateAndRotate(pose);
			pose.mulPose(new Matrix4f().scaling(1 / 16F).mul(p.sitio(t)).scale(16));
			for (int i = 0; i < p.piezas.length; i++) {
				pose.pushPose();
				if (i == 1) {
					arco(pose, t, ROCE, VOLUTA, PASADA, 1 / 16F);
				}
				pose.translate(-5 / 16F, 2 / 16F, 0);
				pose.rotate(p.mastil == null ? MANO : CRUZADA);
				pose.translate(1 / 16F, 2 / 16F, -10 / 16F);
				t.fuera[i].submit(pose, salida, luz, OverlayTexture.NO_OVERLAY, s.outlineColor);
				pose.popPose();
			}
			pose.popPose();
		}
		return true;
	}

	private static void arco(PoseStack pose, Toque t, Vector3fc roce, Vector3fc voluta, Vector3fc pasada, float escala) {
		pose.rotateAround(new Quaternionf().rotationAxis(t.cuerda, voluta), roce.x() * escala, roce.y() * escala, roce.z() * escala);
		float d = (t.arco - MEDIA) * escala;
		pose.translate(pasada.x() * d, pasada.y() * d, pasada.z() * d);
	}

	/** Como lo ve quien lo toca. @param quita de 0 a 1, lo que falta para tenerlo en la mano */
	public static boolean enPrimeraPersona(AvatarRenderState s, FirstPersonHandsAndItemsRenderState manos, InteractionHand mano, float quita, PoseStack pose, SubmitNodeCollector salida, int luz) {
		if (s != null && !manos.isScoping && Agarre.enPrimeraPersona(s, mano == InteractionHand.MAIN_HAND, quita, pose, salida, luz)) {
			return true;
		}
		Toque t = s == null || manos.isScoping ? null : s.getData(Manos.TOQUE);
		if (t == null || t.alza <= 0 || t.postura == null && !s.isUsingItem) {
			return false;
		}
		// Las teclas que salen en la pantalla hacen las veces de las suyas.
		if (mano == InteractionHand.MAIN_HAND && t.postura != TECLADO) {
			pose.pushPose();
			pose.rotateAround(new Quaternionf().rotationZYX(.35F * t.ladea, .3F * t.ladea, -.45F * t.inclina), 0, -.8F, -.3F);
			pose.translate(.56F, -.52F - .6F * quita - .4F * (1 - t.alza), -.72F);
			if (t.postura == null) {
				manos.mainHandRenderState.submit(pose, salida, luz, OverlayTexture.NO_OVERLAY, 0);
			} else {
				for (int i = 0; i < t.postura.piezas.length; i++) {
					pose.pushPose();
					if (i == 1) {
						arco(pose, t, ROCE_MIO, VOLUTA_MIA, PASADA_MIA, 1);
					}
					t.mio[i].submit(pose, salida, luz, OverlayTexture.NO_OVERLAY, 0);
					pose.popPose();
				}
			}
			pose.popPose();
		}
		return true;
	}
}
