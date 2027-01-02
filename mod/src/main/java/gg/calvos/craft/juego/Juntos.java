package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.BandaPayload;
import gg.calvos.craft.red.GestosPayload.Gesto;
import gg.calvos.craft.red.JuntosPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Tocar entre varios una canción que lo admite ({@link Conjunta}). Nadie espera a nadie: quien la empieza ya es una banda de uno, y los demás se unen cuando quieren, al principio de una frase.
 * Aquí solo se guarda cuándo empezó, quién toca cada parte y si acierta. La canción la pone cada juego en el suyo (cliente/Banda), así que lo que tarde un mensaje no descoloca a nadie.
 * A quien no lleva el modpack se la pone el servidor: en Bedrock, a trozos ({@link Tramos}), y las partes que lleva alguien, nota a nota y a compás ({@link Atril}).
 */
final class Juntos {
	/** Cuántos caben, a cuántos bloques de uno de ellos hay que estar para unirse, a cuántos de los demás se deja de tocar y hasta dónde se cuenta que están tocando. */
	private static final int CABEN = 6, CERCA = 16, LEJOS = 24, CUENTA = 48;
	/** Cada cuántos tics se dice por dónde van, y cuánto se espera a quien no da señales, en milésimas. */
	private static final int CADA = 20, SE_PIERDE = 4500;
	/** Lo que tiene que faltar para la frase siguiente para entrar en ella, y lo que sigue la banda después del final, en milésimas. */
	private static final int TIEMPO = 1500, COLETILLA = 1500;
	/** Cuántas veces por segundo se acepta que alguien pase de acertar a fallar. */
	private static final int CUOTA = 30;
	/** En milésimas: hasta cuánto antes de la parte de alguien suena todavía la grabación, y lo que tiene que durar un fallo para que se calle en Bedrock. */
	private static final int ANTES = 60, SE_NOTA = 400;

	private static final class Musico {
		private final UUID quien;
		private Tema tema;
		/** Desde qué momento de la canción lleva su parte. */
		private int entra, tanto = 100;
		private boolean bien = true;
		/** La última vez que dio señales, y dónde estaba al empezar. */
		private long visto = ahora();
		private final Vec3 sitio;
		private int segundo, avisos;
		/** Lo que oye de él quien no lleva el modpack, y desde cuándo falla. */
		private Atril atril;
		private long falla;

		private Musico(ServerPlayer j, Tema tema, int entra) {
			this.quien = j.getUUID();
			this.sitio = j.position();
			this.lleva(tema, entra);
		}

		private void lleva(Tema tema, int entra) {
			this.tema = tema;
			this.entra = entra;
			this.bien = true;
			this.atril = null;
		}

		/** Con qué instrumento toca. */
		private String instrumento(ServerPlayer j) {
			return this.tema.instrumentos().stream().filter(i -> Feria.enMano(j, i)).findFirst().orElse(this.tema.instrumentos().getFirst());
		}
	}

	private static final class Banda {
		private final int id = ++cuantas;
		private final Conjunta cual;
		/** Cuándo empezó la canción, en nanosegundos de este reloj: los tics no valen, porque a veces van con retraso. */
		private final long desde;
		private final List<Musico> musicos = new ArrayList<>();
		/** Lo que ha acertado quien la ha terminado, mientras acaban los demás. */
		private final List<Integer> acabaron = new ArrayList<>();
		private int avisa;
		/** A quiénes se les ha contado. */
		private Set<UUID> saben = Set.of();
		/** Lo que suena en Bedrock: la base, que no se calla nunca, y las partes que tienen su grabación. */
		private final Tramos base;
		private final Map<Conjunta.Parte, Tramos> partes = new EnumMap<>(Conjunta.Parte.class);

		private Banda(Conjunta cual, long desde) {
			this.cual = cual;
			this.desde = desde;
			this.base = Tramos.de(cual, "base");
			for (Conjunta.Parte p : Conjunta.Parte.values()) {
				Tramos t = Tramos.de(cual, p.pista());
				if (t != null) {
					this.partes.put(p, t);
				}
			}
		}

