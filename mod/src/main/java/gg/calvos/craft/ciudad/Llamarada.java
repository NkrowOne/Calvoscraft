package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** El fuego que sale de golpe por un punto de la sartén y se vuelve a meter. */
public final class Llamarada {
	/** Lo que se ve, en tics, y lo que tarda en salir y en meterse. */
	public static final int DURA = 16;
	private static final int SALE = 2, ENTRA = 4;
	private static final float ESCALA = 1.5F;
	private static final String[] FASES = {"juego/llamarada_a", "juego/llamarada_b"};

	private final Adorno.Figura[] figuras = new Adorno.Figura[2];
	private final FigurasBedrock.Ancla deBedrock;
	private final float giro;
	private int t;

	public Llamarada(ServerLevel nivel, double x, double y, double z, float giro) {
		this.giro = giro;
		for (int i = 0; i < 2; i++) {
			Adorno.Figura f = new Adorno.Figura(nivel, FASES[i], Adorno::conGraficos);
			f.setPos(x, y, z);
			f.setBrightnessOverride(new Brightness(15, 15));
			f.setViewRange(4);
			this.figuras[i] = f;
			this.medir(i, 0, 0);
			nivel.addFreshEntity(f);
		}
		this.deBedrock = new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(FASES[0])).con("giro", giro).poner(x, y + 1.5 * ESCALA, z);
	}

	private void medir(int i, float cuanto, int tics) {
		float alto = Math.max(0.01F, cuanto) * ESCALA, ancho = Math.max(0.01F, Math.min(1, cuanto * 1.4F)) * ESCALA;
		this.figuras[i].mover(new Transformation(new Vector3f(0, alto * 1.5F, 0), new Quaternionf().rotationY((float) Math.toRadians(-this.giro)), new Vector3f(ancho, alto, ancho), new Quaternionf()), tics);
	}

	/** @return si ha terminado */
	public boolean tick() {
		this.t++;
		boolean entra = this.t > DURA - ENTRA;
		int fase = this.t / 3 % 2;
		// Una crece mientras la otra se encoge: así no hay ningún salto.
		if (this.t == 1) {
			this.medir(0, 1, SALE);
		} else if (this.t == DURA - ENTRA + 1) {
			this.medir(0, 0, ENTRA);
			this.medir(1, 0, ENTRA);
		} else if (!entra && this.t % 3 == 0) {
			this.medir(fase, 1, 2);
			this.medir(1 - fase, 0.7F, 2);
		}
		if (this.t % 3 == 0) {
			this.deBedrock.con("cual", FigurasBedrock.obra(FASES[fase]));
		}
		return this.t >= DURA;
	}

	public void quitar() {
		for (Adorno.Figura f : this.figuras) {
			f.remove(Entity.RemovalReason.DISCARDED);
		}
		this.deBedrock.remove(Entity.RemovalReason.DISCARDED);
	}
}
