package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.GuiaPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

/**
 * Adónde lleva la flecha de la línea superior, en el minimapa y con su icono (juego/Indicacion): en su sitio o, si queda fuera de lo que se ve,
 * en el borde y con una punta que dice hacia dónde.
 */
public final class GuiaMapa {
	private static final int LADO = 34;
	/** Lo que ocupa el marco del minimapa, en sus unidades. */
	private static final int MARCO = 9;
	private static final long SALE = 260;
	private static GuiaPayload guia = GuiaPayload.NADA;
	private static String icono = "";
	private static long desde;
	private static double seno, coseno, aumento;
	private static int medio;
	private static boolean redondo;

	private GuiaMapa() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(GuiaPayload.TYPE, GuiaPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(GuiaPayload.TYPE, (p, contexto) -> recibir(p));
	}

	private static void recibir(GuiaPayload p) {
		if (!p.icono().equals(guia.icono())) {
			desde = Util.getMillis();
			// Un modpack anterior al servidor puede no tener el dibujo.
			boolean esta = Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/gui/guia/" + p.icono() + ".png")).isPresent();
			icono = esta ? p.icono() : "descubre";
		}
		guia = p;
	}

	static void vaciar() {
		guia = GuiaPayload.NADA;
	}

	/** Cómo está el minimapa en este fotograma. @param mitad lo que se ve desde el centro hasta el borde, en las unidades de Xaero */
	public static void mapa(double sen, double cos, double zoom, int mitad, boolean circulo) {
		seno = sen;
		coseno = cos;
		aumento = zoom;
		medio = mitad;
		redondo = circulo;
	}

	/** Sobre el minimapa recién dibujado. Las medidas son las de {@link Rumbo#junto}. */
	public static void dibujar(GuiGraphicsExtractor g, int x, int y, int lado, float escala) {
		Minecraft mc = Minecraft.getInstance();
		if (guia.icono().isEmpty() || medio == 0 || mc.player == null) {
			return;
		}
		Vec3 yo = mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		double dx = guia.lejos() ? guia.x() * 1000.0 : guia.x() + 0.5 - yo.x, dz = guia.lejos() ? guia.z() * 1000.0 : guia.z() + 0.5 - yo.z;
		g.pose().pushMatrix();
		g.pose().scale(escala);
		Pintor p = new Pintor(g);
		float u = p.unidad() * escala, cx = (x + lado / 2F) / u, cy = (y + lado / 2F) / u, mitad = (lado / 2F - MARCO) / u;
		double k = aumento * mitad / medio, a = (seno * dx - coseno * dz) * k, b = (coseno * dx + seno * dz) * k;
		float tope = mitad - LADO / 2F - 1;
		double pasa = redondo ? Math.hypot(a, b) / tope : Math.max(Math.abs(a), Math.abs(b)) / tope;
		float cuanto = Math.min(1, (Util.getMillis() - desde) / (float) SALE);
		// Al salir crece un poco de más y se asienta.
		cuanto = 1 + 2.4F * (float) Math.pow(cuanto - 1, 3) + 1.4F * (float) Math.pow(cuanto - 1, 2);
		p.girar(cx + (float) (a / Math.max(1, pasa)), cy + (float) (b / Math.max(1, pasa)), cuanto, 0);
		p.imagenDe("guia/" + icono, -LADO / 2F, -LADO / 2F, LADO, 0xFFFFFFFF);
		p.soltar();
		p.fin();
		g.pose().popMatrix();
	}
}
