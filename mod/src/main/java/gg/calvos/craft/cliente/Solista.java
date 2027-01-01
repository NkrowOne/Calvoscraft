package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Compas;
import gg.calvos.craft.juego.Cuerdas;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre.Escala;
import gg.calvos.craft.juego.Timbre.Melodia;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Iman;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.GestosPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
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
 * Tocar la trompeta y los demás instrumentos de soplo o de arco, sin ventanas. Suena mientras se mantiene el clic derecho; el ratón, arriba y abajo, elige la nota,
 * y la rueda, la fuerza. Se puede andar y mirar a los lados. Agachado, el clic cambia entre tocar libre y seguir una melodía. Lo que se ve, en {@link Partitura}.
 * Con una canción ({@link Actuacion}), la base suena sola y las notas no esperan.
 * En las guitarras, el ratón rasguea ({@link Rasgueo}), salvo en los solos de la eléctrica, que se tocan como los demás; en la percusión, golpea o agita ({@link Golpeo}).
 */
public final class Solista {
	/** Cuántos grados giraría la vista con lo que hay que mover el ratón para subir una nota. */
	private static final float GRADOS = 10;
	/** En milésimas: lo que el ratón sigue siendo del instrumento al soltar, lo que los números siguen siendo de los acordes y lo que se tarda en volver a abrir puertas en vez de tocar. */
	private static final int SUJETA = 550, ELIGE = 2500, SIGUE = 3000;
	/** Cada cuánto se cuenta que la nota sigue, y lo mínimo entre dos avisos de lo que cambia dentro de ella. */
	private static final int LATIDO = 500, MINIMO = 24;
	/** Lo que se calla al repetir una nota, y lo que dura un tic. */
	private static final int LENGUA = 45, TIC = 50;
	/** La nota más grave de los solos: por debajo están los acordes. */
	private static final int SOLO = 52;

	/** Lo que se puede tocar con ese instrumento. @param melodia la que se sigue, o null si se toca libre; @param serie los acordes que se rasguean y pieza, la que se sigue en una guitarra, o null; @param ritmo el de la percusión, o null; @param tema la canción que se toca con su base, o null */
	record Modo(String nombre, Escala escala, Melodia melodia, Cuerdas.Serie serie, Cuerdas.Pieza pieza, Compas.Ritmo ritmo, Tema tema) {
		Modo(String nombre, Escala escala, Melodia melodia) {
			this(nombre, escala, melodia, null, null, null, null);
		}

		Modo(Tema tema) {
			this(tema.nombre(), null, null, null, null, null, tema);
		}

		boolean cuerdas() {
			return this.serie != null || this.pieza != null;
		}
	}

	private static Timbre timbre;
	private static Orquesta.Musico musico;
	private static List<Modo> modos = List.of();
	private static int modo;
	private static int[] escala = {};
	private static Iman iman;
	/** Dónde está la mano: 0 es la nota más grave de la escala. */
	private static float mano;
	private static float fuerza = .62F;
	private static boolean pulsaba, sopla, suena, cede, nada;
	/** Si alguien espera oírla: entonces, el clic no abre su tienda. */
	private static boolean encargo;
	private static long antes, ultima = -SIGUE, cogido, calla;
	private static final Set<Timbre> AFINADOS = new HashSet<>();
	static final Apuntes APUNTES = new Apuntes();
	/** Qué números tiene pulsados: el acorde se elige al pulsar, sin esperar al siguiente tic. */
	private static final boolean[] NUMEROS = new boolean[6];
	/** Lo último que se ha contado, para no repetirlo: cuándo, qué, y con qué fuerza y altura. */
	private static long contado;
	private static int contada = -1;
	private static float suFuerza, suDobla;

	// La melodía que se sigue.
	private static int van, toques, alEmpezar;
	private static boolean empezada, completa;
	private static float lleva;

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

