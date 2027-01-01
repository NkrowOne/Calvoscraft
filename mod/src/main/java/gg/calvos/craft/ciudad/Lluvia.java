package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.function.IntFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Brightness;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * El dinero de las tragaperras: las monedas que entran al pagar y las que caen al ganar, botan en el suelo y van hasta quien ha jugado. Los premios en objetos caen igual.
 * Las piezas solo existen mientras se mueven. En Bedrock es una sola figura que hace estas mismas cuentas: ver «lluvia» en herramientas/generar_bedrock.py.
 */
final class Lluvia {
	/** Las que caen como mucho. */
	static final int TOPE = 28;
	private static final int PASO = 2, LLEGA = 3;
	private static final float PUNTO = 1 / 16F;
	/** Al pagar: cada cuántos tics sale una moneda, lo que tarda y lo que sube por el camino. */
	private static final float CADA_PAGO = 4, PAGO = 9, SUBE_PAGO = 7;
	/** De dónde sale y dónde entra, en puntos de la máquina: a la derecha de quien juega, alto y hacia él. */
	private static final float[] MANO = {5, 19, 34}, RANURA = {7, 17.6F, 14.4F};
	/** Al ganar: cada cuántos tics sale una, lo que tardan la caída, el bote y la recogida, y la altura del salto y la del bote. */
	private static final float CADA = 1.25F, CAE = 10, BOTA = 6, ESPERA = 6, RECOGE = 7, SALTO = 12, BOTE = 3.4F;
	/** De qué altura salen, desde dónde y hasta dónde llegan hacia quien juega, y lo que se abren. */
	private static final float[] SALE = {14, 13.5F}, LLEGAN = {19, 11}, ABREN = {9, 27};
	/** A dónde van, si no se sabe dónde está quien ha ganado. */
	private static final float[] DESTINO = {0, 18, 40};
	private static final float SUELO = 0.7F, MONEDA = 0.42F, OBJETO = 0.42F;
	private static final Brightness LUZ = new Brightness(15, 15);

	private static final List<Lluvia> TODAS = new ArrayList<>();

	private final Fuente maquina;
	private final UUID quien;
	private final boolean entra;
	private final List<Adorno.Figura> piezas = new ArrayList<>();
	private final FigurasBedrock.Ancla enBedrock;
	private final Vec3 sitio;
	private final float escala;
	/** De dónde salen las que entran. */
	private final float[] mano;
	/** De qué altura salen las que caen, en puntos. */
	private final float sale;
	private int t;

	/** De dónde salen y adónde entran. */
	interface Fuente {
		/** En bloques, delante de ella. */
		Vec3 frente(double alto, double delante);

		Quaternionf frente();

		float giro();
	}

	/** @param objeto lo que cae, o null si son monedas */
	private Lluvia(ServerLevel nivel, Fuente maquina, UUID quien, int cuantas, boolean entra, ItemStack objeto, int sale) {
		this.maquina = maquina;
		this.quien = quien;
		this.entra = entra;
		this.sale = sale;
		this.sitio = maquina.frente(0, 0);
		this.escala = objeto == null ? MONEDA : OBJETO;
		this.mano = entra ? this.donde(MANO) : null;
		for (int k = 0; k < cuantas; k++) {
			Adorno.Figura f = new Adorno.Figura(nivel, "suerte/moneda", Adorno::conGraficos);
			if (objeto != null) {
				f.setItemStack(objeto.copyWithCount(1));
			}
			f.setTransformation(this.forma(k, 0));
			f.setBrightnessOverride(LUZ);
			f.setViewRange(0.5F);
			f.setWidth(8);
			f.setHeight(4);
			f.setPos(this.sitio);
			Vida.pasajera(nivel, f);
			this.piezas.add(f);
		}
		this.enBedrock = objeto != null ? null : new FigurasBedrock.Ancla(nivel, "lluvia").con("giro", maquina.giro()).con("cuantas", cuantas).con("entra", entra ? 1 : 0).con("sale", sale)
			.poner(this.sitio.x, this.sitio.y, this.sitio.z);
		TODAS.add(this);
	}

	/** Las monedas que mete quien juega. */
	static void pagar(ServerLevel nivel, Fuente m, UUID quien, int cuantas) {
		new Lluvia(nivel, m, quien, cuantas, true, null, (int) SALE[0]);
	}

	static void ganar(ServerLevel nivel, Fuente m, UUID quien, int cuantas, ItemStack objeto) {
		ganar(nivel, m, quien, cuantas, objeto, (int) SALE[0]);
	}

	/** @param sale de qué altura, en puntos: 63 como mucho */
	static void ganar(ServerLevel nivel, Fuente m, UUID quien, int cuantas, ItemStack objeto, int sale) {
		new Lluvia(nivel, m, quien, Math.min(TOPE, cuantas), false, objeto, sale);
	}