		private int va() {
			return (int) Math.max(0, (System.nanoTime() - this.desde) / 1_000_000);
		}

		private Musico de(ServerPlayer j) {
			return this.musicos.stream().filter(m -> m.quien.equals(j.getUUID())).findFirst().orElse(null);
		}
	}

	private static final Map<Integer, Banda> BANDAS = new LinkedHashMap<>();
	private static int cuantas;

	private Juntos() {
	}

	static void registrar() {
		ServerPlayNetworking.registerGlobalReceiver(JuntosPayload.TYPE, (p, ctx) -> ctx.server().execute(() -> recibir(ctx.player(), p)));
	}

	private static long ahora() {
		return System.nanoTime() / 1_000_000;
	}

	private static ServerPlayer jugador(MinecraftServer s, Musico m) {
		return s.getPlayerList().getPlayer(m.quien);
	}

	private static Banda de(ServerPlayer j) {
		return BANDAS.values().stream().filter(b -> b.de(j) != null).findFirst().orElse(null);
	}

	/** Si está en una banda: entonces, lo que toca lo pone el juego de cada uno, a compás. */
	static boolean toca(ServerPlayer j) {
		return de(j) != null;
	}

	/** Si tocan los dos la misma canción, juntos. */
	static boolean tocan(ServerPlayer j, Entity otro) {
		Banda b = de(j);
		return b != null && otro instanceof ServerPlayer o && de(o) == b;
	}

	/** Lo que cuenta su juego de la canción que toca. Las que no son para tocar entre varios siguen como siempre. @return lo que hay que repartir a los demás */
	static List<Gesto> aparta(ServerPlayer j, List<Gesto> gestos) {
		if (gestos.stream().noneMatch(g -> g.que() == Instrumento.TEMA)) {
			return gestos;
		}
		List<Gesto> quedan = new ArrayList<>();
		for (Gesto g : gestos) {
			Tema t = g.que() == Instrumento.TEMA ? Tema.de(g.n()) : null;
			Conjunta c = Conjunta.de(t);
			if (c != null) {
				va(j, c, t, Tema.momento(g.fuerza(), g.dobla()));
				continue;
			}
			if (g.que() == Instrumento.TEMA) {
				salir(j);
			}
			quedan.add(g);
		}
		return quedan;
	}

	/** Está tocando esa parte, y va por ahí: si no tenía banda, la empieza. */
	private static void va(ServerPlayer j, Conjunta c, Tema t, int ms) {
		Banda b = de(j);
		if (b != null && b.cual == c) {
			b.de(j).visto = ahora();
			return;
		}
		salir(j);
		b = new Banda(c, System.nanoTime() - (ms + Math.clamp(j.connection.latency() / 2, 0, 400)) * 1_000_000L);
		b.musicos.add(new Musico(j, t, 0));
		BANDAS.put(b.id, b);
		contar(j.level().getServer(), b);
	}

	private static void recibir(ServerPlayer j, JuntosPayload p) {
		Banda b = BANDAS.get(p.banda());
		if (b == null || !Sesion.iniciada(j) || !j.isAlive()) {
			return;
		}
		Musico m = b.de(j);
		if (p.que() == JuntosPayload.ACIERTA) {
			if (m != null) {
				acierta(j, b, m, p.bien(), p.tanto());
			}
			return;
		}
		Tema quiere = Tema.de(p.valor());
		if (m == null && p.que() == JuntosPayload.UNIRSE) {
			unirse(j, b, quiere);
		} else if (m != null && p.que() == JuntosPayload.PARTE && m.tema != quiere && lleva(j, b, quiere) != null && libre(b, b.cual.parte(quiere)) && b.cual.queda(b.va() + TIEMPO)) {
			m.lleva(quiere, b.cual.siguiente(b.va() + TIEMPO));
			contar(j.level().getServer(), b);
		}
	}

