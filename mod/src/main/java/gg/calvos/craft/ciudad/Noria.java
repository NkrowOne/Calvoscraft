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
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La noria: rueda, cabinas, andén y el paseo. Todo son entidades de adorno, así que vale para mundos ya creados.
 *
 * El cliente mueve las piezas solo y el servidor le dice una vez por ciclo hasta dónde. Hay dos formas de pedírselo y solo una es de fiar:
 * animar la transformación parte de donde el cliente dibujó la pieza por última vez, y si aún no la ha dibujado (el jugador llegó
 * de espaldas) el giro se le acumula y al verla las piezas cruzan por el medio. En cambio, la posición y la inclinación de la entidad
 * las lleva al día aunque no la dibuje. Por eso las piezas de la rueda están todas en el eje y lo que cambia es su inclinación,
 * y las cabinas, que van siempre derechas, cambian de posición. Quien sube va sentado en la propia cabina y no se despega de ella.
 */
public final class Noria {
	public static final String ETIQUETA = "calvoscraft_noria";
	private static final int CICLO = Vida.CICLO;
	/** Un tick más que el ciclo: si el aviso siguiente llega tarde, la rueda no se para a esperarlo. */
	static final int TRAMO = CICLO + 1;
	/** Los giros viajan en 256 partes de vuelta: avanzar 8 por ciclo es exacto y da una vuelta cada 64 segundos. */
	private static final int PASO = 8;
	private static final int VUELTA = 256 / PASO;
	private static final int CABINAS = 8;
	private static final int TRAMOS = 24;
	/** Altura de la cabina respecto a su eje: deja los ojos de quien va dentro en mitad del cristal. */
	private static final double COLGAR = 2.37;
	private static final double CERCA = 20;
	/** Más que la distancia a la que el cliente deja de recibir entidades: fuera de aquí nadie la ve. */
	private static final double PUBLICO = 200;
	/** De noche la estructura queda en penumbra y el aro, los cables y las bombillas, encendidos; de día manda el sol. */
	private static final Brightness PENUMBRA = new Brightness(11, 15);
	private static final Brightness LUZ = new Brightness(15, 15);
	private static final String[] PINTURA = {"yellow_concrete", "light_blue_concrete", "white_concrete", "blue_concrete"};
	private static final String[] DE_DIA = {"yellow_concrete", "light_blue_concrete", "white_concrete"};
	private static final String[] DE_NOCHE = {"ochre_froglight", "sea_lantern", "pearlescent_froglight"};


	private static final class Rueda {
		final double x;
		final double y;
		final double z;
		final double r;
		final double suelo;
		/** Lo que gira con la rueda, y de ello las bombillas con su puesto en el aro. */
		final List<Display> giros = new ArrayList<>();
		final Map<Display.BlockDisplay, Integer> bombillas = new LinkedHashMap<>();
		final List<Entity> cabinas = new ArrayList<>();
		final List<Entity> todo = new ArrayList<>();
		Display flecha;

		Rueda(double x, double y, double z, double r, double suelo) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.r = r;
			this.suelo = suelo;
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

	static void preparar(JsonArray norias) {
		RUEDAS.clear();
		for (JsonElement e : norias) {
			JsonObject o = e.getAsJsonObject();
			double x = o.get("x").getAsDouble(), y = o.get("y").getAsDouble(), z = o.get("z").getAsDouble(), r = o.get("r").getAsDouble();
			RUEDAS.add(new Rueda(x, y, z, r, Boceto.pisar((int) Math.floor(x), (int) Math.round(y - r - 4.5), (int) Math.floor(z))));
		}
	}

	// --- Montaje ------------------------------------------------------------------------------------

	private static Display.BlockDisplay bloque(ServerLevel nivel, String material, Brightness luz) {
		Display.BlockDisplay b = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, nivel);
		b.setBlockState(Boceto.bloque("minecraft:" + material));
		b.setBrightnessOverride(luz);
		b.setViewRange(4);
		return b;
	}

	private static <T extends Entity> T poner(ServerLevel nivel, Rueda rueda, T e, double x, double y, double z) {
		e.setPos(x, y, z);
		Vida.pasajera(nivel, e);
		rueda.todo.add(e);
		return e;
	}

