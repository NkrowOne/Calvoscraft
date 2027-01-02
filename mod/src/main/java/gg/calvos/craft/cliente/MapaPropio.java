package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AmigosPayload.Amigo;
import gg.calvos.craft.red.BuscarPayload;
import gg.calvos.craft.red.GentePayload.Persona;
import gg.calvos.craft.red.GentePayload.Trato;
import gg.calvos.craft.red.LugaresPayload.Lugar;
import gg.calvos.craft.red.PideGentePayload;
import gg.calvos.craft.red.PideGentePayload.Que;
import gg.calvos.craft.red.SitioPayload;
import gg.calvos.craft.red.TumbasPayload;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.controls.key.MinimapKeyMappings;
import xaero.lib.client.gui.config.context.BuiltInEditConfigScreenContexts;
import xaero.map.WorldMapSession;
import xaero.map.controls.ControlsRegister;
import xaero.map.element.HoveredMapElementHolder;
import xaero.map.gui.GuiMap;
import xaero.map.gui.GuiWorldMapSettings;
import xaero.map.radar.tracker.PlayerTrackerMapElement;

/**
 * El mapa grande en nuestro servidor. El terreno lo sigue dibujando Xaero; sus catorce iconos sin nombre y su menú, que ofrecía un teletransporte
 * que solo funciona a los administradores, se cambian por un panel con los viajes que sí existen, los sitios guardados, los amigos y un buscador
 * que admite coordenadas y nombres de jugadores. Los sitios se envían a los amigos, nunca al chat de todos. En otros servidores y en un mundo propio, Xaero queda como es.
 */
public final class MapaPropio {
	private static final String PISTA = "Busca un sitio, un jugador o X Z", NUEVA = "nueva", VERLOS = "verlos", PISTA_AMIGO = "Escribe tres letras del nombre";
	/** Cuánto se espera tras la última letra antes de buscar, y cada cuánto se renueva la lista de amigos. */
	private static final long LETRA = 200, RENUEVA = 2000;
	/** Con más amigos sin conexión, salen todos juntos en una fila que se despliega; y los que caben en un menú. */
	private static final int AUSENTES = 3, EN_MENU = 8;
	private static final int ANCHO = 292, MARGEN = 14, CABECERA = 48, FILA = 42, TITULO = 30, MENU = 226, OPCION = 30, CONTACTO = 292, ACCION = 74, PESTANA = 18, PESTANA_ALTO = 64;
	/** Lo que tarda el panel en plegarse o desplegarse, en milisegundos. */
	private static final float PLIEGA = 260;

	/** Los datos que Xaero no publica. Si una versión nueva los cambia, su mapa se queda como es en vez de cerrar el juego. */
	private static Field camaraX, camaraZ, destino, escala, zoom, fija, senalado, bloqueX, bloqueY, bloqueZ;
	private static Method acercar;
	private static MapaPropio actual;

	private record Zona(float x, float y, float w, float h, Runnable que, String nota) {
	}

	/** @param tono de qué color va el texto */
	private record Opcion(String texto, int tono, Runnable que) {
	}

	/** Lo que se puede hacer con alguien, con su dibujo. */
	private record Accion(String figura, String texto, Runnable que) {
	}

	/**
	 * Lo que va encima de las opciones cuando el menú es el de una persona.
	 * @param pide qué se consigue con los botones, o null si no hace falta decirlo
	 */
	private record Contacto(Persona quien, String pide, List<Opcion> botones, List<Accion> acciones) {
	}

	/** Un dibujo del mapa que se puede pulsar. */
	private record Marca(Lugar lugar, float x, float y) {
	}

	private record Fila(String clave, String nombre, String detalle, String busca, Dibujo dibujo, Runnable centrar, String boton, boolean dorado, Runnable que, Runnable menu) {
	}

	private interface Dibujo {
		void pintar(Pintor p, float x, float y);
	}

	/** Cómo dejó el jugador el panel la última vez. Solo lo cambia la pestaña; null si aún no se ha leído. */
	private static Boolean recordado;

	private final GuiMap pantalla;
	private final Campo buscador = new Campo(PISTA, "", PideGentePayload.LARGO);
	private final List<Zona> zonas = new ArrayList<>();
	private final Map<String, Float> sobre = new HashMap<>();
	private List<Marca> marcas = List.of();
	private float unidad = 1, ratonX, ratonY, paso, baja, quiere, tope, panelAlto;
	private long antes = Util.getMillis();
	private boolean mano, escribiendo;
	private String nota;
	private float notaY;
	private boolean notaIzquierda, plegado = plegadoDeSerie();
	/** De 0, plegado, a 1, desplegado. */
	private float abre = this.plegado ? 0 : 1;
	/** El panel se está usando para añadir a un amigo; y si se han desplegado los que no están en línea. */
	private boolean anade, ausentes, enviadas;
	/** Lo último que se ha pedido al servidor, y cuándo se escribió la última letra. */
	private String pedido, escrito = "";
	private long pedida, letra;
	/** Dónde se pulsó el mapa, para distinguir un clic de un arrastre. */
	private double[] pulsado;

	private String menuTitulo, menuDetalle;
	private List<Opcion> menu = List.of();
	private Contacto contacto;
	private float menuX, menuY;

	/** Hasta cuándo se espera lo que contesta el servidor a una orden: el chat no se ve con el mapa abierto. */
	private long espera, avisoHasta;
	private String aviso;
	/** De qué hablan esas respuestas. */
	private static final Pattern RESPUESTA = Pattern.compile("\\b(casas?|lugar|combate|partida|juego|peticion|linea|jugador|monedas|enviar|enviado|ciudad|creativo|voz|grupo|llamando|llamada)\\b"),
		PETICION = Pattern.compile("\\b(tu|otra) peticion\\b");
	/** A quién se le ha pedido un viaje, y hasta cuándo puede contestar. */
	private static String pedidoA = "";
	private static long peticion;
	/** Lo que dura una petición de teletransporte, y a cuánto hay que aparecer para saber que se ha viajado, en bloques. */
	private static final int DURA = 62_000, SALTO = 16;
	private Vec3 estaba;

	private MapaPropio(GuiMap pantalla) {
		this.pantalla = pantalla;
	}

