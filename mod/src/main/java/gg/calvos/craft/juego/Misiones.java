package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.red.ListaPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.Vec3;

/**
 * Las misiones de los vecinos: cada historia son cinco capítulos y cada capítulo, una misión. Lo que piden está en calvoscraft/misiones.json
 * y lo que cuentan al terminar, en vecinos.json. Se lleva una a la vez y se completan como mucho cuatro al día.
 * Con los mismos pasos funcionan los capítulos de la historia semanal ({@link Serie}), los recados largos ({@link Recados}) y las historias de {@link Fiestas}: cada uno es un {@link Cometido}.
 * Aquí se decide qué cuenta y cuándo; cómo se ve está en {@link MenuMisiones} y {@link Seguimiento}.
 */
public final class Misiones {
	/** Los capítulos que se pueden completar cada día, y cómo se dice. */
	static final int AL_DIA = 4;
	static final String TOPE = "cuatro capítulos";
	private static final int CADA = 10;
	/** Más que esto entre dos miradas no se corre: es un viaje. */
	private static final double ATAJO = 14;
	/** Desde dónde se ven los gestos del vecino. */
	private static final double JUNTO = 8;

	/** Una parte de la misión; van en orden y las siguientes no se enseñan hasta que tocan. */
	static final class Paso {
		String tipo, que, stat, unidad = "", sitio, dice, con, pregunta, falla, a, lleva, conque;
		/**
		 * En una prueba de acción ({@link Lance}): lo que se lee al empezar, el animal, el bloque que cae o se defiende y lo que no hay que tocar.
		 * En un encargo que se lleva a alguien, «acosan» es el animal que persigue a quien lo lleva, y «cuantos», los que puede haber a la vez.
		 */
		String grito, bicho, bloque, trampa, acosan;
		/** Cómo se llama lo que se recoge y lo que hay que esquivar: «una nota», «notas», «un yunque», «yunques». */
		String uno, varios, malo, malos;
		/** El vecino que propone la prueba, si no es quien encarga la misión, y lo que dice. */
		String avisa, cuenta;
		double talla;
		/** «tramos» dice cómo ir a cada uno de los «sitios» de una carrera. */
		List<String> opciones, sitios, tramos;
		int n, segundos, cuantos;
		boolean noche, salta;
		/** Solo en una fiesta: por dónde va un rastro, en puntos «x, z», y los trozos que hay que recoger (ver {@link Fiestas}). */
		List<double[]> camino;
		List<Fiestas.Trozo> trozos;

		boolean es(String cual) {
			return this.tipo.equals(cual);
		}

		/** Si empieza cuando el jugador lo dice, porque hay prisa. */
		boolean conPrisa() {
			return !this.accion() && (this.segundos > 0 || this.acosan != null);
		}

		/** Si es una prueba de acción: empieza al hablar con un vecino y aceptarla, y lleva su propio tiempo. */
		boolean accion() {
			return Lance.TIPOS.contains(this.tipo);
		}
	}

	/** Lo que hay que llevarle: un objeto o, si empieza por «#», cualquiera de su grupo. */
	static final class Entrega {
		String que, item;
		int n;

		boolean vale(ItemStack i) {
			if (i.isEmpty() || !ItemStack.isSameItemSameComponents(i, new ItemStack(i.getItem()))) {
				return false;
			}
			return this.item.startsWith("#") ? i.is(TagKey.create(Registries.ITEM, Identifier.parse(this.item.substring(1)))) : i.is(objeto(this.item));
		}

		int tiene(ServerPlayer j) {
			return j.getInventory().getNonEquipmentItems().stream().filter(this::vale).mapToInt(ItemStack::getCount).sum();
		}

