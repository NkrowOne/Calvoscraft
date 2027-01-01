package gg.calvos.craft.musica;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

/** Lo que hace cada armónico en cada nota de un instrumento, medido en grabaciones de un músico (herramientas/instrumentos). */
public final class FichaTimbre {
	private static final int SELLO = 0x54494D31;
	/** Cuánto dura una medida, en segundos. */
	public static final float TRAMA = .005F;
	private static final Map<String, FichaTimbre> LEIDAS = new ConcurrentHashMap<>();

	/**
	 * Una nota grabada: su timbre medio y, trama a trama, cuánto se aparta de él.
	 *
	 * @param base el volumen medio de cada armónico, en decibelios
	 * @param cents y ruido, y armonicos en medios decibelios, uno por trama
	 * @param volumen el de cada trama respecto a la parte en la que se mantiene, en decibelios
	 * @param inicio, cuerpo y fin, cuántas tramas dura cada parte
	 */
	public record Toma(float[] base, byte[] cents, byte[] ruido, byte[][] armonicos, float[] volumen, int inicio, int cuerpo, int fin) {
		int ultima() {
			return this.cents.length - 1;
		}
	}

	public final int armonicos;
	/** La fase de cada armónico según su frecuencia, de 100 en 100 Hz. */
	final float[] fases;
	public final int grave, aguda;
	/** Por fuerza, de 0 a 2, y nota. */
	private final Toma[][] lisas = new Toma[3][128];
	private final Toma[] vibradas = new Toma[128];

	public FichaTimbre(InputStream entrada) throws IOException {
		int lo = 127, hi = 0;
		try (DataInputStream e = new DataInputStream(new BufferedInputStream(new GZIPInputStream(entrada)))) {
			if (e.readInt() != SELLO) {
				throw new IOException("No es una ficha de timbre");
			}
			this.armonicos = e.readUnsignedByte();
			this.fases = new float[e.readUnsignedShort()];
			for (int i = 0; i < this.fases.length; i++) {
				this.fases[i] = e.readFloat();
			}
			for (int quedan = e.readUnsignedShort(); quedan > 0; quedan--) {
				int nota = e.readByte(), fuerza = e.readByte();
				boolean vibrada = e.readByte() != 0;
				Toma t = this.leer(e);
				if (vibrada) {
					this.vibradas[nota] = t;
				} else {
					this.lisas[fuerza][nota] = t;
					lo = Math.min(lo, nota);
					hi = Math.max(hi, nota);
				}
			}
		}
		this.grave = lo;
		this.aguda = hi;
		for (int f : new int[] {1, 0, 2}) {
			// Los que siempre suenan igual de fuerte solo tienen la fuerza media.
			if (Arrays.stream(this.lisas[f]).allMatch(Objects::isNull)) {
				this.lisas[f] = this.lisas[1];
			}
			rellenar(this.lisas[f]);
		}
		rellenar(this.vibradas);
	}

	private Toma leer(DataInputStream e) throws IOException {
		int k = e.readByte();
		e.readFloat();
		int inicio = e.readUnsignedShort(), cuerpo = e.readUnsignedShort(), fin = e.readUnsignedShort(), total = inicio + cuerpo + fin;
		float[] base = new float[this.armonicos], volumen = new float[total];
		Arrays.fill(base, -120);
		double media = 0;
		for (int i = 0; i < k; i++) {
			base[i] = e.readFloat();
			media += Math.pow(10, base[i] / 10);
		}
		byte[] cents = new byte[total], ruido = new byte[total];
		byte[][] armonicos = new byte[total][k];
		for (int i = 0; i < total; i++) {
			cents[i] = e.readByte();
			ruido[i] = e.readByte();
			e.readFully(armonicos[i]);
			double suma = 0;
			for (int h = 0; h < k; h++) {
				suma += Math.pow(10, (base[h] + armonicos[i][h] * .5) / 10);
			}
			volumen[i] = (float) (10 * Math.log10(suma / media));
		}
		return new Toma(base, cents, ruido, armonicos, volumen, inicio, cuerpo, fin);
	}

	/** Las notas que no se grabaron toman la más cercana. */
	private static void rellenar(Toma[] t) {
		Toma[] hay = t.clone();
		for (int i = 0; i < t.length; i++) {
			for (int s = 0; t[i] == null && s < t.length; s++) {
				t[i] = i - s >= 0 && hay[i - s] != null ? hay[i - s] : i + s < t.length ? hay[i + s] : null;
			}
		}
	}

	/** La de ese instrumento, o null si no tiene. Se lee una vez. */
	public static FichaTimbre de(String clave) {
		return LEIDAS.computeIfAbsent(clave, k -> {
			try (InputStream e = FichaTimbre.class.getResourceAsStream("/calvoscraft/timbres/" + k + ".timbre")) {
				return e == null ? null : new FichaTimbre(e);
			} catch (IOException mal) {
				return null;
			}
		});
	}

	/** @param fuerza 0, suave; 1, media; 2, fuerte */
	Toma lisa(int nota, int fuerza) {
		return this.lisas[Math.clamp(fuerza, 0, 2)][Math.clamp(nota, this.grave, this.aguda)];
	}

	Toma vibrada(int nota) {
		return this.vibradas[Math.clamp(nota, 0, 127)];
	}
}