	static void registrar() {
		try {
			camaraX = campo("cameraX");
			camaraZ = campo("cameraZ");
			destino = campo("cameraDestination");
			escala = campo("scale");
			zoom = campo("destScale");
			fija = campo("attachedCamera");
			senalado = campo("viewed");
			bloqueX = campo("mouseBlockPosX");
			bloqueY = campo("mouseBlockPosY");
			bloqueZ = campo("mouseBlockPosZ");
			acercar = GuiMap.class.getDeclaredMethod("changeZoom", double.class, int.class);
			acercar.setAccessible(true);
		} catch (ReflectiveOperationException | LinkageError e) {
			CalvosCraft.LOG.warn("Esta versión del mapa de Xaero no admite nuestro panel: se queda el suyo", e);
			acercar = null;
			return;
		}
		Rumbo.registrar();
		GentePropia.aviso = t -> {
			if (actual != null) {
				actual.avisar(t);
			}
		};
		GentePropia.guia = s -> {
			if (disponible()) {
				Puntos.ir(GentePropia.nombre(s), s.x(), s.y(), s.z());
			}
		};
		Tarjetas.aparte = MapaPropio::puesto;
		ClientReceiveMessageEvents.GAME.register((texto, sobreLaBarra) -> {
			if (actual != null && puesto(Minecraft.getInstance().gui.screen())) {
				actual.responder(texto);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (actual != null && puesto(mc.gui.screen())) {
				actual.viajado(mc);
			}
		});
		ScreenEvents.AFTER_INIT.register((mc, s, ancho, alto) -> {
			if (s instanceof GuiMap mapa && UltimaMuerte.enElServidor()) {
				if (actual == null || actual.pantalla != mapa) {
					actual = new MapaPropio(mapa);
				}
				actual.preparar();
			}
		});
	}

	private static Field campo(String nombre) throws NoSuchFieldException {
		Field f = GuiMap.class.getDeclaredField(nombre);
		f.setAccessible(true);
		return f;
	}

	/** Si el mapa abierto lleva nuestro panel. */
	public static boolean puesto(Object pantalla) {
		return actual != null && actual.pantalla == pantalla;
	}

	/** En el servidor y con nuestro panel disponible. */
	public static boolean disponible() {
		return acercar != null && UltimaMuerte.enElServidor();
	}

	/** La tecla de la lista de puntos abre el mapa, que es donde están ahora. */
	public static void abrir() {
		abrir(null);
	}

	/** @param desde la pantalla a la que lleva su «Volver»; con null, el mapa solo se cierra */
	static void abrir(Screen desde) {
		WorldMapSession s = WorldMapSession.getCurrentSession();
		Minecraft mc = Minecraft.getInstance();
		if (s != null && mc.getCameraEntity() != null) {
			mc.gui.setScreen(new GuiMap(desde, null, s.getMapProcessor(), mc.getCameraEntity()));
		}
	}

	/** Con ese sitio en el centro. */
	static void en(Screen desde, int x, int z) {
		abrir(desde);
		if (actual != null) {
			actual.centrar(x, z);
		}
	}

	private void preparar() {
		this.estaba = null;
		Screens.getWidgets(this.pantalla).clear();
		GuiMap.hiddenUI = false;
		poner(fija, false); // Quien la dejara fija ya no tiene el botón para soltarla.
		ScreenEvents.afterExtract(this.pantalla).register((s, g, x, y, a) -> this.pintar(g, x, y));
		ScreenEvents.remove(this.pantalla).register(s -> Puntos.refrescar());
		ScreenMouseEvents.allowMouseClick(this.pantalla).register((s, e) -> this.pulsar(e));
		ScreenMouseEvents.allowMouseRelease(this.pantalla).register((s, e) -> this.soltar(e));
		ScreenMouseEvents.allowMouseDrag(this.pantalla).register((s, e, dx, dy) -> {
			if (this.escribiendo) {
				this.buscador.apuntar((float) e.x() / this.unidad, true);
			}
			return !this.escribiendo;
		});
		ScreenMouseEvents.allowMouseScroll(this.pantalla).register((s, x, y, dx, dy) -> {
			this.menu = List.of();
			if (this.enElPanel((float) x / this.unidad, (float) y / this.unidad)) {
				this.quiere = Math.clamp(this.quiere - (float) dy * 40, 0, this.tope);
				return false;
			}
			return true;
		});
		ScreenKeyboardEvents.allowKeyPress(this.pantalla).register((s, e) -> this.tecla(e));
		ScreenKeyboardEvents.allowKeyRelease(this.pantalla).register((s, e) -> !this.buscador.activo() && deXaero(e));
		ScreenKeyboardEvents.allowCharType(this.pantalla).register((s, e) -> {
			if (this.buscador.letra(e)) {
				this.quiere = 0;
			}
			return false;
		});
	}

	// ---- Teclado y ratón ----

	/** Las que siguen haciendo lo de siempre. El resto de atajos de Xaero actúa sobre lo que hay bajo el ratón sin preguntar: uno de ellos borra puntos. */
	private static boolean deXaero(KeyEvent e) {
		return e.key() == InputConstants.KEY_ESCAPE || e.key() == InputConstants.KEY_LCONTROL || e.key() == InputConstants.KEY_RCONTROL
			|| ControlsRegister.keyOpenMap.matches(e) || ControlsRegister.keyZoomIn.matches(e) || ControlsRegister.keyZoomOut.matches(e) || ControlsRegister.keyOpenSettings.matches(e);
	}

	private boolean tecla(KeyEvent e) {
		if (Tarjetas.tecla(e)) {
			return false;
		}
		if (e.key() == InputConstants.KEY_ESCAPE && (!this.menu.isEmpty() || this.buscador.activo() || this.anade)) {
			if (this.menu.isEmpty() && this.anade) {
				this.anadir(false);
			} else if (this.menu.isEmpty()) {
				this.buscador.vaciar();
				this.buscador.activar(false);
			}
			this.menu = List.of();
			return false;
		}
		if (this.buscador.activo()) {
			if (Campo.intro(e)) {
				this.buscar();
			} else if (this.buscador.tecla(e)) {
				this.quiere = 0;
			}
			return e.key() == InputConstants.KEY_ESCAPE;
		}
		if (MinimapKeyMappings.ADD_WAYPOINT.matches(e)) {
			this.guardar(entero(bloqueX), this.altura(), entero(bloqueZ));
			return false;
		}
		if (MinimapKeyMappings.WAYPOINT_MENU.matches(e)) {
			this.pantalla.onClose();
			return false;
		}
		return deXaero(e);
	}

	private static Path marca() {
		return FabricLoader.getInstance().getConfigDir().resolve("calvoscraft-mapa.txt");
	}

	private static boolean plegadoDeSerie() {
		if (recordado == null) {
			try {
				recordado = Files.exists(marca()) && Files.readString(marca()).strip().equals("panel=plegado");
			} catch (IOException e) {
				recordado = false;
			}
		}
		return recordado;
	}

	private void plegar() {
		this.plegado = !this.plegado;
		this.menu = List.of();
		if (this.plegado && this.anade) {
			this.anadir(false);
		}
		recordado = this.plegado;
		try {
			Files.writeString(marca(), "panel=" + (this.plegado ? "plegado" : "desplegado") + "\n");
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se ha podido anotar cómo queda el panel del mapa", e);
		}
	}

	/** Dónde empieza el panel: al plegarse, sale por la izquierda. */
	private float panelX() {
		float k = this.abre * this.abre * (3 - 2 * this.abre);
		return MARGEN - (1 - k) * (MARGEN + ANCHO);
	}

	/** Desde dónde queda libre el mapa. */
	private float libre() {
		return Math.max(MARGEN, this.panelX() + ANCHO + 12);
	}

	/** Para añadir a un amigo, el panel solo enseña jugadores. */
	private void anadir(boolean si) {
		if (si) {
			this.plegado = false; // Hay que escribir en él. No cambia lo que se recuerda.
		}
		this.anade = si;
		this.quiere = this.baja = 0;
		this.buscador.vaciar();
		this.buscador.pista(si ? PISTA_AMIGO : PISTA);
		this.buscador.activar(si);
	}

	/** Intro en el buscador: va a las coordenadas o centra lo primero que haya encontrado. */
	private void buscar() {
		if (this.anade) {
			this.filas().stream().flatMap(g -> g.filas.stream()).filter(f -> f.que != null).findFirst().ifPresent(f -> {
				this.menuX = MARGEN + ANCHO + 10;
				this.menuY = MARGEN + CABECERA;
				f.que.run();
			});
			return;
		}
		int[] c = Puntos.coordenadas(this.buscador.texto());
		if (c != null) {
			if (Puntos.cabe(c[0], c[2])) {
				this.centrar(c[0], c[2]);
				this.abrirMenu("Coordenadas", Puntos.escribir(c[0], c[1], c[2]), this.deUnSitio("Destino", c[0], c[1], c[2]), MARGEN + ANCHO + 12, MARGEN + CABECERA);
			}
			return;
		}
		this.filas().stream().flatMap(g -> g.filas.stream()).filter(f -> f.centrar != null && !f.clave.equals(NUEVA) && !f.clave.equals(VERLOS)).findFirst().ifPresent(f -> f.centrar.run());
	}

	private boolean enElPanel(float x, float y) {
		float borde = this.panelX() + ANCHO, medio = MARGEN + this.panelAlto / 2;
		return x < borde && x >= borde - ANCHO && y >= MARGEN && y < MARGEN + this.panelAlto
			|| x >= borde && x < borde + PESTANA && Math.abs(y - medio) < PESTANA_ALTO / 2F;
	}

	private boolean pulsar(MouseButtonEvent e) {
		float x = (float) e.x() / this.unidad, y = (float) e.y() / this.unidad;
		boolean izquierdo = e.button() == InputConstants.MOUSE_BUTTON_LEFT;
		if (izquierdo) {
			for (int i = this.zonas.size() - 1; i >= 0; i--) { // Lo último que se ha dibujado está encima.
				Zona q = this.zonas.get(i);
				if (x >= q.x && x < q.x + q.w && y >= q.y && y < q.y + q.h) {
					this.buscador.activar(false);
					if (q.que != null) {
						AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
						q.que.run();
					}
					return false;
				}
			}
		}
		if (!this.menu.isEmpty()) {
			this.menu = List.of();
			if (izquierdo) {
				return false;
			}
		}
		this.escribiendo = izquierdo && this.buscador.pulsar(x, y, false);
		if (this.escribiendo || this.enElPanel(x, y)) {
			return false;
		}
		if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			this.senalar(x, y, true);
			return false;
		}
		this.pulsado = izquierdo ? new double[] {e.x(), e.y()} : null;
		return izquierdo;
	}

	private boolean soltar(MouseButtonEvent e) {
		if (this.escribiendo) {
			this.escribiendo = false;
			return false;
		}
		if (this.pulsado != null && Math.hypot(e.x() - this.pulsado[0], e.y() - this.pulsado[1]) < 3) {
			this.senalar((float) e.x() / this.unidad, (float) e.y() / this.unidad, false);
		}
		this.pulsado = null;
		return true; // Xaero tiene que enterarse de que se ha soltado para dejar de arrastrar.
	}

	/** Abre el menú de lo que haya en ese punto. @param terreno también si no hay nada */
	private void senalar(float x, float y, boolean terreno) {
		for (Marca m : this.marcas) {
			if (Math.abs(x - m.x) < 15 && Math.abs(y - m.y) < 15) {
				this.menuLugar(m.lugar, x, y);
				return;
			}
		}
		Object que = leer(senalado) instanceof HoveredMapElementHolder<?, ?> h ? h.getElement() : null;
		if (que instanceof xaero.map.mods.gui.Waypoint w && w.getOriginal() instanceof Waypoint punto) {
			this.menuPunto(punto, x, y);
		} else if (que instanceof PlayerTrackerMapElement<?> j && persona(j.getPlayerId()) != null) {
			this.menuPersona(persona(j.getPlayerId()), x, y);
		} else if (terreno) {
			int bx = entero(bloqueX), by = this.altura(), bz = entero(bloqueZ);
			this.abrirMenu("Este sitio", Puntos.escribir(bx, by, bz) + " · " + Puntos.distancia(bx, bz), this.deUnSitio("Destino", bx, by, bz), x, y);
		}
	}

	private int altura() {
		int y = entero(bloqueY);
		return y == Puntos.SIN_ALTURA ? y : y + 1;
	}

	// ---- Menús ----

	private void abrirMenu(String titulo, String detalle, List<Opcion> opciones, float x, float y) {
		this.menuTitulo = titulo;
		this.menuDetalle = detalle;
		this.menu = opciones;
		this.contacto = null;
		this.menuX = x;
		this.menuY = y;
	}

	/** «¿Seguro?» en el mismo sitio donde estaba el menú. */
	private Runnable preguntar(String pregunta, String detalle, String si, int tono, Runnable que) {
		return () -> this.abrirMenu(pregunta, detalle, List.of(new Opcion(si, tono, que), new Opcion("No", VentanaPropia.CIELO, () -> {})), this.menuX, this.menuY);
	}

	private List<Opcion> deUnSitio(String nombre, int x, int y, int z) {
		List<Opcion> l = new ArrayList<>();
		this.ir(l, nombre, x, y, z);
		l.add(new Opcion("Guardar este sitio", VentanaPropia.BLANCO, () -> this.guardar(x, y, z)));
		this.enviar(l, "", this.mundo(), x, y, z);
		return l;
	}

	/** Solo lo reciben los amigos que se elijan: no sale en el chat. */
	private void enviar(List<Opcion> l, String nombre, ResourceKey<Level> mundo, int x, int y, int z) {
		if (GentePropia.disponible() && mundo != null) {
			l.add(new Opcion("Enviar a un amigo", VentanaPropia.BLANCO, () -> {
				List<Persona> estan = GentePropia.gente.amigos().stream().filter(p -> p.trato() == Trato.MUTUO && p.enLinea()).sorted(Comparator.comparing(Persona::nombre, String.CASE_INSENSITIVE_ORDER)).toList();
				List<Opcion> a = new ArrayList<>();
				if (estan.size() > 1) {
					a.add(new Opcion("A mis " + estan.size() + " amigos en línea", VentanaPropia.ORO, () -> GentePropia.enviar(null, nombre, mundo, x, y, z)));
				}
				estan.stream().limit(EN_MENU).forEach(p -> a.add(new Opcion(p.nombre(), VentanaPropia.BLANCO, () -> GentePropia.enviar(p.id(), nombre, mundo, x, y, z))));
				if (estan.isEmpty()) {
					a.add(new Opcion("Añadir un amigo", VentanaPropia.ORO, () -> this.anadir(true)));
				}
				this.abrirMenu("Enviar a un amigo", estan.isEmpty() ? "Ahora no hay ningún amigo en línea" : "Solo lo verá quien lo reciba", a, this.menuX, this.menuY);
			}));
		}
	}

