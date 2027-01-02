package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Lo que comparten las recreativas del Casino, en las que decide quien juega: {@link MaquinaCohete}, {@link MaquinaTorre} y {@link MaquinaGarra} (herramientas/esculpir_recreativas.py).
 * Cada una tiene su cuerpo, una pantalla con letras de luz y la placa de los premios. Solo puede jugar uno a la vez.
 */
public abstract class Recreativa {
	static final float TALLA = 1.25F, CABE = 0.8F;
	/** La figura que lleva encima: su tamaño y a qué altura pisa, en puntos. Su modelo tiene el centro a 12 puntos del suelo. */
	static final float REMATE = 0.8F, PISA = 58;
	/** Lo que ocupa, en bloques. */
	private static final double ANCHO = 4.2, FONDO = 2, ALTO = 5;
	/** La placa con el precio y «Ver los premios»: lados, alturas y lo que sobresale. Enseña los premios entera, para que nadie pague sin querer. */
	private static final float[] PLACA = {-15, 15, 0.8F, 5.6F, 7.7F};
	/** La pantalla: la altura de su centro, lo que sobresale y el tamaño de las letras. */
	private static final float LED_ALTO = 10.5F, LED_SALE = 6.9F, LETRA = 1.32F;
	/** Lo que mide un píxel de letra, en bloques, y a qué altura queda el centro de un renglón. */
	private static final float PIXEL = 0.025F, MEDIO = 5.5F;
	/** Quien no tiene los gráficos del servidor ve las letras delante de las tablas que hay en el sitio de la máquina. */
	private static final float SIN_GRAFICOS = 9;
	private static final float EN_BEDROCK = 0.97F;

	/** Los colores de la pantalla. */
	static final int VERDE = 0x83EFA6, ORO = 0xFFD363, ROJO = 0xFF8070, BLANCO = 0xF4EEDF;

	protected final ServerLevel nivel;
	protected final Puesto sitio;
	private final Puesto monedas;
	private final float ledLado;
	private final int caben;
	private final Vida.Pieza[] letras;
	private Component dice = Component.empty();
	private FigurasBedrock.Ancla cifras;

	/** @param ledLado el centro de la pantalla, en puntos a la derecha del de la máquina @param caben cuántos píxeles de letra caben en ella a lo ancho */
	Recreativa(ServerLevel nivel, Puesto sitio, String modelo, float ledLado, int caben) {
		this.nivel = nivel;
		this.sitio = sitio;
		this.ledLado = ledLado;
		this.caben = caben;
		this.monedas = sitio.monedas(-1.6);
		sitio.cuerpo(nivel, modelo, 0.6F);
		sitio.quieta(nivel, modelo + "_remate", PISA + 12 * REMATE, REMATE * TALLA, 0.6F);
		this.letras = new Vida.Pieza[] {this.letrero(true), this.letrero(false)};
	}

	/** Las de esa lista de «casino», en ciudad.json. */
	static <M> void preparar(ServerLevel nivel, String cuales, List<M> todas, BiFunction<ServerLevel, Puesto, M> crear) {
		todas.clear();
		JsonObject casino = Boceto.DATOS.getAsJsonObject("casino");
		if (casino.has(cuales)) {
			for (JsonElement e : casino.getAsJsonArray(cuales)) {
				todas.add(crear.apply(nivel, Puesto.de(e.getAsJsonObject(), TALLA, CABE)));
			}
		}
	}

	// --- La pantalla ---------------------------------------------------------------------------------------------------

	private Vida.Pieza letrero(boolean graficos) {
		Vec3 p = this.sitio.en(this.ledLado, LED_ALTO, graficos ? LED_SALE : SIN_GRAFICOS);
		return Vida.poner(p.x, p.y, p.z, () -> {
			Adorno.Letrero l = new Adorno.Letrero(this.nivel, Globo.cifra(this.dice, graficos), 1000, graficos ? 0 : 0xE0101218, graficos ? Adorno::conGraficos : Adorno::sencillo);
			l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
			l.setYRot(this.sitio.giro());
			l.setTransformation(this.tamano());
			l.setViewRange(0.4F);
			l.setWidth(3);
			l.setHeight(1);
			return l;
		});
	}

	/** Lo que no cabe se encoge. */
	private Transformation tamano() {
		float t = LETRA * Math.min(1, (float) this.caben / Math.max(1, Globo.medir(this.dice.getString())));
		return new Transformation(new Vector3f(0, -MEDIO * PIXEL * t, 0), null, new Vector3f(t), null);
	}

