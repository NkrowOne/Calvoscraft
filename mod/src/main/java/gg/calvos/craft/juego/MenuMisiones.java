package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;

/** Los menús de las misiones: el de cada vecino y la libreta que las reúne todas. El dibujo sale de herramientas/generar_menu_misiones.py. */
final class MenuMisiones {
	static final Lamina LAMINA = new Lamina("menu_misiones.json", "misiones");
	static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, APAGADO = 0x66779F, VERDE = 0x7FE09A, ORO = 0xFFD66E, TINTA = 0x3E2608, SALUDO = 0xEFF4FF;
	/** El azul de la casa: el de las ventanas y el de los menús que no tienen color propio. */
	static final int AZUL = 0x2F65AE;
	/** Hasta dónde llega la voz: más lejos solo se consulta. */
	private static final double A_MANO = 7;
	private static final String[] MODOS = {"solo cuando hay cambios", "siempre", "nunca"};

	private MenuMisiones() {
	}

	static int tinte(String vecino) {
		return LAMINA.datos.getAsJsonObject("tintes").get(vecino).getAsInt();
	}

	static void abrir(ServerPlayer j, String vecino) {
		Mision m = new Mision(j, vecino);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> m.botones(id, inventario), m.titulo(m.saludo())), "«" + m.saludo() + "»");
	}

	static void libreta(ServerPlayer j) {
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Libreta(id, inventario, j), Libreta.titulo(j, Libreta.primero(j))), Libreta.frase(j));
	}

	static String arte(String clave) {
		return LAMINA.datos.get(clave).getAsString();
	}

	static MutableComponent cabecera(ServerPlayer j, int x, String frase, String vecino) {
		return cabecera(j, x, frase, 126, color(vecino));
	}

	/** Con la figura del menú y su nombre delante de la frase. */
	static MutableComponent cabecera(ServerPlayer j, String figura, String nombre, String frase, int ancho) {
		return cabecera(j, Titulos.TEXTO, frase, ancho, Titulos.color(figura)).append(Titulos.figura(figura)).append(titular(j, Titulos.TEXTO, nombre, new Letra("mision_grande", 13), new Letra("mision_mediana", 10.4), new Letra("mision_nombre", 8.6)));
	}

	/** El nombre del vecino, en la cabecera. */
	static MutableComponent nombre(ServerPlayer j, String nombre) {
		return titular(j, 45, nombre, new Letra("mision_nombre", 8.6), new Letra("mision_nombre_chico", 7));
	}

	private record Letra(String nombre, double alto) {
	}

	/** Un nombre al lado de las monedas, en la primera letra con la que no llega a ellas. @param letras de mayor a menor */
	private static MutableComponent titular(ServerPlayer j, int x, String nombre, Letra... letras) {
		int cabe = Monedero.DERECHA - Monedero.ancho(Parcelas.cuenta(j.getUUID()).monedas) - 3 - x;
		Letra l = Arrays.stream(letras).filter(q -> LAMINA.ancho(nombre, q.alto) <= cabe).findFirst().orElse(letras[letras.length - 1]);
		return LAMINA.escribir(l.nombre, l.alto, x, LAMINA.recortar(nombre, l.alto, cabe), CLARO);
	}

	static MutableComponent cabecera(ServerPlayer j, String figura, String nombre, String frase) {
		return cabecera(j, figura, nombre, frase, 113);
	}

	/** El de la cabecera de ese vecino: el suyo, algo más oscuro para que se lea el texto. */
	static int color(String vecino) {
		int c = tinte(vecino);
		return (c >> 16 & 0xFF) * 4 / 5 << 16 | (c >> 8 & 0xFF) * 4 / 5 << 8 | (c & 0xFF) * 4 / 5;
	}

	/** El del panel de un menú con esa cabecera: el mismo, muy oscuro. */
	static int panel(int color) {
		return ARGB.srgbLerp(.8F, ARGB.opaque(color), 0xFF0E1630) & 0xFFFFFF;
	}

	/** El del marco: claro, como el filo de una ventana. */
	static int filo(int color) {
		return ARGB.srgbLerp(.5F, ARGB.opaque(color), 0xFFFFFFFF) & 0xFFFFFF;
	}

	/** @param ancho lo que puede ocupar la frase */
	static MutableComponent cabecera(ServerPlayer j, int x, String frase, int ancho, int color) {
		return cabecera(j, x, frase, ancho, color, true);
	}

	/** @param saldo si enseña sus monedas: donde no se compra nada, el sitio es para el nombre */
	static MutableComponent cabecera(ServerPlayer j, int x, String frase, int ancho, int color, boolean saldo) {
		MutableComponent t = Component.empty()
			.append(LAMINA.pieza(arte("fondo"), filo(color))).append(LAMINA.pieza(arte("cuerpo"), panel(color))).append(LAMINA.pieza(arte("cabecera"), color));
		int alto = ancho;
		if (saldo) {
			int monedas = Parcelas.cuenta(j.getUUID()).monedas;
			t.append(Monedero.cabecera(monedas));
			alto = Math.min(ancho, Monedero.DERECHA - Monedero.ancho(monedas) - 4 - x);
		}
		List<String> l = enDos(frase, 6.6, alto, ancho);
		boolean larga = l.size() > 2;
		if (larga) {
			l = enDos(frase, 5.8, alto, ancho);
			if (l.size() > 2) {
				l = LAMINA.partir(frase, 5.8, ancho);
			}
		}
		for (int i = 0; i < Math.min(2, l.size()); i++) {
			t.append(LAMINA.escribir(larga ? "mision_menuda" + i : "mision_frase" + (l.size() > 1 ? i : ""), larga ? 5.8 : 6.6, x, l.get(i), SALUDO));
		}
		return t;
	}

	/** Una frase en una línea o, si no cabe, en varias: la primera, más corta, para que no llegue debajo de las monedas. */
	private static List<String> enDos(String frase, double alto, int primera, int ancho) {
		if (LAMINA.partir(frase, alto, ancho).size() == 1) {
			return List.of(frase);
		}
		String antes = LAMINA.partir(frase, alto, primera).getFirst();
		List<String> l = new ArrayList<>(List.of(antes));
		l.addAll(LAMINA.partir(frase.substring(antes.length()).strip(), alto, ancho));
		return l;
	}

	/** Los huecos del inventario, para los menús que lo enseñan. */
	static MutableComponent inventario() {
		return LAMINA.pieza(arte("casillas"));
	}

	/** Una línea de lo que hay que hacer. */
	private record Fila(int marca, String que, String cuenta) {
	}

	/** Las partes ya descubiertas y lo que hay que llevar. */
	private static List<Fila> filas(ServerPlayer j, String vecino) {
		UUID id = j.getUUID();
		boolean mia = vecino.equals(Misiones.activa(id));
		int van = mia ? Parcelas.cuenta(id).paso : 0;
		Misiones.Capitulo c = Misiones.capitulo(id, vecino);
		List<Fila> l = new ArrayList<>();
		for (int i = 0; i < c.pasos.size(); i++) {
			Misiones.Paso p = c.pasos.get(i);
			String cuenta = p.n < 2 ? "" : i == van && mia ? Misiones.llevo(j) + " de " + p.n + p.unidad : p.n + (p.unidad.isEmpty() && !p.es("cuenta") ? " s" : p.unidad);
			l.add(i > van ? new Fila(0, "Por descubrir", "") : new Fila(i < van ? 2 : 1, p.que, i < van ? "" : p.conPrisa() ? p.segundos + " s" : cuenta));
		}
		for (Misiones.Entrega e : c.entrega) {
			int tiene = Math.min(e.n, e.tiene(j));
			l.add(new Fila(tiene >= e.n ? 2 : van < c.pasos.size() ? 0 : 1, e.que, tiene + " de " + e.n));
		}
		return l;
	}

	// --- La de un vecino ---------------------------------------------------------------------------------

	private static final class Mision {
		private final ServerPlayer j;
		private final UUID id;
		private final String vecino;
		private final Misiones.Historia historia;
		/** Ya ha hecho un clic en dejarla. */
		private boolean seguro;
		/** Lo que acaba de cobrar, mientras se enseña. */
		private Misiones.Cobro cobro;

		Mision(ServerPlayer j, String vecino) {
			this.j = j;
			this.id = j.getUUID();
			this.vecino = vecino;
			this.historia = Misiones.historia(vecino);
		}

		Botones botones(int id, Inventory inventario) {
			return new Botones(id, inventario, this);
		}

		boolean aMano() {
			Vec3 p = Lugares.quien(this.vecino);
			return p != null && Proteccion.ciudad(this.j) && p.distanceToSqr(this.j.position()) < A_MANO * A_MANO;
		}

		Misiones.Estado estado() {
			return Misiones.estado(this.j, this.vecino);
		}

		/** La pregunta que hace, si es lo que toca y se le tiene delante. */
		Misiones.Paso pregunta() {
			Misiones.Paso p = this.vecino.equals(Misiones.activa(this.id)) && this.aMano() ? Misiones.paso(this.id) : null;
			return p != null && p.es("adivina") ? p : null;
		}

		/** Barajadas, pero siempre igual para el mismo jugador: si no, saltarían de sitio al fallar. */
		List<Integer> orden(Misiones.Paso p) {
			List<Integer> l = new ArrayList<>(List.of(0, 1, 2));
			Collections.shuffle(l, new Random(this.id.hashCode() * 31L + p.pregunta.hashCode()));
			return l;
		}

		String saludo() {
			return switch (this.estado()) {
				case DISPONIBLE -> this.historia.ofrece;
				case LISTA -> this.historia.lista;
				default -> this.historia.espera;
			};
		}

		Component titulo(String frase) {
			if (!PaqueteRecursos.tiene(this.j)) {
				return Texto.de("&0&l" + Vecinos.nombre(this.vecino));
			}
			if (this.cobro != null) {
				return this.cobrado();
			}
			Misiones.Capitulo c = Misiones.capitulo(this.id, this.vecino);
			Misiones.Paso p = this.pregunta();
			MutableComponent t = cabecera(this.j, 45, frase, this.vecino)
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("bustos").get(this.vecino).getAsString()))
				.append(nombre(this.j, Vecinos.nombre(this.vecino)))
				.append(LAMINA.pieza(arte("tarjetas")))
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("capitulos").get(Misiones.hechos(this.id, this.vecino)).getAsString()))
				.append(LAMINA.escribir("mision_titulo", 8.6, 12, c.titulo, CLARO));
			List<String> pide = LAMINA.partir(p != null ? p.pregunta : c.pide, 6.4, 152);
			for (int i = 0; i < Math.min(3, pide.size()); i++) {
				t.append(LAMINA.escribir("mision_texto" + i, 6.4, 12, pide.get(i), p != null ? CLARO : SUAVE));
			}
			List<Fila> filas = filas(this.j, this.vecino);
			for (int i = 0; i < Math.min(4, filas.size()); i++) {
				Fila f = filas.get(i);
				int color = f.marca == 2 ? VERDE : f.marca == 1 ? CLARO : APAGADO;
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("marcas").get(i).getAsJsonArray().get(f.marca).getAsString()))
					.append(LAMINA.escribir("mision_fila" + i, 6.4, 20, f.que, color))
					.append(LAMINA.escribir("mision_fila" + i, 6.4, 165 - LAMINA.ancho(f.cuenta, 6.4), f.cuenta, f.marca == 1 ? ORO : color));
			}
			if (p != null) {
				List<Integer> orden = this.orden(p);
				t.append(Pie.rotulo("Elige una respuesta", "")).append(LAMINA.pieza(arte("opciones")));
				for (int i = 0; i < 3; i++) {
					t.append(LAMINA.escribir("mision_opcion" + i, 7, 21, p.opciones.get(orden.get(i)), CLARO));
				}
				return t.append(Pie.volver(true));
			}
			Orden o = this.orden();
			t.append(Pie.rotulo("Recompensa", "Capítulo " + (Misiones.hechos(this.id, this.vecino) + 1) + " de " + this.historia.capitulos.size()));
			this.recompensa(t, "¤", Misiones.paga(this.id, this.vecino), "Por este capítulo", this.ultima() ? "Con este capítulo" : "Al completar su historia", "", this.ultima());
			return t.append(Pie.volver(true)).append(Pie.principal(true, o.dibujo, o.texto));
		}

		/** La ficha de lo que se gana. @param falta lo que se lee debajo del regalo, o vacío */
		private void recompensa(MutableComponent t, String signo, int paga, String uno, String dos, String falta, boolean regalo) {
			t.append(Pie.ficha()).append(LAMINA.pieza(arte("recompensa")))
				.append(LAMINA.escribir("mision_lema", 5.8, 12, uno, SUAVE)).append(LAMINA.escribir("mision_cobro", 13, 38, (signo.equals("+") ? "+" : "") + paga, ORO))
				.append(LAMINA.escribir("mision_lema", 5.8, 97, dos, SUAVE));
			List<String> l = LAMINA.partir(this.historia.premio, 6.2, 48);
			for (int i = 0; i < Math.min(2, l.size()); i++) {
				t.append(LAMINA.escribir("mision_regalo" + (l.size() > 1 ? i : ""), 6.2, 119, l.get(i), regalo ? ORO : CLARO));
			}
			t.append(LAMINA.escribir("mision_falta", 5.8, 97, falta, regalo ? VERDE : SUAVE));
		}

		String falta() {
			int n = this.historia.capitulos.size() - this.cobro.capitulo() - 1;
			return n == 0 ? "Póntelo con clic derecho" : n == 1 ? "Falta un capítulo" : "Faltan " + n + " capítulos";
		}

		/** Cómo sigue la historia y lo que ha recibido. */
		private Component cobrado() {
			boolean fin = this.cobro.fin();
			MutableComponent t = cabecera(this.j, 45, this.historia.lista, this.vecino)
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("bustos").get(this.vecino).getAsString()))
				.append(nombre(this.j, Vecinos.nombre(this.vecino)))
				.append(LAMINA.pieza(arte("cobrado")))
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("capitulos").get(this.cobro.capitulo() + 1).getAsString()))
				.append(LAMINA.escribir("mision_titulo", 8.6, 12, fin ? "Historia completada" : "Capítulo completado", fin ? ORO : VERDE));
			List<String> l = LAMINA.partir(Vecinos.historia(this.j, this.vecino, this.cobro.capitulo()), 6.4, 152);
			for (int i = 0; i < Math.min(9, l.size()); i++) {
				t.append(LAMINA.escribir("mision_texto" + i, 6.4, 12, l.get(i), CLARO));
			}
			t.append(Pie.rotulo("Has recibido", "Tienes ¤" + Texto.numero(Parcelas.cuenta(this.id).monedas)));
			this.recompensa(t, "+", this.cobro.paga(), "Por el capítulo", fin ? "Regalo" : "Al completar su historia", this.falta(), fin);
			return t.append(Pie.solo(true, Pie.ACEPTAR, "Continuar"));
		}

		boolean ultima() {
			return Misiones.hechos(this.id, this.vecino) == this.historia.capitulos.size() - 1;
		}

		/** El botón de abajo: siempre hay uno solo. */
		record Orden(String dibujo, String texto, Item icono, Consumer<Botones> accion) {
		}

		Orden orden() {
			boolean aMano = this.aMano();
			switch (this.estado()) {
				case DISPONIBLE -> {
					return aMano ? new Orden("aceptar", "Aceptar", Items.EMERALD, b -> {
						if (Misiones.aceptar(this.j, this.vecino)) {
							b.seguir(Misiones.segundos(this.j) > 0 ? "" : this.historia.espera);
						}
					}) : new Orden(Pie.OTRO, "Habla con " + this.historia.corto, Items.COMPASS, b -> b.buscar());
				}
				case LISTA -> {
					return aMano ? new Orden(Pie.ENTREGAR, Misiones.capitulo(this.id, this.vecino).entrega.isEmpty() ? "Completar" : "Entregar", Items.CHEST, b -> {
						this.cobro = Misiones.entregar(this.j);
						b.seguir(this.cobro == null ? this.historia.espera : Vecinos.historia(this.j, this.vecino, this.cobro.capitulo()));
					}) : new Orden(Pie.OTRO, "Vuelve con " + this.historia.corto, Items.COMPASS, b -> b.buscar());
				}
				default -> {
					if (aMano && Misiones.parado(this.j)) {
						return new Orden("aceptar", "Empezar", Items.CLOCK, b -> {
							Misiones.correr(this.j);
							b.seguir("");
						});
					}
					return this.seguro ? new Orden("seguro", "Sí, dejarla", Items.BARRIER, b -> {
						Misiones.dejar(this.j);
						b.irse(MenuMisiones::libreta);
					}) : new Orden(Pie.OTRO, "Dejar la misión", Items.BARRIER, b -> {
						this.seguro = true;
						b.seguir("¿Quieres dejar la misión? Podrás repetirla cuando quieras.");
					});
				}
			}
		}
	}

	private static final class Botones extends Botonera {
		private final Mision m;

		Botones(int id, Inventory inventario, Mision m) {
			super(id, inventario, m.j);
			this.m = m;
			this.colocar();
		}

		@Override
		protected Component titulo(String frase) {
			return this.m.titulo(frase);
		}

		@Override
		protected void decir(String frase) {
			this.jugador.sendSystemMessage(Chat.vecino(this.m.vecino, frase));
		}

		/** Bedrock ya parte las líneas por donde caben. */
		private List<String> parrafo(String texto) {
			return this.tactil ? List.of(texto) : LAMINA.partir(texto, 6.4, 152);
		}

		/** Contesta y sigue abierto; sin nada que decir, se cierra: hay prisa. */
		void seguir(String frase) {
			if (frase.isEmpty()) {
				this.cerrar();
			} else {
				this.contestar(frase);
			}
		}

		/** Lo cobrado, y de vuelta a su menú si hoy aún puede seguir con él. */
		private void ensenar() {
			ItemStack monedas = icono(Items.GOLD_INGOT, "&e¤" + this.m.cobro.paga(), "&7Ahora tienes &f¤" + Parcelas.cuenta(this.m.id).monedas);
			ItemStack premio = Misiones.premio(this.jugador, this.m.vecino);
			if (!this.m.cobro.fin()) {
				premio.set(DataComponents.LORE, new ItemLore(List.of(linea("&7Premio al completar su historia"), linea("&7" + this.m.falta()))));
			}
			if (this.dibujado) {
				this.nota(FICHA + 9, 4, monedas);
				this.poner(FICHA + 14, premio);
			} else {
				String[] l = this.parrafo(Vecinos.historia(this.jugador, this.m.vecino, this.m.cobro.capitulo())).stream().map(x -> "&f" + x).toArray(String[]::new);
				this.poner(4, icono(Items.WRITTEN_BOOK, this.m.cobro.fin() ? "&6&lHistoria completada" : "&a&lCapítulo completado", l));
				this.poner(21, monedas);
				this.poner(23, premio);
			}
			this.boton(this.pie(), 9, 1, icono(Items.DYE.pick(DyeColor.LIME), "&a&lContinuar"), x -> this.irse(j -> {
				if (Misiones.estado(j, this.m.vecino) == Misiones.Estado.DISPONIBLE) {
					abrir(j, this.m.vecino);
				}
			}));
		}

		void buscar() {
			this.irse(j -> Seguimiento.buscar(j, this.m.vecino));
		}

		@Override
		protected void rellenar() {
			if (this.m.cobro != null) {
				this.ensenar();
				return;
			}
			Misiones.Paso p = this.m.pregunta();
			Misiones.Capitulo c = Misiones.capitulo(this.m.id, this.m.vecino);
			if (!this.dibujado) {
				List<String> l = new ArrayList<>(List.of("&7Capítulo " + (Misiones.hechos(this.m.id, this.m.vecino) + 1) + " de " + this.m.historia.capitulos.size()));
				this.parrafo(p != null ? p.pregunta : c.pide).forEach(x -> l.add("&f" + x));
				this.poner(4, icono(Items.WRITTEN_BOOK, "&6&l" + c.titulo, l.toArray(String[]::new)));
			}
			if (p != null) {
				List<Integer> orden = this.m.orden(p);
				for (int i = 0; i < 3; i++) {
					int cual = orden.get(i);
					this.boton((this.entero() ? FICHA : 27) + 9 * i, 9, 1, icono(Items.PAPER, "&f" + p.opciones.get(cual)), x -> {
						boolean bien = Misiones.responder(this.jugador, cual);
						this.contestar(bien ? this.m.saludo() : p.falla);
					}, 5, 139.6 + 18 * i, 166, 15.8);
				}
				this.boton(this.entero() ? PIE : 53, this.entero() ? 3 : 1, 1, icono(Items.ARROW, "&fVolver"), x -> this.irse(MenuMisiones::libreta));
				return;
			}
			if (!this.dibujado) {
				List<Fila> filas = filas(this.jugador, this.m.vecino);
				for (int i = 0; i < filas.size(); i++) {
					Fila f = filas.get(i);
					this.poner(22 + (i * 2 - filas.size() + 1), icono(
						f.marca == 2 ? Items.DYE.pick(DyeColor.LIME) : f.marca == 1 ? Items.DYE.pick(DyeColor.YELLOW) : Items.DYE.pick(DyeColor.GRAY),
						(f.marca == 2 ? "&a✔ " : f.marca == 1 ? "&e" : "&7") + f.que, f.cuenta.isEmpty() ? new String[0] : new String[] {"&f" + f.cuenta}
					));
				}
			}
			ItemStack pago = icono(Items.GOLD_INGOT, "&eRecompensa: ¤" + Misiones.paga(this.m.id, this.m.vecino), this.m.ultima()
				? "&7Y además: &f" + this.m.historia.premio : "&7Al completar los cinco capítulos: &f" + this.m.historia.premio);
			Mision.Orden o = this.m.orden();
			ItemStack volver = icono(Items.ARROW, "&fVolver");
			if (this.entero()) {
				this.nota(FICHA + 9, 4, pago);
				ItemStack premio = Misiones.premio(this.jugador, this.m.vecino);
				premio.set(DataComponents.LORE, new ItemLore(List.of(linea("&7Regalo al completar su historia"))));
				this.poner(FICHA + 14, premio);
				this.boton(PIE, 3, 1, volver, x -> this.irse(MenuMisiones::libreta));
				this.boton(PIE + 3, 6, 1, icono(o.icono, "&f&l" + o.texto), x -> o.accion.accept(this));
				return;
			}
			this.poner(45, pago);
			// Sin dibujo, el icono sale en la casilla del centro.
			this.boton(47, 5, 1, icono(o.icono, "&f&l" + o.texto), x -> o.accion.accept(this));
			this.boton(53, 1, 1, volver, x -> this.irse(MenuMisiones::libreta));
		}
	}

	// --- La libreta ---------------------------------------------------------------------------------------

	private static final class Libreta extends Botonera {
		/** Lo que lleva la misión en curso donde no se ve la etiqueta dibujada. */
		private static final String EN_CURSO = " &8· &e&lEN CURSO";
		/** De quién se ve lo pendiente abajo. */
		private String elegido;
		/** En Bedrock, si se está viendo solo lo del elegido. */
		private boolean ficha;

		Libreta(int id, Inventory inventario, ServerPlayer j) {
			super(id, inventario, j);
			this.elegido = primero(j);
			this.colocar();
		}

		/** El de la misión en marcha o, si no hay, la historia empezada que va más adelantada. */
		static String primero(ServerPlayer j) {
			UUID id = j.getUUID();
			String activa = Misiones.activa(id);
			return activa != null ? activa : Misiones.vecinos().stream().filter(v -> !Misiones.terminada(id, v)).max(Comparator.comparingInt((String v) -> Misiones.hechos(id, v)).thenComparing(v -> -Misiones.vecinos().indexOf(v)))
				.orElse(Misiones.vecinos().getFirst());
		}

		/** Lo que se lee abajo de ese vecino: qué toca, cómo va y la cuenta. */
		private static Avance pendiente(ServerPlayer j, String v) {
			UUID id = j.getUUID();
			if (v.equals(Misiones.activa(id))) {
				return avance(j, v);
			}
			Misiones.Historia h = Misiones.historia(v);
			if (Misiones.terminada(id, v)) {
				return new Avance("Historia completada. Te regaló: " + h.premio, "", 1);
			}
			int n = Misiones.hechos(id, v);
			String capitulo = "capítulo " + (n + 1) + " de " + h.capitulos.size();
			return new Avance(
				Misiones.activa(id) != null ? "Termina antes la misión de " + Misiones.corto(Misiones.activa(id)) : Misiones.quedanHoy(id) == 0 ? "Disponible mañana, " + capitulo : "Ve a hablar con " + h.corto + ", " + capitulo, "¤" + Misiones.paga(id, v), 0
			);
		}

		private static String nombre(ServerPlayer j, String v) {
			return Misiones.terminada(j.getUUID(), v) ? Vecinos.nombre(v) : Misiones.capitulo(j.getUUID(), v).titulo;
		}

		private static String frase(ServerPlayer j) {
			int n = Misiones.historias(j.getUUID()), todas = Misiones.vecinos().size();
			if (n == todas) {
				return "Has completado todas las historias de la ciudad. ¡Enhorabuena!";
			}
			if (Misiones.activa(j.getUUID()) == null && Misiones.quedanHoy(j.getUUID()) == 0) {
				return "Ya has completado los " + Misiones.TOPE + " de hoy.";
			}
			int quedan = Misiones.quedanHoy(j.getUUID());
			return (n == 0 ? "Cada vecino tiene una historia. " : "Historias completadas: " + n + " de " + todas + ". ") + (quedan == 1 ? "Hoy te queda un capítulo." : "Hoy te quedan " + quedan + " capítulos.");
		}

		static Component titulo(ServerPlayer j, String elegido) {
			UUID id = j.getUUID();
			if (!PaqueteRecursos.tiene(j)) {
				return Texto.de("&0&lMisiones &8· &0" + Misiones.historias(id) + " de " + Misiones.vecinos().size());
			}
			String activa = Misiones.activa(id);
			MutableComponent t = cabecera(j, "vecinos", "Misiones", frase(j), 103).append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("ojo").get(Parcelas.cuenta(id).avanceVisto).getAsString()));
			List<String> todos = Misiones.vecinos();
			for (int i = 0; i < todos.size(); i++) {
				String v = todos.get(i);
				int n = Misiones.hechos(id, v);
				boolean suya = v.equals(activa);
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("marcos").getAsJsonArray(v).get(v.equals(elegido) ? 3 : Misiones.terminada(id, v) ? 2 : n > 0 ? 1 : 0).getAsString()))
					.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("caras").getAsJsonArray(v).get(n > 0 || suya ? 1 : 0).getAsString()))
					.append(LAMINA.escribir("mision_vecino" + i / 3, 6.2, 26.6 + 54 * (i % 3), LAMINA.recortar(nombreCorto(v), 6.2, 32), CLARO))
					.append(suya ? LAMINA.pieza(LAMINA.datos.getAsJsonObject("curso").get(v).getAsString()) : LAMINA.pieza(LAMINA.datos.getAsJsonObject("puntos").getAsJsonArray(v).get(Math.min(5, n)).getAsString()));
			}
			t.append(LAMINA.centrar("mision_suma0", 5.8, 142, "Completadas", SUAVE)).append(LAMINA.centrar("mision_suma1", 6.6, 142, Misiones.historias(id) + " de " + todos.size(), ORO));
			Avance a = pendiente(j, elegido);
			boolean suya = elegido.equals(activa);
			Misiones.Historia h = Misiones.historia(elegido);
			t.append(Pie.rotulo(suya ? "Tu misión" : "Misión elegida", Misiones.terminada(id, elegido) ? "" : "Capítulo " + (Misiones.hechos(id, elegido) + 1) + " de " + h.capitulos.size()))
				.append(Pie.ficha()).append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("activa").get(elegido).getAsString()))
				.append(LAMINA.escribir("mision_activa", 8, 60, LAMINA.recortar(nombre(j, elegido), 8, suya ? 72 : 106), CLARO))
				.append(LAMINA.escribir("mision_quien", 5.8, 60, Vecinos.nombre(elegido), SUAVE));
			List<String> que = LAMINA.partir(a.que, 6.2, 106);
			for (int i = 0; i < Math.min(2, que.size()); i++) {
				t.append(LAMINA.escribir("mision_objetivo" + i, 6.2, 60, que.get(i), CLARO));
			}
			if (suya || Misiones.terminada(id, elegido)) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("progreso").get(Math.clamp(Math.round(a.lleno * 10), 0, 10)).getAsString()))
					.append(LAMINA.escribir("mision_cuenta", 5.8, 166 - LAMINA.ancho(a.cuenta, 5.8), a.cuenta, a.lleno >= 1 ? VERDE : ORO));
			} else {
				t.append(LAMINA.escribir("mision_premio", 5.8, 60, "Recompensa", SUAVE)).append(LAMINA.escribir("mision_premio_valor", 8, 65 + LAMINA.ancho("Recompensa", 5.8), a.cuenta, ORO));
			}
			if (suya) {
				t.append(LAMINA.pieza(arte("en_curso")));
			}
			Ir ir = ir(j, elegido);
			return t.append(Pie.volver(true)).append(Pie.principal(true, ir.accion == null ? Pie.DEJAR : Pie.ACEPTAR, ir.texto));
		}

		/** Sin «don» ni «la abuela»: en una casilla no caben. */
		private static String nombreCorto(String v) {
			String n = Misiones.historia(v).corto;
			return n.substring(n.lastIndexOf(' ') + 1);
		}

		/** Lo que hace el botón principal con ese vecino. @param accion null si ahora no hay nada que hacer */
		private record Ir(String texto, Consumer<ServerPlayer> accion) {
		}

		private static Ir ir(ServerPlayer j, String v) {
			UUID id = j.getUUID();
			String activa = Misiones.activa(id);
			if (v.equals(activa)) {
				return new Ir("Ver la misión", q -> abrir(q, activa));
			}
			if (Misiones.terminada(id, v)) {
				return new Ir("Historia completada", null);
			}
			if (activa != null) {
				return new Ir("Ver la misión de " + nombreCorto(activa), q -> abrir(q, activa));
			}
			return Misiones.quedanHoy(id) == 0 ? new Ir("Disponible mañana", null) : new Ir("Ir con " + Misiones.historia(v).corto, q -> {
				if (Viajes.enCasa(q)) {
					Seguimiento.buscar(q, v);
				}
			});
		}

		@Override
		protected Component titulo(String frase) {
			return titulo(this.jugador, this.elegido);
		}

		@Override
		protected void decir(String frase) {
		}

		/** En Bedrock, la misión elegida encabeza la lista y cada vecino lleva su cara. */
		@Override
		protected int primero() {
			return 49;
		}

		@Override
		protected String imagen(int hueco) {
			int i = hueco % 9 - 1 + (hueco - 10) / 18 * 7;
			return hueco >= 10 && hueco < 44 && i < Misiones.vecinos().size() ? "calvoscraft/" + Misiones.vecinos().get(i) : null;
		}

		/** Lo que en Java se lee abajo al elegir a un vecino. */
		private void enFicha() {
			String v = this.elegido;
			UUID id = this.jugador.getUUID();
			Misiones.Historia h = Misiones.historia(v);
			boolean fin = Misiones.terminada(id, v);
			Avance a = pendiente(this.jugador, v);
			Ir ir = ir(this.jugador, v);
			this.poner(0, icono(Items.WRITABLE_BOOK, "&6&l" + nombre(this.jugador, v), fin ? new String[] {"&a" + a.que} : new String[] {
				"&f" + a.que, (v.equals(Misiones.activa(id)) ? "&7Progreso: &f" : "&7Recompensa: &e") + a.cuenta, "&7Regalo al completar su historia: &f" + h.premio
			}));
			if (ir.accion != null) {
				this.boton(49, 1, 1, icono(Items.COMPASS, "&a" + ir.texto), x -> this.irse(ir.accion));
			}
			this.boton(53, 1, 1, icono(Items.ARROW, "&fVolver"), x -> this.ver(false));
		}

		private void ver(boolean ficha) {
			this.ficha = ficha;
			this.contestar(ficha ? Vecinos.nombre(this.elegido) + "." : frase(this.jugador));
		}

		@Override
		protected void rellenar() {
			if (this.ficha) {
				this.enFicha();
				return;
			}
			UUID id = this.jugador.getUUID();
			int modo = Parcelas.cuenta(id).avanceVisto;
			this.boton(this.entero() ? PIE : 53, this.entero() ? 3 : 1, 1, icono(Items.ARROW, "&fVolver"), x -> this.irse(Perfil::volver));
			// En una lista, los ajustes van al final.
			this.boton(this.tactil ? 52 : 8, 1, 1, icono(Items.ENDER_EYE, "&fMostrar el objetivo en pantalla: &e" + MODOS[modo], "&7Haz clic para cambiarlo"), x -> {
				Parcelas.cambiar(id, c -> c.avanceVisto = (c.avanceVisto + 1) % MODOS.length);
				this.contestar(this.tactil ? frase(this.jugador) : "");
			}, 150, 18.4, 22, 12);
			String activa = Misiones.activa(id);
			List<String> todos = Misiones.vecinos();
			for (int i = 0; i < todos.size(); i++) {
				String v = todos.get(i);
				Misiones.Historia h = Misiones.historia(v);
				int n = Misiones.hechos(id, v);
				boolean fin = Misiones.terminada(id, v), suya = v.equals(activa);
				ItemStack icono = icono(
					this.dibujado ? Items.PLAYER_HEAD : Items.LEATHER_HELMET, (fin ? "&a✔ " : suya ? "&6" : "&f") + Vecinos.nombre(v) + (suya && !this.dibujado ? EN_CURSO : ""),
					fin ? "&aHistoria completada" : (suya ? "&eEn curso: &f" : "&7Pendiente: &f") + Misiones.capitulo(id, v).titulo,
					fin ? "&7Regalo: &f" + h.premio : "&7Capítulo &f" + (n + 1) + " de " + h.capitulos.size() + " &8· &e¤" + Misiones.paga(id, v), fin ? "" : "&7Regalo final: &f" + h.premio
				);
				if (!this.dibujado) {
					// Su gorro: es el premio de su historia y así se distinguen unos de otros.
					icono.set(DataComponents.DYED_COLOR, new DyedItemColor(tinte(v)));
					icono.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
					icono.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.DYED_COLOR, true));
					icono.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, v.equals(this.elegido));
				}
				boolean ancha = this.entero();
				int hueco = ancha ? 9 + 3 * (i % 3) + 9 * (i / 3) : 10 + i % 7 + i / 7 * 18;
				this.boton(hueco, ancha ? 3 : 1, 1, icono, x -> {
					this.elegido = v;
					if (this.tactil) {
						this.ver(true);
					} else {
						this.contestar("");
					}
				}, 7.6 + 54 * (i % 3), 35.6 + 18 * (i / 3), 52.8, 16.8);
			}
			String v = this.elegido;
			Avance a = pendiente(this.jugador, v);
			Ir ir = ir(this.jugador, v);
			Consumer<ServerPlayer> accion = ir.accion == null ? x -> {
			} : x -> this.irse(ir.accion);
			if (this.entero()) {
				this.boton(PIE + 3, 6, 1, icono(Items.WRITABLE_BOOK, "&f&l" + ir.texto), accion);
				return;
			}
			boolean suya = v.equals(activa);
			if (this.tactil && ir.accion == null) {
				// Un botón que no hace nada cerraría el formulario: se lee arriba.
				this.poner(49, icono(Items.WRITABLE_BOOK, "&6&l" + nombre(this.jugador, v), "&f" + a.que + (a.cuenta.isEmpty() ? "" : ": &e" + a.cuenta)));
				return;
			}
			this.boton(45, 9, 1, icono(Items.WRITABLE_BOOK, "&6&l" + nombre(this.jugador, v) + (suya ? EN_CURSO : ""), "&f" + a.que + (a.cuenta.isEmpty() ? "" : ": &e" + a.cuenta), ir.accion == null ? "" : "&7Haz clic: " + ir.texto.substring(0, 1).toLowerCase() + ir.texto.substring(1)), accion);
		}
	}

	/** El objetivo de la misión en marcha y cuánto lleva, en una línea. */
	static String[] enMarcha(ServerPlayer j) {
		Avance a = avance(j, Misiones.activa(j.getUUID()));
		return new String[] {a.que, a.cuenta};
	}

	private record Avance(String que, String cuenta, float lleno) {
	}

	/** Lo que toca ahora, en una línea. */
	private static Avance avance(ServerPlayer j, String vecino) {
		if (Misiones.estado(j, vecino) == Misiones.Estado.LISTA) {
			return new Avance("Vuelve con " + Misiones.historia(vecino).corto, "Lista", 1);
		}
		List<Fila> filas = filas(j, vecino);
		return filas.stream().filter(f -> f.marca == 1).findFirst().map(f -> new Avance(f.que, f.cuenta, 0)).orElse(new Avance(filas.getLast().que, filas.getLast().cuenta, 0));
	}
}