	/** Si apunta a algo que el clic derecho abre o acciona. */
	private static boolean apuntaAAlgo(Minecraft mc) {
		if (mc.hitResult instanceof EntityHitResult e) {
			return !encargo && !(e.getEntity() instanceof Player);
		}
		if (!(mc.hitResult instanceof BlockHitResult b) || mc.level == null || b.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
			return false;
		}
		Block bloque = mc.level.getBlockState(b.getBlockPos()).getBlock();
		if (encargo && !(bloque instanceof DoorBlock)) {
			return false;
		}
		if (bloque instanceof NoteBlock || bloque instanceof JukeboxBlock || bloque instanceof ShelfBlock && prestado(mc)) {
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

	/** Si es el que se prueba en la tienda (juego/Prueba). */
	private static boolean prestado(Minecraft mc) {
		for (InteractionHand m : InteractionHand.values()) {
			CustomData d = mc.player.getItemInHand(m).get(DataComponents.CUSTOM_DATA);
			if (d != null && d.copyTag().contains("calvoscraft_prueba")) {
				return true;
			}
		}
		return false;
	}

	private static void pulsar(Minecraft mc) {
		boolean pulsa = timbre != null && mc.options.keyUse.isDown() && mc.gui.screen() == null && mc.mouseHandler.isMouseGrabbed();
		if (pulsa && !pulsaba) {
			if (mc.player.isShiftKeyDown()) {
				nada = true;
				elegir((modo + 1) % modos.size());
				AbstractWidget.playButtonClickSound(mc.getSoundManager());
			} else {
				cede = ahora() - ultima > SIGUE && apuntaAAlgo(mc);
				sopla = !cede;
				toques++;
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
		return timbre != null && modo < modos.size() && modos.get(modo).cuerdas();
	}

	/** Si lo que se toca ahora es percusión. */
	static boolean conGolpes() {
		return timbre != null && !modos.isEmpty() && timbre.manera() == Timbre.Manera.GOLPES;
	}

	/** Si lo que se toca ahora es una canción con su base. */
	static boolean conTema() {
		return timbre != null && modo < modos.size() && modos.get(modo).tema != null;
	}

	/** Si los números eligen acorde en vez de objeto: mientras se toca y un poco después. */
	static boolean conNumeros() {
		return conCuerdas() && Rasgueo.conAcordes() && ahora() - ultima < ELIGE;
	}

	/** Lo que se haya pulsado para elegir acorde no cambia el objeto que se lleva. */
	public static void gastaNumeros() {
		if (conNumeros()) {
			for (int i = 0; i < NUMEROS.length; i++) {
				while (Minecraft.getInstance().options.keyHotbarSlots[i].consumeClick()) {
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
		if (conNumeros() && y != 0) {
			Rasgueo.gira(y > 0 ? -1 : 1);
			return true;
		}
		if (!sujeta() || y == 0) {
			return false;
		}
		if (conGolpes()) {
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
		callar();
		timbre = t;
		musico = null;
		if (t == null) {
			modos = List.of();
			return;
		}
		if (AFINADOS.add(t)) {
			Orquesta.preparar(t);
		}
		cogido = ahora();
		pulsaba = mc.options.keyUse.isDown();
		nada = pulsaba;
		List<Modo> l = new ArrayList<>();
		Cuerdas suyas = Cuerdas.de(t.clave());
		if (suyas != null) {
			suyas.series().forEach(e -> l.add(new Modo("Tocar libre · " + e.nombre(), null, null, e, null, null, null)));
		}
		t.escalas().forEach(e -> l.add(new Modo("Tocar libre · " + e.nombre(), e, null)));
		t.melodias().forEach(m -> l.add(new Modo(m.nombre(), m.escala(), m)));
		if (suyas != null) {
			suyas.piezas().forEach(e -> l.add(new Modo(e.nombre(), null, null, null, e, null, null)));
		}
		if (t.manera() == Timbre.Manera.GOLPES) {
			l.add(new Modo("Tocar libre", null, null));
			Compas.de(t.clave()).forEach(r -> l.add(new Modo(r.nombre(), null, null, null, null, r, null)));
		}
		// Las canciones, lo primero que se encuentra al cambiar.
		l.addAll(1, Tema.de(t.clave()).stream().filter(TemaAbierto::hay).map(Modo::new).toList());
		modos = l;
		elegir(0);
	}

	private static void elegir(int cual) {
		callar();
		int nota = iman != null && escala.length > 0 ? escala[Math.clamp(Math.round(mano), 0, escala.length - 1)] : (timbre.grave() + timbre.aguda()) / 2;
		modo = cual;
		Modo m = modos.get(cual);
		cogido = ahora();
		if (m.cuerdas()) {
			Rasgueo.elegir(timbre, m.serie, m.pieza);
			return;
		}
		if (conGolpes()) {
			Golpeo.elegir(timbre, m.ritmo);
			return;
		}
		if (m.tema != null) {
			Actuacion.elegir(timbre, m.tema);
			Partitura.cambiar();
			return;
		}
		escala = m.escala.entre(timbre.manera() == Timbre.Manera.CUERDAS ? SOLO : timbre.grave(), timbre.aguda());
		iman = new Iman(escala);
		mano = lugar(m.melodia == null ? nota : Timbre.DO + m.melodia.pasos()[0]);
		van = 0;
		lleva = 0;
		empezada = completa = false;
		Partitura.cambiar();
	}

	/** El de esa nota en la escala, o el más cercano. */
	static int lugar(int nota) {
		int mejor = 0;
		for (int i = 0; i < escala.length; i++) {
			mejor = Math.abs(escala[i] - nota) < Math.abs(escala[mejor] - nota) ? i : mejor;
		}
		return mejor;
	}

	/** En cada imagen, antes de que el ratón mueva la vista. @return si lo que se ha movido hacia arriba o hacia abajo es para el instrumento */
	public static boolean mueve(double dy) {
		Minecraft mc = Minecraft.getInstance();
		long ns = System.nanoTime(), ahora = ns / 1_000_000;
		float dt = Math.clamp((ns - antes) / 1e9F, 0, .1F);
		antes = ns;
		seguir(mc);
		if (timbre == null) {
			return false;
		}
		pulsar(mc);
		boolean suya = sopla || ahora - ultima < SUJETA || conTema() && Actuacion.anda();
		double s = mc.options.sensitivity().get() * .6 + .2;
		float gira = suya ? (float) (dy * s * s * s * 8 * .15) : 0;
		if (conCuerdas()) {
			acordes(mc);
			Rasgueo.mueve(gira, dt, sopla);
			ultima = sopla ? ahora : ultima;
			return suya;
		}
		if (conGolpes()) {
			Golpeo.mueve(gira, dt, sopla);
			ultima = sopla ? ahora : ultima;
			return suya;
		}
		if (conTema()) {
			Actuacion.mueve(gira, dt, sopla);
			ultima = sopla || Actuacion.anda() ? ahora : ultima;
			Partitura.anotar(ahora, Actuacion.lugar(), Actuacion.suena() ? fuerza : 0);
			return suya;
		}
		if (suya) {
			mano = Math.clamp(mano - gira / GRADOS, -.45F, escala.length - .55F);
		}
		iman.mueve(mano, dt, sopla, esperada());
		if (sopla) {
			ultima = ahora;
			seguirMelodia(dt, ahora);
			if (ahora < calla) {
				silencio();
			} else {
				// Siempre se pregunta: al rato de no tocar, la orquesta lo olvida.
				musico = Orquesta.yo(timbre);
				// Las notas agudas piden algo más de aire.
				float f = Math.clamp(fuerza + .012F * (iman.paso() - escala.length / 2F), .08F, 1);
				musico.voz().viaja(iman.viaja());
				suene(musico, iman.nota(), f, iman.dobla());
				suena = true;
			}
		} else {
			silencio();
		}
		Partitura.anotar(ahora, suena ? iman.lugar() : mano, suena ? fuerza : 0);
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

	/** Una nota que empieza o que sigue: suena aquí y, si ha cambiado algo, se cuenta a los demás. */
	static void suene(Orquesta.Musico quien, int nota, float f, float dobla) {
		quien.gesto(Instrumento.NOTA, nota, f, dobla);
		long ahora = ahora();
		if (nota != contada || ahora - contado > LATIDO || ahora - contado > MINIMO && (Math.abs(f - suFuerza) > .04F || Math.abs(dobla - suDobla) > .03F)) {
			contado = ahora;
			contada = nota;
			suFuerza = f;
			suDobla = dobla;
			APUNTES.apuntar(Instrumento.NOTA, nota, f, dobla);
		}
	}

	static void calla(Orquesta.Musico quien) {
		quien.gesto(Instrumento.CALLA, 0, 0, 0);
		contada = -1;
		APUNTES.apuntar(Instrumento.CALLA, 0, 0, 0);
	}

	/** La que se ha elegido con la rueda. */
	static float fuerza() {
		return fuerza;
	}

	private static void silencio() {
		if (conCuerdas()) {
			Rasgueo.callar();
		} else if (conGolpes()) {
			Golpeo.callar();
		} else if (conTema()) {
			Actuacion.callar();
		}
		if (suena) {
			calla(musico);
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

	private static int nota(int i) {
		int[] p = melodia().pasos();
		return 2 * i < p.length && p[2 * i] != Timbre.SILENCIO ? lugar(Timbre.DO + p[2 * i]) : -1;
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
		int paso = iman.paso(), sigue = siguiente(van), fin = melodia().pasos().length / 2;
		float dura = melodia().pasos()[2 * van + 1] * TIC / 1000F;
		if (completa) {
			return;
		}
		if (!empezada) {
			if (paso == nota(van)) {
				empezar(van);
			}
		} else if (sigue < fin && paso == nota(sigue) && (nota(sigue) != nota(van) || toques != alEmpezar)) {
			empezar(sigue);
		} else if (paso == nota(van)) {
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
		if (timbre != null && (mc.gui.screen() != null || !mc.mouseHandler.isMouseGrabbed() || enMano(mc) != timbre)) {
			callar();
			seguir(mc);
		}
		contar();
	}

	// ---- Para dibujarlo ----

	/** Lo que hay que enseñar ahora. @param tema la canción que se toca, o null: lo demás de ella, en {@link Actuacion}; @param nombre el de la melodía o la escala; @param melodia la que se sigue, o null; @param van por qué nota, y lleva, cuántos segundos de ella; @param esperada a cuál conviene ir, o -1 */
	record Vista(Timbre timbre, String nombre, int[] escala, float mano, float lugar, int paso, boolean suena, float fuerza, Melodia melodia, int van, float lleva, boolean empezada, boolean completa, int esperada, long quieta, Tema tema) {
	}

	/** Cuánto hace que no toca, en milésimas. */
	static long quieta() {
		return ahora() - Math.max(ultima, cogido);
	}

	static String nombre() {
		return modos.get(modo).nombre;
	}

	/** @return null si no lleva ninguno, o si lo que toca es percusión o una guitarra con acordes o una pieza */
	static Vista vista() {
		if (conTema()) {
			return new Vista(timbre, nombre(), Actuacion.filas(), Actuacion.lugar(), Actuacion.lugar(), Math.round(Actuacion.lugar()), Actuacion.suena(), fuerza, null, 0, 0, false, Actuacion.acabada(), -1, quieta(), Actuacion.tema());
		}
		return timbre == null || modos.isEmpty() || conCuerdas() || conGolpes() ? null
			: new Vista(timbre, modos.get(modo).nombre, escala, mano, suena ? iman.lugar() : mano, iman.paso(), suena, fuerza, melodia(), van, lleva, empezada, completa, esperada(), quieta(), null);
	}
}