	/** @param que «¤» es el dibujo de una moneda @param monedas las que se leen en la pantalla desde Bedrock, donde no hay letras; 0 si ninguna */
	protected void escribir(Component que, int monedas) {
		if (!que.equals(this.dice)) {
			this.dice = que;
			for (int i = 0; i < this.letras.length; i++) {
				Vida.Pieza p = this.letras[i];
				if (p.viva()) {
					Adorno.Letrero l = (Adorno.Letrero) p.entidad;
					l.setText(Globo.cifra(que, i == 0));
					l.setTransformation(this.tamano());
				}
			}
		}
		if (monedas == 0) {
			if (this.cifras != null) {
				this.cifras.discard();
				this.cifras = null;
			}
			return;
		}
		if (this.cifras == null || this.cifras.isRemoved()) {
			Vec3 p = this.sitio.en(this.ledLado, LED_ALTO, LED_SALE + 1);
			this.cifras = new FigurasBedrock.Ancla(this.nivel, "cifras").con("talla", EN_BEDROCK).con("monedas", monedas).poner(p.x, p.y - 0.17 * EN_BEDROCK, p.z);
		}
		this.cifras.con("monedas", monedas);
	}

	static MutableComponent luz(String texto, int color) {
		return Component.literal(texto).withColor(color);
	}

	// --- Las piezas que se mueven ------------------------------------------------------------------------------------------

	/** Una pieza suelta, que se mueve con {@link Puesto#mover}. Su sitio es el centro de la máquina: las posturas cuentan desde ahí. */
	Vida.Pieza suelta(String modelo, Puesto.Forma forma) {
		return this.sitio.pieza(this.nivel, modelo, this.sitio.en(0, 24, 0), MEDIDA, Puesto.PLENA, 0.5F, forma);
	}

	/** La mitad de lo que ocupan, en bloques. */
	static final float MEDIDA = 3;

	/** @param lado en puntos, igual que los demás @param escala 1: lo que mide en puntos, igual que en herramientas/esculpir_recreativas.py */
	Transformation en(double lado, double alto, double delante, double gira, double escala) {
		return this.sitio.postura(MEDIDA, lado, alto - 24, delante, 0, 0, gira, escala * TALLA);
	}

	// --- Lo que salta ------------------------------------------------------------------------------------------------------

	public void pagar(UUID quien, int cuantas) {
		Lluvia.pagar(this.nivel, this.monedas, quien, cuantas);
	}

	public void dar(UUID quien, int cuantas) {
		Lluvia.ganar(this.nivel, this.monedas, quien, cuantas, null, (int) (14 * TALLA));
	}

	public void chispas(Vec3 p, int cuantas) {
		this.saltan(ParticleTypes.FIREWORK, p, cuantas, 0.12, 0.12);
	}

	void saltan(ParticleOptions que, Vec3 p, int cuantas, double lejos, double deprisa) {
		this.nivel.sendParticles(que, p.x, p.y, p.z, cuantas, lejos, lejos, lejos * 0.5, deprisa);
	}

	// --- Dónde está ----------------------------------------------------------------------------------------------------------

	/** Hacia dónde mira: los carteles que salen delante miran igual. */
	public float rumbo() {
		return this.sitio.giro();
	}

	/** Delante del escaparate, para los sonidos. */
	public Vec3 delante() {
		return this.sitio.en(0, 24, 8);
	}

	/** Encima del rótulo, donde se celebran los grandes premios. */
	public Vec3 encima() {
		return this.sitio.en(0, 62, 12);
	}

	/** Donde se ve lo que cuesta. */
	public Vec3 junto() {
		return this.sitio.en(14, 16, 9);
	}

	public boolean es(int x, int y, int z) {
		return this.sitio.es(x, y, z, ANCHO, FONDO, ALTO);
	}

	/** El último clic en un juego del Casino, mientras se atiende: quién y en qué punto. En una pantalla táctil no se sabe adónde mira, pero sí qué toca. */
	private static UUID quienToca;
	private static Vec3 dondeToca = Vec3.ZERO;

	public static void toca(ServerPlayer j, Vec3 donde) {
		quienToca = j.getUUID();
		dondeToca = donde;
	}

	/** El punto al que apunta o que toca, en el plano que hay a esa distancia: lado y alto, en puntos. Null si no mira a la máquina. */
	double[] senala(ServerPlayer j, double delante) {
		if (!Adorno.esBedrock(j)) {
			return this.sitio.apunta(j, delante);
		}
		return j.getUUID().equals(quienToca) ? this.sitio.apunta(j.getEyePosition(), dondeToca.subtract(j.getEyePosition()), delante) : null;
	}

	/** @param y la altura del bloque que toca */
	public boolean tabla(ServerPlayer j, int y) {
		return this.sitio.placa(j, y, PLACA);
	}
}
