package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AvisoPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

/**
 * «Descubre el mundo»: las construcciones que hay fuera de la ciudad, las de Minecraft y las de los mods, agrupadas en clases.
 * La primera de cada clase paga más; las siguientes, si aún no se conocían, {@link #SITIO}. Para añadir una clase basta una línea en {@link #CLASES}.
 */
public final class Explora {
	static final String TITULO = "Descubre el mundo";
	/** Lo que paga cada construcción nueva de una clase que ya se conoce. */
	static final int SITIO = 25;
	/** Lo que se puede cobrar en un día por lo que se repite: construcciones, cabecillas y tesoros. La primera de cada clase va aparte. */
	private static final int TOPE = 300;
	/** Cada cuántos lugares nuevos se da una tirada gratis de la Calvomática. */
	private static final int ESCALON = 10;
	private static final int CADA = 20;
	/** A cuántos bloques de sus muros se da por visitada, y cuánto separa a dos que se cobran seguidas. */
	private static final int MARGEN = 2, SEPARADAS = 96;
	private static final long AUSENTE = 2 * 60 * 1000;
	private static final int A_LA_VISTA = 5 * 20;

	/**
	 * @param clave con la que se guarda: no debe cambiar; @param nombre con su artículo, «una aldea»; @param rotulo como título, de 13 letras como mucho
	 * @param donde en qué parte del mundo; @param dice qué hay allí, en una frase; @param paga la primera vez; @param cuales las que son de esta clase
	 */
	private record Clase(String clave, String nombre, String rotulo, String donde, String dice, String icono, int paga, Pattern cuales) {
		Clase(String clave, String nombre, String rotulo, String donde, String dice, String icono, int paga, String cuales) {
			this(clave, nombre, rotulo, donde, dice, icono, paga, Pattern.compile(cuales));
		}
	}

