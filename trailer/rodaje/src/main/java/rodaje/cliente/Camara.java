package rodaje.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Recorrido de la cámara: puntos con su segundo y, entre ellos, una curva suave. */
public final class Camara {
	public static final class Vista {
		/** Si es la cámara de cine (true) o solo un temblor sobre los ojos del jugador. */
		public boolean libre = true;
		public double x, y, z;
		public float yaw, pitch, roll, fov;
	}

	/** t, y luego los valores. */
	private static final class Curva {
		final List<double[]> p = new ArrayList<>();

		double[] en(double t, boolean quieta) {
			int n = p.size();
			if (n == 1) {
				return p.getFirst().clone();
			}
			double t0 = p.getFirst()[0], t1 = p.getLast()[0];
			if (quieta) {
				t = Mth.clamp(t, t0, t1);
			}
			int i = 0;
			while (i < n - 2 && t > p.get(i + 1)[0]) {
				i++;
			}
			double[] a = p.get(i), b = p.get(i + 1);
			double h = b[0] - a[0], u = (t - a[0]) / h;
			double[] r = new double[a.length];
			r[0] = t;
			for (int k = 1; k < a.length; k++) {
				double ma = pendiente(i, k), mb = pendiente(i + 1, k);
				if (u < 0) {
					r[k] = a[k] + ma * (t - a[0]);
				} else if (u > 1) {
					r[k] = b[k] + mb * (t - b[0]);
				} else {
					double u2 = u * u, u3 = u2 * u;
					r[k] = (2 * u3 - 3 * u2 + 1) * a[k] + (u3 - 2 * u2 + u) * h * ma + (-2 * u3 + 3 * u2) * b[k] + (u3 - u2) * h * mb;
				}
			}
			return r;
		}

		private double pendiente(int i, int k) {
			int n = p.size();
			if (i > 0 && i < n - 1) {
				double[] a = p.get(i - 1), b = p.get(i), c = p.get(i + 1);
				double h1 = b[0] - a[0], h2 = c[0] - b[0], d1 = (b[k] - a[k]) / h1, d2 = (c[k] - b[k]) / h2;
				return (d1 * h2 + d2 * h1) / (h1 + h2);
			}
			// En los extremos, la pendiente que deja la curva sin frenazo.
			if (n == 2) {
				return (p.get(1)[k] - p.get(0)[k]) / (p.get(1)[0] - p.get(0)[0]);
			}
			int j = i == 0 ? 0 : n - 2;
			double d = (p.get(j + 1)[k] - p.get(j)[k]) / (p.get(j + 1)[0] - p.get(j)[0]);
			return 1.5 * d - 0.5 * pendiente(i == 0 ? 1 : n - 2, k);
		}
	}

	private final Curva sitio = new Curva();
	private final Curva giro = new Curva();
	private final Curva foco = new Curva();
	private final Curva lente = new Curva();
	private final double pulso;
	private final List<double[]> golpes = new ArrayList<>();
	private final String sigue;
	private final String apunta;
	private final com.google.gson.JsonArray turnos; // [[t, "A,B", alto], …]: a qué se apunta desde cada momento.
	private final double blando;
	private final double alto;
	private Vec3 centro, centroFoco;
	private double ultimo = Double.NaN;

	Camara(JsonObject o) {
		JsonArray l = o.getAsJsonArray("camara");
		double yaw = 0;
		for (JsonElement e : l) {
			JsonObject k = e.getAsJsonObject();
			double t = k.get("t").getAsDouble();
			if (k.has("p")) {
				sitio.p.add(num(t, k.getAsJsonArray("p"), 3));
			}
			if (k.has("mira")) {
				foco.p.add(num(t, k.getAsJsonArray("mira"), 3));
			}
			if (k.has("r")) {
				double[] r = num(t, k.getAsJsonArray("r"), 3);
				if (!giro.p.isEmpty()) {
					r[1] = yaw + Mth.wrapDegrees(r[1] - yaw);
				}
				yaw = r[1];
				giro.p.add(r);
			}
			if (k.has("fov")) {
				lente.p.add(new double[] {t, k.get("fov").getAsDouble()});
			}
		}
		if (lente.p.isEmpty()) {
			lente.p.add(new double[] {0, 70});
		}
		pulso = o.has("pulso") ? o.get("pulso").getAsDouble() : 0;
		if (o.has("golpes")) {
			for (JsonElement e : o.getAsJsonArray("golpes")) {
				golpes.add(num(0, e.getAsJsonArray(), 2));
			}
		}
		sigue = o.has("sigue") ? o.get("sigue").getAsString() : null;
		turnos = o.has("apunta") && o.get("apunta").isJsonArray() ? o.getAsJsonArray("apunta") : null;
		apunta = o.has("apunta") && turnos == null ? o.get("apunta").getAsString() : null;
		blando = o.has("blando") ? o.get("blando").getAsDouble() : 6;
		alto = o.has("alto") ? o.get("alto").getAsDouble() : 1.2;
	}

