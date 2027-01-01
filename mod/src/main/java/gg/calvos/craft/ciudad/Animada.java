package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.red.EsqueletoPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;

/**
 * Una criatura con {@link Esqueleto} en el mundo, para los de Java: una entidad por pieza.
 * A quien tiene el modpack solo se le dice qué hace, y su juego la mueve en cada fotograma. Si cerca hay alguien sin él, las posturas las calcula el servidor diez veces por segundo.
 */
public final class Animada {
	private static final int CADA = 2, SUAVE = 3;
	/** Hasta dónde se calculan las posturas para quien no tiene el modpack: 16 veces lo que mide la criatura y, como poco, esto. Más lejos no se distingue si mueve los brazos. */
	private static final double CERCA = 48;

	private final Esqueleto esqueleto;
	private final Esqueleto.Viva viva;
	private final List<Adorno.Figura> piezas = new ArrayList<>();
	private final int[] ids;
	private final float[] valores;
	private double x, y, z, antesX, antesY, antesZ;
	private float giro, antesGiro;
	private int gesto = -1, vez, suma = -1, sumas, t, calculada;
	private float va, ritmo = 1;
	private Entity mira;
	private boolean nueva, hayOtros;

	/** @param ve qué jugadores de Java */
	Animada(ServerLevel nivel, String figura, Predicate<ServerPlayer> ve, double x, double y, double z, float giro) {
		this.esqueleto = Esqueleto.de(figura);
		this.viva = this.esqueleto.new Viva();
		this.valores = new float[this.esqueleto.valores()];
		this.ids = new int[this.esqueleto.piezas()];
		for (int i = 0; i < this.ids.length; i++) {
			boolean ultima = i == this.ids.length - 1;
			Adorno.Figura f = new Adorno.Figura(nivel, this.esqueleto.modelo(i), ve) {
				@Override
				public void startSeenByPlayer(ServerPlayer j) {
					super.startSeenByPlayer(j);
					if (ultima && ve.test(j)) {
						if (tiene(j)) {
							ServerPlayNetworking.send(j, Animada.this.estado());
						} else {
							Animada.this.hayOtros = true;
						}
					}
				}
			};
			f.setPosRotInterpolationDuration(SUAVE);
			f.setViewRange(5);
			// Lo que llega a ocupar con el arma estirada: si no cae en la pantalla, no se dibuja ni se calcula.
			f.setWidth(this.esqueleto.ancho * 4.5F);
			f.setHeight(this.esqueleto.alto * 1.7F);
			this.piezas.add(f);
			this.ids[i] = f.getId();
		}
		this.llevar(x, y, z, giro);
		this.antesX = x;
		this.antesY = y;
		this.antesZ = z;
		this.antesGiro = giro;
		this.colocar();
		this.viva.avanza(0);
		this.posar(0);
	}

