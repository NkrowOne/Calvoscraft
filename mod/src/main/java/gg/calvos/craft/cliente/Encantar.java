package gg.calvos.craft.cliente;

import static gg.calvos.craft.cliente.Recipiente.BIEN;
import static gg.calvos.craft.cliente.Recipiente.BLANCO;
import static gg.calvos.craft.cliente.Recipiente.FALTA;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.ARGB;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;

/** Los tres encantamientos que ofrece la mesa. En lugar de runas que no se entienden, cada uno dice qué se consigue seguro, qué nivel pide y lo que cuesta: lo mismo que Minecraft enseña al pasar el ratón. */
public final class Encantar {
	/** Dónde empieza cada renglón, lo que mide y lo que baja hasta el siguiente: los de Minecraft, para que se pulse donde se ve. */
	private static final int X = 60, Y = 14, ANCHO = 108, ALTO = 18, PASO = 19;

	private static final ItemStack AZUL = new ItemStack(Items.LAPIS_LAZULI);

	private Encantar() {
	}

	/** @param x dónde empieza la ventana, e y, también */
	public static void pintar(GuiGraphicsExtractor g, EnchantmentMenu m, int x, int y, int raton, int altura) {
		LocalPlayer j = Minecraft.getInstance().player;
		Tinte t = Tinte.MORADO;
		Pintor p = Pintor.enPuntos(g);
		Slot objeto = m.getSlot(0);
		if (!objeto.hasItem()) {
			p.imagenDe("sprites/contenedor/slot/sword", 2 * (x + objeto.x), 2 * (y + objeto.y), 32, BLANCO);
		}
		for (int i = 0; i < 3; i++) {
			float a = 2 * (x + X), b = 2 * (y + Y + PASO * i), w = 2 * ANCHO + 1, h = 2 * ALTO;
			int nivel = m.costs[i], piezas = i + 1, grado = Math.max(1, m.levelClue[i]);
			if (nivel == 0) {
				continue;
			}
			boolean gratis = j.hasInfiniteMaterials(), llega = gratis || j.experienceLevel >= nivel, lapis = gratis || m.getGoldCount() >= piezas, vale = llega && lapis;
			boolean encima = raton >= x + X && raton < x + X + ANCHO && altura >= y + Y + PASO * i && altura < y + Y + PASO * (i + 1);
			if (vale) {
				p.caja(a, b + 2, w, h, 6.4F, 0x46000000);
				p.caja(a, b, w, h, 6.4F, encima ? ARGB.srgbLerp(.16F, t.boton, 0xFFFFFFFF) : t.boton, encima ? ARGB.srgbLerp(.10F, t.boton2, 0xFFFFFFFF) : t.boton2, false);
				p.borde(a, b, w, h, 6.4F, encima ? 2 : 1, encima ? 0xFFFFFFFF : t.filo);
				if (encima) {
					g.requestCursor(CursorTypes.POINTING_HAND);
				}
			} else {
				p.caja(a, b, w, h, 6.4F, ARGB.srgbLerp(.5F, t.pie2, t.pie));
				p.borde(a, b, w, h, 6.4F, 1, ARGB.color(90, t.contorno));
			}
			String que = j.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(m.enchantClue[i]).map(e -> Enchantment.getFullname(e, grado).getString() + "…").orElse("Encantamiento");
			p.texto("gruesa_13", p.recortar("gruesa_13", que, w - 16), a + 8, b + 15.5F, vale ? BLANCO : t.rotulo);
			// Debajo, los niveles que pide y los que gasta, y a la derecha, el lapislázuli.
			int faltan = nivel - j.experienceLevel;
			String pide = "Pide " + (nivel == 1 ? "1 nivel" : nivel + " niveles") + (llega ? " y gasta " + piezas : faltan == 1 ? ": te falta 1" : ": te faltan " + faltan), azul = String.valueOf(piezas);
			p.texto("gruesa_13", pide, a + 8, b + 30, llega ? BIEN : FALTA);
			float fin = a + w - 9 - p.mide("gruesa_13", azul);
			p.texto("gruesa_13", azul, fin, b + 30, lapis ? BLANCO : FALTA);
			p.objeto(AZUL, fin - 11, b + 25.5F, 18);
		}
		p.fin();
	}
}
