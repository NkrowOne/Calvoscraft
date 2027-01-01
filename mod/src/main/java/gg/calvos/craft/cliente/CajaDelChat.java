package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.EditBoxAccessor;
import gg.calvos.craft.mixin.FontAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * La caja donde se escribe en el chat del modpack, a juego con la lista de jugadores. Los mensajes, en {@link ChatPropio}.
 * Los dibujos salen de herramientas/generar_chat.py.
 */
public final class CajaDelChat {
	private static final Identifier ESCRIBIR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "chat/escribir");
	static final FontDescription LETRA = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "chat"));
	/** Los de la lista de jugadores. */
	public static final int NOCHE = 0x0F172D, AZUL = 0x7FB0E6, GRIS = 0xFFA5B4D4, SUGERENCIAS = 0xF0131D38, ELEGIDO = 0xFF24477F;
	/** Lo que se separa del borde de la pantalla. */
	private static final int MARGEN = 4;
	/** COLUMNA: donde empieza el texto de los mensajes, que aquí se sigue. */
	private static final int ALTO = 13, DENTRO = 8, COLUMNA = 20;
	/** Dónde va la cara de quien escribe: debajo de las de los mensajes. */
	private static final int CARA = 8;
	/** Desde cuántos caracteres libres se avisa de los que quedan. */
	private static final int AVISA = 50, MAXIMO = 256;
	private static Font letra;
	public static final Component FUERA_DE_LA_LISTA = Component.literal("No está en la lista. Envíalo y te ayudaremos a escribirlo.");

	private CajaDelChat() {
	}

	public static boolean enCalvosCraft() {
		return CalvosCraftCliente.oficial(Minecraft.getInstance().getCurrentServer());
	}

	/** La letra del chat, también para lo que se escribe: así el cursor cae donde debe. */
	public static Font letra(Font original) {
		if (letra == null) {
			Font.Provider suya = ((FontAccessor) original).calvoscraft$letras();
			letra = new Font(new Font.Provider() {
				@Override
				public GlyphSource glyphs(FontDescription cual) {
					return suya.glyphs(cual.equals(FontDescription.DEFAULT) ? LETRA : cual);
				}

				@Override
				public EffectGlyph effect() {
					return suya.effect();
				}
			});
		}
		return letra;
	}

	/** La misma, para los buscadores y el nombre del yunque. */
	public static void letra(EditBox caja) {
		((EditBoxAccessor) caja).calvoscraft$letra(letra(Minecraft.getInstance().font));
	}

	/** El ancho de la caja, que depende de los ajustes de cada jugador. */
	private static int ancho() {
		var juego = Minecraft.getInstance();
		double escala = juego.options.chatScale().get();
		return Math.min(ChatComponent.getWidth(juego.options.chatWidth().get()) + (int) Math.ceil(12 * escala), juego.getWindow().getGuiScaledWidth() - 2 * MARGEN);
	}

	public static void colocar(EditBox caja) {
		caja.setX(COLUMNA);
		caja.setY(caja.getY() + 1);
		caja.setWidth(MARGEN + ancho() - COLUMNA - DENTRO - 20);
	}

	/** El fondo de la caja donde se escribe. Vacía, dice qué se puede hacer; casi llena, cuántos caracteres quedan. */
	public static void escribir(GuiGraphicsExtractor g, EditBox caja) {
		Font f = letra(Minecraft.getInstance().fontFilterFishy);
		int ancho = ancho(), y = caja.getY(), quedan = MAXIMO - caja.getValue().length();
		g.blitSprite(RenderPipelines.GUI_TEXTURED, ESCRIBIR, MARGEN, y - 3, ancho, ALTO, 0xFFFFFFFF);
		LocalPlayer yo = Minecraft.getInstance().player;
		if (yo != null) {
			// Medio píxel hacia arriba: así queda en el centro de la caja.
			g.pose().pushMatrix();
			g.pose().translate(CARA, y - 0.5F);
			PlayerFaceExtractor.extractRenderState(g, yo.getSkin().body().texturePath(), 0, 0, 8, yo.isModelPartShown(PlayerModelPart.HAT), false, 0xFFFFFFFF);
			g.pose().popMatrix();
		}
		if (quedan == MAXIMO) {
			g.text(f, "Escribe un mensaje o / para ver los comandos", COLUMNA + 8, y, 0xFF7F8FB5, false);
		} else if (quedan <= AVISA) {
			String texto = String.valueOf(quedan);
			g.text(f, texto, MARGEN + ancho - DENTRO + 2 - f.width(texto), y, quedan == 0 ? 0xFFF77575 : GRIS, false);
		}
	}
}
