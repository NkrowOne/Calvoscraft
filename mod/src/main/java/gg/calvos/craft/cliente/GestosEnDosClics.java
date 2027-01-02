package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import io.github.kosmx.emotes.PlatformTools;
import io.github.kosmx.emotes.arch.gui.widgets.EmoteListWidget;
import io.github.kosmx.emotes.arch.gui.widgets.GuideWidget;
import io.github.kosmx.emotes.arch.library.LibraryModals;
import io.github.kosmx.emotes.arch.screen.ingame.FastMenuScreen;
import io.github.kosmx.emotes.arch.screen.ingame.FullMenuScreen;
import io.github.kosmx.emotes.arch.screen.widget.AbstractFastChooseWidget;
import io.github.kosmx.emotes.main.EmoteHolder;
import io.github.kosmx.emotes.server.config.Serializer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;

/**
 * En el menú rápido de Emotecraft (tecla B), un clic en una casilla vacía abre la lista de gestos, y el gesto elegido queda en esa casilla.
 * El clic derecho hace lo mismo en una casilla ocupada. Sirven los gestos de la lista y los de la biblioteca en línea.
 */
public final class GestosEnDosClics implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		if (FabricLoader.getInstance().isModLoaded("emotecraft")) {
			Menu.registrar();
		}
	}

	/** Aparte, para que el juego arranque también sin Emotecraft. */
	private static final class Menu {
		private static final Component AYUDA = Component.literal("Haz clic en un gesto para usarlo.\n\nHaz clic en una casilla con + para añadir un gesto.\n\nPara cambiar un gesto, haz clic derecho en él.");

		static void registrar() {
			ScreenEvents.AFTER_INIT.register((mc, pantalla, ancho, alto) -> {
				if (pantalla.getClass() == FullMenuScreen.class) {
					llamar(pantalla, "Volver");
				}
				if (!(pantalla instanceof FastMenuScreen)) {
					return;
				}
				AbstractFastChooseWidget menu = pantalla.children().stream()
					.filter(AbstractFastChooseWidget.class::isInstance).map(AbstractFastChooseWidget.class::cast).findFirst().orElse(null);
				if (menu == null) {
					return;
				}
				ayuda(pantalla, AYUDA);
				centrar(pantalla, menu);
				llamar(pantalla, "Cerrar");
				ScreenMouseEvents.allowMouseClick(pantalla).register((p, clic) -> !abrir(mc, p, menu, clic));
				ScreenEvents.afterExtract(pantalla).register((p, dibujo, x, y, parte) -> pintar(dibujo, menu, x, y));
			});
		}

		private static boolean abrir(Minecraft mc, Screen pantalla, AbstractFastChooseWidget menu, MouseButtonEvent clic) {
			var casillas = menu.getChooseElements();
			for (int i = 0; i < casillas.size(); i++) {
				if (casillas.get(i).isMouseOver(clic.x(), clic.y())) {
					if (clic.button() != (casillas.get(i).hasEmote() ? InputConstants.MOUSE_BUTTON_RIGHT : InputConstants.MOUSE_BUTTON_LEFT)) {
						return false;
					}
					AbstractWidget.playButtonClickSound(mc.getSoundManager());
					mc.gui.setScreen(new Elegir(pantalla, menu.getCurrentPage(), i));
					return true;
				}
			}
			return false;
		}

		/** Emotecraft da las casillas vacías por inútiles: ni se iluminan ni cambia el cursor. */
		private static void pintar(GuiGraphicsExtractor dibujo, AbstractFastChooseWidget menu, int x, int y) {
			int numero = 0;
			for (var casilla : menu.getChooseElements()) {
				numero++;
				if (!(casilla instanceof AbstractWidget w)) {
					continue;
				}
				boolean encima = casilla.isMouseOver(x, y);
				boolean propia = RuedaGestos.esNuestra(w);
				if (propia) {
					RuedaGestos.rotulo(dibujo, w, numero, casilla.hasEmote() ? casilla.getEmote().name.getString() : null, encima);
				}
				if (casilla.hasEmote()) {
					continue;
				}
				if (encima) {
					dibujo.requestCursor(CursorTypes.POINTING_HAND);
				}
				if (propia) {
					continue;
				}
				if (encima) {
					dibujo.fill(w.getX() + 1, w.getY() + 1, w.getRight() - 1, w.getBottom() - 1, 0x40FFFFFF);
				}
				int cx = w.getX() + w.getWidth() / 2;
				int cy = w.getY() + w.getHeight() / 2;
				int largo = Math.max(3, w.getWidth() / 8);
				int color = encima ? 0xFFFFFFFF : 0xB0FFFFFF;
				dibujo.fill(cx - largo, cy - 1, cx + largo, cy + 1, color);
				dibujo.fill(cx - 1, cy - largo, cx + 1, cy - 1, color);
				dibujo.fill(cx - 1, cy + 1, cx + 1, cy + largo, color);
			}
			RuedaGestos.pagina(dibujo, menu.getX() + menu.getWidth() / 2F, menu.getY() + menu.getHeight() / 2F);
		}

		/** El botón con el que se dejan: la rueda se abre desde el juego y la lista, desde la rueda. Decía «Cancelar», y no se cancela nada. */
		private static void llamar(Screen pantalla, String como) {
			pantalla.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
				.filter(b -> b.getMessage().equals(CommonComponents.GUI_CANCEL)).forEach(b -> b.setMessage(Component.literal(como)));
		}

		private static void ayuda(Screen pantalla, Component texto) {
			pantalla.children().stream().filter(GuideWidget.class::isInstance).map(GuideWidget.class::cast).forEach(g -> g.setMessage(texto));
		}

		/** Con otro texto, el cartel cambia de tamaño y hay que volver a ajustarlo al hueco de la derecha. */
		private static void centrar(Screen pantalla, AbstractFastChooseWidget menu) {
			int medio = menu.getY() + menu.getHeight() / 2;
			int alto = Math.min(medio, pantalla.height - medio);
			pantalla.children().stream().filter(GuideWidget.class::isInstance).map(GuideWidget.class::cast)
				.forEach(g -> g.centerIn(menu.getRight(), medio - alto, pantalla.width, medio + alto));
		}
	}

	/** La lista de gestos de siempre, pero el clic coloca el gesto en la casilla en vez de usarlo. */
	private static final class Elegir extends FullMenuScreen implements Piel.Prestada {
		private final int pagina;
		private final int casilla;
		private int peticion;

		Elegir(Screen menu, int pagina, int casilla) {
			super(menu);
			this.pagina = pagina;
			this.casilla = casilla;
		}

		@Override
		protected void addPlayerPreview() {
			super.addPlayerPreview();
			Menu.ayuda(this, Component.literal("Haz clic en un gesto para colocarlo en la casilla " + (casilla + 1) + "."));
		}

		@Override
		protected void addFooter() {
			LinearLayout pie = layout.addToFooter(LinearLayout.horizontal().spacing(8));
			pie.addChild(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).build());
			if (PlatformTools.getConfig().fastMenuEmotes[pagina][casilla] != null) {
				pie.addChild(Button.builder(Component.literal("Vaciar casilla"), b -> guardar(null)).build());
			}
		}

		/** Los de la biblioteca en línea se descargan antes, así que pueden tardar o fallar. Cuenta el último en el que se ha hecho clic. */
		@Override
		protected void onPressed(EmoteListWidget.ListEntry fila, boolean conSonido) {
			if (!(fila instanceof EmoteListWidget.EmoteLikeEntry gesto)) {
				return;
			}
			int esta = ++peticion;
			gesto.getEmote().whenCompleteAsync((animacion, fallo) -> {
				if (esta != peticion) {
					return;
				}
				if (fallo != null) {
					LibraryModals.show(fallo);
					LoggerFactory.getLogger("CalvosCraft").warn("No se ha podido cargar el gesto", fallo);
					return;
				}
				guardar(new EmoteHolder(animacion));
			}, minecraft);
		}

		private void guardar(EmoteHolder gesto) {
			PlatformTools.getConfig().fastMenuEmotes[pagina][casilla] = gesto;
			Serializer.INSTANCE.saveConfig();
			onClose();
		}

		@Override
		public void removed() {
			peticion++;
			super.removed();
		}
	}
}
