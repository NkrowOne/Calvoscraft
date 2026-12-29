package rodaje.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** Un plano por rodar: su guion, su cámara y la cuenta de los fotogramas. */
final class Toma {
	final String id;
	final JsonObject o;
	final Camara camara;
	final double dura, antes, fps, obturador, desde, hasta;
	final int muestras;
	final boolean primera;
	/** Segundos de juego que han pasado en cada milésima de vídeo: con esto se hace la cámara lenta. */
	private final double[] juego;
	int previos, fotogramas;

	Toma(String id, JsonObject o, double fps, int muestras, double obturador, double desde, double hasta) {
		this.id = id;
		this.o = o;
		this.fps = fps;
		this.muestras = muestras;
		this.obturador = obturador;
		dura = o.get("dura").getAsDouble();
		antes = o.has("antes") ? o.get("antes").getAsDouble() : 1;
		primera = o.has("jugador") && !o.has("camara");
		camara = o.has("camara") ? new Camara(o) : null;
		this.desde = Math.max(0, desde);
		this.hasta = Math.min(dura, hasta);
		List<double[]> v = new ArrayList<>();
		if (o.has("velocidad")) {
			for (JsonElement e : o.getAsJsonArray("velocidad")) {
				JsonArray a = e.getAsJsonArray();
				v.add(new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble()});
			}
		} else {
			v.add(new double[] {0, 1});
		}
		int n = (int) Math.ceil(dura * 1000) + 2;
		juego = new double[n + 1];
		for (int i = 0; i < n; i++) {
			juego[i + 1] = juego[i] + velocidad(v, (i + 0.5) / 1000) / 1000;
		}
		previos = (int) Math.round((antes + this.desde) * 20);
		fotogramas = (int) Math.round((this.hasta - this.desde) * fps);
	}

	private static double velocidad(List<double[]> v, double t) {
		if (t <= v.getFirst()[0]) {
			return v.getFirst()[1];
		}
		for (int i = 0; i < v.size() - 1; i++) {
			double[] a = v.get(i), b = v.get(i + 1);
			if (t < b[0]) {
				double u = (t - a[0]) / (b[0] - a[0]);
				u = u * u * (3 - 2 * u);
				return a[1] * Math.pow(b[1] / a[1], u);
			}
		}
		return v.getLast()[1];
	}

	double juego(double video) {
		if (video <= 0) {
			return video;
		}
		double x = Math.min(video * 1000, juego.length - 2);
		int i = (int) x;
		return juego[i] + (juego[i + 1] - juego[i]) * (x - i);
	}

	int total() {
		return previos + fotogramas * muestras;
	}

	/** Segundo de vídeo de la imagen número n, contando las de antes de empezar a grabar. */
	double video(int n) {
		if (n < previos) {
			return -antes + n / 20.0;
		}
		n -= previos;
		return desde + (n / muestras + obturador * (n % muestras) / muestras) / fps;
	}
}
