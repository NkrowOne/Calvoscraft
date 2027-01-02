package gg.calvos.craft.cliente;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Ajuste.Barra;
import gg.calvos.craft.cliente.Ajuste.Boton;
import gg.calvos.craft.cliente.Ajuste.Ciclo;
import gg.calvos.craft.cliente.Ajuste.Grupo;
import gg.calvos.craft.cliente.Ajuste.Paquete;
import gg.calvos.craft.cliente.Ajuste.Pieza;
import gg.calvos.craft.cliente.Ajuste.Tecla;
import gg.calvos.craft.mixin.AbstractSliderButtonAccessor;
import gg.calvos.craft.mixin.AbstractWidgetAccessor;
import gg.calvos.craft.mixin.CycleButtonAccessor;
import gg.calvos.craft.mixin.OptionsSubScreenAccessor;
import gg.calvos.craft.mixin.PackSelectionScreenAccessor;
import gg.calvos.craft.mixin.TooltipAccessor;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/**
 * Los apartados de la ventana de opciones (AjustesPropios) que no son de gráficos.
 * Las opciones se leen de las pantallas del juego, que se preparan sin enseñarlas: si Minecraft o un mod añaden una, sale sola.
 */
final class AjustesDelJuego {
	private AjustesDelJuego() {
	}

	/** Un botón de los de abajo. */
	record Pie(String nombre, boolean principal, BooleanSupplier sirve, Runnable que) {
	}

	abstract static class Apartado {
		/** Los nombres de sus páginas, si tiene varias. */
		List<Component> paginas() {
			return List.of();
		}

		/** @param busca lo que se ha escrito en el buscador, en minúsculas */
		abstract List<Grupo> grupos(int pagina, String busca);

		/** Lo que pone en el buscador vacío, o null si no lleva. */
		String pista() {
			return null;
		}

		List<Pie> pie() {
			return List.of();
		}

		/** Lo que se lee abajo mientras no se señala ninguna opción. */
		String consejo() {
			return "";
		}

		/** Si al lado se ve al personaje. */
		boolean conPersonaje() {
			return false;
		}

		/** Al volver de otra pantalla. */
		void relee() {
		}

		/** Al pasar a otro apartado o cerrar la ventana. */
		void cierra() {
		}

		/** @return la página que enseña el resultado, o -1 si esos archivos no eran para él */
		int sueltan(List<Path> archivos) {
			return -1;
		}
	}

	private static Minecraft juego() {
		return Minecraft.getInstance();
	}

	// ---- De los botones del juego a los nuestros ----

	private static final KeyEvent INTRO = new KeyEvent(InputConstants.KEY_RETURN, 0, 0), ANTES = new KeyEvent(InputConstants.KEY_LEFT, 0, 0), DESPUES = new KeyEvent(InputConstants.KEY_RIGHT, 0, 0);

	static Pieza de(OptionInstance<?> o) {
		return de(o.createButton(juego().options));
	}

	private static Pieza de(AbstractWidget w) {
		Pieza p = switch (w) {
			case CycleButton<?> c -> ciclo(c);
			case AbstractSliderButton s -> barra(s);
			case AbstractButton b -> new Boton(Component.literal(b.getMessage().getString().replaceFirst("(\\.\\.\\.|…):?$", "")), () -> b.onPress(INTRO));
			default -> null;
		};
		return p == null ? null : p.con(() -> {
			Tooltip t = ((AbstractWidgetAccessor) w).calvoscraft$ayuda().get();
			return t == null ? null : ((TooltipAccessor) t).calvoscraft$texto();
		}, () -> w.active, () -> false);
	}

	@SuppressWarnings("unchecked")
	private static <T> Ciclo ciclo(CycleButton<T> c) {
		CycleButtonAccessor<T> a = (CycleButtonAccessor<T>) c;
		List<Component> todos = a.calvoscraft$valores().getSelectedList().stream().map(a.calvoscraft$texto()).toList();
		return new Ciclo(a.calvoscraft$nombre(), () -> a.calvoscraft$texto().apply(c.getValue()), () -> todos, a::calvoscraft$pasa);
	}

