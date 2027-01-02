package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Botella;
import gg.calvos.craft.ciudad.MusicaFiesta;
import gg.calvos.craft.ciudad.SalaFiestas;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** Las mesas de la sala VIP y de la azotea: se pide una botella con bengalas y, mientras está en la mesa, quien quiera puede brindar. */
final class Reservado {
	static final String CLAVE = "reservado";
	static final int BOTELLA = 150;
	/** Lo que está en la mesa y lo que se espera entre un brindis y el siguiente. */
	private static final int DURA = 3600, BRINDIS = 100;

	/** @param hasta el tic en el que se retira */
	private record Servida(Botella botella, int hasta) {
	}

	private static final Map<Integer, Servida> MESAS = new HashMap<>();
	private static final Map<UUID, Integer> BRINDO = new HashMap<>();

	private Reservado() {
	}

	private static int mesa(ServerPlayer j) {
		String junto = Fiesta.junto(j);
		return junto.startsWith(CLAVE) ? junto.charAt(CLAVE.length()) - '0' : -1;
	}

	static void tocar(ServerPlayer j) {
		if (MESAS.containsKey(mesa(j))) {
			brindar(j);
			return;
		}
		Ventanas.abrir(
			j, "&6&lReservado", true, DialogAction.CLOSE,
			List.of(texto("&fPide una botella con bengalas para tu mesa. Se queda tres minutos y todos los de la sala pueden brindar haciendo clic en ella."), Ventanas.saldo(j)), List.of(),
			List.of(Ventanas.principal(boton("calvoscraft:fiesta/cubitera", "&a&l" + Compras.rotulo("Pedir una botella", BOTELLA), "&7Llega con las bengalas encendidas", 244, orden("/fiesta botella")))), Ventanas.abajo(boton("Ahora no", null, 120, null)), 1
		);
	}

	static void pedir(ServerPlayer j) {
		int mesa = mesa(j);
		if (mesa < 0 || !Fiesta.vip(j) && !Proteccion.libre(j)) {
			j.sendSystemMessage(Texto.aviso("&eLas botellas se piden en las mesas de la sala VIP. &fAcércate a una y haz clic en ella."));
			return;
		}
		if (MESAS.containsKey(mesa)) {
			Fiesta.encima(j, "&eYa hay una botella en esta mesa. &fHaz clic en ella para brindar");
			return;
		}
		if (!Fiesta.cobrar(j, BOTELLA, "Coctelería")) {
			return;
		}
		ServerLevel nivel = (ServerLevel) j.level();
		Vec3 p = SalaFiestas.reservado(mesa);
		MESAS.put(mesa, new Servida(new Botella(nivel, p), CalvosCraft.servidor().getTickCount() + DURA));
		MusicaFiesta.efecto(nivel, "descorche", p, 0.8F);
		for (ServerPlayer o : nivel.players()) {
			if (SalaFiestas.enVip(o)) {
				Fiesta.encima(o, o == j ? "&aBotella servida. &fHaz clic en la mesa para brindar" : "&e" + j.getGameProfile().name() + " &finvita a una botella. Haz clic en su mesa para brindar");
			}
		}
	}

	private static void brindar(ServerPlayer j) {
		int t = CalvosCraft.servidor().getTickCount();
		if (t - BRINDO.getOrDefault(j.getUUID(), -BRINDIS) < BRINDIS) {
			return;
		}
		BRINDO.put(j.getUUID(), t);
		Fiesta.suena(j, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.5F);
		Fiesta.suena(j, SoundEvents.GENERIC_DRINK.value(), 0.6F, 1);
		((ServerLevel) j.level()).sendParticles(ParticleTypes.WAX_ON, j.getX(), j.getY() + 1.4, j.getZ(), 8, 0.3, 0.3, 0.3, 0.1);
		for (ServerPlayer o : ((ServerLevel) j.level()).players()) {
			if (o == j) {
				Fiesta.encima(j, "&e¡Salud!");
			} else if (o.distanceToSqr(j) < 64 && SalaFiestas.enVip(o)) {
				Fiesta.encima(o, "&e" + j.getGameProfile().name() + " &fbrinda con vosotros");
			}
		}
		Mareo.beber(j, SalaFiestas::dentro);
	}

	static void tick(int t) {
		MESAS.values().removeIf(s -> {
			if (t >= s.hasta) {
				s.botella.quitar();
				return true;
			}
			s.botella.tick();
			return false;
		});
	}

	static void salir(ServerPlayer j) {
		BRINDO.remove(j.getUUID());
	}

	static void cerrar() {
		MESAS.values().forEach(s -> s.botella.quitar());
		MESAS.clear();
	}
}
