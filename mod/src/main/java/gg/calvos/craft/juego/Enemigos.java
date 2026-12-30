package gg.calvos.craft.juego;

/** Cuántos enemigos aparecen por su cuenta en el mundo exterior. No cambia el Nether, el End, los generadores de las mazmorras, los eventos ni los juegos. */
public final class Enemigos {
	/** De cada cien que caben en Minecraft, los que caben aquí. */
	private static final int DE_CADA_CIEN = Integer.getInteger("calvoscraft.enemigos", 85);

	private Enemigos() {
	}

	public static int tope(int normal) {
		return normal * DE_CADA_CIEN / 100;
	}

	/** Lo que se añade al recuento del juego: solo se aplica al mundo exterior. */
	public interface Recuento {
		void calvoscraft$menos();
	}
}
