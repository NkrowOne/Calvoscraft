package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * El menú «Gráficos», igual que el de Escape y los de Opciones: mismos botones, misma letra y mismas medidas.
 * Sodium lo cambia por el suyo, negro y con otra disposición. Aquí se leen las opciones que han registrado los mods
 * (GraficosDeLosMods) y se dibujan con los botones del juego: si un mod añade, quita o cambia una, sale sola.
 */
public final class GraficosPropios extends Screen {
	private static final int ANCHO = 310, ALTO = 20, FILA = 24, HUECO = 10, PESTANAS = 29, PIE = 33;
	private static final Identifier ELEGIDO = Identifier.fromNamespaceAndPath("calvoscraft", "boton_elegido"), ELEGIDO_ENCIMA = Identifier.fromNamespaceAndPath("calvoscraft", "boton_elegido_encima"),
		APAGADO = Identifier.withDefaultNamespace("widget/button_disabled");

	// ---- Lo que se puede poner en el menú, venga del mod que venga ----

	abstract static sealed class Pieza {
		final Component nombre;
		Supplier<Component> explica = () -> null;
		BooleanSupplier activa = () -> true, cambiada = () -> false;

		private Pieza(Component nombre) {
			this.nombre = nombre;
		}

		/** Los textos que puede llegar a mostrar, para saber si cabe en media fila. */
		abstract List<Component> textos();

		Component conValor(Component valor) {
			return CommonComponents.optionNameValue(this.nombre, this.cambiada.getAsBoolean() ? valor.copy().withColor(VentanaPropia.ORO & 0xFFFFFF) : valor);
		}

		Pieza con(Supplier<Component> explica, BooleanSupplier activa, BooleanSupplier cambiada) {
			this.explica = explica;
			this.activa = activa;
			this.cambiada = cambiada;
			return this;
		}
	}

	/** Pasa de un valor a otro con cada clic. */
	static final class Ciclo extends Pieza {
		private final Supplier<Component> valor;
		private final Supplier<List<Component>> todos;
		private final IntConsumer pasa;

		/** @param pasa recibe 1 para ir al siguiente valor y -1 para volver al anterior */
		Ciclo(Component nombre, Supplier<Component> valor, Supplier<List<Component>> todos, IntConsumer pasa) {
			super(nombre);
			this.valor = valor;
			this.todos = todos;
			this.pasa = pasa;
		}

		@Override
		List<Component> textos() {
			return this.todos.get().stream().map(v -> (Component) CommonComponents.optionNameValue(this.nombre, v)).toList();
		}
	}

	/** Una barra deslizante. */
	static final class Barra extends Pieza {
		private final IntSupplier min, max, paso, lee;
		private final IntConsumer pon;
		private final IntFunction<Component> valor;

		Barra(Component nombre, IntSupplier min, IntSupplier max, IntSupplier paso, IntSupplier lee, IntConsumer pon, IntFunction<Component> valor) {
			super(nombre);
			this.min = min;
			this.max = max;
			this.paso = paso;
			this.lee = lee;
			this.pon = pon;
			this.valor = valor;
		}

		@Override
		List<Component> textos() {
			return List.of(CommonComponents.optionNameValue(this.nombre, this.valor.apply(this.min.getAsInt())), CommonComponents.optionNameValue(this.nombre, this.valor.apply(this.max.getAsInt())),
				CommonComponents.optionNameValue(this.nombre, this.valor.apply(this.lee.getAsInt())));
		}
	}

	/** Un botón corriente. El elegido entre varios va en dorado. */
	static final class Boton extends Pieza {
		private final Runnable que;
		private final BooleanSupplier elegido;

		Boton(Component nombre, BooleanSupplier elegido, Runnable que) {
			super(nombre);
			this.elegido = elegido;
			this.que = que;
		}

		@Override
		List<Component> textos() {
			return List.of(this.nombre);
		}
	}

	/** Las que van juntas. @param rotulo la frase que llevan encima, o null @param columnas cuántas por fila; 0, dos, y a lo ancho la que no quepa */
	record Grupo(Component rotulo, List<? extends Pieza> piezas, int columnas) {
		Grupo(List<? extends Pieza> piezas) {
			this(null, piezas, 0);
		}
	}

	record Pestana(Component nombre, Supplier<List<Grupo>> grupos) {
	}

	/** De dónde salen las opciones. */
	interface Opciones {
		List<Pestana> pestanas();

