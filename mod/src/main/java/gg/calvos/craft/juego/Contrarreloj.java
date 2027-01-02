package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.literal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Aros;
import gg.calvos.craft.ciudad.Aros.Pieza;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Noria;
import gg.calvos.craft.mixin.ChunkMapAccessor;
import gg.calvos.craft.mixin.TrackedEntityAccessor;
import gg.calvos.craft.red.GuiaPayload;
import gg.calvos.craft.red.RotuloPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Carreras contra el reloj por la ciudad: a pie por los tejados y en barca por el río. Se corren a cualquier hora, también a solas, y cada uno ve solo sus aros.
 * El trazado está en contrarreloj.json. Donde de un tejado al siguiente no llega un salto, el aro lanza a quien corre: cada tic se le da la velocidad que lo lleva por una curva.
 * Como en {@link Juegos}, lo que se lleva encima se guarda al salir y se devuelve al terminar.
 */
public final class Contrarreloj {
	/** La de la tarjeta de los juegos, los rótulos y las cabeceras de sus ventanas. */
	static final String FIGURA = "juego_contrarreloj";
	static final String NOMBRE = "Contrarreloj";

	enum Medalla {
		BRONCE("Bronce", "el bronce", "&6", 50), PLATA("Plata", "la plata", "&7", 100), ORO("Oro", "el oro", "&e", 200);

		final String nombre, la, color;
		final int paga;

		Medalla(String nombre, String la, String color, int paga) {
			this.nombre = nombre;
			this.la = la;
			this.color = color;
			this.paga = paga;
		}
	}

	/** Los tics en los que quien cruza un aro por un lado entra en su curva. */
	private static final double CENTRAR = 6;

	/** Lo que se lleva la primera carrera terminada de cada día. */
	static final int PAGA_DIA = 30;

	/** La curva con la que un aro lanza hasta ese sitio. Sale de su centro: quien lo cruza por un lado entra en ella en los primeros tics. @param de el pie del aro; sube, cuánto tira hacia arriba al salir; baja, desde cuánto más alto llega; sale y llega, qué parte del camino se adelanta en cada extremo */
	private record Vuelo(Vec3 de, Vec3 a, int tics, double sube, double baja, double sale, double llega) {
		private Vec3 en(Vec3 desde, int tic) {
			double u = Mth.clamp(tic / (double) this.tics, 0, 1), w = 1 - u, c1 = 3 * w * w * u, c2 = 3 * w * u * u, c3 = u * u * u, s = c1 * this.sale + c2 * (1 - this.llega) + c3;
			return new Vec3(
				this.de.x + (this.a.x - this.de.x) * s, w * w * w * this.de.y + c1 * (this.de.y + this.sube) + c2 * (this.a.y + this.baja) + c3 * this.a.y, this.de.z + (this.a.z - this.de.z) * s
			).add(desde.subtract(this.de).scale(Math.max(0, 1 - tic / CENTRAR)));
		}
	}

	/** @param en donde se pisa al pasar por él */
	private record Punto(String nombre, Vec3 en, float giro, Vuelo vuelo) {
		/** Desde dónde se sigue después de él. */
		private Vec3 despues() {
			return this.vuelo == null ? this.en : this.vuelo.a;
		}
	}

	enum Trazado {
		TEJADOS("Tejados", "por los tejados", "A pie, de azotea en azotea", BossEvent.BossBarColor.YELLOW), RIO("Río", "del río", "En barca, de lago a lago", BossEvent.BossBarColor.BLUE);

		final String nombre, de, dice;
		private final BossEvent.BossBarColor color;
		private final List<Punto> puntos = new ArrayList<>();
		private Vec3 salida, cartel;
		private float giro, giroCartel;
		/** Hasta cuántos segundos vale cada una, de oro a bronce. */
		private final int[] tiempos = new int[3];
		/** Lo que se tardaría sin perder ni un instante, en milésimas. */
		private int minimo;

		Trazado(String nombre, String de, String dice, BossEvent.BossBarColor color) {
			this.nombre = nombre;
			this.de = de;
			this.dice = dice;
			this.color = color;
		}

		String clave() {
			return this.name().toLowerCase(Locale.ROOT);
		}

		boolean barca() {
			return this == RIO;
		}

		int segundos(Medalla m) {
			return this.tiempos[Medalla.ORO.ordinal() - m.ordinal()];
		}

		/** La de ese tiempo, o null. */
		Medalla medalla(int ms) {
			return ms <= this.tiempos[0] * 1000 ? Medalla.ORO : ms <= this.tiempos[1] * 1000 ? Medalla.PLATA : ms <= this.tiempos[2] * 1000 ? Medalla.BRONCE : null;
		}

		static Trazado de(String clave) {
			for (Trazado r : values()) {
				if (r.clave().equals(clave)) {
					return r;
				}
			}
			return null;
		}
	}

	/** Un cronómetro de los que marcan las salidas. */
	public record Cartel(String clave, Vec3 en, float giro, String texto) {
	}

