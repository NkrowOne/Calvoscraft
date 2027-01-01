package gg.calvos.craft.cliente;

import com.mojang.blaze3d.Blaze3D;
import dev.lambdaurora.lambdynlights.ChunkRebuildSchedulerMode;
import dev.lambdaurora.lambdynlights.DynamicLightsConfig;
import dev.lambdaurora.lambdynlights.DynamicLightsMode;
import dev.lambdaurora.lambdynlights.ExplosiveLightingMode;
import dev.lambdaurora.lambdynlights.LambDynLights;
import dev.lambdaurora.lambdynlights.config.BooleanSettingEntry;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Ajuste.Barra;
import gg.calvos.craft.cliente.Ajuste.Boton;
import gg.calvos.craft.cliente.Ajuste.Ciclo;
import gg.calvos.craft.cliente.Ajuste.Grupo;
import gg.calvos.craft.cliente.Ajuste.Pestana;
import gg.calvos.craft.cliente.Ajuste.Pieza;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.caffeinemc.mods.sodium.client.config.ConfigManager;
import net.caffeinemc.mods.sodium.client.config.structure.BooleanOption;
import net.caffeinemc.mods.sodium.client.config.structure.EnumOption;
import net.caffeinemc.mods.sodium.client.config.structure.ExternalButtonOption;
import net.caffeinemc.mods.sodium.client.config.structure.ExternalPage;
import net.caffeinemc.mods.sodium.client.config.structure.IntegerOption;
import net.caffeinemc.mods.sodium.client.config.structure.ModOptions;
import net.caffeinemc.mods.sodium.client.config.structure.Option;
import net.caffeinemc.mods.sodium.client.config.structure.OptionGroup;
import net.caffeinemc.mods.sodium.client.config.structure.OptionPage;
import net.caffeinemc.mods.sodium.client.config.structure.Page;
import net.caffeinemc.mods.sodium.client.config.structure.StatefulOption;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.gui.screen.ShaderPackScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Las opciones del apartado «Gráficos» (AjustesPropios), leídas de los mods. Las de Sodium, y las de cualquier mod que se
 * apunte a su menú, salen solas. Iris y LambDynamicLights solo ponen ahí un botón que abre otra pantalla: sus opciones
 * se traen a mano. Cada mod va en su clase: si falta o cambia por dentro, se queda sin su pestaña y lo demás funciona.
 */
public final class GraficosDeLosMods implements Ajuste.Opciones {
	private final List<Suya> suyas = new ArrayList<>();
	private final Sombras sombras;
	private final Luces luces;

	/** Un mod cuyas opciones no están en el menú de Sodium. */
	private interface Suya {
		boolean cambiada();

		void aplica();

		void deshaz();
	}

	private GraficosDeLosMods() {
		ConfigManager.CONFIG.resetAllOptionsFromBindings();
		this.sombras = this.siEsta("iris", Sombras::new);
		this.luces = this.siEsta("lambdynlights", Luces::new);
	}

	/** La pantalla de Iris, abierta solo para los ajustes del paquete (PantallaDeIrisMixin). */
	public interface SoloAjustes {
		void calvoscraft$soloAjustes();
	}

	/** @return nuestra ventana, abierta en esa página, o null si Sodium ha cambiado y hay que dejar la suya */
	public static Screen abre(Screen anterior, OptionPage pagina) {
		GraficosDeLosMods m = lee();
		if (m == null) {
			return null;
		}
		int cual = 0;
		for (ModOptions mod : ConfigManager.CONFIG.getModOptions()) {
			if (pagina != null && mod.pages().contains(pagina)) {
				cual = Math.max(0, m.donde(mod.configId().equals("sodium") ? pagina.name() : m.nombre(mod)));
			}
		}
		return AjustesPropios.abre(anterior, AjustesPropios.Seccion.GRAFICOS, cual);
	}

