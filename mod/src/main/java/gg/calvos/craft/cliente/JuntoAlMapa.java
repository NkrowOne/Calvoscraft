package gg.calvos.craft.cliente;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;
import xaero.hud.minimap.BuiltInHudModules;

/**
 * La tarjeta pequeña que sale a la derecha del minimapa, con su mismo borde superior: el recordatorio de entrada (TarjetaMenu) y la base atacada (TarjetaBase), que va primero.
 * Mide siempre lo mismo, diga lo que diga.
 */
final class JuntoAlMapa {
	static final float ANCHO = 240, RADIO = 12;
	private static final float JUNTO = 8;
	private static final boolean MINIMAPA = FabricLoader.getInstance().isModLoaded("xaerominimap");

	private JuntoAlMapa() {
	}

	/** El panel, con su sombra y su filo. */
	static void panel(Pintor p, float x, float y, float h, int arriba, int abajo, int filo, float grosor) {
		p.caja(x - 1, y + 2, ANCHO + 2, h + 1, RADIO, 0x50000000);
		p.caja(x, y, ANCHO, h, RADIO, arriba, abajo, false);
		p.caja(x + RADIO, y + 1, ANCHO - 2 * RADIO, 1, 0, 0x22FFFFFF);
		p.borde(x, y, ANCHO, h, RADIO, grosor, filo);
	}

	/** Lo que queda de algo, en una raya fina. @param lleno de 0 a 1 */
	static void raya(Pintor p, float x, float y, float w, float lleno, int color) {
		p.caja(x, y, w, 2.5F, 1.25F, 0x38FFFFFF);
		if (w * lleno > 1) {
			p.caja(x, y, Math.max(2.5F, w * lleno), 2.5F, 1.25F, color);
		}
	}

	/** Dónde empieza: a la derecha del minimapa si está en esta esquina; si no, en la propia esquina. Más abajo, si se cruza con las barras de jefe. */
	static float[] sitio(Pintor p) {
		float x = Tarjetas.MARGEN, y = Tarjetas.MARGEN;
		if (MINIMAPA) {
			float[] m = Mapa.caja();
			if (m != null && m[0] / p.unidad() < p.ancho / 4F && m[1] / p.unidad() < p.alto / 4F) {
				x = m[2] / p.unidad() + JUNTO;
				y = m[1] / p.unidad();
			}
		}
		// Con un minimapa muy grande, sin meterse debajo de las tarjetas de la otra esquina.
		x = Math.max(0, Math.min(x, p.ancho - ANCHO - Tarjetas.MARGEN - (Tarjetas.vacia() ? 0 : Tarjetas.ANCHO + Tarjetas.HUECO)));
		float barras = Rotulos.debajoDeBarras(p.ancho / 2F - x - ANCHO);
		return new float[] {x, barras == 0 ? y : Math.max(y, barras + Tarjetas.HUECO)};
	}

	static float suave(float k) {
		k = Math.clamp(k, 0, 1);
		return 1 - (1 - k) * (1 - k);
	}

	/** Ese color, con parte de su opacidad. */
	static int con(float k, int color) {
		return ARGB.color(Math.round(ARGB.alpha(color) * Math.clamp(k, 0, 1)), color);
	}

	/** Aparte, para que sin Xaero no se cargue. */
	private static final class Mapa {
		/** Lo que queda libre alrededor del marco, en los píxeles del dibujo de Xaero: lo que deja él y lo que el nuestro tiene de menos (herramientas/generar_marcador.py). */
		private static final float AIRE = 7;

		/** Izquierda, arriba y derecha del marco del minimapa, en puntos de la interfaz, o null si no se ve. */
		static float[] caja() {
			var sesion = BuiltInHudModules.MINIMAP.getCurrentSession();
			if (sesion == null || !sesion.isActive()) {
				return null;
			}
			var v = Minecraft.getInstance().getWindow();
			double escala = v.getGuiScale();
			int x = sesion.getEffectiveX(v.getGuiScaledWidth(), escala), y = sesion.getEffectiveY(v.getGuiScaledHeight(), escala), w = sesion.getWidth(escala);
			float aire = AIRE * w / sesion.getConfiguredWidth();
			return new float[] {x + aire, y + aire, x + w - aire};
		}
	}
}
