package gg.calvos.craft.cliente;

import de.maxhenkel.voicechat.VoicechatClient;
import de.maxhenkel.voicechat.voice.client.MicrophoneActivationType;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Ajuste.Barra;
import gg.calvos.craft.cliente.Ajuste.Ciclo;
import gg.calvos.craft.cliente.Ajuste.Grupo;
import gg.calvos.craft.cliente.Ajuste.Pieza;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.Stream;
import mezz.jei.common.Internal;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import snownee.jade.api.config.IWailaConfig;
import xaero.common.HudMod;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.lib.common.config.option.ConfigOption;
import xaero.lib.common.config.option.IndexedConfigOption;

/**
 * El apartado «Mapa y voz» de las opciones: lo que se cambia jugando de los mods que no son de gráficos. Las pantallas de ajustes de cada mod llevan
 * además perfiles, identificadores y archivos: siguen enteras en su lista, al final del apartado, para quien las busque.
 * Cada mod va en su clase: si falta o cambia por dentro, se queda sin sus opciones y lo demás funciona.
 */
final class MapaYVoz extends AjustesDelJuego.Apartado {
	/** De qué mods salen. */
	private static final List<String> MODS = List.of("xaerominimap", "voicechat", "jade", "jei", "mousetweaks", "modmenu");
	/** Las pantallas a las que sustituye, y el mod que tiene aquí sus opciones. */
	private static final Map<String, String> SUYAS = Map.of("xaero.common.gui.GuiMinimapMain", "xaerominimap", "xaero.map.gui.GuiWorldMapSettings", "xaerominimap", "snownee.jade.gui.HomeConfigScreen", "jade");

	private final List<Grupo> grupos = new ArrayList<>();

	MapaYVoz(AjustesPropios ventana) {
		this.grupo("Minimapa", de("xaerominimap", () -> Minimapa.piezas()));
		this.grupo("Chat de voz", de("voicechat", () -> Voz.piezas(ventana)));
		this.grupo("Ayudas", Stream.of(de("jade", () -> Panel.piezas()), de("jei", () -> Objetos.piezas()), de("mousetweaks", () -> Raton.piezas())).flatMap(List::stream).toList());
		this.grupo("Avanzado", de("modmenu", () -> List.of(AjustesDelJuego.abre("Lista de mods", "Los ajustes avanzados de cada mod. Para jugar no hacen falta.", () -> Minecraft.getInstance().gui.setScreen(PausaPropia.mods(ventana))))));
	}

	static boolean hay() {
		return MODS.stream().anyMatch(FabricLoader.getInstance()::isModLoaded);
	}

	/** Si se acaba de pulsar, en mitad del juego o con el mapa abierto, la tecla de los ajustes de un mod que están aquí. Desde la lista de mods se abren los suyos. */
	static boolean sustituye(Screen antes, Screen s) {
		String mod = s == null || antes != null && !antes.getClass().getName().equals("xaero.map.gui.GuiMap") ? null : SUYAS.get(s.getClass().getName());
		return mod != null && FabricLoader.getInstance().isModLoaded(mod);
	}

	private void grupo(String titulo, List<Pieza> piezas) {
		if (!piezas.isEmpty()) {
			this.grupos.add(new Grupo(Component.literal(titulo), null, piezas, 0));
		}
	}

	/** Las de un mod, o ninguna si no está o si ha cambiado. */
	private static List<Pieza> de(String mod, Supplier<List<Pieza>> piezas) {
		if (!FabricLoader.getInstance().isModLoaded(mod)) {
			return List.of();
		}
		try {
			return piezas.get();
		} catch (LinkageError | RuntimeException e) {
			CalvosCraft.LOG.warn("El mod {} ha cambiado: sus opciones no salen en «Mapa y voz»", mod, e);
			return List.of();
		}
	}

	/** Lee el valor ya al crearla: si el mod ha cambiado, se sabe aquí y no al dibujarla. */
	private static Pieza siNo(String nombre, String explica, BooleanSupplier lee, Consumer<Boolean> pon) {
		lee.getAsBoolean();
		return new Ciclo(Component.literal(nombre), () -> lee.getAsBoolean() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF, () -> List.of(CommonComponents.OPTION_ON, CommonComponents.OPTION_OFF), n -> pon.accept(!lee.getAsBoolean()))
			.con(() -> Component.literal(explica), () -> true, () -> false);
	}

	@Override
	List<Grupo> grupos(int pagina, String busca) {
		return this.grupos;
	}

	@Override
	String consejo() {
		return "Señala una opción para saber qué hace.";
	}

	// ---- Xaero ----

	private static final class Minimapa {
		static List<Pieza> piezas() {
			return List.of(
				siNo("Mostrar el minimapa", "Es el mapa pequeño de la esquina de la pantalla.", MinimapProfiledConfigOptions.DISPLAY_MINIMAP),
				barra("Tamaño", "En «Automático», se adapta al tamaño de tu pantalla.", MinimapProfiledConfigOptions.SIZE, v -> v == 0 ? "Automático" : String.valueOf(v)),
				barra("Zoom", "Cuanto mayor es, más de cerca se ve el terreno.", MinimapProfiledConfigOptions.ZOOM, v -> "× " + v),
				siNo("Norte siempre arriba", "Si la desactivas, el minimapa gira contigo.", MinimapProfiledConfigOptions.NORTH_LOCKED),
				MapaYVoz.siNo("Amigos", "Dónde está cada amigo que comparte contigo su posición.", AmigosEnElMapa::seVen, v -> AmigosEnElMapa.alternar()),
				siNo("Carteles de los sitios guardados", "El nombre de cada sitio y la distancia a la que está, a la vista mientras juegas.", MinimapProfiledConfigOptions.WAYPOINTS_IN_WORLD)
			);
		}

