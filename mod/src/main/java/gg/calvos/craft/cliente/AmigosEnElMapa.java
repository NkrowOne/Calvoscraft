package gg.calvos.craft.cliente;

import gg.calvos.craft.red.AmigosPayload;
import gg.calvos.craft.red.AmigosPayload.Amigo;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.common.HudMod;
import xaero.hud.minimap.player.tracker.system.IRenderedPlayerTracker;
import xaero.hud.minimap.player.tracker.system.ITrackedPlayerReader;
import xaero.map.WorldMap;
import xaero.map.radar.tracker.system.IPlayerTrackerSystem;

/**
 * Los amigos en el minimapa y en el mapa grande de Xaero, con su cara. Usa sus «jugadores seguidos», pensados para los mods de grupos:
 * quién sale lo decide el servidor (juego/Amigos.java), y los ajustes de Xaero para quitarlos o cambiar su tamaño siguen funcionando.
 */
public final class AmigosEnElMapa {
	private static final String NOMBRE = "calvoscraft";
	private static volatile List<Amigo> amigos = List.of();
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