	/** Las del juego llevan juntos el nombre y el valor: «Brillo: 50 %». */
	private static Barra barra(AbstractSliderButton s) {
		AbstractSliderButtonAccessor a = (AbstractSliderButtonAccessor) s;
		String todo = s.getMessage().getString();
		int corte = todo.indexOf(": ");
		String nombre = corte < 0 ? todo : todo.substring(0, corte), no = CommonComponents.OPTION_OFF.getString();
		boolean volumen = Arrays.stream(SoundSource.values()).anyMatch(v -> Component.translatable("soundCategory." + v.getName()).getString().equals(nombre));
		Runnable suelta = () -> {
			if (s instanceof OptionInstance.OptionInstanceSliderButton<?> o) {
				o.applyUnsavedValue();
				o.resetValue();
			}
		};
		return new Barra(Component.literal(nombre), a::calvoscraft$lee, a::calvoscraft$pon, () -> {
			String t = s.getMessage().getString(), v = t.substring(Math.min(t.length(), t.indexOf(": ") < 0 ? t.length() : t.indexOf(": ") + 2));
			return Component.literal(volumen && v.equals(no) ? "0 %" : v);
		}, n -> {
			a.calvoscraft$conTeclas(true);
			s.keyPressed(n < 0 ? ANTES : DESPUES);
			a.calvoscraft$conTeclas(false);
			suelta.run();
		}, suelta);
	}

	/** Las que llevan a otro apartado de la ventana no hacen falta: está a la izquierda. */
	private static final Set<Component> SOBRAN = Set.of(OptionsScreen.CONTROLS, Component.translatable("options.mouse_settings"), Component.translatable("controls.keybinds"));

	/** Las opciones de una o varias pantallas del juego. */
	static class DelJuego extends Apartado {
		private final List<OptionsSubScreen> pantallas;
		private final String consejo;

		DelJuego(String consejo, OptionsSubScreen... pantallas) {
			this.consejo = consejo;
			this.pantallas = List.of(pantallas);
			for (OptionsSubScreen s : pantallas) {
				s.init(juego().getWindow().getGuiScaledWidth(), juego().getWindow().getGuiScaledHeight());
			}
		}

		@Override
		List<Grupo> grupos(int pagina, String busca) {
			List<Grupo> l = new ArrayList<>();
			for (OptionsSubScreen s : this.pantallas) {
				Component titulo = this.pantallas.size() > 1 ? s.getTitle() : null;
				List<Pieza> van = new ArrayList<>();
				for (ContainerObjectSelectionList.Entry<?> fila : ((OptionsSubScreenAccessor) s).calvoscraft$lista().children()) {
					for (var w : fila.children()) {
						if (w instanceof FocusableTextWidget t) {
							poner(l, titulo, van);
							titulo = Component.literal(t.getMessage().getString());
							van = new ArrayList<>();
						} else if (w instanceof AbstractWidget b && !SOBRAN.contains(b.getMessage())) {
							Pieza p = de(b);
							if (p != null) {
								van.add(p);
							}
						}
					}
				}
				poner(l, titulo, van);
			}
			return l;
		}

		private static void poner(List<Grupo> l, Component titulo, List<Pieza> van) {
			if (!van.isEmpty()) {
				l.add(new Grupo(titulo, null, van, 0));
			}
		}

		@Override
		String consejo() {
			return this.consejo;
		}

		@Override
		void cierra() {
			this.pantallas.forEach(s -> ((OptionsSubScreenAccessor) s).calvoscraft$lista().applyUnsavedChanges());
		}
	}

	/** La pantalla es de Simple Voice Chat: si cambia de nombre, se vuelve a la ventana. */
	static Screen voz(Screen ventana) {
		try {
			return (Screen) Class.forName("de.maxhenkel.voicechat.gui.VoiceChatSettingsScreen").getConstructor(Screen.class).newInstance(ventana);
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.warn("Simple Voice Chat ha cambiado: sus ajustes no se abren desde las opciones", e);
			return ventana;
		}
	}

	static Pieza abre(String nombre, String explica, Runnable que) {
		return new Boton(Component.literal(nombre), que).con(() -> Component.literal(explica), () -> true, () -> false);
	}

	/** Las que más se cambian, juntas. */
	static final class General extends Apartado {
		private final List<Grupo> grupos = new ArrayList<>();

