package gg.calvos.craft.cliente;

import gg.calvos.craft.ciudad.Plano;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.theme.IThemeHelper;

/**
 * La etiqueta de Jade, con lo que se mira, arriba en el centro: su dibujo y lo que no debe decir. Solo se carga si está Jade.
 * No nombra a los vecinos, que serían «Maniquí» con una fila de corazones y ya llevan su nombre encima, ni las luces fantasmales, «Vacío estructural».
 */
public final class PanelJade implements IWailaPlugin {
	private static final Identifier DE_SERIE = Identifier.fromNamespaceAndPath("jade", "dark");
	/** Lo que se separa del borde de la pantalla, en puntos de la interfaz. */
	private static final float AIRE = 6;

	@Override
	public void registerClient(IWailaClientRegistration jade) {
		jade.addRayTraceCallback((donde, que, original) ->
			que instanceof EntityAccessor e && e.getEntity() instanceof Mannequin
				|| que instanceof BlockAccessor b && (b.getBlock() == Blocks.STRUCTURE_VOID && !b.isServersideContent() || calle(b) && !jade.isShowDetailsPressed()) ? null : que);
		// Junto al minimapa puede haber una tarjeta: el panel sale debajo si no caben los dos.
		jade.addBeforeRenderCallback((panel, donde, g, que) -> {
			float abajo = JuntoAlMapa.debajo(donde.rect.getX());
			if (propia()) {
				abajo = Math.max(abajo, AIRE);
			}
			if (abajo > donde.rect.getY()) {
				donde.rect.setY(abajo);
			}
			return false;
		});
	}

	/** El suelo y las paredes de las calles de la ciudad, donde no se construye: el nombre de cada adoquín no sirve de nada. Agachado, sí sale. */
	private static boolean calle(BlockAccessor b) {
		var p = b.getPosition();
		return CajaDelChat.enCalvosCraft() && b.getLevel().dimension() == Level.OVERWORLD && !b.getPlayer().isCreative() && Plano.zona(p.getX(), p.getZ()) == 0;
	}

	/** Si lleva nuestro dibujo: quien haya elegido otro tema en Jade conserva el suyo. */
	public static boolean propia() {
		return Piel.sirve() && DE_SERIE.equals(IThemeHelper.get().theme().tooltipStyle.sprite);
	}

	/** El fondo. @param opaco lo que dicen sus ajustes, que son .7 de serie, y menos mientras aparece o se va */
	public static boolean panel(GuiGraphicsExtractor g, Identifier tema, float x, float y, float w, float h, float opaco) {
		if (!DE_SERIE.equals(tema) || !Piel.sirve()) {
			return false;
		}
		float a = 2 * x - 5, b = 2 * y - 3, ancho = 2 * w + 10, alto = 2 * h + 6, k = Math.min(1, opaco * 1.25F);
		VentanaPropia.tintar(Tinte.AZUL);
		Pintor p = Pintor.enPuntos(g);
		p.caja(a, b + 2, ancho, alto, 9, JuntoAlMapa.con(k, 0x50000000));
		p.caja(a, b, ancho, alto, 9, JuntoAlMapa.con(k, ARGB.color(0xF0, VentanaPropia.PANEL)), JuntoAlMapa.con(k, ARGB.color(0xF0, VentanaPropia.PANEL2)), false);
		p.borde(a, b, ancho, alto, 9, 1, JuntoAlMapa.con(k, ARGB.color(0xB0, VentanaPropia.FILO)));
		p.fin();
		return true;
	}
}
