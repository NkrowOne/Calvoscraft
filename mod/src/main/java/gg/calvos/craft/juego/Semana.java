package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.ciudad.Noria;
import gg.calvos.craft.juego.Encargos.Encargo;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** El encargo de la semana: tres tareas que propone un vecino y cambian cada lunes. Cada una se cobra en cuanto se termina, esté donde esté el jugador. */
public final class Semana {
	static final int TAREAS = 3;
	/** Lo que paga cada tarea, y lo que se añade al terminar las tres. */
	static final int PAGA = 100, EXTRA = 100;
	/** Las semanas completas que dan el título; no hace falta que sean seguidas. */
	static final int PARA_TITULO = 4;
	static final Caprichos.Capricho CURRANTE = new Caprichos.Capricho("currante", "Currante", 0, 0x9BE36B);
	private static final int CADA = 40;

	/** @param pista dónde o cómo se hace, en pocas palabras; @param ir lo que lleva hasta allí, o null */
	record Tarea(Encargo cual, String pista, Item icono, Consumer<ServerPlayer> ir) {
		Tarea(Encargo cual, String pista, Item icono) {
			this(cual, pista, icono, null);
		}
	}

	/** @param vecino quien lo propone; @param frase lo que dice en su menú: dos líneas como mucho */
	record Plan(String vecino, String frase, List<Tarea> tareas) {
	}

	private static Tarea tarea(String que, int cuanto, String unidad, String pista, Item icono, ToIntFunction<ServerPlayer> cuenta) {
		return new Tarea(new Encargo(que, cuanto, unidad, cuenta), pista, icono);
	}

	private static Tarea aqui(String que, int cuanto, String unidad, String pista, Item icono, String hecho, Consumer<ServerPlayer> ir) {
		return new Tarea(new Encargo(que, cuanto, unidad, hecho(hecho)), pista, icono, ir);
	}

	private static void aCandela(ServerPlayer j) {
		if (Viajes.enCasa(j)) {
			Seguimiento.buscar(j, "candela");
		}
	}

	private static void aLaNoria(ServerPlayer j) {
		if (Viajes.enCasa(j)) {
			Noria.ir(j);
		}
	}

	/** Lo que no cuenta Minecraft y apunta {@link #sumar}. */
	private static ToIntFunction<ServerPlayer> hecho(String que) {
		return j -> Parcelas.cuenta(j.getUUID()).hechos.getOrDefault(que, 0);
	}

	private static ToIntFunction<ServerPlayer> fabricado(Item... cuales) {
		return j -> {
			int n = 0;
			for (Item i : cuales) {
				n += j.getStats().getValue(Stats.ITEM_CRAFTED, i);
			}
			return n;
		};
	}

	private static int camas(ServerPlayer j) {
		return Stream.of(DyeColor.values()).mapToInt(c -> j.getStats().getValue(Stats.ITEM_CRAFTED, Items.BED.pick(c))).sum();
	}

