package gg.calvos.craft.ciudad;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * El cuerpo de uno de los tres jefes de la guardia del Rey Creeper: piezas esculpidas en Java, una sola entidad del paquete en Bedrock y el sitio invisible donde se le golpea.
 * Las piezas, las medidas y las posturas salen de herramientas/generar_esbirros.py, que hace los mismos movimientos para Bedrock. Lo que hacen lo decide {@link gg.calvos.craft.juego.Esbirros}.
 */
public final class Esbirro {
	public enum Quien {
		ALCAIDE, SAETERA, VERDUGO;

		private final Traza traza = new Gson().fromJson(TRAZAS.get(this.name().toLowerCase(Locale.ROOT)), Traza.class);

		/** Su nombre en el paquete de Bedrock. */
		public String tipo() {
			return "esbirro_" + this.name().toLowerCase(Locale.ROOT);
		}

		public float ancho() {
			return this.traza.ancho;
		}

		public float alto() {
			return this.traza.alto;
		}

		public static Quien de(String tipo) {
			return valueOf(tipo.substring(8).toUpperCase(Locale.ROOT));
		}
	}

	/** En el orden de generar_esbirros.py. */
	public enum Gesto {
		NADA, ALZA, BAJA, ABRE, GIRA, TAJA, CUBRE, APUNTA, LLUVIA, MAREO, MUERE
	}

	private static final class Traza {
		float escala, ancho, alto;
		List<Trozo> piezas;
		/** Por gesto y pieza, sus tres grados. */
		float[][][] gestos;
		/** Por gesto: cuánto levanta la cara la figura entera, cuánto vuelca, cuánto sube y si se tambalea. */
		float[][] cuerpo;
	}

	/** Medidas en píxeles, con la cara hacia z negativa. @param de la pieza de la que cuelga, o -1; @param eje dónde está la articulación, desde la de esa pieza; @param centro del dibujo, desde la suya */
	private record Trozo(String modelo, String papel, int de, float[] eje, float[] centro) {
	}

	private static final JsonObject TRAZAS = Boceto.json("esbirros.json");
	private static final Predicate<ServerPlayer> JAVA = j -> !Adorno.esBedrock(j);
	private static final int CADA = 2, SUAVE = 3;
	private static final float DEPRISA = 0.36F;

	private final Quien quien;
	private final Traza traza;
	private final List<Adorno.Figura> piezas = new ArrayList<>();
	private final Adorno.Zona zona;
	private final FigurasBedrock.Persona deBedrock;
	private final float[][] grados;
	private final float[] cuerpo = new float[4];
	private double x, y, z;
	private float giro, anda, fase;
	private boolean seMueve;
	private Gesto gesto = Gesto.NADA;
	private int t;

	public Esbirro(ServerLevel nivel, Quien quien, double x, double y, double z) {
		this.quien = quien;
		this.traza = quien.traza;
		this.x = x;
		this.y = y;
		this.z = z;
		this.grados = new float[this.traza.piezas.size()][];
		for (int i = 0; i < this.grados.length; i++) {
			this.grados[i] = this.traza.gestos[0][i].clone();
			Adorno.Figura f = new Adorno.Figura(nivel, this.traza.piezas.get(i).modelo, JAVA);
			f.setPosRotInterpolationDuration(SUAVE);
			f.setViewRange(5);
			this.piezas.add(f);
		}
		this.zona = new Adorno.Zona(nivel, this.traza.ancho, this.traza.alto, "cc_esbirro", JAVA);
		this.deBedrock = new FigurasBedrock.Persona(nivel, quien.tipo()).con("gesto", 0);
		this.colocar();
		this.posar(0);
		this.todas().forEach(nivel::addFreshEntity);
	}

	private List<Entity> todas() {
		List<Entity> l = new ArrayList<>(this.piezas);
		l.add(this.zona);
		l.add(this.deBedrock);
		return l;
	}

	public Quien quien() {
		return this.quien;
	}

	public double x() {
		return this.x;
	}

	public double y() {
		return this.y;
	}

	public double z() {
		return this.z;
	}

