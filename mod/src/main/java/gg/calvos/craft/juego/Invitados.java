package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.math.Transformation;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Vida;
import gg.calvos.craft.red.AvisoPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Trae a un amigo. Quien acaba de llegar dice quién lo ha invitado y, cuando lleva {@link #HORAS} horas de juego, los dos ganan lo mismo: monedas, un título
 * y un teléfono de lata a juego, uno de cada color (herramientas/generar_lata.py). Si los llevan puestos y están cerca, los une un cordel.
 */
public final class Invitados {
	static final String TITULO = "Trae a un amigo", QUIEN = "¿Quién te ha invitado?", FIGURA = "latas";
	static final int HORAS = 3, PAGA = 500;
	/** Los amigos por los que se cobra en {@link #MES} días. El título y el teléfono de lata se consiguen con el primero. */
	static final int TOPE = 5;
	static final Caprichos.Capricho UNA_Y_CARNE = new Caprichos.Capricho("unaycarne", "Uña y carne", 0, 0xFF9C9C);
	/** Lo que va por la segunda parte de «/amigos». */
	static final String ABRIR = "/amigos invitar", DECIR = "/amigos invitado";
	/** En minutos. Para probar: -Dcalvoscraft.invitados=2 */
	private static final int META = Integer.getInteger("calvoscraft.invitados", HORAS * 60);
	private static final int MES = 30, PLAZO = 7, AVISO = 9 * 20;
	private static final long DIA = 24 * 60 * 60_000L;
	private static final String MOTIVO = "Trae a un amigo", DIRECCION = "minecraft.calvos.gg";
	/** Hasta dónde llega el cordel, y cada cuánto se dibuja. */
	private static final double ALCANCE = 6, PASO = 0.15;
	private static final int CADA = 2;
	/** Lo que mide la figura del cordel, en bloques, y lo que se separa de la cabeza el nudo de cada lata. */
	private static final double CORDEL = 47 / 16.0, OREJA = 0.44;
	private static final DustParticleOptions PUNTO = new DustParticleOptions(0xE2CC9E, 0.3F);
	/** Los que se ven ahora, por quien llegó con un amigo. */
	private static final Map<UUID, Display.ItemDisplay> CORDELES = new HashMap<>();

	/** El de quien invita y el de quien llega. */
	enum Lata {
		NARANJA("Teléfono de lata naranja", "&6", 0xEE7622, "Por traer a un amigo a CalvosCraft"), AZUL("Teléfono de lata azul", "&b", 0x287CE2, "Por venir con un amigo a CalvosCraft");

		final String nombre;
		final int color;
		private final String letra, motivo;

		Lata(String nombre, String letra, int color, String motivo) {
			this.nombre = nombre;
			this.letra = letra;
			this.color = color;
			this.motivo = motivo;
		}

		String modelo() {
			return "gorro_lata_" + (this == NARANJA ? "naranja" : "azul");
		}

		private int bit() {
			return 1 << this.ordinal();
		}

		boolean ganada(UUID id) {
			return (Parcelas.cuenta(id).latas & this.bit()) != 0;
		}

		ItemStack objeto(ServerPlayer j) {
			return Recompensas.gorro(j, this.letra + this.nombre, this.motivo, this.modelo(), this.color);
		}

		private boolean puesta(ServerPlayer j) {
			ItemStack i = j.getItemBySlot(EquipmentSlot.HEAD);
			Component n = i.isEmpty() ? null : i.get(DataComponents.ITEM_NAME);
			return n != null && n.getString().equals(this.nombre) && j.getUUID().equals(Recompensas.dueno(i));
		}

		private boolean perdida(ServerPlayer j) {
			return this.ganada(j.getUUID()) && Coleccion.donde(j, Coleccion.es(this.nombre)) == Coleccion.Sitio.NINGUNO;
		}
	}

	private Invitados() {
	}

	// --- Quién invita a quién -------------------------------------------------------------------------------------

	/** Lo que lleva jugado, con cualquiera de sus dos cuentas si las ha unido. */
	private static int minutos(UUID id) {
		UUID otra = Cuentas.bedrock(id);
		return Math.max(0, Parcelas.cuenta(id).activo) + (otra == null ? 0 : Math.max(0, Parcelas.cuenta(otra).activo));
	}

	private static long alta(UUID id) {
		UUID otra = Cuentas.bedrock(id);
		return otra == null ? Antiguedad.alta(id) : Math.min(Antiguedad.alta(id), Antiguedad.alta(otra));
	}

	private static boolean nuevo(UUID id) {
		return minutos(id) < META && System.currentTimeMillis() - alta(id) < PLAZO * DIA;
	}

	/** Si aún está en la bienvenida: las ventanas vuelven a ella. */
	private static boolean llega(ServerPlayer j) {
		return Seguimiento.estrena(j) && minutos(j.getUUID()) < 2;
	}

	/** Si todavía puede decir quién lo ha invitado. */
	static boolean puedeDecirlo(UUID id) {
		return Parcelas.cuenta(id).invitador == null && nuevo(id);
	}

	/** Si aún puede ganar lo de quien llega con un amigo. */
	static boolean recien(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.invitador == null ? nuevo(id) : !c.invitadorPagado;
	}

	/** Por qué ya no puede decir quién lo ha invitado, o null. */
	private static String yaNo(UUID yo) {
		UUID el = Parcelas.cuenta(yo).invitador;
		return el != null ? "Ya has dicho que te ha invitado " + Parcelas.nombre(el) + "." : nuevo(yo) ? null : "Solo puede decirlo quien acaba de llegar: en sus primeros " + PLAZO + " días y antes de jugar " + HORAS + " horas.";
	}

	/** Por qué no puede ser esa persona, o null. */
	private static String impide(UUID yo, UUID quien) {
		String yaNo = yaNo(yo);
		return yaNo != null ? yaNo
			: quien.equals(yo) ? "Esa es tu cuenta. Elige a otro jugador."
			: alta(quien) >= alta(yo) ? Parcelas.nombre(quien) + " ha llegado después que tú. Elige a quien te ha invitado." : null;
	}

	private static final Buscador.Uso A_QUIEN = Buscador.uso(new Buscador.Uso(
		"invitado", QUIEN, "Cuando juegues " + HORAS + " horas, ganaréis los dos ¤" + PAGA + ", un título y un teléfono de lata a juego.", DECIR + " %s",
		j -> Ventanas.conectados(j).stream().map(Parcelas::buscar).filter(id -> id != null && alta(id) < alta(j.getUUID())), h -> h.cuenta() + (h.enLinea() ? " · En línea" : ""), ABRIR
	));

	static LiteralArgumentBuilder<CommandSourceStack> invitar() {
		return literal("invitar").executes(c -> Comandos.con(c, (j, x) -> abrir(j))).then(literal("recuperar").executes(c -> Comandos.con(c, (j, x) -> recuperar(j))));
	}

	static LiteralArgumentBuilder<CommandSourceStack> invitado() {
		return literal("invitado").executes(c -> Comandos.con(c, (j, x) -> elegir(j, "", null))).then(
			argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES).executes(c -> Comandos.con(c, (j, x) -> decir(j, x, false))).then(literal("confirmar").executes(c -> Comandos.con(c, (j, x) -> decir(j, x, true))))
		);
	}

	private static void elegir(ServerPlayer j, String escrito, String error) {
		if (puedeDecirlo(j.getUUID())) {
			Buscador.abrir(j, A_QUIEN, escrito, error);
		} else {
			abrir(j, error != null ? error : yaNo(j.getUUID()));
		}
	}

	private static void decir(ServerPlayer j, CommandContext<CommandSourceStack> c, boolean seguro) {
		String escrito = StringArgumentType.getString(c, "jugador");
		UUID yo = j.getUUID(), id = Buscador.elegido(escrito);
		if (id == null) {
			elegir(j, escrito, null);
			return;
		}
		UUID quien = Cuentas.titular(id);
		String impide = impide(yo, quien), nombre = Parcelas.nombre(quien);
		if (impide != null) {
			elegir(j, "", impide);
			return;
		}
		if (!seguro) {
			Ventanas.abrir(
				j, "&l¿Te ha invitado " + nombre + "?", true, DialogAction.CLOSE, List.of(texto("&fCuando juegues &e" + HORAS + " horas&f, &b" + nombre + "&f y tú recibiréis el premio. Si confirmas, ya no podrás elegir a otra persona.")), List.of(),
				List.of(principal(boton("&aSí, confirmar", null, 150, orden(DECIR + " " + quien + " confirmar"))), boton("&fElegir a otro jugador", null, 150, orden(DECIR))), null, 2
			);
			return;
		}
		Parcelas.cambiarVarios(x -> {
			x.apply(yo).invitador = quien;
			x.apply(quien).invitados.put(yo, 0L);
		});
		Amistades.pedir(yo, quien);
		String mio = Parcelas.nombre(yo);
		ServerPlayer q = Amistades.conectado(quien);
		if (q != null) {
			Notificaciones.decir(q, Notificaciones.Tipo.AMIGOS, Texto.aviso("&b" + mio + " &fdice que lo has invitado tú. Cuando juegue " + HORAS + " horas, ganaréis los dos un premio. ").append(Texto.boton("&a[Ver a mis invitados]", ABRIR, "&7Cuánto lleva cada uno")));
		} else {
			Buzon.dejar(quien, "amigos", mio + " dice que lo has invitado tú", "Ganaréis un premio cuando juegue " + HORAS + " horas", ABRIR);
		}
		Ventanas.abrir(
			j, "&l" + TITULO, true, DialogAction.CLOSE,
			List.of(texto("&fTe ha invitado &b" + nombre + "&f. Le hemos enviado también tu solicitud de amistad."), premio(), Ventanas.barra(minutos(yo), META, "&fHas jugado " + duracion(minutos(yo)) + " de " + HORAS + " h")), List.of(),
			List.of(principal(llega(j) ? boton("&aContinuar", null, 220, Ventanas.propia(Ventanas.BIENVENIDA)) : boton("&aCerrar", null, 220, null))), null, 1
		);
	}

	/** Al entrar por segunda vez, si no lo dijo en la bienvenida. Una sola vez. @return si lo ha preguntado */
	static boolean preguntar(ServerPlayer j) {
		UUID id = j.getUUID();
		if (Parcelas.cuenta(id).invitadoPreguntado || !puedeDecirlo(id)) {
			return false;
		}
		Parcelas.cambiar(id, c -> c.invitadoPreguntado = true);
		j.sendSystemMessage(Texto.aviso("&f¿Te ha invitado un amigo? Di quién es y ganaréis un premio los dos. ").append(Texto.boton("&a[Elegir a mi amigo]", DECIR, "&7¤" + PAGA + ", un título y un adorno para cada uno")));
		return true;
	}

	/** Al unir una cuenta de Bedrock con la de Java, sus invitados y quien la invitó pasan a la que se va a usar. */
	static void trasladar(UUID bedrock, UUID java) {
		boolean vale = nuevo(java);
		Parcelas.cambiarVarios(c -> {
			Parcelas.Cuenta deja = c.apply(bedrock), usa = c.apply(java);
			for (UUID id : List.copyOf(deja.invitados.keySet())) {
				long cuando = deja.invitados.remove(id);
				if (!id.equals(java)) {
					usa.invitados.merge(id, cuando, Math::max);
					c.apply(id).invitador = java;
				}
			}
			usa.invitados.remove(bedrock);
			if (java.equals(deja.invitador) || bedrock.equals(usa.invitador)) { // Es la misma persona.
				(java.equals(deja.invitador) ? deja : usa).invitadorPagado = true;
			}
			if (deja.invitador != null && !deja.invitador.equals(java)) {
				Parcelas.Cuenta suya = c.apply(deja.invitador);
				Long cuando = suya.invitados.remove(bedrock);
				if (usa.invitador == null && cuando != null && (deja.invitadorPagado || vale)) {
					usa.invitador = deja.invitador;
					usa.invitadorPagado = deja.invitadorPagado;
					suya.invitados.put(java, cuando);
				}
				deja.invitadorPagado = true;
			}
			usa.latas |= deja.latas;
			if (usa.latas != 0) {
				usa.titulos.add(UNA_Y_CARNE.clave());
			}
		});
	}

	// --- El premio --------------------------------------------------------------------------------------------------

	/** Cada minuto de juego de alguien: puede ser el que le faltaba a él o a quien ha invitado. */
	static void minuto(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		if (c.invitador != null && !c.invitadorPagado) {
			comprobar(id);
		}
		if (c.invitados.containsValue(0L)) {
			c.invitados.entrySet().stream().filter(e -> e.getValue() == 0).map(Map.Entry::getKey).toList().forEach(Invitados::comprobar);
		}
	}

	private static void comprobar(UUID invitado) {
		Parcelas.Cuenta c = Parcelas.cuenta(invitado);
		UUID quien = c.invitador == null ? null : Cuentas.titular(c.invitador);
		if (quien == null || c.invitadorPagado || quien.equals(Cuentas.titular(invitado)) || minutos(invitado) < META || minutos(quien) < META) {
			return;
		}
		boolean cobra = esteMes(quien) < TOPE;
		Parcelas.cambiarVarios(x -> {
			Parcelas.Cuenta el = x.apply(invitado), otro = x.apply(quien);
			el.invitadorPagado = true;
			el.monedas += PAGA;
			otro.monedas += cobra ? PAGA : 0;
			otro.invitados.put(invitado, cobra ? System.currentTimeMillis() : 1L);
			el.latas |= Lata.AZUL.bit();
			otro.latas |= Lata.NARANJA.bit();
			el.titulos.add(UNA_Y_CARNE.clave());
			otro.titulos.add(UNA_Y_CARNE.clave());
			Parcelas.anotar(MOTIVO, cobra ? 2 * PAGA : PAGA);
		});
		contar(invitado, quien, PAGA, "Has jugado " + HORAS + " horas");
		contar(quien, invitado, cobra ? PAGA : 0, Parcelas.nombre(invitado) + " ha jugado " + HORAS + " horas");
	}

	private static int esteMes(UUID id) {
		long desde = System.currentTimeMillis() - MES * DIA;
		return (int) Parcelas.cuenta(id).invitados.values().stream().filter(t -> t > desde).count();
	}

	private static void contar(UUID id, UUID con, int monedas, String porque) {
		ServerPlayer j = Amistades.conectado(id);
		String paga = monedas == 0 ? "" : "¤" + monedas;
		if (j == null) {
			Buzon.dejar(id, "amigos", porque, "Tu premio: " + (paga.isEmpty() ? "" : paga + ", ") + "el título «" + UNA_Y_CARNE.nombre() + "» y un teléfono de lata", ABRIR);
			return;
		}
		boolean estrena = entregar(j);
		Misiones.sonar(j, SoundEvents.PLAYER_LEVELUP, 0.7F, 1);
		Peticiones.avisar(j, new AvisoPayload("invitado:" + con, FIGURA, TITULO, "Premio para los dos", paga.isEmpty() ? "" : "+" + paga, porque + ".", AVISO));
		MutableComponent t = Texto.aviso("&a" + porque + ". " + (paga.isEmpty() ? "" : "&e+" + paga + "&f. "));
		j.sendSystemMessage(estrena ? t.append(Texto.de("&fTienes también el título «" + UNA_Y_CARNE.nombre() + "» y un teléfono de lata a juego con el de &b" + Parcelas.nombre(con) + "&f. ")).append(Texto.boton("&a[Ver los títulos]", "/perfil titulos", "&7Elige el que llevas")) : t);
	}

	/** Los que ha ganado y todavía no ha recibido, quizá porque no estaba. @return si había alguno */
	static boolean entregar(ServerPlayer j) {
		UUID id = j.getUUID();
		int faltan = Parcelas.cuenta(id).latas & ~Parcelas.cuenta(id).latasDadas;
		if (faltan == 0) {
			return false;
		}
		Parcelas.cambiar(id, c -> c.latasDadas |= faltan);
		for (Lata l : Lata.values()) {
			if ((faltan & l.bit()) != 0) {
				Baul.entregar(j, l.objeto(j));
			}
		}
		return true;
	}

	private static void recuperar(ServerPlayer j) {
		if (Obra.impideVender(j)) {
			return;
		}
		List<Lata> faltan = Stream.of(Lata.values()).filter(l -> l.perdida(j)).toList();
		for (Lata l : faltan) {
			Baul.entregar(j, l.objeto(j));
			j.sendSystemMessage(Texto.aviso("&fHas recuperado tu &e" + l.nombre.toLowerCase(Locale.ROOT) + "&f."));
		}
		if (faltan.isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&fNo te falta ningún teléfono de lata."));
		}
	}

	// --- La ventana ---------------------------------------------------------------------------------------------------

	private static String duracion(int minutos) {
		int h = minutos / 60, m = minutos % 60;
		return h == 0 ? m + " min" : m == 0 ? h + " h" : h + " h " + m + " min";
	}

	private static DialogBody premio() {
		return Novedades.apartado("gold_ingot;dibujo=monedas", "El premio de cada uno", List.of("&e¤" + PAGA + " &fy el título «" + UNA_Y_CARNE.nombre() + "».", "Un teléfono de lata a juego para la cabeza. Si los lleváis puestos, os une un cordel al estar cerca."));
	}

	static String resumen(UUID id) {
		long esperan = Parcelas.cuenta(id).invitados.values().stream().filter(t -> t == 0).count();
		return puedeDecirlo(id) ? "Di quién te ha invitado" : esperan == 0 ? "Premio para los dos" : esperan == 1 ? "Un invitado en camino" : esperan + " invitados en camino";
	}

	static void abrir(ServerPlayer j) {
		abrir(j, null);
	}

	/** @param aviso lo que se lee primero, o null */
	private static void abrir(ServerPlayer j, String aviso) {
		UUID yo = j.getUUID();
		Parcelas.Cuenta c = Parcelas.cuenta(yo);
		List<DialogBody> cuerpo = new ArrayList<>();
		if (aviso != null) {
			cuerpo.add(texto("&c" + aviso));
		}
		List<ActionButton> botones = new ArrayList<>();
		if (c.invitador != null && !c.invitadorPagado) {
			String nombre = Parcelas.nombre(c.invitador);
			cuerpo.add(Ventanas.barra(Math.min(minutos(yo), META), META, minutos(yo) < META ? "&fTe ha invitado &b" + nombre + "&f. Has jugado " + duracion(minutos(yo)) + " de " + HORAS + " h." : "&fYa has jugado " + HORAS + " horas. Falta que las juegue &b" + nombre + "&f."));
		}
		cuerpo.add(premio());
		cuerpo.add(Novedades.apartado("writable_book;dibujo=amigos", "Cómo se consigue", List.of(
			"Envía a tu amigo la dirección &e" + DIRECCION + "&f. En la web están los pasos para el ordenador y para el móvil.", "Cuando entre, debe elegir «Me ha invitado un amigo» y escribir tu nombre.",
			"Cuando juegue &e" + HORAS + " horas&f, recibís el premio los dos. Puedes cobrar por " + TOPE + " amigos al mes."
		)));
		if (puedeDecirlo(yo)) {
			botones.add(principal(boton("player_head", "&a&lMe ha invitado un amigo", "&7Busca su nombre", 220, orden(DECIR))));
		}
		if (!Formularios.usa(j)) {
			ActionButton copia = boton("writable_book", "&fCopiar la dirección", "&7" + DIRECCION, 220, new StaticAction(new ClickEvent.CopyToClipboard(DIRECCION)));
			botones.add(botones.isEmpty() ? principal(copia) : copia);
		}
		if (Stream.of(Lata.values()).anyMatch(l -> l.perdida(j))) {
			botones.add(boton("leather_helmet", "&fRecuperar mi teléfono de lata", "&7No lo llevas encima ni lo tienes en el baúl", 220, orden(ABRIR + " recuperar")));
		}
		String tema = c.invitados.size() == 1 ? "Un invitado" : c.invitados.size() + " invitados";
		c.invitados.entrySet().stream().sorted(Comparator.comparing((Map.Entry<UUID, Long> e) -> e.getValue() != 0).thenComparing(e -> Parcelas.nombre(e.getKey()), String.CASE_INSENSITIVE_ORDER)).limit(9).forEach(e -> {
			String n = Parcelas.nombre(e.getKey()), lleva = e.getValue() != 0 ? "&apremio conseguido" : minutos(e.getKey()) < META ? "&7" + duracion(minutos(e.getKey())) + " de " + HORAS + " h" : "&7falta que tú juegues " + HORAS + " h";
			botones.add(Ventanas.con(Ventanas.deJugador(n, "&f" + n + " &7· " + lleva, null, 220, orden("/amigos ficha " + e.getKey())), "grupo=" + tema));
		});
		Ventanas.abrir(j, "&l" + TITULO, true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Volver", null, 100, llega(j) ? Ventanas.propia(Ventanas.BIENVENIDA) : orden("/amigos")), 1);
	}

	// --- El cordel ----------------------------------------------------------------------------------------------------

	/** Une con un cordel a quien invita y a quien llegó, mientras llevan puestos los suyos y están cerca. */
	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		Map<UUID, ServerPlayer> azules = new HashMap<>();
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (Lata.AZUL.puesta(j)) {
				azules.put(j.getUUID(), j);
			}
		}
		CORDELES.entrySet().removeIf(e -> {
			if (e.getValue().isRemoved() || !azules.containsKey(e.getKey())) {
				e.getValue().discard();
				return true;
			}
			return false;
		});
		azules.forEach((id, j) -> {
			UUID con = Parcelas.cuenta(id).invitador;
			ServerPlayer q = con == null ? null : servidor.getPlayerList().getPlayer(con);
			if (q != null && j.level() == q.level() && j.distanceTo(q) < ALCANCE && seVe(j) && seVe(q) && Lata.NARANJA.puesta(q)) {
				tender((ServerLevel) j.level(), j, q, servidor.getTickCount() % (CADA * 5) == 0);
			} else if (CORDELES.containsKey(id)) {
				CORDELES.remove(id).discard();
			}
		});
	}

	private static boolean seVe(ServerPlayer j) {
		return j.isAlive() && !j.isSpectator() && !j.isInvisible() && !j.isShiftKeyDown() && !Combate.enCombate(j);
	}

	/** De la oreja más cercana de uno a la del otro. @param puntos si toca dibujarlo con puntos, para quien no ve la figura */
	private static void tender(ServerLevel nivel, ServerPlayer j, ServerPlayer q, boolean puntos) {
		Vec3 a = null, b = null;
		for (int k = 0; k < 4; k++) {
			Vec3 x = oreja(j, k % 2 == 0), y = oreja(q, k < 2);
			if (a == null || x.distanceToSqr(y) < a.distanceToSqr(b)) {
				a = x;
				b = y;
			}
		}
		Vec3 va = b.subtract(a), medio = a.add(b).scale(0.5);
		double largo = Math.max(0.2, va.length());
		Display.ItemDisplay d = CORDELES.get(j.getUUID());
		if (d != null && d.level() != nivel) {
			d.discard();
			d = null;
		}
		boolean nuevo = d == null;
		if (nuevo) {
			d = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, nivel) {
				@Override
				public boolean broadcastToPlayer(ServerPlayer quien) {
					return veFigura(quien) && super.broadcastToPlayer(quien);
				}
			};
			ItemStack i = new ItemStack(Items.PAPER);
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "cordel_lata"));
			d.setItemStack(i);
			CORDELES.put(j.getUUID(), d);
		}
		if (nuevo || d.position().distanceToSqr(medio) > 1.0E-5 || d.tickCount % 20 < CADA) {
			d.setPosRotInterpolationDuration(nuevo ? 0 : CADA + 1);
			d.setTransformationInterpolationDuration(nuevo ? 0 : CADA + 1);
			d.setTransformationInterpolationDelay(0);
			// Se estira a lo largo y cuelga siempre hacia abajo; de cerca, cuelga menos.
			Quaternionf gira = new Quaternionf().rotateY((float) Math.atan2(-va.z, va.x)).rotateZ((float) Math.atan2(va.y, va.horizontalDistance()));
			d.setTransformation(new Transformation(null, gira, new Vector3f((float) (largo / CORDEL), (float) Math.clamp(largo / CORDEL, 0.45, 1.2), 1), null));
			d.setPos(medio);
		}
		if (nuevo) {
			Vida.pasajera(nivel, d);
		}
		if (puntos) {
			for (ServerPlayer quien : nivel.players()) {
				if (!veFigura(quien) && quien.distanceToSqr(medio) < 24 * 24) {
					int n = (int) Math.ceil(largo / PASO);
					for (int i = 0; i <= n; i++) {
						double t = (double) i / n;
						Vec3 p = a.lerp(b, t).add(0, -0.3 * largo * t * (1 - t), 0);
						nivel.sendParticles(quien, PUNTO, false, false, p.x, p.y, p.z, 1, 0, 0, 0, 0);
					}
				}
			}
		}
	}

	private static boolean veFigura(ServerPlayer j) {
		return PaqueteRecursos.tiene(j) && !Bedrock.es(j);
	}

	/** El nudo de una de sus dos latas. */
	private static Vec3 oreja(ServerPlayer j, boolean derecha) {
		double giro = Math.toRadians(j.getYHeadRot()), lado = derecha ? -OREJA : OREJA;
		return j.getEyePosition().add(Math.cos(giro) * lado, 0, Math.sin(giro) * lado);
	}
}