		General(AjustesPropios ventana) {
			Options o = juego().options;
			this.grupos.add(new Grupo(Component.literal("Pantalla"), null, Stream.of(o.fov(), o.guiScale(), o.gamma(), o.fullscreen()).map(AjustesDelJuego::de).toList(), 0));
			this.grupos.add(new Grupo(Component.literal("Sonido"), null, Stream.of(SoundSource.MASTER, SoundSource.MUSIC).map(s -> de(o.getSoundSourceOptionInstance(s))).toList(), 0));
			this.grupos.add(new Grupo(Component.literal("Movimiento"), null, Stream.of(o.sensitivity(), o.bobView(), o.autoJump()).map(AjustesDelJuego::de).toList(), 0));
			List<Pieza> mas = new ArrayList<>();
			if (juego().getConnection() != null && juego().getConnection().getCommands().getRoot().getChild("perfil") != null) {
				mas.add(abre("Notificaciones", "Elige qué avisos del servidor quieres recibir.", () -> Pantallas.orden(Pantallas.Cual.AJUSTES, "perfil notificaciones")));
			}
			if (FabricLoader.getInstance().isModLoaded("voicechat")) {
				mas.add(abre("Chat de voz", "Micrófono, altavoces y volumen de los demás jugadores.", () -> juego().gui.setScreen(voz(ventana))));
			}
			if (!mas.isEmpty()) {
				this.grupos.add(new Grupo(Component.literal("CalvosCraft"), null, mas, 0));
			}
		}

		@Override
		List<Grupo> grupos(int pagina, String busca) {
			return this.grupos;
		}

		@Override
		String consejo() {
			return "Señala una opción para saber qué hace. Las demás están en los apartados de la izquierda.";
		}
	}

	/** Las de tu aspecto, con el personaje al lado. */
	static final class Aspecto extends DelJuego {
		Aspecto(OptionsSubScreen pantalla) {
			super("Apaga las capas de tu skin que no quieras que se vean. Los demás jugadores te verán igual.", pantalla);
		}

		@Override
		boolean conPersonaje() {
			return juego().player != null;
		}
	}

	/** Las de Microsoft, y los datos que envía el juego. */
	static final class EnLinea extends DelJuego {
		private final AjustesPropios ventana;

		EnLinea(AjustesPropios ventana, OptionsSubScreen pantalla) {
			super("Estas opciones son de tu cuenta de Microsoft, no del servidor.", pantalla);
			this.ventana = ventana;
		}

		@Override
		List<Grupo> grupos(int pagina, String busca) {
			List<Grupo> l = new ArrayList<>(super.grupos(pagina, busca));
			l.add(new Grupo(Component.literal("Minecraft"), null, List.of(
				new Boton(Component.literal("Datos que se envían a Mojang"), () -> juego().gui.setScreen(new TelemetryInfoScreen(this.ventana, juego().options)))
					.con(() -> juego().allowsTelemetry() ? null : Component.translatable("options.telemetry.disabled"), juego()::allowsTelemetry, () -> false),
				new Boton(Component.literal("Créditos y atribuciones"), () -> juego().gui.setScreen(new CreditsAndAttributionScreen(this.ventana)))
			), 0));
			return l;
		}
	}

	// ---- Las teclas ----

