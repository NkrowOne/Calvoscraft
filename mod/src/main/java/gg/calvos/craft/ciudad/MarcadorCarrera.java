package gg.calvos.craft.ciudad;

import gg.calvos.craft.red.CarreraPayload;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Texto;
import java.util.Arrays;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * El cartel de la carrera de cerdos, enfrente de la grada, en pixel art (herramientas/cartel_carrera.py, con estas mismas medidas): cada cerdo avanza por su calle y, a la derecha, lo que paga o en qué puesto va.
 * La tabla y el podio de debajo son de bloques (herramientas/ciudad/casino.py). Las letras y los corredores de Bedrock los dibuja generar_bedrock.py.
 */
public final class MarcadorCarrera {
	/** Los colores del primero al último. */
	private static final int[] PUESTOS = {0xFFD84A, 0xE4EAF2, 0xF0A060, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF};
	private static final int CALLES = 6;
	/** En píxeles: lo que ocupan el paisaje, cada calle, los nombres y los puestos, el centro del rótulo y lo que recorre un corredor hasta la meta. */
	private static final int CIELO = 36, CALLE = 12, NOMBRES = 72, PUESTOS_ANCHO = 32, ROTULO = 17, CORREDOR = 16, RECORRE = 112;
	/** Lo que mide un punto de cada letra, en bloques. */
	private static final double PIXEL = 1 / 16.0, GRANDE = 0.07, NOMBRE = 0.046, CIFRA = 0.07;
	private static final float LEJOS = 1.1F;
	/** Cada cuántos tics se mueven. */
	public static final int PASO = CarreraPayload.PASO;

	private static Vida.Pieza titulo, deBedrock;
	private static final Vida.Pieza[] CORREDORES = new Vida.Pieza[CALLES], CIFRAS = new Vida.Pieza[CALLES];
	private static Component deTitulo = Component.empty();
	private static final Component[] DE_CIFRAS = new Component[CALLES];
	/** Cómo se llaman los cerdos, por calles. */
	private static List<String> cerdos = List.of("", "", "", "", "", "");
	/** Por dónde va cada uno, de 0 a 1, y si va botando. */
	private static final double[] VAN = new double[CALLES];
	private static boolean corren;
	private static int paso;

	private MarcadorCarrera() {
	}

	static void preparar(ServerLevel nivel) {
		titulo = deBedrock = null;
		JsonObject casino = Boceto.DATOS.getAsJsonObject("casino"), o = casino.getAsJsonObject("marcador");
		if (o == null) {
			return;
		}
		double ancho = o.get("ancho").getAsDouble(), alto = o.get("alto").getAsDouble(), x = o.get("x").getAsDouble(), y = o.get("y").getAsDouble(), z = o.get("z").getAsDouble(), izquierda = x - ancho / 2;
		SalaSuerte.quieta(nivel, "cartel", new SalaSuerte.Sitio(x, y, z, 0), alto / 2, (float) ancho / 3, SalaSuerte.LUZ, LEJOS);
		titulo = Vida.poner(x, y + alto - ROTULO * PIXEL - 4.5 * GRANDE, z + 0.04, () -> letrero(nivel, deTitulo, GRANDE));
		Arrays.fill(DE_CIFRAS, Component.empty());
		for (int i = 0; i < CALLES; i++) {
			int n = i;
			double centro = y + alto - (CIELO + CALLE * (i + 0.5) - 0.5) * PIXEL;
			Vida.poner(izquierda + 7 * PIXEL, centro - 4.5 * NOMBRE, z + 0.04, () -> {
				Adorno.Letrero l = letrero(nivel, Component.literal(cerdos.get(n)), NOMBRE);
				// El texto sale centrado: se corre la mitad de lo que mide para que todos empiecen en el mismo sitio.
				l.setTransformation(Adorno.forma((float) (Globo.medir(cerdos.get(n)) * NOMBRE / 2), 0, 0, new Quaternionf(), (float) (NOMBRE / 0.025)));
				return l;
			});
			CIFRAS[i] = Vida.poner(izquierda + ancho - PUESTOS_ANCHO * PIXEL / 2, centro - 4.5 * CIFRA, z + 0.04, () -> letrero(nivel, DE_CIFRAS[n], CIFRA));
			// El cuadro de cada corredor mide dieciséis píxeles y su dibujo descansa en el borde de la calle.
			Vec3 p = new Vec3(izquierda + (NOMBRES + CORREDOR / 2) * PIXEL, y + alto - (CIELO + CALLE * (i + 1) - 1 - CORREDOR / 2) * PIXEL, z + 0.04 + 0.002 * i);
			CORREDORES[i] = Vida.poner(p.x, p.y, p.z, () -> {
				Adorno.Figura f = SalaSuerte.figura(nivel, modelo(n), 1, SalaSuerte.LUZ, LEJOS, medio -> forma(n));
				f.setWidth(2 * RECORRE / 16F + 2);
				return f;
			});
		}
		JsonObject podio = casino.getAsJsonArray("podio").get(0).getAsJsonObject();
		// Los números, en la cara de los escalones: el dibujo mide nueve bloques por cuatro.
		SalaSuerte.quieta(nivel, "podio", new SalaSuerte.Sitio(podio.get("x").getAsDouble(), podio.get("y").getAsDouble() - 4, podio.get("z").getAsDouble() + 1.02, 0), 2, 3, SalaSuerte.LUZ, LEJOS);
		deBedrock = Vida.poner(x, y, z, () -> new FigurasBedrock.Ancla(nivel, "marcador").con("giro", o.get("giro").getAsFloat()));
	}

