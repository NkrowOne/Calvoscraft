package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.jugador;
import static gg.calvos.craft.juego.Ventanas.tabla;
import static gg.calvos.craft.juego.Ventanas.texto;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.juego.Partida.Tipo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/** La ventana de /juegos: qué se puede jugar ahora y cómo va la semana. */
final class MenuJuegos {
	static final String CLASIFICACION = "Clasificación de la semana", EVENTOS = "Eventos de la semana";
	private static final String TITULO = "&6&lJuegos del Calvo";
	/** Tres por fila: caben en la ventana más estrecha de Minecraft. */
	private static final int ANCHO = 230, MEDIO = 126;
	/** Los participantes que caben en la ventana; si hay más, el último hueco dice cuántos. */
	private static final int A_LA_VISTA = 12;
	/** Los amigos a los que se ofrece invitar. */
	private static final int OFRECIDOS = 4;
	/** Se ha pulsado en esta ventana: se vuelve a ella. */
	private static final String LISTA = "lista";
	/** El objeto de cada juego en su tarjeta, por el nombre de su orden. */
	private static final Map<String, String> DIBUJOS = Map.of(
		"calva", "cod", "menu", "wind_charge", "patata", "baked_potato", "esbirros", "iron_axe", "dice", "breeze_rod", "brocha", "orange_dye"
	);

	private MenuJuegos() {
	}

	private static Action orden(String comando) {
		return new StaticAction(new ClickEvent.RunCommand(comando));
	}

