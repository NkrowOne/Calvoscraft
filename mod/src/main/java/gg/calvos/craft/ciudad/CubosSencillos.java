package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Ropa;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Los cubos de un teletransporte para quien juega sin el modpack o en Bedrock: los mismos colores y la misma espiral que cliente/Cubos, con menos piezas.
 * En Java son figuras de ocho cubos (herramientas/generar_cubos_viaje.py), cada una un trozo de la cinta; en Bedrock, una sola entidad que se mueve con su propio paquete (cubos_viaje() en generar_bedrock.py, que lee de aquí las medidas).
 */
final class CubosSencillos {
	/** Lo que tarda en soltarse de la cabeza a los pies, y lo que vuela cada trozo al salir y al llegar, en tics. */
	private static final int FRENTE = 11, VUELA = 13, CAE = 11;
	static final int SALIDA = FRENTE + VUELA + 2, LLEGADA = FRENTE + CAE + 2;
	/** La altura del primer trozo y lo que baja de uno a otro, y lo que se eleva cada uno, en bloques. */
	private static final float CABEZA = 1.85F, BAJA = 0.19F, ELEVA = 1.2F;
	/** Lo que gira cada trozo mientras vuela, y lo que se adelanta el siguiente, en grados. */
	private static final float GIRA = 344, ENROSCA = 17;
	/** Los sueltos de la espera: lo que giran en cada tic, lo que tardan en salir y cuándo sale el segundo grupo; al final se elevan o vuelven con el jugador. */
	private static final float RONDA = 4.5F;
	private static final int ASOMA = 16, SEGUNDO = 45, SE_VA = 10, VUELVE = 7;
	static final int CANCELACION = VUELVE + 1;
	/** En cuántos pasos se dibuja el vuelo de un trozo: entre uno y otro, el movimiento lo pone el ordenador de cada uno. */
	private static final int PASOS = 4;

	private final ServerLevel nivel;
	private final Vec3 p;
	private final Ropa ropa;
	private final Predicate<ServerPlayer> java;
	private final List<Adorno.Figura> tramos = new ArrayList<>(), sueltos = new ArrayList<>();
	private FigurasBedrock.Ancla bedrock;

	/** @param enJava si alguien los ve desde Java, y @param enBedrock si alguien los ve desde Bedrock: solo se crea lo que haga falta */
	CubosSencillos(ServerLevel nivel, Vec3 p, Ropa ropa, int fase, boolean enJava, boolean enBedrock, Predicate<ServerPlayer> ve) {
		this.nivel = nivel;
		this.p = p;
		this.ropa = ropa;
		this.java = enJava ? j -> Adorno.conGraficos(j) && ve.test(j) : null;
		if (enBedrock) {
			this.bedrock = new FigurasBedrock.Ancla(nivel, "cubos", ve).con("fase", fase);
			for (int z = 0; z < Ropa.ZONAS; z++) {
				int[] dos = ropa.principales(z);
				this.bedrock.con("c" + z * 2, dos[0]).con("c" + (z * 2 + 1), dos[1]);
			}
			this.bedrock.poner(p.x, p.y, p.z);
		}
	}

	void fase(int cual) {
		if (this.bedrock != null) {
			this.bedrock.con("fase", cual);
		}
	}

	// --- En Java -----------------------------------------------------------------------------------------------------

