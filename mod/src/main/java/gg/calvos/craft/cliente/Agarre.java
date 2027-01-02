package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Acordeon;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Percusion;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Cómo se sujetan la percusión, la bocina y el acordeón mientras se tocan. Cada pieza va por su lado: un palillo en cada mano, una maraca en cada una, el triángulo colgando y su baqueta aparte.
 * Los brazos van a donde se golpea y las piezas salen de las manos. Quien toca las ve seguir a su ratón ({@link Golpeo}); los demás, dar cada golpe cuando lo oyen.
 * Las medidas de fuera son las de {@link Postura}: píxeles desde el cuello, x hacia su izquierda, y hacia abajo y z hacia atrás. Las de quien toca, bloques desde los ojos: x a la derecha, y hacia arriba.
 * Las piezas están en herramientas/generar_armas.py, con el origen por donde se cogen y la punta hacia arriba.
 */
enum Agarre {
	TAMBOR("tambor_1", "tambor_2", "tambor_3"), MARACAS("maracas_1", "maracas_2"), PANDERETA("pandereta"), TRIANGULO("triangulo_1", "triangulo_2"),
	CASTANUELAS("castanuelas_1"), CENCERRO("cencerro"), SILBATO("silbato"), BOCINA("bocina_1", "bocina_2"), ACORDEON("acordeon_1", "acordeon_2", "acordeon_3");

	private static final RenderStateDataKey<Paso> PASO = RenderStateDataKey.create(() -> "calvoscraft:agarre");
	private static final Map<Integer, Manejo> TOCAN = new ConcurrentHashMap<>();
	/** Los pliegues del fuelle del acordeón. De su escultura: lo que mide cada uno de ancho y de alto desde el medio, y dónde acaba cada caja. */
	private static final int PLIEGUES = 9;
	private static final float ANCHO = 3, ALTO = 8.5F, CAJA = 6;
	/** Dónde lleva el acordeón la caja de las teclas, que no se mueve, y su escala. */
	private static final Vector3fc TECLAS = new Vector3f(-1.5F, 6.4F, -5.2F);
	private static final float ACORDEON_PUESTO = .5F;
	private final ItemStack[] piezas;

	/**
	 * Un instante, para quien lo dibuja.
	 *
	 * @param alza de 0, abajo, a 1, tocando
	 * @param derecha dónde está cada mano, y lo mismo la izquierda: 0, levantada, y 1, dando el golpe; en lo que se agita, de -1, arriba, a 1, abajo
	 * @param mia lo mismo para quien toca, que sigue a su ratón, y suya, la izquierda
	 * @param golpe lo que queda del último, de 1 a 0; @param oscila lo que se balancea lo que cuelga, en radianes
	 * @param sopla si suena el silbato, la bocina o el acordeón, de 0 a 1; @param aguda lo aguda que es la nota
	 * @param fase para mecerse; @param tiembla el redoble; @param abierto lo que está el fuelle del acordeón, de 0 a 1
	 */
	private record Paso(Agarre agarre, float alza, float derecha, float izquierda, float mia, float suya, float golpe, float oscila, float sopla, float aguda, float fase, float tiembla, float abierto, ItemStackRenderState[] piezas) {
	}

	/** El golpe de una mano. @param donde 1 abajo y -1 arriba */
	private record Golpe(long cuando, float donde, float fuerza) {
		private static final Golpe NADA = new Golpe(0, 0, 0);
	}

	private static final class Manejo {
		/** En milésimas: lo que tarda en llegar, en levantarse y en pararse lo que se agita. */
		private static final float LLEGA = 30, VUELVE = 95, AGITA = 260;
		private final ItemStackRenderState[] piezas = {new ItemStackRenderState(), new ItemStackRenderState(), new ItemStackRenderState()};
		private Timbre timbre;
		private float alza, sopla, aguda, fase, viva, oscila, corre, tiembla, abierto = .25F;
		private final float[] esta = new float[2];
		private volatile Golpe derecha = Golpe.NADA, izquierda = Golpe.NADA;
		private volatile boolean redobla, suena;
		private volatile float nota = 67;
		private volatile int dados;
		private int vistos;
		private long visto;

