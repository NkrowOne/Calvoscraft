package gg.calvos.craft.cliente;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import xaero.common.minimap.waypoints.Waypoint;

/** Las marcas de «Última muerte» y «Muerte anterior» de los mapas de Xaero, que él muestra a cualquier distancia: aquí, solo desde cerca. */
public final class UltimaMuerte {
	/** Sobre el mundo, solo de cerca: de lejos ya guían la brújula y el menú de la tumba. En el minimapa, bastante más; en el mapa grande, siempre. */
	private static final int EN_EL_MUNDO = 250, EN_EL_MINIMAPA = 2000;
	/** Hasta aquí se ve entera; a partir de aquí se va haciendo más pequeña y transparente. */
	private static final int CERCA = 25;
	private static final float MENOR = 0.8F, TENUE = 0.45F;
	/** Más allá de unos 100 metros sobra el nombre: bastan la calavera y la distancia, en pequeño. */
	private static final float CON_NOMBRE = 0.66F;

	private UltimaMuerte() {
	}

	/** Si no toca verla. La distancia es la horizontal, en bloques de la dimensión en la que está el jugador. */
	public static boolean lejos(Waypoint marca, double escalaDelMapa, boolean enElMundo) {
		return marca.getPurpose().isDeath() && distancia(marca, escalaDelMapa) > (enElMundo ? EN_EL_MUNDO : EN_EL_MINIMAPA);
	}

	/** De 1, al lado, a 0, a punto de desaparecer. Las marcas del jugador, siempre 1. */
	public static float cercania(Waypoint marca, double escalaDelMapa) {
		return marca.getPurpose().isDeath() ? (float) Math.clamp(1 - (distancia(marca, escalaDelMapa) - CERCA) / (EN_EL_MUNDO - CERCA), 0, 1) : 1;
	}

	public static float tamano(float cercania) {
		return MENOR + (1 - MENOR) * cercania;
	}

	public static boolean breve(float cercania) {
		return cercania < CON_NOMBRE;
	}

	public static float opacidad(float cercania) {
		return TENUE + (1 - TENUE) * cercania;
	}

	private static double distancia(Waypoint marca, double escalaDelMapa) {
		Minecraft juego = Minecraft.getInstance();
		Entity ojos = juego.getCameraEntity();
		if (ojos == null || juego.level == null) {
			return 0;
		}
		double escala = juego.level.dimensionType().coordinateScale() / escalaDelMapa;
		return Math.hypot(marca.getX(escala) + 0.5 - ojos.getX(), marca.getZ(escala) + 0.5 - ojos.getZ());
	}
}