	/** Con cuál de los instrumentos de esa parte va a tocar. @return null si no lo tiene en la mano o la parte no es de esa canción */
	private static String lleva(ServerPlayer j, Banda b, Tema quiere) {
		return quiere == null || Conjunta.de(quiere) != b.cual ? null : quiere.instrumentos().stream().filter(i -> Feria.enMano(j, i)).findFirst().orElse(null);
	}

	/** Si está cerca, hay sitio y queda canción. */
	private static boolean cabe(ServerPlayer j, Banda b) {
		return b.cual.queda(b.va() + TIEMPO) && b.musicos.size() < CABEN
			&& b.musicos.stream().map(x -> jugador(j.level().getServer(), x)).anyMatch(q -> q != null && q.level() == j.level() && q.distanceToSqr(j) <= (CERCA + 2) * (CERCA + 2));
	}

	private static void unirse(ServerPlayer j, Banda b, Tema quiere) {
		String lleva = lleva(j, b, quiere);
		if (lleva != null && cabe(j, b)) {
			salir(j);
			b.musicos.add(new Musico(j, reparte(b, quiere, lleva), b.cual.siguiente(b.va() + TIEMPO)));
			contar(j.level().getServer(), b);
		}
	}

	private static boolean libre(Banda b, Conjunta.Parte p) {
		return b.musicos.stream().noneMatch(m -> b.cual.parte(m.tema) == p);
	}

	/** La que quería o, si se le han adelantado, la primera libre de las suyas. Si no queda ninguna, toca la misma que otro: nadie se queda fuera. */
	private static Tema reparte(Banda b, Tema quiere, String lleva) {
		return libre(b, b.cual.parte(quiere)) ? quiere : b.cual.para(lleva).stream().filter(t -> libre(b, b.cual.parte(t))).findFirst().orElse(quiere);
	}

	private static void acierta(ServerPlayer j, Banda b, Musico m, boolean bien, int tanto) {
		int segundo = (int) (ahora() / 1000);
		m.avisos = m.segundo == segundo ? m.avisos + 1 : 0;
		m.segundo = segundo;
		m.visto = ahora();
		if (m.avisos > CUOTA) {
			return;
		}
		m.falla = bien || m.bien ? ahora() : m.falla;
		m.bien = bien;
		m.tanto = tanto;
		JuntosPayload aviso = new JuntosPayload(JuntosPayload.ACIERTA, b.id, j.getId(), JuntosPayload.acierta(m.bien, m.tanto));
		for (UUID id : b.saben) {
			ServerPlayer q = j.level().getServer().getPlayerList().getPlayer(id);
			if (q != null && q != j) {
				ServerPlayNetworking.send(q, aviso);
			}
		}
	}

	// --- Con las teclas de la pantalla ({@link Pulso}) ------------------------------------------------------------

	/** Una en la que cabe alguien más, para decírselo. @param quien quién la está tocando; @param parte la que le toca a quien se una */
	record Oferta(int banda, String quien, Conjunta cual, Tema parte) {
	}

	/** La más cercana a la que se puede unir con ese instrumento, o null. */
	static Oferta cerca(ServerPlayer j, String instrumento) {
		MinecraftServer s = j.level().getServer();
		return toca(j) ? null : BANDAS.values().stream().filter(b -> !b.cual.para(instrumento).isEmpty() && cabe(j, b))
			.min(Comparator.comparingDouble(b -> jugador(s, b.musicos.getFirst()) == null ? Double.MAX_VALUE : jugador(s, b.musicos.getFirst()).distanceToSqr(j)))
			.filter(b -> jugador(s, b.musicos.getFirst()) != null)
			.map(b -> new Oferta(b.id, jugador(s, b.musicos.getFirst()).getGameProfile().name(), b.cual, reparte(b, b.cual.para(instrumento).getFirst(), instrumento))).orElse(null);
	}

