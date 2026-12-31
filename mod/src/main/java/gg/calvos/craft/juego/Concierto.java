package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.GestosPayload;
import gg.calvos.craft.red.GestosPayload.Gesto;
import gg.calvos.craft.red.TecladoPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.phys.Vec3;

/**
 * Los instrumentos que se tocan nota a nota ({@link Timbre}).
 * Con el modpack, el juego de cada jugador hace sonar el suyo al instante y cuenta cada gesto (cliente/Solista y cliente/TecladoMusical); aquí se comprueba y se reparte a quienes están cerca.
 * Sin él, y en Bedrock, la nota es la altura a la que se mira: dura mientras se mantiene pulsado, y al mover la vista se liga con la siguiente.
 */
final class Concierto {
	private static final float VOLUMEN = 1.6F;
	/** Lo que dura un clic suelto y lo que tarda en bajar el instrumento, en tics; y cuánto puede estar sin dar señales quien mantiene una nota. */
	private static final int CLIC = 7, BAJA = 10, SIN_SENAL = 40;
	/** Lo que se calla entre dos notas sin ligar, en milésimas. */
	private static final int LENGUA = 45;
	/** Cuántos gestos por segundo se aceptan. */
	private static final int CUOTA = 150;
	/** La fuerza de quien toca sin el modpack, que no la elige. */
	private static final byte FUERZA = 80;

	private static final class Musico {
		final String clave;
		/** La nota que suena, o -1. */
		int n = -1;
		/** Cuándo se suelta sola o baja el instrumento. */
		int hasta;
		/** Si la toca su propio juego, si la elige con la vista mientras mantiene pulsado y si es una muestra de la tienda, que solo oye quien la pide. */
		boolean propia, vista, muestra;
		int segundo, gestos;
		/** La grabación que oyen los que no llevan el modpack, para poder pararla. */
		Identifier suena;

		Musico(String clave) {
			this.clave = clave;
		}
	}

	private static final Map<UUID, Musico> MUSICOS = new HashMap<>();
	/** A quién se avisa de cada nota que da un jugador. */
	private static final List<BiConsumer<ServerPlayer, String>> OYEN = new ArrayList<>();

	private Concierto() {
	}

	static void registrar() {
		ServerPlayNetworking.registerGlobalReceiver(GestosPayload.TYPE, (p, ctx) -> ctx.server().execute(() -> recibir(ctx.player(), p)));
	}

