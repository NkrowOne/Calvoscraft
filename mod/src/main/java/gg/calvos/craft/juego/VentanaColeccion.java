package gg.calvos.craft.juego;

import gg.calvos.craft.Marca;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.juego.Coleccion.Accion;
import gg.calvos.craft.juego.Coleccion.Apartado;
import gg.calvos.craft.juego.Coleccion.Estado;
import gg.calvos.craft.juego.Coleccion.Grupo;
import gg.calvos.craft.juego.Coleccion.Pieza;
import gg.calvos.craft.red.VestidorPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;

/**
 * «Mi colección» y sus apartados para quien lleva el modpack: su propio personaje con lo que mira puesto, o la pieza en 3D, y, al lado, todas
 * (cliente/MiColeccionPropia.java, cliente/ColeccionPropia.java y cliente/AurasPropias.java). Los demás los tienen en {@link MenuColeccion}. Qué tiene cada uno y qué pasa al elegir una pieza lo dice {@link Coleccion}.
 */
final class VentanaColeccion {
	/** «3 de 12 sellos», «0 de ¤500»: de ahí sale la barra. */
	private static final Pattern CUENTA = Pattern.compile("^(\\d+) de ¤?([\\d\u202f ]*\\d)");

	private VentanaColeccion() {
	}

	static boolean usa(ServerPlayer j) {
		return Modpack.de(j) == Modpack.Estado.AL_DIA;
	}

	/** Cómo se escribe en una orden, que no admite barras. */
	static String clave(Pieza p) {
		return p.clave().replace('/', '.');
	}

	/** Con la entrada de serie, que el menú del cofre no enseña: allí la vuelve a poner el botón de la que está en uso. */
	static List<Grupo> grupos(ServerPlayer j, Apartado a) {
		return a != Apartado.ENTRADAS ? a.grupos(j) : a.grupos(j).stream().map(g -> new Grupo(g.nombre(), Stream.concat(Stream.of(Coleccion.clasica(j)), g.piezas().stream()).toList())).toList();
	}

	/** Cómo se enseña: en la cabeza del jugador, a su espalda, en 3D sobre la tarima o, con las dos cosas, él mismo sobre un pedestal. Un título no lleva nada. */
	private static String ver(Apartado a, Pieza p) {
		String c = p.clave();
		if (a == Apartado.ENTRADAS) {
			return ";modelo=entrada/" + c;
		}
		for (Monumento m : Monumento.anunciadas()) {
			if (c.equals(m.clave + "/figura")) {
				return ";gorro=" + Recompensas.corona(m) + ";modelo=" + Recompensas.modelo(m, "pedestal");
			}
			if (c.equals(m.clave + "/miniatura")) {
				return ";modelo=" + Recompensas.modelo(m, "miniatura");
			}
		}
		if (a == Apartado.OBJETOS) {
			Feria.Objeto o = Feria.de(c.substring("arma/".length()));
			return o != null && o.clase() == Feria.Clase.ESPALDA ? ";espalda=" + c : ";modelo=" + c + (o != null && Feria.suena(o) ? ";suena" : "");
		}
		return a == Apartado.AURAS || c.startsWith("titulo/") ? "" : a == Apartado.GORROS || c.startsWith("obra/") ? ";gorro=" + c : Espalda.COLGADOS.containsKey(c) ? ";espalda=" + c : ";modelo=" + c;
	}

