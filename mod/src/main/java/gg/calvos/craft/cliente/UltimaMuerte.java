package gg.calvos.craft.cliente;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;

/**
 * «Última muerte» sobre el mundo y en el minimapa. Las marcas de Xaero se acumulan muerte tras muerte: aquí no se dibujan.
 * En su lugar sale una sola, donde señala la brújula de la tumba, y solo con ella en la mano.
 */
public final class UltimaMuerte {
	/** Sobre el mundo, solo de cerca: de lejos ya guían la brújula y el menú de la tumba. En el minimapa, bastante más; en el mapa grande, siempre. */
	private static final int EN_EL_MUNDO = 250, EN_EL_MINIMAPA = 2000;
	/** Hasta aquí se ve entera; a partir de aquí se va haciendo más pequeña y transparente. */
	private static final int CERCA = 25;
	private static final float MENOR = 0.8F, TENUE = 0.45F;
	/** Más allá de unos 100 metros sobra el nombre: bastan la calavera y la distancia, en pequeño. */
	private static final float CON_NOMBRE = 0.66F;

	/** Cómo se llama en el servidor; aquí llega como una brújula de Minecraft, con su nombre entre los datos. */
	private static final String BRUJULA = "universal_graves:grave_compass";
	private static Waypoint marca;

	private UltimaMuerte() {
	}

	/** Las marcas del jugador, y la de la tumba si toca verla. La distancia es la horizontal, en bloques de la dimensión en la que está. */
	public static Stream<Waypoint> visibles(List<Waypoint> marcas, double escalaDelMapa, boolean enElMundo) {
		Stream<Waypoint> suyas = marcas.stream().filter(m -> !m.getPurpose().isDeath());
		Waypoint tumba = tumba(escalaDelMapa);
		return tumba == null || distancia(tumba, escalaDelMapa) > (enElMundo ? EN_EL_MUNDO : EN_EL_MINIMAPA) ? suyas : Stream.concat(suyas, Stream.of(tumba));
	}

	private static Waypoint tumba(double escalaDelMapa) {
		Minecraft juego = Minecraft.getInstance();
		if (juego.player == null || juego.level == null) {
			return null;
		}
		GlobalPos sitio = senala(juego.player.getMainHandItem());
		sitio = sitio == null ? senala(juego.player.getOffhandItem()) : sitio;
		if (sitio == null || sitio.dimension() != juego.level.dimension()) {
			return null;
		}
		double escala = juego.level.dimensionType().coordinateScale() / escalaDelMapa;
		int x = (int) Math.floor(sitio.pos().getX() * escala), y = sitio.pos().getY(), z = (int) Math.floor(sitio.pos().getZ() * escala);
		if (marca == null || marca.getX() != x || marca.getY() != y || marca.getZ() != z) {
			marca = new Waypoint(x, y, z, "gui.xaero_deathpoint", "D", WaypointColor.BLACK, WaypointPurpose.DEATH, true);
		}
		return marca;
	}

	/** Donde apunta, si es la brújula de una tumba y no una imantada cualquiera. */
	private static GlobalPos senala(ItemStack objeto) {
		LodestoneTracker iman = objeto.get(DataComponents.LODESTONE_TRACKER);
		return iman != null && objeto.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().toString().contains(BRUJULA) ? iman.target().orElse(null) : null;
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