	/** «Mi base» es de quien lo envía: a los demás les llega con su nombre. */
	private static String deQuien(Lugar q) {
		String yo = Minecraft.getInstance().getUser().getName();
		return q.figura().equals("tumba") ? "Tumba de " + yo : q.nombre().startsWith("Mi ") ? Character.toUpperCase(q.nombre().charAt(3)) + q.nombre().substring(4) + " de " + yo : q.nombre();
	}

	private void ir(List<Opcion> l, String nombre, int x, int y, int z) {
		if (Puntos.cabe(x, z)) {
			l.add(new Opcion("Guíame hasta allí", VentanaPropia.ORO, () -> Puntos.ir(nombre, x, y, z)));
		}
	}

	private void menuLugar(Lugar q, float x, float y) {
		if (q.figura().equals("cama")) {
			this.menuCasa(q, x, y);
			return;
		}
		SitioPayload enviado = q.figura().equals("descubre") ? GentePropia.enviado(q.mundo(), q.x(), q.z()) : null;
		if (enviado != null) {
			this.menuEnviado(enviado, x, y);
			return;
		}
		List<Opcion> l = new ArrayList<>();
		if (!q.orden().isEmpty()) {
			l.add(new Opcion(q.figura().equals("tumba") ? "Ver la tumba" : "Viajar", VentanaPropia.ORO, () -> this.orden(q.orden())));
		}
		this.ir(l, q.nombre(), q.x(), q.y(), q.z());
		this.enviar(l, deQuien(q), q.mundo(), q.x(), q.y(), q.z());
		this.abrirMenu(q.nombre(), (q.figura().equals("poste") ? "Poste de viaje · " : "") + Puntos.distancia(q.x(), q.z()), l, x, y);
	}

	// ---- Las casas: cada opción manda la orden de «/casa» que le corresponde ----

	private static String clave(Lugar casa) {
		return casa.orden().substring("casa ".length());
	}

	private static List<Lugar> casas() {
		return LugaresPropios.lugares.stream().filter(q -> q.figura().equals("cama")).toList();
	}

	private void menuCasa(Lugar q, float x, float y) {
		String clave = clave(q);
		List<Opcion> l = new ArrayList<>();
		l.add(new Opcion("Viajar", VentanaPropia.ORO, () -> this.orden(q.orden())));
		if (q.mundo() == this.mundo()) {
			this.ir(l, q.nombre(), q.x(), q.y(), q.z());
		}
		this.enviar(l, deQuien(q), q.mundo(), q.x(), q.y(), q.z());
		l.add(new Opcion("Renombrar", VentanaPropia.BLANCO, () -> this.nombrar(clave, n -> this.deCasa("renombrar " + clave + " " + n))));
		l.add(new Opcion("Moverla a donde estoy", VentanaPropia.BLANCO, this.preguntar("¿Mover «" + q.nombre() + "»?", "Volverás aquí y no al lugar de antes", "Sí, mover", VentanaPropia.ORO, () -> {
			Puntos.dejarDeIr(q.x(), q.z());
			this.deCasa("guardar " + clave + " force");
		})));
		l.add(new Opcion("Eliminar", VentanaPropia.CORAL, this.preguntar("¿Eliminar «" + q.nombre() + "»?", "Ya no podrás viajar a ella", "Sí, eliminar", VentanaPropia.CORAL, () -> {
			Puntos.dejarDeIr(q.x(), q.z());
			this.deCasa("borrar " + clave);
		})));
		this.abrirMenu(q.nombre(), donde(q.mundo(), q.x(), q.z()), l, x, y);
	}

	private void nombrar(String cual, Consumer<String> hacer) {
		Minecraft.getInstance().gui.setScreen(CasillaPropia.casa(this.pantalla, casas().stream().map(MapaPropio::clave).toList(), cual, hacer));
	}

	private void deCasa(String que) {
		this.mandar("casa " + que);
	}

	/** Manda un comando sin cerrar el mapa: lo que conteste el servidor sale arriba. */
	private void mandar(String orden) {
		var c = Minecraft.getInstance().getConnection();
		if (c != null) {
			this.espera = Util.getMillis() + 3000;
			c.sendCommand(orden);
		}
	}

	/** Pide un viaje, que la otra persona tiene que aceptar. */
	private void pedirViaje(String orden, String nombre) {
		pedidoA = nombre;
		peticion = Util.getMillis() + DURA;
		this.mandar(orden + " " + nombre);
	}

	/** Lo que contesta Simple Voice Chat, o null si es de otro. Los errores de un comando llegan dentro de un mensaje vacío. */
	private static TranslatableContents deVoz(Component texto) {
		return Stream.concat(Stream.of(texto), texto.getSiblings().stream())
			.map(c -> c.getContents() instanceof TranslatableContents t && t.getKey().startsWith("message.voicechat.") ? t : null).filter(Objects::nonNull).findFirst().orElse(null);
	}

	/** Lo que ha contestado el servidor, sin los iconos ni los botones del chat. */
	private void responder(Component texto) {
		long ahora = Util.getMillis();
		if (ahora >= this.espera && ahora >= peticion) {
			return;
		}
		String limpio = texto.getString().replaceAll("[\\uE000-\\uF8FF]", "").replaceAll("\\[[^\\]]*]", "").replaceAll("\\s+", " ").strip(), t = llano(limpio);
		TranslatableContents voz = ahora < this.espera ? deVoz(texto) : null;
		if (voz != null) {
			String quien = voz.getArgs().length == 0 ? "" : voz.getArgument(0).getString();
			this.avisar(switch (voz.getKey().substring("message.voicechat.".length())) {
				case "invite_successful" -> "Has invitado a " + quien + " a tu grupo de voz";
				case "player_no_voicechat" -> quien + " no tiene el chat de voz";
				default -> limpio;
			});
		} else if (ahora < peticion && PETICION.matcher(t).find()) {
			this.avisar(limpio.replace("La otra persona", pedidoA));
		} else if (ahora < this.espera && RESPUESTA.matcher(t).find()) {
			this.avisar(limpio);
		} else {
			return;
		}
		this.espera = 0;
	}

	/** Cuando alguien acepta la petición, se viaja al momento: el mapa se quita para ver dónde se ha llegado. */
	private void viajado(Minecraft mc) {
		Vec3 donde = mc.player == null ? null : mc.player.position();
		boolean lejos = donde != null && this.estaba != null && this.estaba.distanceToSqr(donde) > SALTO * SALTO;
		this.estaba = donde;
		if (lejos) {
			mc.gui.setScreen(null);
		}
	}

	private void avisar(String texto) {
		this.aviso = texto;
		this.avisoHasta = Util.getMillis() + Math.max(6000, 70 * texto.length()); // Lo largo, con tiempo para leerlo.
	}

	private void menuPunto(Waypoint w, float x, float y) {
		int wx = w.getX(), wy = w.isYIncluded() ? w.getY() : Puntos.SIN_ALTURA, wz = w.getZ();
		SitioPayload enviado = Puntos.esDestino(w) ? GentePropia.enviado(Minecraft.getInstance().level.dimension(), wx, wz) : null;
		if (enviado != null) {
			this.menuEnviado(enviado, x, y);
			return;
		}
		List<Opcion> l = new ArrayList<>();
		if (Puntos.esDestino(w)) {
			l.add(new Opcion("Quitar la guía", VentanaPropia.ORO, Puntos::dejarDeIr));
			l.add(new Opcion("Guardar este sitio", VentanaPropia.BLANCO, () -> this.guardar(wx, wy, wz)));
		} else {
			this.ir(l, w.getLocalizedName(), wx, wy, wz);
			l.add(new Opcion("Editar", VentanaPropia.BLANCO, () -> Minecraft.getInstance().gui.setScreen(SitioPropio.editar(this.pantalla, w))));
			this.enviar(l, w.getLocalizedName(), Minecraft.getInstance().level.dimension(), wx, wy, wz);
			l.add(new Opcion(w.isDisabled() ? "Mostrar en el mapa" : "Ocultar del mapa", VentanaPropia.BLANCO, () -> Puntos.alternar(w)));
			l.add(new Opcion("Eliminar", VentanaPropia.CORAL, this.preguntar("¿Eliminar «" + w.getLocalizedName() + "»?", "No se puede deshacer", "Sí, eliminar", VentanaPropia.CORAL, () -> Puntos.borrar(w))));
		}
		this.abrirMenu(w.getLocalizedName(), Puntos.escribir(wx, wy, wz) + " · " + Puntos.distancia(wx, wz), l, x, y);
	}

	/** El mismo desde la lista y desde el mapa. */
	private void menuEnviado(SitioPayload s, float x, float y) {
		String nombre = GentePropia.nombre(s);
		List<Opcion> l = new ArrayList<>();
		if (s.mundo() == this.mundo()) {
			if (Puntos.guiaA(s.x(), s.z())) {
				l.add(new Opcion("Quitar la guía", VentanaPropia.ORO, Puntos::dejarDeIr));
			} else {
				this.ir(l, nombre, s.x(), s.y(), s.z());
			}
			l.add(new Opcion("Guardar este sitio", VentanaPropia.BLANCO, () -> this.guardar(nombre, s.x(), s.y(), s.z())));
		}
		this.enviar(l, s.nombre(), s.mundo(), s.x(), s.y(), s.z());
		l.add(new Opcion("Quitar del mapa", VentanaPropia.CORAL, () -> {
			GentePropia.quitar(s.mundo(), s.x(), s.z());
			Puntos.dejarDeIr(s.x(), s.z());
		}));
		this.abrirMenu(nombre, "De " + s.de() + " · " + donde(s.mundo(), s.x(), s.z()), l, x, y);
	}

	// ---- Los amigos ----

	private static Persona persona(UUID id) {
		return GentePropia.gente.amigos().stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
	}

	/** Dónde está, o null si no se puede saber. */
	private static Amigo sitio(Persona p) {
		return AmigosEnElMapa.amigos.stream().filter(a -> a.id().equals(p.id())).findFirst().orElse(null);
	}

