package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Guardado;
import gg.calvos.craft.ciudad.Plano;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Las bases protegidas del mundo salvaje. Un atril con un escudo protege el trozo de mundo (chunk) en el que está y los ocho que lo rodean, de arriba abajo.
 * Atriles y torretas no son objetos: la cuenta de cada jugador dice cuántos ha comprado y dónde están, así que no se pueden perder, vender ni copiar. Vive en world/calvoscraft/bases.json.
 */
public final class Bases {
	static final int PRECIO = 1000, PRECIO_TORRETA = 400;
	/** Sitios por jugador y torretas por sitio. */
	static final int SITIOS = 3, TORRETAS = 4;
	/** Lo que cabe en el carcaj, que es el mismo para todas las torretas de un jugador. */
	static final int CARCAJ = 1024;
	/** Trozos de mundo a cada lado del que tiene el atril. */
	private static final int LADO = 1;
	/** Los que hay entre el centro de una base y el de otra: sin tocarse si son del mismo dueño o de quien le deja construir, y con sitio de por medio si no. */
	private static final int JUNTAS = 2 * LADO + 1, AJENAS = JUNTAS + 3;
	/** Desde la muralla hasta el atril. */
	private static final int LEJOS = 128;
	/** Sin entrar en el juego. */
	private static final long ABANDONO = 30L * 24 * 60 * 60 * 1000;
	/** Con cuánta antelación se le avisa por Discord. */
	private static final long AVISO_ABANDONO = 3L * 24 * 60 * 60 * 1000;
	private static final int REPASO = 20 * 60 * 20, GUARDADO = 30 * 20;
	/** Las construcciones del juego que se pueden quedar dentro de una base: no son un sitio al que vaya todo el mundo. */
	private static final Set<String> SIN_INTERES = Set.of("mineshaft", "ruined_portal", "shipwreck", "buried_treasure", "ocean_ruin", "nether_fossil");
	/** Bloques de tierra que tiene encima una construcción para que cuente como enterrada. */
	private static final int ENTERRADA = 4;
	/** Hasta dónde puede quedar un portal nuevo del sitio que le toca. */
	private static final int PORTAL = 18;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** A quién dispara una torreta. Los nombres están guardados en bases.json: no cambiarlos. */
	enum Modo {
		TODOS("a monstruos e intrusos", "&a"), MONSTRUOS("solo a monstruos", "&e"), INTRUSOS("solo a intrusos", "&c"), NADIE("apagada", "&7");

		private final String texto, tinta;

		Modo(String texto, String tinta) {
			this.texto = texto;
			this.tinta = tinta;
		}

		boolean monstruos() {
			return this == TODOS || this == MONSTRUOS;
		}

		boolean intrusos() {
			return this == TODOS || this == INTRUSOS;
		}

		String dice() {
			return (this == NADIE ? "" : "Dispara ") + this.tinta + (this.texto);
		}
	}

	static final class Torreta {
		int x, y, z;
		Modo modo = Modo.TODOS;
		Direction mira = Direction.NORTH;

		BlockPos sitio() {
			return new BlockPos(this.x, this.y, this.z);
		}
	}

	static final class Base {
		int x, y, z;
		Direction mira = Direction.NORTH;
		List<Torreta> torretas = new ArrayList<>();
		/** La última vez que le robaron, y cuándo lo intentó cada uno (ver Pirateo). */
		long asaltada;
		Map<UUID, Long> intentos = new HashMap<>();
		/** Si las salas de una mazmorra que quede debajo son de todos, como las demás construcciones enterradas. */
		boolean mazmorras;
		transient UUID dueno;
		transient int zona;

		BlockPos sitio() {
			return new BlockPos(this.x, this.y, this.z);
		}

		int minX() {
			return ((this.x >> 4) - LADO) * 16;
		}

		int minZ() {
			return ((this.z >> 4) - LADO) * 16;
		}

		boolean dentro(int x, int z) {
			return Math.abs((x >> 4) - (this.x >> 4)) <= LADO && Math.abs((z >> 4) - (this.z >> 4)) <= LADO;
		}
	}

	static final class Dueno {
		/** Los que ha comprado; los que no están colocados los tiene guardados. */
		int atriles, torretas;
		int flechas;
		/** Aparatos para piratear las de otros. */
		int piratas;
		/** Cuándo tuvo su primer atril y la última vez que entró. */
		long desde, visto;
		List<Base> bases = new ArrayList<>();

