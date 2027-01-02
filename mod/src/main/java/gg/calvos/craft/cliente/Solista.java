package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Compas;
import gg.calvos.craft.juego.Conjunta;
import gg.calvos.craft.juego.Cuerdas;
import gg.calvos.craft.juego.Pista;
import gg.calvos.craft.juego.Prueba;
import gg.calvos.craft.juego.Repertorio.Ficha;
import gg.calvos.craft.juego.Repertorio;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre.Escala;
import gg.calvos.craft.juego.Timbre.Melodia;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Bajos;
import gg.calvos.craft.musica.Boca;
import gg.calvos.craft.musica.Dedo;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Mano;
import gg.calvos.craft.red.GestosPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Tocar la trompeta y los demás instrumentos de soplo o de arco, sin ventanas. Suena mientras se mantiene el clic derecho; el ratón, arriba y abajo, cambia de nota, y la rueda, la fuerza.
 * La mano se mueve sin escalones ({@link Mano}), pero suena una nota detrás de otra, sin las del camino ({@link Dedo}). Solo la trompeta va con ella: mientras no se suelta, se desliza, y cada clic
 * empieza una nota limpia. Si la mano sacude la nota, vibra, y con algunos también se puede doblar o dejar caer ({@link Boca}). Se puede andar y mirar a los lados. Agachado, el clic cambia entre tocar libre y seguir una melodía. Lo que se ve, en {@link Partitura}.
 * La mano izquierda del acordeón acompaña sola ({@link Bajos}).
 * Con una canción ({@link Actuacion}), la base suena sola y las notas no esperan.
 * En las guitarras, el ratón rasguea ({@link Rasgueo}), salvo en los solos de la eléctrica, que se tocan como los demás; en la percusión, golpea o agita ({@link Golpeo}).
 * Las canciones de la eléctrica se tocan con los números y el clic ({@link Riff}).
 */
public final class Solista {
	/** Cuántos grados giraría la vista con lo que hay que mover el ratón para subir un semitono. */
	static final float GRADOS = 5;
	/** En milésimas: lo que el ratón sigue siendo del instrumento al soltar, lo que los números siguen siendo de los acordes y lo que se tarda en volver a abrir puertas en vez de tocar. */
	private static final int SUJETA = 550, ELIGE = 2500, SIGUE = 3000;
	/** Cada cuánto se cuenta que la nota sigue, y lo mínimo entre dos avisos de lo que cambia dentro de ella. */
	private static final int LATIDO = 500, MINIMO = 24;
	/** Lo que se calla al repetir una nota, y lo que dura un tic. */
	private static final int LENGUA = 45, TIC = 50;
	/** Cuánto sigue el baile de la mano izquierda al soltar el clic, en segundos: así no se para entre dos notas. */
	private static final float SIGUE_EL_BAILE = .36F;
	/** Lo que se sigue viendo, en milésimas, al dejar de tocar. */
	static final int SE_VE = 5000;
	/** Hace tanto que es como si nunca lo hubiera tocado. */
	private static final long NUNCA = Long.MIN_VALUE / 2;
	/** La nota más grave de los solos: por debajo están los acordes. */
	private static final int SOLO = 52;

	/**
	 * Lo que se puede tocar con ese instrumento. @param melodia la que se sigue, o null si se toca libre; @param serie los acordes que se rasguean y pieza, la que se sigue en una guitarra, o null;
	 * @param ritmo el que se sigue en la percusión sin base, o null; @param tema la canción con su base, o null, y rasguea, si de ella se tocan los acordes en vez de la melodía
	 */
	record Modo(Ficha ficha, Escala escala, Melodia melodia, Cuerdas.Serie serie, Cuerdas.Pieza pieza, Compas.Ritmo ritmo, Tema tema, boolean rasguea) {
		static Modo libre(Escala e) {
			return new Modo(Repertorio.libre(e == null ? "" : e.nombre()), e, null, null, null, null, null, false);
		}

		static Modo de(Melodia m) {
			return new Modo(Repertorio.de(m.nombre()), m.escala(), m, null, null, null, null, false);
		}

		static Modo de(Cuerdas.Serie s) {
			return new Modo(Repertorio.libre(s.nombre()), null, null, s, null, null, null, true);
		}

		static Modo de(Cuerdas.Pieza p) {
			return new Modo(Repertorio.de(p.nombre()), null, null, null, p, null, null, true);
		}

		static Modo de(Compas.Ritmo r) {
			return new Modo(Repertorio.de(r.nombre()), null, null, null, null, r, null, false);
		}

		static Modo de(Tema t, boolean rasguea) {
			return new Modo(Repertorio.de(t), null, null, null, null, null, t, rasguea);
		}
	}

	private static Timbre timbre;
	private static Orquesta.Musico musico;
	private static List<Modo> modos = List.of();
	private static int modo;
	private static int[] escala = {};
	private static Mano mano;
	/** Lo que se le hace a cada nota si el instrumento la hace vibrar; si no, null. Y lo último que se ha contado de cuánto se sacude. */
	private static Boca boca;
	private static float sacudida;
	/** El que elige la nota. */
	private static Dedo dedo;
	/** La mano izquierda de un acordeón, o null. Y por dónde va, en milésimas, o -1 si está parada, y cuánto hace que no suena la melodía. */
	private static Bajos bajos;
	private static float compas = -1, callado;
	private static float fuerza = .62F;
	/** El aire de quien toca, y con qué fuerza sopla de verdad ahora: la de siempre, menos la que se pierde al quedarse sin él. */
	static final Aliento ALIENTO = new Aliento();
	private static float soplo;
	private static boolean pulsaba, sopla, suena, cede, nada;
	/** Avanzando, los clics que empezaron y acabaron entre dos imágenes y aún no han sonado, y los que se han visto y el juego aún no ha contado. */
	private static int rapidos, vistos;
	/** Si alguien espera oírla: entonces, el clic no abre su tienda. */
	private static boolean encargo;
	private static boolean dejado, agachado;
	/** Cuánto dura un gallo, en segundos, y cuándo le han dado el último golpe. */
	private static final float GALLO = .42F;
	private static long golpeado = NUNCA;
	private static boolean dolia;
	private static long antes, ultima = NUNCA, cogido = NUNCA, calla;
	private static final Set<Timbre> AFINADOS = new HashSet<>();
	/** Las maneras de tocar lo mismo: en una guitarra, sus acordes; eligiendo cada nota; o avanzando, en la que cada golpe es la siguiente ({@link Avance}). */
	private enum Manera {
		RASGUEAR("rasguear"), ELEGIR("elegir las notas"), AVANZAR("avanzar tocando");

		final String nombre;

		Manera(String nombre) {
			this.nombre = nombre;
		}
	}

