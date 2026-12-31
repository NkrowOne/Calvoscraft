package gg.calvos.craft.juego;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.LugaresPayload.Lugar;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Las casas de «/casa». Las guarda Solstice, que no publica ninguna biblioteca con la que compilar: si una versión nueva cambia por dentro, dejan de salir en el mapa y nada más. */
public final class Casas {
	/** Las partes de «/casa»: una casa que se llamara así no se podría usar. */
	private static final Set<String> PARTES = Set.of("guardar", "borrar", "lista", "renombrar");
	private static final String MODULO = "me.alexdevs.solstice.modules.home.HomeModule", DATOS = "me.alexdevs.solstice.modules.home.data.HomePlayerData";
	private static boolean sinCasas, sinTope;

	private Casas() {
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> todas(UUID id) throws ReflectiveOperationException {
		Object jugadores = Class.forName("me.alexdevs.solstice.Solstice").getField("playerData").get(null);
		Object suyo = jugadores.getClass().getMethod("get", UUID.class).invoke(jugadores, id);
		Object datos = suyo.getClass().getMethod("getData", Class.class).invoke(suyo, Class.forName(DATOS));
		return (Map<String, Object>) datos.getClass().getField("homes").get(datos);
	}

	/** Las suyas, para el mapa. */
	static List<Lugar> de(UUID id) {
		List<Lugar> l = new ArrayList<>();
		if (sinCasas) {
			return l;
		}
		try {
			for (Map.Entry<String, Object> e : new TreeMap<>(todas(id)).entrySet()) {
				Object s = e.getValue();
				var mundo = ResourceKey.create(Registries.DIMENSION, Identifier.parse((String) s.getClass().getMethod("getWorld").invoke(s)));
				l.add(new Lugar("cama", nombre(e.getKey()), mundo, medida(s, "getX"), medida(s, "getY"), medida(s, "getZ"), "casa " + e.getKey()));
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			sinCasas = true;
			CalvosCraft.LOG.warn("Las casas no saldrán en el mapa: no se pueden leer", e);
		}
		return l;
	}

	/** Cuántas puede guardar, con la misma cuenta que hace Solstice; 0 si no tiene límite o no se sabe. */
	static int tope(ServerPlayer j) {
		if (sinTope) {
			return 0;
		}
		try {
			Class<?> permisos = Class.forName("me.lucko.fabric.api.permissions.v0.Permissions");
			Object modulo = Class.forName("me.alexdevs.solstice.modules.ModuleProvider").getField("HOME").get(null);
			String sinLimite = null;
			for (Object orden : (Iterable<?>) modulo.getClass().getMethod("getCommands").invoke(modulo)) {
				if (orden.getClass().getSimpleName().equals("SetHomeCommand")) {
					sinLimite = (String) orden.getClass().getMethod("getPermissionNode", String.class).invoke(orden, "unlimited");
				}
			}
			if (sinLimite != null && (boolean) permisos.getMethod("check", Entity.class, String.class, int.class).invoke(null, j, sinLimite, 3)) {
				return 0;
			}
			Object ajustes = Class.forName(MODULO).getMethod("getConfig").invoke(modulo);
			var comprueba = permisos.getMethod("check", Entity.class, String.class);
			int tope = 0;
			for (Map.Entry<?, ?> e : ((Map<?, ?>) ajustes.getClass().getField("homes").get(ajustes)).entrySet()) {
				if ((boolean) comprueba.invoke(null, j, "group." + e.getKey())) {
					tope = Math.max(tope, (int) e.getValue());
				}
			}
			return tope;
		} catch (ReflectiveOperationException | RuntimeException e) {
			sinTope = true;
			CalvosCraft.LOG.warn("No se sabe cuántas casas puede guardar cada jugador: el mapa no dirá el límite", e);
			return 0;
		}
	}

	static CompletableFuture<Suggestions> sugerir(CommandContext<CommandSourceStack> c, SuggestionsBuilder b) {
		try {
			return SharedSuggestionProvider.suggest(todas(c.getSource().getPlayerOrException().getUUID()).keySet(), b);
		} catch (ReflectiveOperationException | RuntimeException | CommandSyntaxException e) {
			return b.buildFuture();
		}
	}

	static void renombrar(ServerPlayer j, String antes, String ahora) {
		try {
			Map<String, Object> casas = todas(j.getUUID());
			if (!casas.containsKey(antes)) {
				j.sendSystemMessage(Texto.aviso("&cNo tienes ninguna casa con el nombre &e" + antes + "&c. ").append(Texto.boton("&e[Ver mis casas]", "/casa lista", "&7Haz clic para abrir la lista")));
			} else if (PARTES.contains(ahora)) {
				j.sendSystemMessage(Texto.aviso("&cUna casa no puede llamarse &e" + ahora + "&c. Elige otro nombre."));
			} else if (casas.containsKey(ahora)) {
				j.sendSystemMessage(Texto.aviso("&cYa tienes una casa con el nombre &e" + ahora + "&c. Elige otro."));
			} else {
				casas.put(ahora, casas.remove(antes));
				j.sendSystemMessage(Texto.aviso("&fTu casa se llama ahora &e" + ahora + "&f. Vuelve con &e/casa" + (ahora.equals("casa") ? "" : " " + ahora) + "&f."));
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se ha podido renombrar la casa", e);
			j.sendSystemMessage(Texto.aviso("&cNo se ha podido cambiar el nombre de la casa."));
		}
	}

	/** «casa» es la que se guarda sin nombre; los espacios se guardan como guiones bajos. */
	private static String nombre(String clave) {
		return clave.equals("casa") ? "Mi casa" : clave.replace('_', ' ');
	}

	private static int medida(Object sitio, String cual) throws ReflectiveOperationException {
		return Mth.floor((double) sitio.getClass().getMethod(cual).invoke(sitio));
	}
}
