package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La celebración de un premio grande, la misma en todos los juegos del Casino: encima del juego sale un trofeo con la cara de quien gana, su nombre y el premio, con rayos que giran detrás y una lluvia de monedas.
 * El trofeo es «gran_premio», de herramientas/esculpir_casino.py. Las piezas solo existen mientras dura.
 */
public final class GranPremio {
	/** Lo que se agranda el trofeo, y uno muy grande. A escala 1 mide tres bloques. */
	private static final float NORMAL = 0.7F, MAYOR = 0.95F;
	private static final int DURA = 110, DURA_MAYOR = 200, ENTRA = 7, ASIENTA = 4, SALE = 7;
	/** En puntos del modelo: dónde van la cara y las letras, y lo que mide un punto de cada una. */
	private static final float CENTRO = 24, CARA = 20.25F, PUNTO_CARA = 1.75F, LETRAS = 2.1F, PUNTO_LETRAS = 0.35F, RAYOS = 28;
	/** Los puntos de letra que caben en la tabla. */
	public static final int ANCHO = 106;
	/** Cada cuánto giran los rayos, y cuánto. */
	private static final int GIRA = 10;
	private static final Brightness LUZ = new Brightness(15, 15);

	private static final List<GranPremio> TODOS = new ArrayList<>();

	private final ServerLevel nivel;
	private final UUID quien;
	private final Vec3 sitio;
	private final Item cae;
	private final boolean mayor;
	private final float escala, medio;
	private final Adorno.Figura trofeo, rayos;
	private final Adorno.Letrero cara, letras;
	private final FigurasBedrock.Ancla enBedrock;
	private final Globo sencillo;
	private int t;

