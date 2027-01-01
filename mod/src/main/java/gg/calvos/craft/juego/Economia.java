package gg.calvos.craft.juego;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** El regalo diario de Ivy. Cada semana seguida cierra con premio gordo, y al mes con uno mayor. */
public final class Economia {
	static final ZoneId ZONA = ZoneId.of("Europe/Madrid");
	private static final int SEMANA = 7;
	private static final int MES = 30;
	private static final int DE_SEMANA = 200;
	private static final int DEL_MES = 500;
	/** Lo que se suma al primer regalo, para que quien empieza pueda pagarse el kit básico de la armería. */
	private static final int ESTRENO = 50;
	/** Los días que no la traen de serie, uno de cada tantos regalos lleva una tirada gratis por sorpresa. */
	private static final int SORPRESA = 2;
	/** Sin hacer nada durante este tiempo, el que pasa conectado deja de contar. */
	private static final long AUSENTE = 2 * 60 * 1000;
	private static final int SEGUNDO = 20, MINUTO = 1200;
	/** Horas de juego activo para comprar y vender a otros jugadores. Para enviarles monedas, ver Antiguedad. */
	static final int HORAS = 3;
	/** Hacia dónde miraba cada uno, qué teclas tenía pulsadas y desde cuándo no cambia ni lo uno ni lo otro. */
	private static final Map<UUID, Pulso> PULSOS = new HashMap<>();

	private record Pulso(float giro, float alto, Input teclas, long desde) {
	}

	/** Lo que toca un día de la racha. */
	record Regalo(int monedas, int fichas, List<ItemStack> objetos) {
	}

	/** Lo que se acaba de cobrar, para enseñarlo. @param titulo lo que encabeza los premios; @param pie lo que se dice de los días; @param donde lo que se añade si los objetos no han ido al inventario */
	record Recibo(String motivo, String frase, String titulo, Regalo regalo, String pie, String donde) {
		boolean extra() {
			return !this.titulo.equals("Has recibido");
		}
	}

	private Economia() {
	}

	static long hoy() {
		return LocalDate.now(ZONA).toEpochDay();
	}

	/** El lunes de esta semana. */
	static long semana() {
		return hoy() - Math.floorMod(hoy() + 3, 7);
	}

	static boolean veterano(ServerPlayer j) {
		return activo(j) >= HORAS * 60;
	}

	/** Lo mismo, de alguien que quizá no esté conectado. */
	static boolean veterano(UUID id) {
		return Parcelas.cuenta(id).activo >= HORAS * 60;
	}

