package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.SitioPayload;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;
import xaero.map.mods.SupportMods;

/** Los sitios guardados son los puntos de Xaero de siempre, en sus mismos archivos: los que ya tenía cada jugador siguen ahí. */
public final class Puntos {
	/** Sin altura, para los sitios que se marcan en una parte del mapa sin explorar. */
	static final int SIN_ALTURA = SitioPayload.SIN_ALTURA;
	private static final Pattern NUMERO = Pattern.compile("-?\\d{1,8}(?:\\.\\d+)?");

	private Puntos() {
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

	/** La marca que guía al jugador, o null. */
	static Waypoint destino() {
		return todos().stream().filter(Puntos::esDestino).findFirst().orElse(null);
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
			dejarDeIr(w.getX(), w.getZ());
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
		quitarGuia(w -> true);
	}

	/** Si la guía llevaba a ese sitio, también se retira: sin esto seguiría en los dos mapas hasta que el jugador llegara. */
	static void dejarDeIr(int x, int z) {
		quitarGuia(w -> w.getX() == x && w.getZ() == z);
	}

	/** En todas las dimensiones: puede haberse puesto en otra. */
	private static void quitarGuia(Predicate<Waypoint> cual) {
		MinimapSession s = sesion();
		MinimapWorld m = mundo();
		if (m == null) {
			return;
		}
		for (MinimapWorld otro : s.getWorldManager().getCurrentRootContainer().getAllWorldsIterable()) {
			for (WaypointSet grupo : otro.getIterableWaypointSets()) {
				List<Waypoint> sobran = new ArrayList<>();
				grupo.getWaypoints().forEach(w -> {
					if (esDestino(w) && cual.test(w)) {
						sobran.add(w);
					}
				});
				sobran.forEach(grupo::remove);
			}
		}
		refrescar();
	}

	/** Si ahora se guía al jugador hasta ahí. */
	static boolean guiaA(int x, int z) {
		Waypoint w = destino();
		return w != null && w.getX() == x && w.getZ() == z;
	}

	static double lejos(int x, int z) {
		var j = Minecraft.getInstance().player;
		return j == null ? 0 : Math.hypot(x + 0.5 - j.getX(), z + 0.5 - j.getZ());
	}

	static String distancia(int x, int z) {
		double d = lejos(x, z);
		long n = Math.round(d);
		return d < 1000 ? "a " + n + (n == 1 ? " bloque" : " bloques") : String.format(Locale.of("es", "ES"), "a %.1f km", d / 1000);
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
