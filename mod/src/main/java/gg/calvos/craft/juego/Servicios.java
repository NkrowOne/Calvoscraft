package gg.calvos.craft.juego;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.ciudad.Boceto;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Para qué sirven los edificios sin dependiente: en cada uno, un atril abre el menú que le va, y el agua del balneario cura.
 * Dónde está cada atril lo escribe herramientas/ciudad (ciudad.json, «servicios»); aquí, lo que abre y lo que pone encima.
 */
public final class Servicios {
	/** @param titulo lo que pone sobre el atril */
	private record Servicio(String titulo, String orden) {
	}

	private static final Map<String, Servicio> CUALES = Map.of(
		"recetas", new Servicio("Recetario", "recetas"),
		"ayuda", new Servicio("Guía del servidor", "ayuda"),
		"monedas", new Servicio("Tus monedas", "monedas"),
		"recados", new Servicio("Recados de hoy", "misiones recados"),
		"rumor", new Servicio("El rumor del día", "rumor"),
		"casa", new Servicio("Tus casas", "casa lista"),
		"juegos", new Servicio("Cartelera de juegos", "juegos"),
		"discord", new Servicio("Tu cuenta de Discord", "discord"),
		"coleccion", new Servicio("Tu colección", "perfil coleccion"),
		"descubrir", new Servicio("Lugares por descubrir", "descubrir ciudad")
	);
	private static final Map<BlockPos, Servicio> ATRILES = new HashMap<>();
	private static boolean leido;
	private static final int CADA = 20;
	/** El baño dura un poco más que la siguiente comprobación, para que no parpadee. */
	private static final int BANO = 3 * CADA;
	private static final Set<UUID> EN_EL_AGUA = new HashSet<>();

	private Servicios() {
	}

	private static List<JsonElement> sitios() {
		return Boceto.DATOS.has("servicios") ? Boceto.DATOS.getAsJsonArray("servicios").asList() : List.of();
	}

	private static BlockPos sitio(JsonObject o) {
		return new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
	}

	/** Cada atril, con lo que va escrito encima. */
	public static void rotulos(BiConsumer<BlockPos, String> pon) {
		for (JsonElement e : sitios()) {
			Servicio s = CUALES.get(e.getAsJsonObject().get("clave").getAsString());
			if (s != null) {
				pon.accept(sitio(e.getAsJsonObject()), "&e&l" + s.titulo + "\n&fHaz &e&lclic derecho &faquí");
			}
		}
	}

	/** Qué orden ejecuta el atril de ese bloque, o null si no es uno de ellos. */
	static String en(BlockPos p) {
		if (!leido) {
			leido = true;
			for (JsonElement e : sitios()) {
				Servicio s = CUALES.get(e.getAsJsonObject().get("clave").getAsString());
				if (s != null) {
					ATRILES.put(sitio(e.getAsJsonObject()), s);
				}
			}
		}
		Servicio s = ATRILES.get(p);
		return s == null ? null : s.orden;
	}

	/** Lo que le cuenta el robot de Calvos Inc. a quien no ha vinculado su cuenta de Discord, o null. */
	public static String discord(ServerPlayer j) {
		if (!Sesion.iniciada(j) || Vinculos.nombre(j.getUUID()) != null) {
			return null;
		}
		return Vinculos.premioPendiente(j.getUUID()) ? "Haz clic en mí, vincula tu cuenta de Discord y estas ¤" + Vinculos.PREMIO + " son tuyas. A mí no me dejan gastarlas, joder." : "Haz clic en mí y vincula tu cuenta de Discord: Ivy te avisará por privado de lo que elijas.";
	}

	/** Lo que hace el robot de Calvos Inc. al tocarlo. */
	public static void vincular(ServerPlayer j) {
		usar(j, CUALES.get("discord").orden);
	}

	static void usar(ServerPlayer j, String orden) {
		if (!j.isSpectator() && j.isAlive()) {
			Nombres.hacer(j, orden);
		}
	}

	// --- El balneario ----------------------------------------------------------------------------------------------

	private static boolean enElBalneario(ServerPlayer j) {
		if (!j.isInWater()) {
			return false;
		}
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("edificios")) {
			JsonObject o = e.getAsJsonObject();
			if (o.get("n").getAsString().equals("SPA")) {
				return j.getX() >= o.get("x0").getAsInt() && j.getX() <= o.get("x1").getAsInt() + 1 && j.getZ() >= o.get("z0").getAsInt() && j.getZ() <= o.get("z1").getAsInt() + 1 && j.getY() > o.get("y0").getAsInt();
			}
		}
		return false;
	}

	/** El agua del balneario devuelve la vida y quita los efectos malos. */
	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % CADA != 0) {
			return;
		}
		Set<UUID> ahora = new HashSet<>();
		for (ServerPlayer j : s.overworld().players()) {
			if (!enElBalneario(j) || j.isSpectator() || !j.isAlive()) {
				continue;
			}
			ahora.add(j.getUUID());
			List.copyOf(j.getActiveEffects()).stream().filter(q -> q.getEffect().value().getCategory() == MobEffectCategory.HARMFUL).forEach(q -> j.removeEffect(q.getEffect()));
			j.addEffect(new MobEffectInstance(MobEffects.REGENERATION, BANO, 1, true, false, true));
			if (!EN_EL_AGUA.contains(j.getUUID())) {
				j.sendSystemMessage(Texto.de("&bAgua termal: &fte devuelve la vida y quita los efectos malos"), true);
			}
		}
		EN_EL_AGUA.clear();
		EN_EL_AGUA.addAll(ahora);
	}
}
