package gg.calvos.craft.ciudad;

import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import org.joml.Quaternionf;

/**
 * Las esculturas fijas de la plaza: la Calvomática (herramientas/calvomatica.py) y la glorieta de Ivy (herramientas/glorieta.py).
 * Aquí solo está lo que se ve. Lo que choca y se toca son bloques invisibles del dibujo de la ciudad (función obra de herramientas/ciudad/ciudad.py), los mismos de {@link Estatua}.
 */
final class Esculpidas {
	/** Cuatro puntos de escultura son un bloque. */
	private static final float ESCALA = 4;
	/** El mosaico mide 14 bloques y un modelo, 3 como mucho. Va un pelo por encima de las losas. */
	private static final float MOSAICO = 14F / 3;
	private static final double SOBRE_LOSA = 0.03;
	/** De noche se ven como bajo las luces de la plaza. */
	private static final Brightness LUZ = new Brightness(12, 15);

	private Esculpidas() {
	}

	static void preparar(ServerLevel nivel, JsonObject maquina, JsonObject ivy) {
		// La boca de la máquina está 4 bloques por delante de su eje y 2,3 por encima del suelo; mira al este.
		double x = de(maquina, "x") - 4, suelo = de(maquina, "y") - 2.3, z = de(maquina, "z");
		pieza(nivel, "calvomatica/base", x, suelo + 6, z, -90, ESCALA, LUZ);
		pieza(nivel, "calvomatica/tapa", x, suelo + 14, z, -90, ESCALA, LUZ);
		pieza(nivel, "calvomatica/cristal", x, suelo + 11.25, z, -90, ESCALA, LUZ);
		x = de(ivy, "x");
		suelo = de(ivy, "y");
		z = de(ivy, "z");
		pieza(nivel, "glorieta/arcos", x, suelo + 6, z, 0, ESCALA, LUZ);
		pieza(nivel, "glorieta/cristal", x, suelo + 6, z, 0, ESCALA, LUZ);
		// Sin luz propia: así de noche no destaca del resto del suelo.
		pieza(nivel, "glorieta/suelo", x, suelo + SOBRE_LOSA, z, 0, MOSAICO, null);
	}

	private static double de(JsonObject o, String clave) {
		return o.get(clave).getAsDouble();
	}

	/** @param giro hacia dónde mira, como la vista de un jugador: 0, al sur; -90, al este */
	private static void pieza(ServerLevel nivel, String modelo, double x, double y, double z, float giro, float escala, Brightness luz) {
		Vida.poner(x, y, z, () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
			f.setTransformation(Adorno.forma(0, 0, 0, new Quaternionf().rotateY((float) Math.toRadians(-giro)), escala));
			f.setBrightnessOverride(luz);
			f.setViewRange(3);
			return f;
		});
		Vida.poner(x, y, z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(modelo)).con("giro", giro));
	}
}
