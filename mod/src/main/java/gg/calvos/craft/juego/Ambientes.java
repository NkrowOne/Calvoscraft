package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.Level;

/** El ambiente de las parcelas: la hora del día y lo que cae del cielo para quien entra en ellas. Solo cambia lo que ve cada jugador; el mundo sigue igual. */
public final class Ambientes {
	static final String TITULO = "Ambiente de tus parcelas";
	private static final int CADA = 5, PRUEBA = 20 * 20;
	/** Hasta dónde se ven las partículas, en bloques. */
	private static final int RADIO = 14;

	/** @param hora la que se ve, o -1 si no la cambia; @param cae lo que cae o flota, o null; @param cuantas partículas cada vez; @param sueltas si flotan cerca del suelo en lugar de caer */
	record Ambiente(String clave, String nombre, String que, String icono, int precio, long hora, ParticleOptions cae, int cuantas, boolean sueltas) {
	}

	static final List<Ambiente> TODOS = List.of(
		new Ambiente("atardecer", "Atardecer", "Siempre es la última hora de la tarde.", "clock", 1200, 12_200, null, 0, false),
		new Ambiente("noche", "Noche estrellada", "Siempre es de noche, con la luna en lo alto.", "spyglass", 1500, 18_000, null, 0, false),
		new Ambiente("petalos", "Lluvia de pétalos", "Caen pétalos de cerezo.", "cherry_sapling", 1800, -1, ParticleTypes.CHERRY_LEAVES, 4, false),
		new Ambiente("nieve", "Nevada", "Caen copos de nieve.", "snowball", 1800, -1, ParticleTypes.SNOWFLAKE, 10, false),
		new Ambiente("luciernagas", "Noche de luciérnagas", "Siempre es de noche y hay luciérnagas entre las plantas.", "firefly_bush", 2500, 18_000, ParticleTypes.FIREFLY, 4, true)
	);

	private record Prueba(Ambiente que, int hasta) {
	}

	/** El que está viendo cada uno. */
	private static final Map<UUID, Ambiente> VEN = new HashMap<>();
	private static final Map<UUID, Prueba> PRUEBAN = new HashMap<>();

	private Ambientes() {
	}

	static Ambiente de(String clave) {
		return TODOS.stream().filter(a -> a.clave.equals(clave)).findFirst().orElse(null);
	}

	private static Ambiente aqui(ServerPlayer j, int ahora) {
		if (j.level().dimension() != Level.OVERWORLD || !Sesion.iniciada(j) || Juegos.juega(j)) {
			return null;
		}
		Prueba prueba = PRUEBAN.get(j.getUUID());
		if (prueba != null) {
			if (prueba.hasta > ahora) {
				return prueba.que;
			}
			PRUEBAN.remove(j.getUUID());
		}
		int zona = Plano.zona(j.getBlockX(), j.getBlockZ());
		Parcelas.Titulo t = zona > 0 ? Parcelas.titulo(zona) : null;
		return t == null ? null : de(Parcelas.cuenta(t.dueno).ambiente);
	}

	public static void salir(UUID id) {
		VEN.remove(id);
		PRUEBAN.remove(id);
	}

