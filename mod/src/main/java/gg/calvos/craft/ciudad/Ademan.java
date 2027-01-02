package gg.calvos.craft.ciudad;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/**
 * Un gesto del cuerpo de un vecino: saludar, saltar, aplaudir… Son posturas con su segundo, y entre una y otra se pasa con suavidad.
 * Salen de herramientas/generar_ademanes.py, y de ahí también las de Bedrock. Con el modpack los dibuja el cliente (cliente/Ademanes); quién hace cuál y cuándo, en {@link Reaccion}.
 */
public final class Ademan {
	/** En segundos, lo que tarda en pasar de como estaba al gesto, y al revés. */
	private static final float ENTRA = 0.12F;
	private static final float[] NADA = {0, 0, 0};
	private static final List<Ademan> TODOS = leer();

	private String nombre;
	private float dura;
	private float[][] derecho, izquierdo, cabeza, tronco, raiz, piernas;
	/** Entre qué segundos da una vuelta entera. */
	private float[] vuelta;
	/** Para quien juega sin el modpack: cuándo mueve cada mano, 0 la derecha y 1 la izquierda, y entre qué segundos está agachado. */
	private float[][] golpes = {}, agacha = {};

	private Ademan() {
	}

	private static List<Ademan> leer() {
		try (InputStreamReader r = new InputStreamReader(Objects.requireNonNull(Ademan.class.getResourceAsStream("/calvoscraft/ademanes.json")), StandardCharsets.UTF_8)) {
			return List.of(new Gson().fromJson(r, Ademan[].class));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static int cual(String nombre) {
		for (int i = 0; i < TODOS.size(); i++) {
			if (TODOS.get(i).nombre.equals(nombre)) {
				return i;
			}
		}
		throw new IllegalArgumentException(nombre);
	}

	/** @return null si no lo hay: lo manda un servidor más nuevo */
	public static Ademan de(int cual) {
		return cual >= 0 && cual < TODOS.size() ? TODOS.get(cual) : null;
	}

	public float dura() {
		return this.dura;
	}

	float[][] golpes() {
		return this.golpes;
	}

	boolean agachado(float t) {
		for (float[] q : this.agacha) {
			if (t >= q[0] && t < q[1]) {
				return true;
			}
		}
		return false;
	}

	/** Cuánto manda el gesto sobre la postura de siempre, de 0 a 1. */
	public float peso(float t) {
		return Math.clamp(Math.min(t, this.dura - t) / ENTRA, 0, 1);
	}

	/** Los dos brazos, en grados; null si ese no se mueve. */
	public float[] derecho(float t) {
		return this.derecho == null ? null : en(this.derecho, t);
	}

	public float[] izquierdo(float t) {
		return this.izquierdo == null ? null : en(this.izquierdo, t);
	}

	/** Hacia abajo, hacia su derecha y ladeada, en grados, de más sobre adonde mira. */
	public float[] cabeza(float t) {
		return en(this.cabeza, t);
	}

	/** Los grados que se inclina hacia delante. */
	public float inclina(float t) {
		return en(this.tronco, t)[0];
	}

	/** Los grados que gira el cuerpo entero. */
	public float giro(float t) {
		float g = en(this.raiz, t)[0];
		return this.vuelta == null ? g : g + 360 * suave((t - this.vuelta[0]) / (this.vuelta[1] - this.vuelta[0]));
	}

	/** Lo que se levanta del suelo, en bloques. */
	public float sube(float t) {
		return en(this.raiz, t)[1] / 16;
	}

	/** Lo que se aparta hacia su derecha, en bloques. */
	public float lado(float t) {
		return en(this.raiz, t)[2] / 16;
	}

	/** Los grados que abre las piernas y los que adelanta la derecha. */
	public float[] piernas(float t) {
		return en(this.piernas, t);
	}

	private static float suave(float q) {
		float p = Math.clamp(q, 0, 1);
		return p * p * (3 - 2 * p);
	}

	private static float[] en(float[][] l, float t) {
		if (l == null) {
			return NADA;
		}
		float[] a = l[0];
		for (float[] b : l) {
			if (t < b[0]) {
				float q = suave((t - a[0]) / Math.max(b[0] - a[0], 1e-6F));
				return new float[] {a[1] + (b[1] - a[1]) * q, a[2] + (b[2] - a[2]) * q, a[3] + (b[3] - a[3]) * q};
			}
			a = b;
		}
		return new float[] {a[1], a[2], a[3]};
	}
}
