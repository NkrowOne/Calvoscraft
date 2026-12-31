package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.WaypointSharingHandler;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;
import xaero.map.mods.SupportMods;

/** Los sitios guardados son los puntos de Xaero de siempre, en sus mismos archivos: los que ya tenía cada jugador siguen ahí. */
public final class Puntos {
	/** Sin altura, para los sitios que se marcan en una parte del mapa sin explorar. */
	static final int SIN_ALTURA = 32767;
	private static final Pattern NUMERO = Pattern.compile("-?\\d{1,8}(?:\\.\\d+)?");

	private Puntos() {
	}

	/** /tp solo lo reciben los administradores: al resto de los jugadores, el servidor no se lo ofrece. */
	public static boolean puedeTp() {
		var conexion = Minecraft.getInstance().getConnection();
		return conexion != null && conexion.getCommands().getRoot().getChild("tp") != null;
	}

	private static MinimapSession sesion() {
		return BuiltInHudModules.MINIMAP.getCurrentSession();
	}

	/** Donde se guardan los de la dimensión en la que está el jugador, o null si Xaero todavía no está listo. */
	static MinimapWorld mundo() {
		MinimapSession s = sesion();
		return s == null ? null : s.getWorldManager().getCurrentWorld();
	}

	/** Los del jugador, sin las marcas de muerte: para eso están nuestras tumbas. */
	static List<Waypoint> todos() {
		List<Waypoint> l = new ArrayList<>();
		MinimapWorld m = mundo();
		if (m != null) {
			for (WaypointSet grupo : m.getIterableWaypointSets()) {
				for (Waypoint w : grupo.getWaypoints()) {
					if (!w.getPurpose().isDeath()) {
						l.add(w);
					}
				}
			}
		}
		return l;
	}

	static boolean esDestino(Waypoint w) {
		return w.getPurpose() == WaypointPurpose.DESTINATION;
	}

	static void guardar(MinimapWorld m) {
		try {
			sesion().getWorldManagerIO().saveWorld(m);
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se han podido guardar los sitios del mapa", e);
		}
		refrescar();
	}

	static void refrescar() {
		if (SupportMods.minimap()) {
			SupportMods.xaeroMinimap.requestWaypointsRefresh();
		}
	}

	static void anadir(MinimapWorld m, Waypoint w) {
		m.getCurrentWaypointSet().add(w);
		guardar(m);
	}

	static void borrar(Waypoint w) {
		MinimapWorld m = mundo();
		if (m != null) {
			m.getIterableWaypointSets().forEach(grupo -> grupo.remove(w));
			guardar(m);
		}
	}

	static void alternar(Waypoint w) {
		w.setDisabled(!w.isDisabled());
		guardar(mundo());
	}

	/** Pone la marca que guía hasta allí, en lugar de la anterior. No se guarda, y Xaero la retira al llegar. */
	static void ir(String nombre, int x, int y, int z) {
		MinimapWorld m = mundo();
		Minecraft mc = Minecraft.getInstance();
		if (m == null || mc.player == null) {
			return;
		}
		dejarDeIr();
		m.getCurrentWaypointSet().add(new Waypoint(x, y == SIN_ALTURA ? mc.player.getBlockY() : y, z, nombre, "!", WaypointColor.GOLD, WaypointPurpose.DESTINATION, true, false));
		refrescar();
		mc.gui.setScreen(null);
	}

	static void dejarDeIr() {
		MinimapWorld m = mundo();
		if (m != null) {
			todos().stream().filter(Puntos::esDestino).toList().forEach(w -> m.getIterableWaypointSets().forEach(grupo -> grupo.remove(w)));
			refrescar();
		}
	}

	/** Lo escribe en el chat; quien lleve el mapa puede guardárselo desde ahí. */
	static void compartir(Waypoint w) {
		WaypointSharingHandler s = sesion().getWaypointSession().getSharing();
		s.shareWaypoint(null, w, mundo());
		s.onShareConfirmationResult(true); // La pregunta ya la ha hecho nuestro menú.
	}

	static double lejos(int x, int z) {
		var j = Minecraft.getInstance().player;
		return j == null ? 0 : Math.hypot(x + 0.5 - j.getX(), z + 0.5 - j.getZ());
	}

	static String distancia(int x, int z) {
		double d = lejos(x, z);
		return d < 1000 ? "a " + Math.round(d) + " bloques" : String.format(Locale.of("es", "ES"), "a %.1f km", d / 1000);
	}

	/** «120 64 -300», «120, -300» o «X: 120 Z: -300». Sin altura si solo hay dos números. @return null si no son unas coordenadas */
	static int[] coordenadas(String t) {
		if (!t.matches("(?i)[xyz:=,;\\s\\d.()-]+")) {
			return null;
		}
		List<Integer> n = new ArrayList<>();
		for (Matcher m = NUMERO.matcher(t); m.find();) {
			n.add(Mth.floor(Double.parseDouble(m.group())));
		}
		return n.size() == 2 ? new int[] {n.get(0), SIN_ALTURA, n.get(1)} : n.size() == 3 ? new int[] {n.get(0), n.get(1), n.get(2)} : null;
	}

	static String escribir(int x, int y, int z) {
		return "X " + x + (y == SIN_ALTURA ? "" : "  Y " + y) + "  Z " + z;
	}

	/** Dentro de la frontera del mundo. */
	static boolean cabe(int x, int z) {
		var nivel = Minecraft.getInstance().level;
		return nivel != null && nivel.getWorldBorder().isWithinBounds(x, z);
	}
}
