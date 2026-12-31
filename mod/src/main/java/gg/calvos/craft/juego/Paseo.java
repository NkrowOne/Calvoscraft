package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Obras;
import gg.calvos.craft.ciudad.Plano;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Las parcelas que se visitan: a quién le gustan, el paseo de una a otra y el aviso a su dueño. */
public final class Paseo {
	/** Lo que lleva encima del suelo una parcela con algo construido: bloques de varias clases o, si no, muchos. */
	private static final int CONSTRUIDA = 100, CLASES = 3, MUCHOS = 1000;
	/** Los bloques nuevos en un día con los que se sabe que alguien sigue construyendo, y los días que dura siendo reciente. */
	private static final int OBRA = 50, RECIENTE = 7;
	/** Segundos en una parcela para que sea una visita y no alguien de paso. */
	private static final int VISITA = 5;
	private static final String AVISO = "Visitas a tu parcela";

	/** Lo que se sabe de una parcela. Va con su título: quien la consigue después empieza de cero. */
	static final class Ficha {
		Set<UUID> gusta = new HashSet<>();
		boolean construida;
		/** El último día con obra. */
		long obra;
	}

	/** Lo que se le cuenta a un dueño: quiénes han ido y a cuántos les ha gustado desde el último aviso que leyó, y qué día fue. */
	static final class Visitas {
		Set<UUID> han = new HashSet<>(), gusta = new HashSet<>();
		long dia;
		/** Si el aviso está puesto y sin leer, y la línea que leerá al entrar, o null si estaba dentro. */
		boolean puesto;
		String linea;
	}

	/** Por qué parcelas se pasea. */
	enum Clase {
		GUSTAN("nether_star", "Las que más gustan"), RECIENTES("bricks", "Con obra reciente"), AMIGOS("player_head", "De tus amigos");

		final String icono, nombre;

		Clase(String icono, String nombre) {
			this.icono = icono;
			this.nombre = nombre;
		}

