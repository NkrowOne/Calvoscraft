package gg.calvos.craft.juego;

import gg.calvos.craft.juego.Cuerdas.Acorde;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Los acordes de una canción para rasguearla y cuándo cae cada golpe, compás a compás. De su compás sale también lo que se puntea ({@link Pista}).
 * Cada compás es «acordes:dibujo»; con dos acordes o más, separados por comas, se reparten el compás. En el dibujo, cada letra es una parte: D, abajo; U, arriba; en minúscula,
 * los golpes flojos, que solo llegan cuando ya se aciertan los otros; x, las cuerdas apagadas, que no se cuentan, y un punto, nada. Un guion solo es un compás sin guitarra.
 */
public final class Acompanamiento {
	/** @param cuando en milésimas, desde el principio de la canción; @param baja si la mano va hacia las cuerdas agudas */
	public record Golpe(float cuando, Acorde acorde, boolean baja, boolean fuerte) {
	}

	private static final Map<String, String> ACORDES = Map.ofEntries(
		Map.entry("Do", ".32010"), Map.entry("Rem", "..0231"), Map.entry("Re", "..0232"), Map.entry("Re7", "..0212"), Map.entry("Mim", "022000"), Map.entry("Mi", "022100"), Map.entry("Mi7", "020100"),
		Map.entry("Fa", "133211"), Map.entry("Sol", "320003"), Map.entry("Sol7", "320001"), Map.entry("Lam", ".02210"), Map.entry("La", ".02220"), Map.entry("La7", ".02020"), Map.entry("Si7", ".21202"),
		Map.entry("Sim", ".24432"), Map.entry("Fa♯m", "244222"), Map.entry("Si♭", ".13331"), Map.entry("Do7", ".32310"), Map.entry("Solm", "355333"), Map.entry("Dom", ".35543"));

	private static final Map<String, Acompanamiento> TODOS = Map.ofEntries(
		Map.entry("verbena", new Acompanamiento(250F, 2222.222F, 4, "intro copla copla estribillo copla copla estribillo fin",
			"intro - Rem:uno", "copla Rem:rumba Do:rumba Si♭:rumba La:rumba", "estribillo Solm:fuerte Rem:fuerte La:fuerte Rem:fuerte Solm:fuerte Rem:fuerte Si♭:fuerte La:fuerte", "fin La:remate Rem:cierre", "uno D.......d.u.D.U.", "rumba D.u.d.U.d.u.D.U.", "fuerte D.u.d.U.D.u.d.U.", "remate D..U..D.U.D.U.D.", "cierre D...")),
		Map.entry("madrugada", new Acompanamiento(250F, 2553.191F, 4, "intro estrofa estrofa estribillo estribillo respiro estribillo estribillo fin",
			"intro - -", "estrofa Mim:suave Do:suave Sol:suave Re:suave", "estribillo Mim:lleno Do:lleno Sol:lleno Re:lleno", "respiro Mim:largo Do:largo Sol:suave Re:suave", "fin Mim:cierre Mim:cierre", "suave D..ud.U.D..ud.U.", "lleno D..U..D.U..D..U.", "largo D.......U.......", "cierre D...")),
		Map.entry("lucesdeestadio", compases(15, 2142.857F, 32)),
		Map.entry("patio", compases(10, 2400, 35)),
		Map.entry("callejon", compases(24, 2142.857F, 38)),
		Map.entry("motel", compases(20, 2033.898F, 40)),
		Map.entry("portazo", compases(-5, 2823.529F, 31)));

	/** En milésimas: cuándo empieza el primer compás y cuánto dura cada uno. Y los pulsos que lleva. */
	public final float empieza, compas;
	public final int pulsos;
	private final List<Golpe> golpes = new ArrayList<>();
	/** Cuándo empieza cada acorde, aunque siga siendo el mismo. */
	private final List<Golpe> cambios = new ArrayList<>();
	private final int compases;

	/** @param orden las partes de la canción, una detrás de otra; @param trozos cada una, «nombre compás compás…», y cada dibujo, «nombre letras» */
	Acompanamiento(float empieza, float compas, int pulsos, String orden, String... trozos) {
		this.empieza = empieza;
		this.compas = compas;
		this.pulsos = pulsos;
		int van = 0;
		for (String parte : orden.split(" ")) {
			for (String c : trozo(parte, trozos).split(" ")) {
				float desde = empieza + van++ * compas;
				if (c.equals("-")) {
					continue;
				}
				String[] p = c.split(":"), acordes = p[0].split(",");
				String dibujo = trozo(p[1], trozos);
				Acorde[] suyos = new Acorde[acordes.length];
				for (int i = 0; i < suyos.length; i++) {
					suyos[i] = new Acorde(acordes[i], Cuerdas.trastes(ACORDES.get(acordes[i])));
					this.cambios.add(new Golpe(desde + i * compas / suyos.length, suyos[i], true, true));
				}
				for (int i = 0; i < dibujo.length(); i++) {
					char g = dibujo.charAt(i);
					if ("DdUu".indexOf(g) >= 0) {
						this.golpes.add(new Golpe(desde + i * compas / dibujo.length(), suyos[i * suyos.length / dibujo.length()], g == 'D' || g == 'd', Character.isUpperCase(g)));
					}
				}
			}
		}
		this.compases = van;
	}

	/** Una de la que no se rasguea nada: solo dice por dónde van los compases. */
	private static Acompanamiento compases(float empieza, float compas, int cuantos) {
		return new Acompanamiento(empieza, compas, 4, "nada ".repeat(cuantos).trim(), "nada -");
	}

	private static String trozo(String nombre, String... trozos) {
		for (String t : trozos) {
			if (t.startsWith(nombre + " ")) {
				return t.substring(nombre.length() + 1);
			}
		}
		throw new IllegalArgumentException("Falta " + nombre);
	}

	/** @return null si esa canción no tiene */
	static Acompanamiento de(String clave) {
		return TODOS.containsKey(clave) ? TODOS.get(clave) : Conjunta.acordes(clave);
	}

	/** @return null si no se rasguea */
	public static Acompanamiento de(Tema t) {
		return t == null || !t.acordes() ? null : de(t.clave());
	}

	public int compases() {
		return this.compases;
	}

	/** Todos los golpes, en su orden. */
	public List<Golpe> golpes() {
		return this.golpes;
	}

	/** Por cuál de los acordes va en ese momento: antes del primero, ya es él. */
	private int cual(float ms) {
		int i = 0;
		while (i + 1 < this.cambios.size() && this.cambios.get(i + 1).cuando <= ms) {
			i++;
		}
		return i;
	}

	public Acorde acorde(float ms) {
		return this.cambios.get(this.cual(ms)).acorde;
	}
}