	/** Los apartados: lo que lleva de cada uno y cuánto ha reunido. */
	static void inicio(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>();
		for (Apartado a : Apartado.values()) {
			String cual = a.name().toLowerCase(Locale.ROOT);
			List<Pieza> l = a.grupos(j).stream().flatMap(g -> g.piezas().stream()).toList();
			Pieza lleva = a == Apartado.ESTATUAS ? null : grupos(j, a).stream().flatMap(g -> g.piezas().stream()).filter(p -> p.estado() == Estado.EN_USO).findFirst().orElse(null);
			botones.add(Ventanas.con(
				Ventanas.boton(a.nombre, null, 100, Ventanas.orden("/perfil " + cual)),
				"apartado=" + cual + ";dice=" + (lleva != null ? lleva.nombre() : a == Apartado.ESTATUAS ? "Premios y trofeos" : a.nada) + (lleva == null ? "" : ";lleva=" + clave(lleva) + ";color=" + lleva.color() + ver(a, lleva))
					+ ";van=" + l.stream().filter(Pieza::suya).count() + ";todos=" + l.size()
			));
		}
		Map<String, Boolean> m = Coleccion.todas(j);
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&lMi colección"), "v=1;coleccion;van=" + m.values().stream().filter(x -> x).count() + ";todos=" + m.size() + ";monedas=" + Parcelas.cuenta(j.getUUID()).monedas), true, DialogAction.CLOSE,
			List.of(), List.of(), botones, Ventanas.boton("Volver", null, 100, Ventanas.orden("/perfil")), 3
		);
	}

	/** @param elegida la que se ve al abrir, o null para la que lleva. @param dice lo que se contesta a lo último que ha hecho, o null */
	static void abrir(ServerPlayer j, Apartado a, String elegida, String dice) {
		int monedas = Parcelas.cuenta(j.getUUID()).monedas;
		String cual = a.name().toLowerCase(Locale.ROOT);
		List<ActionButton> botones = new ArrayList<>();
		for (Grupo g : grupos(j, a)) {
			for (Pieza p : g.piezas()) {
				Accion x = p.accion();
				boolean falta = x.precio() > monedas;
				String marca = "pieza=" + clave(p) + ";grupo=" + g.nombre() + ";color=" + p.color() + ";estado=" + p.estado().name() + ";pie=" + p.pie() + ";texto=" + (falta ? Compras.leFaltan(j, x.precio()) : x.texto())
					+ (falta ? ";falta" : x.hacer() == null && x.irse() == null ? ";informa" : "") + (x.precio() >= Compras.CARO || x.pregunta() != null ? ";confirma=" + (x.precio() > 0 ? "¤" + Texto.numero(x.precio()) : "") : "")
					+ (p.clave().equals(Coleccion.CLASICA) ? ";serie" : "") + ver(a, p) + avance(j, p);
				botones.add(Ventanas.con(Ventanas.boton(p.nombre(), que(j, p), 100, Ventanas.orden("/perfil " + cual + " " + clave(p) + " elegir")), marca));
			}
		}
		botones.add(Ventanas.con(Ventanas.boton("Elegir", null, 100, Ventanas.orden("/perfil " + cual)), "hacer"));
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&l" + a.nombre), "v=1;" + cual + "=" + (elegida == null ? "" : elegida) + ";monedas=" + monedas + (dice == null ? "" : ";dice=" + dice)), true, DialogAction.CLOSE, List.of(), List.of(), botones,
			Ventanas.boton("Volver", null, 100, Ventanas.orden("/perfil coleccion")), 3
		);
	}

	private static boolean deRango(Pieza p) {
		return p.clave().equals(VestidorPayload.RANGO);
	}

	static String que(ServerPlayer j, Pieza p) {
		return deRango(p) ? "Tu rango de vecino. " + Rango.falta(j.getUUID()) + "." : p.que();
	}

	private static String avance(ServerPlayer j, Pieza p) {
		if (deRango(p)) {
			int[] t = Rango.tramo(j.getUUID());
			return ";van=" + t[0] + ";todos=" + t[1];
		}
		Matcher m = p.suya() ? null : CUENTA.matcher(p.pie());
		return m == null || !m.find() ? "" : ";van=" + m.group(1) + ";todos=" + m.group(2).replaceAll("\\D", "");
	}

	/** Lo que lleva de lo que se pide, para leerlo bajo su dibujo en Bedrock, donde no hay barra: «3 de 12»; de lo que va por cientos, «40 %»; de lo que se gana con un puesto, «1.º a 5.º». O null si no se cuenta. */
	static String cuanto(ServerPlayer j, Pieza p) {
		if (!p.suya() && p.pie().startsWith("Del 1.º al ")) {
			return p.pie().substring(4).replace(" al ", " a ");
		}
		Matcher m = Pattern.compile("van=(\\d+);todos=(\\d+)").matcher(avance(j, p));
		if (!m.find()) {
			return null;
		}
		long van = Long.parseLong(m.group(1)), todos = Math.max(1, Long.parseLong(m.group(2)));
		return todos < 100 ? van + " de " + todos : Math.min(99, 100 * van / todos) + " %";
	}

	/** Cómo suena un instrumento. Solo lo oye quien lo pide. */
	static void escuchar(ServerPlayer j, Apartado en, String clave) {
		Feria.Objeto o = en == Apartado.OBJETOS && clave.startsWith("arma.") ? Feria.de(clave.substring("arma.".length())) : null;
		if (o != null && Feria.suena(o) && usa(j)) {
			Feria.oir(j, o, Instrumentos.QUIEN);
			abrir(j, en, clave, "Así suena.");
		}
	}

	/** El botón grande de esa pieza: ponérsela, quitársela, comprarla o ir a donde se consigue. Se decide con lo que tiene ahora. */
	static void elegir(ServerPlayer j, Apartado en, String clave) {
		Accion a = grupos(j, en).stream().flatMap(g -> g.piezas().stream()).filter(p -> clave(p).equals(clave) && p.accion() != null).map(Pieza::accion).findFirst().orElse(null);
		if (a == null) {
			return;
		}
		if (a.irse() != null) {
			a.irse().accept(j);
			return;
		}
		String dice = null;
		if (a.precio() > Parcelas.cuenta(j.getUUID()).monedas) {
			dice = Compras.faltan(j, a.precio());
		} else if (a.hacer() != null) {
			dice = a.hacer().apply(j);
			if (!a.directa()) {
				Compras.sonar(j, dice != null);
			}
		}
		if (usa(j)) {
			abrir(j, en, clave, dice);
		} else if (dice != null) {
			j.sendSystemMessage(Texto.aviso("&f" + dice));
		}
	}
}
