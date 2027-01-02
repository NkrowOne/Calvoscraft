package gg.calvos.craft.cliente;

/** Un objeto de una ventana que no se dibuja con todo su color, como el que se ha agotado ({@link Pintor#objeto}). Lo apunta mixin/GuiItemRenderStateMixin.java y lo pinta mixin/GuiRendererMixin.java. */
public interface ObjetoTenido {
	/** El color por el que se multiplican los suyos, con las transparencias ya aplicadas: así dibuja el juego los objetos. */
	int calvoscraft$tinte();

	/** El de los que se están dibujando ahora. */
	final class Ahora {
		public static int tinte = -1;

		private Ahora() {
		}
	}
}
