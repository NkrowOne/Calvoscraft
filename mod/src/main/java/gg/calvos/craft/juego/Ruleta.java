package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Vida;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La tira de tarjetas: un anillo que gira alrededor de la cabeza y frena con el premio bajo el marco. Las tarjetas cambian de premio al
 * pasar por detrás, donde las tapa la propia cabeza. El premio llega ya decidido; las demás tarjetas salen con las mismas probabilidades.
 *
 * Cada tarjeta es una sola entidad de texto puesta en el eje. El servidor manda un giro cada pocos ticks y el cliente anima lo demás.
 */
final class Ruleta {
	/** Ticks de giro hasta que para, y lo que tarda si el jugador se la salta. */
	static final int GIRO = 116;
	private static final int PRISA = 14;
	private static final int TARJETAS = 16;
	private static final double ENTRE = 360.0 / TARJETAS;
	private static final float RADIO = 6.6F;
	private static final int TRAMO = 4;
	/** Tarjetas que pasan antes del premio. */
	private static final int GANA = 36;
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
	private final Display.TextDisplay marco;
	private Display.TextDisplay rayos;
	private int t;
	/** El tramo de curva en marcha: sale de {@code desde} en el tick {@code inicio} y llega a {@code hasta} en {@code dura} ticks. */
	private double desde;
	private double hasta;
	private int inicio;
	private int dura = GIRO;

	Ruleta(ServerLevel nivel, Vec3 eje, Vec3 mirador, Premios.Premio premio, RandomSource azar) {
		this.nivel = nivel;
		this.eje = eje;
		this.marca = Math.toDegrees(Math.atan2(mirador.z - eje.z, mirador.x - eje.x)) - 90;
		for (int i = 0; i < this.orden.length; i++) {
			this.orden[i] = Premios.sacar(azar, false);
		}
		this.orden[GANA + MARGEN] = premio;
		// Se para en cualquier punto de la tarjeta ganadora, a veces casi en el borde, y luego se centra.
		this.hasta = GANA + (azar.nextDouble() - 0.5) * 0.86;
		for (int i = 0; i < TARJETAS; i++) {
			this.puesta[i] = indice(i, 0);
			this.tarjetas[i] = letrero(tarjeta(this.orden[this.puesta[i] + MARGEN]), forma(RADIO, 0.02F, 3), rumbo(i, 0));
		}
		this.marco = letrero(letra("\uE100").withColor(0xFFD84A), forma(RADIO + 0.12F, 0.02F, 2.5F), (float) this.marca);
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
		// El icono va encima de la tarjeta: se retrocede, se dibuja y se vuelve al final.
		return d.has("icono") ? c.append(letra("\uE0F0")).append(icono(d.get("icono").getAsString())).append(letra("\uE0F1")) : c;
	}

	/** @param centro altura del centro del dibujo sobre el pie del texto, en puntos */
	private static Transformation forma(float radio, float escala, float centro) {
		float e = TAMANO * escala;
		return new Transformation(new Vector3f(-0.5F * PUNTO * e, -centro * PUNTO * e, radio), null, new Vector3f(e), null);
	}

	private Display.TextDisplay letrero(Component texto, Transformation forma, float rumbo) {
		Display.TextDisplay d = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, this.nivel);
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

	private void girar(double p) {
		for (int i = 0; i < TARJETAS; i++) {
			int n = Math.clamp(indice(i, p), -MARGEN, GANA + MARGEN - 1);
			if (n != this.puesta[i]) {
				this.puesta[i] = n;
				this.tarjetas[i].setText(tarjeta(this.orden[n + MARGEN]));
			}
			// A mano porque el envío normal redondea el giro a 1,4 grados y la frenada iría a tirones.
			this.nivel.getChunkSource().sendToTrackingPlayers(
				this.tarjetas[i], new ClientboundEntityPositionSyncPacket(this.tarjetas[i].getId(), PositionPath.of(this.eje), this.rumbo(i, p), 0, false)
			);
		}
	}

	/** Avanza un tick. @return si en este tick ha pasado una tarjeta nueva bajo el marco */
	boolean tick() {
		int n = this.t++;
		if (n == 1) {
			for (Display.TextDisplay d : this.tarjetas) {
				animar(d, 8, forma(RADIO, 1, 3));
			}
			animar(this.marco, 8, forma(RADIO + 0.12F, 1, 2.5F));
		}
		if ((n - this.inicio) % TRAMO == 0 && n < this.inicio + this.dura) {
			this.girar(this.posicion(n + TRAMO));
		}
		return Math.round(this.posicion(n)) != Math.round(this.posicion(n - 1));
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
	}

	void centrar() {
		for (Display d : this.tarjetas) {
			d.setPosRotInterpolationDuration(6);
		}
		this.girar(GANA);
	}

	/** La ganadora se adelanta, las demás se apagan y salen los rayos de su color. */
	void ensenar(Premios.Rareza r) {
		int gana = Math.floorMod(GANA, TARJETAS);
		for (int i = 0; i < TARJETAS; i++) {
			if (i == gana) {
				animar(this.tarjetas[i], 6, forma(RADIO + 0.8F, 1.3F, 3));
			} else {
				this.tarjetas[i].setTextOpacity((byte) 60);
			}
		}
		this.marco.setText(letra("\uE100").withColor(r.tinte));
		animar(this.marco, 6, forma(RADIO + 0.92F, 1.3F, 2.5F));
		this.rayos = letrero(letra("\uE101").withColor(r.tinte), forma(RADIO + 0.4F, 0.02F, 2), (float) this.marca);
	}

	/** Los rayos crecen y luego dan vueltas mientras se enseña el premio. */
	void brillar(int n, Premios.Rareza r) {
		if (n == 2) {
			animar(this.rayos, 8, this.rayo(0, 1.1F + 0.25F * r.ordinal()));
		} else if (n > 2 && n % 10 == 0) {
			animar(this.rayos, 10, this.rayo(n * 0.02F, 1.1F + 0.25F * r.ordinal()));
			this.girar(GANA);
		}
	}

	private Transformation rayo(float giro, float escala) {
		Transformation t = forma(0, escala, 2);
		Quaternionf q = new Quaternionf().rotateZ(giro);
		return new Transformation(q.transform(new Vector3f(t.translation())).add(0, 0, RADIO + 0.4F), q, t.scale(), null);
	}

	/** Punto del mundo delante del marco, a cierta distancia de las tarjetas. */
	Vec3 frente(double delante, double arriba) {
		double a = Math.toRadians(this.marca + 90), r = RADIO + delante;
		return this.eje.add(r * Math.cos(a), arriba, r * Math.sin(a));
	}

	void recoger() {
		this.todo.forEach(Display::discard);
	}
}
