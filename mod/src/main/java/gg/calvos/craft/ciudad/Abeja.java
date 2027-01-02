package gg.calvos.craft.ciudad;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

/** La abeja gigante que da vueltas a la casita. De vez en cuando se detiene y saluda a quien tenga cerca. Su figura y sus movimientos salen de herramientas/criaturas/abeja.py. */
final class Abeja {
	/** Lo que avanza en un tic y, en el mismo tiempo, lo más que gira, en grados. */
	private static final double VUELA = 0.187;
	private static final float GIRA = 9;
	/** Desde el centro del cuerpo hasta las patas, en bloques. */
	private static final double PATAS = 1.875;
	/** Lo que sube y baja al dar la vuelta. */
	private static final double ONDEA = 0.7;
	private static final double SALUDA_A = 28;
	private static final int PARADA = 130;

	private final ServerLevel nivel;
	private final double x, y, z, radio, lejos;
	private final float vista;
	private Criatura figura;
	private double angulo, va = VUELA;
	private float giro;
	/** A quién saluda, mientras está parada. */
	private ServerPlayer amigo;
	private int cambia, saluda;

	/** @param y el centro de su cuerpo @param radio a qué distancia de ese sitio vuela @param lejos desde cuántos bloques se mueve @param vista hasta dónde se ve, en tramos de 64 bloques */
	Abeja(ServerLevel nivel, double x, double y, double z, double radio, double lejos, float vista) {
		this.nivel = nivel;
		this.x = x;
		this.y = y - PATAS;
		this.z = z;
		this.radio = radio;
		this.lejos = lejos;
		this.vista = vista;
	}

	/** Cada tic. */
	void tick(int t) {
		if (t % 20 == 0) {
			boolean hay = this.cerca(this.x, this.z, this.lejos) != null && this.nivel.isPositionEntityTicking(BlockPos.containing(this.x, this.y, this.z));
			if (this.figura != null && (!hay || !this.figura.viva())) {
				this.figura.quitar();
				this.figura = null;
			}
			if (hay && this.figura == null) {
				this.giro = this.rumbo();
				this.figura = new Criatura(this.nivel, "abeja", Vida.ETIQUETA, this.enX(), this.enY(), this.enZ(), this.giro).lejos(this.vista).sinFarola();
				this.seguir(t);
			}
		}
		if (this.figura == null) {
			return;
		}
		if (t >= this.cambia || this.amigo != null && (this.amigo.isRemoved() || this.amigo.level() != this.nivel)) {
			this.amigo = this.amigo == null ? this.cerca(this.enX(), this.enZ(), SALUDA_A) : null;
			if (this.amigo == null) {
				this.seguir(t);
			} else {
				this.cambia = t + PARADA;
				this.saluda = t + 40;
			}
			this.figura.mirar(this.amigo);
		}
		if (this.amigo != null && t == this.saluda) {
			this.figura.una("saluda", 1);
		}
		this.va += ((this.amigo == null ? VUELA : 0) - this.va) * 0.08;
		this.angulo = (this.angulo + this.va / this.radio) % Math.TAU;
		float quiere = this.amigo == null ? this.rumbo() : (float) Math.toDegrees(Math.atan2(this.enX() - this.amigo.getX(), this.amigo.getZ() - this.enZ()));
		this.giro = Mth.wrapDegrees(this.giro + Math.clamp(Mth.wrapDegrees(quiere - this.giro), -GIRA, GIRA));
		this.figura.llevar(this.enX(), this.enY(), this.enZ(), this.giro);
		this.figura.tick();
	}

	private void seguir(int t) {
		this.cambia = t + 300 + this.nivel.getRandom().nextInt(300);
	}

	private ServerPlayer cerca(double x, double z, double bloques) {
		ServerPlayer cual = null;
		double menor = bloques * bloques;
		for (ServerPlayer j : this.nivel.players()) {
			double d = Mth.square(j.getX() - x) + Mth.square(j.getZ() - z);
			if (d < menor) {
				menor = d;
				cual = j;
			}
		}
		return cual;
	}

	private double enX() {
		return this.x + this.radio * Math.sin(this.angulo);
	}

	private double enY() {
		return this.y + ONDEA * Math.sin(4 * this.angulo);
	}

	private double enZ() {
		return this.z - this.radio * Math.cos(this.angulo);
	}

	/** Hacia delante, por donde va la curva. */
	private float rumbo() {
		return (float) Math.toDegrees(Math.atan2(-Math.cos(this.angulo), Math.sin(this.angulo)));
	}
}
