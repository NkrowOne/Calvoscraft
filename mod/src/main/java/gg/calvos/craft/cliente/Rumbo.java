package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import xaero.common.HudMod;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.hud.minimap.config.util.MinimapConfigClientUtils;
import xaero.hud.minimap.module.MinimapSession;

/**
 * Mientras el mapa guía al jugador, una franja pegada al minimapa dice hacia dónde ir y cuánto falta. Va con él: sigue su tamaño, su sitio y su
 * forma, y los datos que Xaero escribe debajo se apartan. Con el minimapa oculto, la franja sale sola en ese mismo sitio.
 */
public final class Rumbo {
	private static final float ALTO = 42, MINIMO = 128, AIRE = 6;
	/** Lo que monta sobre el marco, para que las dos líneas negras sean una. */
	private static final float PEGADA = 1.5F;
	/** Lo que hay entre el borde de lo que ocupa el minimapa y su marco, en sus unidades. */
	private static final int HASTA_EL_MARCO = 5;
	private static long conMinimapa;

	private Rumbo() {
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "rumbo"), Rumbo::solo);
	}

	private static Waypoint destino() {
		return MapaPropio.disponible() ? Puntos.todos().stream().filter(Puntos::esDestino).findFirst().orElse(null) : null;
	}

	/**
	 * Antes de los datos que van junto al minimapa.
	 *
	 * @param x dónde empieza el minimapa, en unidades suyas, igual que las demás medidas
	 * @param escala cuántas de esas unidades hay en un punto de la interfaz
	 * @return cuánto deben apartarse los datos: hacia abajo o, si van encima del minimapa, hacia arriba
	 */
	public static int junto(GuiGraphicsExtractor g, int x, int y, int lado, int altoPantalla, float escala) {
		conMinimapa = Util.getMillis();
		Waypoint w = destino();
		if (w == null) {
			return 0;
		}
		boolean debajo = y + lado / 2 < (int) (altoPantalla * escala) / 2;
		boolean redondo = HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getEffective(MinimapProfiledConfigOptions.SHAPE) == 1;
		g.pose().pushMatrix();
		g.pose().scale(escala);
		Pintor p = new Pintor(g);
		float u = p.unidad() * escala, izq = (x + HASTA_EL_MARCO) / u, ancho = (lado - 2 * HASTA_EL_MARCO) / u;
		float borde = debajo ? (y + lado - HASTA_EL_MARCO) / u - PEGADA : (y + HASTA_EL_MARCO) / u - ALTO + PEGADA;
		franja(p, w, izq, borde, ancho, redondo);
		p.fin();
		g.pose().popMatrix();
		int aparta = Math.max(0, Mth.ceil(ALTO * u) - HASTA_EL_MARCO + 3);
		return debajo ? aparta : -aparta;
	}

	/** El minimapa se puede quitar con una tecla: la guía no debe perderse. */
	private static void solo(GuiGraphicsExtractor g, DeltaTracker reloj) {
		Minecraft mc = Minecraft.getInstance();
		if (Util.getMillis() - conMinimapa < 250 || mc.player == null || mc.gui.screen() != null || mc.debugEntries.isOverlayVisible()) {
			return;
		}
		Waypoint w = destino();
		MinimapSession s = w == null ? null : BuiltInHudModules.MINIMAP.getCurrentSession();
		if (s == null) {
			return;
		}
		double escala = mc.getWindow().getGuiScale();
		Pintor p = new Pintor(g);
		float u = p.unidad(), lado = s.getWidth(escala) / u, x = s.getEffectiveX(g.guiWidth(), escala) / u, y = s.getEffectiveY(g.guiHeight(), escala) / u;
		franja(p, w, x + AIRE, y + lado / 2 < p.alto / 2F ? y + AIRE : y + lado - ALTO - AIRE, lado - 2 * AIRE, true);
		p.fin();
	}

	/** @param suelta con las esquinas redondeadas, porque no prolonga un marco cuadrado */
	private static void franja(Pintor p, Waypoint w, float x, float y, float ancho, boolean suelta) {
		var j = Minecraft.getInstance().player;
		String nombre = w.getLocalizedName(), falta = Puntos.distancia(w.getX(), w.getZ());
		if (suelta) { // Bajo un minimapa redondo no hace falta que llegue de lado a lado.
			float justo = Math.max(MINIMO, 34 + Math.max(p.mide("gruesa_13", nombre), p.mide("fina_12", falta)) + 12), cabe = Math.max(MINIMO, ancho);
			x += (ancho - Math.min(justo, cabe)) / 2;
			ancho = Math.min(justo, cabe);
		} else if (ancho < MINIMO) {
			x += (ancho - MINIMO) / 2;
			ancho = MINIMO;
		}
		x = Math.clamp(x, 0, Math.max(0, p.ancho - ancho));
		y = Math.clamp(y, 0, p.alto - ALTO);
		if (suelta) {
			Etiqueta.caja(p, x, y, ancho, ALTO);
		} else {
			p.caja(x, y, ancho, ALTO, 0, 0xFF000000);
			p.caja(x + 1.5F, y + 1.5F, ancho - 3, ALTO - 3, 0, 0xFF7B7B7B);
			p.caja(x + 4, y + 4, ancho - 8, ALTO - 8, 0, 0xFF101A35);
		}
		// Con el norte fijo arriba, la flecha apunta como en el minimapa; si gira con el jugador, hacia donde hay que mirar.
		double dx = w.getX() + 0.5 - j.getX(), dz = w.getZ() + 0.5 - j.getZ();
		boolean fijo = MinimapConfigClientUtils.getEffectiveNorthLocked(MinimapConfigClientUtils.getEffectiveMinimapSize(), HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getEffective(MinimapProfiledConfigOptions.SHAPE));
		float giro = (float) Math.toDegrees(Mth.atan2(-dx, dz)) - (fijo ? 180 : j.getYRot());
		p.flecha(x + 19, y + ALTO / 2, 15, giro, VentanaPropia.ORO);
		p.texto("gruesa_13", p.recortar("gruesa_13", nombre, Math.round(ancho - 34 - 9)), x + 34, y + 19, VentanaPropia.BLANCO);
		p.texto("fina_12", falta, x + 34, y + 32.5F, VentanaPropia.SUAVE);
	}
}
