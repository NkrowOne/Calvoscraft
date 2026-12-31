package gg.calvos.craft.juego;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.world.level.storage.LevelResource;

/** Cuánto lleva cada uno en el servidor. Para pasar monedas de una persona a otra, las dos necesitan {@link #DIAS} días desde su primera entrada u {@link #HORAS} horas de juego activo (ver Traspasos). */
final class Antiguedad {
	static final int DIAS = 14, HORAS = 35;
	private static final long HORA = 60 * 60 * 1000, DIA = 24 * HORA;
	/** Cómo escribe Minecraft la fecha de cada logro. */
	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT);

	private Antiguedad() {
	}

	static boolean cumple(UUID id) {
		return Parcelas.cuenta(id).activo >= HORAS * 60 || System.currentTimeMillis() >= alta(id) + DIAS * DIA;
	}

	/** Lo que le falta, para detrás de «Podrás hacerlo»: «en 11 días o cuando juegues 20 horas más». @param tu si se le dice a esa misma persona */
	static String plazo(UUID id, boolean tu) {
		long quedan = Math.max(1, alta(id) + DIAS * DIA - System.currentTimeMillis());
		int horas = Math.ceilDiv(HORAS * 60 - Math.max(0, Parcelas.cuenta(id).activo), 60);
		String dias = "en " + (quedan > DIA ? Math.ceilDiv(quedan, DIA) + " días" : horas((int) Math.ceilDiv(quedan, HORA)));
		// Si los días se cumplen antes de que dé tiempo a jugar esas horas, no se nombran.
		return quedan <= horas * HORA ? dias : dias + " o cuando " + (tu ? "juegues " : "juegue ") + horas(horas) + " más";
	}

	private static String horas(int n) {
		return n == 1 ? "1 hora" : n + " horas";
	}

	/** El momento de su primera entrada. Se guarda la primera vez que se necesita; hasta entonces lo dicen sus logros. */
	private static long alta(UUID id) {
		if (Parcelas.cuenta(id).alta == 0) {
			long primera = primera(id);
			if (primera == 0) {
				return System.currentTimeMillis();
			}
			Parcelas.cambiar(id, c -> c.alta = primera);
		}
		return Parcelas.cuenta(id).alta;
	}

	static void alEntrar(UUID id) {
		long alta = alta(id);
		if (Parcelas.cuenta(id).alta == 0) {
			Parcelas.cambiar(id, c -> c.alta = alta);
		}
	}

	/** La fecha de su logro más antiguo, que se consigue al entrar por primera vez; si no hay, la de su primer regalo, y si tampoco, 0. */
	private static long primera(UUID id) {
		Path logros = CalvosCraft.servidor().getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json");
		long primera = Long.MAX_VALUE;
		if (Files.exists(logros)) {
			try (Reader r = Files.newBufferedReader(logros)) {
				for (JsonElement logro : JsonParser.parseReader(r).getAsJsonObject().asMap().values()) {
					if (logro.isJsonObject() && logro.getAsJsonObject().has("criteria")) {
						for (JsonElement fecha : logro.getAsJsonObject().getAsJsonObject("criteria").asMap().values()) {
							primera = Math.min(primera, OffsetDateTime.parse(fecha.getAsString(), FECHA).toInstant().toEpochMilli());
						}
					}
				}
			} catch (IOException | RuntimeException e) {
				CalvosCraft.LOG.warn("No se han podido leer los logros de {}", id, e);
			}
		}
		if (primera < Long.MAX_VALUE) {
			return primera;
		}
		long regalo = Parcelas.cuenta(id).primero;
		return regalo == 0 ? 0 : LocalDate.ofEpochDay(regalo).atStartOfDay(Economia.ZONA).toInstant().toEpochMilli();
	}
}
