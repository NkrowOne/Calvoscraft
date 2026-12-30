package rodaje.servidor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Lo que solo sabe hacer el mod de CalvosCraft: cambiar el pórtico de una parcela, preparar una cuenta, abrir una misión o retirar a Ivy de su sitio. */
final class Propio {
	private static final String JUEGO = "gg.calvos.craft.juego.";

	private static Object plaza;

	private Propio() {
	}

	/** @return falso si el suceso es una orden normal */
	static boolean hacer(MinecraftServer s, JsonObject o) {
		if (!o.has("entrada") && !o.has("cuenta") && !o.has("mision") && !o.has("ivy")) {
			return false;
		}
		String nombre = o.has("de") ? o.get("de").getAsString() : "@camara";
		ServerPlayer j = s.getPlayerList().getPlayers().stream().filter(x -> nombre.equals("@camara") ? !(x instanceof Actor) : x.getGameProfile().name().equals(nombre)).findFirst().orElse(null);
		UUID id = j != null ? j.getUUID() : UUIDUtil.createOfflinePlayerUUID(nombre);
		try {
			if (o.has("cuenta")) {
				Class<?> parcelas = Class.forName(JUEGO + "Parcelas");
				Consumer<Object> cambio = c -> {
					for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("cuenta").entrySet()) {
						try {
							Field f = c.getClass().getDeclaredField(e.getKey());
							f.setAccessible(true);
							f.set(c, new com.google.gson.Gson().fromJson(e.getValue(), f.getGenericType()));
						} catch (ReflectiveOperationException x) {
							throw new IllegalStateException(x);
						}
					}
				};
				metodo(parcelas, "cambiar", 2).invoke(null, id, cambio);
			}
			if (o.has("entrada")) {
				Class<?> clase = Class.forName(JUEGO + "Caprichos$Clase");
				Object entradas = clase.getEnumConstants()[0];
				for (Object x : clase.getEnumConstants()) {
					if (x.toString().equals("ENTRADA")) {
						entradas = x;
					}
				}
				Field lista = clase.getDeclaredField("lista");
				lista.setAccessible(true);
				Object cual = null;
				for (Object x : (List<?>) lista.get(entradas)) {
					Method m = metodo(x.getClass(), "clave", 0);
					if (m.invoke(x).equals(o.get("entrada").getAsString())) {
						cual = x;
					}
				}
				metodo(clase, "poner", 2).invoke(entradas, id, cual);
			}
			if (o.has("ivy")) {
				ivy(o.get("ivy").getAsBoolean());
			}
			if (o.has("mision")) {
				metodo(Class.forName(JUEGO + "MenuMisiones"), "abrir", 2).invoke(null, j, o.get("mision").getAsString());
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(o.toString(), e);
		}
		return true;
	}

	/** Quita a Ivy de la plaza y deja sus muebles y su gato, o la devuelve a su sitio. */
	private static void ivy(boolean esta) throws ReflectiveOperationException {
		Class<?> c = Class.forName("gg.calvos.craft.ciudad.Ivy");
		Field nivel = c.getDeclaredField("nivel");
		nivel.setAccessible(true);
		if (esta) {
			if (plaza != null) {
				nivel.set(null, plaza);
				plaza = null;
				metodo(c, "desmontar", 0).invoke(null);
			}
		} else if (nivel.get(null) != null) {
			for (String s : new String[] {"cabeza", "torso", "piernaDerecha", "piernaIzquierda", "derecho", "izquierdo", "sencilla", "zona"}) {
				Field f = c.getDeclaredField(s);
				f.setAccessible(true);
				if (f.get(null) instanceof Entity e) {
					e.discard();
				}
			}
			Field f = c.getDeclaredField("rotulo");
			f.setAccessible(true);
			if (f.get(null) != null) {
				metodo(f.get(null).getClass(), "quitar", 0).invoke(f.get(null));
				f.set(null, null);
			}
			plaza = nivel.get(null);
			nivel.set(null, null);
		}
	}

	private static Method metodo(Class<?> c, String nombre, int n) throws NoSuchMethodException {
		for (Method m : c.getDeclaredMethods()) {
			if (m.getName().equals(nombre) && m.getParameterCount() == n) {
				m.setAccessible(true);
				return m;
			}
		}
		throw new NoSuchMethodException(c + "." + nombre);
	}
}
