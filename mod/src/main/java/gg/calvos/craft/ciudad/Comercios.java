package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Servicios;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Los rótulos de los comercios, sus muebles esculpidos y lo que gira o echa humo en ellos.
 * Los modelos son de herramientas/generar_rotulos.py y generar_fiesta.py; los sitios, de herramientas/ciudad (oficios.py, interiores.py y fiesta.py).
 */
final class Comercios {
	/** Cada cuántos tics cambia de postura lo que se mueve: entre una y otra, el movimiento lo dibuja el cliente. */
	private static final int PASO = 40, COMPAS = 10;
	/** La abeja de la casita: cada cuánto cambia de sitio, cada cuánto bate las alas y en cuántas posturas da la vuelta. */
	private static final int VUELO = 10, ALETEO = 2, VUELTA = 32;
	/** Del centro de su cuerpo al lomo, donde nacen las alas. */
	private static final float LOMO = 1.375F;
	/** Fuera del local no se ven ni se oyen. */
	private static final double CERCA = 16;
	/** Desde donde se ve moverse lo de una tienda. */
	private static final double LEJOS = 72;
	private static final int ATRIL_SE_VE = 9;
	private static final double ALTO_ATRIL = 1.75;
	private static final float LETRA_ATRIL = 0.8F;
	/** Lo que puede apartarse como mucho, para que se siga viendo de qué atril es. */
	private static final double SE_APARTA = 1;
	private static final Brightness CALLE = new Brightness(14, 15), DENTRO = new Brightness(13, 15), PLENA = new Brightness(15, 15);
	/** La cara de delante de los rótulos con toda la luz, como texto (`con_luz`, en generar_rotulos.py): qué se escribe, lo que mide un punto de su dibujo y dónde cae. */
	private static final JsonObject LUCES = Boceto.json("rotulos_luz.json");
	private static final FontDescription LUZ = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "rotulo_luz"));

	/** La hora del juego en la próxima postura, para las agujas de la Torre del Reloj. */
	private static long hora;

	/** @param modo giro (sobre su pie), rueda (sobre su cara), vaiven, tren, vuela (da vueltas a un sitio, a `tramo` bloques), alas (las suyas), horas o minutos; @param medio a cuánto de sus pies está el centro */
	private record Movil(Vida.Pieza pieza, String modo, float giro, float escala, float tramo, float medio, double lejos) implements Mueve {
		@Override
		public Transformation forma(int vez) {
			if (this.modo.equals("vuela")) {
				return this.vuelo(vez, 1, 1);
			}
			if (this.modo.equals("alas")) { // Van por donde va el cuerpo en ese momento, entre una postura y la siguiente.
				int fin = (vez + 1) * ALETEO, k = (fin - 1) / VUELO;
				return this.vuelo(k, (fin - k * VUELO) / (float) VUELO, vez % 2 == 0 ? 1 : 0.2F);
			}
			Quaternionf q = frente(this.giro);
			float z = 0;
			switch (this.modo) {
				case "giro" -> q.rotateY((float) Math.toRadians(vez % 4 * 90));
				case "rueda" -> q.rotateZ((float) Math.toRadians(vez % 8 * -45));
				case "vaiven" -> q.rotateY((float) Math.toRadians(vez % 2 == 0 ? 28 : -28));
				case "horas" -> q.rotateZ((float) Math.toRadians((hora + 6000) % 12000 * 0.03));
				case "minutos" -> q.rotateZ((float) Math.toRadians(hora % 1000 * 0.36));
				case "tren" -> z = vez % 2 == 0 ? this.tramo : -this.tramo;
				default -> {
				}
			}
			var donde = frente(this.giro).transform(new Vector3f(0, 0, z));
			return Adorno.forma(donde.x, donde.y + this.medio, donde.z, q, this.escala);
		}

		@Override
		public int paso() {
			return this.modo.equals("vuela") ? VUELO : this.modo.equals("alas") ? ALETEO : PASO;
		}

		/** @param cuanto qué parte lleva hecha de la postura anterior a esta; @param alto cuánto se levantan las alas */
		private Transformation vuelo(int vez, float cuanto, float alto) {
			Vector3f p = this.lugar(vez - 1).lerp(this.lugar(vez), cuanto);
			Quaternionf q = rumbo(vez - 1).slerp(rumbo(vez), cuanto);
			if (this.modo.equals("alas")) { // Al inclinarse el cuerpo, el lomo se va a un lado.
				p.add(q.transform(new Vector3f(0, LOMO, 0))).sub(0, LOMO, 0);
			}
			return Adorno.forma(p.x, p.y + this.medio, p.z, q, this.escala, this.escala * alto, this.escala);
		}

		private Vector3f lugar(int vez) {
			double a = Math.floorMod(vez, VUELTA) * Math.TAU / VUELTA;
			return new Vector3f((float) (this.tramo * Math.sin(a)), (float) (0.7 * Math.sin(4 * a)), (float) (-this.tramo * Math.cos(a)));
		}

		/** Hacia delante y algo inclinada hacia dentro de la curva. */
		private static Quaternionf rumbo(int vez) {
			return frente(Math.floorMod(vez, VUELTA) * 360F / VUELTA + 90).rotateZ((float) Math.toRadians(-10));
		}
	}

	/** La luz de un foco: una lámina larga y estrecha de su lente al suelo, que barre la pista. @param lente respecto a los pies de la pieza; @param suelos los puntos que ilumina, por turnos */
	private record Haz(Vida.Pieza pieza, Vector3f lente, List<Vector3f> suelos, float ancho) implements Mueve {
		@Override
		public Transformation forma(int vez) {
			Vector3f v = new Vector3f(this.suelos.get(vez % this.suelos.size())).sub(this.lente);
			float largo = v.length();
			// El dibujo está de pie: su parte de arriba es la lente.
			Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, -1, 0), new Vector3f(v).normalize());
			return Adorno.forma(this.lente.x + v.x / 2, this.lente.y + v.y / 2, this.lente.z + v.z / 2, q, this.ancho * largo / 3, largo / 3, this.ancho * largo / 3);
		}
	}

	private interface Mueve {
		Vida.Pieza pieza();

		Transformation forma(int vez);

		/** Cada cuántos tics cambia de postura. */
		default int paso() {
			return PASO;
		}

		/** A cuánto tiene que estar alguien para que se mueva. */
		default double lejos() {
			return LEJOS;
		}
	}

	private static final List<Mueve> MOVILES = new ArrayList<>();

	private Comercios() {
	}

	/** Estos modelos tienen la cara al sur, y el juego pone las piezas de espaldas. */
	private static Quaternionf frente(float giro) {
		return new Quaternionf().rotateY((float) Math.toRadians(180 - giro));
	}

	private static double de(JsonObject o, String clave) {
		return o.get(clave).getAsDouble();
	}

	private static void mirarHora(ServerLevel nivel) {
		hora = Math.floorMod(nivel.getOverworldClockTime(), 24000L);
	}

	static void preparar(ServerLevel nivel) {
		mirarHora(nivel);
		MOVILES.clear();
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("figuras")) {
			figura(nivel, e.getAsJsonObject());
		}
		SalaFiestas.preparar(nivel);
		Servicios.rotulos((p, texto) -> atril(nivel, p, texto));
	}

	/** Lo que pone sobre un atril. Cada letrero es una pieza aparte: así vuelve a salir si se descarga. */
	private static void atril(ServerLevel nivel, BlockPos p, String texto) {
		Vec3 libre = despegado(nivel, p, Arrays.stream(texto.split("\n")).mapToInt(Globo::medir).max().orElse(0) * 0.0125 * LETRA_ATRIL + 0.2);
		double x = libre.x, y = p.getY() + ALTO_ATRIL, z = libre.z;
		Supplier<Globo> crear = () -> Globo.aviso(nivel, texto, LETRA_ATRIL).hasta(ATRIL_SE_VE);
		Globo g = crear.get();
		for (int i = 0; i < g.piezas().size(); i++) {
			int cual = i;
			Vida.poner(x, y, z, () -> crear.get().piezas().get(cual));
		}
		if (g.dibujado() != null) {
			Vida.poner(x, y, z, () -> crear.get().dibujado());
		}
	}

	/** Casi todos los atriles están pegados a una pared o a un pilar, y el letrero, al girarse hacia quien mira, se metía en ellos: se aparta lo justo. @param medio la mitad de lo que mide de ancho */
	private static Vec3 despegado(ServerLevel nivel, BlockPos atril, double medio) {
		Vec3 centro = new Vec3(atril.getX() + 0.5, 0, atril.getZ() + 0.5), c = centro;
		for (int vuelta = 0; vuelta < 12; vuelta++) {
			for (BlockPos q : BlockPos.betweenClosed(atril.offset(-2, 1, -2), atril.offset(2, 2, 2))) {
				if (!nivel.getBlockState(q).isCollisionShapeFullBlock(nivel, q)) {
					continue;
				}
				Vec3 v = c.subtract(Math.clamp(c.x, q.getX(), q.getX() + 1), 0, Math.clamp(c.z, q.getZ(), q.getZ() + 1));
				double lejos = v.length();
				if (lejos > 0 && lejos < medio) {
					c = c.add(v.scale((medio - lejos) / lejos / 2));
				}
			}
		}
		Vec3 va = c.subtract(centro);
		return va.length() > SE_APARTA ? centro.add(va.normalize().scale(SE_APARTA)) : c;
	}

	/** El rótulo dibujado. El texto que lleva debajo solo lo ve quien juega sin los gráficos del servidor (Vida). */
	static void rotulo(ServerLevel nivel, JsonObject neon) {
		JsonObject m = neon.getAsJsonObject("m");
		boolean dentro = m.has("dentro"), plena = m.has("plena");
		String modelo = m.get("n").getAsString();
		double x = de(dentro ? neon : m, "x"), y = de(m, "y"), z = de(dentro ? neon : m, "z");
		float giro = (float) de(neon, "giro"), escala = (float) (de(m, "ancho") / 3);
		quieta(nivel, modelo, x, y, z, frente(giro), escala, dentro ? 0.35F : 1.1F, plena ? PLENA : dentro ? DENTRO : CALLE, Adorno::conGraficos);
		if (plena) {
			luz(nivel, modelo, x, y, z, giro, escala, 1.1F, Adorno::conGraficos);
		}
		enBedrock(nivel, modelo, x, y, z, giro, j -> true);
	}

	private static Vida.Pieza quieta(ServerLevel nivel, String modelo, double x, double y, double z, Quaternionf giro, float escala, float vista, Brightness luz, Predicate<ServerPlayer> ve) {
		// El sitio va abajo del todo y el dibujo se sube: el cliente mide desde los pies lo que ocupa.
		float medio = 0.75F * escala + 0.5F;
		return Vida.poner(x, y - medio, z, () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, modelo, ve);
			f.setTransformation(Adorno.forma(0, medio, 0, giro, escala));
			f.setBrightnessOverride(luz);
			f.setViewRange(vista);
			f.setWidth(3 * escala * 1.1F);
			f.setHeight(2 * medio);
			return f;
		});
	}

	/** Delante del modelo, sin llegar a tocarlo. */
	private static void luz(ServerLevel nivel, String modelo, double x, double y, double z, float giro, float escala, float vista, Predicate<ServerPlayer> ve) {
		JsonObject o = LUCES.getAsJsonObject(modelo);
		float medio = 0.75F * escala + 0.5F, punto = (float) de(o, "punto") * escala;
		Quaternionf q = new Quaternionf().rotateY((float) Math.toRadians(-giro));
		// El juego centra el texto un punto a la derecha de su sitio y dos por encima.
		Vector3f donde = q.transform(new Vector3f((float) de(o, "x") * escala - punto, (float) de(o, "y") * escala - 2 * punto, (float) de(o, "z") * escala + 0.02F));
		Vida.poner(x, y - medio, z, () -> {
			Adorno.Letrero l = new Adorno.Letrero(nivel, Component.literal(o.get("texto").getAsString()).withStyle(e -> e.withFont(LUZ)), 1000, 0, ve);
			l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
			l.setTransformation(Adorno.forma(donde.x, donde.y + medio, donde.z, q, punto / 0.025F));
			l.setViewRange(vista);
			l.setWidth(3 * escala * 1.1F);
			l.setHeight(2 * medio);
			return l;
		});
	}

	private static Vida.Pieza enBedrock(ServerLevel nivel, String modelo, double x, double y, double z, float giro, Predicate<ServerPlayer> ve) {
		int cual = FigurasBedrock.obra(modelo);
		// Una figura recibe la luz que hay en su sitio: en medio de una copa o dentro de una pared saldría negra. La fruta sube hasta encima del árbol, y su modelo baja lo mismo (SUBE, en herramientas/generar_bedrock.py).
		double sube = modelo.equals("casita/frutos") ? 5.5 : 0, sale = modelo.equals("casita/lado") ? 0.02 : 0;
		double fx = x + sale * Math.sin(Math.toRadians(giro)), fy = y + sube, fz = z - sale * Math.cos(Math.toRadians(giro));
		return cual <= 0 ? null : Vida.poner(fx, fy, fz, () -> new FigurasBedrock.Ancla(nivel, "obra", ve).con("cual", cual).con("giro", Mth.wrapDegrees(giro + 180)));
	}

	private static void figura(ServerLevel nivel, JsonObject o) {
		// Lo que hay bajo la calle solo se envía a quien puede verlo.
		if (o.get("m").getAsString().startsWith("fiesta/") && SalaFiestas.honda(de(o, "y"))) {
			figura(nivel, o, j -> Adorno.conGraficos(j) && SalaFiestas.abajo(j), SalaFiestas::abajo).forEach(SalaFiestas::honda);
		} else {
			figura(nivel, o, Adorno::conGraficos, j -> true);
		}
	}

	private static List<Vida.Pieza> figura(ServerLevel nivel, JsonObject o, Predicate<ServerPlayer> ve, Predicate<ServerPlayer> veBedrock) {
		String modelo = o.get("m").getAsString(), modo = o.get("modo").getAsString();
		if (modo.equals("haz")) {
			return List.of(haz(nivel, modelo, o, ve));
		}
		double x = de(o, "x"), y = de(o, "y"), z = de(o, "z");
		float giro = (float) de(o, "giro"), escala = (float) de(o, "e"), vista = (float) de(o, "vista");
		Vida.Pieza bedrock = enBedrock(nivel, modelo, x, y, z, giro, veBedrock), java;
		if (modo.isEmpty()) {
			Quaternionf q = frente(giro);
			boolean plena = o.has("plena");
			java = quieta(nivel, modelo, x, y, z, o.has("tumbada") ? q.rotateX((float) Math.toRadians(-90)) : q, escala, vista, plena ? PLENA : DENTRO, ve);
			if (plena) {
				luz(nivel, modelo, x, y, z, giro, escala, vista, ve);
			}
		} else {
			float tramo = o.has("tramo") ? (float) de(o, "tramo") : 0, medio = 1.5F * escala;
			java = mueve(nivel, modelo, x, y - medio, z, vista, 3 * escala * 1.42F + 2 * tramo, 2 * medio, ve, o.has("calle"), p -> new Movil(p, modo, giro, escala, tramo, medio, o.has("lejos") ? de(o, "lejos") : LEJOS));
		}
		if (bedrock != null) {
			SalaFiestas.animada(modelo, bedrock);
		}
		return bedrock == null ? List.of(java) : List.of(java, bedrock);
	}

	private static Vida.Pieza haz(ServerLevel nivel, String modelo, JsonObject o, Predicate<ServerPlayer> ve) {
		JsonArray l = o.getAsJsonArray("lente"), a = o.getAsJsonArray("suelos");
		double x = de(o, "x"), y = de(o, "y"), z = de(o, "z");
		List<Vector3f> suelos = new ArrayList<>();
		a.forEach(p -> suelos.add(punto(p.getAsJsonArray(), x, y, z)));
		Vector3f lente = punto(l, x, y, z);
		return mueve(nivel, modelo, x, y, z, (float) de(o, "vista"), (float) de(o, "ancho"), lente.y + 0.5F, ve, false, p -> new Haz(p, lente, suelos, (float) de(o, "e")));
	}

	private static Vector3f punto(JsonArray p, double x, double y, double z) {
		return new Vector3f((float) (p.get(0).getAsDouble() - x), (float) (p.get(1).getAsDouble() - y), (float) (p.get(2).getAsDouble() - z));
	}

	/** Algo que cambia de postura cada poco ({@link Mueve#paso}). @param y sus pies, desde donde el cliente mide lo que ocupa */
	private static Vida.Pieza mueve(ServerLevel nivel, String modelo, double x, double y, double z, float vista, float ancho, float alto, Predicate<ServerPlayer> ve, boolean calle, Function<Vida.Pieza, Mueve> como) {
		Mueve[] este = new Mueve[1];
		Vida.Pieza p = Vida.poner(x, y, z, () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, modelo, ve);
			f.setTransformation(este[0].forma(nivel.getServer().getTickCount() / este[0].paso()));
			f.setBrightnessOverride(calle ? null : DENTRO);
			f.setViewRange(vista);
			f.setWidth(ancho);
			f.setHeight(alto);
			return f;
		});
		este[0] = como.apply(p);
		MOVILES.add(este[0]);
		return p;
	}

	private static boolean alguien(ServerLevel nivel, double x, double y, double z, double lejos) {
		for (ServerPlayer j : nivel.players()) {
			if (j.distanceToSqr(x, y, z) < lejos * lejos) {
				return true;
			}
		}
		return false;
	}

	// --- Cada dos tics -------------------------------------------------------------------------------

	static void tick(ServerLevel nivel, int t) {
		if (t % PASO == 0) {
			mirarHora(nivel);
		}
		for (Mueve m : MOVILES) {
			if (t % m.paso() == 0 && m.pieza().viva() && alguien(nivel, m.pieza().x, m.pieza().y, m.pieza().z, m.lejos())) {
				((Adorno.Figura) m.pieza().entidad).mover(m.forma(t / m.paso()), m.paso());
			}
		}
		if (t % COMPAS == 0) {
			JsonArray ambiente = Boceto.DATOS.getAsJsonArray("ambiente");
			for (int i = 0; i < ambiente.size(); i++) {
				// Por turnos: cada cosa echa algo una vez por segundo, y no todas a la vez.
				if ((t / COMPAS + i) % 2 == 0) {
					sale(nivel, ambiente.get(i).getAsJsonObject());
				}
			}
		}
		SalaFiestas.tick(nivel, t);
	}

	private static void sale(ServerLevel nivel, JsonObject o) {
		double x = de(o, "x"), y = de(o, "y"), z = de(o, "z");
		if (!alguien(nivel, x, y, z, CERCA)) {
			return;
		}
		String que = o.get("p").getAsString();
		ParticleOptions p = switch (que) {
			case "notas" -> ParticleTypes.NOTE;
			case "chispas" -> ParticleTypes.LAVA;
			case "humo" -> ParticleTypes.SMOKE;
			case "letras" -> ParticleTypes.ENCHANT;
			case "oro" -> ParticleTypes.WAX_ON;
			default -> ParticleTypes.WHITE_SMOKE;
		};
		double ancho = que.equals("letras") || que.equals("oro") ? 0.5 : 0.18;
		nivel.sendParticles(p, x, y, z, que.equals("letras") ? 6 : que.equals("notas") ? 2 : 1, ancho, 0.08, ancho, que.equals("notas") ? 1 : 0.01);
	}
}
