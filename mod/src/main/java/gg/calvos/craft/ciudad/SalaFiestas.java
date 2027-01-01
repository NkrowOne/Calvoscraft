package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.ChunkMapAccessor;
import gg.calvos.craft.mixin.TrackedEntityAccessor;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Lo que hay en el Party Club Sahur además de los bloques: quién lo llena, los asientos y lo que enseñan las máquinas de baile durante una partida.
 * Los sitios salen de herramientas/ciudad/fiesta.py; los muebles y los focos los pone {@link Comercios}, y lo que pasa al tocarlos está en juego/Fiesta.java.
 * La pista está bajo la calle: sus muebles, sus luces y su gente solo se envían a quien está en ella o en el vestíbulo.
 */
public final class SalaFiestas {
	private static final int COMPAS = 10;
	/** El techo de la pista y el del vestíbulo, desde donde se ve por el hueco de la escalera. */
	private static final double TECHO = 73, VESTIBULO = 79.5;
	private static final double X0 = -92, X1 = -65, Z0 = -23, Z1 = -7, PUERTA = -72, BALCON = -70, FACHADA = -12;
	/** A esta distancia, quien no baila mira a quien se acerca. */
	private static final double SALUDA = 6;
	private static final Brightness PLENA = new Brightness(15, 15);