		boolean cambiadas();

		void aplica();

		void deshaz();

		/** Al abrir el menú y al volver de otra pantalla. */
		void relee();

		/** @return la pestaña que enseña el resultado, o -1 si no eran para el menú */
		int sueltan(List<Path> archivos);
	}

	/** La pantalla de Iris, abierta solo para los ajustes del paquete (PantallaDeIrisMixin). */
	public interface SoloAjustes {
		void calvoscraft$soloAjustes();
	}

	// ---- La pantalla ----

	private final Screen anterior;
	private final Opciones opciones;
	private int pestana;
	private Lista lista;
	private final List<Refresca> refrescan = new ArrayList<>();

	GraficosPropios(Screen anterior, Opciones opciones, int pestana) {
		super(Component.literal("Gráficos"));
		this.anterior = anterior;
		this.opciones = opciones;
		this.pestana = pestana;
	}

	@Override
	protected void init() {
		this.opciones.relee();
		this.refrescan.clear();
		List<Pestana> todas = this.opciones.pestanas();
		this.pestana = Math.clamp(this.pestana, 0, todas.size() - 1);
		int y = this.pestanas(todas, (this.width - ANCHO) / 2);
		double donde = this.lista == null ? 0 : this.lista.scrollAmount();
		this.lista = this.addRenderableWidget(new Lista(this.minecraft, this.width, this.height - y - PIE, y));
		for (Grupo g : todas.get(this.pestana).grupos.get()) {
			this.lista.pon(g);
		}
		this.lista.setScrollAmount(donde);
		int x = (this.width - ANCHO) / 2, pie = this.height - 27;
		this.pie(x, pie, new Boton(Component.translatable("sodium.options.buttons.undo"), () -> false, this.opciones::deshaz), this.opciones::cambiadas);
		this.pie(x + 105, pie, new Boton(Component.translatable("sodium.options.buttons.apply"), () -> false, this.opciones::aplica), this.opciones::cambiadas);
		this.pie(x + 210, pie, new Boton(CommonComponents.GUI_DONE, () -> false, this::onClose), () -> true);
		this.refresca();
	}

	private void pie(int x, int y, Boton b, BooleanSupplier activo) {
		b.activa = activo;
		this.pon(new Pulsador(x, y, 100, b));
	}

	private <T extends AbstractWidget & Refresca> T pon(T w) {
		this.refrescan.add(w);
		return this.addRenderableWidget(w);
	}

	/** Ocupan lo mismo que las filas de abajo; si algún mod añade más de las que caben, pasan a otra fila. @return dónde empieza la lista */
	private int pestanas(List<Pestana> todas, int x) {
		int y = PESTANAS, desde = 0;
		while (desde < todas.size()) {
			int hasta = desde, letras = 0;
			while (hasta < todas.size() && letras + this.font.width(todas.get(hasta).nombre) + (hasta - desde + 1) * 10 <= ANCHO) {
				letras += this.font.width(todas.get(hasta++).nombre);
			}
			hasta = Math.max(hasta, desde + 1);
			int aire = ANCHO - letras, van = 0;
			for (int k = desde; k < hasta; k++) {
				int cual = k, n = hasta - desde, extra = aire * (k - desde + 1) / n - aire * (k - desde) / n;
				int w = this.font.width(todas.get(k).nombre) + extra;
				this.pon(new Pulsador(x + van, y, w, new Boton(todas.get(k).nombre, () -> this.pestana == cual, () -> this.ve(cual))));
				van += w;
			}
			desde = hasta;
			y += ALTO + 2;
		}
		return y + 6;
	}

	/** En cuanto acaba el clic: antes, los botones que lo están atendiendo siguen en uso. */
	private void ve(int cual) {
		if (cual != this.pestana) {
			this.minecraft.schedule(() -> {
				this.pestana = cual;
				this.lista = null;
				this.rebuildWidgets();
			});
		}
	}

	/** Con el teclado, se empieza en la pestaña elegida. */
	@Override
	protected void setInitialFocus() {
		if (this.minecraft.getLastInputType().isKeyboard() && this.children().get(this.pestana) instanceof Pulsador p) {
			this.setInitialFocus(p);
		}
	}

	private void refresca() {
		this.refrescan.forEach(Refresca::refresca);
	}

	@Override
	public void onClose() {
		if (this.opciones.cambiadas()) {
			this.opciones.aplica();
		}
		this.minecraft.gui.setScreen(this.anterior);
	}

