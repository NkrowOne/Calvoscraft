package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * El cuerpo del jefe de la fortaleza: seis modelos esculpidos en Java y una sola entidad del paquete en Bedrock, con el sitio invisible donde se le golpea.
 * Los dibuja herramientas/generar_creeper.py. Lo que hacen lo decide {@link gg.calvos.craft.juego.Fortaleza}.
 */
public final class ReyCreeper {
	public enum Gesto {
		NADA, HINCHA, MAREO, EMBISTE, MUERE
	}

	/** Un bloque son 16 dados de los modelos; lo que miden de más va en la escala. */
	private static final float ESCALA = 0.95F, DADO = ESCALA / 16;
	/** Alturas del centro de cada modelo desde el suelo, en dados, y del cuello, sobre el que cabecea. */
	private static final float PATA = 6, CADERA = 18, CUERPO = 35.5F, CUELLO = 55, CABEZA = 69.5F;
	public static final float ANCHO = 2.7F, ALTO = 5.4F;
	private static final Predicate<ServerPlayer> JAVA = j -> !Adorno.esBedrock(j);

	private final ServerLevel nivel;
	private final double suelo;
	private final Adorno.Figura cabeza, cuerpo;
	private final Adorno.Figura[] patas = new Adorno.Figura[4];
	private final Adorno.Zona zona;
	private final FigurasBedrock.Persona deBedrock;
	private double x, z;
	private float giro, hincha, paso;
	private boolean anda;
	private Gesto gesto = Gesto.NADA;
	private int t;
	/** Cuándo empezó el gesto. */
	private int desde;

	public ReyCreeper(ServerLevel nivel, double x, double suelo, double z) {
		this.nivel = nivel;
		this.suelo = suelo;
		this.x = x;
		this.z = z;
		this.cabeza = this.pieza("cabeza");
		this.cuerpo = this.pieza("cuerpo");
		for (int i = 0; i < 4; i++) {
			this.patas[i] = this.pieza("pata");
		}
		this.zona = new Adorno.Zona(nivel, ANCHO, ALTO, "cc_creeper", JAVA);
		this.deBedrock = new FigurasBedrock.Persona(nivel, "creeper").con("gesto", 0).con("hincha", 0);
		this.colocar();
		this.postura(0);
		nivel.addFreshEntity(this.zona);
		nivel.addFreshEntity(this.deBedrock);
		nivel.addFreshEntity(this.cabeza);
		nivel.addFreshEntity(this.cuerpo);
		for (Adorno.Figura p : this.patas) {
			nivel.addFreshEntity(p);
		}
	}

	private Adorno.Figura pieza(String nombre) {
		Adorno.Figura f = new Adorno.Figura(this.nivel, "creeper/" + nombre, JAVA);
		f.setPosRotInterpolationDuration(3);
		f.setViewRange(4);
		return f;
	}

	public double x() {
		return this.x;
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
	public void llevar(double x, double z, float giro) {
		this.anda = Math.hypot(x - this.x, z - this.z) > 0.01;
		this.x = x;
		this.z = z;
		this.giro = giro;
	}

	/** @param cuanto de 0 a 1 */
	public void hincha(float cuanto) {
		this.hincha = cuanto;
	}

	public void gesto(Gesto g) {
		if (g != this.gesto) {
			this.gesto = g;
			this.desde = this.t;
			this.deBedrock.con("gesto", g.ordinal());
		}
	}

	private void colocar() {
		for (Entity e : this.todas()) {
			e.setPos(this.x, this.suelo, this.z);
			if (e != this.zona) {
				e.setYRot(this.giro);
			}
		}
		this.deBedrock.mirar(this.giro, this.giro, 0);
	}

	private List<Entity> todas() {
		return List.of(this.cabeza, this.cuerpo, this.zona, this.deBedrock, this.patas[0], this.patas[1], this.patas[2], this.patas[3]);
	}

	public void tick() {
		this.t++;
		this.colocar();
		if (this.t % 2 == 0) {
			this.postura(3);
			this.deBedrock.con("hincha", Math.round(this.hincha * 20));
		}
	}

	private void postura(int tics) {
		float s = (float) Math.sin(this.t * 0.9), lento = (float) Math.sin(this.t * 0.12);
		this.paso = this.anda ? Math.min(1, this.paso + 0.25F) : Math.max(0, this.paso - 0.25F);
		// Al hincharse tiembla; al marearse, se tambalea.
		float ancho = 1 + 0.32F * this.hincha + (this.hincha > 0.3F ? 0.03F * s : 0), alto = 1 + 0.12F * this.hincha;
		float ladea = this.gesto == Gesto.MAREO ? 0.16F * (float) Math.sin(this.t * 0.3) : this.gesto == Gesto.MUERE ? Math.min(1.45F, (this.t - this.desde) * 0.09F) : 0;
		float inclina = this.gesto == Gesto.EMBISTE ? 0.38F : this.paso * 0.05F;
		Matrix4f todo = new Matrix4f().scale(ancho, alto, ancho).rotateZ(ladea).rotateX(inclina);
		this.cuerpo.mover(new Transformation(new Matrix4f(todo).translate(0, CUERPO * DADO, 0).scale(ESCALA)), tics);
		float cabecea = this.gesto == Gesto.MAREO ? 0.35F * (float) Math.cos(this.t * 0.3) : 0.05F * lento, gira = this.gesto == Gesto.MAREO ? 0.5F * (float) Math.sin(this.t * 0.3) : 0.1F * (float) Math.sin(this.t * 0.07);
		Matrix4f cuello = new Matrix4f(todo).translate(0, CUELLO * DADO, 0).rotateY(gira).rotateX(cabecea - inclina * 0.7F);
		this.cabeza.mover(new Transformation(new Matrix4f(cuello).translate(0, (CABEZA - CUELLO) * DADO, 0).scale(ESCALA)), tics);
		for (int i = 0; i < 4; i++) {
			float lado = i % 2 == 0 ? 6.4F : -6.4F, frente = i < 2 ? 8 : -8, mueve = this.paso * 0.6F * (float) Math.sin(this.t * 0.55 + (i == 0 || i == 3 ? 0 : Math.PI));
			this.patas[i].mover(new Transformation(new Matrix4f().scale(ancho, 1, ancho).translate(lado * DADO, CADERA * DADO, frente * DADO).rotateX(mueve).translate(0, (PATA - CADERA) * DADO, 0).scale(ESCALA)), tics);
		}
	}

	public void quitar() {
		this.todas().forEach(Entity::discard);
	}
}