	/** Caja de tamaño (a, b, c) centrada en (x, y, z) y girada sobre el eje de la rueda. */
	private static Transformation caja(double x, double y, double z, double giro, double a, double b, double c) {
		Quaternionf q = new Quaternionf().rotateZ((float) giro);
		Vector3f esquina = q.transform(new Vector3f((float) (-a / 2), (float) (-b / 2), (float) (-c / 2)));
		return new Transformation(esquina.add((float) x, (float) y, (float) z), q, new Vector3f((float) a, (float) b, (float) c), null);
	}

	private static Transformation fija(double x, double y, double z, double a, double b, double c) {
		return caja(x, y, z, 0, a, b, c);
	}

	/** Pieza fija a la rueda, a cierta distancia del eje y con cierto desfase. */
	private static Display.BlockDisplay girar(ServerLevel nivel, Rueda rueda, String material, Brightness luz, double radio, double fase, double prof, double a, double b, double c) {
		Display.BlockDisplay d = bloque(nivel, material, luz);
		// La entidad mira de lado para que inclinarla sea girar sobre el eje de la noria; la forma lo compensa.
		Quaternionf lado = new Quaternionf().rotateY((float) (Math.PI / 2));
		Transformation t = caja(radio * Math.cos(fase), radio * Math.sin(fase), prof, fase, a, b, c);
		d.setTransformation(new Transformation(lado.transform(new Vector3f(t.translation())), new Quaternionf(lado).mul(t.leftRotation()), t.scale(), null));
		d.setYRot(90);
		d.setXRot(grados(partes(ciclo(nivel) + 1)));
		d.setPosRotInterpolationDuration(TRAMO);
		rueda.giros.add(d);
		return poner(nivel, rueda, d, rueda.x, rueda.y, rueda.z);
	}

	private static void montar(ServerLevel nivel, Rueda rueda) {
		double r = rueda.r;
		double largo = 2 * (r + 0.22) * Math.tan(Math.PI / TRAMOS);
		for (int cara = -1; cara <= 1; cara += 2) {
			for (int i = 0; i < TRAMOS; i++) {
				girar(nivel, rueda, "white_concrete", LUZ, r, i * Math.TAU / TRAMOS, cara * 1.5, 0.44, largo, 0.34);
			}
			for (int i = 0; i < CABINAS; i++) {
				// Radios: cuatro gruesos que llegan a las cabinas y cuatro cables finos entre ellos.
				boolean fino = i % 2 == 1;
				girar(nivel, rueda, fino ? "light_blue_concrete" : "white_concrete", fino ? LUZ : PENUMBRA, 0, i * Math.PI / CABINAS, cara * (fino ? 1.36 : 1.5), 2 * r, fino ? 0.1 : 0.24, fino ? 0.1 : 0.2);
			}
		}
		// Una de cada tres bombillas cruza de lado a lado. Las que quedan junto a una cabina no: la atravesarían al pasar por los lados.
		for (int i = 0; i < TRAMOS; i++) {
			double fase = (i + 0.5) * Math.TAU / TRAMOS;
			if (i % 3 == 1) {
				rueda.bombillas.put(girar(nivel, rueda, DE_DIA[i % DE_DIA.length], LUZ, r, fase, 0, 0.5, 0.5, 3.6), i);
			} else {
				rueda.bombillas.put(girar(nivel, rueda, DE_DIA[i % DE_DIA.length], LUZ, r, fase, 1.5, 0.56, 0.56, 0.6), i);
				rueda.bombillas.put(girar(nivel, rueda, DE_DIA[i % DE_DIA.length], LUZ, r, fase, -1.5, 0.56, 0.56, 0.6), i);
			}
		}
		for (int i = 0; i < 2; i++) {
			girar(nivel, rueda, "blue_concrete", PENUMBRA, 0, i * Math.PI / 4, 0, 2.6, 2.6, 4.6 - i * 0.1);
			girar(nivel, rueda, "yellow_concrete", LUZ, 0, i * Math.PI / 4, 0, 1.4, 1.4, 5 - i * 0.1);
		}
		for (int i = 0; i < CABINAS; i++) {
			String color = PINTURA[i % PINTURA.length];
			double[] p = cabina(rueda, i, ciclo(nivel) + 1);
			Display.BlockDisplay casco = bloque(nivel, color, PENUMBRA);
			casco.setTransformation(fija(0, -0.23, 0, 2, 0.8, 2));
			casco.setPosRotInterpolationDuration(TRAMO);
			rueda.cabinas.add(poner(nivel, rueda, casco, p[0], p[1], p[2]));
			colgar(nivel, rueda, casco, bloque(nivel, "white_concrete", PENUMBRA), fija(0, -0.7, 0, 1.4, 0.16, 1.4));
			colgar(nivel, rueda, casco, bloque(nivel, color.startsWith("white") ? "yellow_concrete" : "white_concrete", PENUMBRA), fija(0, 0.13, 0, 2.12, 0.12, 2.12));
			colgar(nivel, rueda, casco, bloque(nivel, "light_blue_stained_glass", PENUMBRA), fija(0, 0.93, 0, 1.86, 1.48, 1.86));
			colgar(nivel, rueda, casco, bloque(nivel, "sea_lantern", LUZ), fija(0, 1.71, 0, 1.5, 0.08, 1.5));
			colgar(nivel, rueda, casco, bloque(nivel, color, PENUMBRA), fija(0, 1.84, 0, 2.12, 0.18, 2.12));
			// La barra de la que cuelga: une las dos mitades del aro.
			colgar(nivel, rueda, casco, bloque(nivel, "white_concrete", PENUMBRA), fija(0, 2.18, 0, 0.5, 0.5, 2.66));
		}
		anden(nivel, rueda);
	}