		private static <T> T lee(ConfigOption<T> o) {
			return HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getEffective(o);
		}

		private static <T> void pon(ConfigOption<T> o, T v) {
			HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getCurrentProfile().set(o, v);
		}

		private static void guarda() {
			var ajustes = HudMod.INSTANCE.getHudConfigs();
			ajustes.getClientConfigProfileIO().save(ajustes.getClientConfigManager().getCurrentProfile());
		}

		private static Pieza siNo(String nombre, String explica, ConfigOption<Boolean> o) {
			return MapaYVoz.siNo(nombre, explica, () -> lee(o), v -> {
				pon(o, v);
				guarda();
			});
		}

		/** El archivo se guarda al soltar la barra, no con cada valor por el que pasa. */
		private static Pieza barra(String nombre, String explica, IndexedConfigOption<Integer> o, IntFunction<String> dice) {
			List<Integer> todos = o.getValidValues();
			int ultimo = todos.size() - 1;
			dice.apply(lee(o));
			return new Barra(Component.literal(nombre), () -> Math.max(0, todos.indexOf(lee(o))) / (double) ultimo, v -> pon(o, todos.get((int) Math.round(v * ultimo))), () -> Component.literal(dice.apply(lee(o))), n -> {
				pon(o, todos.get(Math.clamp(todos.indexOf(lee(o)) + n, 0, ultimo)));
				guarda();
			}, Minimapa::guarda).con(() -> Component.literal(explica), () -> true, () -> false);
		}
	}

	// ---- Simple Voice Chat ----

	private static final class Voz {
		static List<Pieza> piezas(AjustesPropios ventana) {
			var c = VoicechatClient.CLIENT_CONFIG;
			BooleanSupplier pulsando = () -> c.microphoneActivationType.get() == MicrophoneActivationType.PTT;
			Supplier<Component> alPulsar = () -> Component.literal("Al pulsar " + tecla()), alHablar = () -> Component.literal("Al detectar tu voz");
			pulsando.getAsBoolean();
			return List.of(
				new Ciclo(Component.literal("Cuándo se te oye"), () -> (pulsando.getAsBoolean() ? alPulsar : alHablar).get(), () -> List.of(alPulsar.get(), alHablar.get()), n -> c.microphoneActivationType.set(pulsando.getAsBoolean() ? MicrophoneActivationType.VOICE : MicrophoneActivationType.PTT).save())
					.con(() -> Component.literal("La tecla se cambia en el apartado «Teclas»."), () -> true, () -> false),
				siNo("Reducir el ruido de fondo", "Atenúa el teclado, el ventilador y otros ruidos que recoge tu micrófono.", c.denoiser::get, v -> c.denoiser.set(v).save()),
				AjustesDelJuego.abre("Micrófono, altavoces y volumen", "Elige tus dispositivos y prueba cómo se te oye.", () -> Minecraft.getInstance().gui.setScreen(AjustesDelJuego.voz(ventana)))
			);
		}

		private static String tecla() {
			for (KeyMapping k : Minecraft.getInstance().options.keyMappings) {
				if (k.getName().equals("key.push_to_talk") && !k.isUnbound()) {
					return k.getTranslatedKeyMessage().getString();
				}
			}
			return "una tecla";
		}
	}

	// ---- Jade ----

	private static final class Panel {
		static List<Pieza> piezas() {
			return List.of(
				siNo("Nombre del bloque que miras", "Se lee arriba, en el centro. En las calles de la ciudad, solo si te agachas.", () -> seVe() && g().getDisplayBlocks(), v -> pon(v, seVe() && g().getDisplayEntities())),
				siNo("Nombre y vida de la criatura que miras", "Se leen arriba, en el centro.", () -> seVe() && g().getDisplayEntities(), v -> pon(seVe() && g().getDisplayBlocks(), v))
			);
		}

		private static IWailaConfig.General g() {
			return IWailaConfig.get().general();
		}

		/** Su tecla oculta el panel entero. */
		private static boolean seVe() {
			return g().shouldDisplayTooltip();
		}

		private static void pon(boolean bloques, boolean criaturas) {
			g().setDisplayTooltip(bloques || criaturas);
			g().setDisplayBlocks(bloques);
			g().setDisplayEntities(criaturas);
			IWailaConfig.get().save();
		}
	}

	// ---- JEI ----

	private static final class Objetos {
		static List<Pieza> piezas() {
			return List.of(siNo("Lista de objetos junto al inventario", "Con su buscador y la receta de cada objeto.", () -> Internal.getClientToggleState().isOverlayEnabled(), v -> Internal.getClientToggleState().setOverlayEnabled(v)));
		}
	}

	// ---- Mouse Tweaks ----

	private static final class Raton {
		static List<Pieza> piezas() {
			try {
				Object c = Class.forName("yalter.mousetweaks.Main").getField("config").get(null);
				Field rueda = c.getClass().getField("wheelTweak");
				var guarda = c.getClass().getMethod("save");
				rueda.getBoolean(c);
				return List.of(siNo("Mover objetos con la rueda del ratón", "Con un cofre abierto, cada giro de la rueda mueve un objeto.", () -> {
					try {
						return rueda.getBoolean(c);
					} catch (IllegalAccessException e) {
						return false;
					}
				}, v -> {
					try {
						rueda.setBoolean(c, v);
						guarda.invoke(c);
					} catch (ReflectiveOperationException e) {
						CalvosCraft.LOG.warn("No se ha podido guardar el ajuste de la rueda del ratón", e);
					}
				}));
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}
	}
}