	/** /juegos invitar: a un amigo, desde esta ventana, desde su ficha o escrito en el chat. */
	static LiteralArgumentBuilder<CommandSourceStack> invitar() {
		return literal("invitar").executes(c -> Comandos.con(c, (j, x) -> abrir(j))).then(
			argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES).executes(c -> Comandos.con(c, (j, x) -> invitar(j, x, "")))
				.then(argument("ventana", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> invitar(j, x, StringArgumentType.getString(x, "ventana")))))
		);
	}

	private static void invitar(ServerPlayer j, CommandContext<CommandSourceStack> c, String ventana) {
		UUID id = Comandos.pedido(j, c);
		String dice = id == null ? null : Juegos.invitar(j, id);
		if (dice == null) {
			return; // O no se sabe a quién, o ya tiene delante el menú para elegir un juego.
		}
		if (ventana.equals(LISTA)) {
			abrir(j, dice);
		} else if (ventana.equals(MenuAmigos.FICHA)) {
			MenuAmigos.ficha(j, id, dice);
		} else {
			j.sendSystemMessage(Texto.aviso("&f" + dice));
		}
	}

	/** Para quien ya participa: sus amigos en línea que aún no. */
	private static List<ActionButton> amigos(ServerPlayer j) {
		return Amistades.ordenados(j.getUUID()).stream().filter(id -> Amistades.enLinea(j.getUUID(), id) && Juegos.invitable(j, id)).limit(OFRECIDOS)
			.map(id -> Ventanas.deJugador(Parcelas.nombre(id), "&aInvitar a &f" + Parcelas.nombre(id), "&7Recibirá una tarjeta para participar", ANCHO, orden("/juegos invitar " + id + " " + LISTA))).toList();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, null);
	}

	/** @param aviso lo que acaba de pasar, o null */
	static void abrir(ServerPlayer j, String aviso) {
		List<ActionButton> botones = new ArrayList<>();
		List<DialogBody> cuerpo = new ArrayList<>();
		Partida p = Juegos.actual();
		if (Marcador.apagado() && !Juegos.juega(j)) {
			cuerpo.add(texto("&fLos juegos están desactivados por ahora."));
		} else if (p == null) {
			elegir(j, aviso);
			return;
		} else {
			boolean juega = Juegos.juega(j), espera = Juegos.enEspera(), apuntado = espera && Juegos.apuntado(j);
			List<String> quienes = Juegos.participantes();
			cuerpo.add(Ventanas.cifras(
				new Ventanas.Cifra(p.tipo.nombre, espera ? "Empieza en " + Juegos.faltan() + " s" : Juegos.acabada() ? "Ha terminado" : "En juego").con("juego_" + p.tipo.clave()),
				new Ventanas.Cifra("Participantes", String.valueOf(quienes.size()))
			));
			cuerpo.add(texto((aviso == null ? "" : "&e" + aviso + "\n") + (apuntado ? "&aParticipas. &fViajarás a la partida al empezar.\n" : juega ? "&aEstás en la partida.\n" : "") + "&7" + p.tipo.reglas));
			if (!quienes.isEmpty()) {
				cuerpo.add(participantes(quienes));
			}
			if (juega) {
				botones.add(boton("&cSalir de la partida", "&7Recuperas tu inventario y vuelves a donde estabas", ANCHO, orden("/juegos salir")));
			} else if (apuntado) {
				botones.add(boton("&cSalir de la lista", "&7Puedes volver a unirte antes de que empiece", ANCHO, orden("/juegos salir")));
				botones.addAll(amigos(j));
			} else if (espera) {
				botones.add(Ventanas.principal(Viajes.estaEnCasa(j) ? boton("&a&lParticipar", "&7Tu inventario queda guardado y vuelves a donde estabas", ANCHO, orden("/juegos participar"))
					: boton("&a&lIr a la ciudad y participar", "&7Espera cinco segundos sin moverte", ANCHO, orden("/juegos participar"))));
			} else if (!Juegos.acabada()) {
				botones.add(Ventanas.principal(boton("&a&lVer la partida", "&7Volando sobre el escenario y con tomates", ANCHO, orden("/juegos participar"))));
			}
		}
		if (j.getUUID().equals(Marcador.campeon()) && Caprichos.Clase.TITULO.puesto(j.getUUID()) != Marcador.MAQUINA) {
			botones.add(boton("name_tag", "&dPonerme el título Máquina", "&7Lo tienes hasta el lunes por ganar la semana pasada", ANCHO, orden("/juegos titulo")));
		}
		boolean sola = botones.isEmpty();
		botones.add(Ventanas.discreto(boton("Clasificación", null, ANCHO, orden("/juegos clasificacion"))));
		Ventanas.abrir(j, TITULO, true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", null, sola ? 120 : 100, null), 1);
	}

	/** Sus caras y sus nombres, de dos en dos. */
	private static DialogBody participantes(List<String> quienes) {
		List<List<MutableComponent>> filas = new ArrayList<>();
		int van = quienes.size() > A_LA_VISTA ? A_LA_VISTA - 1 : quienes.size();
		for (int i = 0; i < van; i += 2) {
			filas.add(i + 1 < van ? List.of(jugador(quienes.get(i)), jugador(quienes.get(i + 1))) : List.of(jugador(quienes.get(i)), van < quienes.size() ? Texto.de("&7Y " + (quienes.size() - van) + " más") : Texto.de("")));
		}
		return tabla("Participantes:260, ", filas);
	}

	/** Sin ninguna partida en marcha: los juegos delante, y de lo demás, lo justo. */
	private static void elegir(ServerPlayer j, String aviso) {
		List<ActionButton> botones = new ArrayList<>();
		for (Tipo k : Tipo.values()) {
			if (!k.convocable()) {
				continue;
			}
			String falta = Juegos.falta(j, k);
			String nombre = falta == null ? "&a" + k.nombre : "&7" + k.nombre + (Bedrock.es(j) || Modpack.de(j) == Modpack.Estado.NO ? "" : " &e" + falta);
			String ayuda = falta != null ? "&fDisponible en &e" + falta : "&f" + k.breve + "\n&7" + switch (k.minimo()) {
				case 1 -> "Desde 1 jugador";
				case 2 -> "Desde 2 jugadores";
				default -> "Desde 3 jugadores";
			};
			botones.add(Ventanas.con(boton(DIBUJOS.getOrDefault(k.clave(), "tnt"), nombre, ayuda, MEDIO, orden("/juegos convocar " + k.clave())), "figura=juego_" + k.clave()));
		}
		botones.add(Ventanas.discreto(boton("gold_ingot", "Clasificación", "&7Puntos de la semana y récords", MEDIO, orden("/juegos clasificacion"))));
		botones.add(Ventanas.discreto(boton("clock", "Eventos", "&7Qué se hace y qué se gana", MEDIO, orden("/juegos eventos"))));
		Ventanas.abrir(
			j, TITULO, true, DialogAction.CLOSE,
			List.of(
				texto((aviso == null ? "&fElige un juego." : "&e" + aviso) + " &fTu inventario queda guardado."),
				Ventanas.despues(Ventanas.cifras(new Ventanas.Cifra("Torneo", Torneo.cuando()).con("torneo"), new Ventanas.Cifra("Asalto del Rey Creeper", Asalto.cuando()).con("asalto"), new Ventanas.Cifra("Noche de caza", Caza.fecha()).con("caza")))
			),
			List.of(), botones, boton("Cerrar", null, 100, null), 3
		);
	}

	static void eventos(ServerPlayer j) {
		Ventanas.abrir(
			j, "&6&l" + EVENTOS, true, DialogAction.CLOSE,
			List.of(
				Novedades.apartado("golden_helmet;fondo=torneo", "Torneo · " + Torneo.cuando(), List.of(
					"Tres juegos seguidos. Gana &e¤" + Torneo.participar() + " &fpor participar.", "Podio: &e¤" + Torneo.total(0) + "&f, &e¤" + Torneo.total(1) + " &fy &e¤" + Torneo.total(2) + "&f, y &euna tirada gratis&f."
				)),
				Novedades.apartado("creeper_head;fondo=asalto", "Asalto del Rey Creeper · " + Asalto.cuando(), List.of(
					"Gana &e¤" + Asalto.PARTICIPAR + " &fpor participar.", Marcador.asaltado(j.getUUID()) ? "&aYa tienes el premio de esta semana." : "Si lo derrotáis, &e¤" + Asalto.GANAR + " &fy &euna tirada gratis&f."
				)),
				Novedades.apartado("crossbow;fondo=caza", "Noche de caza · " + Caza.fecha(), List.of(
					"Tres criaturas gigantes. Gana &e¤" + Caza.PARTICIPAR + " &fpor participar.", "Por cada una que ayudes a vencer, &e¤" + Caza.MONEDAS + " &fmás.",
					"Escribe &e/caza &fpara encontrarlas."
				))
			),
			List.of(), List.of(Ventanas.discreto(boton("gold_ingot", "Clasificación", "&7Puntos de la semana y récords", MEDIO, orden("/juegos clasificacion")))), boton("Volver", null, MEDIO, orden("/juegos")), 2
		);
	}

	/** Los puntos de la semana y los récords. */
	static void clasificacion(ServerPlayer j) {
		List<DialogBody> cuerpo = new ArrayList<>(List.of(texto("&fEl lunes, el primer puesto gana &e¤" + Marcador.PREMIO + " &fy un título.")));
		cuerpo.add(Ventanas.podio(j, "Puntos", Marcador.clasificacion()));
		List<List<MutableComponent>> marcas = new ArrayList<>();
		if (Marcador.campeon() != null) {
			marcas.add(List.of(Texto.de("&fÚltima semana"), jugador(Parcelas.nombre(Marcador.campeon())), Texto.de("&eCampeón")));
		}
		for (Tipo k : Tipo.values()) {
			Marcador.Marca m = k.conMarca() ? Marcador.marca(k.clave()) : null;
			if (m != null) {
				marcas.add(List.of(Texto.de("&f" + k.nombre), jugador(Parcelas.nombre(m.quien)), Texto.de("&e" + k.medida(m.valor))));
			}
		}
		if (!marcas.isEmpty()) {
			cuerpo.add(tabla("Récords:190,Jugador:200,Marca", marcas));
		}
		Ventanas.abrir(
			j, "&6&l" + CLASIFICACION, true, DialogAction.CLOSE, cuerpo, List.of(),
			List.of(Ventanas.discreto(boton("iron_sword", "Combates", "&7Quién ha ganado más", MEDIO, orden("/clasificacion")))), boton("Volver", null, MEDIO, orden("/juegos")), 2
		);
	}
}
