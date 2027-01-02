import gg.calvos.craft.musica.Acordeon;
import gg.calvos.craft.musica.Bocina;
import gg.calvos.craft.musica.Electrica;
import gg.calvos.craft.musica.Gaita;
import gg.calvos.craft.musica.Guitarra;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Mezcla;
import gg.calvos.craft.musica.Percusion;
import gg.calvos.craft.musica.Piano;
import gg.calvos.craft.musica.Silbato;
import gg.calvos.craft.musica.Sintetizador;
import gg.calvos.craft.musica.Triangulo;
import gg.calvos.craft.musica.Voz;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Graba las notas sueltas de un instrumento con el mismo motor del mod, para quien juega sin el modpack y para Bedrock.
 * Lo llama grabar_instrumentos.py: CLAVE CARPETA nota nota… Escribe «NOTA_letra.f32», mono y en crudo, con las letras de juego/Timbre. En la percusión, la nota es el golpe.
 * Las grabaciones que usa el motor están en CARPETA, en crudo: «CLAVE-NOTA{f,s}.s16».
 */
public class Grabar {
	private static final int TROZO = 128;

	private static Piano.Notas notas(String clave, Path en) {
		Map<String, short[]> abiertas = new HashMap<>();
		return (n, fuerte) -> abiertas.computeIfAbsent(clave + "-" + n + (fuerte ? "f" : "s"), k -> {
			try {
				ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(en.resolve(k + ".s16"))).order(ByteOrder.LITTLE_ENDIAN);
				short[] x = new short[b.capacity() / 2];
				b.asShortBuffer().get(x);
				return x;
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
		});
	}

	private static Instrumento voz(String clave, long semilla, Path en) {
		return switch (clave) {
			case "bocina" -> new Bocina(notas(clave, en));
			case "guitarra" -> new Guitarra(notas(clave, en));
			case "electrica" -> new Electrica(notas(clave, en));
			case "triangulo" -> new Triangulo();
			case "silbato" -> new Silbato();
			case "tambor", "maracas", "pandereta", "castanuelas", "cencerro" -> new Percusion(clave, notas(clave, en));
			case "gaita" -> new Gaita(notas(clave, en), semilla);
			case "acordeon" -> new Acordeon(notas(clave, en));
			case "keytar" -> new Sintetizador();
			default -> new Voz(clave, notas(clave, en), semilla);
		};
	}

	/** Un golpe o una cuerda, y lo que dejan sonando. @param suelta cuándo se para, en segundos, o 0 */
	private static float[] golpe(Instrumento v, byte que, int n, float fuerza, float suelta, float dura) {
		Mezcla m = new Mezcla(v);
		int total = Math.round(dura * Instrumento.HZ);
		float[] y = new float[total + TROZO], t = new float[TROZO];
		v.gesto(que, n, fuerza, 0);
		for (int i = 0; i < total; i += TROZO) {
			if (suelta > 0 && i >= suelta * Instrumento.HZ) {
				v.gesto(Instrumento.SUELTA, n, 0, 0);
				suelta = 0;
			}
			m.genera(t, TROZO, 1);
			System.arraycopy(t, 0, y, i, TROZO);
		}
		return y;
	}

