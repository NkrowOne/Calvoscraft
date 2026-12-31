package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Combate;
import gg.calvos.craft.juego.Sesion;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La noria: la rueda, las ocho cabinas, lo que las sostiene y el paseo. Los modelos salen de herramientas/generar_noria.py, para Java y para Bedrock.
 * Son pocas entidades y no se guardan con el mundo, así que vale para mundos ya creados.
 *
 * El cliente mueve las piezas solo y el servidor le dice una vez por ciclo hasta dónde. Hay dos formas de pedírselo y solo una es de fiar:
 * animar la transformación parte de donde el cliente dibujó la pieza por última vez, y si aún no la ha dibujado (el jugador llegó
 * de espaldas) el giro se le acumula y al verla las piezas cruzan por el medio. En cambio, la posición y la inclinación de la entidad
 * las lleva al día aunque no la dibuje. Por eso lo que cambia de la rueda es su inclinación,
 * y las cabinas, que van siempre derechas, cambian de posición. Quien sube va sentado en la propia cabina y no se despega de ella.
 *
 * En Bedrock es una sola entidad, que gira con su propia animación: ver {@link NoriaBedrock}.
 */
public final class Noria {
	public static final String ETIQUETA = "calvoscraft_noria";
	private static final int CICLO = Vida.CICLO;
	/** Un tick más que el ciclo: si el aviso siguiente llega tarde, la rueda no se para a esperarlo. */
	static final int TRAMO = CICLO + 1;
	/** Los giros viajan en 256 partes de vuelta: avanzar 8 por ciclo es exacto y da una vuelta cada 64 segundos. */
	static final int PASO = 8;
	private static final int VUELTA = 256 / PASO;
	private static final int CABINAS = 8;
	/** Estas cuatro medidas son las de herramientas/generar_noria.py. Altura de la cabina respecto a su eje: deja los ojos de quien va dentro en mitad del cristal. */
	private static final double COLGAR = 2.37;
	/** Altura del andén respecto al eje de la rueda. */
	private static final double ANDEN = -19.5;
	/** Cuánto se amplían los modelos grandes y los de las cabinas. */
	private static final float ESCALA = 12;
	private static final float ESCALA_CABINA = 2;
	/** El modelo de lo que no gira está centrado por debajo del eje. */
	private static final double SOPORTE = -8;
	private static final double CERCA = 20;
	/** Más que la distancia a la que el cliente deja de recibir entidades: fuera de aquí nadie la ve. */
	private static final double PUBLICO = 200;
	/** De noche la estructura queda en penumbra para que destaquen las luces, que brillan siempre por sí mismas. */
	private static final Brightness PENUMBRA = new Brightness(7, 15);
	private static final Brightness DIA = new Brightness(11, 15);
	private static final Quaternionf MEDIA_VUELTA = new Quaternionf().rotateY((float) Math.PI);

	/** Una pieza que cambia de luces al anochecer. */
	private record Pieza(Adorno.Figura figura, String modelo) {
		void encender(boolean noche) {
			this.figura.modelo("noria/" + this.modelo + (noche ? "_noche" : "_dia"));
			this.figura.setBrightnessOverride(noche ? PENUMBRA : DIA);
		}
	}

	private static final class Rueda {
		final double x;
		final double y;
		final double z;
		final double r;
		final double suelo;
		final List<Pieza> piezas = new ArrayList<>();
		final List<Entity> cabinas = new ArrayList<>();
		final List<Entity> todo = new ArrayList<>();
		Display giro;
		Display flecha;
		boolean noche;

		Rueda(double x, double y, double z, double r) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.r = r;
			this.suelo = y + ANDEN;
		}