	/** Uno cada semana, en este orden. */
	private static final List<Plan> PLANES = List.of(
		new Plan("tono", "Nuria ya saluda a los topos, joder. Tú pisa la calle.", List.of(
			aqui("Juega 5 partidas", 5, "", "En /juegos, a solas o en grupo", Items.SLIME_BALL, "juegos", MenuJuegos::abrir),
			aqui("Sube a la noria", 180, " s", "Tres minutos en total", Items.LANTERN, "noria", Semana::aLaNoria),
			aqui("Vende a Candela", 300, "", "Por valor de 300 monedas", Items.EMERALD, "ventas", Semana::aCandela)
		)),
		new Plan("fermin", "En alta mar no hay suegras. Coge los remos, hostia.", List.of(
			tarea("Pesca 20 peces", 20, "", "En cualquier río, lago o mar", Items.FISHING_ROD, Encargos.propia(Stats.FISH_CAUGHT)),
			tarea("Navega 4 km en barca", 4000, " m", "Vale cualquier barca", Items.OAK_BOAT, j -> Encargos.metros(j, Stats.BOAT_ONE_CM)),
			tarea("Derrota a 10 ahogados", 10, "", "Salen de noche en ríos y mares", Items.TRIDENT, Encargos.matados(EntityTypes.DROWNED))
		)),
		new Plan("nuria", "Casco, pico y para abajo. Y si oyes sisear algo, corre, hostia.", List.of(
			new Tarea(Encargo.picar("Extrae 96 de carbón", 96, b -> b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE), "En cuevas y montañas", Items.COAL),
			new Tarea(Encargo.picar("Extrae 64 de hierro", 64, Encargos.de(BlockTags.IRON_ORES)), "Con pico de piedra o mejor", Items.RAW_IRON),
			new Tarea(Encargo.picar("Extrae 8 de diamante", 8, b -> b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE), "En lo más hondo del mundo", Items.DIAMOND)
		)),
		new Plan("candela", "La masa pide manos calientes y ninguna prisa. Como yo.", List.of(
			new Tarea(Encargo.cosechar("Cosecha trigo", 160, Blocks.WHEAT), "160 plantas ya crecidas", Items.WHEAT),
			tarea("Hornea 48 panes", 48, "", "Tres de trigo por cada pan", Items.BREAD, fabricado(Items.BREAD)),
			tarea("Prepara 3 tartas", 3, "", "Leche, azúcar, huevo y trigo", Items.CAKE, fabricado(Items.CAKE))
		)),
		new Plan("chema", "Un cartero no corre: llega tarde con dignidad. Tú, mejor a caballo.", List.of(
			tarea("Comercia 15 veces", 15, "", "Con los aldeanos", Items.VILLAGER_SPAWN_EGG, Encargos.propia(Stats.TRADED_WITH_VILLAGER)),
			tarea("Cabalga 4 km", 4000, " m", "En caballo, burro o camello", Items.SADDLE, j -> Encargos.metros(j, Stats.HORSE_ONE_CM)),
			aqui("Completa 2 misiones", 2, "", "De los vecinos, en /misiones", Items.WRITABLE_BOOK, "misiones", MenuMisiones::libreta)
		)),
		new Plan("iker", "Mañana te dolerá hasta el DNI. Eso es entrenar, hostias.", List.of(
			tarea("Recorre 12 km a pie", 12000, " m", "Andando o corriendo", Items.LEATHER_BOOTS, j -> Encargos.metros(j, Stats.WALK_ONE_CM) + Encargos.metros(j, Stats.SPRINT_ONE_CM)),
			tarea("Da 600 saltos", 600, "", "En cualquier lugar", Items.RABBIT_FOOT, Encargos.propia(Stats.JUMP)),
			tarea("Nada 500 metros", 500, " m", "En la superficie o buceando", Items.HEART_OF_THE_SEA, j -> Encargos.metros(j, Stats.SWIM_ONE_CM) + Encargos.metros(j, Stats.WALK_ON_WATER_ONE_CM) + Encargos.metros(j, Stats.WALK_UNDER_WATER_ONE_CM))
		)),
		new Plan("lucia", "De noche salen las estrellas y los muertos. Las estrellas son mías.", List.of(
			tarea("Derrota a 25 zombis", 25, "", "Salen de noche y en las cuevas", Items.ROTTEN_FLESH, Encargos.matados(EntityTypes.ZOMBIE)),
			tarea("Derrota a 25 esqueletos", 25, "", "Cúbrete: disparan de lejos", Items.BONE, Encargos.matados(EntityTypes.SKELETON)),
			tarea("Derrota a 5 enderman", 5, "", "Se enfadan si los miras", Items.ENDER_PEARL, Encargos.matados(EntityTypes.ENDERMAN))
		)),
		new Plan("anselmo", "Tú tala y planta, cojones. Yo hago lo difícil, que es mirar.", List.of(
			new Tarea(Encargo.picar("Tala 160 troncos", 160, Encargos.de(BlockTags.LOGS)), "En cualquier bosque", Items.IRON_AXE),
			new Tarea(Encargo.plantar("Planta 40 árboles", 40), "De cualquier tipo", Items.OAK_SAPLING),
			tarea("Fabrica 8 cofres", 8, "", "Ocho tablas por cofre", Items.CHEST, fabricado(Items.CHEST))
		)),
		new Plan("remedios", "En mi huerto todo crece con calma. Con prisas, ni el pepino.", List.of(
			tarea("Cría 24 animales", 24, "", "Dales su comida por parejas", Items.EGG, Encargos.propia(Stats.ANIMALS_BRED)),
			new Tarea(Encargo.cosechar("Cosecha 120 hortalizas", 120, Blocks.CARROTS, Blocks.POTATOES), "Zanahorias o patatas", Items.CARROT),
			new Tarea(Encargo.picar("Recoge 24 calabazas", 24, b -> b == Blocks.PUMPKIN || b == Blocks.MELON), "También valen las sandías", Items.PUMPKIN)
		)),
		new Plan("berto", "Los creepers no hablan. Alguien les paga, y vamos a saber quién.", List.of(
			tarea("Derrota a 15 creepers", 15, "", "Antes de que exploten", Items.GUNPOWDER, Encargos.matados(EntityTypes.CREEPER)),
			tarea("Derrota a 3 brujas", 3, "", "Salen de noche y en pantanos", Items.POTION, Encargos.matados(EntityTypes.WITCH)),
			new Tarea(Encargo.picar("Extrae 48 de redstone", 48, b -> b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE), "Con pico de hierro, muy abajo", Items.REDSTONE)
		)),
		new Plan("pura", "Necesito hilo, corazón. Las arañas lo sueltan a hostias.", List.of(
			tarea("Derrota a 25 arañas", 25, "", "También las de las minas", Items.SPIDER_EYE, j -> Encargos.matados(EntityTypes.SPIDER).applyAsInt(j) + Encargos.matados(EntityTypes.CAVE_SPIDER).applyAsInt(j)),
			tarea("Fabrica 6 cuadros", 6, "", "Con lana y ocho palos", Items.PAINTING, fabricado(Items.PAINTING)),
			tarea("Fabrica 3 camas", 3, "", "Con lana y tablas", Items.BED.pick(DyeColor.WHITE), Semana::camas)
		))
	);
	/** El lunes en que empezó el primero de la lista. */
	private static final long PRIMERA = java.time.LocalDate.of(2026, 12, 28).toEpochDay();
	/** Para probar los demás sin esperar: -Dcalvoscraft.semana=3 adelanta tres semanas. */
	private static final int ADELANTO = Integer.getInteger("calvoscraft.semana", 0);
	/** Lo último que se le ha enseñado a cada uno de cada tarea: nada, empezada, un cuarto, la mitad o tres cuartos. */
	private static final Map<UUID, int[]> VISTO = new HashMap<>();