	/** @return las opciones, o null si falta Sodium o ha cambiado por dentro */
	static GraficosDeLosMods lee() {
		try {
			return FabricLoader.getInstance().isModLoaded("sodium") ? new GraficosDeLosMods() : null;
		} catch (LinkageError | RuntimeException e) {
			CalvosCraft.LOG.warn("Esta versión de Sodium no es la que se esperaba: se deja su menú de gráficos", e);
			return null;
		}
	}

	private <T extends Suya> T siEsta(String mod, Supplier<T> crea) {
		if (FabricLoader.getInstance().isModLoaded(mod)) {
			try {
				T t = crea.get();
				this.suyas.add(t);
				return t;
			} catch (LinkageError | RuntimeException e) {
				CalvosCraft.LOG.warn("Esta versión de {} no es la que se esperaba: sus opciones no salen en el menú de gráficos", mod, e);
			}
		}
		return null;
	}

	@Override
	public boolean cambiadas() {
		return ConfigManager.CONFIG.anyOptionChanged() || this.suyas.stream().anyMatch(Suya::cambiada);
	}

	@Override
	public void aplica() {
		ConfigManager.CONFIG.applyAllOptions();
		this.suyas.stream().filter(Suya::cambiada).forEach(Suya::aplica);
		this.relee();
	}

	@Override
	public void deshaz() {
		ConfigManager.CONFIG.resetAllOptionsFromBindings();
		this.suyas.forEach(Suya::deshaz);
	}

	@Override
	public void relee() {
		ConfigManager.CONFIG.invalidateGlobalRebuildDependents();
	}

	@Override
	public int sueltan(List<Path> archivos) {
		return this.sombras != null && this.sombras.sueltan(archivos) ? this.donde(Sombras.NOMBRE) : -1;
	}

	private int donde(Component nombre) {
		List<Pestana> l = this.pestanas();
		for (int i = 0; i < l.size(); i++) {
			if (l.get(i).nombre().equals(como(nombre))) {
				return i;
			}
		}
		return -1;
	}

	// ---- Lo que hay registrado en Sodium ----

	private Component nombre(ModOptions mod) {
		return mod.configId().equals("iris") && this.sombras != null ? Sombras.NOMBRE : mod.configId().equals("lambdynlights") && this.luces != null ? Luces.NOMBRE : Component.literal(mod.name());
	}

	/** «Rendimiento» es una de las calidades: la página de Sodium con ese nombre pasa a ser «Avanzado». */
	private static Component como(Component pagina) {
		return pagina.getContents() instanceof TranslatableContents t && t.getKey().equals("sodium.options.pages.performance") ? Component.translatable("sodium.options.pages.advanced") : pagina;
	}

	@Override
	public List<Pestana> pestanas() {
		List<Pestana> salen = new ArrayList<>();
		for (ModOptions mod : ConfigManager.CONFIG.getModOptions()) {
			if (mod.configId().equals("sodium")) {
				for (Page p : mod.pages()) {
					Component nombre = como(p.name());
					boolean primera = salen.isEmpty(), avanzado = nombre != p.name();
					salen.add(new Pestana(nombre, () -> {
						List<Grupo> l = de(p);
						if (primera) {
							l.addFirst(new Grupo(Component.literal("Elige una calidad o ajusta cada opción"), Calidad.botones(this.sombras), 3));
						} else if (avanzado) {
							l.addFirst(new Grupo(Component.literal("Cambia estas opciones solo si el juego falla o va a tirones."), List.of(), 1));
						}
						return l;
					}));
				}
				continue;
			}
			salen.add(new Pestana(this.nombre(mod), () -> {
				List<Grupo> l = new ArrayList<>();
				boolean iris = mod.configId().equals("iris") && this.sombras != null, lamb = mod.configId().equals("lambdynlights") && this.luces != null;
				if (iris) {
					l.addAll(this.sombras.grupos());
				} else if (lamb) {
					l.addAll(this.luces.grupos());
				}
				for (Page p : mod.pages()) {
					if (!(p instanceof ExternalPage) || !iris && !lamb) {
						l.addAll(de(p));
					}
				}
				return l;
			}));
		}
		return salen;
	}