	/** Minutos de juego sin contar los que pasa ausente. Hasta que se empezaron a medir, valen todos. */
	static int activo(ServerPlayer j) {
		if (Parcelas.cuenta(j.getUUID()).activo < 0) {
			int antes = j.getStats().getValue(Stats.CUSTOM, Stats.PLAY_TIME) / MINUTO;
			Parcelas.cambiar(j.getUUID(), c -> c.activo = antes);
		}
		return Parcelas.cuenta(j.getUUID()).activo;
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % SEGUNDO != 0) {
			return;
		}
		boolean minuto = servidor.getTickCount() % MINUTO == 0;
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			boolean presente = Util.getMillis() - pulso(j) < AUSENTE;
			if (minuto && presente && Sesion.iniciada(j)) {
				activo(j);
				Parcelas.sumarMinuto(j.getUUID());
				Invitados.minuto(j.getUUID());
			}
		}
		if (minuto) {
			PULSOS.keySet().removeIf(id -> servidor.getPlayerList().getPlayer(id) == null);
		}
	}

	/** Cuándo giró la vista o cambió de teclas por última vez. A bordo de algo solo cuentan las teclas: lo que lleva a alguien también lo gira. */
	private static long pulso(ServerPlayer j) {
		Pulso antes = PULSOS.get(j.getUUID());
		boolean lleva = j.getVehicle() != null && !(j.getVehicle() instanceof LivingEntity);
		Pulso ahora = new Pulso(lleva && antes != null ? antes.giro : j.getYRot(), lleva && antes != null ? antes.alto : j.getXRot(), j.getLastClientInput(), Util.getMillis());
		if (antes != null && antes.giro == ahora.giro && antes.alto == ahora.alto && antes.teclas.equals(ahora.teclas)) {
			return antes.desde;
		}
		PULSOS.put(j.getUUID(), ahora);
		return ahora.desde;
	}

	public static boolean pendiente(UUID id) {
		return Parcelas.cuenta(id).dia < hoy();
	}

	/** Día de racha que se cobra hoy, o el ya cobrado. */
	static int diaDeRacha(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.dia == hoy() ? c.racha : c.dia == hoy() - 1 ? c.racha + 1 : 1;
	}

	/** El de un día de la racha que se cobra en esa fecha: tras terminar una obra, es doble. */
	static Regalo regalo(UUID id, int dia, long fecha) {
		Regalo r = regalo(dia, dia == 1 && (Parcelas.cuenta(id).dia == 0 || Parcelas.cuenta(id).primero == fecha));
		return !Monumento.fiesta(fecha) ? r : new Regalo(r.monedas * 2, r.fichas * 2, r.objetos.stream().map(i -> i.copyWithCount(i.getCount() * 2)).toList());
	}

	private static Regalo regalo(int dia, boolean estreno) {
		int enSemana = (dia - 1) % SEMANA + 1;
		int monedas = 50 + 10 * (Math.min(dia, SEMANA) - 1) + (estreno ? ESTRENO : 0);
		int fichas = 0;
		List<ItemStack> l = new ArrayList<>();
		switch (enSemana) {
			case 1 -> l.add(new ItemStack(Items.BREAD, 16));
			case 2 -> l.add(new ItemStack(Items.IRON_INGOT, 8));
			case 3 -> l.add(new ItemStack(Items.EXPERIENCE_BOTTLE, 8));
			case 4 -> l.add(new ItemStack(Items.GOLD_INGOT, 8));
			case 5 -> fichas = 1;
			case 6 -> l.add(new ItemStack(Items.GOLDEN_CARROT, 16));
			default -> {
				monedas += DE_SEMANA;
				fichas = 1;
				l.add(new ItemStack(Items.DIAMOND, 3));
			}
		}
		if (dia % MES == 0) {
			monedas += DEL_MES;
			fichas += 5;
			l.add(new ItemStack(Items.NETHERITE_SCRAP, 2));
		}
		return new Regalo(monedas, fichas, l);
	}

	static String resumen(Regalo r) {
		StringBuilder s = new StringBuilder("&e¤" + r.monedas);
		if (r.fichas > 0) {
			s.append("&f, &d").append(r.fichas).append(r.fichas == 1 ? " tirada gratis" : " tiradas gratis");
		}
		return s.toString();
	}

	/** @return lo que ha recibido, o null si ya lo recogió hoy */
	static Recibo recoger(ServerPlayer j) {
		UUID id = j.getUUID();
		if (!pendiente(id)) {
			return null;
		}
		int dia = diaDeRacha(id);
		boolean doble = Monumento.fiesta(hoy());
		int veces = doble ? 2 : 1;
		Regalo previsto = regalo(id, dia, hoy());
		boolean otroDia = Parcelas.cuenta(id).dia > 0 && Parcelas.cuenta(id).primero < hoy(), sorpresa = previsto.fichas == 0 && Azar.SORTEO.nextInt(SORPRESA) == 0;
		Regalo r = sorpresa ? new Regalo(previsto.monedas, veces, previsto.objetos) : previsto;
		Parcelas.cambiar(id, c -> {
			if (c.dia == 0) {
				c.primero = hoy();
			}
			c.dia = hoy();
			c.racha = dia;
			c.mejorRacha = Math.max(c.mejorRacha, dia);
			c.monedas += r.monedas;
			Parcelas.anotar("Regalo diario", r.monedas);
			c.fichas += r.fichas;
		});
		r.objetos.forEach(i -> Baul.entregar(j, i.copy()));
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.2F);
		if (otroDia) {
			Recorrido.hecho(j, Recorrido.Sello.SEGUNDO);
		}
		Mercado.asentar(j);
		String titulo = dia % MES == 0 ? "Un mes seguido · ¤" + DEL_MES * veces + " extra" : dia % SEMANA == 0 ? "Semana completa · ¤" + DE_SEMANA * veces + " extra" : doble ? "Regalo doble" : sorpresa ? "Premio sorpresa: una tirada gratis" : "Has recibido";
		return new Recibo("Regalo de hoy", doble ? "Hoy, tu regalo es doble." : "Aquí tienes tu regalo de hoy.", titulo, r, dia == 1 ? "Racha: primer día" : "Racha: " + dia + " días seguidos", Obra.activa(j) && !r.objetos.isEmpty() ? "Los objetos están en tu baúl. " : "");
	}
}