	private static double[] num(double t, JsonArray a, int n) {
		double[] r = new double[n + 1];
		r[0] = t;
		for (int i = 0; i < Math.min(n, a.size()); i++) {
			r[i + 1] = a.get(i).getAsDouble();
		}
		return r;
	}

	/** Punto medio de uno o varios actores («A,B»), en este instante. */
	private Vec3 medio(String nombres, float parcial) {
		Vec3 s = Vec3.ZERO;
		int n = 0;
		for (String x : nombres.split(",")) {
			Entity e = Director.entidad(x.trim());
			if (e != null) {
				s = s.add(e.getPosition(parcial));
				n++;
			}
		}
		return n == 0 ? null : s.scale(1.0 / n);
	}

	private static Vec3 acercar(Vec3 a, Vec3 b, double k) {
		return a == null ? b : b == null ? a : a.lerp(b, k);
	}

	/** t en segundos de vídeo. */
	Vista en(double t, float parcial) {
		Vista v = new Vista();
		double[] s = sitio.en(t, false);
		double dt = Double.isNaN(ultimo) ? 1e9 : Math.max(0, t - ultimo);
		ultimo = t;
		double k = 1 - Math.exp(-blando * dt);
		if (sigue != null) {
			centro = acercar(centro, medio(sigue, parcial), k);
		}
		Vec3 c = sigue != null && centro != null ? centro : Vec3.ZERO;
		v.x = c.x + s[1];
		v.y = c.y + s[2];
		v.z = c.z + s[3];
		Vec3 m = null;
		if (apunta != null) {
			centroFoco = acercar(centroFoco, medio(apunta, parcial), k);
			m = centroFoco == null ? null : centroFoco.add(0, alto, 0);
		}
		if (turnos != null) {
			JsonArray q = turnos.get(0).getAsJsonArray();
			for (JsonElement e : turnos) {
				if (e.getAsJsonArray().get(0).getAsDouble() <= t) {
					q = e.getAsJsonArray();
				}
			}
			Vec3 d = medio(q.get(1).getAsString(), parcial);
			centroFoco = acercar(centroFoco, d == null ? null : d.add(0, q.get(2).getAsDouble(), 0), k);
			m = centroFoco;
		}
		if (!foco.p.isEmpty()) {
			double[] f = foco.en(t, false);
			m = new Vec3(f[1], f[2], f[3]).add(m != null ? m : Vec3.ZERO);
		}
		double[] g = giro.p.isEmpty() ? new double[4] : giro.en(t, false);
		if (m != null) {
			double dx = m.x - v.x, dy = m.y - v.y, dz = m.z - v.z;
			v.yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)) + g[1]);
			v.pitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))) + g[2]);
		} else {
			v.yaw = (float) g[1];
			v.pitch = (float) g[2];
		}
		v.roll = (float) g[3];
		v.fov = (float) lente.en(t, true)[1];
		temblar(v, t);
		return v;
	}

	void temblar(Vista v, double t) {
		double f = pulso;
		for (double[] g : golpes) {
			double d = t - g[1];
			if (d >= 0 && d < 1) {
				f += g[2] * Math.exp(-7 * d);
			}
		}
		if (f > 0) {
			double w = f > pulso * 1.5 ? 9 : 1;
			v.yaw += (float) (f * onda(t * w, 1));
			v.pitch += (float) (f * 0.8 * onda(t * w, 2));
			v.roll += (float) (f * 0.6 * onda(t * w, 3));
		}
	}

	/** Movimiento irregular de una mano: varias ondas que no se repiten a la vez. */
	private static double onda(double t, int s) {
		return Math.sin(t * 1.7 + s * 2.1) * 0.5 + Math.sin(t * 2.9 + s * 4.7) * 0.3 + Math.sin(t * 5.3 + s * 1.3) * 0.2;
	}

	static Vec3 ojos(Minecraft mc, float parcial) {
		return mc.player.getEyePosition(parcial);
	}
}
