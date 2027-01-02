package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Percusion;
import gg.calvos.craft.musica.Sintetizador;
import gg.calvos.craft.red.AciertoPayload;
import gg.calvos.craft.red.GestosPayload;
import gg.calvos.craft.red.GestosPayload.Gesto;
import gg.calvos.craft.red.TecladoPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.phys.Vec3;

/**
 * Los instrumentos que se tocan nota a nota ({@link Timbre}).
 * Con el modpack, el juego de cada jugador hace sonar el suyo al instante y cuenta cada gesto (cliente/Solista y cliente/TecladoMusical); aquí se comprueba y se reparte a quienes están cerca.
 * Sin él, la nota es la altura a la que se mira: dura mientras se mantiene pulsado, y al mover la vista se liga con la siguiente. En una guitarra, es un acorde.
 * En la percusión, cada clic es un golpe, y mientras se mantiene pulsado siguen sonando. En Bedrock, cada toque es una nota corta, un acorde o un golpe: su juego no avisa al soltar.
 * Quien juega con los dedos tiene teclas en la pantalla ({@link Teclas}).
 */
final class Concierto {
	private static final float VOLUMEN = 1.6F;
	/** Lo que dura un clic suelto y lo que tarda en bajar el instrumento, en tics; y cuánto puede estar sin dar señales quien mantiene una nota, y quien deja sonar un acorde. */
	private static final int CLIC = 7, BAJA = 10, SIN_SENAL = 40, RESUENA = 160;
	/** Lo que dura en Bedrock la nota de un toque, en tics: su juego no cuenta cuándo se levanta el dedo, pero repite el toque mientras no se levanta. Uno que llega tan seguido es ese mismo. */
	private static final int TOQUE = 12;
	static final int SEGUIDO = 6;
	/** Lo que se calla entre dos notas sin ligar y lo que se tarda de una cuerda a la siguiente, en milésimas. */
	private static final int LENGUA = 45, ENTRE = 11;
	/** Lo que dura, en tics, la grabación más larga de una cuerda o una tecla; y cuántas de un mismo instrumento se dejan sonar a la vez: Bedrock no pasa de 32 sonidos, entre todos. */
	private static final int DURAN = 75, JUNTAS = 20;
	/** Cuántos gestos por segundo se aceptan. */
	private static final int CUOTA = 150;
	/** En tics: lo que hay que quedarse en una nota al deslizarse para que la oiga quien no lleva el modpack. Si no, oiría una escala con todas las del camino. */
	private static final int SE_QUEDA = 2;
	/** La fuerza de quien toca sin el modpack, que no la elige, y lo que suena la mano izquierda de un acordeón al lado de la derecha. */
	private static final byte FUERZA = 80;
	private static final float IZQUIERDA = .55F;
	/** Cada cuántos tics da un golpe la percusión de quien lo mantiene pulsado sin el modpack, cada cuántos se ve una nota de color, cuánto hay que esperar para repetir un redoble grabado y lo que dura un pitido. */
	private static final int REPITE = 4, SE_VE = 4, REDOBLE = 9, PITIDO = 10;
	/** Cada cuántos tics vuelve a coger el teclado electrónico quien lo toca: así lo ve en sus manos también quien llega después. */
	private static final int SUJETA = 40;
	/** En tics, lo que sigue una base sin noticias de quien la toca; y, en milésimas, lo que tiene que apartarse de donde se esperaba para pensar que ha vuelto a empezar, y lo que se corrige como mucho cada vez. */
	private static final int SIN_NOTICIAS = 70, SALTO = 900, CORRIGE = 10;
	/** En tics: hasta cuánto después de la última nota se cuenta que alguien ha muerto tocando, y lo que se le deja para mirar cómo le ha salido. */
	private static final int AUN_TOCA = 40, REPASA = 10 * 20;
	/** A partir de cuántos grados hacia arriba o hacia abajo se da con las dos manos. */
	private static final float APARTA = 30;
	/** Cómo mueve el brazo en cada golpe, para quien no lleva el modpack. */
	private static final SwingAnimation GOLPEA = new SwingAnimation(SwingAnimationType.WHACK, 5);

	/** @param cuerda la que la ha dado, o -1 si es una tecla */
	private record Resuena(Identifier cual, int cuerda, int desde) {
	}

	private static final class Musico {
		final String clave;
		/** La nota que suena, o -1; y, sin el modpack, lo que ha elegido con la vista o, en la percusión, los tics que lleva pulsado. */
		int n = -1, elige = -1;
		/** La nota a la que se está deslizando, o -1, y cuándo se dará por buena. */
		int va = -1, llega;
		/** Cuándo se suelta sola o baja el instrumento. */
		int hasta;
		/** Si la toca su propio juego y si la elige con la vista mientras mantiene pulsado. */
		boolean propia, vista;
		/** En una muestra de la tienda, que solo oye quien la pide, de quién sale; si no, null. */
		Entity muestra;
		/** Cuánto va el reloj de su juego por delante del de aquí, en milésimas. */
		int desfase;
		int segundo, gestos;
		/** Cuándo se ha visto la última nota: un rasgueo cuenta como una. Y, en la percusión, cuándo sonó el último redoble grabado y con qué mano ha dado el último golpe. */
		int visto, redobla, mano = Percusion.ARRIBA;
		/** La grabación que oyen los que no llevan el modpack, para poder pararla; y, en una gaita, cuándo se soltó la última nota. */
		Identifier suena;
		int solto;
		/** De las cuerdas y las teclas, las grabaciones que aún suenan, de la más antigua a la más nueva. */
		final List<Resuena> resuenan = new ArrayList<>();
		/** Los que la oyen con el modpack: a quien se aleja a mitad de una nota también hay que decirle que ha acabado. */
		Set<UUID> oyen = Set.of();
		/** Cuándo llegó su último toque, en Bedrock. */
		int toco = -SEGUIDO - 1;
		/** La última nota que ha sonado, o -1. Si ha muerto tocando, cuántos tics hace, o -1; y por cuánto se multiplica entonces el tono de las grabaciones, que así también desafinan. */
		int ultima = -1, cae = -1;
		float tono = 1;
		/** Si no está tocando: ha dado un golpe con el instrumento. */
		boolean pega;
		/** La canción con base que toca, lo que se oye de ella en Bedrock, cuándo empezó, en milésimas, y cuándo se supo por última vez por dónde iba, en tics. */
		Tema tema;
		Tramos base;
		int desde, sabe;
		/** Si, en Bedrock, su parte sale de la grabación: entonces sus notas sobran ({@link Juntos}). */
		boolean deGrabacion;