		String clave() {
			return this.name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	/** Un paseo empezado. El orden no cambia por el camino. */
	static final class Ruta {
		final List<Plano.Parcela> parcelas;
		int va = -1;

		Ruta(List<Plano.Parcela> parcelas) {
			this.parcelas = parcelas;
		}

		boolean ultima() {
			return this.va >= this.parcelas.size() - 1;
		}

		/** «3 de 12» */
		String cual() {
			return this.va + 1 + " de " + this.parcelas.size();
		}
	}

	/** En qué parcela está alguien, cuántos segundos lleva y si ha viajado hasta ella: entonces también vale verla desde la entrada. */
	private static final class Estancia {
		final Plano.Parcela parcela;
		final boolean viaje;
		int segundos;

		Estancia(Plano.Parcela parcela, boolean viaje) {
			this.parcela = parcela;
			this.viaje = viaje;
		}
	}

	private static final Map<UUID, Ruta> RUTAS = new HashMap<>();
	private static final Map<UUID, Estancia> ESTANCIAS = new HashMap<>();
	/** Los bloques nuevos de hoy en cada parcela. */
	private static final Map<Integer, Integer> OBRAS_DE_HOY = new HashMap<>();
	private static long dia;
	private static int turno;

	private Paseo() {
	}

	private static Ficha ficha(Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		return t == null ? null : t.ficha;
	}

	/** Se va a vaciar: lo que gustaba ya no está. */
	static void vaciar(Plano.Parcela p) {
		OBRAS_DE_HOY.remove(p.id());
		if (ficha(p) != null) {
			Parcelas.titulo(p.id()).ficha = new Ficha();
			Parcelas.guardar();
		}
	}

	public static void salir(UUID id) {
		RUTAS.remove(id);
		ESTANCIAS.remove(id);
	}

	// --- Si tiene algo construido -----------------------------------------------------------------------------

	/** Alguien ha puesto un bloque nuevo en ella. */
	static void obra(Plano.Parcela p) {
		Ficha f = ficha(p);
		if (f != null && f.obra != Economia.hoy() && OBRAS_DE_HOY.merge(p.id(), 1, Integer::sum) >= OBRA) {
			f.obra = Economia.hoy();
			Parcelas.guardar();
		}
	}

	/** Mira por encima del suelo, si sus chunks están cargados; si no, vale lo que se sabía. Con cien bloques le basta casi siempre. @return si tiene algo construido */
	private static boolean mirar(Plano.Parcela p) {
		Ficha f = ficha(p);
		if (f == null) {
			return false;
		}
		ServerLevel nivel = Comandos.ciudad();
		int cx = p.minX() >> 4, cz = p.minZ() >> 4, ancho = (p.maxX() >> 4) - cx + 1, largo = (p.maxZ() >> 4) - cz + 1;
		LevelChunk[] chunks = new LevelChunk[ancho * largo];
		for (int i = 0; i < chunks.length; i++) {
			chunks[i] = nivel.getChunkSource().getChunkNow(cx + i % ancho, cz + i / ancho);
			if (chunks[i] == null) {
				return f.construida;
			}
		}
		boolean construida = !Vaciado.enMarcha(p) && construida(p, chunks, cx, cz, ancho);
		if (construida != f.construida) {
			f.construida = construida;
			Parcelas.guardar();
		}
		return construida;
	}

	private static boolean construida(Plano.Parcela p, LevelChunk[] chunks, int cx, int cz, int ancho) {
		Set<Block> clases = new HashSet<>();
		int n = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = p.minX(); x <= p.maxX(); x++) {
			for (int z = p.minZ(); z <= p.maxZ(); z++) {
				LevelChunk c = chunks[(x >> 4) - cx + ((z >> 4) - cz) * ancho];
				for (int y = c.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z); y > p.y(); y--) {
					BlockState b = c.getBlockState(pos.set(x, y, z));
					if (!b.isAir()) {
						clases.add(b.getBlock());
						n++;
						if (n >= CONSTRUIDA && clases.size() >= CLASES || n >= MUCHOS) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}

	// --- Me gusta ---------------------------------------------------------------------------------------------

	/** A cuántos les gusta. Quien ha conseguido después permiso para construir en ella ya no cuenta. */
	private static Stream<UUID> gusta(Plano.Parcela p) {
		Ficha f = ficha(p);
		return f == null ? Stream.empty() : f.gusta.stream().filter(id -> !Parcelas.puede(p.id(), id));
	}

	/** «7 personas», o null si aún no le gusta a nadie. */
	static String aCuantos(Plano.Parcela p) {
		int n = (int) gusta(p).count();
		return n == 0 ? null : personas(n);
	}

	private static String personas(int n) {
		return n == 1 ? "una persona" : n + " personas";
	}

	static boolean leGusta(ServerPlayer j, Plano.Parcela p) {
		return ficha(p) != null && ficha(p).gusta.contains(j.getUUID());
	}

	/** Si puede decir que le gusta: es de otro, no construye en ella y tiene algo que ver. */
	static boolean opina(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		return t != null && !t.porVaciar && !Parcelas.puede(p.id(), j.getUUID()) && (t.ficha.construida || mirar(p));
	}

	/** Se lee sobre la barra de objetos, sin dejar nada en el chat. */
	static void gustar(ServerPlayer j, Plano.Parcela p, boolean si) {
		UUID id = j.getUUID();
		String pega = !si ? leGusta(j, p) ? null : "&fNo le habías dado «Me gusta» a esa parcela."
			: Parcelas.puede(p.id(), id) ? "&cNo puedes dar «Me gusta» a una parcela en la que construyes."
			: !opina(j, p) ? "&cEsa parcela todavía no tiene nada construido."
			: !Concurso.junto(j, p) ? "&fVisita la parcela para darle «Me gusta»."
			: null;
		if (pega != null) {
			j.sendSystemMessage(Texto.aviso(pega));
			return;
		}
		UUID dueno = Parcelas.titulo(p.id()).dueno;
		if (si && ficha(p).gusta.add(id)) {
			Parcelas.guardar();
			contar(dueno, id, true);
		} else if (!si) {
			ficha(p).gusta.remove(id);
			if (Parcelas.cuenta(dueno).visitas != null) {
				Parcelas.cuenta(dueno).visitas.gusta.remove(id);
			}
			Parcelas.guardar();
		}
		String cuantos = aCuantos(p);
		j.sendSystemMessage(Texto.de(si ? "&aTe gusta la parcela de " + Parcelas.nombre(dueno) + ". &fGusta a &e" + cuantos : "&fHas quitado tu «Me gusta»" + (cuantos == null ? "" : ". Gusta a &e" + cuantos)), true);
	}

	// --- El paseo ---------------------------------------------------------------------------------------------

	static Ruta ruta(ServerPlayer j) {
		return RUTAS.get(j.getUUID());
	}

	/** La parcela del paseo en la que está ahora, o null si no pasea o se ha ido a otro sitio. */
	static Plano.Parcela paseando(ServerPlayer j) {
		Ruta r = ruta(j);
		Plano.Parcela p = r == null || r.va < 0 ? null : r.parcelas.get(r.va);
		return p != null && Parcelas.titulo(p.id()) != null && Concurso.junto(j, p) ? p : null;
	}

	/** Si se puede enseñar: tiene dueño, algo construido y no se está vaciando. */
	private static boolean seVisita(Plano.Parcela p, UUID quien) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		return t != null && !t.dueno.equals(quien) && !t.porVaciar && t.ficha.construida && Obras.disponible(p) && !Vaciado.enMarcha(p);
	}

	/** Las de esa clase, en su orden. Las que empatan salen en un orden distinto para cada uno y cada día. */
	static List<Plano.Parcela> parcelas(ServerPlayer j, Clase cual) {
		UUID yo = j.getUUID();
		long hoy = Economia.hoy();
		Set<UUID> amigos = cual == Clase.AMIGOS ? Parcelas.idsDeAmigos(yo) : Set.of();
		// El orden lo deciden quienes ya llevan un tiempo jugando, como los votos del concurso.
		Map<Plano.Parcela, Long> orden = new HashMap<>();
		Plano.PARCELAS.stream().filter(p -> seVisita(p, yo)).filter(p -> switch (cual) {
			case GUSTAN -> true;
			case RECIENTES -> ficha(p).obra > hoy - RECIENTE;
			case AMIGOS -> amigos.contains(Parcelas.titulo(p.id()).dueno) || Parcelas.puede(p.id(), yo);
		}).forEach(p -> orden.put(p, cual == Clase.RECIENTES ? ficha(p).obra : gusta(p).filter(Economia::veterano).count()));
		return orden.keySet().stream().sorted(Comparator.<Plano.Parcela>comparingLong(orden::get).reversed().thenComparingInt(p -> (p.id() ^ yo.hashCode() ^ (int) hoy) * 0x9E3779B9)).toList();
	}

	static void empezar(ServerPlayer j, Clase cual) {
		RUTAS.put(j.getUUID(), new Ruta(parcelas(j, cual)));
		siguiente(j);
	}

	static void siguiente(ServerPlayer j) {
		Ruta r = ruta(j);
		if (r == null) {
			MenuPaseo.abrir(j);
			return;
		}
		do {
			r.va++;
		} while (r.va < r.parcelas.size() && !seVisita(r.parcelas.get(r.va), j.getUUID()));
		if (r.va >= r.parcelas.size()) {
			RUTAS.remove(j.getUUID());
			MenuPaseo.abrir(j);
			return;
		}
		Plano.Parcela p = r.parcelas.get(r.va);
		Comandos.ir(j, p);
		String cuantos = aCuantos(p);
		MutableComponent linea = Texto.aviso("&fParcela de &e" + Parcelas.nombre(Parcelas.titulo(p.id()).dueno) + "&f, " + r.cual() + "." + (cuantos == null ? "" : " Gusta a &e" + cuantos + "&f."));
		if (Bedrock.es(j)) {
			linea.append(Texto.de(" &fPara seguir o decir que te gusta: &e/parcela pasear"));
		} else {
			if (opina(j, p) && !leGusta(j, p)) {
				linea.append(" ").append(Texto.boton("&a[Me gusta]", "/parcela gusta " + p.id(), "&fSe lo contaremos a su dueño"));
			}
			linea.append(" ").append(r.ultima() ? Texto.boton("&e[Otro paseo]", "/parcela pasear", "&fEsta es la última. Elige qué parcelas quieres ver")
				: Texto.boton("&e[Siguiente]", "/parcela pasear siguiente", "&fVe a la siguiente parcela"));
		}
		j.sendSystemMessage(linea);
	}

	// --- Las visitas y su aviso -------------------------------------------------------------------------------

	/** Ha viajado hasta la entrada de una parcela. */
	static void llega(ServerPlayer j, Plano.Parcela p) {
		ESTANCIAS.put(j.getUUID(), new Estancia(p, true));
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % 20 != 0) {
			return;
		}
		// Una parcela por segundo: así se reconocen también las que ya estaban construidas.
		mirar(Plano.PARCELAS.get(turno++ % Plano.PARCELAS.size()));
		if (dia != Economia.hoy()) {
			dia = Economia.hoy();
			OBRAS_DE_HOY.clear();
			// Las visitas de ayer que llegaron después de leer el aviso.
			Parcelas.cuentas().stream().filter(id -> Parcelas.cuenta(id).visitas != null && !Parcelas.cuenta(id).visitas.puesto).forEach(Paseo::avisar);
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j)) {
				leido(j.getUUID());
				estar(j);
			}
		}
	}

