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
	/** Lo que puede medir un texto en la ficha sin tocar su borde. */
	private static final int HUECO = 98;
	private static final int PESTANAS = 3;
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
		if (VentanaColeccion.usa(j)) {
			VentanaColeccion.inicio(j);
		} else {
			abrir(j, null, 0, null);
		}
	}

	static void abrir(ServerPlayer j, Apartado a) {
		if (VentanaColeccion.usa(j)) {
			VentanaColeccion.abrir(j, a, null, null);
		} else if (!Apartado.de(j).contains(a)) {
			Nombres.hacer(j, "taller feria");
		} else {
			abrir(j, a, 0, null);
		}
	}

	/** Un apartado, con esa pieza a la vista. @param orden su clave, con un punto donde lleva una barra */
	static void pieza(ServerPlayer j, Apartado a, String orden) {
		if (VentanaColeccion.usa(j)) {
			VentanaColeccion.abrir(j, a, orden, null);
			return;
		}
		if (!Apartado.de(j).contains(a)) { // «Objetos», en Java sin el modpack: sus fichas del Taller.
			Nombres.hacer(j, "taller objeto " + orden.replaceFirst("^arma\\.", ""));
			return;
		}
		String clave = orden.replace('.', '/');
		List<Grupo> l = a.grupos(j);
		for (int g = 0; g < l.size(); g++) {
			if (l.get(g).piezas().stream().anyMatch(p -> p.clave().equals(clave))) {
				abrir(j, a, g, clave);
				return;
			}
		}
	}

	/** Los premios de una obra, con uno elegido o null. */
	static void obra(ServerPlayer j, Monumento m, String elegida) {
		estatua(j, Math.max(0, Monumento.anunciadas().indexOf(m)), elegida);
	}

	/** Los trofeos de la noche de caza, con uno elegido o null. Si el elegido es del Rey Creeper, su pestaña. */
	static void trofeos(ServerPlayer j, String elegido) {
		int g = Monumento.anunciadas().size();
		boolean delRey = elegido != null && Apartado.ESTATUAS.grupos(j).get(g).piezas().stream().noneMatch(p -> p.clave().equals(elegido));
		estatua(j, delRey ? g + 1 : g, elegido);
	}

	private static void estatua(ServerPlayer j, int grupo, String elegida) {
		if (VentanaColeccion.usa(j)) {
			VentanaColeccion.abrir(j, Apartado.ESTATUAS, elegida != null ? elegida.replace('/', '.') : VentanaColeccion.clave(Apartado.ESTATUAS.grupos(j).get(grupo).piezas().getFirst()), null);
		} else {
			abrir(j, Apartado.ESTATUAS, grupo, elegida);
		}
	}

	private static void abrir(ServerPlayer j, Apartado a, int grupo, String elegida) {
		// El título se pide antes de crear el cofre: lo escribe uno de prueba, que no se llega a abrir.
		MenuColeccion m = new MenuColeccion(0, j.getInventory(), j, a, grupo, elegida);
		mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuColeccion(id, inventario, j, a, grupo, elegida), m.titulo(m.saludo())), m.saludo());
	}

	// --- Qué se ve --------------------------------------------------------------------------------------------

	/** Abre un apartado por lo que se lleva puesto o, si no, por lo primero que se tiene; las estatuas, por la última de la que se tiene un premio, o por la más reciente. */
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
		for (int g = l.size() - 1; g >= 0; g--) {
			for (Pieza p : l.get(g).piezas().reversed()) {
				if (p.estado() == Estado.EN_USO) {
					this.grupo = g;
					this.elegida = p.clave();
					return;
				}
				if (p.suya()) {
					this.grupo = g;
					this.elegida = p.clave();
				}
			}
		}
	}

	private void leer() {
		this.grupos = this.apartado == null ? List.of() : this.tactil ? VentanaColeccion.grupos(this.jugador, this.apartado) : this.apartado.grupos(this.jugador);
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
		return "Elige un apartado.";
	}

	// --- En Bedrock, con el mismo reparto que una tienda --------------------------------------------------------

	/** Los apartados, cada uno con la figura que lleva en Java y cuánto se ha reunido. A un lado, lo que lleva puesto. */
	private Aspecto portada(ServerPlayer j) {
		Map<String, Boolean> todas = Coleccion.todas(j);
		Aspecto l = Aspecto.taquilla(j, "coleccion", "Mi colección", "Has reunido " + todas.values().stream().filter(x -> x).count() + " de " + todas.size() + ".");
		List<Component> lleva = new ArrayList<>();
		for (Apartado a : Apartado.de(j)) {
			List<Pieza> piezas = this.piezas(a);
			String de = switch (a) {
				case TITULOS -> "Título";
				case GORROS -> "Gorro";
				case AURAS -> "Aura";
				case ENTRADAS -> "Entrada";
				case OBJETOS -> "A la espalda";
				case ESTATUAS -> null;
			};
			String ahora = piezas.stream().filter(p -> p.estado() == Estado.EN_USO).map(Pieza::nombre).findFirst().orElse(a == Apartado.ENTRADAS ? a.nada : null);
			if (de != null && ahora != null) {
				lleva.add(linea("&7" + de + ": &f" + ahora));
			}
			l.directo(Aspecto.figura(a.name().toLowerCase(Locale.ROOT)), a.nombre, cuenta(piezas), () -> {
				this.entrar(a);
				this.leer();
				this.contestar(this.saludo());
			});
		}
		String efectos = efectos(j);
		if (!efectos.isEmpty()) {
			lleva.add(linea(efectos));
		}
		return l.entrada("En uso", Aspecto.figura("coleccion"), lleva, List.of());
	}

	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		ServerPlayer j = this.jugador;
		if (this.apartado == null) {
			return this.portada(j);
		}
		Apartado cual = this.apartado;
		// Su descripción ya se lee en la ficha.
		Aspecto l = Aspecto.taquilla(j, cual.name().toLowerCase(Locale.ROOT), cual.nombre, frase.isEmpty() || frase.equals(this.pieza.que()) ? "Tienes " + cuenta(this.piezas(cual)) + "." : frase);
		int primero = Math.clamp(this.grupo - Aspecto.EN_FILA / 2, 0, Math.max(0, this.grupos.size() - Aspecto.EN_FILA));
		for (int g = primero; g < Math.min(this.grupos.size(), primero + Aspecto.EN_FILA); g++) {
			int este = g;
			String nombre = this.grupos.get(g).nombre();
			l.pestana(nombre.equals(Coleccion.RETIRADOS) ? "Retirados" : nombre.equals(Feria.Clase.ESPALDA.varios) ? "Espalda" : nombre, g == this.grupo, () -> this.ver(este));
		}
		for (Pieza p : this.visibles()) {
			boolean esta = p == this.pieza;
			Accion a = p.accion();
			Orden o = this.orden(p, esta && this.seguro);
			List<Aspecto.Toque> toques = new ArrayList<>(List.of(new Aspecto.Toque(papel(o.dibujo()), o.texto(), () -> {
				this.mirar(p);
				o.accion().run();
			})));
			Feria.Objeto suena = cual == Apartado.OBJETOS ? Feria.de(p.clave().substring("arma/".length())) : null;
			if (suena != null && Feria.suena(suena)) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.AZUL, "Escuchar", () -> {
					this.mirar(p);
					Feria.oir(j, suena, Instrumentos.QUIEN);
					this.contestar("Así suena.");
				}));
			}
			List<Component> que = new ArrayList<>(List.of(linea((p.suya() ? "&a" : "&e") + (a.precio() > 0 ? "En venta" : p.pie())), linea("&7" + VentanaColeccion.que(j, p))));
			if (p.clave().startsWith("titulo/") || p.clave().equals(VestidorPayload.RANGO)) { // Como sale en el chat.
				que.addFirst(Component.literal(p.nombre() + " ").withColor(p.color()).append(Component.literal(j.getGameProfile().name() + ": ¡Hola!").withColor(CLARO)));
			}
			int vale = a.precio() > 0 ? a.precio() : !p.suya() && p.pie().startsWith("¤") ? Integer.parseInt(p.pie().replaceAll("\\D", "")) : 0; // También lo que se vende en otra tienda.
			String avance = vale > 0 ? null : VentanaColeccion.cuanto(j, p);
			l.articulo(
				p.suya() ? 't' : vale > this.saldo() ? 'r' : vale > 0 ? 'a' : avance != null ? 'x' : 'i', p.suya() ? l.tuyo(p.estado() == Estado.EN_USO) : vale > 0 ? Texto.numero(vale) : avance != null ? avance : "",
				p.nombre(), Formularios.imagen(j, Formularios.dibujo(icono(p.icono(), ""), p.clave())), cual == Apartado.AURAS ? "ui/calvos/aura/foto_" + p.clave() : null, que,
				toques, esta
			);
		}
		return l;
	}

	/** Pasa a ser la elegida. */
	private void mirar(Pieza p) {
		if (!p.clave().equals(this.elegida)) {
			this.elegida = p.clave();
			this.seguro = false;
			this.leer();
		}
	}

	/** El color del botón grande, en Bedrock. */
	static Aspecto.Papel papel(String dibujo) {
		return switch (dibujo) {
			case "aceptar" -> Aspecto.Papel.ORO;
			case "entregar" -> Aspecto.Papel.VERDE;
			case Pie.OTRO -> Aspecto.Papel.AZUL;
			default -> Aspecto.Papel.GRIS;
		};
	}

	/** El de una pieza que no tiene por qué ser la elegida. @param armado si ya se ha hecho en ella el primer clic */
	private Orden orden(Pieza p, boolean armado) {
		Pieza antes = this.pieza;
		boolean seguro = this.seguro;
		this.pieza = p;
		this.seguro = armado;
		try {
			return this.orden();
		} finally {
			this.pieza = antes;
			this.seguro = seguro;
		}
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

	/** Las pestañas que se ven en un cofre: como mucho tres, con la elegida entre ellas. */
	private int primera() {
		return Math.clamp(this.grupo - 1, 0, Math.max(0, this.grupos.size() - PESTANAS));
	}

	private int cuantas() {
		return Math.min(PESTANAS, this.grupos.size());
	}

	private List<Pieza> visibles() {
		return this.grupos.get(this.grupo).piezas();
	}

	/** Si son pocas, en grande: así se distinguen. */
	private boolean grandes() {
		return this.apartado == Apartado.AURAS || this.apartado == Apartado.ENTRADAS || this.entero() && this.visibles().size() <= 6;
	}

	/** Si son muchas, solo su dibujo. */
	private boolean chicas() {
		return this.apartado == Apartado.GORROS && !this.grandes() && (!this.entero() || this.visibles().size() > 12);
	}

	/** Siete u ocho títulos: de dos en dos, con el nombre más grande. */
	private boolean anchas() {
		return this.entero() && this.apartado == Apartado.TITULOS && !this.grandes() && this.visibles().size() <= 8;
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
			for (Apartado a : Apartado.de(this.jugador)) {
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
			if (cuatro) {
				t.append(LAMINA.en(objeto("centrados").getAsJsonArray(p.clave()).get(f).getAsString(), x + 5, 32, tono));
				List<String> dos = LAMINA.ancho(p.nombre(), 6.8) <= 41 ? List.of(p.nombre()) : enDos(p.nombre());
				for (int k = 0; k < dos.size(); k++) {
					t.append(LAMINA.escribir("coleccion_cuatro" + f + "_" + (dos.size() == 1 ? 0 : k + 1), 6.8, x + 39, LAMINA.recortar(dos.get(k), 6.8, 41), p.color()));
				}
				continue;
			}
			if (grandes) {
				t.append(LAMINA.en(objeto("medianos").getAsJsonArray(p.clave()).get(f).getAsString(), x + 11, 32, tono));
				boolean menor = LAMINA.ancho(p.nombre(), 5.8) > 48 && LAMINA.ancho(p.nombre(), 5) <= 48;
				t.append(LAMINA.centrar("coleccion_nombre_" + (menor ? "chico" : "grande") + f, menor ? 5 : 5.8, x + 27, menor ? p.nombre() : corto(p.nombre(), 5.8, 48, 1), p.color()));
				continue;
			}
			t.append(LAMINA.en(objeto("iconos").getAsJsonArray(p.clave()).get(f).getAsString(), x + (chicas ? 11 : anchas ? 5 : 3), 14, tono));
			if (anchas) {
				t.append(LAMINA.escribir("coleccion_ancha" + f, 7.4, x + 23, LAMINA.recortar(p.nombre(), 7.4, 56), p.color()));
			} else if (!chicas) {
				String letra = "coleccion_ficha" + f;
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
		if (this.apartado != Apartado.AURAS) { // Las fotos de las auras ya llevan su fondo.
			t.append(LAMINA.en(LAMINA.datos.get("disco").getAsString(), FOTO, ANCHO_FOTO, apagar(p.color())));
		}
		t.append(LAMINA.en(objeto("vistas").get(p.clave()).getAsString(), FOTO + 1, ANCHO_FOTO - 3, CLARO));
		// Lo que cuesta un título se lee en el botón: aquí, dónde se ve.
		explicar(t, p.nombre(), p.color(), p.que(), this.apartado == Apartado.TITULOS && p.accion().precio() > 0 ? "Sobre tu cabeza y en el chat" : p.pie(), p.suya());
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

	/** «Efectos: Velocidad II, 3 min», que en Java se leen en el inventario. */
	private static String efectos(ServerPlayer j) {
		List<String> l = j.getActiveEffects().stream().filter(MobEffectInstance::showIcon).sorted().map(e -> {
			String grado = e.getAmplifier() > 0 && e.getAmplifier() < GRADOS.length ? " " + GRADOS[e.getAmplifier()] : "";
			int s = e.getDuration() / 20;
			return "&e" + Formularios.sinColor(Formularios.texto(j, e.getEffect().value().getDisplayName())) + grado + "&f" + (e.isInfiniteDuration() ? "" : s < 60 ? ", " + s + " s" : ", " + Math.round(s / 60F) + " min");
		}).toList();
		return l.isEmpty() ? "" : "&7Efectos: " + String.join("&7; ", l);
	}

	// --- Los botones --------------------------------------------------------------------------------------------

	@Override
	protected void rellenar() {
		this.leer();
		if (this.tactil) {
			return;
		}
		if (this.apartado == null) {
			this.boton(this.pie(), this.entero() ? 3 : 1, 1, this.iconoSalir(), x -> this.salir());
			for (Apartado a : Apartado.de(this.jugador)) {
				List<Pieza> l = this.piezas(a);
				var icono = icono(a.icono, "&e" + a.nombre, a == Apartado.ESTATUAS ? "&fPremios por aportar y trofeos" : "&fAhora: &e" + this.ahora(a, l), "&7Tienes " + cuenta(l));
				this.boton(this.dibujado ? 9 + 9 * a.ordinal() : 20 + a.ordinal(), this.dibujado ? 9 : 1, 1, icono, x -> {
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
			this.getContainer().setItem(16, icono(this.pieza.icono(), this.pieza.letra() + "&l" + this.pieza.nombre(), (this.pieza.suya() ? "&a" : "&e") + this.pieza.pie(), "&7" + this.pieza.que()));
		}
		this.abajo(this::orden);
	}
}
