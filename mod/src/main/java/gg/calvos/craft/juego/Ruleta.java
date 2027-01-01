package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Transformation;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.FigurasBedrock;
import gg.calvos.craft.ciudad.Vida;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La tira de tarjetas: un anillo que gira alrededor de la máquina y frena con el premio bajo el marco. Las tarjetas cambian de premio al
 * pasar por detrás, donde las tapa la propia máquina. El premio llega ya decidido; las demás tarjetas salen con las mismas probabilidades.
 *
 * En Bedrock es otra entidad, que gira sola: ver «ruleta» en herramientas/generar_bedrock.py, que usa estas mismas cifras.
 *
 * Cada tarjeta es una sola entidad de texto puesta en el eje. El servidor manda un giro cada pocos ticks y el cliente anima lo demás.
 */
final class Ruleta {
	/** Ticks de giro hasta que para, y lo que tarda si el jugador se la salta. */
	static final int GIRO = 116;
	private static final int PRISA = 14;
	/** Lo que está la entidad de Bedrock por encima del eje, donde le da la luz. */
	private static final int ALZADA = 16;
	private static final int TARJETAS = 16;
	private static final double ENTRE = 360.0 / TARJETAS;
	private static final float RADIO = 6.6F;
	private static final int TRAMO = 4;
	/** Cada cuántos ticks se manda el rumbo de las tarjetas y cuántos tarda en llegar. Se pisan: así la frenada es una curva, y no una fila de rectas, y un aviso que llega tarde no la detiene. */
	private static final int PASO = 2, LLEGA = 3;
	/** Tarjetas que pasan antes del premio. */
	private static final int GANA = 36;
	private static final int LUCES = 16;
	private static final String[] CAPSULAS = {"celeste", "amarillo", "rojo", "verde", "azul", "morado"};
	private static final int MARGEN = TARJETAS / 2 + 1;
	/** Bloques por punto de letra: la tarjeta queda de 2,4 × 3. */
	private static final float PUNTO = 0.025F;
	private static final float TAMANO = 6;
	private static final Brightness LUZ = new Brightness(15, 15);
	private static final JsonObject DIBUJOS = leer();

	private final ServerLevel nivel;
	private final Vec3 eje;
	/** Rumbo del marco: hacia el sitio desde el que mira el jugador. */
	private final double marca;
	private final Premios.Premio[] orden = new Premios.Premio[GANA + 2 * MARGEN];
	private final Display.TextDisplay[] tarjetas = new Display.TextDisplay[TARJETAS];
	private final int[] puesta = new int[TARJETAS];
	private final List<Display> todo = new ArrayList<>();
	private final FigurasBedrock.Ancla enBedrock;
	private final Display.TextDisplay marco;
	/** Bombillas por encima y por debajo de la tira, que corren al revés que las tarjetas. */
	private final Display.TextDisplay[] luces = new Display.TextDisplay[LUCES];
	/** Cápsulas que se revuelven dentro de la bola de cristal, encima del montón. */
	private final List<Display.ItemDisplay> capsulas = new ArrayList<>();
	private final List<Display> focos = new ArrayList<>();
	private Display.ItemDisplay premio3d;
	private int golpe;
	/** Tarjeta de la que tiene el color el marco. */
	private long vista = -1;
	private Display.TextDisplay rayos;
	private int t;
	/** El tramo de curva en marcha: sale de {@code desde} en el tick {@code inicio} y llega a {@code hasta} en {@code dura} ticks. */
	private double desde;
	private double hasta;
	private int inicio;
	private int dura = GIRO;

