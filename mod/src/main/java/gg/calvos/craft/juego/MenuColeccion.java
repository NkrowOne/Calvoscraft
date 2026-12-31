package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Coleccion.Accion;
import gg.calvos.craft.juego.Coleccion.Apartado;
import gg.calvos.craft.juego.Coleccion.Estado;
import gg.calvos.craft.juego.Coleccion.Grupo;
import gg.calvos.craft.juego.Coleccion.Pieza;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/**
 * «Mi colección»: todo lo ganado y comprado en un solo menú (ver {@link Coleccion}). A la izquierda, las piezas; a la derecha, la elegida en grande.
 * Un clic en algo que ya se tiene lo pone; otro clic en lo que se lleva puesto lo quita. El dibujo sale de herramientas/generar_menu_coleccion.py.
 */
final class MenuColeccion extends Compras {
	static final Lamina LAMINA = new Lamina("menu_coleccion.json", "coleccion_menu");
	private static final Lamina COMUN = MenuMisiones.LAMINA;
	private static final int TARJETA = 0x1C2947, OSCURO = 0xC4CCE0;
	/** El borde izquierdo de las piezas, el sitio de la foto grande y el centro de su ficha. */
	private static final int IZQUIERDA = 5, FOTO = 118, ANCHO_FOTO = 53;
	private static final double CENTRO = 144;
	/** Lo que puede medir un texto en la ficha de la derecha sin tocar sus bordes. */
	private static final int HUECO = 46;
	private static final int PESTANAS = 3;

	private final Apartado desde;
	private final boolean deMonedas;
	/** El apartado que se ve, o null si es el principio. */
	private Apartado apartado;
	private int grupo;
	private String elegida;
	/** Se calcula una vez por dibujo. */
	private List<Grupo> grupos = List.of();
	private Pieza pieza;