		private void golpe(Agarre a, int cual, float fuerza) {
			long ahora = Solista.ahora();
			this.redobla = cual == Percusion.REDOBLE;
			if (cual > Percusion.AMBOS) {
				return;
			}
			boolean abajo = cual != Percusion.ARRIBA, arriba = cual != Percusion.ABAJO, dos = abajo && arriba;
			float brio = .5F + .5F * fuerza;
			switch (a) {
				case TAMBOR, CASTANUELAS -> {
					// En las castañuelas, la grave va en la izquierda.
					if (a == TAMBOR ? abajo : arriba) {
						this.derecha = new Golpe(ahora, 1, fuerza);
					}
					if (a == TAMBOR ? arriba : abajo) {
						this.izquierda = new Golpe(ahora, 1, fuerza);
					}
				}
				case MARACAS -> {
					this.derecha = new Golpe(ahora, abajo ? brio : -brio, fuerza);
					this.izquierda = new Golpe(ahora, dos || arriba ? brio : -brio, fuerza);
				}
				case PANDERETA -> {
					if (dos) {
						this.izquierda = new Golpe(ahora, 1, fuerza);
					}
					this.derecha = new Golpe(ahora, dos ? .5F : abajo ? brio : -brio, fuerza);
				}
				default -> this.derecha = new Golpe(ahora, abajo ? brio : -brio, fuerza);
			}
			this.dados++;
		}

		/** @param t lo que toca, o null si ha dejado de tocar @return null si ya lo ha bajado */
		private Paso paso(Timbre t, Avatar quien) {
			long ahora = Solista.ahora();
			float dt = Math.clamp(ahora - this.visto, 0, 100) / 1000F;
			this.visto = ahora;
			if (t != null) {
				this.timbre = t;
			} else if (this.timbre != Manos.timbre(quien.getMainHandItem())) {
				this.alza = 0;
			}
			this.alza = Math.clamp(this.alza + (t != null ? dt / .16F : -dt / .2F), 0, 1);
			Agarre a = this.timbre == null ? null : de(this.timbre);
			if (this.alza <= 0 || a == null) {
				return null;
			}
			boolean toca = t != null;
			Golpe d = this.derecha, i = this.izquierda, u = d.cuando > i.cuando ? d : i;
			this.sigue(0, a, d, ahora, dt);
			this.sigue(1, a, i, ahora, dt);
			this.tiembla = hacia(this.tiembla, toca && this.redobla ? 1 : 0, dt, .04F);
			this.sopla = hacia(this.sopla, toca && this.suena ? 1 : 0, dt, .035F);
			this.aguda = hacia(this.aguda, (this.nota - 67) / 12, dt, .1F);
			Acordeon fuelle = a == ACORDEON ? Orquesta.acordeon(quien) : null;
			this.abierto = hacia(this.abierto, fuelle == null ? this.abierto : fuelle.abierto(), dt, .05F);
			this.viva = hacia(this.viva, ahora - u.cuando < 900 || this.suena || this.redobla ? 1 : 0, dt, .5F);
			this.fase += dt * (.5F + 1.6F * this.viva);
			// Lo que cuelga recibe un empujón con cada golpe y se balancea hasta pararse.
			if (this.vistos != this.dados) {
				this.vistos = this.dados;
				this.corre += (u.donde < 0 ? -1 : 1) * (.5F + 1.1F * u.fuerza);
			}
			for (int k = 0; k < 4; k++) {
				this.corre += (-80 * this.oscila - 2.4F * this.corre) * dt / 4;
				this.oscila += this.corre * dt / 4;
			}
			float mia = this.esta[0], suya = this.esta[1];
			if (quien == Minecraft.getInstance().player && Solista.conGolpes()) {
				float m = Golpeo.mano(), abajo = (1 + m) / 2, arriba = 1 - abajo;
				switch (a) {
					// El ratón acerca el palillo, y el golpe hace el resto.
					case TAMBOR -> {
						mia = Math.max(mia, .7F * abajo);
						suya = Math.max(suya, .7F * arriba);
					}
					case CASTANUELAS -> {
						mia = Math.max(mia, .75F * arriba * arriba * arriba);
						suya = Math.max(suya, .75F * abajo * abajo * abajo);
					}
					case MARACAS -> {
						mia = .85F * m + .3F * mia;
						suya = -.85F * m + .3F * suya;
					}
					case PANDERETA, CENCERRO, TRIANGULO -> mia = .85F * m + .3F * mia;
					default -> {
					}
				}
			}
			for (int k = 0; k < a.piezas.length; k++) {
				Minecraft.getInstance().getItemModelResolver().updateForLiving(this.piezas[k], a.piezas[k], ItemDisplayContext.NONE, quien);
			}
			return new Paso(a, this.alza * this.alza * (3 - 2 * this.alza), this.esta[0], this.esta[1], mia, suya, u.fuerza * (float) Math.exp(-(ahora - u.cuando) / 110F), this.oscila, this.sopla, this.aguda, this.fase,
				this.tiembla * Mth.sin(ahora % 100000 / 1000F * 60), this.abierto, this.piezas);
		}

