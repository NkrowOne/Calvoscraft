package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.mixin.AbstractContainerScreenAccessor;
import gg.calvos.craft.red.MochilaClic;
import gg.calvos.craft.red.MochilaPayload;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;

/**
 * La mochila puesta, junto al inventario: de tres en tres, para que quepa a su lado con cualquier tamaño de ventana.
 * Aquí solo se dibuja y se dice dónde se ha pulsado; lo que pasa lo decide el servidor (juego/Mochila.java), que contesta con lo que queda dentro.
 */
final class PanelMochila {
	private static final KeyMapping ABRIR = new KeyMapping("key.calvoscraft.mochila", InputConstants.KEY_I, CalvosCraftCliente.TECLAS);
	private static final int CASILLA = 18, BORDE = 7, ANCHO = 3 * CASILLA + 2 * BORDE, CABECERA = 22, SEPARA = 3, INVENTARIO = 176, NADA = Integer.MIN_VALUE;
	private static final int[] BOTONES = {MochilaClic.ORDENAR, MochilaClic.REPETIDOS, MochilaClic.RECOGER};
	private static MochilaPayload lleva = MochilaPayload.NADA;
	/** Si el clic empezó en el panel, el juego no debe ver cuándo se suelta: tiraría al suelo lo que se lleva cogido. */
	private static boolean pulsando;