	private MenuColeccion(int id, Inventory inventario, ServerPlayer j, Apartado desde, int grupo, String elegida, boolean deMonedas) {
		super(id, inventario, j);
		this.desde = this.apartado = desde;
		this.deMonedas = deMonedas;
		this.grupo = grupo;
		this.elegida = elegida;
		if (desde != null && elegida == null) {
			this.entrar(desde);
			this.grupo = Math.max(this.grupo, grupo);
		}
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, null, 0, null, false);
	}

	static void abrir(ServerPlayer j, Apartado a) {
		abrir(j, a, 0, null, false);
	}

	/** Los premios de una obra, con uno elegido o null. */
	static void obra(ServerPlayer j, Monumento m, String elegida, boolean deMonedas) {
		abrir(j, Apartado.ESTATUAS, Math.max(0, Monumento.anunciadas().indexOf(m)), elegida, deMonedas);
	}

	/** Los trofeos de la noche de caza, con uno elegido o null. */
	static void trofeos(ServerPlayer j, String elegido) {
		abrir(j, Apartado.ESTATUAS, Monumento.anunciadas().size(), elegido, false);
	}

	private static void abrir(ServerPlayer j, Apartado a, int grupo, String elegida, boolean deMonedas) {
		// El título se pide antes de crear el cofre: lo escribe uno de prueba, que no se llega a abrir.
		MenuColeccion m = new MenuColeccion(0, j.getInventory(), j, a, grupo, elegida, deMonedas);
		mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuColeccion(id, inventario, j, a, grupo, elegida, deMonedas), m.titulo(m.saludo())), m.saludo());
	}

	// --- Qué se ve --------------------------------------------------------------------------------------------

	/** Abre un apartado por lo que se lleva puesto, si hay algo; las estatuas, por la última de la que se tiene un premio, o por la más reciente. */
	private void entrar(Apartado a) {
		this.apartado = a;
		this.grupo = 0;
		this.elegida = null;
		List<Grupo> l = a.grupos(this.jugador);
		if (a == Apartado.ESTATUAS) {
			this.grupo = Math.max(0, Monumento.anunciadas().size() - 1);
			for (int g = l.size() - 1; g >= 0; g--) {
				if (l.get(g).piezas().stream().anyMatch(Pieza::suya)) {
					this.grupo = g;
					return;
				}
			}
			return;
		}
		for (int g = 0; g < l.size(); g++) {
			for (Pieza p : l.get(g).piezas()) {
				if (p.estado() == Estado.EN_USO) {
					this.grupo = g;
					this.elegida = p.clave();
				}
			}
		}
	}

	private void leer() {
		this.grupos = this.apartado == null ? List.of() : this.apartado.grupos(this.jugador);
		if (this.apartado != null) {
			List<Pieza> l = this.grupos.get(this.grupo).piezas();
			this.pieza = l.stream().filter(p -> p.clave().equals(this.elegida)).findFirst().orElse(l.getFirst());
			this.elegida = this.pieza.clave();
		}
	}

	@Override
	protected String saludo() {
		if (this.apartado != null) {
			return this.pieza.que();
		}
		Map<String, Boolean> m = Coleccion.todas(this.jugador);
		return "Has reunido " + m.values().stream().filter(x -> x).count() + " de " + m.size() + ". Elige un apartado.";
	}

	private Orden orden() {
		Accion a = this.pieza.accion();
		if (a.irse() != null) {
			return new Orden("aceptar", a.texto(), Items.COMPASS, () -> this.irse(a.irse()));
		}
		if (a.hacer() == null) {
			return this.nada(a.texto());
		}
		if (a.precio() > 0) {
			return this.compra(a.texto(), a.precio(), a.pregunta(), () -> this.hacer(a));
		}
		if (a.pregunta() != null) {
			return this.seguro ? new Orden("entregar", "Confirmar", Items.EMERALD, () -> {
				this.seguro = false;
				this.hacer(a);
				this.sonar(true);
			}) : new Orden("aceptar", a.texto(), Items.PAPER, () -> {
				this.seguro = true;
				this.contestar(a.pregunta());
			});
		}
		boolean quita = this.pieza.estado() == Estado.EN_USO;
		return new Orden(quita ? "dejar" : "aceptar", a.texto(), quita ? Items.BARRIER : Items.EMERALD, () -> this.hacer(a));
	}

	private void hacer(Accion a) {
		String frase = a.hacer().apply(this.jugador);
		if (a.precio() > 0) {
			this.sonar(frase != null);
		}
		this.leer();
		this.contestar(frase == null ? this.saludo() : frase);
	}

	private void pulsar(Pieza p) {
		boolean estaba = p.clave().equals(this.elegida);
		this.elegida = p.clave();
		this.seguro = false;
		this.leer();
		if (this.pieza.accion().directa() && (this.pieza.estado() == Estado.TIENE || estaba)) {
			this.hacer(this.pieza.accion());
		} else {
			this.contestar(this.saludo());
		}
	}

	private void ver(int grupo) {
		this.grupo = grupo;
		this.elegida = null;
		this.seguro = false;
		this.leer();
		this.contestar(this.saludo());
	}

	private void volver() {
		if (this.deMonedas && this.apartado == this.desde) {
			if (this.apartado == Apartado.ESTATUAS) {
				MenuMonedas.obra(this.jugador, Monumento.anunciadas().get(Math.min(this.grupo, Monumento.anunciadas().size() - 1)));
			} else {
				MenuMonedas.abrir(this.jugador);
			}
			return;
		}
		this.apartado = null;
		this.seguro = false;
		this.contestar(this.saludo());
	}

	/** Lo que lleva puesto de ese apartado, o en cuántas obras ha conseguido algo. */
	private String ahora(Apartado a, List<Pieza> l) {
		if (a == Apartado.ESTATUAS) {
			return Monumento.ultima().titular();
		}
		return l.stream().filter(p -> p.estado() == Estado.EN_USO).map(Pieza::nombre).findFirst().orElse(a.nada);
	}

	private List<Pieza> piezas(Apartado a) {
		return a.grupos(this.jugador).stream().flatMap(g -> g.piezas().stream()).toList();
	}

	private static String cuenta(List<Pieza> l) {
		return l.stream().filter(Pieza::suya).count() + " de " + l.size();
	}

	/** Las pestañas que se ven: como mucho tres, con la elegida entre ellas. */
	private int primera() {
		return Math.clamp(this.grupo - 1, 0, Math.max(0, this.grupos.size() - PESTANAS));
	}

	private int cuantas() {
		return Math.min(PESTANAS, this.grupos.size());
	}

	/** Las entradas y las auras van en grande: son pocas y así se distinguen. */
	private boolean grandes() {
		return this.apartado == Apartado.AURAS || this.apartado == Apartado.ENTRADAS;
	}

	private boolean chicas() {
		return this.apartado == Apartado.GORROS;
	}

	// --- El dibujo --------------------------------------------------------------------------------------------

	private static JsonObject objeto(String clave) {
		return LAMINA.datos.getAsJsonObject(clave);
	}

	static String recortar(String texto, double alto, double ancho) {
		String t = texto;
		while (LAMINA.ancho(t, alto) > ancho) {
			t = t.substring(0, t.length() - 2).stripTrailing() + "…";
		}
		return t;
	}

	/** Un color a medio camino hacia el de la tarjeta, para el disco de detrás de la foto. */
	private static int apagar(int color) {
		int r = 0;
		for (int i = 0; i <= 16; i += 8) {
			r |= (int) ((color >> i & 255) * 0.38 + (TARJETA >> i & 255) * 0.62) << i;
		}
		return r;
	}

	@Override
	protected Component titulo(String frase) {
		boolean dibujado = PaqueteRecursos.tiene(this.jugador);
		if (!dibujado) {
			return Texto.de("&0&l" + (this.apartado == null ? "Mi colección" : this.apartado.nombre + (this.grupos.size() > 1 ? " &8· &0" + this.grupos.get(this.grupo).nombre() : "")));
		}
		MutableComponent t = MenuMisiones.cabecera(
			this.jugador, this.apartado == null ? "coleccion" : this.apartado.name().toLowerCase(Locale.ROOT), this.apartado == null ? "Mi colección" : this.apartado.nombre, frase
		);
		if (this.apartado == null) {
			t.append(LAMINA.pieza(LAMINA.datos.get("inicio").getAsString())).append(MenuPerfil.atras(151));
			for (Apartado a : Apartado.values()) {
				List<Pieza> l = this.piezas(a);
				String letra = "coleccion_fila" + a.ordinal(), n = cuenta(l);
				t.append(LAMINA.escribir(letra, 6.2, 69, recortar(this.ahora(a, l), 6.2, 59), SUAVE)).append(LAMINA.escribir(letra, 6.2, 159 - LAMINA.ancho(n, 6.2), n, ORO));
			}
			return t;
		}
		this.dibujarPiezas(t);
		if (this.grupos.size() > 1) {
			int n = this.cuantas(), ancho = 108 / n;
			for (int i = 0; i < n; i++) {
				int g = this.primera() + i;
				String nombre = this.grupos.get(g).nombre();
				boolean cabe = LAMINA.ancho(nombre, 5.8) <= ancho - 7;
				t.append(LAMINA.en(objeto("pestanas").getAsJsonArray(String.valueOf(n)).get(g == this.grupo ? 1 : 0).getAsString(), IZQUIERDA + i * ancho, ancho, CLARO))
					.append(LAMINA.centrar(cabe ? "coleccion_pestana" : "coleccion_pestana_chica", cabe ? 5.8 : 5, IZQUIERDA + (i + 0.5) * ancho, recortar(nombre, cabe ? 5.8 : 5, ancho - 6), g == this.grupo ? CLARO : SUAVE));
			}
		}
		this.dibujarFicha(t);
		return t.append(MenuMonedas.volver()).append(this.dibujar(this.orden()));
	}

	private void dibujarPiezas(MutableComponent t) {
		int ancho = this.grandes() ? 36 : this.chicas() ? 18 : 54, columnas = 108 / ancho;
		JsonArray marcos = LAMINA.datos.getAsJsonArray(this.grandes() ? "marco_grande" : this.chicas() ? "marco_chico" : "marco_ficha");
		List<Pieza> l = this.grupos.get(this.grupo).piezas();
		for (int i = 0; i < l.size(); i++) {
			Pieza p = l.get(i);
			int f = i / columnas, x = IZQUIERDA + i % columnas * ancho, tono = p.suya() ? CLARO : OSCURO;
			t.append(LAMINA.en(marcos.get(f).getAsJsonArray().get(p.estado().ordinal() * 2 + (p == this.pieza ? 1 : 0)).getAsString(), x, ancho, CLARO));
			if (this.grandes()) {
				t.append(LAMINA.en(objeto("medianos").getAsJsonArray(p.clave()).get(f).getAsString(), x + 2, 32, tono));
				continue;
			}
			boolean titulo = p.clave().startsWith("titulo/"), solo = titulo && (this.apartado == Apartado.TITULOS || LAMINA.ancho(p.nombre(), 6.2) > 32);
			if (!solo) {
				t.append(LAMINA.en(objeto("iconos").getAsJsonArray(titulo ? "titulo" : p.clave()).get(f).getAsString(), x + (this.chicas() ? 2 : 3), 14, tono));
			}
			if (!this.chicas()) {
				int color = p.color();
				String letra = "coleccion_ficha" + f;
				if (solo) {
					t.append(LAMINA.centrar(letra, 6.2, x + 27, p.nombre(), color));
				} else {
					t.append(LAMINA.escribir(letra, 6.2, x + 19, recortar(p.nombre(), 6.2, 32), color));
				}
			}
		}
	}

	private void dibujarFicha(MutableComponent t) {
		Pieza p = this.pieza;
		t.append(LAMINA.pieza(LAMINA.datos.get("panel").getAsString()));
		if (p.clave().startsWith("titulo/")) {
			// Como sale en el chat.
			String quien = this.jugador.getGameProfile().name();
			t.append(LAMINA.en(LAMINA.datos.get("bocadillo").getAsString(), FOTO, ANCHO_FOTO, CLARO))
				.append(LAMINA.centrar("coleccion_bocadillo0", 6, CENTRO, p.nombre(), p.color()))
				.append(LAMINA.centrar("coleccion_bocadillo1", 5.4, CENTRO, LAMINA.ancho(quien + ": ¡Hola!", 5.4) <= 46 ? quien + ": ¡Hola!" : recortar(quien, 5.4, 46), CLARO));
		} else {
			t.append(LAMINA.en(LAMINA.datos.get("disco").getAsString(), FOTO, ANCHO_FOTO, apagar(p.color())))
				.append(LAMINA.en(objeto("vistas").get(p.clave()).getAsString(), FOTO + 1, ANCHO_FOTO - 3, CLARO));
		}
		if (LAMINA.ancho(p.nombre(), 6.8) > HUECO && LAMINA.ancho(p.nombre(), 6.2) <= HUECO) {
			t.append(LAMINA.centrar("coleccion_nombre_chico", 6.2, CENTRO, p.nombre(), p.color()));
			this.pie(t);
			return;
		}
		List<String> l = LAMINA.ancho(p.nombre(), 6.8) <= HUECO ? List.of(p.nombre()) : LAMINA.partir(p.nombre(), 6.4, HUECO + 2);
		for (int i = 0; i < Math.min(2, l.size()); i++) {
			t.append(LAMINA.centrar("coleccion_nombre" + (l.size() > 1 ? i : ""), l.size() > 1 ? 6.4 : 6.8, CENTRO, l.get(i), p.color()));
		}
		this.pie(t);
	}

	/** En qué punto está. Si no cabe, más pequeño y, si tampoco, sin la unidad: es la misma moneda de siempre. */
	private void pie(MutableComponent t) {
		String pie = this.pieza.pie();
		boolean cabe = LAMINA.ancho(pie, 5.8) <= HUECO;
		if (!cabe && LAMINA.ancho(pie, 5) > HUECO) {
			pie = pie.replace(" monedas", "");
		}
		t.append(LAMINA.centrar(cabe ? "coleccion_pie" : "coleccion_pie_chico", cabe ? 5.8 : 5, CENTRO, recortar(pie, cabe ? 5.8 : 5, HUECO + 1), this.pieza.suya() ? VERDE : ORO));
	}

	// --- Los botones --------------------------------------------------------------------------------------------

	@Override
	protected void rellenar() {
		this.leer();
		if (this.apartado == null) {
			this.boton(this.dibujado ? 8 : 45, 1, 1, icono(Items.ARROW, "&fVolver"), x -> this.irse(Perfil::volver), 151, 18.4, 18, 12);
			for (Apartado a : Apartado.values()) {
				List<Pieza> l = this.piezas(a);
				var icono = icono(a.icono, "&e" + a.nombre, a == Apartado.ESTATUAS ? "&fPremios por aportar y trofeos" : "&fAhora: &e" + this.ahora(a, l), "&7Tienes " + cuenta(l));
				if (this.tactil) {
					Formularios.dibujo(icono, switch (a) {
						case GORROS -> "gorro_corona";
						case ENTRADAS -> "neon";
						case ESTATUAS -> "calva/miniatura";
						default -> "";
					});
				}
				this.boton(this.dibujado ? 9 + 9 * a.ordinal() : 20 + a.ordinal(), this.dibujado ? 9 : 1, 1, icono, x -> {
					this.entrar(a);
					this.leer();
					this.contestar(this.saludo());
				});
				this.iconoDeLinea(9 + 9 * a.ordinal(), icono);
			}
			return;
		}
		int celdas = this.grandes() ? 2 : this.chicas() ? 1 : 3, columnas = 6 / celdas, alto = this.grandes() ? 2 : 1;
		List<Pieza> l = this.grupos.get(this.grupo).piezas();
		for (int i = 0; i < l.size(); i++) {
			Pieza p = l.get(i);
			var icono = icono(p.icono(), p.letra() + (p == this.pieza ? "&l" : "") + p.nombre(), (p.suya() ? "&a" : "&e") + p.pie());
			if (this.tactil) {
				Formularios.dibujo(icono, p.clave());
			}
			this.boton(9 + i % columnas * celdas + i / columnas * 9 * alto, celdas, alto, icono, x -> this.pulsar(p),
				IZQUIERDA + i % columnas * celdas * 18 + 0.6, 34.9 + i / columnas * alto * 18, celdas * 18 - 1.2, alto * 18 - 1.2);
		}
		if (this.grupos.size() > 1) {
			int n = this.cuantas(), ancho = 6 / n;
			for (int i = 0; i < n; i++) {
				int g = this.primera() + i;
				this.boton(36 + i * ancho, ancho, 1, icono(g == this.grupo ? Items.MAP : Items.PAPER, (g == this.grupo ? "&e&l" : "&f") + this.grupos.get(g).nombre(), "&7Tienes " + cuenta(this.grupos.get(g).piezas())), x -> this.ver(g), IZQUIERDA + i * ancho * 18 + 0.6, 91, ancho * 18 - 1.2, 13);
			}
		}
		if (!this.dibujado) {
			this.getContainer().setItem(16, icono(this.pieza.icono(), this.pieza.letra() + "&l" + this.pieza.nombre(), (this.pieza.suya() ? "&a" : "&e") + this.pieza.pie(), this.tactil ? "" : "&7" + this.pieza.que()));
		}
		this.abajo(x -> this.volver(), this::orden);
	}
}
