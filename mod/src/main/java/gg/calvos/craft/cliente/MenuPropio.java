package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;

/**
 * Los menús con objetos que aquí tienen su propia ventana en lugar de un cofre (juego/VentanaDeMenu.java), y lo que comparten: los objetos de verdad, sus casillas, los botones y los clics.
 * Al servidor solo se le dice qué cosa se ha pulsado y cuál de sus botones. Mientras contesta se sigue viendo lo mismo.
 */
abstract class MenuPropio extends VitrinaPropia {
	/** Los botones que no manda el servidor: lo que hacen. */
	private final Map<Boton, Runnable> nuestros = new IdentityHashMap<>();
	private final Map<Boton, ItemStack> objetos = new IdentityHashMap<>();
	/** El que está bajo el ratón: su descripción sale encima de todo. */
	private ItemStack apuntado = ItemStack.EMPTY;

	MenuPropio(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
	}

	static MenuPropio de(VentanaPropia v, Map<String, String> marcas) {
		return switch (marcas.get("menu")) {
			case "tumba" -> new TumbaPropia(v, marcas);
			case "tienda" -> new TiendaPropia(v, marcas);
			default -> null;
		};
	}

	@Override
	final float[] pintar(Pintor p, Boton salida) {
		this.apuntado = ItemStack.EMPTY;
		this.ventana.botones().forEach(b -> b.visible = false);
		float[] sitio = this.dibujar(p, salida);
		if (!this.apuntado.isEmpty()) {
			Minecraft mc = Minecraft.getInstance();
			this.ventana.lienzo.setTooltipForNextFrame(mc.font, Screen.getTooltipFromItem(mc, this.apuntado), this.apuntado.getTooltipImage(), Math.round(this.ventana.ratonX * p.unidad()), Math.round(this.ventana.ratonY * p.unidad()));
		}
		return sitio;
	}

	/** Solo se pulsa lo que se dibuje. @return dónde queda el panel */
	abstract float[] dibujar(Pintor p, Boton salida);

	// ---- Lo que se pulsa ----

	/** Un botón que no viene del servidor. */
	final Boton nuevo(String dice, Runnable hacer) {
		Boton b = this.ventana.boton(new ActionButton(new CommonButtonData(Component.literal(dice), 100), Optional.empty()));
		this.nuestros.put(b, hacer);
		List<Boton> l = new ArrayList<>(this.ventana.botones());
		l.add(b);
		this.ventana.cambiar(l);
		return b;
	}

	@Override
	boolean pulsar(Boton b) {
		Runnable hacer = this.nuestros.get(b);
		if (hacer != null) {
			hacer.run();
			return true;
		}
		return b.marcas.containsKey("pieza") && this.alPulsar(b);
	}

	/** Un clic en una cosa de las que manda el servidor. */
	boolean alPulsar(Boton b) {
		return true;
	}

	/** Se lo dice al servidor. @param cosa la suya, o el nombre del botón si no es de ninguna. @param cual qué botón de los de esa cosa */
	final void tocar(String cosa, int cual) {
		ClickEvent e = this.ventana.botones().stream().filter(b -> b.marcas.containsKey("tocar")).findFirst().flatMap(Boton::manda).orElse(null);
		if (e instanceof ClickEvent.Custom c && c.payload().orElse(null) instanceof CompoundTag de) {
			CompoundTag t = de.copy();
			t.putString("cosa", cosa);
			t.putInt("cual", cual);
			if (this.elegida != null) {
				t.putString("mira", this.elegida.marcas.get("pieza"));
			}
			this.ventana.runAction(Optional.of(new ClickEvent.Custom(c.id(), Optional.of(t))), DialogAction.CLOSE);
		}
	}

	// ---- Los objetos ----

	/** El de verdad: viaja en la descripción del botón. */
	final ItemStack objeto(Boton b) {
		return this.objetos.computeIfAbsent(b, q -> q.getMessage().getStyle().getHoverEvent() instanceof HoverEvent.ShowItem s ? s.item().create() : ItemStack.EMPTY);
	}

	/** La casilla de un objeto que se puede pulsar o, al menos, leer. @param vivo si se ilumina al pasar por encima */
	final void casilla(Pintor p, Boton b, ItemStack i, float x, float y, float lado, boolean vivo) {
		b.visible = true;
		this.ventana.colocar(b, x, y, lado, lado);
		hueco(p, x, y, lado, b.sobre, vivo);
		float baja = vivo ? 1.5F * b.hundido : 0;
		objeto(p, i, x, y + baja, lado);
		if (b.isMouseOver(this.ventana.ratonX * p.unidad(), this.ventana.ratonY * p.unidad())) {
			this.apuntado = i;
		}
	}

	/** El hueco de un objeto. @param sobre lo iluminado que está, de 0 a 1 */
	static void hueco(Pintor p, float x, float y, float lado, float sobre, boolean vivo) {
		float luz = vivo ? sobre : .35F * sobre;
		p.caja(x, y, lado, lado, 7, ARGB.srgbLerp(.45F, VentanaPropia.HUNDIDA, 0xFF000000), ARGB.srgbLerp(.35F + .5F * luz, VentanaPropia.HUNDIDA, VentanaPropia.CARTA2), false);
		p.borde(x, y, lado, lado, 7, 1, ARGB.srgbLerp(luz, ARGB.srgbLerp(.30F, VentanaPropia.LINEA, VentanaPropia.HUNDIDA), 0xFFFFFFFF));
	}

	/** Un objeto en su casilla: cuántos hay y, si se gasta, lo que le queda. */
	static void objeto(Pintor p, ItemStack i, float x, float y, float lado) {
		if (i.isEmpty()) {
			return;
		}
		p.objeto(i, x + lado / 2, y + lado / 2, Math.round(lado * .74F));
		if (i.isBarVisible()) {
			float w = lado - 14;
			p.caja(x + 7, y + lado - 8, w, 3, 1.5F, 0xE0060A1C);
			p.caja(x + 7, y + lado - 8, Math.max(2, w * i.getBarWidth() / 13F), 3, 1.5F, ARGB.opaque(i.getBarColor()));
		}
		if (i.getCount() > 1) {
			String letra = lado >= 36 ? "gruesa_13" : "gruesa_10", n = String.valueOf(i.getCount());
			p.contorno(letra, n, x + lado - 5 - p.mide(letra, n) / 2F, y + lado - 5, 1.3F, 0xFFFFFFFF);
		}
	}

	final boolean hay(String marca) {
		return this.marcas.containsKey(marca);
	}

	final int cuanto(String marca) {
		return Integer.parseInt(this.marcas.getOrDefault(marca, "0"));
	}
}
