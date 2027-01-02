package gg.calvos.craft.juego;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.red.DesdePayload;
import gg.calvos.craft.red.PantallaPayload;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.action.ParsedTemplate;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;

/**
 * Por dónde ha ido cada jugador. De cada ventana se sabe desde cuál se abrió, y «Volver» regresa a ella.
 * Si se abrió desde el juego (una tecla, el chat, un vecino, un bloque) no hay adónde volver, y su botón es «Cerrar».
 * Todo ocurre en el hilo del servidor.
 */
public final class Camino {
	/** Los botones de las ventanas: seguir una orden y volver. Llevan el número de su ventana, porque el servidor no sabe cuál tiene delante cada uno. */
	static final Identifier IR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ir"), VOLVER = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "volver");
	private static final String NUMERO = "_n", ORDEN = "_o", PLANTILLA = "_p";
	/** Las que se recuerdan de cada jugador, y lo largo que puede ser un camino. */
	private static final int RECUERDA = 48, LARGO = 16;
	/** El botón de salir que va siempre al mismo sitio, como el de una guía por páginas. */
	static final String FIJA = "fija";
	private static final Set<String> SALEN = Set.of("Volver", "Cerrar", "Cancelar", "Ahora no", "Más tarde"), PREGUNTAN = Set.of("Cancelar", "Ahora no", "Más tarde");

	/** Las órdenes que solo abren una ventana. Para volver a ella se repite la orden, y sale al día; repetir las demás haría algo otra vez, así que se enseña la ventana como estaba. */
	private static final Pattern ABREN = Pattern.compile(String.join(
		"|",
		"amigos( (añadir|invitar|invitado|pagina \\S+|ficha \\S+))?", "ayuda", "calvas", "clasificacion", "contraseña", "gestos", "ir", "ivy", "rango", "sebusca", "skin", "traer",
		"base( (todas|(ver|torretas) \\S+|torreta \\S+ \\S+))?", "baul ampliar",
		"calvomatica (auras|ayuda|premios( \\S+)?)", "concurso( ultimo)?", "contrarreloj( (marcas|ver))?( (rio|tejados))?",
		"descubrir( mundo)?", "discord( (avisos|desvincular))?", "fiesta marcas \\S+",
		"inmobiliaria( (ver|vender) \\S+)?", "juegos( (clasificacion|eventos|invitar|guardia|reglas \\S+))?",
		"mercado (encargos|encargo \\S+|pedir \\S+)", "misiones( (recados|tienda \\S+))?", "monedas( (estatua|ganar|premios|semana( 1)?))?", "musica( (mias|eliminar|subir|mias \\d+))?",
		"muebles", "novedades( \\d+)?", "pagar( \\S+)?", "paquetes( (enviar|envios( \\d+)?|ver \\S+))?",
		"parcela( (lista|libres|pasear|opciones \\S+|ambiente( \\S+)?|(permisos|amigo)( dar)?|(dejar|restaurar) \\S+))?", "pasaporte",
		"perfil( (ajustes|auras|avisos|casa|ciudad|coleccion|correo( escribir( \\S+)?)?|entradas|estatuas|fuera|gorros|hoy|misiones|notificaciones|objetos( \\S+)?|postes|progreso|progresos|semana|tiendas|titulos|trofeos|volver))?",
		"recetas( (todas|tema \\S+))?", "taller( (armas|aspectos|bazar|complementos|escudos|feria|(ver|objeto|materiales|comprar|canjear) \\S+|aspecto \\S+ \\S+))?", "vincular( separar)?",
		"admin( (administradores|administrador \\S+|bloqueados|destrozos|economia|estado|guia( \\d+)?|jugadores|(jugador|monedas|parcela|plaza|rango|sanciones) \\S+|musica( \\d+)?|parcelas( lista \\d+)?|recuento( \\S+)?|registro( \\d+)?|servidor|tiempo))?"
	));

