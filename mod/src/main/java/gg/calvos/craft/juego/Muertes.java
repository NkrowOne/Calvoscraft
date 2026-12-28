package gg.calvos.craft.juego;

import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Las muertes contadas en español para Discord: el servidor solo trae sus textos en inglés. */
final class Muertes {
	private static final Map<String, String> BICHOS = Map.ofEntries(
		Map.entry("zombie", "un zombi"), Map.entry("zombie_villager", "un aldeano zombi"), Map.entry("husk", "un zombi del desierto"), Map.entry("drowned", "un ahogado"),
		Map.entry("skeleton", "un esqueleto"), Map.entry("stray", "un esqueleto helado"), Map.entry("bogged", "un esqueleto del pantano"), Map.entry("parched", "un esqueleto reseco"),
		Map.entry("wither_skeleton", "un esqueleto del Wither"), Map.entry("creeper", "un creeper"), Map.entry("spider", "una araña"), Map.entry("cave_spider", "una araña de cueva"),
		Map.entry("enderman", "un enderman"), Map.entry("witch", "una bruja"), Map.entry("phantom", "un fantasma"), Map.entry("slime", "un slime"),
		Map.entry("magma_cube", "un cubo de magma"), Map.entry("silverfish", "un lepisma"), Map.entry("pillager", "un saqueador"), Map.entry("vindicator", "un vindicador"),
		Map.entry("evoker", "un invocador"), Map.entry("vex", "un ánima"), Map.entry("ravager", "un devastador"), Map.entry("blaze", "un blaze"),
		Map.entry("ghast", "un ghast"), Map.entry("hoglin", "un hoglin"), Map.entry("zoglin", "un zoglin"), Map.entry("piglin", "un piglin"),
		Map.entry("piglin_brute", "un piglin bruto"), Map.entry("zombified_piglin", "un piglin zombi"), Map.entry("guardian", "un guardián"), Map.entry("elder_guardian", "un guardián anciano"),
		Map.entry("shulker", "un shulker"), Map.entry("breeze", "un breeze"), Map.entry("creaking", "un crujidor"), Map.entry("warden", "el Warden"),
		Map.entry("wither", "el Wither"), Map.entry("ender_dragon", "la dragona del End"), Map.entry("iron_golem", "un gólem de hierro"), Map.entry("wolf", "un lobo"),
		Map.entry("bee", "una abeja"), Map.entry("llama", "una llama"), Map.entry("goat", "una cabra"), Map.entry("polar_bear", "un oso polar")
	);

	private Muertes() {
	}

	static String contar(ServerPlayer victima, DamageSource fuente) {
		String nombre = "**" + victima.getGameProfile().name() + "**";
		Entity quien = fuente.getEntity();
		if (quien instanceof Player p && p != victima) {
			return "⚔️ **" + p.getGameProfile().name() + "** ha dejado sin pelo a " + nombre;
		}
		String por = quien == null || quien == victima ? "" : " por culpa de " + bicho(quien);
		if (fuente.is(DamageTypeTags.IS_EXPLOSION)) {
			return "💥 " + nombre + " ha saltado por los aires" + por;
		}
		if (!por.isEmpty()) {
			return "☠️ " + nombre + " ha caído ante " + bicho(quien);
		}
		if (fuente.is(DamageTypeTags.IS_FALL)) {
			return "🪂 " + nombre + " se ha olvidado el paracaídas";
		}
		if (fuente.is(DamageTypeTags.IS_FIRE)) {
			return "🔥 " + nombre + " se ha tostado la calva";
		}
		if (fuente.is(DamageTypeTags.IS_DROWNING)) {
			return "🌊 " + nombre + " ha descubierto que no tiene branquias";
		}
		if (fuente.is(DamageTypeTags.IS_FREEZING)) {
			return "🥶 " + nombre + " se ha quedado tieso. Un gorro habría ayudado";
		}
		if (fuente.is(DamageTypes.STARVE)) {
			return "🍞 " + nombre + " ha muerto de hambre";
		}
		if (fuente.is(DamageTypes.CACTUS)) {
			return "🌵 " + nombre + " ha abrazado un cactus";
		}
		if (fuente.is(DamageTypes.FELL_OUT_OF_WORLD)) {
			return "🕳️ " + nombre + " se ha caído del mundo";
		}
		return "☠️ " + nombre + " ha pasado a mejor vida";
	}

	private static String bicho(Entity e) {
		return e.hasCustomName() ? e.getCustomName().getString() : BICHOS.getOrDefault(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath(), "un bicho");
	}
}
