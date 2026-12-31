package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.RespuestaPayload;
import gg.calvos.craft.red.TumbasPayload;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;

/**
 * «Última muerte» sobre el mundo y en el minimapa. Las marcas de Xaero se acumulan muerte tras muerte: en el servidor se borran, también las que ya hubiera guardadas.
 * En su lugar sale una sola, donde señala la brújula de la tumba, y solo con ella en la mano. Aparte, las tumbas que le quedan por recoger se señalan
 * muy tenues al pasar cerca, con un color según su antigüedad: cuáles son lo decide el servidor (juego/TumbasCerca).
 */
public final class UltimaMuerte {
	/** Sobre el mundo, solo de cerca: de lejos ya guían la brújula y el menú de la tumba. En el minimapa, bastante más; en el mapa grande, siempre. */
	private static final int EN_EL_MUNDO = 250, EN_EL_MINIMAPA = 2000;
	/** Hasta aquí se ve entera; a partir de aquí se va haciendo más pequeña y transparente. */
	private static final int CERCA = 25;
	private static final int AZUL = 0x1C3A6E, NEGRO = 0x0A0B10;
	private static final float MENOR = 0.8F, TENUE = 0.45F;
	/** Más allá de unos 100 metros sobra el nombre: bastan la calavera y la distancia, en pequeño. */
	private static final float CON_NOMBRE = 0.66F;

	/** Cómo se llama en el servidor; aquí llega como una brújula de Minecraft, con su nombre entre los datos. */
	private static final String BRUJULA = "universal_graves:grave_compass";
	/** Hasta aquí se ven sobre el mundo los sitios guardados y las tumbas propias sin brújula. Estas, así de tenues, de cerca y de lejos. */
	private static final int A_LA_VISTA = 1000;
	private static final float TUMBA_CERCA = 0.5F, TUMBA_LEJOS = 0.25F, TUMBA_TAMANO = 0.75F;
	/** Los sitios guardados: enteros hasta aquí y, a partir de aquí, cada vez más pequeños y transparentes, hasta estos mínimos. */
	private static final int SITIO_ENTERO = 60;
	private static final float SITIO_TAMANO = 0.55F, SITIO_TENUE = 0.3F;
	/** De la más reciente a la más antigua, mientras estén protegidas. Una que ya puede abrir cualquiera va en negro. */
	private static final WaypointColor[] COLORES = {WaypointColor.RED, WaypointColor.GOLD, WaypointColor.YELLOW, WaypointColor.DARK_AQUA, WaypointColor.GRAY};

	private static final class Tumba extends Waypoint {
		Tumba(int x, int y, int z, WaypointColor color) {
			super(x, y, z, "gui.xaero_deathpoint", "D", color, WaypointPurpose.DEATH, true);
		}
	}

	private static Waypoint marca;
	private static List<TumbasPayload.Tumba> sitios;
	private static double escalaDeEstas;
	private static ResourceKey<Level> dimension;
	private static List<Tumba> tumbas = List.of();
	/** El mundo de Xaero que ya se ha limpiado. */
	private static MinimapWorld limpio;

	private UltimaMuerte() {
	}

	/** Las marcas del jugador, y la de la tumba si toca verla. La distancia es la horizontal, en bloques de la dimensión en la que está. */
	public static Stream<Waypoint> visibles(List<Waypoint> marcas, double escalaDelMapa, boolean enElMundo) {
		if (!enElServidor()) {
			return marcas.stream(); // Sin nuestras tumbas, las marcas de muerte sí hacen falta.
		}
		limpiar(marcas);
		Stream<Waypoint> suyas = marcas.stream().filter(m -> !m.getPurpose().isDeath() && (!enElMundo || m.isDestination() || distancia(m, escalaDelMapa) <= A_LA_VISTA));
		Waypoint tumba = tumba(escalaDelMapa);
		boolean senalada = tumba != null && distancia(tumba, escalaDelMapa) <= (enElMundo ? EN_EL_MUNDO : EN_EL_MINIMAPA);
		Stream<Waypoint> cerca = cercanas(escalaDelMapa).stream().filter(t -> distancia(t, escalaDelMapa) <= A_LA_VISTA && !(senalada && junto(t, tumba))).map(t -> t);
		return Stream.concat(suyas, senalada ? Stream.concat(cerca, Stream.of(tumba)) : cerca);
	}

