package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.mixin.ChunkMapAccessor;
import gg.calvos.craft.mixin.TrackedEntityAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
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

	private static final class Persona {
		private final double x, y, z;
		private final float giro;
		private final String quien, deBedrock;
		private final boolean baila, honda;
		private Adorno.Muneco java;
		private FigurasBedrock.Persona bedrock;

		private Persona(JsonObject o) {
			this.x = o.get("x").getAsDouble();
			this.y = o.get("y").getAsDouble();
			this.z = o.get("z").getAsDouble();
			this.giro = o.get("giro").getAsFloat();
			this.quien = o.get("quien").getAsString();
			this.deBedrock = o.get("bedrock").getAsString();
			this.baila = o.get("baila").getAsBoolean();
			this.honda = honda(this.y);
		}

		private void quitar() {
			if (this.java != null) {
				this.java.discard();
				this.bedrock.discard();
				this.java = null;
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
		JsonObject datos = datos();
		if (datos == null) {
			return;
		}
		for (JsonElement e : datos.getAsJsonArray("gente")) {
			GENTE.add(new Persona(e.getAsJsonObject()));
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
		if (datos() == null) {
			return;
		}
		sentados();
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
		for (int i = 0; i < GENTE.size(); i++) {
			animar(nivel, GENTE.get(i), t / COMPAS + i, cerca);
		}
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
			p.java = new Adorno.Muneco(nivel, null, Vida.ETIQUETA, "{texture:\"" + (p.quien.equals("portero") ? "calvoscraft:entity/vecino_" : "minecraft:entity/player/wide/") + p.quien + "\",model:\"wide\"}", j -> !Adorno.esBedrock(j) && ve.test(j));
			p.java.setPos(p.x, p.y, p.z);
			p.java.mirar(p.giro);
			Vida.pasajera(nivel, p.java);
			p.bedrock = new FigurasBedrock.Persona(nivel, FigurasBedrock.hayPersona(p.deBedrock) ? p.deBedrock : "chema", Vida.ETIQUETA, ve);
			p.bedrock.setPos(p.x, p.y, p.z);
			p.bedrock.mirar(p.giro, p.giro, 0);
			p.bedrock.con("gesto", p.baila ? 2 : 0);
			Vida.pasajera(nivel, p.bedrock);
		}
		if (p.baila) {
			// Se balancea, se agacha a contratiempo y, cada cuatro compases, da media vuelta.
			p.java.mirar(p.giro + (compas % 2 == 0 ? 25 : -25) + (compas / 8 % 2 == 0 ? 0 : 180));
			p.java.setPose(compas % 4 == 3 ? Pose.CROUCHING : Pose.STANDING);
			p.java.swing(compas % 2 == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, SwingAnimation.DEFAULT, true);
			return;
		}
		// La cabeza, hacia quien tenga delante; el cuerpo no se mueve de detrás de su barra.
		float mira = ven.stream().filter(j -> j.distanceToSqr(p.x, p.y, p.z) < SALUDA * SALUDA).min(Comparator.comparingDouble(j -> j.distanceToSqr(p.x, p.y, p.z)))
			.map(j -> (float) Math.toDegrees(Math.atan2(p.x - j.getX(), j.getZ() - p.z))).map(a -> p.giro + Mth.clamp(Mth.wrapDegrees(a - p.giro), -70, 70)).orElse(p.giro);
		p.java.setYHeadRot(mira);
		p.bedrock.mirar(p.giro, mira, 0);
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