	private static boolean tiene(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, EsqueletoPayload.TYPE);
	}

	private EsqueletoPayload estado() {
		return new EsqueletoPayload(this.esqueleto.nombre, this.ids, this.gesto, this.vez, this.va, this.ritmo, this.mira == null ? -1 : this.mira.getId(), this.suma, this.sumas, this.valores.clone());
	}

	List<? extends Entity> entidades() {
		return this.piezas;
	}

	public Esqueleto esqueleto() {
		return this.esqueleto;
	}

	/** @param giro en grados, como el de un jugador */
	void llevar(double x, double y, double z, float giro) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.giro = giro;
	}

	/** Empieza a hacerlo, aunque ya lo estuviera haciendo. @param nombre nulo, nada @param ritmo 1, a su velocidad */
	void gesto(String nombre, float ritmo) {
		int cual = nombre == null ? -1 : this.esqueleto.gesto(nombre);
		if (cual < 0 && this.gesto < 0) {
			return;
		}
		this.gesto = cual;
		this.ritmo = ritmo;
		this.va = 0;
		this.vez++;
		this.nueva = true;
		this.viva.toca(cual, 0, ritmo);
	}

	/** Lo hace de forma que la marca caiga justo dentro de esos tics. */
	void gesto(String nombre, String marca, int tics) {
		this.gesto(nombre, this.esqueleto.marca(nombre, marca) * 20 / tics);
	}

	/** Un gesto corto que se añade a lo que haga, como encajar un golpe. */
	void suma(String nombre) {
		this.suma = this.esqueleto.gesto(nombre);
		this.sumas++;
		this.nueva = true;
		this.viva.suma(this.suma);
	}

	/** @param a a quién sigue con la cabeza, o nulo */
	void mirar(Entity a) {
		if (!Objects.equals(a, this.mira)) {
			this.mira = a;
			this.nueva = true;
		}
	}

	/** Cuántos grados a su izquierda tiene a quien mira. */
	float miraY() {
		return this.mira == null ? 0 : -Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(this.x - this.mira.getX(), this.mira.getZ() - this.z)) - this.giro);
	}

	/** Y cuántos por encima. */
	float miraX() {
		return this.mira == null ? 0 : (float) Math.toDegrees(Math.atan2(this.mira.getEyeY() - this.y - this.esqueleto.alto * 0.8, Math.hypot(this.mira.getX() - this.x, this.mira.getZ() - this.z)));
	}

	/** Algo que se gradúa de 0 a 1. */
	void valor(String nombre, float cuanto) {
		int i = this.esqueleto.valor(nombre);
		if (Math.abs(this.valores[i] - cuanto) > 1e-3) {
			this.valores[i] = cuanto;
			this.nueva = true;
		}
	}

	private void colocar() {
		for (Entity e : this.piezas) {
			e.setPos(this.x, this.y, this.z);
			e.setYRot(this.giro);
		}
	}

	/** Una vez por tic. */
	void tick() {
		this.t++;
		this.va += this.ritmo / 20;
		this.colocar();
		if (this.nueva) {
			this.nueva = false;
			EsqueletoPayload p = this.estado();
			for (ServerPlayer j : PlayerLookup.tracking(this.piezas.getLast())) {
				if (tiene(j)) {
					ServerPlayNetworking.send(j, p);
				}
			}
		}
		if (this.t % 10 == 0) {
			double cerca = Math.max(CERCA, this.esqueleto.alto * 16);
			this.hayOtros = PlayerLookup.tracking(this.piezas.getLast()).stream().anyMatch(j -> !tiene(j) && j.distanceToSqr(this.x, this.y, this.z) < cerca * cerca);
		}
		if (this.t % CADA == 0) {
			if (this.hayOtros) {
				this.calcular();
				this.posar(SUAVE);
			}
			this.antesX = this.x;
			this.antesY = this.y;
			this.antesZ = this.z;
			this.antesGiro = this.giro;
		}
	}

	private void calcular() {
		double dx = (this.x - this.antesX) * 20 / CADA, dz = (this.z - this.antesZ) * 20 / CADA, a = Math.toRadians(this.giro);
		this.viva.frente = (float) (-Math.sin(a) * dx + Math.cos(a) * dz);
		this.viva.lado = (float) (Math.cos(a) * dx + Math.sin(a) * dz);
		this.viva.sube = (float) (this.y - this.antesY) * 20 / CADA;
		this.viva.gira = -Mth.wrapDegrees(this.giro - this.antesGiro) * 20 / CADA;
		this.viva.miraY = this.miraY();
		this.viva.miraX = this.miraX();
		System.arraycopy(this.valores, 0, this.viva.valores, 0, this.valores.length);
		this.viva.avanza((this.t - this.calculada) / 20F);
		this.calculada = this.t;
	}

	private void posar(int tics) {
		for (int i = 0; i < this.ids.length; i++) {
			this.piezas.get(i).mover(new Transformation(this.viva.pieza(i, new Matrix4f())), tics);
		}
	}
}