	/** La que se ha elegido con cada instrumento. Vale para todo lo que se pueda tocar así; lo demás se toca de la única manera que tiene. */
	private static final Map<Timbre, Manera> MANERAS = new HashMap<>();
	/** Cómo se toca lo de ahora, y todas las maneras de tocarlo. */
	private static Manera manera = Manera.ELEGIR;
	private static List<Manera> puede = List.of();
	/** Cuándo se ha enseñado el título por última vez, al elegir lo que se toca o al empezar a tocar, lo que se queda aunque ya suene, en milésimas, y cuánto de eso lleva debajo quién la escribió. */
	private static long presentado = NUNCA;
	/** Cuándo se paró a mitad una canción. */
	private static long parada = NUNCA;
	static final int PRESENTA = 4500, FIRMA = 2400;
	/** Lo que la tecla de soltar objetos sigue sin soltar la guitarra después de quitarse lo que se ve, en milésimas. */
	private static final int SIN_SOLTAR = 10_000;
	static final Apuntes APUNTES = new Apuntes();
	/** Qué números tiene pulsados: el acorde se elige al pulsar, sin esperar al siguiente tic. */
	private static final boolean[] NUMEROS = new boolean[6];
	/** Cuándo se ha visto pulsado cada uno por última vez, y el clic; y cuánto hay que esperar para saber que otro aviso del juego no es el mismo, en milésimas. */
	private static final long[] VISTO = new long[7];
	private static final int OTRO = 150;
	/** Lo último que se ha contado, para no repetirlo: cuándo, qué, y con qué fuerza y altura. */
	private static long contado;
	private static int contada = -1;
	private static float suFuerza, suDobla;

	// La melodía que se sigue.
	private static int van, toques, alEmpezar;
	private static boolean empezada, completa;
	private static float lleva;
	/** Avanzando, lo que la lleva, y qué paso de la melodía es cada una de sus notas; si no, null. Cuál suena y con qué fuerza. */
	private static Avance avance;
	private static int[] pasos;
	private static Muneca muneca;
	private static float brio, golpe;
	/** Avanzando, lo que la luz bota hacia donde ha dado la mano, en semitonos; cuánto de eso al dar, y lo deprisa que vuelve, por segundo. */
	private static final float BOTA = 2.4F, VUELVE = 11;
	private static float bote;
	private static int indice;

	private Solista() {
	}

