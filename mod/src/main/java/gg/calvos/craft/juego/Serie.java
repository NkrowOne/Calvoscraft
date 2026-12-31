package gg.calvos.craft.juego;

import com.google.gson.Gson;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.red.AvisoPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * La historia semanal: una sola intriga en catorce capítulos, cada uno de un vecino distinto. Se puede empezar sin haber terminado ninguna otra; cada lunes llega un
 * capítulo y quien ha faltado los hace en orden. Lo que cuenta está en calvoscraft/serie.json; se juega como cualquier misión (ver {@link Misiones}).
 */
final class Serie {
	/** Su sitio en {@link Parcelas.Cuenta#capitulos} y en {@link Parcelas.Cuenta#mision}, entre los de los vecinos. */
	static final String CLAVE = "serie";
	static final String NOMBRE = "Historia semanal";
	/** El título de quien la completa, que no se vende, y las tiradas gratis que lo acompañan. */
	static final Caprichos.Capricho TITULO = new Caprichos.Capricho("buenapersona", "Buena persona", 0, 0xFFC2D6);
	static final int TIRADAS = 3;
	/** Cada cuánto se mira a quién hay que avisar y cuántas veces seguidas tiene que estar tranquilo: más que para subir de rango, que va antes. */
	private static final int CADA = 200, CALMA = 3, A_LA_VISTA = 160;

	private static final class Datos {
		String titulo;
		int paga;
		List<Misiones.Capitulo> capitulos;
	}

	private static final Datos DATOS = new Gson().fromJson(Boceto.json("serie.json"), Datos.class);
	private static final Map<UUID, Integer> TRANQUILOS = new HashMap<>();
	/** Los que han llegado, cuándo se miró y con qué estreno. */
	private static int disponibles;
	private static long mirado, desde;

	private Serie() {
	}

	static String titulo() {
		return DATOS.titulo;
	}

	static List<Misiones.Capitulo> capitulos() {
		return DATOS.capitulos;
	}

	static int total() {
		return DATOS.capitulos.size();
	}

	/** La semana del estreno queda guardada la primera vez que arranca el servidor con ella. */
	static void preparar() {
		if (Parcelas.estreno() == 0) {
			Parcelas.estrenar(Economia.semana());
		}
	}

	/** Los capítulos que ya han llegado: uno la semana del estreno y otro cada lunes. Se pregunta por cada vecino y jugador, así que la fecha se mira una vez por segundo. */
	static int disponibles() {
		long estreno = Parcelas.estreno(), ahora = System.currentTimeMillis() / 1000;
		if (ahora != mirado || estreno != desde) {
			mirado = ahora;
			desde = estreno;
			disponibles = Math.clamp((estreno == 0 ? 0 : (Economia.semana() - estreno) / 7) + Semana.ADELANTO + 1, 1, total());
		}
		return disponibles;
	}

	static int hechos(UUID id) {
		return Misiones.hechos(id, CLAVE);
	}

	static boolean terminada(UUID id) {
		return hechos(id) >= total();
	}

	/** El siguiente capítulo, o null si aún no ha llegado o ya no quedan. */
	static Misiones.Cometido toca(UUID id) {
		int n = hechos(id);
		return n >= disponibles() ? null : new Misiones.Cometido(CLAVE, DATOS.capitulos.get(n).quien, DATOS.capitulos.get(n), n, total(), DATOS.paga);
	}

	// --- El aviso ------------------------------------------------------------------------------------------

	/** Si hay un capítulo del que aún no sabe nada. A quien no la sigue solo se le cuenta una vez que existe. */
	static boolean porAvisar(ServerPlayer j) {
		UUID id = j.getUUID();
		int avisado = Parcelas.cuenta(id).serieAvisado, n = hechos(id), hay = disponibles();
		return n < hay && avisado < hay && (avisado == 0 || n == hay - 1) && !Seguimiento.estrena(j) && !CLAVE.equals(Parcelas.cuenta(id).mision);
	}

	static void avisado(UUID id) {
		if (Parcelas.cuenta(id).serieAvisado < disponibles()) {
			Parcelas.cambiar(id, c -> c.serieAvisado = disponibles());
		}
	}

	/** Al entrar lo dice el recordatorio (ver {@link Perfil#pendientes}). Esto es para quien ya está jugando cuando llega el lunes. */
	static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		TRANQUILOS.keySet().removeIf(id -> servidor.getPlayerList().getPlayer(id) == null);
		for (ServerPlayer j : List.copyOf(servidor.getPlayerList().getPlayers())) {
			UUID id = j.getUUID();
			if (!porAvisar(j) || !Notificaciones.quiere(j, Notificaciones.Tipo.ENTRADA) || Recordatorio.falta(j) || !Rango.tranquilo(j)) {
				TRANQUILOS.remove(id);
			} else if (TRANQUILOS.merge(id, 1, Integer::sum) >= CALMA) {
				TRANQUILOS.remove(id);
				avisar(j);
			}
		}
	}

	private static void avisar(ServerPlayer j) {
		Misiones.Cometido m = toca(j.getUUID());
		avisado(j.getUUID());
		String quien = Misiones.corto(m.quien());
		if (!Peticiones.avisar(j, new AvisoPayload(CLAVE, "vecinos", NOMBRE, "Capítulo " + (m.n() + 1), "¤" + m.paga(), "Te lo cuenta " + quien + ".", A_LA_VISTA))) {
			j.sendSystemMessage(Texto.destacado("consejo", "&fHay un capítulo nuevo de la historia semanal. Te lo cuenta &e" + quien + "&f. ").append(
				Bedrock.es(j) ? Texto.de("Escribe &e/misiones&f.") : Texto.boton("&a[Ver]", "/misiones", "&7/misiones")));
		}
	}
}
