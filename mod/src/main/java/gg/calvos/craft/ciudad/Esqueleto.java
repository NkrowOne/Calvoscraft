package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * El esqueleto de una criatura y sus movimientos, como salen de herramientas/animador.py: huesos, gestos, marchas que avanzan con la distancia, ondas y muelles.
 * {@link Viva} hace las mismas cuentas que la vista previa de allí. Con el modpack la mueve el cliente en cada fotograma ({@link gg.calvos.craft.cliente.Esqueletos}); sin él, el servidor ({@link Animada}).
 */
public final class Esqueleto {
	private static final Map<String, Esqueleto> TODOS = new ConcurrentHashMap<>();
	private static final int CANALES = 7, TALLA = 6;

	/** Lo que se mueve: hueso por canal, y sus valores en unos momentos, con rectas entre ellos. */
	private record Pista(int donde, float[] t, float[] v) {
		float en(float cuando) {
			int b = Arrays.binarySearch(this.t, cuando);
			if (b >= 0) {
				return this.v[b];
			}
			int i = -b - 1;
			if (i == 0 || i == this.t.length) {
				return this.v[Math.max(0, i - 1)];
			}
			return this.v[i - 1] + (this.v[i] - this.v[i - 1]) * (cuando - this.t[i - 1]) / (this.t[i] - this.t[i - 1]);
		}
	}

	/** @param anda, ondas, mirada cuánto se ve de cada cosa mientras tanto @param suma si se añade a lo que esté haciendo */
	private record Gesto(String nombre, float dura, boolean bucle, float entra, float anda, float ondas, float mirada, boolean suma, Map<String, Float> marcas, Pista[] pistas) {
	}

	private enum Rumbo {
		FRENTE, LADO, GIRO, QUIETO
	}

	/** @param zancada en bloques; si gira, en grados; si está quieta, en segundos */
	private record Marcha(Rumbo rumbo, float zancada, float velocidad, Pista[] pistas) {
	}

	/** @param valor cuál, si {@code cuando} es de esos */
	private record Onda(int donde, float amplitud, float hz, float fase, Cuando cuando, int valor) {
	}

	private enum Cuando {
		SIEMPRE, QUIETO, ANDA, VALOR
	}

	private record Muelle(int donde, float fuerza, float freno, float frente, float lado, float giro, float sube, float tope) {
	}

	private record Mirada(int hueso, float parte, float topeX, float topeY) {
	}

	public final String nombre;
	public final float escala, ancho, alto;
	private final int[] de;
	private final float[][] eje, reposo;
	private final String[] modelos;
	private final int[] cuelga;
	private final float[][] centro;
	private final List<Gesto> gestos = new ArrayList<>();
	private final List<Marcha> marchas = new ArrayList<>();
	/** Por rumbo, de la más lenta a la más rápida. */
	private final int[][] porRumbo = new int[3][];
	private final List<String> valores = new ArrayList<>();
	private final List<Pista[]> deValor = new ArrayList<>();
	private final Onda[] ondas;
	private final Muelle[] muelles;
	private final Mirada[] miradas;

	/** @return el de ese nombre, el de calvoscraft/esqueletos */
	public static Esqueleto de(String nombre) {
		return TODOS.computeIfAbsent(nombre, n -> new Esqueleto(n, Boceto.json("esqueletos/" + n + ".json")));
	}

	private static Path carpeta() {
		return FabricLoader.getInstance().getModContainer(CalvosCraft.ID).flatMap(m -> m.findPath("calvoscraft/esqueletos")).orElseThrow();
	}