	/** Empieza esa canción. Si su parte entra enseguida, el principio lo pone la grabación. @param primera cuándo es su primera nota */
	static void empieza(ServerPlayer j, Tema t, int primera) {
		salir(j);
		Conjunta c = Conjunta.de(t);
		Banda b = new Banda(c, System.nanoTime());
		b.musicos.add(new Musico(j, t, primera < TIEMPO ? c.frase() : 0));
		BANDAS.put(b.id, b);
		contar(j.level().getServer(), b);
	}

	static void unirse(ServerPlayer j, int banda, Tema parte) {
		Banda b = BANDAS.get(banda);
		if (b != null) {
			unirse(j, b, parte);
		}
	}

	/** La parte que lleva, o null si ya no toca con nadie. */
	static Tema parte(ServerPlayer j) {
		Banda b = de(j);
		return b == null ? null : b.de(j).tema;
	}

	/** Desde qué momento de la canción lleva su parte. */
	static int entra(ServerPlayer j) {
		return de(j).de(j).entra;
	}

	/** Por dónde va la canción. Cada vez que se pregunta, cuenta como que sigue tocando. */
	static int va(ServerPlayer j) {
		Banda b = de(j);
		b.de(j).visto = ahora();
		return b.va();
	}

	/** Desde ahora acierta o falla, y se oye ya. */
	static void acierta(ServerPlayer j, boolean bien, int tanto) {
		Banda b = de(j);
		if (b != null) {
			acierta(j, b, b.de(j), bien, tanto);
			lee(j.level().getServer(), b, b.de(j), j);
		}
	}

	/** Lo que han acertado entre todos, de cada cien, o -1 si toca a solas. */
	static int tanto(ServerPlayer j) {
		Banda b = de(j);
		return b == null || b.musicos.size() + b.acabaron.size() < 2 ? -1 : (int) Math.round(IntStream.concat(b.musicos.stream().mapToInt(m -> m.tanto), b.acabaron.stream().mapToInt(n -> n)).average().orElse(0));
	}

	// ------------------------------------------------------------------------------------------------------------

	/** Deja de tocar: su parte vuelve a la grabación y la canción sigue para los demás. */
	static void salir(ServerPlayer j) {
		Banda b = de(j);
		if (b != null) {
			Musico m = b.de(j);
			if (b.va() > b.cual.dura() - TIEMPO) {
				b.acabaron.add(m.tanto);
			}
			b.musicos.remove(m);
			contar(j.level().getServer(), b);
		}
	}

	static void tick(MinecraftServer s) {
		for (Banda b : List.copyOf(BANDAS.values())) {
			int antes = b.musicos.size();
			b.musicos.removeIf(m -> !sigue(s, b, m));
			if (s.getTickCount() % CADA == 0) {
				separar(s, b);
			}
			if (b.va() > b.cual.dura() + COLETILLA) {
				b.musicos.clear();
			}
			if (b.musicos.size() != antes || ++b.avisa >= CADA) {
				contar(s, b);
			}
			suena(s, b);
		}
	}

	/** Un tic de lo que oye quien no lleva el modpack. */
	private static void suena(MinecraftServer s, Banda b) {
		ServerPlayer primero = b.musicos.isEmpty() ? null : jugador(s, b.musicos.getFirst());
		if (primero == null) {
			calla(b);
			return;
		}
		// Las partes, con la base.
		int ms = b.base == null ? b.va() : b.base.va(primero, b.va());
		b.partes.forEach((p, t) -> {
			List<Musico> suyos = b.musicos.stream().filter(m -> b.cual.parte(m.tema) == p && ms >= m.entra - ANTES).toList();
			// La grabación vale también para quien toca ese mismo instrumento, mientras acierta.
			if (suyos.isEmpty() || suyos.stream().anyMatch(m -> deGrabacion(s, b, m))) {
				t.va(primero, ms);
			} else {
				t.para();
			}
		});
		for (Musico m : List.copyOf(b.musicos)) {
			ServerPlayer j = jugador(s, m);
			if (j != null) {
				lee(s, b, m, j);
			}
		}
	}