	private Semana() {
	}

	static Plan plan() {
		return PLANES.get((int) Math.floorMod((Economia.semana() - PRIMERA) / 7 + ADELANTO, PLANES.size()));
	}

	static Tarea tarea(int i) {
		return plan().tareas.get(i);
	}

	/** Si alguna consiste en picarlo, sea de la semana que sea: lo que se pone hoy se puede romper en la de su encargo. */
	static boolean pica(Block b) {
		return PLANES.stream().anyMatch(p -> p.tareas.stream().anyMatch(t -> t.cual.pica().test(b)));
	}

	/** Apunta algo que Minecraft no cuenta. @param que «juegos», «noria», «ventas» o «misiones» */
	static void sumar(ServerPlayer j, String que, int cuanto) {
		empezar(j);
		Parcelas.cambiar(j.getUUID(), c -> c.hechos.merge(que, cuanto, Integer::sum));
	}

	/** Ha picado un bloque que había puesto un jugador: la estadística sube, pero la tarea no. */
	static void rehecho(ServerPlayer j, Block b) {
		for (int i = 0; i < TAREAS; i++) {
			if (tarea(i).cual.pica().test(b)) {
				empezar(j);
				int cual = i;
				Parcelas.cambiar(j.getUUID(), c -> c.semanaBase[cual]++);
			}
		}
	}

	/** Arranca un brote plantado por un jugador: deja de contar, si es que había contado. */
	static void arrancado(ServerPlayer j, Block b) {
		for (int i = 0; i < TAREAS; i++) {
			if (tarea(i).cual.pica().test(b) && !hecha(j.getUUID(), i) && llevo(j, i) > 0) {
				int cual = i;
				Parcelas.cambiar(j.getUUID(), c -> c.semanaBase[cual]++);
			}
		}
	}