		int colocadas() {
			return this.bases.stream().mapToInt(b -> b.torretas.size()).sum();
		}

		int atrilesGuardados() {
			return Math.max(0, this.atriles - this.bases.size());
		}

		int torretasGuardadas() {
			return Math.max(0, this.torretas - this.colocadas());
		}
	}

	private static final class Datos {
		Map<UUID, Dueno> duenos = new TreeMap<>();
	}

	private static Datos datos = new Datos();
	private static Path archivo;
	private static boolean sinGuardar;
	/** De cada trozo de mundo protegido, su base. */
	private static final Long2ObjectOpenHashMap<Base> TROZOS = new Long2ObjectOpenHashMap<>();
	/** Lo que hay en cada sitio: una Base (su atril) o una Torreta. */
	private static final Map<BlockPos, Object> PIEZAS = new HashMap<>();
	private static final Map<UUID, Integer> ZONAS = new HashMap<>();

	private Bases() {
	}

	/** Solo para que quede registrado antes de abrir el mundo. */
	public static void registrar() {
		PiezaBase.registrar();
		ObjetoBase.registrar();
		Construido.registrar();
		Golems.registrar();
		Asedio.registrar();
	}

	// --- Guardado -----------------------------------------------------------------------------------------

	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve(CalvosCraft.ID).resolve("bases.json");
		datos = new Datos();
		ALA_VISTA.clear();
		Construido.olvidar();
		if (Files.exists(archivo)) {
			try (Reader r = Files.newBufferedReader(archivo)) {
				Datos leidos = GSON.fromJson(r, Datos.class);
				if (leidos != null) {
					datos = leidos;
				}
			} catch (IOException | RuntimeException e) {
				// Empezar de cero dejaría todas las bases sin proteger y se guardaría encima.
				throw new IllegalStateException("No se pueden leer las bases protegidas: " + archivo, e);
			}
		}
		apuntar();
	}

	private static void apuntar() {
		TROZOS.clear();
		PIEZAS.clear();
		datos.duenos.forEach((id, d) -> {
			for (Base b : d.bases) {
				b.dueno = id;
				b.zona = ZONAS.computeIfAbsent(id, k -> -2 - ZONAS.size());
				PIEZAS.put(b.sitio(), b);
				b.torretas.forEach(t -> PIEZAS.put(t.sitio(), t));
				for (int x = -LADO; x <= LADO; x++) {
					for (int z = -LADO; z <= LADO; z++) {
						TROZOS.put(ChunkPos.pack((b.x >> 4) + x, (b.z >> 4) + z), b);
					}
				}
			}
		});
	}

	public static void guardar() {
		if (archivo == null) {
			return;
		}
		Guardado.apuntar(archivo, () -> GSON.toJson(datos));
		sinGuardar = false;
	}

	private static void cambiado() {
		apuntar();
		guardar();
	}

	// --- De quién es cada sitio ---------------------------------------------------------------------------

	/** La base que protege ese sitio, o null. */
	static Base en(Level nivel, int x, int z) {
		return TROZOS.isEmpty() || nivel.isClientSide() || nivel.dimension() != Level.OVERWORLD ? null : TROZOS.get(ChunkPos.pack(x >> 4, z >> 4));
	}

	static Base en(Entity e) {
		return en(e.level(), e.getBlockX(), e.getBlockZ());
	}

	public static boolean hay(Level nivel, int x, int z) {
		return en(nivel, x, z) != null;
	}

	/** Como {@link Plano#zona}, y además un número propio, de -2 para abajo, en las bases de cada jugador. Lo que se mueve solo no pasa de una zona a otra. */
	public static int zona(Level nivel, int x, int z) {
		int zona = Plano.zona(x, z);
		if (zona != -1) {
			return zona;
		}
		Base b = en(nivel, x, z);
		return b == null ? -1 : b.zona;
	}

	/** Si hay una base en ese trozo de mundo o cerca: ahí no llega nadie por sorpresa. */
	static boolean cerca(ChunkPos c) {
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				if (TROZOS.containsKey(ChunkPos.pack(c.x() + x, c.z() + z))) {
					return true;
				}
			}
		}
		return false;
	}

	static boolean permite(Base b, UUID quien) {
		return b.dueno.equals(quien) || Parcelas.permite(b.dueno, quien);
	}

	static boolean permite(Base b, Player j) {
		return permite(b, j.getUUID());
	}

	/** Puede pasar por ella sin que le disparen, aunque no pueda construir: un amigo de visita, si no la está pirateando. */
	static boolean visita(Base b, ServerPlayer j) {
		return permite(b, j) || Amistades.son(b.dueno, j.getUUID()) && !Pirateo.probando(j);
	}

	/** El atril, la torreta o null si ahí no debe haber ninguna pieza. */
	static Object pieza(BlockPos p) {
		return PIEZAS.get(p);
	}

	static Iterable<Base> todas() {
		return () -> datos.duenos.values().stream().flatMap(d -> d.bases.stream()).iterator();
	}

	private static final Dueno VACIO = new Dueno();

	/** Solo para leer. */
	static Dueno de(UUID id) {
		return datos.duenos.getOrDefault(id, VACIO);
	}

	static boolean tiene(UUID id) {
		return de(id).atriles > 0;
	}

	private static Dueno cuenta(UUID id) {
		return datos.duenos.computeIfAbsent(id, k -> {
			Dueno d = new Dueno();
			d.visto = System.currentTimeMillis();
			return d;
		});
	}

	/** Al colocar un bloque fuera de la ciudad. */
	public static void puesto(ServerLevel nivel, BlockPos p, Player j) {
		if (!(j instanceof ServerPlayer) || nivel.dimension() != Level.OVERWORLD || Plano.enCiudad(p.getX(), p.getZ())) {
			return;
		}
		Construido.apuntar(nivel, p, j.getUUID());
		if (nivel.getBlockEntity(p) instanceof Container && comun(nivel, p)) {
			j.sendSystemMessage(Texto.aviso("&fEsta mazmorra es de acceso libre: los objetos que guardes aquí &cno están protegidos"));
		}
	}

	// --- Dónde se puede -----------------------------------------------------------------------------------

	static final String COMPROBANDO = "&fComprobando si el sitio está libre…";

	/** Lo que impide proteger ese sitio, o null. */
	static String pega(ServerPlayer j, BlockPos p) {
		if (j.level().dimension() != Level.OVERWORLD || Plano.enCiudad(p.getX(), p.getZ())) {
			return "&fSal de la ciudad con &e/salvaje &fy busca un sitio para tu base";
		}
		int faltan = Plano.MURALLA + LEJOS - Plano.radio(p.getX(), p.getZ());
		if (faltan > 0) {
			return "&fEstás cerca de la ciudad. Aléjate &e" + faltan + (faltan == 1 ? " bloque" : " bloques");
		}
		if (Combate.enCombate(j)) {
			return "&cEstás en combate: no puedes proteger un sitio";
		}
		int cx = p.getX() >> 4, cz = p.getZ() >> 4;
		for (Base b : todas()) {
			boolean suya = b.dueno.equals(j.getUUID());
			int lejos = Math.max(Math.abs((b.x >> 4) - cx), Math.abs((b.z >> 4) - cz));
			if (lejos < (permite(b, j) ? JUNTAS : AJENAS)) {
				return suya ? "&fEste lugar ya está protegido por otra de tus bases. Aléjate un poco más" : "&fHay otra base cerca. Busca un sitio más alejado";
			}
		}
		ServerLevel nivel = j.level();
		if (ALA_VISTA.size() > 512) {
			ALA_VISTA.clear();
		}
		if (PlanoMazmorras.torre(nivel, zona(nivel, cx, cz)) || ALA_VISTA.computeIfAbsent(ChunkPos.pack(cx, cz), k -> alaVista(nivel, cx, cz))) {
			return "&fAquí hay una construcción del mundo abierta a todos. Busca otro sitio";
		}
		for (int x = -LADO; x <= LADO; x++) {
			for (int z = -LADO; z <= LADO; z++) {
				if (Carga.protege(nivel, new BlockPos((cx + x) * 16 + 8, p.getY(), (cz + z) * 16 + 8))) {
					return "&fAquí ha aterrizado el globo de carga. Busca otro sitio";
				}
			}
		}
		Boolean deOtro = Construido.deOtro(nivel, j, cx, cz, LADO);
		return deOtro == null ? COMPROBANDO : deOtro ? "&fOtro jugador ha construido aquí. Busca otro sitio" : null;
	}

	/** Sitios en los que ya se ha mirado si hay una construcción del juego a la vista. */
	private static final Map<Long, Boolean> ALA_VISTA = new HashMap<>();

	private static boolean interesa(Level nivel, Structure e) {
		Identifier cual = nivel.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(e);
		return cual != null && SIN_INTERES.stream().noneMatch(s -> cual.getPath().startsWith(s));
	}

	/** Lo que protege una base con el atril en ese trozo del mundo. */
	private static BoundingBox zona(ServerLevel nivel, int cx, int cz) {
		return new BoundingBox((cx - LADO) * 16, nivel.getMinY(), (cz - LADO) * 16, (cx + LADO) * 16 + 15, nivel.getMaxY(), (cz + LADO) * 16 + 15);
	}

	/** Si en ese sitio asoma una construcción del juego. Las que quedan enterradas no impiden proteger lo de encima: siguen abiertas a todos (ver comun). */
	private static boolean alaVista(ServerLevel nivel, int cx, int cz) {
		BoundingBox zona = zona(nivel, cx, cz);
		for (int x = cx - LADO; x <= cx + LADO; x++) {
			for (int z = cz - LADO; z <= cz + LADO; z++) {
				for (StructureStart e : nivel.structureManager().startsForStructure(x, z, s -> interesa(nivel, s))) {
					for (StructurePiece trozo : e.getPieces()) {
						BoundingBox c = trozo.getBoundingBox();
						if (c.intersects(zona)) {
							int mx = Math.clamp((c.minX() + c.maxX()) / 2, zona.minX(), zona.maxX()), mz = Math.clamp((c.minZ() + c.maxZ()) / 2, zona.minZ(), zona.maxZ());
							if (c.maxY() > nivel.getHeight(Heightmap.Types.OCEAN_FLOOR, mx, mz) - ENTERRADA) {
								return true;
							}
						}
					}
				}
			}
		}
		return false;
	}

	/** Dentro de una mazmorra o de otra construcción enterrada bajo una base: es de todos. */
	static boolean comun(Level nivel, BlockPos p) {
		if (!(nivel instanceof ServerLevel s) || !hay(nivel, p.getX(), p.getZ()) || p.getY() > s.getHeight(Heightmap.Types.OCEAN_FLOOR, p.getX(), p.getZ()) - ENTERRADA) {
			return false;
		}
		if (en(nivel, p.getX(), p.getZ()).mazmorras && PlanoMazmorras.sala(s, p)) {
			return true;
		}
		return s.structureManager().startsForStructure(p.getX() >> 4, p.getZ() >> 4, e -> interesa(nivel, e)).stream().flatMap(e -> e.getPieces().stream()).anyMatch(t -> t.getBoundingBox().isInside(p));
	}

	/** Lo que impide colocar una torreta en ese sitio, o null. */
	static String pegaTorreta(ServerPlayer j, BlockPos p) {
		Base b = en(j.level(), p.getX(), p.getZ());
		if (b == null || !b.dueno.equals(j.getUUID())) {
			return "&fLas torretas se colocan dentro de tu base protegida";
		}
		if (b.torretas.size() >= TORRETAS) {
			return "&fEsta base ya tiene sus &e" + TORRETAS + " torretas";
		}
		return Combate.enCombate(j) ? "&cEstás en combate: no puedes colocar una torreta" : null;
	}

	/** El primer atril de cada jugador es gratis, una sola vez: los que ha tenido se siguen contando aunque los retire. */
	static int precio(UUID id, PiezaBase.Cual cual) {
		return cual == PiezaBase.Cual.TORRETA ? PRECIO_TORRETA : de(id).atriles == 0 ? 0 : PRECIO;
	}

	/** En la armería: la recibe en el inventario (ver ObjetoBase). @return lo que se le contesta */
	static String comprar(ServerPlayer j, PiezaBase.Cual cual, int visto) {
		UUID id = j.getUUID();
		boolean atril = cual == PiezaBase.Cual.ATRIL;
		Dueno d = de(id);
		if (atril ? d.atriles >= SITIOS : d.torretas >= SITIOS * TORRETAS) {
			return "Ya tienes el máximo de " + (atril ? "Centinelas." : "torretas.");
		}
		if (!atril && d.atriles == 0) {
			return "Antes pide tu Centinela gratis.";
		}
		if (!ObjetoBase.cabe(j, cual)) {
			return Compras.lleno(j);
		}
		int precio = precio(id, cual);
		if (precio > visto) {
			return "Ahora cuesta ¤" + precio + ".";
		}
		if (precio > Parcelas.cuenta(id).monedas) {
			return Compras.faltan(j, precio);
		}
		anotar(id, cual, precio);
		guardar();
		ObjetoBase.repasar(j);
		j.sendSystemMessage(Texto.aviso((atril ? "&aYa tienes tu Centinela en el inventario. " : "&aYa tienes tu torreta en el inventario. ") + "&fVe " + (atril ? "al sitio de tu base" : "a tu base protegida") + ", sosten" + cual.lo() + " en la mano y " + (Bedrock.es(j) ? "toca el suelo" : "haz clic derecho en el suelo") + " para colocar" + cual.lo()));
		if (atril) {
			j.sendSystemMessage(Texto.aviso("&fTu base dejará de estar protegida si pasas " + ABANDONO / (24 * 60 * 60 * 1000) + " días sin entrar."));
		}
		if (precio > 0) {
			return Compras.hecha(j, precio);
		}
		Compras.sonar(j, true);
		return "El primero es gratuito.";
	}

	/** Cobra una pieza y la suma a las suyas. */
	private static boolean anotar(UUID id, PiezaBase.Cual cual, int precio) {
		if (precio > 0 && !Parcelas.pagar(id, precio, "Bases protegidas")) {
			return false;
		}
		Dueno d = cuenta(id);
		if (cual == PiezaBase.Cual.ATRIL) {
			if (d.atriles == 0) {
				d.desde = System.currentTimeMillis();
			}
			d.atriles++;
		} else {
			d.torretas++;
		}
		return true;
	}

	/** Lo que falta para poder colocar otra, o null si ya la tiene. */
	static String noAlcanza(UUID id, PiezaBase.Cual cual) {
		Dueno d = de(id);
		boolean atril = cual == PiezaBase.Cual.ATRIL;
		if ((atril ? d.atrilesGuardados() : d.torretasGuardadas()) > 0) {
			return null;
		}
		if (atril && d.atriles >= SITIOS) {
			return "&fYa tienes &e" + SITIOS + " bases protegidas&f. Retira el Centinela de una para mover la protección";
		}
		if (!atril && d.torretas >= SITIOS * TORRETAS) {
			return "&fYa has colocado todas tus torretas. Mueve una desde &e/base";
		}
		return atril ? "&fNo te queda ningún Centinela sin colocar. Consigue uno en la Armería" : "&fNo te queda ninguna torreta sin colocar. Consigue una en la Armería";
	}

	// --- Cambios ------------------------------------------------------------------------------------------

	/** Apunta una de las que tiene sin colocar. @return si ha podido */
	static boolean colocar(ServerPlayer j, PiezaBase.Cual cual, BlockPos p, Direction mira) {
		UUID id = j.getUUID();
		boolean atril = cual == PiezaBase.Cual.ATRIL;
		if (noAlcanza(id, cual) != null || (atril ? pega(j, p) : pegaTorreta(j, p)) != null) {
			return false;
		}
		Dueno d = cuenta(id);
		if (atril) {
			Base b = new Base();
			b.x = p.getX();
			b.y = p.getY();
			b.z = p.getZ();
			b.mira = mira;
			b.mazmorras = true;
			d.bases.add(b);
		} else {
			Torreta t = new Torreta();
			t.x = p.getX();
			t.y = p.getY();
			t.z = p.getZ();
			t.mira = mira;
			en(j.level(), p.getX(), p.getZ()).torretas.add(t);
		}
		cambiado();
		ObjetoBase.repasar(j);
		if (atril) {
			Golems.adoptar(j.level(), en(j.level(), p.getX(), p.getZ()));
		}
		return true;
	}

	/** Si en ese sitio, o a su alrededor, hay una base en la que no puede entrar. */
	private static boolean ajena(Level nivel, BlockPos p, Player j) {
		for (int x = -PORTAL; x <= PORTAL; x += PORTAL) {
			for (int z = -PORTAL; z <= PORTAL; z += PORTAL) {
				Base b = en(nivel, p.getX() + x, p.getZ() + z);
				if (b != null && !permite(b, j)) {
					return true;
				}
			}
		}
		return false;
	}

	/** El sitio más cercano en el que ese jugador puede abrir un portal sin aparecer en la base de otro. */
	public static BlockPos fuera(Level nivel, BlockPos p, Player j) {
		if (!ajena(nivel, p, j)) {
			return p;
		}
		for (int lejos = 16; lejos <= 512; lejos += 16) {
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos otro = p.relative(d, lejos);
				if (!Plano.enCiudad(otro.getX(), otro.getZ()) && !ajena(nivel, otro, j)) {
					return otro;
				}
			}
		}
		return p;
	}

	public static boolean ajeno(Level nivel, BlockPos p, Player j) {
		Base b = en(nivel, p.getX(), p.getZ());
		return b != null && !permite(b, j);
	}

	/** La protección termina, y el atril y las torretas quedan guardados. */
	static void retirar(ServerLevel nivel, Base b) {
		de(b.dueno).bases.remove(b);
		cambiado();
		PiezaBase.borrar(nivel, b.sitio());
		b.torretas.forEach(t -> PiezaBase.borrar(nivel, t.sitio()));
		Torretas.olvidar(b);
	}

	static void retirar(ServerLevel nivel, Base b, Torreta t) {
		b.torretas.remove(t);
		cambiado();
		PiezaBase.borrar(nivel, t.sitio());
	}

	static void cambiarModo(Torreta t) {
		t.modo = Modo.values()[(t.modo.ordinal() + 1) % Modo.values().length];
		guardar();
	}

	static void sumarPirata(UUID id) {
		if (Parcelas.pagar(id, Pirateo.PRECIO, "Bases protegidas")) {
			cuenta(id).piratas++;
			guardar();
		}
	}

	static void gastarPirata(UUID id, Base contra) {
		long ahora = System.currentTimeMillis();
		cuenta(id).piratas--;
		contra.intentos.values().removeIf(t -> ahora - t > 7L * 24 * 60 * 60 * 1000);
		contra.intentos.put(id, ahora);
		guardar();
	}

	static void asaltada(Base b) {
		b.asaltada = System.currentTimeMillis();
		guardar();
	}

	/** @return cuántas han cabido */
	static int cargarFlechas(Base b, int cuantas) {
		Dueno d = de(b.dueno);
		int caben = Math.min(cuantas, CARCAJ - d.flechas);
		if (caben > 0) {
			d.flechas += caben;
			guardar();
		}
		return Math.max(0, caben);
	}

	/** Gasta una. @return si había */
	static boolean gastarFlecha(Base b) {
		Dueno d = de(b.dueno);
		if (d.flechas <= 0) {
			return false;
		}
		d.flechas--;
		sinGuardar = true;
		if (d.flechas == 0) {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(b.dueno);
			if (j != null) {
				j.sendSystemMessage(Texto.aviso("&cTus torretas se han quedado sin flechas. &fCárgalas con &e/base"));
			} else {
				Vinculos.sinFlechas(b.dueno);
			}
		}
		return true;
	}

	// --- Con el tiempo ------------------------------------------------------------------------------------

	/** Al entrar y al salir. */
	public static void visto(ServerPlayer j) {
		Dueno d = datos.duenos.get(j.getUUID());
		if (d != null) {
			d.visto = System.currentTimeMillis();
			guardar();
		}
	}

	public static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		if (sinGuardar && t % GUARDADO == 0) {
			guardar();
		}
		ObjetoBase.tick(s);
		PiezaBase.tick(s);
		Pirateo.tick(s);
		Torretas.tick(s.overworld());
		Asedio.tick(s);
		if (t % REPASO == 0) {
			abandonadas(s);
		}
	}

	private static void abandonadas(MinecraftServer s) {
		long ahora = System.currentTimeMillis();
		List<Base> libres = new ArrayList<>();
		datos.duenos.forEach((id, d) -> {
			if (s.getPlayerList().getPlayer(id) != null) {
				d.visto = ahora;
			} else if (ahora - d.visto > ABANDONO) {
				libres.addAll(d.bases);
				if (!d.bases.isEmpty()) {
					Vinculos.caducada(id, d.visto);
				}
			} else if (ahora - d.visto > ABANDONO - AVISO_ABANDONO && !d.bases.isEmpty()) {
				Vinculos.caducara(id, d.visto, d.visto + ABANDONO);
			}
		});
		for (Base b : libres) {
			CalvosCraft.LOG.info("La base de {} en {} deja de estar protegida: 30 días sin entrar", Parcelas.nombre(b.dueno), b.sitio().toShortString());
			String donde = b.x + ", " + b.z;
			retirar(s.overworld(), b);
			Parcelas.cambiar(b.dueno, c -> c.avisos.add("&fTu base de &e" + donde + " &fya no está protegida, porque has pasado 30 días sin entrar. El Centinela y las torretas han vuelto a tu inventario"));
		}
	}
}
