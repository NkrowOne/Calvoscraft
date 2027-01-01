package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * En los menús que son un cofre tapado con un dibujo, el recuadro blanco del hueco no pinta nada: se ilumina el botón entero y se hunde al pulsarlo.
 * Los huecos con un objeto a la vista, que sí se elige, conservan el recuadro de Minecraft.
 */
public final class BotonesDibujados {
	private static final long PULSACION = 90;

	private static final class Boton {
		float x, y, w, h, sobre, hundido;
	}

	private static final Map<String, Boton> BOTONES = new HashMap<>();
	private static int menu = -1;
	private static long antes, pulsado;

	private BotonesDibujados() {
	}

	/** Si ese hueco no debe llevar el recuadro de Minecraft. */
	public static boolean sinRecuadro(AbstractContainerScreen<?> pantalla, Slot hueco) {
		return hueco != null && MenusPropios.es(pantalla) && (!hueco.hasItem() && !MenusPropios.almacen(pantalla) || cual(hueco) != null || dibujo(hueco.getItem()));
	}

	/** Un objeto que solo forma parte del dibujo del menú: nada, un rótulo o un día del regalo de Ivy. */
	private static boolean dibujo(ItemStack i) {
		Component nombre = i.get(DataComponents.ITEM_NAME);
		if (nombre != null && Marca.leer(nombre).containsKey("rotulo")) {
			return true;
		}
		Identifier m = i.get(DataComponents.ITEM_MODEL);
		return m != null && m.getNamespace().equals(CalvosCraft.ID) && (m.getPath().equals("nada") || m.getPath().startsWith("dia_"));
	}

	/** Si es un botón dibujado. */
	public static boolean es(Slot s) {
		return cual(s) != null;
	}

	/** Un botón sin descripción cuyo nombre ya se lee en el dibujo. Los de una sola casilla llevan un símbolo, así que su nombre sí hace falta. */
	static boolean evidente(Slot s) {
		String b = cual(s);
		if (b == null || !s.getItem().getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().isEmpty()) {
			return false;
		}
		String[] q = b.split("/");
		return q.length == 5 && Integer.parseInt(q[3]) > 240;
	}

	/** El botón al que pertenece ese hueco, o null. Lo escribe el servidor en Botonera.marcar. */
	private static String cual(Slot s) {
		Component nombre = s.getItem().get(DataComponents.ITEM_NAME);
		return nombre == null ? null : Marca.leer(nombre).get("boton");
	}

	/** El botón dibujado en ese punto cuando no cae en ningún hueco o cae en uno vacío: entre las filas del inventario y la de la mano hay una franja sin ellos, y dos botones iguales se reparten la casilla del centro. */
	public static Slot entreHuecos(AbstractContainerScreen<?> pantalla, double x, double y) {
		if (!MenusPropios.es(pantalla)) {
			return null;
		}
		for (Slot s : pantalla.getMenu().slots) {
			String b = cual(s);
			String[] q = b == null ? null : b.split("/");
			if (q != null && q.length == 5 && s.isActive()) {
				double dx = x * 10 - Integer.parseInt(q[1]), dy = y * 10 - Integer.parseInt(q[2]);
				if (dx >= 0 && dy >= 0 && dx < Integer.parseInt(q[3]) && dy < Integer.parseInt(q[4])) {
					return s;
				}
			}
		}
		return null;
	}

	/** Con el origen en la esquina del cofre. */
	public static void pintar(AbstractContainerScreen<?> pantalla, Slot hueco, GuiGraphicsExtractor g) {
		if (!MenusPropios.es(pantalla)) {
			return;
		}
		long ahora = System.currentTimeMillis();
		if (menu != pantalla.getMenu().containerId || ahora - antes > 500) {
			BOTONES.clear();
			menu = pantalla.getMenu().containerId;
		}
		float paso = Math.min(ahora - antes, 100);
		antes = ahora;
		boolean apretado = Minecraft.getInstance().mouseHandler.isLeftPressed();
		String encima = hueco == null ? null : cual(hueco);
		if (encima != null) {
			Boton b = BOTONES.computeIfAbsent(encima, x -> new Boton());
			String[] q = encima.split("/");
			if (q.length == 5) {
				b.x = Integer.parseInt(q[1]) / 10F;
				b.y = Integer.parseInt(q[2]) / 10F;
				b.w = Integer.parseInt(q[3]) / 10F;
				b.h = Integer.parseInt(q[4]) / 10F;
			} else {
				b.x = hueco.x - 1;
				b.y = hueco.y - 1;
				b.w = b.h = 18;
			}
		}
		if (apretado) {
			pulsado = ahora;
		}
		boolean hundir = ahora - pulsado < PULSACION;
		Pintor p = new Pintor(g);
		for (var e : BOTONES.entrySet()) {
			Boton b = e.getValue();
			boolean este = e.getKey().equals(encima);
			b.sobre = hacia(b.sobre, este ? 1 : 0, paso / 110);
			b.hundido = hacia(b.hundido, este && hundir ? 1 : 0, paso / (este && hundir ? 45 : 160));
			if (b.sobre > 0) {
				dibujar(p, b);
			}
		}
		BOTONES.values().removeIf(b -> b.sobre == 0);
		p.fin();
	}

	private static float hacia(float v, float meta, float paso) {
		return v < meta ? Math.min(meta, v + paso) : Math.max(meta, v - paso);
	}

	private static void dibujar(Pintor p, Boton b) {
		float u = p.unidad(), dentro = 1.5F * b.hundido, radio = Math.min(b.h / 2, 6) / u;
		float x = b.x / u + dentro, y = b.y / u + dentro, w = b.w / u - 2 * dentro, h = b.h / u - 2 * dentro;
		p.alfa = b.sobre;
		p.caja(x, y, w, h, radio, ARGB.srgbLerp(b.hundido, 0x1CFFFFFF, 0x55060A18));
		p.borde(x, y, w, h, radio, 1.5F, ARGB.srgbLerp(b.hundido, 0x99FFFFFF, 0xE6FFFFFF));
		p.alfa = 1;
	}
}
