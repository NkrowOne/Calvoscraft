package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;

/**
 * Las oleadas del patio: qué criaturas trae cada una, cuándo empieza y cuándo se da por superada.
 * Las comparten el Rey Creeper ({@link Fortaleza}), que baja después de la quinta, y {@link Guardia}, en la que siguen llegando hasta que caen todos.
 */
abstract class Oleadas extends Patio {
	static final int OLEADAS = 5;
	private static final String[] FRASES = {
		"%s ha caído con honor. Con poco, pero con honor.", "%s se ha llevado una paliza de la hostia.", "A %s le han dejado el culo como un bebedero de patos.",
		"%s dijo «yo voy delante». Y fue.", "%s descansa en la muralla. Y en trocitos.", "%s ha parado el golpe con los dientes."
	};
	private static final String[] AVISAN = {"&fZombis por las puertas", "&fHay arqueros: usa el escudo", "&fArañas: saltan desde lejos", "&fNo dejes que se te peguen", "&fLa guardia real"};

	/** Lo que trae cada oleada, repetido según lo a menudo que sale. */
	private static final List<List<Clase>> MEZCLA = List.of(
		List.of(Clase.ZOMBI),
		List.of(Clase.ZOMBI, Clase.ZOMBI, Clase.ZOMBI, Clase.ESQUELETO, Clase.ESQUELETO),
		List.of(Clase.ZOMBI, Clase.ZOMBI, Clase.ESQUELETO, Clase.ARANA, Clase.ARANA),
		List.of(Clase.MOMIA, Clase.MOMIA, Clase.ESQUELETO, Clase.ARANA, Clase.CREEPER, Clase.CREEPER),
		List.of(Clase.GUARDIA, Clase.GUARDIA, Clase.VERDUGO, Clase.ESQUELETO, Clase.CREEPER)
	);

	/** Si hay una oleada en marcha; si no, es la pausa antes de la siguiente. */
	private boolean atacan;
	/** Cuándo empezó la oleada o la pausa. */
	private int entra = 1;
	private int deLaOleada;
	int oleada, superadas;

	Oleadas(Tipo tipo, ServerLevel nivel) {
		super(tipo, nivel);
	}

	// --- Lo que pone cada una -----------------------------------------------------------------------------

	/** Si después de esa pausa viene otra oleada. */
	abstract boolean sigue();

	/** Ha acabado la pausa y ya no hay más oleadas. */
	void sinOleadas() {
	}

	/** Lo que se espera a que acaben con una oleada antes de mandar la siguiente. */
	abstract int aguanta();

	/** Las criaturas de esa oleada, sin contar al capitán: más en cada una y con cada jugador. */
	int cuantas(int w) {
		return 2 + w + (int) Math.round(this.son * (0.9 + 0.35 * w));
	}

	List<Clase> mezcla(int w) {
		return MEZCLA.get(w - 1);
	}

	int capitanes(int w) {
		return w == OLEADAS ? 1 + this.son / 8 : 0;
	}

	/** Lo que se lee al empezar esa oleada, debajo de su número. */
	String avisa(int w) {
		return AVISAN[w - 1];
	}

	/** Lo que se lee al superarla. */
	abstract String superada();

	// --- El orden -----------------------------------------------------------------------------------------

	/** Cada tic, mientras haya oleadas. */
	void oleadas() {
		int va = this.t - this.entra;
		if (!this.atacan) {
			if (va >= PAUSA) {
				if (this.sigue()) {
					this.empezarOleada();
				} else {
					this.sinOleadas();
				}
			}
			return;
		}
		if (va % 18 == 0) {
			this.soltar(1 + this.son / 7);
		}
		if (this.cola.isEmpty() && this.tropa.isEmpty() || va > this.aguanta()) {
			this.acabarOleada();
		} else if (va > 20 * 20 && this.cola.isEmpty() && this.tropa.size() <= 3 && va % 20 == 0) {
			this.tropa.forEach(m -> m.setGlowingTag(true)); // Que no haya que buscar al último.
		}
	}

	private void pasar(boolean atacan) {
		this.atacan = atacan;
		this.entra = this.t;
	}

	void empezarOleada() {
		this.oleada++;
		int w = this.oleada, n = this.cuantas(w);
		List<Clase> de = this.mezcla(w), l = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			l.add(i < de.size() ? de.get(i) : this.una(de));
		}
		Collections.shuffle(l, new java.util.Random(this.azar.nextLong()));
		this.cola.addAll(l);
		for (int i = 0; i < this.capitanes(w); i++) {
			this.cola.addLast(Clase.CAPITAN);
		}
		this.deLaOleada = this.cola.size() + this.tropa.size();
		// La primera, por los lados; desde la segunda, también por la espalda.
		this.rejas.get(1).abierta = this.rejas.get(3).abierta = true;
		this.rejas.get(2).abierta = w > 1;
		this.dentro().forEach(p -> Juegos.titulo(p.j, "&e&lOleada " + w, this.avisa(w), 5, 35, 10));
		this.suena(SoundEvents.RAID_HORN.value(), 1);
		this.pasar(true);
	}

	void acabarOleada() {
		this.superadas = this.oleada;
		if (this.tropa.isEmpty()) {
			for (int i = 1; i < 4; i++) {
				this.rejas.get(i).abierta = false;
			}
		}
		this.volver();
		this.vivos().forEach(p -> p.j.heal(8));
		this.avisar(this.superada(), PAUSA);
		this.suena(SoundEvents.PLAYER_LEVELUP, 1);
		this.pasar(false);
	}

	// --- Reglas -------------------------------------------------------------------------------------------

	@Override
	int superadas() {
		return this.superadas;
	}

	@Override
	int dureza() {
		return this.oleada;
	}

	@Override
	void golpe(Jugador a, Jugador v) {
	}

	@Override
	String frase(Jugador p) {
		return this.elegir(p, FRASES, new String[0]);
	}

	@Override
	String linea(Jugador p) {
		return p.vivo || !p.juega ? super.linea(p) : "&fVuelves en cuanto acaben con la oleada";
	}

	/** «Habéis superado 3 oleadas. », o nada. */
	String lasSuperadas(int n) {
		return this.superadas == 0 ? "" : (n == 1 ? "Has superado " : "Habéis superado ") + this.superadas + (this.superadas == 1 ? " oleada. " : " oleadas. ");
	}

	@Override
	String barra() {
		int n = this.cola.size() + this.tropa.size();
		return !this.atacan ? "&fViene la oleada " + (this.oleada + 1)
			: "&eOleada " + this.oleada + (this.oleada > OLEADAS ? "" : " de " + OLEADAS) + " &7· &f" + (n == 1 ? "Queda 1 enemigo" : "Quedan " + n + " enemigos");
	}

	boolean atacan() {
		return this.atacan;
	}

	@Override
	float queda() {
		return this.atacan ? (float) (this.cola.size() + this.tropa.size()) / Math.max(1, this.deLaOleada) : 1;
	}

	@Override
	void recoger() {
		if (!this.rejas.isEmpty()) {
			this.limpiar();
		}
		this.tropa.forEach(Entity::discard);
		this.tropa.clear();
	}
}
