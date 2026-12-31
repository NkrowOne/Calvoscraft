package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AsedioPayload;
import gg.calvos.craft.red.AsedioPayload.Que;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que ve el dueño de una base mientras la atacan o la piratean. Con el modpack, la base en el minimapa y una tarjeta a su lado (cliente/TarjetaBase);
 * en Bedrock y sin el modpack, una barra arriba que dice hacia dónde está y a qué distancia. Nadie más recibe el sitio.
 */
final class Asedio {
	private static final int CADA = 4;
	/** Quien entra y sale sin parar no llena el chat de su dueño. */
	private static final int REPETIR = 5 * 60 * 20;

	/** @param hasta cuándo acaba, o 0 si no se sabe */
	record Estado(Bases.Base base, Que que, String quien, int hasta, int dura, int robadas) {
	}

	private static final class Aviso {
		ServerGamePacketListenerImpl conexion;
		List<Estado> dicho = List.of();
		ServerBossEvent barra;

		void quitar() {
			if (this.barra != null) {
				this.barra.removeAllPlayers();
				this.barra = null;
			}
		}
	}

	private static final Map<UUID, Aviso> AVISOS = new HashMap<>();
	private static final Map<Bases.Base, Integer> INTRUSOS = new HashMap<>();
	/** Lo que está pasando en cada base, también en las de quien ha silenciado los avisos. */
	private static Map<Bases.Base, Estado> ahora = Map.of();