	private static List<Grupo> de(Page p) {
		List<Grupo> l = new ArrayList<>();
		if (p instanceof ExternalPage e) {
			l.add(new Grupo(List.of(abre(e.name(), e.currentScreenConsumer()))));
		}
		for (OptionGroup g : p.groups()) {
			List<Pieza> piezas = g.options().stream().map(GraficosDeLosMods::de).filter(Objects::nonNull).toList();
			if (!piezas.isEmpty()) {
				l.add(new Grupo(piezas));
			}
		}
		return l;
	}

	private static Boton abre(Component nombre, Consumer<Screen> pantalla) {
		return new Boton(nombre, () -> false, () -> pantalla.accept(Minecraft.getInstance().gui.screen()));
	}

	private static Pieza de(Option o) {
		Component nombre = traduce(o.getName());
		Pieza p = switch (o) {
			case BooleanOption b -> new Ciclo(nombre, () -> siONo(b.getValidatedValue()), () -> List.of(CommonComponents.OPTION_ON, CommonComponents.OPTION_OFF), n -> pon(b, !b.getValidatedValue()));
			case IntegerOption n -> new Barra(nombre, () -> n.getSteppedValidator().min(), () -> n.getSteppedValidator().max(), () -> n.getSteppedValidator().step(), n::getValidatedValue, v -> pon(n, v), v -> traduce(n.formatValue(v)));
			case EnumOption<?> e -> ciclo(nombre, e);
			// La lista de sombreadores ya está en su pestaña.
			case ExternalButtonOption x when x == ConfigManager.CONFIG.getOption(Identifier.parse("iris:settings")) -> null;
			case ExternalButtonOption x -> abre(nombre, x.getCurrentScreenConsumer());
			default -> null;
		};
		return p == null ? null : p.con(() -> explica(o), o::isEnabled, () -> o instanceof StatefulOption<?> s && !Objects.equals(s.getValidatedValue(), s.getAppliedValue()));
	}

	private static <E extends Enum<E>> Ciclo ciclo(Component nombre, EnumOption<E> e) {
		Supplier<List<E>> valen = () -> Arrays.stream(e.enumClass.getEnumConstants()).filter(e::isValueAllowed).toList();
		return new Ciclo(nombre, () -> traduce(e.getElementName(e.getValidatedValue())), () -> valen.get().stream().map(v -> traduce(e.getElementName(v))).toList(), n -> pon(e, otro(valen.get(), e.getValidatedValue(), n)));
	}

	private static <T> T otro(List<T> l, T ahora, int n) {
		return l.get(Math.floorMod(l.indexOf(ahora) + n, l.size()));
	}

	/** Sodium compara con «==»: al volver al valor de antes hay que darle el mismo objeto, o lo cree cambiado. */
	private static <T> void pon(StatefulOption<T> o, T v) {
		o.modifyValue(v.equals(o.getAppliedValue()) ? o.getAppliedValue() : v);
	}

	private static Component siONo(boolean si) {
		return si ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
	}

	private static Component explica(Option o) {
		Component t = o.getTooltip();
		MutableComponent todo = t == null ? Component.empty() : traduce(t).copy();
		if (o.getImpact() != null) {
			todo.append(todo.getString().isEmpty() ? "" : "\n").append(Component.translatable("sodium.options.performance_impact_string", o.getImpact().getName()).withColor(0x9FBCE8));
		}
		return todo;
	}

	/** Lo que Sodium e Iris llevan escrito en inglés dentro del programa, sin traducción posible en sus archivos de idioma. */
	private static final Map<String, String> INGLES = Map.of(
		"Prefer Vulkan", "Vulkan si se puede",
		"None", "Ninguna",
		" (RGSS is not usable with shaders on.)", " RGSS no se puede usar con shaders.",
		"This option is not relevant when a shader pack is active.", "Con shaders, esta opción no tiene efecto."
	);

