package gg.calvos.craft.ciudad;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/**
 * Una criatura propia, entera: por piezas con {@link Esqueleto} en Java, una sola entidad del paquete en Bedrock y, si se la puede tocar, el sitio invisible donde se hace.
 * Las piezas y los movimientos salen de herramientas/generar_criaturas.py, que hace los mismos para Bedrock. Lo que hace y dónde está lo decide quien la crea.
 * En Java, todo va montado en la primera pieza: al moverse viaja por la red una posición, y no una por pieza.
 */
public final class Criatura {
	private static final List<String> NADA = List.of(), CERDO = List.of("limpio");
	/** Todas, para que Bedrock las conozca: su archivo en calvoscraft/esqueletos, que es también su entidad en el paquete, y lo que se gradúa en cada una. */
	public static final Map<String, List<String>> TODAS = Map.ofEntries(
		Map.entry("cerdo1", CERDO), Map.entry("cerdo2", CERDO), Map.entry("cerdo3", CERDO), Map.entry("cerdo4", CERDO), Map.entry("cerdo5", CERDO), Map.entry("cerdo6", CERDO),
		Map.entry("tejedora", NADA), Map.entry("jabali", NADA), Map.entry("penasco", NADA), Map.entry("rey_creeper", List.of("hincha")), Map.entry("nube", NADA), Map.entry("abeja", NADA),
		Map.entry("casero", NADA), Map.entry("presidenta", NADA), Map.entry("portero", NADA), Map.entry("capitan", NADA),
		Map.entry("caballo0", NADA), Map.entry("caballo1", NADA), Map.entry("caballo2", NADA), Map.entry("caballo3", NADA), Map.entry("dragon_papel", NADA), Map.entry("bot", NADA));
	private static final Predicate<ServerPlayer> JAVA = j -> !Adorno.esBedrock(j);
	/** Cada cuántos tics se nota otro golpe. */
	private static final int ENCAJA = 6;
	/** Lo que vuelve la cabeza en Bedrock sin que el juego le gire también el cuerpo. */
	private static final float CUELLO = 70;

	private final Animada cuerpo;
	/** Nula si no se la toca o si en Java los golpes los recibe otra entidad. */
	private final Adorno.Zona zona;
	private final FigurasBedrock.Persona deBedrock;
	private double x, y, z;
	private float giro;
	private String haciendo;
	private int t, vez, golpes, encajo = -ENCAJA, acaba = -1;

	/** @param etiqueta la que llevan los sitios donde se la toca, o nula si no se la puede tocar @param giro en grados, como el de un jugador */
	public Criatura(ServerLevel nivel, String figura, String etiqueta, double x, double y, double z, float giro) {
		this(nivel, figura, new FigurasBedrock.Persona(nivel, figura), etiqueta, etiqueta == null ? Adorno::conGraficos : JAVA, x, y, z, giro);
		if (etiqueta != null) {
			this.deBedrock.addTag(etiqueta);
		}
	}

	/** La figura de una criatura del juego, que no se ve. En Bedrock, los golpes que recibe son para ella. */
	Criatura(ServerLevel nivel, String figura, LivingEntity de) {
		this(nivel, figura, de, JAVA);
	}

	/** @param ve qué jugadores de Java la ven: los demás, a la del juego */
	Criatura(ServerLevel nivel, String figura, LivingEntity de, Predicate<ServerPlayer> ve) {
		this(nivel, figura, new FigurasBedrock.Doble(nivel, figura, de), null, ve, de.getX(), de.getY(), de.getZ(), de.yBodyRot);
	}

	private Criatura(ServerLevel nivel, String figura, FigurasBedrock.Persona deBedrock, String etiqueta, Predicate<ServerPlayer> ve, double x, double y, double z, float giro) {
		this.cuerpo = new Animada(nivel, figura, ve, x, y, z, giro);
		this.zona = etiqueta == null ? null : new Adorno.Zona(nivel, this.esqueleto().ancho, this.esqueleto().alto, etiqueta, JAVA);
		this.deBedrock = deBedrock.con("gesto", 0).con("ritmo", 1);
		this.llevar(x, y, z, giro);
		this.colocar();
		if (this.zona != null) {
			this.zona.setPos(x, y, z); // Antes de entrar en el mundo: en un sitio sin cargar se quedaría fuera de él y nadie podría tocarla.
		}
		this.todas().forEach(e -> Vida.pasajera(nivel, e));
		this.cuerpo.entidades().stream().skip(1).forEach(this::montar);
		if (this.zona != null) {
			this.montar(this.zona);
		}
	}

	private List<Entity> todas() {
		List<Entity> l = new ArrayList<>(this.cuerpo.entidades());
		if (this.zona != null) {
			l.add(this.zona);
		}
		l.add(this.deBedrock);
		return l;
	}

	/** Algo que va siempre con ella, como un letrero: se coloca desde sus pies. Si ya va montado, no hace nada. */
	void montar(Entity e) {
		Entity primera = this.primera();
		if (e.getVehicle() != primera) {
			e.startRiding(primera, true, false);
		}
	}

