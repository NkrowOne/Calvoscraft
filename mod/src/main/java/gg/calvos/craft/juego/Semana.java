package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.juego.Encargos.Encargo;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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

/**
 * Las misiones semanales: cinco, que cambian cada lunes. Tres las propone un vecino y se hacen a solas, una es para jugar en grupo y otra la completa todo el
 * servidor. Con cuatro basta para completar la semana. Cada una se cobra en cuanto se termina, esté donde esté el jugador.
 */
public final class Semana {
	/** Las del vecino van primero; después, la de grupo y la del servidor. */
	private static final int SUYAS = 3, GRUPO = 3, SERVIDOR = 4;
	static final int TAREAS = 5, BASTAN = 4;
	/** Lo que paga cada una, y lo que se añade, con las tiradas gratis, al completar la semana. */
	static final int PAGA = 150, PAGA_SERVIDOR = 300, EXTRA = 100;
	/** Las tiradas gratis de la semana completa: de la Calvomática y de las tragaperras. */
	static final int TIRADAS = 2, TRAGAPERRAS = 3;
	/** Para cobrar la del servidor hay que aportar, como mínimo, una de cada tantas partes de lo que toca a cada jugador. */
	private static final int PARTE = 5;
	/** En {@link Parcelas.Cuenta#semanaHechas}, después de los bits de cada una: la semana ya está completa y cobrada. */
	private static final int COMPLETA = 1 << 7, TODAS = (1 << TAREAS) - 1;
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
			Comandos.noria(j);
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
			aqui("Vende a Candela", 100, "", "Por valor de ¤100", Items.EMERALD, "ventas", Semana::aCandela)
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
			aqui("Completa 2 misiones o recados", 2, "", "De los vecinos, en /misiones", Items.WRITABLE_BOOK, "misiones", MenuMisiones::libreta)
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
	/** Para jugar con más gente: una cada semana, en este orden. No coinciden con los mismos planes hasta pasadas 77 semanas. */
	private static final List<Tarea> EN_GRUPO = List.of(
		aqui("Juega 3 partidas en grupo", 3, "", "Dos personas o más, en /juegos", Items.FIREWORK_ROCKET, "grupo", MenuJuegos::abrir),
		aqui("Vence a los esbirros", 1, "", "Con dos personas más, en /juegos", Items.CREEPER_HEAD, "rey", MenuJuegos::abrir),
		aqui("Gana en «Simón dice»", 1, "", "Contra otras personas, en /juegos", Items.BELL, "gana_dice", MenuJuegos::abrir),
		aqui("Abre el globo de carga", 1, "", "Cuenta para todo tu grupo", Items.CHEST, "globo", Carga::guiar),
		aqui("Gana en «La patata caliente»", 1, "", "Contra otras personas, en /juegos", Items.BAKED_POTATO, "gana_patata", MenuJuegos::abrir),
		aqui("Supera el asalto", 1, "", "El sábado a las 22:00, en /juegos", Items.GOLDEN_SWORD, "asalto", MenuJuegos::abrir),
		aqui("Gana en «Brocha gorda»", 1, "", "Contra otras personas, en /juegos", Items.BRUSH, "gana_brocha", MenuJuegos::abrir)
	);
	/** Las de todo el servidor: la cantidad es por cada jugador activo y se fija el lunes. */
	private static final List<Tarea> DE_TODOS = List.of(
		tarea("Derrotad a %s zombis", 100, "", "Entre todo el servidor", Items.ZOMBIE_HEAD, Encargos.matados(EntityTypes.ZOMBIE)),
		new Tarea(Encargo.plantar("Plantad %s árboles", 50), "Entre todo el servidor", Items.CHERRY_SAPLING),
		tarea("Pescad %s peces", 30, "", "Entre todo el servidor", Items.COD, Encargos.propia(Stats.FISH_CAUGHT)),
		new Tarea(Encargo.picar("Extraed %s de hierro", 80, Encargos.de(BlockTags.IRON_ORES)), "Entre todo el servidor", Items.IRON_PICKAXE),
		new Tarea(Encargo.cosechar("Cosechad %s de trigo", 200, Blocks.WHEAT), "Entre todo el servidor", Items.HAY_BLOCK)
	);
	/** Con menos jugadores activos se cuenta como si hubiera estos. */
	private static final int MINIMO = 3, REDONDEO = 50;

	/** Lo que lleva el servidor en su misión de la semana. */
	static final class Comun {
		long semana;
		int meta, van;
	}

	/** El lunes en que empezó el primero de la lista. */
	private static final long PRIMERA = java.time.LocalDate.of(2026, 12, 28).toEpochDay();
	/** Para probar los demás sin esperar: -Dcalvoscraft.semana=3 adelanta tres semanas. */
	static final int ADELANTO = Integer.getInteger("calvoscraft.semana", 0);
	/** Lo último que se le ha enseñado a cada uno de cada tarea: nada, empezada, un cuarto, la mitad o tres cuartos. */
	private static final Map<UUID, int[]> VISTO = new HashMap<>();