	private static String modelo(int cual) {
		return "corredor_" + cual + (corren ? "_corre" : "");
	}

	private static Transformation forma(int cual) {
		return Adorno.forma((float) (VAN[cual] * RECORRE * PIXEL), corren && (paso + cual) % 2 == 0 ? (float) PIXEL : 0, 0, new Quaternionf(), 1);
	}

	private static Adorno.Letrero letrero(ServerLevel nivel, Component texto, double punto) {
		Adorno.Letrero l = new Adorno.Letrero(nivel, texto, 1000, 0, j -> !Adorno.esBedrock(j));
		l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
		l.setFlags(Display.TextDisplay.FLAG_SHADOW);
		l.setTransformation(new Transformation(null, null, new Vector3f((float) (punto / 0.025)), null));
		l.setViewRange(LEJOS);
		return l;
	}

	/** Antes de que nadie lo vea. */
	public static void nombrar(List<String> nombres) {
		cerdos = nombres;
	}

	/**
	 * @param fase 0, se admiten apuestas; 1, están corriendo; 2, ya hay ganador
	 * @param orden los cerdos, del primero al último @param pagan lo que paga cada cerdo
	 */
	public static void poner(int fase, String arriba, List<Integer> orden, int[] pagan) {
		if (titulo == null) {
			return;
		}
		for (int i = 0; i < CALLES; i++) {
			int c = orden.get(i);
			escribir(CIFRAS[c], DE_CIFRAS[c] = fase == 0 ? Texto.de("&e×" + pagan[c]) : Component.literal(i + 1 + ".º").withColor(PUESTOS[i]));
			SalaSuerte.decir(deBedrock, "v" + c, i);
			SalaSuerte.decir(deBedrock, "p" + c, pagan[c]);
		}
		SalaSuerte.decir(deBedrock, "fase", fase);
		escribir(titulo, deTitulo = Texto.de(arriba));
	}

	/** Lleva a los corredores hasta ahí. @param van lo recorrido por cada uno, de 0 en la salida a 1 en la meta */
	public static void avanzar(double[] van, boolean corriendo) {
		if (titulo == null) {
			return;
		}
		boolean cambia = corren != corriendo;
		corren = corriendo;
		paso++;
		for (int i = 0; i < CALLES; i++) {
			VAN[i] = Math.clamp(van[i], 0, 1.06);
			if (cambia && CORREDORES[i].viva()) {
				((Adorno.Figura) CORREDORES[i].entidad).modelo("suerte/" + modelo(i));
			}
			SalaSuerte.mover(CORREDORES[i], forma(i), PASO);
			SalaSuerte.decir(deBedrock, "x" + i, Math.round(VAN[i] * RECORRE));
		}
		if (cambia) {
			SalaSuerte.decir(deBedrock, "corre", corren ? 1 : 0);
		}
	}

	private static void escribir(Vida.Pieza p, Component texto) {
		if (p.viva()) {
			((Adorno.Letrero) p.entidad).setText(texto);
		}
	}
}
