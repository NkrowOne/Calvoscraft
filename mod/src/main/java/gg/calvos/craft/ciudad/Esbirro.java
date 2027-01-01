package gg.calvos.craft.ciudad;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/**
 * El cuerpo de uno de los tres jefes de la guardia del Rey Creeper: una criatura con esqueleto en Java, una sola entidad del paquete en Bedrock y el sitio invisible donde se le golpea.
 * Las piezas y los movimientos salen de herramientas/generar_esbirros.py, que hace los mismos para Bedrock. Lo que hacen lo decide {@link gg.calvos.craft.juego.Esbirros}.
 */
public final class Esbirro {
	public enum Quien {
		ALCAIDE, SAETERA, VERDUGO;

		/** El de su archivo en calvoscraft/esqueletos. */
		public String figura() {
			return this.name().toLowerCase(Locale.ROOT);
		}

		/** Su nombre en el paquete de Bedrock. */
		public String tipo() {
			return "esbirro_" + this.figura();
		}

		public float ancho() {
			return Esqueleto.de(this.figura()).ancho;
		}

		public float alto() {
			return Esqueleto.de(this.figura()).alto;
		}

		public static Quien de(String tipo) {
			return valueOf(tipo.substring(8).toUpperCase(Locale.ROOT));
		}
	}

	private static final Predicate<ServerPlayer> JAVA = j -> !Adorno.esBedrock(j);
	/** Cada cuántos tics se nota otro golpe. */
	private static final int ENCAJA = 6;
	/** Lo que vuelve la cabeza en Bedrock sin que el juego le gire también el cuerpo. */
	private static final float CUELLO = 70;

	private final Quien quien;
	private final Animada cuerpo;
	private final Adorno.Zona zona;
	private final FigurasBedrock.Persona deBedrock;
	private double x, y, z;
	private float giro;
	private int t, vez, golpes, encajo = -100;

	public Esbirro(ServerLevel nivel, Quien quien, double x, double y, double z) {
		this.quien = quien;
		this.x = x;
		this.y = y;
		this.z = z;
		this.cuerpo = new Animada(nivel, quien.figura(), JAVA, x, y, z, 0);
		this.zona = new Adorno.Zona(nivel, quien.ancho(), quien.alto(), "cc_esbirro", JAVA);
		this.deBedrock = new FigurasBedrock.Persona(nivel, quien.tipo()).con("gesto", 0).con("ritmo", 1);
		this.colocar();
		this.todas().forEach(nivel::addFreshEntity);
	}

	private List<Entity> todas() {
		List<Entity> l = new ArrayList<>(this.cuerpo.entidades());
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
		this.x = x;
		this.y = y;
		this.z = z;
		this.giro = giro;
	}

	/** Empieza a hacerlo, aunque ya lo estuviera haciendo. @param nombre uno de generar_esbirros.py; nulo, nada @param ritmo 1, a su velocidad */
	public void gesto(String nombre, float ritmo) {
		this.cuerpo.gesto(nombre, ritmo);
		// En Bedrock, el doble de su número, y uno más cada dos veces: así empieza de nuevo aunque sea el mismo.
		this.deBedrock.con("ritmo", ritmo).con("gesto", nombre == null ? 0 : 2 * (this.cuerpo.esqueleto().gesto(nombre) + 1) + (++this.vez & 1));
	}

	/** El golpe cae justo dentro de esos tics. */
	public void golpe(String nombre, int tics) {
		this.gesto(nombre, this.cuerpo.esqueleto().marca(nombre, "golpe") * 20 / tics);
	}

	/** Cuántos tics dura a su velocidad. */
	public int dura(String nombre) {
		return Math.round(this.cuerpo.esqueleto().dura(nombre) * 20);
	}

	/** Cuántos tics pasan hasta el golpe a su velocidad. */
	public int hasta(String nombre) {
		return Math.round(this.cuerpo.esqueleto().marca(nombre, "golpe") * 20);
	}

	/** Le han dado: se nota, sin dejar lo que esté haciendo. */
	public void encajar() {
		if (this.t - this.encajo >= ENCAJA) {
			this.encajo = this.t;
			this.cuerpo.suma("encaja");
			this.deBedrock.con("golpe", ++this.golpes & 3);
		}
	}

	/** Lo sigue con la cabeza. */
	public void mirar(Entity a) {
		this.cuerpo.mirar(a);
	}

	private void colocar() {
		this.cuerpo.llevar(this.x, this.y, this.z, this.giro);
		this.zona.setPos(this.x, this.y, this.z);
		this.deBedrock.setPos(this.x, this.y, this.z);
		this.deBedrock.mirar(this.giro, this.giro - Math.clamp(this.cuerpo.miraY(), -CUELLO, CUELLO), -this.cuerpo.miraX());
	}

	/** Una vez por tic. */
	public void tick() {
		this.t++;
		this.colocar();
		this.cuerpo.tick();
	}

	public void quitar() {
		this.todas().forEach(Entity::discard);
	}
}