	private static Component traduce(Component c) {
		// Los decimales, con coma.
		if (c.getContents() instanceof TranslatableContents t && Arrays.stream(t.getArgs()).anyMatch(Double.class::isInstance)) {
			return Component.translatable(t.getKey(), Arrays.stream(t.getArgs()).map(a -> a instanceof Double ? a.toString().replace('.', ',') : a).toArray()).withStyle(c.getStyle());
		}
		String t = c.getContents() instanceof PlainTextContents p ? INGLES.get(p.text()) : null;
		if (t == null && c.getSiblings().stream().allMatch(s -> traduce(s) == s)) {
			return c;
		}
		MutableComponent m = (t == null ? c.plainCopy() : Component.literal(t)).withStyle(c.getStyle());
		c.getSiblings().forEach(s -> m.append(traduce(s)));
		return m;
	}

	// ---- Las tres calidades, las mismas que en el launcher ----

	/** Los valores son los de `src-tauri/src/quality.rs`, de CalvosCraft Launcher: si cambian allí, aquí también. */
	private enum Calidad {
		RENDIMIENTO("Rendimiento", "Más fluido. Para ordenadores modestos.", 8, 5, 75, "DECREASED", "OFF", false, 0, false, 5),
		EQUILIBRADO("Equilibrado", "Buena imagen sin exigir demasiado.", 12, 8, 100, "ALL", "FANCY", true, 2, true, 10),
		ALTA("Alta calidad", "Con los shaders BSL. Requiere una buena tarjeta gráfica.", 16, 10, 125, "ALL", "FANCY", true, 5, true, 10);

		private final Component nombre, frase;
		private final Map<String, Object> valores;

		Calidad(String nombre, String frase, int ver, int simular, int entidades, String particulas, String nubes, boolean sombras, int biomas, boolean hojas, int tiempo) {
			this.nombre = Component.literal(nombre);
			this.frase = Component.literal(frase);
			this.valores = Map.of("general.render_distance", ver, "general.simulation_distance", simular, "quality.entity_distance", entidades, "quality.particles", particulas,
				"quality.clouds", nubes, "quality.entity_shadows", sombras, "quality.biome_blend", biomas, "quality.leaves", hojas, "quality.weather", tiempo);
		}

		private static Option opcion(String cual) {
			return ConfigManager.CONFIG.getOption(Identifier.fromNamespaceAndPath("sodium", cual));
		}

		static List<Pieza> botones(Sombras sombras) {
			return Arrays.stream(values()).map(c -> new Boton(c.nombre, () -> c.puesta(sombras), () -> c.pon(sombras)).con(() -> c.explica(sombras), () -> true, () -> false)).toList();
		}

		private Component explica(Sombras s) {
			return this == ALTA && s != null && s.bsl() == null ? Component.literal("Más distancia y más detalle. Para añadir los shaders BSL, elige «Alta calidad» en los ajustes de CalvosCraft Launcher.") : this.frase;
		}

		private boolean puesta(Sombras s) {
			for (var v : this.valores.entrySet()) {
				Object ahora = opcion(v.getKey()) instanceof StatefulOption<?> o ? o.getValidatedValue() : null;
				if (ahora != null && !(ahora instanceof Enum<?> e ? e.name() : ahora).equals(v.getValue())) {
					return false;
				}
			}
			return s == null || s.bsl() == null && this == ALTA || Objects.equals(s.puesto(), this == ALTA ? s.bsl() : null);
		}

		private void pon(Sombras s) {
			this.valores.forEach((cual, v) -> {
				switch (opcion(cual)) {
					case BooleanOption b -> GraficosDeLosMods.pon(b, (Boolean) v);
					case IntegerOption n -> GraficosDeLosMods.pon(n, (Integer) v);
					case EnumOption<?> e -> elige(e, (String) v);
					case null, default -> {
					}
				}
			});
			if (s != null) {
				s.pon(this == ALTA ? s.bsl() : null);
			}
		}

		private static <E extends Enum<E>> void elige(EnumOption<E> e, String nombre) {
			Arrays.stream(e.enumClass.getEnumConstants()).filter(v -> v.name().equals(nombre)).findFirst().ifPresent(v -> GraficosDeLosMods.pon(e, v));
		}
	}

