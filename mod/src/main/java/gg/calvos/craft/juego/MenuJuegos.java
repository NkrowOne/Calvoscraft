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
import java.util.stream.Stream;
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
	private static final int OFRECIDOS = 3;
	/** Se ha pulsado en esta ventana: se vuelve a ella. */
	private static final String LISTA = "lista";
	/** El objeto de cada juego en su tarjeta, por el nombre de su orden. */
	static final Map<String, String> DIBUJOS = Map.of(
		"calva", "cod", "menu", "wind_charge", "patata", "baked_potato", "esbirros", "iron_axe", "dice", "breeze_rod", "brocha", "orange_dye", "guardia", "iron_sword"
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
			return; // O no se sabe a quién, o ya tiene delante el menú para votar o apuntarse.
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
	private static List<ActionButton> amigos(ServerPlayer j, int ancho) {
		return Amistades.ordenados(j.getUUID()).stream().filter(id -> Amistades.enLinea(j.getUUID(), id) && Juegos.invitable(j, id)).limit(OFRECIDOS)
			.map(id -> Ventanas.deJugador(Parcelas.nombre(id), "&aInvitar a &f" + Parcelas.nombre(id), "&7Recibirá una tarjeta para participar", ancho, orden("/juegos invitar " + id + " " + LISTA))).toList();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, null);
	}

	/** @param aviso lo que acaba de pasar, o null */
	static void abrir(ServerPlayer j, String aviso) {
		Camino.orden(j, "juegos", () -> ahora(j, aviso));
	}

	private static void ahora(ServerPlayer j, String aviso) {
		List<ActionButton> botones = new ArrayList<>();
		List<DialogBody> cuerpo = new ArrayList<>();
		Partida p = Juegos.actual();
		if (Marcador.apagado() && !Juegos.juega(j)) {
			cuerpo.add(texto("&fLos juegos están desactivados por ahora."));
		} else if (Juegos.votacion() instanceof Votacion v) {
			votar(j, v, aviso);
			return;
		} else if (p == null) {
			esperar(j);
			return;
		} else {
			boolean juega = Juegos.juega(j), espera = Juegos.enEspera(), apuntado = espera && Juegos.apuntado(j);
			List<String> quienes = Juegos.participantes();
			cuerpo.add(Ventanas.cifras(
				new Ventanas.Cifra(p.tipo.nombre, espera ? "Empieza en " + Juegos.faltan() + " s" : Juegos.acabada() ? "Ha terminado" : "En juego").con("juego_" + p.tipo.clave()),
				new Ventanas.Cifra("Participantes", quienes.size() + (espera && Juegos.deGuardia() ? " de " + Juegos.CUPO : ""))
			));
			cuerpo.add(texto((aviso == null ? "" : "&e" + aviso + "\n") + (apuntado ? "&aParticipas. &fViajarás a la partida al empezar.\n" : juega ? "&aEstás en la partida.\n" : "") + "&7" + p.tipo.reglas()));
			if (!quienes.isEmpty()) {
				cuerpo.add(participantes(quienes));
			}
			if (juega) {
				botones.add(boton("&cSalir de la partida", "&7Recuperas tu inventario y vuelves a donde estabas", ANCHO, orden("/juegos salir")));
			} else if (espera && !apuntado && Juegos.porElRecord()) {
				cuerpo.add(texto("&fJuega por el récord. Podrás ver la partida en &e" + Juegos.faltan() + " s&f."));
			} else if (espera && Juegos.completa(j)) {
				cuerpo.add(texto("&fLa guardia está completa. Podrás verla en &e" + Juegos.faltan() + " s&f."));
			} else if (apuntado) {
				if (Juegos.puedeAdelantar(j)) {
					botones.add(Ventanas.principal(boton("&a&lEmpezar ya", "&7Sin esperar a nadie más", ANCHO, orden("/juegos guardia"))));
				}
				botones.add(boton("&cSalir de la lista", "&7Puedes volver a unirte antes de que empiece", ANCHO, orden("/juegos salir")));
				botones.addAll(amigos(j, ANCHO));
			} else if (espera) {
				botones.add(Ventanas.principal(Viajes.estaEnCasa(j) ? boton("&a&lParticipar", "&7Tu inventario queda guardado y vuelves a donde estabas", ANCHO, orden("/juegos participar"))
					: boton("&a&lIr a la ciudad y participar", "&7Espera cinco segundos sin moverte", ANCHO, orden("/juegos participar"))));
			} else if (!Juegos.acabada()) {
				botones.add(Ventanas.principal(boton("&a&lVer la partida", "&7Desde la grada" + (Juegos.porElRecord() || Juegos.deGuardia() ? "" : " y con tomates"), ANCHO, orden("/juegos participar"))));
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

	/** Los tres que se pueden votar. Votar es apuntarse; se puede cambiar de voto hasta el sorteo. */
	private static void votar(ServerPlayer j, Votacion v, String aviso) {
		Integer mio = v.voto(j);
		List<ActionButton> botones = new ArrayList<>();
		for (int i = 0; i < v.opciones.size(); i++) {
			Tipo k = v.opciones.get(i);
			int votos = v.votos(i);
			boolean suyo = mio != null && mio == i;
			String cuantos = votos == 0 ? "" : votos == 1 ? "1 voto" : votos + " votos";
			botones.add(tarjeta(k, (suyo ? "&a" : "&f") + k.nombre + (sinDetalle(j) && votos > 0 ? " &7(" + cuantos + ")" : ""), "&f" + k.breve() + "\n" + (suyo ? "&aTu voto" + (votos > 1 ? " y " + (votos - 1) + " más" : "") : votos == 0 ? "&7Desde " + Math.max(Votacion.MINIMO, k.minimo()) + " jugadores" : "&e" + cuantos), "/juegos votar " + k.clave()));
		}
		if (mio != null) {
			botones.addAll(amigos(j, MEDIO));
			botones.add(Ventanas.discreto(boton("&cSalir de la lista", "&7Retiras tu voto y no participas", MEDIO, orden("/juegos salir"))));
		}
		Ventanas.abrir(
			j, TITULO, true, DialogAction.CLOSE,
			List.of(texto((aviso != null ? "&e" + aviso : v.otra() ? "&f¿Otra partida? Vota un juego." : mio == null ? "&fVota el próximo juego y participas." : "&fYa participas. Puedes cambiar tu voto.") + " Se sortea entre todos los votos en &e" + Juegos.faltan() + " s&f." + (Viajes.estaEnCasa(j) ? "" : "\n&7Se juega en la ciudad: al votar, viajas allí."))),
			List.of(), botones, boton("Cerrar", null, 100, null), 3
		);
	}

	/** El menú de quien no tiene dibujos en los botones: ahí, el nombre lo dice entero. */
	private static boolean sinDetalle(ServerPlayer j) {
		return Bedrock.es(j) || Modpack.de(j) == Modpack.Estado.NO;
	}

	/** Con cuánta gente en el servidor se propone. Para jugarlo pueden bastar menos: es lo que dicen sus reglas. */
	private static String desde(Tipo k) {
		return k == Tipo.GUARDIA ? "De 1 a " + Juegos.CUPO + " jugadores" : "Desde " + Votacion.desde(k) + " conectados";
	}

	private static ActionButton tarjeta(Tipo k, String nombre, String ayuda, String comando) {
		return Ventanas.con(boton(DIBUJOS.getOrDefault(k.clave(), "tnt"), nombre, ayuda, MEDIO, orden(comando)), "figura=juego_" + k.clave());
	}

	/** Sin ninguna partida en marcha: cuándo se vota la siguiente y cómo se juega a cada uno. */
	private static void esperar(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>();
		for (Tipo k : Tipo.values()) {
			if (!k.convocable()) {
				continue;
			}
			boolean solo = k.conMarca() && Juegos.ocupado() == null, guardia = k == Tipo.GUARDIA && Juegos.sinRato() == null;
			String nombre = k == Tipo.GUARDIA && sinDetalle(j) ? "La guardia" : k.nombre; // Entero no cabe en un botón de Minecraft.
			botones.add(tarjeta(k, (solo || guardia ? "&a" : "&f") + nombre, "&f" + k.breve() + "\n" + (solo ? "&aJuega por el récord" : (guardia ? "&a" : "&7") + desde(k) + (guardia ? ", cuando quieras" : "")), "/juegos reglas " + k.clave()));
		}
		botones.add(Ventanas.con(boton("clock", "&a" + Contrarreloj.NOMBRE, "&fPor los tejados o en barca\n&aCuando quieras", MEDIO, orden("/contrarreloj")), "figura=" + Contrarreloj.FIGURA));
		botones.add(Ventanas.discreto(boton("gold_ingot", "Clasificación", "&7Puntos de la semana y récords", MEDIO, orden("/juegos clasificacion"))));
		botones.add(Ventanas.avisa(Ventanas.discreto(boton("clock", "Eventos", "&7Qué se hace y qué se gana", MEDIO, orden("/juegos eventos"))), Perfil.hayEvento()));
		Ventanas.abrir(
			j, TITULO, true, DialogAction.CLOSE,
			List.of(
				Ventanas.cifras(new Ventanas.Cifra("Próxima votación", Juegos.cuando())),
				Ventanas.despues(Ventanas.cifras(new Ventanas.Cifra("Torneo", Torneo.cuando()).con("torneo"), new Ventanas.Cifra("Asalto del Rey Creeper", Asalto.cuando()).con("asalto"), new Ventanas.Cifra("Noche de caza", Caza.fecha()).con("caza")))
			),
			List.of(), botones, boton("Cerrar", null, 100, null), 3
		);
	}

	/** Cómo se juega a uno y, si admite jugar por el récord, las marcas y el botón. */
	static void reglas(ServerPlayer j, Tipo k) {
		if (k == Tipo.GUARDIA) {
			guardia(j);
			return;
		}
		Marcador.Marca m = k.conMarca() ? Marcador.marca(k.clave()) : null;
		List<Ventanas.Cifra> cifras = new ArrayList<>(List.of(new Ventanas.Cifra(k.nombre, desde(k)).con("juego_" + k.clave())));
		if (m != null) {
			cifras.add(new Ventanas.Cifra("Récord de " + Parcelas.nombre(m.quien), k.medida(m.valor)));
			int mia = Marcador.propia(k.clave(), j.getUUID());
			if (!m.quien.equals(j.getUUID())) {
				cifras.add(new Ventanas.Cifra("Tu mejor marca", mia == 0 ? "Ninguna" : k.medida(mia)));
			}
		}
		String ocupado = Juegos.ocupado();
		List<ActionButton> botones = k.conMarca() && ocupado == null ? List.of(Ventanas.principal(boton("&a&lJugar por el récord", "&7Sin compañía y sin monedas", ANCHO, orden("/juegos solo " + k.clave())))) : List.of();
		Ventanas.abrir(
			j, TITULO, true, DialogAction.CLOSE, List.of(Ventanas.cifras(cifras.toArray(new Ventanas.Cifra[0])), texto("&f" + k.reglas() + "\n&7Tu inventario queda guardado mientras juegas." + (k.conMarca() && ocupado != null ? "\n&e" + ocupado + ": podrás jugar por el récord después." : ""))),
			List.of(), botones, boton("Volver", null, MEDIO, orden("/juegos")), 1
		);
	}

	/** La ficha de la guardia: qué es, lo que se gana, las marcas y el botón para empezarla. */
	private static void guardia(ServerPlayer j) {
		Tipo k = Tipo.GUARDIA;
		List<DialogBody> cuerpo = new ArrayList<>(List.of(Ventanas.cifras(new Ventanas.Cifra(k.nombre, desde(k)).con("juego_" + k.clave()))));
		int sin = Marcador.cabe(j.getUUID(), Guardia.premio(false)), con = Marcador.cabe(j.getUUID(), Guardia.premio(true));
		String ocupado = Juegos.sinRato();
		cuerpo.add(texto("&f" + k.reglas() + "\nCada vez cambia una regla: a oscuras, solo arqueros, sin escudo o una horda."
			+ (con == 0 ? "" : "\nGana hasta &e¤" + sin + " &fsi juegas a solas y hasta &e¤" + con + " &fcada uno en grupo.")
			+ "\n&7Al empezar, avisamos a tus amigos conectados. Tu inventario queda guardado mientras juegas."
			+ (ocupado == null ? "" : "\n&e" + ocupado + ": podrás empezar la guardia después.")));
		List<List<MutableComponent>> marcas = new ArrayList<>();
		for (String clave : List.of(Guardia.A_SOLAS, Guardia.JUNTOS)) {
			String como = clave.equals(Guardia.A_SOLAS) ? " a solas" : " en grupo";
			Marcador.Marca m = Marcador.marca(clave);
			int mia = Marcador.propia(clave, j.getUUID());
			marcas.addAll(record("Récord" + como, m));
			if (mia > 0 && m != null && !(mia == m.valor && (m.quien.equals(j.getUUID()) || m.con.contains(j.getUUID())))) {
				marcas.add(fila("Tu marca" + como, j.getGameProfile().name(), mia));
			}
		}
		if (!marcas.isEmpty()) {
			cuerpo.add(tabla("Marcas:190,Jugador:200,Oleadas", marcas));
		}
		Ventanas.abrir(
			j, TITULO, true, DialogAction.CLOSE, cuerpo, List.of(),
			ocupado == null ? List.of(Ventanas.principal(boton("&a&lEmpezar la guardia", "&7Pueden unirse hasta tres jugadores más", ANCHO, orden("/juegos guardia")))) : List.of(), boton("Volver", null, MEDIO, orden("/juegos")), 1
		);
	}

	private static List<MutableComponent> fila(String que, String quien, int oleadas) {
		return List.of(Texto.de("&f" + que), jugador(quien), Texto.de("&e" + Tipo.GUARDIA.medida(oleadas)));
	}

	/** Un récord de la guardia: si es de un grupo, una fila para cada uno. Ninguna, si aún no lo hay. */
	private static List<List<MutableComponent>> record(String que, Marcador.Marca m) {
		List<List<MutableComponent>> l = new ArrayList<>();
		if (m != null) {
			l.add(fila(que, Parcelas.nombre(m.quien), m.valor));
			m.con.forEach(id -> l.add(fila("&7Junto a", Parcelas.nombre(id), m.valor)));
		}
		return l;
	}

	static void eventos(ServerPlayer j) {
		DialogBody fiesta = Fiestas.evento();
		Ventanas.abrir(
			j, "&6&l" + EVENTOS, true, DialogAction.CLOSE,
			Stream.concat(Stream.ofNullable(fiesta), Stream.of(
				Novedades.apartado("golden_helmet;dibujo=clasificacion;fondo=torneo", "Torneo · " + Torneo.cuando(), List.of(
					"Tres juegos seguidos, desde &e" + Torneo.MINIMO + " jugadores&f. Gana &e¤" + Torneo.participar() + " &fpor participar.", "Podio: &e¤" + Torneo.total(0) + "&f, &e¤" + Torneo.total(1) + " &fy &e¤" + Torneo.total(2) + "&f, y &euna tirada gratis &fen la Calvomática."
				)),
				Novedades.apartado("creeper_head;dibujo=juego_creeper;fondo=asalto", "Asalto del Rey Creeper · " + Asalto.cuando(), List.of(
					"Gana &e¤" + Asalto.PARTICIPAR + "&f, 2 diamantes y experiencia por participar.", Marcador.asaltado(j.getUUID()) ? "&aYa tienes el premio de esta semana." : "Si lo derrotáis, &e¤" + Asalto.GANAR + "&f, &euna tirada gratis&f, más objetos y quizá una &epieza exclusiva&f."
				)),
				Novedades.apartado("crossbow;dibujo=arsenal;fondo=caza", "Noche de caza · " + Caza.fecha(), List.of(
					"Tres criaturas gigantes. Gana &e¤" + Caza.PARTICIPAR + " &fpor participar.", "Por cada una que ayudes a vencer, &e¤" + Caza.MONEDAS + " &fmás.",
					"Escribe &e/caza &fpara encontrarlas."
				))
			)).toList(),
			List.of(), List.of(Ventanas.discreto(boton("gold_ingot", "Clasificación", "&7Puntos de la semana y récords", MEDIO, orden("/juegos clasificacion")))), boton("Volver", null, MEDIO, orden("/juegos")), 2
		);
	}

	/** Los puntos de la semana y los récords. */
	static void clasificacion(ServerPlayer j) {
		List<DialogBody> cuerpo = new ArrayList<>(List.of(texto("&fEl lunes, el primer puesto gana &e¤" + Marcador.PREMIO + " &fy un título, si han puntuado al menos " + Marcador.MINIMO + " jugadores.")));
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
		marcas.addAll(record("La guardia, a solas", Marcador.marca(Guardia.A_SOLAS)));
		marcas.addAll(record("La guardia, en grupo", Marcador.marca(Guardia.JUNTOS)));
		if (!marcas.isEmpty()) {
			cuerpo.add(tabla("Récords:190,Jugador:200,Marca", marcas));
		}
		Ventanas.abrir(
			j, "&6&l" + CLASIFICACION, true, DialogAction.CLOSE, cuerpo, List.of(),
			List.of(Ventanas.discreto(boton("iron_sword", "Combates", "&7Quién ha ganado más", MEDIO, orden("/clasificacion")))), boton("Volver", null, MEDIO, orden("/juegos")), 2
		);
	}
}
