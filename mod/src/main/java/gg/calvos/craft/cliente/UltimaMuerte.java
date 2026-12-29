package gg.calvos.craft.cliente;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import xaero.common.minimap.waypoints.Waypoint;

/** Las marcas de «Última muerte» y «Muerte anterior» de los mapas de Xaero, que él muestra a cualquier distancia: aquí, solo desde cerca. */
public final class UltimaMuerte {
	private static final int ALCANCE = 2000;

	private UltimaMuerte() {
	}

	/** Si no toca verla. La distancia es la horizontal, en bloques de la dimensión en la que está el jugador. */
	public static boolean lejos(Waypoint marca, double escalaDelMapa) {
		Minecraft juego = Minecraft.getInstance();
		Entity ojos = juego.getCameraEntity();
		if (!marca.getPurpose().isDeath() || ojos == null || juego.level == null) {
			return false;
		}
		double escala = juego.level.dimensionType().coordinateScale() / escalaDelMapa;
		return Math.hypot(marca.getX(escala) + 0.5 - ojos.getX(), marca.getZ(escala) + 0.5 - ojos.getZ()) > ALCANCE;
	}
}
