package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/**
 * Las esculturas fijas de la ciudad: la Calvomática (herramientas/calvomatica.py) y la glorieta de Ivy (herramientas/glorieta.py).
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

	/** @param descartada el monumento del parque de las Artes (herramientas/descartada.py): el diseño de la máquina que no salió elegido */
	static void preparar(ServerLevel nivel, JsonObject maquina, JsonObject ivy, JsonObject descartada) {
		// La boca de la máquina está 4 bloques por delante de su eje y 2,3 por encima del suelo; mira al este.
		maquina(nivel, "calvomatica", de(maquina, "x") - 4, de(maquina, "y") - 2.3, de(maquina, "z"), -90);
		maquina(nivel, "descartada", de(descartada, "x"), de(descartada, "y"), de(descartada, "z"), (float) de(descartada, "giro"));
		double x = de(ivy, "x"), suelo = de(ivy, "y"), z = de(ivy, "z");
		pieza(nivel, "glorieta/arcos", x, suelo + 6, z, 0, ESCALA, LUZ);
		pieza(nivel, "glorieta/cristal", x, suelo + 6, z, 0, ESCALA, LUZ);
		// Sin luz propia: así de noche no destaca del resto del suelo. El juego mide la que hay en sus pies: con ellos bajo tierra salía negro.
		pieza(nivel, "glorieta/suelo", x, suelo + SOBRE_LOSA, z, 0, MOSAICO, 0, null);
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("vitrinas")) {
			escaparate(nivel, e.getAsJsonObject());
		}
	}

	/** Lo que enseñan en grande los escaparates de las tiendas (interiores.py). El modelo es el mismo del objeto que se vende. */
	private static void escaparate(ServerLevel nivel, JsonObject o) {
		String modelo = o.get("modelo").getAsString();
		// «minecraft:» delante: un objeto del juego.
		boolean delJuego = modelo.startsWith("minecraft:");
		if (!delJuego && Esculpidas.class.getResource("/assets/calvoscraft/items/" + modelo + ".json") == null) {
			return;
		}
		float escala = o.get("e").getAsFloat();
		Quaternionf giro = new Quaternionf().rotateY((float) Math.toRadians(-o.get("giro").getAsFloat()));
		Vida.poner(de(o, "x"), de(o, "y"), de(o, "z"), () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, delJuego ? "obra" : modelo, j -> delJuego ? !Adorno.esBedrock(j) : Adorno.conGraficos(j));
			if (delJuego) {
				f.setItemStack(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(modelo))));
			}
			f.setTransformation(Adorno.forma(0, 0, 0, giro, escala));
			return f;
		});
	}

	private static void maquina(ServerLevel nivel, String modelo, double x, double suelo, double z, float giro) {
		pieza(nivel, modelo + "/base", x, suelo + 6, z, giro, ESCALA, LUZ);
		pieza(nivel, modelo + "/tapa", x, suelo + 14, z, giro, ESCALA, LUZ);
		pieza(nivel, modelo + "/cristal", x, suelo + 11.25, z, giro, ESCALA, LUZ);
	}

	private static double de(JsonObject o, String clave) {
		return o.get(clave).getAsDouble();
	}

	/** Una escultura entera. Un modelo mide 3 bloques por cada punto de escala. */
	private static void pieza(ServerLevel nivel, String modelo, double x, double y, double z, float giro, float escala, Brightness luz) {
		pieza(nivel, modelo, x, y, z, giro, escala, 1.5F * escala, luz);
	}

	/**
	 * @param giro hacia dónde mira, como la vista de un jugador: 0, al sur; -90, al este
	 * @param medio lo que ocupa por encima y por debajo de su centro; 0, una lámina tumbada
	 */
	private static void pieza(ServerLevel nivel, String modelo, double x, double y, double z, float giro, float escala, float medio, Brightness luz) {
		// Con su tamaño, el cliente no la dibuja cuando queda a la espalda; lo mide desde los pies: por eso va abajo del todo y el dibujo se sube.
		Vida.poner(x, y - medio, z, () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
			f.setTransformation(Adorno.forma(0, medio, 0, new Quaternionf().rotateY((float) Math.toRadians(-giro)), escala));
			f.setBrightnessOverride(luz);
			f.setViewRange(3);
			f.setWidth(3 * escala * 1.42F);
			f.setHeight(Math.max(2 * medio, 0.1F)); // Sin alto, la dibujaría siempre.
			return f;
		});
		Vida.poner(x, y, z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(modelo)).con("giro", giro));
	}
}