	private static void colgar(ServerLevel nivel, Rueda rueda, Entity casco, Display.BlockDisplay d, Transformation forma) {
		d.setTransformation(forma);
		poner(nivel, rueda, d, casco.getX(), casco.getY(), casco.getZ()).startRiding(casco, true, false);
	}

	private static void anden(ServerLevel nivel, Rueda rueda) {
		double x = rueda.x, y = rueda.suelo, z = rueda.z;
		fijo(nivel, rueda, "sea_lantern", LUZ, fija(0, 0.02, 0, 7.3, 0.04, 11.1));
		fijo(nivel, rueda, "white_concrete", PENUMBRA, fija(0, 0.035, 0, 7, 0.07, 10.8));
		fijo(nivel, rueda, "light_blue_concrete", PENUMBRA, fija(0, 0.05, 0, 3, 0.1, 10.81));
		for (int lado = -1; lado <= 1; lado += 2) {
			for (int s = -1; s <= 1; s += 2) {
				fijo(nivel, rueda, "white_concrete", PENUMBRA, fija(s * 3.2, 1.9, lado * 5.1, 0.3, 3.8, 0.3));
			}
			fijo(nivel, rueda, "blue_concrete", PENUMBRA, fija(0, 4.35, lado * 5.1, 7, 1.3, 0.36));
			fijo(nivel, rueda, "yellow_concrete", LUZ, fija(0, 3.64, lado * 5.1, 7, 0.12, 0.42));
			fijo(nivel, rueda, "yellow_concrete", LUZ, fija(0, 5.06, lado * 5.1, 7, 0.12, 0.42));
			for (int cara = -1; cara <= 1; cara += 2) {
				poner(nivel, rueda, letrero(nivel, "&f&lLA NORIA", 3.4F, cara > 0 ? 0 : 180), x, y + 3.98, z + lado * 5.1 + cara * 0.19);
			}
		}
		Display.TextDisplay ayuda = letrero(nivel, "&fHaz &e&lclic derecho &faquí para subir", 1.1F, 0);
		ayuda.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		ayuda.setBackgroundColor(0xB0101C34);
		// De cerca se lee aunque pase una cabina por delante.
		ayuda.setFlags(Display.TextDisplay.FLAG_SEE_THROUGH);
		ayuda.setViewRange(0.35F);
		poner(nivel, rueda, ayuda, x, y + 2.3, z);
		rueda.flecha = letrero(nivel, "&e▼", 3F, 0);
		rueda.flecha.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		((Display.TextDisplay) rueda.flecha).setFlags(Display.TextDisplay.FLAG_SEE_THROUGH);
		rueda.flecha.setViewRange(0.35F);
		rueda.flecha.setPosRotInterpolationDuration(CICLO / 2);
		poner(nivel, rueda, rueda.flecha, x, y + 1.4, z);
		for (double[] zona : new double[][] {{0, 5.2, 4.2}, {-4.2, 3.2, 3.2}, {4.2, 3.2, 3.2}}) {
			Interaction i = new Interaction(EntityTypes.INTERACTION, nivel);
			i.setWidth((float) zona[1]);
			i.setHeight((float) zona[2]);
			i.setResponse(true);
			i.addTag(ETIQUETA);
			poner(nivel, rueda, i, x, y, z + zona[0]);
		}
	}

