package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.juego.Contrarreloj.Marca;
import gg.calvos.craft.juego.Contrarreloj.Medalla;
import gg.calvos.craft.juego.Contrarreloj.Trazado;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/** Las ventanas de {@link Contrarreloj}: los dos recorridos, la ficha de cada uno, el resultado de una carrera y las mejores marcas. */
final class MenuContrarreloj {
	private static final int ANCHO = 200, MEDIO = 150;

	private MenuContrarreloj() {
	}

	private static String titulo(Trazado r) {
		return "&6&l" + Contrarreloj.NOMBRE + " · " + r.nombre;
	}

	/** «1:02,45 · Oro». */
	private static String marca(Trazado r, UUID id) {
		int ms = Contrarreloj.propia(r, id);
		Medalla m = ms == 0 ? null : r.medalla(ms);
		return ms == 0 ? "Sin marca" : Contrarreloj.tiempo(ms) + (m == null ? "" : " · " + m.nombre);
	}

	/** «bronce, plata y oro»: esa y las anteriores, tantas como se pidan. */
	private static String nombres(int hasta, int cuantas) {
		StringBuilder s = new StringBuilder();
		for (int i = hasta - cuantas + 1; i <= hasta; i++) {
			Medalla m = Medalla.values()[i];
			s.append(s.isEmpty() ? "" : i == hasta ? " &fy " : "&f, ").append(m.color).append(m.nombre.toLowerCase(Locale.ROOT));
		}
		return s.toString();
	}

	/** /contrarreloj: los recorridos o, si ya está corriendo, lo que puede hacer. */
	static void abrir(ServerPlayer j) {
		if (Contrarreloj.corre(j)) {
			Ventanas.abrir(
				j, "&6&l" + Contrarreloj.NOMBRE, true, DialogAction.CLOSE, List.of(texto("&fEl tiempo sigue corriendo.")), List.of(),
				List.of(
					Ventanas.principal(boton("compass", "&a&lVolver al último aro", "&7Sigues desde allí", ANCHO, orden("/contrarreloj volver"))),
					boton("barrier", "&cAbandonar", "&7Recuperas tu inventario y vuelves a donde estabas", ANCHO, orden("/contrarreloj salir"))
				), boton("Cerrar", null, 100, null), 1
			);
			return;
		}
		List<Ventanas.Cifra> cifras = new ArrayList<>();
		List<ActionButton> botones = new ArrayList<>();
		for (Trazado r : Trazado.values()) {
			cifras.add(new Ventanas.Cifra(r.nombre, marca(r, j.getUUID())).con("crono_" + r.clave()));
			botones.add(Ventanas.principal(boton("clock", "&a&l" + r.nombre, "&7" + r.dice, MEDIO, orden("/contrarreloj ver " + r.clave()))));
		}
		botones.add(Ventanas.discreto(boton("gold_ingot", "Mejores marcas", "&7Las de todos los jugadores", MEDIO, orden("/contrarreloj marcas"))));
		Ventanas.abrir(
			j, "&6&l" + Contrarreloj.NOMBRE, true, DialogAction.CLOSE,
			List.of(Ventanas.cifras(cifras.toArray(new Ventanas.Cifra[0])), texto("&fPasa por todos los aros, en orden, y llega a la meta en el menor tiempo posible. Puedes correr cuando quieras, también a solas.")),
			List.of(), botones, boton("Volver", null, 100, orden("/juegos")), 2
		);
	}

	/** La ficha de un recorrido: su marca, el récord y las medallas que le faltan. */
	static void ver(ServerPlayer j, Trazado r) {
		UUID id = j.getUUID();
		if (Contrarreloj.corre(j)) {
			abrir(j);
			return;
		}
		Marca m = Contrarreloj.record(r);
		List<Ventanas.Cifra> cifras = new ArrayList<>(List.of(new Ventanas.Cifra("Tu mejor marca", marca(r, id)).con("crono_" + r.clave())));
		if (m != null) {
			cifras.add(new Ventanas.Cifra(m.quien().equals(id) ? "El récord es tuyo" : "Récord de " + Parcelas.nombre(m.quien()), Contrarreloj.tiempo(m.ms())));
		}
		List<List<MutableComponent>> filas = new ArrayList<>();
		int tiene = Parcelas.cuenta(id).cronoMedallas.getOrDefault(r.clave(), 0);
		for (Medalla k : List.of(Medalla.ORO, Medalla.PLATA, Medalla.BRONCE)) {
			filas.add(List.of(Texto.de(k.color + k.nombre), Texto.de("&f" + Contrarreloj.redondo(r.segundos(k))), Texto.de(k.ordinal() < tiene ? "&aConseguida" : "&e¤" + k.paga)));
		}
		int hoy = Contrarreloj.premio(id);
		List<DialogBody> cuerpo = List.of(
			Ventanas.cifras(cifras.toArray(new Ventanas.Cifra[0])), Ventanas.tabla("Medalla:150,Hasta:120,Premio", filas),
			texto("&f" + r.dice + "." + (hoy == 0 ? "" : " Tu primera carrera de hoy tiene &e¤" + hoy + "&f de premio.") + "\n&7Tu inventario queda guardado mientras corres.")
		);
		Ventanas.abrir(
			j, titulo(r), true, DialogAction.CLOSE, cuerpo, List.of(),
			List.of(
				Ventanas.principal(boton("clock", "&a&lCorrer", "&7Vas directamente a la salida", MEDIO, orden("/contrarreloj " + r.clave()))),
				boton("gold_ingot", "Mejores marcas", "&7Las de todos los jugadores", MEDIO, orden("/contrarreloj marcas " + r.clave()))
			), boton("Volver", null, 100, orden("/contrarreloj")), 2
		);
	}