	/** Lo más deprisa que se va a pie y en barca, en bloques por segundo, con margen; y lo cerca que hay que pasar del centro de un aro. */
	private static final double CORRE = 9, REMA = 10.5, CERCA = 1.9, CERCA_BARCA = 2.8, ALTO = 3;
	/** Cada cuántos tics mira lo que ha avanzado. */
	private static final int TRAMO = 60;
	/** De «3» a «¡Ya!», y lo que se celebra la llegada antes de volver. */
	private static final int CUENTA = 70, FIESTA = 70;
	/** Lo que se puede estar sin pasar por ningún aro y corriendo en total, en tics. */
	private static final int QUIETO = 90 * 20, MAXIMO = 15 * 60 * 20;
	/** Lo que se puede caer por debajo del tramo antes de volver al último aro; si se queda de pie en un sitio del que no se sube con un salto, basta con menos. Y lo que se puede apartar. */
	private static final double CAIDA = 4, ESCALON = 2.2, LEJOS = 32;
	/** Hasta dónde se ocultan los nenúfares a quien va en barca, y a qué altura están. */
	private static final int NENUFARES = 20, AGUA = 72;

	static {
		for (JsonElement e : Boceto.json("contrarreloj.json").getAsJsonArray("recorridos")) {
			leer(e.getAsJsonObject());
		}
	}

	private static final class Corredor {
		private final ServerPlayer j;
		private final Trazado r;
		private final Vec3 vuelta;
		private final float giro;
		private int t = -CUENTA;
		private long ya;
		/** El aro que toca, y desde cuándo. */
		private int va, desde;
		private final Map<Integer, Aros.Aro> aros = new HashMap<>();
		private final List<Aros.Aro> pasados = new ArrayList<>();
		private Vec3 sale, antes, vuelve;
		private Vuelo vuelo;
		private int vt;
		private BarcaDeCarrera barca;
		private final Set<BlockPos> jaula = new HashSet<>(), nenufares = new HashSet<>();
		private ServerBossEvent barra;
		private GuiaPayload mapa = GuiaPayload.NADA;
		/** Lo que ha avanzado en el último tramo, y los tramos en los que ha sido más de lo que se corre o se rema. */
		private double metros;
		private int raros;
		/** Los tics que lleva de pie por debajo del tramo. */
		private int abajo;
		private int fin = -1, ms, medalla, nuevas, paga, delDia, mejor;
		private boolean vale, record;
		private Marca batida;

		private Corredor(ServerPlayer j, Trazado r) {
			this.j = j;
			this.r = r;
			this.vuelta = j.position();
			this.giro = j.getYRot();
			this.vuelve = r.salida;
		}

		private Entity quien() {
			return this.barca != null ? this.barca : this.j;
		}
	}

	/** El mejor tiempo de un recorrido, en milésimas, y de quién es. */
	record Marca(UUID quien, int ms) {
	}

	private static final Map<UUID, Corredor> CORREN = new HashMap<>();
	/** Los corredores y las barcas que tiene tan cerca quien corre que se chocaría con ellos: no los ve. */
	private static final Map<UUID, Set<Integer>> TAPADOS = new HashMap<>();
	/** Cuándo ha abandonado cada uno: el mismo clic no debe usar además lo que acaba de recuperar. */
	private static final Map<UUID, Integer> ABANDONAN = new HashMap<>();

	private Contrarreloj() {
	}

	// --- El trazado ------------------------------------------------------------------------------------------------

	private static Vec3 sitio(JsonArray a) {
		return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
	}

	private static void leer(JsonObject o) {
		Trazado r = Trazado.de(o.get("clave").getAsString());
		r.salida = sitio(o.getAsJsonArray("salida"));
		r.giro = o.getAsJsonArray("salida").get(3).getAsFloat();
		r.cartel = sitio(o.getAsJsonArray("cartel"));
		r.giroCartel = o.getAsJsonArray("cartel").get(3).getAsFloat();
		for (int i = 0; i < 3; i++) {
			r.tiempos[i] = o.getAsJsonArray("medallas").get(i).getAsInt();
		}
		Vec3 antes = r.salida;
		double s = 0;
		for (JsonElement e : o.getAsJsonArray("puntos")) {
			JsonObject p = e.getAsJsonObject(), v = p.getAsJsonObject("vuelo");
			Punto q = new Punto(
				p.get("nombre").getAsString(), sitio(p.getAsJsonArray("en")), p.get("giro").getAsFloat(),
				v == null ? null : new Vuelo(sitio(p.getAsJsonArray("en")), sitio(v.getAsJsonArray("a")), v.get("tics").getAsInt(), v.get("sube").getAsDouble(), v.get("baja").getAsDouble(), v.get("sale").getAsDouble(), v.get("llega").getAsDouble())
			);
			s += Math.max(0, plano(antes, q.en) - 2 * (r.barca() ? CERCA_BARCA : CERCA)) / (r.barca() ? REMA : CORRE) + (v == null ? 0 : q.vuelo.tics / 20.0 * 0.9);
			antes = q.despues();
			r.puntos.add(q);
		}
		r.minimo = (int) Math.max(s * 1000, r.segundos(Medalla.ORO) * 720);
	}

	private static double plano(Vec3 a, Vec3 b) {
		return Math.hypot(a.x - b.x, a.z - b.z);
	}

	public static List<Cartel> carteles() {
		List<Cartel> l = new ArrayList<>();
		for (Trazado r : Trazado.values()) {
			Marca m = record(r);
			l.add(new Cartel(r.clave(), r.cartel, r.giroCartel, " &6&l" + NOMBRE + " \n &f" + r.nombre + (m == null ? " " : " · &e" + tiempo(m.ms) + " \n &7Récord de &f" + Parcelas.nombre(m.quien) + " ")));
		}
		return l;
	}

	/** El cronómetro que la marca. */
	static Vec3 cronometro(Trazado r) {
		return r.cartel;
	}

	/** Delante de su cronómetro. */
	static Vec3 salida(Trazado r) {
		double a = Math.toRadians(r.giroCartel);
		return r.cartel.add(-Math.sin(a) * 2, 0, Math.cos(a) * 2);
	}