	Ruleta(ServerLevel nivel, Vec3 eje, Vec3 mirador, Premios.Premio premio, RandomGenerator azar) {
		this.nivel = nivel;
		this.eje = eje;
		// Al aparecer, el rumbo viaja en 256 partes de vuelta: se redondea igual para que marco y tarjeta casen.
		this.marca = Math.round((Math.toDegrees(Math.atan2(mirador.z - eje.z, mirador.x - eje.x)) - 90) * 256 / 360) * 360 / 256.0;
		for (int i = 0; i < this.orden.length; i++) {
			this.orden[i] = Premios.sacar(premio.capsula(), azar, false);
		}
		this.orden[GANA + MARGEN] = premio;
		// Se para en cualquier punto de la tarjeta ganadora, a veces casi en el borde, y luego se centra.
		this.hasta = GANA + (azar.nextDouble() - 0.5) * 0.86;
		this.enBedrock = new FigurasBedrock.Ancla(nivel, "ruleta").con("premio", FigurasBedrock.tarjeta(premio.nombre())).con("semilla", azar.nextInt(256)).con("giro", (float) this.marca).con("para", (float) this.hasta)
			.poner(eje.x, eje.y + ALZADA, eje.z);
		for (int i = 0; i < TARJETAS; i++) {
			this.puesta[i] = indice(i, 0);
			this.tarjetas[i] = letrero(tarjeta(this.orden[this.puesta[i] + MARGEN]), forma(RADIO, 0.02F, 3), rumbo(i, 0));
			this.tarjetas[i].setPosRotInterpolationDuration(LLEGA);
		}
		this.marco = letrero(letra("\uE100").withColor(0xFFD84A), forma(RADIO + 0.12F, 0.02F, 2.5F), (float) this.marca);
		for (int i = 0; i < LUCES; i++) {
			this.luces[i] = letrero(letra("\uE102").withColor(i % 2 == 0 ? 0xFFD84A : 0x8FE3FF), forma(RADIO - 0.12F, 0.02F, 2), this.rumboLuz(i, 0));
		}
		for (int i = 0; i < CAPSULAS.length; i++) {
			Display.ItemDisplay d = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, nivel);
			ItemStack capsula = new ItemStack(Items.PAPER);
			capsula.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "calvomatica/capsula_" + CAPSULAS[i]));
			d.setItemStack(capsula);
			d.setBrightnessOverride(LUZ);
			d.setPosRotInterpolationDuration(TRAMO);
			d.setTransformation(new Transformation(new Vector3f(0, (i % 3) * 0.35F, 1.1F + (i % 2) * 1.2F), new Quaternionf().rotateXYZ(i, i * 0.7F, i * 1.3F), new Vector3f(3), null));
			d.setPos(eje.add(0, 8.9, 0));
			d.setYRot(i * 360F / CAPSULAS.length);
			Vida.pasajera(nivel, d);
			this.capsulas.add(d);
			this.todo.add(d);
		}
	}

	// --- Dibujo ---------------------------------------------------------------------------------------

	private static JsonObject leer() {
		try (Reader r = new InputStreamReader(Ruleta.class.getResourceAsStream("/calvoscraft/tarjetas.json"), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(r).getAsJsonObject();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static MutableComponent letra(String s) {
		return Component.literal(s).withStyle(e -> e.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("calvomatica", "tarjetas"))).withColor(0xFFFFFF));
	}

	/** Icono del propio juego dentro de un texto. */
	static MutableComponent icono(String dibujo) {
		return MutableComponent.create(new ObjectContents(
			new AtlasSprite(Identifier.withDefaultNamespace(dibujo.startsWith("block/") ? "blocks" : "items"), Identifier.withDefaultNamespace(dibujo)), java.util.Optional.of(Component.empty())
		)).withColor(0xFFFFFF);
	}

	static Component tarjeta(Premios.Premio p) {
		JsonObject d = DIBUJOS.getAsJsonObject(p.nombre());
		if (d == null) {
			CalvosCraft.LOG.warn("Falta la tarjeta de «{}»: pasa herramientas/generar_tarjetas.py", p.nombre());
			return Texto.de(p.rareza().color + p.nombre());
		}
		MutableComponent c = Component.empty().append(letra(d.get("letra").getAsString()));
		// El icono va encima de la tarjeta: se retrocede, se dibuja y se vuelve al final. La sombra lo adelanta un poco, y es tan tenue que no se dibuja: una que se viera estaría en el mismo plano que la tarjeta y parpadearía.
		return d.has("icono") ? c.append(letra("\uE0F0")).append(icono(d.get("icono").getAsString()).withStyle(e -> e.withShadowColor(0x01000000))).append(letra("\uE0F1")) : c;
	}

	/** @param centro altura del centro del dibujo sobre el pie del texto, en puntos */
	private static Transformation forma(float radio, float escala, float centro) {
		float e = TAMANO * escala;
		return new Transformation(new Vector3f(-0.5F * PUNTO * e, -centro * PUNTO * e, radio), null, new Vector3f(e), null);
	}

	private Display.TextDisplay letrero(Component texto, Transformation forma, float rumbo) {
		Display.TextDisplay d = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, this.nivel) {
			@Override
			public boolean broadcastToPlayer(ServerPlayer j) {
				return !Bedrock.es(j) && super.broadcastToPlayer(j);
			}
		};
		d.setText(texto);
		d.setLineWidth(1000);
		d.setBackgroundColor(0);
		d.setBrightnessOverride(LUZ);
		d.setTransformation(forma);
		d.setPosRotInterpolationDuration(TRAMO);
		d.setPos(this.eje);
		d.setYRot(rumbo);
		Vida.pasajera(this.nivel, d);
		this.todo.add(d);
		return d;
	}

	private static void animar(Display d, int ticks, Transformation t) {
		d.setTransformationInterpolationDuration(ticks);
		d.setTransformationInterpolationDelay(0);
		d.setTransformation(t);
	}

	// --- Giro -----------------------------------------------------------------------------------------

	/** Tarjeta bajo el marco en un tick, con decimales: sale disparada y frena cada vez más despacio. */
	private double posicion(int tick) {
		double u = Math.clamp((tick - this.inicio) / (double) this.dura, 0, 1);
		return this.desde + (this.hasta - this.desde) * (1 - Math.pow(1 - u, this.dura == GIRO ? 3.1 : 2));
	}

	private static int indice(int hueco, double p) {
		return hueco + TARJETAS * (int) Math.round((p - hueco) / TARJETAS);
	}

	private float rumbo(int hueco, double p) {
		return (float) ((this.marca - (hueco - p) * ENTRE) % 360);
	}

	private float rumboLuz(int i, double p) {
		return (float) ((this.marca - i * 360.0 / LUCES - p * ENTRE / 3) % 360);
	}

	private void mandar(Display d, float rumbo) {
		// A mano porque el envío normal redondea el giro a 1,4 grados y la frenada iría a tirones.
		this.nivel.getChunkSource().sendToTrackingPlayers(d, new ClientboundEntityPositionSyncPacket(d.getId(), PositionPath.of(d.position()), rumbo, 0, false));
	}

	private void adornos(double p) {
		for (int i = 0; i < LUCES; i++) {
			this.mandar(this.luces[i], this.rumboLuz(i, p));
		}
		for (int i = 0; i < this.capsulas.size(); i++) {
			// Unas van más deprisa que otras, para que parezca que se revuelven.
			this.mandar(this.capsulas.get(i), (float) ((i * 360.0 / CAPSULAS.length + p * (26 + i % 3 * 9)) % 360));
		}
	}

	private void girar(double p) {
		for (int i = 0; i < TARJETAS; i++) {
			int n = Math.clamp(indice(i, p), -MARGEN, GANA + MARGEN - 1);
			if (n != this.puesta[i]) {
				this.puesta[i] = n;
				this.tarjetas[i].setText(tarjeta(this.orden[n + MARGEN]));
			}
			this.mandar(this.tarjetas[i], this.rumbo(i, p));
		}
	}

	/** Avanza un tick. @return si en este tick ha pasado una tarjeta nueva bajo el marco */
	boolean tick() {
		int n = this.t++;
		if (n == 1) {
			for (Display.TextDisplay d : this.tarjetas) {
				animar(d, 8, forma(RADIO, 1, 3));
			}
			for (Display.TextDisplay d : this.luces) {
				animar(d, 8, forma(RADIO - 0.12F, 1, 2));
			}
			animar(this.marco, 8, forma(RADIO + 0.12F, 1, 2.5F));
		}
		if (n < this.inicio + this.dura) {
			if ((n - this.inicio) % PASO == 0) {
				this.girar(this.posicion(n + LLEGA));
			}
			if ((n - this.inicio) % TRAMO == 0) {
				this.adornos(this.posicion(n + TRAMO));
			}
		}
		long abajo = Math.round(this.posicion(n));
		boolean pasa = abajo != Math.round(this.posicion(n - 1));
		// El marco da un golpecito y se tiñe con la tarjeta que tiene debajo, cuando van lo bastante despacio para verlo.
		if (abajo != this.vista && n - this.golpe > 3 && n > 10) {
			this.golpe = n;
			this.vista = abajo;
			this.marco.setText(letra("\uE100").withColor(this.orden[(int) abajo + MARGEN].rareza().tinte));
			animar(this.marco, 1, forma(RADIO + 0.3F, 1.09F, 2.5F));
		} else if (n == this.golpe + 2 && n > 10) {
			animar(this.marco, 4, forma(RADIO + 0.12F, 1, 2.5F));
		}
		return pasa;
	}

	/** Tarjetas que faltan por pasar. */
	double quedan() {
		return this.hasta - this.posicion(this.t);
	}

	/** Lo que queda de giro, de 1 a 0. */
	double falta() {
		return Math.clamp((this.inicio + this.dura - this.t) / (double) this.dura, 0, 1);
	}

	boolean parada() {
		return this.t >= this.inicio + this.dura;
	}

	/** Se salta el suspense: el anillo da el último empujón sin pegar un salto. */
	void prisa() {
		if (this.dura != GIRO || this.inicio + this.dura - this.t <= PRISA) {
			return;
		}
		double p = this.posicion(this.t);
		// Se quitan las vueltas enteras que faltan: las tarjetas quedan donde están y solo cambia lo que llevan.
		this.desde = this.hasta - (this.hasta - p) % TARJETAS;
		this.inicio = this.t;
		this.dura = PRISA;
		this.enBedrock.con("sale", (float) this.desde).con("fase", 1);
	}

	void centrar() {
		for (Display d : this.tarjetas) {
			d.setPosRotInterpolationDuration(6);
		}
		this.girar(GANA);
		this.adornos(GANA);
		this.enBedrock.con("fase", 2);
	}

	/** La ganadora se adelanta, las demás se apagan y salen los rayos de su color. */
	void ensenar(Premios.Premio p, List<Premios.Premio> todos) {
		this.enBedrock.con("fase", 3);
		Premios.Rareza r = p.rareza();
		int gana = Math.floorMod(GANA, TARJETAS);
		// Con varias tiradas seguidas, las tarjetas de los lados enseñan los demás premios.
		List<Premios.Premio> otros = new ArrayList<>(todos);
		otros.remove(todos.indexOf(p));
		for (int i = 0; i < otros.size(); i++) {
			this.tarjetas[Math.floorMod(gana + (i / 2 + 1) * (i % 2 == 0 ? 1 : -1), TARJETAS)].setText(tarjeta(otros.get(i)));
		}
		for (int i = 0; i < TARJETAS; i++) {
			int lejos = Math.min(Math.floorMod(i - gana, TARJETAS), Math.floorMod(gana - i, TARJETAS));
			if (i == gana) {
				animar(this.tarjetas[i], 6, forma(RADIO + 0.8F, 1.3F, 3));
			} else if (lejos > otros.size() / 2) {
				this.tarjetas[i].setTextOpacity((byte) 60);
			}
		}
		this.marco.setText(letra("\uE100").withColor(r.tinte));
		animar(this.marco, 6, forma(RADIO + 0.92F, 1.3F, 2.5F));
		this.rayos = letrero(letra("\uE101").withColor(r.tinte), forma(RADIO + 0.4F, 0.02F, 2), (float) this.marca);
		// El premio de verdad, en tres dimensiones y dando vueltas.
		this.premio3d = this.objeto(p, this.frente(1.2, 4.6));
		if (r.ordinal() >= Premios.Rareza.MELENA.ordinal()) {
			this.focos(r);
		}
	}

	private Display.ItemDisplay objeto(Premios.Premio p, Vec3 sitio) {
		Display.ItemDisplay d = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, this.nivel);
		d.setItemStack(p.icono().get());
		d.setItemTransform(ItemDisplayContext.FIXED);
		d.setBrightnessOverride(LUZ);
		d.setPosRotInterpolationDuration(20);
		d.setTransformation(new Transformation(null, null, new Vector3f(0.02F), null));
		d.setPos(sitio);
		d.setYRot((float) this.marca);
		Vida.pasajera(this.nivel, d);
		this.todo.add(d);
		return d;
	}

	/** Columnas de luz alrededor de la máquina: se ven desde media ciudad. */
	private void focos(Premios.Rareza r) {
		int cuantos = r == Premios.Rareza.CALVA ? 6 : 4;
		for (int i = 0; i < cuantos; i++) {
			Display.BlockDisplay d = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, this.nivel);
			d.setBlockState(Boceto.bloque(r == Premios.Rareza.CALVA ? "minecraft:yellow_stained_glass" : "minecraft:magenta_stained_glass"));
			d.setBrightnessOverride(LUZ);
			d.setViewRange(4);
			double a = Math.toRadians(this.marca + 90 + (i + 0.5) * 360 / cuantos);
			d.setPos(this.eje.add(6.4 * Math.cos(a), -3.8, 6.4 * Math.sin(a)));
			d.setTransformation(new Transformation(new Vector3f(-0.2F, 0, -0.2F), null, new Vector3f(0.4F, 0.1F, 0.4F), null));
			Vida.pasajera(this.nivel, d);
			this.focos.add(d);
			this.todo.add(d);
		}
	}

	/** Los rayos crecen y luego dan vueltas mientras se enseña el premio; las bombillas parpadean del color ganador. */
	void brillar(int n, Premios.Rareza r) {
		float grande = 1.1F + 0.25F * r.ordinal();
		if (n == 2) {
			animar(this.rayos, 8, this.rayo(0, grande));
			animar(this.premio3d, 10, new Transformation(null, null, new Vector3f(1.7F), null));
			for (Display d : this.focos) {
				animar(d, 14, new Transformation(new Vector3f(-0.2F, 0, -0.2F), null, new Vector3f(0.4F, 70, 0.4F), null));
			}
		} else if (n > 2 && n % 10 == 0) {
			animar(this.rayos, 10, this.rayo(n * 0.02F, grande));
			// La tarjeta respira.
			animar(this.tarjetas[Math.floorMod(GANA, TARJETAS)], 10, forma(RADIO + 0.8F, n % 20 == 0 ? 1.3F : 1.38F, 3));
			this.adornos(GANA + n * 0.15);
		}
		if (n % 20 == 4) {
			this.premio3d.setYRot(this.premio3d.getYRot() + 135);
		}
		if (n % 5 == 0 && n <= 15 + 15 * r.ordinal()) {
			for (int i = 0; i < LUCES; i++) {
				this.luces[i].setText(letra("\uE102").withColor((i + n / 5) % 2 == 0 ? r.tinte : 0xFFFFFF));
			}
		}
	}

	private Transformation rayo(float giro, float escala) {
		Transformation t = forma(0, escala, 2);
		Quaternionf q = new Quaternionf().rotateZ(giro);
		return new Transformation(q.transform(new Vector3f(t.translation())).add(0, 0, RADIO + 0.4F), q, t.scale(), null);
	}

	/** Hacia dónde mira el marco. */
	float rumbo() {
		return (float) this.marca;
	}

	/** Punto del mundo delante del marco, a cierta distancia de las tarjetas. */
	Vec3 frente(double delante, double arriba) {
		double a = Math.toRadians(this.marca + 90), r = RADIO + delante;
		return this.eje.add(r * Math.cos(a), arriba, r * Math.sin(a));
	}

	void recoger() {
		this.todo.forEach(Display::discard);
		this.enBedrock.discard();
	}
}