	// ---- Los sombreadores (Iris) ----

	private static final class Sombras implements Suya {
		static final Component NOMBRE = Component.translatable("options.iris.shaderPackSelection.title");
		private static final Component ARRASTRA = Component.literal("Arrastra aquí un paquete para añadirlo.");
		/** El que se va a poner; null, ninguno. Solo vale si `toca`. */
		private String nuevo;
		private boolean toca;
		private Component aviso = ARRASTRA;

		private static String elegido() {
			return Iris.getIrisConfig().getShaderPackName().orElse(null);
		}

		private static List<String> todos() {
			try {
				return Iris.getShaderpacksDirectoryManager().enumerate();
			} catch (IOException e) {
				CalvosCraft.LOG.warn("No se ha podido leer la carpeta de los shaders", e);
				return List.of();
			}
		}

		/** @return el que hay puesto o se va a poner, o null */
		String puesto() {
			return this.toca ? this.nuevo : Iris.getIrisConfig().areShadersEnabled() ? elegido() : null;
		}

		String bsl() {
			return todos().stream().filter(n -> n.toLowerCase(Locale.ROOT).startsWith("bsl_v")).findFirst().orElse(null);
		}

		void pon(String cual) {
			this.toca = false;
			if (!Objects.equals(cual, this.puesto())) {
				this.nuevo = cual;
				this.toca = true;
			}
		}

		@Override
		public boolean cambiada() {
			return this.toca;
		}

		@Override
		public void aplica() {
			if (this.nuevo != null) {
				if (!this.nuevo.equals(elegido())) {
					Iris.clearShaderPackOptionQueue();
				}
				Iris.getIrisConfig().setShaderPackName(this.nuevo);
			}
			this.toca = false;
			IrisApi.getInstance().getConfig().setShadersEnabledAndApply(this.nuevo != null);
		}

		@Override
		public void deshaz() {
			this.toca = false;
		}

		/** «BSL_v10.1.10.zip» se lee «BSL v10.1.10». */
		private static Component bonito(String archivo) {
			return Component.literal(archivo.replaceFirst("(?i)\\.zip$", "").replace('_', ' '));
		}

		List<Grupo> grupos() {
			List<String> todos = todos();
			List<Grupo> l = new ArrayList<>();
			if (todos.isEmpty()) {
				l.add(new Grupo(Component.literal("Los shaders mejoran la luz y el agua. Descárgalos en el apartado «Extras» de CalvosCraft Launcher."), List.of(), 1));
			} else {
				List<Pieza> piezas = new ArrayList<>();
				piezas.add(new Boton(Component.literal("Sin shaders"), () -> this.puesto() == null, () -> this.pon(null)));
				todos.forEach(n -> piezas.add(new Boton(bonito(n), () -> n.equals(this.puesto()), () -> this.pon(n))));
				l.add(new Grupo(Component.literal("Mejoran la luz y el agua, pero reducen los FPS."), piezas, 1));
			}
			Boton ajustes = new Boton(Component.literal("Ajustes del paquete..."), () -> false, this::ajustes);
			ajustes.activa = () -> this.puesto() != null;
			l.add(new Grupo(List.of(ajustes, new Boton(Component.translatable("options.iris.openShaderPackFolder"), () -> false,
				() -> CompletableFuture.runAsync(() -> Blaze3D.openUri(Iris.getShaderpacksDirectoryManager().getDirectoryUri()))))));
			l.add(new Grupo(this.aviso, List.of(), 1));
			return l;
		}

		/** Las opciones propias de cada paquete las dibuja Iris: solo existen cuando el paquete está cargado. */
		private void ajustes() {
			if (this.toca) {
				this.aplica();
			}
			ShaderPackScreen s = new ShaderPackScreen(Minecraft.getInstance().gui.screen());
			((SoloAjustes) (Object) s).calvoscraft$soloAjustes();
			Minecraft.getInstance().gui.setScreen(s);
		}