		Musico(String clave) {
			this.clave = clave;
		}
	}

	private static final Map<UUID, Musico> MUSICOS = new HashMap<>();
	/** En tics: lo que se espera entre dos golpes con una guitarra, porque uno solo puede dar a varios a la vez, y lo que se quedan vibrando las cuerdas. */
	private static final int ENTRE_GOLPES = 4, VIBRA = 9;
	/** En tics: lo que aguantan los bordones de una gaita después de soltar (musica/Gaita). */
	private static final int ODRE = 18;
	/** Cómo sonó el último. */
	private static int guitarrazo;
	/** Cuándo empezó el último tic, en milésimas. */
	private static int empezo;
	/** A quién se avisa de cada nota que da un jugador. */
	private static final List<BiConsumer<ServerPlayer, String>> OYEN = new ArrayList<>();

	private Concierto() {
	}

	static void registrar() {
		ServerLivingEntityEvents.AFTER_DEATH.register((quien, fuente) -> {
			if (quien instanceof ServerPlayer j) {
				morir(j);
			}
			// El golpe que acaba con alguien no pasa por el otro aviso.
			guitarrazo(fuente, Float.MAX_VALUE);
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((quien, fuente, base, dano, bloqueado) -> {
			if (!bloqueado && dano > 0) {
				guitarrazo(fuente, base);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(GestosPayload.TYPE, (p, ctx) -> ctx.server().execute(() -> recibir(ctx.player(), p)));
		Juntos.registrar();
		ServerPlayNetworking.registerGlobalReceiver(AciertoPayload.TYPE, (p, ctx) -> ctx.server().execute(() -> {
			if (MUSICOS.containsKey(ctx.player().getUUID())) {
				Vecinos.acierto(ctx.player(), p.vale());
			}
		}));
	}

	/** Avisa de cada nota nueva que toca alguien, con el instrumento que es: con el modpack, sin él y en Bedrock. Las melodías que suenan solas no cuentan. */
	static void alTocar(BiConsumer<ServerPlayer, String> hace) {
		OYEN.add(hace);
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static int milesimas() {
		return (int) (System.nanoTime() / 1_000_000);
	}

	/** El reloj de los tics, con lo que va de este: quien toca con las teclas no espera al siguiente. */
	private static int justo() {
		return ahora() * 50 + Math.clamp(milesimas() - empezo, 0, 49);
	}

	/** Si tiene unas notas o una canción entre manos, o acaba de terminarlas: los consejos esperan. */
	static boolean tocando(ServerPlayer j) {
		Musico v = MUSICOS.get(j.getUUID());
		return Teclas.puestas(j) || v != null && (v.n >= 0 || v.base != null || ahora() - v.visto <= REPASA);
	}

	/** Si ha muerto tocando, o nada más dejar de tocar, el instrumento acaba desafinando ({@link Desafina}). */
	private static void morir(ServerPlayer j) {
		Musico v = MUSICOS.get(j.getUUID());
		if (v == null || !v.propia && !v.vista && !Teclas.puestas(j) || v.n < 0 && ahora() - v.visto > AUN_TOCA) {
			return;
		}
		callar(j);
		Musico m = new Musico(v.clave);
		m.ultima = v.ultima;
		m.cae = 0;
		MUSICOS.put(j.getUUID(), m);
	}

	/** Un tic de eso. */
	private static void desafinar(ServerPlayer j, Musico v) {
		Timbre t = Timbre.de(v.clave);
		if (j.isAlive() || v.cae > Desafina.DURA) {
			callar(j);
			return;
		}
		List<Gesto> gestos = Desafina.gestos(t, v.ultima, v.cae++);
		if (!gestos.isEmpty()) {
			v.tono = (float) Math.pow(2, gestos.getLast().dobla() / 1200.0);
			sonar(j, v, gestos, ahora() * 50);
		}
	}

	/** Quien da un golpe con una guitarra la hace sonar. @param fuerza la del golpe, antes de lo que para la armadura */
	private static void guitarrazo(DamageSource fuente, float fuerza) {
		if (!(fuente.getDirectEntity() instanceof ServerPlayer j)) {
			return;
		}
		String clave = Feria.enMano(j, InteractionHand.MAIN_HAND);
		Timbre t = Timbre.de(clave);
		Musico antes = MUSICOS.get(j.getUUID());
		if (t == null || t.manera() != Timbre.Manera.CUERDAS || antes != null && antes.pega && ahora() - antes.visto < ENTRE_GOLPES) {
			return;
		}
		callar(j);
		int cuantos = Desafina.guitarrazos(t);
		guitarrazo = (guitarrazo + 1 + j.getRandom().nextInt(cuantos - 1)) % cuantos;
		Musico v = new Musico(clave);
		v.pega = true;
		v.hasta = ahora() + VIBRA;
		MUSICOS.put(j.getUUID(), v);
		sonar(j, v, Desafina.guitarrazo(t, guitarrazo, Math.clamp(fuerza / (float) Math.max(1, j.getAttributeValue(Attributes.ATTACK_DAMAGE)), .2F, 1)), ahora() * 50);
	}

	/** La hora de quien toca, en milésimas: la de su juego o, si el instrumento lo lleva el servidor, la de los tics. Quien le oye ordena lo que le llega por ella. */
	private static int reloj(Musico v) {
		return v.propia ? milesimas() + v.desfase : ahora() * 50;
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

	/** El de quien se pone a tocar. Si estaba sonando una melodía sola, se para antes: desde que toca su propio juego ya no se le cuenta nada, y la última nota no acabaría nunca. */
	private static Musico suyo(ServerPlayer j, String clave) {
		Musico v = MUSICOS.get(j.getUUID());
		if (v != null && !v.propia && !v.vista) {
			callar(j);
		}
		return musico(j, clave);
	}

	/** Corta la melodía que suena sola, si hay alguna. */
	static void parar(ServerPlayer j) {
		Musico v = MUSICOS.get(j.getUUID());
		if (v != null && !v.propia && !v.vista) {
			callar(j);
		}
	}

	/** Andar no cuesta más por ir tocando. */
	static void ligero(ItemStack i) {
		i.set(DataComponents.USE_EFFECTS, new UseEffects(true, false, 1));
	}

	/** Los que se consiguieron cuando se tocaban de otra manera se ponen al día al usarlos. */
	private static void ponerAlDia(ServerPlayer j, ItemStack i) {
		ItemStack nuevo = Feria.objeto(Feria.de(i), j);
		copiar(i, nuevo, DataComponents.USE_EFFECTS);
		copiar(i, nuevo, DataComponents.CONSUMABLE);
		copiar(i, nuevo, DataComponents.LORE);
	}

	/** No basta con mirar si lo tiene: cualquier objeto trae algunos de serie. */
	private static <T> void copiar(ItemStack i, ItemStack nuevo, DataComponentType<T> cual) {
		T suyo = nuevo.get(cual);
		if (!Objects.equals(i.get(cual), suyo)) {
			i.set(cual, suyo);
		}
	}

	/** El clic derecho. @return si lo lleva su propio juego */
	static boolean usar(ServerPlayer j, Feria.Objeto o) {
		Timbre t = Timbre.de(o.clave());
		if (ServerPlayNetworking.canSend(j, GestosPayload.TYPE)) {
			if (t.manera() == Timbre.Manera.TECLAS) {
				suyo(j, o.clave()).propia = true;
				if (t.electronico()) {
					InteractionHand mano = Feria.manoCon(j, o.clave());
					ponerAlDia(j, j.getItemInHand(mano));
					j.startUsingItem(mano);
				} else {
					PianoDeCola.abrir(j);
				}
				ServerPlayNetworking.send(j, new TecladoPayload(o.clave(), o.nombre(), Prueba.faltan(j)));
			}
			return true;
		}
		Musico v = suyo(j, o.clave());
		ponerAlDia(j, j.getItemInHand(Feria.manoCon(j, o.clave())));
		v.vista = true;
		boolean toque = Bedrock.es(j), sigue = toque && ahora() - v.toco <= SEGUIDO;
		v.toco = ahora();
		v.hasta = ahora() + (toque && t.manera() == Timbre.Manera.SOPLO ? TOQUE : CLIC);
		if (toque) {
			alzar(j, Feria.manoCon(j, o.clave()));
		}
		if (t.manera() == Timbre.Manera.GOLPES) {
			v.elige = 0;
			golpear(j, v, true);
			return false;
		}
		int n = elige(j, t, true);
		if (toque && n == v.n && !sigue) {
			sonar(j, v, List.of(calla(0)), ahora() * 50);
		}
		if (n != v.elige || (toque ? !sigue : t.manera() == Timbre.Manera.CUERDAS)) {
			v.elige = n;
			sonar(j, v, gestos(t, n), ahora() * 50);
		}
		return false;
	}

	/** Un golpe de quien no lleva el modpack: con una mano y con la otra, o con las dos. Un silbato solo se toca de una manera. @param clic si acaba de pulsar */
	private static void golpear(ServerPlayer j, Musico v, boolean clic) {
		boolean mira = Math.abs(j.getXRot()) > APARTA;
		boolean dos = switch (v.clave) {
			case "tambor" -> mira;
			case "pandereta" -> clic || mira;
			case "castanuelas" -> clic;
			default -> false;
		};
		v.mano = v.clave.equals("silbato") ? Percusion.ABAJO : 1 - v.mano;
		sonar(j, v, List.of(new Gesto(0, Instrumento.NOTA, (byte) (dos ? Percusion.AMBOS : v.mano), FUERZA, (byte) 0)), ahora() * 50);
	}

	/** Al empezar la prueba de uno con teclas en la pantalla, salen ya: los segundos cuentan. */
	static void ponerse(ServerPlayer j, Feria.Objeto o) {
		Timbre t = Timbre.de(o.clave());
		if (t != null) {
			Teclas.abrir(j, o.clave());
		}
		if (t != null && t.manera() == Timbre.Manera.TECLAS && ServerPlayNetworking.canSend(j, GestosPayload.TYPE)) {
			usar(j, o);
		}
	}

	/** Un toque en las teclas de la pantalla. */
	static void tecla(ServerPlayer j, String clave, List<Gesto> gestos) {
		Timbre t = Timbre.de(clave);
		boolean soplo = t.manera() == Timbre.Manera.SOPLO;
		Musico v = musico(j, clave);
		v.vista = false;
		// La misma nota otra vez: se vuelve a dar.
		sonar(j, v, soplo && v.n == gestos.getFirst().n() ? Stream.concat(Stream.of(calla(LENGUA)), gestos.stream()).toList() : gestos, justo());
		v.hasta = ahora() + (soplo ? TOQUE : RESUENA);
	}

	/** Un tic de quien toca una canción con su base desde las teclas de la pantalla ({@link Pulso}), o entre varios ({@link Juntos}). @param gestos lo que le toca, que puede ser nada; @param deGrabacion si en Bedrock lo suyo sale de la grabación */
	static void lee(ServerPlayer j, String clave, List<Gesto> gestos, boolean deGrabacion) {
		Musico v = musico(j, clave);
		v.vista = false;
		v.deGrabacion = deGrabacion;
		if (!gestos.isEmpty()) {
			sonar(j, v, gestos, justo());
		}
		v.hasta = ahora() + SIN_SENAL;
	}

	/** Lo que le toca a quien está en una banda y lleva el modpack, para los que no lo llevan: lo demás ya lo cuenta su juego. */
	static void leen(ServerPlayer j, String clave, List<Gesto> gestos, boolean deGrabacion) {
		Musico v = MUSICOS.get(j.getUUID());
		if (v != null && v.clave.equals(clave)) {
			v.deGrabacion = deGrabacion;
			grabadas(j, v, gestos);
			v.deGrabacion = false;
		}
	}

	/** Levanta el dedo de una de las notas de un teclado. */
	static void suelta(ServerPlayer j, String clave, int n) {
		Musico v = MUSICOS.get(j.getUUID());
		if (v != null && v.clave.equals(clave)) {
			sonar(j, v, List.of(new Gesto(0, Instrumento.SUELTA, (byte) n, (byte) 0, (byte) 0)), justo());
		}
	}

	/** Lo que se pulsa o se golpea sigue sonando hasta que se apague o llegue otra nota. */
	static void resuena(ServerPlayer j) {
		Musico v = MUSICOS.get(j.getUUID());
		if (v != null && Timbre.de(v.clave).manera() != Timbre.Manera.SOPLO) {
			v.hasta = ahora() + RESUENA;
		}
	}

	/** Avisa de que alguien ha tocado una nota con las teclas de la pantalla. */
	static void cuenta(ServerPlayer j, String clave) {
		OYEN.forEach(o -> o.accept(j, clave));
	}

	static Gesto nota(int n) {
		return new Gesto(0, Instrumento.NOTA, (byte) n, FUERZA, (byte) 0);
	}

	/** Esa nota en una guitarra, sola: en la cuerda más fina que la tenga. */
	static Gesto cuerda(int n) {
		int c = IntStream.iterate(5, x -> x - 1).limit(6).filter(x -> Cuerdas.nota(x, 0) <= n).findFirst().orElse(0);
		return new Gesto(0, (byte) (Instrumento.CUERDA + c), (byte) n, FUERZA, (byte) 0);
	}

	private static Gesto calla(int hace) {
		return new Gesto(hace, Instrumento.CALLA, (byte) 0, (byte) 0, (byte) 0);
	}

	/** Las cuerdas de un rasgueo, de la más grave a la más aguda, con lo que se tarda en pasar de una a otra. */
	static List<Gesto> rasgueo(int[] trastes) {
		int[] suenan = IntStream.range(0, 6).filter(c -> trastes[c] != Cuerdas.MUDA).toArray();
		return IntStream.range(0, suenan.length).mapToObj(k -> new Gesto((suenan.length - 1 - k) * ENTRE, (byte) (Instrumento.CUERDA + suenan[k]), (byte) Cuerdas.nota(suenan[k], trastes[suenan[k]]), FUERZA, (byte) 0)).toList();
	}

	/** Los acordes entre los que elige quien toca la guitarra sin el modpack. */
	private static List<Cuerdas.Acorde> acordes(Timbre t) {
		return Cuerdas.de(t.clave()).series().getFirst().acordes();
	}

	private static List<Gesto> gestos(Timbre t, int elegido) {
		return t.manera() == Timbre.Manera.CUERDAS ? rasgueo(acordes(t).get(elegido).trastes()) : List.of(nota(elegido));
	}

	/** Lo que elige con la altura a la que mira: una nota o, en una guitarra, el número de un acorde. @param avisa si se escribe, salvo que lo pongan ya las teclas de la pantalla */
	private static int elige(ServerPlayer j, Timbre t, boolean avisa) {
		boolean dice = avisa && !Teclas.puestas(j);
		if (t.manera() == Timbre.Manera.CUERDAS) {
			List<Cuerdas.Acorde> l = acordes(t);
			int cual = Feria.altura(j, l.size());
			if (avisa) {
				Teclas.mira(j, cual, l.get(cual).nombre());
			}
			if (dice) {
				j.sendSystemMessage(Texto.de("&e♪ &f" + l.get(cual).nombre() + Prueba.queda(j)), true);
			}
			return cual;
		}
		int[] escala = t.aLaVista();
		int n = escala[Feria.altura(j, escala.length)];
		if (avisa) {
			Teclas.mira(j, n, "");
		}
		if (dice) {
			j.sendSystemMessage(Texto.de("&e♪ &f" + Timbre.nombre(n) + (n >= t.desde() + 12 ? " &7agudo" : n < t.desde() ? " &7grave" : "") + Prueba.queda(j)), true);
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
		v.desfase = p.reloj() - milesimas();
		int espera = ahora() + (t.manera() == Timbre.Manera.CUERDAS || t.manera() == Timbre.Manera.GOLPES ? RESUENA : SIN_SENAL);
		v.hasta = espera;
		List<Gesto> gestos = Juntos.aparta(j, p.gestos());
		if (!gestos.isEmpty() && Juntos.toca(j)) {
			cuenta(j, v, gestos, p.reloj());
		} else if (!gestos.isEmpty()) {
			sonar(j, v, gestos, p.reloj());
		}
		if (v.n >= 0) {
			// Ha soltado una nota y, en el mismo tic, ya ha empezado la siguiente.
			v.hasta = espera;
		}
		if (t.manera() == Timbre.Manera.TECLAS && p.gestos().getLast().que() == Instrumento.CALLA) {
			// Ha cerrado el teclado.
			callar(j);
		}
	}

	/** Quien toca una melodía que suena sola, o null si ha dejado de escucharla para tocar, ese instrumento u otro. */
	private static Musico solo(ServerPlayer j, String clave, int tic, Entity muestra) {
		Musico v = MUSICOS.get(j.getUUID());
		if (tic == 0) {
			callar(j);
		} else if (v != null && (v.propia || v.vista)) {
			return null;
		}
		v = musico(j, clave);
		// Siempre: entre dos notas puede haber callado, y entonces es otro.
		v.muestra = muestra;
		return v;
	}

	/** Lo que hay que tocar en ese tic de una pieza de guitarra que suena sola. @param muestra si es de la tienda, de quién sale; si no, null @return si ya ha acabado */
	static boolean sola(ServerPlayer j, String clave, Cuerdas.Pieza m, int tic, Entity muestra) {
		Musico v = solo(j, clave, tic, muestra);
		int t = 0;
		for (Cuerdas.Paso p : m.pasos()) {
			if (v != null && t == tic) {
				sonar(j, v, rasgueo(p.trastes()), ahora() * 50);
			}
			t += p.dura();
		}
		if (v != null) {
			v.hasta = ahora() + CLIC;
		}
		return v == null || tic >= t;
	}

	/** Lo que hay que tocar en ese tic de un ritmo que suena solo, con su guitarra. @param muestra si es de la tienda, de quién sale; si no, null @return si ya ha acabado */
	static boolean sola(ServerPlayer j, String clave, Compas.Ritmo m, int tic, Entity muestra) {
		Musico v = solo(j, clave, tic, muestra);
		if (v == null) {
			return true;
		}
		boolean silbato = clave.equals("silbato");
		List<Gesto> gestos = new ArrayList<>();
		int t = 0;
		for (Compas.Golpe g : m.golpes()) {
			boolean dura = silbato || g.que() == Percusion.REDOBLE;
			int va = tic - t;
			if (dura && va == g.suena()) {
				gestos.addFirst(silbato ? calla(0) : new Gesto(0, Instrumento.SUELTA, g.que(), (byte) 0, (byte) 0));
			}
			// Un pitido largo, para quien no lleva el modpack, son varios seguidos.
			if (va == 0 || silbato && va > 0 && va < g.suena() && va % PITIDO == 0) {
				gestos.add(new Gesto(0, Instrumento.NOTA, g.que(), (byte) (g.fuerte() ? FUERZA * 5 / 4 : FUERZA * 3 / 4), (byte) 0));
			}
			t += g.dura();
		}
		int u = 0;
		for (Cuerdas.Paso p : m.guitarra() == null ? List.<Cuerdas.Paso>of() : m.guitarra().pasos()) {
			if (u == tic) {
				gestos.addAll(rasgueo(p.trastes()));
			}
			u += p.dura();
		}
		if (!gestos.isEmpty()) {
			sonar(j, v, gestos, ahora() * 50);
		}
		v.hasta = ahora() + CLIC;
		return tic >= Math.max(t, u);
	}

	/** Lo que hay que tocar en ese tic de una melodía que suena sola, con las dos manos. @param muestra si es de la tienda, de quién sale; si no, null @return si ya ha acabado */
	static boolean sola(ServerPlayer j, String clave, Timbre.Melodia m, int tic, Entity muestra) {
		Musico v = solo(j, clave, tic, muestra);
		if (v == null) {
			return true;
		}
		List<Gesto> gestos = gestos(v, clave, m, tic);
		if (!gestos.isEmpty()) {
			sonar(j, v, gestos, ahora() * 50);
		}
		int acaba = IntStream.range(0, m.pasos().length / 2).map(i -> m.pasos()[2 * i + 1]).sum();
		if (tic < acaba && Timbre.de(clave).manera() == Timbre.Manera.TECLAS) {
			v.hasta = ahora() + CLIC;
		}
		return tic >= acaba;
	}

	/** Quien toca con las teclas de la pantalla va por delante de la melodía: se suelta lo que acababa en esos tics y no empieza nada más. */
	static void salta(ServerPlayer j, String clave, Timbre.Melodia m, int desde, int hasta) {
		Musico v = MUSICOS.get(j.getUUID());
		if (v != null && v.clave.equals(clave)) {
			List<Gesto> gestos = IntStream.range(desde, hasta).boxed().flatMap(tic -> gestos(v, clave, m, tic).stream()).filter(g -> g.que() == Instrumento.SUELTA || g.que() == Instrumento.PEDAL).toList();
			if (!gestos.isEmpty()) {
				sonar(j, v, gestos, justo());
			}
		}
	}

	/** Lo que empieza y lo que acaba en ese tic de una melodía. */
	private static List<Gesto> gestos(Musico v, String clave, Timbre.Melodia m, int tic) {
		boolean teclas = Timbre.de(clave).manera() == Timbre.Manera.TECLAS;
		List<Gesto> gestos = new ArrayList<>();
		if (tic == 0 && m.baile() != null) {
			gestos.add(new Gesto(0, Instrumento.PEDAL, (byte) m.baile().registro, (byte) 0, (byte) 0));
		} else if (tic == 0 && Timbre.de(clave).electronico()) {
			gestos.add(new Gesto(0, Instrumento.SONIDO, (byte) Sintetizador.ELECTRICO, (byte) 0, (byte) 0));
		}
		int[] p = m.pasos(), o = m.otra();
		int t = 0, suyo = Timbre.de(clave).desde();
		for (int i = 0; i < p.length; i += 2) {
			int n = p[i], fin = t + p[i + 1];
			if (n != Timbre.SILENCIO && fin == tic && teclas) {
				gestos.addFirst(new Gesto(0, Instrumento.SUELTA, (byte) (suyo + n), (byte) 0, (byte) 0));
			}
			if (n != Timbre.SILENCIO && t == tic) {
				// Al soplar, las notas vecinas en parte débil van ligadas; con un fuelle, todas.
				boolean ligada = v.n != suyo + n && !Timbre.de(clave).vara() && (Timbre.de(clave).fuelle() || m.baile() != null || i % 4 == 2 && Math.abs(p[i - 2] - n) <= 2);
				if (!teclas && v.n >= 0 && !ligada) {
					gestos.add(calla(LENGUA));
				}
				gestos.add(nota(suyo + n));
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
		return gestos;
	}

	private static float volumen(ServerPlayer j) {
		return VOLUMEN * Prueba.volumen(j);
	}

	/** Los que lo oyen. @param con si llevan el modpack */
	private static List<ServerPlayer> cerca(ServerPlayer j, Musico v, boolean con) {
		float volumen = volumen(j);
		// Quien ha muerto deja de estar en el mundo antes de que acabe de sonar lo suyo.
		List<ServerPlayer> todos = v.muestra != null ? List.of(j)
			: Stream.concat(j.isRemoved() ? Stream.of(j) : Stream.empty(), j.level().players().stream().filter(q -> q.distanceToSqr(j) < 256 * Math.max(1, volumen * volumen))).distinct().toList();
		return todos.stream().filter(q -> ServerPlayNetworking.canSend(q, GestosPayload.TYPE) == con).toList();
	}

	/** Una nota que empieza, o a la que se pasa desde otra: la grabación, para quien no lleva el modpack, y lo que se ve. */
	private static void empieza(ServerPlayer j, Musico v, List<ServerPlayer> sin, int n, char letra, float volumen) {
		Timbre t = Timbre.de(v.clave);
		grabada(j, v, sin, t.sonido(n, letra), t.tono(n) * v.tono, volumen, n);
		v.n = v.ultima = n;
		v.va = -1;
		v.visto = ahora();
		if (v.muestra != j && !v.pega) {
			seVe(j, v);
		}
		if (v.propia || v.vista) {
			OYEN.forEach(o -> o.accept(j, v.clave));
		}
	}

	/** La grabación de una nota que sigue a otra sin soltar: viene de una más grave o de una más aguda. */
	private static char liga(int antes, int n) {
		return n < antes ? 'm' : 'l';
	}

	/** Lo hace sonar para los de alrededor: quien lleva el modpack recibe los gestos y los demás, grabaciones. */
	private static void sonar(ServerPlayer j, Musico v, List<Gesto> gestos, int reloj) {
		cuenta(j, v, gestos, reloj);
		gestos.stream().filter(g -> g.que() == Instrumento.TEMA).forEach(g -> acompana(v, g));
		grabadas(j, v, gestos);
	}

	/** A quienes llevan el modpack: el sonido lo hace el juego de cada uno. */
	private static void cuenta(ServerPlayer j, Musico v, List<Gesto> gestos, int reloj) {
		Timbre t = Timbre.de(v.clave);
		float volumen = volumen(j);
		if (v.propia || v.vista || v.muestra == null && Teclas.toca(j)) {
			Vecinos.oyen(j, t, gestos);
		}
		int quien = quien(j, v).getId();
		GestosPayload aviso = new GestosPayload(quien, v.clave, volumen, reloj, gestos);
		Set<UUID> antes = v.oyen;
		v.oyen = new HashSet<>();
		for (ServerPlayer q : cerca(j, v, true)) {
			if (!(v.propia && q == j)) {
				ServerPlayNetworking.send(q, aviso);
				v.oyen.add(q.getUUID());
			}
		}
		antes.stream().filter(id -> !v.oyen.contains(id)).map(CalvosCraft.servidor().getPlayerList()::getPlayer).filter(q -> q != null && ServerPlayNetworking.canSend(q, GestosPayload.TYPE))
			.forEach(q -> ServerPlayNetworking.send(q, new GestosPayload(quien, v.clave, volumen, reloj, List.of(calla(0)))));
	}

	/** La base de la canción que toca. La de quien lleva el modpack la pone su juego; la de quien juega en Bedrock sale de aquí, a trozos. */
	private static void acompana(Musico v, Gesto g) {
		Tema t = v.muestra == null && g.n() != Tema.NINGUNO ? Tema.de(g.n()) : null;
		int desde = milesimas() - Tema.momento(g.fuerza(), g.dobla()), cambia = desde - v.desde;
		if (t != v.tema) {
			sinBase(v);
			v.tema = t;
			v.base = t == null ? null : Tramos.de(t);
			v.desde = desde;
		} else {
			// Cada aviso tarda lo suyo en llegar: se corrige poco a poco, para que no se note.
			v.desde = Math.abs(cambia) > SALTO ? desde : v.desde + Math.clamp(cambia / 4, -CORRIGE, CORRIGE);
		}
		v.sabe = ahora();
	}

	private static void sinBase(Musico v) {
		if (v.base != null) {
			v.base.para();
		}
		v.base = null;
		v.tema = null;
	}

	/** A los demás, la grabación de cada nota. */
	private static void grabadas(ServerPlayer j, Musico v, List<Gesto> gestos) {
		Timbre t = Timbre.de(v.clave);
		float volumen = volumen(j);
		List<ServerPlayer> todos = cerca(j, v, false), java = todos.stream().filter(q -> !Bedrock.es(q)).toList(), sin = v.deGrabacion ? java : todos;
		// Con la melodía en la base, en Bedrock solo se añaden los rasgueos.
		List<ServerPlayer> notas = v.base != null && v.base.conMelodia() && t.manera() == Timbre.Manera.CUERDAS ? java : sin;
		boolean sigue = false;
		v.resuenan.removeIf(r -> ahora() - r.desde > DURAN);
		// Una cuerda no da dos notas a la vez: al tocarla otra vez, la de antes se calla.
		calla(v, sin, r -> gestos.stream().anyMatch(g -> g.que() == r.cuerda));
		for (int i = 0; i < gestos.size(); i++) {
			Gesto g = gestos.get(i);
			boolean cuerda = g.que() >= Instrumento.CUERDA && g.que() < Instrumento.TAPA;
			if (t.manera() == Timbre.Manera.GOLPES) {
				if (cuerda) {
					Timbre guitarra = Timbre.de("guitarra");
					grabada(j, v, sin, guitarra.sonido(g.n(), 'a'), guitarra.tono(g.n()), volumen * .42F * brio(g, 20), -1);
					v.resuenan.add(new Resuena(v.suena, g.que(), ahora()));
				} else {
					golpe(j, v, sin, g, volumen);
				}
				continue;
			}
			if ((g.que() == Instrumento.NOTA || g.que() == Instrumento.SUELTA) && t.izquierda(g.n())) {
				if (g.que() == Instrumento.NOTA) {
					Holder<SoundEvent> boton = Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "instrumento." + v.clave + "_" + g.n() + "a")));
					sin.stream().filter(q -> PaqueteRecursos.tiene(q) || Bedrock.es(q)).forEach(q -> enviar(q, quien(j, v), boton, volumen * IZQUIERDA, 1));
				}
				continue;
			}
			if (g.que() == Instrumento.CALLA && t.fuelle() && gestos.subList(i + 1, gestos.size()).stream().anyMatch(x -> x.que() == Instrumento.NOTA && !t.izquierda(x.n()))) {
				// Una nota repetida: el fuelle no se para.
				sigue = v.n >= 0;
				v.n = -1;
			} else if (g.que() == Instrumento.DESLIZA && v.n >= 0) {
				if (g.n() != v.va) {
					v.va = g.n() == v.n ? -1 : g.n();
					v.llega = ahora() + SE_QUEDA;
				}
			} else if (cuerda || g.que() == Instrumento.NOTA && (g.n() != v.n || t.manera() == Timbre.Manera.TECLAS)) {
				float suya = cuerda ? volumen * (v.clave.equals("electrica") ? .5F : .33F) * brio(g, 20) : volumen;
				if (cuerda && v.visto == ahora()) {
					// Otra cuerda del mismo rasgueo.
					grabada(j, v, sin, t.sonido(g.n(), 'a'), t.tono(g.n()), suya, g.n());
					v.resuenan.add(new Resuena(v.suena, g.que(), ahora()));
					v.n = g.n();
					continue;
				}
				// Al odre de una gaita todavía le queda aire: los bordones no han dejado de sonar.
				boolean ligada = (v.n >= 0 || sigue || t.fuelle() && v.suena != null && ahora() - v.solto < ODRE) && t.manera() == Timbre.Manera.SOPLO;
				empieza(j, v, cuerda ? sin : notas, g.n(), ligada ? liga(v.n, g.n()) : j.getRandom().nextBoolean() ? 'a' : 'b', suya);
				if (cuerda || t.manera() == Timbre.Manera.TECLAS) {
					v.resuenan.add(new Resuena(v.suena, cuerda ? g.que() : -1, ahora()));
					if (v.resuenan.size() > JUNTAS) {
						Resuena vieja = v.resuenan.getFirst();
						calla(v, sin, r -> r == vieja);
					}
				}
			} else if (g.que() == Instrumento.CALLA && v.n >= 0) {
				if (t.manera() == Timbre.Manera.SOPLO) {
					grabada(j, v, sin, t.sonido(v.n, 'c'), t.tono(v.n), volumen, -1);
				}
				v.n = v.va = -1;
				v.suena = t.fuelle() ? v.suena : null;
				v.solto = ahora();
				if (v.propia) {
					v.hasta = ahora() + BAJA;
				}
			}
		}
	}

	/** Se callan por su nombre: la que comparte grabación con otra que aún tiene que sonar se queda hasta que se apaga sola. */
	private static void calla(Musico v, List<ServerPlayer> oyentes, Predicate<Resuena> cuales) {
		Set<Identifier> van = v.resuenan.stream().filter(cuales).map(Resuena::cual).collect(Collectors.toSet());
		if (v.resuenan.removeIf(cuales)) {
			v.resuenan.forEach(r -> van.remove(r.cual));
			van.forEach(c -> oyentes.stream().filter(q -> PaqueteRecursos.tiene(q) || Bedrock.es(q)).forEach(q -> q.connection.send(new ClientboundStopSoundPacket(c, SoundSource.RECORDS))));
		}
	}

	/** Un golpe de la percusión. El roce solo lo oyen quienes llevan el modpack. */
	private static void golpe(ServerPlayer j, Musico v, List<ServerPlayer> sin, Gesto g, float volumen) {
		boolean silbato = v.clave.equals("silbato");
		if (g.que() == Instrumento.CALLA) {
			v.n = -1;
			v.hasta = v.propia ? ahora() + BAJA : v.hasta;
			if (silbato && v.suena != null) {
				// Un golpe se deja sonar; un pitido acaba cuando se deja de soplar.
				sin.stream().filter(q -> PaqueteRecursos.tiene(q) || Bedrock.es(q)).forEach(q -> q.connection.send(new ClientboundStopSoundPacket(v.suena, SoundSource.RECORDS)));
				v.suena = null;
				v.redobla = 0;
			}
			return;
		}
		if (g.que() != Instrumento.NOTA || g.n() > Percusion.REDOBLE) {
			return;
		}
		if (g.n() == Percusion.AMBOS && v.clave.equals("castanuelas")) {
			// Cada mano tiene su grabación.
			golpe(j, v, sin, new Gesto(g.hace(), g.que(), (byte) Percusion.ABAJO, g.fuerza(), g.dobla()), volumen);
			golpe(j, v, sin, new Gesto(g.hace(), g.que(), (byte) Percusion.ARRIBA, g.fuerza(), g.dobla()), volumen);
			return;
		}
		boolean dura = silbato || g.n() == Percusion.REDOBLE;
		v.n = g.n();
		if (!dura || ahora() - v.redobla >= REDOBLE) {
			v.redobla = dura ? ahora() : v.redobla;
			grabada(j, v, sin, Timbre.de(v.clave).sonido(g.n(), j.getRandom().nextBoolean() ? 'a' : 'b'), 1, Math.min(volumen, volumen * 2.15F * brio(g, 25)), g.n() == Percusion.ABAJO ? 66 : 69);
			if (v.muestra == null && !silbato) {
				// Con el modpack, cada mano da su golpe (cliente/Agarre). Sin él, se mueve el brazo.
				sin.forEach(q -> q.connection.send(new ClientboundSwingAnimationPacket(j, g.n() == Percusion.ARRIBA ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, GOLPEA)));
			}
		}
		if (ahora() - v.visto < SE_VE) {
			return;
		}
		v.visto = ahora();
		if (v.muestra != j) {
			seVe(j, v);
		}
		if (v.propia || v.vista) {
			OYEN.forEach(o -> o.accept(j, v.clave));
		}
	}

	/** @param margen los decibelios que hay entre lo más flojo y lo más fuerte @return por cuánto se multiplica el volumen */
	private static float brio(Gesto g, float margen) {
		return (float) Math.pow(10, -margen * (1 - g.fuerza() / 127F) / 20);
	}

	/** @param n la nota, para quien solo oye los sonidos de Minecraft, o -1 si para él no hay nada */
	private static void grabada(ServerPlayer j, Musico v, List<ServerPlayer> oyentes, String cual, float tono, float volumen, int n) {
		Identifier nuevo = Identifier.fromNamespaceAndPath(CalvosCraft.ID, cual);
		boolean soplo = Timbre.de(v.clave).manera() == Timbre.Manera.SOPLO;
		for (ServerPlayer q : oyentes) {
			if (PaqueteRecursos.tiene(q) || Bedrock.es(q)) {
				if (v.suena != null && soplo) {
					q.connection.send(new ClientboundStopSoundPacket(v.suena, SoundSource.RECORDS));
				}
				enviar(q, quien(j, v), Holder.direct(SoundEvent.createVariableRangeEvent(nuevo)), volumen, tono);
			} else if (n >= 0) {
				// Los bloques de notas llegan de un fa sostenido (54) a otro dos octavas más agudo (78).
				int s = n < 54 ? Math.floorMod(n - 54, 12) : n > 78 ? 12 + Math.floorMod(n - 54, 12) : n - 54;
				enviar(q, quien(j, v), parecido(v.clave), volumen, (float) Math.pow(2, (s - 12) / 12.0));
			}
		}
		v.suena = nuevo;
	}

	/** El bloque de notas que más se le parece. */
	private static Holder<SoundEvent> parecido(String clave) {
		return switch (clave) {
			case "piano" -> SoundEvents.NOTE_BLOCK_HARP;
			case "trompeta", "saxofon" -> SoundEvents.NOTE_BLOCK_TRUMPET;
			case "guitarra", "electrica" -> SoundEvents.NOTE_BLOCK_GUITAR;
			case "tambor" -> SoundEvents.NOTE_BLOCK_SNARE;
			case "maracas", "castanuelas" -> SoundEvents.NOTE_BLOCK_HAT;
			case "pandereta" -> SoundEvents.NOTE_BLOCK_CHIME;
			case "triangulo" -> SoundEvents.NOTE_BLOCK_BELL;
			case "cencerro" -> SoundEvents.NOTE_BLOCK_COW_BELL;
			case "bocina" -> SoundEvents.NOTE_BLOCK_DIDGERIDOO;
			case "acordeon" -> SoundEvents.NOTE_BLOCK_BIT;
			case "keytar" -> SoundEvents.NOTE_BLOCK_PLING;
			default -> SoundEvents.NOTE_BLOCK_FLUTE;
		};
	}

	private static void enviar(ServerPlayer q, Entity de, Holder<SoundEvent> s, float volumen, float tono) {
		q.connection.send(new ClientboundSoundPacket(s, SoundSource.RECORDS, de.getX(), de.getEyeY(), de.getZ(), volumen, tono, 0));
	}

	/** De quién sale lo que toca: en una muestra, de quien atiende la tienda. */
	private static Entity quien(ServerPlayer j, Musico v) {
		return v.muestra == null ? j : v.muestra;
	}

	/** La nota de color, y cómo se pone el instrumento en su sitio. */
	private static void seVe(ServerPlayer j, Musico v) {
		Entity de = quien(j, v);
		Vec3 p = de.getEyePosition().add(Vec3.directionFromRotation(0, de.getYRot()).scale(0.7));
		// Con la cantidad a cero, el primer número es el color de la nota.
		int color = Timbre.de(v.clave).manera() == Timbre.Manera.GOLPES ? j.getRandom().nextInt(25) : Math.floorMod(v.n - 54, 25);
		for (ServerPlayer q : v.muestra == null ? j.level().players() : List.of(j)) {
			if (q != j || v.muestra != null || !v.propia && !Bedrock.es(j)) {
				// Quien toca con el modpack ya ve la suya, y en Bedrock ve sus teclas: esta le taparía la vista.
				j.level().sendParticles(q, ParticleTypes.NOTE, false, false, p.x, p.y + 0.5, p.z, 0, color / 24.0, 0, 0, 1);
			}
		}
		if (v.muestra == null && !v.vista && v.cae < 0 && !j.isUsingItem() && Feria.enMano(j, v.clave)) {
			InteractionHand mano = Feria.manoCon(j, v.clave);
			ItemStack i = j.getItemInHand(mano);
			ponerAlDia(j, i);
			alzar(j, mano);
		}
	}

	/** Lo levanta para tocar. En Bedrock, solo a la vista de los demás: mientras Geyser creyera que lo está usando, no dejaría pasar ningún toque más. */
	private static void alzar(ServerPlayer j, InteractionHand mano) {
		if (j.isUsingItem() || !j.getItemInHand(mano).has(DataComponents.CONSUMABLE)) {
			return;
		}
		if (!Bedrock.es(j)) {
			j.startUsingItem(mano);
			return;
		}
		contar(j, true);
		j.startUsingItem(mano);
		contar(j, false);
	}

	/** Lo que ha cambiado a la vista, ya y sin esperar al final del tic. @param suyo si también se le cuenta a él */
	private static void contar(ServerPlayer j, boolean suyo) {
		List<SynchedEntityData.DataValue<?>> cambios = j.getEntityData().packDirty();
		if (cambios != null) {
			ClientboundSetEntityDataPacket p = new ClientboundSetEntityDataPacket(j.getId(), cambios);
			j.level().getChunkSource().sendToTrackingPlayers(j, p);
			if (suyo) {
				j.connection.send(p);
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
			sonar(j, v, List.of(calla(0)), reloj(v));
		}
		sinBase(v);
		Juntos.salir(j);
		PianoDeCola.recoger(j);
		if (v.muestra == null && (!v.vista || Bedrock.es(j))) {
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
		empezo = milesimas();
		PianoDeCola.tick();
		Juntos.tick(s);
		for (UUID id : MUSICOS.keySet().toArray(UUID[]::new)) {
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			Musico v = MUSICOS.get(id);
			if (j == null || v.base != null && ahora - v.sabe > SIN_NOTICIAS) {
				sinBase(v);
			} else if (v.base != null) {
				v.base.va(quien(j, v), empezo - v.desde);
			}
			if (j == null) {
				MUSICOS.remove(id);
			} else if (v.cae >= 0) {
				desafinar(j, v);
			} else if (v.propia) {
				boolean teclas = Timbre.de(v.clave).manera() == Timbre.Manera.TECLAS;
				if (!j.isAlive() || !Feria.enMano(j, v.clave) || PianoDeCola.levantado(j)) {
					// Se acaba la prueba, cambia de objeto o muere.
					callar(j);
				} else if (!teclas && v.n >= 0 && ahora >= v.hasta) {
					// Su juego no da señales: los demás dejan de oír la nota. Si ha sido un tirón, él sigue por donde iba.
					sonar(j, v, List.of(calla(0)), reloj(v));
				} else if (!teclas && v.n < 0 && ahora == v.hasta) {
					j.stopUsingItem();
				} else if (Timbre.de(v.clave).electronico()) {
					// Con sus teclas en la pantalla lo sujeta, aunque haya soltado el botón del ratón.
					if (j.getTicksUsingItem() > SUJETA) {
						j.stopUsingItem();
					}
					j.startUsingItem(Feria.manoCon(j, v.clave));
				} else if (v.va >= 0 && v.n >= 0 && ahora >= v.llega) {
					empieza(j, v, cerca(j, v, false), v.va, liga(v.n, v.va), volumen(j));
				}
			} else if (v.vista && j.isAlive() && (Bedrock.es(j) ? ahora < v.hasta : j.isUsingItem()) && Feria.enMano(j, v.clave)) {
				v.hasta = Math.max(v.hasta, ahora + 1);
				Timbre t = Timbre.de(v.clave);
				if (t.manera() == Timbre.Manera.GOLPES) {
					if (Bedrock.es(j)) {
						// Un toque, un golpe.
						continue;
					}
					int lleva = v.elige++;
					if (lleva > 0 && lleva % (v.clave.equals("silbato") ? PITIDO : REPITE) == 0 && !v.clave.equals("triangulo")) {
						golpear(j, v, false);
					}
					continue;
				}
				int n = ahora % 2 == 0 ? elige(j, t, false) : v.elige;
				if (n != v.elige) {
					v.elige = elige(j, t, true);
					sonar(j, v, gestos(t, n), ahora * 50);
				}
			} else if (ahora >= v.hasta) {
				callar(j);
			}
		}
	}
}
