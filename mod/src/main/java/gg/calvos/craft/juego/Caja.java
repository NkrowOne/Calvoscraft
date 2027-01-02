package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

/**
 * La caja del Casino, la misma para todos los juegos. Cobra la apuesta y apunta en ese mismo cambio lo que se debe, así que un corte del servidor nunca se queda con nada.
 * Nadie apuesta lo que no tiene. Lleva también la parte de cada apuesta que va al bote.
 *
 * <p>Uso: {@code Caja.Jugada t = Caja.abrir(j, "Ruleta", 50, 50)}, y si no es null, se juega; al saber el resultado, {@code t.debe(premio)}; al terminar de enseñarlo, {@code t.pagar()}.
 */
public final class Caja {
	private static final double AL_BOTE = 0.05;
	private static final Map<UUID, Jugada> ABIERTAS = new HashMap<>();

	private Caja() {
	}

	/** Una apuesta cobrada y sin terminar. Cada jugador tiene una como mucho en todo el Casino. */
	public static final class Jugada {
		public final UUID quien;
		private final String juego;
		private int apostado;
		private int debe;
		private boolean objeto;
		private int tiradas;
		private Runnable alIrse;

		private Jugada(UUID quien, String juego) {
			this.quien = quien;
			this.juego = juego;
		}

		public int apostado() {
			return this.apostado;
		}

		public int debe() {
			return this.debe;
		}

		/** Cambia lo que se le debe: el premio, cuando ya se sabe, o 0 si ha perdido. */
		public void debe(int monedas) {
			int antes = this.debe;
			this.debe = monedas;
			Parcelas.cambiar(this.quien, c -> c.suertePremio = Math.max(0, c.suertePremio + monedas - antes));
		}

		/** El premio que no son monedas: uno como mucho, de los que caben en un hueco. */
		void objeto(Item cual, int cuantos) {
			this.objeto = true;
			Suerte.apuntar(this.quien, cual, cuantos);
		}

		/** Apuesta más en la misma jugada: doblar, otra ficha. Lo añadido se le debe hasta que se sepa el resultado. @return si ha podido */
		public boolean subir(ServerPlayer j, int mas) {
			if (Suerte.faltan(j, mas) != null) {
				return false;
			}
			cobrar(this, mas, mas);
			return true;
		}

		/** Puede dar además, por sorpresa, una tirada de la Calvomática. Solo en La Veta y La Caída: los demás juegos ya devuelven lo más que pueden. */
		Jugada sorpresa() {
			this.tiradas = Suerte.sorpresa(this.apostado);
			if (this.tiradas > 0) {
				Parcelas.cambiar(this.quien, c -> c.suerteFichas += this.tiradas);
			}
			return this;
		}

		/** Si ha salido la sorpresa. */
		boolean conSorpresa() {
			return this.tiradas > 0;
		}

		/** Lo que pasa si se va a mitad: el juego resuelve la jugada como si siguiera. Sin esto, recibe lo que se le deba. */
		public void alIrse(Runnable que) {
			this.alIrse = que;
		}

		/** Entrega las monedas que se le deben y termina la jugada. El objeto, si no está conectado, lo recibe al volver (ver Suerte.devolver). */
		public void pagar() {
			if (ABIERTAS.get(this.quien) != this) {
				return;
			}
			ABIERTAS.remove(this.quien);
			if (this.debe > 0 || this.tiradas > 0) {
				Suerte.entregar(this.quien, "Premios del Casino: " + this.juego, this.debe, this.tiradas);
			}
			ServerPlayer j = gg.calvos.craft.CalvosCraft.servidor().getPlayerList().getPlayer(this.quien);
			if (j != null) {
				Vecinos.atiende(j, true, this.objeto || this.debe > this.apostado ? "aplaude" : "encoge");
			}
			if (this.objeto && j != null) {
				Suerte.darObjeto(j);
			}
		}
	}

	/**
	 * Cobra la apuesta si puede jugar; si no, le dice por qué y devuelve null.
	 *
	 * @param debe lo que recibe si el servidor se corta: el premio, si ya está sorteado, o la propia apuesta mientras no se sepa el resultado
	 */
	public static Jugada abrir(ServerPlayer j, String juego, int apuesta, int debe) {
		if (!Suerte.puede(j, apuesta)) {
			return null;
		}
		Jugada t = new Jugada(j.getUUID(), juego);
		ABIERTAS.put(t.quien, t);
		cobrar(t, apuesta, debe);
		return t;
	}

	private static void cobrar(Jugada t, int apuesta, int debe) {
		t.apostado += apuesta;
		t.debe += debe;
		Suerte.cobrar(t.quien, "Casino: " + t.juego, apuesta, debe, 0, null, false);
	}

	/** La parte de esa apuesta que sube el bote de las tragaperras. Solo en las máquinas: las mesas devuelven demasiado para eso. */
	static void alBote(int apuesta) {
		Parcelas.bote(Parcelas.bote() + apuesta * AL_BOTE);
	}

	/** La que tiene a medias, o null. */
	public static Jugada abierta(UUID quien) {
		return ABIERTAS.get(quien);
	}

	/** Al irse el jugador, o null al apagarse el servidor. */
	static void cerrar(UUID quien) {
		for (Jugada t : ABIERTAS.values().stream().filter(t -> quien == null || t.quien.equals(quien)).toList()) {
			if (t.alIrse != null) {
				t.alIrse.run();
			}
			t.objeto = false; // El objeto queda apuntado: lo recibe cuando vuelva.
			t.pagar();
		}
	}
}