	/** La clase de las de Roguelike Dungeons: el mod no las genera como las demás construcciones, así que las reconoce {@link PlanoMazmorras}. */
	static final String MAZMORRA = "mazmorra";
	/** Se quedan fuera las que no se distinguen del paisaje: pozos, postes, escombros, fósiles y cámaras naturales. */
	private static final Pattern FUERA = Pattern.compile("buried_treasure|nether_fossil|guide_post|supply_cache|:well_|rubble|cave_chamber|bee_hive|very_small|:rift|lava_pool|warped_pool|soul_fire|mns:sword");
	/** En este orden: cada construcción es de la primera clase que la admite. */
	private static final List<Clase> CLASES = List.of(
		new Clase("ciudad_end", "una ciudad del End", "Ciudad del End", "En las islas del End", "En sus torres puede haber élitros y armaduras de diamante.", "purpur_block", 200, "end_city|end_castle"),
		new Clase("ruina_end", "una ruina del End", "Ruina del End", "En las islas del End", "Naves, faros y esqueletos en mitad del vacío.", "end_stone_bricks", 120, "end_ship|end_lighthouse|nullscape:"),
		new Clase("fortaleza_nether", "una fortaleza del Nether", "Fortaleza", "En el Nether", "En las fortalezas del Nether hay blazes y verrugas.", "nether_bricks", 120, "minecraft:fortress|mega_fortress|nether_keep|lone_citadel|warped_citadel"),
		new Clase("bastion", "un bastión", "Bastión", "En el Nether", "Los piglins guardan aquí su oro. Lleva puesta una pieza de oro.", "gilded_blackstone", 150, "bastion_remnant|piglin_donjon"),
		new Clase("portal", "un portal en ruinas", "Portal", "También en el Nether", "Repáralo con obsidiana y podrás usarlo.", "crying_obsidian", 40, "ruined_portal"),
		new Clase("ruina_nether", "una ruina del Nether", "Ruina Nether", "En el Nether", "Puentes, torres y casas entre la lava.", "blackstone", 50, "mns:|nova_structures:nether_|piglin|lava_chicken"),
		new Clase("aldea", "una aldea", "Aldea", "En llanuras y desiertos", "Los aldeanos comercian con esmeraldas.", "bell", 40, "[:/]village_|fortified_|hamlet|outcast_villager|farmstead|forest_settlement"),
		new Clase("campamento", "un campamento", "Campamento", "En bosques y praderas", "Alguien durmió aquí. Mira en sus barriles.", "campfire", 40, "abandoned_camp|campsite|deepslate_camp"),
		new Clase("esqueletos", "un fuerte de esqueletos", "Esqueletos", "En nieve y desiertos", "Lo defienden arqueros. Lleva escudo.", "bow", 60, "(stray|bogged|parched)_"),
		new Clase("taberna", "una taberna", "Taberna", "En los bosques", "Un buen sitio para descansar del camino.", "barrel", 50, "tavern|ominous_shop"),
		new Clase("bruja", "una casa de bruja", "Casa de bruja", "En pantanos y bosques", "Lleva leche: cura los efectos de sus pociones.", "cauldron", 60, "swamp_hut|witch|mangrove_hut"),
		new Clase("mago", "una torre de mago", "Torre de mago", "En montañas y prados", "Tiene libros y cofres en varias plantas.", "amethyst_shard", 80, "mage_"),
		new Clase("mansion", "una mansión del bosque", "Mansión", "En bosques oscuros", "Los evocadores que la habitan llevan tótems.", "totem_of_undying", 200, "minecraft:mansion"),
		new Clase("casona", "una casona", "Casona", "En bosques y praderas", "Una casa grande con muchas habitaciones por registrar.", "dark_oak_door", 80, "manor|villa$|pale_residence|townhall|taiga_castle"),
		new Clase("saqueadores", "un puesto de saqueadores", "Saqueadores", "En llanuras y montañas", "Si hay jaulas, abre la puerta: puede haber un allay.", "crossbow", 80, "pillager_outpost|illager_|miner_outpost"),
		new Clase("torre", "una torre", "Torre", "En casi todas partes", "Sube a lo alto para ver los alrededores.", "ladder", 50, "firewatch|firetower|watchtower|terralith:spire|desert_outpost"),
		new Clase("iglu", "un iglú", "Iglú", "En la nieve", "Algunos esconden un sótano bajo la alfombra.", "snow_block", 60, "igloo|glacial_hut"),
		new Clase("templo", "un templo", "Templo", "En desiertos y junglas", "Cuidado con las trampas que protegen sus cofres.", "chiseled_sandstone", 60, "_pyramid|mimic_desert|desert_shrine"),
		new Clase("naufragio", "un naufragio", "Naufragio", "En el mar y en la costa", "Su cofre puede guardar un mapa enterrado.", "oak_boat", 50, "shipwreck|wreckage|structory:boat"),
		new Clase("monumento", "un monumento oceánico", "Monumento", "En el océano profundo", "Los guardianes atacan desde lejos. Lleva pociones para respirar.", "sea_lantern", 150, "monument"),
		new Clase("ruina_marina", "unas ruinas marinas", "Ruina marina", "Bajo el mar", "Hay ahogados cerca, y algunos llevan tridente.", "prismarine_bricks", 60, "ocean_ruin|conduit_ruin"),
		new Clase("ancestral", "una ciudad ancestral", "Ancestral", "En lo más hondo", "Camina agachado: el ruido despierta al warden.", "sculk", 200, "ancient_city"),
		new Clase("portal_end", "una fortaleza subterránea", "Fortaleza", "Bajo tierra", "Dentro está el portal del End. Usa ojos de ender para dar con ella.", "ender_eye", 150, "stronghold"),
		new Clase("desafios", "una cámara de los desafíos", "Desafíos", "Bajo tierra", "Vence a sus criaturas y conseguirás llaves.", "trial_key", 120, "trial"),
		new Clase("santuario", "un santuario", "Santuario", "En lugares apartados", "Un lugar antiguo con pruebas para los que lo visitan.", "lodestone", 100, "shrine|sealing_halls|black_spiral"),
		new Clase("cementerio", "un cementerio", "Cementerio", "En bosques y praderas", "De noche conviene no entrar sin antorchas.", "soul_lantern", 50, "graveyard|mausoleum|chapel"),
		new Clase("cripta", "una cripta", "Cripta", "Bajo tierra", "Varias salas con criaturas y cofres al final.", "skeleton_skull", 100, "crypt|catacomb|dungeon|sunken_tower|toxic_lair|bunker"),
		new Clase("mina", "una mina abandonada", "Mina", "Bajo tierra", "Las telarañas anuncian arañas venenosas.", "iron_pickaxe", 50, "mineshaft|mining_outpost|refinery|miner_hut"),
		new Clase("ruinas", "unas ruinas", "Ruinas", "En casi todas partes", "Lleva un pincel: puede haber restos en la grava.", "mossy_stone_bricks", 40, "ruin|remnant_"),
		new Clase("casa", "una casa aislada", "Casa aislada", "En montañas y cuevas", "Alguien prefirió vivir lejos de todos.", "oak_door", 40, "cabin|lodge|_hut|underground_house"),
		new Clase(MAZMORRA, "una mazmorra", "Mazmorra", "Bajo una torre de piedra", "La última planta, que es la que cuenta, la guarda un jefe.", "spawner", 200, "(?!)")
	);