	/** Una ventana que se le ha abierto a alguien. */
	static final class Paso {
		final int numero;
		/** La orden que la abre, si no hace nada más. Sin números, dice cuál es: la tercera página de una lista es la misma ventana que la primera. */
		private final String orden, cual, titulo;
		private final Consumer<ServerPlayer> otraVez;
		/** Un menú con objetos: se enseña el mismo, que recuerda su pestaña y su página. */
		private final boolean menu;
		private Paso desde;
		/** Solo pregunta algo antes de hacerlo: lo que venga después no vuelve a la pregunta, sino a la ventana de antes. */
		private boolean pregunta;

		private Paso(int numero, String orden, String titulo, boolean menu, Consumer<ServerPlayer> otraVez) {
			this.numero = numero;
			this.orden = orden;
			this.cual = orden == null ? null : igualar(orden);
			this.titulo = igualar(titulo);
			this.menu = menu;
			this.otraVez = otraVez;
		}

		/** Si se ha llegado a ella desde otra: entonces su botón de salir es «Volver». */
		boolean vuelve() {
			return this.desde != null;
		}

		/** Si ese clic es de su ventana. */
		boolean es(CompoundTag clic) {
			return clic.getIntOr(NUMERO, 0) == this.numero;
		}

		private boolean es(Paso otra) {
			return this.cual != null && otra.cual != null ? this.cual.equals(otra.cual) : this.titulo.equals(otra.titulo);
		}

		private static String igualar(String t) {
			return t.replaceAll("§.", "").replaceAll("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}|\\d[\\d.,:]*", "#").strip();
		}
	}

	/** Lo de cada jugador: sus últimas ventanas y, mientras se atiende un clic, en cuál ha sido y qué orden se está cumpliendo. */
	private static final class Ruta {
		final ServerPlayer de;
		final Map<Integer, Paso> pasos = new LinkedHashMap<>() {
			@Override
			protected boolean removeEldestEntry(Map.Entry<Integer, Paso> e) {
				return this.size() > RECUERDA;
			}
		};
		int cuenta;
		Paso pulsada;
		String orden;

		Ruta(ServerPlayer de) {
			this.de = de;
		}
	}

	private static final Map<UUID, Ruta> RUTAS = new HashMap<>();

	private Camino() {
	}

