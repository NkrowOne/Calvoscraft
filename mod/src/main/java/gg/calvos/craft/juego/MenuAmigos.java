package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.cifras;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import gg.calvos.craft.Marca;
import gg.calvos.craft.juego.Amistades.Accion;
import gg.calvos.craft.juego.Amistades.Resultado;
import gg.calvos.craft.juego.Ventanas.Cifra;
import gg.calvos.craft.red.GentePayload.Trato;
import gg.calvos.craft.red.ListaPayload.Lugar;
import gg.calvos.craft.red.MisAmigosPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/** Los amigos: las solicitudes que esperan respuesta, la lista y la ficha de cada uno. */
final class MenuAmigos {
	static final String TITULO = "Amigos", ANADIR = "Añadir un amigo", OTROS = "Jugadores en línea";
	/** Se ha pulsado en la ventana de los amigos, o en la ficha de uno: se vuelve a ella. */
	static final String LISTA = "lista", FICHA = "ficha";
	private static final int POR_PAGINA = 9, SOLICITUDES = 9, ENVIADAS = 4;
	/** A cuántos que están en línea y aún no son amigos se enseña. */
	private static final int CERCA = 12;
	/** Lo último que recibió la de cada uno: mientras está abierta, solo se manda lo que cambia. */
	private static final Map<UUID, MisAmigosPayload> ENVIADO = new HashMap<>();

	private static final Buscador.Uso A_QUIEN = Buscador.uso(new Buscador.Uso(
		"amigos", ANADIR, "¿A quién quieres enviar una solicitud de amistad?", "/amigos añadir %s " + LISTA, MenuAmigos::posibles,
		h -> (h.amigo() ? "Ya sois amigos · " : "") + h.cuenta() + (h.enLinea() ? " · En línea" : ""), "/amigos"
	));