		/** Lo que se pide o, si sirven varias cosas, la primera. */
		ItemStack muestra() {
			if (!this.item.startsWith("#")) {
				return new ItemStack(objeto(this.item));
			}
			var valen = BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, Identifier.parse(this.item.substring(1)))).iterator();
			return valen.hasNext() ? new ItemStack(valen.next()) : ItemStack.EMPTY;
		}
	}

	/** Los de la historia semanal y los recados dicen además quién los encarga y lo que cuenta al terminar; los de un vecino están en su historia. */
	static final class Capitulo {
		String titulo, pide, quien, ofrece, despues;
		/** En una fiesta, con qué recibe a quien vuelve con todo hecho. */
		String listo;
		List<Paso> pasos = List.of();
		List<Entrega> entrega = List.of();
	}

	static final class Historia {
		String corto, premio, ofrece, espera, lista;
		List<Capitulo> capitulos;
	}

	/**
	 * Lo que encarga un vecino.
	 *
	 * @param clave lo que se guarda en {@link Parcelas.Cuenta#mision}: el vecino de quien es la historia, la semanal o un recado
	 * @param n los capítulos que iban antes, y de cuántos
	 */
	record Cometido(String clave, String quien, Capitulo capitulo, int n, int de, int paga) {
		boolean deSerie() {
			return this.clave.equals(Serie.CLAVE);
		}

		boolean recado() {
			return this.clave.startsWith(Recados.CLAVE);
		}

		/** De la historia de una fiesta del año. */
		boolean deFiesta() {
			return this.clave.startsWith(Fiestas.CLAVE);
		}

		boolean ultimo() {
			return !this.recado() && this.n == this.de - 1;
		}

		/** «Termina antes la misión de Paco» */
		String nombre() {
			return (this.recado() ? "el recado de " : "la misión de ") + corto(this.quien);
		}
	}

	/** Lo que se acaba de cobrar por un capítulo, para enseñarlo. */
	record Cobro(int paga, int capitulo, boolean fin) {
	}

	public enum Estado {
		NADA, DISPONIBLE, EN_MARCHA, LISTA
	}

	/** Por dónde va un paso mientras se está jugando. */
	private static final class Marcha {
		/** Cuándo se acaba el tiempo, o 0 si no corre. */
		int limite;
		int punto;
		int fijo;
		int visto = -1;
		Vec3 sitio;
		boolean lista;
	}

	private static final JsonObject DATOS = Boceto.json("misiones.json");
	private static final List<Integer> PAGA = new Gson().fromJson(DATOS.get("paga"), new TypeToken<List<Integer>>() { }.getType());
	private static final Map<String, Historia> HISTORIAS = new Gson().fromJson(DATOS.get("vecinos"), new TypeToken<LinkedHashMap<String, Historia>>() { }.getType());
	private static final Map<UUID, Marcha> MARCHAS = new HashMap<>();
	/** Los que atienden un puesto con un botón para su misión. Los demás que atienden uno la ofrecen antes de abrirlo. */
	private static final Set<String> EN_SU_TIENDA = Set.of("candela", "chema");

	private Misiones() {
	}

	/** Al arrancar: si una misión pide algo que ya no existe, mejor saberlo que dejar a alguien sin poder terminarla. */
	public static void comprobar() {
		Serie.preparar();
		HISTORIAS.forEach((quien, h) -> h.capitulos.forEach(c -> comprobar(quien, c)));
		Serie.capitulos().forEach(c -> comprobar(c.quien, c));
		Recados.largos().forEach(c -> comprobar(c.quien, c));
		Fiestas.preparar();
		Fiestas.capitulos().forEach(c -> comprobar(c.quien, c));
	}

	private static void comprobar(String quien, Capitulo c) {
		for (Entrega e : c.entrega) {
			boolean existe = e.item.startsWith("#")
				? BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, Identifier.parse(e.item.substring(1)))).iterator().hasNext()
				: BuiltInRegistries.ITEM.getOptional(Identifier.parse(e.item)).isPresent();
			if (!existe) {
				CalvosCraft.LOG.error("La misión «{}» de {} pide algo que no existe: {}", c.titulo, quien, e.item);
			}
		}
		for (Paso p : c.pasos) {
			if (Stream.of(p.bicho, p.acosan).anyMatch(b -> b != null && !Bicho.existe(b)) || p.accion() && (p.grito == null || p.n == 0) || !Lance.nombrada(p) || p.acosan != null && p.cuantos == 0
				|| (p.avisa == null) != (p.cuenta == null) || p.avisa != null && !HISTORIAS.containsKey(p.avisa)) {
				CalvosCraft.LOG.error("A la misión «{}» de {} le falta un dato para «{}»", c.titulo, quien, p.que);
			}
			List<String> sitios = p.sitios != null ? p.sitios : p.sitio != null ? List.of(p.sitio) : List.of();
			if (sitios.stream().anyMatch(s -> !Lugares.existe(s))) {
				CalvosCraft.LOG.error("La misión «{}» de {} lleva a un sitio que no existe: {}", c.titulo, quien, sitios);
			}
		}
	}

	private static Item objeto(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
	}

	// --- Qué hay y cómo va ------------------------------------------------------------------------------

	static List<String> vecinos() {
		return List.copyOf(HISTORIAS.keySet());
	}

	static Historia historia(String vecino) {
		return HISTORIAS.get(vecino);
	}

	/** El nombre de pila de un vecino, tenga misiones o no, o de Ivy. */
	static String corto(String vecino) {
		return tiene(vecino) ? HISTORIAS.get(vecino).corto : vecino.equals("ivy") ? "Ivy" : Vecinos.nombre(vecino).split(" ")[0];
	}

	/** Si su historia se conoce haciendo misiones. */
	public static boolean tiene(String vecino) {
		return HISTORIAS.containsKey(vecino);
	}

	public static int hechos(UUID id, String vecino) {
		return Parcelas.cuenta(id).capitulos.getOrDefault(vecino, 0);
	}

	public static boolean terminada(UUID id, String vecino) {
		return tiene(vecino) && hechos(id, vecino) >= HISTORIAS.get(vecino).capitulos.size();
	}

	static int historias(UUID id) {
		return (int) HISTORIAS.keySet().stream().filter(v -> terminada(id, v)).count();
	}

	static int quedanHoy(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.diaMisiones == Economia.hoy() ? Math.max(0, AL_DIA - c.misionesHoy) : AL_DIA;
	}

	/** Lo que está en marcha, o null. */
	static Cometido enMarcha(UUID id) {
		String clave = Parcelas.cuenta(id).mision;
		return clave == null ? null : cometido(id, clave);
	}

	/** Lo siguiente que hay con esa clave, o null si está terminado, aún no ha llegado o ya no existe. */
	static Cometido cometido(UUID id, String clave) {
		return clave.equals(Serie.CLAVE) ? Serie.toca(id) : clave.startsWith(Fiestas.CLAVE) ? Fiestas.cometido(id, clave) : clave.startsWith(Recados.CLAVE) ? Recados.cometido(clave) : propio(id, clave);
	}

	/** El siguiente capítulo de la historia de ese vecino, o null si no tiene o ya está terminada. */
	private static Cometido propio(UUID id, String vecino) {
		if (!tiene(vecino) || terminada(id, vecino)) {
			return null;
		}
		int n = hechos(id, vecino);
		List<Capitulo> l = HISTORIAS.get(vecino).capitulos;
		return new Cometido(vecino, vecino, l.get(n), n, l.size(), PAGA.get(Math.min(n, PAGA.size() - 1)));
	}

	/** Lo que trata ahora con ese vecino: lo que ya le ha encargado, el capítulo semanal si le toca contarlo o, si no, su propia historia. */
	static Cometido con(UUID id, String vecino) {
		Cometido activo = enMarcha(id);
		if (activo != null && activo.quien.equals(vecino)) {
			return activo;
		}
		Cometido fiesta = Fiestas.toca(id);
		if (fiesta != null && fiesta.quien.equals(vecino)) {
			return fiesta;
		}
		Cometido semanal = Serie.toca(id);
		return semanal != null && semanal.quien.equals(vecino) ? semanal : propio(id, vecino);
	}

	/** El vecino de la misión en marcha, o null. */
	static String activa(UUID id) {
		Cometido m = enMarcha(id);
		return m == null ? null : m.quien;
	}

	/** El de la misión en marcha. */
	static String titulo(UUID id) {
		Cometido m = enMarcha(id);
		return m == null ? "Misión" : m.capitulo.titulo;
	}

	static boolean conRecado(UUID id) {
		Cometido m = enMarcha(id);
		return m != null && m.recado();
	}

	/** El que está haciendo con ese vecino, o el siguiente. */
	static Capitulo capitulo(UUID id, String vecino) {
		Cometido m = con(id, vecino);
		return m == null ? HISTORIAS.get(vecino).capitulos.getLast() : m.capitulo;
	}

	public static Estado estado(ServerPlayer j, String vecino) {
		return estado(j, con(j.getUUID(), vecino));
	}

	static Estado estado(ServerPlayer j, Cometido m) {
		Cometido activo = enMarcha(j.getUUID());
		if (m == null || activo != null && !activo.clave.equals(m.clave)) {
			return Estado.NADA;
		}
		if (activo != null) {
			return marcha(j).lista ? Estado.LISTA : Estado.EN_MARCHA;
		}
		return m.recado() || m.deFiesta() || quedanHoy(j.getUUID()) > 0 ? Estado.DISPONIBLE : Estado.NADA;
	}

	private static Marcha marcha(ServerPlayer j) {
		return MARCHAS.computeIfAbsent(j.getUUID(), k -> new Marcha());
	}

	/** El paso que toca, o null si no hay misión o solo falta entregar. */
	static Paso paso(UUID id) {
		Cometido m = enMarcha(id);
		if (m == null) {
			return null;
		}
		List<Paso> l = m.capitulo.pasos;
		int n = Parcelas.cuenta(id).paso;
		return n < l.size() ? l.get(n) : null;
	}

	/** Un paso con prisa que aún no ha empezado, o que se ha torcido: se empieza hablando con quien lo encargó. */
	static boolean parado(ServerPlayer j) {
		Paso p = paso(j.getUUID());
		return p != null && p.conPrisa() && marcha(j).limite == 0;
	}

	static int segundos(ServerPlayer j) {
		int limite = marcha(j).limite;
		Lance l = Lance.de(j);
		if (l != null && l.p.accion()) {
			return l.segundos();
		}
		return limite == 0 || limite == Integer.MAX_VALUE ? 0 : Math.max(0, (limite - ahora() + 19) / 20);
	}

	static int punto(ServerPlayer j) {
		return marcha(j).punto;
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	/** Cuánto lleva del paso que toca. */
	static int llevo(ServerPlayer j) {
		Paso p = paso(j.getUUID());
		if (p == null || p.n == 0 || p.accion() && Lance.de(j) == null) { // Una prueba de acción empieza siempre de cero.
			return 0;
		}
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		return Math.clamp(p.es("cuenta") ? contador(j, p.stat) - c.base : c.avance, 0, p.n);
	}

	private static boolean planta(ServerPlayer j) {
		Paso p = paso(j.getUUID());
		return p != null && p.es("cuenta") && p.stat.equals("planta");
	}

	/** Vuelve a plantar donde ya había plantado un jugador: no suma. */
	static void replantado(ServerPlayer j) {
		if (planta(j)) {
			Parcelas.cambiar(j.getUUID(), c -> c.base++);
		}
	}

	/** Arranca un brote plantado por un jugador: deja de contar, si es que había contado. */
	static void arrancado(ServerPlayer j) {
		if (planta(j) && llevo(j) > 0) {
			replantado(j);
		}
	}

	private static int contador(ServerPlayer j, String cual) {
		var s = j.getStats();
		return switch (cual) {
			case "duerme" -> s.getValue(Stats.CUSTOM, Stats.SLEEP_IN_BED) + s.getValue(Stats.CUSTOM, Stats.SLEEP_IN_STRAW_BED);
			case "toca" -> s.getValue(Stats.CUSTOM, Stats.PLAY_NOTEBLOCK) + s.getValue(Stats.CUSTOM, Stats.TUNE_NOTEBLOCK);
			case "pesca" -> s.getValue(Stats.CUSTOM, Stats.FISH_CAUGHT);
			case "planta" -> Encargos.plantados(j);
			case "cohete" -> s.getValue(Stats.ITEM_USED, Items.FIREWORK_ROCKET);
			default -> throw new IllegalArgumentException(cual);
		};
	}

	private static boolean todo(ServerPlayer j, Capitulo c) {
		return c.entrega.stream().allMatch(e -> e.tiene(j) >= e.n);
	}

	/** Con quién hay que hablar ahora, o null. */
	static String conQuien(ServerPlayer j) {
		UUID id = j.getUUID();
		String v = activa(id);
		if (v == null) {
			return null;
		}
		Paso p = paso(id);
		if (p == null) {
			return marcha(j).lista ? v : null;
		}
		if (p.accion()) {
			return Lance.de(j) == null ? Lance.quien(j, p) : null;
		}
		return p.es("adivina") || parado(j) ? v : p.es("habla") ? p.con : null;
	}

	/** Lo que lleva encima un vecino para ese jugador: 0 nada, 1 tiene algo que pedir, 2 espera la entrega, 3 hay que hablar con él. */
	public static int senal(ServerPlayer j, String vecino) {
		if (vecino.equals(conQuien(j))) {
			return estado(j, vecino) == Estado.LISTA ? 2 : 3;
		}
		return estado(j, vecino) == Estado.DISPONIBLE ? 1 : 0;
	}

	// --- Lo que se hace ---------------------------------------------------------------------------------

	static void sonar(ServerPlayer j, SoundEvent s, float volumen, float tono) {
		j.connection.send(new ClientboundSoundPacket(net.minecraft.core.Holder.direct(s), SoundSource.PLAYERS, j.getX(), j.getY() + 1, j.getZ(), volumen, tono, 0));
	}

	private static void avisar(ServerPlayer j, String texto) {
		j.sendSystemMessage(Texto.de(texto), true);
	}

	/** Cómo se llega a la misión en marcha: con la tecla de «Mi perfil», la que tenga puesta, con el gesto en Bedrock o con el comando si juega sin el mod. */
	private static Component dondeVerla(ServerPlayer j, Cometido m) {
		String verla = m.recado() ? "verlo" : "verla";
		if (AvisosBedrock.puede(j)) {
			return Texto.de("&f. &eAgáchate y abre el inventario &fpara " + verla);
		}
		return ServerPlayNetworking.canSend(j, ListaPayload.TYPE)
			? Texto.de("&f. Pulsa ").append(Component.keybind("key.calvoscraft.perfil").withStyle(ChatFormatting.YELLOW)).append(Texto.de(" &fpara " + verla))
			: Texto.de("&f. Escribe &e/perfil &fpara " + verla);
	}

	/** Al hacer clic en un vecino que tiene una historia pendiente y no abre su menú, se dice qué falta. */
	private static void explicar(ServerPlayer j, String quien, boolean conocido) {
		UUID id = j.getUUID();
		Cometido activo = enMarcha(id);
		if (con(id, quien) == null || activo != null && quien.equals(activo.quien)) {
			return;
		}
		if (activo != null) {
			sonar(j, SoundEvents.NOTE_BLOCK_BASS.value(), 0.5F, 1);
			j.sendSystemMessage(Texto.de("&fTermina antes &e" + activo.nombre()).append(dondeVerla(j, activo)), true);
			Seguimiento.avisar(j);
		} else if (quedanHoy(id) == 0) {
			sonar(j, SoundEvents.NOTE_BLOCK_BASS.value(), 0.5F, 1);
			avisar(j, "&fHoy ya has completado " + TOPE + ". &e" + corto(quien) + " &fte espera mañana");
		} else if (!conocido) {
			avisar(j, "&fHaz clic otra vez para ver qué necesita &e" + corto(quien));
		}
	}

	/** Prepara el paso que toca. */
	private static void empezarPaso(ServerPlayer j) {
		MARCHAS.put(j.getUUID(), new Marcha());
		Paso p = paso(j.getUUID());
		int base = p != null && p.es("cuenta") ? contador(j, p.stat) : 0;
		Parcelas.cambiar(j.getUUID(), c -> {
			c.base = base;
			c.avance = 0;
		});
		mirar(j);
		Seguimiento.avisar(j);
	}

	static boolean aceptar(ServerPlayer j, Cometido m) {
		if (estado(j, m) != Estado.DISPONIBLE) {
			return false;
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			c.mision = m.clave;
			c.paso = 0;
		});
		if (m.deSerie()) {
			Serie.avisado(j.getUUID());
		}
		empezarPaso(j);
		Paso p = paso(j.getUUID());
		if (parado(j)) {
			correr(j);
		} else if (p != null && p.accion() && p.avisa == null) { // Ya está hablando con quien se la propone.
			Lance.ofrecer(j, p);
		}
		sonar(j, SoundEvents.VILLAGER_YES, 0.5F, 1.2F);
		junto(j, m.quien, "aplaude");
		return true;
	}

	/** Echa a andar el reloj de un paso con prisa. Si va a tener a alguien detrás, antes se lo explica una tarjeta y empieza al aceptarla. */
	static void correr(ServerPlayer j) {
		Paso p = paso(j.getUUID());
		if (p != null && p.acosan != null) {
			Lance.ofrecer(j, p);
			return;
		}
		arrancar(j);
	}

	static void arrancar(ServerPlayer j) {
		Paso p = paso(j.getUUID());
		if (p == null || !p.conPrisa()) {
			return;
		}
		Marcha m = new Marcha();
		m.limite = p.segundos == 0 ? Integer.MAX_VALUE : ahora() + p.segundos * 20;
		m.sitio = j.position();
		MARCHAS.put(j.getUUID(), m);
		if (p.es("trozos")) { // Se recogen todos de una vez: al empezar otra vez, vuelven a estar los que tenía.
			Parcelas.cambiar(j.getUUID(), c -> c.avance = 0);
		}
		if (p.acosan != null) {
			Lance.Acoso.soltar(j, p);
		}
		Seguimiento.avisar(j);
	}

	static void dejar(ServerPlayer j) {
		Parcelas.cambiar(j.getUUID(), c -> {
			c.mision = null;
			c.paso = c.base = c.avance = 0;
		});
		MARCHAS.remove(j.getUUID());
		Lance.salir(j.getUUID());
		Seguimiento.avisar(j);
	}

	/** El encargo con perseguidores se ha cancelado: no corre hasta que se acepte otra vez. */
	static void parar(ServerPlayer j) {
		marcha(j).limite = 0;
	}

	static void fallar(ServerPlayer j, String motivo) {
		marcha(j).limite = 0;
		Lance.salir(j.getUUID());
		sonar(j, SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.7F);
		avisar(j, "&c" + motivo + " &fHabla con " + corto(activa(j.getUUID())) + " para volver a intentarlo");
		Seguimiento.avisar(j);
	}

	private static void hecho(ServerPlayer j) {
		Paso antes = paso(j.getUUID());
		Parcelas.cambiar(j.getUUID(), c -> c.paso++);
		empezarPaso(j);
		Paso p = paso(j.getUUID());
		if (p != null && p.acosan != null && p.segundos == 0) {
			correr(j); // El reparto sigue sin volver a por el encargo, en cuanto acepte.
		} else if (p != null && p.accion() && antes.es("habla") && antes.con.equals(Lance.quien(j, p))) {
			Lance.ofrecer(j, p);
		}
		sonar(j, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7F, 1.1F);
	}

	/** Ha terminado la prueba de acción que tocaba. */
	static void superado(ServerPlayer j, Paso p) {
		if (paso(j.getUUID()) == p) {
			if (p.dice != null) {
				contar(j, p.dice);
			}
			hecho(j);
		}
	}

	/** @return si era la buena */
	static boolean responder(ServerPlayer j, int opcion) {
		Paso p = paso(j.getUUID());
		if (p == null || !p.es("adivina")) {
			return false;
		}
		if (opcion != 0) {
			sonar(j, SoundEvents.VILLAGER_NO, 0.5F, 1.1F);
			junto(j, activa(j.getUUID()), "niega");
			return false;
		}
		junto(j, activa(j.getUUID()), "salta");
		hecho(j);
		return true;
	}

	/**
	 * Clic en alguien de la ciudad.
	 *
	 * @param conocido si ya se han presentado
	 * @param atiende si al hacerle clic abre otra cosa, así que solo se le interrumpe cuando hace falta
	 * @return lo que dice, vacío si ha abierto el menú de su misión, o null si no tiene nada que ver con las misiones
	 */
	public static String hablar(ServerPlayer j, String quien, boolean conocido, boolean atiende) {
		if (!Sesion.iniciada(j) || Obra.activa(j)) {
			return null;
		}
		UUID id = j.getUUID();
		String v = activa(id);
		if (v == null) {
			if (Fiestas.hablar(j, quien)) {
				return "";
			}
			if (conocido && !EN_SU_TIENDA.contains(quien) && estado(j, quien) == Estado.DISPONIBLE) {
				MenuMisiones.abrir(j, quien);
				return "";
			}
			if (conocido && (Recados.hablar(j, quien) || !atiende && Rumores.hablar(j, quien))) {
				return "";
			}
			if (!atiende) {
				explicar(j, quien, conocido);
			}
			return null;
		}
		Paso p = paso(id);
		if (p != null && quien.equals(conQuien(j)) && (p.accion() || p.acosan != null && parado(j))) {
			if (p.accion()) {
				Lance.ofrecer(j, p);
			} else {
				correr(j);
			}
			return p.cuenta != null ? p.cuenta : enMarcha(id).capitulo.pide;
		}
		if (p != null && p.es("habla") && quien.equals(p.con)) {
			if (parado(j)) {
				avisar(j, "&fHabla primero con " + corto(v) + " para empezar");
				return null;
			}
			hecho(j);
			return p.dice;
		}
		if (quien.equals(v)) {
			mirar(j);
			if (!atiende || quien.equals(conQuien(j))) {
				MenuMisiones.abrir(j, quien);
				return "";
			}
		}
		if (conocido && !atiende && Recados.hablar(j, quien)) {
			return "";
		}
		if (!atiende) {
			explicar(j, quien, conocido);
		}
		return null;
	}

	/** Abre su misión, si tiene una para él. @return si la tiene */
	public static boolean ofrecer(ServerPlayer j, String quien) {
		if (!Sesion.iniciada(j) || Obra.activa(j) || estado(j, quien) != Estado.DISPONIBLE) {
			return false;
		}
		MenuMisiones.abrir(j, quien);
		return true;
	}

	/** Una caricia a Nube. */
	public static void acariciar(ServerPlayer j) {
		Paso p = paso(j.getUUID());
		if (p == null || !p.es("caricia") || Obra.activa(j)) {
			return;
		}
		if (parado(j)) {
			avisar(j, "&fHabla primero con " + corto(activa(j.getUUID())) + " para empezar");
		} else if (p.lleva != null && !j.getMainHandItem().is(objeto(p.lleva)) && !j.getOffhandItem().is(objeto(p.lleva))) {
			avisar(j, "&fSostén " + p.conque + " en la mano");
		} else {
			contar(j, p.dice);
			hecho(j);
		}
	}

	/** Lo que se descubre, sin que lo diga nadie. */
	private static void contar(ServerPlayer j, String que) {
		j.sendSystemMessage(Texto.aviso("&f" + que));
	}

	/** El último paso ha terminado él solo, sin nadie a quien volver a ver: se da por hecho y se cobra. */
	static Cobro concluir(ServerPlayer j) {
		Parcelas.cambiar(j.getUUID(), c -> c.paso++);
		return entregar(j);
	}

	/** Entrega lo que pedía, cobra y escucha cómo sigue la historia. @return lo que ha cobrado, o null si falta algo */
	static Cobro entregar(ServerPlayer j) {
		UUID id = j.getUUID();
		Cometido m = enMarcha(id);
		if (m == null || paso(id) != null || Obra.activa(j) || !todo(j, m.capitulo)) {
			return null;
		}
		int paga = m.paga;
		boolean fin = m.ultimo();
		List<ItemStack> vuelta = new ArrayList<>();
		for (Entrega e : m.capitulo.entrega) {
			int quedan = e.n;
			for (ItemStack i : j.getInventory().getNonEquipmentItems()) {
				if (quedan > 0 && e.vale(i)) {
					int n = Math.min(quedan, i.getCount());
					// El cubo y el frasco vacíos siguen siendo suyos.
					var envase = i.getItem().getCraftingRemainder();
					if (envase != null) {
						vuelta.add(envase.withCount(envase.count() * n).create());
					}
					i.shrink(n);
					quedan -= n;
				}
			}
		}
		Parcelas.cambiar(id, c -> {
			c.monedas += paga;
			if (m.recado()) {
				Recados.apuntar(c, m.clave);
				Parcelas.anotar("Recados", paga);
			} else if (m.deFiesta()) { // No gasta los capítulos de ese día.
				c.capitulos.put(m.clave, m.n + 1);
				Parcelas.anotar("Fiestas", paga);
			} else {
				c.capitulos.put(m.clave, m.n + 1);
				Parcelas.anotar("Misiones", paga);
				c.misionesHoy = c.diaMisiones == Economia.hoy() ? c.misionesHoy + 1 : 1;
				c.diaMisiones = Economia.hoy();
			}
			if (fin && m.deSerie()) {
				c.titulos.add(Serie.TITULO.clave());
				c.fichas += Serie.TIRADAS;
			}
			c.mision = null;
			c.paso = c.base = c.avance = 0;
		});
		Semana.sumar(j, "misiones", 1);
		MARCHAS.remove(id);
		vuelta.forEach(i -> Baul.entregar(j, i));
		if (fin && !m.deSerie()) {
			Baul.entregar(j, m.deFiesta() ? Fiestas.objeto(j, m.clave) : premio(j, m.quien));
		}
		Mercado.asentar(j);
		celebrar(j, m, fin);
		Recorrido.hecho(j, Recorrido.Sello.VECINO);
		return new Cobro(paga, m.n, fin);
	}

	/** El gesto de ese vecino, si lo tiene delante. */
	private static void junto(ServerPlayer j, String quien, String gesto) {
		Vec3 p = quien == null ? null : Vecinos.donde(quien);
		if (p != null && p.distanceToSqr(j.position()) < JUNTO * JUNTO) {
			Vecinos.hacer(j, quien, gesto);
		}
	}

	private static void celebrar(ServerPlayer j, Cometido m, boolean fin) {
		junto(j, m.quien, fin ? "celebra" : "salta");
		Vec3 p = Vecinos.donde(m.quien);
		if (p != null) {
			j.level().sendParticles(fin ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.HAPPY_VILLAGER, p.x, p.y + 1.4, p.z, fin ? 60 : 16, 0.5, 0.6, 0.5, fin ? 0.3 : 0);
		}
		// Queda escrito, por si se cierra el menú sin leerlo.
		String premio = !fin ? "" : m.deSerie() ? "&f, &e" + Serie.TIRADAS + " tiradas gratis &fy el título &e«" + Serie.TITULO.nombre() + "»" : " &fy &e" + (m.deFiesta() ? Fiestas.nombre(m.clave) : HISTORIAS.get(m.quien).premio);
		j.sendSystemMessage(Texto.aviso("&f" + (fin ? "Historia completada" : m.recado() ? "Recado completado" : m.deFiesta() ? "Parte completada" : "Capítulo completado") + ": &e¤" + m.paga + premio + "&f. Ahora tienes &e¤" + Parcelas.cuenta(j.getUUID()).monedas + "&f."));
		Seguimiento.avisar(j);
		if (!fin) {
			sonar(j, SoundEvents.PLAYER_LEVELUP, 0.7F, 1.2F);
			return;
		}
		sonar(j, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6F, 1);
		Discord.ivy("📖 **" + j.getGameProfile().name() + "** ha completado la historia " + (m.deSerie() ? "semanal, «" + Serie.titulo() + "»" : m.deFiesta() ? "de " + Fiestas.nombre() : "de " + Vecinos.nombre(m.quien)));
	}

	/** Lo que lleva en la cabeza ese vecino. Quien no ve los modelos propios recibe un gorro teñido de su color. Ninguno protege. */
	static ItemStack premio(ServerPlayer j, String v) {
		Historia h = HISTORIAS.get(v);
		boolean dibujado = PaqueteRecursos.tiene(j) || Bedrock.es(j);
		ItemStack i = new ItemStack(dibujado ? Items.PAPER : Items.LEATHER_HELMET);
		i.set(DataComponents.ITEM_NAME, Texto.de("&6" + h.premio));
		i.set(DataComponents.LORE, new ItemLore(List.of(
			Botonera.linea("&7Regalo de " + Vecinos.nombre(v)), Botonera.linea("&7Por completar su historia"), Botonera.linea("&7Úsalo en la mano para ponértelo")
		)));
		Recompensas.marcar(j, i);
		if (dibujado) {
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "vecinos/" + v));
			i.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setSwappable(true).build());
			i.set(DataComponents.MAX_STACK_SIZE, 1);
		} else {
			i.set(DataComponents.DYED_COLOR, new DyedItemColor(MenuMisiones.tinte(v)));
			i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		}
		return i;
	}

	// --- Cada medio segundo -----------------------------------------------------------------------------

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA == 0) {
			for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
				if (activa(j.getUUID()) != null && Sesion.iniciada(j) && j.isAlive() && !j.isSpectator()) {
					mirar(j);
					avanzar(j);
				}
			}
		}
		Lance.tick(servidor);
		Descubre.tick(servidor);
		Seguimiento.tick(servidor);
		Serie.tick(servidor);
	}

	/** Si ya solo queda ir a entregar. */
	private static void mirar(ServerPlayer j) {
		UUID id = j.getUUID();
		Cometido activo = enMarcha(id);
		if (activo == null) {
			return;
		}
		Marcha m = marcha(j);
		boolean lista = paso(id) == null && !Obra.activa(j) && todo(j, activo.capitulo);
		if (lista && !m.lista) {
			sonar(j, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.4F);
		}
		// Quien acaba de acertar una pregunta ya está con el vecino.
		if (lista && !m.lista && !(activo.capitulo.entrega.isEmpty() && !activo.capitulo.pasos.isEmpty() && activo.capitulo.pasos.getLast().es("adivina"))) {
			avisar(j, (!activo.capitulo.entrega.isEmpty() ? "&aYa tienes todos los objetos. " : activo.recado() ? "&aRecado cumplido. " : "&aMisión cumplida. ") + "&fVuelve con " + corto(activo.quien));
		}
		m.lista = lista;
	}

	private static void avanzar(ServerPlayer j) {
		UUID id = j.getUUID();
		Paso p = paso(id);
		if (p == null || Obra.activa(j)) {
			return;
		}
		if (p.accion()) {
			Lance.mirar(j, p);
			return;
		}
		Marcha m = marcha(j);
		if (p.conPrisa()) {
			if (m.limite == 0) {
				if (p.acosan != null) {
					Lance.mirar(j, p);
				}
				return;
			}
			if (ahora() >= m.limite) {
				fallar(j, "Se ha agotado el tiempo.");
				return;
			}
			if (m.sitio.distanceTo(j.position()) > ATAJO) {
				fallar(j, "En esta misión no puedes usar viajes rápidos.");
				return;
			}
			m.sitio = j.position();
		}
		switch (p.tipo) {
			case "visita" -> {
				if (Lugares.dentro(j, p.sitio)) {
					contar(j, p.dice);
					hecho(j);
					return;
				}
			}
			case "rastro" -> sumar(j, Fiestas.rastrear(j, p, llevo(j)));
			case "trozos" -> {
				int antes = m.punto;
				m.punto = Fiestas.recoger(j, p, antes);
				sumar(j, Integer.bitCount(m.punto) - Integer.bitCount(antes));
			}
			case "carrera" -> {
				if (Lugares.dentro(j, p.sitios.get(m.punto))) {
					if (++m.punto == p.sitios.size()) {
						avisar(j, "&a¡Has llegado a tiempo! &fTiempo restante: " + segundos(j) + " s");
						hecho(j);
						return;
					}
					sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.7F, 1 + 0.2F * m.punto);
				}
			}
			case "noria" -> mantener(j, m, Lugares.enNoria(j) && (!p.noche || Lugares.deNoche(j)));
			case "mira" -> mantener(j, m, Lugares.mira(j, p.a));
			default -> {
			}
		}
		int lleva = llevo(j);
		if (p.n > 0 && lleva >= p.n) {
			if (p.dice != null && !p.es("habla")) {
				contar(j, p.dice);
			}
			hecho(j);
		} else if (lleva != m.visto) {
			if (m.visto >= 0) {
				Seguimiento.avisar(j);
			}
			m.visto = lleva;
		}
	}

	/** Va a memoria y se guarda con lo siguiente que cambie, o al salir. */
	private static void sumar(ServerPlayer j, int cuanto) {
		Parcelas.cuenta(j.getUUID()).avance += Math.max(0, cuanto);
	}

	/** Suma un segundo por cada segundo seguido. */
	private static void mantener(ServerPlayer j, Marcha m, boolean bien) {
		m.fijo = bien ? m.fijo + CADA : 0;
		if (m.fijo >= 20) {
			m.fijo = 0;
			sumar(j, 1);
		}
	}

	public static void salir(ServerPlayer j) {
		Lance.desconecta(j.getUUID());
		if (MARCHAS.remove(j.getUUID()) != null && activa(j.getUUID()) != null) {
			Parcelas.cambiar(j.getUUID(), c -> { });
		}
		Seguimiento.salir(j.getUUID());
		Semana.salir(j.getUUID());
		Fiestas.salir(j.getUUID());
	}

	/** Para arreglar a mano lo que haga falta: cuántos capítulos lleva con ese vecino, o de la historia semanal. */
	static void poner(ServerPlayer j, String vecino, int capitulos) {
		Parcelas.cambiar(j.getUUID(), c -> {
			c.capitulos.put(vecino, capitulos);
			c.misionesHoy = 0;
			c.mision = null;
		});
		MARCHAS.remove(j.getUUID());
	}
}