	@Override
	public void onFilesDrop(List<Path> archivos) {
		int cual = this.opciones.sueltan(archivos);
		if (cual >= 0) {
			this.pestana = cual;
			this.rebuildWidgets();
		}
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.key() == InputConstants.KEY_TAB && e.hasControlDown()) {
			this.ve(Math.floorMod(this.pestana + (e.hasShiftDown() ? -1 : 1), this.opciones.pestanas().size()));
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float a) {
		super.extractRenderState(g, x, y, a);
		g.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
	}

	// ---- Las filas ----

	private final class Lista extends ContainerObjectSelectionList<Lista.Fila> {
		private Lista(Minecraft mc, int w, int h, int y) {
			super(mc, w, h, y, FILA);
			this.centerListVertically = false;
		}

		private void pon(Grupo g) {
			if (!this.children().isEmpty() || g.rotulo != null) {
				this.addEntry(new Fila(List.of(), null), this.children().isEmpty() ? 3 : 6);
			}
			if (g.rotulo != null) {
				for (var linea : font.split(g.rotulo, ANCHO)) {
					this.addEntry(new Fila(List.of(), linea), 12);
				}
				this.addEntry(new Fila(List.of(), null), 3);
			}
			if (g.columnas > 0) {
				int w = (ANCHO - 5 * (g.columnas - 1)) / g.columnas;
				for (int i = 0; i < g.piezas.size(); i += g.columnas) {
					this.fila(g.piezas.subList(i, Math.min(i + g.columnas, g.piezas.size())), w, 5);
				}
				return;
			}
			// Primero, de dos en dos, las que caben en media fila; las que no, y la que se quede sola, a lo ancho.
			List<Pieza> medias = new ArrayList<>(), anchas = new ArrayList<>();
			for (Pieza p : g.piezas) {
				(p.textos().stream().allMatch(t -> font.width(t) <= (ANCHO - HUECO) / 2 - 4) ? medias : anchas).add(p);
			}
			if (medias.size() % 2 == 1) {
				anchas.addFirst(medias.removeLast());
			}
			for (int i = 0; i < medias.size(); i += 2) {
				this.fila(medias.subList(i, i + 2), (ANCHO - HUECO) / 2, HUECO);
			}
			for (Pieza p : anchas) {
				this.fila(List.of(p), ANCHO, 0);
			}
		}

		private void fila(List<? extends Pieza> piezas, int w, int hueco) {
			List<AbstractWidget> l = new ArrayList<>();
			for (Pieza p : piezas) {
				AbstractWidget b = p instanceof Barra barra ? new Deslizador(w, barra) : new Pulsador(0, 0, w, p);
				b.setX(this.getRowLeft() + l.size() * (w + hueco));
				l.add(b);
				refrescan.add((Refresca) b);
			}
			this.addEntry(new Fila(l, null));
		}

		@Override
		public int getRowWidth() {
			return ANCHO;
		}

		/** Sin fondo, como el menú de Escape. */
		@Override
		protected void extractListBackground(GuiGraphicsExtractor g) {
		}

		/** Las rayas solo hacen falta si hay algo que se esconde detrás. */
		@Override
		protected void extractListSeparators(GuiGraphicsExtractor g) {
			if (this.maxScrollAmount() > 0) {
				super.extractListSeparators(g);
			}
		}

		private final class Fila extends ContainerObjectSelectionList.Entry<Fila> {
			private final List<AbstractWidget> dentro;
			private final FormattedCharSequence texto;

			private Fila(List<AbstractWidget> dentro, FormattedCharSequence texto) {
				this.dentro = dentro;
				this.texto = texto;
			}

			@Override
			public void extractContent(GuiGraphicsExtractor g, int x, int y, boolean encima, float a) {
				if (this.texto != null) {
					g.centeredText(font, this.texto, this.getX() + ANCHO / 2, this.getY() + 2, 0xFFFFFFFF);
				}
				for (AbstractWidget w : this.dentro) {
					w.setY(this.getY() + (FILA - ALTO) / 2);
					w.extractRenderState(g, x, y, a);
				}
			}

			@Override
			public List<? extends GuiEventListener> children() {
				return this.dentro;
			}

			@Override
			public List<? extends NarratableEntry> narratables() {
				return this.dentro;
			}
		}
	}

	// ---- Los botones ----

	private interface Refresca {
		void refresca();
	}