	static void registrar() {
		PayloadTypeRegistry.serverboundPlay().register(GestosPayload.TYPE, GestosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(GestosPayload.TYPE, GestosPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(GestosPayload.TYPE, (p, contexto) -> {
			if (p.gestos().isEmpty()) {
				sinPermiso();
				TecladoMusical.cerrar();
			} else {
				Orquesta.recibir(p);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			tic(mc);
			Cancionero.mira();
			Orquesta.tic(mc);
		});
	}

	static long ahora() {
		return System.nanoTime() / 1_000_000;
	}

	/** El que lleva en la mano, si se toca así y el servidor lo entiende. */
	private static Timbre enMano(Minecraft mc) {
		if (mc.player == null || mc.player.isSpectator() || !mc.player.isAlive() || !ClientPlayNetworking.canSend(GestosPayload.TYPE)) {
			return null;
		}
		for (InteractionHand m : InteractionHand.values()) {
			Timbre t = de(mc.player.getItemInHand(m));
			if (t != null) {
				return t;
			}
		}
		return null;
	}

	private static Timbre de(ItemStack i) {
		Identifier modelo = i.isEmpty() ? null : i.get(DataComponents.ITEM_MODEL);
		Timbre t = modelo == null || !modelo.getNamespace().equals(CalvosCraft.ID) || !modelo.getPath().startsWith("arma/") ? null : Timbre.de(modelo.getPath().substring(5));
		return t != null && t.manera() != Timbre.Manera.TECLAS ? t : null;
	}

	// ---- El clic ----

	public static void encargo(boolean si) {
		encargo = si;
	}

	/** Si apunta a algo que el clic derecho abre o acciona. Con un encargo, o al probar un instrumento en la tienda, el clic es una nota aunque tenga delante a un vecino. */
	private static boolean apuntaAAlgo(Minecraft mc) {
		boolean nota = encargo || sello(mc).startsWith(Prueba.DE_TIENDA);
		if (mc.hitResult instanceof EntityHitResult e) {
			return !nota && !(e.getEntity() instanceof Player);
		}
		if (!(mc.hitResult instanceof BlockHitResult b) || mc.level == null || b.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
			return false;
		}
		Block bloque = mc.level.getBlockState(b.getBlockPos()).getBlock();
		if (nota && !(bloque instanceof DoorBlock)) {
			return false;
		}
		if (bloque instanceof NoteBlock || bloque instanceof JukeboxBlock || bloque instanceof ShelfBlock && !sello(mc).isEmpty()) {
			return false;
		}
		return ACCIONAN.computeIfAbsent(bloque.getClass(), Solista::acciona);
	}

	private static final Map<Class<?>, Boolean> ACCIONAN = new HashMap<>();

	private static boolean acciona(Class<?> c) {
		for (; c != null && c != BlockBehaviour.class; c = c.getSuperclass()) {
			for (var m : c.getDeclaredMethods()) {
				if (m.getName().equals("useWithoutItem") || m.getName().equals("useItemOn")) {
					return true;
				}
			}
		}
		return false;
	}

	/** El del instrumento prestado que lleva en la mano ({@link Prueba}), o nada si es suyo. */
	private static String sello(Minecraft mc) {
		for (InteractionHand m : InteractionHand.values()) {
			CustomData d = mc.player.getItemInHand(m).get(DataComponents.CUSTOM_DATA);
			String s = d == null ? "" : d.copyTag().getStringOr(Prueba.SELLO, "");
			if (!s.isEmpty()) {
				return s;
			}
		}
		return "";
	}

	/** Si se lo han dejado, para probarlo o para un encargo: cómo se toca ya se lo han dicho, y solo se ven las notas. */
	static boolean dejado() {
		return dejado;
	}

	private static void pulsar(Minecraft mc) {
		boolean pulsa = timbre != null && mc.options.keyUse.isDown() && mc.gui.screen() == null && mc.mouseHandler.isMouseGrabbed();
		if (pulsa && !pulsaba) {
			parada = NUNCA;
			if (mc.player.isShiftKeyDown()) {
				nada = true;
				otra();
			} else {
				boolean elige = Cancionero.toca();
				if (elige && tema() != null) {
					empieza();
				}
				cede = !elige && ahora() - ultima > SIGUE && apuntaAAlgo(mc);
				sopla = !cede;
				toques++;
				if (sopla && (cogido > ultima || quieta() > SE_VE)) {
					presentar();
				}
			}
		} else if (!pulsa) {
			sopla = nada = false;
		}
		pulsaba = pulsa;
	}

	/** El clic derecho del juego. @return si es para el instrumento */
	public static boolean usa() {
		Minecraft mc = Minecraft.getInstance();
		seguir(mc);
		pulsar(mc);
		if (!pulsaba && ahora() - ultima > SIGUE) { // Un clic tan corto que ya ha soltado el botón.
			cede = apuntaAAlgo(mc);
		}
		if (!pulsaba && !cede && conRiff() && ahora() - VISTO[6] > OTRO) {
			VISTO[6] = ahora();
			Riff.clicRapido();
		}
		if (!pulsaba && !cede && avance != null && avanzando() && ahora() - VISTO[6] > OTRO) {
			VISTO[6] = ahora();
			rapidos = 1;
		}
		return timbre != null && !cede;
	}

	/** Lo que tenía delante no hacía nada: entonces, suena. @return si se ha hecho cargo */
	public static boolean usaEnElAire(ItemStack i) {
		if (timbre == null || de(i) != timbre) {
			return false;
		}
		cede = false;
		sopla = !nada;
		return true;
	}

	/** Mientras toca no baja el instrumento cada vez que toma aire: de eso se encarga el servidor. */
	public static boolean sujeta() {
		return timbre != null && ahora() - ultima < SUJETA;
	}

	/** Si lo que se toca ahora es una guitarra, con sus acordes o una pieza. */
	static boolean conCuerdas() {
		return timbre != null && modo < modos.size() && modos.get(modo).rasguea;
	}

	/** Si lo que se toca ahora es percusión. */
	static boolean conGolpes() {
		return timbre != null && !modos.isEmpty() && timbre.manera() == Timbre.Manera.GOLPES;
	}

	/** El instrumento que lleva en la mano, o null. */
	static Timbre timbre() {
		return timbre;
	}

	private static Tema tema() {
		return timbre != null && modo < modos.size() ? modos.get(modo).tema : null;
	}

	/** Si lo que se toca ahora es una canción con su base, a la altura del ratón. */
	static boolean conTema() {
		return tema() != null && !conRiff() && !conCuerdas() && !conGolpes();
	}

	/** Si es una de las que vienen por el mástil, con los números y el clic. */
	static boolean conRiff() {
		return !conCuerdas() && Pista.de(tema()) != null;
	}

	/** Si la mano izquierda pone el acompañamiento. */
	static boolean acompanado() {
		return timbre != null && !conTema() && bajos != null;
	}

	/** Si los números eligen acorde en vez de objeto: mientras se toca y un poco después. */
	static boolean conNumeros() {
		return conCuerdas() && Rasgueo.conAcordes() && ahora() - ultima < ELIGE;
	}

	/** Si la cámara se pone delante en la canción de ahora. Con la trompeta, la guitarra española y el tambor, no: se tocan desde la vista que se tenga. En las que se tocan entre varios, tampoco, para ver a los demás. */
	static boolean seVeDelante() {
		return timbre != null && !timbre.vara() && !timbre.clave().equals("guitarra") && !timbre.clave().equals("tambor") && Conjunta.de(tema()) == null;
	}

	/** Lo que no baja aunque no esté sonando: visto desde los ojos, el tambor se queda en alto de un golpe al siguiente de la canción. */
	static Timbre enAlto(Avatar quien) {
		Minecraft mc = Minecraft.getInstance();
		return conGolpes() && !seVeDelante() && Golpeo.anda() && quien == mc.player && mc.options.getCameraType().isFirstPerson() ? timbre : null;
	}

	/** Si suena una canción con su base, de cualquiera de las dos maneras. */
	static boolean enCancion() {
		return conGolpes() ? Golpeo.anda() : conCuerdas() ? Rasgueo.anda() : conRiff() ? Riff.anda() : conTema() && Actuacion.anda();
	}

	/** Si acaba de llegar al final de una. */
	static boolean cancionAcabada() {
		return conGolpes() ? Golpeo.acabada() : conCuerdas() ? Rasgueo.acabada() : conRiff() ? Riff.acabada() : conTema() && Actuacion.acabada();
	}

	/** Si está tocando: mientras tanto no golpea, no rompe ni coge nada sin querer. Al dejarlo, los botones vuelven a ser los de siempre. */
	public static boolean ocupado() {
		return timbre != null && (sopla || enCancion());
	}

	private static void gasta(KeyMapping... teclas) {
		for (KeyMapping k : teclas) {
			while (k.consumeClick()) {
			}
		}
	}

	/** Lo que se pulsa mientras se toca es del instrumento. Lo que se haya pulsado para elegir acorde no cambia el objeto que se lleva; en una canción, tampoco se suelta ni se guarda por darle a una tecla de al lado. */
	public static void gastaTeclas() {
		Options o = Minecraft.getInstance().options;
		if (avance != null && avanzando() && ahora() - ultima < SIGUE && !o.keyShift.isDown()) {
			// Ningún clic se pierde, por corto que sea: los que no se han visto pulsados también son una nota.
			int clics = o.keyUse.isDown() && !pulsaba ? -1 : 0;
			while (o.keyUse.consumeClick()) {
				clics++;
			}
			rapidos += Math.max(0, clics - vistos);
			vistos = 0;
		}
		if (ocupado()) {
			gasta(o.keyAttack, o.keyPickItem);
		}
		while (Banda.oferta() != null && o.keySwapOffhand.consumeClick()) {
			Banda.unirse();
		}
		while (Banda.mio() != null && enCancion() && o.keyDrop.consumeClick()) {
			Banda.cambiarDeParte();
		}
		if (timbre != null && !modos.isEmpty() && Minecraft.getInstance().gui.screen() == null) {
			while (o.keySwapOffhand.consumeClick()) {
				// A mitad de una canción, no: se perdería por darle sin querer.
				if (!enCancion()) {
					Cancionero.otra(LISTA);
				}
			}
		}
		if (conTeclas()) {
			while (!enCancion() && o.keyDrop.consumeClick()) {
				if (conManeras()) {
					cambiarDeManera();
				}
			}
		} else if (timbre != null && quieta() < SE_VE + SIN_SOLTAR) {
			gasta(o.keyDrop);
		}
		if (enCancion()) {
			gasta(o.keyDrop);
			if (conRiff()) {
				gasta(o.keyInventory);
			}
			for (int i = 0; i < o.keyHotbarSlots.length; i++) {
				while (o.keyHotbarSlots[i].consumeClick()) {
					if (conRiff() && i < Pista.CUERDAS && !NUMEROS[i] && ahora() - VISTO[i] > OTRO) {
						VISTO[i] = ahora();
						Riff.rapido(i);
					}
				}
			}
			return;
		}
		if (conNumeros()) {
			for (int i = 0; i < NUMEROS.length; i++) {
				while (o.keyHotbarSlots[i].consumeClick()) {
					if (!NUMEROS[i]) {
						// Se ha pulsado y soltado entre dos imágenes.
						NUMEROS[i] = true;
						Rasgueo.acorde(i);
					}
				}
			}
		}
	}

	/** Mientras toca, la rueda cambia la fuerza; con acordes, pasa al anterior o al siguiente. */
	public static boolean rueda(double y) {
		if (y != 0 && Cancionero.gira(y)) {
			return true;
		}
		if (conNumeros() && y != 0) {
			Rasgueo.gira(y > 0 ? -1 : 1);
			return true;
		}
		if (y == 0 || !enCancion() && (conRiff() || !sujeta())) {
			return false;
		}
		if (conGolpes() || conRiff()) {
			// La fuerza está en la mano.
			return true;
		}
		fuerza = Math.clamp(fuerza + (float) Math.signum(y) * .07F, .15F, 1);
		return true;
	}

	// ---- La mano ----

	private static void seguir(Minecraft mc) {
		Timbre t = enMano(mc);
		if (t == timbre) {
			return;
		}
		if (t == null && sopla) {
			// Se acaba la prueba de la tienda, o cambia de objeto sin soltar: ese clic ya no abre ni coloca nada.
			mc.options.keyUse.setDown(false);
		}
		callar();
		APUNTES.borrar();
		timbre = t;
		musico = null;
		if (t == null) {
			modos = List.of();
			return;
		}
		Orquesta.preparar(t, AFINADOS.add(t));
		dejado = !sello(mc).isEmpty();
		pulsaba = mc.options.keyUse.isDown();
		nada = pulsaba;
		modos = lista(t);
		elegir(0);
		// Al recibirlo no se enseña nada: cómo se toca ya lo dicen su ficha y quien se lo da. Lo que se dibuja espera a que toque o cambie de melodía.
		ultima = cogido = presentado = parada = NUNCA;
	}

	/** Lo que se puede tocar con él, en el orden de siempre ({@link Repertorio}). Lo que se rasguea y se puntea sale una sola vez, como se haya elegido. */
	private static List<Modo> lista(Timbre t) {
		List<Modo> todo = todo(t), l = new ArrayList<>(todo);
		boolean rasguea = prefiere(t) == Manera.RASGUEAR;
		l.removeIf(m -> m.rasguea != rasguea && m.ficha.grupo() != Repertorio.Grupo.LIBRE && todo.stream().anyMatch(x -> x.rasguea == rasguea && x.ficha.equals(m.ficha)));
		l.sort(Comparator.comparing(Modo::ficha, Repertorio.ORDEN));
		return List.copyOf(l);
	}

	/** De todas las maneras. */
	private static List<Modo> todo(Timbre t) {
		List<Modo> l = new ArrayList<>();
		boolean cuerdas = t.manera() == Timbre.Manera.CUERDAS;
		if (cuerdas) {
			Cuerdas.de(t.clave()).series().forEach(e -> l.add(Modo.de(e)));
			Cuerdas.de(t.clave()).piezas().forEach(e -> l.add(Modo.de(e)));
		}
		t.escalas().forEach(e -> l.add(Modo.libre(e)));
		t.melodias().forEach(e -> l.add(Modo.de(e)));
		if (t.manera() == Timbre.Manera.GOLPES) {
			l.add(Modo.libre(null));
			Compas.de(t.clave()).forEach(r -> l.add(Modo.de(r)));
		}
		Tema.de(t.clave()).stream().filter(TemaAbierto::hay).filter(e -> (cuerdas || !e.acordes()) && suya(t, e)).forEach(e -> l.add(Modo.de(e, e.acordes())));
		return l;
	}

	/** De una que se toca entre varios, cada instrumento empieza por la parte que mejor le va; a las demás se pasa después. */
	static boolean suya(Timbre t, Tema cual) {
		Conjunta c = Conjunta.de(cual);
		return c == null || c.para(t.clave()).stream().filter(x -> x.acordes() == cual.acordes()).findFirst().orElse(null) == cual;
	}

	/** Se une a quienes ya la están tocando, o pasa a otra parte: empieza sin esperar al clic. */
	static void entra(Tema cual) {
		List<Modo> l = new ArrayList<>(lista(timbre));
		l.replaceAll(x -> x.tema != null && Conjunta.de(x.tema) == Conjunta.de(cual) ? Modo.de(cual, cual.acordes()) : x);
		modos = List.copyOf(l);
		elegir(Math.max(0, IntStream.range(0, modos.size()).filter(i -> modos.get(i).tema == cual).findFirst().orElse(0)));
		ultima = ahora();
		empieza();
	}

	/** Deja de tocar con los demás: se ha alejado demasiado. */
	static void fuera() {
		elegir(modo);
		ultima = cogido = NUNCA;
	}

	/** Empieza la canción elegida, sin esperar a otro clic. */
	private static void empieza() {
		if (conGolpes()) {
			Golpeo.pedir();
		} else if (conCuerdas()) {
			Acompana.pedir();
		} else if (conRiff()) {
			Riff.pedir();
		} else {
			Actuacion.pedir();
		}
	}

	/** Lo que se enseña en {@link Cancionero}. */
	static final Cancionero.Fuente LISTA = new Cancionero.Fuente() {
		@Override
		public Timbre timbre() {
			return timbre;
		}

		@Override
		public List<Modo> modos() {
			return modos;
		}

		@Override
		public int cual() {
			return modo;
		}

		@Override
		public void pone(int cual) {
			if (cual != modo) {
				elegir(cual);
			}
		}

		@Override
		public boolean alPasar() {
			return true;
		}

		@Override
		public boolean deja() {
			return !enCancion() && Minecraft.getInstance().gui.screen() == null;
		}

		@Override
		public List<String> maneras(Modo m) {
			return puede(m).stream().map(Solista::nombre).toList();
		}

		@Override
		public String estaManera(Modo m) {
			return nombre(Solista.manera(m));
		}
	};

	/** Agachado y con un clic, sin abrir la lista: deja la que suena y pasa a la siguiente. */
	private static void otra() {
		elegir((modo + 1) % modos.size());
		presentar();
		AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
	}

	private static Manera prefiere(Timbre t) {
		return MANERAS.getOrDefault(t, t.manera() == Timbre.Manera.CUERDAS ? Manera.RASGUEAR : Manera.ELEGIR);
	}

	/** Las maneras de tocar eso. Una grabación no espera a nadie: avanzando, solo las piezas. Con una guitarra, al tocar libre se pasa de los acordes a las notas. */
	private static List<Manera> puede(Modo m) {
		if (timbre.manera() == Timbre.Manera.CUERDAS) {
			return todo(timbre).stream().anyMatch(x -> x.rasguea != m.rasguea && otraDe(m, x)) ? List.of(Manera.RASGUEAR, Manera.ELEGIR) : List.of(m.rasguea ? Manera.RASGUEAR : Manera.ELEGIR);
		}
		return timbre.manera() != Timbre.Manera.GOLPES && m.melodia != null ? List.of(Manera.ELEGIR, Manera.AVANZAR) : List.of(Manera.ELEGIR);
	}

	private static Manera manera(Modo m) {
		Manera suya = prefiere(timbre);
		return timbre.manera() == Timbre.Manera.CUERDAS ? m.rasguea ? Manera.RASGUEAR : Manera.ELEGIR : puede(m).contains(suya) ? suya : Manera.ELEGIR;
	}

	/** Si son lo mismo tocado de otra manera. */
	private static boolean otraDe(Modo m, Modo x) {
		return m.ficha.grupo() == Repertorio.Grupo.LIBRE ? x.ficha.grupo() == Repertorio.Grupo.LIBRE : x.ficha.equals(m.ficha);
	}

	/** Si cada golpe es la nota siguiente. En la percusión siempre se toca así. */
	static boolean avanzando() {
		return timbre != null && manera == Manera.AVANZAR;
	}

	/** Si lo de ahora se puede tocar de otra manera. */
	private static boolean conManeras() {
		return timbre != null && puede.size() > 1;
	}

	private static Manera siguienteManera() {
		return puede.get((puede.indexOf(manera) + 1) % puede.size());
	}

	/** Cómo se llama la otra manera de tocarlo, o null si solo tiene una. */
	static String otraManera() {
		return conManeras() ? nombre(siguienteManera()) : null;
	}

	private static String nombre(Manera m) {
		return m == Manera.ELEGIR && timbre.manera() == Timbre.Manera.CUERDAS ? "puntear" : m.nombre;
	}

	/** A la siguiente, con lo mismo: lo elegido no cambia. */
	private static void cambiarDeManera() {
		Cancionero.asienta();
		Modo antes = modos.get(modo);
		Manera otra = siguienteManera();
		callar();
		MANERAS.put(timbre, otra);
		if (timbre.manera() == Timbre.Manera.CUERDAS) {
			modos = lista(timbre);
			elegir(IntStream.range(0, modos.size()).filter(i -> modos.get(i).rasguea == (otra == Manera.RASGUEAR) && otraDe(antes, modos.get(i))).findFirst().orElse(0));
		} else {
			elegir(modo);
		}
		if (Cancionero.abierto()) {
			Cancionero.cambia();
			return;
		}
		presentar();
		AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
	}

	private static void elegir(int cual) {
		callar();
		float nota = mano != null ? mano.donde() : (timbre.grave() + timbre.aguda()) / 2F;
		modo = cual;
		Modo m = modos.get(cual);
		puede = puede(m);
		manera = manera(m);
		cogido = ahora();
		avance = null;
		ALIENTO.elegir(timbre, m.tema);
		if (m.rasguea) {
			Rasgueo.elegir(timbre, m.serie, m.pieza, m.tema);
			return;
		}
		if (conGolpes()) {
			Golpeo.elegir(timbre, m.ritmo, m.tema);
			return;
		}
		if (conRiff()) {
			Riff.elegir(timbre, m.tema);
			return;
		}
		if (m.tema != null) {
			Actuacion.elegir(timbre, m.tema);
			Partitura.cambiar();
			return;
		}
		escala = m.escala.entre(timbre.manera() == Timbre.Manera.CUERDAS ? SOLO : timbre.grave(), timbre.aguda());
		mano = new Mano(m.melodia == null ? nota : timbre.desde() + m.melodia.pasos()[0], escala);
		dedo = new Dedo(mano.donde(), m.melodia != null, escala);
		boca = timbre.vibra() ? new Boca() : null;
		bajos = m.melodia != null && m.melodia.baile() != null ? m.melodia.bajos(TIC) : m.escala.baile() != null ? new Bajos(m.escala.baile()) : null;
		compas = -1;
		van = 0;
		lleva = 0;
		empezada = completa = false;
		avance = m.melodia != null && avanzando() ? seguida(m.melodia) : null;
		muneca = new Muneca();
		rapidos = vistos = 0;
		van = avance == null ? 0 : pasos[0];
		Partitura.cambiar();
	}

	/** Lo que el ratón ha movido en esta imagen es del juego, o lo de arriba y abajo es del instrumento, o todo. */
	public enum Raton { LIBRE, ALTURA, TODO }

	/** En cada imagen, antes de que el ratón mueva la vista. */
	public static Raton mueve(double dx, double dy) {
		dejarlo();
		if (!(conRiff() ? riff(dx, dy) : mueve(dy))) {
			return Raton.LIBRE;
		}
		if (Plano.camina() || !conRiff() && !Plano.deConcierto()) {
			return Raton.ALTURA;
		}
		if (!conRiff()) {
			Plano.llevar(grados(Minecraft.getInstance(), dx));
		}
		return Raton.TODO;
	}

	/** Agacharse es dejar de tocar, como al bajarse de una montura: se calla, la canción se apaga y lo dibujado se quita. Si estaba en una canción, las teclas siguen un momento en su esquina, para elegir otra. */
	private static void dejarlo() {
		boolean agacha = Minecraft.getInstance().options.keyShift.isDown(), ahoraMismo = agacha && !agachado;
		agachado = agacha;
		if (ahoraMismo && timbre != null && (sopla || quieta() < SE_VE || recienParada() || Cancionero.abierto())) {
			parada = enCancion() ? ahora() : NUNCA;
			Cancionero.cierra();
			if (tema() != null) {
				// La canción vuelve al principio, para la próxima vez.
				elegir(modo);
			} else {
				callar();
			}
			nada = true;
			ultima = cogido = NUNCA;
		}
	}

	/** Cuántos grados giraría la vista con eso. */
	private static float grados(Minecraft mc, double cuanto) {
		double s = mc.options.sensitivity().get() * .6 + .2;
		return (float) (cuanto * s * s * s * 8 * .15);
	}

	/** Una canción de las del mástil: los números pisan, el clic pulsa y agitar el ratón, hacia donde sea, hace vibrar. */
	private static boolean riff(double dx, double dy) {
		Minecraft mc = Minecraft.getInstance();
		long ns = System.nanoTime(), ahora = ns / 1_000_000;
		float dt = Math.clamp((ns - antes) / 1e9F, 0, .1F);
		antes = ns;
		seguir(mc);
		if (timbre == null || !conRiff()) {
			return false;
		}
		pulsar(mc);
		if (!conRiff()) {
			// Ese clic ha elegido otra cosa.
			return false;
		}
		int pisa = 0;
		for (int i = 0; i < Pista.CUERDAS; i++) {
			NUMEROS[i] = mc.options.keyHotbarSlots[i].isDown();
			VISTO[i] = NUMEROS[i] ? ahora : VISTO[i];
			pisa |= NUMEROS[i] ? 1 << i : 0;
		}
		VISTO[6] = pulsaba ? ahora : VISTO[6];
		Riff.mueve(pisa, grados(mc, dx + dy), dt, sopla);
		ultima = sopla || Riff.anda() ? ahora : ultima;
		return Riff.anda();
	}

	private static boolean mueve(double dy) {
		Minecraft mc = Minecraft.getInstance();
		long ns = System.nanoTime(), ahora = ns / 1_000_000;
		float dt = Math.clamp((ns - antes) / 1e9F, 0, .1F);
		antes = ns;
		seguir(mc);
		if (timbre == null) {
			return false;
		}
		pulsar(mc);
		if (conRiff()) {
			return false;
		}
		boolean suya = sopla || ahora - ultima < SUJETA || enCancion();
		float gira = suya ? grados(mc, dy) : 0;
		if (conCuerdas()) {
			acordes(mc);
			Rasgueo.mueve(gira, dt, sopla);
			ultima = sopla || Rasgueo.anda() ? ahora : ultima;
			return suya;
		}
		if (conGolpes()) {
			Golpeo.mueve(gira, dt, sopla);
			ultima = sopla || Golpeo.anda() ? ahora : ultima;
			return suya;
		}
		if (conTema()) {
			Actuacion.mueve(gira, dt, sopla);
			ultima = sopla || Actuacion.anda() ? ahora : ultima;
			Partitura.anotar(ahora, Actuacion.nota(), Actuacion.aparta(), Actuacion.resbala(), Actuacion.sacude(), Actuacion.suena() ? soplo : 0);
			return suya;
		}
		if (avance != null) {
			sigueMelodia(gira, dt, ahora);
			return suya;
		}
		mano.mueve(-gira / GRADOS, dt);
		mano.afina(dt, esperada());
		if (boca != null) {
			boca.ve(-gira / GRADOS, mano.donde(), dt);
		}
		// En una trompeta, la nota que suena va siempre con la mano. En un saxofón, con los dos botones.
		boolean resbala = sopla && suena && (timbre.vara() || timbre.desliza() && mc.options.keyAttack.isDown());
		float altura = Math.clamp(mano.donde(), timbre.grave(), timbre.aguda());
		if (resbala) {
			dedo.sigue(altura, dt);
		} else {
			dedo.ve(boca == null ? mano.donde() : boca.altura(mano.donde()), sopla, suena, esperada(), dt);
		}
		float dobla = resbala ? dedo.luz() - dedo.nota() : 0;
		if (sopla && !suena && !dedo.llega()) {
			// La mano aún va de camino: la primera nota espera a que llegue, para que no suene otra.
			ultima = ahora;
			ALIENTO.respira(dt);
		} else if (sopla) {
			ultima = ahora;
			// Las notas agudas piden algo más de aire.
			float aire = ALIENTO.sopla(Math.clamp(fuerza + .007F * (dedo.nota() - (timbre.grave() + timbre.aguda()) / 2F), .15F, 1), dt);
			soplo = Math.min(fuerza, aire);
			if (aire > 0) {
				seguirMelodia(dt, ahora);
			}
			if (aire <= 0 && suena && timbre.clave().equals("bocina")) {
				// La pera sigue apretada y vacía: se llena, y se oye, cuando se suelta.
				suene(musico, dedo.nota(), 0, 0);
			} else if (aire <= 0 || ahora < calla) {
				silencio();
			} else {
				// Siempre se pregunta: al rato de no tocar, la orquesta lo olvida.
				musico = Orquesta.yo(timbre);
				int nota = dedo.nota();
				if (boca != null) {
					sacuda(musico, boca.sacude());
				}
				if (resbala) {
					deslice(musico, altura, aire);
				} else if (timbre.vara()) {
					// Un clic nuevo: la nota sale limpia, sin rastro de la anterior.
					mano.empieza(nota);
					suene(musico, nota, 0, aire);
				} else {
					dobla = timbre.dobla() ? boca.dobla(mano.donde() - nota) : 0;
					suene(musico, nota, dobla, aire);
				}
				suena = true;
			}
		} else {
			ALIENTO.suelta(dt);
			silencio();
		}
		acompana(dt);
		Partitura.anotar(ahora, dedo.nota(), dobla, resbala, boca == null ? 0 : boca.sacude(), suena ? soplo : 0);
		return suya;
	}

	/** Los números, en cuanto se pulsan. */
	private static void acordes(Minecraft mc) {
		for (int i = 0; i < NUMEROS.length; i++) {
			boolean pulsa = mc.options.keyHotbarSlots[i].isDown();
			if (pulsa && !NUMEROS[i] && conNumeros()) {
				Rasgueo.acorde(i);
			}
			NUMEROS[i] = pulsa;
		}
	}

	/** Una nota que empieza o que sigue, a esa altura: suena aquí y, si ha cambiado algo, se cuenta a los demás. Si acaban de darle un golpe, se le va. */
	static void suene(Orquesta.Musico quien, int nota, float dobla, float f) {
		float va = gallo();
		if (va != 0) {
			float donde = nota + dobla + va;
			nota = Math.round(donde);
			dobla = donde - nota;
		}
		quien.gesto(Instrumento.NOTA, nota, f, dobla);
		long ahora = ahora();
		if (nota != contada || ahora - contado > LATIDO || ahora - contado > MINIMO && (Math.abs(f - suFuerza) > Math.min(.04F, .2F * f) || Math.abs(dobla - suDobla) > .03F)) {
			contado = ahora;
			contada = nota;
			suFuerza = f;
			suDobla = dobla;
			APUNTES.apuntar(Instrumento.NOTA, nota, f, dobla);
		}
	}

	/** La nota que suena resbala hasta esa altura, sin escalones. */
	static void deslice(Orquesta.Musico quien, float donde, float f) {
		donde += gallo();
		int nota = Math.round(donde);
		quien.gesto(Instrumento.DESLIZA, nota, f, donde - nota);
		long ahora = ahora();
		if (ahora - contado > LATIDO || ahora - contado > MINIMO && (Math.abs(f - suFuerza) > .04F || Math.abs(donde - suDobla) > .03F)) {
			contado = ahora;
			// La siguiente, aunque sea esta misma, hay que contarla: ahí deja de resbalar.
			contada = -1;
			suFuerza = f;
			suDobla = donde;
			APUNTES.apuntar(Instrumento.DESLIZA, nota, f, donde - nota);
		}
	}

	/** Lo que se va la nota por un golpe, en semitonos: salta hacia arriba y vuelve temblando. */
	private static float gallo() {
		float hace = (ahora() - golpeado) / 1000F;
		return hace > GALLO ? 0 : 2.3F * (1 - hace / GALLO) * (float) Math.cos(hace * 34);
	}

	static void calla(Orquesta.Musico quien) {
		calla(quien, 0);
	}

	/** @param cae cuántos semitonos se deja caer al irse */
	static void calla(Orquesta.Musico quien, int cae) {
		quien.gesto(Instrumento.CALLA, cae, 0, 0);
		contada = -1;
		APUNTES.apuntar(Instrumento.CALLA, cae, 0, 0);
	}

	/** Cuánto sacude la nota la mano, de 0 a 1. */
	static void sacuda(Orquesta.Musico quien, float cuanto) {
		quien.gesto(Instrumento.PALANCA, 0, cuanto, 0);
		if (Math.abs(cuanto - sacudida) > .2F || cuanto == 0 && sacudida > 0) {
			sacudida = cuanto;
			APUNTES.apuntar(Instrumento.PALANCA, 0, cuanto, 0);
		}
	}

	/** La mano izquierda. Al tocar libre, el baile empieza con la primera nota; en una melodía, va por donde va la derecha y, si esta no pasa de una nota, también espera. */
	private static void acompana(float dt) {
		if (bajos == null) {
			return;
		}
		callado = suena ? 0 : callado + dt;
		if (melodia() != null) {
			if (suena && (empezada || completa)) {
				if (van == 0 && compas != 0) {
					compas = 0;
					empiezaElBaile();
				}
				int[] p = melodia().pasos();
				int desde = 0;
				for (int i = 0; i < van; i++) {
					desde += p[2 * i + 1] * TIC;
				}
				compas = van == 0 ? 0 : desde;
				int dura = p[2 * van + 1] * TIC;
				bajos.avanza(desde + Math.min(lleva * 1000, dura), desde + dura, dedo.nota(), Solista::boton);
			}
			return;
		}
		if (callado > SIGUE_EL_BAILE || !suena && compas < 0) {
			compas = -1;
			return;
		}
		if (compas < 0) {
			compas = 0;
			empiezaElBaile();
		} else {
			compas += dt * 1000;
		}
		bajos.avanza(compas, Float.MAX_VALUE, dedo.nota(), Solista::boton);
	}

	private static void empiezaElBaile() {
		bajos.empieza();
		musico.gesto(Instrumento.PEDAL, bajos.baile.registro, 0, 0);
		APUNTES.apuntar(Instrumento.PEDAL, bajos.baile.registro, 0, 0);
	}

	/** Uno de la mano izquierda, que se aprieta o se suelta. */
	private static void boton(byte que, int n, float tarda) {
		musico.gesto(que, n, fuerza, 0, tarda);
		APUNTES.aparte(que, n, fuerza, tarda);
	}

	/** La altura a la que se dibuja: con la trompeta, donde la mano; avanzando, todos van de nota en nota. */
	private static float luz() {
		return timbre.vara() && avance == null ? mano.donde() : dedo.luz();
	}

	/** Un instante más de una canción. @param bien si es una de sus notas; @param dt en segundos @return con qué fuerza suena: la que se ha elegido con la rueda, o menos si se acaba el aire; 0, si ya no queda */
	static float sopla(boolean bien, float dt) {
		soplo = bien ? ALIENTO.sigue(fuerza, dt) : ALIENTO.sopla(fuerza, dt);
		return soplo;
	}

	/** La que se ha elegido con la rueda. */
	static float fuerza() {
		return fuerza;
	}

	private static void silencio() {
		if (conCuerdas()) {
			Rasgueo.dejar();
		} else if (conGolpes()) {
			Golpeo.callar();
		} else if (conRiff()) {
			Riff.callar();
		} else if (conTema()) {
			Actuacion.callar();
		} else if (avance != null) {
			// Con el siguiente golpe sigue por donde iba.
			avance.deja();
		}
		if (suena) {
			calla(musico, timbre.cae() ? boca.cae() : 0);
			suena = false;
		}
	}

	/** Deja de sonar ya, y lo cuenta. */
	static void callar() {
		silencio();
		sopla = false;
		contar();
	}

	/** Lo manda callar el servidor: no es suyo, o ya no lo tiene. */
	static void sinPermiso() {
		silencio();
		APUNTES.borrar();
		contada = -1;
		sopla = false;
		nada = true;
	}

	// ---- La melodía ----

	private static Melodia melodia() {
		return modo < modos.size() ? modos.get(modo).melodia : null;
	}

	/** @return -1 si es un silencio o ya no hay más */
	private static int nota(int i) {
		int[] p = melodia().pasos();
		return 2 * i < p.length && p[2 * i] != Timbre.SILENCIO ? timbre.desde() + p[2 * i] : -1;
	}

	/** La siguiente que no es un silencio, o el final. */
	private static int siguiente(int i) {
		int n = melodia().pasos().length / 2;
		do {
			i++;
		} while (i < n && nota(i) < 0);
		return i;
	}

	/** A cuál conviene ir ahora, o -1. */
	private static int esperada() {
		if (melodia() == null || completa) {
			return -1;
		}
		int sigue = empezada ? siguiente(van) : van;
		return 2 * sigue < melodia().pasos().length ? nota(sigue) : -1;
	}

	/** Avanza mientras se toca la nota que toca, y espera a quien se pierde: el ritmo lo lleva el jugador. */
	private static void seguirMelodia(float dt, long ahora) {
		if (melodia() == null) {
			return;
		}
		if (completa && toques != alEmpezar) {
			completa = false;
			van = 0;
		}
		int esta = dedo.nota(), sigue = siguiente(van), fin = melodia().pasos().length / 2;
		float dura = melodia().pasos()[2 * van + 1] * TIC / 1000F;
		if (completa) {
			return;
		}
		if (!empezada) {
			if (esta == nota(van)) {
				empezar(van);
			}
		} else if (sigue < fin && esta == nota(sigue) && (nota(sigue) != nota(van) || toques != alEmpezar)) {
			empezar(sigue);
		} else if (esta == nota(van)) {
			lleva += dt;
			if (lleva >= dura && sigue < fin && nota(sigue) == nota(van) && sigue == van + 1) {
				// Una nota repetida: el instrumento la separa solo.
				empezar(sigue);
				calla = ahora + LENGUA;
			}
			if (sigue >= fin && lleva >= dura * .8F) {
				completa = true;
				empezada = false;
				alEmpezar = toques;
			}
		}
	}

	/** La melodía, lista para avanzar con cada golpe. */
	private static Avance seguida(Melodia m) {
		int[] p = m.pasos();
		pasos = IntStream.range(0, p.length / 2).filter(i -> p[2 * i] != Timbre.SILENCIO).toArray();
		int[] l = new int[3 * pasos.length];
		int t = 0;
		for (int i = 0, k = 0; i < p.length / 2; i++) {
			if (p[2 * i] != Timbre.SILENCIO) {
				l[k++] = t;
				// Un poco menos de lo escrito: así se separa de la siguiente.
				l[k++] = Math.max(TIC, p[2 * i + 1] * TIC - LENGUA);
				l[k++] = timbre.desde() + p[2 * i];
			}
			t += p[2 * i + 1] * TIC;
		}
		return new Avance(l, t);
	}

	/** Avanzando: cada clic y, sin soltarlo, cada vez que la mano llega arriba o abajo, es la nota siguiente. */
	private static void sigueMelodia(float gira, float dt, long ahora) {
		float da = muneca.mueve(gira, dt);
		boolean clic = sopla && toques != alEmpezar;
		vistos += clic ? 1 : 0;
		alEmpezar = toques;
		if (!clic && rapidos > 0) {
			rapidos--;
			clic = true;
		}
		VISTO[6] = pulsaba ? ahora : VISTO[6];
		if (clic || da > 0 && sopla) {
			golpe = Math.clamp(fuerza * (clic ? 1 : .6F + .6F * da), .12F, 1);
			int i = avance.golpe(!clic);
			if (i >= 0) {
				toca(i, golpe, clic);
				Partitura.golpe(nota(van), golpe);
				bote = clic ? 0 : -BOTA * golpe * Math.signum(muneca.donde());
			}
		}
		int espera = avance.pendiente();
		if (espera >= 0) {
			toca(espera, golpe, false);
			Partitura.golpe(nota(van), golpe);
		}
		avance.avanza(dt);
		for (int i = avance.suena(); i >= 0; i = avance.suena()) {
			toca(i, brio, false);
		}
		completa = avance.acabada();
		empezada = !avance.virgen() && !completa;
		if (suena && (!avance.anda() || avance.acaba(indice, sopla))) {
			calla(musico);
			suena = false;
		}
		int[] p = melodia().pasos();
		int desde = 0;
		for (int i = 0; i < van; i++) {
			desde += p[2 * i + 1] * TIC;
		}
		lleva = empezada ? Math.max(0, avance.pos() - desde) / 1000 : lleva;
		if (suena) {
			suene(musico, nota(van), 0, brio * avance.queda());
		}
		ultima = sopla || suena ? ahora : ultima;
		soplo = brio * avance.queda();
		int luz = nota(suena || avance.van() >= pasos.length ? van : pasos[avance.van()]);
		bote *= (float) Math.exp(-VUELVE * dt);
		dedo.pon(luz, luz + bote, dt);
		if (musico != null) {
			acompana(dt);
		}
		// La estela no se sale de su nota, aunque el golpe llegue antes o la nota se mantenga.
		Partitura.anotar(ahora, dedo.nota(), 0, false, 0, suena ? soplo : 0, Math.clamp(avance.seVe(), desde, desde + p[2 * van + 1] * TIC) / 1000);
	}

	/** Una nota de la melodía. De una a otra se pasa como siempre, sin cortar el sonido; solo se separa si es la misma o si es un clic nuevo. */
	private static void toca(int i, float f, boolean clic) {
		musico = Orquesta.yo(timbre);
		if (suena && (clic || nota(pasos[i]) == nota(van))) {
			calla(musico);
		}
		indice = i;
		van = pasos[i];
		lleva = 0;
		brio = f;
		suena = true;
	}

	private static void empezar(int cual) {
		van = cual;
		lleva = 0;
		empezada = true;
		alEmpezar = toques;
	}

	// ---- Contarlo ----

	private static void contar() {
		if (timbre != null) {
			APUNTES.enviar(timbre.clave());
		}
	}

	static void tic(Minecraft mc) {
		seguir(mc);
		Banda.tic(mc);
		dolerse(mc);
		Plano.tic(mc);
		if (timbre != null && (mc.gui.screen() != null || !mc.mouseHandler.isMouseGrabbed())) {
			callar();
		}
		if (timbre != null) {
			NotasGrabadas.de(timbre.clave()).enUso();
		}
		contar();
	}

	/** Tocar no protege de nada. Un golpe se nota en lo que suena, y si es de alguien, la canción se deja: hacen falta las manos. */
	private static void dolerse(Minecraft mc) {
		boolean duele = mc.player != null && mc.player.hurtTime > 0;
		if (duele && !dolia && timbre != null) {
			golpeado = ahora();
			if (enCancion() && mc.player.getLastDamageSource() != null && mc.player.getLastDamageSource().getEntity() != null) {
				elegir(modo);
				ultima = cogido = NUNCA;
			}
		}
		dolia = duele;
	}

	// ---- Para dibujarlo ----

	/** Lo que hay que enseñar ahora. @param tema la canción que se toca, o null: lo demás de ella, en {@link Actuacion}; @param altura la de la mano, y nota, la que tiene más cerca; @param melodia la que se sigue, o null; @param van por qué nota, y lleva, cuántos segundos de ella */
	record Vista(Timbre timbre, int[] escala, float altura, int nota, boolean suena, float fuerza, Melodia melodia, int van, float lleva, boolean empezada, boolean completa, long quieta, Tema tema) {
	}

	/** Avanzando, por dónde va lo que se dibuja de la melodía, en segundos ({@link Marcha}), y qué paso de ella espera al golpe. */
	static float marcha() {
		return avance.seVe() / 1000;
	}

	static int espera() {
		return avance.van() < pasos.length ? pasos[avance.van()] : melodia().pasos().length;
	}

	/** Cuánto hace que no toca, en milésimas. */
	static long quieta() {
		return ahora() - Math.max(ultima, cogido);
	}

	/** Lo que se ha elegido para tocar. */
	static Ficha ficha() {
		return modos.get(modo).ficha;
	}

	/** Quién lleva el tiempo en la elegida, o null al tocar libre. */
	static Repertorio.Ritmo ritmo() {
		return ritmo(modos.get(modo));
	}

	static Repertorio.Ritmo ritmo(Modo m) {
		return Repertorio.ritmo(m.tema != null ? m.tema : m.melodia != null ? m.melodia : m.pieza != null ? m.pieza : m.ritmo);
	}

	/** Cuál es de las que se pueden elegir, desde uno, y cuántas hay. */
	static int cual() {
		return modo + 1;
	}

	static int cuantas() {
		return modos.size();
	}

	/** Si el título se ve en grande: entonces, y mientras una canción espera a que la empiece. */
	static boolean enGrande() {
		return presenta() || tema() != null && !enCancion() && !cancionAcabada() && !recienParada();
	}

	/** Si se ven las teclas para cambiar de canción o dejarlo, y entonces son del instrumento. */
	static boolean conTeclas() {
		return timbre != null && !modos.isEmpty() && (ocupado() || quieta() < SE_VE || recienParada() || Cancionero.abierto()) && Minecraft.getInstance().gui.screen() == null;
	}

	private static boolean recienParada() {
		return ahora() - parada < SE_VE;
	}

	/** Enseña el título durante unos segundos. */
	static void presentar() {
		presentado = ahora();
	}

	/** Si acaba de elegirlo o de empezar a tocar: mientras tanto, el título se ve aunque ya suene. */
	static boolean presenta() {
		return ahora() - presentado < PRESENTA;
	}

	/** Si, debajo del título, toca decir quién la escribió: lo primero que se lee. */
	static boolean firma() {
		return ahora() - presentado < FIRMA;
	}

	/** @return null si no lleva ninguno, o si lo que toca es percusión o una guitarra con acordes o una pieza */
	static Vista vista() {
		if (conTema()) {
			return new Vista(timbre, Actuacion.filas(), Actuacion.altura(), Actuacion.nota(), Actuacion.suena(), soplo, null, 0, 0, false, Actuacion.acabada(), quieta(), Actuacion.tema());
		}
		return timbre == null || modos.isEmpty() || conCuerdas() || conGolpes() || conRiff() ? null
			: new Vista(timbre, escala, luz(), dedo.nota(), suena, soplo, melodia(), van, lleva, empezada, completa, quieta(), null);
	}
}