	public static void tick(MinecraftServer s) {
		int ahora = s.getTickCount();
		if (ahora % CADA != 0) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Ambiente a = aqui(j, ahora), antes = a == null ? VEN.remove(j.getUUID()) : VEN.put(j.getUUID(), a);
			long hora = a == null ? -1 : a.hora;
			if (hora >= 0 && (antes == null || antes.hora != hora || ahora % 200 == 0)) { // De vez en cuando se repite, por si algo ha vuelto a contarle la hora de verdad.
				var reloj = s.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD);
				j.connection.send(new ClientboundSetTimePacket(j.level().getGameTime(), Map.of(reloj, new ClockNetworkState(hora, 0, 0))));
			} else if (hora < 0 && antes != null && antes.hora >= 0) {
				j.connection.send(s.clockManager().createFullSyncPacket());
			}
			if (a != null && a.cae != null) {
				caer((ServerLevel) j.level(), j, a);
			}
		}
	}

	/** Alrededor de quien mira, dentro de la parcela y solo a cielo abierto. */
	private static void caer(ServerLevel nivel, ServerPlayer j, Ambiente a) {
		RandomSource azar = nivel.getRandom();
		int zona = Plano.zona(j.getBlockX(), j.getBlockZ());
		for (int n = 0; n < a.cuantas; n++) {
			double x = j.getX() + (azar.nextDouble() * 2 - 1) * RADIO, z = j.getZ() + (azar.nextDouble() * 2 - 1) * RADIO, y = j.getY() + (a.sueltas ? azar.nextDouble() * 3 : 4 + azar.nextDouble() * 5);
			BlockPos p = BlockPos.containing(x, y, z);
			if (Plano.zona(p.getX(), p.getZ()) == zona && nivel.canSeeSky(p) && nivel.getBlockState(p).isAir()) {
				nivel.sendParticles(j, a.cae, false, false, x, y, z, a.sueltas ? 1 : 4, a.sueltas ? 0.3 : 1.6, a.sueltas ? 0.1 : 0.8, a.sueltas ? 0.3 : 1.6, a.sueltas ? 0 : 0.01); // Cuatro en cada aviso: se ven más sin enviar más mensajes.
			}
		}
	}

	// ---- La ventana ----

	static void abrir(ServerPlayer j, String aviso) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		List<DialogBody> cuerpo = new ArrayList<>();
		if (aviso != null) {
			cuerpo.add(Ventanas.texto(aviso));
		}
		cuerpo.add(Ventanas.texto("&fLo ve quien entra en cualquiera de tus parcelas. Tienes &e" + Texto.numero(c.monedas) + " monedas&f."));
		List<ActionButton> l = new ArrayList<>();
		for (Ambiente a : TODOS) {
			boolean suyo = c.ambientes.contains(a.clave);
			l.add(Ventanas.boton(a.icono, "&f" + a.nombre, a.clave.equals(c.ambiente) ? "&aEn uso" : suyo ? "&7Comprado" : "&e" + Texto.numero(a.precio) + " monedas", 220, Ventanas.orden("/parcela ambiente " + a.clave)));
		}
		Ventanas.abrir(j, "&a&l" + TITULO, true, DialogAction.CLOSE, cuerpo, List.of(), l, Ventanas.boton("Volver", null, 120, Ventanas.orden("/perfil casa")), 1);
	}

	/** @param que «probar», «comprar», «usar» o null para ver su ficha */
	static void ver(ServerPlayer j, String clave, String que) {
		Ambiente a = de(clave);
		UUID id = j.getUUID();
		if (a == null) {
			abrir(j, null);
			return;
		}
		boolean suyo = Parcelas.cuenta(id).ambientes.contains(clave), puesto = clave.equals(Parcelas.cuenta(id).ambiente);
		String aviso = null;
		if ("probar".equals(que)) {
			if (Plano.zona(j.getBlockX(), j.getBlockZ()) < 0 || j.level().dimension() != Level.OVERWORLD) {
				ficha(j, a, "&cVe a la ciudad para probarlo.");
				return;
			}
			PRUEBAN.put(id, new Prueba(a, CalvosCraft.servidor().getTickCount() + PRUEBA));
			j.sendSystemMessage(Texto.aviso("&fPrueba de &e" + a.nombre + "&f durante 20 segundos. Solo lo ves tú. ").append(Texto.boton("&a[Volver]", "/parcela ambiente " + clave, "&7A la ventana del ambiente")));
			return;
		}
		if ("comprar".equals(que) && !suyo) {
			if (Parcelas.de(id).isEmpty()) {
				aviso = "&cNecesitas una parcela.";
			} else if (!Parcelas.pagar(id, a.precio, "Ambientes de parcela")) {
				aviso = "&cTe faltan " + Texto.numero(a.precio - Parcelas.cuenta(id).monedas) + " monedas.";
			} else {
				Parcelas.cambiar(id, c -> {
					c.ambientes.add(clave);
					c.ambiente = clave;
				});
				j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.2F);
				aviso = "&aTus parcelas ya tienen este ambiente.";
			}
		} else if ("usar".equals(que) && suyo) {
			Parcelas.cambiar(id, c -> c.ambiente = puesto ? null : clave);
			aviso = puesto ? "&fTus parcelas vuelven a tener el ambiente de la ciudad." : "&aTus parcelas ya tienen este ambiente.";
		}
		ficha(j, a, aviso);
	}

	private static void ficha(ServerPlayer j, Ambiente a, String aviso) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		boolean suyo = c.ambientes.contains(a.clave), puesto = a.clave.equals(c.ambiente);
		List<DialogBody> cuerpo = new ArrayList<>();
		if (aviso != null) {
			cuerpo.add(Ventanas.texto(aviso));
		}
		cuerpo.add(Ventanas.texto("&f" + a.que + (suyo ? "" : "\n&fPrecio: &e" + Texto.numero(a.precio) + " monedas&f. Sirve para tus parcelas de ahora y las futuras.")));
		String orden = "/parcela ambiente " + a.clave;
		ActionButton hacer = suyo ? Ventanas.boton(a.icono, puesto ? "&fQuitarlo" : "&fUsarlo en mis parcelas", null, 220, Ventanas.orden(orden + " usar"))
			: Ventanas.boton("emerald", "&fComprar por " + Texto.numero(a.precio) + " monedas", null, 220, Ventanas.orden(orden + " comprar"));
		Ventanas.abrir(j, "&a&lAmbiente · " + a.nombre, true, DialogAction.CLOSE, cuerpo, List.of(), List.of(puesto ? hacer : Ventanas.principal(hacer), Ventanas.boton("spyglass", "&fProbarlo", "&7Durante 20 segundos, solo para ti", 220, Ventanas.orden(orden + " probar"))), Ventanas.boton("Volver", null, 120, Ventanas.orden("/parcela ambiente")), 1);
	}
}