	/** La clave del recorrido, si es el cronómetro de una salida; si no, null. */
	static String de(Entity e) {
		for (Trazado r : Trazado.values()) {
			if (e.entityTags().contains(Aros.ETIQUETA + r.clave())) {
				return r.clave();
			}
		}
		return null;
	}

	// --- Las marcas ------------------------------------------------------------------------------------------------

	/** «1:02,45». */
	static String tiempo(int ms) {
		int c = ms / 10;
		return c / 6000 + ":" + String.format(Locale.ROOT, "%02d,%02d", c / 100 % 60, c % 100);
	}

	/** «1:02», para los de las medallas. */
	static String redondo(int s) {
		return s / 60 + ":" + String.format(Locale.ROOT, "%02d", s % 60);
	}

	/** «−1,25 s». */
	static String diferencia(int ms) {
		int c = Math.abs(ms / 10);
		return (ms < 0 ? "−" : "+") + c / 100 + "," + String.format(Locale.ROOT, "%02d", c % 100) + " s";
	}

	/** El mejor tiempo de alguien, o 0. */
	static int propia(Trazado r, UUID id) {
		return Parcelas.cuenta(id).crono.getOrDefault(r.clave(), 0);
	}

	/** Lo que se llevaría por la primera carrera de hoy, o 0 si ya la ha terminado. */
	static int premio(UUID id) {
		return Parcelas.cuenta(id).diaCrono == Economia.hoy() ? 0 : Marcador.cabe(id, PAGA_DIA);
	}

	/** De más rápido a más lento. */
	static List<Map.Entry<UUID, Integer>> clasificacion(Trazado r) {
		return Parcelas.cuentas().stream().filter(id -> propia(r, id) > 0).map(id -> Map.entry(id, propia(r, id))).sorted(Map.Entry.comparingByValue()).toList();
	}

	/** El récord del servidor, o null si nadie ha terminado. */
	static Marca record(Trazado r) {
		Marca m = null;
		for (UUID id : Parcelas.cuentas()) {
			int ms = propia(r, id);
			if (ms > 0 && (m == null || ms < m.ms)) {
				m = new Marca(id, ms);
			}
		}
		return m;
	}

	// --- Empezar ---------------------------------------------------------------------------------------------------

	static boolean corre(ServerPlayer j) {
		return CORREN.containsKey(j.getUUID());
	}

	private static void encima(ServerPlayer j, String texto) {
		j.sendSystemMessage(Texto.de(texto), true);
	}

	static void empezar(ServerPlayer j, Trazado r) {
		Corredor c = CORREN.get(j.getUUID());
		if (c != null) {
			if (c.fin < 0) {
				repetir(c, r);
			}
		} else if (Juegos.juega(j)) {
			encima(j, "&fEstás en una partida: sal antes con &e/juegos salir");
		} else if (Juegos.apuntado(j)) {
			encima(j, "&fParticipas en la próxima partida: podrás correr después");
		} else if (!Viajes.estaEnCasa(j)) {
			Viajes.salir(j, () -> {
				Bienvenida.alSpawn(j);
				empezar(j, r);
			});
		} else if (Combate.enCombate(j)) {
			encima(j, "&cEstás en combate: no puedes correr todavía");
		} else if (j.gameMode() != GameType.SURVIVAL && !Obra.activa(j)) {
			encima(j, "&fPara correr, vuelve antes a &e/gamemode survival");
		} else if (j.isAlive() && !Bienvenida.ocupada(j)) {
			entrar(j, r);
		}
	}