	private MenuAmigos() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> ordenes(String nombre) {
		LiteralArgumentBuilder<CommandSourceStack> l = literal(nombre)
			.executes(c -> Comandos.con(c, (j, x) -> abrir(j, 1, null)))
			.then(literal("pagina").then(argument("pagina", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> {
				String n = StringArgumentType.getString(x, "pagina");
				abrir(j, n.matches("\\d{1,3}") ? Integer.parseInt(n) : 1, null);
			}))))
			.then(parte("ficha", (j, c) -> {
				UUID id = Comandos.pedido(j, c);
				if (id != null) {
					ficha(j, id, null);
				}
			}))
			.then(parte("aceptar", (j, c) -> hacer(j, c, Accion.ACEPTAR)))
			.then(parte("rechazar", (j, c) -> hacer(j, c, Accion.RECHAZAR)))
			.then(parte("cancelar", (j, c) -> hacer(j, c, Accion.CANCELAR)))
			.then(parte("llamar", (j, c) -> responder(j, c, Llamadas::llamar)))
			.then(parte("contestar", (j, c) -> responder(j, c, Llamadas::contestar)))
			.then(parte("colgar", (j, c) -> responder(j, c, Llamadas::colgar)))
			.then(parte("esconder", (j, c) -> {
				UUID id = Comandos.pedido(j, c);
				if (id != null) {
					volver(j, c, id, Amigos.esconderse(j, id));
				}
			}));
		l.then(parte("añadir", MenuAmigos::pedir).executes(c -> Comandos.con(c, (j, x) -> Buscador.abrir(j, A_QUIEN, "", null))));
		l.then(Invitados.invitar()).then(Invitados.invitado());
		return l.then(
			literal("quitar").then(
				argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES).executes(c -> Comandos.con(c, MenuAmigos::preguntar))
					.then(argument("ventana", StringArgumentType.word()).executes(c -> Comandos.con(c, MenuAmigos::preguntar)).then(literal("confirmar").executes(c -> Comandos.con(c, (j, x) -> hacer(j, x, Accion.QUITAR)))))
			)
		);
	}

	static LiteralArgumentBuilder<CommandSourceStack> parte(String nombre, Comandos.Accion que) {
		return literal(nombre).then(
			argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES).executes(c -> Comandos.con(c, que)).then(argument("ventana", StringArgumentType.word()).executes(c -> Comandos.con(c, que)))
		);
	}

	// ---- Los comandos ----

	private static void pedir(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		String escrito = StringArgumentType.getString(c, "jugador");
		UUID id = Buscador.elegido(escrito);
		if (id == null) {
			Buscador.abrir(j, A_QUIEN, escrito, null);
			return;
		}
		Resultado r = Amistades.pedir(j.getUUID(), id);
		volver(j, c, id, Amistades.texto(Accion.PEDIR, r, Parcelas.nombre(id)));
	}

	private static void hacer(ServerPlayer j, CommandContext<CommandSourceStack> c, Accion que) {
		UUID id = Comandos.pedido(j, c);
		if (id != null) {
			String dice = Amistades.texto(que, Amistades.hacer(que, j.getUUID(), id), Parcelas.nombre(id));
			Camino.sin(j, que == Accion.QUITAR ? "amigos ficha " + id : "", () -> volver(j, c, id, dice));
		}
	}

	/** Hace algo con esa persona y dice qué ha pasado, si hay algo que decir. */
	static void responder(ServerPlayer j, CommandContext<CommandSourceStack> c, BiFunction<ServerPlayer, UUID, String> que) {
		UUID id = Comandos.pedido(j, c);
		String dice = id == null ? null : que.apply(j, id);
		if (dice != null) {
			volver(j, c, id, dice);
		}
	}

	private static String ventana(CommandContext<CommandSourceStack> c) {
		return c.getNodes().stream().anyMatch(n -> n.getNode().getName().equals("ventana")) ? StringArgumentType.getString(c, "ventana") : null;
	}

	/** Donde estaba, con la lista al día. Desde el chat o una tarjeta, se le contesta en el chat. */
	private static void volver(ServerPlayer j, CommandContext<CommandSourceStack> c, UUID de, String aviso) {
		String ventana = ventana(c);
		if (FICHA.equals(ventana)) {
			ficha(j, de, aviso);
		} else if (LISTA.equals(ventana)) {
			abrir(j, 1, aviso);
		} else {
			j.sendSystemMessage(Texto.aviso("&f" + aviso));
		}
	}

	private static void preguntar(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		UUID id = Comandos.pedido(j, c);
		if (id == null) {
			return;
		}
		String n = Parcelas.nombre(id);
		if (!Amistades.son(j.getUUID(), id)) {
			volver(j, c, id, Amistades.texto(Accion.QUITAR, Resultado.NO_HAY, n));
			return;
		}
		String ventana = Objects.requireNonNullElse(ventana(c), LISTA);
		Administracion.confirmar(
			j, "¿Quitar a " + n + "?", "&fDejaréis de ser amigos y de veros " + Amigos.donde(j) + "." + (Parcelas.permite(j.getUUID(), id) ? "\n&eSeguirá pudiendo construir contigo. &fPuedes retirarle el permiso en «" + Permisos.TITULO + "»." : ""),
			"No, seguir siendo amigos", "&cSí, quitar", "/amigos quitar " + id + " " + LISTA + " confirmar", ventana.equals(FICHA) ? "/amigos ficha " + id : "/amigos"
		);
	}

	// ---- La lista ----

	/** Quienes están en línea y aún no son amigos, los más cercanos antes. */
	private static Stream<UUID> posibles(ServerPlayer j) {
		Set<UUID> amigos = Amistades.amigos(j.getUUID()), enviadas = Amistades.enviadas(j.getUUID());
		return Stream.concat(Amistades.recibidas(j.getUUID()).stream(), Ventanas.conectados(j).stream().map(Parcelas::buscar).filter(Objects::nonNull)).filter(id -> !amigos.contains(id) && !enviadas.contains(id));
	}

	static void abrir(ServerPlayer j, int pagina, String aviso) {
		UUID yo = j.getUUID();
		if (conVentana(j)) {
			enviar(j, null, aviso);
			return;
		}
		List<UUID> todos = Amistades.ordenados(yo), recibidas = List.copyOf(Amistades.recibidas(yo)), enviadas = List.copyOf(Amistades.enviadas(yo));
		int paginas = Math.max(1, Math.ceilDiv(todos.size(), POR_PAGINA)), esta = Math.clamp(pagina, 1, paginas);
		List<ActionButton> botones = new ArrayList<>(), otros = new ArrayList<>();
		ActionButton anadir = boton("writable_book", "&a" + ANADIR, "&7Con tres letras de su nombre, esté o no en línea", 220, orden("/amigos añadir"));
		if (todos.isEmpty() && recibidas.isEmpty()) {
			botones.add(principal(anadir));
		} else {
			otros.add(anadir);
		}
		if (!recibidas.isEmpty()) {
			botones.addAll(Ventanas.grupo(recibidas.size() == 1 ? "Una solicitud" : recibidas.size() + " solicitudes", recibidas.stream().limit(SOLICITUDES).map(id -> persona(id, "&e", "Haz clic para aceptarla o rechazarla")).toList()));
		}
		if (!todos.isEmpty()) {
			List<ActionButton> l = new ArrayList<>(todos.stream().skip((esta - 1L) * POR_PAGINA).limit(POR_PAGINA).map(id -> {
				boolean esta2 = Amistades.enLinea(yo, id);
				ActionButton b = persona(id, esta2 ? "&f" : "&7", esta2 ? Perfil.donde(j, id) : ausente(id));
				return esta2 ? Ventanas.con(b, "linea") : b;
			}).toList());
			if (paginas > 1) {
				l.add(boton("spectral_arrow", esta < paginas ? "&fVer más" : "&fVolver al principio", null, Ventanas.CORTO, orden("/amigos pagina " + (esta < paginas ? esta + 1 : 1))));
			}
			botones.addAll(Ventanas.grupo("Mis amigos", l));
		}
		if (!enviadas.isEmpty()) {
			botones.addAll(Ventanas.grupo("Sin respuesta", enviadas.stream().limit(ENVIADAS).map(id -> persona(id, "&7", "Le has enviado una solicitud")).toList()));
		}
		botones.addAll(Ventanas.grupo(OTROS, posibles(j).filter(id -> !recibidas.contains(id)).distinct().limit(CERCA).map(id -> persona(id, "&f", luce(id))).toList()));
		otros.add(boton("writable_book", "&e" + Invitados.TITULO, "&7Ganáis un premio los dos", 220, orden(Invitados.ABRIR)));
		otros.add(boton("oak_fence_gate", "&bPermisos", "&7Quién puede construir contigo", 220, orden(Permisos.ABRIR)));
		if (!todos.isEmpty()) {
			boolean oculto = Amigos.oculto(j);
			otros.add(boton("filled_map", oculto ? "&fMostrarme" : "&fOcultarme", oculto ? "&7Tus amigos volverán a ver dónde estás" : "&7Tus amigos dejarán de ver dónde estás, y tú a ellos", 220, orden("/amigos mapa")));
		}
		botones.addAll(Ventanas.grupo("Más opciones", otros));
		String explica = todos.isEmpty() && recibidas.isEmpty() ? "&fEnvía una solicitud a otro jugador. Cuando la acepte, os veréis " + Amigos.donde(j) + " y podréis enviaros sitios."
			: recibidas.isEmpty() ? "&fHaz clic en un amigo para ver qué podéis hacer." : recibidas.size() == 1 ? "&fTienes una solicitud por contestar." : "&fTienes " + recibidas.size() + " solicitudes por contestar.";
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&l" + TITULO), paginas > 1 ? "v=1;pagina=" + esta + "/" + paginas + ";cuantos=" + todos.size() + " amigos" : "v=1"), true, DialogAction.CLOSE,
			List.of(texto((aviso == null ? "" : "&e" + aviso + "\n") + explica)), List.of(), botones, boton("Cerrar", null, 100, null), 1
		);
	}

	private static ActionButton persona(UUID id, String color, String ayuda) {
		String n = Parcelas.nombre(id);
		return Ventanas.deJugador(n, color + n, "&7" + ayuda, Ventanas.CORTO, orden("/amigos ficha " + id));
	}

	/** «En línea» y su título o, si no lleva ninguno, su rango. Con el modpack, los dos están en la lista de la tecla Tab. */
	private static String luce(UUID id) {
		Caprichos.Capricho titulo = Caprichos.escrito(id);
		String lleva = titulo != null ? titulo.nombre() : Rango.nombre(id);
		return lleva == null ? "En línea" : "En línea · " + lleva;
	}

	/** Lo que se lee de quien no está: «Hace 3 horas». */
	private static String ausente(UUID id) {
		String t = Amistades.visto(id);
		return t == null ? "Sin conexión" : Character.toUpperCase(t.charAt(0)) + t.substring(1);
	}

	// ---- La ventana del modpack ----

	/** Si su juego trae la ventana que enseña a los amigos con su personaje (cliente/AmigosPropio.java). */
	private static boolean conVentana(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, MisAmigosPayload.TYPE);
	}

	static void olvidar(UUID id) {
		ENVIADO.remove(id);
	}

	/** La abre o, si ya lo está, contesta en ella. @param quien a quién enseña, o null */
	private static void enviar(ServerPlayer j, UUID quien, String aviso) {
		MisAmigosPayload p = fichas(j, quien);
		Camino.Paso paso = Camino.ventana(j, TITULO, q -> enviar(q, null, null));
		ENVIADO.put(j.getUUID(), p);
		if (j.containerMenu != j.inventoryMenu) {
			j.closeContainer();
		}
		ServerPlayNetworking.send(j, new MisAmigosPayload(paso.numero, paso.vuelve(), quien, aviso == null ? "" : Texto.de(aviso).getString(), p.oculto(), p.fichas()));
	}

	/** Lo que haya cambiado desde la última vez: quién ha entrado, quién ha contestado, dónde está cada uno. */
	static void alDia(ServerPlayer j) {
		if (conVentana(j)) {
			MisAmigosPayload p = fichas(j, null);
			if (!p.equals(ENVIADO.put(j.getUUID(), p))) {
				ServerPlayNetworking.send(j, p);
			}
		}
	}

	private static MisAmigosPayload fichas(ServerPlayer j, UUID quien) {
		UUID yo = j.getUUID();
		Set<UUID> suyos = Amistades.amigos(yo), recibidas = Amistades.recibidas(yo), enviadas = Amistades.enviadas(yo);
		List<MisAmigosPayload.Ficha> l = Stream.of(recibidas.stream(), suyos.stream(), enviadas.stream(), Stream.ofNullable(quien), posibles(j).limit(CERCA)).flatMap(s -> s).distinct()
			.filter(id -> Parcelas.perfil(id).isPresent()).map(id -> persona(j, id, Amigos.trato(id, suyos, enviadas, recibidas))).toList();
		return new MisAmigosPayload(0, false, null, "", Amigos.oculto(j), l);
	}

	private static MisAmigosPayload.Ficha persona(ServerPlayer j, UUID id, Trato trato) {
		UUID yo = j.getUUID();
		boolean amigo = trato == Trato.MUTUO, esta = Amistades.enLinea(yo, id);
		ServerPlayer q = esta ? Amistades.conectado(id) : null;
		// Como en el mapa: de quien se oculta, está combatiendo o es invisible, solo que está en línea.
		Lugar lugar = q == null || !amigo || !Amigos.seVen(j, q) ? Lugar.NINGUNO : Juegos.juega(q) ? Lugar.JUEGOS : Amigos.localizable(q, j) ? Lista.lugar(q) : Lugar.NINGUNO;
		String visto = amigo && !esta ? Amistades.visto(id) : null, rango = Rango.nombre(id);
		Caprichos.Capricho titulo = Caprichos.escrito(id);
		Pieles.Piel piel = Pieles.de(id);
		String pega = !amigo ? "" : !Antiguedad.cumple(yo) ? "Podrás enviar monedas " + Antiguedad.plazo(yo, true) : !Antiguedad.cumple(id) ? Parcelas.nombre(id) + " podrá recibir monedas " + Antiguedad.plazo(id, false) : "";
		return new MisAmigosPayload.Ficha(
			id, Parcelas.nombre(id), trato, esta, lugar, visto == null ? "" : visto, titulo == null ? "" : titulo.nombre(), titulo == null ? 0 : titulo.color(), rango == null ? "" : rango, Parcelas.permite(yo, id),
			Parcelas.permite(id, yo), Parcelas.de(id).size(), Amigos.escondido(j, id), amigo && esta && Llamadas.posible(j, id), pega, id.getMostSignificantBits() == 0, piel.textura(), piel.fina()
		);
	}

	// ---- La ficha ----

	static void ficha(ServerPlayer j, UUID quien, String aviso) {
		UUID yo = j.getUUID(), id = Cuentas.titular(quien);
		if (id.equals(yo)) {
			abrir(j, 1, null);
			return;
		}
		if (conVentana(j)) {
			enviar(j, id, aviso);
			return;
		}
		boolean amigo = Amistades.son(yo, id), recibida = Amistades.recibidas(yo).contains(id), enviada = Amistades.enviadas(yo).contains(id), esta = Amistades.enLinea(yo, id), construye = Parcelas.permite(yo, id);
		String n = Parcelas.nombre(id), visto = amigo && !esta ? Amistades.visto(id) : null;
		List<ActionButton> botones = new ArrayList<>(), juntos = new ArrayList<>(), suyos = new ArrayList<>(), amistad = new ArrayList<>();
		if (recibida) {
			botones.add(principal(boton("lime_dye", "&a&lAceptar la solicitud", "&7Os veréis " + Amigos.donde(j) + " y podréis enviaros sitios", 220, orden("/amigos aceptar " + id + " " + FICHA))));
			amistad.add(boton("barrier", "&cRechazar", "&7No recibirá ningún aviso", 220, orden("/amigos rechazar " + id + " " + LISTA)));
		} else if (!amigo && !enviada) {
			botones.add(principal(boton("writable_book", "&a&lEnviar una solicitud de amistad", null, 220, orden("/amigos añadir " + id + " " + FICHA))));
		}
		if (amigo && esta) {
			juntos.add(boton("ender_pearl", "&fIr a su lado", "&7Debe aceptar tu petición de teletransporte", 220, orden("/ir " + n)));
			juntos.add(boton("lead", "&fTraer aquí", "&7Debe aceptar tu petición de teletransporte", 220, orden("/traer " + n)));
			juntos.add(boton("tnt", "&fInvitar a jugar", "&7A la próxima partida de los Juegos del Calvo", 220, orden("/juegos invitar " + id + " " + FICHA)));
			if (Formularios.usa(j)) { // En Java, desde el mapa.
				if (Amigos.alcanzable(j, id)) {
					juntos.add(boton("compass", "&fGuíame", "&7Una flecha señala dónde está ahora", 220, orden("/amigos seguir " + id + " " + FICHA)));
				}
				juntos.add(boton("filled_map", "&fEnviarle mi ubicación", "&7Podrá seguir una flecha hasta aquí", 220, orden("/amigos ubicacion " + id + " " + FICHA)));
			}
			if (Llamadas.posible(j, id)) {
				juntos.add(boton("goat_horn", "&fLlamar por voz", "&7Hablaréis a cualquier distancia", 220, orden("/amigos llamar " + id + " " + FICHA)));
			}
		}
		suyos.add(construye ? boton("oak_fence_gate", "&fRetirar el permiso", "&7Ahora construye en tus parcelas y en tus bases", 220, orden(Permisos.ABRIR + " retirar " + id + " " + Permisos.FICHA))
			: boton("oak_fence_gate", "&fPermitir que construya", "&7En tus parcelas y en tus bases", 220, orden(Permisos.ABRIR + " dar " + id + " " + Permisos.FICHA)));
		if (!Parcelas.de(id).isEmpty()) {
			suyos.add(boton("grass_block", "&fVisitar su parcela", null, 220, orden("/parcela visitar " + n)));
		}
		if (amigo) {
			if (!esta) {
				suyos.add(boton("writable_book", "&fEnviar un correo", "&7Lo leerá cuando entre", 220, orden("/perfil correo " + id)));
			}
			suyos.add(boton("gold_ingot", "&f" + MenuEnvios.MONEDAS, "&7Elige la cantidad", 220, orden("/pagar " + id)));
			boolean oculto = Amigos.escondido(j, id);
			amistad.add(boton("filled_map", Amigos.conMapa(j) ? oculto ? "&fMostrarme en su mapa" : "&fOcultarme en su mapa" : oculto ? "&fMostrarle dónde estoy" : "&fOcultarle dónde estoy", (oculto ? "&7Volveréis a veros " : "&7Dejaréis de veros ") + Amigos.donde(j), 220, orden("/amigos esconder " + id + " " + FICHA)));
			amistad.add(boton("barrier", "&cQuitar de mis amigos", "&7Requiere confirmación", 220, orden("/amigos quitar " + id + " " + FICHA)));
		} else if (enviada) {
			amistad.add(boton("barrier", "&cCancelar la solicitud", null, 220, orden("/amigos cancelar " + id + " " + LISTA)));
		}
		botones.addAll(Ventanas.grupo("Juntos", juntos));
		botones.addAll(Ventanas.grupo("Construir y visitar", suyos));
		botones.addAll(Ventanas.grupo("Amistad", amistad));
		List<Cifra> datos = new ArrayList<>(List.of(
			new Cifra("Jugador", n, true), visto == null ? new Cifra("Ahora", esta ? amigo ? Perfil.donde(j, id) : "En línea" : "Sin conexión") : new Cifra("Última vez", visto), new Cifra("Construye contigo", construye ? "Sí" : "No")
		));
		Caprichos.Capricho titulo = Caprichos.escrito(id);
		if (titulo != null) {
			datos.add(new Cifra("Título", titulo.nombre()));
		}
		String rango = Rango.nombre(id), punto = Localizador.punto(j, id);
		if (rango != null) {
			datos.add(new Cifra("Rango", rango));
		}
		if (punto != null) {
			datos.add(new Cifra("En tu barra de localización", punto));
		}
		List<DialogBody> cuerpo = new ArrayList<>(List.of(cifras(datos.toArray(Cifra[]::new))));
		String nota = aviso != null ? "&e" + aviso : recibida ? "&fTe ha enviado una solicitud de amistad." : enviada ? "&fLe has enviado una solicitud de amistad. Falta su respuesta." : null;
		if (nota != null) {
			cuerpo.add(texto(nota));
		}
		Ventanas.abrir(j, "&l" + TITULO + " · " + n, true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Volver", null, 100, orden("/amigos")), 1);
	}
}
