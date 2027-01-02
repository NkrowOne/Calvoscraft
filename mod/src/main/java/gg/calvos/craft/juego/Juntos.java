package gg.calvos.craft.juego;

import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.BandaPayload;
import gg.calvos.craft.red.GestosPayload.Gesto;
import gg.calvos.craft.red.JuntosPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Tocar entre varios una canción que lo admite ({@link Conjunta}). Nadie espera a nadie: quien la empieza ya es una banda de uno, y los demás se unen cuando quieren, al principio de una frase.
 * Aquí solo se guarda cuándo empezó, quién toca cada parte y si acierta. La canción la pone cada juego en el suyo (cliente/Banda), así que lo que tarde un mensaje no descoloca a nadie.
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

		private Musico(ServerPlayer j, Tema tema, int entra) {
			this.quien = j.getUUID();
			this.tema = tema;
			this.entra = entra;
			this.sitio = j.position();
		}
	}

	private static final class Banda {
		private final int id = ++cuantas;
		private final Conjunta cual;
		/** Cuándo empezó la canción, en nanosegundos de este reloj: los tics no valen, porque a veces van con retraso. */
		private final long desde;
		private final List<Musico> musicos = new ArrayList<>();
		private int avisa;
		/** A quiénes se les ha contado. */
		private Set<UUID> saben = Set.of();

		private Banda(Conjunta cual, long desde) {
			this.cual = cual;
			this.desde = desde;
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
				acierta(j, b, m, p);
			}
			return;
		}
		Tema quiere = Tema.de(p.valor());
		String lleva = quiere == null || Conjunta.de(quiere) != b.cual ? null : quiere.instrumentos().stream().filter(i -> Feria.enMano(j, i)).findFirst().orElse(null);
		int entra = b.cual.siguiente(b.va() + TIEMPO);
		if (lleva == null || entra >= b.cual.dura()) {
			return;
		}
		if (m != null) {
			if (p.que() == JuntosPayload.PARTE && m.tema != quiere && libre(b, b.cual.parte(quiere))) {
				m.tema = quiere;
				m.entra = entra;
				m.bien = true;
				contar(j.level().getServer(), b);
			}
			return;
		}
		if (p.que() != JuntosPayload.UNIRSE || b.musicos.size() >= CABEN || b.musicos.stream().map(x -> jugador(j.level().getServer(), x)).noneMatch(q -> q != null && q.level() == j.level() && q.distanceToSqr(j) <= (CERCA + 2) * (CERCA + 2))) {
			return;
		}
		salir(j);
		b.musicos.add(new Musico(j, reparte(b, quiere, lleva), entra));
		contar(j.level().getServer(), b);
	}

	private static boolean libre(Banda b, Conjunta.Parte p) {
		return b.musicos.stream().noneMatch(m -> b.cual.parte(m.tema) == p);
	}

	/** La que quería o, si se le han adelantado, la primera libre de las suyas. Si no queda ninguna, toca la misma que otro: nadie se queda fuera. */
	private static Tema reparte(Banda b, Tema quiere, String lleva) {
		return libre(b, b.cual.parte(quiere)) ? quiere : b.cual.para(lleva).stream().filter(t -> libre(b, b.cual.parte(t))).findFirst().orElse(quiere);
	}

	private static void acierta(ServerPlayer j, Banda b, Musico m, JuntosPayload p) {
		int segundo = (int) (ahora() / 1000);
		m.avisos = m.segundo == segundo ? m.avisos + 1 : 0;
		m.segundo = segundo;
		m.visto = ahora();
		if (m.avisos > CUOTA) {
			return;
		}
		m.bien = p.bien();
		m.tanto = p.tanto();
		JuntosPayload aviso = new JuntosPayload(JuntosPayload.ACIERTA, b.id, j.getId(), JuntosPayload.acierta(m.bien, m.tanto));
		for (UUID id : b.saben) {
			ServerPlayer q = j.level().getServer().getPlayerList().getPlayer(id);
			if (q != null && q != j) {
				ServerPlayNetworking.send(q, aviso);
			}
		}
	}

	/** Deja de tocar: su parte vuelve a la grabación y la canción sigue para los demás. */
	static void salir(ServerPlayer j) {
		Banda b = de(j);
		if (b != null) {
			b.musicos.remove(b.de(j));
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
		}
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
			return new BandaPayload.Uno(j.getId(), j.getGameProfile().name(), m.tema.instrumentos().stream().filter(i -> Feria.enMano(j, i)).findFirst().orElse(m.tema.instrumentos().getFirst()), m.tema.numero(), m.entra, m.bien, m.tanto);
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
			BANDAS.remove(b.id);
		}
	}
}