	private PanelMochila() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(MochilaPayload.TYPE, MochilaPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MochilaClic.TYPE, MochilaClic.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(MochilaPayload.TYPE, (m, contexto) -> lleva = m);
		KeyMappingHelper.registerKeyMapping(ABRIR);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (ABRIR.consumeClick()) {
				if (mc.getConnection() != null && mc.getConnection().getCommands().getRoot().getChild("mochila") != null) {
					mc.getConnection().sendCommand("mochila");
				}
			}
		});
		ScreenEvents.AFTER_INIT.register((mc, pantalla, ancho, alto) -> {
			if (pantalla instanceof InventoryScreen p) {
				pulsando = false;
				ScreenEvents.afterBackground(p).register((s, g, x, y, parte) -> pintar(p, g, x, y));
				ScreenMouseEvents.allowMouseClick(p).register((s, e) -> !pulsar(p, e));
				ScreenMouseEvents.allowMouseRelease(p).register((s, e) -> {
					boolean era = pulsando;
					pulsando = false;
					return !era;
				});
			}
		});
	}

	static void olvidar() {
		lleva = MochilaPayload.NADA;
	}

	// ---- Dónde está cada cosa ----

	/** Con el libro de recetas abierto no sale: ocupa ese lado, y en el otro está la lista de objetos. */
	private static boolean hay(InventoryScreen p) {
		int x = ((AbstractContainerScreenAccessor) p).calvoscraft$izquierda();
		return lleva.puede() && x <= (p.width - INVENTARIO + 1) / 2 && x >= ancho() && ClientPlayNetworking.canSend(MochilaClic.TYPE);
	}

	private static int filas() {
		return (lleva.dentro().size() + 2) / 3;
	}

	private static int ancho() {
		return filas() == 0 ? CASILLA + 2 * BORDE : ANCHO;
	}

	private static int alto() {
		return filas() == 0 ? CASILLA + 2 * BORDE : CABECERA + filas() * CASILLA + 2 * BORDE;
	}

	private static int izquierda(InventoryScreen p) {
		return Math.max(0, ((AbstractContainerScreenAccessor) p).calvoscraft$izquierda() - ancho() - SEPARA);
	}

	/** A la altura del inventario; si es más alta que él, centrada. */
	private static int arriba(InventoryScreen p) {
		int y = ((AbstractContainerScreenAccessor) p).calvoscraft$arriba();
		return Math.max(2, alto() > 166 ? y + (166 - alto()) / 2 : y);
	}

	/** Lo que hay bajo el ratón: un hueco, desde 0, una de las constantes de MochilaClic o NADA. */
	private static int en(InventoryScreen p, double raton, double altura) {
		double x = raton - izquierda(p) - BORDE, y = altura - arriba(p) - BORDE;
		if (x >= 0 && x < CASILLA && y >= 0 && y < CASILLA) {
			return MochilaClic.ESPALDA;
		}
		if (filas() == 0) {
			return NADA;
		}
		for (int k = 0; k < botones(); k++) {
			if (x >= 20 + 12 * k && x < 31 + 12 * k && y >= 3.5 && y < 14.5) {
				return BOTONES[k];
			}
		}
		int c = (int) Math.floor(x / CASILLA), f = (int) Math.floor((y - CABECERA) / CASILLA), n = f * 3 + c;
		return c >= 0 && c < 3 && f >= 0 && n < lleva.dentro().size() ? n : NADA;
	}

	private static int botones() {
		return lleva.recoge() > 0 ? 3 : 2;
	}

	// ---- El ratón ----

	private static boolean pulsar(InventoryScreen p, MouseButtonEvent e) {
		double x = e.x() - izquierda(p), y = e.y() - arriba(p);
		if (!hay(p) || x < 0 || y < 0 || x >= ancho() || y >= alto()) {
			return false;
		}
		pulsando = true;
		int donde = en(p, e.x(), e.y());
		boolean derecho = e.button() == InputConstants.MOUSE_BUTTON_RIGHT;
		if (donde != NADA && (derecho || e.button() == InputConstants.MOUSE_BUTTON_LEFT)) {
			ClientPlayNetworking.send(new MochilaClic(donde, derecho, e.hasShiftDown()));
			if (donde < MochilaClic.ESPALDA) {
				Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
			}
		}
		return true;
	}

	// ---- El dibujo ----

	private static void pintar(InventoryScreen pantalla, GuiGraphicsExtractor g, int raton, int altura) {
		if (!hay(pantalla)) {
			return;
		}
		int x = izquierda(pantalla), y = arriba(pantalla), w = ancho(), h = alto(), encima = en(pantalla, raton, altura);
		Pintor p = new Pintor(g);
		float u = p.unidad();
		int tela = 0xFF000000 | (lleva.mochila().isEmpty() ? 0x3A5EA0 : lleva.tela());
		int claro = ARGB.srgbLerp(.45F, tela, 0xFFFFFFFF);
		p.caja((x - 1) / u, (y + 1) / u, (w + 2) / u, (h + 1) / u, 8 / u, 0x55000000);
		p.caja(x / u, y / u, w / u, h / u, 7 / u, claro, ARGB.srgbLerp(.25F, tela, 0xFF000000), false);
		p.caja((x + 1) / u, (y + 1) / u, (w - 2) / u, (h - 2) / u, 6 / u, ARGB.srgbLerp(.62F, tela, 0xFF0A1022), ARGB.srgbLerp(.84F, tela, 0xFF0A1022), false);
		int x0 = x + BORDE, y0 = y + BORDE;
		casilla(p, u, x0, y0, encima == MochilaClic.ESPALDA, tela);
		if (!lleva.mochila().isEmpty()) {
			// Más clara que las demás: la mochila es del mismo color.
			p.caja((x0 + .5F) / u, (y0 + .5F) / u, 17 / u, 17 / u, 3 / u, ARGB.srgbLerp(.62F, tela, 0xFFFFFFFF), ARGB.srgbLerp(.30F, tela, 0xFFFFFFFF), false);
		}
		for (int k = 0; filas() > 0 && k < botones(); k++) {
			boton(p, u, x0 + 20 + 12 * k, y0 + 3.5F, k, encima == BOTONES[k]);
		}
		for (int n = 0; n < lleva.dentro().size(); n++) {
			casilla(p, u, x0 + n % 3 * CASILLA, y0 + CABECERA + n / 3 * CASILLA, encima == n, tela);
		}
		if (lleva.mochila().isEmpty()) {
			p.imagenDe("mochila/espalda", (x0 + 2) / u, (y0 + 2) / u, Math.round(14 / u), 0x66FFFFFF);
		}
		p.fin();
		objeto(g, lleva.mochila(), x0 + 1, y0 + 1);
		for (int n = 0; n < lleva.dentro().size(); n++) {
			objeto(g, lleva.dentro().get(n), x0 + 1 + n % 3 * CASILLA, y0 + 1 + CABECERA + n / 3 * CASILLA);
		}
		if (encima != NADA && pantalla.getMenu().getCarried().isEmpty()) {
			explicar(g, encima, raton, altura);
		}
	}

	private static void casilla(Pintor p, float u, float x, float y, boolean encima, int tela) {
		p.caja((x + .5F) / u, (y + .5F) / u, 17 / u, 17 / u, 3 / u, ARGB.srgbLerp(.60F, tela, 0xFF0A1022));
		p.borde((x + .5F) / u, (y + .5F) / u, 17 / u, 17 / u, 3 / u, 1, 0x2EFFFFFF);
		if (encima) {
			p.caja((x + .5F) / u, (y + .5F) / u, 17 / u, 17 / u, 3 / u, 0x40FFFFFF);
		}
	}

	private static void boton(Pintor p, float u, float x, float y, int cual, boolean encima) {
		boolean pausa = cual == 2 && lleva.recoge() == 1;
		int arriba = cual == 0 ? 0xFFFFDC7C : pausa ? 0xFFF0B078 : 0xFF84DE9E, abajo = cual == 0 ? 0xFFF2AE38 : pausa ? 0xFFCE7A42 : 0xFF4AAC68;
		p.caja(x / u, (y + .8F) / u, 11 / u, 11 / u, 3 / u, ARGB.srgbLerp(.5F, abajo, 0xFF000000));
		p.caja(x / u, y / u, 11 / u, 11 / u, 3 / u, encima ? ARGB.srgbLerp(.35F, arriba, 0xFFFFFFFF) : arriba, encima ? ARGB.srgbLerp(.35F, abajo, 0xFFFFFFFF) : abajo, false);
		p.imagenDe("mochila/" + (cual == 0 ? "ordenar" : cual == 1 ? "guardar" : "recoger"), (x + 1) / u, (y + 1) / u, Math.round(9 / u), 0xFF2A1C08);
	}

	private static void objeto(GuiGraphicsExtractor g, ItemStack i, int x, int y) {
		if (!i.isEmpty()) {
			g.item(i, x, y);
			g.itemDecorations(Minecraft.getInstance().font, i, x, y);
		}
	}

	private static void explicar(GuiGraphicsExtractor g, int que, int x, int y) {
		Minecraft mc = Minecraft.getInstance();
		ItemStack i = que >= 0 ? lleva.dentro().get(que) : ItemStack.EMPTY;
		if (!i.isEmpty()) {
			g.setTooltipForNextFrame(mc.font, Screen.getTooltipFromItem(mc, i), i.getTooltipImage(), x, y);
			return;
		}
		List<Component> l = switch (que) {
			case MochilaClic.ESPALDA -> !lleva.mochila().isEmpty() ? List.of(lleva.mochila().getHoverName(), texto("Haz clic para quitártela", 0xB8C4DE), texto("Haz clic derecho para abrirla", 0xFFCC4D)) : List.of(texto("Tu espalda", 0xFFCC4D), texto("Coloca aquí una mochila para llevarla puesta", 0xB8C4DE));
			case MochilaClic.ORDENAR -> List.of(texto("Ordenar", 0xFFCC4D));
			case MochilaClic.REPETIDOS -> List.of(texto("Guardar repetidos", 0x84DE9E), texto("Guarda lo que ya tenga iguales dentro", 0xB8C4DE));
			case MochilaClic.RECOGER -> List.of(texto(lleva.recoge() == 2 ? "Recoger objetos: activado" : "Recoger objetos: en pausa", lleva.recoge() == 2 ? 0x84DE9E : 0xF0B078), texto("Haz clic para cambiarlo", 0xB8C4DE));
			default -> List.of();
		};
		if (!l.isEmpty()) {
			g.setComponentTooltipForNextFrame(mc.font, l, x, y);
		}
	}

	private static Component texto(String t, int color) {
		return Component.literal(t).withColor(color);
	}
}
