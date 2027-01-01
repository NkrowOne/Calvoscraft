package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Sociales;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.screens.social.PlayerEntry;
import net.minecraft.client.gui.screens.social.SocialInteractionsPlayerList;
import org.spongepowered.asm.mixin.Mixin;

/** Las filas ocupan el ancho de la ventana, y la barra va dentro. */
@Mixin(SocialInteractionsPlayerList.class)
abstract class SocialInteractionsPlayerListMixin extends ContainerObjectSelectionList<PlayerEntry> {
	private SocialInteractionsPlayerListMixin(Minecraft mc, int ancho, int alto, int y, int fila) {
		super(mc, ancho, alto, y, fila);
	}

	@Override
	public int getRowWidth() {
		return Sociales.hay() ? Sociales.fila(this.width, this.maxScrollAmount() > 0) : super.getRowWidth();
	}

	@Override
	public int getRowLeft() {
		return Sociales.hay() ? this.getX() : super.getRowLeft();
	}

	@Override
	protected int scrollBarX() {
		return Sociales.hay() ? Sociales.sitioDeLaBarra(this.getRight()) : super.scrollBarX();
	}

	@Override
	protected void extractScrollbar(GuiGraphicsExtractor g, int raton, int altura) {
		if (!Sociales.hay()) {
			super.extractScrollbar(g, raton, altura);
		} else if (this.maxScrollAmount() > 0) {
			Sociales.barra(g, this.getRight(), (float) (this.scrollAmount() / this.maxScrollAmount()), this.scrollerHeight() / (float) this.getHeight());
		}
	}
}