	static final class Teclas extends Apartado {
		/** Primero las que se usan al jugar; después, las nuestras y las de los mods; al final, las que casi nadie cambia. */
		private static final List<KeyMapping.Category> ANTES = List.of(KeyMapping.Category.MOVEMENT, KeyMapping.Category.GAMEPLAY, KeyMapping.Category.INVENTORY, KeyMapping.Category.MULTIPLAYER),
			DESPUES = List.of(KeyMapping.Category.MISC, KeyMapping.Category.CREATIVE, KeyMapping.Category.SPECTATOR, KeyMapping.Category.DEBUG);
		/** Las de la lista de objetos que no son para jugar: trucos, edición y herramientas de quien la programa. */
		private static final Set<String> TECNICAS = Set.of("jei:cheat.mode", "jei:hover.config.button", "jei:edit.mode", "jei:dev.tools");
		/** Y estas, sueltas: no traen ninguna tecla puesta y son para quien programa, para quien lleva un servidor, para mods que no tenemos o, como el radar y las cuevas del minimapa, para lo que aquí está desactivado. */
		private static final Set<String> SUELTAS = Set.of(
			"iris.keybind.reload", "iris.keybind.wireframe", "key.entityculling.toggle", "key.entityculling.toggleBoxes", "key.jade.profile.0", "key.jade.profile.1", "key.jade.profile.2", "key.jade.profile.3",
			"key.jei.copy.recipe.id", "key.modmenu.open_menu", "gui.xaero_alternative_list_players", "gui.xaero_display_all_sets", "gui.xaero_map_zoom_in", "gui.xaero_map_zoom_out", "gui.xaero_minimap_server_profiles",
			"gui.xaero_quick_confirm", "gui.xaero_reverse_entity_radar", "gui.xaero_switch_waypoint_set", "gui.xaero_toggle_manual_cave_mode", "gui.xaero_toggle_entity_radar", "gui.xaero_toggle_pac_chunk_claims", "gui.xaero_toggle_slime", "gui.xaero_world_map_server_settings"
		);
		/** La que espera a que se pulse otra. */
		private KeyMapping espera;

		private static int puesto(KeyMapping.Category c) {
			return ANTES.contains(c) ? ANTES.indexOf(c) : DESPUES.contains(c) ? 100 + DESPUES.indexOf(c) : c.id().getNamespace().startsWith("calvos") ? 10 : 20;
		}

		/** Si el jugador cambió una, la sigue viendo: así puede dejarla como estaba. */
		private static boolean escondida(KeyMapping k) {
			return (TECNICAS.contains(k.getCategory().id().toString()) || SUELTAS.contains(k.getName())) && k.isDefault();
		}

		@Override
		String pista() {
			return "Busca una acción o una tecla";
		}

		@Override
		List<Grupo> grupos(int pagina, String busca) {
			KeyMapping[] todas = juego().options.keyMappings.clone();
			Arrays.sort(todas);
			Map<KeyMapping.Category, List<Pieza>> por = new LinkedHashMap<>();
			for (KeyMapping k : todas) {
				if (escondida(k)) {
					continue;
				}
				Component nombre = Component.translatable(k.getName());
				String grupo = k.getCategory().label().getString(), tecla = k.getTranslatedKeyMessage().getString();
				if (busca.isEmpty() || tecla.equalsIgnoreCase(busca) || (nombre.getString() + " " + grupo).toLowerCase().contains(busca)) {
					por.computeIfAbsent(k.getCategory(), c -> new ArrayList<>()).add(new Tecla(nombre, () -> k.isUnbound() ? Component.literal("Sin tecla") : k.getTranslatedKeyMessage(), () -> choca(k), () -> this.espera == k, k::isDefault,
						() -> this.espera = k, () -> this.pon(k, k.getDefaultKey())));
				}
			}
			return por.entrySet().stream().sorted(Comparator.comparingInt(e -> puesto(e.getKey()))).map(e -> new Grupo(e.getKey().label(), null, e.getValue(), 0)).toList();
		}

		/** Las de depuración solo responden con F3 pulsada: su letra queda libre para otra cosa. */
		private static boolean conF3(KeyMapping k) {
			return k.getCategory() == KeyMapping.Category.DEBUG && !k.getName().equals("key.debug.overlay") && !k.getName().equals("key.debug.modifier");
		}

		/** Como el juego: dos que vienen de serie con la misma tecla se usan en sitios distintos, y no molestan. */
		private static String choca(KeyMapping k) {
			return k.isUnbound() ? "" : Arrays.stream(juego().options.keyMappings).filter(o -> o != k && k.same(o) && conF3(k) == conF3(o) && !(k.isDefault() && o.isDefault()) && !escondida(o)).map(o -> Component.translatable(o.getName()).getString()).collect(Collectors.joining(", "));
		}

		boolean esperando() {
			return this.espera != null;
		}

		void pulsada(InputConstants.Key cual) {
			KeyMapping k = this.espera;
			this.espera = null;
			this.pon(k, cual);
		}