	private Adorno.Figura figura(String modelo, List<Integer> colores) {
		Adorno.Figura f = new Adorno.Figura(this.nivel, "viaje/" + modelo, this.java);
		ItemStack i = f.getItemStack().copy();
		i.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), colores));
		f.setItemStack(i);
		f.setViewRange(0.75F);
		f.setPos(this.p);
		return f;
	}

	/** @param t tics desde que empezó la espera, de 1 en adelante */
	void espera(int t) {
		if (this.java == null) {
			return;
		}
		for (int g = 0; g < 2; g++) {
			int edad = t - 1 - g * SEGUNDO;
			if (edad == 0) {
				List<Integer> colores = new ArrayList<>();
				for (int n = 0; n < 8; n++) {
					colores.add(this.ropa.color((n * 3 + g) % Ropa.ALTURAS, n + 8 * g, false));
				}
				Adorno.Figura f = this.figura("sueltos", colores);
				this.sueltos.add(f);
				f.mover(Adorno.forma(0, 0.3F, 0, giro(g * 23), 0.01F), 0);
				Vida.pasajera(this.nivel, f);
			} else if (edad == 1) {
				this.ronda(g, t + ASOMA, 0, 1, ASOMA);
			} else if (edad > ASOMA && (edad - 1 - ASOMA) % 20 == 0) {
				this.ronda(g, t + 20, 0, 1, 20);
			}
		}
	}

	private void ronda(int g, float t, float sube, float talla, int tics) {
		this.sueltos.get(g).mover(Adorno.forma(0, sube, 0, giro(t * RONDA + g * 23), talla), tics);
	}

	/** Los sueltos se van con los demás, o vuelven con quien se queda. @param t tics desde que empezó la fase */
	void recoge(int t, int espera, boolean vuelve) {
		for (int g = 0; g < this.sueltos.size() && t == 1; g++) {
			this.ronda(g, espera + 20, vuelve ? 0.6F : 1.5F, 0.01F, vuelve ? VUELVE : SE_VA);
		}
	}

	/** @param t tics desde que empezó la fase, de 1 en adelante: en el primero se ponen los trozos */
	void vuelo(int t, boolean llega) {
		if (this.java == null) {
			return;
		}
		if (this.tramos.isEmpty()) {
			for (int i = 0; i < Ropa.ALTURAS; i++) {
				List<Integer> colores = new ArrayList<>();
				for (int n = 0; n < 8; n++) {
					colores.add(this.ropa.color(i, n, i >= 2 && i < 6 && n % 3 == 1));
				}
				Adorno.Figura f = this.figura("tramo_" + i % 2, colores);
				this.tramos.add(f);
				f.mover(pose(i, llega ? 1 : 0, llega), 0);
				Vida.pasajera(this.nivel, f);
			}
			return;
		}
		int dura = llega ? CAE : VUELA;
		for (int i = 0; i < this.tramos.size(); i++) {
			int va = t - 2 - turno(i, llega);
			for (int k = 0; k < PASOS; k++) {
				int de = k * dura / PASOS, a = (k + 1) * dura / PASOS;
				if (va == de) {
					float u = (k + 1F) / PASOS;
					this.tramos.get(i).mover(pose(i, llega ? 1 - u : u, llega), a - de);
				}
			}
		}
	}

	private static int turno(int i, boolean llega) {
		return Math.round((llega ? Ropa.ALTURAS - 1 - i : i) * (float) FRENTE / (Ropa.ALTURAS - 1));
	}

	/** @param u de 0, en el cuerpo, a 1, arriba del todo */
	private static Transformation pose(int i, float u, boolean llega) {
		float grados = (llega ? -GIRA : GIRA) * u - ENROSCA * turno(i, llega);
		return Adorno.forma(0, CABEZA - BAJA * i + ELEVA * (float) Math.pow(u, 1.6), 0, giro(grados), Math.max(0.01F, suave(-0.15F, 0.3F, u) * (1 - suave(0.5F, 1, u))) * (u > 0 ? 1 : 0.5F));
	}

	private static Quaternionf giro(float grados) {
		return new Quaternionf().rotationY((float) Math.toRadians(-grados));
	}

	private static float suave(float de, float a, float x) {
		float k = Mth.clamp((x - de) / (a - de), 0, 1);
		return k * k * (3 - 2 * k);
	}

	void quitar() {
		this.tramos.forEach(Adorno.Figura::discard);
		this.sueltos.forEach(Adorno.Figura::discard);
		if (this.bedrock != null) {
			this.bedrock.discard();
		}
	}
}