		private void sigue(int m, Agarre a, Golpe g, long ahora, float dt) {
			float hace = ahora - g.cuando;
			boolean choca = a == TAMBOR || a == CASTANUELAS || a == PANDERETA && m == 1;
			// Cuanto más fuerte ha dado, más alto vuelve.
			float va = !choca ? g.donde * (float) Math.exp(-hace / AGITA) : g.cuando == 0 ? .35F : hace < LLEGA ? 1 : 1 - (1 - (float) Math.exp(-(hace - LLEGA) / VUELVE)) * (.6F + .4F * g.fuerza);
			this.esta[m] = hacia(this.esta[m], va, dt, choca ? .012F : .03F);
		}

		private static float hacia(float x, float va, float dt, float tarda) {
			return x + (va - x) * (1 - (float) Math.exp(-dt / tarda));
		}
	}

	/** Donde se dibujan las piezas. @param unidad las que hay en un bloque */
	private record Lienzo(PoseStack pose, SubmitNodeCollector salida, int luz, int borde, ItemStackRenderState[] piezas, float unidad) {
		/**
		 * @param coge dónde queda el punto por el que se coge, y x, y, z, cuál es en la escultura
		 * @param arriba hacia dónde apunta; @param frente hacia dónde mira
		 */
		private void pon(int cual, Vector3fc coge, Vector3fc arriba, Vector3fc frente, float ancho, float alto, float fondo, float x, float y, float z) {
			Vector3f v = new Vector3f(arriba).normalize(), f = new Vector3f(frente);
			f.fma(-f.dot(v), v).normalize().negate();
			this.pose.pushPose();
			this.pose.translate(coge.x(), coge.y(), coge.z());
			this.pose.rotate(new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(v).cross(f), v, f)));
			this.pose.scale(ancho * this.unidad, alto * this.unidad, fondo * this.unidad);
			this.pose.translate(-x / 16, -y / 16, -z / 16);
			this.piezas[cual].submit(this.pose, this.salida, this.luz, OverlayTexture.NO_OVERLAY, this.borde);
			this.pose.popPose();
		}

		private void pon(int cual, Vector3fc coge, Vector3fc arriba, Vector3fc frente, float escala, float y) {
			this.pon(cual, coge, arriba, frente, escala, escala, escala, 0, y, 0);
		}

		/** El acordeón: la caja de las teclas está quieta, y el fuelle se abre en abanico, más por arriba. @param teclas dónde acaba esa caja; @param derecha, arriba y detras hacia dónde van las suyas */
		private void acordeon(Vector3fc teclas, Vector3fc derecha, Vector3fc arriba, Vector3fc detras, float escala, float abierto) {
			float gira = gira(abierto), radio = largo(abierto) / gira, mide = escala * this.unidad / 16;
			Vector3f delante = new Vector3f(detras).negate();
			this.pon(0, teclas, arriba, delante, escala, escala, escala, CAJA, 0, 0);
			for (int k = 0; k <= PLIEGUES; k++) {
				float a = k == PLIEGUES ? gira : gira * (k + .5F) / PLIEGUES;
				Vector3f donde = new Vector3f(teclas).fma(-radio * Mth.sin(a) * mide, derecha).fma(radio * (Mth.cos(a) - 1) * mide, arriba), sube = new Vector3f(arriba).mul(Mth.cos(a)).fma(-Mth.sin(a), derecha);
				if (k == PLIEGUES) {
					this.pon(1, donde, sube, delante, escala, escala, escala, -CAJA, 0, 0);
				} else {
					this.pon(2, donde, sube, delante, escala * (radio + ALTO) * gira / PLIEGUES / ANCHO, escala, escala, 0, 0, 0);
				}
			}
		}
	}

	/** Lo que gira el fuelle del acordeón de una caja a la otra, en radianes, y lo que mide por el medio. */
	private static float gira(float abierto) {
		return Mth.lerp(abierto, .06F, .62F);
	}

	private static float largo(float abierto) {
		return Mth.lerp(abierto, 9.5F, 20);
	}

	Agarre(String... modelos) {
		this.piezas = new ItemStack[modelos.length];
		for (int i = 0; i < modelos.length; i++) {
			this.piezas[i] = new ItemStack(Items.STICK);
			this.piezas[i].set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "arma/" + modelos[i]));
		}
	}

	/** @return null si se sujeta de otra manera ({@link Postura}) */
	static Agarre de(Timbre t) {
		return switch (t.clave()) {
			case "tambor" -> TAMBOR;
			case "maracas" -> MARACAS;
			case "pandereta" -> PANDERETA;
			case "triangulo" -> TRIANGULO;
			case "castanuelas" -> CASTANUELAS;
			case "cencerro" -> CENCERRO;
			case "silbato" -> SILBATO;
			case "bocina" -> BOCINA;
			case "acordeon" -> ACORDEON;
			default -> null;
		};
	}

	/** Lo que hace con el instrumento quien lo toca, cuando se oye. */
	static void oye(int quien, Timbre t, byte que, int nota, float fuerza) {
		if (TOCAN.size() > 60) {
			TOCAN.clear();
		}
		Agarre a = de(t);
		Manejo m = TOCAN.computeIfAbsent(quien, k -> new Manejo());
		if (que == Instrumento.CALLA || que == Instrumento.SUELTA && a != ACORDEON) {
			m.suena = m.redobla = false;
		} else if (que == Instrumento.NOTA && t.izquierda(nota)) {
			m.izquierda = new Golpe(Solista.ahora(), 1, fuerza);
		} else if (que == Instrumento.NOTA && a == ACORDEON) {
			if (!m.suena || m.nota != nota) {
				m.derecha = new Golpe(Solista.ahora(), 1, fuerza);
			}
			m.suena = true;
			m.nota = nota;
		} else if (que == Instrumento.NOTA && (a == SILBATO || a == BOCINA)) {
			m.suena = true;
			m.nota = a == BOCINA ? nota : 60 + 14 * fuerza;
		} else if (que == Instrumento.NOTA) {
			m.golpe(a, nota, fuerza);
		}
	}

	// ---- Desde fuera ----

	/** @param toca lo que está tocando, o null @return si va así, o lo está bajando */
	static boolean preparar(Avatar quien, AvatarRenderState s, Timbre toca) {
		boolean suya = toca != null && de(toca) != null;
		Manejo m = suya ? TOCAN.computeIfAbsent(quien.getId(), k -> new Manejo()) : TOCAN.get(quien.getId());
		if (m != null && toca != null && !suya) {
			m.alza = 0;
		}
		Paso p = m == null || m.timbre == null && !suya ? null : m.paso(suya ? toca : null, quien);
		s.setData(PASO, p);
		if (p == null) {
			return false;
		}
		// El cuerpo gira con la cabeza, y las manos quedan delante de ella.
		s.bodyRot += s.yRot * p.alza;
		s.yRot *= 1 - p.alza;
		return true;
	}

	/** Adónde va cada mano. @return false si ese brazo va suelto */
	private boolean mano(Paso p, boolean izquierda, Vector3f a) {
		float h = izquierda ? p.izquierda : p.derecha, mece = Mth.sin(p.fase * 1.5F);
		switch (this) {
			case TAMBOR -> a.set(-5.9F, Mth.lerp(h, 5.4F, 8.2F) - .7F * Math.abs(p.tiembla), -8);
			case MARACAS -> a.set(-6.1F, 5.4F + 2.4F * h, -8.8F);
			case PANDERETA -> {
				if (izquierda) {
					a.set(Mth.lerp(h, -4.4F, 2.1F), 4.7F, -9);
				} else {
					a.set(-3.1F + 1.3F * h + .5F * p.tiembla, 7.4F, -8.1F);
				}
			}
			case TRIANGULO -> {
				if (izquierda) {
					a.set(-2.2F, .9F + .2F * mece, -9.6F);
				} else {
					a.set(-2.9F, 7.7F + 1.1F * h, -8);
				}
			}
			case CASTANUELAS -> a.set(-5.4F, 3 + (izquierda ? -2.3F : 2.3F) * mece - .5F * h, -9.6F);
			case CENCERRO -> {
				a.set(-5, 6.4F + 1.5F * h, -9);
				return !izquierda;
			}
			case SILBATO -> {
				a.set(-1.4F, .2F, -9);
				return !izquierda;
			}
			case BOCINA -> {
				a.set(-4.6F, 6 - .8F * p.sopla - .6F * p.aguda, -8.9F);
				return !izquierda;
			}
			case ACORDEON -> {
				if (izquierda) {
					// Va con su caja, metida por la correa.
					float g = gira(p.abierto), r = largo(p.abierto) / g, mide = ACORDEON_PUESTO;
					a.set(TECLAS).add((r * Mth.sin(g) + 5 * Mth.cos(g)) * mide, (r * (1 - Mth.cos(g)) + 5 * Mth.sin(g)) * mide, -2.6F + .25F * h);
					a.x = -a.x;
				} else {
					// Las notas agudas están abajo.
					a.set(TECLAS).add(-3.2F, .5F + 2.4F * Math.clamp(p.aguda, -1, 1.5F), -3.4F + .3F * h);
				}
			}
		}
		if (izquierda) {
			a.x = -a.x;
		}
		return true;
	}

	/** @return si los ha puesto */
	static boolean brazos(PlayerModel m, AvatarRenderState s) {
		Paso p = s.getData(PASO);
		if (p == null) {
			return false;
		}
		m.head.xRot += p.alza * .06F * p.golpe;
		for (int k = 0; k < 2; k++) {
			Vector3f a = new Vector3f();
			if (p.agarre.mano(p, k == 1, a)) {
				ModelPart brazo = k == 1 ? m.leftArm : m.rightArm;
				pasa(p.agarre == SILBATO ? m.head : m.body, a).sub(brazo.x, brazo.y, brazo.z).normalize();
				brazo.setRotation(Mth.lerp(p.alza, brazo.xRot, -(float) Math.acos(a.y)), Mth.rotLerpRad(p.alza, brazo.yRot, (float) Math.atan2(-a.x, -a.z)), (1 - p.alza) * brazo.zRot);
			}
		}
		return true;
	}

	/** De la parte de la figura en la que está a la figura entera. */
	private static Vector3f pasa(ModelPart de, Vector3f p) {
		return gira(de, p).add(de.x, de.y, de.z);
	}

	private static Vector3f gira(ModelPart de, Vector3f v) {
		return v.rotate(new Quaternionf().rotationZYX(de.zRot, de.yRot, de.xRot));
	}

	private static Vector3f v(float x, float y, float z) {
		return new Vector3f(x, y, z);
	}

	/** Como lo ven los demás. @return si ya no hay que dibujar lo que lleva en la mano */
	static boolean pintar(AvatarRenderState s, PlayerModel m, boolean derecha, PoseStack pose, SubmitNodeCollector salida, int luz) {
		Paso p = s.getData(PASO);
		if (p == null) {
			return false;
		}
		if (derecha) {
			pose.pushPose();
			m.root().translateAndRotate(pose);
			pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
			p.agarre.fuera(new Lienzo(pose, salida, luz, s.outlineColor, p.piezas, 16), m, p);
			pose.popPose();
		}
		return true;
	}

	/** La palma de una mano, según está el brazo. @param largo a cuántos píxeles del hombro */
	private static Vector3f palma(PlayerModel m, boolean izquierda, float largo) {
		return pasa(izquierda ? m.leftArm : m.rightArm, v(izquierda ? 1 : -1, largo, 0));
	}

	private void fuera(Lienzo l, PlayerModel m, Paso p) {
		Vector3f d = palma(m, false, 9.6F), i = palma(m, true, 9.6F);
		ModelPart c = m.body;
		float cae = 6 * (1 - p.alza);
		switch (this) {
			case TAMBOR -> {
				l.pon(0, pasa(c, v(0, 10.4F + cae + .25F * p.golpe, -7.6F)), gira(c, v(0, -1, -.05F)), gira(c, v(0, 0, -1)), .54F, 6.1F);
				l.pon(2, pasa(c, v(0, cae, 0)), gira(c, v(0, -1, 0)), gira(c, v(0, 0, -1)), .5F, 0);
				for (int k = 0; k < 2; k++) {
					float h = k == 0 ? p.derecha : p.izquierda, q = k == 0 ? -1 : 1;
					Vector3f mano = k == 0 ? d : i, punta = pasa(c, v(q * Mth.lerp(h, 2.4F, 1), Mth.lerp(h, 3.2F, 10.1F) - Math.abs(p.tiembla) * (k == 0 ? 1.2F : .5F) + cae, Mth.lerp(h, -11, -9)));
					l.pon(1, mano, punta.sub(mano), v(0, 0, -1), .46F, 0);
				}
			}
			case MARACAS -> {
				for (int k = 0; k < 2; k++) {
					float g = Mth.DEG_TO_RAD * (32 + 26 * (k == 0 ? p.derecha : p.izquierda)), q = k == 0 ? -1 : 1;
					l.pon(k, k == 0 ? d : i, gira(c, v(-q * .12F, -Mth.cos(g), -Mth.sin(g))), gira(c, v(q * .5F, 0, -1)), .42F, 0);
				}
			}
			case PANDERETA -> {
				float g = Mth.DEG_TO_RAD * (28 - 24 * p.derecha - 10 * p.tiembla);
				l.pon(0, d, gira(c, v(.12F + .1F * p.derecha, -1, -.12F)), gira(c, v(Mth.cos(g), 0, -Mth.sin(g))), .39F, -9.6F);
			}
			case TRIANGULO -> {
				Vector3f cuelga = gira(c, v(Mth.sin(p.oscila), -Mth.cos(p.oscila), 0));
				Vector3f arriba = i.add(0, 1.4F, 0);
				l.pon(0, arriba, cuelga, gira(c, v(0, 0, -1)), .42F, 15.6F);
				float baja = p.derecha;
				Vector3f punta = new Vector3f(arriba).add(gira(c, v(Mth.lerp(Math.max(0, -baja), -.6F, 1.4F), 8.1F + (baja > 0 ? 1.1F : 1.6F) * baja, -.7F)));
				l.pon(1, d, punta.sub(d), v(0, 0, -1), .48F, 0);
			}
			case CASTANUELAS -> {
				for (int k = 0; k < 2; k++) {
					float h = k == 0 ? Math.max(p.derecha, Math.abs(p.tiembla)) : p.izquierda, abre = Mth.DEG_TO_RAD * 24 * (1 - h);
					Vector3f mano = palma(m, k == 1, 10.4F);
					for (int lado = -1; lado <= 1; lado += 2) {
						// Las dos conchas cuelgan del mismo cordón y se cierran una contra otra.
						l.pon(0, mano, gira(c, v(0, -Mth.cos(abre), lado * Mth.sin(abre))), gira(c, v(0, 0, lado)), .44F, 0);
					}
				}
			}
			case CENCERRO -> {
				float g = .5F * p.derecha + .5F * p.oscila;
				l.pon(0, d, gira(c, v(0, -Mth.cos(g), Mth.sin(g))), gira(c, v(0, 0, -1)), .42F, 11.6F);
			}
			case SILBATO -> l.pon(0, pasa(m.head, v(0, -1.9F, -4.2F)), gira(m.head, v(0, -1, 0)), gira(m.head, v(1, 0, 0)), .34F, .34F, .34F, -8, 1.8F, 0);
			case BOCINA -> {
				Vector3f sale = gira(c, v(.16F, -.42F - .2F * p.aguda, -.89F));
				Vector3f pera = palma(m, false, 11);
				l.pon(0, pera, sale, gira(c, v(0, 0, -1)), .42F, -9.8F);
				l.pon(1, pera, sale, gira(c, v(0, 0, -1)), .42F * (1 - .28F * p.sopla), .42F * (1 + .06F * p.sopla), .42F * (1 - .28F * p.sopla), 0, -9.8F, 0);
			}
			case ACORDEON -> l.acordeon(pasa(c, new Vector3f(TECLAS).add(0, cae, 0)), gira(c, v(-1, 0, 0)), gira(c, v(0, -1, 0)), gira(c, v(0, 0, 1)), ACORDEON_PUESTO, p.abierto);
		}
	}

	// ---- Quien toca ----

	/** @param quita de 0 a 1, lo que falta para tenerlo en la mano */
	static boolean enPrimeraPersona(AvatarRenderState s, boolean principal, float quita, PoseStack pose, SubmitNodeCollector salida, int luz) {
		Paso p = s.getData(PASO);
		if (p == null) {
			return false;
		}
		if (principal) {
			pose.pushPose();
			// Si ya lo tenía en alto, un clic más no lo baja.
			pose.translate(0, -(.5F + .6F * quita) * (1 - p.alza), 0);
			p.agarre.mio(new Lienzo(pose, salida, luz, 0, p.piezas, 1), p);
			pose.popPose();
		}
		return true;
	}

	private void mio(Lienzo l, Paso p) {
		switch (this) {
			case TAMBOR -> {
				Vector3f centro = v(.74F, -.5F - .012F * p.golpe, -1.12F);
				l.pon(0, centro, v(-.05F, .96F, .27F), v(0, 0, 1), .6F, 6.1F);
				for (int k = 0; k < 2; k++) {
					float h = k == 0 ? p.mia : p.suya, q = k == 0 ? 1 : -1, t = Math.abs(p.tiembla) * (k == 0 ? .05F : .02F);
					Vector3f mano = new Vector3f(centro).add(q * .37F, Mth.lerp(h, .12F, .02F), .38F), punta = new Vector3f(centro).add(q * Mth.lerp(h, .12F, .05F), Mth.lerp(h, .32F, .025F) + t, Mth.lerp(h, .02F, -.02F));
					l.pon(1, mano, punta.sub(mano), v(0, 0, 1), .58F, 0);
				}
			}
			case MARACAS -> {
				for (int k = 0; k < 2; k++) {
					float h = k == 0 ? p.mia : p.suya, q = k == 0 ? 1 : -1, g = .3F + .38F * h;
					l.pon(k, v(q * .9F, -.62F - .07F * h, -1), v(-q * .14F, Mth.cos(g), -Mth.sin(g)), v(-q * .3F, 0, 1), .5F, 0);
				}
			}
			case PANDERETA -> {
				float h = p.mia + .25F * p.tiembla, g = .5F - .34F * h;
				l.pon(0, v(.84F - .03F * h, -.62F - .05F * h, -1.05F + .05F * p.golpe), v(-.1F, 1, -.1F - .12F * h), v(-Mth.sin(g), 0, Mth.cos(g)), .42F, -9.6F);
			}
			case TRIANGULO -> {
				Vector3f arriba = v(.84F, .1F, -1);
				l.pon(0, arriba, v(Mth.sin(p.oscila), Mth.cos(p.oscila), 0), v(-.25F, 0, 1), .42F, 15.6F);
				Vector3f mano = v(1.12F, -.52F - .05F * p.mia, -.72F), punta = new Vector3f(arriba).add(.02F - .05F * p.mia, -.46F - .085F * p.mia, .04F);
				l.pon(1, mano, punta.sub(mano), v(0, 0, 1), .56F, 0);
			}
			case CASTANUELAS -> {
				for (int k = 0; k < 2; k++) {
					float h = k == 0 ? Math.max(p.mia, Math.abs(p.tiembla)) : p.suya, q = k == 0 ? 1 : -1, abre = .6F * (1 - h);
					// Ladeadas, para que se vea cómo se cierran.
					Quaternionf vuelta = new Quaternionf().rotationY(-q * 1.2F);
					for (int lado = -1; lado <= 1; lado += 2) {
						l.pon(0, v(q * .82F, -.27F - .03F * h, -1), v(0, Mth.cos(abre), lado * Mth.sin(abre)).rotate(vuelta), v(0, 0, -lado).rotate(vuelta), .5F, 0);
					}
				}
			}
			case CENCERRO -> {
				float g = .5F * p.mia + .5F * p.oscila;
				l.pon(0, v(.8F, -.08F - .07F * p.mia, -1.05F), v(-.1F, Mth.cos(g), Mth.sin(g)), v(-.3F, 0, 1), .44F, 11.6F);
			}
			case SILBATO -> l.pon(0, v(.62F, -.46F + .006F * p.sopla * Mth.sin(p.fase * 40), -.8F), v(-.15F, 1, .2F), v(-1, 0, -.25F), .42F, 0);
			case BOCINA -> {
				Vector3f pera = v(.98F, -.6F + .03F * p.sopla, -1), sale = v(-.2F, .66F + .12F * p.aguda, -.72F);
				l.pon(0, pera, sale, v(0, 0, 1), .46F, -9.8F);
				l.pon(1, pera, sale, v(0, 0, 1), .46F * (1 - .28F * p.sopla), .46F * (1 + .06F * p.sopla), .46F * (1 - .28F * p.sopla), 0, -9.8F, 0);
			}
			case ACORDEON -> {
				// Visto desde arriba, como lo ve quien lo lleva colgado.
				float cae = .72F + .008F * p.sopla * Mth.sin(p.fase * 2);
				l.acordeon(v(.2F + .16F * p.abierto, -.74F, -1.12F), v(1, 0, 0), v(0, Mth.cos(cae), Mth.sin(cae)), v(0, -Mth.sin(cae), Mth.cos(cae)), .56F, p.abierto);
			}
		}
	}
}