	private Semana() {
	}

	private static int turno(int cuantos) {
		return (int) Math.floorMod((Economia.semana() - PRIMERA) / 7 + ADELANTO, cuantos);
	}

	static Plan plan() {
		return PLANES.get(turno(PLANES.size()));
	}

	/** Si la misión en grupo de esta semana es de ese juego. */
	static boolean pide(Partida.Tipo juego) {
		return tarea(GRUPO).cual().que().toLowerCase(Locale.ROOT).contains(juego.nombre.toLowerCase(Locale.ROOT));
	}

	static Tarea tarea(int i) {
		return i < SUYAS ? plan().tareas.get(i) : i == GRUPO ? EN_GRUPO.get(turno(EN_GRUPO.size())) : DE_TODOS.get(turno(DE_TODOS.size()));
	}

	static int paga(int i) {
		return i == SERVIDOR ? PAGA_SERVIDOR : PAGA;
	}

	/** Lo menos que hay que aportar a la del servidor para cobrarla. */
	static int minimo() {
		return Math.ceilDiv(tarea(SERVIDOR).cual.cuanto(), PARTE);
	}

	static boolean enGrupo(int i) {
		return i == GRUPO;
	}

	static boolean delServidor(int i) {
		return i == SERVIDOR;
	}

	/** Lo que hay que hacer, con la cantidad de esta semana. */
	static String que(int i) {
		return i == SERVIDOR ? tarea(i).cual.que().formatted(Texto.numero(meta(i))) : tarea(i).cual.que();
	}

	static int meta(int i) {
		return i == SERVIDOR ? comun().meta : tarea(i).cual.cuanto();
	}

	private static Comun comun() {
		Comun c = Parcelas.comun();
		if (c.semana != Economia.semana()) {
			c.semana = Economia.semana();
			c.van = 0;
			c.meta = Math.ceilDiv(tarea(SERVIDOR).cual.cuanto() * Math.max(MINIMO, Parcelas.activos()), REDONDEO) * REDONDEO;
		}
		return c;
	}

	/** Lo que ha aportado a la del servidor. */
	static int aporte(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.semana == Economia.semana() ? c.semanaAporte : 0;
	}

	/** Si alguna consiste en picarlo, sea de la semana que sea: lo que se pone hoy se puede romper en la de su encargo. */
	static boolean pica(Block b) {
		return Stream.concat(PLANES.stream().flatMap(p -> p.tareas.stream()), DE_TODOS.stream()).anyMatch(t -> t.cual.pica().test(b));
	}

