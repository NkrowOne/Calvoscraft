package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.AdornosFiesta;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Entierro;
import gg.calvos.craft.ciudad.Vecinos;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Las fiestas del año. Cada una está descrita en calvoscraft/fiestas.json: sus fechas de cada año, los adornos de la plaza, una historia con los vecinos,
 * un juego con otra regla y un objeto que no vuelve a salir. Empieza y termina sola, por la fecha de España, también si el servidor arranca a mitad.
 * La historia se hace con los pasos de {@link Misiones}; lo que se ve en la ciudad lo ponen {@link AdornosFiesta} y {@link Entierro}.
 * Para probar: -Dcalvoscraft.fiesta=carnaval la pone en marcha; «carnaval:grande», en su día grande; «carnaval:grande@18:30»,
 * además, con su acto a esa hora, y «carnaval:300», durante 300 segundos.
 */
public final class Fiestas {
	/** Con lo que empieza la clave de sus capítulos en {@link Parcelas.Cuenta#capitulos} y en {@link Parcelas.Cuenta#mision}: «fiesta:carnaval2027». */
	static final String CLAVE = "fiesta:";
	/** Las partes de su orden que solo usan los botones. */
	static final Set<String> PARTES = Set.of("aceptar", "ver", "camino", "empezar", "entregar", "dejar", "responder");
	private static final String PRUEBA = System.getProperty("calvoscraft.fiesta", "");
	/** Hasta dónde llega la voz de un vecino. */
	private static final double A_MANO = 7;
	/** Lo que se ve del rastro por delante, desde cuándo cuenta que se sigue y cuándo hace falta la flecha, en bloques. */
	private static final double A_LA_VISTA = 16, PISA = 3.5, PERDIDO = 14;
	/** La harina y el tomate, para quien no ve los dibujos del servidor: en Bedrock solo llega el color de las motas teñidas. */
	private static final DustParticleOptions HARINA_BEDROCK = new DustParticleOptions(0xFFFDF5, 1.5F), TOMATE = new DustParticleOptions(0xD93A26, 1);
	private static final BlockParticleOption HARINA = new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.CONCRETE_POWDER.white().defaultBlockState());
	/** Cada cuántos bloques va un dibujo de la harina: miden tres. */
	private static final double HUELLA = 2.9;
	private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.of("es", "ES")), CORTO = DateTimeFormatter.ofPattern("EEEE d", Locale.of("es", "ES"));

	// --- Lo que dice fiestas.json -------------------------------------------------------------------------

	/** Lo que cuelga en la plaza. @param liso con qué se dibuja para quien juega sin los gráficos del servidor, o null si no lo ve */
	public record Colgante(String modelo, double x, double y, double z, float giro, float escala, String liso) {
	}

	/** Lo que hay que recoger en un paso de tipo «trozos». @param icono el del minimapa, o null */
	public record Trozo(String nombre, String modelo, double x, double y, double z, double radio, String icono) {
		Vec3 sitio() {
			return new Vec3(this.x, 75, this.z);
		}

		boolean alcanza(ServerPlayer j) {
			return Proteccion.ciudad(j) && Math.hypot(j.getX() - this.x, j.getZ() - this.z) < this.radio && Math.abs(j.getY() - this.y) < 4;
		}
	}

	/** El juego que cambia de regla mientras dura. @param regla lo que consulta {@link Partida} */
	private record Juego(String tipo, String regla, String breve, String reglas) {
	}

	/** Lo que pasa en la ciudad el día grande, a una hora fija. */
	record Grande(String nombre, String escena, String hora, String sitio, String aviso) {
	}

	/** Lo que se gana al completar la historia. @param liso el color del gorro de quien no ve los modelos propios */
	private record Objeto(String nombre, String corto, String modelo, String liso, String motivo) {
		/** «la Máscara de Carnaval 2027», con el artículo de su nombre corto. */
		String entero(String color) {
			return this.corto.substring(0, this.corto.indexOf(' ') + 1) + color + this.nombre;
		}

		/** «lo» o «la». */
		String lo() {
			return this.corto.startsWith("el ") ? "lo" : "la";
		}
	}

	private record Historia(String titulo, int paga, List<Misiones.Capitulo> capitulos) {
	}

	/** La fiesta de un año: del primer día al último, los dos incluidos. */
	private record Edicion(int anio, String desde, String hasta, String grande, Objeto objeto, Historia historia) {
		LocalDate primero() {
			return LocalDate.parse(this.desde);
		}

		LocalDate ultimo() {
			return LocalDate.parse(this.hasta);
		}

		LocalDate mejor() {
			return LocalDate.parse(this.grande);
		}
	}

	private record Fiesta(String clave, String nombre, String icono, String figura, String aviso, String cuenta, List<String> colores, Grande grande, Juego juego, List<Colgante> adornos, List<Edicion> ediciones) {
	}

	/** Una fiesta en uno de sus años. */
	private record Cual(Fiesta fiesta, Edicion edicion) {
		/** «carnaval2027» */
		String id() {
			return this.fiesta.clave + this.edicion.anio;
		}

		String clave() {
			return CLAVE + this.id();
		}

		int total() {
			return this.edicion.historia.capitulos.size();
		}

		int hechos(UUID id) {
			return Misiones.hechos(id, this.clave());
		}

		boolean terminada(UUID id) {
			return this.hechos(id) >= this.total();
		}
	}

	private static final class Datos {
		List<Fiesta> fiestas;
	}

	private static final List<Fiesta> TODAS = new Gson().fromJson(Boceto.json("fiestas.json"), Datos.class).fiestas;
	/** La que hay ahora, y cuándo se miró. */
	private static Cual ahora;
	private static long mirado;
	/** La que está puesta en la ciudad. */
	private static Cual puesta;
	private static long arranque;
	/** El último día en que se hizo lo del día grande, para no repetirlo. */
	private static long grandeHecho = -1;
	/** Los vecinos a los que ya se les ha dicho que ahora no: su clic vuelve a abrir su tienda. */
	private static final Map<UUID, String> AHORA_NO = new HashMap<>();

	private Fiestas() {
	}

	// --- Cuándo -------------------------------------------------------------------------------------------

	/** Se pregunta por cada vecino y jugador, así que la fecha se mira una vez por segundo. */
	private static Cual hoy() {
		long s = System.currentTimeMillis() / 1000;
		if (s != mirado) {
			mirado = s;
			ahora = mirar(s);
		}
		return ahora;
	}

	private static Cual mirar(long segundo) {
		if (!PRUEBA.isEmpty()) {
			String[] p = PRUEBA.split(":");
			if (arranque == 0) {
				arranque = segundo;
			}
			if (p.length > 1 && p[1].matches("\\d+") && segundo - arranque > Integer.parseInt(p[1])) {
				return null;
			}
			return TODAS.stream().filter(f -> f.clave.equals(p[0])).findFirst().map(f -> new Cual(f, f.ediciones.getLast())).orElse(null);
		}
		LocalDate d = LocalDate.now(Economia.ZONA);
		for (Fiesta f : TODAS) {
			for (Edicion e : f.ediciones) {
				if (!d.isBefore(e.primero()) && !d.isAfter(e.ultimo())) {
					return new Cual(f, e);
				}
			}
		}
		return null;
	}

	static boolean activa() {
		return hoy() != null;
	}

	private static boolean diaGrande(Cual c) {
		return PRUEBA.contains(":grande") || PRUEBA.isEmpty() && LocalDate.now(Economia.ZONA).equals(c.edicion.mejor());
	}

	private static LocalTime hora(Cual c) {
		return LocalTime.parse(PRUEBA.contains("@") ? PRUEBA.substring(PRUEBA.indexOf('@') + 1) : c.fiesta.grande.hora);
	}

	/** Cada una da nombre a su orden. */
	static List<String> claves() {
		return TODAS.stream().map(Fiesta::clave).toList();
	}

	/** «carnaval2027», «carnaval2028»… */
	static List<String> ediciones() {
		return TODAS.stream().flatMap(f -> f.ediciones.stream().map(e -> f.clave + e.anio)).toList();
	}

	/** Si es el título de una de sus ventanas: «Carnaval» o «Carnaval · Vito». */
	static String deTitulo(String t) {
		return TODAS.stream().filter(f -> t.equals(f.nombre) || t.startsWith(f.nombre + " · ")).map(f -> f.figura).findFirst().orElse(null);
	}

	/** La figura de la fiesta que se abre con esa orden, o null si no es de ninguna. */
	static String figura(String orden) {
		return TODAS.stream().filter(f -> f.clave.equals(orden)).map(f -> f.figura).findFirst().orElse(null);
	}

	static boolean esFigura(String cual) {
		return TODAS.stream().anyMatch(f -> f.figura.equals(cual));
	}

	/** Si esa orden es de una fiesta que no está en marcha: entonces no sale en la lista, aunque escribirla vale siempre. */
	static boolean fuera(String orden) {
		Cual c = hoy();
		return TODAS.stream().anyMatch(f -> f.clave.equals(orden)) && (c == null || !c.fiesta.clave.equals(orden));
	}

	// --- Lo que cambia en los juegos ------------------------------------------------------------------------

	private static Juego juego(Partida.Tipo t) {
		Cual c = hoy();
		return c != null && c.fiesta.juego != null && c.fiesta.juego.tipo.equals(t.name()) ? c.fiesta.juego : null;
	}

	/** Si ese juego se juega hoy con esa regla. */
	static boolean regla(Partida.Tipo t, String cual) {
		Juego g = juego(t);
		return g != null && g.regla.equals(cual);
	}

	static String breve(Partida.Tipo t, String siempre) {
		Juego g = juego(t);
		return g == null ? siempre : g.breve;
	}

	static String reglas(Partida.Tipo t, String siempre) {
		Juego g = juego(t);
		return g == null ? siempre : g.reglas;
	}

	/** El modelo de la máscara de este año, para el juego. */
	static String mascara() {
		Cual c = hoy();
		return c == null ? null : c.edicion.objeto.modelo;
	}

	// --- La historia ----------------------------------------------------------------------------------------

	/** Las de todos los años, para comprobarlas al arrancar. */
	static List<Misiones.Capitulo> capitulos() {
		return TODAS.stream().flatMap(f -> f.ediciones.stream()).flatMap(e -> e.historia.capitulos.stream()).toList();
	}

	/** Mide los rastros: lo que hay que andar es su largo. */
	static void preparar() {
		for (Misiones.Capitulo c : capitulos()) {
			for (Misiones.Paso p : c.pasos) {
				if (p.es("rastro")) {
					p.n = (int) Math.floor(largo(p));
				}
			}
		}
	}

	/** La parte que le toca, o null si no hay fiesta o ya la ha terminado. */
	static Misiones.Cometido toca(UUID id) {
		Cual c = hoy();
		return c == null || c.terminada(id) ? null : cometido(c, c.hechos(id));
	}

	private static Misiones.Cometido cometido(Cual c, int n) {
		Misiones.Capitulo k = c.edicion.historia.capitulos.get(n);
		return new Misiones.Cometido(c.clave(), k.quien, k, n, c.total(), c.edicion.historia.paga);
	}

	/** Lo que esa clave tiene en marcha. Si la fiesta ha terminado, nada. */
	static Misiones.Cometido cometido(UUID id, String clave) {
		Misiones.Cometido m = toca(id);
		return m != null && m.clave().equals(clave) ? m : null;
	}

	/** Al hacer clic en el vecino al que le toca contar su parte. @return si ha abierto la ventana */
	static boolean hablar(ServerPlayer j, String quien) {
		Misiones.Cometido m = toca(j.getUUID());
		if (m == null || !m.quien().equals(quien) || m.n() == 0 && !mia(j.getUUID(), m) && m.clave().equals(AHORA_NO.get(j.getUUID()))) {
			return false;
		}
		abrir(j, m, null);
		return true;
	}

	/** Si ya ha empezado la historia y ahora le toca hablar con ese vecino: lo demás que tenga que proponerle espera. */
	static boolean primero(ServerPlayer j, String quien) {
		Misiones.Cometido m = toca(j.getUUID());
		return m != null && m.n() > 0 && m.quien().equals(quien);
	}

	private static boolean mia(UUID id, Misiones.Cometido m) {
		return m.clave().equals(Parcelas.cuenta(id).mision);
	}

	private static boolean cerca(ServerPlayer j, String vecino) {
		Vec3 p = Vecinos.donde(vecino);
		return p != null && Proteccion.ciudad(j) && p.distanceToSqr(j.position()) < A_MANO * A_MANO;
	}

	private static String orden(String parte) {
		return "/" + hoy().fiesta.clave + " " + parte;
	}

	/** Lo que se trata con un vecino. @param dice lo que contesta a lo que se acaba de hacer, o null */
	static void abrir(ServerPlayer j, Misiones.Cometido m, String dice) {
		Cual f = hoy();
		if (f == null) {
			return;
		}
		UUID id = j.getUUID();
		Misiones.Capitulo c = m.capitulo();
		String quien = Misiones.corto(m.quien());
		List<DialogBody> cuerpo = new ArrayList<>();
		List<ActionButton> l = new ArrayList<>();
		cuerpo.add(Ventanas.texto("&e" + c.titulo + " &7· Parte " + (m.n() + 1) + " de " + m.de()));
		Misiones.Paso p = mia(id, m) ? Misiones.paso(id) : null;
		if (dice != null) {
			cuerpo.add(Ventanas.texto("&f«" + dice + "»"));
		} else if (p != null && p.es("adivina")) {
			cuerpo.add(Ventanas.texto("&f«" + p.pregunta + "»"));
		} else if (c.listo != null && mia(id, m) && Misiones.estado(j, m) == Misiones.Estado.LISTA) {
			cuerpo.add(Ventanas.texto("&f«" + c.listo + "»"));
		} else {
			cuerpo.add(Ventanas.texto("&f«" + (mia(id, m) ? "" : c.ofrece + " ") + c.pide + "»"));
		}
		if (!mia(id, m)) {
			Misiones.Cometido otra = Misiones.enMarcha(id);
			if (otra == null) {
				l.add(Ventanas.principal(Ventanas.boton("emerald", "&fAceptar por ¤" + m.paga(), m.n() == 0 ? "&7Al terminar las " + m.de() + " partes: " + f.edicion.objeto.nombre : null, 220, Ventanas.orden(orden("aceptar")))));
			} else {
				cuerpo.add(Ventanas.texto("&7Para aceptarla, termina o deja antes &f" + otra.nombre() + "&7."));
				l.add(Ventanas.boton("filled_map", "&fVer " + otra.nombre(), null, 220, Ventanas.orden("/misiones")));
			}
			AHORA_NO.put(id, m.clave());
		} else if (p != null && p.es("adivina")) {
			if (dice != null) {
				cuerpo.add(Ventanas.texto("&f" + p.pregunta));
			}
			for (int i : barajadas(id, p)) {
				l.add(Ventanas.boton("paper", "&f" + p.opciones.get(i), null, 220, Ventanas.orden(orden("responder " + i))));
			}
		} else if (Misiones.parado(j)) {
			l.add(Ventanas.principal(Ventanas.boton("clock", "&fEmpezar: " + p.segundos + " segundos", "&7El tiempo corre en cuanto lo pulses", 220, Ventanas.orden(orden("empezar")))));
		} else if (Misiones.estado(j, m) == Misiones.Estado.LISTA) {
			l.add(Ventanas.principal(Ventanas.boton("chest", c.entrega.isEmpty() ? "&fContárselo y cobrar ¤" + m.paga() : "&fEntregar por ¤" + m.paga(), null, 220, Ventanas.orden(orden("entregar")))));
		} else {
			String[] va = MenuMisiones.enMarcha(j);
			cuerpo.add(Ventanas.texto("&7Ahora: &f" + va[0] + (va[1].isEmpty() ? "" : " &e" + va[1])));
			l.add(Ventanas.discreto(Ventanas.boton("barrier", "&fDejar la misión", "&7Podrás seguir por esta parte mientras dure la fiesta", 220, Ventanas.orden(orden("dejar")))));
		}
		if (Vecinos.atiende(m.quien()) && cerca(j, m.quien())) {
			l.add(Ventanas.boton("barrel", "&fVer la tienda", null, 220, Ventanas.orden("/misiones tienda " + m.quien())));
		}
		Ventanas.abrir(j, "&6&l" + f.fiesta.nombre + " · " + quien, true, DialogAction.CLOSE, cuerpo, List.of(), l, Ventanas.boton(mia(id, m) ? "Cerrar" : "Ahora no", null, 120, null), 1);
	}

	/** La buena es siempre la primera: se enseñan en otro orden, el mismo para el mismo jugador. */
	private static List<Integer> barajadas(UUID id, Misiones.Paso p) {
		List<Integer> l = new ArrayList<>();
		for (int i = 0; i < p.opciones.size(); i++) {
			l.add(i);
		}
		Collections.shuffle(l, new Random(id.hashCode() * 31L + p.pregunta.hashCode()));
		return l;
	}

	/** Lo que se hace con el vecino delante. */
	private static void tratar(ServerPlayer j, java.util.function.Consumer<Misiones.Cometido> que) {
		Misiones.Cometido m = toca(j.getUUID());
		if (m == null) {
			portada(j);
		} else if (!cerca(j, m.quien())) {
			j.sendSystemMessage(Texto.aviso("&cAcércate a " + Misiones.corto(m.quien()) + " para hablar de la misión."));
		} else {
			que.accept(m);
		}
	}

	private static void aceptar(ServerPlayer j) {
		tratar(j, m -> {
			if (mia(j.getUUID(), m) || !Misiones.aceptar(j, m)) {
				abrir(j, m, null);
				return;
			}
			String[] va = MenuMisiones.enMarcha(j);
			if (Misiones.segundos(j) == 0) {
				j.sendSystemMessage(Texto.aviso("&fHas aceptado &e" + m.capitulo().titulo + "&f. " + va[0] + "."));
			}
		});
	}

	private static void responder(ServerPlayer j, int opcion) {
		tratar(j, m -> {
			Misiones.Paso p = mia(j.getUUID(), m) ? Misiones.paso(j.getUUID()) : null;
			if (p == null || !p.es("adivina")) {
				return;
			}
			if (Misiones.responder(j, opcion)) {
				entregar(j, m);
			} else {
				abrir(j, m, p.falla);
			}
		});
	}

	private static void entregar(ServerPlayer j, Misiones.Cometido m) {
		Misiones.Cobro cobro = mia(j.getUUID(), m) ? Misiones.entregar(j) : null;
		if (cobro == null) {
			abrir(j, m, null);
		} else {
			cobrada(j, m);
		}
	}

	/** Cómo sigue la historia y con quién. */
	private static void cobrada(ServerPlayer j, Misiones.Cometido m) {
		Cual f = hoy();
		if (f == null) {
			return;
		}
		Misiones.Cometido otra = toca(j.getUUID());
		List<DialogBody> cuerpo = new ArrayList<>(List.of(
			Ventanas.texto("&a" + (otra == null ? "Historia completada" : "Parte " + (m.n() + 1) + " completada") + " &7· &f" + m.capitulo().titulo), Ventanas.texto("&f«" + m.capitulo().despues + "»"),
			Ventanas.cifras(new Ventanas.Cifra("Has recibido", "¤" + m.paga()), new Ventanas.Cifra("Monedas", "¤" + Texto.numero(Parcelas.cuenta(j.getUUID()).monedas)))
		));
		List<ActionButton> l = new ArrayList<>();
		if (otra == null) {
			cuerpo.add(Ventanas.ficha(objeto(j, f), "&e" + f.edicion.objeto.nombre + "\n&7Este año y ninguno más. Úsa" + f.edicion.objeto.lo() + " en la mano para ponérte" + f.edicion.objeto.lo() + "."));
		} else {
			l.add(Ventanas.principal(Ventanas.boton("compass", "&fSeguir con " + Misiones.corto(otra.quien()), "&7Una flecha te guía hasta allí", 220, Ventanas.orden(orden("camino")))));
		}
		Ventanas.abrir(j, "&6&l" + f.fiesta.nombre + " · " + Misiones.corto(m.quien()), true, DialogAction.CLOSE, cuerpo, List.of(), l, Ventanas.boton("Cerrar", null, 120, null), 1);
	}

	/** Hasta el vecino al que le toca. */
	private static void camino(ServerPlayer j) {
		Misiones.Cometido m = toca(j.getUUID());
		if (m == null) {
			portada(j);
		} else if (cerca(j, m.quien())) {
			abrir(j, m, null);
		} else if (Viajes.enCasa(j)) {
			String nombre = Misiones.corto(m.quien());
			if (Seguimiento.puesto(j, m.quien(), "&fHabla con &e" + nombre)) {
				j.sendSystemMessage(Texto.aviso("&fSigue la flecha y habla con &e" + nombre + "&f."));
			}
		}
	}

	// --- Los pasos que solo hay en una fiesta ------------------------------------------------------------------

	private static double largo(Misiones.Paso p) {
		double l = 0;
		for (int i = 1; i < p.camino.size(); i++) {
			l += Math.hypot(p.camino.get(i)[0] - p.camino.get(i - 1)[0], p.camino.get(i)[1] - p.camino.get(i - 1)[1]);
		}
		return l;
	}

	/** El punto del rastro a esos metros del principio. */
	private static Vec3 enRastro(Misiones.Paso p, double metros) {
		double quedan = Math.max(0, metros);
		for (int i = 1; i < p.camino.size(); i++) {
			double[] a = p.camino.get(i - 1), b = p.camino.get(i);
			double l = Math.hypot(b[0] - a[0], b[1] - a[1]);
			if (quedan <= l || i == p.camino.size() - 1) {
				double k = Math.min(1, quedan / l);
				return new Vec3(a[0] + (b[0] - a[0]) * k, 75, a[1] + (b[1] - a[1]) * k);
			}
			quedan -= l;
		}
		throw new IllegalStateException();
	}

	/** Cada medio segundo: enseña la harina que tiene por delante, solo a quien la sigue. @return los metros que ha avanzado */
	static int rastrear(ServerPlayer j, Misiones.Paso p, int lleva) {
		if (!Proteccion.ciudad(j)) {
			return 0;
		}
		int mas = 0;
		for (int k = 1; k <= 7 && lleva + k <= p.n; k++) {
			Vec3 q = enRastro(p, lleva + k);
			if (Math.hypot(q.x - j.getX(), q.z - j.getZ()) < PISA) {
				mas = k;
			}
		}
		if (!Bedrock.es(j) && PaqueteRecursos.tiene(j)) {
			return mas;
		}
		for (double m = Math.max(0, lleva - 2); m < Math.min(p.n, lleva + A_LA_VISTA); m += 0.8) {
			Vec3 q = enRastro(p, m);
			j.level().sendParticles(j, Bedrock.es(j) ? HARINA_BEDROCK : HARINA, true, false, q.x, q.y + 0.12, q.z, 2, 0.16, 0.01, 0.16, 0);
			j.level().sendParticles(j, TOMATE, true, false, q.x, q.y + 0.12, q.z, 1, 0.3, 0.01, 0.3, 0);
		}
		return mas;
	}

	/** Un dibujo de la harina en el suelo. @param metro a cuánto está del principio; @param giro hacia dónde sigue */
	public record Huella(Misiones.Paso paso, double metro, Vec3 sitio, float giro) {
		/** Solo la ve quien la sigue, y solo la que tiene cerca: la que queda mucho más adelante se descubre al andar. */
		public boolean ve(ServerPlayer j) {
			Misiones.Cometido m = Misiones.enMarcha(j.getUUID());
			if (m == null || !m.deFiesta() || Misiones.paso(j.getUUID()) != this.paso) {
				return false;
			}
			double lejos = this.metro - Misiones.llevo(j);
			return lejos > -12 && lejos < A_LA_VISTA;
		}
	}

	/** Las de todos los rastros, mientras alguien siga uno; si no, ninguna. */
	private static List<Huella> huellas(MinecraftServer servidor, Cual c) {
		if (servidor.getPlayerList().getPlayers().stream().noneMatch(Fiestas::sigueRastro)) {
			return List.of();
		}
		List<Huella> l = new ArrayList<>();
		for (Misiones.Capitulo k : c.edicion.historia.capitulos) {
			for (Misiones.Paso p : k.pasos) {
				for (double m = HUELLA / 2; p.es("rastro") && m < p.n; m += HUELLA) {
					Vec3 a = enRastro(p, m - 1), b = enRastro(p, m + 1);
					l.add(new Huella(p, m, a.add(b).scale(0.5), (float) Math.toDegrees(Math.atan2(a.x - b.x, b.z - a.z))));
				}
			}
		}
		return l;
	}

	private static boolean sigueRastro(ServerPlayer j) {
		Misiones.Cometido m = Misiones.enMarcha(j.getUUID());
		Misiones.Paso p = m == null || !m.deFiesta() ? null : Misiones.paso(j.getUUID());
		return p != null && p.es("rastro") && PaqueteRecursos.tiene(j) && !Bedrock.es(j);
	}

	/** Adónde señala la flecha: al rastro, solo si se ha alejado de él. */
	static Vec3 rastro(ServerPlayer j, Misiones.Paso p, int lleva) {
		Vec3 q = enRastro(p, lleva);
		return Math.hypot(q.x - j.getX(), q.z - j.getZ()) > PERDIDO ? q : null;
	}

	/** El trozo que le falta y tiene más cerca. */
	static Trozo falta(ServerPlayer j, Misiones.Paso p, int recogidos) {
		Trozo mejor = null;
		for (int i = 0; i < p.trozos.size(); i++) {
			Trozo t = p.trozos.get(i);
			if ((recogidos & 1 << i) == 0 && (mejor == null || t.sitio().distanceToSqr(j.position()) < mejor.sitio().distanceToSqr(j.position()))) {
				mejor = t;
			}
		}
		return mejor;
	}

	/** Recoge el trozo que tenga al lado. @return los que ya tiene, con un bit cada uno */
	static int recoger(ServerPlayer j, Misiones.Paso p, int recogidos) {
		for (int i = 0; i < p.trozos.size(); i++) {
			Trozo t = p.trozos.get(i);
			if ((recogidos & 1 << i) == 0 && t.alcanza(j)) {
				j.level().sendParticles(j, ParticleTypes.POOF, true, false, t.x, t.y, t.z, 24, 0.7, 0.4, 0.7, 0.03);
				Misiones.sonar(j, net.minecraft.sounds.SoundEvents.ITEM_PICKUP, 0.8F, 0.8F);
				recogidos |= 1 << i;
				j.sendSystemMessage(Texto.de("&fHas recogido &e" + t.nombre), true);
			}
		}
		return recogidos;
	}

	/** Si ese jugador está buscando ese trozo: solo entonces lo ve. */
	public static boolean busca(ServerPlayer j, Trozo t) {
		Misiones.Cometido m = Misiones.enMarcha(j.getUUID());
		Misiones.Paso p = m == null || !m.deFiesta() ? null : Misiones.paso(j.getUUID());
		int i = p == null || !p.es("trozos") ? -1 : p.trozos.indexOf(t);
		return i >= 0 && !Misiones.parado(j) && (Misiones.punto(j) & 1 << i) == 0;
	}

	/** Si espera a que empiece la escena del final. */
	public static boolean espera(ServerPlayer j) {
		Misiones.Cometido m = Misiones.enMarcha(j.getUUID());
		Misiones.Paso p = m == null || !m.deFiesta() ? null : Misiones.paso(j.getUUID());
		return p != null && p.es("escena");
	}

	/** Ha visto la escena entera: cobra, recibe el objeto y lee cómo termina la historia. */
	public static void despedida(ServerPlayer j) {
		if (!espera(j)) {
			return;
		}
		Misiones.Cometido m = Misiones.enMarcha(j.getUUID());
		if (Misiones.concluir(j) != null && j.containerMenu == j.inventoryMenu) {
			cobrada(j, m);
		}
	}

	// --- El objeto ----------------------------------------------------------------------------------------------

	/** El de la fiesta con esa clave. */
	static ItemStack objeto(ServerPlayer j, String clave) {
		return objeto(j, cual(clave));
	}

	static String nombre(String clave) {
		return cual(clave).edicion.objeto.nombre;
	}

	private static Cual cual(String clave) {
		return TODAS.stream().flatMap(f -> f.ediciones.stream().map(e -> new Cual(f, e))).filter(c -> c.clave().equals(clave)).findFirst().orElseThrow();
	}

	/** Quien no ve los modelos propios recibe un gorro de cuero de su color. No protege, no se vende y solo lo puede llevar su dueño. */
	private static ItemStack objeto(ServerPlayer j, Cual c) {
		Objeto o = c.edicion.objeto;
		boolean dibujado = PaqueteRecursos.tiene(j) || Bedrock.es(j);
		ItemStack i = new ItemStack(dibujado ? Items.PAPER : Items.LEATHER_HELMET);
		i.set(DataComponents.ITEM_NAME, Texto.de("&d" + o.nombre));
		i.set(DataComponents.LORE, new ItemLore(List.of(
			Botonera.linea("&7De &f" + j.getGameProfile().name()), Botonera.linea("&7" + o.motivo), Botonera.linea("&7Úsalo en la mano para ponértelo")
		)));
		Recompensas.marcar(j, i);
		i.set(DataComponents.MAX_STACK_SIZE, 1);
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		if (dibujado) {
			i.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setSwappable(true).build());
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, o.modelo));
		} else {
			i.set(DataComponents.DYED_COLOR, new DyedItemColor(Integer.parseInt(o.liso.substring(1), 16)));
			i.remove(DataComponents.MAX_DAMAGE);
			i.remove(DataComponents.DAMAGE);
			i.remove(DataComponents.ENCHANTABLE);
		}
		return i;
	}

	/** Los que ha ganado y ha perdido. */
	private static List<Cual> perdidos(ServerPlayer j, Fiesta f) {
		return f.ediciones.stream().map(e -> new Cual(f, e)).filter(c -> c.terminada(j.getUUID()) && Coleccion.donde(j, Coleccion.es(c.edicion.objeto.nombre)) == Coleccion.Sitio.NINGUNO).toList();
	}

	private static void recuperar(ServerPlayer j, Fiesta f) {
		if (Obra.impideVender(j)) {
			return;
		}
		List<Cual> faltan = perdidos(j, f);
		if (faltan.isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&fNo te falta ningún objeto de " + f.nombre + "."));
		}
		for (Cual c : faltan) {
			Baul.entregar(j, objeto(j, c));
			j.sendSystemMessage(Texto.aviso("&fHas recuperado " + c.edicion.objeto.entero("&e") + "&f."));
		}
	}

	// --- Lo que se cuenta ------------------------------------------------------------------------------------------

	private static String cuando(Cual c) {
		return "el " + CORTO.format(c.edicion.mejor()) + " a las " + c.fiesta.grande.hora + ", hora peninsular,";
	}

	/** La ventana de la orden de la fiesta. Cuando no hay, dice cuándo vuelve. */
	private static void portada(ServerPlayer j, Fiesta f) {
		Cual c = hoy();
		UUID id = j.getUUID();
		List<DialogBody> cuerpo = new ArrayList<>();
		List<ActionButton> l = new ArrayList<>();
		if (c == null || c.fiesta != f) {
			LocalDate d = LocalDate.now(Economia.ZONA);
			cuerpo.add(Ventanas.texto(f.ediciones.stream().filter(e -> e.primero().isAfter(d)).findFirst()
				.map(e -> "&f" + f.nombre + " empieza el &e" + DIA.format(e.primero()) + " &fy dura hasta el &e" + DIA.format(e.ultimo()) + "&f.").orElse("&f" + f.nombre + " ha terminado. Volverá el año que viene, con otra historia y otro premio.")));
		} else {
			Misiones.Cometido m = toca(id);
			Historia h = c.edicion.historia;
			cuerpo.add(Ventanas.texto("&fDura hasta el &e" + DIA.format(c.edicion.ultimo()) + "&f."));
			cuerpo.add(Novedades.apartado("filled_map;dibujo=vecinos", h.titulo, m == null
				? List.of("&aHistoria completada.", "&fHas ganado " + c.edicion.objeto.corto + " de este año. No volverá a salir.")
				: List.of(m.n() == 0 ? f.cuenta : "Parte " + (m.n() + 1) + " de " + m.de() + ": &e" + m.capitulo().titulo + "&f, con " + Misiones.corto(m.quien()) + ".",
					"Gana &e¤" + h.paga + " &fpor cada una de las " + m.de() + " partes y, al final, " + c.edicion.objeto.entero("&e") + "&f. No volverá a salir.")));
			if (f.grande != null) {
				cuerpo.add(Novedades.apartado(f.icono + ";dibujo=" + f.figura, f.grande.nombre, List.of((diaGrande(c) ? "Hoy a las &e" + f.grande.hora + "&f, hora peninsular, " : Character.toUpperCase(cuando(c).charAt(0)) + cuando(c).substring(1) + " ") + f.grande.sitio + ".")));
			}
			if (f.juego != null) {
				Partida.Tipo t = Partida.Tipo.valueOf(f.juego.tipo);
				cuerpo.add(Novedades.apartado(MenuJuegos.DIBUJOS.getOrDefault(t.clave(), "filled_map") + ";dibujo=juego_" + t.clave(), t.nombre, List.of(f.juego.reglas, "Vótala en &e/juegos&f.")));
			}
			if (m != null) {
				l.add(Ventanas.principal(mia(id, m) ? Ventanas.boton("filled_map", "&fVer mi misión", null, 220, Ventanas.orden("/" + f.clave + " ver")) : Ventanas.boton("compass", "&fIr con " + Misiones.corto(m.quien()), "&7Una flecha te guía hasta allí", 220, Ventanas.orden("/" + f.clave + " camino"))));
			}
		}
		if (!perdidos(j, f).isEmpty()) {
			l.add(Ventanas.boton("leather_helmet", "&fRecuperar " + perdidos(j, f).getFirst().edicion.objeto.corto, "&7No " + f.ediciones.getLast().objeto.lo() + " llevas encima ni " + f.ediciones.getLast().objeto.lo() + " tienes en el baúl", 220, Ventanas.orden("/" + f.clave + " recuperar")));
		}
		Ventanas.abrir(j, "&6&l" + f.nombre, true, DialogAction.CLOSE, cuerpo, List.of(), l, Ventanas.boton("Cerrar", null, 120, null), 1);
	}

	private static void portada(ServerPlayer j) {
		Cual c = hoy();
		if (c != null) {
			portada(j, c.fiesta);
		}
	}

	/** Lo que se lee al entrar: una vez cuando empieza y otra el día grande. @return la línea, o null si no toca; decirla la apunta */
	static MutableComponent aviso(ServerPlayer j) {
		Cual c = hoy();
		if (c == null) {
			return null;
		}
		UUID id = j.getUUID();
		boolean grande = c.fiesta.grande != null && diaGrande(c) && LocalTime.now(Economia.ZONA).isBefore(hora(c));
		String que = c.id() + (grande ? ":grande" : ""), antes = Parcelas.cuenta(id).fiestaAvisada;
		if (que.equals(antes) || !grande && antes != null && antes.startsWith(c.id())) {
			return null;
		}
		Parcelas.cambiar(id, x -> x.fiestaAvisada = que);
		return Texto.destacado("evento", grande ? "&f&l" + c.fiesta.grande.nombre + "&f, hoy a las &e" + c.fiesta.grande.hora + " &f" + c.fiesta.grande.sitio + ". "
			: "&f&l" + c.fiesta.nombre + "&f, hasta el &e" + CORTO.format(c.edicion.ultimo()) + "&f. " + c.fiesta.aviso + " ");
	}

	/** La orden de la que hay ahora: «/carnaval». */
	static String orden() {
		return "/" + hoy().fiesta.clave;
	}

	static String nombre() {
		return hoy().fiesta.nombre;
	}

	static String icono() {
		return hoy().fiesta.icono;
	}

	static String figura() {
		return hoy().fiesta.figura;
	}

	/** Una línea para «Para hoy», o null si ya no le queda nada. */
	static String paraHoy(ServerPlayer j) {
		Misiones.Cometido m = toca(j.getUUID());
		if (m == null) {
			return null;
		}
		if (mia(j.getUUID(), m)) {
			String[] va = MenuMisiones.enMarcha(j);
			return va[0] + (va[1].isEmpty() ? "" : ": " + va[1]);
		}
		return "Parte " + (m.n() + 1) + " de " + m.de() + ", con " + Misiones.corto(m.quien()) + " · ¤" + m.paga();
	}

	/** Lo que se lee entre los eventos de la semana, o null. */
	static DialogBody evento() {
		Cual c = hoy();
		if (c == null) {
			return null;
		}
		List<String> l = new ArrayList<>(List.of(c.edicion.historia.titulo + " Escribe &e/" + c.fiesta.clave + "&f."));
		if (c.fiesta.grande != null) {
			l.add(c.fiesta.grande.nombre + ": &e" + (diaGrande(c) ? "hoy" : CORTO.format(c.edicion.mejor())) + ", " + c.fiesta.grande.hora + "&f.");
		}
		if (c.fiesta.juego != null) {
			l.add("&e" + Partida.Tipo.valueOf(c.fiesta.juego.tipo).nombre + "&f cambia de regla: " + c.fiesta.juego.breve.toLowerCase(Locale.ROOT) + ".");
		}
		return Novedades.apartado(c.fiesta.icono + ";dibujo=" + c.fiesta.figura + ";fondo=" + c.fiesta.figura, c.fiesta.nombre + " · hasta el " + CORTO.format(c.edicion.ultimo()), l);
	}

	// --- En la ciudad -------------------------------------------------------------------------------------------------

	/** Una vez por segundo: pone y quita los adornos al llegar la fecha, y el día grande, su acto. */
	public static void tick(MinecraftServer servidor) {
		ServerLevel nivel = servidor.overworld();
		Entierro.tick(nivel);
		if (servidor.getTickCount() % 20 != 0) {
			return;
		}
		Cual c = hoy();
		if (c == null ? puesta != null : puesta == null || !c.clave().equals(puesta.clave())) {
			poner(servidor, nivel, c);
		}
		if (c == null) {
			return;
		}
		AdornosFiesta.tick(nivel, diaGrande(c));
		AdornosFiesta.rastro(nivel, huellas(servidor, c));
		if (c.fiesta.grande == null || !diaGrande(c) || grandeHecho == Economia.hoy()) {
			return;
		}
		LocalDateTime ya = LocalDateTime.now(Economia.ZONA);
		LocalTime empieza = hora(c);
		if (!ya.toLocalTime().isBefore(empieza) && ya.toLocalTime().isBefore(empieza.plusMinutes(1))) {
			grandeHecho = Economia.hoy();
			Notificaciones.aTodos(Notificaciones.Tipo.EVENTOS, Texto.destacado("evento", "&f&l" + c.fiesta.grande.nombre + "&f. " + c.fiesta.grande.aviso), j -> Sesion.iniciada(j) && !Juegos.juega(j));
			Entierro.convocar(20 * 60);
		}
	}

	private static void poner(MinecraftServer servidor, ServerLevel nivel, Cual c) {
		puesta = c;
		AdornosFiesta.quitar();
		Entierro.cancelar();
		AHORA_NO.clear();
		if (c != null) {
			List<Trozo> trozos = c.edicion.historia.capitulos.stream().flatMap(k -> k.pasos.stream()).filter(p -> p.es("trozos")).flatMap(p -> p.trozos.stream()).toList();
			AdornosFiesta.poner(nivel, c.fiesta.adornos, c.fiesta.colores, trozos);
			CalvosCraft.LOG.info("Empieza {}, hasta el {}", c.fiesta.nombre, c.edicion.hasta);
		} else {
			CalvosCraft.LOG.info("La fiesta ha terminado");
		}
		// La orden entra y sale de la lista de cada jugador, y el menú de /juegos cambia de reglas.
		servidor.getPlayerList().getPlayers().forEach(j -> {
			servidor.getCommands().sendCommands(j);
			Seguimiento.avisar(j);
		});
	}

	/** Al preparar la ciudad: lo que hubiera puesto ya no está. */
	public static void olvidar() {
		puesta = null;
	}

	static void salir(UUID id) {
		AHORA_NO.remove(id);
	}

	/** Un cohete que sube y estalla sin hacer daño a nadie. */
	public static void cohete(ServerLevel nivel, Vec3 p, Vec3 v, int forma, int... colores) {
		JuguetesGrandes.cohete(nivel, p, v, forma, colores);
	}

	// --- Las órdenes ---------------------------------------------------------------------------------------------------

	/** Cada fiesta tiene la suya. Fuera de sus fechas dice cuándo vuelve y permite recuperar lo que se ganó. */
	static void comandos(CommandDispatcher<CommandSourceStack> d) {
		for (Fiesta f : TODAS) {
			d.register(literal(f.clave).executes(c -> Comandos.con(c, (j, x) -> portada(j, f)))
				.then(literal("aceptar").executes(c -> Comandos.con(c, (j, x) -> aceptar(j))))
				.then(literal("ver").executes(c -> Comandos.con(c, (j, x) -> ver(j))))
				.then(literal("camino").executes(c -> Comandos.con(c, (j, x) -> camino(j))))
				.then(literal("empezar").executes(c -> Comandos.con(c, (j, x) -> tratar(j, m -> {
					if (Misiones.parado(j)) {
						Misiones.correr(j);
					}
				}))))
				.then(literal("entregar").executes(c -> Comandos.con(c, (j, x) -> tratar(j, m -> entregar(j, m)))))
				.then(literal("dejar").executes(c -> Comandos.con(c, (j, x) -> dejar(j))))
				.then(literal("recuperar").executes(c -> Comandos.con(c, (j, x) -> recuperar(j, f))))
				.then(literal("responder").then(argument("opcion", IntegerArgumentType.integer(0, 9)).executes(c -> Comandos.con(c, (j, x) -> responder(j, IntegerArgumentType.getInteger(c, "opcion"))))))
			);
		}
	}

	private static void ver(ServerPlayer j) {
		Misiones.Cometido m = toca(j.getUUID());
		if (m == null) {
			portada(j);
		} else {
			abrir(j, m, null);
		}
	}

	private static void dejar(ServerPlayer j) {
		Misiones.Cometido m = Misiones.enMarcha(j.getUUID());
		if (m != null && m.deFiesta()) {
			Misiones.dejar(j);
			j.sendSystemMessage(Texto.aviso("&fHas dejado la misión. Para seguir, habla con " + Misiones.corto(m.quien()) + "."));
		}
	}
}
