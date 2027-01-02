package gg.calvos.craft.cliente;

import gg.calvos.craft.red.AmigosPayload;
import gg.calvos.craft.red.AmigosPayload.Amigo;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.common.HudMod;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.hud.minimap.player.tracker.system.IRenderedPlayerTracker;
import xaero.hud.minimap.player.tracker.system.ITrackedPlayerReader;
import xaero.map.WorldMap;
import xaero.map.radar.tracker.system.IPlayerTrackerSystem;

/**
 * Los amigos en el minimapa y en el mapa grande de Xaero, con su cara. Usa sus «jugadores seguidos», pensados para los mods de grupos:
 * quién sale lo decide el servidor (juego/Amigos.java), y los ajustes de Xaero para quitarlos o cambiar su tamaño siguen funcionando.
 * En el mapa grande salen todos. En el minimapa y sobre el mundo, solo los que están a media distancia y aquel hasta el que guía el mapa.
 */
public final class AmigosEnElMapa {
	private static final String NOMBRE = "calvoscraft";
	/** En el minimapa y sobre el mundo, ni los que están al lado ni los que están muy lejos, en bloques (pedido por el dueño el 2-1-2027). */
	private static final int CERCA = 100, LEJOS = 1000;
	/** Lo que hay que adentrarse para volver a salir: sin esto, la cara parpadearía al andar junto al límite. */
	private static final int VUELVE_CERCA = 10, VUELVE_LEJOS = 50;
	static volatile List<Amigo> amigos = List.of();
	/** Los que salen ahora en el minimapa y, de cada amigo, si salía la última vez que se miró. */
	private static volatile List<Amigo> aMedias = List.of();
	private static Map<UUID, Boolean> salia = Map.of();
	/** El amigo hasta el que guía el mapa, y la marca que lo hace: cuando se retira, vuelve a ser uno más. */
	private static UUID guiado;
	private static Waypoint guia;
	private static boolean minimapa = !FabricLoader.getInstance().isModLoaded("xaerominimap"), mapa = !FabricLoader.getInstance().isModLoaded("xaeroworldmap");

	private AmigosEnElMapa() {
	}

	public static void recibir(AmigosPayload p) {
		amigos = p == null ? List.of() : List.copyOf(p.amigos());
	}

	/** Xaero termina de prepararse después que los demás mods: se espera a que esté. */
	public static void tic(Minecraft mc) {
		if (!minimapa) {
			minimapa = EnElMinimapa.apuntar();
		}
		if (!mapa) {
			mapa = EnElMapaGrande.apuntar();
		}
		elegir(mc);
	}

	private static void elegir(Minecraft mc) {
		if (mc.player == null || amigos.isEmpty()) {
			aMedias = List.of();
			salia = Map.of();
			return;
		}
		Map<UUID, Boolean> sale = new HashMap<>();
		for (Amigo a : amigos) {
			if (esGuiado(a.id()) && a.mundo() == mc.player.level().dimension() && (guia.getX() != a.x() || guia.getZ() != a.z())) { // Va con él: si no, llevaría a donde estaba.
				guia.setX(a.x());
				guia.setY(a.y());
				guia.setZ(a.z());
				Puntos.refrescar();
			}
			sale.put(a.id(), a.mundo() == mc.player.level().dimension() && aMediaDistancia(Puntos.lejos(a.x(), a.z()), salia.get(a.id())));
		}
		salia = sale;
		aMedias = amigos.stream().filter(a -> sale.get(a.id()) || esGuiado(a.id())).toList();
	}

	/** @param salia si se le veía antes, o null si acaba de aparecer */
	static boolean aMediaDistancia(double d, Boolean salia) {
		boolean vuelve = salia != null && !salia;
		return d > CERCA + (vuelve ? VUELVE_CERCA : 0) && d <= LEJOS - (vuelve ? VUELVE_LEJOS : 0);
	}

	/** Guía hasta ese amigo, aunque se mueva. Mientras dure, se le ve a cualquier distancia. */
	static void guiar(Amigo a, String nombre) {
		Puntos.ir(nombre, a.x(), a.y(), a.z());
		guiado = a.id();
		guia = Puntos.destino();
	}

	public static boolean esGuiado(UUID quien) {
		return quien.equals(guiado) && guia != null && Puntos.destino() == guia;
	}

	/** El ajuste es el de Xaero, «Mostrar amigos en el minimapa»: lo guarda él, y quien ya lo hubiera quitado allí lo encuentra quitado. */
	static boolean seVen() {
		return HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getEffective(MinimapProfiledConfigOptions.TRACKED_PLAYERS_ON_MINIMAP);
	}

	/** Solo cambia lo que ve este jugador: sus amigos lo siguen viendo a él. */
	static void alternar() {
		boolean si = !seVen();
		var ajustes = HudMod.INSTANCE.getHudConfigs();
		var perfil = ajustes.getClientConfigManager().getCurrentProfile();
		perfil.set(MinimapProfiledConfigOptions.TRACKED_PLAYERS_ON_MINIMAP, si);
		perfil.set(MinimapProfiledConfigOptions.TRACKED_PLAYERS_IN_WORLD, si);
		ajustes.getClientConfigProfileIO().save(perfil);
	}

	/** Aparte, para que cada mapa pueda faltar sin que falle el otro. */
	private static final class EnElMinimapa implements IRenderedPlayerTracker<Amigo>, ITrackedPlayerReader<Amigo> {
		static boolean apuntar() {
			if (HudMod.INSTANCE == null || HudMod.INSTANCE.getRenderedPlayerTrackerManager() == null) {
				return false;
			}
			HudMod.INSTANCE.getRenderedPlayerTrackerManager().register(NOMBRE, new EnElMinimapa());
			return true;
		}

		@Override
		public ITrackedPlayerReader<Amigo> getReader() {
			return this;
		}

		@Override
		public Iterator<Amigo> getTrackedPlayerIterator() {
			return aMedias.iterator();
		}

		@Override
		public UUID getId(Amigo a) {
			return a.id();
		}

		@Override
		public double getX(Amigo a) {
			return a.x() + 0.5;
		}

		@Override
		public double getY(Amigo a) {
			return a.y();
		}

		@Override
		public double getZ(Amigo a) {
			return a.z() + 0.5;
		}

		@Override
		public ResourceKey<Level> getDimension(Amigo a) {
			return a.mundo();
		}
	}

	private static final class EnElMapaGrande implements IPlayerTrackerSystem<Amigo>, xaero.map.radar.tracker.system.ITrackedPlayerReader<Amigo> {
		static boolean apuntar() {
			if (WorldMap.playerTrackerSystemManager == null) {
				return false;
			}
			WorldMap.playerTrackerSystemManager.register(NOMBRE, new EnElMapaGrande());
			return true;
		}

		@Override
		public xaero.map.radar.tracker.system.ITrackedPlayerReader<Amigo> getReader() {
			return this;
		}

		@Override
		public Iterator<Amigo> getTrackedPlayerIterator() {
			return amigos.iterator();
		}

		@Override
		public UUID getId(Amigo a) {
			return a.id();
		}

		@Override
		public double getX(Amigo a) {
			return a.x() + 0.5;
		}

		@Override
		public double getY(Amigo a) {
			return a.y();
		}

		@Override
		public double getZ(Amigo a) {
			return a.z() + 0.5;
		}

		@Override
		public ResourceKey<Level> getDimension(Amigo a) {
			return a.mundo();
		}
	}
}