	private static void empezar(ServerPlayer j) {
		if (Parcelas.cuenta(j.getUUID()).semana == Economia.semana()) {
			return;
		}
		int[] base = new int[TAREAS];
		for (int i = 0; i < TAREAS; i++) {
			base[i] = tarea(i).cual.cuenta().applyAsInt(j);
		}
		VISTO.remove(j.getUUID());
		Parcelas.cambiar(j.getUUID(), c -> {
			c.semana = Economia.semana();
			c.semanaBase = base;
			c.semanaHechas = 0;
		});
	}

	static boolean hecha(UUID id, int i) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.semana == Economia.semana() && (c.semanaHechas >> i & 1) == 1;
	}

	static int hechas(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.semana == Economia.semana() ? Integer.bitCount(c.semanaHechas) : 0;
	}

	/** Lo que lleva de esa tarea, sin pasar del total. */
	static int llevo(ServerPlayer j, int i) {
		empezar(j);
		Encargo e = tarea(i).cual;
		return hecha(j.getUUID(), i) ? e.cuanto() : Math.clamp(e.cuenta().applyAsInt(j) - Parcelas.cuenta(j.getUUID()).semanaBase[i], 0, e.cuanto());
	}

	public static void salir(UUID id) {
		VISTO.remove(id);
	}

	static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			// En los juegos no se interrumpe: se cobra al salir.
			if (!Sesion.iniciada(j) || Juegos.juega(j)) {
				continue;
			}
			if (Lugares.enNoria(j) && plan().vecino.equals("tono") && !hecha(j.getUUID(), 1)) {
				sumar(j, "noria", CADA / 20);
			}
			mirar(j);
		}
	}

	private static void mirar(ServerPlayer j) {
		int[] visto = VISTO.get(j.getUUID()), ahora = new int[TAREAS];
		for (int i = 0; i < TAREAS; i++) {
			Encargo e = tarea(i).cual;
			int van = llevo(j, i);
			ahora[i] = van == 0 ? 0 : 1 + van * 4 / e.cuanto();
			if (hecha(j.getUUID(), i)) {
				continue;
			}
			if (van >= e.cuanto()) {
				cobrar(j, i);
			} else if (visto != null && ahora[i] > visto[i]) {
				j.sendSystemMessage(Texto.de("&eEncargo de la semana &8· &f" + e.que() + " &e" + van + " de " + e.cuanto() + e.unidad()), true);
			}
		}
		VISTO.put(j.getUUID(), ahora);
	}

	private static void cobrar(ServerPlayer j, int i) {
		UUID id = j.getUUID();
		boolean todas = hechas(id) == TAREAS - 1;
		int paga = PAGA + (todas ? EXTRA : 0);
		Parcelas.cambiar(id, c -> {
			c.semanaHechas |= 1 << i;
			c.monedas += paga;
			Parcelas.anotar("Encargo de la semana", paga);
			if (todas && ++c.semanas == PARA_TITULO) {
				c.titulos.add(CURRANTE.clave());
			}
		});
		Misiones.sonar(j, SoundEvents.PLAYER_LEVELUP, 0.7F, todas ? 1 : 1.3F);
		var ver = Texto.boton("&a[Ver]", "/perfil encargos", "&7Lo que queda de esta semana");
		if (!todas) {
			j.sendSystemMessage(Texto.aviso("&aTarea de la semana completada: &f" + tarea(i).cual.que() + ". &e+" + paga + " monedas ").append(ver));
			return;
		}
		int van = Parcelas.cuenta(id).semanas;
		j.sendSystemMessage(
			van == PARA_TITULO
				? Texto.aviso("&a&lSemana completada. &e+" + paga + " monedas &fy el título «Currante». ").append(Texto.boton("&a[Usarlo]", "/perfil titulos", "&7Tus títulos"))
				: Texto.aviso("&a&lSemana completada. &e+" + paga + " monedas" + (van < PARA_TITULO ? "&f. Título «Currante»: &e" + van + " de " + PARA_TITULO + " semanas" : "&f. El lunes habrá otro encargo"))
		);
	}
}
