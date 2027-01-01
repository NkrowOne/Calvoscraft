package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que se ve de La Torre: ocho plantas con tres cofres en cada una. En dos hay una esmeralda; en el otro, un creeper.
 * Las reglas y los premios están en {@link gg.calvos.craft.juego.Torre}. En Bedrock lo dibuja el propio juego: ver «torre» en herramientas/bedrock_maquinas.py.
 */
public final class MaquinaTorre extends Recreativa {
	public static final int PLANTAS = 8, COFRES = 3;
	/** Los cofres, en puntos: dónde empiezan por la izquierda y por abajo, lo que mide cada uno y dónde queda su cara. */
	static final float IZQUIERDA = -14.6F, ABAJO = 15.6F, ANCHO_COFRE = 7.2F, ALTO_PLANTA = 4.1F, CARA = 4.2F;
	/** Lo que se adelantan sobre los cofres cerrados lo que había dentro y el marco de la planta. */
	private static final float DENTRO = -1.5F, MARCO = -1.2F;
	/** Por encima de esta altura, en puntos, se tocan los cofres; por debajo, el botón de cobrar. */
	private static final float COBRA = 14.6F;
	/** Lo que tarda en verse un cofre abierto. */
	private static final int ABRE = 3;
	private static final Brightness APAGADO = new Brightness(6, 6);

	private static final List<MaquinaTorre> TODAS = new ArrayList<>();

	/** Lo que hay en cada cofre: nada mientras esté cerrado. */
	public enum Cofre {
		CERRADO, ESMERALDA, CREEPER
	}

	private final Cofre[][] cofres = new Cofre[PLANTAS][COFRES];
	private final Adorno.Figura[][] abiertos = new Adorno.Figura[PLANTAS][COFRES];
	private final Vida.Pieza marco, enBedrock;
	/** La planta en la que se está, o -1 si no juega nadie. */
	private int planta = -1;
	private int t;

	private MaquinaTorre(ServerLevel nivel, Puesto sitio) {
		super(nivel, sitio, "casino/torre", -4.1F, 44);
		for (Cofre[] fila : this.cofres) {
			Arrays.fill(fila, Cofre.CERRADO);
		}
		this.marco = this.suelta("casino/torre_planta", medio -> this.luce());
		Vec3 p = sitio.en(0, 24, 0);
		this.enBedrock = Vida.poner(p.x, p.y, p.z, () -> this.contar(new FigurasBedrock.Ancla(nivel, "torre").con("giro", sitio.giro())));
		this.descansa();
	}

	static void preparar(ServerLevel nivel) {
		preparar(nivel, "torres", TODAS, MaquinaTorre::new);
	}

	public static List<MaquinaTorre> todas() {
		return TODAS;
	}

	// --- Lo que se ve ----------------------------------------------------------------------------------------------------

	private static double lado(double cofre) {
		return IZQUIERDA + ANCHO_COFRE * (cofre + 0.5);
	}

	private static double alto(int planta) {
		return ABAJO + ALTO_PLANTA * (planta + 0.5);
	}

	/** Los dibujos sueltos están reducidos igual que la máquina. */
	private Transformation cartel(double cofre, int planta, double delante, double escala) {
		return this.en(lado(cofre), alto(planta), CARA + delante, 0, escala / CABE);
	}

	private Transformation luce() {
		return this.cartel(1, Math.max(0, this.planta), MARCO, this.planta < 0 ? 0 : 1);
	}

	/** Cada planta va en un número: una cifra en base tres por cofre. */
	private FigurasBedrock.Ancla contar(FigurasBedrock.Ancla a) {
		for (int f = 0; f < PLANTAS; f++) {
			int n = 0;
			for (int c = COFRES - 1; c >= 0; c--) {
				n = n * 3 + this.cofres[f][c].ordinal();
			}
			a.con("f" + f, n);
		}
		return a.con("planta", this.planta + 1);
	}

	private void contar() {
		if (this.enBedrock.viva()) {
			this.contar((FigurasBedrock.Ancla) this.enBedrock.entidad);
		}
	}

	/** Empieza una partida: los cofres, cerrados, y la primera planta, encendida. */
	public void empieza() {
		this.cerrar();
		this.sube(0, 0);
	}

