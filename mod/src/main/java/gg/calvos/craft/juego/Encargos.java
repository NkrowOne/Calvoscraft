package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** El encargo del día de Ivy, el mismo para todos. Se cuenta solo mientras se juega y se cobra hablando con ella; si está completo y nadie lo recoge, se paga solo al empezar el siguiente. */
public final class Encargos {
	static final int PAGA = 150;
	private static final int CADA = 40;
	private static final String MOTIVO = "Encargo de Ivy";

	/** @param cuenta total de toda la vida del jugador; lo del día es lo que ha subido desde que empezó; @param pica los bloques que consiste en picar, cosechar o plantar */
	record Encargo(String que, int cuanto, String unidad, ToIntFunction<ServerPlayer> cuenta, Predicate<Block> pica) {
		Encargo(String que, int cuanto, String unidad, ToIntFunction<ServerPlayer> cuenta) {
			this(que, cuanto, unidad, cuenta, b -> false);
		}

		/** Uno de picar: no valen los bloques que ha puesto un jugador (ver Rehechos). */
		static Encargo picar(String que, int cuanto, Predicate<Block> cuales) {
			List<Block> l = new ArrayList<>();
			return new Encargo(que, cuanto, "", j -> {
				if (l.isEmpty()) {
					BuiltInRegistries.BLOCK.stream().filter(cuales).forEach(l::add);
				}
				return l.stream().mapToInt(b -> picado(j, b)).sum();
			}, cuales);
		}

		/** Uno de cosechar: solo valen las plantas que han terminado de crecer (ver Rehechos). */
		static Encargo cosechar(String que, int cuanto, Block... cuales) {
			List<Block> l = List.of(cuales);
			return new Encargo(que, cuanto, "", j -> l.stream().mapToInt(b -> picado(j, b)).sum(), l::contains);
		}

		/** Uno de plantar árboles: arrancar el brote y volver a plantarlo no suma (ver Rehechos). */
		static Encargo plantar(String que, int cuanto) {
			return new Encargo(que, cuanto, "", Encargos::plantados, Encargos::brote);
		}
	}

	private static final List<Encargo> LISTA = List.of(
		new Encargo("Derrota a 5 creepers", 5, "", matados(EntityTypes.CREEPER)),
		Encargo.picar("Tala 48 troncos", 48, de(BlockTags.LOGS)),
		new Encargo("Pesca 6 peces", 6, "", propia(Stats.FISH_CAUGHT)),
		Encargo.picar("Extrae 24 menas de hierro", 24, de(BlockTags.IRON_ORES)),
		new Encargo("Camina 2 km", 2000, " m", j -> metros(j, Stats.WALK_ONE_CM) + metros(j, Stats.SPRINT_ONE_CM)),
		new Encargo("Derrota a 12 zombis", 12, "", matados(EntityTypes.ZOMBIE)),
		new Encargo("Cría 6 animales", 6, "", propia(Stats.ANIMALS_BRED)),
		Encargo.picar("Extrae 32 menas de carbón", 32, b -> b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE),
		new Encargo("Navega 1 km en barca", 1000, " m", j -> metros(j, Stats.BOAT_ONE_CM)),
		Encargo.cosechar("Cosecha 40 plantas de trigo", 40, Blocks.WHEAT),
		new Encargo("Derrota a 8 esqueletos", 8, "", matados(EntityTypes.SKELETON)),
		new Encargo("Hornea 24 panes", 24, "", j -> j.getStats().getValue(Stats.ITEM_CRAFTED, Items.BREAD)),
		Encargo.picar("Extrae 3 menas de diamante", 3, b -> b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE),
		new Encargo("Comercia 5 veces con aldeanos", 5, "", propia(Stats.TRADED_WITH_VILLAGER)),
		Encargo.picar("Extrae 16 menas de oro", 16, de(BlockTags.GOLD_ORES)),
		new Encargo("Derrota a 8 arañas", 8, "", matados(EntityTypes.SPIDER)),
		Encargo.plantar("Planta 16 árboles", 16)
	);
	/** Con qué se dibuja cada uno, en el mismo orden. */
	private static final List<Item> DIBUJOS = List.of(
		Items.CREEPER_HEAD, Items.OAK_LOG, Items.COD, Items.IRON_ORE, Items.LEATHER_BOOTS, Items.ZOMBIE_HEAD, Items.EGG, Items.COAL_ORE, Items.OAK_BOAT, Items.WHEAT, Items.SKELETON_SKULL, Items.BREAD, Items.DIAMOND_ORE, Items.EMERALD,
		Items.GOLD_ORE, Items.SPIDER_EYE, Items.OAK_SAPLING
	);
	private static final List<Item> BROTES = List.of(
		Items.OAK_SAPLING, Items.SPRUCE_SAPLING, Items.BIRCH_SAPLING, Items.JUNGLE_SAPLING, Items.ACACIA_SAPLING, Items.DARK_OAK_SAPLING, Items.CHERRY_SAPLING, Items.PALE_OAK_SAPLING, Items.MANGROVE_PROPAGULE
	);

	private Encargos() {
	}

	static ToIntFunction<ServerPlayer> propia(Identifier cual) {
		return j -> j.getStats().getValue(Stats.CUSTOM, cual);
	}

	static int metros(ServerPlayer j, Identifier cual) {
		return j.getStats().getValue(Stats.CUSTOM, cual) / 100;
	}