	private Asedio() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(AsedioPayload.TYPE, AsedioPayload.STREAM_CODEC);
	}

	/** Una vez cada vez que empieza algo: un intruso al que disparan las torretas, la prueba del pirata o el asalto. */
	static void empieza(Bases.Base b, Que que, ServerPlayer quien) {
		if (que == Que.INTRUSO) {
			int t = CalvosCraft.servidor().getTickCount();
			Integer antes = INTRUSOS.get(b);
			if (antes != null && t - antes < REPETIR) {
				return;
			}
			INTRUSOS.put(b, t);
			Vinculos.intruso(b.dueno, quien.getUUID());
		}
		ServerPlayer dueno = CalvosCraft.servidor().getPlayerList().getPlayer(b.dueno);
		if (dueno == null) {
			return;
		}
		String nombre = quien.getGameProfile().name();
		dueno.sendSystemMessage(Texto.aviso(switch (que) {
			case INTRUSO -> "&c&l¡Hay un intruso en tu base! &fTus torretas disparan a &e" + nombre + " &fen &e" + quien.getBlockX() + ", " + quien.getBlockZ();
			case PIRATEO -> "&c&l¡Están pirateando tu Centinela! &e" + nombre + " &festá en &e" + quien.getBlockX() + ", " + quien.getBlockZ();
			case ABIERTA -> "&c&l¡Han pirateado tu Centinela! &e" + nombre + " &fpuede robar en tus cofres durante 3 minutos. Las torretas están apagadas";
		}));
		if (Notificaciones.quiere(dueno, Notificaciones.Tipo.BASE)) {
			dueno.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
				net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.BELL_BLOCK), SoundSource.MASTER, dueno.getX(), dueno.getY(), dueno.getZ(), 1, 1, 0));
		}
	}

	static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		if (t % CADA != 0) {
			return;
		}
		Map<Bases.Base, Estado> todas = new LinkedHashMap<>();
		Pirateo.alarmas(todas);
		Torretas.alarmas(todas, t);
		ahora = todas;
		if (todas.isEmpty() && AVISOS.isEmpty()) {
			return;
		}
		Map<UUID, List<Estado>> porDueno = new HashMap<>();
		todas.values().forEach(e -> porDueno.computeIfAbsent(e.base.dueno, k -> new ArrayList<>()).add(e));
		porDueno.keySet().forEach(id -> AVISOS.computeIfAbsent(id, k -> new Aviso()));
		for (Iterator<Map.Entry<UUID, Aviso>> i = AVISOS.entrySet().iterator(); i.hasNext();) {
			var e = i.next();
			Aviso a = e.getValue();
			ServerPlayer j = s.getPlayerList().getPlayer(e.getKey());
			// A quien los ha silenciado le basta con la línea del chat.
			List<Estado> suyas = j != null && Notificaciones.quiere(j, Notificaciones.Tipo.BASE) ? porDueno.getOrDefault(e.getKey(), List.of()) : List.of();
			if (j == null || !Sesion.iniciada(j)) {
				a.quitar();
				i.remove();
				continue;
			}
			if (a.conexion != j.connection) { // Acaba de volver: no ha visto nada de lo anterior.
				a.quitar();
				a.conexion = j.connection;
				a.dicho = List.of();
			}
			if (ServerPlayNetworking.canSend(j, AsedioPayload.TYPE)) {
				if (!suyas.equals(a.dicho)) {
					ServerPlayNetworking.send(j, new AsedioPayload(suyas.stream().map(x -> alarma(x, t)).toList()));
				}
			} else {
				barra(j, a, suyas, t);
			}
			a.dicho = suyas;
			if (suyas.isEmpty()) {
				i.remove();
			}
		}
	}

	private static AsedioPayload.Alarma alarma(Estado e, int t) {
		return new AsedioPayload.Alarma(e.base.sitio(), nombre(e.base), e.que, e.quien, e.hasta == 0 ? 0 : Math.max(1, e.hasta - t), e.dura, e.robadas);
	}

	/** Como en el mapa. */
	private static String nombre(Bases.Base b) {
		List<Bases.Base> suyas = Bases.de(b.dueno).bases;
		return suyas.size() == 1 ? "Mi base" : "Base " + (suyas.indexOf(b) + 1);
	}

	private static void barra(ServerPlayer j, Aviso a, List<Estado> suyas, int t) {
		if (suyas.isEmpty()) {
			a.quitar();
			return;
		}
		Estado e = suyas.stream().max((x, y) -> x.que.compareTo(y.que)).get();
		String base = nombre(e.base), cual = base.equals("Mi base") ? "tu base" : "tu base " + base.substring(5);
		MutableComponent texto = Texto.de(switch (e.que) {
			case INTRUSO -> "&cHay un intruso en " + cual;
			case PIRATEO -> "&cEstán pirateando " + cual;
			case ABIERTA -> "&cEstán robando en " + cual;
		});
		if (Bedrock.es(j)) {
			// Lo que en Java dice el aviso del modpack.
			texto.append(Texto.de(datos(e, t)));
		}
		if (j.level().dimension() == Level.OVERWORLD) {
			texto.append(Seguimiento.rumbo(j, Vec3.atCenterOf(e.base.sitio())));
		} else {
			texto.append(Texto.de(" &f" + e.base.x + ", " + e.base.z));
		}
		float lleno = e.hasta == 0 ? 1 : Math.clamp((e.hasta - t) / (float) e.dura, 0, 1);
		if (a.barra == null) {
			a.barra = new ServerBossEvent(UUID.randomUUID(), texto, BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
		}
		a.barra.setName(texto);
		a.barra.setProgress(lleno);
		if (!a.barra.getPlayers().contains(j)) { // También al reaparecer, que es otro objeto.
			a.barra.removeAllPlayers();
			a.barra.addPlayer(j);
		}
	}

	/** «: Pepe, 95 s, 2 pilas»: quién, lo que queda y lo que lleva robado. */
	private static String datos(Estado e, int t) {
		int quedan = Math.max(0, (e.hasta - t + 19) / 20);
		return "&f: &e" + e.quien + (e.hasta == 0 ? "" : "&f, " + quedan + " s") + (e.que != Que.ABIERTA ? "" : "&f, " + (e.robadas == 1 ? "1 pila robada" : e.robadas + " pilas robadas"));
	}

	/** Si están atacando esa base, qué pasa, en una frase; o null. Para el menú de quien no tiene el aviso del modpack. */
	static String ataque(Bases.Base b) {
		Estado e = ahora.get(b);
		return e == null ? null : switch (e.que) {
			case INTRUSO -> "&cHay un intruso";
			case PIRATEO -> "&cEstán pirateando tu Centinela";
			case ABIERTA -> "&cEstán robando en tus cofres";
		} + datos(e, CalvosCraft.servidor().getTickCount());
	}

	static void olvidar(Bases.Base b) {
		INTRUSOS.remove(b);
	}
}
