package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Pasa una skin de Bedrock a la forma de las de Java: una imagen de 64 × 64 con el cuerpo y una capa de encima.
 * La que ya tiene esa forma se deja igual. La de un personaje del creador, o la de un paquete con su propio modelo, trae además las piezas que lo forman:
 * se mira cada punto del cuerpo desde fuera y se apunta el color que se vería ahí. Lo que toca el cuerpo va en la primera capa, y lo que sobresale (pelo, gorros, gafas), en la segunda.
 */
public final class Horma {
	/** Lo que manda el juego de Bedrock al entrar. Lo escribe el jugador: aquí se desconfía de todo. */
	public record Original(byte[] puntos, int ancho, int alto, String partes, String modelo, boolean fina, List<Cara> caras) {
	}

	/** Un trozo que va en otra imagen: el rostro de los personajes del creador. @param parte con qué nombre lo busca el modelo */
	public record Cara(String parte, byte[] puntos, int ancho, int alto) {
	}

	/** @param png ya con la forma de Java, de 64 × 64 o, si la original es de más calidad, de 128 × 128 */
	public record Hecha(byte[] png, boolean fina) {
	}

	public static final String ROSTRO = "animated_face";
	private static final int LADO = 64, MAYOR = 512, PIEZAS = 6000;
	/** Hasta dónde se mira desde el cuerpo, en puntos: un sombrero alto sobresale bastante más que una manga. */
	private static final float LEJOS_CABEZA = 8, LEJOS = 5, PEGADO = 0.2F;

	/** Las partes del cuerpo de Java: desde dónde empieza, lo que mide y el sitio de sus dos capas en la imagen. */
	private enum Parte {
		CABEZA(-4, 24, -4, 8, 8, 8, 0, 0, 32, 0), TORSO(-4, 12, -2, 8, 12, 4, 16, 16, 16, 32),
		BRAZO_DERECHO(-8, 12, -2, 4, 12, 4, 40, 16, 40, 32), BRAZO_IZQUIERDO(4, 12, -2, 4, 12, 4, 32, 48, 48, 48),
		PIERNA_DERECHA(-3.9F, 0, -2, 4, 12, 4, 0, 16, 0, 32), PIERNA_IZQUIERDA(-0.1F, 0, -2, 4, 12, 4, 16, 48, 0, 48);

		static final Parte[] TODAS = values();
		final Caja caja;
		final int u, v, encimaU, encimaV;

		Parte(float x, float y, float z, int w, int h, int d, int u, int v, int encimaU, int encimaV) {
			this.caja = new Caja(x, y, z, w, h, d);
			this.u = u;
			this.v = v;
			this.encimaU = encimaU;
			this.encimaV = encimaV;
		}

		static Parte de(String hueso) {
			return switch (hueso) {
				case "head", "hat", "helmet" -> CABEZA;
				case "body", "jacket", "waist" -> TORSO;
				case "rightarm", "rightsleeve" -> BRAZO_DERECHO;
				case "leftarm", "leftsleeve" -> BRAZO_IZQUIERDO;
				case "rightleg", "rightpants" -> PIERNA_DERECHA;
				case "leftleg", "leftpants" -> PIERNA_IZQUIERDA;
				default -> null;
			};
		}

		Caja caja(boolean fina) {
			return !fina || this != BRAZO_DERECHO && this != BRAZO_IZQUIERDO ? this.caja : new Caja(this == BRAZO_DERECHO ? -7 : 4, this.caja.y, this.caja.z, 3, 12, 4);
		}
	}

	private record Caja(float x, float y, float z, float w, float h, float d) {
		boolean casi(Caja c) {
			return Math.abs(this.w - c.w) < 1.1F && Math.abs(this.h - c.h) < 1.1F && Math.abs(this.d - c.d) < 1.1F && Math.abs(this.x - c.x) < 1.1F && Math.abs(this.y - c.y) < 1.1F && Math.abs(this.z - c.z) < 1.1F;
		}
	}

	/** Las caras de una caja, como van en la imagen: columna, fila y medidas, a partir de lo que mide la caja. */
	private enum Lado {
		DERECHO, FRENTE, IZQUIERDO, ESPALDA, ARRIBA, ABAJO;

		static final Lado[] TODOS = values();