	private static void estar(ServerPlayer j) {
		UUID id = j.getUUID();
		Estancia e = ESTANCIAS.get(id);
		Plano.Parcela p = j.level().dimension() != Level.OVERWORLD || j.isSpectator() ? null : Plano.parcelaEn(j.getBlockX(), j.getBlockZ());
		if (p == null && e != null && e.viaje && Concurso.junto(j, e.parcela)) {
			p = e.parcela;
		}
		if (p == null) {
			ESTANCIAS.remove(id);
			return;
		}
		if (e == null || e.parcela != p) {
			e = new Estancia(p, false);
			ESTANCIAS.put(id, e);
		}
		if (++e.segundos == VISITA && opina(j, p)) {
			contar(Parcelas.titulo(p.id()).dueno, id, false);
		}
	}

	private static void contar(UUID dueno, UUID quien, boolean gusta) {
		if (Parcelas.cuenta(dueno).silenciados.contains(Notificaciones.Tipo.JUGADORES.clave())) {
			return;
		}
		leido(dueno);
		Parcelas.Cuenta c = Parcelas.paraApuntar(dueno);
		if (c.visitas == null) {
			c.visitas = new Visitas();
		}
		if (c.visitas.han.add(quien) | gusta && c.visitas.gusta.add(quien)) {
			avisar(dueno);
		}
	}