	private void pedir(Que que, Persona p) {
		GentePropia.pedir(que, p == null ? null : p.id(), this.busca());
	}

	/** Lo que se busca entre los jugadores, o vacío si aún faltan letras. */
	private String busca() {
		String t = this.buscador.texto();
		return Puntos.coordenadas(t) == null && BuscarPayload.bastan(t) ? t : "";
	}

	/** La lista se renueva mientras el mapa está abierto; una búsqueda sale en cuanto se deja de escribir. */
	private void renovar(long ahora) {
		String t = this.busca();
		if (!t.equals(this.escrito)) {
			this.escrito = t;
			this.letra = ahora;
		}
		if (ahora - this.pedida > RENUEVA || !t.equals(this.pedido) && ahora - this.letra > LETRA) {
			this.pedida = ahora;
			this.pedido = t;
			this.pedir(Que.VER, null);
		}
	}

	/** Le envía una solicitud o, si es esa persona quien espera respuesta, la acepta. Se puede cancelar: no hace falta preguntar. */
	private Runnable anadir(Persona p) {
		return () -> {
			this.pedir(Que.ANADIR, p);
			if (this.anade) {
				this.anadir(false);
			}
		};
	}

	/** El permiso para construir no depende de ser amigos. */
	private Opcion permiso(Persona p) {
		boolean tiene = GentePropia.permisos.dados().contains(p.id());
		return new Opcion(tiene ? "Retirarle el permiso para construir" : "Darle permiso para construir", VentanaPropia.BLANCO, tiene
			? this.preguntar("¿Retirar el permiso a " + p.nombre() + "?", "No podrá construir ni abrir cofres en tus parcelas y en tus bases.", "Sí, retirarlo", VentanaPropia.CORAL, () -> this.pedir(Que.PERMITIR, p))
			: this.preguntar("¿Dar permiso a " + p.nombre() + "?", "Podrá construir y abrir cofres en tus parcelas y en tus bases.", "Sí, dar permiso", VentanaPropia.ORO, () -> this.pedir(Que.PERMITIR, p)));
	}

	private void menuPersona(Persona p, float x, float y) {
		String n = p.nombre();
		Amigo a = sitio(p);
		boolean nuevo = p.trato() == Trato.TE_ANADIO;
		List<Opcion> botones = new ArrayList<>(), l = new ArrayList<>();
		List<Accion> hace = new ArrayList<>();
		if (nuevo) {
			botones.add(new Opcion("Aceptar la solicitud", VentanaPropia.ORO, this.anadir(p)));
		} else if (p.enLinea()) {
			botones.add(new Opcion("Ir a su lado", VentanaPropia.ORO, () -> this.pedirViaje("ir", n)));
			botones.add(new Opcion("Que venga aquí", VentanaPropia.BLANCO, () -> this.pedirViaje("traer", n)));
		}
		if (a != null && a.mundo() == this.mundo() && Puntos.cabe(a.x(), a.z())) {
			hace.add(new Accion("descubre", "Guíame hasta allí", () -> AmigosEnElMapa.guiar(a, n)));
		}
		if (p.parcela() != null && this.mundo() == Level.OVERWORLD) {
			hace.add(new Accion("parcela", "Guíame a su parcela", () -> Puntos.ir("Parcela de " + n, p.parcela().getX(), p.parcela().getY(), p.parcela().getZ())));
		}
		hace.add(p.enLinea() ? new Accion("mapa_mensaje", "Escribir un mensaje", () -> escribir("/mensaje " + n + " ")) : new Accion("mapa_correo", "Enviar un correo", () -> escribir("/correo enviar " + n + " ")));
		if (!nuevo) {
			hace.add(new Accion("monedas", "Enviar monedas", () -> Minecraft.getInstance().gui.setScreen(CasillaPropia.monedas(this.pantalla, n, cuantas -> this.mandar("pagar " + n + " " + cuantas)))));
			if (p.enLinea() && p.trato() == Trato.MUTUO && GentePropia.permisos != null) {
				hace.add(new Accion("juegos", "Invitar a jugar", () -> this.orden("juegos invitar " + n)));
			}
			boolean llama = p.trato() == Trato.MUTUO && GentePropia.permisos != null;
			if (p.enLinea() && !p.bedrock() && conVoz(p.id(), llama)) { // En Bedrock no hay chat de voz.
				hace.add(llama ? new Accion("mapa_voz", "Llamar por voz", () -> this.mandar("amigos llamar " + n)) : new Accion("mapa_voz", "Invitar a mi grupo de voz", () -> this.mandar("voicechat invite " + n)));
			}
		}
		if (p.trato() == Trato.MUTUO) {
			l.add(new Opcion(p.escondido() ? "Mostrarle dónde estoy" : "Ocultarle dónde estoy", VentanaPropia.BLANCO, () -> this.pedir(Que.ESCONDERME, p)));
		}
		if (GentePropia.permisos != null && !nuevo) {
			l.add(this.permiso(p));
		}
		l.add(switch (p.trato()) {
			case TE_ANADIO -> new Opcion("Rechazar", VentanaPropia.CORAL, () -> this.pedir(Que.DESCARTAR, p));
			case ESPERA -> new Opcion("Cancelar la solicitud", VentanaPropia.CORAL, () -> this.pedir(Que.QUITAR, p));
			default -> new Opcion("Quitar de mis amigos", VentanaPropia.CORAL, this.preguntar("¿Quitar a " + n + "?", "Dejaréis de ser amigos y de veros en el mapa."
				+ (GentePropia.permisos != null && GentePropia.permisos.dados().contains(p.id()) ? " Seguirá teniendo permiso para construir." : ""), "Sí, quitar", VentanaPropia.CORAL, () -> this.pedir(Que.QUITAR, p)));
		});
		this.abrirMenu(n, estado(p, a), l, x, y);
		this.contacto = new Contacto(p, nuevo || botones.isEmpty() ? null : "Pedir un teletransporte", botones, hace);
	}

	private static void escribir(String orden) {
		Minecraft.getInstance().gui.setScreen(new ChatScreen(orden, false));
	}

	/**
	 * Si se puede hablar con esa persona por Simple Voice Chat y aún no se comparte grupo. Se le pregunta sin depender de él para compilar.
	 *
	 * @param llama si basta con que los dos tengan voz; si no, hay que estar en un grupo al que invitarla
	 */
	private static boolean conVoz(UUID quien, boolean llama) {
		try {
			Object estados = Class.forName("de.maxhenkel.voicechat.voice.client.ClientManager").getMethod("getPlayerStateManager").invoke(null);
			Object mio = estados == null ? null : estados.getClass().getMethod("getGroupID").invoke(estados);
			if (mio == null) {
				return llama && estados != null && !(boolean) estados.getClass().getMethod("isDisconnected").invoke(estados) && !(boolean) estados.getClass().getMethod("isPlayerDisconnected", UUID.class).invoke(estados, quien);
			}
			return !mio.equals(estados.getClass().getMethod("getGroup", UUID.class).invoke(estados, quien));
		} catch (ReflectiveOperationException | LinkageError e) {
			return false; // Sin el chat de voz, o con otra versión.
		}
	}

	private static String estado(Persona p, Amigo a) {
		String aqui = p.enLinea() ? "En línea" : "Sin conexión";
		return switch (p.trato()) {
			case TE_ANADIO -> "Espera tu respuesta";
			case ESPERA -> "Solicitud enviada";
			case MUTUO -> p.escondido() ? aqui + " · No ve dónde estás" : a != null ? donde(a.mundo(), a.x(), a.z()) : aqui;
			default -> aqui + (p.bedrock() ? " · Bedrock" : "");
		};
	}

	private Fila deAmigo(Persona p) {
		Amigo a = sitio(p);
		boolean nuevo = p.trato() == Trato.TE_ANADIO;
		return new Fila("a" + p.id(), p.nombre(), estado(p, a), llano(p.nombre()), (q, x, y) -> retrato(q, p, x, y),
			a != null && a.mundo() == this.mundo() ? () -> this.centrar(a.x(), a.z()) : null, nuevo ? "Aceptar" : "Opciones", nuevo, nuevo ? this.anadir(p) : null, () -> this.menuPersona(p, 0, 0));
	}

	/** Alguien que aún no está en su lista. */
	private Fila deJugador(Persona p) {
		return new Fila("j" + p.id(), p.nombre(), estado(p, null), "", (q, x, y) -> retrato(q, p, x, y), null, "Añadir", true, this.anadir(p), null);
	}

	/** Su cara, apagada si no está en línea. */
	private static void retrato(Pintor q, Persona p, float x, float y) {
		q.cara(VentanaPropia.piel(p.nombre()), true, x - 14, y - 14, 28, 6, VentanaPropia.CARTA);
		if (p.enLinea()) {
			q.caja(x + 7, y + 7, 11, 11, 5.5F, VentanaPropia.CARTA);
			q.caja(x + 9, y + 9, 7, 7, 3.5F, VentanaPropia.VERDE);
		} else {
			q.caja(x - 14, y - 14, 28, 28, 6, 0x90101A35);
		}
	}

	/** Primero quien espera respuesta; después, los amigos, empezando por quien está más cerca; y al final, quien aún no ha contestado. */
	private List<Fila> amigos() {
		return GentePropia.gente.amigos().stream().sorted(Comparator.comparingInt((Persona p) -> p.trato() == Trato.TE_ANADIO ? 0 : p.trato() == Trato.ESPERA ? 4 : sitio(p) != null ? 1 : p.enLinea() ? 2 : 3)
			.thenComparingDouble(p -> {
				Amigo a = sitio(p);
				return a == null ? 0 : a.mundo() == this.mundo() ? Puntos.lejos(a.x(), a.z()) : Double.MAX_VALUE;
			}).thenComparing(Persona::nombre, String.CASE_INSENSITIVE_ORDER)).map(this::deAmigo).toList();
	}