	/** Es otra en cuanto se añade uno o cambia cualquiera: así se sabe si el modpack de un jugador los tiene iguales. */
	public static String huella() {
		CRC32 suma = new CRC32();
		try (Stream<Path> todos = Files.list(carpeta())) {
			for (Path p : todos.sorted(Comparator.comparing(q -> q.getFileName().toString())).toList()) {
				suma.update(p.getFileName().toString().getBytes(StandardCharsets.UTF_8));
				suma.update(Files.readAllBytes(p));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return Long.toHexString(suma.getValue());
	}

	/** Los lee todos en otro hilo, al arrancar: el primero tarda 20 ms, y si no sería al aparecer la criatura. */
	public static void adelantar() {
		Path carpeta = carpeta();
		Util.nonCriticalIoPool().execute(() -> {
			try (Stream<Path> todos = Files.list(carpeta)) {
				todos.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).forEach(n -> de(n.substring(0, n.length() - 5)));
			} catch (IOException e) {
				CalvosCraft.LOG.warn("No se pueden adelantar los esqueletos", e);
			}
		});
	}

	private Esqueleto(String nombre, JsonObject o) {
		this.nombre = nombre;
		this.escala = o.get("escala").getAsFloat();
		this.ancho = o.get("ancho").getAsFloat();
		this.alto = o.get("alto").getAsFloat();
		JsonArray h = o.getAsJsonArray("huesos"), p = o.getAsJsonArray("piezas");
		this.de = new int[h.size()];
		this.eje = new float[h.size()][];
		this.reposo = new float[h.size()][];
		for (int i = 0; i < this.de.length; i++) {
			JsonObject q = h.get(i).getAsJsonObject();
			this.de[i] = q.get("de").getAsInt();
			this.eje[i] = numeros(q.get("eje"));
			this.reposo[i] = numeros(q.get("reposo"));
		}
		this.modelos = new String[p.size()];
		this.cuelga = new int[p.size()];
		this.centro = new float[p.size()][];
		for (int i = 0; i < this.cuelga.length; i++) {
			JsonObject q = p.get(i).getAsJsonObject();
			this.modelos[i] = q.get("modelo").getAsString();
			this.cuelga[i] = q.get("hueso").getAsInt();
			this.centro[i] = numeros(q.get("centro"));
		}
		o.getAsJsonObject("gestos").asMap().forEach((n, e) -> {
			JsonObject g = e.getAsJsonObject();
			Map<String, Float> marcas = new java.util.HashMap<>();
			g.getAsJsonObject("marcas").asMap().forEach((m, t) -> marcas.put(m, t.getAsFloat()));
			this.gestos.add(new Gesto(n, g.get("dura").getAsFloat(), g.get("bucle").getAsBoolean(), Math.max(0.02F, g.get("entra").getAsFloat()), g.get("anda").getAsFloat(), g.get("ondas").getAsFloat(), g.get("mirada").getAsFloat(),
				g.get("suma").getAsBoolean(), marcas, pistas(g.get("pistas"))));
		});
		for (JsonElement e : o.getAsJsonArray("marchas")) {
			JsonObject m = e.getAsJsonObject();
			this.marchas.add(new Marcha(Rumbo.valueOf(m.get("rumbo").getAsString().toUpperCase(java.util.Locale.ROOT)), m.get("zancada").getAsFloat(), m.get("velocidad").getAsFloat(), pistas(m.get("pistas"))));
		}
		for (int r = 0; r < 3; r++) {
			int cual = r;
			this.porRumbo[r] = java.util.stream.IntStream.range(0, this.marchas.size()).filter(i -> this.marchas.get(i).rumbo.ordinal() == cual).boxed()
				.sorted(java.util.Comparator.comparingDouble(i -> this.marchas.get(i).velocidad)).mapToInt(i -> i).toArray();
		}
		o.getAsJsonObject("valores").asMap().forEach((n, e) -> {
			this.valores.add(n);
			this.deValor.add(pistas(e));
		});
		this.ondas = lista(o, "ondas").map(q -> {
			String c = q.get("cuando").getAsString();
			int v = this.valores.indexOf(c);
			return new Onda(donde(q), q.get("amplitud").getAsFloat(), q.get("hz").getAsFloat(), q.get("fase").getAsFloat(), v >= 0 ? Cuando.VALOR : Cuando.valueOf(c.toUpperCase(java.util.Locale.ROOT)), v);
		}).toArray(Onda[]::new);
		this.muelles = lista(o, "muelles").map(q -> new Muelle(donde(q), q.get("fuerza").getAsFloat(), q.get("freno").getAsFloat(), q.get("frente").getAsFloat(), q.get("lado").getAsFloat(), q.get("giro").getAsFloat(), q.get("sube").getAsFloat(), q.get("tope").getAsFloat()))
			.toArray(Muelle[]::new);
		this.miradas = lista(o, "mirada").map(q -> {
			float[] tope = numeros(q.get("tope"));
			return new Mirada(q.get("hueso").getAsInt(), q.get("parte").getAsFloat(), tope[0], tope[1]);
		}).toArray(Mirada[]::new);
	}

	private static Stream<JsonObject> lista(JsonObject o, String cual) {
		return o.getAsJsonArray(cual).asList().stream().map(JsonElement::getAsJsonObject);
	}

	private static int donde(JsonObject q) {
		return q.get("hueso").getAsInt() * CANALES + q.get("canal").getAsInt();
	}

	private static float[] numeros(JsonElement e) {
		JsonArray a = e.getAsJsonArray();
		float[] f = new float[a.size()];
		for (int i = 0; i < f.length; i++) {
			f[i] = a.get(i).getAsFloat();
		}
		return f;
	}

	private static Pista[] pistas(JsonElement e) {
		return e.getAsJsonArray().asList().stream().map(JsonElement::getAsJsonArray).map(p -> new Pista(p.get(0).getAsInt() * CANALES + p.get(1).getAsInt(), numeros(p.get(2)), numeros(p.get(3)))).toArray(Pista[]::new);
	}

	public int piezas() {
		return this.modelos.length;
	}

	public String modelo(int pieza) {
		return this.modelos[pieza];
	}

	/** @return su número, o un error si no existe */
	public int gesto(String nombre) {
		for (int i = 0; i < this.gestos.size(); i++) {
			if (this.gestos.get(i).nombre.equals(nombre)) {
				return i;
			}
		}
		throw new IllegalArgumentException(this.nombre + " no tiene el gesto " + nombre);
	}

	public int valor(String nombre) {
		int i = this.valores.indexOf(nombre);
		if (i < 0) {
			throw new IllegalArgumentException(this.nombre + " no tiene el valor " + nombre);
		}
		return i;
	}

	public int valores() {
		return this.valores.size();
	}

	/** En qué segundo del gesto pasa eso. */
	public float marca(String gesto, String marca) {
		return this.gestos.get(this.gesto(gesto)).marcas.get(marca);
	}

	/** Lo que dura, en segundos, a su velocidad normal. */
	public float dura(String gesto) {
		return this.gestos.get(this.gesto(gesto)).dura;
	}

	/** Una criatura en marcha. No reserva memoria al avanzar. */
	public final class Viva {
		private final int n = Esqueleto.this.de.length;
		private final float[] e = new float[this.n * CANALES], peso = new float[Esqueleto.this.marchas.size()], fase = new float[4], muelles = new float[Esqueleto.this.muelles.length * 2];
		private final float[] cuanto = new float[this.peso.length];
		private final float[] capas = {1, 1, 1};
		private final Quaternionf[] giros = nuevos(this.n), antes = nuevos(this.n);
		private final Vector3f[] sitios = sitios(this.n), antesSitios = sitios(this.n);
		private final float[] tallas = new float[this.n], antesTallas = new float[this.n];
		private final Matrix4f[] mundo = new Matrix4f[this.n];
		private final float[] sumas = new float[4];
		private final int[] sumando = {-1, -1, -1, -1};
		/** Hacia delante y hacia su izquierda, en bloques por segundo; hacia su izquierda, en grados por segundo; y hacia arriba. */
		public float frente, lado, gira, sube;
		/** Hacia dónde mira respecto al cuerpo, en grados: hacia su izquierda y hacia arriba. */
		public float miraY, miraX;
		public final float[] valores = new float[Esqueleto.this.valores.size()];
		private int gesto = -1;
		private float va, ritmo = 1, mezcla = 1, entra = 0.2F;
		private double t;
		private boolean empezada;

		public Viva() {
			for (int i = 0; i < this.n; i++) {
				this.mundo[i] = new Matrix4f();
			}
		}

		private static Quaternionf[] nuevos(int n) {
			Quaternionf[] q = new Quaternionf[n];
			Arrays.setAll(q, i -> new Quaternionf());
			return q;
		}

		private static Vector3f[] sitios(int n) {
			Vector3f[] q = new Vector3f[n];
			Arrays.setAll(q, i -> new Vector3f());
			return q;
		}

		/** Empieza un gesto desde la postura que tenga. @param cual su número, o -1 para dejar el que hiciera @param va en qué segundo está ya */
		public void toca(int cual, float va, float ritmo) {
			if (this.empezada) {
				for (int i = 0; i < this.n; i++) {
					this.antes[i].set(this.giros[i]);
					this.antesSitios[i].set(this.sitios[i]);
					this.antesTallas[i] = this.tallas[i];
				}
				this.mezcla = 0;
			}
			this.gesto = cual;
			this.va = va;
			this.ritmo = ritmo;
			this.entra = cual < 0 ? 0.2F : Esqueleto.this.gestos.get(cual).entra;
		}

		/** Añade un gesto corto a lo que esté haciendo. */
		public void suma(int cual) {
			for (int i = 0; i < this.sumando.length; i++) {
				if (this.sumando[i] < 0) {
					this.sumando[i] = cual;
					this.sumas[i] = 0;
					return;
				}
			}
		}

		private void lee(Pista[] pistas, float cuando, float cuanto) {
			for (Pista p : pistas) {
				this.e[p.donde] += p.en(cuando) * cuanto;
			}
		}

		private static float resto(float a, float b) {
			float r = a % b;
			return r < 0 ? r + b : r;
		}

		/** Cuánto se ve cada marcha y por dónde va. */
		private void andar(float dt) {
			Arrays.fill(this.cuanto, 0);
			float total = 0;
			for (int r = 0; r < 3; r++) {
				int[] l = Esqueleto.this.porRumbo[r];
				if (l.length == 0) {
					continue;
				}
				float v = r == 0 ? this.frente : r == 1 ? this.lado : this.gira, a = Math.abs(v), zancada = 0, suman = 0;
				Marcha lenta = Esqueleto.this.marchas.get(l[0]);
				if (a <= lenta.velocidad) {
					this.cuanto[l[0]] = Math.min(1, a / (lenta.velocidad * 0.4F));
				} else {
					int i = 1;
					while (i < l.length && Esqueleto.this.marchas.get(l[i]).velocidad < a) {
						i++;
					}
					if (i == l.length) {
						this.cuanto[l[i - 1]] = 1;
					} else {
						float de = Esqueleto.this.marchas.get(l[i - 1]).velocidad, u = (a - de) / (Esqueleto.this.marchas.get(l[i]).velocidad - de);
						this.cuanto[l[i - 1]] = 1 - u;
						this.cuanto[l[i]] = u;
					}
				}
				for (int i : l) {
					zancada += this.cuanto[i] * Esqueleto.this.marchas.get(i).zancada;
					suman += this.cuanto[i];
				}
				this.fase[r] = resto(this.fase[r] + v * dt / (suman > 0 ? zancada / suman : lenta.zancada), 1);
				total += suman;
			}
			float suave = 1 - (float) Math.exp(-9 * dt), anda = 0;
			for (int i = 0; i < this.peso.length; i++) {
				if (Esqueleto.this.marchas.get(i).rumbo != Rumbo.QUIETO) {
					this.peso[i] += (this.cuanto[i] / Math.max(1, total) - this.peso[i]) * suave;
					anda += this.peso[i];
				}
			}
			this.anda = Math.min(1, anda);
			for (int i = 0; i < this.peso.length; i++) {
				Marcha m = Esqueleto.this.marchas.get(i);
				if (m.rumbo == Rumbo.QUIETO) {
					this.peso[i] = 1 - this.anda;
					this.fase[3] = resto(this.fase[3] + dt / m.zancada, 1);
				}
			}
		}

		private float anda;

		private static float acota(float v, float tope) {
			return Mth.clamp(v, -tope, tope);
		}

		/** @param dt en segundos */
		public void avanza(float dt) {
			this.t += dt;
			this.andar(dt);
			Gesto g = this.gesto < 0 ? null : Esqueleto.this.gestos.get(this.gesto);
			float rapido = 1 - (float) Math.exp(-dt * 3 / this.entra);
			this.capas[0] += ((g == null ? 1 : g.anda) - this.capas[0]) * rapido;
			this.capas[1] += ((g == null ? 1 : g.ondas) - this.capas[1]) * rapido;
			this.capas[2] += ((g == null ? 1 : g.mirada) - this.capas[2]) * rapido;
			Arrays.fill(this.e, 0);
			if (g != null) {
				this.va += dt * this.ritmo;
				this.lee(g.pistas, g.bucle ? resto(this.va, g.dura) : Math.min(this.va, g.dura), 1);
			}
			for (int i = 0; i < this.peso.length; i++) {
				float p = this.peso[i] * this.capas[0];
				if (p > 0.002F) {
					Marcha m = Esqueleto.this.marchas.get(i);
					this.lee(m.pistas, this.fase[m.rumbo.ordinal()], p);
				}
			}
			for (int i = 0; i < this.sumando.length; i++) {
				if (this.sumando[i] >= 0) {
					Gesto s = Esqueleto.this.gestos.get(this.sumando[i]);
					this.sumas[i] += dt;
					if (this.sumas[i] >= s.dura) {
						this.sumando[i] = -1;
					} else {
						this.lee(s.pistas, this.sumas[i], 1);
					}
				}
			}
			for (int i = 0; i < this.valores.length; i++) {
				if (this.valores[i] > 0.002F) {
					this.lee(Esqueleto.this.deValor.get(i), this.valores[i], 1);
				}
			}
			for (Onda o : Esqueleto.this.ondas) {
				float p = switch (o.cuando) {
					case SIEMPRE -> 1;
					case QUIETO -> 1 - this.anda;
					case ANDA -> this.anda;
					case VALOR -> this.valores[o.valor];
				};
				this.e[o.donde] += p * this.capas[1] * o.amplitud * (float) Math.sin(2 * Math.PI * (o.hz * this.t + o.fase));
			}
			// Si llevaba un rato sin verse, lo que cuelga solo necesita el último medio segundo.
			float corto = Math.min(0.5F, dt);
			int pasos = Math.max(2, (int) Math.ceil(corto / 0.02F));
			for (int i = 0; i < Esqueleto.this.muelles.length; i++) {
				Muelle q = Esqueleto.this.muelles[i];
				float meta = acota(q.frente * this.frente + q.lado * this.lado + q.giro * this.gira / 100 + q.sube * this.sube, q.tope);
				for (int k = 0; k < pasos; k++) {
					this.muelles[2 * i + 1] += (q.fuerza * (meta - this.muelles[2 * i]) - q.freno * this.muelles[2 * i + 1]) * corto / pasos;
					this.muelles[2 * i] += this.muelles[2 * i + 1] * corto / pasos;
				}
				this.e[q.donde] += this.muelles[2 * i];
			}
			for (Mirada q : Esqueleto.this.miradas) {
				this.e[q.hueso * CANALES] += acota(this.miraX * q.parte, q.topeX) * this.capas[2];
				this.e[q.hueso * CANALES + 1] += acota(this.miraY * q.parte, q.topeY) * this.capas[2];
			}
			this.colocar(dt);
		}

		/** Aquí la cara está en z positiva: el juego da media vuelta a los modelos flotantes. Por eso la x, la z y los giros sobre ellas van al revés que en animador.py. */
		private void colocar(float dt) {
			float u = 1, d = Esqueleto.this.escala / 16;
			if (this.mezcla < 1) {
				this.mezcla = Math.min(1, this.mezcla + dt / this.entra);
				u = this.mezcla * this.mezcla * (3 - 2 * this.mezcla);
			}
			for (int i = 0; i < this.n; i++) {
				int c = i * CANALES;
				float[] r = Esqueleto.this.reposo[i], s = Esqueleto.this.eje[i];
				this.giros[i].rotationY((r[1] + this.e[c + 1]) * Mth.DEG_TO_RAD).rotateX(-(r[0] + this.e[c]) * Mth.DEG_TO_RAD).rotateZ(-(r[2] + this.e[c + 2]) * Mth.DEG_TO_RAD);
				this.sitios[i].set(-(s[0] + this.e[c + 3]) * d, (s[1] + this.e[c + 4]) * d, -(s[2] + this.e[c + 5]) * d);
				this.tallas[i] = Math.max(0.01F, 1 + this.e[c + TALLA]);
				if (u < 1) {
					this.antes[i].slerp(this.giros[i], u, this.giros[i]);
					this.antesSitios[i].lerp(this.sitios[i], u, this.sitios[i]);
					this.tallas[i] = Mth.lerp(u, this.antesTallas[i], this.tallas[i]);
				}
				Matrix4f m = this.mundo[i];
				if (Esqueleto.this.de[i] < 0) {
					m.identity();
				} else {
					m.set(this.mundo[Esqueleto.this.de[i]]);
				}
				m.translate(this.sitios[i]).rotate(this.giros[i]).scale(this.tallas[i]);
			}
			this.empezada = true;
		}

		/** Dónde va una pieza respecto a los pies, ya con su tamaño. */
		public Matrix4f pieza(int cual, Matrix4f donde) {
			float[] c = Esqueleto.this.centro[cual];
			float d = Esqueleto.this.escala / 16;
			return donde.set(this.mundo[Esqueleto.this.cuelga[cual]]).translate(-c[0] * d, c[1] * d, -c[2] * d).scale(Esqueleto.this.escala);
		}
	}
}