		float[] sitio(float w, float h, float d) {
			return switch (this) {
				case DERECHO -> new float[] {0, d, d, h};
				case FRENTE -> new float[] {d, d, w, h};
				case IZQUIERDO -> new float[] {d + w, d, d, h};
				case ESPALDA -> new float[] {2 * d + w, d, w, h};
				case ARRIBA -> new float[] {d, 0, w, d};
				case ABAJO -> new float[] {d + w, 0, w, d};
			};
		}

		/** El punto de esa cara que está a s del borde izquierdo de su dibujo y a t del de arriba, de 0 a 1. */
		float[] punto(Caja c, float s, float t) {
			return switch (this) {
				case DERECHO -> new float[] {c.x, c.y + c.h * (1 - t), c.z + c.d * (1 - s)};
				case FRENTE -> new float[] {c.x + c.w * s, c.y + c.h * (1 - t), c.z};
				case IZQUIERDO -> new float[] {c.x + c.w, c.y + c.h * (1 - t), c.z + c.d * s};
				case ESPALDA -> new float[] {c.x + c.w * (1 - s), c.y + c.h * (1 - t), c.z + c.d};
				case ARRIBA -> new float[] {c.x + c.w * s, c.y + c.h, c.z + c.d * (1 - t)};
				case ABAJO -> new float[] {c.x + c.w * s, c.y, c.z + c.d * (1 - t)};
			};
		}

		/** Hacia dónde mira. */
		float[] afuera() {
			return switch (this) {
				case DERECHO -> new float[] {-1, 0, 0};
				case FRENTE -> new float[] {0, 0, -1};
				case IZQUIERDO -> new float[] {1, 0, 0};
				case ESPALDA -> new float[] {0, 0, 1};
				case ARRIBA -> new float[] {0, 1, 0};
				case ABAJO -> new float[] {0, -1, 0};
			};
		}
	}

	private record Imagen(byte[] puntos, int ancho, int alto) {
		/** El color de ese punto, de 0 a 1, o transparente si se sale. */
		int en(float u, float v) {
			int x = (int) Math.floor(u * this.ancho), y = (int) Math.floor(v * this.alto);
			return x < 0 || y < 0 || x >= this.ancho || y >= this.alto ? 0 : this.punto(x, y);
		}

		int punto(int x, int y) {
			int i = (y * this.ancho + x) * 4;
			return (this.puntos[i + 3] & 255) << 24 | (this.puntos[i] & 255) << 16 | (this.puntos[i + 1] & 255) << 8 | this.puntos[i + 2] & 255;
		}
	}

	/** Un triángulo del modelo, con el sitio de cada esquina en su imagen, de 0 a 1. @param cuerpo si es del propio cuerpo, y no algo que lleva puesto */
	private record Pieza(Imagen imagen, boolean cuerpo, float[][] p, float[][] uv) {
	}

	private record Hueso(String nombre, String padre, float[] eje, float[] giro, JsonObject datos) {
	}

	private final Map<Parte, List<Pieza>> piezas = new EnumMap<>(Parte.class);
	private final Map<Parte, Caja> cajas = new EnumMap<>(Parte.class);
	private int cuantas;
	/** Si el hueso que se está leyendo es del propio cuerpo. */
	private boolean cuerpo;
	/** Cuántos puntos de la imagen caben en uno del cuerpo. */
	private float detalle;

	private Horma() {
	}