	/** Al reaparecer, el jugador es otro y lo que tenía abierto ya no vale. */
	private static Ruta ruta(ServerPlayer j) {
		return RUTAS.compute(j.getUUID(), (id, r) -> r == null || r.de != j ? new Ruta(j) : r);
	}

	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(PantallaPayload.TYPE, PantallaPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(DesdePayload.TYPE, DesdePayload.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(DesdePayload.TYPE, (p, ctx) -> ctx.server().execute(() -> desde(ctx.player(), p.pantalla(), p.orden())));
	}

	static void olvidar(UUID id) {
		RUTAS.remove(id);
		ULTIMO.remove(id);
		Botonera.olvidar(id);
	}

	/** Cuántas ventanas ha visto: si no cambia, no se le ha abierto otra. */
	static int cuenta(ServerPlayer j) {
		return ruta(j).cuenta;
	}

	// ---- Desde dónde ----

	/** Lo que se abra mientras se hace eso viene de esa ventana. */
	static void en(ServerPlayer j, Paso p, Runnable que) {
		con(j, p, null, que);
	}

	private static void con(ServerPlayer j, Paso p, String orden, Runnable que) {
		Ruta r = ruta(j);
		Paso antes = r.pulsada;
		String otra = r.orden;
		r.pulsada = p;
		r.orden = orden;
		try {
			que.run();
		} finally {
			r.pulsada = antes;
			r.orden = otra;
		}
	}

	/** Lo que se abra mientras se cumple esa orden es lo que ella enseña: repitiéndola se vuelve a ver. Una ventana puede decir así cuál es la suya. */
	public static void orden(ServerPlayer j, String orden, Runnable que) {
		con(j, ruta(j).pulsada, orden.strip().replaceFirst("^/", "").replaceAll("\\s+", " ").replaceFirst("^p(?= |$)", "parcela"), que);
	}

	/** Lo que se abra mientras tanto no regresa a la ventana de esa orden, porque lo que enseñaba ya no existe, sino a la de antes. */
	static void sin(ServerPlayer j, String orden, Runnable que) {
		Ruta r = ruta(j);
		Paso p = r.pulsada;
		while (p != null && (p.pregunta || orden.equals(p.orden))) {
			p = p.desde;
		}
		con(j, p, r.orden, que);
	}

	/** Lo que se contesta más tarde (una contraseña que se comprueba, una canción que se lee) viene también de donde se pidió. */
	static Consumer<Runnable> luego(ServerPlayer j) {
		Ruta r = ruta(j);
		Paso p = r.pulsada;
		String orden = r.orden;
		return que -> {
			if (RUTAS.get(j.getUUID()) == r) {
				con(j, p, orden, que);
			} else {
				que.run();
			}
		};
	}

	/** Lo que se abra mientras tanto viene de una ventana que no es nuestra, la de un mod. @param volver cómo se enseña otra vez, o null si no se puede */
	static void ajena(ServerPlayer j, String nombre, Runnable volver, Runnable que) {
		en(j, volver == null ? null : new Paso(0, null, nombre, true, q -> volver.run()), que);
	}

	/**
	 * Cumple una orden en el momento, como si la escribiera: por el camino normal esperaría su turno y ya no se sabría desde qué
	 * ventana se pidió. El espacio del final lo deja un campo sin rellenar, y con él Minecraft no la entendería: sin él, la
	 * ventana vuelve a salir.
	 */
	static void ejecutar(ServerPlayer j, String orden) {
		if (Sesion.iniciada(j)) {
			CalvosCraft.servidor().getCommands().performPrefixedCommand(j.createCommandSourceStack(), orden.stripTrailing());
		}
	}

	// ---- Abrir y volver ----

	static Paso ventana(ServerPlayer j, String titulo, Consumer<ServerPlayer> otraVez) {
		return nuevo(j, titulo, false, otraVez);
	}

	static Paso menu(ServerPlayer j, String titulo, Consumer<ServerPlayer> otraVez) {
		return nuevo(j, titulo, true, otraVez);
	}

	private static Paso nuevo(ServerPlayer j, String titulo, boolean menu, Consumer<ServerPlayer> otraVez) {
		Ruta r = ruta(j);
		Paso p = new Paso(++r.cuenta, r.orden != null && ABREN.matcher(r.orden).matches() ? r.orden : null, titulo, menu, otraVez);
		p.desde = origen(p, r.pulsada);
		if (!menu) {
			r.pasos.put(p.numero, p); // Un menú con objetos ya sabe cuál es el suyo.
		}
		return p;
	}

	/** De dónde viene de verdad: si ya estaba en el camino, de donde vino entonces; así no se dan vueltas entre dos ventanas. */
	private static Paso origen(Paso p, Paso de) {
		int n = 0;
		for (Paso a = de; a != null; a = a.desde) {
			if (a.es(p)) {
				return a.desde;
			}
			if (++n == LARGO) {
				a.desde = null;
			}
		}
		while (de != null && de.pregunta) {
			de = de.desde;
		}
		return de;
	}

	/** Enseña otra vez la ventana desde la que se abrió esta. @return false si se abrió desde el juego: no hay ninguna */
	static boolean volver(ServerPlayer j, Paso p) {
		Paso a = p == null ? null : p.desde;
		if (a == null) {
			return false;
		}
		if (!a.menu && j.containerMenu != j.inventoryMenu) {
			j.closeContainer();
		}
		en(j, a.desde, () -> {
			if (a.orden != null && !a.menu) {
				ejecutar(j, a.orden);
			} else {
				a.otraVez.accept(j);
			}
		});
		return true;
	}

	/** Ha pulsado algo en una pantalla de su propio juego (el inventario, Escape, el mapa): «Volver» se la enseña otra vez. @param cual la suya, en {@link PantallaPayload} */
	private static void desde(ServerPlayer j, int cual, String orden) {
		if (Sesion.iniciada(j) && toca(j)) {
			Paso p = new Paso(0, null, "pantalla " + (char) ('a' + cual), false, q -> ServerPlayNetworking.send(q, new PantallaPayload(cual)));
			en(j, ServerPlayNetworking.canSend(j, PantallaPayload.TYPE) ? p : null, () -> ejecutar(j, orden));
		}
	}

	// ---- Los botones ----

	private static String rotulo(ActionButton b) {
		return b.button().label().getString().strip();
	}

	private static boolean sale(ActionButton b) {
		String t = rotulo(b);
		return (SALEN.contains(t) || t.startsWith("No, ")) && !Marca.leer(b.button().label()).containsKey(FIJA);
	}

	/** @param b el suyo, o null si no tiene; @param botones los demás: si entre ellos hay uno de salir, no hace falta otro */
	static ActionButton salida(Paso p, ActionButton b, List<ActionButton> botones) {
		for (ActionButton q : botones) {
			p.pregunta |= q != b && rotulo(q).startsWith("No, ");
		}
		if (b == null) {
			return p.vuelve() && botones.stream().noneMatch(Camino::sale) ? salida(p, Ventanas.boton("Volver", null, 100, null)) : null;
		}
		p.pregunta |= PREGUNTAN.contains(rotulo(b));
		return salida(p, b);
	}

	/** El botón de salir lleva a la ventana de la que se viene. Sin ninguna, cierra, y eso es lo que dice. Los demás no cambian. */
	static ActionButton salida(Paso p, ActionButton b) {
		String t = rotulo(b);
		if (!sale(b) || b.action().isPresent() && (PREGUNTAN.contains(t) && !t.equals("Cancelar") || t.equals("Cerrar"))) {
			return b;
		}
		CommonButtonData d = b.button();
		String otro = t.equals("Cerrar") || t.equals("Volver") ? p.vuelve() ? "Volver" : "Cerrar" : t;
		Component nombre = otro.equals(t) ? d.label() : Component.literal(otro).withStyle(d.label().getStyle());
		return new ActionButton(
			new CommonButtonData(nombre, otro.equals(t) ? d.tooltip() : Optional.empty(), d.width()),
			p.vuelve() ? Optional.of(new StaticAction(new ClickEvent.Custom(VOLVER, Optional.of(datos(p))))) : Optional.empty()
		);
	}

	private static CompoundTag datos(Paso p) {
		CompoundTag t = new CompoundTag();
		t.putInt(NUMERO, p.numero);
		return t;
	}

	private static CompoundTag datos(Paso p, String clave, String valor) {
		CompoundTag t = datos(p);
		t.putString(clave, valor);
		return t;
	}

	/** El mismo botón, que al pulsarlo dice en qué ventana está. Va al final, con la ventana ya hecha: por la orden de un botón se sabe cuál es su dibujo. */
	static ActionButton marcar(Paso p, ActionButton b) {
		return new ActionButton(b.button(), b.action().map(a -> switch (a) {
			case StaticAction s -> new StaticAction(marcar(p, s.value()));
			case CommandTemplate t -> new CustomAll(IR, Optional.of(datos(p, PLANTILLA, ParsedTemplate.CODEC.encodeStart(JsonOps.INSTANCE, t.template()).getOrThrow().getAsString())));
			case CustomAll c when c.id().getNamespace().equals(CalvosCraft.ID) -> new CustomAll(c.id(), Optional.of(c.additions().map(CompoundTag::copy).orElseGet(CompoundTag::new).merge(datos(p))));
			default -> (Action) a;
		}));
	}

	private static ClickEvent marcar(Paso p, ClickEvent e) {
		return switch (e) {
			case ClickEvent.RunCommand c -> new ClickEvent.Custom(IR, Optional.of(datos(p, ORDEN, c.command())));
			case ClickEvent.Custom c when c.id().getNamespace().equals(CalvosCraft.ID) && c.payload().isEmpty() -> new ClickEvent.Custom(c.id(), Optional.of(datos(p)));
			case ClickEvent.Custom c when c.id().getNamespace().equals(CalvosCraft.ID) && c.payload().get() instanceof CompoundTag t -> new ClickEvent.Custom(c.id(), Optional.of(t.copy().merge(datos(p))));
			default -> e;
		};
	}

	/** Lo mismo, en los textos que se pulsan. */
	static DialogBody marcar(Paso p, DialogBody b) {
		return switch (b) {
			case PlainMessage m -> new PlainMessage(marcar(p, m.contents()), m.width());
			case ItemBody i -> new ItemBody(i.item(), i.description().map(m -> new PlainMessage(marcar(p, m.contents()), m.width())), i.showDecorations(), i.showTooltip(), i.width(), i.height());
			default -> b;
		};
	}

	private static Component marcar(Paso p, Component c) {
		if (c.getSiblings().isEmpty() && c.getStyle().getClickEvent() == null) {
			return c;
		}
		MutableComponent m = MutableComponent.create(c.getContents()).withStyle(c.getStyle());
		if (c.getStyle().getClickEvent() != null) {
			m.withStyle(s -> s.withClickEvent(marcar(p, c.getStyle().getClickEvent())));
		}
		c.getSiblings().forEach(h -> m.append(marcar(p, h)));
		return m;
	}

	private static final Map<UUID, Integer> ULTIMO = new HashMap<>();

	/** Una orden por instante, como en los menús con objetos: nadie pulsa más deprisa. */
	private static boolean toca(ServerPlayer j) {
		Integer ahora = CalvosCraft.servidor().getTickCount();
		return !ahora.equals(ULTIMO.put(j.getUUID(), ahora));
	}

	/** Un clic en un botón de una ventana. @param suyo lo que hace, si no es una orden ni volver */
	static void pulsar(ServerPlayer j, Identifier boton, Tag datos, Runnable suyo) {
		CompoundTag t = datos instanceof CompoundTag d ? d : new CompoundTag();
		Ruta r = ruta(j);
		Paso p = t.contains(NUMERO) ? r.pasos.get(t.getIntOr(NUMERO, 0)) : r.pulsada;
		if (boton.equals(VOLVER)) {
			if (Sesion.iniciada(j) && toca(j)) {
				volver(j, p);
			}
		} else if (boton.equals(IR)) {
			String orden = t.getString(ORDEN).or(() -> t.getString(PLANTILLA).flatMap(q -> rellenar(q, t))).orElse("");
			if (!orden.isEmpty() && Sesion.iniciada(j) && toca(j)) {
				en(j, p, () -> ejecutar(j, orden));
			}
		} else {
			en(j, p, suyo);
		}
	}

	/** La orden de una ventana en la que se escribe algo, con lo escrito. */
	private static Optional<String> rellenar(String plantilla, CompoundTag escrito) {
		Map<String, Action.ValueGetter> valores = new HashMap<>();
		escrito.forEach((clave, valor) -> valor.asString().ifPresent(v -> valores.put(clave, Action.ValueGetter.of(StringTag.escapeWithoutQuotes(v)))));
		return ParsedTemplate.CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(plantilla)).result()
			.flatMap(q -> new CommandTemplate(q).createAction(valores)).map(e -> e instanceof ClickEvent.RunCommand c ? c.command() : "");
	}
}
