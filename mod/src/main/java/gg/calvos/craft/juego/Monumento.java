package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.GranCalva;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** La obra de la ciudad: un monumento que se levanta por fases con las monedas que quiera aportar cada uno. Lo que recibe quien aporta está en {@link Recompensas}. */
public final class Monumento {
	public static final int FASES = 5;
	/** Lo que se pide por cada jugador que ha venido esta semana, y cuántos se cuentan como mínimo. */
	private static final int POR_JUGADOR = 1000, MINIMO = 3;
	/** Al terminar la obra, los días que el regalo de Ivy es doble. Empiezan al día siguiente, para que cuenten enteros también para quien ya ha recogido el de hoy. */
	private static final int FIESTA = 3;

	/** Se guarda con las cuentas. La meta se fija al empezar cada fase, para que no cambie a mitad. */
	static final class Estado {
		int fase;
		int lleva;
		int meta;
		/** El día en que se terminó. */
		long fin;
	}

	private Monumento() {
	}

	/** Las que están terminadas, de 0 a {@link #FASES}. */
	public static int fase() {
		return Math.min(FASES, Parcelas.monumento().fase);
	}

	public static boolean terminada() {
		return fase() == FASES;
	}

	/** Si ese día el regalo de Ivy es doble. */
	static boolean fiesta(long dia) {
		long fin = Parcelas.monumento().fin;
		return fin > 0 && dia > fin && dia <= fin + FIESTA;
	}

	public static int lleva() {
		return Parcelas.monumento().lleva;
	}

	public static int meta() {
		Estado e = Parcelas.monumento();
		if (e.meta == 0) {
			e.meta = POR_JUGADOR * Math.max(MINIMO, Parcelas.activos());
		}
		return e.meta;
	}

	/** Los nombres de quienes más han aportado, de más a menos. */
	public static List<String> mecenas(int cuantos) {
		return Parcelas.mecenas(cuantos).stream().map(e -> Parcelas.nombre(e.getKey())).toList();
	}

	/** Nunca se cobra más de lo que falta para completar la fase. @return lo que ha aportado, o 0 si no se puede */
	static int aportar(ServerPlayer j, int cuantas) {
		UUID id = j.getUUID();
		int n = Math.min(cuantas, meta() - lleva());
		if (terminada() || n <= 0 || !Parcelas.pagar(id, n, "Obra de la ciudad")) {
			return 0;
		}
		Estado e = Parcelas.monumento();
		e.lleva += n;
		boolean estreno = e.lleva >= e.meta;
		if (estreno) {
			e.fase++;
			e.lleva = e.meta = 0;
			if (terminada()) {
				e.fin = Economia.hoy();
			}
		}
		Parcelas.cambiar(id, c -> c.aportado += n);
		Recompensas.retratar(j);
		GranCalva.actualizar(CalvosCraft.servidor().overworld(), estreno);
		if (estreno) {
			anunciar();
		}
		return n;
	}

	private static void anunciar() {
		String que = terminada() ? "La Gran Calva está terminada." : "Fase " + fase() + " de la Gran Calva completada.";
		String gracias = terminada() ? "Los cinco que más han aportado ya tienen su figura en la plaza. Los tres primeros reciben además la miniatura. Desde mañana, el regalo diario de Ivy será doble durante tres días." : "Gracias a quienes han aportado monedas.";
		Component aviso = Texto.aviso("&6&l" + que + " &f" + gracias);
		for (ServerPlayer j : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j)) {
				j.sendSystemMessage(aviso);
				j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 0.9F);
			}
		}
		Discord.ivy("🏗️ **" + que + "** " + gracias);
	}
}
