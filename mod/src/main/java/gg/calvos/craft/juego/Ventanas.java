package gg.calvos.craft.juego;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Plano;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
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

/** Ventanas con botones del propio Minecraft: funcionan sin instalar nada. */
public final class Ventanas {
	static final Identifier ENTRAR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "entrar");
	static final Identifier SALIR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "salir");
	static final Identifier AMIGO = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "amigo");
	static final Identifier BAUL = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "baul");
	static final Identifier CLAVE = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "clave");
	static final Identifier IVY = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ivy");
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
		if (Formularios.usa(j)) {
			Formularios.ventana(j, Texto.de(titulo), cerrable, cuerpo, campos, botones, salida);
			return;
		}
		Dialog d = new MultiActionDialog(
			new CommonDialogData(Texto.de(titulo), Optional.empty(), cerrable, false, despues, cuerpo, campos), botones, Optional.ofNullable(salida), columnas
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
		Input clave = campo("clave", error == null || repetir ? "Contraseña" : "&c" + error);
		abrir(
			j, saludo, false, DialogAction.WAIT_FOR_RESPONSE,
			cuerpo,
			registrado ? List.of(clave) : List.of(clave, campo("otra", repetir ? "&c" + error : "Repite la contraseña")),
			// Los dos en la misma fila: con «Salir» abajo, en una ventana pequeña el botón principal quedaba medio tapado.
			List.of(boton(registrado ? "&f&lEntrar" : "&f&lCrear cuenta y entrar", null, 160, propia(ENTRAR)), boton("Salir", null, 60, propia(SALIR))), null, 2
		);
	}

	static void bienvenida(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>(List.of(
			boton("&a&lReclamar mi parcela", null, 210, orden("/parcela")),
			boton("&b&lVisitar la ciudad", "&7La plaza, Ivy y la noria", 210, null),
			boton("&6&lExplorar el mundo", "&7Un lugar aleatorio · Hay combates entre jugadores", 210, orden("/salvaje"))
		));
		if (Modpack.de(j) == Modpack.Estado.NO) {
			botones.add(boton("", null, 2, null)); // Las ventanas no admiten huecos entre botones. Este mide lo que los dos bordes transparentes de su textura: no se ve.
			botones.add(new ActionButton(
				new CommonButtonData(Component.empty().append(Texto.destello(1)).append("  ").append(Texto.de("&e&lDescargar CalvosCraft Launcher")).append(Texto.corona()).append("  ").append(Texto.destello(2)), Optional.of(Texto.de(LAUNCHER)), 250),
				Optional.of(enlace(CalvosEnlaces.MODPACK))
			));
			botones.add(boton("", null, 2, null)); // Y otro debajo: la ventana recorta lo que sobresale del último botón, y el resplandor sobresale.
		}
		abrir(
			j, "&l¡Te damos la bienvenida!", true, DialogAction.CLOSE,
			cuerpo("&fEmpieza por tu parcela: es &agratuita&f."), List.of(),
			botones, null, 1
		);
	}

	static void ayuda(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>(
			List.of(
				boton("&d&lPregunta a Ivy", "&7/ivy · Resuelve cualquier duda", 150, propia(IVY)),
				boton("&bAmigos", "&7/amigos · Elige quién construye contigo", 150, propia(AMIGO)),
				boton("&aMis parcelas", "&7Visita, consigue o vende parcelas", 150, orden("/parcela lista")),
				boton("&aMi baúl", "&7/baul · Guarda tus objetos a salvo", 150, orden("/baul")),
				boton("&bIr a la plaza", "&7/ciudad", 150, orden("/ciudad")),
				boton("&6Mundo salvaje", "&7/salvaje · Explorar, con PvP", 150, orden("/salvaje")),
				boton("&eMercado", "&7/mercado · Comprar y vender", 150, orden("/mercado")),
				boton("&cArmería", "&7/armeria · Armas, kits y comida", 150, orden("/armeria")),
				boton("&eCalvomática", "&7Premios a cambio de monedas", 150, orden("/calvomatica")),
				boton("&eMis monedas", "&7/monedas · Compras y estatuas", 150, orden("/monedas")),
				boton("&dMi perfil", "&7/perfil · Lo pendiente, tu progreso y tus premios", 150, orden("/perfil")),
				boton("&6Mis vecinos", "&7/misiones · Historias y misión en marcha", 150, orden("/misiones")),
				boton("&6&lJuegos del Calvo", "&7/juegos · Partidas cortas en grupo", 150, orden("/juegos")),
				boton("&eGuardar casa", "&7/casa guardar · Guarda este lugar", 150, orden("/casa guardar")),
				boton("&eVolver a casa", "&7/casa · Vuelve al lugar guardado", 150, orden("/casa")),
				boton("&bIr con alguien", "&7/ir · Reúnete con otro jugador", 150, orden("/ir")),
				boton("&bUnir Java y Bedrock", "&7/vincular · Usa la misma partida en los dos", 150, orden("/vincular")),
				boton("&fDiscord", "&7discord.gg/Calvos", 150, enlace(CalvosEnlaces.DISCORD)),
				switch (Modpack.de(j)) {
					case VIEJO -> boton("&aActualizar modpack", "&7Hay una versión nueva", 150, enlace(CalvosEnlaces.MODPACK));
					case NO -> boton("&aCalvosCraft Launcher", LAUNCHER, 150, enlace(CalvosEnlaces.MODPACK));
					default -> boton("&fWeb", "&7calvos.gg", 150, enlace(CalvosEnlaces.WEB));
				}
			)
		);
		if (Administracion.puede(j)) {
			botones.add(boton("&c&lAdministración", "&7/admin · Solo la ven los administradores", 150, Administracion.orden("/admin")));
		}
		abrir(
			j, "&l¿Qué quieres hacer?", true, DialogAction.CLOSE,
			List.of(texto(saldo(j))), List.of(), botones, boton("Cerrar", null, 100, null), 2
		);
	}

	static void ganar(ServerPlayer j) {
		abrir(
			j, "&lCómo conseguir monedas", true, DialogAction.CLOSE,
			List.of(texto(
				saldo(j) + "\n\n&dRegalo diario de Ivy&f: de 100 a 250 monedas, y 550 el séptimo día seguido"
					+ "\n&dEncargo de Ivy&f: " + Encargos.PAGA + " monedas al día\n&dEncargo de la semana&f: " + (Semana.TAREAS * Semana.PAGA + Semana.EXTRA) + " monedas por sus tres tareas (/perfil)\n&6Misiones de los vecinos&f: de 40 a 80 monedas por capítulo"
					+ "\n&aMercado&f: vende recursos a Candela o a otros jugadores\n&bProgresos&f: de 20 a 150 monedas por cada uno"
			)),
			List.of(),
			List.of(boton("&6Mis vecinos", "&7Misiones disponibles", 150, orden("/misiones")), boton("&aIr al mercado", "&7Comprar y vender", 150, orden("/mercado")), boton("&fVolver", null, 150, orden("/monedas"))),
			boton("Cerrar", null, 100, null), 1
		);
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
		if (Parcelas.de(j.getUUID()).isEmpty()) {
			abrir(
				j, "&lAmigos", true, DialogAction.CLOSE, List.of(texto("&fPara construir con tus amigos, primero necesitas una parcela. La primera es &agratuita&f.")), List.of(),
				List.of(boton("&a&lReclamar mi parcela", null, 220, orden("/parcela"))), boton("Cerrar", null, 100, null), 1
			);
			return;
		}
		List<ActionButton> botones = new ArrayList<>();
		botones.add(boton("&aAñadir", null, 220, plantilla("amigos añadir $(nombre)")));
		List<String> tiene = Parcelas.amigos(j.getUUID());
		conectados(j).stream().filter(p -> !tiene.contains(p)).limit(CERCANOS)
			.forEach(p -> botones.add(boton("&aAñadir a &f" + p, "&7Está en línea. Podrá construir en tus parcelas", 220, orden("/amigos añadir " + p))));
		for (String a : tiene) {
			botones.add(boton("&f" + a + "  &c✕", "&7Retirar el permiso de construcción", 220, orden("/amigos quitar " + a)));
		}
		abrir(
			j, "&lAmigos", true, DialogAction.CLOSE,
			List.of(texto("&fPueden construir y abrir cofres en todas tus parcelas, aunque no estés en línea." + (tiene.isEmpty() ? "" : "\n&7Haz clic en un nombre con &c✕ &7para retirarle el permiso."))),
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
			botones.add(boton("&aIr con &f" + p, "&7/ir " + p, 150, orden("/ir " + p)));
			botones.add(boton("&bTraer a &f" + p, "&7/traer " + p, 150, orden("/traer " + p)));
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
			j, "&lSkin", true, DialogAction.CLOSE, List.of(texto("&fEscribe el nombre de una cuenta oficial de Minecraft\n&fy usarás su skin.")), List.of(campo("nombre", "Nombre de la cuenta", 16)),
			List.of(boton("&a&lUsar esta skin", "&7También con &e/skin &7y el nombre", 220, plantilla("skin $(nombre)")), boton("&eRecuperar la original", "&7/skin quitar", 220, orden("/skin quitar"))),
			boton("Cerrar", null, 100, null), 1
		);
	}

	static void contrasena(ServerPlayer j, String error) {
		abrir(
			j, "&lCambiar la contraseña", true, DialogAction.CLOSE, List.of(texto(error != null ? "&c" + error : "&fNo se la digas a nadie.")),
			List.of(campo("actual", "Contraseña actual"), campo("nueva", "Contraseña nueva"), campo("otra", "Repite la contraseña nueva")),
			List.of(boton("&a&lCambiar", null, 220, propia(CLAVE))), boton("Cancelar", null, 100, null), 1
		);
	}

	private static String saldo(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		return "&fTienes &e&l" + Texto.numero(c.monedas) + " monedas" + (c.fichas > 0 ? " &fy &d&l" + c.fichas + (c.fichas == 1 ? " tirada gratis" : " tiradas gratis") : "");
	}

	private static String medida(Plano.Tamano t) {
		return Plano.PARCELAS.stream().filter(p -> p.tamano() == t).findFirst().map(p -> p.lado() + "×" + p.lado()).orElse("");
	}

	/** Las que tiene, y la siguiente que puede conseguir. */
	static void parcelas(ServerPlayer j) {
		Plano.Tamano falta = Parcelas.siguiente(j.getUUID());
		List<ActionButton> botones = new ArrayList<>();
		for (Plano.Parcela p : Parcelas.de(j.getUUID())) {
			botones.add(boton("&aIr a la " + p.tamano().nombre + " &7· " + p.lado() + "×" + p.lado(), "&7Parcela " + p.id(), 230, orden("/parcela visitar " + p.id())));
		}
		String nota = "&fYa tienes las tres parcelas.";
		if (falta != null) {
			int resta = falta.precio - Parcelas.cuenta(j.getUUID()).monedas;
			String precio = falta.precio == 0 ? "gratis" : Texto.numero(falta.precio) + " monedas";
			nota = resta > 0
				? "&fSiguiente: &e" + falta.nombre + " de " + medida(falta) + "&f, " + precio + ". Te faltan &e" + Texto.numero(resta) + "&f."
				: "&fPuedes reclamar una &a" + falta.nombre + "&f de " + medida(falta) + ": " + precio + ".";
			if (resta <= 0) {
				botones.add(boton("&e&lElegir mi parcela " + falta.nombre, "&7Quedan " + Parcelas.libres(falta) + " libres", 230, orden("/parcela libres")));
			}
		}
		if (!Parcelas.de(j.getUUID()).isEmpty()) {
			botones.add(boton("&bAmigos", "&7Quién puede construir contigo", 230, propia(AMIGO)));
		}
		int hay = Inmobiliaria.enVenta(null).size();
		botones.add(boton("&6Inmobiliaria" + (hay == 0 ? "" : " &7· " + hay + " en venta"), "&7Te lleva al puesto de Amparo, en la plaza", 230, orden("/inmobiliaria")));
		abrir(j, "&lMis parcelas", true, DialogAction.CLOSE, List.of(texto(saldo(j) + "\n" + nota)), List.of(), botones, boton("Cerrar", null, 100, null), 1);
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
			List.of(texto(botones.isEmpty() ? "&cNo quedan parcelas libres de este tamaño." : "&fVisítalas. Para reclamar una, abre el baúl morado de su entrada.")),
			List.of(), botones.isEmpty() ? List.of(boton("Volver", null, 110, orden("/parcela lista"))) : botones, boton("Cerrar", null, 100, null), 3
		);
	}

	/** Lo que se gestiona en la entrada de una parcela, al hacer clic en su placa. También sale en su baúl si no puede construir en ella. */
	static void parcela(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		String que = "&fParcela &e" + p.tamano().nombre + "&f de " + p.lado() + "×" + p.lado() + ", con sótano.";
		List<ActionButton> botones = new ArrayList<>();
		if (t == null) {
			String pega = Parcelas.pega(j.getUUID(), p);
			if (pega == null) {
				botones.add(boton("&a&lReclamar" + (p.tamano().precio == 0 ? " esta parcela" : " &e" + Texto.numero(p.tamano().precio) + " monedas"), null, 220, orden("/parcela reclamar " + p.id())));
			}
			que += "\n" + (pega != null ? pega : p.tamano().precio == 0 ? "&aEs gratuita." : saldo(j));
		} else if (t.dueno.equals(j.getUUID())) {
			if (t.porVaciar) {
				que += "\n&fEs tuya. Se está vaciando: podrás construir enseguida.";
			} else if (t.venta > 0) {
				que += "\n&fEstá en venta por &e" + Texto.numero(t.venta) + " monedas&f.";
			}
			int amigos = Parcelas.amigos(j.getUUID()).size();
			botones.add(boton("&b&lAmigos" + (amigos == 0 ? "" : " &7· " + amigos), "&7Elige quién puede construir contigo", 220, propia(AMIGO)));
			botones.add(boton("&aMis parcelas", "&7Ve a otra o consigue la siguiente", 220, orden("/parcela lista")));
			botones.add(boton("&dCambiar la entrada", "&7Elige el pórtico de tus parcelas", 220, orden("/perfil entradas")));
			if (p.tamano() != Plano.Tamano.PEQUENA && !t.porVaciar) {
				botones.add(t.venta > 0 ? boton("&6Gestionar la venta", "&7Cambia el precio o retírala de la venta", 220, orden("/inmobiliaria ver " + p.id()))
					: boton("&6Poner en venta", "&7Véndela a otro jugador por monedas", 220, orden("/inmobiliaria vender " + p.id())));
			}
			botones.add(boton("&cDejar esta parcela", "&7Se elimina todo su contenido. Pide confirmación", 220, orden("/parcela dejar " + p.id())));
		} else {
			que += "\n&fEs de &6" + Parcelas.nombre(t.dueno) + (Parcelas.puede(p.id(), j.getUUID()) ? "&f. Para construir aquí, abre el baúl morado." : "&f.");
			if (t.venta > 0) {
				que += "\n&fEstá en venta por &e" + Texto.numero(t.venta) + " monedas&f.";
				botones.add(boton("&a&lVer la oferta", "&7Consulta sus datos y cómprala", 220, orden("/inmobiliaria ver " + p.id())));
			}
		}
		if (botones.isEmpty()) {
			botones.add(boton("Cerrar", null, 120, null));
			abrir(j, "&lParcela " + p.id(), true, DialogAction.CLOSE, List.of(texto(que)), List.of(), botones, null, 1);
		} else {
			abrir(j, "&lParcela " + p.id(), true, DialogAction.CLOSE, List.of(texto(que)), List.of(), botones, boton("Cerrar", null, 100, null), 1);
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
		StringBuilder s = new StringBuilder();
		int puesto = 1;
		for (var e : Parcelas.topCalvas()) {
			s.append(puesto == 1 ? "&6&l" : "&f").append(puesto++).append(". ").append(Parcelas.nombre(e.getKey())).append(" &7· &e").append(e.getValue()).append("\n");
		}
		abrir(
			j, "&6&lClasificación", true, DialogAction.CLOSE,
			List.of(texto("&7Clasificación de combates entre jugadores"), texto(s.isEmpty() ? "&fTodavía no hay combates registrados." : s.toString().strip())), List.of(),
			List.of(boton("&eSe busca", "&7Recompensas por ganar a otros jugadores", 120, orden("/sebusca")), boton("Cerrar", null, 120, null)), null, 1
		);
	}

	static void calvomatica(ServerPlayer j) {
		VentanaCalvomatica.abrir(j);
	}
}