	private static final Map<Structure, Optional<Clase>> CUAL = new IdentityHashMap<>();
	/** En qué construcción estaba cada uno la última vez que se miró: solo cuenta quien se queda, no quien pasa. */
	private static final Map<UUID, String> DENTRO = new HashMap<>();
	private static final Map<UUID, Vec3> ULTIMA = new HashMap<>();

	private Explora() {
	}

	static void olvidar(UUID id) {
		DENTRO.remove(id);
		ULTIMA.remove(id);
	}

	/** Si está en el mundo libre y jugando de verdad. */
	static boolean fuera(ServerPlayer j) {
		return Sesion.iniciada(j) && j.isAlive() && !j.isSpectator() && !j.isCreative() && !Juegos.juega(j) && !Bienvenida.ocupada(j)
			&& j.level().dimension() != Juegos.MUNDO && j.level().dimension() != CalvosCraft.LIMBO && !Proteccion.ciudad(j)
			&& Util.getMillis() - j.getLastActionTime() < AUSENTE;
	}

	// --- Lo que se cobra --------------------------------------------------------------------------------------

	/** Lo que aún puede cobrar hoy por lo que se repite, con lo del tesoro. */
	static int queda(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.diaLibre == Economia.hoy() ? Math.max(0, TOPE - c.libre) : TOPE;
	}

	/** Lo que aún puede cobrar hoy por construcciones y cabecillas. Lo del tesoro se le guarda hasta que lo abre o se le pasa: si no, explorar mucho dejaría sin mapa. */
	static int resta(UUID id) {
		int queda = queda(id);
		return Tesoros.pendiente(id) && queda >= Tesoros.PAGA ? queda - Tesoros.PAGA : queda;
	}

	/** Paga lo que se repite. @return lo que cobra */
	static int cobrar(UUID id, int cuanto, String motivo) {
		return pagar(id, Math.min(cuanto, resta(id)), motivo);
	}

	static int cobrarTesoro(UUID id) {
		return pagar(id, Math.min(Tesoros.PAGA, queda(id)), "Tesoros");
	}

	private static int pagar(UUID id, int n, String motivo) {
		if (n > 0) {
			Parcelas.cambiar(id, c -> {
				c.libre = (c.diaLibre == Economia.hoy() ? c.libre : 0) + n;
				c.diaLibre = Economia.hoy();
				c.monedas += n;
				Parcelas.anotar(motivo, n);
			});
		}
		return n;
	}

	// --- Encontrarlas -----------------------------------------------------------------------------------------

	private static Clase clase(ServerLevel nivel, Structure e) {
		return CUAL.computeIfAbsent(e, k -> {
			Identifier id = nivel.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(k);
			return id == null || FUERA.matcher(id.toString()).find() ? Optional.empty() : CLASES.stream().filter(c -> c.cuales.matcher(id.toString()).find()).findFirst();
		}).orElse(null);
	}

	/** De cada construcción que puede salir en ese mundo, su clase. */
	static Map<Structure, String> clases(ServerLevel nivel, ChunkGeneratorStructureState estado) {
		Map<Structure, String> m = new IdentityHashMap<>();
		estado.possibleStructureSets().forEach(s -> s.value().structures().forEach(e -> {
			Clase c = clase(nivel, e.structure().value());
			if (c != null) {
				m.put(e.structure().value(), c.clave);
			}
		}));
		return m;
	}

	/** Cómo se guarda la que se ha visitado. */
	static String sitio(ServerLevel nivel, String clave, ChunkPos trozo) {
		return nivel.dimension().identifier().getPath() + ":" + clave + ":" + trozo.x() + ":" + trozo.z();
	}

	/** Las de ese trozo que son de esa clase, si las hay. */
	static List<StructureStart> en(ServerLevel nivel, ChunkAccess trozo, String clave) {
		return trozo.getAllStarts().values().stream().filter(e -> e.isValid() && clase(nivel, e.getStructure()) instanceof Clase c && c.clave.equals(clave)).toList();
	}