	/** @return la skin, o null si lo que manda no se entiende o no es una skin */
	public static Hecha de(Original o) {
		if (!vale(o.puntos, o.ancho, o.alto)) {
			return null;
		}
		Imagen i = new Imagen(o.puntos, o.ancho, o.alto);
		String modelo = nombre(o.partes, "default");
		boolean fina = o.fina || modelo.toLowerCase(Locale.ROOT).contains("slim");
		boolean deSiempre = modelo.isEmpty() || modelo.toLowerCase(Locale.ROOT).startsWith("geometry.humanoid");
		Horma h = new Horma();
		if (!deSiempre) {
			if (o.caras.isEmpty() && !nombre(o.partes, ROSTRO).isEmpty()) {
				return null; // Le falta el rostro: se vería una cabeza lisa.
			}
			h.montar(o.modelo, modelo, i);
			for (Cara c : o.caras) {
				if (vale(c.puntos, c.ancho, c.alto)) {
					h.montar(o.modelo, nombre(o.partes, c.parte), new Imagen(c.puntos, c.ancho, c.alto));
				}
			}
		}
		if (h.piezas.containsKey(Parte.CABEZA) || h.piezas.containsKey(Parte.TORSO)) {
			Caja brazo = h.cajas.get(Parte.BRAZO_DERECHO);
			return new Hecha(png(h.vaciar(brazo == null ? fina : brazo.w < 3.5F)), brazo == null ? fina : brazo.w < 3.5F);
		}
		return (deSiempre || o.ancho <= 128) && (o.ancho == o.alto || o.ancho == 2 * o.alto) ? new Hecha(png(igual(i, fina)), fina) : null;
	}

	private static boolean vale(byte[] puntos, int ancho, int alto) {
		return puntos != null && ancho >= 32 && alto >= 32 && ancho <= MAYOR && alto <= MAYOR && puntos.length == ancho * alto * 4;
	}

	private static String nombre(String partes, String cual) {
		try {
			return JsonParser.parseString(partes).getAsJsonObject().getAsJsonObject("geometry").get(cual).getAsString();
		} catch (RuntimeException e) { // Sin modelo propio.
			return "";
		}
	}

	// --- La que ya tiene la forma de Java ---------------------------------------------------------------------------

