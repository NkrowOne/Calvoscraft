package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import org.joml.Quaternionf;

/**
 * Los rótulos de los comercios, lo que gira o echa humo en ellos y los que bailan en la sala de fiestas.
 * Los modelos son de herramientas/generar_rotulos.py; los sitios, de herramientas/ciudad (oficios.py e interiores.py).
 */
final class Comercios {
	/** Cada cuántos tics cambia de postura lo que se mueve: entre una y otra, el movimiento lo dibuja el cliente. */
	private static final int PASO = 40, COMPAS = 10;
	/** Fuera del local no se ven ni se oyen. */
	private static final double CERCA = 16;
	private static final Brightness CALLE = new Brightness(14, 15), DENTRO = new Brightness(13, 15);

	/** La hora del juego en la próxima postura, para las agujas de la Torre del Reloj. */
	private static long hora;

	/** @param modo giro (sobre su pie), rueda (sobre su cara), vaiven, tren, horas o minutos */
	private record Movil(Vida.Pieza pieza, String modo, float giro, float escala, float tramo, double lejos) {
		Transformation forma(int vez) {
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
			var donde = frente(this.giro).transform(new org.joml.Vector3f(0, 0, z));
			return Adorno.forma(donde.x, donde.y, donde.z, q, this.escala);
		}
	}

	private static final class Bailarin {
		private final double x, y, z;
		private final float giro;
		private final String quien, deBedrock;
		private Adorno.Muneco java;
		private FigurasBedrock.Persona bedrock;

		Bailarin(JsonObject o) {
			this.x = de(o, "x");
			this.y = de(o, "y");
			this.z = de(o, "z");
			this.giro = (float) de(o, "giro");
			this.quien = o.get("quien").getAsString();
			this.deBedrock = o.get("bedrock").getAsString();
		}
	}

	private static final List<Movil> MOVILES = new ArrayList<>();
	private static final List<Bailarin> PISTA = new ArrayList<>();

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
		PISTA.clear();
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("figuras")) {
			figura(nivel, e.getAsJsonObject());
		}
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("bailes")) {
			PISTA.add(new Bailarin(e.getAsJsonObject()));
		}
	}

	/** El rótulo dibujado. El texto que lleva debajo solo lo ve quien juega sin los gráficos del servidor (Vida). */
	static void rotulo(ServerLevel nivel, JsonObject neon) {
		JsonObject m = neon.getAsJsonObject("m");
		boolean dentro = m.has("dentro");
		String modelo = m.get("n").getAsString();
		double x = de(dentro ? neon : m, "x"), y = de(m, "y"), z = de(dentro ? neon : m, "z");
		float giro = (float) de(neon, "giro"), escala = (float) (de(m, "ancho") / 3);
		quieta(nivel, modelo, x, y, z, frente(giro), escala, dentro ? 0.35F : 1.1F, dentro ? DENTRO : CALLE);
		enBedrock(nivel, modelo, x, y, z, giro);
	}

	private static Vida.Pieza quieta(ServerLevel nivel, String modelo, double x, double y, double z, Quaternionf giro, float escala, float vista, Brightness luz) {
		// El sitio va abajo del todo y el dibujo se sube: el cliente mide desde los pies lo que ocupa.
		float medio = 0.75F * escala + 0.5F;
		return Vida.poner(x, y - medio, z, () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
			f.setTransformation(Adorno.forma(0, medio, 0, giro, escala));
			f.setBrightnessOverride(luz);
			f.setViewRange(vista);
			f.setWidth(3 * escala * 1.1F);
			f.setHeight(2 * medio);
			return f;
		});
	}

	private static void enBedrock(ServerLevel nivel, String modelo, double x, double y, double z, float giro) {
		int cual = FigurasBedrock.obra(modelo);
		if (cual > 0) {
			Vida.poner(x, y, z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", cual).con("giro", Mth.wrapDegrees(giro + 180)));
		}
	}

	private static void figura(ServerLevel nivel, JsonObject o) {
		String modelo = o.get("m").getAsString(), modo = o.get("modo").getAsString();
		double x = de(o, "x"), y = de(o, "y"), z = de(o, "z");
		float giro = (float) de(o, "giro"), escala = (float) de(o, "e"), vista = (float) de(o, "vista");
		enBedrock(nivel, modelo, x, y, z, giro);
		if (modo.isEmpty()) {
			Quaternionf q = frente(giro);
			quieta(nivel, modelo, x, y, z, o.has("tumbada") ? q.rotateX((float) Math.toRadians(-90)) : q, escala, vista, DENTRO);
			return;
		}
		Movil[] este = new Movil[1];
		Vida.Pieza p = Vida.poner(x, y, z, () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
			f.setTransformation(este[0].forma(vez(nivel)));
			f.setBrightnessOverride(o.has("calle") ? null : DENTRO);
			f.setViewRange(vista);
			return f;
		});
		este[0] = new Movil(p, modo, giro, escala, o.has("tramo") ? (float) de(o, "tramo") : 0, o.has("lejos") ? de(o, "lejos") : 72);
		MOVILES.add(este[0]);
	}

	private static int vez(ServerLevel nivel) {
		return nivel.getServer().getTickCount() / PASO;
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
			for (Movil m : MOVILES) {
				if (m.pieza.viva() && alguien(nivel, m.pieza.x, m.pieza.y, m.pieza.z, m.lejos)) {
					((Adorno.Figura) m.pieza.entidad).mover(m.forma(t / PASO), PASO);
				}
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
			for (int i = 0; i < PISTA.size(); i++) {
				bailar(nivel, PISTA.get(i), t / COMPAS + i);
			}
		}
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

	private static void bailar(ServerLevel nivel, Bailarin b, int compas) {
		if (!alguien(nivel, b.x, b.y, b.z, 24)) {
			if (b.java != null) {
				b.java.discard();
				b.bedrock.discard();
				b.java = null;
			}
			return;
		}
		if (b.java == null || b.java.isRemoved()) {
			b.java = new Adorno.Muneco(nivel, null, Vida.ETIQUETA, "{texture:\"minecraft:entity/player/wide/" + b.quien + "\",model:\"wide\"}", j -> !Adorno.esBedrock(j));
			b.java.setPos(b.x, b.y, b.z);
			Vida.pasajera(nivel, b.java);
			b.bedrock = new FigurasBedrock.Persona(nivel, b.deBedrock, Vida.ETIQUETA);
			b.bedrock.setPos(b.x, b.y, b.z);
			b.bedrock.mirar(b.giro, b.giro, 0);
			b.bedrock.con("gesto", 2);
			Vida.pasajera(nivel, b.bedrock);
		}
		// Se balancea, se agacha a contratiempo y, cada cuatro compases, da media vuelta.
		float mira = b.giro + (compas % 2 == 0 ? 25 : -25) + (compas / 8 % 2 == 0 ? 0 : 180);
		b.java.mirar(mira);
		b.java.setPose(compas % 4 == 3 ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING);
		b.java.swing(compas % 2 == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, SwingAnimation.DEFAULT, true);
	}
}
