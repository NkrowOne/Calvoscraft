package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Postes;
import gg.calvos.craft.red.LugaresPayload;
import gg.calvos.craft.red.LugaresPayload.Lugar;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Lo que sale en el mapa de quien lleva el modpack: la ciudad con sus postes, y sus parcelas, sus casas y sus bases. Cada uno recibe solo lo suyo.
 * El globo de carga no: encontrarlo por el rumbo que se anuncia es el juego.
 */
public final class Lugares {
	private static final int CADA = 40;
	/** Lo último que recibió cada uno: solo se manda si cambia algo. */
	private static final Map<UUID, LugaresPayload> ENVIADO = new HashMap<>();
	private static boolean sinCasas;

	private Lugares() {
	}

	public static void olvidar(UUID id) {
		ENVIADO.remove(id);
	}

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % CADA != 13) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (!ServerPlayNetworking.canSend(j, LugaresPayload.TYPE) || !Sesion.iniciada(j)) {
				continue;
			}
			LugaresPayload p = new LugaresPayload(de(j.getUUID()));
			if (!p.equals(ENVIADO.put(j.getUUID(), p))) {
				ServerPlayNetworking.send(j, p);
			}
		}
	}

	private static List<Lugar> de(UUID id) {
		List<Lugar> l = new ArrayList<>();
		l.add(lugar("bienvenida", "Ciudad", Level.OVERWORLD, Plano.SPAWN, "ciudad"));
		List<Plano.Parcela> parcelas = Parcelas.de(id);
		for (Plano.Parcela p : parcelas) {
			l.add(lugar("parcela", parcelas.size() == 1 ? "Mi parcela" : "Parcela " + p.id(), Level.OVERWORLD, p.umbral(), "parcela ir " + p.id()));
		}
		l.addAll(casas(id));
		List<Bases.Base> bases = Bases.de(id).bases;
		for (int i = 0; i < bases.size(); i++) {
			l.add(lugar("base", bases.size() == 1 ? "Mi base" : "Base " + (i + 1), Level.OVERWORLD, bases.get(i).sitio(), ""));
		}
		for (Postes.Poste p : Postes.TODOS) {
			l.add(lugar("poste", p.nombre(), Level.OVERWORLD, BlockPos.containing(p.x(), p.y(), p.z()), ""));
		}
		return l;
	}

	private static Lugar lugar(String figura, String nombre, ResourceKey<Level> mundo, BlockPos p, String orden) {
		return new Lugar(figura, nombre, mundo, p.getX(), p.getY(), p.getZ(), orden);
	}

	/** Las guarda Solstice, que no publica ninguna biblioteca con la que compilar. */
	private static List<Lugar> casas(UUID id) {
		List<Lugar> l = new ArrayList<>();
		if (sinCasas) {
			return l;
		}
		try {
			Object todos = Class.forName("me.alexdevs.solstice.Solstice").getField("playerData").get(null);
			Object suyo = todos.getClass().getMethod("get", UUID.class).invoke(todos, id);
			Object datos = suyo.getClass().getMethod("getData", Class.class).invoke(suyo, Class.forName("me.alexdevs.solstice.modules.home.data.HomePlayerData"));
			for (Map.Entry<?, ?> e : new TreeMap<>((Map<?, ?>) datos.getClass().getField("homes").get(datos)).entrySet()) {
				Object s = e.getValue();
				String nombre = (String) e.getKey();
				ResourceKey<Level> mundo = ResourceKey.create(Registries.DIMENSION, Identifier.parse((String) s.getClass().getMethod("getWorld").invoke(s)));
				l.add(new Lugar("cama", nombre.equals("casa") ? "Mi casa" : nombre, mundo, medida(s, "getX"), medida(s, "getY"), medida(s, "getZ"), "casa " + nombre));
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			sinCasas = true;
			CalvosCraft.LOG.warn("Las casas no saldrán en el mapa: no se pueden leer", e);
		}
		return l;
	}

	private static int medida(Object sitio, String cual) throws ReflectiveOperationException {
		return Mth.floor((double) sitio.getClass().getMethod(cual).invoke(sitio));
	}
}