	/** La de la brújula ya sale entera: no hace falta otra encima. */
	private static boolean junto(Waypoint a, Waypoint b) {
		return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()) < 24;
	}

	/** Las de esta dimensión. Conservan el color de su puesto, estén o no las demás a la vista. */
	private static List<Tumba> cercanas(double escalaDelMapa) {
		Minecraft juego = Minecraft.getInstance();
		if (juego.level == null) {
			return List.of();
		}
		double escala = juego.level.dimensionType().coordinateScale() / escalaDelMapa;
		List<TumbasPayload.Tumba> ahora = TumbasPropias.sitios;
		if (sitios != ahora || escalaDeEstas != escala || dimension != juego.level.dimension()) {
			sitios = ahora;
			escalaDeEstas = escala;
			dimension = juego.level.dimension();
			List<Tumba> nuevas = new ArrayList<>();
			for (int n = 0; n < ahora.size(); n++) {
				GlobalPos aqui = ahora.get(n).sitio();
				BlockPos p = aqui.pos();
				if (aqui.dimension() == dimension) {
					nuevas.add(new Tumba((int) Math.floor(p.getX() * escala), p.getY(), (int) Math.floor(p.getZ() * escala), ahora.get(n).abierta() ? WaypointColor.BLACK : COLORES[Math.min(n, COLORES.length - 1)]));
				}
			}
			tumbas = nuevas;
		}
		return tumbas;
	}

	/** El fondo de la calavera: negro si ya puede abrirla cualquiera; si no, azul marino en la de la brújula y, en las demás, el color de su antigüedad. */
	public static int fondo(Waypoint marca) {
		return marca.getWaypointColor() == WaypointColor.BLACK ? NEGRO : marca instanceof Tumba ? marca.getWaypointColor().getHex() : AZUL;
	}

	/** En un servidor con este mod, no en un mundo propio ni en otro servidor. */
	public static boolean enElServidor() {
		return !Minecraft.getInstance().hasSingleplayerServer() && ClientPlayNetworking.canSend(RespuestaPayload.TYPE);
	}

	/** Borra de verdad las de muertes anteriores: si solo se ocultaran, seguirían saliendo en el mapa grande. */
	private static void limpiar(List<Waypoint> marcas) {
		MinimapSession sesion = BuiltInHudModules.MINIMAP.getCurrentSession();
		MinimapWorld mundo = sesion == null ? null : sesion.getWorldManager().getCurrentWorld();
		if (mundo == null || mundo == limpio && marcas.stream().noneMatch(m -> m.getPurpose().isDeath())) {
			return;
		}
		limpio = mundo;
		boolean alguna = false;
		for (WaypointSet grupo : mundo.getIterableWaypointSets()) {
			for (Iterator<Waypoint> i = grupo.getWaypoints().iterator(); i.hasNext();) {
				if (i.next().getPurpose().isDeath()) {
					i.remove();
					alguna = true;
				}
			}
		}
		if (alguna) {
			try {
				sesion.getWorldManagerIO().saveWorld(mundo);
			} catch (IOException e) {
				CalvosCraft.LOG.warn("No se han podido guardar las marcas del mapa", e);
			}
		}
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
		WaypointColor color = TumbasPropias.abierta(sitio) ? WaypointColor.BLACK : WaypointColor.DARK_BLUE;
		if (marca == null || marca.getX() != x || marca.getY() != y || marca.getZ() != z || marca.getWaypointColor() != color) {
			marca = new Waypoint(x, y, z, "gui.xaero_deathpoint", "D", color, WaypointPurpose.DEATH, true);
		}
		return marca;
	}

	/** Donde apunta, si es la brújula de una tumba y no una imantada cualquiera. */
	private static GlobalPos senala(ItemStack objeto) {
		LodestoneTracker iman = objeto.get(DataComponents.LODESTONE_TRACKER);
		return iman != null && objeto.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().toString().contains(BRUJULA) ? iman.target().orElse(null) : null;
	}

	/** Si su color es claro: la calavera, entonces, va oscura. */
	public static boolean clara(Waypoint marca) {
		int c = fondo(marca);
		return marca instanceof Tumba && 0.3 * (c >> 16 & 0xFF) + 0.59 * (c >> 8 & 0xFF) + 0.11 * (c & 0xFF) > 140;
	}

	/** Cómo se dibuja una marca en el mundo. Entera, también el destino al que guía el mapa. */
	public record Aspecto(float tamano, float opacidad, boolean breve) {
		public static final Aspecto ENTERA = new Aspecto(1, 1, false);
	}

	/** @param mirada si el jugador la está mirando: entonces lleva su nombre y su distancia, y tiene que leerse bien */
	public static Aspecto aspecto(Waypoint marca, double escalaDelMapa, boolean mirada) {
		if (!marca.getPurpose().isDeath()) {
			if (marca.isDestination() || !enElServidor()) {
				return Aspecto.ENTERA;
			}
			return deLejos(distancia(marca, escalaDelMapa), mirada);
		}
		boolean propia = marca instanceof Tumba;
		// De 1, al lado, a 0, a punto de desaparecer.
		float cercania = (float) Math.clamp(1 - (distancia(marca, escalaDelMapa) - CERCA) / ((propia ? A_LA_VISTA : EN_EL_MUNDO) - CERCA), 0, 1);
		return propia ? new Aspecto(TUMBA_TAMANO, TUMBA_LEJOS + (TUMBA_CERCA - TUMBA_LEJOS) * cercania, true)
			: new Aspecto(MENOR + (1 - MENOR) * cercania, TENUE + (1 - TENUE) * cercania, cercania < CON_NOMBRE);
	}

	/** Un sitio guardado o un amigo, a esa distancia. */
	private static Aspecto deLejos(double distancia, boolean mirada) {
		float cerca = (float) Math.clamp((A_LA_VISTA - distancia) / (A_LA_VISTA - SITIO_ENTERO), 0, 1);
		cerca *= cerca; // Se aligera pronto: a media distancia ya va casi como de lejos.
		return new Aspecto(SITIO_TAMANO + (1 - SITIO_TAMANO) * cerca, mirada ? 1 : SITIO_TENUE + (1 - SITIO_TENUE) * cerca, false);
	}

	/** Un amigo sobre el mundo, a esa distancia, o null si está demasiado lejos para verlo. */
	public static Aspecto amigo(double distancia, boolean mirado) {
		return !enElServidor() ? Aspecto.ENTERA : distancia > A_LA_VISTA ? null : deLejos(distancia, mirado);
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
