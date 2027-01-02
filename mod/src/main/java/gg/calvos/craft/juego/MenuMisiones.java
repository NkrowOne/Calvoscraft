package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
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
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ARGB;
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
	/** Los de las cabeceras: herramientas/generar_paisajes.py. */
	private static final Lamina PAISAJES = new Lamina("paisajes.json", "paisajes");
	static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, APAGADO = 0x66779F, VERDE = 0x7FE09A, ORO = 0xFFD66E, TINTA = 0x3E2608, SALUDO = 0xEFF4FF;
	/** El azul de la casa: el de las ventanas y el de los menús que no tienen color propio. */
	static final int AZUL = 0x2F65AE;
	/** Hasta dónde llega la voz: más lejos solo se consulta. */
	private static final double A_MANO = 7;
	/** Lo que acompaña al título de la historia semanal. */
	private static final String TIRADAS = "Y " + Serie.TIRADAS + " tiradas gratis";
	private static final String[] MODOS = {"solo cuando hay cambios", "siempre", "nunca"};

	private MenuMisiones() {
	}

	static int tinte(String vecino) {
		return LAMINA.datos.getAsJsonObject("tintes").get(vecino).getAsInt();
	}

	/** Lo que trata ahora con ese vecino, al hacerle clic o desde su puesto. */
	static void abrir(ServerPlayer j, String vecino) {
		Misiones.Cometido que = Misiones.con(j.getUUID(), vecino);
		if (que != null) {
			abrir(j, que, Vecinos.atiende(vecino));
		}
	}

	/** @param puesto si en lugar de volver a la libreta se pasa a la tienda de quien lo encarga */
	private static void abrir(ServerPlayer j, Misiones.Cometido que, boolean puesto) {
		if (que.deFiesta()) { // El menú dibujado solo tiene la cara de quien cuenta su propia historia.
			Fiestas.abrir(j, que, null);
			return;
		}
		Mision m = new Mision(j, que, puesto);
		Botonera.mostrar(j, Formularios.usa(j) ? "«" + m.saludo() + "»" : m.saludo(), m::botones);
	}

	static void libreta(ServerPlayer j) {
		Botonera.mostrar(j, Libreta.frase(j), (id, inventario) -> new Libreta(id, inventario, j));
	}

	static String arte(String clave) {
		return LAMINA.datos.get(clave).getAsString();
	}

	static MutableComponent cabecera(ServerPlayer j, int x, String frase, String vecino) {
		return cabecera(j, x, frase, 126, color(vecino), Titulos.escena("vecinos"), true);
	}

	/** Con la figura del menú y su nombre delante de la frase. */
	static MutableComponent cabecera(ServerPlayer j, String figura, String nombre, String frase, int ancho) {
		return cabecera(j, Titulos.TEXTO, frase, ancho, Titulos.color(figura), Titulos.escena(figura), true).append(Titulos.figura(figura)).append(titular(j, Titulos.TEXTO, nombre));
	}

	/** El nombre de un menú, tan grande como quepa al lado de las monedas. */
	static MutableComponent titular(ServerPlayer j, int x, String nombre) {
		return titular(j, x, nombre, new Letra("mision_grande", 13), new Letra("mision_mediana", 10.4), new Letra("mision_nombre", 8.6));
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

	/**
	 * @param ancho lo que puede ocupar la frase
	 * @param escena su paisaje (ver Titulos.escena), o null
	 * @param saldo si enseña sus monedas: donde no se compra nada, el sitio es para el nombre
	 */
	static MutableComponent cabecera(ServerPlayer j, int x, String frase, int ancho, int color, String escena, boolean saldo) {
		MutableComponent t = Component.empty()
			.append(LAMINA.pieza(arte("fondo"), filo(color))).append(LAMINA.pieza(arte("cuerpo"), panel(color))).append(LAMINA.pieza(arte("cabecera"), color));
		int alto = ancho, monedas = Parcelas.cuenta(j.getUUID()).monedas;
		if (saldo) {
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
		double letra = larga ? 5.8 : 6.6;
		if (escena != null) {
			t.append(paisaje(escena, x + 3 + l.stream().limit(2).mapToDouble(v -> LAMINA.ancho(v, letra)).max().orElse(0)));
		}
		if (saldo) {
			t.append(Monedero.cabecera(monedas));
		}
		for (int i = 0; i < Math.min(2, l.size()); i++) {
			t.append(LAMINA.escribir(larga ? "mision_menuda" + i : "mision_frase" + (l.size() > 1 ? i : ""), letra, x, l.get(i), SALUDO));
		}
		return t;
	}

	/** El paisaje, a la derecha de la frase: las dos primeras columnas, a medio ver. Con una frase larga no se dibuja: se quedaría en un retal. */
	private static MutableComponent paisaje(String escena, double desde) {
		JsonArray luces = PAISAJES.datos.getAsJsonObject("escenas").getAsJsonArray(escena);
		int x = PAISAJES.datos.get("x").getAsInt(), paso = PAISAJES.datos.get("columna").getAsInt(), n = luces.get(0).getAsString().length(), primera = Math.clamp((int) Math.ceil((desde - x) / paso), 0, n);
		if (n - primera < 6) {
			return Component.empty();
		}
		StringBuilder s = new StringBuilder();
		for (int c = primera; c < n; c++) {
			s.append(luces.get(Math.min(c - primera, luces.size() - 1)).getAsString().charAt(c)).append(Lamina.mover(-1));
		}
		return PAISAJES.en(s.toString(), x + primera * paso, (n - primera) * paso - 1, 0xFFFFFF);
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

	/** Una línea de lo que hay que hacer. @param marca 0, por descubrir; 1, lo que toca; 2, hecha. @param lleno cuánto lleva, de 0 a 1. @param cosa lo que se entrega, o nada */
	private record Fila(int marca, String que, String cuenta, float lleno, ItemStack cosa) {
		Fila(int marca, String que, String cuenta, float lleno) {
			this(marca, que, cuenta, lleno, ItemStack.EMPTY);
		}
	}

	private static boolean aMano(ServerPlayer j, String vecino) {
		Vec3 p = Lugares.quien(vecino);
		return p != null && Proteccion.ciudad(j) && p.distanceToSqr(j.position()) < A_MANO * A_MANO;
	}

	/** Si es lo que tiene en marcha. */
	private static boolean suya(UUID id, Misiones.Cometido m) {
		return m != null && m.clave().equals(Parcelas.cuenta(id).mision);
	}

	/** Las partes ya descubiertas y lo que hay que llevar. */
	private static List<Fila> filas(ServerPlayer j, Misiones.Cometido m) {
		UUID id = j.getUUID();
		boolean mia = suya(id, m);
		int van = mia ? Parcelas.cuenta(id).paso : 0;
		Misiones.Capitulo c = m.capitulo();
		List<Fila> l = new ArrayList<>();
		for (int i = 0; i < c.pasos.size(); i++) {
			Misiones.Paso p = c.pasos.get(i);
			boolean toca = i == van && mia;
			String cuenta = p.n < 2 ? "" : toca ? Misiones.llevo(j) + " de " + p.n + p.unidad : p.n + (p.unidad.isEmpty() && !p.es("cuenta") && !p.accion() ? " s" : p.unidad);
			l.add(i > van ? new Fila(0, "Por descubrir", "", 0) : new Fila(i < van ? 2 : 1, p.que, i < van ? "" : p.conPrisa() && p.segundos > 0 ? p.segundos + " s" : cuenta, i < van ? 1 : toca && p.n > 1 ? (float) Misiones.llevo(j) / p.n : 0));
		}
		for (Misiones.Entrega e : c.entrega) {
			int tiene = Math.min(e.n, e.tiene(j));
			l.add(new Fila(tiene >= e.n ? 2 : van < c.pasos.size() ? 0 : 1, e.que, tiene + " de " + e.n, (float) tiene / e.n, e.muestra()));
		}
		return l;
	}

	// --- La de un vecino ---------------------------------------------------------------------------------

	private static final class Mision {
		private final ServerPlayer j;
		private final UUID id;
		private final Misiones.Cometido que;
		private final String vecino;
		private final Misiones.Historia historia;
		private final boolean puesto;
		/** Ya ha hecho un clic en dejarla. */
		private boolean seguro;
		/** Lo que acaba de cobrar, mientras se enseña. */
		private Misiones.Cobro cobro;

		Mision(ServerPlayer j, Misiones.Cometido que, boolean puesto) {
			this.j = j;
			this.id = j.getUUID();
			this.que = que;
			this.vecino = que.quien();
			this.historia = Misiones.historia(this.vecino);
			this.puesto = puesto && this.aMano();
		}

		Botones botones(int id, Inventory inventario) {
			return new Botones(id, inventario, this);
		}

		boolean aMano() {
			return MenuMisiones.aMano(this.j, this.vecino);
		}

		Misiones.Estado estado() {
			return Misiones.estado(this.j, this.que);
		}

		/** La pregunta que hace, si es lo que toca y se le tiene delante. */
		Misiones.Paso pregunta() {
			Misiones.Paso p = suya(this.id, this.que) && this.aMano() ? Misiones.paso(this.id) : null;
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
				case DISPONIBLE -> this.que.deSerie() ? this.que.capitulo().ofrece : this.historia.ofrece;
				case LISTA -> this.historia.lista;
				default -> this.historia.espera;
			};
		}

		/** @param salida el dibujo del botón de la izquierda */
		Component titulo(String frase, Component salida) {
			if (!PaqueteRecursos.tiene(this.j)) {
				return Texto.de("&0&l" + Vecinos.nombre(this.vecino));
			}
			if (this.cobro != null) {
				return this.cobrado();
			}
			Misiones.Capitulo c = this.que.capitulo();
			Misiones.Paso p = this.pregunta();
			MutableComponent t = cabecera(this.j, 45, frase, this.vecino)
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("bustos").get(this.vecino).getAsString()))
				.append(nombre(this.j, Vecinos.nombre(this.vecino)))
				.append(LAMINA.pieza(arte("tarjetas")))
				.append(this.puntos(this.que.n()))
				.append(LAMINA.escribir("mision_titulo", 8.6, 12, c.titulo, CLARO));
			List<String> pide = LAMINA.partir(p != null ? p.pregunta : c.pide, 6.4, 152);
			for (int i = 0; i < Math.min(3, pide.size()); i++) {
				t.append(LAMINA.escribir("mision_texto" + i, 6.4, 12, pide.get(i), p != null ? CLARO : SUAVE));
			}
			List<Fila> filas = filas(this.j, this.que);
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
				return t.append(salida);
			}
			Orden o = this.orden();
			t.append(Pie.rotulo("Recompensa", this.cual()));
			boolean ultima = this.que.ultimo();
			this.recompensa(t, "", this.que.paga(), this.que.recado() ? "Por este recado" : "Por este capítulo", ultima ? "Con este capítulo" : this.completar(), this.que.recado() ? "Al terminar, vuelve con " + Misiones.corto(this.vecino) : this.que.deSerie() ? TIRADAS : "", ultima);
			return t.append(salida).append(Pie.principal(true, o.dibujo, o.texto, color(this.vecino)));
		}

		/** Los cinco de la historia de un vecino. La semanal tiene más y un recado, ninguno. */
		private Component puntos(int hechos) {
			return this.que.recado() || this.que.deSerie() ? Component.empty() : LAMINA.pieza(LAMINA.datos.getAsJsonArray("capitulos").get(hechos).getAsString());
		}

		/** A qué parte de la historia corresponde. */
		String cual() {
			return this.que.recado() ? "Recado" : "Capítulo " + (this.que.n() + 1) + " de " + this.que.de();
		}

		String completar() {
			return this.que.deSerie() ? "Al completar la historia" : "Al completar su historia";
		}

		/** Lo que se gana al completar la historia. */
		String premio() {
			return this.que.deSerie() ? "Título «" + Serie.TITULO.nombre() + "»" : this.historia.premio;
		}

		ItemStack regalo() {
			return this.que.deSerie() ? Botonera.icono(Items.NAME_TAG, "&6" + this.premio()) : Misiones.premio(this.j, this.vecino);
		}

		/** Lo que cuenta al terminar. */
		String relato() {
			return this.que.capitulo().despues != null ? this.que.capitulo().despues : Vecinos.historia(this.j, this.vecino, this.que.n());
		}

		/** La ficha de lo que se gana. @param falta lo que se lee debajo del regalo, o vacío */
		private void recompensa(MutableComponent t, String signo, int paga, String uno, String dos, String falta, boolean regalo) {
			t.append(Pie.ficha());
			if (this.que.recado()) { // Sin regalo: solo las monedas.
				t.append(LAMINA.centrar("mision_lema", 5.8, 88, uno, SUAVE)).append(LAMINA.centrar("mision_cobro", 13, 88, signo + "¤" + paga, ORO)).append(LAMINA.centrar("mision_falta", 5.8, 88, falta, SUAVE));
				return;
			}
			t.append(LAMINA.pieza(arte("recompensa")))
				.append(LAMINA.escribir("mision_lema", 5.8, 12, uno, SUAVE)).append(LAMINA.escribir("mision_cobro", 13, 38, signo + paga, ORO))
				.append(LAMINA.escribir("mision_lema", 5.8, 97, dos, SUAVE));
			List<String> l = LAMINA.partir(this.premio(), 6.2, 48);
			for (int i = 0; i < Math.min(2, l.size()); i++) {
				t.append(LAMINA.escribir("mision_regalo" + (l.size() > 1 ? i : ""), 6.2, 119, l.get(i), regalo ? ORO : CLARO));
			}
			t.append(LAMINA.escribir("mision_falta", 5.8, 97, falta, regalo ? VERDE : SUAVE));
		}

		String falta() {
			int n = this.que.de() - this.que.n() - 1;
			if (this.que.recado()) {
				return "";
			}
			if (this.que.deSerie()) {
				return n == 0 ? TIRADAS : Serie.toca(this.id) == null ? "El siguiente llega el lunes" : "Ya puedes seguir";
			}
			return n == 0 ? "Póntelo con clic derecho" : n == 1 ? "Falta un capítulo" : "Faltan " + n + " capítulos";
		}

		/** Cómo sigue la historia y lo que ha recibido. */
		private Component cobrado() {
			boolean fin = this.cobro.fin();
			MutableComponent t = cabecera(this.j, 45, this.historia.lista, this.vecino)
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("bustos").get(this.vecino).getAsString()))
				.append(nombre(this.j, Vecinos.nombre(this.vecino)))
				.append(LAMINA.pieza(arte("cobrado")))
				.append(this.puntos(this.que.n() + 1))
				.append(LAMINA.escribir("mision_titulo", 8.6, 12, this.completado(), fin ? ORO : VERDE));
			List<String> l = LAMINA.partir(this.relato(), 6.4, 152);
			for (int i = 0; i < Math.min(9, l.size()); i++) {
				t.append(LAMINA.escribir("mision_texto" + i, 6.4, 12, l.get(i), CLARO));
			}
			t.append(Pie.rotulo("Has recibido", "Tienes ¤" + Texto.numero(Parcelas.cuenta(this.id).monedas)));
			this.recompensa(t, "+", this.cobro.paga(), this.que.recado() ? "Por el recado" : "Por el capítulo", fin ? "Regalo" : this.completar(), this.falta(), fin);
			return t.append(Pie.solo(true, Pie.ACEPTAR, "Continuar"));
		}

		String completado() {
			return this.que.recado() ? "Recado completado" : this.cobro.fin() ? "Historia completada" : "Capítulo completado";
		}

		/** El botón de abajo: siempre hay uno solo. */
		record Orden(String dibujo, String texto, Item icono, Consumer<Botones> accion) {
		}

		Orden orden() {
			boolean aMano = this.aMano();
			switch (this.estado()) {
				case DISPONIBLE -> {
					return aMano ? new Orden("aceptar", "Aceptar", Items.EMERALD, b -> {
						if (Misiones.aceptar(this.j, this.que)) {
							b.seguir(Misiones.segundos(this.j) > 0 ? "" : this.historia.espera);
						}
					}) : new Orden(Pie.OTRO, "Habla con " + this.historia.corto, Items.COMPASS, b -> b.buscar());
				}
				case LISTA -> {
					return aMano ? new Orden(Pie.ENTREGAR, this.que.capitulo().entrega.isEmpty() ? "Completar" : "Entregar", Items.CHEST, b -> {
						this.cobro = Misiones.entregar(this.j);
						b.seguir(this.cobro == null ? this.historia.espera : this.relato());
					}) : new Orden(Pie.OTRO, "Vuelve con " + this.historia.corto, Items.COMPASS, b -> b.buscar());
				}
				default -> {
					if (aMano && Misiones.parado(this.j)) {
						return new Orden("aceptar", "Empezar", Items.CLOCK, b -> {
							Misiones.correr(this.j);
							b.seguir("");
						});
					}
					boolean recado = this.que.recado();
					return this.seguro ? new Orden("seguro", recado ? "Sí, dejarlo" : "Sí, dejarla", Items.BARRIER, b -> {
						Misiones.dejar(this.j);
						b.irse(MenuMisiones::libreta);
					}) : new Orden(Pie.OTRO, recado ? "Dejar el recado" : "Dejar la misión", Items.BARRIER, b -> {
						this.seguro = true;
						b.seguir(!recado ? "¿Quieres dejar la misión? Podrás repetirla cuando quieras."
							: Recados.deHoy(this.id, this.que.clave()) ? "¿Quieres dejar el recado? Podrás volver a aceptarlo hoy." : "¿Quieres dejar el recado? Ya tienes otros para hoy.");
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
			return this.m.titulo(frase, this.m.puesto ? Pie.volver(true, TIENDA, this.tono()) : this.pieSalir());
		}

		@Override
		protected int tono() {
			return color(this.m.vecino);
		}

		// Con el modpack, en su ventana (cliente/MisionPropia.java).

		@Override
		protected boolean enVentana() {
			return true;
		}

		@Override
		protected VentanaDeMenu ventana(String frase) {
			Misiones.Cometido que = this.m.que;
			Misiones.Cobro cobro = this.m.cobro;
			Misiones.Paso p = this.m.pregunta();
			String v = this.m.vecino;
			boolean fin = cobro == null ? que.ultimo() : cobro.fin();
			VentanaDeMenu w = new VentanaDeMenu(this.jugador, "mision", "vecinos", Vecinos.nombre(v)).dato("quien", v).dato("color", tinte(v)).dato("oficio", Vecinos.oficio(v)).dato("monedas", Parcelas.cuenta(this.m.id).monedas)
				.dato("cual", this.m.cual()).dato("hechos", que.n() + (cobro == null ? 0 : 1)).dato("de", que.recado() ? 0 : que.de())
				.dato("habla", cobro != null ? this.m.historia.lista : this.m.seguro ? this.m.saludo() : frase);
			if (!que.recado()) {
				w.cosa("regalo", this.m.premio(), cobro != null ? this.m.falta() : !fin ? this.m.completar() : que.deSerie() ? TIRADAS : "Con este capítulo", this.m.regalo(), fin ? "ya" : "", List.of());
			}
			if (this.m.puesto) {
				w.dato("tienda", "").hace("tienda", () -> this.irse(j -> Mostrador.abrir(j, Vecinos.puestoDe(v))));
			}
			if (cobro != null) {
				return w.dato("cobro", cobro.paga()).dato("titulo", this.m.completado()).dato("cuenta", this.m.relato()).dato("hacer", "ORO Continuar").hace("hacer", this::seguirCon);
			}
			w.dato("titulo", que.capitulo().titulo).dato("cuenta", que.capitulo().pide).dato("paga", que.paga());
			if (p != null) {
				List<Integer> orden = this.m.orden(p);
				for (int i = 0; i < 3; i++) {
					int cual = orden.get(i);
					w.cosa("respuesta" + i, p.opciones.get(cual), null, ItemStack.EMPTY, "", List.of(() -> this.responder(p, cual)));
				}
				return w.dato("pregunta", p.pregunta);
			}
			List<Fila> filas = filas(this.jugador, que);
			for (int i = 0; i < filas.size(); i++) {
				Fila f = filas.get(i);
				w.cosa("paso" + i, f.que, null, f.cosa, VentanaDeMenu.marca("marca", f.marca) + (f.cuenta.isEmpty() ? "" : ";" + VentanaDeMenu.marca("lleva", f.cuenta) + ";" + VentanaDeMenu.marca("lleno", Math.round(f.lleno * 100))), List.of());
			}
			Mision.Orden o = this.m.orden();
			boolean duda = o.dibujo.equals("seguro");
			if (duda) {
				// La ventana ya lleva la pregunta en grande.
				w.dato("avisa", frase.substring(frase.indexOf('?') + 1).strip()).hace("sigue", () -> {
					this.m.seguro = false;
					this.contestar(this.m.saludo());
				});
			}
			return w.dato("hacer", (duda ? "ROJO " : o.dibujo.equals(Pie.OTRO) ? "OTRO " : "ORO ") + o.texto).hace("hacer", () -> o.accion.accept(this));
		}

		private void responder(Misiones.Paso p, int cual) {
			boolean bien = Misiones.responder(this.jugador, cual);
			this.contestar(bien ? this.m.saludo() : p.falla);
		}

		/** Tras cobrar: a lo siguiente de ese vecino, si hoy aún puede seguir con él. */
		private void seguirCon() {
			this.irse(j -> {
				if (Misiones.estado(j, this.m.vecino) == Misiones.Estado.DISPONIBLE) {
					abrir(j, this.m.vecino);
				}
			});
		}

		private static final String TIENDA = "Tienda";

		/** El botón de la izquierda: a la tienda de quien lo encarga, si se le tiene delante, o a la ventana de la que se viene. */
		private void aSalir(int hueco, int ancho) {
			if (this.m.puesto) {
				this.boton(hueco, ancho, 1, icono(Items.BARREL, "&f" + TIENDA), x -> this.irse(j -> Mostrador.abrir(j, Vecinos.puestoDe(this.m.vecino))));
			} else {
				this.boton(hueco, ancho, 1, this.iconoSalir(), x -> this.salir());
			}
		}

		@Override
		protected void soltar() {
			this.m.seguro = false;
		}

		@Override
		protected String alVolver() {
			return this.m.cobro == null ? this.m.saludo() : this.m.relato();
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
			boolean recado = this.m.que.recado();
			ItemStack premio = this.m.regalo();
			if (this.m.que.deSerie() || !this.m.cobro.fin()) {
				premio.set(DataComponents.LORE, new ItemLore(List.of(linea("&7" + (this.m.cobro.fin() ? "Elígelo en /perfil titulos" : "Premio al completar la historia")), linea("&7" + this.m.falta()))));
			}
			if (this.dibujado) {
				this.nota(FICHA + 9, recado ? 9 : 4, monedas);
			} else {
				String[] l = this.parrafo(this.m.relato()).stream().map(x -> "&f" + x).toArray(String[]::new);
				this.poner(4, icono(Items.WRITTEN_BOOK, (this.m.cobro.fin() ? "&6&l" : "&a&l") + this.m.completado(), l));
				this.poner(recado ? 22 : 21, monedas);
			}
			if (!recado) {
				this.poner(this.dibujado ? FICHA + 14 : 23, premio);
			}
			this.boton(this.pie(), 9, 1, icono(Items.DYE.pick(DyeColor.LIME), "&a&lContinuar"), x -> this.seguirCon());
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
			Misiones.Capitulo c = this.m.que.capitulo();
			if (!this.dibujado) {
				List<String> l = new ArrayList<>(List.of("&7" + this.m.cual()));
				this.parrafo(p != null ? p.pregunta : c.pide).forEach(x -> l.add("&f" + x));
				this.poner(4, icono(Items.WRITTEN_BOOK, "&6&l" + c.titulo, l.toArray(String[]::new)));
			}
			if (p != null) {
				List<Integer> orden = this.m.orden(p);
				for (int i = 0; i < 3; i++) {
					int cual = orden.get(i);
					this.boton((this.entero() ? FICHA : 27) + 9 * i, 9, 1, icono(Items.PAPER, "&f" + p.opciones.get(cual)), x -> this.responder(p, cual), 5, 139.6 + 18 * i, 166, 15.8);
				}
				this.aSalir(this.entero() ? PIE : 53, this.entero() ? 3 : 1);
				return;
			}
			if (!this.dibujado) {
				List<Fila> filas = filas(this.jugador, this.m.que);
				for (int i = 0; i < filas.size(); i++) {
					Fila f = filas.get(i);
					this.poner(22 + (i * 2 - filas.size() + 1), icono(
						f.marca == 2 ? Items.DYE.pick(DyeColor.LIME) : f.marca == 1 ? Items.DYE.pick(DyeColor.YELLOW) : Items.DYE.pick(DyeColor.GRAY),
						(f.marca == 2 ? "&a✔ " : f.marca == 1 ? "&e" : "&7") + f.que + (this.tactil && !f.cuenta.isEmpty() ? ": &f" + f.cuenta : ""), f.cuenta.isEmpty() || this.tactil ? new String[0] : new String[] {"&f" + f.cuenta}
					));
				}
			}
			Misiones.Cometido que = this.m.que;
			String premios = this.m.premio() + (que.deSerie() ? " y " + TIRADAS.substring(2) : "");
			ItemStack pago = icono(Items.GOLD_INGOT, "&eRecompensa: ¤" + que.paga(), que.recado() ? new String[0]
				: new String[] {que.ultimo() ? "&7Y además: &f" + premios : "&7Al completar los " + (que.deSerie() ? String.valueOf(que.de()) : "cinco") + " capítulos: &f" + premios});
			Mision.Orden o = this.m.orden();
			if (this.entero()) {
				this.nota(FICHA + 9, que.recado() ? 9 : 4, pago);
				if (!que.recado()) {
					ItemStack premio = this.m.regalo();
					premio.set(DataComponents.LORE, new ItemLore(List.of(linea("&7" + this.m.completar()))));
					this.poner(FICHA + 14, premio);
				}
				this.aSalir(PIE, 3);
				this.boton(PIE + 3, 6, 1, icono(o.icono, "&f&l" + o.texto), x -> o.accion.accept(this));
				return;
			}
			this.poner(45, pago);
			// Sin dibujo, el icono sale en la casilla del centro.
			this.boton(47, 5, 1, icono(o.icono, "&f&l" + o.texto), x -> o.accion.accept(this));
			this.aSalir(53, 1);
		}
	}

	// --- La libreta ---------------------------------------------------------------------------------------

	private static final class Libreta extends Botonera {
		/** Lo que lleva la misión en curso donde no se ve la etiqueta dibujada. */
		private static final String EN_CURSO = " &8· &e&lEN CURSO";
		/** La casilla de la historia semanal: detrás de los vecinos y, sin el dibujo, en el centro. */
		private static final int SEMANAL = Misiones.vecinos().size(), HUECO_SEMANAL = 22;
		/** La clave de lo que se ve abajo: un vecino, la historia semanal o el recado en marcha. */
		private String elegido;
		/** En Bedrock, si se está viendo solo lo del elegido. */
		private boolean ficha;

		Libreta(int id, Inventory inventario, ServerPlayer j) {
			super(id, inventario, j);
			this.elegido = primero(j);
			this.colocar();
		}

		/** Lo que está en marcha. Si no hay nada, el capítulo semanal que falte o la historia empezada que va más adelantada. */
		static String primero(ServerPlayer j) {
			UUID id = j.getUUID();
			Misiones.Cometido activo = Misiones.enMarcha(id);
			return activo != null && !activo.deFiesta() ? activo.clave() : Serie.toca(id) != null ? Serie.CLAVE
				: Misiones.vecinos().stream().filter(v -> !Misiones.terminada(id, v)).max(Comparator.comparingInt((String v) -> Misiones.hechos(id, v)).thenComparing(v -> -Misiones.vecinos().indexOf(v))).orElse(Serie.CLAVE);
		}

		/** De quién es eso. Con la historia semanal al día, de quien ha contado el último capítulo. */
		private static String quien(UUID id, String clave) {
			Misiones.Cometido m = Misiones.cometido(id, clave);
			return m != null ? m.quien() : clave.equals(Serie.CLAVE) ? Serie.capitulos().get(Math.min(Serie.hechos(id), Serie.total()) - 1).quien : clave;
		}

		/** Lo que se lee abajo de lo elegido: qué toca, cómo va y la cuenta. */
		private static Avance pendiente(ServerPlayer j, String clave) {
			UUID id = j.getUUID();
			Misiones.Cometido activo = Misiones.enMarcha(id), m = Misiones.cometido(id, clave);
			if (suya(id, m)) {
				return avance(j, m);
			}
			if (m == null) {
				return new Avance(!clave.equals(Serie.CLAVE) ? "Historia completada. Te regaló: " + Misiones.historia(clave).premio
					: Serie.terminada(id) ? "Historia completada. Ganaste el título «" + Serie.TITULO.nombre() + "»" : "Capítulo completado. El siguiente llega el lunes", "", 1);
			}
			return new Avance(
				activo != null ? "Termina antes " + activo.nombre() : Misiones.quedanHoy(id) == 0 ? "Disponible mañana"
					: "Ve a hablar con " + Misiones.corto(m.quien()) + (m.n() == 0 ? " y empieza la historia" : " y sigue la historia"), "¤" + m.paga(), 0
			);
		}

		private static String nombre(ServerPlayer j, String clave) {
			Misiones.Cometido m = Misiones.cometido(j.getUUID(), clave);
			return m != null ? m.capitulo().titulo : clave.equals(Serie.CLAVE) ? Serie.titulo() : Vecinos.nombre(clave);
		}

		/** Lo que se lee a la derecha del rótulo. */
		private static String cual(UUID id, String clave) {
			Misiones.Cometido m = Misiones.cometido(id, clave);
			return m == null ? clave.equals(Serie.CLAVE) ? "Capítulo " + Serie.hechos(id) + " de " + Serie.total() : "" : m.recado() ? "" : "Capítulo " + (m.n() + 1) + " de " + m.de();
		}

		private static String frase(ServerPlayer j) {
			UUID id = j.getUUID();
			int n = Misiones.historias(id), todas = Misiones.vecinos().size();
			if (n == todas && Serie.toca(id) == null) {
				return "Has completado todas las historias de la ciudad. ¡Enhorabuena!";
			}
			if (Misiones.activa(id) == null && Misiones.quedanHoy(id) == 0) {
				return "Ya has completado los " + Misiones.TOPE + " de hoy.";
			}
			int quedan = Misiones.quedanHoy(id);
			// Con el modpack, las completadas se leen encima de los vecinos.
			return (n == 0 || VentanaDeMenu.usa(j) ? "Cada vecino tiene una historia. " : n + " de " + todas + " historias completadas. ") + (quedan == 1 ? "Hoy te queda un capítulo." : "Hoy te quedan " + quedan + " capítulos.");
		}

		private static Component titulo(ServerPlayer j, String elegido, Component salida) {
			UUID id = j.getUUID();
			if (!PaqueteRecursos.tiene(j)) {
				return Texto.de("&0&lMisiones &8· &0" + Misiones.historias(id) + " de " + Misiones.vecinos().size());
			}
			String activa = Parcelas.cuenta(id).mision;
			MutableComponent t = cabecera(j, "vecinos", "Misiones", frase(j), 103).append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("ojo").get(Parcelas.cuenta(id).avanceVisto).getAsString()));
			List<String> todos = Misiones.vecinos();
			for (int i = 0; i < todos.size(); i++) {
				String v = todos.get(i);
				int n = Misiones.hechos(id, v);
				boolean suya = v.equals(activa);
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("marcos").getAsJsonArray(v).get(v.equals(elegido) ? 3 : Misiones.terminada(id, v) ? 2 : n > 0 ? 1 : 0).getAsString()))
					.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("caras").getAsJsonArray(v).get(n > 0 || suya ? 1 : 0).getAsString()))
					.append(LAMINA.escribir("mision_vecino" + i / 3, 6.2, letrero(i), LAMINA.recortar(nombreCorto(v), 6.2, 32), CLARO))
					.append(suya ? LAMINA.pieza(LAMINA.datos.getAsJsonObject("curso").get(v).getAsString()) : LAMINA.pieza(LAMINA.datos.getAsJsonObject("puntos").getAsJsonArray(v).get(Math.min(5, n)).getAsString()));
			}
			t.append(semanal(id, elegido));
			Avance a = pendiente(j, elegido);
			Misiones.Cometido m = Misiones.cometido(id, elegido);
			boolean suya = suya(id, m), serie = elegido.equals(Serie.CLAVE);
			String quien = quien(id, elegido);
			t.append(Pie.rotulo(suya ? m.recado() ? "Tu recado" : "Tu misión" : serie ? Serie.NOMBRE : "Misión elegida", cual(id, elegido)))
				.append(Pie.ficha()).append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("activa").get(quien).getAsString()))
				.append(LAMINA.escribir("mision_activa", 8, 60, LAMINA.recortar(nombre(j, elegido), 8, 106), CLARO))
				.append(LAMINA.escribir("mision_quien", 5.8, 60, serie && m != null ? Serie.titulo() + " · " + nombreCorto(quien) : Vecinos.nombre(quien), SUAVE));
			List<String> que = LAMINA.partir(a.que, 6.2, 106);
			for (int i = 0; i < Math.min(2, que.size()); i++) {
				t.append(LAMINA.escribir("mision_objetivo" + i, 6.2, 60, que.get(i), CLARO));
			}
			if (suya || m == null) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("progreso").get(Math.clamp(Math.round(a.lleno * 10), 0, 10)).getAsString()))
					.append(LAMINA.escribir("mision_cuenta", 5.8, 166 - LAMINA.ancho(a.cuenta, 5.8), a.cuenta, a.lleno >= 1 ? VERDE : ORO));
			} else {
				t.append(LAMINA.escribir("mision_premio", 5.8, 60, "Recompensa", SUAVE)).append(LAMINA.escribir("mision_premio_valor", 8, 65 + LAMINA.ancho("Recompensa", 5.8), a.cuenta, ORO));
			}
			Ir ir = ir(j, elegido);
			return t.append(salida).append(Pie.principal(true, ir.accion == null ? Pie.DEJAR : Pie.ACEPTAR, ir.texto));
		}

		/** Dónde empieza el nombre de cada casilla. */
		private static double letrero(int i) {
			return 26.6 + 54 * (i % 3);
		}

		/** La casilla de la historia semanal: quién cuenta el capítulo y si ha llegado, está en curso o ya está hecho. */
		private static Component semanal(UUID id, String elegido) {
			JsonObject dibujo = LAMINA.datos.getAsJsonObject("semanal");
			Misiones.Cometido m = Serie.toca(id);
			String estado = m != null ? "Capítulo " + (m.n() + 1) : Serie.terminada(id) ? "Completa" : "El lunes";
			return Component.empty().append(LAMINA.pieza(dibujo.getAsJsonArray("marcos").get(elegido.equals(Serie.CLAVE) ? 3 : m == null ? 2 : 1).getAsString()))
				.append(LAMINA.pieza(dibujo.getAsJsonObject("caras").get(quien(id, Serie.CLAVE)).getAsString()))
				.append(LAMINA.escribir("mision_vecino" + SEMANAL / 3, 6.2, letrero(SEMANAL), "Semanal", CLARO))
				.append(suya(id, m) ? LAMINA.pieza(dibujo.get("curso").getAsString()) : LAMINA.escribir("mision_semanal", 5.8, letrero(SEMANAL), estado, m == null ? VERDE : ORO));
		}

		/** Sin «don» ni «la abuela»: en una casilla no caben. */
		private static String nombreCorto(String v) {
			String n = Misiones.corto(v);
			return n.substring(n.lastIndexOf(' ') + 1);
		}

		/** Lo que hace el botón principal con lo elegido. @param accion null si ahora no hay nada que hacer */
		private record Ir(String texto, Consumer<ServerPlayer> accion) {
		}

		private static Ir ir(ServerPlayer j, String clave) {
			UUID id = j.getUUID();
			Misiones.Cometido activo = Misiones.enMarcha(id), m = Misiones.cometido(id, clave);
			if (suya(id, m)) {
				return new Ir(m.recado() ? "Ver el recado" : "Ver la misión", q -> abrir(q, m, false));
			}
			if (m == null) {
				return new Ir(clave.equals(Serie.CLAVE) && !Serie.terminada(id) ? "Disponible el lunes" : "Historia completada", null);
			}
			if (activo != null) {
				return new Ir((activo.recado() ? "Ver el recado de " : "Ver la misión de ") + nombreCorto(activo.quien()), q -> abrir(q, activo, false));
			}
			return Misiones.quedanHoy(id) == 0 ? new Ir("Disponible mañana", null) : new Ir("Ir con " + Misiones.corto(m.quien()), q -> {
				if (aMano(q, m.quien())) {
					abrir(q, m, false);
				} else if (Viajes.enCasa(q)) {
					Seguimiento.buscar(q, m.quien());
				}
			});
		}

		@Override
		protected Component titulo(String frase) {
			return titulo(this.jugador, this.elegido, this.pieSalir());
		}

		@Override
		protected int tono() {
			return Titulos.color("vecinos");
		}

		@Override
		protected Runnable atras() {
			return this.ficha ? () -> this.ver(false) : null;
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
			if (hueco == HUECO_SEMANAL) {
				return "calvoscraft/" + quien(this.jugador.getUUID(), Serie.CLAVE);
			}
			int i = hueco % 9 - 1 + (hueco - 10) / 18 * 7;
			return hueco >= 10 && hueco < 44 && i < Misiones.vecinos().size() ? "calvoscraft/" + Misiones.vecinos().get(i) : null;
		}

		// Con el modpack, en su ventana (cliente/MisionesPropias.java).

		@Override
		protected boolean enVentana() {
			return true;
		}

		@Override
		protected VentanaDeMenu ventana(String frase) {
			UUID id = this.jugador.getUUID();
			VentanaDeMenu v = new VentanaDeMenu(this.jugador, "misiones", "vecinos", "Misiones").dato("resumen", frase(this.jugador)).dato("elegido", this.elegido).dato("monedas", Parcelas.cuenta(id).monedas)
				.dato("hechas", Misiones.historias(id)).dato("ojo", Parcelas.cuenta(id).avanceVisto)
				.hace("ojo", IntStream.range(0, MODOS.length).mapToObj(k -> (Runnable) () -> {
					Parcelas.cambiar(id, c -> c.avanceVisto = k);
					this.contestar("");
				}).toArray(Runnable[]::new));
			List<String> claves = new ArrayList<>(Misiones.vecinos());
			claves.add(Serie.CLAVE);
			Misiones.Cometido activo = Misiones.enMarcha(id);
			if (activo != null && activo.recado()) {
				claves.add(activo.clave()); // Aparte, encima de todos.
			}
			for (String clave : claves) {
				Misiones.Cometido m = Misiones.cometido(id, clave);
				String quien = quien(id, clave);
				Misiones.Historia h = Misiones.historia(quien);
				boolean serie = clave.equals(Serie.CLAVE), suya = suya(id, m), aparte = claves.indexOf(clave) > claves.indexOf(Serie.CLAVE), lista = suya && Misiones.estado(this.jugador, m) == Misiones.Estado.LISTA;
				int hechos = serie ? Serie.hechos(id) : Misiones.hechos(id, clave);
				Avance a = pendiente(this.jugador, clave);
				Ir ir = ir(this.jugador, clave);
				List<String> como = new ArrayList<>(List.of(
					VentanaDeMenu.marca("quien", quien), VentanaDeMenu.marca("corto", serie ? "Semanal" : nombreCorto(quien)), VentanaDeMenu.marca("color", tinte(quien)),
					VentanaDeMenu.marca("estado", m == null ? "hecha" : lista ? "lista" : suya ? "curso" : hechos > 0 ? "sigue" : "nueva"),
					VentanaDeMenu.marca("hechos", hechos), VentanaDeMenu.marca("de", serie ? Serie.total() : aparte ? 0 : Misiones.historia(clave).capitulos.size()),
					VentanaDeMenu.marca("cual", aparte ? "Recado" : cual(id, clave)), VentanaDeMenu.marca("titulo", m == null && !serie ? "Historia completada" : nombre(this.jugador, clave)),
					VentanaDeMenu.marca("habla", m == null ? Vecinos.tras(this.jugador, quien) : lista ? h.lista : suya ? h.espera : m.deSerie() ? m.capitulo().ofrece : h.ofrece),
					VentanaDeMenu.marca("hacer", (ir.accion == null ? "GRIS " : "ORO ") + ir.texto)
				));
				if (aparte) {
					como.add("aparte");
				} else {
					como.add(VentanaDeMenu.marca("premio", serie ? "Título «" + Serie.TITULO.nombre() + "»" : h.premio));
				}
				if (serie) {
					como.add("serie");
				}
				if (suya && !lista && !a.cuenta.isEmpty()) {
					como.add(VentanaDeMenu.marca("lleva", a.cuenta));
					como.add(VentanaDeMenu.marca("lleno", Math.round(a.lleno * 100)));
				}
				if (m != null) {
					como.add(VentanaDeMenu.marca("paga", m.paga()));
				}
				v.cosa(clave, Vecinos.nombre(quien), a.que, aparte ? ItemStack.EMPTY : serie ? icono(Items.NAME_TAG, "&6Título «" + Serie.TITULO.nombre() + "»") : Misiones.premio(this.jugador, quien), String.join(";", como),
					List.of(() -> {
						if (ir.accion != null) {
							this.irse(ir.accion);
						} else {
							this.contestar("");
						}
					}));
			}
			return v;
		}

		@Override
		protected void mirando(String clave) {
			this.elegido = clave;
		}

		/** Una casilla: al pulsarla, lo suyo se ve abajo y, en Bedrock, en su propia ficha. */
		private void casilla(int i, int hueco, String clave, ItemStack icono) {
			boolean ancha = this.entero();
			this.boton(ancha ? 9 + 3 * (i % 3) + 9 * (i / 3) : hueco, ancha ? 3 : 1, 1, icono, x -> {
				this.elegido = clave;
				if (this.tactil) {
					this.ver(true);
				} else {
					this.contestar("");
				}
			}, 7.6 + 54 * (i % 3), 35.6 + 18 * (i / 3), 52.8, 16.8);
		}

		private ItemStack semanal() {
			UUID id = this.jugador.getUUID();
			Misiones.Cometido m = Serie.toca(id);
			boolean suya = suya(id, m), fin = Serie.terminada(id);
			ItemStack icono = icono(
				this.dibujado ? Items.PLAYER_HEAD : Items.WRITTEN_BOOK, (m == null ? "&a✔ " : suya ? "&6" : "&f") + Serie.NOMBRE + (suya && !this.dibujado ? EN_CURSO : ""),
				"&7«" + Serie.titulo() + "»", m != null ? (suya ? "&eEn curso: &f" : "&7Pendiente: &f") + m.capitulo().titulo : fin ? "&aHistoria completada" : "&aCapítulo completado",
				fin ? "" : m == null ? "&7El siguiente llega el lunes" : "&7" + Vecinos.nombre(m.quien()) + " &8· &7Capítulo &f" + (m.n() + 1) + " de " + m.de() + " &8· &e¤" + m.paga(),
				(fin ? "&7Regalo: &f" : "&7Regalo final: &f") + "título «" + Serie.TITULO.nombre() + "»"
			);
			if (!this.dibujado) {
				icono.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, this.elegido.equals(Serie.CLAVE));
			}
			return icono;
		}

		/** Lo que en Java se lee abajo al elegir una casilla. */
		private void enFicha() {
			String clave = this.elegido;
			UUID id = this.jugador.getUUID();
			Misiones.Cometido m = Misiones.cometido(id, clave);
			boolean serie = clave.equals(Serie.CLAVE);
			Avance a = pendiente(this.jugador, clave);
			Ir ir = ir(this.jugador, clave);
			String regalo = m == null || m.recado() ? "" : "&7Al completar la historia: &f" + (serie ? "título «" + Serie.TITULO.nombre() + "»" : Misiones.historia(clave).premio);
			this.poner(0, icono(Items.WRITABLE_BOOK, "&6&l" + nombre(this.jugador, clave), m == null ? new String[] {"&a" + a.que} : new String[] {
				(serie ? "&7" + Serie.titulo() + ", con " + Misiones.corto(m.quien()) + "\n" : "") + "&f" + a.que, (suya(id, m) ? "&7Progreso: &f" : "&7Recompensa: &e") + a.cuenta, regalo
			}));
			if (ir.accion != null) {
				this.boton(49, 1, 1, icono(Items.COMPASS, "&a" + ir.texto), x -> this.irse(ir.accion));
			}
			this.boton(53, 1, 1, this.iconoSalir(), x -> this.salir());
		}

		private void ver(boolean ficha) {
			this.ficha = ficha;
			this.contestar(ficha ? Vecinos.nombre(quien(this.jugador.getUUID(), this.elegido)) + "." : frase(this.jugador));
		}

		@Override
		protected void rellenar() {
			if (this.ficha) {
				this.enFicha();
				return;
			}
			UUID id = this.jugador.getUUID();
			int modo = Parcelas.cuenta(id).avanceVisto;
			this.boton(this.entero() ? PIE : 53, this.entero() ? 3 : 1, 1, this.iconoSalir(), x -> this.salir());
			// En una lista, los ajustes van al final.
			this.boton(this.tactil ? 52 : 8, 1, 1, icono(Items.ENDER_EYE, "&fMostrar el objetivo en pantalla: &e" + MODOS[modo], "&7Haz clic para cambiarlo"), x -> {
				Parcelas.cambiar(id, c -> c.avanceVisto = (c.avanceVisto + 1) % MODOS.length);
				this.contestar(this.tactil ? frase(this.jugador) : "");
			}, 150, 18.4, 22, 12);
			String activa = Parcelas.cuenta(id).mision;
			List<String> todos = Misiones.vecinos();
			for (int i = 0; i < todos.size(); i++) {
				String v = todos.get(i);
				Misiones.Historia h = Misiones.historia(v);
				Misiones.Cometido m = Misiones.cometido(id, v);
				boolean fin = m == null, suya = v.equals(activa);
				ItemStack icono = icono(
					this.dibujado ? Items.PLAYER_HEAD : Items.LEATHER_HELMET, (fin ? "&a✔ " : suya ? "&6" : "&f") + Vecinos.nombre(v) + (suya && !this.dibujado ? EN_CURSO : ""),
					fin ? "&aHistoria completada" : (suya ? "&eEn curso: &f" : "&7Pendiente: &f") + m.capitulo().titulo,
					fin ? "&7Regalo: &f" + h.premio : "&7Capítulo &f" + (m.n() + 1) + " de " + m.de() + " &8· &e¤" + m.paga(), fin ? "" : "&7Regalo final: &f" + h.premio
				);
				if (!this.dibujado) {
					// Su gorro: es el premio de su historia y así se distinguen unos de otros.
					icono.set(DataComponents.DYED_COLOR, new DyedItemColor(tinte(v)));
					icono.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
					icono.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.DYED_COLOR, true));
					icono.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, v.equals(this.elegido));
				}
				this.casilla(i, 10 + i % 7 + i / 7 * 18, v, icono);
			}
			this.casilla(SEMANAL, HUECO_SEMANAL, Serie.CLAVE, this.semanal());
			String clave = this.elegido;
			Avance a = pendiente(this.jugador, clave);
			Ir ir = ir(this.jugador, clave);
			Consumer<ServerPlayer> accion = ir.accion == null ? x -> {
			} : x -> this.irse(ir.accion);
			if (this.entero()) {
				this.boton(PIE + 3, 6, 1, icono(Items.WRITABLE_BOOK, "&f&l" + ir.texto), accion);
				return;
			}
			boolean suya = clave.equals(activa);
			if (this.tactil && ir.accion == null) {
				// Un botón que no hace nada cerraría el formulario: se lee arriba.
				this.poner(49, icono(Items.WRITABLE_BOOK, "&6&l" + nombre(this.jugador, clave), "&f" + a.que + (a.cuenta.isEmpty() ? "" : ": &e" + a.cuenta)));
				return;
			}
			this.boton(45, 9, 1, icono(Items.WRITABLE_BOOK, "&6&l" + nombre(this.jugador, clave) + (suya && !this.tactil ? EN_CURSO : ""), "&f" + a.que + (a.cuenta.isEmpty() ? "" : ": &e" + a.cuenta), ir.accion == null ? "" : "&7Haz clic: " + ir.texto.substring(0, 1).toLowerCase() + ir.texto.substring(1)), accion);
		}
	}

	/** El objetivo de la misión en marcha y cuánto lleva, en una línea. */
	static String[] enMarcha(ServerPlayer j) {
		Avance a = avance(j, Misiones.enMarcha(j.getUUID()));
		return new String[] {a.que, a.cuenta};
	}

	private record Avance(String que, String cuenta, float lleno) {
	}

	/** Lo que toca ahora, en una línea. */
	private static Avance avance(ServerPlayer j, Misiones.Cometido m) {
		if (Misiones.estado(j, m) == Misiones.Estado.LISTA) {
			return new Avance("Vuelve con " + Misiones.corto(m.quien()), "Lista", 1);
		}
		List<Fila> filas = filas(j, m);
		Fila toca = filas.stream().filter(f -> f.marca == 1).findFirst().orElse(filas.getLast());
		return new Avance(toca.que, toca.cuenta, toca.lleno);
	}
}