	/** @param antes su mejor marca hasta ahora, o 0; medalla, la de este tiempo, o −1; nuevas, cuántas consigue ahora, y paga, lo que dan; delDia, la primera carrera de hoy; batida, el récord que había, o null */
	static void resultado(ServerPlayer j, Trazado r, int ms, int antes, int medalla, int nuevas, int paga, int delDia, boolean vale, boolean record, Marca batida) {
		List<Ventanas.Cifra> cifras = new ArrayList<>(List.of(new Ventanas.Cifra("Tu tiempo", Contrarreloj.tiempo(ms)).con("crono_" + r.clave())));
		if (antes > 0) {
			cifras.add(new Ventanas.Cifra("Tu mejor marca", Contrarreloj.tiempo(vale ? Math.min(ms, antes) : antes)));
			cifras.add(new Ventanas.Cifra("Diferencia", Contrarreloj.diferencia(ms - antes)));
		}
		if (record) {
			cifras.add(new Ventanas.Cifra("Récord del servidor", "Es tuyo"));
		} else if (batida != null) {
			cifras.add(new Ventanas.Cifra(batida.quien().equals(j.getUUID()) ? "El récord es tuyo" : "Récord de " + Parcelas.nombre(batida.quien()), Contrarreloj.tiempo(batida.ms())));
		}
		StringBuilder dice = new StringBuilder();
		if (!vale) {
			dice.append("&fEsta carrera no puntúa: el tiempo no es válido.");
		} else {
			Medalla m = medalla < 0 ? null : Medalla.values()[medalla];
			dice.append(m == null ? "&fLa medalla de bronce es para quien llega en &e" + Contrarreloj.redondo(r.segundos(Medalla.BRONCE)) + "&f." : "&fMedalla" + (nuevas > 1 ? "s" : "") + " de " + nombres(medalla, Math.max(1, nuevas)) + (paga > 0 ? "&f: &e+¤" + paga + "&f." : "&f."));
			if (m != null && m != Medalla.ORO) {
				Medalla otra = Medalla.values()[medalla + 1];
				dice.append(" Para conseguir ").append(otra.la).append(", llega en &e").append(Contrarreloj.redondo(r.segundos(otra))).append("&f.");
			}
			if (delDia > 0) {
				dice.append("\n&fPrimera carrera del día: &e+¤").append(delDia).append("&f.");
			}
		}
		dice.append("\n&7Has recuperado tu inventario.");
		Ventanas.abrir(
			j, titulo(r), true, DialogAction.CLOSE, List.of(Ventanas.cifras(cifras.toArray(new Ventanas.Cifra[0])), texto(dice.toString())), List.of(),
			List.of(
				Ventanas.principal(boton("clock", "&a&lOtra vez", "&7Vuelves a la salida", MEDIO, orden("/contrarreloj " + r.clave()))),
				boton("gold_ingot", "Mejores marcas", "&7Las de todos los jugadores", MEDIO, orden("/contrarreloj marcas " + r.clave()))
			), Ventanas.abajo(boton("Cerrar", null, 120, null)), 2
		);
	}

	static void marcas(ServerPlayer j, Trazado r) {
		List<ActionButton> botones = new ArrayList<>();
		for (Trazado o : Trazado.values()) {
			if (o != r) {
				botones.add(boton("clock", "&f" + o.nombre, "&7Las marcas del otro recorrido", MEDIO, orden("/contrarreloj marcas " + o.clave())));
			}
		}
		Ventanas.abrir(
			j, "&6&lMejores tiempos · " + r.nombre, true, DialogAction.CLOSE, List.of(Ventanas.podio(j, "Tiempo", Contrarreloj.clasificacion(r), Contrarreloj::tiempo)), List.of(), botones,
			boton("Volver", null, 100, orden("/contrarreloj ver " + r.clave())), 1
		);
	}
}