	/** La explicación tarda un poco en salir, para que no tape las opciones al pasar el ratón por encima. */
	private static void explica(AbstractWidget w, Pieza p) {
		Component t = p.explica.get();
		w.setTooltip(t == null || t.getString().isBlank() ? null : Tooltip.create(t));
		w.setTooltipDelay(Duration.ofMillis(450));
	}

	private final class Pulsador extends AbstractButton implements Refresca {
		private final Pieza pieza;

		private Pulsador(int x, int y, int w, Pieza pieza) {
			super(x, y, w, ALTO, pieza.nombre);
			this.pieza = pieza;
		}

		private boolean elegido() {
			return this.pieza instanceof Boton b && b.elegido.getAsBoolean();
		}

		@Override
		public void refresca() {
			this.setMessage(this.pieza instanceof Ciclo c ? c.conValor(c.valor.get()) : this.pieza.nombre);
			this.active = this.pieza.activa.getAsBoolean();
			explica(this, this.pieza);
		}

		@Override
		public void onPress(InputWithModifiers e) {
			if (this.pieza instanceof Ciclo c) {
				c.pasa.accept(e.hasShiftDown() ? -1 : 1);
			} else if (this.pieza instanceof Boton b) {
				b.que.run();
			}
			GraficosPropios.this.refresca();
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int x, int y, float a) {
			if (this.elegido()) {
				g.blitSprite(RenderPipelines.GUI_TEXTURED, this.isHoveredOrFocused() ? ELEGIDO_ENCIMA : ELEGIDO, this.getX(), this.getY(), this.getWidth(), this.getHeight());
				g.text(font, this.getMessage(), this.getX() + (this.getWidth() - font.width(this.getMessage())) / 2, this.getY() + (this.getHeight() - 8) / 2, VentanaPropia.TINTA, false);
				return;
			}
			this.extractDefaultSprite(g);
			this.extractDefaultLabel(g.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE));
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput salida) {
			this.defaultButtonNarrationText(salida);
		}
	}

	private final class Deslizador extends AbstractSliderButton implements Refresca {
		private final Barra barra;

		private Deslizador(int w, Barra barra) {
			super(0, 0, w, ALTO, barra.nombre, 0);
			this.barra = barra;
		}

		private void coloca() {
			int min = this.barra.min.getAsInt(), max = this.barra.max.getAsInt();
			this.value = max > min ? Math.clamp((this.barra.lee.getAsInt() - min) / (double) (max - min), 0, 1) : 0;
		}

		@Override
		public void refresca() {
			this.coloca();
			this.active = this.barra.activa.getAsBoolean();
			this.updateMessage();
			explica(this, this.barra);
		}

		@Override
		protected void updateMessage() {
			this.setMessage(this.barra.conValor(this.barra.valor.apply(this.barra.lee.getAsInt())));
		}

		/** Apagada se ve como cualquier botón apagado. */
		@Override
		public void extractWidgetRenderState(GuiGraphicsExtractor g, int x, int y, float a) {
			if (this.active) {
				super.extractWidgetRenderState(g, x, y, a);
				return;
			}
			g.blitSprite(RenderPipelines.GUI_TEXTURED, APAGADO, this.getX(), this.getY(), this.getWidth(), this.getHeight());
			this.extractScrollingStringOverContents(g.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE), this.getMessage(), TEXT_MARGIN);
			this.handleCursor(g);
		}

		/** El tirador salta de un valor permitido a otro. */
		@Override
		protected void applyValue() {
			int min = this.barra.min.getAsInt(), max = this.barra.max.getAsInt(), paso = Math.max(1, this.barra.paso.getAsInt());
			this.cambia(min + (int) Math.round(this.value * (max - min) / paso) * paso);
			this.coloca();
		}

		private void cambia(int v) {
			v = Math.clamp(v, this.barra.min.getAsInt(), this.barra.max.getAsInt());
			if (v != this.barra.lee.getAsInt()) {
				this.barra.pon.accept(v);
				GraficosPropios.this.refresca();
			}
		}

		/** Con las flechas se avanza un valor, no un píxel. */
		@Override
		public boolean keyPressed(KeyEvent e) {
			if (this.canChangeValue && (e.isLeft() || e.isRight())) {
				this.cambia(this.barra.lee.getAsInt() + Math.max(1, this.barra.paso.getAsInt()) * (e.isLeft() ? -1 : 1));
				return true;
			}
			return super.keyPressed(e);
		}
	}
}