	private static void entrar(ServerPlayer j, Trazado r) {
		Corredor c = new Corredor(j, r);
		Juegos.apartar(j);
		CORREN.put(j.getUUID(), c);
		c.barra = new ServerBossEvent(UUID.randomUUID(), Texto.de("&6" + NOMBRE), r.color, BossEvent.BossBarOverlay.PROGRESS);
		c.barra.addPlayer(j);
		j.getInventory().setItem(0, Partida.objeto(Items.RECOVERY_COMPASS, "&eVolver al último aro", Bedrock.es(j) ? "&7Toca para usarlo" : "&7Clic derecho para usarla"));
		j.getInventory().setItem(1, Partida.objeto(Items.CLOCK, "&aEmpezar de nuevo", "&7Vuelves a la salida, con el tiempo a cero"));
		ItemStack abandonar = Partida.objeto(Items.DYE.red(), "&cAbandonar", "&7Recuperas tu inventario y vuelves a donde estabas");
		abandonar.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("barrier"));
		j.getInventory().setItem(8, abandonar);
		j.getInventory().setSelectedSlot(4); // Con la mano vacía se ve mejor el camino.
		j.connection.send(new ClientboundSetHeldSlotPacket(4));
		colocar(c);
	}

	private static void repetir(Corredor c, Trazado r) {
		if (c.r == r) {
			quitarAros(c);
			c.va = 0;
			c.raros = 0;
			c.vuelo = null;
			c.t = -CUENTA;
			colocar(c);
			return;
		}
		soltar(c, true);
		empezar(c.j, r);
	}

	/** En la salida, con los dos primeros aros a la vista. */
	private static void colocar(Corredor c) {
		c.vuelve = c.r.salida;
		c.desde = 0;
		llevar(c, c.r.salida, c.r.giro);
		aros(c);
	}

	private static ServerLevel ciudad() {
		return CalvosCraft.servidor().overworld();
	}

	/** Lo pone en ese sitio; por el río, en su barca. */
	private static void llevar(Corredor c, Vec3 en, float giro) {
		bajar(c);
		c.vuelo = null;
		c.j.teleportTo(ciudad(), en.x, en.y, en.z, Set.of(), giro, c.r.barca() ? 8 : 4, true);
		c.j.setDeltaMovement(Vec3.ZERO);
		if (c.r.barca()) {
			c.barca = new BarcaDeCarrera(ciudad(), c.j);
			c.barca.snapTo(en.x, en.y - 0.45, en.z, giro, 0);
			ciudad().addFreshEntity(c.barca);
			c.j.startRiding(c.barca, true, false);
		}
		c.antes = en;
		c.metros = -20; // El salto no cuenta como avance.
	}

	private static void bajar(Corredor c) {
		if (c.barca != null) {
			BarcaDeCarrera b = c.barca;
			c.barca = null;
			c.j.stopRiding();
			b.discard();
		}
	}

	// --- Los aros --------------------------------------------------------------------------------------------------

	private static Pieza pieza(Corredor c, int i) {
		return i == c.r.puntos.size() - 1 ? Pieza.META : c.r.puntos.get(i).vuelo != null ? Pieza.IMPULSO : c.r.barca() ? Pieza.FLOTADOR : Pieza.ARO;
	}

	/** El que toca y el de después. */
	private static void aros(Corredor c) {
		for (int i = c.va; i < Math.min(c.va + 2, c.r.puntos.size()); i++) {
			Punto p = c.r.puntos.get(i);
			c.aros.computeIfAbsent(i, k -> Aros.poner(c.j, pieza(c, k), p.en, p.giro));
		}
		Aros.Aro toca = c.aros.get(c.va);
		if (toca != null) {
			toca.siguiente();
		}
	}

	private static void quitarAros(Corredor c) {
		c.aros.values().forEach(Aros.Aro::quitar);
		c.pasados.forEach(Aros.Aro::quitar);
		c.aros.clear();
		c.pasados.clear();
	}

	// --- Cada tic --------------------------------------------------------------------------------------------------

	public static void tick() {
		if (CORREN.isEmpty()) {
			return;
		}
		for (Corredor c : List.copyOf(CORREN.values())) {
			tick(c);
		}
	}

	private static void tick(Corredor c) {
		ServerPlayer j = c.j;
		if (!j.isAlive() || j.level() != ciudad() || j.gameMode() != GameType.SURVIVAL) {
			soltar(c, true);
			return;
		}
		cuidar(c);
		c.pasados.removeIf(a -> a.tick(c.t, false));
		c.aros.forEach((i, a) -> a.tick(c.t, i == c.va));
		if (c.fin >= 0) {
			if (c.barca == null && j.isUnderWater()) { // La de los tejados es un chapuzón: sale a flote para leer su tiempo.
				j.connection.send(new ClientboundSetEntityMotionPacket(j.getId(), new Vec3(0, 0.3, 0)));
			}
			if (++c.fin >= FIESTA) {
				soltar(c, true);
				MenuContrarreloj.resultado(j, c.r, c.ms, c.mejor, c.medalla, c.nuevas, c.paga, c.delDia, c.vale, c.record, c.batida);
			}
			return;
		}
		if (c.r.barca() && c.barca != null && j.getVehicle() != c.barca) {
			if (c.barca.isRemoved()) {
				llevar(c, c.vuelve, haciaElSiguiente(c));
			} else {
				j.startRiding(c.barca, true, false);
			}
		}
		if (c.t < 0) {
			contar(c);
			return;
		}
		c.t++;
		if (c.vuelo != null) {
			volar(c);
		} else {
			vigilar(c);
		}
		if (CORREN.get(j.getUUID()) != c || c.fin >= 0) {
			return;
		}
		Vec3 ahora = c.quien().position();
		mirarAro(c, c.antes, ahora);
		c.antes = ahora;
		if (c.fin < 0) {
			marcador(c);
		}
	}

	/** Las mismas condiciones para todos: sin efectos, sin volar y sin hambre. */
	private static void cuidar(Corredor c) {
		ServerPlayer j = c.j;
		j.resetFallDistance();
		if (j.isFallFlying()) {
			j.stopFallFlying();
		}
		if (!j.getActiveEffects().isEmpty()) {
			j.removeAllEffects();
		}
		if (j.getAbilities().flying || j.getAbilities().mayfly) {
			Juegos.posar(j);
		}
		if (!c.r.barca() && j.isPassenger()) {
			j.stopRiding();
		}
		if (j.tickCount % 20 == 0) {
			j.setHealth(j.getMaxHealth());
			j.getFoodData().setFoodLevel(20);
			j.getFoodData().setSaturation(5);
		}
		if (j.tickCount % 4 == 0) {
			tapar(c);
		}
		if (c.r.barca() && j.tickCount % 10 == 0) {
			nenufares(c);
		}
	}

	/** «Bronce 2:10 · Plata 1:20 · Oro 1:00». */
	private static String tiempos(Trazado r) {
		return Arrays.stream(Medalla.values()).map(m -> m.color + m.nombre + " &f" + redondo(r.segundos(m))).collect(Collectors.joining(" &7· "));
	}

	private static void contar(Corredor c) {
		ServerPlayer j = c.j;
		BlockPos pie = BlockPos.containing(c.r.salida);
		if (c.t == -CUENTA && !((ServerLevel) j.level()).getChunkSource().chunkMap.isChunkTracked(j, pie.getX() >> 4, pie.getZ() >> 4)) {
			return; // Aún no le ha llegado la ciudad de alrededor.
		}
		if (c.t % 10 == 0) {
			jaula(c, true);
		}
		if (c.r.barca() && c.t % 10 == 0 && plano(c.quien().position(), c.r.salida) > 1.6) {
			llevar(c, c.r.salida, c.r.giro);
		}
		int faltan = -c.t++;
		if (faltan == CUENTA) {
			rotulo(j, "&6&l¡Prepárate!", "&f" + c.r.dice, 0, 16, 2);
		} else if (faltan <= 60 && faltan % 20 == 0) {
			rotulo(j, "&e&l" + faltan / 20, "&f" + c.r.dice, 0, 22, 0);
			Juegos.sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.7F, 1);
		}
		if (c.t < 0) {
			if (faltan % 5 == 0) {
				barra(c);
				encima(j, tiempos(c.r)); // También tapa «Pulsa Mayús para bajarte».
			}
			return;
		}
		jaula(c, false);
		c.ya = System.nanoTime();
		c.antes = c.quien().position();
		rotulo(j, "&a&l¡Ya!", "", 0, 12, 6);
		Juegos.sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 2);
	}

	/** Barreras alrededor de la salida, solo en su cliente, hasta que puede salir. */
	private static void jaula(Corredor c, boolean cerrada) {
		ServerLevel nivel = ciudad();
		BlockPos pie = BlockPos.containing(c.r.salida);
		if (!cerrada) {
			c.jaula.forEach(p -> c.j.connection.send(new ClientboundBlockUpdatePacket(nivel, p)));
			c.jaula.clear();
			return;
		}
		int lado = c.r.barca() ? 2 : 1;
		for (int x = -lado; x <= lado; x++) {
			for (int z = -lado; z <= lado; z++) {
				if (Math.max(Math.abs(x), Math.abs(z)) == lado) {
					for (int y = 0; y < (c.r.barca() ? 1 : 2); y++) {
						enjaular(c, nivel, pie.offset(x, y, z));
					}
				}
			}
		}
		if (!c.r.barca()) {
			enjaular(c, nivel, pie.above(2));
		}
	}

	private static void enjaular(Corredor c, ServerLevel nivel, BlockPos p) {
		BlockState hay = nivel.getBlockState(p);
		if (hay.getCollisionShape(nivel, p).isEmpty()) {
			c.jaula.add(p);
			c.j.connection.send(new ClientboundBlockUpdatePacket(p, Blocks.BARRIER.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, !hay.getFluidState().isEmpty())));
		}
	}

	// --- Los impulsos ----------------------------------------------------------------------------------------------

	private static void lanzar(Corredor c, Punto p) {
		c.vuelo = p.vuelo;
		c.vt = 0;
		if (c.barca != null && Bedrock.es(c.j)) {
			Vec3 en = c.barca.position();
			bajar(c); // En Bedrock, la barca no se deja llevar: vuela a cuerpo y otra lo espera donde cae.
			c.j.teleportTo(en.x, en.y + 0.5, en.z);
		}
		c.sale = c.quien().position();
		Juegos.sonar(c.j, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.9F, 1);
		Juegos.sonar(c.j, SoundEvents.BREEZE_JUMP, 0.8F, 1);
		ciudad().sendParticles(ParticleTypes.CLOUD, c.sale.x, c.sale.y + 0.6, c.sale.z, 16, 0.5, 0.3, 0.5, 0.08);
	}

	/** Cada tic se le envía lo que avanza la curva y un poco más hacia donde debería ir, contando con lo que tarda en llegarle. */
	private static void volar(Corredor c) {
		Vuelo v = c.vuelo;
		int k = ++c.vt, tarda = Math.min(8, Math.round(c.j.connection.latency() / 50F)) + 1;
		Entity e = c.quien();
		if (k <= v.tics) {
			Vec3 falta = v.en(c.sale, Math.max(0, k - tarda)).subtract(e.position()).scale(0.15);
			if (falta.length() > 0.5) {
				falta = falta.normalize().scale(0.5);
			}
			Vec3 a = v.en(c.sale, k).subtract(v.en(c.sale, k - 1)).add(falta);
			// Una barca en el aire pierde una décima de lo que avanza y cae un poco cada tic.
			c.j.connection.send(new ClientboundSetEntityMotionPacket(e.getId(), c.barca != null ? new Vec3(a.x / 0.9, a.y + 0.04, a.z / 0.9) : a));
			if (k % 3 == 0) {
				ciudad().sendParticles(ParticleTypes.FIREWORK, e.getX(), e.getY() + 0.3, e.getZ(), 2, 0.2, 0.1, 0.2, 0.02);
			}
			return;
		}
		if (k < v.tics + tarda) {
			return;
		}
		c.vuelo = null;
		c.metros = -20;
		if (c.r.barca() && c.barca == null || plano(e.position(), v.a) > 3.5 || Math.abs(e.getY() - v.a.y) > 3) {
			llevar(c, v.a, haciaElSiguiente(c));
		}
	}

	// --- Pasar por los aros y volver -------------------------------------------------------------------------------

	private static float haciaElSiguiente(Corredor c) {
		Vec3 a = c.r.puntos.get(c.va).en;
		return c.va == 0 ? c.r.giro : (float) Math.toDegrees(Math.atan2(c.vuelve.x - a.x, a.z - c.vuelve.z));
	}

	/** Lo mira en todo el trecho desde el tic anterior: a esas velocidades se podría pasar de largo entre dos. */
	private static void mirarAro(Corredor c, Vec3 antes, Vec3 ahora) {
		Punto p = c.r.puntos.get(c.va);
		Vec3 paso = ahora.subtract(antes);
		double largo = paso.lengthSqr(), u = largo < 1.0E-6 ? 0 : Mth.clamp(p.en.subtract(antes).dot(paso) / largo, 0, 1);
		Vec3 q = antes.add(paso.scale(u));
		if (plano(q, p.en) > (c.r.barca() ? CERCA_BARCA : CERCA) || Math.abs(q.y - p.en.y) > ALTO) {
			return;
		}
		Aros.Aro a = c.aros.remove(c.va);
		if (a != null) {
			a.soltar();
			c.pasados.add(a);
		}
		c.va++;
		c.desde = c.t;
		c.vuelve = p.despues();
		if (c.va == c.r.puntos.size()) {
			llegar(c);
			return;
		}
		Juegos.sonar(c.j, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8F, 1 + 0.8F * c.va / c.r.puntos.size());
		ciudad().sendParticles(c.j, ParticleTypes.WAX_ON, true, true, p.en.x, p.en.y + 1.6, p.en.z, 14, 0.9, 0.9, 0.9, 0.3);
		if (p.vuelo != null) {
			lanzar(c, p);
		}
		aros(c);
	}

	/** Si se ha caído o se ha ido, vuelve al último aro; si lleva mucho sin moverse, se termina. */
	private static void vigilar(Corredor c) {
		Entity e = c.quien();
		Punto p = c.r.puntos.get(c.va);
		c.metros += plano(c.antes, e.position());
		if (c.t % TRAMO == 0) {
			c.raros += c.metros > (c.r.barca() ? 34 : 30) ? 1 : 0;
			c.metros = 0;
		}
		if (c.t - c.desde > QUIETO || c.t > MAXIMO) {
			c.j.sendSystemMessage(Texto.aviso("&fLa contrarreloj ha terminado: llevabas un rato sin pasar por ningún aro."));
			soltar(c, true);
			return;
		}
		double falta = Math.min(c.vuelve.y, p.en.y) - e.getY();
		c.abajo = !c.r.barca() && falta > ESCALON && e.onGround() ? c.abajo + 1 : 0;
		boolean cae = !c.r.barca() && falta > CAIDA || c.abajo > 10;
		boolean lejos = Math.min(plano(e.position(), c.vuelve), plano(e.position(), p.en)) > Math.max(LEJOS, plano(c.vuelve, p.en));
		if (cae || lejos) {
			volver(c);
		}
	}

	private static void volver(Corredor c) {
		if (c.t < 0 || c.fin >= 0 || c.vuelo != null) {
			return;
		}
		llevar(c, c.vuelve, haciaElSiguiente(c));
		Juegos.sonar(c.j, SoundEvents.ENDERMAN_TELEPORT, 0.4F, 1.3F);
	}

	// --- Lo que lee ------------------------------------------------------------------------------------------------

	/** Con el modpack, en el rótulo de los juegos; sin él, el título de Minecraft. */
	private static void rotulo(ServerPlayer j, String titulo, String debajo, int entra, int dura, int sale) {
		if (ServerPlayNetworking.canSend(j, RotuloPayload.TYPE)) {
			ServerPlayNetworking.send(j, new RotuloPayload(FIGURA, NOMBRE, titulo, debajo, entra, dura, sale));
			return;
		}
		Juegos.grande(j, Juegos.marca("contrarreloj"), titulo, debajo, entra, dura, sale);
	}

	private static void marcador(Corredor c) {
		if (c.t % 2 == 0) {
			int ms = (int) ((System.nanoTime() - c.ya) / 1_000_000);
			Medalla m = c.r.medalla(ms);
			String t = tiempo(ms);
			encima(c.j, "&f&l" + t.substring(0, t.length() - 1) + (m == null ? "" : " &7· " + m.color + m.nombre + " &f" + redondo(c.r.segundos(m))));
		}
		if (c.t % 4 == 0) {
			barra(c);
		}
	}

	private static void barra(Corredor c) {
		Punto p = c.r.puntos.get(c.va);
		var texto = Texto.de("&6" + NOMBRE + " &7· &fAro &e" + (c.va + 1) + " de " + c.r.puntos.size() + " &7· &f" + p.nombre).copy();
		if (c.vuelo == null) {
			texto.append(Seguimiento.rumbo(c.j, p.en));
		}
		c.barra.setName(texto);
		c.barra.setProgress(Mth.clamp(c.va / (float) c.r.puntos.size(), 0, 1));
		c.mapa = Indicacion.enviar(c.j, c.mapa, FIGURA, p.en, true);
	}

	// --- Llegar ----------------------------------------------------------------------------------------------------

	private static void llegar(Corredor c) {
		ServerPlayer j = c.j;
		UUID id = j.getUUID();
		c.ms = (int) ((System.nanoTime() - c.ya) / 1_000_000);
		c.fin = 0;
		c.vale = c.ms >= c.r.minimo && c.raros < 2;
		c.mejor = propia(c.r, id);
		c.batida = record(c.r);
		Medalla m = c.vale ? c.r.medalla(c.ms) : null;
		c.medalla = m == null ? -1 : m.ordinal();
		boolean mejora = c.vale && (c.mejor == 0 || c.ms < c.mejor);
		c.record = c.vale && (c.batida == null || c.ms < c.batida.ms);
		if (c.vale) {
			apuntar(c, id, mejora);
		}
		String debajo = !c.vale ? "&fEsta carrera no puntúa" : c.record ? "&6Récord del servidor" : c.mejor == 0 ? m == null ? "&fTu primera marca" : m.color + "Medalla de " + m.nombre.toLowerCase(Locale.ROOT)
			: (mejora ? "&a" + diferencia(c.ms - c.mejor) + " &f· Tu mejor marca" : "&e" + diferencia(c.ms - c.mejor) + " &fsobre tu marca");
		rotulo(j, "&6&l" + tiempo(c.ms), debajo, 0, FIESTA - 8, 8);
		Juegos.sonar(j, mejora || c.record ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 0.8F, 1);
		Vec3 p = j.position();
		ciudad().sendParticles(ParticleTypes.FIREWORK, p.x, p.y + 1.6, p.z, 40, 0.6, 0.8, 0.6, 0.14);
		ciudad().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.x, p.y + 1, p.z, 30, 0.5, 0.8, 0.5, 0.35);
		c.barra.setName(Texto.de("&6" + NOMBRE + " &7· &fMeta"));
		c.barra.setProgress(1);
		encima(j, "");
		if (c.record) {
			Aros.renovar(ciudad());
			if (c.batida != null && !c.batida.quien.equals(id)) {
				Notificaciones.aTodos(Notificaciones.Tipo.JUGADORES, Texto.destacado("evento", "&f&l" + Parcelas.nombre(id) + " &fha batido el récord de la contrarreloj " + c.r.de + ": &e" + tiempo(c.ms) + "&f."), q -> q != j);
			}
		}
	}

	/** Su marca y lo que cobra: cada medalla, la primera vez que la consigue, y la primera carrera del día. */
	private static void apuntar(Corredor c, UUID id, boolean mejora) {
		String clave = c.r.clave();
		int tenia = Parcelas.cuenta(id).cronoMedallas.getOrDefault(clave, 0);
		for (Medalla m : Medalla.values()) {
			c.paga += m.ordinal() >= tenia && m.ordinal() <= c.medalla ? m.paga : 0;
		}
		c.nuevas = Math.max(0, c.medalla + 1 - tenia);
		boolean primera = Parcelas.cuenta(id).diaCrono != Economia.hoy();
		Parcelas.cambiar(id, x -> {
			if (mejora) {
				x.crono.put(clave, c.ms);
			}
			if (c.medalla >= tenia) {
				x.cronoMedallas.put(clave, c.medalla + 1);
			}
			x.diaCrono = Economia.hoy();
		});
		if (c.paga > 0) {
			Parcelas.repartir(Map.of(id, c.paga), NOMBRE);
		}
		if (primera) {
			c.delDia = Marcador.sumar(id, PAGA_DIA, NOMBRE);
		}
	}

	// --- Salir -----------------------------------------------------------------------------------------------------

	/** Recupera lo suyo. @param vuelve si además se le lleva a donde estaba */
	private static void soltar(Corredor c, boolean vuelve) {
		ServerPlayer j = c.j;
		CORREN.remove(j.getUUID());
		quitarAros(c);
		bajar(c);
		Juegos.devolver(j);
		c.barra.removeAllPlayers();
		Set<Integer> tapados = TAPADOS.remove(j.getUUID());
		if (!j.hasDisconnected()) {
			jaula(c, false);
			c.nenufares.forEach(p -> j.connection.send(new ClientboundBlockUpdatePacket(ciudad(), p)));
			Indicacion.enviar(j, c.mapa, null, null, true);
			encima(j, "");
			if (tapados != null) {
				tapados.forEach(e -> mirar(e, j));
			}
		}
		if (vuelve) {
			j.teleportTo(ciudad(), c.vuelta.x, c.vuelta.y, c.vuelta.z, Set.of(), c.giro, 0, true);
			j.resetFallDistance();
		}
	}

	/** Si otra cosa necesita su inventario o su sitio: una partida que empieza, otro mundo o el final de la sesión. */
	static void dejar(ServerPlayer j, boolean vuelve) {
		Corredor c = CORREN.get(j.getUUID());
		if (c != null) {
			soltar(c, vuelve);
		}
	}

	/** Al desconectarse. */
	static void desconectar(ServerPlayer j) {
		Corredor c = CORREN.get(j.getUUID());
		if (c != null) {
			soltar(c, false);
			j.snapTo(c.vuelta.x, c.vuelta.y, c.vuelta.z, c.giro, 0);
		}
	}

	static void abandonar(ServerPlayer j) {
		Corredor c = CORREN.get(j.getUUID());
		if (c == null) {
			encima(j, "&fNo estás en ninguna contrarreloj");
			return;
		}
		if (c.fin < 0) {
			soltar(c, true);
			j.sendSystemMessage(Texto.aviso("&fHas abandonado la contrarreloj y has recuperado tu inventario."));
		}
	}

	/** Al apagar el servidor. */
	static void cerrar() {
		List.copyOf(CORREN.values()).forEach(c -> soltar(c, true));
	}

	// --- Sin estorbos ----------------------------------------------------------------------------------------------

	/** Los nenúfares frenarían la barca en su cliente: mientras corre no los ve. En el mundo siguen en su sitio. */
	private static void nenufares(Corredor c) {
		ServerLevel nivel = ciudad();
		BlockPos en = c.quien().blockPosition().atY(AGUA);
		for (BlockPos p : BlockPos.betweenClosed(en.offset(-NENUFARES, 0, -NENUFARES), en.offset(NENUFARES, 0, NENUFARES))) {
			if (nivel.getBlockState(p).is(Blocks.LILY_PAD) && c.nenufares.add(p.immutable())) {
				c.j.connection.send(new ClientboundBlockUpdatePacket(p.immutable(), Blocks.AIR.defaultBlockState()));
			}
		}
	}

	/** Si quien corre tiene esa entidad tan cerca que chocaría con ella: no se le envía. */
	public static boolean tapa(Entity e, ServerPlayer j) {
		Set<Integer> suyos = TAPADOS.isEmpty() ? null : TAPADOS.get(j.getUUID());
		return suyos != null && suyos.contains(e.getId());
	}

	private static void tapar(Corredor c) {
		Set<Integer> ahora = new HashSet<>();
		double r = c.r.barca() ? 6 : 1.6;
		for (Entity e : ciudad().getEntities(c.j, c.quien().getBoundingBox().inflate(r, 3, r), e -> e != c.barca && (e instanceof ServerPlayer q && corre(q) || c.r.barca() && e instanceof AbstractBoat))) {
			ahora.add(e.getId());
			e.getPassengers().forEach(p -> ahora.add(p.getId()));
		}
		Set<Integer> antes = TAPADOS.getOrDefault(c.j.getUUID(), Set.of());
		if (ahora.equals(antes)) {
			return;
		}
		TAPADOS.put(c.j.getUUID(), ahora);
		Set<Integer> cambian = new HashSet<>(antes);
		cambian.addAll(ahora);
		cambian.stream().filter(e -> antes.contains(e) != ahora.contains(e)).forEach(e -> mirar(e, c.j));
	}

	/** Lo envía o lo retira ahora mismo, sin esperar a que cambie de cubo. */
	private static void mirar(int e, ServerPlayer j) {
		if (((ChunkMapAccessor) ciudad().getChunkSource().chunkMap).calvoscraft$seguidas().get(e) instanceof TrackedEntityAccessor s) {
			s.calvoscraft$mirar(j);
		}
	}

	// --- Los objetos y las órdenes ---------------------------------------------------------------------------------

	private static InteractionResult usar(Player j) {
		if (!(j instanceof ServerPlayer sp) || !corre(sp)) {
			Integer cuando = ABANDONAN.isEmpty() ? null : ABANDONAN.remove(j.getUUID());
			return cuando != null && Math.abs(j.tickCount - cuando) < 4 ? InteractionResult.FAIL : InteractionResult.PASS;
		}
		Corredor c = CORREN.get(sp.getUUID());
		Item i = sp.getMainHandItem().getItem();
		if (sp.getCooldowns().isOnCooldown(sp.getMainHandItem())) {
			return InteractionResult.FAIL;
		}
		if (i == Items.RECOVERY_COMPASS) {
			volver(c);
		} else if (i == Items.CLOCK) {
			empezar(sp, c.r);
		} else if (i == Items.DYE.red()) {
			abandonar(sp);
			ABANDONAN.put(sp.getUUID(), sp.tickCount);
		} else {
			return InteractionResult.FAIL;
		}
		ItemStack lleva = sp.getMainHandItem();
		if (!lleva.isEmpty() && corre(sp)) {
			sp.getCooldowns().addCooldown(lleva, 20);
		}
		return InteractionResult.FAIL;
	}

	/** Antes que Proteccion: quien corre no abre puertas ni toca nada de la ciudad, solo usa lo que lleva en la barra. */
	public static void registrar() {
		UseItemCallback.EVENT.register((j, nivel, mano) -> nivel.isClientSide() ? InteractionResult.PASS : usar(j));
		UseBlockCallback.EVENT.register((j, nivel, mano, golpe) -> {
			InteractionResult r = nivel.isClientSide() ? InteractionResult.PASS : usar(j);
			if (r == InteractionResult.FAIL && j instanceof ServerPlayer sp) {
				sp.inventoryMenu.sendAllDataToRemote();
			}
			return r;
		});
		UseEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> nivel.isClientSide() ? InteractionResult.PASS : usar(j));
		AttackEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> j instanceof ServerPlayer sp && corre(sp) ? InteractionResult.FAIL : InteractionResult.PASS);
		AttackBlockCallback.EVENT.register((j, nivel, mano, p, lado) -> j instanceof ServerPlayer sp && corre(sp) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	static void comandos(CommandDispatcher<CommandSourceStack> d) {
		LiteralArgumentBuilder<CommandSourceStack> raiz = literal("contrarreloj").executes(c -> Comandos.con(c, (j, x) -> MenuContrarreloj.abrir(j)));
		LiteralArgumentBuilder<CommandSourceStack> ver = literal("ver"), marcas = literal("marcas").executes(c -> Comandos.con(c, (j, x) -> MenuContrarreloj.marcas(j, Trazado.TEJADOS)));
		for (Trazado r : Trazado.values()) {
			raiz.then(literal(r.clave()).executes(c -> Comandos.con(c, (j, x) -> empezar(j, r))));
			ver.then(literal(r.clave()).executes(c -> Comandos.con(c, (j, x) -> MenuContrarreloj.ver(j, r))));
			marcas.then(literal(r.clave()).executes(c -> Comandos.con(c, (j, x) -> MenuContrarreloj.marcas(j, r))));
		}
		d.register(raiz.then(ver).then(marcas).then(literal("volver").executes(c -> Comandos.con(c, (j, x) -> {
			if (CORREN.get(j.getUUID()) instanceof Corredor q) {
				volver(q);
			} else {
				encima(j, "&fNo estás en ninguna contrarreloj");
			}
		}))).then(literal("salir").executes(c -> Comandos.con(c, (j, x) -> abandonar(j)))));
	}
}