	/** Lleva esta etiqueta quien contesta al tocarlo: los de las barras, la taquilla, la cabina y la puerta de la sala VIP. */
	public static final String ATIENDE = "calvoscraft_fiesta_atiende";
	/** Lo que anda cada dos tics quien atiende una barra, cuánto se aparta de ella para hacerlo y a cuánto de la barra están sus clientes. */
	private static final double PASO = 0.28, SE_APARTA = 0.3, CLIENTE = 3.8;
	/** Con las manos se llega tan lejos como a los bloques: si no, a quien está detrás de una barra no se le alcanza. */
	private static final AttributeModifier ALCANCE = new AttributeModifier(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "fiesta_alcance"), 1.5, AttributeModifier.Operation.ADD_VALUE);
	private static final Set<UUID> ALCANZAN = new HashSet<>();

	/**
	 * Una barra, para quien la atiende. Lo largo va de «desde» a «hasta»; lo ancho, de donde se pone él a donde se dejan las copas.
	 * @param enZ si lo largo va de norte a sur
	 */
	private record Barra(boolean enZ, double desde, double hasta, double detras, double medio, double alto) {
		private double largo(double x, double z) {
			return this.enZ ? z : x;
		}

		private double ancho(double x, double z) {
			return this.enZ ? x : z;
		}

		private Vec3 punto(double largo, double ancho, double y) {
			return this.enZ ? new Vec3(ancho, y, largo) : new Vec3(largo, y, ancho);
		}

		private boolean junto(ServerPlayer j) {
			double l = this.largo(j.getX(), j.getZ());
			return !j.isSpectator() && j.isAlive() && !j.hasDisconnected() && Math.abs(j.getY() + 1 - this.alto) < 1.6 && l > this.desde - 1.5 && l < this.hasta + 1.5 && Math.abs(this.ancho(j.getX(), j.getZ()) - this.medio) < CLIENTE;
		}
	}

	/** @param nadie lo que pasa si al final no se la sirven */
	private record Pedido(ServerPlayer jugador, String copa, Runnable alBeber, Runnable nadie) {
	}

	private static final class Persona {
		private final double x, y, z;
		private final float giro;
		private final String quien, deBedrock;
		private final boolean baila, honda;
		private Adorno.Muneco java;
		private FigurasBedrock.Persona bedrock;
		/** Solo quien atiende una barra: cuál es, dónde está ahora, a quién atiende, lo que le han pedido y su gesto. */
		private final Barra barra;
		private final Reaccion reaccion = new Reaccion();
		private final Deque<Pedido> pedidos = new ArrayDeque<>();
		private double px, pz;
		private ServerPlayer cliente;
		private int ocupada, suelta;

		private Persona(JsonObject o, JsonArray toca) {
			this.x = o.get("x").getAsDouble();
			this.y = o.get("y").getAsDouble();
			this.z = o.get("z").getAsDouble();
			this.giro = o.get("giro").getAsFloat();
			String quien = o.get("quien").getAsString(), camarera = UNIFORME.get(quien);
			this.quien = camarera == null ? quien : camarera;
			this.deBedrock = camarera == null ? o.get("bedrock").getAsString() : camarera;
			this.baila = o.get("baila").getAsBoolean();
			this.honda = honda(this.y);
			this.px = this.x;
			this.pz = this.z;
			this.barra = this.baila ? null : this.barra(toca);
		}

		/** La que tiene delante, según los bloques que la abren; null si no atiende ninguna. */
		private Barra barra(JsonArray toca) {
			double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
			String cual = null;
			for (JsonElement e : toca) {
				JsonArray a = e.getAsJsonArray();
				int bx = a.get(0).getAsInt(), bz = a.get(2).getAsInt();
				if (a.get(1).getAsInt() == (int) this.y && a.get(3).getAsString().startsWith("barra") && Math.hypot(bx + 0.5 - this.x, bz + 0.5 - this.z) < 8) {
					cual = a.get(3).getAsString();
					x0 = Math.min(x0, bx);
					x1 = Math.max(x1, bx + 1);
					z0 = Math.min(z0, bz);
					z1 = Math.max(z1, bz + 1);
				}
			}
			if (cual == null) {
				return null;
			}
			boolean enZ = z1 - z0 > x1 - x0;
			double cerca = enZ ? x0 : z0, lejos = enZ ? x1 : z1, yo = enZ ? this.x : this.z;
			// La de la sala VIP tiene encima una losa de mármol.
			return new Barra(enZ, (enZ ? z0 : x0) + 0.5, (enZ ? z1 : x1) - 0.5, yo < cerca ? Math.max(yo, cerca - 0.45) : Math.min(yo, lejos + 0.45), (cerca + lejos) / 2, this.y + (cual.equals("barra_vip") ? 1.07 : 1));
		}

		private void quitar() {
			if (this.java != null) {
				this.java.discard();
				this.bedrock.discard();
				this.java = null;
			}
			this.px = this.x;
			this.pz = this.z;
			this.cliente = null;
			this.suelta = 0;
			while (!this.pedidos.isEmpty()) {
				this.pedidos.poll().nadie.run();
			}
		}
	}

	/** @param y a qué altura se apoya quien se sienta */
	private record Asiento(double x, double y, double z, float giro) {
	}

	/** @param volver dónde estaba de pie */
	private record Sentado(ServerPlayer jugador, Asiento asiento, Entity soporte, Vec3 volver) {
	}

	private static final List<Persona> GENTE = new ArrayList<>();
	private static final List<Asiento> ASIENTOS = new ArrayList<>();
	private static final Map<UUID, Sentado> SENTADOS = new HashMap<>();
	private static final List<Maquina> MAQUINAS = new ArrayList<>();
	private static final List<Vida.Pieza> HONDAS = new ArrayList<>();
	/** Lo que en Java es un dibujo animado: en Bedrock va cambiando de fotograma. */
	private static final Map<String, Vida.Pieza> ANIMADAS = new HashMap<>();
	private static final int FOTOGRAMAS = 8;
	private static final String DJ = "sunny";
	/** Quién lleva el uniforme del local, que dibuja generar_vecinos.py, en lugar de la ropa que dice ciudad.json. */
	private static final Map<String, String> UNIFORME = Map.of("noor", "camarera");
	private static boolean sinDj;
	/** Quienes ven lo que hay bajo la calle. */
	private static final Set<UUID> ABAJO = new HashSet<>();

	private SalaFiestas() {
	}

	/** Lo que ha escrito fiesta.py, o null si la ciudad es anterior. */
	public static JsonObject datos() {
		return Boceto.DATOS.getAsJsonObject("fiesta");
	}

	static boolean honda(double y) {
		return y < TECHO;
	}

	static boolean abajo(ServerPlayer j) {
		return ABAJO.contains(j.getUUID());
	}

	/** Los pone Comercios y los apunta aquí. */
	static void animada(String modelo, Vida.Pieza p) {
		if (FigurasBedrock.obra(modelo, 2) != FigurasBedrock.obra(modelo)) {
			ANIMADAS.put(modelo, p);
		}
	}

	/** Los muebles de la pista. */
	static void honda(Vida.Pieza p) {
		HONDAS.add(p);
	}

	static void preparar(ServerLevel nivel) {
		GENTE.clear();
		ASIENTOS.clear();
		MAQUINAS.clear();
		Copa.limpiar();
		JsonObject datos = datos();
		if (datos == null) {
			return;
		}
		for (JsonElement e : datos.getAsJsonArray("gente")) {
			GENTE.add(new Persona(e.getAsJsonObject(), datos.getAsJsonArray("toca")));
		}
		for (JsonElement e : datos.getAsJsonArray("asientos")) {
			JsonArray a = e.getAsJsonArray();
			ASIENTOS.add(new Asiento(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble(), a.get(3).getAsFloat()));
		}
		for (JsonElement e : datos.getAsJsonArray("maquinas")) {
			MAQUINAS.add(new Maquina(nivel, e.getAsJsonObject()));
		}
	}

	/** Cada dos tics. */
	static void tick(ServerLevel nivel, int t) {
		Copa.tick();
		if (datos() == null) {
			return;
		}
		sentados();
		for (Persona p : GENTE) {
			if (p.barra != null && p.java != null) {
				atender(nivel, p, t);
			}
		}
		if (t % COMPAS != 0) {
			return;
		}
		List<ServerPlayer> cerca = new ArrayList<>();
		for (ServerPlayer j : nivel.players()) {
			boolean dentro = j.getX() > X0 - 3 && j.getX() < X1 + 3 && j.getZ() > Z0 - 3 && j.getZ() < Z1 + 3;
			boolean ve = dentro && j.getY() < VESTIBULO && (j.getY() < TECHO || j.getX() < PUERTA);
			if (dentro || ve) {
				cerca.add(j);
			}
			if (ve ? ABAJO.add(j.getUUID()) : ABAJO.remove(j.getUUID())) {
				HONDAS.forEach(p -> mirar(nivel, p.entidad, j));
				GENTE.stream().filter(p -> p.honda && p.java != null).forEach(p -> {
					mirar(nivel, p.java, j);
					mirar(nivel, p.bedrock, j);
				});
			}
		}
		if (cerca.stream().anyMatch(j -> Adorno.esBedrock(j) && abajo(j))) {
			ANIMADAS.forEach((modelo, p) -> {
				if (p.viva()) {
					((FigurasBedrock.Ancla) p.entidad).con("cual", FigurasBedrock.obra(modelo, t / COMPAS * 2 % FOTOGRAMAS));
				}
			});
		}
		alcanzar(nivel, cerca);
		for (int i = 0; i < GENTE.size(); i++) {
			animar(nivel, GENTE.get(i), t / COMPAS + i, cerca);
		}
	}

	/** Dentro, un poco más de alcance; fuera, el de siempre, aunque se haya ido a otro mundo. */
	private static void alcanzar(ServerLevel nivel, List<ServerPlayer> cerca) {
		for (ServerPlayer j : cerca) {
			AttributeInstance a = j.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
			if (!a.hasModifier(ALCANCE.id())) {
				a.addTransientModifier(ALCANCE);
				ALCANZAN.add(j.getUUID());
			}
		}
		ALCANZAN.removeIf(id -> {
			ServerPlayer j = nivel.getServer().getPlayerList().getPlayer(id);
			if (j != null && cerca.contains(j)) {
				return false;
			}
			if (j != null) {
				j.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).removeModifier(ALCANCE.id());
			}
			return true;
		});
	}

	/** Lo envía o lo retira ahora mismo: el juego solo lo mira al cambiar de cubo de 16 bloques. */
	private static void mirar(ServerLevel nivel, Entity e, ServerPlayer j) {
		if (e != null && !e.isRemoved() && ((ChunkMapAccessor) nivel.getChunkSource().chunkMap).calvoscraft$seguidas().get(e.getId()) instanceof TrackedEntityAccessor s) {
			s.calvoscraft$mirar(j);
		}
	}

	/** Si un jugador ocupa la cabina, quien pincha siempre le deja el sitio. */
	public static void sinDj(boolean ocupada) {
		sinDj = ocupada;
		if (ocupada) {
			GENTE.stream().filter(p -> p.quien.equals(DJ)).forEach(Persona::quitar);
		}
	}

	private static void animar(ServerLevel nivel, Persona p, int compas, List<ServerPlayer> cerca) {
		List<ServerPlayer> ven = cerca.stream().filter(p.honda ? SalaFiestas::abajo : j -> Math.abs(j.getY() - p.y) < 6).toList();
		if (ven.isEmpty() || sinDj && p.quien.equals(DJ)) {
			p.quitar();
			return;
		}
		if (p.java == null || p.java.isRemoved()) {
			Predicate<ServerPlayer> ve = p.honda ? SalaFiestas::abajo : j -> true;
			p.java = new Adorno.Muneco(nivel, null, Vida.ETIQUETA, "{texture:\"" + (p.quien.equals("portero") || UNIFORME.containsValue(p.quien) ? "calvoscraft:entity/vecino_" : "minecraft:entity/player/wide/") + p.quien + "\",model:\"wide\"}", j -> !Adorno.esBedrock(j) && ve.test(j));
			p.java.setPos(p.px, p.y, p.pz);
			p.java.mirar(p.giro);
			Vida.pasajera(nivel, p.java);
			p.bedrock = new FigurasBedrock.Persona(nivel, FigurasBedrock.hayPersona(p.deBedrock) ? p.deBedrock : "chema", Vida.ETIQUETA, ve);
			p.bedrock.setPos(p.px, p.y, p.pz);
			p.bedrock.mirar(p.giro, p.giro, 0);
			p.bedrock.con("gesto", p.baila ? 2 : 0);
			Vida.pasajera(nivel, p.bedrock);
			if (!p.baila) {
				p.java.addTag(ATIENDE);
				p.bedrock.addTag(ATIENDE);
			}
		}
		if (p.baila) {
			// Se balancea, se agacha a contratiempo y, cada cuatro compases, da media vuelta.
			p.java.mirar(p.giro + (compas % 2 == 0 ? 25 : -25) + (compas / 8 % 2 == 0 ? 0 : 180));
			p.java.setPose(compas % 4 == 3 ? Pose.CROUCHING : Pose.STANDING);
			p.java.swing(compas % 2 == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, SwingAnimation.DEFAULT, true);
			return;
		}
		if (p.barra != null) {
			p.cliente = ven.stream().filter(p.barra::junto).min(Comparator.comparingDouble(j -> j.distanceToSqr(p.px, p.y, p.pz) - (j == p.cliente ? 4 : 0))).orElse(null);
			return;
		}
		// La cabeza, hacia quien tenga delante.
		float mira = ven.stream().filter(j -> j.distanceToSqr(p.x, p.y, p.z) < SALUDA * SALUDA).min(Comparator.comparingDouble(j -> j.distanceToSqr(p.x, p.y, p.z)))
			.map(j -> (float) Math.toDegrees(Math.atan2(p.x - j.getX(), j.getZ() - p.z))).map(a -> p.giro + Mth.clamp(Mth.wrapDegrees(a - p.giro), -70, 70)).orElse(p.giro);
		p.java.setYHeadRot(mira);
		p.bedrock.mirar(p.giro, mira, 0);
	}

	// --- Las barras ------------------------------------------------------------------------------------------------

	/**
	 * Quien atiende la barra que tiene al lado se la prepara y se la deja delante.
	 * @param copa una de las figuras «vaso_…» @param alBeber cuando se la bebe @param nadie si al final no se la sirven, porque se ha ido @return false si no hay quien la sirva
	 */
	public static boolean servir(ServerPlayer j, String copa, Runnable alBeber, Runnable nadie) {
		Persona p = GENTE.stream().filter(q -> q.barra != null && q.java != null && q.barra.junto(j)).findFirst().orElse(null);
		return p != null && p.pedidos.add(new Pedido(j, copa, alBeber, nadie));
	}

	/** Cada dos tics: va hasta su cliente por detrás de la barra, le mira y, si le ha pedido algo, se lo sirve. */
	private static void atender(ServerLevel nivel, Persona p, int t) {
		Barra b = p.barra;
		p.reaccion.tick(nivel, p.java, p.java, p.bedrock, t);
		if (p.suelta > 0 && t >= p.suelta) {
			p.suelta = 0;
			p.java.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			p.bedrock.coger(ItemStack.EMPTY);
		}
		while (!p.pedidos.isEmpty() && !b.junto(p.pedidos.peek().jugador)) {
			p.pedidos.poll().nadie.run();
		}
		Pedido pide = p.pedidos.peek();
		ServerPlayer a = pide != null ? pide.jugador : p.cliente != null && b.junto(p.cliente) ? p.cliente : null;
		double largo = b.largo(p.px, p.pz), ancho = b.ancho(p.px, p.pz);
		double va = a == null ? b.largo(p.x, p.z) : Mth.clamp(b.largo(a.getX(), a.getZ()), b.desde, b.hasta), falta = va - largo;
		boolean anda = t >= p.ocupada && Math.abs(falta) > (p.ocupada < 0 ? 0.1 : 0.35);
		if (t >= p.ocupada) {
			// Se aparta un paso para andar y, al llegar, se arrima: así acaba mirando a la barra.
			double casa = a == null ? b.ancho(p.x, p.z) : b.detras, lado = Math.signum(b.medio - b.detras);
			p.ocupada = anda ? -1 : 0;
			largo += anda ? Mth.clamp(falta, -PASO, PASO) : 0;
			ancho += Mth.clamp((Math.abs(falta) > 0.7 ? casa - lado * SE_APARTA : casa) - ancho, -PASO / 2, PASO / 2);
			Vec3 q = b.punto(largo, ancho, p.y);
			p.px = q.x;
			p.pz = q.z;
			p.java.setPos(q);
			p.bedrock.setPos(q);
		}
		float mira = a == null ? p.giro : p.giro + Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(p.px - a.getX(), a.getZ() - p.pz)) - p.giro), -70, 70);
		p.java.setYHeadRot(mira);
		p.bedrock.mirar(p.giro, mira, 0);
		if (pide == null || anda || t < p.ocupada) {
			return;
		}
		p.pedidos.poll();
		p.ocupada = t + p.reaccion.empezar(nivel, "sirve", p.java, p.java, p.bedrock, t);
		p.suelta = t + Copa.LLEGA;
		p.java.setItemSlot(EquipmentSlot.MAINHAND, coctelera());
		p.bedrock.coger(coctelera());
		// Delante de su mano derecha.
		double lado = Math.toRadians(p.giro), x = p.px - 0.25 * Math.cos(lado), z = p.pz - 0.25 * Math.sin(lado);
		Copa.servir(nivel, pide.copa, b.punto(b.largo(x, z), b.medio, b.alto), p.giro, pide.alBeber);
	}

	/** En Java se ve la coctelera; en Bedrock, el frasco del que sale. */
	private static ItemStack coctelera() {
		ItemStack i = new ItemStack(Items.POTION);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "fiesta/coctelera"));
		return i;
	}

	// --- Los asientos ----------------------------------------------------------------------------------------------

	/** En el sitio libre más cercano a lo que ha tocado. @return si se ha sentado */
	public static boolean sentar(ServerPlayer j, BlockPos tocado) {
		if (SENTADOS.containsKey(j.getUUID())) {
			return true;
		}
		Vec3 c = Vec3.atCenterOf(tocado);
		Asiento a = ASIENTOS.stream().filter(s -> SENTADOS.values().stream().noneMatch(q -> q.asiento == s)).filter(s -> c.distanceToSqr(s.x, s.y, s.z) < 2.6)
			.min(Comparator.comparingDouble(s -> c.distanceToSqr(s.x, s.y, s.z))).orElse(null);
		if (a == null) {
			return false;
		}
		ServerLevel nivel = (ServerLevel) j.level();
		Vec3 volver = j.position();
		if (j.isPassenger()) {
			j.stopRiding();
		}
		Entity soporte = Vida.deNbt(nivel, "{id:\"minecraft:armor_stand\",Invisible:1b,NoGravity:1b,Invulnerable:1b,Silent:1b,Marker:1b,Small:1b}");
		soporte.setPos(a.x, a.y, a.z);
		soporte.setYRot(a.giro);
		Vida.pasajera(nivel, soporte);
		j.teleportTo(nivel, a.x, a.y, a.z, Set.of(), a.giro, 0, true);
		if (!j.startRiding(soporte, true, false)) {
			soporte.discard();
			j.teleportTo(nivel, volver.x, volver.y, volver.z, Set.of(), j.getYRot(), 0, true);
			return false;
		}
		SENTADOS.put(j.getUUID(), new Sentado(j, a, soporte, volver));
		return true;
	}

	public static boolean sentado(ServerPlayer j) {
		return SENTADOS.containsKey(j.getUUID());
	}

	private static void sentados() {
		for (Sentado s : List.copyOf(SENTADOS.values())) {
			if (s.jugador.isRemoved() || !s.jugador.isAlive() || s.jugador.getVehicle() != s.soporte || s.soporte.isRemoved()) {
				levantar(s.jugador);
			}
		}
	}

	/** Lo deja de pie donde estaba; si se ha ido a otro sitio, allí se queda. */
	public static void levantar(ServerPlayer j) {
		Sentado s = SENTADOS.remove(j.getUUID());
		if (s == null) {
			return;
		}
		if (j.getVehicle() == s.soporte) {
			j.stopRiding();
		}
		s.soporte.discard();
		if (j.hasDisconnected()) {
			j.setPos(s.volver);
		} else if (!j.isRemoved() && j.isAlive() && j.level() == s.soporte.level() && j.distanceToSqr(s.asiento.x, s.asiento.y, s.asiento.z) < 9) {
			j.teleportTo((ServerLevel) j.level(), s.volver.x, s.volver.y, s.volver.z, Set.of(), j.getYRot(), j.getXRot(), true);
			j.resetFallDistance();
		}
	}

	public static void levantarTodos() {
		List.copyOf(SENTADOS.values()).forEach(s -> levantar(s.jugador));
	}

	// --- Las máquinas de baile -------------------------------------------------------------------------------------

	public static List<Maquina> maquinas() {
		return MAQUINAS;
	}

	/** Una máquina de baile: la pantalla, que solo está durante una partida, y las flechas que suben por ella. */
	public static final class Maquina {
		/** Las calles, en el orden de {@link #CALLES}: a cuánto del centro de la pantalla está cada una. */
		private static final double[] LADO = {-0.44, -0.15, 0.14, 0.43};
		private static final String[] CALLES = {"izq", "abajo", "arriba", "der"};
		/** Alturas sobre el suelo: donde salen las flechas y donde hay que acertar. */
		private static final double SALE = 1.27, DIANA = 1.96;
		/** Lo que tarda una flecha en llegar, y lo que sigue subiendo si no se acierta. */
		public static final int SUBE = 30, SOBRA = 5;
		/** El ancho de una pieza a escala 1 son 3 bloques. */
		private static final float PANTALLA = 0.4698F, FLECHA = 0.0872F;
		private static final double PUBLICO = 12;

		public final double x, y, z;
		/** Hacia dónde mira quien juega. */
		public final float giro;
		private final ServerLevel nivel;
		private final double px, pz;
		private final float pgiro;
		private final List<Entity> pantalla = new ArrayList<>();

		private Maquina(ServerLevel nivel, JsonObject o) {
			this.nivel = nivel;
			this.x = o.get("x").getAsDouble();
			this.y = o.get("y").getAsDouble();
			this.z = o.get("z").getAsDouble();
			this.giro = o.get("giro").getAsFloat();
			JsonArray p = o.getAsJsonArray("pantalla");
			this.px = p.get(0).getAsDouble();
			this.pz = p.get(2).getAsDouble();
			this.pgiro = p.get(3).getAsFloat();
		}

		private Vec3 punto(double lado, double alto, double delante) {
			double a = Math.toRadians(this.pgiro);
			return new Vec3(this.px + lado * Math.cos(a) - delante * Math.sin(a), this.y + alto, this.pz + lado * Math.sin(a) + delante * Math.cos(a));
		}

		public Vec3 diana(int calle) {
			return this.punto(LADO[calle], DIANA, 0.05);
		}

		private boolean cerca(ServerPlayer j) {
			return j.distanceToSqr(this.x, this.y, this.z) < PUBLICO * PUBLICO;
		}

		private Adorno.Figura figura(String modelo, float escala, float medio) {
			Adorno.Figura f = new Adorno.Figura(this.nivel, "fiesta/" + modelo, j -> Adorno.conGraficos(j) && this.cerca(j));
			f.setTransformation(Adorno.forma(0, medio, 0, new Quaternionf().rotateY((float) Math.toRadians(180 - this.pgiro)), escala));
			f.setBrightnessOverride(PLENA);
			f.setViewRange(0.25F);
			f.setWidth(3 * escala);
			f.setHeight(2 * medio);
			return f;
		}

		private FigurasBedrock.Ancla ancla(String modelo) {
			return new FigurasBedrock.Ancla(this.nivel, "obra", this::cerca).con("cual", FigurasBedrock.obra("fiesta/" + modelo)).con("giro", Mth.wrapDegrees(this.pgiro + 180));
		}

		public void encender() {
			this.apagar();
			Vec3 p = this.punto(0, 1.13, 0);
			Entity java = this.figura("pantalla", PANTALLA, 0.51F), bedrock = this.ancla("pantalla");
			java.setPos(p.x, p.y, p.z);
			bedrock.setPos(p.x, p.y + 0.51, p.z);
			for (Entity e : List.of(java, bedrock)) {
				Vida.pasajera(this.nivel, e);
				this.pantalla.add(e);
			}
		}

		public void apagar() {
			this.pantalla.forEach(Entity::discard);
			this.pantalla.clear();
		}

		public Flecha soltar(int calle) {
			return new Flecha(this, calle);
		}
	}

	/** Una flecha que sube. En Java el movimiento lo dibuja el cliente: recibe solo hasta dónde y en cuánto tiempo. */
	public static final class Flecha {
		private final Adorno.Figura java;
		private final FigurasBedrock.Ancla bedrock;
		private final Vec3 desde, hasta;
		private int van;

		private Flecha(Maquina m, int calle) {
			this.desde = m.punto(Maquina.LADO[calle], Maquina.SALE, 0.015);
			this.hasta = this.desde.add(0, (Maquina.DIANA - Maquina.SALE) * (Maquina.SUBE + Maquina.SOBRA) / Maquina.SUBE, 0);
			String modelo = "flecha_" + Maquina.CALLES[calle];
			this.java = m.figura(modelo, Maquina.FLECHA, 0.13F);
			this.java.setPosRotInterpolationDuration(Maquina.SUBE + Maquina.SOBRA);
			this.java.setPos(this.desde.x, this.desde.y - 0.13, this.desde.z);
			this.bedrock = m.ancla(modelo);
			this.bedrock.setPos(this.desde);
			Vida.pasajera(m.nivel, this.java);
			Vida.pasajera(m.nivel, this.bedrock);
		}

		public void tick() {
			this.van++;
			if (this.van == 1) {
				this.java.setPos(this.hasta.x, this.hasta.y - 0.13, this.hasta.z);
			}
			if (this.van % 2 == 0) {
				double f = Math.min(1, this.van / (double) (Maquina.SUBE + Maquina.SOBRA));
				this.bedrock.mover(this.desde.x, Mth.lerp(f, this.desde.y, this.hasta.y), this.desde.z);
			}
		}

		public void quitar() {
			this.java.discard();
			this.bedrock.discard();
		}
	}

	// --- La sala VIP -----------------------------------------------------------------------------------------------

	/** Si está en las plantas de la sala VIP, azotea incluida. */
	public static boolean enVip(ServerPlayer j) {
		JsonArray c = datos().getAsJsonObject("vip").getAsJsonArray("caja");
		return j.level().dimension() == Level.OVERWORLD && j.getX() >= c.get(0).getAsDouble() && j.getY() >= c.get(1).getAsDouble() && j.getZ() >= c.get(2).getAsDouble()
			&& j.getX() < c.get(3).getAsDouble() && j.getY() < c.get(4).getAsDouble() && j.getZ() < c.get(5).getAsDouble();
	}

	/** Dónde se apoya lo que se sirve en esa mesa. */
	public static Vec3 reservado(int mesa) {
		JsonArray a = datos().getAsJsonArray("reservados").get(mesa).getAsJsonArray();
		return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
	}

	/** Lo deja junto al portero. */
	public static void sacar(ServerPlayer j) {
		JsonArray f = datos().getAsJsonObject("vip").getAsJsonArray("fuera");
		levantar(j);
		if (j.isPassenger()) {
			j.stopRiding();
		}
		j.teleportTo((ServerLevel) j.level(), f.get(0).getAsDouble(), f.get(1).getAsDouble(), f.get(2).getAsDouble(), Set.of(), f.size() > 3 ? f.get(3).getAsFloat() : 135, 0, true);
		j.resetFallDistance();
	}

	/** Si está dentro del edificio, en cualquier planta. */
	public static boolean dentro(ServerPlayer j) {
		if (j.level().dimension() != Level.OVERWORLD || j.getX() <= X0 || j.getZ() <= Z0 - 2) {
			return false;
		}
		double y = j.getY();
		// Bajo la calle, el sótano; en la calle, hasta la puerta; más arriba, también los balcones, que sobresalen.
		return y < TECHO ? j.getX() < X1 && j.getZ() < Z1 : y < 112 && j.getX() < (y < VESTIBULO ? PUERTA : BALCON) && j.getZ() < FACHADA;
	}
}
