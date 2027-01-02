package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.PaqueteRecursos;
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
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/**
 * «Mi colección»: todo lo ganado y comprado en un solo menú (ver {@link Coleccion}). Arriba, las piezas; abajo, la elegida en grande.
 * Un clic en algo que ya se tiene lo pone; otro clic en lo que se lleva puesto lo quita. El dibujo sale de herramientas/generar_menu_coleccion.py.
 */
final class MenuColeccion extends Compras {
	static final Lamina LAMINA = new Lamina("menu_coleccion.json", "coleccion_menu");
	private static final int TARJETA = 0x1C2947, OSCURO = 0xC4CCE0;
	/** El borde izquierdo de las piezas, el sitio de la foto grande y dónde empieza lo que se lee a su lado. */
	private static final int IZQUIERDA = 5, FOTO = 9, ANCHO_FOTO = 53, TEXTO = 68;
	private static final double CENTRO = 35;
	/** Lo que puede medir un texto en la ficha sin tocar su borde. */
	private static final int HUECO = 98;
	private static final int PESTANAS = 3;
	/** Las que caben en Bedrock. */
	private static final int SOLAPAS = 6;
	private static final Pattern CUANTOS = Pattern.compile("\\d+ de \\d+");
	private static final String[] GRADOS = {"I", "II", "III", "IV", "V"};

	/** Por dónde se abrió, o null si fue por el principio. */
	private final Apartado desde;
	/** El apartado que se ve, o null si es el principio. */
	private Apartado apartado;
	private int grupo;
	private String elegida;
	/** Se calcula una vez por dibujo. */
	private List<Grupo> grupos = List.of();
	private Pieza pieza;