	private Grupo grupoAmigos(List<Fila> todos) {
		List<Fila> l = new ArrayList<>(todos);
		int fuera = (int) GentePropia.gente.amigos().stream().filter(p -> !p.enLinea() && p.trato() == Trato.MUTUO).count();
		int esperan = (int) GentePropia.gente.amigos().stream().filter(p -> p.trato() == Trato.ESPERA).count(), fin = l.size() - esperan;
		plegar(l, fin, esperan, this.enviadas, "enviadas", " solicitudes enviadas", "Sin respuesta", () -> this.enviadas = !this.enviadas); // De atrás adelante: así no se mueve lo que falta.
		plegar(l, fin - fuera, fuera, this.ausentes, "ausentes", " sin conexión", "Tus otros amigos", () -> this.ausentes = !this.ausentes);
		l.add(new Fila("anadir", "Añadir un amigo", "Busca su nombre", "", (p, x, y) -> p.figura("amigos", x - 16, y - 16, 32), null, "Buscar", todos.isEmpty(), () -> this.anadir(true), null));
		boolean oculto = GentePropia.gente.oculto(), alguno = GentePropia.gente.amigos().stream().anyMatch(p -> p.trato() == Trato.MUTUO);
		if (alguno) {
			l.add(0, new Fila(VERLOS, "Verlos en el minimapa", oculto ? "Si nadie te ve, tú tampoco los ves" : AmigosEnElMapa.seVen() ? "Entre 100 y 1000 bloques de ti" : "Ahora solo salen en este mapa", "", (p, x, y) -> p.figura("descubre", x - 16, y - 16, 32), AmigosEnElMapa::alternar, null, false, null, null));
		}
		return new Grupo("Amigos", l, null, !alguno ? null : new Lado(oculto ? "ocultar" : "ver", oculto ? "No me ven" : "Me ven", oculto, () -> this.pedir(Que.OCULTARME, null)));
	}

	/** Si son muchas, esas filas se juntan en una que las despliega. */
	private static void plegar(List<Fila> l, int desde, int cuantas, boolean abiertas, String id, String nombre, String detalle, Runnable cambia) {
		if (cuantas <= AUSENTES) {
			return;
		}
		if (!abiertas) {
			l.subList(desde, desde + cuantas).clear();
		}
		l.add(desde + (abiertas ? cuantas : 0), new Fila(id, cuantas + nombre, detalle, "", (p, x, y) -> p.figura("amigos", x - 16, y - 16, 32), null, abiertas ? "Ocultar" : "Ver", false, cambia, null));
	}

	/** Los jugadores que ha encontrado el servidor para lo que se ve escrito, sin los que ya están en la lista. */
	private List<Fila> hallados() {
		if (!GentePropia.gente.busca().equals(this.busca())) {
			return List.of();
		}
		return GentePropia.gente.hallados().stream().filter(p -> persona(p.id()) == null || this.anade).map(p -> {
			Persona suya = persona(p.id());
			return suya == null ? this.deJugador(p) : this.deAmigo(suya);
		}).toList();
	}

	private List<Grupo> paraAnadir() {
		String t = this.buscador.texto();
		if (t.isEmpty()) {
			var c = Minecraft.getInstance().getConnection();
			UUID yo = Minecraft.getInstance().player.getUUID();
			List<Fila> l = new ArrayList<>(GentePropia.gente.amigos().stream().filter(p -> p.trato() == Trato.TE_ANADIO).map(this::deAmigo).toList());
			c.getListedOnlinePlayers().stream().filter(i -> !i.getProfile().id().equals(yo) && persona(i.getProfile().id()) == null)
				.sorted(Comparator.comparing(i -> i.getProfile().name(), String.CASE_INSENSITIVE_ORDER))
				.forEach(i -> l.add(this.deJugador(new Persona(i.getProfile().id(), i.getProfile().name(), Trato.NADA, true, i.getProfile().id().getMostSignificantBits() == 0, false, null))));
			return List.of(new Grupo("Jugadores en línea", l, "Escribe tres letras del nombre para buscarlo."));
		}
		boolean espera = !GentePropia.gente.busca().equals(this.busca());
		return List.of(new Grupo("Jugadores", BuscarPayload.bastan(t) ? this.hallados() : List.of(), !BuscarPayload.bastan(t) ? "Escribe al menos tres letras." : espera ? "Buscando…" : "No hay ningún jugador con ese nombre."));
	}

	private void guardar(int x, int y, int z) {
		this.guardar("", x, y, z);
	}

	private void guardar(String nombre, int x, int y, int z) {
		SitioPropio s = SitioPropio.nuevo(this.pantalla, nombre, x, y, z);
		if (s != null) {
			Minecraft.getInstance().gui.setScreen(s);
		}
	}

	/** Cierra el mapa y ejecuta el comando: el viaje sigue las reglas del servidor. */
	private void orden(String orden) {
		Pantallas.orden(Pantallas.Cual.MAPA, orden);
		Minecraft.getInstance().gui.setScreen(null);
	}

	private void centrar(int x, int z) {
		poner(destino, new int[] {x, z});
		if ((double) leer(zoom) < 1) {
			poner(zoom, 1.0);
		}
	}

