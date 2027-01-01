package gg.calvos.craft.ciudad;

import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Texto;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import org.joml.Vector3f;

/**
 * El marcador grande de la carrera de cerdos, enfrente de la grada: lo que paga cada uno antes de salir y, mientras corren, por dónde van.
 * La tabla es de bloques (herramientas/ciudad/casino.py); aquí solo están las letras. Las de Bedrock las dibuja generar_bedrock.py con estas mismas medidas.
 */
public final class MarcadorCarrera {
	private static final int FILAS = 6, RENGLON = 10;
	/** El color de cada calle: el de su cerdo. Los de esculpir_mesas.py, algo más claros para que se lean sobre negro. */
	private static final int[] CALLES = {0xFF6A6A, 0x7AA8FF, 0xFFD84A, 0x8CE05A, 0xFFA24A, 0xC98AFF};
	/** Lo que ocupa un punto de letra en las filas, y en las franjas de arriba y de abajo. */
	private static final double PUNTO = 4.0 / (FILAS * RENGLON), GRANDE = 0.07, PEQUENA = 0.05;
	/** De lado a lado de la tabla, en espacios de la letra del juego, que miden cuatro puntos: así las dos columnas no se mueven con cada nombre. */
	private static final String ANCHO = " ".repeat(38);
	private static final float LEJOS = 1.1F;

	private static Vida.Pieza titulo, pie, nombres, pagos, deBedrock;
	private static Component deTitulo = Component.empty(), dePie = Component.empty(), deNombres = Component.empty(), dePagos = Component.empty();

	private MarcadorCarrera() {
	}

	static void preparar(ServerLevel nivel) {
		titulo = pie = nombres = pagos = deBedrock = null;
		JsonObject o = Boceto.DATOS.getAsJsonObject("casino").getAsJsonObject("marcador");
		if (o == null) {
			return;
		}
		double x = o.get("x").getAsDouble(), y = o.get("y").getAsDouble(), z = o.get("z").getAsDouble(), alto = o.get("alto").getAsDouble();
		// Los textos cuelgan de su último renglón, que en las columnas es el que les da el ancho.
		titulo = Vida.poner(x, y + alto + 0.5 - 4.5 * GRANDE, z, () -> letrero(nivel, deTitulo, GRANDE, 0));
		pie = Vida.poner(x, y - 0.5 - 4.5 * PEQUENA, z, () -> letrero(nivel, dePie, PEQUENA, 0));
		nombres = Vida.poner(x, y - RENGLON * PUNTO, z, () -> letrero(nivel, deNombres, PUNTO, Display.TextDisplay.FLAG_ALIGN_LEFT));
		pagos = Vida.poner(x, y - RENGLON * PUNTO, z, () -> letrero(nivel, dePagos, PUNTO, Display.TextDisplay.FLAG_ALIGN_RIGHT));
		deBedrock = Vida.poner(x, y, z, () -> new FigurasBedrock.Ancla(nivel, "marcador").con("giro", o.get("giro").getAsFloat()));
	}

	private static Adorno.Letrero letrero(ServerLevel nivel, Component texto, double punto, int lado) {
		Adorno.Letrero l = new Adorno.Letrero(nivel, texto, 1000, 0, j -> !Adorno.esBedrock(j));
		l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
		l.setFlags((byte) (Display.TextDisplay.FLAG_SHADOW | lado));
		l.setTransformation(new Transformation(null, null, new Vector3f((float) (punto / 0.025)), null));
		l.setViewRange(LEJOS);
		return l;
	}

	/**
	 * @param fase 0, se admiten apuestas; 1, están corriendo; 2, ya hay ganador
	 * @param orden los cerdos, del primero al último @param pagan lo que paga cada cerdo
	 */
	public static void poner(int fase, String arriba, String abajo, List<Integer> orden, List<String> cerdos, int[] pagan) {
		if (titulo == null) {
			return;
		}
		MutableComponent n = Component.empty(), p = Component.empty();
		for (int i = 0; i < FILAS; i++) {
			int c = orden.get(i);
			n.append(Component.literal((i == 0 ? "" : "\n") + (fase == 0 ? "" : i + 1 + ".º ") + cerdos.get(c)).withColor(CALLES[c]));
			p.append(Texto.de((i == 0 ? "" : "\n") + (fase == 2 && i > 0 ? "&8×" : "&e×") + pagan[c]));
			SalaSuerte.decir(deBedrock, "v" + c, i);
			SalaSuerte.decir(deBedrock, "p" + c, pagan[c]);
		}
		SalaSuerte.decir(deBedrock, "fase", fase);
		Component ancho = Component.literal("\n" + ANCHO).withStyle(s -> s.withFont(FontDescription.DEFAULT));
		escribir(titulo, deTitulo = Texto.de(arriba));
		escribir(pie, dePie = Texto.de(abajo));
		escribir(nombres, deNombres = n.append(ancho));
		escribir(pagos, dePagos = p.append(ancho));
	}

	private static void escribir(Vida.Pieza p, Component texto) {
		if (p.viva()) {
			((Adorno.Letrero) p.entidad).setText(texto);
		}
	}
}