		boolean sueltan(List<Path> archivos) {
			List<Path> valen = archivos.stream().filter(Iris::isValidShaderpack).toList();
			if (valen.isEmpty()) {
				this.aviso = Component.translatable("options.iris.shaderPackSelection.failedAdd").withColor(VentanaPropia.CORAL & 0xFFFFFF);
				return true;
			}
			for (Path p : valen) {
				String nombre = p.getFileName().toString();
				try {
					Iris.getShaderpacksDirectoryManager().copyPackIntoDirectory(nombre, p);
				} catch (FileAlreadyExistsException e) {
					// Ya estaba: basta con elegirlo.
				} catch (IOException e) {
					CalvosCraft.LOG.warn("No se ha podido copiar el paquete de shaders {}", p, e);
					this.aviso = Component.translatable("options.iris.shaderPackSelection.copyError", bonito(nombre)).withColor(VentanaPropia.CORAL & 0xFFFFFF);
					return true;
				}
			}
			this.aviso = (valen.size() == 1 ? Component.translatable("options.iris.shaderPackSelection.addedPack", bonito(valen.getFirst().getFileName().toString()))
				: Component.translatable("options.iris.shaderPackSelection.addedPacks", valen.size())).withColor(VentanaPropia.VERDE & 0xFFFFFF);
			if (valen.size() == 1) {
				this.pon(valen.getFirst().getFileName().toString());
			}
			return true;
		}
	}

	// ---- La luz dinámica (LambDynamicLights) ----

	private static final class Luces implements Suya {
		static final Component NOMBRE = Component.literal("Luces");
		private final DynamicLightsConfig config = LambDynLights.get().config;
		private final List<Pendiente<?>> todas = new ArrayList<>();
		private final List<Grupo> grupos;

		/** Un valor que no se escribe en el mod hasta que se aplica. */
		private static final class Pendiente<T> {
			private final Supplier<T> lee;
			private final Consumer<T> escribe;
			private T nuevo;

			private Pendiente(Supplier<T> lee, Consumer<T> escribe) {
				this.lee = lee;
				this.escribe = escribe;
			}

			private T valor() {
				return this.nuevo == null ? this.lee.get() : this.nuevo;
			}

			private void pon(T v) {
				this.nuevo = v.equals(this.lee.get()) ? null : v;
			}

			private void aplica() {
				if (this.nuevo != null) {
					this.escribe.accept(this.nuevo);
					this.nuevo = null;
				}
			}
		}

		Luces() {
			DynamicLightsConfig c = this.config;
			Pieza modo = this.ciclo("lambdynlights.option.mode", List.of(DynamicLightsMode.values()), DynamicLightsMode::getTranslatedText, c::getDynamicLightsMode, c::setDynamicLightsMode, Component.translatable("lambdynlights.tooltip.mode.1"));
			this.grupos = List.of(
				new Grupo(List.of(modo)),
				new Grupo(Component.translatable("lambdynlights.menu.light_sources"), List.of(
					this.siONo(c.getSelfLightSource(), "lambdynlights.tooltip.self_light_source"),
					this.siONo(c.getEntitiesLightSource(), "lambdynlights.tooltip.entities"),
					this.explosivo("entity.minecraft.creeper", "lambdynlights.tooltip.creeper_lighting", c::getCreeperLightingMode, c::setCreeperLightingMode),
					this.explosivo("block.minecraft.tnt", "lambdynlights.tooltip.tnt_lighting", c::getTntLightingMode, c::setTntLightingMode),
					this.siONo(c.getBeamLighting(), "lambdynlights.option.light_sources.beam.tooltip"),
					this.siONo(c.getFireflyLighting(), "lambdynlights.option.light_sources.firefly.tooltip"),
					this.siONo(c.getGlowingEffectLighting(), "lambdynlights.option.light_sources.glowing_effect.tooltip"),
					this.siONo(c.getWaterSensitiveCheck(), "lambdynlights.tooltip.water_sensitive"),
					this.siONo(c.getGuardianLaser(), "lambdynlights.option.light_sources.guardian_laser.tooltip"),
					this.siONo(c.getSonicBoomLighting(), "lambdynlights.option.light_sources.sonic_boom.tooltip")), 0),
				new Grupo(Component.translatable("lambdynlights.menu.tabs.performance"), List.of(
					this.siONo(c.getBackgroundAdaptiveTicking(), "lambdynlights.option.adaptive_ticking.background_sleep.tooltip"),
					this.ciclo("lambdynlights.option.chunk_rebuild_scheduler", List.of(ChunkRebuildSchedulerMode.values()), ChunkRebuildSchedulerMode::getTranslatedText, c::getChunkRebuildSchedulerMode, c::setChunkRebuildSchedulerMode,
						Component.translatable("lambdynlights.option.chunk_rebuild_scheduler.tooltip", ChunkRebuildSchedulerMode.CULLING.getTranslatedText(), ChunkRebuildSchedulerMode.IMMEDIATE.getTranslatedText())),
					this.distancia("slow", c::getSlowTickingDistance, c.slowTickingOption::set),
					this.distancia("slower", c::getSlowerTickingDistance, c.slowerTickingOption::set)), 0));
		}

