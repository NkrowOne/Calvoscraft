package gg.calvos.craft.cliente;

import gg.calvos.craft.Marca;
import gg.calvos.craft.juego.Espalda;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * En la Sastrería, cada jugador se ve a sí mismo, con su skin, llevando lo que está mirando. Ocupa el sitio del maniquí, que es lo que manda el servidor
 * (juego/MenuEscaparate.java) y lo que se ve sin el modpack.
 */
public final class Probador {
	/** El hueco iluminado y dónde pisa, en píxeles del cofre: ESCENA y SUELO, en herramientas/generar_escaparate.py. */
	private static final int X = 6, Y = 37, ANCHO = 88, ALTO = 98;
	private static final float PISA = 123.5F;
	/** Lo que mide un bloque, en píxeles, y desde cuántos grados por encima se mira. */
	private static final float BLOQUE = 41, CABECEO = 12;
	/** Lo que tarda en dar la vuelta, en milisegundos. */
	private static final float VUELTA = 11_000;

	private static String modelo = "";
	private static long desde, antes;

	private Probador() {
	}

	/** @return si ese objeto es el maniquí y ya se ha dibujado al jugador en su lugar */
	public static boolean pintar(ItemStack i, GuiGraphicsExtractor g, int izquierda, int arriba) {
		LocalPlayer yo = Minecraft.getInstance().player;
		Component nombre = i.is(Items.PAPER) ? i.get(DataComponents.ITEM_NAME) : null;
		String que = nombre == null || yo == null ? null : Marca.leer(nombre).get("probador");
		if (que == null) {
			return false;
		}
		String[] q = que.split(",");
		long ahora = Util.getMillis();
		// Al cambiar de color sigue girando; con otra cosa, o al volver a entrar, empieza la vuelta.
		if (!q[0].equals(modelo) || ahora - antes > 500) {
			modelo = q[0];
			desde = ahora;
		}
		antes = ahora;
		AvatarRenderState s = CapaEspalda.probar(yo, new Puesta(yo.getUUID(), q[0], Integer.parseInt(q[1]), Float.parseFloat(q[2])));
		// Más despacio por donde mejor se ve: de cara lo que asoma por el hombro, y de espaldas lo demás.
		Espalda.Colgado c = Espalda.COLGADOS.get(modelo);
		float u = (ahora - desde) % (long) VUELTA / VUELTA;
		s.bodyRot = (c != null && c.y() < 0 ? 180 : 0) + 360 * u - 32 * Mth.sin(u * Mth.TWO_PI);
		s.ageInTicks = ahora % 3_600_000 / 50F;
		// Lo que crece la escena cuando no hay botones debajo: el jugador se ve más grande.
		int alto = ALTO + (q.length > 3 ? Integer.parseInt(q[3]) : 0);
		float bloque = BLOQUE * alto / ALTO;
		g.entity(s, bloque, new Vector3f(0, (PISA - Y - ALTO + alto / 2F) / bloque, 0), new Quaternionf().rotateZ(Mth.PI).rotateX(-CABECEO * Mth.DEG_TO_RAD), null, izquierda + X, arriba + Y, izquierda + X + ANCHO, arriba + Y + alto);
		return true;
	}
}