	private void ampliar(double cuanto) {
		try {
			acercar.invoke(this.pantalla, cuanto, 2);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	// ---- Las filas del panel ----

	/** Un botón pequeño a la derecha del título. */
	private record Lado(String icono, String texto, boolean apagado, Runnable que) {
	}

	private record Grupo(String titulo, List<Fila> filas, String vacio, Lado lado) {
		Grupo(String titulo, List<Fila> filas, String vacio) {
			this(titulo, filas, vacio, null);
		}
	}

	private static String donde(ResourceKey<Level> mundo, int x, int z) {
		var nivel = Minecraft.getInstance().level;
		if (nivel != null && nivel.dimension() == mundo) {
			return Puntos.distancia(x, z);
		}
		return mundo == Level.NETHER ? "En el Nether" : mundo == Level.END ? "En el End" : mundo == Level.OVERWORLD ? "En el mundo superior" : "En otro mundo";
	}

	private List<Grupo> filas() {
		if (this.anade) {
			return this.paraAnadir();
		}
		String busca = llano(this.buscador.texto());
		List<Fila> viajes = new ArrayList<>(), postes = new ArrayList<>(), casas = new ArrayList<>(), sitios = new ArrayList<>(), enviados = new ArrayList<>();
		for (Lugar q : LugaresPropios.lugares) {
			Fila f = new Fila("l" + q.figura() + q.nombre(), q.nombre(), donde(q.mundo(), q.x(), q.z()), llano(q.nombre()), (p, x, y) -> p.figura(q.figura(), x - 16, y - 16, 32),
				q.mundo() == this.mundo() ? () -> this.centrar(q.x(), q.z()) : null, q.orden().isEmpty() ? null : "Viajar", true, () -> this.orden(q.orden()),
				q.figura().equals("cama") ? () -> this.menuCasa(q, 0, 0) : null);
			(q.figura().equals("poste") ? postes : q.figura().equals("cama") ? casas : viajes).add(f);
		}
		int cuantas = casas.size(), caben = LugaresPropios.casas;
		if (busca.isEmpty() && (caben == 0 || cuantas < caben)) {
			Runnable nueva = () -> this.nombrar(null, n -> this.deCasa("guardar " + n));
			casas.add(new Fila(NUEVA, "Establecer mi ubicación como casa", "", "", (p, x, y) -> p.figura("cama", x - 16, y - 16, 32), nueva, "+", false, nueva, null));
		}
		List<TumbasPayload.Tumba> tumbas = TumbasPropias.sitios;
		if (!tumbas.isEmpty()) {
			var t = tumbas.getFirst().sitio();
			viajes.add(new Fila("tumba", "Mi tumba", donde(t.dimension(), t.pos().getX(), t.pos().getZ()), "mi tumba", (p, x, y) -> p.figura("tumba", x - 16, y - 16, 32),
				t.dimension() == this.mundo() ? () -> this.centrar(t.pos().getX(), t.pos().getZ()) : null, "Ver", true, () -> this.orden("tumba"), null));
		}
		List<Waypoint> puntos = Puntos.todos();
		puntos.sort(Comparator.comparing((Waypoint w) -> !Puntos.esDestino(w)).thenComparingDouble(w -> Puntos.lejos(w.getX(), w.getZ())));
		for (Waypoint w : puntos) {
			String n = w.getLocalizedName();
			boolean guia = Puntos.esDestino(w);
			if (guia && GentePropia.enviado(Minecraft.getInstance().level.dimension(), w.getX(), w.getZ()) != null) {
				continue; // Ya está en «Te han enviado».
			}
			sitios.add(new Fila("p" + System.identityHashCode(w), n, (guia ? "Guía · " : w.isDisabled() ? "Oculto · " : "") + Puntos.distancia(w.getX(), w.getZ()), llano(n), (p, x, y) -> ficha(p, w, x, y),
				() -> this.centrar(w.getX(), w.getZ()), "Opciones", false, null, () -> this.menuPunto(w, 0, 0)));
		}
		for (SitioPayload e : GentePropia.sitios) {
			boolean aqui = e.mundo() == this.mundo(), guia = aqui && Puntos.guiaA(e.x(), e.z()), guiable = aqui && !guia;
			String n = GentePropia.nombre(e), detalle = e.nombre().isEmpty() || n.contains(e.de()) ? donde(e.mundo(), e.x(), e.z()) : "De " + e.de();
			enviados.add(new Fila("e" + System.identityHashCode(e), e.nombre().isEmpty() ? e.de() : n, guia ? "Guía · " + Puntos.distancia(e.x(), e.z()) : detalle, llano(n + " " + e.de()), (p, x, y) -> p.figura("descubre", x - 16, y - 16, 32),
				aqui ? () -> this.centrar(e.x(), e.z()) : null, guiable ? "Guíame" : "Opciones", guiable, guiable ? () -> Puntos.ir(n, e.x(), e.y(), e.z()) : null, () -> this.menuEnviado(e, 0, 0)));
		}
		List<Fila> amigos = this.amigos();
		List<Grupo> l = new ArrayList<>();
		if (busca.isEmpty()) {
			if (!enviados.isEmpty()) {
				l.add(new Grupo("Te han enviado", enviados, null));
			}
			l.add(new Grupo("Viajar", viajes, null));
			l.add(new Grupo("Mis casas (" + cuantas + (caben == 0 ? ")" : "/" + caben + ")"), casas, null));
			if (GentePropia.disponible()) {
				l.add(this.grupoAmigos(amigos));
			}
			l.add(new Grupo("Mis sitios", sitios, "Haz clic derecho en el mapa para guardar un sitio."));
			return l;
		}
		int[] c = Puntos.coordenadas(this.buscador.texto());
		if (c != null) {
			boolean cabe = Puntos.cabe(c[0], c[2]);
			l.add(new Grupo("Coordenadas", !cabe ? List.of() : List.of(new Fila("coordenadas", Puntos.escribir(c[0], c[1], c[2]), Puntos.distancia(c[0], c[2]), "", (p, x, y) -> p.figura("descubre", x - 16, y - 16, 32),
				() -> this.centrar(c[0], c[2]), "Guíame", true, () -> Puntos.ir("Destino", c[0], c[1], c[2]), null)), "Esas coordenadas quedan fuera del mundo."));
			return l;
		}
		grupo(l, "Viajar", viajes, busca);
		grupo(l, "Mis casas", casas, busca);
		grupo(l, "Postes de viaje", postes, busca);
		grupo(l, "Amigos", amigos, busca);
		grupo(l, "Mis sitios", sitios, busca);
		grupo(l, "Te han enviado", enviados, busca);
		List<Fila> hallados = this.hallados();
		if (!hallados.isEmpty()) {
			l.add(new Grupo("Jugadores", hallados, null));
		}
		if (l.isEmpty()) {
			l.add(new Grupo("Sin resultados", List.of(), BuscarPayload.bastan(this.buscador.texto()) ? "Escribe un nombre o unas coordenadas, como 120 -300." : "Para buscar a un jugador, escribe tres letras."));
		}
		return l;
	}

	private static void grupo(List<Grupo> l, String titulo, List<Fila> filas, String busca) {
		List<Fila> son = filas.stream().filter(f -> f.busca.contains(busca)).toList();
		if (!son.isEmpty()) {
			l.add(new Grupo(titulo, son, null));
		}
	}

	private static String llano(String t) {
		return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
	}

	/** Un sitio guardado: su color y su letra. */
	private static void ficha(Pintor p, Waypoint w, float x, float y) {
		int c = w.getWaypointColor().getHex();
		p.caja(x - 13, y - 13, 26, 26, 7, w.isDisabled() ? ARGB.srgbLerp(.65F, c, VentanaPropia.CARTA) : c);
		String s = p.recortar("gruesa_13", w.getInitials(), 24);
		boolean clara = ARGB.red(c) * 3 + ARGB.green(c) * 6 + ARGB.blue(c) > 1500;
		p.texto("gruesa_13", s, x - p.mide("gruesa_13", s) / 2F, y + 4.5F, clara ? 0xFF1A2440 : 0xFFFFFFFF);
	}

	// ---- Dibujo ----

	private boolean zona(float x, float y, float w, float h, Runnable que, String nota) {
		this.zonas.add(new Zona(x, y, w, h, que, nota));
		boolean encima = this.ratonX >= x && this.ratonX < x + w && this.ratonY >= y && this.ratonY < y + h;
		if (encima && que != null) {
			this.mano = true;
		}
		if (encima && nota != null) {
			this.nota = nota;
			this.notaY = y + h / 2;
		}
		return encima;
	}

	private float suave(String clave, boolean encima) {
		float v = this.sobre.getOrDefault(clave, 0F);
		v += ((encima ? 1 : 0) - v) * this.paso;
		this.sobre.put(clave, v);
		return v;
	}

	private ResourceKey<Level> mundo() {
		var m = this.pantalla.getMapProcessor().getMapWorld();
		return m == null || m.getCurrentDimension() == null ? null : m.getCurrentDimension().getDimId();
	}

	private void pintar(GuiGraphicsExtractor g, int raton, int altura) {
		long ahora = Util.getMillis();
		this.paso = Math.min(1, (ahora - this.antes) / 90F);
		this.antes = ahora;
		this.baja += (this.quiere - this.baja) * Math.min(1, this.paso * 1.4F);
		this.zonas.clear();
		this.mano = false;
		this.nota = null;
		this.notaIzquierda = false;
		this.abre = Math.clamp(this.abre + (this.plegado ? -1 : 1) * this.paso * 90 / PLIEGA, 0, 1);
		this.renovar(ahora);
		g.nextStratum();
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		this.ratonX = raton / this.unidad;
		this.ratonY = altura / this.unidad;
		VentanaPropia.tintar(Tinte.AZUL);
		this.lugares(p);
		this.pie(p);
		this.panelAlto = p.alto - 2 * MARGEN;
		this.pestana(p);
		if (this.abre > 0) {
			this.panel(p);
		}
		this.controles(p);
		float bajan = this.tarjetas(p);
		this.aviso(p, ahora, bajan > MARGEN);
		if (this.nota != null && this.menu.isEmpty()) {
			float w = p.mide("gruesa_13", this.nota) + 20, x = this.notaIzquierda ? this.panelX() + ANCHO + PESTANA + 8 : p.ancho - MARGEN - 38 - 10 - w;
			Etiqueta.caja(p, x, this.notaY - 14, w, 28);
			p.texto("gruesa_13", this.nota, x + 10, this.notaY + 4.5F, VentanaPropia.BLANCO);
		}
		if (!this.menu.isEmpty()) {
			g.nextStratum();
			this.menu(p);
		}
		p.fin();
		if (this.mano) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	/** Lo nuestro sobre el terreno. De lejos sale primero lo importante; lo que se montaría encima, al acercarse. */
	private void lugares(Pintor p) {
		ResourceKey<Level> mundo = this.mundo();
		float porBloque = (float) ((double) leer(escala) / Minecraft.getInstance().getWindow().getGuiScale()) / this.unidad;
		double cx = (double) leer(camaraX), cz = (double) leer(camaraZ);
		List<Lugar> todos = new ArrayList<>(LugaresPropios.lugares);
		List<TumbasPayload.Tumba> tumbas = TumbasPropias.sitios;
		for (int i = 0; i < tumbas.size(); i++) {
			var t = tumbas.get(i).sitio();
			todos.add(0, new Lugar("tumba", i == 0 ? "Mi tumba" : "Otra tumba", t.dimension(), t.pos().getX(), t.pos().getY(), t.pos().getZ(), i == 0 ? "tumba" : ""));
		}
		GentePropia.sitios.forEach(s -> todos.add(new Lugar("descubre", GentePropia.nombre(s), s.mundo(), s.x(), s.y(), s.z(), "")));
		List<Marca> ahora = new ArrayList<>();
		for (Lugar q : todos) {
			float x = p.ancho / 2F + (float) (q.x() + .5 - cx) * porBloque, y = p.alto / 2F + (float) (q.z() + .5 - cz) * porBloque;
			if (q.mundo() == mundo && x > -40 && x < p.ancho + 40 && y > -40 && y < p.alto + 40 && ahora.stream().noneMatch(m -> Math.abs(m.x - x) < 34 && Math.abs(m.y - y) < 34)) {
				ahora.add(new Marca(q, x, y));
			}
		}
		this.marcas = ahora;
		boolean libre = this.menu.isEmpty() && !this.enElPanel(this.ratonX, this.ratonY);
		for (Marca m : ahora) {
			boolean encima = libre && Math.abs(this.ratonX - m.x) < 15 && Math.abs(this.ratonY - m.y) < 15;
			int lado = encima ? 34 : 30;
			p.imagenDe("escena/brillo", m.x - 24, m.y - 20, 48, 44, 0xB0000000);
			p.figura(m.lugar.figura(), m.x - lado / 2F, m.y - lado / 2F, lado);
			String t = m.lugar.nombre();
			float w = p.mide("gruesa_10", t);
			if (encima || !m.lugar.figura().equals("poste") || porBloque > .45F) {
				p.caja(m.x - w / 2 - 6, m.y + 17, w + 12, 15, 7, encima ? 0xF0101A35 : 0xB8101A35);
				p.texto("gruesa_10", t, m.x - w / 2, m.y + 28, encima ? VentanaPropia.ORO : VentanaPropia.BLANCO);
			}
			this.mano |= encima;
		}
		var yo = Minecraft.getInstance().player;
		if (yo != null && yo.level().dimension() == mundo) {
			float x = p.ancho / 2F + (float) (yo.getX() - cx) * porBloque, y = p.alto / 2F + (float) (yo.getZ() - cz) * porBloque;
			p.caja(x - 13, y - 13, 26, 26, 13, 0xFFFFFFFF);
			p.caja(x - 11.5F, y - 11.5F, 23, 23, 11.5F, 0xFFD8342B);
			p.flecha(x, y - 1, 15, yo.getYRot() + 180, 0xFFFFFFFF);
		}
	}

	/** Abajo, qué coordenadas hay bajo el ratón y para qué sirve el clic derecho. */
	private void pie(Pintor p) {
		String donde = Puntos.escribir(entero(bloqueX), entero(bloqueY), entero(bloqueZ)), clic = "Clic derecho: guardar el sitio, ir hasta él o enviarlo a un amigo";
		float a = p.mide("gruesa_13", donde), b = p.mide("fina_12", clic), izq = this.libre(), hueco = p.ancho - izq - MARGEN;
		boolean cabe = a + b + 44 < hueco;
		float w = a + (cabe ? b + 20 : 0) + 24, x = izq + (hueco - w) / 2, y = p.alto - MARGEN - 26;
		p.caja(x, y, w, 26, 9, 0xD0101A35);
		p.borde(x, y, w, 26, 9, 1, ARGB.color(120, VentanaPropia.LINEA));
		p.texto("gruesa_13", donde, x + 12, y + 17.5F, VentanaPropia.BLANCO);
		if (cabe) {
			p.caja(x + a + 21, y + 7, 1, 12, 0, VentanaPropia.LINEA);
			p.texto("fina_12", clic, x + a + 32, y + 17, VentanaPropia.SUAVE);
		}
	}

	/** Lo que se puede aceptar o rechazar, junto a los controles: con el mapa abierto no se vería. También se contesta con el ratón. @return hasta dónde bajan */
	private float tarjetas(Pintor p) {
		float x = MARGEN + 38 + 10 - Tarjetas.MARGEN, bajan = Tarjetas.pintar(p, Minecraft.getInstance().getDeltaTracker().getRealtimeDeltaTicks(), x, MARGEN);
		if (bajan > MARGEN) {
			this.zona(p.ancho - x - Tarjetas.MARGEN - Tarjetas.ANCHO, MARGEN, Tarjetas.ANCHO, bajan - MARGEN, null, null);
			Tarjetas.pulsables().forEach(q -> this.zona(q.x(), q.y(), q.w(), q.h(), q::pulsar, null));
		}
		return bajan;
	}

	/** Arriba, lo que ha contestado el servidor. @param junto si a su derecha hay tarjetas */
	private void aviso(Pintor p, long ahora, boolean junto) {
		if (ahora > this.avisoHasta) {
			return;
		}
		float izq = this.libre(), hueco = p.ancho - izq - MARGEN - 38 - 12 - (junto ? Tarjetas.ANCHO + 10 : 0);
		List<String> t = Tarjetas.partir(p, "gruesa_13", this.aviso, Math.min(hueco - 28, 420), 3);
		float w = t.stream().mapToInt(q -> p.mide("gruesa_13", q)).max().orElse(0) + 28, y = MARGEN + 20.5F;
		Etiqueta.caja(p, izq + (hueco - w) / 2, MARGEN, w, 32 + 17 * (t.size() - 1));
		for (String q : t) {
			p.texto("gruesa_13", q, izq + (hueco - p.mide("gruesa_13", q)) / 2, y, VentanaPropia.BLANCO);
			y += 17;
		}
	}

	/** Asoma por el borde del panel, a media altura, para plegarlo; plegado, queda en el borde de la pantalla para volver a abrirlo. */
	private void pestana(Pintor p) {
		float x = this.panelX() + ANCHO, y = MARGEN + (this.panelAlto - PESTANA_ALTO) / 2;
		boolean encima = this.zona(x, y, PESTANA, PESTANA_ALTO, this::plegar, this.plegado ? "Mostrar el panel" : "Ocultar el panel");
		this.notaIzquierda = encima;
		float k = this.suave("pestana", encima);
		p.caja(x - 12, y + 3, PESTANA + 13, PESTANA_ALTO + 1, 9, 0x55000000);
		VentanaPropia.macizo(p, x - 12, y, PESTANA + 12, PESTANA_ALTO, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, k, 0);
		p.girar(x + PESTANA / 2F + .5F, y + PESTANA_ALTO / 2F - 1.5F, 1 + .15F * k, (float) Math.PI * (1 - this.abre));
		for (int lado = -1; lado <= 1; lado += 2) {
			p.girar(-2.5F, 0, 1, lado * (float) Math.PI / 4);
			p.caja(-1.25F, -1.25F, 9, 2.5F, 1.25F, 0xFFFFFFFF);
			p.soltar();
		}
		p.soltar();
	}

	private void panel(Pintor p) {
		float x = this.panelX(), y = MARGEN, h = this.panelAlto;
		this.zona(x, y, ANCHO, h, null, null);
		VentanaPropia.marco(p, x, y, ANCHO, h);
		VentanaPropia.cabecera(p, x, y, ANCHO, CABECERA, "amanecer_c", ANCHO, CABECERA);
		VentanaPropia.bajoCabecera(p, x, y + CABECERA, ANCHO);
		boolean vuelve = this.pantalla.parent != null;
		float dentro = x + (vuelve ? 44 : 12), aspa = x + (vuelve ? 10 : ANCHO - 38);
		p.figura(this.anade ? "amigos" : "descubre", dentro, y + 3, 42);
		p.texto("gruesa_18", this.anade ? "Añadir un amigo" : "Mapa", dentro + 52, y + CABECERA / 2F + 6, 0xFFFFFFFF);
		salir(p, vuelve ? "flecha" : "cerrar", aspa, y + 10, this.zona(aspa, y + 10, 28, 28, this.pantalla::goBack, null));
		float cx = x + 14, cy = y + CABECERA + 14, cw = ANCHO - 28;
		this.zonas.removeIf(q -> q.que == null); // El fondo del panel no debe tapar la casilla de escribir.
		int[] c = Puntos.coordenadas(this.buscador.texto());
		this.buscador.pintar(p, cx, cy, cw, c != null && !Puntos.cabe(c[0], c[2]));
		if (!this.buscador.texto().isEmpty()) {
			p.icono("cerrar", cx + cw - 16, cy + Campo.ALTO / 2F, 12, VentanaPropia.SUAVE);
			this.zona(cx + cw - 30, cy, 30, Campo.ALTO, this.buscador::vaciar, null);
		}
		cy += Campo.ALTO + 10;
		float pie = 34 + 14, alto = y + h - pie - 10 - cy;
		this.lista(p, cx, cy, cw, alto);
		float by = y + h - pie;
		boolean encima = this.zona(cx, by, cw, 34, this.anade ? () -> this.anadir(false) : () -> {
			var j = Minecraft.getInstance().player;
			this.guardar(j.getBlockX(), j.getBlockY(), j.getBlockZ());
		}, null);
		VentanaPropia.macizo(p, cx, by, cw, 34, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, this.suave("aqui", encima), 0);
		String t = this.anade ? "Volver al mapa" : "Marcar ubicación actual";
		p.texto("gruesa_13", t, cx + (cw - p.mide("gruesa_13", t)) / 2F, by + 20, 0xFFFFFFFF);
	}

	private void lista(Pintor p, float x, float y, float w, float h) {
		List<Grupo> grupos = this.filas().stream().filter(q -> !q.filas.isEmpty() || q.vacio != null).toList(); // Recién llegado, aún no se sabe adónde se puede viajar.
		float todo = -6;
		for (Grupo q : grupos) {
			todo += TITULO + (q.filas.isEmpty() ? 26 : q.filas.size() * (FILA + 5)) + 6;
		}
		this.tope = Math.max(0, todo - h);
		this.quiere = Math.clamp(this.quiere, 0, this.tope);
		this.baja = Math.clamp(this.baja, 0, this.tope);
		boolean barra = this.tope > .5F;
		p.recortar(x - 4, y, w + 8, h);
		float cy = y - this.baja;
		for (Grupo q : grupos) {
			VentanaPropia.seccion(p, q.titulo, x, cy + 18, q.lado == null ? w : w - this.lado(p, q.lado, x + w, cy + 3, y, y + h) - 8);
			cy += TITULO;
			if (q.filas.isEmpty()) {
				p.texto("fina_10", p.recortar("fina_10", q.vacio, w), x + 2, cy + 10, VentanaPropia.SUAVE);
				cy += 26;
			}
			for (Fila f : q.filas) {
				if (cy + FILA > y && cy < y + h) {
					this.fila(p, f, x, cy, w, y, y + h);
				}
				cy += FILA + 5;
			}
			cy += 6;
		}
		p.sinRecortar();
		if (barra) {
			float largo = Math.max(28, h * h / todo);
			p.caja(x + w + 5, y, 4, h, 2, 0x40000000);
			p.caja(x + w + 5, y + (h - largo) * this.baja / this.tope, 4, largo, 2, VentanaPropia.BARRA, VentanaPropia.BARRA2, false);
		}
	}

	/** @param derecha dónde termina. @return lo que ocupa */
	private float lado(Pintor p, Lado l, float derecha, float y, float techo, float suelo) {
		float w = p.mide("gruesa_10", l.texto) + 34, x = derecha - w, arriba = Math.max(y, techo), alto = Math.min(y + 22, suelo) - arriba;
		float k = this.suave("lado" + l.icono, alto > 0 && this.zona(x, arriba, w, alto, l.que, null));
		p.caja(x, y, w, 21, 10.5F, ARGB.srgbLerp(k, VentanaPropia.CARTA, VentanaPropia.CARTA2));
		p.borde(x, y, w, 21, 10.5F, 1, ARGB.srgbLerp(k, VentanaPropia.LINEA, VentanaPropia.FILO));
		int tono = l.apagado ? VentanaPropia.APAGADO : VentanaPropia.CIELO;
		p.icono(l.icono, x + 15, y + 10.5F, 14, tono);
		p.texto("gruesa_10", l.texto, x + 25, y + 14, tono);
		return w;
	}

	private void fila(Pintor p, Fila f, float x, float y, float w, float techo, float suelo) {
		float arriba = Math.max(y, techo), alto = Math.min(y + FILA, suelo) - arriba;
		boolean encima = f.centrar != null && this.zona(x, arriba, w, alto, f.centrar, null);
		VentanaPropia.tarjeta(p, x, y, w, FILA - 2, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.FILO, this.suave(f.clave, encima), 0);
		f.dibujo.pintar(p, x + 24, y + FILA / 2F - 1.5F);
		boolean suma = f.clave.equals(NUEVA), ver = f.clave.equals(VERLOS);
		float bw = ver ? 38 : f.boton == null ? 0 : suma ? 26 : p.mide("gruesa_10", f.boton) + 20, mas = f.que != null && f.menu != null ? 30 : 0, cabe = w - 46 - bw - mas - 14;
		if (f.detalle.isEmpty()) { // Un nombre largo ocupa los dos renglones.
			List<String> t = Tarjetas.partir(p, "gruesa_13", f.nombre, cabe, 2);
			for (int i = 0; i < t.size(); i++) {
				p.texto("gruesa_13", t.get(i), x + 46, y + (t.size() == 1 ? 24 : 17 + 15 * i), VentanaPropia.BLANCO);
			}
		} else {
			p.texto("gruesa_13", p.recortar("gruesa_13", f.nombre, cabe), x + 46, y + 18, VentanaPropia.BLANCO);
		}
		p.texto("fina_10", p.recortar("fina_10", f.detalle, cabe), x + 46, y + 31, VentanaPropia.SUAVE);
		if (ver) {
			PerfilPropio.interruptor(p, x + w - bw - 8, y + 9, AmigosEnElMapa.seVen());
		}
		if (f.boton == null) {
			return;
		}
		float bx = x + w - bw - mas - 8, by = y + 7;
		float ba = Math.max(by, techo), bh = Math.min(by + 26, suelo) - ba;
		Runnable opciones = f.menu == null ? null : () -> {
			f.menu.run();
			this.menuX = x + w + 24;
			this.menuY = y;
		};
		boolean en = bh > 0 && this.zona(bx, ba, bw, bh, f.que == null ? opciones : () -> { // Si pregunta algo antes, sale junto a la fila.
			this.menuX = x + w + 24;
			this.menuY = y;
			f.que.run();
		}, null);
		float k = this.suave(f.clave + "b", en);
		if (f.dorado) {
			VentanaPropia.dorado(p, bx, by, bw, 26, k, 0);
		} else {
			VentanaPropia.macizo(p, bx, by, bw, 26, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, k, 0);
		}
		if (suma) {
			p.caja(bx + 7, by + 10.25F, 12, 2.5F, 1, 0xFFFFFFFF);
			p.caja(bx + 11.75F, by + 5.5F, 2.5F, 12, 1, 0xFFFFFFFF);
		} else {
			p.texto("gruesa_10", f.boton, bx + 10, by + 15, f.dorado ? VentanaPropia.TINTA : 0xFFFFFFFF);
		}
		if (mas > 0) { // Los tres puntos: lo demás que se puede hacer.
			float mx = x + w - 34;
			VentanaPropia.macizo(p, mx, by, 26, 26, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, this.suave(f.clave + "m", bh > 0 && this.zona(mx, ba, 26, bh, opciones, null)), 0);
			for (int i = 0; i < 3; i++) {
				p.caja(mx + 6 + i * 5.5F, by + 10, 3, 3, 1.5F, 0xFFFFFFFF);
			}
		}
	}

	/** A la derecha: acercar, alejar, volver a la posición del jugador y los ajustes de Xaero, donde sigue lo avanzado. */
	private void controles(Pintor p) {
		String[] que = {"Acercar", "Alejar", "Ir a mi posición", "Ajustes del mapa"};
		Runnable[] hace = {() -> this.ampliar(3), () -> this.ampliar(-3), () -> {
			var j = Minecraft.getInstance().player;
			this.centrar(j.getBlockX(), j.getBlockZ());
		}, () -> Minecraft.getInstance().gui.setScreen(new GuiWorldMapSettings(this.pantalla, this.pantalla, BuiltInEditConfigScreenContexts.CLIENT))};
		float x = p.ancho - MARGEN - 38, y = MARGEN;
		for (int i = 0; i < que.length; i++) {
			boolean encima = this.zona(x, y, 38, 38, hace[i], que[i]);
			VentanaPropia.macizo(p, x, y, 38, 38, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, this.suave(que[i], encima), 0);
			float cx = x + 19, cy = y + 17.5F;
			switch (i) {
				case 0 -> {
					p.caja(cx - 8, cy - 1.5F, 16, 3, 1, 0xFFFFFFFF);
					p.caja(cx - 1.5F, cy - 8, 3, 16, 1, 0xFFFFFFFF);
				}
				case 1 -> p.caja(cx - 8, cy - 1.5F, 16, 3, 1, 0xFFFFFFFF);
				case 2 -> {
					p.borde(cx - 8, cy - 8, 16, 16, 8, 2, 0xFFFFFFFF);
					p.caja(cx - 3, cy - 3, 6, 6, 3, 0xFFFFFFFF);
					for (int[] d : new int[][] {{-1, -12}, {-1, 8}}) {
						p.caja(cx + d[0], cy + d[1], 2, 4, 0, 0xFFFFFFFF);
						p.caja(cx + d[1], cy + d[0], 4, 2, 0, 0xFFFFFFFF);
					}
				}
				default -> p.figura("ajustes", cx - 13, cy - 13, 26);
			}
			y += 44;
		}
	}

	private void menu(Pintor p) {
		if (this.contacto != null) {
			this.contacto(p, this.contacto);
			return;
		}
		boolean seguro = this.menuTitulo.startsWith("¿") && !this.menuTitulo.startsWith("¿Añadir");
		float w = Math.clamp(p.mide("gruesa_13", this.menuTitulo) + 26, MENU, CONTACTO);
		List<String> detalle = Tarjetas.partir(p, "fina_10", this.menuDetalle, w - 24, 2);
		float mas = 13 * (detalle.size() - 1);
		float h = 46 + mas + this.menu.size() * (OPCION + 4) + 8;
		float x = Math.clamp(this.menuX, 6, p.ancho - w - 6), y = Math.clamp(this.menuY, 6, p.alto - h - 6);
		VentanaPropia.tintar(seguro ? Tinte.ALERTA : Tinte.AZUL);
		this.zona(x, y, w, h, null, null);
		VentanaPropia.marco(p, x, y, w, h);
		p.caja(x, y, w, 42 + mas, 14, VentanaPropia.AZUL, VentanaPropia.AZUL2, true);
		p.caja(x, y + 27 + mas, w, 15, 0, VentanaPropia.AZUL, VentanaPropia.AZUL2, true);
		VentanaPropia.bajoCabecera(p, x, y + 42 + mas, w);
		p.texto("gruesa_13", p.recortar("gruesa_13", this.menuTitulo, w - 24), x + 12, y + 18, 0xFFFFFFFF);
		for (int i = 0; i < detalle.size(); i++) {
			p.texto("fina_10", detalle.get(i), x + 12, y + 32 + 13 * i, ARGB.color(230, 0xFFFFFFFF));
		}
		this.opciones(p, x + 8, y + 50 + mas, w - 16);
	}

	private Runnable elegir(Runnable que) {
		return () -> {
			this.menu = List.of();
			que.run();
		};
	}

	private void opciones(Pintor p, float x, float y, float w) {
		for (Opcion o : this.menu) {
			float k = this.suave("m" + o.texto, this.zona(x, y, w, OPCION, this.elegir(o.que), null));
			p.caja(x, y, w, OPCION, 8, ARGB.srgbLerp(k, VentanaPropia.CARTA, VentanaPropia.CARTA2));
			p.borde(x, y, w, OPCION, 8, 1, ARGB.srgbLerp(k, VentanaPropia.LINEA, VentanaPropia.FILO));
			p.texto("gruesa_13", p.recortar("gruesa_13", o.texto, w - 24), x + 12, y + 19.5F, o.tono);
			y += OPCION + 4;
		}
	}

	/** El menú de una persona: su cara, la petición de teletransporte, lo que se le puede enviar y, debajo, las opciones de siempre. */
	private void contacto(Pintor p, Contacto c) {
		int cabecera = 56, filas = (c.acciones.size() + 2) / 3;
		float w = CONTACTO, resto = cabecera + 12 + (c.pide == null ? 0 : 22) + (c.botones.isEmpty() ? 0 : 34 + 10) + 4 + this.menu.size() * (OPCION + 4) + 8;
		if (resto + filas * (ACCION + 7) > p.alto - 12) { // En una pantalla baja, más ancho y con cuatro por fila.
			filas = (c.acciones.size() + 3) / 4;
			w += 80;
		}
		float h = resto + filas * (ACCION + 7), x = Math.clamp(this.menuX, 6, Math.max(6, p.ancho - w - 6)), y = Math.clamp(this.menuY, 6, Math.max(6, p.alto - h - 6));
		VentanaPropia.tintar(Tinte.AZUL);
		this.zona(x, y, w, h, null, null);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, cabecera, null, 0, 0);
		VentanaPropia.bajoCabecera(p, x, y + cabecera, w);
		p.cara(VentanaPropia.piel(c.quien.nombre()), true, x + 12, y + 9, 38, 8, VentanaPropia.AZUL);
		if (c.quien.enLinea()) {
			p.caja(x + 41, y + 38, 13, 13, 6.5F, VentanaPropia.AZUL2);
			p.caja(x + 43, y + 40, 9, 9, 4.5F, VentanaPropia.VERDE);
		}
		p.texto("gruesa_15", p.recortar("gruesa_15", this.menuTitulo, w - 76), x + 64, y + 25, 0xFFFFFFFF);
		p.texto("fina_12", p.recortar("fina_12", this.menuDetalle, w - 76), x + 64, y + 41, ARGB.color(230, 0xFFFFFFFF));
		float cx = x + 12, cw = w - 24, cy = y + cabecera + 12;
		if (c.pide != null) {
			VentanaPropia.seccion(p, c.pide, cx, cy + 11, cw);
			cy += 22;
		}
		if (!c.botones.isEmpty()) {
			float bw = (cw - 7 * (c.botones.size() - 1)) / c.botones.size(), bx = cx;
			for (Opcion o : c.botones) {
				boolean oro = o.tono == VentanaPropia.ORO;
				float k = this.suave("b" + o.texto, this.zona(bx, cy, bw, 34, this.elegir(o.que), null));
				if (oro) {
					VentanaPropia.dorado(p, bx, cy, bw, 34, k, 0);
				} else {
					VentanaPropia.macizo(p, bx, cy, bw, 34, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, k, 0);
				}
				p.texto("gruesa_13", o.texto, bx + (bw - p.mide("gruesa_13", o.texto)) / 2, cy + 20, oro ? VentanaPropia.TINTA : 0xFFFFFFFF);
				bx += bw + 7;
			}
			cy += 34 + 10;
		}
		for (int i = 0, f = 0; f < filas; f++) { // Repartidas para que ninguna fila quede con huecos.
			int n = (c.acciones.size() - i + filas - f - 1) / (filas - f);
			float aw = (cw - 7 * (n - 1)) / n;
			for (int k = 0; k < n; k++, i++) {
				Accion a = c.acciones.get(i);
				float ax = cx + k * (aw + 7), sobre = this.suave("a" + a.texto, this.zona(ax, cy, aw, ACCION, this.elegir(a.que), null));
				VentanaPropia.tarjeta(p, ax, cy, aw, ACCION - 2, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.FILO, sobre, 0);
				p.figura(a.figura, ax + aw / 2 - 17, cy + 5 - 2 * sobre, 34);
				List<String> t = Tarjetas.partir(p, "gruesa_10", a.texto, aw - 10, 2);
				float ty = cy + (t.size() == 1 ? 57 : 51);
				for (String q : t) {
					p.texto("gruesa_10", q, ax + (aw - p.mide("gruesa_10", q)) / 2, ty, VentanaPropia.BLANCO);
					ty += 12;
				}
			}
			cy += ACCION + 7;
		}
		this.opciones(p, cx, cy + 4, cw);
	}


	/** El aspa para cerrar, como en las demás ventanas. */
	static boolean cerrar(Pintor p, float x, float y, boolean encima) {
		return salir(p, "cerrar", x, y, encima);
	}

	/** @param cual «cerrar» o, si regresa a otra ventana, «flecha» */
	static boolean salir(Pintor p, String cual, float x, float y, boolean encima) {
		p.caja(x, y, 28, 28, 8, encima ? 0xB0081024 : 0x70081024);
		p.borde(x, y, 28, 28, 8, 1, encima ? 0x90FFFFFF : 0x30FFFFFF);
		p.icono(cual, x + 14, y + 14, 14, 0xFFFFFFFF);
		return encima;
	}

	// ---- Lo de Xaero ----

	private static Object leer(Field f) {
		try {
			return f.get(actual.pantalla);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static int entero(Field f) {
		return (int) leer(f);
	}

	private static void poner(Field f, Object que) {
		try {
			f.set(actual.pantalla, que);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}
}