		private <T> Pendiente<T> nuevo(Supplier<T> lee, Consumer<T> escribe) {
			Pendiente<T> p = new Pendiente<>(lee, escribe);
			this.todas.add(p);
			return p;
		}

		private <T> Pieza ciclo(String nombre, List<T> valores, Function<T, Component> texto, Supplier<T> lee, Consumer<T> escribe, Component explica) {
			Pendiente<T> p = this.nuevo(lee, escribe);
			return new Ciclo(Component.translatable(nombre), () -> texto.apply(p.valor()).plainCopy(), () -> valores.stream().map(texto).toList(), n -> p.pon(otro(valores, p.valor(), n)))
				.con(() -> explica, () -> true, () -> p.nuevo != null);
		}

		private Pieza siONo(BooleanSettingEntry e, String explica) {
			return this.ciclo("lambdynlights.option." + e.key(), List.of(true, false), GraficosDeLosMods::siONo, e::get, e::set, Component.translatable(explica));
		}

		private Pieza explosivo(String nombre, String explica, Supplier<ExplosiveLightingMode> lee, Consumer<ExplosiveLightingMode> escribe) {
			return this.ciclo(nombre, List.of(ExplosiveLightingMode.values()), ExplosiveLightingMode::getTranslatedText, lee, escribe,
				Component.translatable(explica, ExplosiveLightingMode.OFF.getTranslatedText(), ExplosiveLightingMode.SIMPLE.getTranslatedText(), ExplosiveLightingMode.FANCY.getTranslatedText()));
		}

		/** El mod guarda el cuadrado de la distancia en bloques; se elige en chunks, y 33 es «nunca». */
		private Pieza distancia(String cual, Supplier<Integer> lee, Consumer<Double> escribe) {
			Pendiente<Integer> p = this.nuevo(() -> Math.round(Mth.sqrt(lee.get()) / 16), v -> escribe.accept((double) v));
			String clave = "lambdynlights.option.adaptive_ticking." + cual;
			return new Barra(Component.translatable(clave), () -> 1, () -> 33, () -> 1, p::valor, p::pon, v -> v == 33 ? CommonComponents.OPTION_OFF : Component.literal(String.valueOf(v)))
				.con(() -> Component.translatable(clave + ".tooltip"), () -> true, () -> p.nuevo != null);
		}

		List<Grupo> grupos() {
			return this.grupos;
		}

		@Override
		public boolean cambiada() {
			return this.todas.stream().anyMatch(p -> p.nuevo != null);
		}

		@Override
		public void aplica() {
			this.todas.forEach(Pendiente::aplica);
			this.config.save();
		}

		@Override
		public void deshaz() {
			this.todas.forEach(p -> p.nuevo = null);
		}
	}
}
