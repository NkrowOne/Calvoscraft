import gg.calvos.craft.musica.FichaTimbre;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Mezcla;
import gg.calvos.craft.musica.Soplo;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Graba las notas sueltas de un instrumento de soplo o de arco con el mismo motor del mod, para quien juega sin el modpack y para Bedrock.
 * Lo llama grabar_instrumentos.py: FICHA CLAVE CARPETA nota nota… Escribe «NOTA_letra.f32», mono y en crudo, con las letras de juego/Timbre.
 */
public class Grabar {
	private static final int TROZO = 128;

	private static float[] toca(FichaTimbre f, String clave, long semilla, float[][] gestos, float dura) {
		Mezcla m = new Mezcla(new Soplo(f, Soplo.Caracter.de(clave), semilla));
		Soplo v = (Soplo) m.voz;
		int n = Math.round(dura * Instrumento.HZ), g = 0;
		float[] y = new float[n + TROZO], t = new float[TROZO];
		float[] va = null;
		for (int i = 0; i < n; i += TROZO) {
			float s = i / (float) Instrumento.HZ;
			while (g < gestos.length && gestos[g][0] <= s) {
				va = gestos[g++];
			}
			if (va != null) {
				v.viaja(g < gestos.length && gestos[g][1] > 0 && gestos[g][0] - s < .026F);
				v.gesto(va[1] > 0 ? Instrumento.NOTA : Instrumento.CALLA, (int) va[1], va[2], 0);
			}
			m.genera(t, TROZO, 1);
			System.arraycopy(t, 0, y, i, TROZO);
		}
		return y;
	}

	/** Desde ese segundo, tanto rato, con la entrada y la salida suaves. */
	private static void guarda(Path donde, float[] y, float desde, float dura, float entra, float sale) throws Exception {
		int a = Math.round(desde * Instrumento.HZ), n = Math.round(dura * Instrumento.HZ), e = Math.max(1, Math.round(entra * Instrumento.HZ)), s = Math.round(sale * Instrumento.HZ);
		ByteBuffer b = ByteBuffer.allocate(4 * n).order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < n; i++) {
			float k = Math.min(1, i / (float) e) * Math.min(1, (n - i) / (float) s);
			b.putFloat(y[a + i] * k * k * (3 - 2 * k));
		}
		Files.write(donde, b.array());
	}

	public static void main(String[] a) throws Exception {
		FichaTimbre f;
		try (InputStream s = new FileInputStream(a[0])) {
			f = new FichaTimbre(s);
		}
		String clave = a[1];
		Path en = Path.of(a[2]);
		for (int i = 3; i < a.length; i++) {
			int n = Integer.parseInt(a[i]);
			// Dos ataques distintos, aguantando un buen rato y apagándose al final.
			guarda(en.resolve(n + "_a.f32"), toca(f, clave, 11 + n, new float[][] {{0, n, .66F}}, 3.4F), 0, 3.3F, .001F, 1.1F);
			guarda(en.resolve(n + "_b.f32"), toca(f, clave, 71 + n, new float[][] {{0, n, .58F}}, 3.4F), 0, 3.3F, .001F, 1.1F);
			// Ligada desde un tono más abajo: se queda con lo que va desde el cambio.
			guarda(en.resolve(n + "_l.f32"), toca(f, clave, 37 + n, new float[][] {{0, n - 2, .6F}, {.6F, n, .62F}}, 3.7F), .6F, 3, .012F, 1.1F);
			// Al soltar: lo que queda de la nota y de la sala.
			guarda(en.resolve(n + "_c.f32"), toca(f, clave, 53 + n, new float[][] {{0, n, .62F}, {.9F, 0, 0}}, 1.8F), .9F, .7F, .003F, .45F);
		}
	}
}
