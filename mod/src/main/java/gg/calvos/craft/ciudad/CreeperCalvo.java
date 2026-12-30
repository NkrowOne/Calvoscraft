package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;

/**
 * El cuerpo del jefe de «La barbería» y el de sus peluquines: seis modelos esculpidos en Java y una sola entidad del paquete en Bedrock, con el sitio invisible donde se les golpea.
 * Los dibuja herramientas/generar_creeper.py. Lo que hacen lo decide {@link gg.calvos.craft.juego.Barberia}.
 */
public final class CreeperCalvo {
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
	private final List<Adorno.Figura> puestos = new ArrayList<>();
	private double x, z;
	private float giro, hincha, paso;
	private boolean anda;
	private Gesto gesto = Gesto.NADA;
	private int t;

	public CreeperCalvo(ServerLevel nivel, double x, double suelo, double z) {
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
		this.deBedrock = new FigurasBedrock.Persona(nivel, "creeper").con("gesto", 0).con("hincha", 0).con("pelucas", 0);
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
			this.deBedrock.con("gesto", g.ordinal());
		}
	}

	/** Un peluquín que ha llegado hasta su cabeza y se le queda puesto, unos encima de otros. */
	public void ponerse(String peluquin) {
		if (this.puestos.size() < 4) {
			Adorno.Figura f = this.pieza("peluquin_" + peluquin);
			this.puestos.add(f);
			this.deBedrock.con("pelucas", this.puestos.size());
			f.setPos(this.x, this.suelo, this.z);
			this.postura(0);
			this.nivel.addFreshEntity(f);
		}
	}

	public void despeinar() {
		this.puestos.forEach(Entity::discard);
		this.puestos.clear();
		this.deBedrock.con("pelucas", 0);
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
		List<Entity> l = new ArrayList<>(List.of(this.cabeza, this.cuerpo, this.zona, this.deBedrock));
		l.addAll(List.of(this.patas));
		l.addAll(this.puestos);
		return l;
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
		float ladea = this.gesto == Gesto.MAREO ? 0.16F * (float) Math.sin(this.t * 0.3) : this.gesto == Gesto.MUERE ? Math.min(1.45F, this.t * 0.09F) : 0;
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
		for (int i = 0; i < this.puestos.size(); i++) {
			// El peluquín apoya en la calva; cada uno, un poco torcido sobre el anterior.
			this.puestos.get(i).mover(new Transformation(new Matrix4f(cuello).translate(0, (38.5F + 8 * i) * DADO, 0).rotateY(i * 0.8F).rotateZ(i % 2 == 0 ? 0.1F : -0.12F).scale(ESCALA * 1.12F)), tics);
		}
	}

	public void quitar() {
		this.todas().forEach(Entity::discard);
	}

	/** Un peluquín suelto, que corre a saltitos. */
	public static final class Peluquin {
		public static final List<String> COLORES = List.of("moreno", "rubio", "pelirrojo");
		public final String color;
		private final Adorno.Figura figura;
		private final Adorno.Zona zona;
		private final FigurasBedrock.Persona deBedrock;
		private final double suelo;
		public double x, z;
		private int t;

		public Peluquin(ServerLevel nivel, String color, double x, double suelo, double z) {
			this.color = color;
			this.x = x;
			this.z = z;
			this.suelo = suelo;
			this.figura = new Adorno.Figura(nivel, "creeper/peluquin_" + color, JAVA);
			this.figura.setPosRotInterpolationDuration(3);
			this.zona = new Adorno.Zona(nivel, 1.5F, 1.4F, "cc_creeper", JAVA);
			this.deBedrock = new FigurasBedrock.Persona(nivel, "peluquin").con("cual", COLORES.indexOf(color));
			this.llevar(x, z, 0);
			for (Entity e : List.of(this.figura, this.zona, this.deBedrock)) {
				nivel.addFreshEntity(e);
			}
		}

		public boolean es(Entity e) {
			return e == this.zona || e == this.deBedrock;
		}

		public void llevar(double x, double z, float giro) {
			this.x = x;
			this.z = z;
			this.t++;
			for (Entity e : List.of(this.figura, this.zona, this.deBedrock)) {
				e.setPos(x, this.suelo, z);
			}
			this.figura.setYRot(giro);
			this.deBedrock.mirar(giro, giro, 0);
			if (this.t % 2 == 1) {
				float bota = Math.abs((float) Math.sin(this.t * 0.32));
				this.figura.mover(new Transformation(new Matrix4f().translate(0, 0.42F + 0.4F * bota, 0).rotateX(0.25F * (float) Math.cos(this.t * 0.32)).scale(0.62F, 0.62F * (0.88F + 0.2F * bota), 0.62F)), 3);
			}
		}

		public void quitar() {
			this.figura.discard();
			this.zona.discard();
			this.deBedrock.discard();
		}
	}
}