	private MenuColeccion(int id, Inventory inventario, ServerPlayer j, Apartado desde, int grupo, String elegida) {
		super(id, inventario, j);
		this.desde = this.apartado = desde;
		this.grupo = grupo;
		this.elegida = elegida;
		if (desde != null && elegida == null) {
			this.entrar(desde);
			this.grupo = grupo > 0 ? grupo : this.grupo;
		}
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, null, 0, null);
	}

	static void abrir(ServerPlayer j, Apartado a) {
		if (a == Apartado.AURAS && VentanaAuras.usa(j)) {
			VentanaAuras.abrir(j, null, null);
		} else {
			abrir(j, a, 0, null);
		}
	}

	/** Las auras, con esa a la vista. */
	static void aura(ServerPlayer j, String clave) {
		if (VentanaAuras.usa(j)) {
			VentanaAuras.abrir(j, clave, null);
			return;
		}
		List<Grupo> l = Apartado.AURAS.grupos(j);
		for (int g = 0; g < l.size(); g++) {
			if (l.get(g).piezas().stream().anyMatch(p -> p.clave().equals(clave))) {
				abrir(j, Apartado.AURAS, g, clave);
				return;
			}
		}
	}

	/** Los premios de una obra, con uno elegido o null. */
	static void obra(ServerPlayer j, Monumento m, String elegida) {
		abrir(j, Apartado.ESTATUAS, Math.max(0, Monumento.anunciadas().indexOf(m)), elegida);
	}

	/** Los trofeos de la noche de caza, con uno elegido o null. Si el elegido es del Rey Creeper, su pestaña. */
	static void trofeos(ServerPlayer j, String elegido) {
		int g = Monumento.anunciadas().size();
		boolean delRey = elegido != null && Apartado.ESTATUAS.grupos(j).get(g).piezas().stream().noneMatch(p -> p.clave().equals(elegido));
		abrir(j, Apartado.ESTATUAS, delRey ? g + 1 : g, elegido);
	}

	private static void abrir(ServerPlayer j, Apartado a, int grupo, String elegida) {
		// El título se pide antes de crear el cofre: lo escribe uno de prueba, que no se llega a abrir.
		MenuColeccion m = new MenuColeccion(0, j.getInventory(), j, a, grupo, elegida);
		mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuColeccion(id, inventario, j, a, grupo, elegida), m.titulo(m.saludo())), m.saludo());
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
		return (this.tactil ? "Has reunido " + m.values().stream().filter(x -> x).count() + " de " + m.size() + ". " : "") + "Elige un apartado." + (this.tactil ? efectos(this.jugador) : "");
	}

	/** En Bedrock, cada apartado es como una tienda: sus grupos, arriba; las piezas, y a un lado, la elegida, con su botón. */
	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil || this.apartado == null) {
			return null;
		}
		Aspecto a = Aspecto.taquilla(this.jugador, this.apartado.name().toLowerCase(Locale.ROOT), this.apartado.nombre, frase.equals(this.pieza.que()) ? "Tienes " + cuenta(this.piezas(this.apartado)) + "." : frase);
		int desde = Math.clamp(this.grupo - 1, 0, Math.max(0, this.grupos.size() - SOLAPAS));
		for (int g = desde; this.grupos.size() > 1 && g < Math.min(this.grupos.size(), desde + SOLAPAS); g++) {
			int cual = g;
			a.pestana(this.grupos.get(g).nombre(), g == this.grupo, () -> this.ver(cual));
		}
		for (Pieza p : this.visibles()) {
			int precio = p.accion().precio();
			boolean titulo = p.clave().startsWith("titulo/") || p.clave().equals(VestidorPayload.RANGO);
			List<Component> que = new ArrayList<>();
			if (titulo) { // Como sale en el chat.
				que.add(Component.literal(p.nombre() + " ").withColor(p.color()).append(Component.literal(this.jugador.getGameProfile().name() + ": ¡Hola!").withColor(CLARO)));
			}
			que.add(Texto.de("&7" + p.que()));
			if (precio == 0) {
				que.add(Texto.de((p.suya() ? "&a" : "&e") + p.pie()));
			}
			var icono = icono(p.icono(), p.nombre());
			Formularios.dibujo(icono, p.clave());
			boolean vende = precio > 0 && !p.suya();
			a.articulo(
				vende ? precio <= this.saldo() ? 'a' : 'r' : p.suya() ? 't' : 'x', vende ? a.cuesta(precio) : p.estado() == Estado.EN_USO ? "En uso" : p.suya() ? "Tuyo" : pendiente(p.pie().replace("¤", "")),
				p.nombre(), Formularios.imagen(this.jugador, icono), this.apartado == Apartado.AURAS ? "ui/calvos/aura/foto_" + p.clave() : null, que, List.of(this.toque(p)), p == this.pieza
			);
		}
		return a;
	}

	/** En qué punto está, en lo que mide la etiqueta de un artículo. */
	private static String pendiente(String pie) {
		return pie.length() <= 12 ? pie : CUANTOS.matcher(pie).lookingAt() ? CUANTOS.matcher(pie).results().findFirst().orElseThrow().group() : "Pendiente";
	}

	/** El botón de una pieza. El juego enseña su ficha sin avisar: la elegida, aquí, puede ser otra. */
	private Aspecto.Toque toque(Pieza p) {
		Accion a = p.accion();
		boolean falta = a.precio() > this.saldo(), nada = a.hacer() == null && a.irse() == null;
		String texto = p == this.pieza ? this.orden().texto() : falta ? leFaltan(this.jugador, a.precio()) : a.texto();
		Aspecto.Papel papel = nada || falta ? Aspecto.Papel.GRIS : a.irse() != null || p.estado() == Estado.EN_USO ? Aspecto.Papel.AZUL : p == this.pieza && this.seguro ? Aspecto.Papel.VERDE : Aspecto.Papel.ORO;
		return new Aspecto.Toque(papel, texto, () -> {
			if (!p.clave().equals(this.elegida)) {
				this.elegida = p.clave();
				this.seguro = false;
				this.leer();
			}
			this.orden().accion().run();
		});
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
			return this.seguro ? new Orden("entregar", this.confirma(), Items.EMERALD, () -> {
				this.seguro = false;
				this.hacer(a);
				this.sonar(true);
			}) : new Orden("aceptar", a.texto(), Items.PAPER, () -> {
				this.seguro = true;
				this.contestar(a.pregunta());
			});
		}
		boolean quita = this.pieza.estado() == Estado.EN_USO;
		return new Orden(quita ? Pie.OTRO : "aceptar", a.texto(), quita ? Items.BARRIER : Items.EMERALD, () -> this.hacer(a));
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

	@Override
	protected Runnable atras() {
		return this.apartado == this.desde ? null : () -> {
			this.apartado = null;
			this.seguro = false;
			this.contestar(this.saludo());
		};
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

	private List<Pieza> visibles() {
		return this.grupos.get(this.grupo).piezas();
	}

	/** Si son pocas, en grande: así se distinguen. Los títulos no tienen foto. */
	private boolean grandes() {
		return this.apartado == Apartado.AURAS || this.apartado == Apartado.ENTRADAS || this.entero() && this.apartado != Apartado.TITULOS && this.visibles().size() <= 6;
	}

	/** Si son muchas, solo su dibujo. */
	private boolean chicas() {
		return this.apartado == Apartado.GORROS && !this.grandes() && (!this.entero() || this.visibles().size() > 12);
	}

	/** Pocos títulos: de dos en dos, con el nombre más grande y sin medio menú vacío. */
	private boolean anchas() {
		return this.entero() && this.apartado == Apartado.TITULOS && this.visibles().size() <= 8;
	}

	/** Sin pestañas encima, las grandes empiezan en su sitio, una fila más arriba. */
	private boolean subidas() {
		return this.entero() && this.grandes() && this.grupos.size() == 1;
	}

	/** Cuatro justas: dos por fila, con la foto al lado del nombre. */
	private boolean cuatro() {
		return this.entero() && this.grandes() && this.visibles().size() == 4;
	}

	/** De dos en dos, de lado a lado del menú. */
	private boolean dobles() {
		return this.anchas() || this.cuatro();
	}

	/** Cuántas columnas ocupa cada pieza. */
	private int celdas() {
		return this.dobles() ? 4 : this.entero() ? this.chicas() ? 2 : 3 : this.grandes() ? 2 : this.chicas() ? 1 : 3;
	}

	// --- El dibujo --------------------------------------------------------------------------------------------

	private static JsonObject objeto(String clave) {
		return LAMINA.datos.getAsJsonObject(clave);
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
	protected int tono() {
		return Titulos.color(this.apartado == null ? "coleccion" : this.apartado.name().toLowerCase(Locale.ROOT));
	}

	@Override
	protected Component titulo(String frase) {
		boolean dibujado = PaqueteRecursos.tiene(this.jugador);
		if (!dibujado) {
			return Texto.de("&0&l" + (this.apartado == null ? "Mi colección" : this.apartado.nombre + (this.grupos.size() > 1 ? " &8· &0" + this.grupos.get(this.grupo).nombre() : "")));
		}
		MutableComponent t = MenuMisiones.cabecera(
			this.jugador, this.apartado == null ? "coleccion" : this.apartado.name().toLowerCase(Locale.ROOT), this.apartado == null ? "Mi colección" : this.apartado.nombre,
			this.apartado != null && frase.equals(this.pieza.que()) ? "Tienes " + cuenta(this.piezas(this.apartado)) + "." : frase // Su descripción ya se lee en la ficha.
		);
		if (this.apartado == null) {
			t.append(LAMINA.pieza(LAMINA.datos.get("inicio").getAsString()));
			for (Apartado a : Apartado.values()) {
				List<Pieza> l = this.piezas(a);
				String letra = "coleccion_fila" + a.ordinal(), n = cuenta(l);
				t.append(LAMINA.escribir(letra, 6.2, 69, LAMINA.recortar(this.ahora(a, l), 6.2, 59), SUAVE)).append(LAMINA.escribir(letra, 6.2, 159 - LAMINA.ancho(n, 6.2), n, ORO));
			}
			Map<String, Boolean> m = Coleccion.todas(this.jugador);
			int van = (int) m.values().stream().filter(x -> x).count();
			resumen(t, "Tu colección", van + " de " + m.size(), van == m.size() ? "Colección completa" : "Te faltan " + (m.size() - van) + " premios", "Se consiguen con misiones, eventos y monedas", van, m.size(),
				LAMINA.recortar("Título: " + this.ahora(Apartado.TITULOS, this.piezas(Apartado.TITULOS)), 6.6, 148), "");
			return t.append(this.pieSalir());
		}
		this.dibujarPiezas(t);
		if (this.grupos.size() > 1) {
			int n = this.cuantas(), ancho = 166 / n;
			for (int i = 0; i < n; i++) {
				int g = this.primera() + i;
				String nombre = this.grupos.get(g).nombre();
				boolean cabe = LAMINA.ancho(nombre, 5.8) <= ancho - 7;
				t.append(LAMINA.en(objeto("pestanas").getAsJsonArray(String.valueOf(n)).get(g == this.grupo ? 1 : 0).getAsString(), IZQUIERDA + i * ancho, ancho, g == this.grupo ? CLARO : Pie.claro(this.tono())))
					.append(LAMINA.centrar(cabe ? "coleccion_pestana" : "coleccion_pestana_chica", cabe ? 5.8 : 5, IZQUIERDA + (i + 0.5) * ancho, LAMINA.recortar(nombre, cabe ? 5.8 : 5, ancho - 6), g == this.grupo ? MenuMisiones.TINTA : CLARO));
			}
		}
		this.dibujarFicha(t);
		return t.append(this.pie(this.orden()));
	}

	private void dibujarPiezas(MutableComponent t) {
		boolean grandes = this.grandes(), chicas = this.chicas(), anchas = this.anchas(), cuatro = this.cuatro(), dobles = anchas || cuatro;
		int ancho = dobles ? 83 : chicas ? 36 : 54, columnas = dobles ? 2 : chicas ? 4 : 3;
		// Las chicas no llegan de lado a lado: centradas.
		int desde = IZQUIERDA + (dobles ? 0 : chicas ? 11 : 2);
		JsonArray marcos = LAMINA.datos.getAsJsonArray(cuatro ? "marco_cuatro" : grandes ? "marco_grande" : anchas ? "marco_doble" : chicas ? "marco_chico" : "marco_ficha");
		List<Pieza> l = this.visibles();
		for (int i = 0; i < l.size(); i++) {
			Pieza p = l.get(i);
			int f = i / columnas + (this.subidas() ? 2 : 0), x = desde + i % columnas * ancho, tono = p.suya() ? CLARO : OSCURO;
			t.append(LAMINA.en(marcos.get(f).getAsJsonArray().get(p.estado().ordinal() * 2 + (p == this.pieza ? 1 : 0)).getAsString(), x, ancho, CLARO));
			boolean titulo = p.clave().startsWith("titulo/"), solo = titulo && (this.apartado == Apartado.TITULOS || LAMINA.ancho(p.nombre(), 6.2) > 32);
			if (cuatro) {
				t.append(LAMINA.en(objeto("centrados").getAsJsonArray(p.clave()).get(f).getAsString(), x + 5, 32, tono));
				List<String> dos = LAMINA.ancho(p.nombre(), 6.8) <= 41 ? List.of(p.nombre()) : enDos(p.nombre());
				for (int k = 0; k < dos.size(); k++) {
					t.append(LAMINA.escribir("coleccion_cuatro" + f + "_" + (dos.size() == 1 ? 0 : k + 1), 6.8, x + 39, LAMINA.recortar(dos.get(k), 6.8, 41), p.color()));
				}
				continue;
			}
			if (grandes) {
				if (!titulo) {
					t.append(LAMINA.en(objeto("medianos").getAsJsonArray(p.clave()).get(f).getAsString(), x + 11, 32, tono));
				} else {
					t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("titulos").get(f).getAsString(), x + 11, 32, tono));
				}
				boolean menor = LAMINA.ancho(p.nombre(), 5.8) > 48 && LAMINA.ancho(p.nombre(), 5) <= 48;
				t.append(LAMINA.centrar("coleccion_nombre_" + (menor ? "chico" : "grande") + f, menor ? 5 : 5.8, x + 27, menor ? p.nombre() : corto(p.nombre(), 5.8, 48, 1), p.color()));
				continue;
			}
			if (anchas) {
				t.append(LAMINA.centrar("coleccion_ancha" + f, 7.4, x + 41.5, LAMINA.recortar(p.nombre(), 7.4, 72), p.color()));
				continue;
			}
			if (!solo) {
				t.append(LAMINA.en(objeto("iconos").getAsJsonArray(titulo ? "titulo" : p.clave()).get(f).getAsString(), x + (chicas ? 11 : 3), 14, tono));
			}
			if (!chicas) {
				String letra = "coleccion_ficha" + f;
				List<String> dos = solo && LAMINA.ancho(p.nombre(), 6.2) > 48 ? LAMINA.partir(p.nombre(), 5.4, 48) : List.of();
				if (dos.size() == 2) {
					for (int k = 0; k < 2; k++) {
						t.append(LAMINA.centrar(letra.replace("ficha", "doble") + "_" + k, 5.4, x + 27, dos.get(k), p.color()));
					}
				} else if (solo) {
					t.append(LAMINA.centrar(letra, 6.2, x + 27, LAMINA.recortar(p.nombre(), 6.2, 48), p.color()));
				} else {
					List<String> partes = LAMINA.ancho(p.nombre(), 6.2) <= 33 ? List.of() : LAMINA.partir(corto(p.nombre(), 5.4, 34, 2), 5.4, 34);
					if (partes.isEmpty()) {
						t.append(LAMINA.escribir(letra, 6.2, x + 19, p.nombre(), p.color()));
					}
					for (int k = 0; k < Math.min(2, partes.size()); k++) {
						t.append(LAMINA.escribir(letra.replace("ficha", "doble") + "_" + k, 5.4, x + 19, LAMINA.recortar(partes.get(k), 5.4, 34), p.color()));
					}
				}
			}
		}
	}

	/** El nombre, sin sus últimas palabras si no cabe en esas líneas: entero se lee en la ficha. */
	private static String corto(String nombre, double alto, double ancho, int lineas) {
		String n = nombre;
		while (LAMINA.partir(n, alto, ancho).size() > lineas && n.indexOf(' ') > 0) {
			n = n.substring(0, n.lastIndexOf(' ')).replaceAll("( (de|del|la|las|el|los|con|y|a|en))+$", "");
		}
		return n;
	}

	/** El nombre en dos renglones lo más parecidos posible. */
	private static List<String> enDos(String nombre) {
		int corte = -1;
		for (int i = nombre.indexOf(' '); i >= 0; i = nombre.indexOf(' ', i + 1)) {
			if (corte < 0 || Math.abs(nombre.length() - 2 * i) < Math.abs(nombre.length() - 2 * corte)) {
				corte = i;
			}
		}
		return corte < 0 ? List.of(nombre) : List.of(nombre.substring(0, corte), nombre.substring(corte + 1));
	}

	private void dibujarFicha(MutableComponent t) {
		Pieza p = this.pieza;
		t.append(Pie.rotulo(this.grupos.size() > 1 ? this.grupos.get(this.grupo).nombre() : "Elegida", cuenta(this.visibles()))).append(Pie.ficha());
		if (p.clave().startsWith("titulo/")) {
			// Como sale en el chat.
			String quien = this.jugador.getGameProfile().name();
			boolean cabe = LAMINA.ancho(p.nombre(), 6) <= 46;
			t.append(LAMINA.en(LAMINA.datos.get("bocadillo").getAsString(), FOTO, ANCHO_FOTO, CLARO))
				.append(cabe ? LAMINA.centrar("coleccion_bocadillo0", 6, CENTRO, p.nombre(), p.color()) : LAMINA.centrar("coleccion_bocadillo0_chico", 5.4, CENTRO, p.nombre(), p.color()))
				.append(LAMINA.centrar("coleccion_bocadillo1", 5.4, CENTRO, LAMINA.ancho(quien + ": ¡Hola!", 5.4) <= 46 ? quien + ": ¡Hola!" : LAMINA.recortar(quien, 5.4, 46), CLARO));
		} else {
			if (this.apartado != Apartado.AURAS) { // Las fotos de las auras ya llevan su fondo.
				t.append(LAMINA.en(LAMINA.datos.get("disco").getAsString(), FOTO, ANCHO_FOTO, apagar(p.color())));
			}
			t.append(LAMINA.en(objeto("vistas").get(p.clave()).getAsString(), FOTO + 1, ANCHO_FOTO - 3, CLARO));
		}
		explicar(t, p.nombre(), p.color(), p.que(), p.pie(), p.suya());
	}

	/** Lo que se lee a la derecha del dibujo, en la ficha de lo elegido: cómo se llama, qué es y, abajo, si ya es suyo o cómo se consigue. */
	static void explicar(MutableComponent t, String nombre, int color, String que, String pie, boolean suyo) {
		double alto = LAMINA.ancho(nombre, 8.6) <= HUECO ? 8.6 : LAMINA.ancho(nombre, 7.4) <= HUECO ? 7.4 : 6.4;
		List<String> n = LAMINA.partir(nombre, alto, HUECO), l = new ArrayList<>(n.subList(1, n.size()));
		t.append(LAMINA.escribir("coleccion_nombre" + (alto > 8 ? "" : alto > 7 ? "_mediano" : "_menudo"), alto, TEXTO, LAMINA.recortar(n.getFirst(), alto, HUECO), color));
		l.addAll(LAMINA.partir(que.replace('\n', ' '), 6.2, HUECO));
		for (int i = 0; i < Math.min(3, l.size()); i++) {
			t.append(LAMINA.escribir("coleccion_que" + i, 6.2, TEXTO, i == 2 && l.size() > 3 ? LAMINA.recortar(l.get(i) + "……", 6.2, HUECO) : l.get(i), i < n.size() - 1 ? color : SUAVE));
		}
		t.append(LAMINA.escribir("coleccion_pie", 6.6, TEXTO, LAMINA.recortar(pie, 6.6, HUECO), suyo ? VERDE : ORO));
	}

	/** La ficha de una lista: cuánto se lleva de todo, con su barra. */
	static void resumen(MutableComponent t, String rotulo, String cuenta, String titulo, String detalle, int van, int todos, String izquierda, String derecha) {
		t.append(Pie.rotulo(rotulo, cuenta)).append(Pie.ficha())
			.append(LAMINA.escribir("coleccion_suma", 8.6, 12, titulo, CLARO)).append(LAMINA.escribir("coleccion_suma0", 6.2, 12, detalle, SUAVE));
		for (int i = 0; i < 4; i++) {
			t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("barra").get(MenuPerfil.parte(van, todos)).getAsJsonArray().get(i).getAsString(), 12 + 38 * i, 38, CLARO));
		}
		t.append(LAMINA.escribir("coleccion_suma1", 6.6, 12, izquierda, ORO)).append(LAMINA.escribir("coleccion_suma1", 6.6, 164 - LAMINA.ancho(derecha, 6.6), derecha, CLARO));
	}

	/** «Ahora: Velocidad II, 3 min», que en Java se lee en el inventario. */
	private static String efectos(ServerPlayer j) {
		List<String> l = j.getActiveEffects().stream().filter(MobEffectInstance::showIcon).sorted().map(e -> {
			String grado = e.getAmplifier() > 0 && e.getAmplifier() < GRADOS.length ? " " + GRADOS[e.getAmplifier()] : "";
			int s = e.getDuration() / 20;
			return "&e" + Formularios.sinColor(Formularios.texto(j, e.getEffect().value().getDisplayName())) + grado + "&f" + (e.isInfiniteDuration() ? "" : s < 60 ? ", " + s + " s" : ", " + Math.round(s / 60F) + " min");
		}).toList();
		return l.isEmpty() ? "" : "\nEfectos: " + String.join("; ", l) + ".";
	}

	// --- Los botones --------------------------------------------------------------------------------------------

	@Override
	protected void rellenar() {
		this.leer();
		if (this.apartado == null) {
			this.boton(this.pie(), this.entero() ? 3 : 1, 1, this.iconoSalir(), x -> this.salir());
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
					if (a == Apartado.AURAS && VentanaAuras.usa(this.jugador)) {
						this.irse(j -> VentanaAuras.abrir(j, null, null));
						return;
					}
					this.entrar(a);
					this.leer();
					this.contestar(this.saludo());
				});
			}
			return;
		}
		boolean ancho = this.entero();
		int celdas = this.celdas(), columnas = this.dobles() ? 2 : ancho ? this.chicas() ? 4 : 3 : 6 / celdas, alto = this.grandes() ? 2 : 1, primero = ancho && !this.subidas() ? 18 : 9;
		List<Pieza> l = this.visibles();
		for (int i = 0; i < l.size(); i++) {
			Pieza p = l.get(i);
			var icono = icono(p.icono(), p.letra() + (p == this.pieza ? "&l" : "") + p.nombre(), (p.suya() ? "&a" : "&e") + p.pie());
			if (this.tactil) {
				Formularios.dibujo(icono, p.clave());
			}
			int paso = this.dobles() ? 83 : this.chicas() ? 36 : 54;
			this.boton(primero + i % columnas * (this.dobles() ? 5 : celdas) + i / columnas * 9 * alto, celdas, alto, icono, x -> this.pulsar(p),
				IZQUIERDA + (this.dobles() ? 0 : this.chicas() ? 11 : 2) + i % columnas * paso + 0.6, (this.subidas() ? 35.9 : 53.9) + i / columnas * alto * 18, paso - 1.2, alto * 18 - 1.2);
		}
		if (this.grupos.size() > 1) {
			int n = this.cuantas(), casillas = (ancho ? 9 : 6) / n, mide = 166 / n;
			for (int i = 0; i < n; i++) {
				int g = this.primera() + i;
				this.boton((ancho ? 9 : 36) + (ancho && n == 2 ? i * 5 : i * casillas), casillas, 1, icono(g == this.grupo ? Items.MAP : Items.PAPER, (g == this.grupo ? "&e&l" : "&f") + this.grupos.get(g).nombre(), "&7Tienes " + cuenta(this.grupos.get(g).piezas())), x -> this.ver(g), IZQUIERDA + i * mide + 0.6, 37, mide - 1.2, Toldo.ALTO);
			}
		}
		if (!this.dibujado) {
			this.getContainer().setItem(16, icono(this.pieza.icono(), this.pieza.letra() + "&l" + this.pieza.nombre(), (this.pieza.suya() ? "&a" : "&e") + this.pieza.pie(), this.tactil ? "" : "&7" + this.pieza.que()));
		}
		this.abajo(this::orden);
	}
}