	private static float[] toca(String clave, Path en, long semilla, float[][] gestos, float dura) {
		Mezcla m = new Mezcla(voz(clave, semilla, en));
		Instrumento v = m.voz;
		int n = Math.round(dura * Instrumento.HZ), g = 0;
		float[] y = new float[n + TROZO], t = new float[TROZO];
		float[] va = null;
		for (int i = 0; i < n; i += TROZO) {
			float s = i / (float) Instrumento.HZ;
			while (g < gestos.length && gestos[g][0] <= s) {
				va = gestos[g++];
			}
			if (va != null) {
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
		String clave = a[0];
		Path en = Path.of(a[1]);
		boolean cuerdas = clave.equals("guitarra") || clave.equals("electrica"), golpes = clave.equals("silbato") || clave.equals("triangulo") || Percusion.es(clave);
		for (int i = 2; i < a.length; i++) {
			int n = Integer.parseInt(a[i]);
			if (clave.equals("keytar")) {
				// Aquí no llega cuándo se suelta la tecla: la nota se apaga sola, como la de un piano, y así no se amontonan.
				float[] y = golpe(voz(clave, n, en), Instrumento.NOTA, n, .62F, 0, 2.4F);
				for (int k = Instrumento.HZ / 5; k < y.length; k++) {
					y[k] *= (float) Math.exp(-1.7 * (k / (double) Instrumento.HZ - .2));
				}
				guarda(en.resolve(n + "_a.f32"), y, 0, 2.2F, .0005F, 1);
				continue;
			}
			if (cuerdas) {
				int c = 5;
				while (c > 0 && Guitarra.AIRE[c] > n) {
					c--;
				}
				guarda(en.resolve(n + "_a.f32"), golpe(voz(clave, n, en), (byte) (Instrumento.CUERDA + c), n, .62F, 0, 3), 0, 2.8F, .001F, 1.3F);
				continue;
			}
			if (golpes) {
				// Lo que dura se vuelve a pedir cada nueve tics (juego/Concierto): cada trozo entra y sale encima del siguiente.
				boolean sigue = clave.equals("silbato") || n == Percusion.REDOBLE;
				for (int k = 0; k < 2; k++) {
					float dura = clave.equals("triangulo") ? 2.6F : 1.1F;
					float[] y = golpe(voz(clave, n, en), Instrumento.NOTA, n, k == 0 ? .8F : .72F, 0, sigue ? 1.4F : dura);
					if (sigue) {
						guarda(en.resolve(n + "_" + "ab".charAt(k) + ".f32"), y, .2F + .3F * k, .53F, .05F, .08F);
					} else {
						guarda(en.resolve(n + "_" + "ab".charAt(k) + ".f32"), y, 0, dura, .0003F, dura * .4F);
					}
				}
				continue;
			}
			if (clave.equals("acordeon") && n < Acordeon.BOTONES) {
				// Los de la mano izquierda: un bajo o un acorde corto, como en un baile.
				boolean bajo = n >= Acordeon.BAJO && n < Acordeon.SEPTIMA;
				guarda(en.resolve(n + "_a.f32"), golpe(voz(clave, n, en), Instrumento.NOTA, n, .62F, bajo ? .25F : .14F, .7F), 0, .6F, .0005F, .2F);
				continue;
			}
			// Dos ataques distintos, aguantando un buen rato y apagándose al final.
			guarda(en.resolve(n + "_a.f32"), toca(clave, en, 11 + n, new float[][] {{0, n, .66F}}, 3.4F), 0, 3.3F, .001F, 1.1F);
			guarda(en.resolve(n + "_b.f32"), toca(clave, en, 71 + n, new float[][] {{0, n, .58F}}, 3.4F), 0, 3.3F, .001F, 1.1F);
			if (!clave.equals("acordeon")) {
				// Las que siguen sin soltar a otra, un tono más grave y un tono más aguda: se queda con lo que va desde el cambio.
				guarda(en.resolve(n + "_l.f32"), toca(clave, en, 37 + n, new float[][] {{0, n - 2, .6F}, {.6F, n, .62F}}, 3.7F), .6F, 3, .012F, 1.1F);
				guarda(en.resolve(n + "_m.f32"), toca(clave, en, 41 + n, new float[][] {{0, n + 2, .6F}, {.6F, n, .62F}}, 3.7F), .6F, 3, .012F, 1.1F);
			}
			// Al soltar: lo que queda de la nota y de la sala.
			// En la gaita, los bordones aguantan un rato y el odre se vacía.
			boolean odre = clave.equals("gaita");
			guarda(en.resolve(n + "_c.f32"), toca(clave, en, 53 + n, new float[][] {{0, n, .62F}, {.9F, 0, 0}}, odre ? 3.2F : 1.8F), .9F, odre ? 2.1F : .7F, .003F, odre ? .3F : .45F);
		}
	}
}