		private void pon(KeyMapping k, InputConstants.Key cual) {
			k.setKey(cual);
			KeyMapping.resetMapping();
			juego().options.save();
		}

		@Override
		List<Pie> pie() {
			return List.of(new Pie("Restablecer todas", false, () -> Arrays.stream(juego().options.keyMappings).anyMatch(k -> !k.isDefault()), () -> {
				for (KeyMapping k : juego().options.keyMappings) {
					k.setKey(k.getDefaultKey());
				}
				KeyMapping.resetMapping();
				juego().options.save();
			}));
		}

		@Override
		String consejo() {
			return this.espera != null ? "Pulsa la tecla o el botón del ratón que quieras. Con Esc se queda sin tecla." : "Haz clic en una tecla y pulsa la nueva.";
		}

		@Override
		void cierra() {
			this.espera = null;
		}
	}

	// ---- El idioma ----

	static final class Idioma extends Apartado {
		private String elegido = juego().getLanguageManager().getSelected();

		@Override
		String pista() {
			return "Busca un idioma o un país";
		}

		@Override
		List<Grupo> grupos(int pagina, String busca) {
			List<Pieza> l = new ArrayList<>();
			juego().getLanguageManager().getLanguages().forEach((clave, i) -> {
				String t = i.name() + " (" + i.region() + ")";
				if (busca.isEmpty() || t.toLowerCase().contains(busca)) {
					l.add(new Boton(Component.literal(t), () -> this.elegido.equals(clave), () -> this.elegido = clave));
				}
			});
			return l.isEmpty() ? List.of() : List.of(new Grupo(null, null, l, 2));
		}

		private boolean cambiado() {
			return !this.elegido.equals(juego().getLanguageManager().getSelected());
		}

		private void aplica() {
			juego().getLanguageManager().setSelected(this.elegido);
			juego().options.languageCode = this.elegido;
			juego().options.save();
			juego().reloadResourcePacks();
		}

		@Override
		List<Pie> pie() {
			return List.of(new Pie("Cambiar el idioma", true, this::cambiado, this::aplica));
		}

		@Override
		String consejo() {
			return "Cambia el idioma de Minecraft. Los textos del servidor están en español.";
		}

		@Override
		void cierra() {
			this.elegido = juego().getLanguageManager().getSelected();
		}
	}

	// ---- Los paquetes de recursos ----

	static final class Recursos extends Apartado {
		private final PackSelectionScreen pantalla;
		private final Runnable cambio;
		private List<String> deAntes;

		/** @param cambio lo que hay que hacer cuando un paquete cambia de sitio */
		Recursos(Runnable cambio) {
			this.cambio = cambio;
			this.pantalla = new PackSelectionScreen(juego().getResourcePackRepository(), juego().options::updateResourcePacks, juego().getResourcePackDirectory(), Component.translatable("resourcePack.title"));
			this.relee();
			this.deAntes = this.puestos();
		}

		private PackSelectionModel lista() {
			return ((PackSelectionScreenAccessor) this.pantalla).calvoscraft$paquetes();
		}

		private List<String> puestos() {
			return this.lista().getSelected().map(PackSelectionModel.Entry::getId).toList();
		}

		boolean es(Screen s) {
			return s == this.pantalla;
		}

		@Override
		void relee() {
			this.lista().findNewPacks();
		}

		@Override
		List<Grupo> grupos(int pagina, String busca) {
			List<Grupo> l = new ArrayList<>();
			poner(l, "En uso", this.lista().getSelected().map(this::pieza).toList());
			poner(l, "Disponibles", this.lista().getUnselected().map(this::pieza).toList());
			return l;
		}

		private static void poner(List<Grupo> l, String titulo, List<Pieza> van) {
			if (!van.isEmpty()) {
				l.add(new Grupo(Component.literal(titulo), null, van, 0));
			}
		}

		private Pieza pieza(PackSelectionModel.Entry e) {
			boolean puesto = e.isSelected();
			Runnable pulsa = puesto ? e.canUnselect() ? e::unselect : null : e::select;
			Identifier dibujo = e.getIconTexture();
			boolean nuestro = e.getId().startsWith("server/");
			return new Paquete(nuestro ? Component.literal("Calvoscraft") : e.getTitle(), frase(e), dibujo, puesto, this.con(pulsa), this.con(puesto && e.canMoveUp() ? e::moveUp : null), this.con(puesto && e.canMoveDown() ? e::moveDown : null))
				.con(() -> e.getCompatibility().isCompatible() ? null : e.getCompatibility().getDescription(), () -> true, () -> false);
		}

