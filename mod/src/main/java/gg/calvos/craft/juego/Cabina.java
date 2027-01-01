package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.texto;

import com.google.gson.JsonArray;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.ciudad.MusicaFiesta;
import gg.calvos.craft.ciudad.SalaFiestas;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Los turnos para pinchar en la cabina de La Pista, con el pase VIP. Durante minuto y medio, las teclas de moverse mandan sobre la sala: el humo, el confeti, la bocina y la música, que se queda sin graves o hace un subidón.
 * Lo oyen y lo ven todos los que están en la pista. Los temas siguen siendo los mismos para todos: solo cambia el volumen de sus partes ({@link MusicaFiesta#mezclar}), y en Bedrock, que no puede, suenan solo los efectos.
 */
final class Cabina {
	private static final int TURNO = 1800, DESCANSO = 1200;
	/** Lo que tarda el subidón en romper, igual que su sonido, y el golpe de la música, al que se ajusta. */
	private static final int SUBE = 40, GOLPE = 10;
	/** Cuánto hay que esperar para repetir cada cosa. */
	private static final int SUBIDON = 240, HUMO = 100, CONFETI = 60, BOCINA = 70;
	/** Lo que dura el confeti y lo que dura el humo. */
	private static final int CAE = 24, SALE = 24;
	private static final String SUBE_Y_ROMPE = "Subidón: sube la tensión y rompe con confeti y humo";
	private static final int[] COLORES = {0xFF3D8B, 0xFFC83D, 0x35C6F0, 0x7BE04A, 0xFFFFFF};

	private static final class Turno {
		private final ServerPlayer j;
		private int t, subidon, sube, humo, confeti, bocina, cae, sale;
		private Input antes;
		private boolean sinGraves;

		private Turno(ServerPlayer j) {
			this.j = j;
			this.antes = j.getLastClientInput();
		}
	}

	private static Turno turno;
	/** Cuándo terminó cada uno, para que no repita enseguida. */
	private static final Map<UUID, Integer> TERMINO = new HashMap<>();

	private Cabina() {
	}

	static boolean pincha(ServerPlayer j) {
		return turno != null && turno.j == j;
	}

	/** Quién pincha y lo que le queda, para el menú de la cabina, o null. */
	static String ahora() {
		return turno == null ? null : "&e" + turno.j.getGameProfile().name() + " &festá pinchando. Le quedan " + (TURNO - turno.t) / 20 + " s.";
	}

	private static Vec3 sitio() {
		JsonArray a = SalaFiestas.datos().getAsJsonArray("dj");
		return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
	}

	// --- Empezar ---------------------------------------------------------------------------------------------------

	/** /fiesta pinchar: lo que hace cada tecla y el botón para empezar. */
	static void explicar(ServerPlayer j) {
		if (!puede(j)) {
			return;
		}
		boolean b = Bedrock.es(j);
		List<ActionButton> botones = List.of(Ventanas.principal(boton("calvoscraft:fiesta/cartel_vinilo", "&a&lEmpezar", "&7Tu turno dura un minuto y medio", 244, orden("/fiesta pinchar ya"))));
		Ventanas.abrir(
			j, "&6&lPinchar en La Pista", true, DialogAction.CLOSE,
			List.of(
				texto("&fDurante un minuto y medio, La Pista es tuya. Te oirán y te verán quienes estén abajo."),
				Ventanas.tabla((b ? "Movimiento" : "Tecla") + ":150,Qué hace", b
					? List.of(fila("Saltar", SUBE_Y_ROMPE), fila("Adelante o atrás", "Humo"), fila("Izquierda", "Confeti"), fila("Derecha", "Bocina"), fila("Agacharse", "Terminar el turno"))
					: List.of(fila("Espacio", SUBE_Y_ROMPE), fila("S", "Quita los graves mientras la mantengas pulsada"), fila("W", "Humo"), fila("A", "Confeti"), fila("D", "Bocina"), fila("Shift", "Terminar el turno")))
			),
			List.of(), botones, Ventanas.abajo(boton("Ahora no", null, 120, null)), 1
		);
	}

	private static List<MutableComponent> fila(String tecla, String que) {
		return List.of(Texto.de("&f" + tecla), Texto.de("&e" + que));
	}

	private static boolean puede(ServerPlayer j) {
		if (!Fiesta.junto(j).equals("cabina")) {
			j.sendSystemMessage(Texto.aviso("&eAcércate a la cabina de La Pista y haz clic en ella."));
			return false;
		}
		if (!Fiesta.vip(j)) {
			j.sendSystemMessage(Texto.aviso("&ePara pinchar necesitas el pase VIP. &fSe compra en la taquilla."));
			return false;
		}
		if (turno != null) {
			Fiesta.encima(j, ahora());
			return false;
		}
		int espera = TERMINO.containsKey(j.getUUID()) ? DESCANSO - (j.level().getServer().getTickCount() - TERMINO.get(j.getUUID())) : 0;
		if (espera > 0) {
			Fiesta.encima(j, "&eAcabas de pinchar. &fPodrás repetir en " + (espera + 19) / 20 + " s");
			return false;
		}
		return true;
	}

	static void empezar(ServerPlayer j) {
		if (Baile.juega(j) || !puede(j)) {
			return;
		}
		SalaFiestas.levantar(j);
		if (j.isPassenger()) {
			j.stopRiding();
		}
		turno = new Turno(j);
		SalaFiestas.sinDj(true);
		Vec3 s = sitio();
		j.teleportTo((ServerLevel) j.level(), s.x, s.y, s.z, Set.of(), 90, 10, true);
		jaula(j, true);
		Fiesta.grande(j, "", "&a&l¡La Pista es tuya!", 40);
		MusicaFiesta.enLaPista(o -> {
			if (o != j) {
				Fiesta.encima(o, "&e" + j.getGameProfile().name() + " &fse pone a pinchar");
			}
		});
	}

	private static void jaula(ServerPlayer j, boolean cerrada) {
		Vec3 s = sitio();
		// El hueco es más ancho que el jugador: puede moverse un poco detrás de la cabina.
		Jaula.poner(j, new AABB(s.x - 0.3, s.y, s.z - 0.5, s.x + 0.3, s.y + 2.5, s.z + 0.5), cerrada);
	}

	// --- Cada tic --------------------------------------------------------------------------------------------------

	static void tick(int ahora) {
		Turno x = turno;
		if (x == null) {
			return;
		}
		Vec3 s = sitio();
		Input i = x.j.getLastClientInput();
		boolean lejos = x.j.isRemoved() || !x.j.isAlive() || x.j.isPassenger() || x.j.distanceToSqr(s) > 5;
		if (lejos || ++x.t >= TURNO || i.shift() && !x.antes.shift()) {
			salir(x.j);
			if (!lejos) {
				Fiesta.encima(x.j, "&fHas terminado tu turno. &a¡Buena sesión!");
			}
			return;
		}
		x.humo--;
		x.confeti--;
		x.bocina--;
		x.subidon--;
		ServerLevel nivel = x.j.level();
		boolean bedrock = Bedrock.es(x.j);
		if (i.jump() && !x.antes.jump() && x.subidon <= 0 && x.sube == 0) {
			// Rompe en un golpe de la música.
			x.sube = SUBE + Math.floorMod(-ahora - SUBE, GOLPE);
			x.subidon = SUBIDON;
			MusicaFiesta.mezclar(0.03F, 0.5F, 1, 10);
		}
		if (x.sube > 0) {
			if (x.sube == SUBE) {
				MusicaFiesta.efecto("subidon", s, 1);
			}
			if (--x.sube == 0) {
				x.sinGraves = false;
				MusicaFiesta.mezclar(1, 1, 1, 2);
				x.cae = 2 * CAE;
				x.sale = SALE;
			}
		} else if (!bedrock && i.backward() != x.sinGraves) {
			x.sinGraves = i.backward();
			MusicaFiesta.mezclar(x.sinGraves ? 0.03F : 1, 1, 1, x.sinGraves ? 8 : 2);
		}
		if ((i.forward() && !x.antes.forward() || bedrock && i.backward() && !x.antes.backward()) && x.humo <= 0) {
			x.humo = HUMO;
			x.sale = SALE;
		}
		if (i.left() && !x.antes.left() && x.confeti <= 0) {
			x.confeti = CONFETI;
			x.cae = CAE;
		}
		if (i.right() && !x.antes.right() && x.bocina <= 0) {
			x.bocina = BOCINA;
			MusicaFiesta.efecto("bocina", s, 1);
		}
		efectos(nivel, x);
		x.antes = i;
		if (x.t % 10 == 0 && x.t > 40) {
			Fiesta.encima(x.j, marcador(x, bedrock));
		}
	}

	/** Lo que puede hacer ahora mismo, y en gris lo que aún tiene que esperar. */
	private static Component marcador(Turno x, boolean bedrock) {
		MutableComponent t = Texto.de("&e&l" + (TURNO - x.t) / 20 + " s");
		parte(t, bedrock ? "Salta" : null, "key.jump", "subidón", x.subidon <= 0);
		if (!bedrock) {
			parte(t, null, "key.back", "sin graves", true);
		}
		parte(t, bedrock ? "Adelante" : null, "key.forward", "humo", x.humo <= 0);
		parte(t, bedrock ? "Izquierda" : null, "key.left", "confeti", x.confeti <= 0);
		parte(t, bedrock ? "Derecha" : null, "key.right", "bocina", x.bocina <= 0);
		parte(t, bedrock ? "Agáchate" : null, "key.sneak", "salir", true);
		return t;
	}

	private static void parte(MutableComponent t, String nombre, String tecla, String que, boolean listo) {
		ChatFormatting c = listo ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY;
		t.append("   ").append((nombre == null ? Component.keybind(tecla) : Component.literal(nombre)).withStyle(c)).append(Component.literal(" " + que).withStyle(listo ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
	}

	/** Lo que sigue cayendo y saliendo. Son partículas que dibuja cada cliente: se sueltan de pocas en pocas. */
	private static void efectos(ServerLevel nivel, Turno x) {
		Vec3 c = MusicaFiesta.pista();
		if (x.cae > 0 && x.cae-- % 3 == 0) {
			for (int color : COLORES) {
				nivel.sendParticles(new DustParticleOptions(color, 1.2F), c.x, c.y + 5, c.z, 11, 2.6, 0.9, 2.6, 0);
			}
		}
		if (x.sale > 0 && x.sale-- % 3 == 0) {
			// Seis chorros, de abajo arriba, a los lados de la cabina.
			for (double lado : new double[] {-5.6, -4, -2.6, 2.6, 4, 5.6}) {
				for (double fuerza = 0.4; fuerza < 0.8; fuerza += 0.3) {
					nivel.sendParticles(ParticleTypes.CLOUD, c.x + 5.9, c.y + 1.2, c.z + lado, 0, 0, 1, 0, fuerza);
				}
			}
		}
	}

	// --- Terminar --------------------------------------------------------------------------------------------------

	static void salir(ServerPlayer j) {
		if (!pincha(j)) {
			return;
		}
		turno = null;
		TERMINO.put(j.getUUID(), j.level().getServer().getTickCount());
		SalaFiestas.sinDj(false);
		MusicaFiesta.mezclar(1, 1, 1, 10);
		if (!j.isRemoved() && !j.hasDisconnected()) {
			jaula(j, false);
		}
	}
}