	private static void fijo(ServerLevel nivel, Rueda rueda, String material, Brightness luz, Transformation forma) {
		Display.BlockDisplay d = bloque(nivel, material, luz);
		d.setTransformation(forma);
		poner(nivel, rueda, d, rueda.x, rueda.suelo, rueda.z);
	}

	private static Display.TextDisplay letrero(ServerLevel nivel, String texto, float tamano, float giro) {
		Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel);
		t.setText(Texto.de(texto));
		t.setLineWidth(1000);
		t.setBackgroundColor(0);
		t.setBrightnessOverride(LUZ);
		t.setViewRange(1.6F);
		t.setTransformation(new Transformation(null, null, new Vector3f(tamano), null));
		t.setYRot(giro);
		return t;
	}

	// --- Movimiento ---------------------------------------------------------------------------------

	private static int ciclo(ServerLevel nivel) {
		return nivel.getServer().getTickCount() / CICLO;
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
			for (Display d : rueda.giros) {
				if (hasta - PASO == -64) {
					saltar(nivel, d, -64);
				}
				d.setXRot(grados(hasta));
			}
			for (int i = 0; i < CABINAS; i++) {
				double[] p = cabina(rueda, i, k + 1);
				rueda.cabinas.get(i).setPos(p[0], p[1], p[2]);
			}
			// De noche los colores corren por el aro.
			boolean noche = nivel.isDarkOutside();
			rueda.bombillas.forEach((d, i) -> d.setBlockState(Boceto.bloque("minecraft:" + (noche ? DE_NOCHE[(i + k) % DE_NOCHE.length] : DE_DIA[i % DE_DIA.length]))));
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
			j.sendSystemMessage(Texto.de("&b&lLa Noria &8· &fPulsa &eShift &fpara bajar"), true);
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
			j.sendSystemMessage(Texto.de("&eTodas las cabinas están ocupadas · Espera un momento"), true);
			return;
		}
		if (j.isPassenger()) {
			j.stopRiding();
		}
		j.teleportTo(overworld, destino[0], destino[1], destino[2], Set.of(), -115F, -4F, true);
		j.resetFallDistance();
		// Desde Bedrock no se ven las cabinas y no se puede ir sentado en ellas: llevan un asiento invisible aparte.
		boolean propio = bedrock(j) || !rueda.entera();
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
		j.sendSystemMessage(Texto.de("&b&lLa Noria &8· &fPulsa &eShift &fpara bajar"), true);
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
		j.sendSystemMessage(Texto.de("&b&lLa Noria &8· &fClic derecho o &e/noria &fpara subir"), true);
	}

	public static void bajar(ServerPlayer j) {
		Viaje v = VIAJES.remove(j.getUUID());
		if (v == null) {
			j.sendSystemMessage(Texto.de("&7No estás subido en la noria"), true);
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
			j.sendSystemMessage(Texto.de("&b&lLa Noria &8· &fDe vuelta en el andén"), true);
		} else if (j.hasDisconnected()) {
			j.setPos(v.rueda.x, v.rueda.suelo, v.rueda.z - 4.2);
			j.resetFallDistance();
		}
	}

	/** Los de Bedrock llevan un punto delante del nombre. */
	private static boolean bedrock(ServerPlayer j) {
		return j.getGameProfile().name().startsWith(".");
	}

	public static void tick(ServerLevel nivel) {
		int t = nivel.getServer().getTickCount();
		for (Rueda rueda : RUEDAS) {
			if (!hayPublico(nivel, rueda)) {
				continue;
			}
			if (rueda.entera()) {
				mover(nivel, rueda, t);
			} else if (t % 20 == 10 && nivel.isPositionEntityTicking(BlockPos.containing(rueda.x, rueda.y, rueda.z))) {
				// Falta algo (o todo): se monta entera de nuevo.
				rueda.todo.forEach(Entity::discard);
				rueda.todo.clear();
				rueda.giros.clear();
				rueda.bombillas.clear();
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
