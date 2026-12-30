package gg.calvos.craft.juego;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Plano;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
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
	static final Identifier AMIGO = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "amigo");
	static final Identifier BAUL = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "baul");
	static final Identifier CLAVE = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "clave");
	static final Identifier IVY = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ivy");
	/** Abre la ventana que ofrece el launcher o el modpack. */
	static final Identifier MODPACK = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "modpack");
	static final Identifier BIENVENIDA = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "bienvenida");
	static final String SIN_MODPACK = "Aprovecha todo CalvosCraft";
	static final String VERSION_NUEVA = "Nueva versión del modpack";
	/** Cuántos de los que están conectados se ofrecen en la ventana de amigos. */
	private static final int CERCANOS = 6;
	private static final String LAUNCHER = "&7Voz, mapa, gestos e inicio de sesión automático. Es opcional";

	private Ventanas() {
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
		return new Input(clave, new TextInput(220, Texto.de(nombre), true, "", largo, Optional.empty()));
	}

	static ActionButton boton(String nombre, String ayuda, int ancho, Action accion) {
		return new ActionButton(new CommonButtonData(Texto.de(nombre), Optional.ofNullable(ayuda).map(Texto::de), ancho), Optional.ofNullable(accion));
	}

	/** Con un objeto que lo representa, para quien lleva el modpack: uno del juego («tnt») o uno nuestro («calvoscraft:premio_monedas»). */
	static ActionButton boton(String icono, String nombre, String ayuda, int ancho, Action accion) {
		return new ActionButton(new CommonButtonData(Marca.poner(Texto.de(nombre), "icono=" + icono), Optional.ofNullable(ayuda).map(Texto::de), ancho), Optional.ofNullable(accion));
	}

	/** El mismo botón con una marca más: anterior, siguiente, volver... */
	static ActionButton con(ActionButton b, String marca) {
		return new ActionButton(new CommonButtonData(Marca.poner(b.button().label().copy(), marca), b.button().tooltip(), b.button().width()), b.action());
	}

	/** Con la cara de un jugador delante. */
	static ActionButton deJugador(String quien, String nombre, String ayuda, int ancho, Action accion) {
		return con(boton(nombre, ayuda, ancho, accion), "cara=" + quien);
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

	/** Una celda con el nombre de un jugador, precedido de su cara. */
	static MutableComponent jugador(String nombre) {
		return Marca.poner(Texto.de("&e" + nombre), "celda;cara");
	}

	/** Un dato suelto: qué es y cuánto. */
	record Cifra(String que, String cuanto, boolean cara) {
		Cifra(String que, String cuanto) {
			this(que, cuanto, false);
		}
	}

	static DialogBody cifras(Cifra... todas) {
		MutableComponent t = Component.empty();
		for (Cifra c : todas) {
			if (!t.getSiblings().isEmpty()) {
				t.append("\n");
			}
			t.append(Marca.poner(Component.empty().append(Texto.de("&f" + c.que + ": ")).append(Texto.de("&e" + c.cuanto)), c.cara ? "cifra;cara" : "cifra"));
		}
		return new PlainMessage(Marca.poner(t, "cifras"), 320);
	}

	static Action orden(String comando) {
		return new StaticAction(new ClickEvent.RunCommand(comando));
	}

	private static Action enlace(String url) {
		return new StaticAction(new ClickEvent.OpenUrl(URI.create(url)));
	}

	private static Action propia(Identifier id) {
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
		if (salida != null && salida.button().label().getString().equals("Volver")) {
			salida = con(salida, "volver"); // Una flecha a la izquierda, y no el aspa de cerrar.
		}
		String figura = Titulos.de(titulo.getString());
		if (figura != null) {
			titulo = Marca.poner(titulo.copy(), "figura=" + figura);
		}
		if (Formularios.usa(j)) {
			Formularios.ventana(j, titulo, cerrable, cuerpo, campos, botones, salida);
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
			// Solo se cierra: la línea de arriba ya señala el camino (Seguimiento.guia).
			principal(boton("chest", "&d&lConocer a Ivy", "&7Sigue la flecha hasta ella: está en esta plaza", 210, null)),
			boton("spyglass", "&6&lExplorar el mundo", "&7Un lugar aleatorio · Hay combates entre jugadores", 210, orden("/salvaje"))
		));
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
			cuerpo("&fIvy te espera en la plaza con un regalo.\n&fDespués, te dará tu parcela &agratuita&f."), List.of(),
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

	private static DialogBody ficha(ItemStack dibujo, String t) {
		return new ItemBody(ItemStackTemplate.fromNonEmptyStack(dibujo), Optional.of(new PlainMessage(Texto.de(t), 230)), false, false, 16, 16);
	}

	/** A quien juega sin nuestros mods: qué se pierde y las dos formas de tenerlo. Si viene de la bienvenida, vuelve a ella. */
	static void sinModpack(ServerPlayer j, boolean bienvenida) {
		Parcelas.cambiar(j.getUUID(), c -> c.sinModpack = true);
		abrir(
			j, SIN_MODPACK, true, DialogAction.CLOSE,
			List.of(
				texto("&fInstala nuestros mods y tendrás\n&bchat de voz&f, &bmapa&f, &bgestos &fy &bmejor rendimiento&f."),
				ficha(launcher(), "&eCalvosCraft Launcher &a(recomendado)\n&fInstala, actualiza e inicia sesión por ti."),
				ficha(new ItemStack(Items.CHEST), "&eModpack\n&fPara otros lanzadores. Se actualiza a mano.")
			),
			List.of(),
			List.of(
				principal(boton("&a&lDescargar el launcher", "&7Se abre minecraft.calvos.gg", 150, enlace(CalvosEnlaces.LAUNCHER))),
				boton("&fInstalar el modpack", "&7Se abre minecraft.calvos.gg", 150, enlace(CalvosEnlaces.OTROS_LANZADORES))
			),
			bienvenida ? boton("Volver", null, 100, propia(BIENVENIDA)) : boton("Ahora no", null, 100, null), 2
		);
	}

	/** A quien lleva un modpack viejo sin el launcher: tiene que instalar el nuevo a mano. */
	static void versionNueva(ServerPlayer j) {
		abrir(
			j, VERSION_NUEVA, true, DialogAction.CLOSE,
			List.of(
				texto("&fActualiza el modpack para ver bien los menús y las novedades."),
				texto("&fDescárgalo, cierra Minecraft e instálalo como la primera vez."),
				ficha(launcher(), "&fUsa &eCalvosCraft Launcher&f y olvídate de actualizaciones")
			),
			List.of(),
			List.of(principal(boton("&a&lDescargar", "&7Se abre minecraft.calvos.gg", 150, enlace(CalvosEnlaces.OTROS_LANZADORES))), boton("Más tarde", null, 150, null)), null, 2
		);
	}

	static void ayuda(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>(
			List.of(
				// De tres en tres, que es como caben en la ventana del modpack: cada fila es un tema.
				boton("writable_book", "&d&lPregunta a Ivy", "&7/ivy · Resuelve cualquier duda", 150, propia(IVY)),
				boton("book", "&dMi perfil", "&7/perfil · Tu progreso y premios", 150, orden("/perfil")),
				boton("filled_map", "&6Mis vecinos", "&7/misiones · Sus historias", 150, orden("/misiones")),
				boton("player_head", "&bAmigos", "&7/amigos · Construye con ellos", 150, propia(AMIGO)),
				boton("ender_pearl", "&bIr con alguien", "&7/ir · Reúnete con otro jugador", 150, orden("/ir")),
				boton("tnt", "&6Juegos del Calvo", "&7/juegos · Partidas cortas en grupo", 150, orden("/juegos")),
				boton("grass_block", "&aMis parcelas", "&7Visita, consigue o vende parcelas", 150, orden("/parcela lista")),
				boton("purple_shulker_box", "&aMi baúl", "&7/baul · Guarda tus objetos a salvo", 150, orden("/baul")),
				boton("gold_ingot", "&eMis monedas", "&7/monedas · Compras y estatuas", 150, orden("/monedas")),
				boton("emerald", "&eMercado", "&7/mercado · Comprar y vender", 150, orden("/mercado")),
				boton("iron_sword", "&6Armería", "&7/armeria · Armas, kits y comida", 150, orden("/armeria")),
				boton("calvoscraft:premio_tirada", "&eCalvomática", "&7Premios a cambio de monedas", 150, orden("/calvomatica")),
				boton("bell", "&bIr a la plaza", "&7/ciudad", 150, orden("/ciudad")),
				boton("compass", "&bDescubre la ciudad", "&7/descubrir · Lugares con premio", 150, orden("/descubrir")),
				boton("red_bed", "&eGuardar casa", "&7/casa guardar · Guarda este lugar", 150, orden("/casa guardar")),
				boton("oak_door", "&eVolver a casa", "&7/casa · Vuelve al lugar guardado", 150, orden("/casa")),
				boton("spyglass", "&6Mundo salvaje", "&7/salvaje · Explorar, con PvP", 150, orden("/salvaje")),
				boton("armor_stand", "&dGestos", "&7/gestos · Saluda o baila", 150, orden("/gestos")),
				boton("music_disc_cat", "&dMúsica", "&7/musica · Graba tus discos", 150, orden("/musica")),
				boton("name_tag", "&bUnir Java y Bedrock", "&7/vincular · La misma partida", 150, orden("/vincular")),
				con(boton("&fDiscord", "&7discord.gg/Calvos", 150, enlace(CalvosEnlaces.DISCORD)), "imagen=discord"),
				switch (Acceso.conLauncher(j) ? Modpack.Estado.AL_DIA : Modpack.de(j)) { // El launcher lo actualiza solo.
					case VIEJO -> con(boton("&aActualizar modpack", "&7Hay una versión nueva", 150, enlace(CalvosEnlaces.OTROS_LANZADORES)), "imagen=corona");
					case NO -> con(boton("&aCalvosCraft Launcher", LAUNCHER, 150, propia(MODPACK)), "imagen=corona");
					default -> con(boton("&fWeb", "&7calvos.gg", 150, enlace(CalvosEnlaces.WEB)), "imagen=corona");
				}
			)
		);
		ActionButton novedades = boton("goat_horn", "&bNovedades", "&7/novedades · Qué ha cambiado", 150, orden("/novedades"));
		if (Modpack.de(j) == Modpack.Estado.AL_DIA) {
			botones.set(botones.size() - 1, novedades); // En el sitio de la web: con uno más quedaría una fila suelta fuera de la vista.
		} else {
			botones.add(novedades);
		}
		if (Administracion.puede(j)) {
			botones.add(boton("command_block", "&6Administración", "&7/admin · Solo administradores", 150, Administracion.orden("/admin")));
		}
		abrir(
			j, "&l¿Qué quieres hacer?", true, DialogAction.CLOSE,
			List.of(saldo(j)), List.of(), botones, boton("Cerrar", null, 100, null), 2
		);
	}

	static void ganar(ServerPlayer j) {
		abrir(
			j, "&lCómo conseguir monedas", true, DialogAction.CLOSE,
			List.of(
				saldo(j),
				tabla("Cómo:150,Cuánto:120,Dónde", List.of(
					via("Regalo de Ivy", "50 a 110", "Cada día, en la plaza. El séptimo seguido, 310"),
					via("Encargo de Ivy", String.valueOf(Encargos.PAGA), "Uno al día"),
					via("Misiones semanales", String.valueOf(Semana.TAREAS * Semana.PAGA + Semana.EXTRA), "Por las cinco. Están en /perfil"),
					via("Misiones", "40 a 80", "Por capítulo, con los vecinos de la ciudad"),
					via("Lugares de la ciudad", String.valueOf(Descubre.PAGA), "Por cada uno que encuentres. Están en /descubrir"),
					via("Progresos", "20 a 150", "Por cada progreso de Minecraft"),
					via("Mercado", "Variable", "Vende a Candela o a otros jugadores")
				))
			),
			List.of(),
			List.of(boton("filled_map", "&6Mis vecinos", "&7Misiones disponibles", 150, orden("/misiones")), boton("emerald", "&aIr al mercado", "&7Camino hasta Candela", 150, orden("/mercado")), boton("gold_ingot", "&eMis monedas", "&7Compras y estatuas", 150, orden("/monedas"))),
			boton("Volver", null, 100, orden("/monedas")), 1
		);
	}

	private static List<MutableComponent> via(String como, String cuanto, String donde) {
		return List.of(Texto.de("&f" + como), Texto.de("&e" + cuanto), Texto.de("&7" + donde));
	}

	/** Por cuánto se pone a la venta algo en el mercado. */
	static void precio(ServerPlayer j, ItemStack que, String error) {
		abrir(
			j, "&lPoner a la venta", true, DialogAction.CLOSE,
			List.of(
				new ItemBody(ItemStackTemplate.fromNonEmptyStack(que), Optional.of(new PlainMessage(Component.empty().append(que.getHoverName()).append(que.getCount() > 1 ? " ×" + que.getCount() : ""), 130)), true, true, 16, 16),
				texto(error != null ? "&c" + error : "&fPrecio del lote completo. Comisión del mercado: " + Puestos.COMISION + " %.")
			),
			List.of(campo("precio", "Monedas")), List.of(boton("&a&lPoner a la venta", null, 220, plantilla("mercado precio $(precio)"))), boton("Cancelar", null, 100, null), 1
		);
	}

	/** Por cuánto se pone en venta una parcela, o a qué precio se cambia. */
	static void vender(ServerPlayer j, Plano.Parcela p, String error) {
		String impide = Inmobiliaria.impideVender(j, p);
		if (impide != null) {
			j.sendSystemMessage(Texto.aviso("&c" + impide));
			return;
		}
		int ahora = Parcelas.titulo(p.id()).venta, oficial = p.tamano().precio;
		abrir(
			j, "&l" + (ahora > 0 ? "Cambiar el precio" : "Vender la parcela " + p.id()), true, DialogAction.CLOSE,
			List.of(
				texto(error != null ? "&c" + error : "&fElige un precio entre &e" + Texto.numero(Inmobiliaria.minimo(j, p.tamano())) + " &fy &e" + Texto.numero(Inmobiliaria.maximo(p.tamano())) + " monedas&f. "
					+ (ahora > 0 ? "Ahora pides &e" + Texto.numero(ahora) + "&f." : "La ciudad cobra &e" + Texto.numero(oficial) + " &fpor una " + p.tamano().nombre + ".")),
				texto("&fRecibirás el " + (100 - Inmobiliaria.COMISION) + " % cuando alguien la compre. Hasta entonces sigue siendo tuya y puedes retirarla de la venta.\n&cAl venderse se eliminará todo su contenido&f, incluidos los cofres.")
			),
			List.of(campo("precio", "Monedas", 12)), List.of(boton(ahora > 0 ? "&a&lCambiar el precio" : "&a&lPoner en venta", null, 220, plantilla("inmobiliaria vender " + p.id() + " $(precio)"))),
			boton("Cancelar", null, 100, null), 1
		);
	}

	static void amigo(ServerPlayer j) {
		if (Parcelas.de(j.getUUID()).isEmpty() && !Bases.tiene(j.getUUID())) {
			abrir(
				j, "&lAmigos", true, DialogAction.CLOSE, List.of(texto("&fPara construir con tus amigos, primero necesitas una parcela. La primera es &agratuita&f.")), List.of(),
				List.of(principal(boton("&a&lReclamar mi parcela", null, 220, orden("/parcela")))), boton("Cerrar", null, 100, null), 1
			);
			return;
		}
		List<ActionButton> botones = new ArrayList<>();
		botones.add(boton("&aAñadir", null, 220, plantilla("amigos añadir $(nombre)")));
		List<String> tiene = Parcelas.amigos(j.getUUID());
		conectados(j).stream().filter(p -> !tiene.contains(p)).limit(CERCANOS)
			.forEach(p -> botones.add(deJugador(p, "&aAñadir a &f" + p, "&7Está en línea. Podrá construir contigo", 220, orden("/amigos añadir " + p))));
		for (String a : tiene) {
			botones.add(deJugador(a, "&f" + a + "  &c✕", "&7Retirar el permiso de construcción", 220, orden("/amigos quitar " + a)));
		}
		if (!tiene.isEmpty()) {
			boolean oculto = Amigos.oculto(j);
			botones.add(boton("filled_map", oculto ? "&fMostrarme en el mapa" : "&fOcultarme en el mapa", oculto ? "&7Tus amigos volverán a ver dónde estás" : "&7Tus amigos dejarán de ver dónde estás, y tú a ellos", 220, orden("/amigos mapa")));
		}
		abrir(
			j, "&lAmigos", true, DialogAction.CLOSE,
			List.of(texto("&fPueden construir y abrir cofres en tus parcelas y en tus bases, aunque no estés en línea." + (Amigos.conMapa(j) ? " Si tu amigo también te añade, os veréis en el minimapa." : "") + (tiene.isEmpty() ? "" : "\n&7Haz clic en un nombre con &c✕ &7para retirarle el permiso."))),
			List.of(campo("nombre", "Nombre del amigo")), botones, boton("Cerrar", null, 100, null), 1
		);
	}

	/** Ivy responde en el chat: aquí solo se escribe la pregunta. */
	static void ivy(ServerPlayer j) {
		abrir(
			j, "&lPregunta a Ivy", true, DialogAction.CLOSE,
			List.of(texto("&fResuelve cualquier duda sobre el servidor.\n&fResponde en el chat, a la vista de todos.\n&7Por ejemplo: ¿cómo añado a un amigo?")),
			List.of(campo("pregunta", "Tu pregunta", IvyChat.LARGO)), List.of(boton("&d&lPreguntar", "&7También con &e/ivy &7y tu pregunta, o al mencionarla en el chat", 220, propia(IVY))), boton("Cerrar", null, 100, null), 1
		);
	}

	/** Los jugadores conectados, los más cercanos primero, sin los administradores ocultos. */
	private static List<String> conectados(ServerPlayer j) {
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
		return "&fTienes &e" + Texto.numero(Parcelas.cuenta(j.getUUID()).monedas) + " monedas&f.";
	}

	static DialogBody saldo(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		Cifra monedas = new Cifra("Monedas", Texto.numero(c.monedas));
		return c.fichas > 0 ? cifras(monedas, new Cifra("Tiradas gratis", String.valueOf(c.fichas))) : cifras(monedas);
	}

	static String medida(Plano.Tamano t) {
		return Plano.PARCELAS.stream().filter(p -> p.tamano() == t).findFirst().map(p -> p.lado() + "×" + p.lado()).orElse("");
	}

	/** Las que tiene, y la siguiente que puede conseguir. */
	static void parcelas(ServerPlayer j) {
		Plano.Tamano falta = Parcelas.siguiente(j.getUUID());
		List<ActionButton> botones = new ArrayList<>();
		for (Plano.Parcela p : Parcelas.de(j.getUUID())) {
			botones.add(boton("grass_block", "&aIr a la " + p.tamano().nombre + " &7· " + p.lado() + "×" + p.lado(), "&7Parcela " + p.id(), 230, orden("/parcela visitar " + p.id())));
		}
		String nota = "&fYa tienes las tres parcelas.";
		if (falta != null) {
			int resta = falta.precio - Parcelas.cuenta(j.getUUID()).monedas;
			String precio = falta.precio == 0 ? "gratis" : Texto.numero(falta.precio) + " monedas";
			nota = resta > 0
				? "&fSiguiente: &e" + falta.nombre + " de " + medida(falta) + "&f, " + precio + ". Te faltan &e" + Texto.numero(resta) + "&f."
				: "&fPuedes reclamar una &a" + falta.nombre + "&f de " + medida(falta) + ": " + precio + ".";
			if (resta <= 0) {
				botones.addFirst(principal(boton("oak_sign", "&e&lElegir mi parcela " + falta.nombre, "&7Quedan " + Parcelas.libres(falta) + " libres", 230, orden("/parcela libres"))));
			}
		}
		if (!Parcelas.de(j.getUUID()).isEmpty()) {
			botones.add(boton("player_head", "&bAmigos", "&7Quién puede construir contigo", 230, propia(AMIGO)));
		}
		botones.add(boton("nether_star", "&6Concurso de construcción", "&7Tema de esta semana: " + Concurso.tema(), 230, orden("/concurso")));
		int hay = Inmobiliaria.enVenta(null).size();
		botones.add(boton("oak_hanging_sign", "&6Inmobiliaria" + (hay == 0 ? "" : " &7· " + hay + " en venta"), "&7Te indica el camino hasta Amparo, en la plaza", 230, orden("/inmobiliaria")));
		abrir(j, "&lMis parcelas", true, DialogAction.CLOSE, List.of(saldo(j), texto(nota)), List.of(), botones, boton("Cerrar", null, 100, null), 1);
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
			int pasos = (int) Math.sqrt(p.umbral().distSqr(Plano.SPAWN));
			botones.add(boton("&fNº " + p.id() + " &7· a " + pasos + " m", "&7Visitar esta parcela", 110, orden("/parcela visitar " + p.id())));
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
		List<Cifra> datos = new ArrayList<>(List.of(new Cifra("Tamaño", p.lado() + "×" + p.lado()), new Cifra("Tipo", Administracion.mayuscula(p.tamano().nombre))));
		List<ActionButton> botones = new ArrayList<>();
		if (t == null) {
			String pega = Parcelas.pega(j.getUUID(), p);
			if (pega == null) {
				botones.add(principal(boton("&a&lReclamar" + (p.tamano().precio == 0 ? " esta parcela" : " &e" + Texto.numero(p.tamano().precio) + " monedas"), null, 220, orden("/parcela reclamar " + p.id()))));
			}
			datos.add(new Cifra("Precio", p.tamano().precio == 0 ? "Gratis" : Texto.numero(p.tamano().precio)));
			que += pega != null ? "\n" + pega : p.tamano().precio == 0 ? "" : "\n" + tienes(j);
		} else if (t.dueno.equals(j.getUUID())) {
			datos.addFirst(new Cifra("Dueño", Parcelas.nombre(t.dueno), true));
			if (t.porVaciar) {
				que += "\n&fSe está vaciando: podrás construir enseguida.";
			} else if (t.venta > 0) {
				que += "\n&fEstá en venta por &e" + Texto.numero(t.venta) + " monedas&f.";
			}
			int amigos = Parcelas.amigos(j.getUUID()).size();
			botones.add(boton("player_head", "&bAmigos" + (amigos == 0 ? "" : " &7· " + amigos), "&7Elige quién puede construir contigo", 220, propia(AMIGO)));
			botones.add(boton("grass_block", "&aMis parcelas", "&7Ve a otra o consigue la siguiente", 220, orden("/parcela lista")));
			botones.add(boton("oak_fence_gate", "&dCambiar la entrada", "&7Elige el pórtico de tus parcelas", 220, orden("/perfil entradas")));
			if (p.tamano() != Plano.Tamano.PEQUENA && !t.porVaciar) {
				botones.add(t.venta > 0 ? boton("oak_hanging_sign", "&6Gestionar la venta", "&7Cambia el precio o retírala de la venta", 220, orden("/inmobiliaria ver " + p.id()))
					: boton("oak_hanging_sign", "&6Poner en venta", "&7Véndela a otro jugador por monedas", 220, orden("/inmobiliaria vender " + p.id())));
			}
			botones.add(boton("barrier", "&cDejar esta parcela", "&7Se elimina todo su contenido. Pide confirmación", 220, orden("/parcela dejar " + p.id())));
		} else {
			ActionButton voto = MenuConcurso.voto(j, p, 220);
			if (voto != null) {
				botones.add(voto);
			}
			datos.addFirst(new Cifra("Dueño", Parcelas.nombre(t.dueno), true));
			if (Parcelas.puede(p.id(), j.getUUID())) {
				que += "\n&fPuedes construir aquí. Abre el &ebaúl morado&f.";
			}
			if (t.venta > 0) {
				que += "\n&fEstá en venta por &e" + Texto.numero(t.venta) + " monedas&f.";
				botones.add(boton("oak_hanging_sign", "&a&lVer la oferta", "&7Consulta sus datos y cómprala", 220, orden("/inmobiliaria ver " + p.id())));
			}
		}
		if (Concurso.laureadas().contains(p.id())) {
			que += "\n&6Obra de la semana&f. Tema: " + Concurso.temaUltimo() + ".";
		}
		if (t == null || !t.dueno.equals(j.getUUID())) {
			que += "\n&fTiene sótano.";
		}
		List<DialogBody> cuerpo = new ArrayList<>(List.of(cifras(datos.toArray(Cifra[]::new))));
		if (!que.isBlank()) {
			cuerpo.add(texto(que.strip()));
		}
		if (botones.isEmpty()) {
			botones.add(boton("Cerrar", null, 120, null));
			abrir(j, "&lParcela " + p.id(), true, DialogAction.CLOSE, cuerpo, List.of(), botones, null, 1);
		} else {
			abrir(j, "&lParcela " + p.id(), true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", null, 100, null), 1);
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
			j, "&c&l¿Dejar la parcela " + p.id() + "?", true, DialogAction.CLOSE,
			List.of(texto("&fSe eliminará &ctodo su contenido&f, incluidos los cofres.\nNo se puede deshacer y las monedas no se devuelven." + (Parcelas.sinReclamos(j.getUUID()) && p.tamano().precio == 0 ? "\n&eHoy ya no podrás reclamar otra parcela gratuita: tendrás que esperar a mañana." : ""))), List.of(),
			botones, null, 1
		);
	}

	static void calvas(ServerPlayer j) {
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (var e : Parcelas.topCalvas()) {
			filas.add(List.of(Texto.de((filas.isEmpty() ? "&6" : "&f") + (filas.size() + 1)), jugador(Parcelas.nombre(e.getKey())), Texto.de("&e" + e.getValue())));
		}
		abrir(
			j, "&6&lClasificación", true, DialogAction.CLOSE,
			List.of(texto("&fCombates ganados a otros jugadores."), filas.isEmpty() ? texto("&7Todavía no hay combates registrados.") : tabla("Puesto:80,Jugador:280,Victorias", filas)), List.of(),
			List.of(boton("target", "&eSe busca", "&7Recompensas por ganar a otros jugadores", 200, orden("/sebusca"))), boton("Cerrar", null, 120, null), 1
		);
	}

	static void calvomatica(ServerPlayer j) {
		VentanaCalvomatica.abrir(j);
	}
}
