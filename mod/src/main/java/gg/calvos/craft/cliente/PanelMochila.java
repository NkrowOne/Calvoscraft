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
 * La mochila. Su sitio está dentro del inventario, al lado de la segunda mano; puesta, lo que lleva se ve en una ventana a la izquierda, de tres en tres para que quepa con cualquier tamaño de pantalla.
 * Aquí solo se dibuja y se dice dónde se ha pulsado; lo que pasa lo decide el servidor (juego/Mochila.java), que contesta con lo que queda dentro.
 */
final class PanelMochila {
	private static final KeyMapping ABRIR = new KeyMapping("key.calvoscraft.mochila", InputConstants.KEY_I, CalvosCraftCliente.TECLAS);
	/** La ventana, con la cabecera y los márgenes de las demás ({@link Recipiente}), la fila de botones y lo que se separa del inventario. */
	private static final int CASILLA = 18, BORDE = 8, ANCHO = 3 * CASILLA + 2 * BORDE, CABECERA = Recipiente.CABECERA, BOTON = 14, AIRE = 6, REJILLA = CABECERA + AIRE + BOTON + AIRE, SEPARA = 5, INVENTARIO = 176, NADA = Integer.MIN_VALUE;
	/** Dónde empieza, en el inventario, la casilla en la que se pone: con nuestro marco, al lado de la segunda mano; con el dibujo de un paquete de recursos, donde no tapa nada. */
	private static final int HUECO_X = 97, HUECO_X_AJENO = 145, HUECO_Y = 61;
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

	private static boolean hay() {
		return lleva.puede() && ClientPlayNetworking.canSend(MochilaClic.TYPE);
	}

	/** Con el libro de recetas abierto no se ve lo de dentro: ocupa ese lado, y en el otro está la lista de objetos. */
	private static boolean abierta(InventoryScreen p) {
		return hay() && !lleva.dentro().isEmpty() && inventario(p, true) <= (p.width - INVENTARIO + 1) / 2 && izquierda(p) > 0;
	}

	/** Dónde está lo de dentro, con su sombra, o null si no se ve: la lista de objetos no puede ponerse encima. */
	static int[] zona(Screen s) {
		return s instanceof InventoryScreen p && abierta(p) ? new int[]{izquierda(p) - 1, arriba(p) - 1, ANCHO + 2, alto() + 2} : null;
	}

	private static int inventario(InventoryScreen p, boolean horizontal) {
		AbstractContainerScreenAccessor a = (AbstractContainerScreenAccessor) p;
		return horizontal ? a.calvoscraft$izquierda() : a.calvoscraft$arriba();
	}

	private static int huecoX(InventoryScreen p) {
		return inventario(p, true) + (Recipiente.lleva(p) ? HUECO_X : HUECO_X_AJENO);
	}

	private static int huecoY(InventoryScreen p) {
		return inventario(p, false) + HUECO_Y;
	}

	private static int alto() {
		return REJILLA + (lleva.dentro().size() + 2) / 3 * CASILLA + BORDE;
	}

	private static int izquierda(InventoryScreen p) {
		int[] m = Recipiente.marco(p);
		return (m == null ? inventario(p, true) : m[0] + 1) - SEPARA - ANCHO;
	}

	/** A la altura del inventario, si cabe. */
	private static int arriba(InventoryScreen p) {
		int[] m = Recipiente.marco(p);
		return Math.max(3, Math.min(m == null ? inventario(p, false) : m[1] + 1, p.height - 3 - alto()));
	}

	/** Lo que hay bajo el ratón: un hueco, desde 0, una de las constantes de MochilaClic o NADA. */
	private static int en(InventoryScreen p, double raton, double altura) {
		double x = raton - huecoX(p), y = altura - huecoY(p);
		if (x >= 0 && x < CASILLA && y >= 0 && y < CASILLA) {
			return MochilaClic.ESPALDA;
		}
		if (!abierta(p)) {
			return NADA;
		}
		x = raton - izquierda(p) - BORDE;
		y = altura - arriba(p);
		for (int k = 0; k < botones(); k++) {
			if (x >= botonX(k) && x < botonX(k) + botonAncho() && y >= CABECERA + AIRE && y < CABECERA + AIRE + BOTON) {
				return BOTONES[k];
			}
		}
		int c = (int) Math.floor(x / CASILLA), f = (int) Math.floor((y - REJILLA) / CASILLA), n = f * 3 + c;
		return c >= 0 && c < 3 && f >= 0 && n < lleva.dentro().size() ? n : NADA;
	}

	private static int botones() {
		return lleva.recoge() > 0 ? 3 : 2;
	}

	/** Entre todos ocupan lo mismo que las tres columnas. */
	private static float botonAncho() {
		return (3 * CASILLA - 1 - 3 * (botones() - 1)) / (float) botones();
	}

	private static float botonX(int cual) {
		return .5F + cual * (botonAncho() + 3);
	}

	// ---- El ratón ----

