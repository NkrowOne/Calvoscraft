package gg.calvos.craft.ciudad;

import gg.calvos.craft.juego.Concurso;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.joml.Quaternionf;

/** El cartel de «Obra de la semana», sobre la entrada de la parcela que ha ganado el concurso. Lo dibuja herramientas/generar_concurso.py. */
public final class Laureada {
	private static final String MODELO = "concurso/cartel";
	/** Lo que se amplía en Java; en Bedrock, el mismo número está en generar_bedrock.py. */
	private static final float TAMANO = 1.3F;
	/** Del suelo al centro del cartel: los pies entran en la piedra de cualquiera de los pórticos. */
	private static final double ALTO = 5.73;
	private static final int FONDO = 0xD01E1A2C;
	private static final List<Vida.Pieza> PIEZAS = new ArrayList<>();
	private static List<Integer> puestas = List.of();

	private Laureada() {
	}

	static void preparar(ServerLevel nivel) {
		PIEZAS.clear();
		puestas = Concurso.laureadas();
		puestas.forEach(n -> colocar(nivel, n));
	}

	/** Pone y quita carteles si han cambiado las parcelas que lo merecen: hay otra ganadora, o la que lo era ha cambiado de dueño. */
	public static void revisar(ServerLevel nivel) {
		List<Integer> ahora = Concurso.laureadas();
		if (ahora.equals(puestas)) {
			return;
		}
		List<Integer> antes = puestas;
		PIEZAS.forEach(Vida::quitar);
		preparar(nivel);
		Plano.PARCELAS.stream().filter(p -> ahora.contains(p.id()) && !antes.contains(p.id())).map(Plano.Parcela::umbral).forEach(u -> {
			nivel.sendParticles(ParticleTypes.FIREWORK, u.getX(), u.getY() + ALTO, u.getZ() + 0.5, 90, 1.4, 0.7, 0.5, 0.16);
			nivel.playSound(null, u, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.BLOCKS, 1.5F, 1);
		});
	}

	private static void colocar(ServerLevel nivel, int cual) {
		for (Plano.Parcela p : Plano.PARCELAS) {
			if (p.id() != cual) {
				continue;
			}
			// El camino ocupa el umbral y el bloque de su izquierda: el centro está entre los dos.
			BlockPos u = p.umbral();
			double x = u.getX(), y = u.getY() + ALTO, z = u.getZ() + 0.5;
			PIEZAS.add(Vida.poner(x, y, z, () -> {
				Adorno.Figura cartel = new Adorno.Figura(nivel, MODELO, Adorno::conGraficos);
				cartel.setTransformation(Adorno.forma(0, 0, 0, new Quaternionf(), TAMANO));
				return cartel;
			}));
			PIEZAS.add(Vida.poner(x, y, z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(MODELO))));
			PIEZAS.add(Vida.poner(x, y, z, () -> new Adorno.Letrero(nivel, Texto.de(" &6&lObra de la semana "), 1000, FONDO, j -> !Adorno.conGraficos(j) && !Adorno.esBedrock(j))));
		}
	}
}