	static void tick() {
		for (Iterator<Lluvia> i = TODAS.iterator(); i.hasNext(); ) {
			Lluvia l = i.next();
			if (l.t > l.dura()) {
				l.piezas.forEach(Adorno.Figura::discard);
				if (l.enBedrock != null) {
					l.enBedrock.discard();
				}
				i.remove();
			} else {
				l.avanzar();
			}
		}
	}

	private float dura() {
		int n = this.piezas.size();
		return this.entra ? CADA_PAGO * n + PAGO : this.recogida(n - 1) + RECOGE + LLEGA;
	}

	/** Cuándo se va esa hacia quien ha ganado: cuando ya han caído las demás, y en fila. */
	private float recogida(int k) {
		return CADA * this.piezas.size() + CAE + BOTA + ESPERA + k * 0.6F;
	}

	private void avanzar() {
		int n = this.t++;
		for (int k = 0; k < this.piezas.size(); k++) {
			if (n % PASO == 0) {
				this.piezas.get(k).mover(this.forma(k, n + LLEGA), LLEGA);
			}
			if (this.entra) {
				if (n == Math.round(k * CADA_PAGO + PAGO) - 1) {
					this.sonar("moneda", 0.8F, 1 + 0.12F * k, SoundEvents.CHAIN_PLACE);
				}
			} else {
				if (k % 2 == 0 && n == Math.round(k * CADA + CAE)) {
					this.sonar("cae", 0.4F, 0.88F + 0.05F * (k * 5 % 7), SoundEvents.CHAIN_HIT);
				}
				if (k % 2 == 0 && n == Math.round(this.recogida(k) + RECOGE)) {
					this.sonar("recoge", 0.35F, Math.min(1.9F, 1 + 0.045F * k), SoundEvents.EXPERIENCE_ORB_PICKUP);
				}
			}
		}
	}

	private void sonar(String cual, float volumen, float tono, SoundEvent siNo) {
		SonidoSuerte.sonar(this.sitio.add(0, 1, 0), this.quien, cual, volumen, tono, siNo);
	}

	/** El pecho de quien juega, en puntos de la máquina, si sigue cerca. */
	private float[] donde(float[] siNo) {
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(this.quien);
		if (j == null || j.level() != CalvosCraft.servidor().overworld() || j.position().distanceTo(this.sitio) > 8) {
			return siNo;
		}
		Vector3f d = this.maquina.frente().conjugate().transform(j.position().add(0, 1, 0).subtract(this.sitio).toVector3f());
		return new float[] {d.x / PUNTO, d.y / PUNTO, d.z / PUNTO};
	}

	private static float entre(float v) {
		return Math.clamp(v, 0, 1);
	}

	/** Un número de 0 a 1 que parece al azar y es siempre el mismo para cada una. */
	private static float suelto(int k, float paso) {
		return (k * paso + 0.31F) % 1;
	}

	private Transformation forma(int k, float tic) {
		float lado, alto, delante, x, y, escala;
		if (this.entra) {
			float s = tic - k * CADA_PAGO, n = entre(s / PAGO);
			lado = this.mano[0] + (RANURA[0] - this.mano[0]) * n;
			alto = this.mano[1] + (RANURA[1] - this.mano[1]) * n + 4 * SUBE_PAGO * n * (1 - n);
			delante = this.mano[2] + (RANURA[2] - this.mano[2]) * n;
			x = 360 * n;
			y = 90 * n;
			escala = s <= 0 ? 0 : Math.min(entre(s / 5), entre((1 - n) * 5));
		} else {
			float s = tic - k * CADA, a = entre(s / CAE), b = entre((s - CAE) / BOTA), h = entre(s / (CAE + BOTA)), c = entre((tic - this.recogida(k)) / RECOGE);
			float l = (suelto(k, 0.618F) - 0.5F);
			lado = l * (ABREN[0] + (ABREN[1] - ABREN[0]) * h);
			alto = this.sale * (1 - a) + 4 * SALTO * a * (1 - a) + 4 * BOTE * b * (1 - b) + SUELO;
			delante = SALE[1] + (LLEGAN[0] + LLEGAN[1] * suelto(k, 0.7549F) - SALE[1]) * h;
			x = 90 + 540 * (h - 1);
			y = suelto(k, 0.27F) * 360 + 200 * c;
			escala = s <= 0 ? 0 : Math.min(entre(s / 2), entre((1 - c) * 3));
			if (c > 0) {
				float[] d = this.donde(DESTINO);
				lado += (d[0] - lado) * c * c;
				alto += (d[1] - alto) * c * c + 4 * 3 * c * (1 - c);
				delante += (d[2] - delante) * c * c;
			}
		}
		Quaternionf giro = this.maquina.frente();
		Vector3f p = giro.transform(new Vector3f(lado * PUNTO, alto * PUNTO, delante * PUNTO));
		float r = (float) (Math.PI / 180);
		return Adorno.forma(p.x, p.y, p.z, giro.rotateY(y * r).rotateX(x * r), Math.max(0.001F, this.escala * escala));
	}
}