	private static boolean pulsar(InventoryScreen p, MouseButtonEvent e) {
		if (!hay()) {
			return false;
		}
		int donde = en(p, e.x(), e.y());
		double x = e.x() - izquierda(p), y = e.y() - arriba(p);
		if (donde == NADA && (!abierta(p) || x < 0 || y < 0 || x >= ANCHO || y >= alto())) {
			return false;
		}
		pulsando = true;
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
		if (!hay()) {
			return;
		}
		int encima = en(pantalla, raton, altura), hx = huecoX(pantalla), hy = huecoY(pantalla);
		boolean puesta = !lleva.mochila().isEmpty(), abierta = abierta(pantalla);
		Pintor p = Pintor.enPuntos(g);
		Tinte t = Tinte.AZUL;
		// Su casilla, en el inventario. Con la mochila puesta, del color de la tela y más clara, para que se distinga.
		casilla(p, hx, hy, puesta ? ARGB.srgbLerp(.55F, oscura(lleva.tela()), 0xFFFFFFFF) : t.casilla, ARGB.color(Recipiente.FILO, t.contorno), encima == MochilaClic.ESPALDA);
		if (!puesta) {
			p.imagenDe("recipiente/mochila", 2 * hx + 4, 2 * hy + 4, 28, 0xA0FFFFFF);
		}
		if (Recipiente.lleva(pantalla)) {
			p.texto("gruesa_13", "Mochila", 2 * (hx + CASILLA) + 8, 2 * hy + 22.5F, t.rotulo);
		}
		int x = izquierda(pantalla), y = arriba(pantalla);
		if (abierta) {
			ventana(p, x, y, encima);
		}
		p.fin();
		objeto(g, lleva.mochila(), hx + 1, hy + 1);
		for (int n = 0; abierta && n < lleva.dentro().size(); n++) {
			objeto(g, lleva.dentro().get(n), x + BORDE + 1 + n % 3 * CASILLA, y + REJILLA + 1 + n / 3 * CASILLA);
		}
		if (encima != NADA && pantalla.getMenu().getCarried().isEmpty()) {
			explicar(g, encima, raton, altura);
		}
	}

	/** El color de la tela, tan oscuro como haga falta para que se lea encima en blanco. */
	private static int oscura(int tela) {
		float luz = (.30F * ARGB.red(tela) + .59F * ARGB.green(tela) + .11F * ARGB.blue(tela)) / 255;
		return ARGB.srgbLerp(Math.clamp(.16F + (luz - .34F) * 1.1F, .16F, .70F), 0xFF000000 | tela, 0xFF141F40);
	}

	/** Lo que lleva dentro, con el marco de las demás ventanas y el color de su tela. Las medidas, en puntos. */
	private static void ventana(Pintor p, int x, int y, int encima) {
		int tela = oscura(lleva.tela()), noche = 0xFF141F40, claro = ARGB.srgbLerp(.55F, tela, 0xFFFFFFFF);
		float a = 2 * x, b = 2 * y, w = 2 * ANCHO, h = 2 * alto(), d = 2 * CABECERA;
		Recipiente.marco(p, claro, ARGB.srgbLerp(.45F, claro, noche), ARGB.srgbLerp(.26F, tela, noche), ARGB.srgbLerp(.46F, tela, noche), a, b, w, h);
		int c = ARGB.srgbLerp(.14F, tela, 0xFFFFFFFF), c2 = ARGB.srgbLerp(.12F, tela, noche);
		p.caja(a, b, w, d, 14, c, c2, true);
		p.caja(a, b + d - 14, w, 14, 0, c, c2, true);
		p.caja(a + 14, b + 1, w - 28, 1, 0, 0x40FFFFFF);
		p.caja(a, b + d, w, 10, 0, 0x46000000, 0, false);
		p.caja(a, b + d - 1, w, 1.5F, 0, claro);
		long libres = lleva.dentro().stream().filter(ItemStack::isEmpty).count();
		float cabe = w - 4 * BORDE;
		p.texto("gruesa_18", p.recortar("gruesa_18", "Mochila", cabe), a + 2 * BORDE + 1, b + 24, Recipiente.BLANCO);
		p.texto("gruesa_13", p.recortar("gruesa_13", libres == 0 ? "Está llena" : libres == 1 ? "1 hueco libre" : libres + " huecos libres", cabe), a + 2 * BORDE + 1, b + 41, ARGB.srgbLerp(.86F, tela, 0xFFFFFFFF));
		for (int k = 0; k < botones(); k++) {
			boton(p, a + 2 * (BORDE + botonX(k)), b + 2 * (CABECERA + AIRE), 2 * botonAncho(), k, encima == BOTONES[k], tela, claro);
		}
		int fondo = ARGB.srgbLerp(.30F, tela, 0xFFFFFFFF), filo = ARGB.color(96, ARGB.srgbLerp(.75F, tela, 0xFFFFFFFF));
		for (int n = 0; n < lleva.dentro().size(); n++) {
			casilla(p, x + BORDE + n % 3 * CASILLA, y + REJILLA + n / 3 * CASILLA, fondo, filo, encima == n);
		}
	}

	private static void casilla(Pintor p, int x, int y, int fondo, int filo, boolean encima) {
		Recipiente.casilla(p, 2 * x, 2 * y, fondo, filo);
		if (encima) {
			p.caja(2 * x + 1, 2 * y + 1, 34, 34, 6.4F, 0x40FFFFFF);
			p.borde(2 * x + 1, 2 * y + 1, 34, 34, 6.4F, 2, 0xFFFFFFFF);
		}
	}

	/** Ordenar, guardar repetidos y recoger objetos, que se enciende en verde. */
	private static void boton(Pintor p, float x, float y, float w, int cual, boolean encima, int tela, int filo) {
		boolean activo = cual == 2 && lleva.recoge() == 2;
		VentanaPropia.macizo(p, x, y, w, 2 * BOTON, activo ? 0xFF4FA56A : ARGB.srgbLerp(.18F, tela, 0xFFFFFFFF), activo ? 0xFF2C7A47 : ARGB.srgbLerp(.10F, tela, 0xFF141F40), activo ? 0xFFB6F2C6 : filo, encima ? 1 : 0, 0);
		p.imagenDe("mochila/" + (cual == 0 ? "ordenar" : cual == 1 ? "guardar" : "recoger"), x + w / 2 - 10, y + BOTON - 11, 20, cual == 2 && !activo ? 0xA0FFFFFF : 0xFFFFFFFF);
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
