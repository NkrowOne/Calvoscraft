package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Postura.Toque;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Guitarra;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Cómo se mueve quien toca. Al piano (juego/PianoDeCola), las manos van hasta la altura de cada nota y bajan al tocarla, y la cabeza las sigue.
 * Con los demás, las dos sujetan el instrumento (Postura), el cuerpo mira hacia donde suena, y se mueve con la música: se levanta un poco con las notas agudas, se mece y acompaña cada nota.
 */
public final class Manos {
	private static final RenderStateDataKey<float[]> CLAVE = RenderStateDataKey.create(() -> "calvoscraft:manos");
	private static final Identifier PIANO = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "arma/piano");
	/** En metros: lo que se aparta cada hombro del centro, lo que alcanza el brazo por delante y lo que ocupa cada semitono en el modelo; y la nota del medio. */
	private static final float HOMBRO = .293F, ALCANZA = .41F, SEMITONO = .0265F, MEDIO = 59.5F;
	/** La inclinación del brazo al tocar y lo que se levanta entre nota y nota. */
	private static final float ABAJO = -.78F, SUBE = .12F;
	private static final Map<Integer, Dedos> TOCAN = new ConcurrentHashMap<>();
	static final RenderStateDataKey<Toque> TOQUE = RenderStateDataKey.create(() -> "calvoscraft:toque");
	/** Los brazos con la trompeta, respecto a la cabeza: el del instrumento va como con el cuerno del juego, y el otro lo sujeta por debajo. */
	private static final float LLEVA = -1.4835F, CRUZA = .5236F, SUJETA = -1.72F, CRUZA_OTRO = .4F;
	private static final Map<Integer, Soplido> SOPLAN = new ConcurrentHashMap<>();

	/** Alguien con un instrumento en la boca, en el hombro o colgado. */
	private static final class Soplido {
		/** Hasta dónde llega el arco, en píxeles desde las cuerdas a la mano, y los que recorre en un segundo. */
		private static final float CERCA = 3, LEJOS = 10, CORRE = 7;
		/** La nota que está entre las dos cuerdas del medio, lo que hay de una cuerda a otra y lo que gira el arco para pasar de una a otra, en radianes. */
		private static final float CENTRO = 68.5F, QUINTA = 7, GIRA = .24F;
		/** En una guitarra: lo que la mano se mueve de una cuerda a otra y lo que mide el mástil hasta el puente, en píxeles. */
		private static final float PASO = .85F, LARGO = 13;
		/** Por debajo de esta fuerza se nota que le falta el aire. */
		private static final float FLOJEA = .16F;
		private final ItemStackRenderState[] fuera = {new ItemStackRenderState(), new ItemStackRenderState()}, mio = {new ItemStackRenderState(), new ItemStackRenderState()};
		private Timbre timbre;
		private float alza, lleva, aguda, viva, fase, arco = CERCA, corre, cuerda, sube, traste;
		private int sentido = 1, pasadas;
		private volatile float nota = 67;
		private volatile boolean suena;
		/** Los ataques: con cada uno, el arco cambia de sentido. */
		private volatile int ataques;
		private volatile long toco;
		/** La última cuerda que ha pulsado en una guitarra. */
		private volatile int rasguea;
		/** En el teclado electrónico, lo que dobla la palanca, de -1 a 1. */
		private volatile float palanca;
		private long visto;
		/** Con qué fuerza sopla; cuándo se ha quedado sin aire por última vez, y cuánto le cuesta ahora sostener la nota. */
		private volatile float fuerza = 1;
		private volatile long sinAire;
		private float apuro;

		private void nota(int n) {
			if (!this.suena) {
				this.ataques++;
			}
			this.nota = n;
			this.suena = true;
			this.toco = Solista.ahora();
		}

		/** @param t lo que toca, o null si no está tocando @param cuelga lo que lleva colgado en la mano, aunque no lo toque, o null @return null si ya no lleva nada */
		private Toque toque(Timbre t, Timbre cuelga, Avatar quien, AvatarRenderState s) {
			long ahora = Solista.ahora();
			float dt = Math.clamp(ahora - this.visto, 0, 100) / 1000F;
			this.visto = ahora;
			if (t != null) {
				this.timbre = t;
			} else if (this.timbre != timbre(quien.getMainHandItem())) {
				this.alza = this.lleva = 0;
				this.timbre = cuelga;
			}
			this.alza = Math.clamp(this.alza + (t != null ? dt / .16F : -dt / .2F), 0, 1);
			this.lleva = cuelga == null ? this.alza : Math.min(1, this.lleva + dt / .16F);
			if (this.lleva <= 0) {
				return null;
			}
			boolean suena = t != null && this.suena;
			this.aguda = hacia(this.aguda, (this.nota - 67) / 12, dt, .15F);
			this.viva = hacia(this.viva, suena ? 1 : 0, dt, .45F);
			this.fase += dt * (.7F + 1.5F * this.viva);
			float golpe = (float) Math.exp(-(ahora - this.toco) / 110F);
			if (this.pasadas != this.ataques) {
				this.pasadas = this.ataques;
				this.sentido = -this.sentido;
			}
			this.sentido = this.arco >= LEJOS ? -1 : this.arco <= CERCA ? 1 : this.sentido;
			this.corre = hacia(this.corre, suena ? this.sentido * CORRE : 0, dt, .05F);
			this.arco = Math.clamp(this.arco + this.corre * dt, CERCA, LEJOS);
			float vibra = .2F * this.viva * Mth.sin(ahora % 100000 / 1000F * 35);
			// Con lo último que le queda se encoge y tiembla; después levanta la cabeza para tomar aire.
			this.apuro = hacia(this.apuro, suena && this.timbre.aguanta() > 0 ? Math.clamp(1.6F * (1 - this.fuerza / FLOJEA), 0, 1) : 0, dt, .12F);
			float jadea = Math.clamp((ahora - this.sinAire) / 1000F, 0, 1);
			float aliento = .17F * this.apuro + .022F * this.apuro * Mth.sin(ahora % 100000 / 1000F * 52) - .2F * Mth.sin(Mth.PI * Mth.sqrt(jadea));
			Postura p = Postura.de(this.timbre);
			if (this.timbre.manera() == Timbre.Manera.CUERDAS) {
				// La derecha va a cada cuerda y la izquierda, al traste.
				this.cuerda = hacia(this.cuerda, (this.rasguea - 2.5F) * PASO, dt, .03F);
				int pisa = (int) this.nota - Guitarra.AIRE[this.rasguea];
				this.traste = pisa > 0 ? pisa : this.traste;
				this.sube = hacia(this.sube, LARGO * (1 - (float) Math.pow(2, -this.traste / 12)), dt, .07F);
				vibra = 0;
				this.aguda = 0;
			} else if (this.timbre.electronico()) {
				// La derecha va a cada tecla y la izquierda empuja la palanca.
				this.cuerda = hacia(this.cuerda, Math.clamp((this.nota - 60) / 20, -1, 1) * Postura.TECLAS, dt, .035F);
				this.sube = hacia(this.sube, 1.2F * this.palanca, dt, .03F);
				vibra = 0;
				this.aguda *= .5F;
			} else {
				this.cuerda = hacia(this.cuerda, Math.clamp((this.nota - CENTRO) / QUINTA, -1.5F, 1.5F) * GIRA, dt, .07F);
				this.sube = hacia(this.sube, 3 * Math.clamp((this.nota - 74) / 9, 0, 1), dt, .08F);
			}
			if (p != null) {
				p.preparar(this.fuera, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, quien);
				if (quien == Minecraft.getInstance().player) {
					p.preparar(this.mio, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, quien);
				}
			}
			// Colgado de la correa, respira con quien lo lleva y se mueve con sus pasos.
			float suelta = p != null && p.cuelga() ? 1 - .6F * this.alza : 0, anda = suelta * Math.min(1, s.walkAnimationSpeed), paso = s.walkAnimationPos * .6662F;
			return new Toque(p, Luces.suave(this.alza), Luces.suave(this.lleva), quien.getOffhandItem().isEmpty(),
				aliento - .09F * this.aguda + .05F * golpe + .018F * this.viva * Mth.sin(this.fase * 1.7F) + .012F * suelta * Mth.sin(s.ageInTicks * .067F) + .03F * anda * Mth.cos(2 * paso),
				.05F * this.viva * Mth.sin(this.fase) + .045F * anda * Mth.sin(paso), this.arco, this.cuerda, this.sube + vibra, .5F * anda * Mth.abs(Mth.sin(paso)), this.fuera, this.mio);
		}

		private static float hacia(float x, float va, float dt, float tarda) {
			return x + (va - x) * (1 - (float) Math.exp(-dt / tarda));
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

	/** @param piano si está sentado a uno */
	static void nota(int quien, int n, boolean piano) {
		if (TOCAN.size() + SOPLAN.size() > 90) {
			TOCAN.clear();
			SOPLAN.clear();
		}
		if (piano) {
			TOCAN.computeIfAbsent(quien, k -> new Dedos()).nota(n);
		} else {
			SOPLAN.computeIfAbsent(quien, k -> new Soplido()).nota(n);
		}
	}

	/** La mano pasa por una cuerda de la guitarra, de 0, la más grave, a 5. */
	static void cuerda(int quien, int cual, int n) {
		nota(quien, n, false);
		SOPLAN.get(quien).rasguea = cual;
	}

	/** En el teclado electrónico, la mano izquierda dobla las notas. @param cuanto de -1 a 1 */
	static void palanca(int quien, float cuanto) {
		Soplido s = SOPLAN.get(quien);
		if (s != null) {
			s.palanca = cuanto;
		}
	}

	/** Con qué fuerza sopla, de 0 a 1: con muy poca, es que se queda sin aire. */
	static void sopla(int quien, float fuerza) {
		Soplido s = SOPLAN.get(quien);
		if (s != null) {
			s.fuerza = fuerza;
		}
	}

	static void calla(int quien) {
		Soplido s = SOPLAN.get(quien);
		if (s != null) {
			if (s.suena && s.fuerza < .08F) {
				s.sinAire = Solista.ahora();
			}
			s.suena = false;
		}
	}

	/** @return el del instrumento que se lleva a la boca, al hombro o colgado, o null */
	static Timbre timbre(ItemStack i) {
		Identifier m = i.get(DataComponents.ITEM_MODEL);
		Timbre t = m == null || !m.getNamespace().equals(CalvosCraft.ID) || !m.getPath().startsWith("arma/") ? null : Timbre.de(m.getPath().substring(5));
		return t != null && (t.manera() != Timbre.Manera.TECLAS || t.electronico()) ? t : null;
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
		Timbre toca = quien.isPassenger() ? null : usa ? timbre(quien.getUseItem()) : Solista.enAlto(quien);
		if (Agarre.preparar(quien, s, toca)) {
			s.setData(TOQUE, null);
			return;
		}
		Timbre lleva = timbre(quien.getMainHandItem());
		Postura suya = lleva == null ? null : Postura.de(lleva);
		Timbre cuelga = suya != null && suya.cuelga() && (quien.getPose() == Pose.STANDING || quien.getPose() == Pose.CROUCHING) ? lleva : null;
		Soplido como = toca != null || cuelga != null ? SOPLAN.computeIfAbsent(quien.getId(), k -> new Soplido()) : SOPLAN.get(quien.getId());
		Toque t = como == null ? null : como.toque(toca, cuelga, quien, s);
		s.setData(TOQUE, t);
		if (t != null && t.postura() != null) {
			t.postura().cuerpo(s, t.alza());
		} else if (t != null) {
			// El cuerpo gira con la cabeza: si no, la boquilla se separaría de la boca.
			s.bodyRot += s.yRot * t.alza();
			s.yRot *= 1 - t.alza();
		}
	}

	public static void poner(PlayerModel m, AvatarRenderState s) {
		float[] p = s.getData(CLAVE);
		if (p != null) {
			m.leftArm.setRotation(p[0], p[1], 0);
			m.rightArm.setRotation(p[2], p[3], 0);
		}
		Toque t = s.getData(TOQUE);
		if (Agarre.brazos(m, s)) {
			return;
		}
		if (t != null && t.postura() != null) {
			t.postura().brazos(m, t);
		} else if (t != null) {
			float k = t.alza(), q = s.mainArm == HumanoidArm.RIGHT ? 1 : -1;
			m.head.xRot += t.inclina() * k;
			float alto = Math.clamp(m.head.xRot, -1.2F, 1.2F), lado = m.head.yRot;
			ModelPart lleva = q > 0 ? m.rightArm : m.leftArm, otro = q > 0 ? m.leftArm : m.rightArm;
			lleva.setRotation(Mth.lerp(k, -.35F, alto + LLEVA), k * (lado - q * CRUZA), 0);
			otro.setRotation(Mth.lerp(k, otro.xRot, alto + SUJETA), Mth.lerp(k, otro.yRot, lado + q * CRUZA_OTRO), (1 - k) * otro.zRot);
		}
	}
}