	private GranPremio(ServerLevel nivel, UUID quien, String nombre, Component cara, String premio, Item cae, boolean mayor, Vec3 donde, float rumbo) {
		this.nivel = nivel;
		this.quien = quien;
		this.cae = cae;
		this.mayor = mayor;
		this.escala = mayor ? MAYOR : NORMAL;
		this.medio = 1.5F * this.escala;
		this.sitio = donde.add(0, 0.1, 0);
		this.rayos = this.figura("casino/destello");
		this.trofeo = this.figura("casino/gran_premio");
		this.cara = this.letrero(cara, false);
		this.letras = this.letrero(Component.empty().append(Component.literal(nombre).withColor(0xFFFFFF)).append("\n").append(Texto.de("&e" + premio)), true);
		this.formas(0.01F, 0);
		ServerPlayer j = nivel.getServer().getPlayerList().getPlayer(quien);
		boolean gira = Float.isNaN(rumbo);
		double dx = j == null ? 0 : j.getX() - donde.x, dz = j == null ? 1 : j.getZ() - donde.z;
		this.enBedrock = new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("casino/gran_premio")).con("giro", gira ? (float) Math.toDegrees(Math.atan2(-dx, dz)) : rumbo);
		this.enBedrock.poner(this.sitio.x, this.sitio.y + 1.5 * NORMAL, this.sitio.z);
		this.sencillo = Globo.aviso(nivel, "&6&l¡GRAN PREMIO!\n&f" + nombre + "\n&e" + premio, 1, q -> !Adorno.conGraficos(q)).fijo(rumbo).poner(nivel, this.sitio.x, this.sitio.y - 0.4, this.sitio.z);
		for (Display e : List.of(this.rayos, this.trofeo, this.cara, this.letras)) {
			e.setPos(this.sitio);
			if (!gira) {
				e.setBillboardConstraints(Display.BillboardConstraints.FIXED);
				e.setYRot(rumbo);
			}
			Vida.pasajera(nivel, e);
		}
	}

	private Adorno.Figura figura(String modelo) {
		Adorno.Figura f = new Adorno.Figura(this.nivel, modelo, Adorno::conGraficos);
		f.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		f.setBrightnessOverride(LUZ);
		f.setViewRange(1);
		f.setWidth(4 * this.escala);
		f.setHeight(3 * this.escala);
		return f;
	}

	private Adorno.Letrero letrero(Component texto, boolean sombra) {
		Adorno.Letrero l = new Adorno.Letrero(this.nivel, texto, 1000, 0, Adorno::conGraficos);
		l.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		l.setFlags(sombra ? Display.TextDisplay.FLAG_SHADOW : 0);
		l.setViewRange(0.5F);
		l.setWidth(4 * this.escala);
		l.setHeight(3 * this.escala);
		return l;
	}

	/** Lleva las cuatro piezas a ese tamaño, a la vez. */
	private void formas(float parte, int tics) {
		float punto = this.escala * parte / 16;
		this.trofeo.mover(Adorno.forma(0, this.medio, 0, new Quaternionf(), this.escala * parte), tics);
		this.girar(parte, tics);
		mover(this.cara, new Vector3f(-PUNTO_CARA * punto, this.medio + (CARA - CENTRO) * punto, 1.65F * punto), PUNTO_CARA * punto / 0.025F, tics);
		mover(this.letras, new Vector3f(-PUNTO_LETRAS * punto, this.medio + (LETRAS - CENTRO) * punto, 1.35F * punto), PUNTO_LETRAS * punto / 0.025F, tics);
	}

	private void girar(float parte, int tics) {
		float punto = this.escala * parte / 16;
		this.rayos.mover(Adorno.forma(0, this.medio + (RAYOS - CENTRO) * punto, -3 * punto, new Quaternionf().rotateZ((float) Math.toRadians(-1.6 * (this.t + tics))), this.escala * parte * 1.5F), tics);
	}

	private static void mover(Display.TextDisplay l, Vector3f donde, float tamano, int tics) {
		l.setTransformationInterpolationDuration(tics);
		l.setTransformationInterpolationDelay(0);
		l.setTransformation(new Transformation(donde, null, new Vector3f(tamano), null));
	}

	/**
	 * @param cara la de quien gana, como letra
	 * @param cae lo que llueve además de monedas, o null
	 * @param mayor si es de los que se anuncian a todo el servidor
	 * @param suena si lleva la fanfarria: las tragaperras ya tienen la suya
	 * @param donde encima del juego: el trofeo se apoya ahí
	 * @param rumbo hacia dónde mira el juego, o {@link Globo#GIRA} si se juega desde cualquier lado
	 */
	public static void celebrar(UUID quien, String nombre, Component cara, String premio, Item cae, boolean mayor, boolean suena, Vec3 donde, float rumbo) {
		// Uno por juego: si aún está el de antes, se quita.
		TODOS.removeIf(g -> {
			boolean pisa = g.quien.equals(quien) || g.sitio.distanceToSqr(donde) < 4;
			if (pisa) {
				g.quitar();
			}
			return pisa;
		});
		TODOS.add(new GranPremio(CalvosCraft.servidor().overworld(), quien, nombre, cara, premio, cae, mayor, donde, rumbo));
		if (suena) {
			SonidoCasino.premio(donde, quien, mayor);
		}
	}

	public static void tick() {
		for (Iterator<GranPremio> i = TODOS.iterator(); i.hasNext(); ) {
			GranPremio g = i.next();
			if (g.avanzar()) {
				g.quitar();
				i.remove();
			}
		}
	}

	private void quitar() {
		List.of(this.rayos, this.trofeo, this.cara, this.letras, this.enBedrock).forEach(Entity::discard);
		this.sencillo.quitar();
	}

	/** @return si ha terminado */
	private boolean avanzar() {
		int n = this.t++, dura = this.mayor ? DURA_MAYOR : DURA;
		// El primer tic no se mueve: el cliente tiene que haberlo dibujado pequeño antes de hacerlo crecer.
		if (n == 1) {
			this.formas(1.14F, ENTRA);
		} else if (n == 1 + ENTRA) {
			this.formas(1, ASIENTA);
		} else if (n == dura) {
			this.formas(0.01F, SALE);
		} else if (n > ENTRA + ASIENTA && n < dura - GIRA && n % GIRA == 0) {
			this.girar(1, GIRA);
		}
		if (n == 4) {
			// Doradas y pequeñas alrededor, y blancas solo por encima: delante de las letras no dejarían leer el premio.
			Vec3 p = this.sitio.add(0, this.medio, 0);
			this.nivel.sendParticles(ParticleTypes.WAX_ON, p.x, p.y, p.z, this.mayor ? 70 : 35, 0.75 * this.escala, 0.6 * this.escala, 0.75 * this.escala, 6);
			this.nivel.sendParticles(ParticleTypes.FIREWORK, p.x, p.y + 1.1 * this.medio, p.z, this.mayor ? 26 : 14, 0.2, 0.05, 0.2, 0.12);
		}
		if (n > 4 && n < dura / 2 && n % 4 == 0) {
			this.llueve(n % 8 == 0 || this.cae == null ? Items.GOLD_NUGGET : this.cae);
		}
		if (this.mayor && n > 20 && n < dura - 40 && n % 30 == 0) {
			Vec3 p = this.sitio.add(2 * Math.sin(n * 1.9), 2 * this.medio + 0.6, 2 * Math.cos(n * 1.9));
			this.nivel.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, 14, 0.1, 0.1, 0.1, 0.1);
		}
		return n > dura + SALE;
	}

	private void llueve(Item que) {
		this.nivel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, que), this.sitio.x, this.sitio.y + 2 * this.medio, this.sitio.z, this.mayor ? 9 : 5, 0.7 * this.escala, 0.15, 0.7 * this.escala, 0.06);
	}
}