	/** De quién son sus golpes, para el juego. */
	public LivingEntity autor() {
		return this.deBedrock;
	}

	/** Lo que ocupa. */
	public AABB caja() {
		return this.zona.getBoundingBox();
	}

	public boolean es(Entity e) {
		return e == this.zona || e == this.deBedrock;
	}

	/** @param giro en grados, como el de un jugador */
	public void llevar(double x, double y, double z, float giro) {
		this.seMueve = Math.hypot(x - this.x, z - this.z) > 0.01;
		this.x = x;
		this.y = y;
		this.z = z;
		this.giro = giro;
	}

	public void gesto(Gesto g) {
		if (g != this.gesto) {
			this.gesto = g;
			this.deBedrock.con("gesto", g.ordinal());
		}
	}

	private void colocar() {
		for (Entity e : this.todas()) {
			e.setPos(this.x, this.y, this.z);
			if (e != this.zona) {
				e.setYRot(this.giro);
			}
		}
		this.deBedrock.mirar(this.giro, this.giro, 0);
	}

	/** Una vez por tic. */
	public void tick() {
		this.t++;
		this.colocar();
		this.anda += ((this.seMueve ? 1 : 0) - this.anda) * 0.25F;
		this.fase += 0.42F;
		float[][] va = this.traza.gestos[this.gesto.ordinal()];
		for (int i = 0; i < va.length; i++) {
			acercar(this.grados[i], va[i]);
		}
		acercar(this.cuerpo, this.traza.cuerpo[this.gesto.ordinal()]);
		if (this.t % CADA == 0) {
			this.posar(SUAVE);
		}
	}

	private static void acercar(float[] que, float[] a) {
		for (int k = 0; k < que.length; k++) {
			que[k] += (a[k] - que[k]) * DEPRISA;
		}
	}

	private static float rad(float grados) {
		return grados * Mth.DEG_TO_RAD;
	}

	/** Aquí la cara está en z positiva: el juego da media vuelta a los modelos flotantes. Por eso la x, la z y los giros sobre ellas van al revés que en el generador. */
	private void posar(int tics) {
		float s = this.traza.escala, d = s / 16, paso = this.anda * Mth.sin(this.fase), onda = this.cuerpo[3] * Mth.sin(this.t * 0.26F), respira = 1.5F * Mth.sin(this.t * 0.087F);
		Matrix4f todo = new Matrix4f().translate(0, (this.cuerpo[2] + this.anda * 0.6F * Math.abs(Mth.sin(this.fase))) * d, 0).rotateX(-rad(this.cuerpo[0])).rotateZ(-rad(this.cuerpo[1]));
		Matrix4f[] puestas = new Matrix4f[this.grados.length];
		for (int i = 0; i < puestas.length; i++) {
			Trozo q = this.traza.piezas.get(i);
			float gx = this.grados[i][0], gy = this.grados[i][1], gz = this.grados[i][2];
			switch (q.papel) {
				case "pierna0" -> gx += 26 * paso;
				case "pierna1" -> gx -= 26 * paso;
				case "derecho" -> gx += respira - 7 * paso;
				case "izquierdo" -> gx += 7 * paso - respira;
				case "torso" -> {
					gy += 5 * paso;
					gz += 6 * onda;
				}
				case "cabeza" -> {
					gy += 4 * Mth.sin(this.t * 0.052F) + 16 * onda;
					gx += this.cuerpo[3] * 8 * Mth.cos(this.t * 0.26F);
				}
				default -> {
				}
			}
			Matrix4f m = puestas[i] = new Matrix4f(q.de < 0 ? todo : puestas[q.de]).translate(-q.eje[0] * d, q.eje[1] * d, -q.eje[2] * d).rotateY(rad(gy)).rotateX(-rad(gx)).rotateZ(-rad(gz));
			this.piezas.get(i).mover(new Transformation(new Matrix4f(m).translate(-q.centro[0] * d, q.centro[1] * d, -q.centro[2] * d).scale(s)), tics);
		}
	}

	public void quitar() {
		this.todas().forEach(Entity::discard);
	}
}
