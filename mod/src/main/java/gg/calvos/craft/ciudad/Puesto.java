package gg.calvos.craft.ciudad;

import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * El sitio de una máquina del Casino, hacia dónde mira y cuánto se agranda, y lo que hace falta para poner allí sus piezas.
 * Todo se mide en puntos de la máquina, los mismos de herramientas/esculpir_maquinas.py. De frente a ella: lado, a la derecha de quien mira; delante, hacia quien mira.
 *
 * @param talla lo que mide un punto de la máquina, en dieciseisavos de bloque
 * @param cabe lo que está reducida la máquina en sus modelos, que no pueden pasar de tres bloques
 */
record Puesto(double x, double y, double z, float giro, float talla, float cabe) implements Lluvia.Fuente {
	static final Brightness PLENA = new Brightness(15, 15);
	/** Cada cuántos tics se manda una postura y cuánto tarda en llegar: se pisan, y así el movimiento no va a tirones. */
	static final int PASO = 2, LLEGA = 3;

	interface Forma {
		Transformation en(float medio);
	}

	static Puesto de(JsonObject o, float talla, float cabe) {
		return new Puesto(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(), o.get("giro").getAsFloat(), talla, cabe);
	}

	/** El mismo sitio, pero medido en puntos de dieciseisavo y adelantado: el de las monedas, que cuentan desde una tragaperras. */
	Puesto monedas(double delante) {
		Vec3 p = this.en(0, 0, delante);
		return new Puesto(p.x, this.y, p.z, this.giro, 1, 1);
	}

	/** En puntos. */
	Vec3 en(double lado, double alto, double delante) {
		Vec3 d = this.hacia(lado, alto, delante);
		return new Vec3(this.x + d.x, this.y + d.y, this.z + d.z);
	}

	/** Lo que hay que moverse para ir tanto de lado, hacia arriba y hacia delante. */
	Vec3 hacia(double lado, double alto, double delante) {
		double g = Math.toRadians(-this.giro), p = this.talla / 16;
		return new Vec3((lado * Math.cos(g) + delante * Math.sin(g)) * p, alto * p, (delante * Math.cos(g) - lado * Math.sin(g)) * p);
	}

	@Override
	public Quaternionf frente() {
		return new Quaternionf().rotateY((float) Math.toRadians(-this.giro));
	}

	/** En bloques. */
	@Override
	public Vec3 frente(double alto, double delante) {
		return this.en(0, alto * 16 / this.talla, delante * 16 / this.talla);
	}

	/** Lo que hay que agrandar sus modelos. */
	float escala() {
		return this.talla / this.cabe;
	}

	// --- Las piezas ----------------------------------------------------------------------------------------------

	/** @param medio la mitad de lo que ocupa, en bloques: fuera de ahí el cliente no la dibuja */
	Vida.Pieza pieza(ServerLevel nivel, String modelo, Vec3 p, float medio, Brightness luz, float lejos, Forma forma) {
		return Vida.poner(p.x, p.y - medio, p.z, () -> figura(nivel, modelo, medio, luz, lejos, forma.en(medio)));
	}

	static Adorno.Figura figura(ServerLevel nivel, String modelo, float medio, Brightness luz, float lejos, Transformation forma) {
		Adorno.Figura f = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
		f.setTransformation(forma);
		f.setBrightnessOverride(luz);
		f.setViewRange(lejos);
		f.setWidth(2 * medio * 1.42F);
		f.setHeight(2 * medio);
		return f;
	}

	/** El cuerpo, que no se mueve; también para Bedrock. @param lejos hasta dónde se dibuja, en tramos de 64 bloques: lo que mide la sala en la que está */
	void cuerpo(ServerLevel nivel, String modelo, float lejos) {
		this.quieta(nivel, modelo, 24 / this.cabe, this.escala(), lejos);
	}

	/** Una pieza que no se mueve, en el centro de la máquina. @param alto el de su centro, en puntos @param escala en bloques, lo que miden 16 puntos de su modelo */
	void quieta(ServerLevel nivel, String modelo, double alto, float escala, float lejos) {
		Vec3 p = this.en(0, alto, 0);
		Vida.poner(p.x, p.y, p.z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(modelo)).con("giro", this.giro));
		this.pieza(nivel, modelo, p, 1.5F * escala, PLENA, lejos, medio -> Adorno.forma(0, medio, 0, this.frente(), escala));
	}

	/** Una postura de una pieza: girada en grados alrededor de su centro y movida en puntos de la máquina. */
	Transformation postura(float medio, double lado, double alto, double delante, double gx, double gy, double gz, double escala) {
		Vec3 d = this.hacia(lado, alto, delante);
		float r = (float) (Math.PI / 180);
		return Adorno.forma((float) d.x, medio + (float) d.y, (float) d.z, this.frente().rotateY((float) gy * r).rotateX((float) gx * r).rotateZ((float) gz * r), (float) Math.max(0.001, escala));
	}

	static void mover(Vida.Pieza p, Transformation forma, int tics) {
		if (p.viva()) {
			((Adorno.Figura) p.entidad).mover(forma, tics);
		}
	}

	static void decir(Vida.Pieza p, String propiedad, float valor) {
		if (p.viva()) {
			((FigurasBedrock.Ancla) p.entidad).con(propiedad, valor);
		}
	}

	// --- Dónde se toca ---------------------------------------------------------------------------------------------

	/** Si ese bloque es suyo. */
	boolean es(int x, int y, int z, double ancho, double fondo, double alto) {
		double g = Math.toRadians(-this.giro), dx = x + 0.5 - this.x, dz = z + 0.5 - this.z;
		return y >= this.y - 0.1 && y < this.y + alto && Math.abs(dx * Math.cos(g) - dz * Math.sin(g)) <= ancho / 2 + 0.1 && Math.abs(dx * Math.sin(g) + dz * Math.cos(g)) <= fondo / 2 + 0.1;
	}

	/** El punto de la máquina al que apunta, en el plano que hay a esa distancia por delante de su centro: lado y alto, en puntos. En una pantalla táctil no se sabe: null. */
	double[] apunta(ServerPlayer j, double delante) {
		return Adorno.esBedrock(j) ? null : this.apunta(j.getEyePosition(), j.getLookAngle(), delante);
	}

	/** Lo mismo, desde esos ojos y hacia allí. */
	double[] apunta(Vec3 ojos, Vec3 hacia, double delante) {
		Quaternionf vuelve = this.frente().conjugate();
		Vector3f ojo = vuelve.transform(ojos.subtract(this.x, this.y, this.z).toVector3f()).mul(16 / this.talla), mira = vuelve.transform(hacia.normalize().toVector3f());
		if (mira.z >= -0.05F) {
			return null;
		}
		float t = ((float) delante - ojo.z) / mira.z;
		return new double[] {ojo.x + mira.x * t, ojo.y + mira.y * t};
	}

	/** Si toca la placa de los premios: apuntando a ella o, si no se sabe adónde apunta, en su bloque de abajo. @param bloque la altura del que toca @param placa de dónde a dónde llega, en puntos: lados, alturas y lo que sobresale */
	boolean placa(ServerPlayer j, int bloque, float[] placa) {
		double[] p = this.apunta(j, placa[4]);
		return p == null ? bloque < this.y + 0.9 : p[0] > placa[0] && p[0] < placa[1] && p[1] > placa[2] && p[1] < placa[3];
	}
}
