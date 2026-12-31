package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.red.SuenaPayload;
import gg.calvos.craft.red.TecladoPayload;
import gg.calvos.craft.red.TocarPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/**
 * Los instrumentos que se tocan nota a nota ({@link Timbre}).
 * Con el modpack, el clic derecho abre un teclado (cliente/TecladoMusical): quien toca se oye al instante y a los demás les llega cada nota y cuándo la suelta.
 * Sin él, y en Bedrock, la nota es la altura a la que se mira: dura mientras se mantiene pulsado, y al mover la vista se liga con la siguiente.
 */
final class Concierto {
	private static final float VOLUMEN = 1.6F;
	/** Lo que dura un clic suelto, y cuántas órdenes por segundo se aceptan del teclado. */
	private static final int CLIC = 7, CUOTA = 40;

	private static final class Voz {
		final String clave;
		int n = -1;
		/** Cuándo se suelta sola; con el teclado, nunca. */
		int hasta;
		boolean teclado, sopla;
		int segundo, ordenes;
		/** Lo que se oye sin el modpack, para poder pararlo. */
		Identifier suena;

		Voz(String clave) {
			this.clave = clave;
		}
	}

	private static final Map<UUID, Voz> VOCES = new HashMap<>();

	private Concierto() {
	}

	static void registrar() {
		ServerPlayNetworking.registerGlobalReceiver(TocarPayload.TYPE, (p, ctx) -> ctx.server().execute(() -> recibir(ctx.player(), p)));
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static Voz voz(ServerPlayer j, String clave) {
		Voz v = VOCES.get(j.getUUID());
		if (v == null || !v.clave.equals(clave)) {
			callar(j);
			v = new Voz(clave);
			VOCES.put(j.getUUID(), v);
		}
		return v;
	}

	/** El clic derecho. @return si ha abierto el teclado */
	static boolean usar(ServerPlayer j, Feria.Objeto o) {
		Voz v = voz(j, o.clave());
		if (ServerPlayNetworking.canSend(j, TecladoPayload.TYPE)) {
			v.teclado = true;
			ServerPlayNetworking.send(j, new TecladoPayload(o.clave(), o.nombre()));
			return true;
		}
		v.sopla = true;
		v.hasta = ahora() + CLIC;
		int n = Feria.nota(j);
		if (n != v.n) {
			sonar(j, v, v.n < 0 ? Timbre.NOTA : Timbre.LIGADA, n, null);
		}
		return false;
	}

	private static void recibir(ServerPlayer j, TocarPayload p) {
		Voz v = VOCES.get(j.getUUID());
		Timbre t = v == null ? null : Timbre.de(v.clave);
		if (t == null || !v.teclado || !t.vale(p.que(), p.n())) {
			return;
		}
		int segundo = ahora() / 20;
		v.ordenes = v.segundo == segundo ? v.ordenes + 1 : 1;
		v.segundo = segundo;
		if (p.que() == Timbre.CERRAR) {
			callar(j);
		} else if (Feria.enMano(j, v.clave) && (v.ordenes <= CUOTA || p.que() == Timbre.SOLTAR)) {
			sonar(j, v, p.que(), p.n(), j);
		}
	}

	/** Una nota de una melodía, que se suelta sola. */
	static void paso(ServerPlayer j, String clave, int n, int dura, boolean ligada) {
		Voz v = voz(j, clave);
		v.teclado = false;
		v.sopla = false;
		v.hasta = ahora() + dura;
		sonar(j, v, ligada && v.n >= 0 && v.n != n ? Timbre.LIGADA : Timbre.NOTA, n, null);
	}

	/** @param menos quien ya lo ha oído en su juego, o null */
	private static void sonar(ServerPlayer j, Voz v, byte que, int n, ServerPlayer menos) {
		Timbre t = Timbre.de(v.clave);
		ServerLevel nivel = j.level();
		float volumen = VOLUMEN * Prueba.volumen(j);
		SuenaPayload aviso = new SuenaPayload(j.getId(), v.clave, que, (byte) n, volumen);
		String cual = switch (que) {
			case Timbre.NOTA -> t.sonido(n, j.getRandom().nextBoolean() ? 'a' : 'b');
			case Timbre.LIGADA -> t.sonido(n, 'l');
			case Timbre.FRASE -> t.frase(n);
			default -> v.n < 0 ? null : t.sonido(v.n, 'c');
		};
		float tono = que == Timbre.FRASE ? 1 : t.tono(que == Timbre.SOLTAR ? Math.max(0, v.n) : n);
		Identifier nuevo = cual == null ? null : Identifier.fromNamespaceAndPath(CalvosCraft.ID, cual);
		for (ServerPlayer q : nivel.players()) {
			if (q == menos || q.distanceToSqr(j) >= 256 * Math.max(1, volumen * volumen)) {
				continue;
			}
			if (ServerPlayNetworking.canSend(q, SuenaPayload.TYPE)) {
				ServerPlayNetworking.send(q, aviso);
			} else if (PaqueteRecursos.tiene(q) || Bedrock.es(q)) {
				if (v.suena != null) {
					q.connection.send(new ClientboundStopSoundPacket(v.suena, SoundSource.RECORDS));
				}
				if (nuevo != null) {
					enviar(q, j, Holder.direct(SoundEvent.createVariableRangeEvent(nuevo)), volumen, tono);
				}
			} else if (que == Timbre.NOTA || que == Timbre.LIGADA) {
				enviar(q, j, SoundEvents.NOTE_BLOCK_TRUMPET, volumen, (float) Math.pow(2, (n - 12) / 12.0));
			}
		}
		boolean nota = que == Timbre.NOTA || que == Timbre.LIGADA;
		v.n = nota ? n : -1;
		v.suena = que == Timbre.SOLTAR ? null : nuevo;
		if (que != Timbre.SOLTAR) {
			Vec3 p = j.getEyePosition().add(Vec3.directionFromRotation(0, j.getYRot()).scale(0.7));
			// Con la cantidad a cero, el primer número es el color de la nota.
			nivel.sendParticles(ParticleTypes.NOTE, p.x, p.y + 0.5, p.z, 0, (nota ? n : 12) / 24.0, 0, 0, 1);
			if (!v.sopla && !j.isUsingItem() && Feria.enMano(j, v.clave)) {
				// Los demás ven cómo se la lleva a la boca.
				j.startUsingItem(Feria.manoCon(j, v.clave));
			}
		}
	}

	private static void enviar(ServerPlayer q, ServerPlayer j, Holder<SoundEvent> s, float volumen, float tono) {
		q.connection.send(new ClientboundSoundPacket(s, SoundSource.RECORDS, j.getX(), j.getEyeY(), j.getZ(), volumen, tono, 0));
	}

	/** Deja de tocar y cierra su teclado. */
	private static void callar(ServerPlayer j) {
		Voz v = VOCES.remove(j.getUUID());
		if (v == null) {
			return;
		}
		if (v.n >= 0 || v.suena != null) {
			sonar(j, v, Timbre.SOLTAR, 0, null);
		}
		if (!v.sopla) {
			j.stopUsingItem();
		}
		if (v.teclado) {
			if (ServerPlayNetworking.canSend(j, TecladoPayload.TYPE)) {
				ServerPlayNetworking.send(j, new TecladoPayload("", ""));
			}
		}
	}

	static void tick(MinecraftServer s) {
		int ahora = ahora();
		for (UUID id : VOCES.keySet().toArray(UUID[]::new)) {
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			Voz v = VOCES.get(id);
			if (j == null) {
				VOCES.remove(id);
			} else if (v.teclado) {
				// Se acaba la prueba, cambia de objeto o muere: el teclado se cierra.
				if (!j.isAlive() || !Feria.enMano(j, v.clave)) {
					callar(j);
				} else if (v.n < 0 && j.isUsingItem() && v.suena == null) {
					j.stopUsingItem();
				}
			} else if (v.sopla && j.isAlive() && j.isUsingItem() && Feria.enMano(j, v.clave)) {
				v.hasta = Math.max(v.hasta, ahora + 1);
				if (ahora % 2 == 0 && Feria.notaCallada(j) != v.n) {
					sonar(j, v, Timbre.LIGADA, Feria.nota(j), null);
				}
			} else if (ahora >= v.hasta) {
				callar(j);
			}
		}
	}
}
