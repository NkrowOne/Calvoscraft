package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import xaero.common.minimap.waypoints.Waypoint;

/** Mientras el mapa guía al jugador, una flecha sobre la barra de objetos dice hacia dónde ir y cuánto falta. */
final class Rumbo {
	private static final float ALTO = 28;

	private Rumbo() {
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "rumbo"), Rumbo::dibujar);
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gui.screen() != null || !UltimaMuerte.enElServidor()) {
			return;
		}
		Waypoint w = Puntos.todos().stream().filter(Puntos::esDestino).findFirst().orElse(null);
		if (w == null) {
			return;
		}
		double dx = w.getX() + 0.5 - mc.player.getX(), dz = w.getZ() + 0.5 - mc.player.getZ();
		float giro = (float) Math.toDegrees(Mth.atan2(-dx, dz)) - mc.player.getViewYRot(reloj.getGameTimeDeltaPartialTick(true));
		Pintor p = new Pintor(g);
		String nombre = p.recortar("gruesa_13", w.getLocalizedName(), 180), falta = Puntos.distancia(w.getX(), w.getZ());
		float a = p.mide("gruesa_13", nombre), b = p.mide("fina_12", falta), ancho = 34 + a + 8 + b + 12;
		float x = (p.ancho - ancho) / 2, y = p.alto * (1 - 78F / g.guiHeight()) - ALTO;
		Etiqueta.caja(p, x, y, ancho, ALTO);
		p.flecha(x + 18, y + ALTO / 2, 15, giro, VentanaPropia.ORO);
		p.texto("gruesa_13", nombre, x + 34, y + 18.5F, VentanaPropia.BLANCO);
		p.texto("fina_12", falta, x + 42 + a, y + 18, VentanaPropia.SUAVE);
		p.fin();
	}
}
