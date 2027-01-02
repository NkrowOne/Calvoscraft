package gg.calvos.craft.juego;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Vecinos;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntFunction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.action.ParsedTemplate;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;

/** Ventanas con botones del propio Minecraft: funcionan sin instalar nada. */
public final class Ventanas {
	static final Identifier ENTRAR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "entrar");
	static final Identifier SALIR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "salir");
	static final Identifier BAUL = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "baul");
	static final Identifier CLAVE = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "clave");
	static final Identifier IVY = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ivy");
	/** Abre la ventana que ofrece el launcher o el modpack. */
	static final Identifier MODPACK = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "modpack");
	static final Identifier BIENVENIDA = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "bienvenida");
	static final String SIN_MODPACK = "Juega con el modpack";
	static final String VERSION_NUEVA = "Nueva versión del modpack";
	private static final String AVISA = "avisa";
	/** Con cuántos de los que están conectados se ofrece viajar. */
	private static final int CERCANOS = 6;
	/** Cuatro caben en la ventana más estrecha de Minecraft. */
	static final int CORTO = 94;
	private static final String LAUNCHER = "&7Voz, mapa, gestos e inicio de sesión automático. Es opcional";

	private Ventanas() {
	}

	/** @param corto lo mismo en menos palabras, para el modpack: allí se ve además en un dibujo */
	static DialogBody texto(String t, String corto) {
		return new PlainMessage(Marca.poner(Texto.de(t), "corto=" + corto), 320);
	}

	static DialogBody texto(String t) {
		return new PlainMessage(Texto.de(t), 320);
	}

	private static List<DialogBody> cuerpo(String t) {
		// El logo es un glifo alto: las líneas vacías le reservan el sitio.
		List<DialogBody> l = new ArrayList<>();
		l.add(new PlainMessage(Component.literal("\n\n").append(Texto.logo()).append("\n"), 320));
		l.add(texto(t));
		return l;
	}

	static Input campo(String clave, String nombre) {
		return campo(clave, nombre, 64);
	}

	static Input campo(String clave, String nombre, int largo) {
		return campo(clave, nombre, largo, "");
	}

	static Input campo(String clave, String nombre, int largo, String escrito) {
		return new Input(clave, new TextInput(220, Texto.de(nombre), true, escrito, largo, Optional.empty()));
	}

	static ActionButton boton(String nombre, String ayuda, int ancho, Action accion) {
		return new ActionButton(new CommonButtonData(Texto.de(nombre), Optional.ofNullable(ayuda).map(Texto::de), ancho), Optional.ofNullable(accion));
	}

	/**
	 * Con un objeto que lo representa, para quien lleva el modpack: uno del juego («tnt») o uno nuestro («calvoscraft:premio_monedas»).
	 * Si la orden lleva a un menú o a un lugar, se ve su dibujo, el mismo en todas partes (ver Dibujo).
	 */
	static ActionButton boton(String icono, String nombre, String ayuda, int ancho, Action accion) {
		String dibujo = Dibujo.de(icono, accion);
		return new ActionButton(new CommonButtonData(Marca.poner(Texto.de(nombre), "icono=" + icono + (dibujo == null ? "" : ";dibujo=" + dibujo)), Optional.ofNullable(ayuda).map(Texto::de), ancho), Optional.ofNullable(accion));
	}

	/** El mismo botón con una marca más: anterior, siguiente, volver... */
	static ActionButton con(ActionButton b, String marca) {
		return new ActionButton(new CommonButtonData(Marca.poner(b.button().label().copy(), marca), b.button().tooltip(), b.button().width()), b.action());
	}

	/** Con la cara de un jugador delante. */
	static ActionButton deJugador(String quien, String nombre, String ayuda, int ancho, Action accion) {
		return con(boton(nombre, ayuda, ancho, accion), "cara=" + quien);
	}

	/**
	 * Una tienda, para quien juega en Java sin los gráficos del servidor: quien atiende, las monedas y los artículos.
	 * @param aviso lo que acaba de pasar, o null para que salude quien atiende
	 */
	static void tienda(ServerPlayer j, String clave, String nombre, String aviso, List<ActionButton> articulos, int columnas) {
		abrir(j, "&6&l" + nombre, true, DialogAction.CLOSE, List.of(texto("&f" + (aviso != null ? aviso : Vecinos.fraseTienda(j, clave))), texto("&fTienes &e¤" + Texto.numero(Parcelas.cuenta(j.getUUID()).monedas) + "&f.")), List.of(), articulos, boton("Cerrar", null, 120, null), columnas);
	}

	/**
	 * Los botones de un mismo tema, en su columna y con su título. Para una ventana con más de diez: los que vayan antes del primer tema salen
	 * en grande, arriba, y los que vayan después del último, discretos, abajo. Hasta cuatro temas.
	 */
	static List<ActionButton> grupo(String tema, List<ActionButton> botones) {
		return botones.stream().map(b -> con(new ActionButton(new CommonButtonData(b.button().label(), b.button().tooltip(), CORTO), b.action()), "grupo=" + tema)).toList();
	}

	/** Con una exclamación, si lo que abre espera al jugador: el camino desde «Mi perfil» hasta ello. El modpack la dibuja; en las demás ventanas va delante del nombre. */
	static ActionButton avisa(ActionButton b, boolean si) {
		return si ? con(b, AVISA) : b;
	}

	static boolean avisa(ActionButton b) {
		return Marca.leer(b.button().label()).containsKey(AVISA);
	}

	private static ActionButton escrita(ActionButton b) {
		if (!avisa(b)) {
			return b;
		}
		Component nombre = b.button().label();
		MutableComponent t = Component.empty().append(Texto.de("&c&l! ")).append(nombre.copy());
		return new ActionButton(new CommonButtonData(t.withStyle(s -> s.withInsertion(nombre.getStyle().getInsertion())), b.button().tooltip(), b.button().width()), b.action());
	}

	/** El que hace lo que promete la ventana: uno por ventana, relleno de azul. */
	static ActionButton principal(ActionButton b) {
		return con(b, "principal");
	}

	/** Lo escrito se ve como puntos, con un ojo para descubrirlo. */
	private static Input secreto(String clave, String nombre) {
		return new Input(clave, new TextInput(220, Marca.poner(Texto.de(nombre), "secreta"), true, "", 64, Optional.empty()));
	}

	/** Cuánto llevas de algo. Sin el modpack, la barra se escribe con rayas. */
	static DialogBody barra(int van, int de, String nota) {
		int n = Math.clamp(Math.round(20F * van / de), 0, 20);
		return new PlainMessage(Marca.poner(Component.empty().append(Texto.de("&6&l" + "|".repeat(n) + "&8&l" + "|".repeat(20 - n) + "\n")).append(Texto.de(nota)), "barra=" + van + "/" + de), 320);
	}

	/** Lo que se lee debajo de los botones, si la ventana es la nuestra. */
	static DialogBody despues(DialogBody b) {
		return b instanceof PlainMessage m ? new PlainMessage(Marca.poner(m.contents().copy(), "despues"), m.width()) : b;
	}

	/** Una tabla. Cada columna es «nombre:ancho» y la última ocupa lo que quede. Sin el modpack, cada fila es una línea. */
	static DialogBody tabla(String columnas, List<List<MutableComponent>> filas) {
		MutableComponent t = Component.empty();
		for (List<MutableComponent> f : filas) {
			if (!t.getSiblings().isEmpty()) {
				t.append("\n");
			}
			MutableComponent fila = Component.empty();
			for (MutableComponent c : f) {
				if (!fila.getSiblings().isEmpty()) {
					fila.append(Texto.de("&7 · "));
				}
				fila.append(c.getStyle().getInsertion() == null ? Marca.poner(c, "celda") : c);
			}
			t.append(Marca.poner(fila, "fila"));
		}
		return new PlainMessage(Marca.poner(t, "tabla=" + columnas), 320);
	}

	/** Los premios de una máquina grande del Casino: con el modpack, dentro de la máquina en pequeño (cliente/TableroPremios); sin él, la tabla. @param datos lo que no está en la tabla, como «clave=valor» */
	static DialogBody vista(String cual, String datos, DialogBody tabla) {
		return new PlainMessage(Marca.poner(((PlainMessage) tabla).contents().copy(), (VISTAS.contains(cual) ? "vista=" : "maqueta=") + cual + (datos.isEmpty() ? "" : ";" + datos)), 320);
	}

	/** Las que dibujaba el modpack de la 2.3, que falla con cualquier otra «vista». Las demás van en «maqueta», y quien no conozca alguna ve la tabla. */
	private static final Set<String> VISTAS = Set.of("mega", "veta", "caida");

	/** Los tres primeros, en un podio, y debajo los demás. Quien no es de los diez primeros se ve al final, en su puesto. */
	static DialogBody podio(ServerPlayer j, String que, List<Map.Entry<UUID, Integer>> todos) {
		return podio(j, que, todos, Texto::numero);
	}

	/** @param dice cómo se escribe lo de cada uno */
	static DialogBody podio(ServerPlayer j, String que, List<Map.Entry<UUID, Integer>> todos, IntFunction<String> dice) {
		if (todos.isEmpty()) {
			return texto("&7Todavía no hay nadie. Puedes ser quien la estrene.");
		}
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (int i = 0; i < todos.size(); i++) {
			boolean yo = todos.get(i).getKey().equals(j.getUUID());
			if (i < 10 || yo) {
				filas.add(List.of(Texto.de((i == 0 ? "&6" : yo ? "&a" : "&f") + (i + 1)), jugador(Parcelas.nombre(todos.get(i).getKey())), Texto.de("&e" + dice.apply(todos.get(i).getValue()))));
			}
		}
		return new PlainMessage(Marca.poner(((PlainMessage) tabla("Puesto:80,Jugador:300," + que, filas)).contents().copy(), "podio"), 320);
	}

	/** Un botón secundario: pequeño y sin relleno, debajo de los demás. */
	static ActionButton discreto(ActionButton b) {
		return con(b, "discreto");
	}

	/** El botón que cierra, a la vista debajo de los demás en vez de como un aspa. */
	static ActionButton abajo(ActionButton b) {
		return con(b, "abajo");
	}

	/** Una celda con el nombre de un jugador, precedido de su cara. */
	static MutableComponent jugador(String nombre) {
		return Marca.poner(Texto.de("&e" + nombre), "celda;cara");
	}

	/** Un dato suelto: qué es y cuánto. */
	record Cifra(String que, String cuanto, String marca) {
		Cifra(String que, String cuanto) {
			this(que, cuanto, que.equals("Monedas") ? ";monedas" : "");
		}

		Cifra(String que, String cuanto, boolean cara) {
			this(que, cuanto, cara ? ";cara" : "");
		}

		/** Con una foto del juego al fondo, fundida con el color de la ficha (herramientas/generar_fondos.py). */
		Cifra con(String foto) {
			return new Cifra(this.que, this.cuanto, this.marca + ";fondo=" + foto);
		}

		/** Una explicación corta debajo de la cantidad, a los lados del cartel del bote. */
		Cifra nota(String texto) {
			return this.marca("nota=" + texto);
		}

		Cifra marca(String otra) {
			return new Cifra(this.que, this.cuanto, this.marca + ";" + otra);
		}
	}

	static DialogBody cifras(Cifra... todas) {
		MutableComponent t = Component.empty();
		for (Cifra c : todas) {
			if (!t.getSiblings().isEmpty()) {
				t.append("\n");
			}
			t.append(Marca.poner(Component.empty().append(Texto.de("&f" + c.que + ": ")).append(Texto.de("&e" + c.cuanto)), "cifra" + c.marca));
		}
		return new PlainMessage(Marca.poner(t, "cifras"), 320);
	}

	/** Con el modpack, el bote en un cartel, con una cifra a cada lado si son dos; sin él, todas en una lista. @param tema de qué máquina */
	static DialogBody cartel(String tema, String que, int bote, Cifra... demas) {
		return cartel(tema, tema + "_0_3d", que, bote, demas);
	}

	/** @param dibujo el que va a los dos lados de la cantidad, en textures/gui/suerte */
	static DialogBody cartel(String tema, String dibujo, String que, int bote, Cifra... demas) {
		MutableComponent t = Component.empty().append(Marca.poner(Component.empty().append(Texto.de("&6&l" + que.toUpperCase(Locale.ROOT) + ": ")).append(Texto.de("&e&l¤" + Texto.numero(bote))), "cifra"));
		if (demas.length > 0) {
			t.append("\n\n").append(((PlainMessage) cifras(demas)).contents());
		}
		return new PlainMessage(Marca.poner(t, "cifras;cartel=" + tema + ";dibujo=" + dibujo + ";cuanto=" + bote), 320);
	}

	static Action orden(String comando) {
		return new StaticAction(new ClickEvent.RunCommand(comando));
	}

	static Action enlace(String url) {
		return new StaticAction(new ClickEvent.OpenUrl(URI.create(url)));
	}

	static Action propia(Identifier id) {
		return new CustomAll(id, Optional.empty());
	}

	static Action plantilla(String texto) {
		return new CommandTemplate(ParsedTemplate.CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(texto)).getOrThrow());
	}

	static void abrir(
		ServerPlayer j, String titulo, boolean cerrable, DialogAction despues, List<DialogBody> cuerpo, List<Input> campos, List<ActionButton> botones, ActionButton salida, int columnas
	) {
		abrir(j, Marca.poner(Texto.de(titulo), "v=1"), cerrable, despues, cuerpo, campos, botones, salida, columnas);
	}

	static void abrir(
		ServerPlayer j, Component titulo, boolean cerrable, DialogAction despues, List<DialogBody> cuerpo, List<Input> campos, List<ActionButton> botones, ActionButton salida, int columnas
	) {
		Camino.Paso paso = Camino.ventana(j, titulo.getString(), q -> abrir(q, titulo, cerrable, despues, cuerpo, campos, botones, salida, columnas));
		List<ActionButton> suyos = botones.stream().map(b -> Camino.salida(paso, b)).toList();
		ActionButton sale = Camino.salida(paso, salida, suyos);
		if (sale != null && sale.button().label().getString().equals("Volver")) {
			sale = con(sale, "volver"); // Una flecha a la izquierda, y no el aspa de cerrar.
		}
		String figura = Titulos.de(titulo.getString());
		Component suyo = figura == null ? titulo : Marca.poner(titulo.copy(), "figura=" + figura);
		if (Formularios.usa(j)) {
			Formularios.ventana(j, paso, suyo, cerrable, cuerpo, campos, suyos, sale);
			return;
		}
		if (Modpack.de(j) == Modpack.Estado.NO) {
			suyos = suyos.stream().map(Ventanas::escrita).toList();
		}
		enviar(
			j, Marca.poner(suyo.copy(), "n=" + paso.numero), cerrable, despues, cuerpo.stream().map(c -> Camino.marcar(paso, c)).toList(), campos, suyos.stream().map(b -> Camino.marcar(paso, b)).toList(),
			sale == null ? null : Camino.marcar(paso, sale), columnas
		);
	}

	/** La de un menú con objetos, que ya sabe de dónde viene ({@link VentanaDeMenu}). */
	static void deMenu(ServerPlayer j, Camino.Paso paso, MutableComponent titulo, List<ActionButton> botones, ActionButton salida) {
		enviar(j, Marca.poner(titulo, "n=" + paso.numero), true, DialogAction.CLOSE, List.of(), List.of(), botones.stream().map(b -> Camino.marcar(paso, b)).toList(), Camino.marcar(paso, salida), 1);
	}

	private static void enviar(
		ServerPlayer j, Component titulo, boolean cerrable, DialogAction despues, List<DialogBody> cuerpo, List<Input> campos, List<ActionButton> botones, ActionButton salida, int columnas
	) {
		if (j.containerMenu != j.inventoryMenu) {
			j.closeContainer(); // Si su juego creyera que sigue abierto, no atendería los clics en el inventario.
		}
		Dialog dibujada = VentanaDibujada.usa(j) ? VentanaDibujada.de(titulo, cerrable, despues, cuerpo, campos, botones, salida, columnas) : null;
		if (dibujada != null) {
			j.openDialog(Holder.direct(dibujada));
			return;
		}
		if (botones.isEmpty() && salida != null) {
			// El juego expulsa a quien recibe una ventana sin botones.
			botones = List.of(salida);
			salida = null;
		}
		Dialog d = new MultiActionDialog(
			new CommonDialogData(titulo, Optional.empty(), cerrable, false, despues, cuerpo, campos), botones, Optional.ofNullable(salida), columnas
		);
		j.openDialog(Holder.direct(d));
	}

	/** El aviso explica lo ocurrido con la cuenta del launcher; el error, qué casilla hay que corregir. Cualquiera de los dos puede faltar. */
	static void entrar(ServerPlayer j, boolean registrado, String aviso, String error) {
		String saludo = registrado ? "&fHola de nuevo, &b" + j.getGameProfile().name() : "&f¡Hola, &b" + j.getGameProfile().name() + "&f! Elige una contraseña";
		// El error se lee en la casilla que hay que corregir.
		boolean repetir = Acceso.NO_COINCIDEN.equals(error);
		List<DialogBody> cuerpo = new ArrayList<>(List.of(new PlainMessage(Component.literal("\n\n").append(Texto.logoMenor()), 320)));
		if (aviso != null) {
			cuerpo.add(texto(aviso));
		}
		Input clave = secreto("clave", error == null || repetir ? "Contraseña" : "&c" + error);
		abrir(
			j, saludo, false, DialogAction.WAIT_FOR_RESPONSE,
			cuerpo,
			registrado ? List.of(clave) : List.of(clave, secreto("otra", repetir ? "&c" + error : "Repite la contraseña")),
			// Los dos en la misma fila: con «Salir» abajo, en una ventana pequeña el botón principal quedaba medio tapado.
			List.of(boton(registrado ? "&f&lEntrar" : "&f&lCrear cuenta y entrar", null, 160, propia(ENTRAR)), boton("Salir", null, 60, propia(SALIR))), null, 2
		);
	}

	static void bienvenida(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>(List.of(
			// Solo se cierra: la línea de arriba ya señala el camino (Recorrido.saludo).
			principal(boton("chest", "&d&lConocer a Ivy", "&7Sigue la flecha hasta ella: está en esta plaza", 210, null)),
			boton("compass", "&6&lIr por libre", "&7Tu pasaporte te espera en «Mi perfil»", 210, orden("/pasaporte libre"))
		));
		if (Invitados.puedeDecirlo(j.getUUID())) {
			botones.add(boton("player_head", "&fMe ha invitado un amigo", "&7Ganaréis un premio los dos", 210, orden(Invitados.DECIR)));
		}
		if (Modpack.de(j) == Modpack.Estado.NO) {
			botones.add(boton("", null, 2, null)); // Las ventanas no admiten huecos entre botones. Este mide lo que los dos bordes transparentes de su textura: no se ve.
			botones.add(new ActionButton(
				new CommonButtonData(Marca.poner(Component.empty(), "imagen=corona").append(Texto.destello(1)).append("  ").append(Texto.de("&e&lDescargar launcher o modpack")).append(Texto.corona()).append("  ").append(Texto.destello(2)), Optional.of(Texto.de(LAUNCHER)), 250),
				Optional.of(new CustomAll(MODPACK, Optional.of(deBienvenida())))
			));
			botones.add(boton("", null, 2, null)); // Y otro debajo: la ventana recorta lo que sobresale del último botón, y el resplandor sobresale.
		}
		abrir(
			j, "&l¡Te damos la bienvenida!", true, DialogAction.CLOSE,
			cuerpo("&fIvy te espera en la plaza con un regalo y tu &bpasaporte&f:\n&fdoce planes para conocer la ciudad y ganar monedas."), List.of(),
			botones, null, 1
		);
	}

	private static CompoundTag deBienvenida() {
		CompoundTag t = new CompoundTag();
		t.putBoolean("bienvenida", true);
		return t;
	}

	/** El logotipo de CalvosCraft Launcher. */
	private static ItemStack launcher() {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "launcher"));
		return i;
	}

	static DialogBody ficha(ItemStack dibujo, String t) {
		return new ItemBody(ItemStackTemplate.fromNonEmptyStack(dibujo), Optional.of(new PlainMessage(Texto.de(t), 230)), false, false, 16, 16);
	}

	/** A quien juega sin nuestros mods: qué se pierde y las dos formas de tenerlo. Si viene de la bienvenida, vuelve a ella. */
	static void sinModpack(ServerPlayer j, boolean bienvenida) {
		Parcelas.cambiar(j.getUUID(), c -> c.sinModpack = true);
		Necesita.ofrecido(j);
		abrir(
			j, SIN_MODPACK, true, DialogAction.CLOSE,
			List.of(
				texto("&fInstala nuestros mods y tendrás\n&bchat de voz&f, &bmapa&f, &bgestos &fy &bmejor rendimiento&f."),
				ficha(launcher(), "&eCalvosCraft Launcher &a(recomendado)\n&fInstala, actualiza e inicia sesión por ti."),
				ficha(new ItemStack(Items.CHEST), "&eModpack\n&fPara otros lanzadores. Requiere actualización manual.")
			),
			List.of(),
			descargas(), bienvenida ? boton("Volver", null, 100, propia(BIENVENIDA)) : boton("Ahora no", null, 100, null), 2
		);
	}

	private static List<ActionButton> descargas() {
		return List.of(
			principal(boton("&a&lDescargar el launcher", "&7Abre minecraft.calvos.gg", 150, enlace(CalvosEnlaces.LAUNCHER))),
			boton("&fInstalar el modpack", "&7Abre minecraft.calvos.gg", 150, enlace(CalvosEnlaces.OTROS_LANZADORES))
		);
	}

	/** Lo que se pierde sin nuestros mods al usar una función, con su foto. Cuándo sale lo decide {@link Necesita}. */
	static void necesita(ServerPlayer j, Necesita.Experiencia e, String trae, String orden) {
		Necesita.ofrecido(j);
		List<DialogBody> cuerpo = new ArrayList<>();
		if (VentanaDibujada.usa(j)) {
			cuerpo.add(new PlainMessage(Marca.poner(Component.empty(), "foto=" + e.clave()), 320));
		}
		cuerpo.add(texto("&f" + trae + "\n&7Juega con &eCalvosCraft Launcher&7, que instala los mods por ti, o con el modpack."));
		abrir(
			j, e.titulo, true, DialogAction.CLOSE, cuerpo, List.of(), descargas(),
			orden == null ? boton("Ahora no", null, 150, null) : boton("Continuar", null, 150, orden(orden)), 2
		);
	}

	/** A quien lleva un modpack viejo sin el launcher: tiene que instalar el nuevo a mano. */
	static void versionNueva(ServerPlayer j) {
		abrir(
			j, VERSION_NUEVA, true, DialogAction.CLOSE,
			List.of(
				texto("&fActualiza el modpack para ver bien los menús y las novedades."),
				texto("&fDescárgalo, cierra Minecraft e instálalo como la primera vez."),
				ficha(launcher(), "&fUsa &eCalvosCraft Launcher&f para actualizar automáticamente")
			),
			List.of(),
			List.of(principal(boton("&a&lDescargar", "&7Abre minecraft.calvos.gg", 150, enlace(CalvosEnlaces.OTROS_LANZADORES))), boton("Más tarde", null, 150, null)), null, 2
		);
	}

	static void ayuda(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>(List.of(
			// Primero, en grande, lo que más ayuda. Todo lo demás está en «Mi perfil»: aquí solo va lo de quien no sabe por dónde seguir.
			principal(boton("writable_book", "Pregunta a Ivy", "&7Resuelve cualquier duda", CORTO, propia(IVY))),
			boton("book", "Mi perfil", "&7Progreso, parcelas y ajustes", CORTO, orden("/perfil")),
			boton("goat_horn", "Novedades", "&7Qué ha cambiado", CORTO, orden("/novedades"))
		));
		switch (Acceso.conLauncher(j) ? Modpack.Estado.AL_DIA : Modpack.de(j)) { // El launcher lo actualiza solo.
			case VIEJO -> botones.add(con(boton("&aActualizar", "&7Modpack nuevo", CORTO, enlace(CalvosEnlaces.OTROS_LANZADORES)), "imagen=corona"));
			case NO -> botones.add(con(boton("&aLauncher", LAUNCHER, CORTO, propia(MODPACK)), "imagen=corona"));
			default -> {
			}
		}
		botones.addAll(grupo("Primeros pasos", List.of(
			boton("grass_block", "Mis parcelas", "&7La primera es gratis", CORTO, orden("/parcela lista")),
			boton("gold_ingot", "Ganar monedas", "&7Todas las formas de conseguirlas", CORTO, orden("/monedas ganar")),
			boton("filled_map", "Misiones", "&7/misiones · Historias de los vecinos, con premio", CORTO, orden("/misiones")),
			boton("compass", "Descubre lugares", "&7/descubrir · Lugares de la ciudad, con premio", CORTO, orden("/descubrir"))
		)));
		botones.addAll(grupo("Si te pierdes", List.of(
			boton("bell", "Ir a la plaza", "&7/ciudad", CORTO, orden("/ciudad")),
			boton("red_bed", "Volver a casa", "&7/casa · Vuelve al lugar guardado", CORTO, orden("/casa")),
			boton("recovery_compass", "Mi tumba", "&7/tumba · Dónde está y qué guarda", CORTO, orden("/tumba")),
			boton("ender_pearl", "Ir con alguien", "&7/ir · Reúnete con otro jugador", CORTO, orden("/ir"))
		)));
		botones.add(boton("lead", "Java y Bedrock", "&7/vincular · La misma partida en los dos", CORTO, orden("/vincular")));
		botones.add(con(boton("&fDiscord", "&7/discord · " + (Vinculos.premioPendiente(j.getUUID()) ? "Vincula tu cuenta y recibe ¤" + Vinculos.PREMIO : "Nuestro servidor y tus avisos"), CORTO, orden("/discord")), "imagen=discord"));
		if (Administracion.puede(j)) {
			botones.add(boton("command_block", "Administración", "&7/admin · Solo administradores", CORTO, Administracion.orden("/admin")));
		}
		abrir(
			j, "&l¿Qué quieres hacer?", true, DialogAction.CLOSE,
			List.of(saldo(j)), List.of(), botones, boton("Cerrar", null, CORTO, null), 2
		);
	}

	static void ganar(ServerPlayer j) {
		List<List<MutableComponent>> vias = new ArrayList<>(List.of(
			via("Regalo de Ivy", "50 a 110", "Cada día. El séptimo seguido, 310"),
			via("Encargo de Ivy", String.valueOf(Encargos.PAGA), "Uno al día"),
			via("Misiones semanales", String.valueOf((Semana.TAREAS - 1) * Semana.PAGA + Semana.PAGA_SERVIDOR + Semana.EXTRA), "Por las cinco. Están en /perfil"),
			via("Juegos del Calvo", "Hasta " + Juegos.PAGA_ESBIRROS, "Por partida. Vota en /juegos"),
			via(Contrarreloj.NOMBRE, Contrarreloj.Medalla.BRONCE.paga + " a " + Contrarreloj.Medalla.ORO.paga, "Por cada medalla. Escribe /contrarreloj"),
			via("Eventos", "Hasta " + Torneo.total(0), "Torneo, asalto, caza y concurso. Están en /juegos"),
			via("Misiones", "40 a 100", "Por capítulo, con los vecinos"),
			via("Recados", Recados.PAGA + " a " + Recados.PAGA_LARGO, "Dos al día. Están en /misiones recados"),
			via("Lugares de la ciudad", String.valueOf(Descubre.PAGA), "Por cada uno. Están en /descubrir"),
			via("Lugares del mundo", Explora.SITIO + " a 200", "Están en /descubrir mundo"),
			via("Cabecillas", "20 a 40", "Criaturas con nombre propio"),
			via("Mapas del tesoro", Tesoros.PAGA + " a " + Tesoros.paga(Tesoros.MUCHOS), "Uno al día. Los llevan algunos cabecillas"),
			via("Construir", String.valueOf(Jornal.PAGA), "Al día, en tu parcela o en la de un amigo"),
			via(JefeMazmorra.MOTIVO, String.valueOf(JefeMazmorra.PAGA), "Uno al día, en la última planta"),
			via("Globo de carga", "Hasta " + Carga.PREMIO, "Vence a los guardias. Búscalo con /globo"),
			via("Progresos", "20 a 150", "Por cada progreso de Minecraft"),
			via("Mercado", "Variable", "Vende a Candela o a otros jugadores")
		));
		if (Vinculos.premioPendiente(j.getUUID())) {
			vias.addFirst(via("Vincular Discord", String.valueOf(Vinculos.PREMIO), "Una sola vez. Escribe /discord"));
		}
		abrir(
			j, "&lCómo conseguir monedas", true, DialogAction.CLOSE,
			// En Bedrock, las tablas no llevan los nombres de las columnas.
			Formularios.usa(j) ? List.of(saldo(j), texto("&fCuántas monedas da cada actividad y dónde se consiguen:"), tabla("", vias)) : List.of(saldo(j), tabla("Cómo:150,Cuánto:120,Dónde", vias)),
			List.of(),
			List.of(boton("filled_map", "&6Misiones", "&7Historias de los vecinos", 100, orden("/misiones")), boton("emerald", "&aIr al Mercado", "&7Una flecha te guía", 100, orden("/mercado")), boton("gold_ingot", "&eMis monedas", "&7Compras y estatuas", 100, orden("/monedas"))),
			boton("Volver", null, 100, orden("/monedas")), 3
		);
	}

	private static List<MutableComponent> via(String como, String cuanto, String donde) {
		return List.of(Texto.de("&f" + como), Texto.de("&e" + cuanto), Texto.de("&7" + donde));
	}

	/** Por cuánto se pone a la venta algo en el mercado. */
	static void precio(ServerPlayer j, ItemStack que, String error) {
		abrir(
			j, "&lPoner en venta", true, DialogAction.CLOSE,
			List.of(
				new ItemBody(ItemStackTemplate.fromNonEmptyStack(que), Optional.of(new PlainMessage(Component.empty().append(que.getHoverName()).append(que.getCount() > 1 ? " ×" + que.getCount() : ""), 130)), true, true, 16, 16),
				texto(error != null ? "&c" + error : "&fPrecio del lote completo" + (Antiguedad.cumple(j.getUUID()) ? "" : ", de hasta &e¤" + Puestos.maximo(j) + "&f") + ". Comisión del Mercado: " + Puestos.COMISION + " %.")
			),
			List.of(campo("precio", "Monedas")), List.of(boton("&a&lPoner en venta", null, 220, plantilla("mercado precio $(precio)"))), boton("Cancelar", null, 100, null), 1
		);
	}

	/** Por cuánto se pone en venta una parcela, o a qué precio se cambia. */
	static void vender(ServerPlayer j, Plano.Parcela p, String error) {
		String impide = Inmobiliaria.impideVender(j, p);
		if (impide != null) {
			j.sendSystemMessage(Texto.aviso("&c" + impide));
			return;
		}
		int ahora = Parcelas.titulo(p.id()).venta, oficial = p.tamano().precio, min = Inmobiliaria.minimo(j, p.tamano()), max = Inmobiliaria.maximo(j, p.tamano());
		boolean fijo = min == max;
		String poner = ahora > 0 ? "&a&lCambiar el precio" : "&a&lPoner en venta";
		List<ActionButton> botones = new ArrayList<>(List.of(fijo ? boton(poner, null, 220, orden("/inmobiliaria vender " + p.id() + " " + max)) : boton(poner, null, 220, plantilla("inmobiliaria vender " + p.id() + " $(precio)"))));
		if (ahora > 0) {
			botones.add(boton("&cRetirar de la venta", "&7Seguirá siendo tuya", 220, orden("/inmobiliaria retirar " + p.id())));
		}
		abrir(
			j, "&l" + (ahora > 0 ? "Cambiar el precio" : "Vender la parcela " + p.id()), true, DialogAction.CLOSE,
			List.of(
				texto(error != null ? "&c" + error : fijo ? "&fPor ahora solo puedes venderla por &e¤" + Texto.numero(max) + "&f, el precio de la ciudad." : "&fElige un precio entre &e¤" + Texto.numero(min) + " &fy &e¤" + Texto.numero(max) + "&f. "
					+ (ahora > 0 ? "Ahora pides &e¤" + Texto.numero(ahora) + "&f." : "La ciudad cobra &e¤" + Texto.numero(oficial) + " &fpor una " + p.tamano().nombre + ".")),
				texto("&fRecibirás el " + (100 - Inmobiliaria.COMISION) + " % cuando alguien la compre. Hasta entonces sigue siendo tuya y puedes retirarla de la venta.\n&cAl venderse se eliminará todo su contenido&f, incluidos los cofres.")
			),
			fijo ? List.of() : List.of(campo("precio", "Monedas", 12)),
			botones,
			boton("Cancelar", null, 100, null), 1
		);
	}

	/** Ivy responde en el chat: aquí solo se escribe la pregunta. */
	static void ivy(ServerPlayer j) {
		abrir(
			j, "&lPregunta a Ivy", true, DialogAction.CLOSE,
			List.of(texto("&fResuelve cualquier duda sobre el servidor.\n&fSu respuesta será visible para todos en el chat.\n&7Por ejemplo: ¿cómo añado a un amigo?")),
			List.of(campo("pregunta", "Tu pregunta", IvyChat.LARGO)), List.of(boton("&d&lPreguntar", "&7También con &e/ivy &7y tu pregunta, o al mencionarla en el chat", 220, propia(IVY))), boton("Cerrar", null, 100, null), 1
		);
	}

	/** Los jugadores conectados, los más cercanos primero, sin los administradores ocultos. */
	static List<String> conectados(ServerPlayer j) {
		return CalvosCraft.servidor().getPlayerList().getPlayers().stream()
			.filter(p -> p != j && Sesion.iniciada(p) && p.broadcastToPlayer(j))
			.sorted(Comparator.comparingDouble(p -> p.level() == j.level() ? p.distanceToSqr(j) : Double.MAX_VALUE)).map(p -> p.getGameProfile().name()).toList();
	}

	/** Para viajar con otro jugador sin recordar cómo se escribe. */
	static void reunirse(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>();
		for (String p : conectados(j).stream().limit(CERCANOS).toList()) {
			botones.add(deJugador(p, "&aIr con &f" + p, "&7/ir " + p, 150, orden("/ir " + p)));
			botones.add(deJugador(p, "&bTraer a &f" + p, "&7/traer " + p, 150, orden("/traer " + p)));
		}
		boolean solo = botones.isEmpty();
		if (solo) {
			botones.add(boton("Cerrar", null, 120, null));
		}
		abrir(
			j, "&lIr con alguien", true, DialogAction.CLOSE,
			List.of(texto(solo ? "&fNo hay nadie más en línea en este momento." : "&fLa otra persona debe aceptar tu petición de teletransporte.")), List.of(), botones,
			solo ? null : boton("Cerrar", null, 100, null), solo ? 1 : 2
		);
	}

	static void skin(ServerPlayer j) {
		abrir(
			j, "&lSkin", true, DialogAction.CLOSE, List.of(texto("&fEscribe el nombre de una cuenta oficial de Minecraft y usarás su skin.")), List.of(campo("nombre", "Nombre de la cuenta", 16)),
			List.of(boton("&a&lUsar esta skin", "&7También con &e/skin &7y el nombre", 220, plantilla("skin $(nombre)")), boton("&eRecuperar la original", "&7/skin quitar", 220, orden("/skin quitar"))),
			boton("Cerrar", null, 100, null), 1
		);
	}

	static void contrasena(ServerPlayer j, String error) {
		abrir(
			j, "&lCambiar la contraseña", true, DialogAction.CLOSE, List.of(texto(error != null ? "&c" + error : "&fNo se la digas a nadie.")),
			List.of(secreto("actual", "Contraseña actual"), secreto("nueva", "Contraseña nueva"), secreto("otra", "Repite la contraseña nueva")),
			List.of(boton("&a&lCambiar", null, 220, propia(CLAVE))), boton("Cancelar", null, 100, null), 1
		);
	}

	private static String tienes(ServerPlayer j) {
		return "&fTienes &e¤" + Texto.numero(Parcelas.cuenta(j.getUUID()).monedas) + "&f.";
	}

	static DialogBody saldo(ServerPlayer j) {
		return saldo(j, "Tiradas gratis", Parcelas.cuenta(j.getUUID()).fichas, "calvomatica");
	}

	/** Las monedas y, al lado, otra cuenta con su foto, si no está a cero. */
	static DialogBody saldo(ServerPlayer j, String que, int cuantas, String foto) {
		Cifra monedas = new Cifra("Monedas", Texto.numero(Parcelas.cuenta(j.getUUID()).monedas));
		return cuantas > 0 ? cifras(monedas, new Cifra(que, String.valueOf(cuantas)).con(foto)) : cifras(monedas);
	}

	static String medida(Plano.Tamano t) {
		return Plano.PARCELAS.stream().filter(p -> p.tamano() == t).findFirst().map(p -> p.lado() + "×" + p.lado()).orElse("");
	}

	/** Las que tiene, y la siguiente que puede conseguir. */
	static void parcelas(ServerPlayer j) {
		Plano.Tamano falta = Parcelas.siguiente(j.getUUID());
		List<ActionButton> botones = new ArrayList<>(), otras = new ArrayList<>();
		List<ActionButton> mias = Parcelas.de(j.getUUID()).stream()
			.map(p -> boton("grass_block", "&aParcela " + p.id() + " &7· " + p.tamano().nombre, "&7Ir a ella. Mide " + p.lado() + "×" + p.lado(), 230, orden("/parcela visitar " + p.id()))).toList();
		List<DialogBody> cuerpo = new ArrayList<>();
		if (falta != null) {
			int tengo = Parcelas.cuenta(j.getUUID()).monedas;
			cuerpo.add(cifras(
				new Cifra(mias.isEmpty() ? "Tu primera parcela" : "Tu siguiente parcela", Administracion.mayuscula(falta.nombre)).con("parcela"), new Cifra("Tamaño", medida(falta)), new Cifra("Precio", falta.precio == 0 ? "Gratis" : "¤" + Texto.numero(falta.precio))
			));
			if (tengo < falta.precio) {
				cuerpo.add(barra(tengo, falta.precio, "&fTienes &e¤" + Texto.numero(tengo) + "&f. Te faltan &e¤" + Texto.numero(falta.precio - tengo) + "&f."));
			} else {
				botones.add(principal(boton("oak_sign", "&e&lElegir mi parcela " + falta.nombre, "&7Quedan " + Parcelas.libres(falta) + " libres", 230, orden("/parcela libres"))));
			}
		} else {
			cuerpo.add(texto("&fYa tienes las tres parcelas."));
		}
		if (!mias.isEmpty()) {
			otras.add(boton("player_head", "&bPermisos", "&7Quién puede construir contigo", 230, orden(Permisos.ABRIR)));
		}
		otras.add(boton("nether_star", "&6Concurso", "&7Tema de esta semana: " + Concurso.tema(), 230, orden("/concurso")));
		int hay = Inmobiliaria.enVenta(null).size();
		otras.add(boton("oak_hanging_sign", "&6Inmobiliaria", "&7" + (hay == 0 ? "" : hay + " en venta. ") + (Mostrador.aMano(j, "inmobiliaria") ? "Compra parcelas a otros jugadores o vende la tuya" : "Te indica el camino hasta Amparo, en la plaza"), 230, orden("/inmobiliaria")));
		if (mias.isEmpty()) {
			botones.addAll(otras);
		} else {
			botones.addAll(grupo("Ir a tus parcelas", mias));
			botones.addAll(grupo("Más opciones", otras));
		}
		abrir(j, "&lMis parcelas", true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", null, 100, null), 1);
	}

	/** Unas cuantas del tamaño que toca, de la más céntrica a la más apartada, para ir a verlas antes de decidir. */
	static void libres(ServerPlayer j) {
		Plano.Tamano t = Parcelas.siguiente(j.getUUID());
		if (t == null) {
			parcelas(j);
			return;
		}
		List<ActionButton> botones = new ArrayList<>();
		Plano.PARCELAS.stream().filter(p -> p.tamano() == t && Parcelas.libre(p)).sorted(Comparator.comparingDouble(p -> p.umbral().distSqr(Plano.SPAWN))).limit(12).forEach(p -> {
			botones.add(boton("&fNº " + p.id() + " &7· a " + Vecindad.plaza(p) + " m", "&7" + Inmobiliaria.Zona.de(p).nombre + ". " + Vecindad.de(p, j.getUUID()).frase(), 110, orden("/parcela visitar " + p.id())));
		});
		abrir(
			j, "&lElegir parcela " + t.nombre, true, DialogAction.CLOSE,
			List.of(texto(botones.isEmpty() ? "&cNo quedan parcelas libres de este tamaño." : (Parcelas.libres(t) > botones.size() ? "&fEstas son las " + botones.size() + " más cercanas a la plaza. " : "") + "&fVisítalas. Para reclamar una, abre el baúl morado de su entrada.")),
			List.of(), botones.isEmpty() ? List.of(boton("Volver", null, 110, orden("/parcela lista"))) : botones, boton("Volver", null, 100, orden("/parcela lista")), 3
		);
	}

	/** Lo que se gestiona en la entrada de una parcela, al hacer clic en su placa. También sale en su baúl si no puede construir en ella. */
	static void parcela(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		String que = "";
		DialogBody ahorro = null;
		List<Cifra> datos = new ArrayList<>(List.of(new Cifra(t == null || !t.dueno.equals(j.getUUID()) ? "Tamaño, con sótano" : "Tamaño", p.lado() + "×" + p.lado()), new Cifra("Tipo", Administracion.mayuscula(p.tamano().nombre))));
		List<ActionButton> botones = new ArrayList<>();
		if (t == null) {
			String pega = Parcelas.pega(j.getUUID(), p);
			if (pega == null) {
				botones.add(principal(boton(p.tamano().precio == 0 ? "&a&lReclamar esta parcela" : Compras.rotulo("&a&lReclamar", p.tamano().precio), null, 220, orden("/parcela reclamar " + p.id()))));
			}
			int precio = p.tamano().precio, tengo = Parcelas.cuenta(j.getUUID()).monedas;
			datos.add(new Cifra("Precio", precio == 0 ? "Gratis" : "¤" + Texto.numero(precio)));
			if (pega != null && Parcelas.libre(p) && Parcelas.turno(j.getUUID(), p.tamano()) == null) {
				// Le toca y solo le faltan monedas: cuánto lleva y cómo conseguir el resto.
				ahorro = barra(tengo, precio, "&fTienes &e¤" + Texto.numero(tengo) + "&f. Te faltan &e¤" + Texto.numero(precio - tengo) + "&f.");
				botones.add(principal(boton("gold_ingot", "Conseguir monedas", "&7Todas las formas de ganarlas", 150, orden("/monedas ganar"))));
				botones.add(boton("oak_sign", "Otras parcelas libres", "&7Las más cercanas a la plaza", 150, orden("/parcela libres")));
			} else if (pega != null) {
				que += "\n" + pega;
				botones.add(boton("grass_block", "Mis parcelas", "&7Las que tienes y la siguiente", 220, orden("/parcela lista")));
			} else if (precio > 0) {
				que += "\n" + tienes(j);
			}
		} else if (t.dueno.equals(j.getUUID())) {
			datos.addFirst(new Cifra("Dueño", Parcelas.nombre(t.dueno), true));
			if (t.porVaciar) {
				que += "\n&fEstamos retirando su contenido: podrás construir enseguida.";
			} else if (t.venta > 0) {
				que += "\n&fEstá en venta por &e¤" + Texto.numero(t.venta) + "&f.";
			}
			botones.add(boton("grass_block", "&aMis parcelas", "&7Ve a otra o consigue la siguiente", 220, orden("/parcela lista")));
			botones.add(boton("oak_fence_gate", "&dCambiar la entrada", "&7Elige el pórtico de tus parcelas", 220, orden("/perfil entradas")));
			botones.add(boton("red_bed", "&dMuebles", "&7Gratis en el modo creativo", 220, orden("/muebles")));
			botones.add(boton("calvoscraft:expositor/vitrina", "&dExponer objetos", "&7Luce tus armas, instrumentos y juguetes", 220, orden("/exponer")));
			botones.add(boton("item_frame", "&dTus fotos", "&7Cuelga aquí las del fotomatón", 220, orden("/parcela fotos")));
			botones.add(boton("firefly_bush", "&dAmbiente", "&7Noche, nieve o pétalos para quien entre", 220, orden("/parcela ambiente")));
			if (p.tamano() != Plano.Tamano.PEQUENA && !t.porVaciar) {
				botones.add(t.venta > 0 ? boton("oak_hanging_sign", "&6Gestionar la venta", "&7Cambia el precio o retírala de la venta", 220, orden("/inmobiliaria ver " + p.id()))
					: boton("oak_hanging_sign", "&6Poner en venta", "&7Véndela a otro jugador por monedas", 220, orden("/inmobiliaria vender " + p.id())));
			}
			if (!t.porVaciar) {
				botones.add(boton("iron_shovel", "&cRestaurar parcela", "&7Elimina su contenido y conserva la parcela", 220, orden("/parcela restaurar " + p.id())));
			}
			botones.add(boton("barrier", "&cDejar esta parcela", "&7Elimina todo su contenido. Requiere confirmación", 220, orden("/parcela dejar " + p.id())));
			botones = new ArrayList<>(grupo("Tu parcela", botones));
			botones.addAll(0, grupo("Construyen contigo", Permisos.enParcela(j, p.id())));
		} else {
			ActionButton voto = MenuConcurso.voto(j, p, 220);
			if (voto != null) {
				botones.add(voto);
			}
			ActionButton gusta = MenuPaseo.gusta(j, p, 220);
			if (gusta != null) {
				botones.add(gusta);
			}
			datos.addFirst(new Cifra("Dueño", Parcelas.nombre(t.dueno), true));
			if (Parcelas.puede(p.id(), j.getUUID())) {
				que += "\n&fPuedes construir aquí. Abre el &ebaúl morado&f.";
				botones.add(boton("red_bed", "&dMuebles", "&7Gratis en el modo creativo", 220, orden("/muebles")));
				botones.add(boton("item_frame", "&dTus fotos", "&7Cuelga aquí las del fotomatón", 220, orden("/parcela fotos")));
			}
			if (t.venta > 0) {
				que += "\n&fEstá en venta por &e¤" + Texto.numero(t.venta) + "&f.";
				botones.add(boton("oak_hanging_sign", "&a&lVer la oferta", Mostrador.aMano(j, "inmobiliaria") ? "&7Consulta sus datos y cómprala" : "&7Te indica el camino hasta la Inmobiliaria", 220, orden("/inmobiliaria ver " + p.id())));
			}
		}
		if (Paseo.aCuantos(p) != null) {
			que += "\n&fGusta a &e" + Paseo.aCuantos(p) + "&f.";
		}
		if (Concurso.laureadas().contains(p.id())) {
			que += "\n&6Obra de la semana&f. Tema: " + Concurso.temaUltimo() + ".";
		}
		Vecindad v = Vecindad.de(p, j.getUUID());
		List<DialogBody> cuerpo = new ArrayList<>(List.of(cifras(datos.toArray(Cifra[]::new)), cifras(
			new Cifra("Barrio", Inmobiliaria.Zona.de(p).nombre.replace("Barrio ", "").replace("de las", "Las")), new Cifra("Zona", v.zona()), new Cifra("A la plaza", Vecindad.plaza(p) + " m")
		)));
		if (t == null || t.venta > 0 && !t.dueno.equals(j.getUUID())) {
			cuerpo.add(texto(v.detalle()));
		}
		if (ahorro != null) {
			cuerpo.add(ahorro);
		}
		if (!que.isBlank()) {
			cuerpo.add(texto(que.strip()));
		}
		if (botones.isEmpty()) {
			botones.add(boton("Cerrar", null, 120, null));
			abrir(j, "&lParcela " + p.id(), true, DialogAction.CLOSE, cuerpo, List.of(), botones, null, 1);
		} else {
			abrir(j, "&lParcela " + p.id(), true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", null, 100, null), ahorro != null ? 2 : 1);
		}
	}

	static void dejar(ServerPlayer j, Plano.Parcela p) {
		boolean seVende = p.tamano() != Plano.Tamano.PEQUENA && Parcelas.titulo(p.id()).venta == 0 && !Parcelas.titulo(p.id()).porVaciar;
		List<ActionButton> botones = new ArrayList<>(List.of(boton("&fNo, conservarla", null, 220, null)));
		if (seVende) {
			botones.add(boton("&6Mejor ponerla en venta", "&7Recibirás monedas cuando otro jugador la compre", 220, orden("/inmobiliaria vender " + p.id())));
		}
		botones.add(boton("&cSí, borrarla", null, 220, orden("/parcela dejar " + p.id() + " confirmar")));
		abrir(
			j, "&c&l¿Seguro que quieres dejar la parcela " + p.id() + "?", true, DialogAction.CLOSE,
			List.of(texto("&fSe eliminará &ctodo su contenido&f, incluidos los cofres.\nNo se puede deshacer y las monedas no se devuelven." + (Parcelas.sinReclamos(j.getUUID()) && p.tamano().precio == 0 ? "\n&eHoy ya no podrás reclamar otra parcela gratuita: tendrás que esperar a mañana." : ""))), List.of(),
			botones, null, 1
		);
	}

	static void calvas(ServerPlayer j) {
		abrir(
			j, "&6&lClasificación de combates", true, DialogAction.CLOSE,
			List.of(texto("&fCombates ganados a otros jugadores."), podio(j, "Victorias", Parcelas.topCalvas())), List.of(),
			List.of(
				discreto(boton("target", "Se busca", "&7Recompensas por ganar a otros", 100, orden("/sebusca"))),
				discreto(boton("tnt", "Juegos", "&7Los puntos de la semana", 100, orden("/juegos clasificacion")))
			), boton("Cerrar", null, 100, null), 3
		);
	}
}
