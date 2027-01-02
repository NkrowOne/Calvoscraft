package gg.calvos.craft.cliente;

import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/** La flecha de «Volver» en las ventanas de un mod que no dicen cómo regresar: las del chat de voz. */
public final class FlechaVolver extends AbstractButton {
	/** La ventana de un mod que recuerda de dónde se vino. */
	public interface ConVuelta {
		Screen calvoscraft$desde();
	}

	private static final int LADO = 11;
	/** Las que preguntan algo para entrar en un grupo: con el grupo ya abierto no se vuelve a ellas. */
	private static final List<String> PREGUNTAN = List.of("JoinGroupScreen", "CreateGroupScreen", "EnterPasswordScreen");

	private final IntSupplier izquierda, arriba;
	private final Screen desde;

	/** @param izquierda la esquina de la ventana, que algunas recolocan después de poner sus botones */
	public FlechaVolver(IntSupplier izquierda, IntSupplier arriba, Screen desde) {
		super(0, 0, LADO, LADO, Component.literal("Volver"));
		this.izquierda = izquierda;
		this.arriba = arriba;
		this.desde = desde;
	}

	@Override
	public int getX() {
		return this.izquierda == null ? 0 : this.izquierda.getAsInt() + 4;
	}

	@Override
	public int getY() {
		return this.arriba == null ? 0 : this.arriba.getAsInt() + 3;
	}

	/** La pantalla a la que regresa una ventana recién creada, o null si se abrió desde el juego. */
	public static Screen desde(Screen nueva) {
		Minecraft mc = Minecraft.getInstance();
		Screen s = mc.level == null ? null : mc.gui.screen();
		while (s instanceof ConVuelta v && nueva.getClass().getSimpleName().equals("GroupScreen") && PREGUNTAN.contains(s.getClass().getSimpleName())) {
			s = v.calvoscraft$desde();
		}
		return s instanceof ConVuelta || s != null && s.getClass().getPackage() == FlechaVolver.class.getPackage() ? s : null;
	}

	@Override
	public void onPress(InputWithModifiers i) {
		Minecraft.getInstance().gui.setScreen(this.desde);
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int raton, int altura, float a) {
		float x = 2 * this.getX(), y = 2 * this.getY(), lado = 2 * LADO;
		boolean encima = this.isHoveredOrFocused();
		Pintor p = Pintor.enPuntos(g);
		p.caja(x, y, lado, lado, 7, encima ? 0xB0081024 : 0x70081024);
		p.borde(x, y, lado, lado, 7, 1, ARGB.color(encima ? 0x90 : 0x30, 0xFFFFFF));
		p.icono("flecha", x + lado / 2, y + lado / 2, 12, 0xFFFFFFFF);
		p.fin();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput o) {
		this.defaultButtonNarrationText(o);
	}
}