	/** Apunta algo que Minecraft no cuenta. @param que «juegos», «noria», «ventas», «misiones» (también los recados: las historias se acaban) o lo que se hace en grupo */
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
			if (tarea(i).cual.pica().test(b) && (i == SERVIDOR ? aporte(j.getUUID()) > 0 : !hecha(j.getUUID(), i) && llevo(j, i) > 0)) {
				int cual = i;
				Parcelas.cambiar(j.getUUID(), c -> c.semanaBase[cual]++);
			}
		}
	}

	private static void empezar(ServerPlayer j) {
		Parcelas.Cuenta antes = Parcelas.cuenta(j.getUUID());
		boolean misma = antes.semana == Economia.semana();
		if (misma && antes.semanaBase.length == TAREAS) {
			return;
		}
		// Quien empezó la semana cuando solo eran las tres del vecino las conserva como las llevaba.
		int[] base = misma ? Arrays.copyOf(antes.semanaBase, TAREAS) : new int[TAREAS];
		for (int i = misma ? antes.semanaBase.length : 0; i < TAREAS; i++) {
			base[i] = tarea(i).cual.cuenta().applyAsInt(j);
		}
		VISTO.remove(j.getUUID());
		Parcelas.cambiar(j.getUUID(), c -> {
			c.semanaHechas = !misma ? 0 : Integer.bitCount(c.semanaHechas) == SUYAS ? c.semanaHechas | COMPLETA : c.semanaHechas;
			c.semana = Economia.semana();
			c.semanaBase = base;
			c.semanaAporte = 0;
		});
	}

	static boolean hecha(UUID id, int i) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.semana == Economia.semana() && (c.semanaHechas >> i & 1) == 1;
	}

	static int hechas(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.semana == Economia.semana() ? Integer.bitCount(c.semanaHechas & TODAS) : 0;
	}

	/** Si ya ha completado la semana. */
	static boolean completa(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.semana == Economia.semana() && (c.semanaHechas & COMPLETA) != 0;
	}

	/** Lo que lleva de esa misión, o lo que lleva el servidor si es de todos, sin pasar del total. */
	static int llevo(ServerPlayer j, int i) {
		empezar(j);
		if (i == SERVIDOR) {
			return Math.min(comun().van, comun().meta);
		}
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
			aportar(servidor, j);
		}
	}

	private static void mirar(ServerPlayer j) {
		int[] visto = VISTO.get(j.getUUID()), ahora = new int[SERVIDOR];
		for (int i = 0; i < SERVIDOR; i++) {
			Encargo e = tarea(i).cual;
			int van = llevo(j, i);
			ahora[i] = van == 0 ? 0 : 1 + van * 4 / e.cuanto();
			if (hecha(j.getUUID(), i)) {
				continue;
			}
			if (van >= e.cuanto()) {
				cobrar(j.getUUID(), j, i);
			} else if (visto != null && ahora[i] > visto[i] && Notificaciones.quiere(j, Notificaciones.Tipo.LUGARES)) {
				j.sendSystemMessage(Texto.de("&eMisión semanal &8· &f" + e.que() + " &e" + van + " de " + e.cuanto() + e.unidad()), true);
			}
		}
		VISTO.put(j.getUUID(), ahora);
	}

	/** Suma a la del servidor lo que ha hecho desde la última vez. Se guarda con el siguiente cambio de cualquiera: no merece escribir el archivo por cada zombi. */
	private static void aportar(MinecraftServer servidor, ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		int cuenta = tarea(SERVIDOR).cual.cuenta().applyAsInt(j), nuevo = cuenta - c.semanaBase[SERVIDOR];
		Comun todos = comun();
		if (nuevo > 0) {
			boolean faltaba = todos.van < todos.meta;
			c.semanaBase[SERVIDOR] = cuenta;
			c.semanaAporte += nuevo;
			todos.van += nuevo;
			if (faltaba && todos.van >= todos.meta) {
				lograda(servidor);
			}
		}
		// Quien llega cuando ya está conseguida también la cobra si aporta lo suyo.
		if (c.semanaAporte >= minimo() && todos.van >= todos.meta && !hecha(j.getUUID(), SERVIDOR)) {
			cobrar(j.getUUID(), j, SERVIDOR);
		}
	}

	/** Se consigue la del servidor: cobra también quien ha aportado y no está. */
	private static void lograda(MinecraftServer servidor) {
		Notificaciones.aTodos(Notificaciones.Tipo.JUGADORES, Texto.destacado("evento", "&f&lMisión del servidor completada: &f" + que(SERVIDOR) + ". &e¤" + PAGA_SERVIDOR + " &fpara cada participante."), j -> true);
		for (UUID id : Parcelas.cuentas()) {
			ServerPlayer j = servidor.getPlayerList().getPlayer(id);
			if (aporte(id) >= minimo() && !hecha(id, SERVIDOR) && (j == null || !Juegos.juega(j))) {
				cobrar(id, j, SERVIDOR);
			}
		}
	}

	/** @param j el jugador, o null si no está conectado: lo leerá al volver */
	private static void cobrar(UUID id, ServerPlayer j, int i) {
		int van = hechas(id) + 1;
		boolean semana = van >= BASTAN && !completa(id);
		int paga = paga(i) + (semana ? EXTRA : 0);
		Parcelas.cambiar(id, c -> {
			c.semanaHechas |= 1 << i;
			c.monedas += paga;
			Parcelas.anotar("Misiones semanales", paga);
			if (semana) {
				c.semanaHechas |= COMPLETA;
				c.fichas += TIRADAS;
				c.suerteTiradas += TRAGAPERRAS;
				if (++c.semanas == PARA_TITULO) {
					c.titulos.add(CURRANTE.clave());
				}
			}
		});
		String premio = "&e+¤" + paga + (semana ? "&f, &d" + TIRADAS + " tiradas gratis &fen la Calvomática y &d" + TRAGAPERRAS + " &fen las tragaperras. " : "&f. "), hecho = i == SERVIDOR ? "&aHas participado en la misión del servidor. " : "&aMisión semanal completada: &f" + que(i) + ". ";
		int semanas = Parcelas.cuenta(id).semanas;
		if (semana) {
			hecho += "&a&lSemana completada. ";
			premio += semanas == PARA_TITULO ? "&fHas conseguido el título «Currante». " : semanas < PARA_TITULO ? "&fTítulo «Currante»: &e" + semanas + " de " + PARA_TITULO + " semanas&f. " : "";
		} else if (van < BASTAN) {
			premio += BASTAN - van == 1 ? "Te falta una para completar la semana. " : "Te faltan " + (BASTAN - van) + " para completar la semana. ";
		}
		if (j == null) {
			String aviso = (hecho + premio).strip();
			Parcelas.cambiar(id, c -> c.avisos.add(aviso));
			return;
		}
		Misiones.sonar(j, SoundEvents.PLAYER_LEVELUP, 0.7F, semana ? 1 : 1.3F);
		j.sendSystemMessage(Texto.aviso(hecho + premio).append(
			semana && semanas == PARA_TITULO ? Texto.boton("&a[Usar el título]", "/perfil titulos", "&7Tus títulos") : Texto.boton("&a[Ver]", "/perfil semana", "&7Tus misiones de esta semana")
		));
	}
}
