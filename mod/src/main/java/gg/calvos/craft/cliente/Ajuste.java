package gg.calvos.craft.cliente;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Lo que se puede poner en la ventana de opciones (AjustesPropios), venga del juego o de un mod: cada opción se dibuja según lo que se puede hacer con ella. */
final class Ajuste {
	private Ajuste() {
	}

	abstract static sealed class Pieza {
		final Component nombre;
		Supplier<Component> explica = () -> null;
		/** Cambiada es la que espera a que se pulse «Aplicar». */
		BooleanSupplier activa = () -> true, cambiada = () -> false;

		private Pieza(Component nombre) {
			this.nombre = nombre;
		}

		Pieza con(Supplier<Component> explica, BooleanSupplier activa, BooleanSupplier cambiada) {
			this.explica = explica;
			this.activa = activa;
			this.cambiada = cambiada;
			return this;
		}
	}

	/** Uno entre varios valores. */
	static final class Ciclo extends Pieza {
		final Supplier<Component> valor;
		final Supplier<List<Component>> todos;
		final IntConsumer pasa;

		/** @param pasa recibe cuántos valores hay que avanzar; si es negativo, retrocede */
		Ciclo(Component nombre, Supplier<Component> valor, Supplier<List<Component>> todos, IntConsumer pasa) {
			super(nombre);
			this.valor = valor;
			this.todos = todos;
			this.pasa = pasa;
		}

		/** Si solo se enciende y se apaga. */
		boolean deDos() {
			List<Component> l = this.todos.get();
			return l.size() == 2 && l.contains(CommonComponents.OPTION_ON) && l.contains(CommonComponents.OPTION_OFF);
		}

		boolean encendida() {
			return this.valor.get().equals(CommonComponents.OPTION_ON);
		}

		int cual() {
			return Math.max(0, this.todos.get().indexOf(this.valor.get()));
		}
	}

	/** El juego escribe «NO» y «SÍ» en mayúsculas. */
	static String dice(Component valor) {
		String t = valor.getString();
		return t.equals(CommonComponents.OPTION_OFF.getString()) ? "No" : t.equals(CommonComponents.OPTION_ON.getString()) ? "Sí" : t;
	}

	/** Una barra deslizante. El tirador va de 0 a 1. */
	static final class Barra extends Pieza {
		final DoubleSupplier lee;
		final DoubleConsumer pon;
		final Supplier<Component> valor;
		/** Un valor más o uno menos, con el teclado. */
		final IntConsumer pasa;
		/** Al soltarla: algunas no se aplican hasta entonces. */
		final Runnable suelta;

		Barra(Component nombre, DoubleSupplier lee, DoubleConsumer pon, Supplier<Component> valor, IntConsumer pasa, Runnable suelta) {
			super(nombre);
			this.lee = lee;
			this.pon = pon;
			this.valor = valor;
			this.pasa = pasa;
			this.suelta = suelta;
		}

		/** Con números enteros. */
		Barra(Component nombre, IntSupplier min, IntSupplier max, IntSupplier paso, IntSupplier lee, IntConsumer pon, IntFunction<Component> valor) {
			this(nombre, () -> max.getAsInt() > min.getAsInt() ? Math.clamp((lee.getAsInt() - min.getAsInt()) / (double) (max.getAsInt() - min.getAsInt()), 0, 1) : 0, v -> {
				int p = Math.max(1, paso.getAsInt());
				cambia(min, max, lee, pon, min.getAsInt() + (int) Math.round(v * (max.getAsInt() - min.getAsInt()) / p) * p);
			}, () -> valor.apply(lee.getAsInt()), n -> cambia(min, max, lee, pon, lee.getAsInt() + n * Math.max(1, paso.getAsInt())), () -> {
			});
		}

		private static void cambia(IntSupplier min, IntSupplier max, IntSupplier lee, IntConsumer pon, int v) {
			int vale = Math.clamp(v, min.getAsInt(), max.getAsInt());
			if (vale != lee.getAsInt()) {
				pon.accept(vale);
			}
		}
	}

	/** Un botón corriente. El elegido entre varios va en dorado. */
	static final class Boton extends Pieza {
		final Runnable que;
		final BooleanSupplier elegido;

		Boton(Component nombre, BooleanSupplier elegido, Runnable que) {
			super(nombre);
			this.elegido = elegido;
			this.que = que;
		}

		Boton(Component nombre, Runnable que) {
			this(nombre, () -> false, que);
		}
	}

	/** Una acción y su tecla. */
	static final class Tecla extends Pieza {
		final Supplier<Component> tecla;
		/** Con cuáles coincide, o vacío. */
		final Supplier<String> choca;
		final BooleanSupplier esperando, deSerie;
		final Runnable espera, devuelve;

		Tecla(Component nombre, Supplier<Component> tecla, Supplier<String> choca, BooleanSupplier esperando, BooleanSupplier deSerie, Runnable espera, Runnable devuelve) {
			super(nombre);
			this.tecla = tecla;
			this.choca = choca;
			this.esperando = esperando;
			this.deSerie = deSerie;
			this.espera = espera;
			this.devuelve = devuelve;
		}
	}

	/** Un paquete de recursos. Subir y bajar son null si no se puede; pulsar, si es obligatorio. */
	static final class Paquete extends Pieza {
		final String frase;
		final Identifier dibujo;
		final boolean puesto;
		final Runnable pulsa, sube, baja;

		Paquete(Component nombre, String frase, Identifier dibujo, boolean puesto, Runnable pulsa, Runnable sube, Runnable baja) {
			super(nombre);
			this.frase = frase;
			this.dibujo = dibujo;
			this.puesto = puesto;
			this.pulsa = pulsa;
			this.sube = sube;
			this.baja = baja;
		}
	}

	/** Las que van juntas. @param titulo su nombre, o null @param rotulo la frase que llevan encima, o null; si cabe en una línea, puede cambiar con la ventana abierta @param columnas 0, una debajo de otra; si no, botones, tantos por fila */
	record Grupo(Component titulo, Supplier<Component> rotulo, List<? extends Pieza> piezas, int columnas) {
		Grupo(Component rotulo, List<? extends Pieza> piezas, int columnas) {
			this(null, () -> rotulo, piezas, columnas);
		}

		Grupo(List<? extends Pieza> piezas) {
			this(null, null, piezas, 0);
		}
	}

	record Pestana(Component nombre, Supplier<List<Grupo>> grupos) {
	}

	/** Las de gráficos, que esperan a que se pulse «Aplicar». */
	interface Opciones {
		List<Pestana> pestanas();

		boolean cambiadas();

		void aplica();

		void deshaz();

		/** Al abrir el menú y al volver de otra pantalla. */
		void relee();

		/** @return la pestaña que enseña el resultado, o -1 si no eran para el menú */
		int sueltan(List<Path> archivos);
	}
}
