package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Plano;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Monedas por construir: una vez al día, tras un rato de obra en una parcela propia o en la de quien le ha dado permiso. De aquí salen también los bloques que cuentan para {@link Concurso} y {@link Paseo}. */
public final class Jornal {
	static final int PAGA = 100, MINUTOS = 15;
	private static final int BLOQUES = 100, MINUTO = 60_000;
	/** Lo más que cuenta una pausa entre dos bloques. */
	private static final int PAUSA = 30_000;

	/** Dónde ha puesto y quitado bloques hoy, y hacia dónde miraba y cuándo se le contó el último rato. */
	private static final class Jornada {
		final LongOpenHashSet puestos = new LongOpenHashSet(), rotos = new LongOpenHashSet();
		float giro, alto;
		long desde;
	}

	private static final Map<UUID, Jornada> JORNADAS = new HashMap<>();
	private static long dia;

	private Jornal() {
	}

	public static void registrar() {
		PlayerBlockBreakEvents.AFTER.register((nivel, quien, pos, estado, be) -> {
			if (quien instanceof ServerPlayer j && nivel.dimension() == Level.OVERWORLD) {
				Plano.Parcela p = Plano.parcelaEn(pos.getX(), pos.getZ());
				if (p != null && jornada(j).rotos.add(pos.asLong())) {
					trabajar(j, p, 0);
				}
			}
		});
	}

	/** Alguien ha puesto un bloque. @param quien null si ha sido un dispensador */
	public static void puesto(ServerLevel nivel, BlockPos pos, Player quien) {
		Plano.Parcela p = nivel.dimension() != Level.OVERWORLD ? null : Plano.parcelaEn(pos.getX(), pos.getZ());
		if (p == null) {
			return;
		}
		ServerPlayer j = quien instanceof ServerPlayer sp ? sp : null;
		// Poner y quitar en el mismo sitio cuenta una vez.
		boolean nuevo = j != null && jornada(j).puestos.add(pos.asLong());
		Concurso.puesto(p, j == null ? null : j.getUUID(), nuevo);
		if (nuevo) {
			Paseo.obra(p);
			trabajar(j, p, 1);
		}
	}

	private static Jornada jornada(ServerPlayer j) {
		if (dia != Economia.hoy()) {
			dia = Economia.hoy();
			JORNADAS.clear();
		}
		return JORNADAS.computeIfAbsent(j.getUUID(), k -> new Jornada());
	}

	/** Suma el bloque y el rato que ha pasado desde el anterior. */
	private static void trabajar(ServerPlayer j, Plano.Parcela p, int bloques) {
		UUID id = j.getUUID();
		if (cobrado(id) || !Parcelas.puede(p.id(), id)) {
			return;
		}
		Jornada hoy = jornada(j);
		Parcelas.Cuenta c = Parcelas.paraApuntar(id);
		c.jornalBloques += bloques;
		if (j.getYRot() != hoy.giro || j.getXRot() != hoy.alto) {
			long ahora = Util.getMillis();
			c.jornalTiempo = (int) Math.min(MINUTOS * MINUTO, c.jornalTiempo + (hoy.desde == 0 ? 0 : Math.min(PAUSA, ahora - hoy.desde)));
			hoy.giro = j.getYRot();
			hoy.alto = j.getXRot();
			hoy.desde = ahora;
		}
		if (c.jornalTiempo >= MINUTOS * MINUTO && c.jornalBloques >= BLOQUES) {
			Parcelas.anotar("Construir", PAGA);
			Parcelas.cambiar(id, q -> {
				q.monedas += PAGA;
				q.jornal = Economia.hoy();
				q.jornalTiempo = 0;
				q.jornalBloques = 0;
			});
			Notificaciones.decir(j, Notificaciones.Tipo.LUGARES, Texto.aviso("&fPor construir hoy, &e+¤" + PAGA));
		}
	}

	static boolean cobrado(UUID id) {
		return Parcelas.cuenta(id).jornal == Economia.hoy();
	}

	/** Los minutos que lleva, de {@link #MINUTOS}. Si le faltan bloques, avanza al ritmo de los bloques. */
	static int lleva(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return Math.min(c.jornalTiempo / MINUTO, c.jornalBloques * MINUTOS / BLOQUES);
	}
}