		/** Minecraft deja en inglés lo que dicen algunos de los suyos y el del servidor. */
		private static String frase(PackSelectionModel.Entry e) {
			return switch (e.getId()) {
				case "vanilla" -> "El aspecto normal de Minecraft";
				case "high_contrast" -> "Botones y ventanas con más contraste";
				case "programmer_art" -> "El aspecto de las primeras versiones de Minecraft";
				default -> e.getId().startsWith("server/") ? "Los dibujos, los modelos y los sonidos del servidor" : e.getDescription().getString().replace('\n', ' ');
			};
		}

		private Runnable con(Runnable que) {
			return que == null ? null : () -> {
				que.run();
				this.cambio.run();
			};
		}

		@Override
		List<Pie> pie() {
			return List.of(new Pie("Abrir la carpeta", false, () -> true, () -> Blaze3D.openPath(juego().getResourcePackDirectory())), new Pie("Aplicar", true, () -> !this.puestos().equals(this.deAntes), this::aplica));
		}

		private void aplica() {
			this.deAntes = this.puestos();
			this.lista().commit();
		}

		@Override
		String consejo() {
			return "Los de arriba se ven por encima de los de abajo. También puedes arrastrar un archivo .zip a esta ventana.";
		}

		/** La pantalla del juego los copia, después de preguntar. */
		@Override
		int sueltan(List<Path> archivos) {
			this.pantalla.onFilesDrop(archivos);
			return 0;
		}

		@Override
		void cierra() {
			if (!this.puestos().equals(this.deAntes)) {
				this.aplica();
			}
			// Deja de vigilar la carpeta.
			((PackSelectionScreenAccessor) this.pantalla).calvoscraft$cierra();
		}
	}

	// ---- Los gráficos ----

	static final class Graficos extends Apartado {
		private final Ajuste.Opciones opciones;
		private final Runnable cambio;

		Graficos(Ajuste.Opciones opciones, Runnable cambio) {
			this.opciones = opciones;
			this.cambio = cambio;
		}

		@Override
		List<Component> paginas() {
			return this.opciones.pestanas().stream().map(Ajuste.Pestana::nombre).toList();
		}

		@Override
		List<Grupo> grupos(int pagina, String busca) {
			List<Ajuste.Pestana> l = this.opciones.pestanas();
			return l.get(Math.clamp(pagina, 0, l.size() - 1)).grupos().get();
		}

		@Override
		List<Pie> pie() {
			return List.of(new Pie("Deshacer", false, this.opciones::cambiadas, () -> {
				this.opciones.deshaz();
				this.cambio.run();
			}), new Pie("Aplicar", true, this.opciones::cambiadas, () -> {
				this.opciones.aplica();
				this.cambio.run();
			}));
		}

		@Override
		String consejo() {
			return "Los cambios se ven al pulsar «Aplicar» o al cerrar la ventana.";
		}

		@Override
		void relee() {
			this.opciones.relee();
		}

		@Override
		void cierra() {
			if (this.opciones.cambiadas()) {
				this.opciones.aplica();
			}
		}

		@Override
		int sueltan(List<Path> archivos) {
			return this.opciones.sueltan(archivos);
		}
	}

	/** El nombre de la tecla que hace lo mismo que un botón, si es corto: «Botón central del ratón» no cabe en una tecla dibujada. */
	static Supplier<String> tecla(String cual) {
		KeyMapping k = Arrays.stream(juego().options.keyMappings).filter(x -> x.getName().equals(cual)).findFirst().orElse(null);
		return () -> {
			if (k == null || k.isUnbound() || KeyMappingHelper.getBoundKeyOf(k).getType() != InputConstants.Type.KEYBOARD) {
				return "";
			}
			String t = k.getTranslatedKeyMessage().getString();
			return t.length() > 7 ? "" : t.length() == 1 ? t.toUpperCase() : t;
		};
	}
}