	/** Enciende esa planta. @param monedas lo que se lleva ganado, o 0 si aún no hay nada que cobrar */
	public void sube(int planta, int monedas) {
		this.planta = planta;
		Puesto.mover(this.marco, this.luce(), planta == 0 ? 0 : Puesto.LLEGA);
		this.escribir(monedas == 0 ? luz("¡Elige!", BLANCO) : luz("Cobra ", VERDE).append(luz(String.valueOf(monedas), ORO)), monedas);
		this.contar();
	}

	/** Enseña lo que había en un cofre. @param elegido si es el que ha abierto quien juega; los demás se ven más apagados */
	public void abre(int planta, int cofre, Cofre que, boolean elegido) {
		this.cofres[planta][cofre] = que;
		Adorno.Figura f = Puesto.figura(this.nivel, que == Cofre.CREEPER ? "casino/torre_no" : "casino/torre_si", MEDIDA, elegido ? Puesto.PLENA : APAGADO, 0.5F, this.cartel(cofre, planta, DENTRO, elegido ? 0.5 : 1));
		Vec3 p = this.sitio.en(0, 24, 0);
		f.setPos(p.x, p.y - MEDIDA, p.z);
		Vida.pasajera(this.nivel, f);
		this.abiertos[planta][cofre] = f;
		this.contar();
	}

	/** Acaba la partida: se apaga la planta y se lee el resultado. */
	public void acaba(String que, boolean gana, int monedas) {
		this.planta = -1;
		Puesto.mover(this.marco, this.luce(), 0);
		this.escribir(luz(que, gana ? VERDE : ROJO).append(monedas > 0 ? luz(" +" + monedas, ORO) : luz("", ORO)), monedas);
		this.contar();
	}

	/** Cierra los cofres. */
	public void cerrar() {
		for (int f = 0; f < PLANTAS; f++) {
			for (int c = 0; c < COFRES; c++) {
				this.cofres[f][c] = Cofre.CERRADO;
				if (this.abiertos[f][c] != null) {
					this.abiertos[f][c].discard();
					this.abiertos[f][c] = null;
				}
			}
		}
		this.contar();
	}

	public void descansa() {
		this.escribir(luz("¡Sube!", VERDE), 0);
	}

	/** Lo que se acaba de abrir crece hasta su tamaño. */
	public void tick() {
		if (++this.t % Puesto.PASO != 0) {
			return;
		}
		for (int f = 0; f < PLANTAS; f++) {
			for (int c = 0; c < COFRES; c++) {
				if (this.abiertos[f][c] != null && this.abiertos[f][c].tickCount > 1) {
					this.abiertos[f][c].mover(this.cartel(c, f, DENTRO, 1), ABRE);
				}
			}
		}
	}

	/** Lo que salta al abrir ese cofre. */
	public void salta(int planta, int cofre, boolean creeper) {
		Vec3 p = this.cofre(planta, cofre);
		if (creeper) {
			this.saltan(ParticleTypes.EXPLOSION, p, 1, 0, 0);
			this.saltan(ParticleTypes.LARGE_SMOKE, p, 8, 0.15, 0.02);
		} else {
			this.saltan(ParticleTypes.HAPPY_VILLAGER, p, 6, 0.14, 0);
		}
	}

	// --- Dónde se toca -----------------------------------------------------------------------------------------------------

	/** Lo que se toca: un cofre o, si no, el botón de cobrar. */
	public record Toque(int planta, int cofre) {
		public boolean cobra() {
			return this.planta < 0;
		}
	}

	/** Adónde apunta. Null si no es ni un cofre ni el botón. */
	public Toque toca(ServerPlayer j) {
		double[] p = this.senala(j, CARA - 1.8);
		if (p == null) {
			return null;
		}
		if (p[1] < COBRA) {
			return new Toque(-1, -1);
		}
		int planta = (int) Math.floor((p[1] - ABAJO) / ALTO_PLANTA), cofre = (int) Math.floor((p[0] - IZQUIERDA) / ANCHO_COFRE);
		return planta >= 0 && planta < PLANTAS && cofre >= 0 && cofre < COFRES ? new Toque(planta, cofre) : null;
	}

	/** El de lo que se gana, sobre el nombre: delante de los cofres taparía lo que había en ellos. */
	public Vec3 letrero() {
		return this.sitio.en(0, 43, 9);
	}

	/** Delante de ese cofre. */
	public Vec3 cofre(int planta, int cofre) {
		return this.sitio.en(lado(cofre), alto(planta), CARA + 1);
	}
}
