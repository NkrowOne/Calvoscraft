package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * El asalto del fin de semana: los sábados y los domingos, a horas fijas, se convoca al Rey Creeper para todos los conectados.
 * La primera victoria de cada fin de semana tiene un premio aparte, que no cuenta para el tope diario de los juegos.
 */
final class Asalto {
	private static final List<LocalTime> HORAS = List.of(LocalTime.of(12, 0), LocalTime.of(18, 0), LocalTime.of(22, 0));
	private static final int MONEDAS = 200;
	/** Minutos antes con los que se avisa. En ese rato no se convoca solo ningún otro juego. */
	private static final int AVISO = 10;
	/** Lo que se espera, en minutos, si a la hora hay otra partida en marcha. */
	private static final int RETRASO = 20;
	/** Para probarlo sin esperar al sábado: minutos que faltan para el primero desde que arranca el servidor. */
	private static final int PRUEBA = Integer.getInteger("calvoscraft.asalto", -1);
	private static final DateTimeFormatter RELOJ = DateTimeFormatter.ofPattern("H:mm");

	private static LocalDateTime toca;
	/** Quién sabe ya lo del siguiente: también se avisa a quien se conecta en los últimos minutos. */
	private static final Set<UUID> AVISADOS = new HashSet<>();

	private Asalto() {
	}

	private static LocalDateTime ahora() {
		return LocalDateTime.now(Economia.ZONA);
	}

	private static LocalDateTime siguiente(LocalDateTime desde) {
		for (LocalDate dia = desde.toLocalDate();; dia = dia.plusDays(1)) {
			if (dia.getDayOfWeek() != DayOfWeek.SATURDAY && dia.getDayOfWeek() != DayOfWeek.SUNDAY) {
				continue;
			}
			for (LocalTime h : HORAS) {
				if (dia.atTime(h).isAfter(desde)) {
					return dia.atTime(h);
				}
			}
		}
	}

	private static LocalDateTime toca() {
		if (toca == null) {
			toca = PRUEBA < 0 ? siguiente(ahora()) : ahora().plusMinutes(PRUEBA);
		}
		return toca;
	}

	/** Falta tan poco que otra partida lo retrasaría. */
	static boolean cerca() {
		return !ahora().plusMinutes(AVISO).isBefore(toca());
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
		if (sale || conectados.isEmpty() || Marcador.apagado() || ahora.isAfter(toca.plusMinutes(RETRASO))) {
			toca = siguiente(ahora);
			AVISADOS.clear();
		}
		return sale;
	}

	private static void avisar(ServerPlayer j) {
		var linea = Texto.destacado("evento", "&f&lAsalto del Rey Creeper &fa las &e" + RELOJ.format(toca) + "&f. ");
		j.sendSystemMessage(Bedrock.es(j) ? linea.append(Texto.de("Más información: &e/juegos")) : linea.append(Texto.boton("&a[Más información]", "/juegos", "&fAbre los Juegos del Calvo")));
		Juegos.sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.4F, 1.2F);
	}

	/** Lo que se lee en el menú de los juegos. */
	static String anuncio(ServerPlayer j) {
		LocalDate dia = toca().toLocalDate(), hoy = ahora().toLocalDate();
		String cuando = dia.equals(hoy) ? "hoy" : dia.equals(hoy.plusDays(1)) ? "mañana" : dia.getDayOfWeek() == DayOfWeek.SATURDAY ? "el sábado" : "el domingo";
		return "&6Asalto del Rey Creeper: &f" + cuando + " a las &e" + RELOJ.format(toca) + "&f. " + (Marcador.asaltado(j.getUUID()) ? "Ya tienes el premio de este fin de semana." : "Derrótalo y llévate &e" + MONEDAS + " monedas &fy &duna tirada gratis&f.");
	}

	static void premiar(ServerPlayer j) {
		Semana.sumar(j, "asalto", 1);
		if (!Marcador.asaltar(j.getUUID())) {
			return;
		}
		Parcelas.repartir(Map.of(j.getUUID(), MONEDAS), "Asalto del Rey Creeper");
		Parcelas.cambiar(j.getUUID(), c -> c.fichas++);
		j.sendSystemMessage(Texto.aviso("&a&l¡Asalto superado! &fTe llevas &e" + MONEDAS + " monedas &fy &duna tirada gratis &fen la Calvomática."));
		CalvosCraft.LOG.info("{} se lleva el premio del asalto del fin de semana", j.getGameProfile().name());
	}
}