	/** La pieza que lleva a las demás: la que siguen con la mirada otras criaturas. */
	Entity primera() {
		return this.cuerpo.entidades().getFirst();
	}

	FigurasBedrock.Persona deBedrock() {
		return this.deBedrock;
	}

	/** Donde se monta quien la ve en Java: en su origen, que es a donde la lleva {@link #llevar}. */
	public Entity silla() {
		return this.primera();
	}

	public Esqueleto esqueleto() {
		return this.cuerpo.esqueleto();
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
		return e == this.deBedrock || e != null && e == this.zona;
	}

	/** Si sigue entera: al quedarse su zona sin jugadores, se quita sola. */
	public boolean viva() {
		return !this.deBedrock.isRemoved() && !this.primera().isRemoved();
	}

	/** @param tramos hasta dónde se ve, de 64 bloques cada uno */
	public Criatura lejos(float tramos) {
		this.cuerpo.entidades().forEach(e -> ((Adorno.Figura) e).setViewRange(tramos));
		return this;
	}

	/** Se dibuja aunque su origen no caiga en la pantalla: para las que no lo tienen en los pies, porque el juego solo cuenta lo que hay por encima de él. */
	public Criatura entera() {
		this.cuerpo.entidades().forEach(e -> {
			((Adorno.Figura) e).setWidth(0);
			((Adorno.Figura) e).setHeight(0);
		});
		return this;
	}

	/** De noche se ve como lo que hay alrededor, y no como bajo una farola. */
	Criatura sinFarola() {
		this.cuerpo.entidades().forEach(e -> ((Adorno.Figura) e).setBrightnessOverride(null));
		return this;
	}

	/** Con un contorno que se ve a través de las paredes. */
	Criatura contorno() {
		this.cuerpo.entidades().forEach(e -> e.setGlowingTag(true));
		return this;
	}

	// --- Lo que hace -------------------------------------------------------------------------------------------------

	/** @param giro en grados, como el de un jugador */
	public void llevar(double x, double y, double z, float giro) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.giro = giro;
	}

	/** Empieza a hacerlo, aunque ya lo estuviera haciendo. @param nombre nulo, nada: solo está o anda @param ritmo 1, a su velocidad */
	public void gesto(String nombre, float ritmo) {
		this.haciendo = nombre;
		this.acaba = -1;
		this.cuerpo.gesto(nombre, ritmo);
		// En Bedrock, el doble de su número, y uno más cada dos veces: así empieza de nuevo aunque sea el mismo.
		this.deBedrock.con("ritmo", ritmo).con("gesto", nombre == null ? 0 : 2 * (this.esqueleto().gesto(nombre) + 1) + (++this.vez & 1));
	}

	/** Lo mismo, pero si ya lo hace, sigue. */
	void hacer(String nombre, float ritmo) {
		if (nombre == null ? this.haciendo != null : !nombre.equals(this.haciendo)) {
			this.gesto(nombre, ritmo);
		}
	}

	/** Lo hace una vez y vuelve a lo suyo. */
	public void una(String nombre, float ritmo) {
		this.gesto(nombre, ritmo);
		this.acaba = this.t + Math.round(this.esqueleto().dura(nombre) * 20 / ritmo);
	}

	/** Lo que está haciendo, o nulo. */
	public String haciendo() {
		return this.haciendo;
	}

	/** El golpe cae justo dentro de esos tics. */
	public void golpe(String nombre, int tics) {
		this.gesto(nombre, this.esqueleto().marca(nombre, "golpe") * 20 / tics);
	}

	/** Le han dado: se nota, sin dejar lo que esté haciendo. */
	public void encajar() {
		if (this.t - this.encajo >= ENCAJA) {
			this.encajo = this.t;
			this.cuerpo.suma("encaja");
			this.deBedrock.con("golpe", ++this.golpes & 3);
		}
	}

	/** Lo sigue con la cabeza. @param a o nulo, a nadie */
	public void mirar(Entity a) {
		this.cuerpo.mirar(a);
	}

	/** Algo suyo que se gradúa de 0 a 1. */
	public void valor(String nombre, float cuanto) {
		this.cuerpo.valor(nombre, cuanto);
		this.deBedrock.con(nombre, cuanto);
	}

	private void colocar() {
		this.cuerpo.llevar(this.x, this.y, this.z, this.giro);
		boolean va = this.deBedrock.distanceToSqr(this.x, this.y, this.z) > 1e-6;
		this.deBedrock.setPos(this.x, this.y, this.z);
		this.deBedrock.mirar(this.giro, this.giro - Math.clamp(this.cuerpo.miraY(), -CUELLO, CUELLO), -this.cuerpo.miraX());
		this.deBedrock.needsSync |= va;
	}

	/** Una vez por tic. */
	public void tick() {
		if (++this.t == this.acaba) {
			this.gesto(null, 1);
		}
		this.colocar();
		this.cuerpo.tick();
	}

	public void quitar() {
		this.todas().forEach(Entity::discard);
	}
}