	/** Lo que le toca ya a la parte de alguien. */
	private static void lee(MinecraftServer s, Banda b, Musico m, ServerPlayer j) {
		String con = m.instrumento(j);
		if (m.atril == null) {
			m.atril = new Atril(Toques.de(m.tema, Timbre.de(con)), Timbre.de(con));
		}
		int ms = b.va();
		boolean suya = ms >= m.entra - ANTES, graba = suya && deGrabacion(s, b, m) && b.partes.get(b.cual.parte(m.tema)).suena();
		List<Gesto> g = m.atril.lee(ms, suya && m.bien);
		if (Bedrock.es(j)) {
			Concierto.lee(j, con, g, graba);
		} else {
			Concierto.leen(j, con, g, graba);
		}
	}

	/** Si lo suyo puede salir, en Bedrock, de la grabación de esa parte: es de su instrumento y no lleva un rato fallando. */
	private static boolean deGrabacion(MinecraftServer s, Banda b, Musico m) {
		ServerPlayer j = jugador(s, m);
		Conjunta.Parte p = b.cual.parte(m.tema);
		return j != null && b.partes.containsKey(p) && b.cual.grabada(p, m.instrumento(j)) && (m.bien || ahora() - m.falla < SE_NOTA);
	}

	private static void calla(Banda b) {
		if (b.base != null) {
			b.base.para();
		}
		b.partes.values().forEach(Tramos::para);
	}

	private static boolean sigue(MinecraftServer s, Banda b, Musico m) {
		ServerPlayer j = jugador(s, m);
		return j != null && j.isAlive() && ahora() - m.visto < SE_PIERDE && m.tema.instrumentos().stream().anyMatch(i -> Feria.enMano(j, i));
	}

	/** Quien se ha ido lejos de todos los demás deja de tocar con ellos. Si son dos, el que más se ha movido. */
	private static void separar(MinecraftServer s, Banda b) {
		if (b.musicos.size() < 2) {
			return;
		}
		b.musicos.stream().filter(m -> {
			ServerPlayer j = jugador(s, m);
			return b.musicos.stream().filter(o -> o != m).map(o -> jugador(s, o)).filter(Objects::nonNull).noneMatch(q -> q.level() == j.level() && q.distanceToSqr(j) <= LEJOS * LEJOS);
		}).max(Comparator.comparingDouble(m -> jugador(s, m).position().distanceToSqr(m.sitio))).ifPresent(b.musicos::remove);
	}

	/** A todos los de alrededor con el modpack: quiénes tocan y por dónde van. Si ya no queda nadie, que ha acabado. */
	private static void contar(MinecraftServer s, Banda b) {
		b.avisa = 0;
		List<ServerPlayer> tocan = b.musicos.stream().map(m -> jugador(s, m)).filter(Objects::nonNull).toList();
		List<BandaPayload.Uno> l = b.musicos.stream().filter(m -> jugador(s, m) != null).map(m -> {
			ServerPlayer j = jugador(s, m);
			return new BandaPayload.Uno(j.getId(), j.getGameProfile().name(), m.instrumento(j), m.tema.numero(), m.entra, m.bien, m.tanto);
		}).toList();
		Set<UUID> saben = new HashSet<>();
		for (ServerPlayer q : s.getPlayerList().getPlayers()) {
			boolean cerca = tocan.stream().anyMatch(j -> j.level() == q.level() && j.distanceToSqr(q) < CUENTA * CUENTA);
			if ((cerca || b.saben.contains(q.getUUID())) && ServerPlayNetworking.canSend(q, BandaPayload.TYPE)) {
				ServerPlayNetworking.send(q, new BandaPayload(b.id, b.cual.numero(), b.va(), Math.clamp(q.connection.latency(), 0, 800), cerca ? l : List.of()));
				if (cerca) {
					saben.add(q.getUUID());
				}
			}
		}
		b.saben = saben;
		if (b.musicos.isEmpty()) {
			calla(b);
			BANDAS.remove(b.id);
		}
	}
}