	/** Avisa de cada nota nueva que toca alguien, con el instrumento que es: con el modpack, sin él y en Bedrock. Las melodías que suenan solas no cuentan. */
	static void alTocar(BiConsumer<ServerPlayer, String> hace) {
		OYEN.add(hace);
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static Musico musico(ServerPlayer j, String clave) {
		Musico v = MUSICOS.get(j.getUUID());
		if (v == null || !v.clave.equals(clave)) {
			callar(j);
			v = new Musico(clave);
			MUSICOS.put(j.getUUID(), v);
		}
		return v;
	}

	/** El de quien se pone a tocar: si estaba escuchando una muestra, se para. */
	private static Musico suyo(ServerPlayer j, String clave) {
		Musico v = MUSICOS.get(j.getUUID());
		if (v != null && v.muestra) {
			callar(j);
		}
		return musico(j, clave);
	}

	/** Andar no cuesta más por ir tocando. */
	static void ligero(ItemStack i) {
		i.set(DataComponents.USE_EFFECTS, new UseEffects(true, false, 1));
	}

	/** Los que se consiguieron cuando se tocaban de otra manera se ponen al día al usarlos. */
	private static void ponerAlDia(ItemStack i) {
		if (i.has(DataComponents.USE_EFFECTS)) {
			return;
		}
		ItemStack nuevo = Feria.objeto(Feria.de(i));
		i.set(DataComponents.USE_EFFECTS, nuevo.get(DataComponents.USE_EFFECTS));
		i.set(DataComponents.CONSUMABLE, nuevo.get(DataComponents.CONSUMABLE));
		i.set(DataComponents.LORE, nuevo.get(DataComponents.LORE));
	}

	/** El clic derecho. @return si lo lleva su propio juego */
	static boolean usar(ServerPlayer j, Feria.Objeto o) {
		Timbre t = Timbre.de(o.clave());
		if (ServerPlayNetworking.canSend(j, GestosPayload.TYPE)) {
			if (t.manera() == Timbre.Manera.TECLAS) {
				suyo(j, o.clave()).propia = true;
				PianoDeCola.abrir(j);
				ServerPlayNetworking.send(j, new TecladoPayload(o.clave(), o.nombre(), Prueba.faltan(j)));
			}
			return true;
		}
		Musico v = suyo(j, o.clave());
		ponerAlDia(j.getItemInHand(Feria.manoCon(j, o.clave())));
		v.vista = true;
		v.hasta = ahora() + CLIC;
		int n = nota(j, t, true);
		if (n != v.n) {
			sonar(j, v, List.of(nota(n)), ahora() * 50);
		}
		return false;
	}

	/** Al empezar la prueba de uno de teclas, se abre ya: los segundos cuentan. */
	static void ponerse(ServerPlayer j, Feria.Objeto o) {
		Timbre t = Timbre.de(o.clave());
		if (t != null && t.manera() == Timbre.Manera.TECLAS && ServerPlayNetworking.canSend(j, GestosPayload.TYPE)) {
			usar(j, o);
		}
	}

	private static Gesto nota(int n) {
		return new Gesto(0, Instrumento.NOTA, (byte) n, FUERZA, (byte) 0);
	}

	private static Gesto calla(int hace) {
		return new Gesto(hace, Instrumento.CALLA, (byte) 0, (byte) 0, (byte) 0);
	}

	/** La nota de la altura a la que mira. */
	private static int nota(ServerPlayer j, Timbre t, boolean dice) {
		int[] escala = t.aLaVista();
		int n = escala[Feria.altura(j, escala.length)];
		if (dice) {
			j.sendSystemMessage(Texto.de("&e♪ &f" + Timbre.nombre(n) + (n >= Timbre.DO + 12 ? " &7agudo" : n < Timbre.DO ? " &7grave" : "") + Prueba.queda(j)), true);
		}
		return n;
	}

	private static void recibir(ServerPlayer j, GestosPayload p) {
		Timbre t = Timbre.de(p.instrumento());
		if (t == null || p.gestos().isEmpty() || !p.gestos().stream().allMatch(t::vale)) {
			return;
		}
		if (!Sesion.iniciada(j) || !j.isAlive() || !Feria.enMano(j, t.clave())) {
			// No es suyo, o ya no lo tiene en la mano.
			mandarCallar(j, t.clave());
			return;
		}
		Musico v = suyo(j, t.clave());
		int segundo = ahora() / 20;
		v.gestos = (v.segundo == segundo ? v.gestos : 0) + p.gestos().size();
		v.segundo = segundo;
		if (v.gestos > CUOTA) {
			return;
		}
		v.propia = true;
		v.vista = false;
		v.hasta = ahora() + SIN_SENAL;
		sonar(j, v, p.gestos(), p.reloj());
		if (t.manera() == Timbre.Manera.TECLAS && p.gestos().getLast().que() == Instrumento.CALLA) {
			// Ha cerrado el teclado.
			callar(j);
		}
	}

	/** Lo que hay que tocar en ese tic de una melodía que suena sola, con las dos manos. @param muestra si es de la tienda @return si ya ha acabado */
	static boolean sola(ServerPlayer j, String clave, Timbre.Melodia m, int tic, boolean muestra) {
		if (tic == 0) {
			callar(j);
		}
		Musico v = musico(j, clave);
		if (tic == 0) {
			v.muestra = muestra;
		} else if (v.propia) {
			// Se ha puesto a tocar.
			return true;
		}
		v.vista = false;
		boolean teclas = Timbre.de(clave).manera() == Timbre.Manera.TECLAS;
		List<Gesto> gestos = new ArrayList<>();
		int[] p = m.pasos(), o = m.otra();
		int t = 0;
		for (int i = 0; i < p.length; i += 2) {
			int n = p[i], fin = t + p[i + 1];
			if (n != Timbre.SILENCIO && fin == tic && teclas) {
				gestos.addFirst(new Gesto(0, Instrumento.SUELTA, (byte) (Timbre.DO + n), (byte) 0, (byte) 0));
			}
			if (n != Timbre.SILENCIO && t == tic) {
				// Al soplar, las notas vecinas en parte débil van ligadas; con un fuelle, todas.
				boolean ligada = v.n != Timbre.DO + n && (Timbre.de(clave).fuelle() || i % 4 == 2 && Math.abs(p[i - 2] - n) <= 2);
				if (!teclas && v.n >= 0 && !ligada) {
					gestos.add(calla(LENGUA));
				}
				gestos.add(nota(Timbre.DO + n));
				v.hasta = ahora() + p[i + 1];
			}
			t = fin;
		}
		for (int i = 0; i < o.length; i += 3) {
			byte n = (byte) (Timbre.DO + o[i + 1]);
			if (o[i + 1] == Timbre.Melodia.PEDAL || o[i + 1] == Timbre.Melodia.SIN_PEDAL) {
				if (o[i] == tic) {
					gestos.addFirst(new Gesto(0, Instrumento.PEDAL, (byte) 0, (byte) 0, (byte) 0));
				} else if (o[i] + 1 == tic && o[i + 1] == Timbre.Melodia.PEDAL) {
					gestos.add(new Gesto(0, Instrumento.PEDAL, (byte) 1, (byte) 0, (byte) 0));
				}
			} else if (o[i] == tic) {
				gestos.add(new Gesto(0, Instrumento.NOTA, n, (byte) (FUERZA * 4 / 5), (byte) 0));
			} else if (o[i] + o[i + 2] == tic) {
				gestos.addFirst(new Gesto(0, Instrumento.SUELTA, n, (byte) 0, (byte) 0));
			}
		}
		if (!gestos.isEmpty()) {
			sonar(j, v, gestos, ahora() * 50);
		}
		if (tic < t && teclas) {
			v.hasta = ahora() + CLIC;
		}
		return tic >= t;
	}

	/** Lo hace sonar para los de alrededor: quien lleva el modpack recibe los gestos y los demás, grabaciones. */
	private static void sonar(ServerPlayer j, Musico v, List<Gesto> gestos, int reloj) {
		Timbre t = Timbre.de(v.clave);
		float volumen = VOLUMEN * Prueba.volumen(j);
		GestosPayload aviso = new GestosPayload(j.getId(), v.clave, volumen, reloj, gestos);
		List<ServerPlayer> cerca = v.muestra ? List.of(j) : j.level().players().stream().filter(q -> q.distanceToSqr(j) < 256 * Math.max(1, volumen * volumen)).toList();
		List<ServerPlayer> sin = cerca.stream().filter(q -> !ServerPlayNetworking.canSend(q, GestosPayload.TYPE)).toList();
		for (ServerPlayer q : cerca) {
			if (!sin.contains(q) && !(v.propia && q == j)) {
				ServerPlayNetworking.send(q, aviso);
			}
		}
		boolean sigue = false;
		for (int i = 0; i < gestos.size(); i++) {
			Gesto g = gestos.get(i);
			if (g.que() == Instrumento.CALLA && t.fuelle() && i + 1 < gestos.size()) {
				// Una nota repetida: el fuelle no se para.
				sigue = v.n >= 0;
				v.n = -1;
			} else if (g.que() == Instrumento.NOTA && (g.n() != v.n || t.manera() == Timbre.Manera.TECLAS)) {
				boolean ligada = (v.n >= 0 || sigue) && t.manera() == Timbre.Manera.SOPLO;
				grabada(j, v, sin, t.sonido(g.n(), ligada ? 'l' : j.getRandom().nextBoolean() ? 'a' : 'b'), t.tono(g.n()), volumen, g.n());
				v.n = g.n();
				if (!v.muestra) {
					seVe(j, v);
				}
				if (v.propia || v.vista) {
					OYEN.forEach(o -> o.accept(j, v.clave));
				}
			} else if (g.que() == Instrumento.CALLA && v.n >= 0) {
				if (t.manera() == Timbre.Manera.SOPLO) {
					grabada(j, v, sin, t.sonido(v.n, 'c'), t.tono(v.n), volumen, -1);
				}
				v.n = -1;
				v.suena = null;
				if (v.propia) {
					v.hasta = ahora() + BAJA;
				}
			}
		}
	}

	/** @param n la nota, para quien solo oye los sonidos de Minecraft, o -1 si para él no hay nada */
	private static void grabada(ServerPlayer j, Musico v, List<ServerPlayer> oyentes, String cual, float tono, float volumen, int n) {
		Identifier nuevo = Identifier.fromNamespaceAndPath(CalvosCraft.ID, cual);
		boolean teclas = Timbre.de(v.clave).manera() == Timbre.Manera.TECLAS;
		for (ServerPlayer q : oyentes) {
			if (PaqueteRecursos.tiene(q) || Bedrock.es(q)) {
				if (v.suena != null && !teclas) {
					q.connection.send(new ClientboundStopSoundPacket(v.suena, SoundSource.RECORDS));
				}
				enviar(q, j, Holder.direct(SoundEvent.createVariableRangeEvent(nuevo)), volumen, tono);
			} else if (n >= 0) {
				// Los bloques de notas llegan de un fa sostenido (54) a otro dos octavas más agudo (78).
				int s = n - 54;
				enviar(q, j, parecido(v.clave), volumen, (float) Math.pow(2, ((s < 0 ? s + 12 : s > 24 ? s - 12 : s) - 12) / 12.0));
			}
		}
		v.suena = nuevo;
	}

	/** El bloque de notas que más se le parece. */
	private static Holder<SoundEvent> parecido(String clave) {
		return switch (clave) {
			case "piano" -> SoundEvents.NOTE_BLOCK_HARP;
			case "trompeta", "saxofon" -> SoundEvents.NOTE_BLOCK_TRUMPET;
			default -> SoundEvents.NOTE_BLOCK_FLUTE;
		};
	}

	private static void enviar(ServerPlayer q, ServerPlayer j, Holder<SoundEvent> s, float volumen, float tono) {
		q.connection.send(new ClientboundSoundPacket(s, SoundSource.RECORDS, j.getX(), j.getEyeY(), j.getZ(), volumen, tono, 0));
	}

	/** La nota de color, y cómo se pone el instrumento en su sitio. */
	private static void seVe(ServerPlayer j, Musico v) {
		Vec3 p = j.getEyePosition().add(Vec3.directionFromRotation(0, j.getYRot()).scale(0.7));
		// Con la cantidad a cero, el primer número es el color de la nota.
		j.level().sendParticles(ParticleTypes.NOTE, p.x, p.y + 0.5, p.z, 0, Math.floorMod(v.n - 54, 25) / 24.0, 0, 0, 1);
		if (!v.vista && !j.isUsingItem() && Feria.enMano(j, v.clave)) {
			InteractionHand mano = Feria.manoCon(j, v.clave);
			ItemStack i = j.getItemInHand(mano);
			ponerAlDia(i);
			if (i.has(DataComponents.CONSUMABLE)) {
				j.startUsingItem(mano);
			}
		}
	}

	private static void mandarCallar(ServerPlayer j, String clave) {
		if (ServerPlayNetworking.canSend(j, GestosPayload.TYPE)) {
			ServerPlayNetworking.send(j, new GestosPayload(j.getId(), clave, 0, 0, List.of()));
		}
	}

	/** Deja de tocar. */
	private static void callar(ServerPlayer j) {
		Musico v = MUSICOS.remove(j.getUUID());
		if (v == null) {
			return;
		}
		if (v.n >= 0) {
			sonar(j, v, List.of(calla(0)), ahora() * 50);
		}
		PianoDeCola.recoger(j);
		if (!v.vista && !v.muestra) {
			j.stopUsingItem();
		}
		if (v.propia) {
			mandarCallar(j, v.clave);
		}
	}

	static void salir(ServerPlayer j) {
		callar(j);
	}

	static void tick(MinecraftServer s) {
		int ahora = ahora();
		PianoDeCola.tick();
		for (UUID id : MUSICOS.keySet().toArray(UUID[]::new)) {
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			Musico v = MUSICOS.get(id);
			if (j == null) {
				MUSICOS.remove(id);
			} else if (v.propia) {
				// Se acaba la prueba, cambia de objeto o muere.
				if (!j.isAlive() || !Feria.enMano(j, v.clave) || PianoDeCola.levantado(j) || v.n >= 0 && ahora >= v.hasta && Timbre.de(v.clave).manera() == Timbre.Manera.SOPLO) {
					callar(j);
				} else if (v.n < 0 && ahora == v.hasta && Timbre.de(v.clave).manera() == Timbre.Manera.SOPLO) {
					j.stopUsingItem();
				}
			} else if (v.vista && j.isAlive() && j.isUsingItem() && Feria.enMano(j, v.clave)) {
				v.hasta = Math.max(v.hasta, ahora + 1);
				int n = ahora % 2 == 0 ? nota(j, Timbre.de(v.clave), false) : v.n;
				if (n != v.n) {
					nota(j, Timbre.de(v.clave), true);
					sonar(j, v, List.of(nota(n)), ahora * 50);
				}
			} else if (ahora >= v.hasta) {
				callar(j);
			}
		}
	}
}