	/** Uno al día, en la campana. Mientras no lo lee, el nuevo ocupa el sitio del anterior; si no está conectado, también lo lee al entrar. */
	private static void avisar(UUID id) {
		Visitas v = Parcelas.cuenta(id).visitas;
		if (v == null || v.han.isEmpty() || v.dia == Economia.hoy()) {
			return;
		}
		List<Plano.Parcela> suyas = Parcelas.de(id);
		if (suyas.isEmpty()) {
			Parcelas.paraApuntar(id).visitas = null; // Ya no tiene ninguna.
			return;
		}
		int n = v.han.size(), gusta = v.gusta.size();
		String cual = suyas.size() == 1 ? "tu parcela" : "tus parcelas", a = gusta == 1 ? "una" : String.valueOf(gusta);
		String linea = n == 1 ? "&eUna persona &fha visitado " + cual + (gusta == 0 ? "." : " y le ha gustado.")
			: "&fHan visitado " + cual + " &e" + n + " personas" + (gusta == 0 ? "&f." : " &fy ha gustado a &e" + a + "&f.");
		String detalle = n == 1 ? "Una persona" + (gusta == 0 ? "" : ", y le ha gustado") : n + " personas" + (gusta == 0 ? "" : ", y ha gustado a " + a);
		boolean dentro = CalvosCraft.servidor().getPlayerList().getPlayer(id) != null;
		Parcelas.cambiar(id, c -> {
			c.avisos.remove(v.linea);
			v.linea = dentro ? null : linea;
			if (!dentro) {
				c.avisos.add(linea);
			}
			v.puesto = true;
		});
		Buzon.renovar(id, "parcela", AVISO, detalle, suyas.size() == 1 ? "/parcela opciones " + suyas.getFirst().id() : "/parcela lista");
	}

	/** Si ya ha leído el aviso, en la campana o al entrar, el siguiente será otro día y empieza de cero. */
	private static void leido(UUID id) {
		Visitas v = Parcelas.cuenta(id).visitas;
		if (v != null && v.puesto && (v.linea != null ? !Parcelas.cuenta(id).avisos.contains(v.linea) : !Buzon.espera(id, AVISO))) {
			v.puesto = false;
			v.linea = null;
			v.han.clear();
			v.gusta.clear();
			v.dia = Economia.hoy();
			Buzon.visto(id, AVISO);
		}
	}
}
