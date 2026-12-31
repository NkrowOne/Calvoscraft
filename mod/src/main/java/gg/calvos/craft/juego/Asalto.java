package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * El asalto: los sábados a las 22:00 se convoca al Rey Creeper para todos los conectados. Es la única vez que sale en la semana.
 * Tiene un premio aparte, una vez por semana, que no cuenta para el tope diario de los juegos: uno por participar y otro, mayor, si se vence al rey.
 */
final class Asalto {
	private static final DayOfWeek DIA = DayOfWeek.SATURDAY;
	private static final LocalTime HORA = LocalTime.of(22, 0);
	/** Por participar, aunque no se venza al rey, y en total si se le vence. */
	static final int PARTICIPAR = 300, GANAR = 600;
	/** Minutos antes con los que se avisa. En ese rato no se convoca solo ningún otro juego. */
	private static final int AVISO = 10;
	/** Lo que se espera, en minutos, si a la hora hay otra partida en marcha. */
	private static final int RETRASO = 20;
	/** Lo que se espera, en minutos, a que haya con quién empezar. También en el torneo. */
	static final int MARGEN = 15;
	/** Para probarlo sin esperar al sábado: minutos que faltan para el primero desde que arranca el servidor. */
	private static final int PRUEBA = Integer.getInteger("calvoscraft.asalto", -1);
	static final DateTimeFormatter RELOJ = DateTimeFormatter.ofPattern("H:mm");

	private static LocalDateTime toca;
	/** Quién sabe ya lo del siguiente: también se avisa a quien se conecta en los últimos minutos. */
	private static final Set<UUID> AVISADOS = new HashSet<>();

	private Asalto() {
	}

	private static LocalDateTime ahora() {
		return LocalDateTime.now(Economia.ZONA);
	}

	private static LocalDateTime siguiente(LocalDateTime desde) {
		LocalDateTime este = desde.toLocalDate().with(TemporalAdjusters.nextOrSame(DIA)).atTime(HORA);
		return este.isAfter(desde) ? este : este.plusWeeks(1);
	}

	static LocalDateTime toca() {
		if (toca == null) {
			toca = PRUEBA < 0 ? siguiente(ahora()) : ahora().plusMinutes(PRUEBA);
		}
		return toca;
	}

	/** Falta tan poco que otra partida lo retrasaría. */
	static boolean cerca() {
		return cerca(AVISO);
	}

	/** Si empieza antes de esos minutos. */
	static boolean cerca(int minutos) {
		return !ahora().plusMinutes(minutos).isBefore(toca());
	}

	/** Una vez por segundo. @return si hay que convocarlo ya */
	static boolean tick(List<ServerPlayer> conectados, boolean libre) {
		LocalDateTime ahora = ahora();
		if (ahora.isBefore(toca())) {
			if (cerca() && !Marcador.apagado()) {
				conectados.stream().filter(j -> AVISADOS.add(j.getUUID())).forEach(Asalto::avisar);
			}
			return false;
		}
		boolean sale = libre && !Marcador.apagado() && !conectados.isEmpty();
		if (sale || Marcador.apagado() || ahora.isAfter(toca.plusMinutes(conectados.isEmpty() ? MARGEN : RETRASO))) {
			toca = siguiente(ahora);
			AVISADOS.clear();
		}
		return sale;
	}

	/** A quien ha silenciado los eventos le basta con la línea del comienzo, que trae el botón. */
	private static void avisar(ServerPlayer j) {
		if (!Notificaciones.quiere(j, Notificaciones.Tipo.EVENTOS)) {
			return;
		}
		var linea = Texto.destacado("evento", "&f&lAsalto del Rey Creeper &fa las &e" + RELOJ.format(toca) + "&f. " + premio() + " ");
		j.sendSystemMessage(Bedrock.es(j) ? linea.append(Texto.de("Más información: &e/juegos")) : linea.append(Texto.boton("&a[Más información]", "/juegos", "&fAbre los Juegos del Calvo")));
		Juegos.sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.4F, 1.2F);
	}

	/** Lo que se lee en los anuncios. */
	static String premio() {
		return "&fParticipa y gana &e¤" + PARTICIPAR + "&f; si vencéis al rey, &e¤" + GANAR + " &fpara cada uno.";
	}

	/** Lo que se lee en el menú de los juegos. */
	static String cuando() {
		LocalDate dia = toca().toLocalDate(), hoy = ahora().toLocalDate();
		return (dia.equals(hoy) ? "Hoy" : dia.equals(hoy.plusDays(1)) ? "Mañana" : "Sábado") + ", " + RELOJ.format(toca);
	}

	/** @return lo que cobra cada uno; quien ya jugó el de esta semana no está */
	static Map<UUID, Integer> repartir(List<UUID> participan, boolean gana) {
		Map<UUID, Integer> cobran = new HashMap<>();
		participan.stream().filter(Marcador::asaltar).forEach(id -> cobran.put(id, gana ? GANAR : PARTICIPAR));
		Parcelas.repartir(cobran, "Asalto del Rey Creeper");
		if (gana) {
			cobran.keySet().forEach(id -> Parcelas.cambiar(id, c -> c.fichas++));
		}
		CalvosCraft.LOG.info("Asalto {}: cobran {}", gana ? "superado" : "perdido", cobran.keySet().stream().map(Parcelas::nombre).toList());
		return cobran;
	}
}
