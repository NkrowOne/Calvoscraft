package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.juego.Texto;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Unas monedas que se ganan o se pagan, flotando. Como cada vez son otras, en Bedrock las escribe una figura con sus cifras: ver «cifras» en herramientas/generar_bedrock.py.
 */
public final class Cifras {
	/** Las que caben allí. */
	private static final int TOPE = 99999;

	private final Globo enJava;
	private final FigurasBedrock.Ancla enBedrock;

	private Cifras(Globo enJava, FigurasBedrock.Ancla enBedrock) {
		this.enJava = enJava;
		this.enBedrock = enBedrock;
	}

	/** @param monedas las que se pagan, en negativo @param tamano el de {@link Globo} @param rumbo hacia dónde miran, o {@link Globo#GIRA} */
	public static Cifras poner(ServerLevel nivel, int monedas, float tamano, Vec3 p, float rumbo) {
		int n = Math.abs(monedas);
		return new Cifras(
			Globo.aviso(nivel, (monedas < 0 ? "&c&l-" : "&a&l+") + Texto.numero(n) + "¤", tamano, j -> !Bedrock.es(j)).fijo(rumbo).poner(nivel, p.x, p.y, p.z),
			new FigurasBedrock.Ancla(nivel, "cifras").con("monedas", Math.min(TOPE, n)).con("resta", monedas < 0 ? 1 : 0).con("talla", tamano).con("giro", Globo.enBedrock(rumbo)).poner(p.x, p.y, p.z)
		);
	}

	public void subir(double cuanto, int tics) {
		this.enJava.subir(cuanto, tics);
		this.enBedrock.mover(this.enBedrock.getX(), this.enBedrock.getY() + cuanto, this.enBedrock.getZ());
	}

	public void quitar() {
		this.enJava.quitar();
		this.enBedrock.discard();
	}

	public boolean quitado() {
		return this.enJava.quitado();
	}
}