	static ToIntFunction<ServerPlayer> matados(EntityType<?> bicho) {
		return j -> j.getStats().getValue(Stats.ENTITY_KILLED, bicho);
	}

	static int picado(ServerPlayer j, Block b) {
		return j.getStats().getValue(Stats.BLOCK_MINED, b);
	}

	static Predicate<Block> de(TagKey<Block> grupo) {
		return b -> b.defaultBlockState().is(grupo);
	}

	/** Si algún encargo consiste en picarlo. */
	static boolean pica(Block b) {
		return Semana.pica(b) || LISTA.stream().anyMatch(e -> e.pica.test(b));
	}

	static boolean brote(Block b) {
		return BROTES.contains(b.asItem());
	}

	/** Arranca un brote plantado por un jugador: deja de contar, si es que había contado. */
	static void arrancado(ServerPlayer j, Block b) {
		Semana.arrancado(j, b);
		Misiones.arrancado(j);
		if (hoy().pica.test(b) && llevo(j) > 0) {
			Parcelas.cambiar(j.getUUID(), c -> c.encargoBase++);
		}
	}

	/** Ha picado un bloque que había puesto un jugador, una planta sin crecer o ha vuelto a plantar en el mismo sitio: la estadística sube, pero el encargo no. */
	static void rehecho(ServerPlayer j, Block b) {
		Semana.rehecho(j, b);
		if (brote(b)) {
			Misiones.replantado(j);
		}
		if (hoy().pica.test(b)) {
			empezar(j);
			Parcelas.cambiar(j.getUUID(), c -> c.encargoBase++);
		}
	}

	static int plantados(ServerPlayer j) {
		return BROTES.stream().mapToInt(i -> j.getStats().getValue(Stats.ITEM_USED, i)).sum();
	}

	static Encargo hoy() {
		return delDia(Economia.hoy());
	}

	private static Encargo delDia(long dia) {
		return LISTA.get(cual(dia));
	}

	private static int cual(long dia) {
		// 7 no divide al tamaño de la lista: pasan todos antes de repetir y no salen en orden.
		return (int) Math.floorMod(dia * 7, LISTA.size());
	}

	/** El dibujo del de hoy. */
	static ItemStack dibujo() {
		return new ItemStack(DIBUJOS.get(cual(Economia.hoy())));
	}

	/** Lo que lleva hecho hoy, sin pasar del total. */
	static int llevo(ServerPlayer j) {
		empezar(j);
		return Math.clamp(hoy().cuenta.applyAsInt(j) - Parcelas.cuenta(j.getUUID()).encargoBase, 0, hoy().cuanto);
	}

	static boolean cobrado(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.encargo == Economia.hoy() && c.encargoCobrado;
	}

	private static void empezar(ServerPlayer j) {
		if (Parcelas.cuenta(j.getUUID()).encargo != Economia.hoy()) {
			boolean debe = sinCobrar(j), llega = debe && Bienvenida.ocupada(j); // Si acaba de entrar, lo lee con los demás avisos.
			String texto = "&fTu encargo de Ivy estaba sin recoger: &e+¤" + PAGA + "&f.";
			int base = hoy().cuenta.applyAsInt(j);
			Parcelas.cambiar(j.getUUID(), c -> {
				if (debe) {
					c.monedas += PAGA;
					Parcelas.anotar(MOTIVO, PAGA);
				}
				if (llega) {
					c.avisos.add(texto);
				}
				c.encargo = Economia.hoy();
				c.encargoBase = base;
				c.encargoAvisado = false;
				c.encargoCobrado = false;
			});
			if (debe && !llega) {
				j.sendSystemMessage(Texto.aviso(texto));
			}
		}
	}

	/**
	 * Si completó el último que tiene guardado y no lo ha cobrado. Hace falta que se le avisara en su día: con la cuenta sola valdría también lo que ha hecho
	 * después de medianoche. Y la cuenta, porque el aviso no se retira si luego arranca los árboles que había plantado.
	 */
	private static boolean sinCobrar(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		Encargo suyo = delDia(c.encargo);
		return c.encargoAvisado && !c.encargoCobrado && suyo.cuenta.applyAsInt(j) - c.encargoBase >= suyo.cuanto;
	}

	public static void tick(MinecraftServer servidor) {
		Semana.tick(servidor);
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j) && llevo(j) >= hoy().cuanto && !Parcelas.cuenta(j.getUUID()).encargoAvisado) {
				Parcelas.cambiar(j.getUUID(), c -> c.encargoAvisado = true);
				j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.3F);
				j.sendSystemMessage(Texto.de("&aEncargo completado. &fRecoge con Ivy tus &e¤" + PAGA), true);
			}
		}
	}

	/** Lo que dice Ivy cuando no hay nada que cobrar. */
	static String estado(ServerPlayer j) {
		return cobrado(j.getUUID()) ? "Completado. Mañana habrá otro." : hoy().que + ".";
	}

	/** @return lo que ha recibido, o null si aún no toca o ya lo cobró */
	static Economia.Recibo cobrar(ServerPlayer j) {
		if (cobrado(j.getUUID()) || llevo(j) < hoy().cuanto) {
			return null;
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			c.encargoCobrado = true;
			c.monedas += PAGA;
			Parcelas.anotar(MOTIVO, PAGA);
		});
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.2F);
		Mercado.asentar(j);
		return new Economia.Recibo("Encargo completado", "Encargo completado.", "Has recibido", new Economia.Regalo(PAGA, 0, List.of()), "Mañana habrá otro", "");
	}
}