		boolean entera() {
			return !this.todo.isEmpty() && this.todo.stream().noneMatch(Entity::isRemoved);
		}
	}

	/** @param propio si el asiento es solo para este viaje y no la cabina */
	private record Viaje(ServerPlayer jugador, Rueda rueda, int cabina, Entity asiento, boolean propio) {
	}

	private static final List<Rueda> RUEDAS = new ArrayList<>();
	private static final Map<UUID, Viaje> VIAJES = new LinkedHashMap<>();

	private Noria() {
	}

	static boolean montado(UUID id) {
		return VIAJES.containsKey(id);
	}

	static void preparar(JsonArray norias) {
		RUEDAS.clear();
		for (JsonElement e : norias) {
			JsonObject o = e.getAsJsonObject();
			RUEDAS.add(new Rueda(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(), o.get("r").getAsDouble()));
		}
	}

	// --- Montaje ------------------------------------------------------------------------------------

	private static <T extends Entity> T poner(ServerLevel nivel, Rueda rueda, T e, double x, double y, double z) {
		e.setPos(x, y, z);
		Vida.pasajera(nivel, e);
		rueda.todo.add(e);
		return e;
	}

	private static Adorno.Figura pieza(ServerLevel nivel, Rueda rueda, String modelo, Quaternionf giro, float escala, double x, double y, double z) {
		return pieza(nivel, rueda, modelo, giro, escala, x, y, z, 0, 0);
	}

	/** El rumbo y la inclinación se ponen antes de añadirla al mundo: si cambian después, quien esté cerca la ve girar hasta su sitio. */
	private static Adorno.Figura pieza(ServerLevel nivel, Rueda rueda, String modelo, Quaternionf giro, float escala, double x, double y, double z, float rumbo, float inclinacion) {
		Adorno.Figura f = new Adorno.Figura(nivel, "noria/" + modelo + "_dia", j -> !Adorno.esBedrock(j));
		f.setTransformation(Adorno.forma(0, 0, 0, giro, escala));
		f.setPosRotInterpolationDuration(TRAMO);
		f.setViewRange(4);
		Pieza p = new Pieza(f, modelo);
		p.encender(rueda.noche);
		f.setYRot(rumbo);
		f.setXRot(inclinacion);
		rueda.piezas.add(p);
		return poner(nivel, rueda, f, x, y, z);
	}

	private static void montar(ServerLevel nivel, Rueda rueda) {
		int k = ciclo(nivel);
		rueda.noche = nivel.isDarkOutside();
		pieza(nivel, rueda, "soporte", MEDIA_VUELTA, ESCALA, rueda.x, rueda.y + SOPORTE, rueda.z);
		// La entidad mira de lado para que inclinarla sea girar sobre el eje de la noria; la forma lo compensa.
		rueda.giro = pieza(nivel, rueda, "rueda", new Quaternionf().rotateY((float) (-Math.PI / 2)), ESCALA, rueda.x, rueda.y, rueda.z, 90, grados(partes(k + 1)));
		for (int i = 0; i < CABINAS; i++) {
			double[] p = cabina(rueda, i, k + 1);
			rueda.cabinas.add(pieza(nivel, rueda, "cabina_" + (i + 1), MEDIA_VUELTA, ESCALA_CABINA, p[0], p[1], p[2]));
		}
		// Solo la primera: su identificador es único.
		if (rueda == RUEDAS.getFirst()) {
			NoriaBedrock.avisar(nivel, fase(k), nivel.getServer().getTickCount() % CICLO);
			poner(nivel, rueda, new NoriaBedrock.Ancla(nivel), rueda.x, rueda.y, rueda.z);
		}
		anden(nivel, rueda);
	}

	private static void anden(ServerLevel nivel, Rueda rueda) {
		double x = rueda.x, y = rueda.suelo, z = rueda.z;
		Globo aviso = Globo.aviso(nivel, "&fHaz &e&lclic derecho &faquí para subir", 1.1F);
		if (aviso.dibujado() != null) {
			poner(nivel, rueda, aviso.dibujado(), x, y + 2.3, z);
		}
		for (Adorno.Letrero ayuda : aviso.piezas()) {
			ayuda.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
			ayuda.setViewRange(0.35F);
			poner(nivel, rueda, ayuda, x, y + 2.3, z);
		}
		rueda.flecha = new Adorno.Letrero(nivel, Texto.de("&e▼"), 1000, 0, j -> true);
		rueda.flecha.setTransformation(new Transformation(null, null, new Vector3f(3), null));
		rueda.flecha.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		((Display.TextDisplay) rueda.flecha).setFlags(Display.TextDisplay.FLAG_SEE_THROUGH);
		rueda.flecha.setViewRange(0.35F);
		rueda.flecha.setPosRotInterpolationDuration(CICLO / 2);
		poner(nivel, rueda, rueda.flecha, x, y + 1.4, z);
		for (float[] zona : new float[][] {{0, 5.2F, 4.2F}, {-4.2F, 3.2F, 3.2F}, {4.2F, 3.2F, 3.2F}}) {
			poner(nivel, rueda, new Adorno.Zona(nivel, zona[1], zona[2], ETIQUETA, j -> true), x, y, z + zona[0]);
		}
	}

	// --- Movimiento ---------------------------------------------------------------------------------

	private static int ciclo(ServerLevel nivel) {
		return nivel.getServer().getTickCount() / CICLO;
	}

	/** Por dónde va la rueda al empezar un ciclo, de 0 a 255. */
	private static int fase(int ciclo) {
		return Math.floorMod(ciclo * PASO, 256);
	}

	/**
	 * Inclinación al acabar un ciclo, en 256 partes de vuelta. Una entidad solo se inclina de -90 a 90 grados, así que al llegar arriba
	 * se vuelve abajo de golpe: no se nota porque la rueda es igual tras media vuelta.
	 */
	private static int partes(int ciclo) {
		return Math.floorMod(ciclo * PASO + 63, 128) - 63;
	}

	private static float grados(int partes) {
		return partes * 360 / 256F;
	}

	private static double[] cabina(Rueda rueda, int cabina, int ciclo) {
		double a = (ciclo % VUELTA) * Math.TAU / VUELTA + cabina * Math.TAU / CABINAS;
		return new double[] {justo(rueda.x + rueda.r * Math.cos(a)), justo(rueda.y + rueda.r * Math.sin(a) - COLGAR), justo(rueda.z)};
	}

	/** Los pasos cortos viajan redondeados y de vez en cuando va la posición entera: si no coinciden, el cliente reinicia el tramo y la cabina se retrasa. */
	private static double justo(double v) {
		return Math.round(v * 4096) / 4096.0;
	}

	/** Dónde está de verdad la cabina en este instante, como la ve el cliente. */
	private static double[] ahora(Rueda rueda, int cabina, int t) {
		double f = t % CICLO / (double) CICLO;
		double[] a = cabina(rueda, cabina, t / CICLO), b = cabina(rueda, cabina, t / CICLO + 1);
		return new double[] {a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2]};
	}

	/** Coloca la pieza al otro lado sin animarla. El orden de los paquetes basta: el cliente los aplica según llegan. */
	private static void saltar(ServerLevel nivel, Display d, int partes) {
		avisar(nivel, d, 0);
		nivel.getChunkSource().sendToTrackingPlayers(d, new ClientboundMoveEntityPacket.Rot(d.getId(), (byte) 64, (byte) partes, false));
		avisar(nivel, d, TRAMO);
	}

	private static void avisar(ServerLevel nivel, Display d, int duracion) {
		d.setPosRotInterpolationDuration(duracion);
		List<SynchedEntityData.DataValue<?>> cambios = d.getEntityData().packDirty();
		if (cambios != null) {
			nivel.getChunkSource().sendToTrackingPlayers(d, new ClientboundSetEntityDataPacket(d.getId(), cambios));
		}
	}

	private static void mover(ServerLevel nivel, Rueda rueda, int t) {
		if (t % CICLO == 0) {
			int k = t / CICLO;
			int hasta = partes(k + 1);
			if (hasta - PASO == -64) {
				saltar(nivel, rueda.giro, -64);
			}
			rueda.giro.setXRot(grados(hasta));
			for (int i = 0; i < CABINAS; i++) {
				double[] p = cabina(rueda, i, k + 1);
				rueda.cabinas.get(i).setPos(p[0], p[1], p[2]);
			}
			// Sin esto, a quien la ve desde lejos (más allá de donde el servidor simula) no le llega el giro, y al acercarse la ve cruzar hasta su sitio.
			rueda.piezas.forEach(p -> p.figura.needsSync = true);
			NoriaBedrock.avisar(nivel, fase(k), 0);
			// De noche, los colores corren por el aro: eso lo anima cada cliente.
			if (rueda.noche != nivel.isDarkOutside()) {
				rueda.noche = !rueda.noche;
				rueda.piezas.forEach(p -> p.encender(rueda.noche));
			}
		}
		if (t % (CICLO / 2) == 0) {
			float sube = t % CICLO == 0 ? 0.35F : 0;
			rueda.flecha.setPos(rueda.x, rueda.suelo + 1.4 + sube, rueda.z);
		}
	}

	private static boolean hayPublico(ServerLevel nivel, Rueda rueda) {
		return nivel.players().stream().anyMatch(j -> j.distanceToSqr(rueda.x, j.getY(), rueda.z) < PUBLICO * PUBLICO);
	}

	// --- Paseo --------------------------------------------------------------------------------------

	private static Rueda ruedaPara(ServerPlayer j) {
		if (RUEDAS.isEmpty()) {
			return null;
		}
		if (j.level().dimension() != Level.OVERWORLD || RUEDAS.size() == 1) {
			return RUEDAS.getFirst();
		}
		Rueda mejor = RUEDAS.getFirst();
		double menor = Double.POSITIVE_INFINITY;
		for (Rueda r : RUEDAS) {
			double dx = j.getX() - r.x;
			double dz = j.getZ() - r.z;
			double d = dx * dx + dz * dz;
			if (d < menor) {
				menor = d;
				mejor = r;
			}
		}
		return mejor;
	}

	private static boolean ocupada(Rueda rueda, int cabina) {
		for (Viaje v : VIAJES.values()) {
			if (v.rueda == rueda && v.cabina == cabina) {
				return true;
			}
		}
		return false;
	}

	public static void subir(ServerPlayer j) {
		if (!Sesion.iniciada(j)) {
			return;
		}
		if (VIAJES.containsKey(j.getUUID())) {
			j.sendSystemMessage(Texto.de("&b&lLa Noria &7· &f" + (Adorno.esBedrock(j) ? "&eAgáchate" : "Pulsa &eShift") + " &fpara bajar"), true);
			return;
		}
		if (Combate.enCombate(j)) {
			j.sendSystemMessage(Texto.de("&cNo puedes subir a la noria en combate"), true);
			return;
		}
		Rueda rueda = ruedaPara(j);
		if (rueda == null) {
			return;
		}
		ServerLevel overworld = CalvosCraft.servidor().overworld();
		int t = overworld.getServer().getTickCount();
		int cabina = -1;
		double menorY = Double.POSITIVE_INFINITY;
		double[] destino = null;
		for (int i = 0; i < CABINAS; i++) {
			if (ocupada(rueda, i)) {
				continue;
			}
			double[] p = ahora(rueda, i, t);
			if (p[1] < menorY) {
				menorY = p[1];
				cabina = i;
				destino = p;
			}
		}
		if (cabina < 0) {
			j.sendSystemMessage(Texto.de("&eTodas las cabinas están ocupadas. Espera un momento"), true);
			return;
		}
		if (j.isPassenger()) {
			j.stopRiding();
		}
		j.teleportTo(overworld, destino[0], destino[1], destino[2], Set.of(), -115F, -4F, true);
		j.resetFallDistance();
		// En Bedrock las cabinas son parte de una sola pieza y no se puede ir sentado en ellas: llevan un asiento invisible aparte.
		boolean propio = Adorno.esBedrock(j) || !rueda.entera();
		Entity asiento = propio ? Vida.deNbt(overworld, "{id:\"minecraft:armor_stand\",Invisible:1b,NoGravity:1b,Invulnerable:1b,Silent:1b,Marker:1b,Small:1b}") : rueda.cabinas.get(cabina);
		if (propio) {
			asiento.setPos(destino[0], destino[1], destino[2]);
			Vida.pasajera(overworld, asiento);
		}
		if (!j.startRiding(asiento, true, false)) {
			if (propio) {
				asiento.discard();
			}
			return;
		}
		VIAJES.put(j.getUUID(), new Viaje(j, rueda, cabina, asiento, propio));
		j.sendSystemMessage(Texto.de("&b&lLa Noria &7· &f" + (Adorno.esBedrock(j) ? "&eAgáchate" : "Pulsa &eShift") + " &fpara bajar"), true);
		overworld.playSound(null, destino[0], destino[1], destino[2], SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8F, 1.2F);
	}

	public static void ir(ServerPlayer j) {
		if (!Sesion.iniciada(j)) {
			return;
		}
		if (VIAJES.containsKey(j.getUUID())) {
			bajar(j);
			return;
		}
		Rueda rueda = ruedaPara(j);
		if (rueda == null) {
			return;
		}
		double dx = j.getX() - rueda.x;
		double dz = j.getZ() - rueda.z;
		if (j.level().dimension() == Level.OVERWORLD && dx * dx + dz * dz < CERCA * CERCA) {
			subir(j);
			return;
		}
		if (Combate.enCombate(j)) {
			j.sendSystemMessage(Texto.de("&cNo puedes ir a la noria en combate"), true);
			return;
		}
		ServerLevel overworld = CalvosCraft.servidor().overworld();
		j.teleportTo(overworld, rueda.x, rueda.suelo, rueda.z - 4.8, Set.of(), 0F, -22F, true);
		j.resetFallDistance();
		j.sendSystemMessage(Texto.de("&b&lLa Noria &7· &f" + (Adorno.esBedrock(j) ? "Toca una cabina o escribe" : "Clic derecho o") + " &e/noria &fpara subir"), true);
	}

	public static void bajar(ServerPlayer j) {
		Viaje v = VIAJES.remove(j.getUUID());
		if (v == null) {
			j.sendSystemMessage(Texto.de("&7No estás en la noria"), true);
			return;
		}
		aterrizar(v);
	}

	public static void salir(ServerPlayer j) {
		Viaje v = VIAJES.remove(j.getUUID());
		if (v != null) {
			aterrizar(v);
		}
	}

	public static void desmontarTodos(ServerLevel nivel) {
		for (Viaje v : List.copyOf(VIAJES.values())) {
			VIAJES.remove(v.jugador.getUUID());
			aterrizar(v);
		}
	}

	private static void aterrizar(Viaje v) {
		ServerPlayer j = v.jugador;
		if (j.getVehicle() == v.asiento) {
			j.stopRiding();
		}
		if (v.propio && !v.asiento.isRemoved()) {
			v.asiento.discard();
		}
		j.resetFallDistance();
		if (!j.hasDisconnected() && !j.isRemoved() && j.isAlive()) {
			ServerLevel overworld = CalvosCraft.servidor().overworld();
			j.teleportTo(overworld, v.rueda.x, v.rueda.suelo, v.rueda.z - 4.2, Set.of(), 0F, -10F, true);
			j.resetFallDistance();
			j.sendSystemMessage(Texto.de("&b&lLa Noria &7· &fHas vuelto al andén"), true);
		} else if (j.hasDisconnected()) {
			j.setPos(v.rueda.x, v.rueda.suelo, v.rueda.z - 4.2);
			j.resetFallDistance();
		}
	}

	public static void tick(ServerLevel nivel) {
		int t = nivel.getServer().getTickCount();
		for (Rueda rueda : RUEDAS) {
			// Gira aunque no haya nadie: si se parase, quien llegase la vería en la postura antigua y girando hasta la actual.
			if (rueda.entera()) {
				mover(nivel, rueda, t);
			} else if (t % 20 == 10 && hayPublico(nivel, rueda) && nivel.isPositionEntityTicking(BlockPos.containing(rueda.x, rueda.y, rueda.z))) {
				// Falta algo (o todo): se monta entera de nuevo.
				rueda.todo.forEach(Entity::discard);
				rueda.todo.clear();
				rueda.piezas.clear();
				rueda.cabinas.clear();
				montar(nivel, rueda);
			}
		}
		for (Viaje v : List.copyOf(VIAJES.values())) {
			ServerPlayer j = v.jugador;
			if (j.isRemoved() || j.hasDisconnected() || !j.isAlive() || j.getVehicle() != v.asiento || v.asiento.isRemoved()) {
				VIAJES.remove(j.getUUID());
				aterrizar(v);
				continue;
			}
			if (v.propio) {
				double[] p = ahora(v.rueda, v.cabina, t);
				v.asiento.setPos(p[0], p[1], p[2]);
				v.asiento.needsSync = true;
			}
			j.resetFallDistance();
		}
	}
}