	static boolean dentro(StructureStart e, BlockPos p) {
		return e.getPieces().stream().anyMatch(x -> x.getBoundingBox().inflatedBy(MARGEN).isInside(p));
	}

	/** «una aldea». */
	static String nombre(String clave) {
		return CLASES.stream().filter(c -> c.clave.equals(clave)).map(Clase::nombre).findFirst().orElse("un lugar");
	}

	/** «Aldea». */
	static String rotulo(String clave) {
		return CLASES.stream().filter(c -> c.clave.equals(clave)).map(Clase::rotulo).findFirst().orElse("Lugar");
	}

	public static void tick(MinecraftServer servidor) {
		int t = servidor.getTickCount();
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if ((t + j.getId()) % CADA == 0) {
				if (fuera(j) && !j.isFallFlying()) {
					mirar(j);
				} else {
					DENTRO.remove(j.getUUID());
				}
			}
		}
	}

	private static void mirar(ServerPlayer j) {
		ServerLevel nivel = j.level();
		BlockPos p = j.blockPosition();
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		Clase cual = null;
		String sitio = null;
		for (StructureStart e : nivel.structureManager().startsForStructure(p.getX() >> 4, p.getZ() >> 4, x -> clase(nivel, x) != null)) {
			Clase suya = clase(nivel, e.getStructure());
			String este = sitio(nivel, suya.clave, e.getChunkPos());
			// Si hay una dentro de otra, primero la que no conoce.
			if ((cual == null || c.mundo.contains(cual.clave)) && !c.sitios.contains(este) && dentro(e, p)) {
				cual = suya;
				sitio = este;
			}
		}
		PlanoMazmorras.Mazmorra m = PlanoMazmorras.aqui(nivel, p);
		if (m != null && (cual == null || c.mundo.contains(cual.clave)) && !c.sitios.contains(sitio(nivel, MAZMORRA, m.trozo()))) {
			cual = CLASES.getLast();
			sitio = sitio(nivel, MAZMORRA, m.trozo());
		}
		if (cual == null) {
			DENTRO.remove(j.getUUID());
		} else if (sitio.equals(DENTRO.put(j.getUUID(), sitio))) {
			if (!c.mundo.contains(cual.clave)) {
				descubrir(j, cual, sitio);
			} else if (resta(j.getUUID()) >= SITIO && (!ULTIMA.containsKey(j.getUUID()) || !ULTIMA.get(j.getUUID()).closerThan(j.position(), SEPARADAS))) {
				otra(j, cual, sitio);
			}
		}
	}

	/** La primera de su clase. */
	private static void descubrir(ServerPlayer j, Clase x, String sitio) {
		Parcelas.cambiar(j.getUUID(), c -> {
			c.mundo.add(x.clave);
			c.sitios.add(sitio);
			c.monedas += x.paga;
			Parcelas.anotar("Lugares del mundo", x.paga);
		});
		ULTIMA.put(j.getUUID(), j.position());
		int tiradas = premiar(j);
		if (!Notificaciones.quiere(j, Notificaciones.Tipo.LUGARES)) {
			return;
		}
		Misiones.sonar(j, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.35F, 1.35F);
		int van = van(j);
		if (!Peticiones.avisar(j, new AvisoPayload("mundo:" + x.clave, "salvaje", "Lugar del mundo · " + van + " de " + CLASES.size(), x.rotulo, "+¤" + x.paga, x.dice, A_LA_VISTA))) {
			LogroDeSerie.mostrar(j, new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(x.icono))), "Lugar: " + x.rotulo);
			j.sendSystemMessage(Texto.aviso("&aHas descubierto " + x.nombre + ": &e+¤" + x.paga + "&f. " + x.dice + " " + (tiradas > 0 ? premio(van, tiradas) + " " : "")).append(Texto.boton("&a[Ver más lugares]", "/descubrir mundo", "&7Conoces " + van + " de " + CLASES.size())));
		} else if (tiradas > 0) {
			Peticiones.avisar(j, new AvisoPayload("mundo:premio", "calvomatica", TITULO, van + " lugares", tiradas == 1 ? "Tirada gratis" : tiradas + " tiradas gratis", "Úsala en la Calvomática.", A_LA_VISTA));
		}
	}

	/** Las tiradas gratis de los escalones que ha alcanzado y no ha recibido, también los de antes de que existieran. @return cuántas */
	private static int premiar(ServerPlayer j) {
		int toca = van(j) / ESCALON, tiradas = toca - Parcelas.cuenta(j.getUUID()).mundoPremios;
		if (tiradas <= 0) {
			return 0;
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			c.fichas += tiradas;
			c.mundoPremios = toca;
		});
		return tiradas;
	}

	private static String premio(int van, int tiradas) {
		return "&a&lYa conoces " + van + " lugares. &fTienes &d" + (tiradas == 1 ? "una tirada gratis" : tiradas + " tiradas gratis") + " &fen la Calvomática.";
	}

	private static void otra(ServerPlayer j, Clase x, String sitio) {
		Parcelas.cambiar(j.getUUID(), c -> c.sitios.add(sitio));
		ULTIMA.put(j.getUUID(), j.position());
		int cobra = cobrar(j.getUUID(), SITIO, "Lugares del mundo");
		Misiones.sonar(j, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.2F);
		j.sendSystemMessage(Texto.de("&aHas encontrado " + x.nombre + ": &e+¤" + cobra), true);
	}

	// --- La ventana -------------------------------------------------------------------------------------------

	private static int van(ServerPlayer j) {
		return (int) CLASES.stream().filter(x -> Parcelas.cuenta(j.getUUID()).mundo.contains(x.clave)).count();
	}

	/** Los que conoce y los que hay. */
	static int[] cuantos(ServerPlayer j) {
		return new int[] {van(j), CLASES.size()};
	}

	static void abrir(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		int van = van(j), tiradas = premiar(j), escalon = (van / ESCALON + 1) * ESCALON;
		String premio = tiradas > 0 ? "\n" + premio(van, tiradas) : escalon <= CLASES.size() ? " Con " + escalon + " lugares, &duna tirada gratis&f." : "";
		List<ActionButton> botones = new ArrayList<>();
		botones.add(Proteccion.ciudad(j)
			? boton("spyglass", "&a&lExplorar", "&7Viaja a un lugar al azar", 150, orden("/salvaje"))
			: boton("bell", "&a&lVolver a la ciudad", "&7Viaja a la plaza", 150, orden("/ciudad")));
		botones.add(Tesoros.tiene(j)
			? boton("filled_map", "&e&lMapa del tesoro", "&7Una flecha te guía hasta el cofre", 150, orden("/tesoro"))
			: boton("compass", "&eLugares de la ciudad", "&7Los que hay dentro de la muralla", 150, orden("/descubrir ciudad")));
		botones.add(Rumores.boton(j));
		// Primero los que faltan y, de cada grupo, los que se encuentran antes: los que menos pagan.
		CLASES.stream().sorted(Comparator.comparing((Clase x) -> c.mundo.contains(x.clave)).thenComparingInt(x -> x.paga)).forEach(x -> {
			boolean ya = c.mundo.contains(x.clave);
			String nombre = x.nombre.substring(x.nombre.indexOf(' ') + 1);
			botones.add(boton(x.icono, (ya ? "&a✔ " : "&f") + Character.toUpperCase(nombre.charAt(0)) + nombre.substring(1), (ya ? "&7" : "&e¤" + x.paga + " &7· ") + x.donde, 150, orden("/descubrir " + x.clave)));
		});
		Ventanas.abrir(
			j, "&l" + TITULO, true, DialogAction.CLOSE,
			List.of(
				Ventanas.texto("&fVisita construcciones fuera de la ciudad. La primera de cada tipo da un premio mayor, y las siguientes, &e¤" + SITIO + "&f." + premio),
				Ventanas.barra(van, CLASES.size(), "&e" + van + " de " + CLASES.size() + " &flugares descubiertos")
			),
			List.of(), botones, boton("Cerrar", null, 100, null), 2
		);
	}

	/** Al hacer clic en uno: dónde se encuentra. @return si es una de estas clases */
	static boolean explicar(ServerPlayer j, String clave) {
		Clase x = CLASES.stream().filter(e -> e.clave.equals(clave)).findFirst().orElse(null);
		if (x != null) {
			String nombre = Character.toUpperCase(x.nombre.charAt(0)) + x.nombre.substring(1);
			j.sendSystemMessage(Texto.aviso("&e" + nombre + "&f: " + Character.toLowerCase(x.donde.charAt(0)) + x.donde.substring(1) + ". " + x.dice));
		}
		return x != null;
	}
}