	private static BufferedImage igual(Imagen i, boolean fina) {
		int lado = i.ancho >= 128 ? 128 : LADO, k = lado / LADO;
		BufferedImage s = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < lado * i.alto / i.ancho; y++) {
			for (int x = 0; x < lado; x++) {
				s.setRGB(x, y, i.en((x + .5F) / lado, (y + .5F) * i.ancho / lado / i.alto));
			}
		}
		if (i.alto < i.ancho) { // Las antiguas solo traen un brazo y una pierna: el otro es el mismo, del revés.
			for (Lado l : Lado.TODOS) {
				alReves(s, k, l, Parte.BRAZO_DERECHO, Parte.BRAZO_IZQUIERDO);
				alReves(s, k, l, Parte.PIERNA_DERECHA, Parte.PIERNA_IZQUIERDA);
			}
			sinFondo(s, k);
		}
		for (Parte p : Parte.TODAS) {
			tapar(s, k, p, p.caja(fina));
		}
		return s;
	}

	private static void alReves(BufferedImage s, int k, Lado l, Parte de, Parte a) {
		Lado otro = l == Lado.DERECHO ? Lado.IZQUIERDO : l == Lado.IZQUIERDO ? Lado.DERECHO : l;
		float[] d = l.sitio(4, 12, 4), h = otro.sitio(4, 12, 4);
		for (int y = 0; y < d[3] * k; y++) {
			for (int x = 0; x < d[2] * k; x++) {
				s.setRGB((int) (a.u + h[0] + h[2]) * k - 1 - x, (int) (a.v + h[1]) * k + y, s.getRGB((int) (de.u + d[0]) * k + x, (int) (de.v + d[1]) * k + y));
			}
		}
	}

	/** Las más antiguas rellenan de un color la zona del gorro: sin nada transparente en ella, no es un gorro. Así lo hace también Minecraft. */
	private static void sinFondo(BufferedImage s, int k) {
		for (int y = 0; y < 16 * k; y++) {
			for (int x = 32 * k; x < 64 * k; x++) {
				if (s.getRGB(x, y) >>> 24 < 128) {
					return;
				}
			}
		}
		for (int y = 0; y < 16 * k; y++) {
			for (int x = 32 * k; x < 64 * k; x++) {
				s.setRGB(x, y, 0);
			}
		}
	}

	/** El cuerpo no puede tener agujeros. */
	private static void tapar(BufferedImage s, int k, Parte p, Caja caja) {
		for (Lado l : Lado.TODOS) {
			float[] r = l.sitio(caja.w, caja.h, caja.d);
			for (int y = Math.round(p.v + r[1]) * k; y < Math.round(p.v + r[1] + r[3]) * k; y++) {
				for (int x = Math.round(p.u + r[0]) * k; x < Math.round(p.u + r[0] + r[2]) * k; x++) {
					s.setRGB(x, y, 0xFF000000 | s.getRGB(x, y));
				}
			}
		}
	}

	// --- La que trae su modelo ---------------------------------------------------------------------------------------

	private void montar(String modelo, String cual, Imagen imagen) {
		if (modelo == null || cual.isEmpty()) {
			return;
		}
		JsonElement raiz = JsonParser.parseString(modelo);
		if (!raiz.isJsonObject()) {
			return;
		}
		JsonArray huesos = null;
		float ancho = LADO, alto = LADO;
		if (raiz.getAsJsonObject().get("minecraft:geometry") instanceof JsonArray todos) {
			for (JsonElement e : todos) {
				JsonObject d = e.getAsJsonObject().getAsJsonObject("description");
				if (d.get("identifier").getAsString().equals(cual)) {
					huesos = e.getAsJsonObject().getAsJsonArray("bones");
					ancho = numero(d, "texture_width", LADO);
					alto = numero(d, "texture_height", LADO);
				}
			}
		} else { // La forma antigua, con el nombre del modelo delante y, a veces, el de aquel del que parte.
			for (var e : raiz.getAsJsonObject().entrySet()) {
				if (e.getKey().split(":")[0].equals(cual) && e.getValue() instanceof JsonObject d) {
					huesos = d.getAsJsonArray("bones");
					ancho = numero(d, "texturewidth", LADO);
					alto = numero(d, "textureheight", LADO);
				}
			}
		}
		if (huesos == null) {
			return;
		}
		Map<String, Hueso> porNombre = new HashMap<>();
		for (JsonElement e : huesos) {
			JsonObject h = e.getAsJsonObject();
			String nombre = texto(h, "name");
			porNombre.put(nombre, new Hueso(nombre, texto(h, "parent"), tres(h, "pivot"), h.has("rotation") ? tres(h, "rotation") : null, h));
		}
		for (Hueso h : porNombre.values()) {
			this.hueso(h, porNombre, imagen, ancho, alto);
		}
	}

	private void hueso(Hueso h, Map<String, Hueso> todos, Imagen imagen, float ancho, float alto) {
		Parte parte = null;
		List<Hueso> cadena = new ArrayList<>();
		for (Hueso x = h; x != null && cadena.size() < 32; x = todos.get(x.padre)) {
			if (x.nombre.equals("cape") || x.nombre.equals("elytra")) {
				return;
			}
			parte = parte == null ? Parte.de(x.nombre) : parte;
			cadena.add(x);
		}
		if (parte == null) {
			return;
		}
		List<Pieza> suyas = this.piezas.computeIfAbsent(parte, p -> new ArrayList<>());
		int desde = suyas.size();
		this.cuerpo = List.of("head", "body", "rightarm", "leftarm", "rightleg", "leftleg").contains(h.nombre);
		Caja mayor = null;
		if (h.datos.get("cubes") instanceof JsonArray cubos) {
			for (JsonElement e : cubos) {
				JsonObject c = e.getAsJsonObject();
				float[] o = tres(c, "origin"), m = tres(c, "size");
				Caja caja = new Caja(o[0], o[1], o[2], m[0], m[1], m[2]);
				mayor = mayor == null || m[0] * m[1] * m[2] > mayor.w * mayor.h * mayor.d ? caja : mayor;
				this.cubo(suyas, c, caja, h.datos, imagen, ancho, alto);
			}
		}
		if (h.datos.get("poly_mesh") instanceof JsonObject malla) {
			Caja c = this.malla(suyas, malla, imagen, ancho, alto);
			mayor = mayor == null ? c : mayor;
		}
		if (this.cuerpo && mayor != null) {
			// Si la pieza del cuerpo no mide como la de Java, la skin se estira sobre ella; con adornos en la misma malla no se sabe cuánto mide, y vale la de siempre.
			boolean deCubo = h.datos.has("cubes");
			if (deCubo ? mayor.w > 1 && mayor.h > 1 && mayor.d > 1 : mayor.casi(parte.caja) || mayor.casi(parte.caja(true))) {
				this.cajas.put(parte, mayor);
			}
		}
		for (Hueso x : cadena) {
			if (x.giro != null) {
				suyas.subList(desde, suyas.size()).forEach(p -> girar(p.p, x.eje, x.giro));
			}
		}
	}

	private void cubo(List<Pieza> a, JsonObject c, Caja caja, JsonObject hueso, Imagen imagen, float ancho, float alto) {
		float gordo = c.has("inflate") ? numero(c, "inflate", 0) : numero(hueso, "inflate", 0);
		boolean espejo = c.has("mirror") ? c.get("mirror").getAsBoolean() : hueso.has("mirror") && hueso.get("mirror").getAsBoolean();
		Caja g = new Caja(caja.x - gordo, caja.y - gordo, caja.z - gordo, caja.w + 2 * gordo, caja.h + 2 * gordo, caja.d + 2 * gordo);
		for (Lado l : Lado.TODOS) {
			float u, v, w, h;
			if (c.get("uv") instanceof JsonObject porCara) {
				if (!(porCara.get(List.of("east", "north", "west", "south", "up", "down").get(l.ordinal())) instanceof JsonObject suyo) || !(suyo.get("uv") instanceof JsonArray en)) {
					continue;
				}
				float[] r = l.sitio(caja.w, caja.h, caja.d);
				JsonArray mide = suyo.get("uv_size") instanceof JsonArray x ? x : null;
				u = en.get(0).getAsFloat();
				v = en.get(1).getAsFloat();
				w = mide == null ? r[2] : mide.get(0).getAsFloat();
				h = mide == null ? r[3] : mide.get(1).getAsFloat();
			} else {
				float[] r = (espejo && l == Lado.DERECHO ? Lado.IZQUIERDO : espejo && l == Lado.IZQUIERDO ? Lado.DERECHO : l).sitio((float) Math.floor(caja.w), (float) Math.floor(caja.h), (float) Math.floor(caja.d));
				JsonArray en = c.get("uv") instanceof JsonArray x ? x : null;
				u = r[0] + (en == null ? 0 : en.get(0).getAsFloat());
				v = r[1] + (en == null ? 0 : en.get(1).getAsFloat());
				w = r[2];
				h = r[3];
				if (espejo) {
					u += w;
					w = -w;
				}
			}
			float[][] p = {l.punto(g, 0, 0), l.punto(g, 1, 0), l.punto(g, 1, 1), l.punto(g, 0, 1)};
			if (c.has("rotation")) {
				girar(p, c.has("pivot") ? tres(c, "pivot") : new float[3], tres(c, "rotation"));
			}
			float u0 = u / ancho, v0 = v / alto, u1 = (u + w) / ancho, v1 = (v + h) / alto;
			this.cara(a, imagen, p, new float[][] {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}});
		}
	}

	/** @return la caja en la que cabe */
	private Caja malla(List<Pieza> a, JsonObject m, Imagen imagen, float ancho, float alto) {
		boolean deCeroAUno = m.has("normalized_uvs") && m.get("normalized_uvs").getAsBoolean();
		JsonArray sitios = m.getAsJsonArray("positions"), uvs = m.getAsJsonArray("uvs");
		float[] menor = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, mayor = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		float[][] puntos = new float[sitios.size()][];
		for (int i = 0; i < puntos.length; i++) {
			puntos[i] = tres(sitios.get(i).getAsJsonArray());
			for (int e = 0; e < 3; e++) {
				menor[e] = Math.min(menor[e], puntos[i][e]);
				mayor[e] = Math.max(mayor[e], puntos[i][e]);
			}
		}
		if (m.get("polys") instanceof JsonArray caras) {
			for (JsonElement e : caras) {
				JsonArray cara = e.getAsJsonArray();
				int n = Math.min(4, cara.size());
				float[][] p = new float[n][], uv = new float[n][];
				for (int i = 0; i < n; i++) {
					JsonArray esquina = cara.get(i).getAsJsonArray(), t = uvs.get(esquina.get(2).getAsInt()).getAsJsonArray();
					p[i] = puntos[esquina.get(0).getAsInt()].clone();
					// En las mallas, la imagen se mide desde abajo.
					uv[i] = new float[] {t.get(0).getAsFloat() / (deCeroAUno ? 1 : ancho), 1 - t.get(1).getAsFloat() / (deCeroAUno ? 1 : alto)};
				}
				if (n >= 3) {
					this.cara(a, imagen, p, uv);
				}
			}
		}
		return new Caja(menor[0], menor[1], menor[2], mayor[0] - menor[0], mayor[1] - menor[1], mayor[2] - menor[2]);
	}

	private void cara(List<Pieza> a, Imagen imagen, float[][] p, float[][] uv) {
		for (int i = 2; i < p.length && this.cuantas++ < PIEZAS; i++) {
			a.add(new Pieza(imagen, this.cuerpo, new float[][] {p[0].clone(), p[i - 1].clone(), p[i].clone()}, new float[][] {uv[0], uv[i - 1], uv[i]}));
		}
		double largo = Math.hypot(Math.hypot(p[1][0] - p[0][0], p[1][1] - p[0][1]), p[1][2] - p[0][2]);
		if (largo > 2) {
			this.detalle = Math.max(this.detalle, (float) (Math.hypot((uv[1][0] - uv[0][0]) * imagen.ancho, (uv[1][1] - uv[0][1]) * imagen.alto) / largo));
		}
	}

	/** Como gira Bedrock: primero la X, después la Y y al final la Z, en grados. */
	private static void girar(float[][] puntos, float[] eje, float[] grados) {
		double a = Math.toRadians(-grados[0]), b = Math.toRadians(grados[1]), c = Math.toRadians(-grados[2]);
		for (float[] p : puntos) {
			double x = p[0] - eje[0], y = p[1] - eje[1], z = p[2] - eje[2];
			double y1 = y * Math.cos(a) - z * Math.sin(a), z1 = y * Math.sin(a) + z * Math.cos(a);
			double x2 = x * Math.cos(b) + z1 * Math.sin(b), z2 = -x * Math.sin(b) + z1 * Math.cos(b);
			p[0] = (float) (x2 * Math.cos(c) - y1 * Math.sin(c)) + eje[0];
			p[1] = (float) (x2 * Math.sin(c) + y1 * Math.cos(c)) + eje[1];
			p[2] = (float) z2 + eje[2];
		}
	}

	// --- Verla desde fuera -------------------------------------------------------------------------------------------

	private BufferedImage vaciar(boolean fina) {
		int k = this.detalle > 1.3F ? 2 : 1;
		BufferedImage s = new BufferedImage(LADO * k, LADO * k, BufferedImage.TYPE_INT_ARGB);
		for (Parte p : Parte.TODAS) {
			List<Pieza> suyas = this.piezas.getOrDefault(p, List.of());
			Caja mide = p.caja(fina), real = this.cajas.getOrDefault(p, mide);
			long r = 0, g = 0, b = 0, n = 0;
			List<int[]> faltan = new ArrayList<>();
			for (Lado l : Lado.TODOS) {
				float[] sitio = l.sitio(mide.w, mide.h, mide.d), hacia = l.afuera();
				int ancho = Math.round(sitio[2] * k), alto = Math.round(sitio[3] * k);
				for (int y = 0; y < alto; y++) {
					for (int x = 0; x < ancho; x++) {
						int[] capas = mirar(suyas, l.punto(real, (x + .5F) / ancho, (y + .5F) / alto), hacia, p == Parte.CABEZA ? LEJOS_CABEZA : LEJOS);
						int cx = Math.round(sitio[0] * k) + x, cy = Math.round(sitio[1] * k) + y;
						s.setRGB(p.encimaU * k + cx, p.encimaV * k + cy, capas[1]);
						if (capas[0] == 0) {
							faltan.add(new int[] {p.u * k + cx, p.v * k + cy});
							continue;
						}
						s.setRGB(p.u * k + cx, p.v * k + cy, capas[0]);
						r += capas[0] >> 16 & 255;
						g += capas[0] >> 8 & 255;
						b += capas[0] & 255;
						n++;
					}
				}
			}
			int media = n == 0 ? 0xFF000000 : 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
			faltan.forEach(x -> s.setRGB(x[0], x[1], media));
		}
		return s;
	}

	/** Lo que se ve al mirar ese punto del cuerpo desde fuera: el color de la piel, o 0 si no hay, y el de lo que lleva encima. */
	private static int[] mirar(List<Pieza> piezas, float[] desde, float[] hacia, float lejos) {
		float[][] vistos = new float[8][];
		int n = 0;
		for (Pieza z : piezas) {
			float[] h = corte(z, desde, hacia);
			if (h == null || h[0] < -PEGADO || h[0] > lejos) {
				continue;
			}
			int c = z.imagen.en(h[1], h[2]);
			if (c >>> 24 > 12) {
				if (n == vistos.length) {
					vistos = Arrays.copyOf(vistos, 2 * n);
				}
				vistos[n++] = new float[] {h[0], c >>> 24, c >> 16 & 255, c >> 8 & 255, c & 255, z.cuerpo ? 1 : 0};
			}
		}
		Arrays.sort(vistos, 0, n, (a, b) -> Float.compare(a[0], b[0]));
		int cuerpo = 0, encima = 0;
		for (int i = 0; i < n; i++) {
			if (vistos[i][5] == 1 && vistos[i][0] <= PEGADO) {
				cuerpo = mezcla(cuerpo, vistos[i]);
			} else {
				encima = mezcla(encima, vistos[i]);
			}
		}
		if (cuerpo == 0 && encima >>> 24 > 200) { // Solo lo tapa la pieza de encima: que también esté debajo, por si se quita la segunda capa.
			cuerpo = encima;
		}
		return new int[] {cuerpo == 0 ? 0 : 0xFF000000 | cuerpo, encima};
	}

	private static int mezcla(int debajo, float[] c) {
		float a = c[1] / 255, b = (debajo >>> 24) / 255F * (1 - a), t = a + b;
		int r = Math.round((c[2] * a + (debajo >> 16 & 255) * b) / t), g = Math.round((c[3] * a + (debajo >> 8 & 255) * b) / t), z = Math.round((c[4] * a + (debajo & 255) * b) / t);
		return Math.round(t * 255) << 24 | r << 16 | g << 8 | z;
	}

	/** Dónde corta esa pieza la mirada: a qué distancia y en qué punto de la imagen, o null si no la toca. */
	private static float[] corte(Pieza z, float[] o, float[] d) {
		float[] a = z.p[0], b = z.p[1], c = z.p[2];
		float bx = b[0] - a[0], by = b[1] - a[1], bz = b[2] - a[2], cx = c[0] - a[0], cy = c[1] - a[1], cz = c[2] - a[2];
		float px = d[1] * cz - d[2] * cy, py = d[2] * cx - d[0] * cz, pz = d[0] * cy - d[1] * cx, det = bx * px + by * py + bz * pz;
		if (!(Math.abs(det) > 1e-6F)) {
			return null;
		}
		float tx = o[0] - a[0], ty = o[1] - a[1], tz = o[2] - a[2], u = (tx * px + ty * py + tz * pz) / det;
		float qx = ty * bz - tz * by, qy = tz * bx - tx * bz, qz = tx * by - ty * bx, v = (d[0] * qx + d[1] * qy + d[2] * qz) / det;
		if (!(u >= -1e-4F && v >= -1e-4F && u + v <= 1.0001F)) {
			return null;
		}
		return new float[] {(cx * qx + cy * qy + cz * qz) / det, z.uv[0][0] + u * (z.uv[1][0] - z.uv[0][0]) + v * (z.uv[2][0] - z.uv[0][0]), z.uv[0][1] + u * (z.uv[1][1] - z.uv[0][1]) + v * (z.uv[2][1] - z.uv[0][1])};
	}

	// --- Lectura -----------------------------------------------------------------------------------------------------

	private static String texto(JsonObject o, String campo) {
		return o.has(campo) ? o.get(campo).getAsString().toLowerCase(Locale.ROOT) : "";
	}

	private static float numero(JsonObject o, String campo, float si) {
		return o.has(campo) ? o.get(campo).getAsFloat() : si;
	}

	private static float[] tres(JsonObject o, String campo) {
		return o.get(campo) instanceof JsonArray a ? tres(a) : new float[3];
	}

	private static float[] tres(JsonArray a) {
		return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
	}

	private static byte[] png(BufferedImage i) {
		try {
			ImageIO.setUseCache(false);
			ByteArrayOutputStream b = new ByteArrayOutputStream();
			ImageIO.write(i, "png", b);
			return b.toByteArray();
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
